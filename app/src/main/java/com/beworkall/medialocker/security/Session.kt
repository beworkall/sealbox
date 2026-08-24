package com.beworkall.medialocker.security

import android.content.Context
import com.beworkall.medialocker.crypto.CryptoBox
import com.beworkall.medialocker.crypto.Kdf
import com.beworkall.medialocker.crypto.KeystoreVault
import com.beworkall.medialocker.crypto.Shredder
import com.beworkall.medialocker.data.LockType
import com.beworkall.medialocker.data.SecurityStore
import com.beworkall.medialocker.data.VaultDatabase
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.io.File

sealed interface UnlockResult {
    data object Success : UnlockResult
    data object Duress : UnlockResult
    data class Wrong(val attemptsLeft: Int?) : UnlockResult
    data class LockedOut(val untilEpochMillis: Long) : UnlockResult
    data object Wiped : UnlockResult
}

enum class VaultState { LOCKED, UNLOCKED, GHOST }

enum class DuressResult { Saved, SameAsReal }

/**
 * Owns the master key for exactly as long as the vault is open, and not a second longer.
 *
 * The key is a plain ByteArray on the heap on purpose: it is zeroed on lock. Anything
 * stored in a String would be immutable and would linger in the heap until GC decided
 * otherwise, which is not a decision worth outsourcing.
 */
object Session {

    // Every key derivation in this file runs on Dispatchers.Default, never on the
    // caller's thread. PBKDF2 at 210,000 iterations takes one to three seconds on a
    // mid-range phone; doing that on the main thread freezes the UI and Android kills
    // the process for not responding. That is what "closed unexpectedly" was.

    private const val DURESS_WINDOW_MILLIS = 24L * 60 * 60 * 1000

    private lateinit var appContext: Context
    private lateinit var store: SecurityStore

    @Volatile private var masterKey: ByteArray? = null

    private val _state = MutableStateFlow(VaultState.LOCKED)
    val state: StateFlow<VaultState> = _state.asStateFlow()

    fun init(context: Context) {
        appContext = context.applicationContext
        store = SecurityStore(appContext)
    }

    fun store(): SecurityStore = store

    fun requireKey(): ByteArray =
        masterKey ?: throw IllegalStateException("vault is locked")

    fun isUnlocked(): Boolean = masterKey != null

    fun vaultDir(): File =
        File(appContext.filesDir, "blobs").apply { if (!exists()) mkdirs() }

    // ---------------------------------------------------------------- setup

    /**
     * Creates the vault. The master key is random and never derived from the password —
     * that is what makes changing the password cheap: we re-wrap 32 bytes instead of
     * re-encrypting every file.
     */
    suspend fun setupVault(secret: CharArray, lockType: LockType) = withContext(Dispatchers.Default) {
        val master = Kdf.newKey()
        val salt = Kdf.newSalt()
        val kek = Kdf.derive(secret, salt)
        try {
            val passwordWrapped = CryptoBox.seal(master, kek)
            val hardwareWrapped = KeystoreVault.hardwareWrap(passwordWrapped)
            store.writeMasterEnvelope(
                wrapped = hardwareWrapped,
                salt = CryptoBox.encode(salt),
                iterations = Kdf.ITERATIONS,
                lockType = lockType
            )
            masterKey = master
            _state.value = VaultState.UNLOCKED
        } finally {
            kek.fill(0)
            secret.fill('\u0000')
        }
    }

    suspend fun changeSecret(
        current: CharArray,
        next: CharArray,
        lockType: LockType
    ): Boolean = withContext(Dispatchers.Default) {
        val master = deriveMaster(current) ?: return@withContext false
        val salt = Kdf.newSalt()
        val kek = Kdf.derive(next, salt)
        try {
            val passwordWrapped = CryptoBox.seal(master, kek)
            store.writeMasterEnvelope(
                wrapped = KeystoreVault.hardwareWrap(passwordWrapped),
                salt = CryptoBox.encode(salt),
                iterations = Kdf.ITERATIONS,
                lockType = lockType
            )
            masterKey = master
            _state.value = VaultState.UNLOCKED
            return@withContext true
        } finally {
            kek.fill(0)
            next.fill('\u0000')
        }
    }

    // --------------------------------------------------------------- unlock

    suspend fun attemptUnlock(
        secret: CharArray
    ): UnlockResult = withContext(Dispatchers.Default) {
        val now = System.currentTimeMillis()
        val lockoutUntil = store.lockoutUntil()
        if (now < lockoutUntil) return@withContext UnlockResult.LockedOut(lockoutUntil)

        // Duress is checked first so the real key derivation never even runs for it.
        if (matchesDuress(secret)) {
            store.armDuress(now + DURESS_WINDOW_MILLIS)
            store.setFailedAttempts(0)
            masterKey = null
            _state.value = VaultState.GHOST
            return@withContext UnlockResult.Duress
        }

        val master = deriveMaster(secret)
        if (master != null) {
            masterKey = master
            store.setFailedAttempts(0)
            store.setLockoutUntil(0)
            store.disarmDuress()          // real owner is back; the 24h window ends here
            _state.value = VaultState.UNLOCKED
            return@withContext UnlockResult.Success
        }

        val failed = store.failedAttempts() + 1
        store.setFailedAttempts(failed)

        val panicOn = store.panicWipeEnabled.first()
        val panicLimit = store.panicWipeAttempts.first()
        if (panicOn && failed >= panicLimit) {
            wipeVault()
            return@withContext UnlockResult.Wiped
        }

        // Escalating delay. Five wrong tries costs a minute, ten costs the better part
        // of an hour — an automated guessing rig dies here.
        val delay = backoffMillis(failed)
        if (delay > 0) store.setLockoutUntil(now + delay)

        val remaining = if (panicOn) (panicLimit - failed).coerceAtLeast(0) else null
        return@withContext UnlockResult.Wrong(remaining)
    }

    private fun backoffMillis(failed: Int): Long = when {
        failed < 3 -> 0
        failed < 5 -> 5_000
        failed < 7 -> 30_000
        failed < 10 -> 120_000
        failed < 15 -> 600_000
        else -> 1_800_000
    }

    private suspend fun deriveMaster(secret: CharArray): ByteArray? {
        val envelope = store.masterEnvelope() ?: return null
        val (hardwareWrapped, saltEncoded, iterations) = envelope
        val kek = Kdf.derive(secret, CryptoBox.decode(saltEncoded), iterations)
        return try {
            val passwordWrapped = KeystoreVault.hardwareUnwrap(hardwareWrapped)
            CryptoBox.open(passwordWrapped, kek)   // GCM tag failure == wrong secret
        } catch (e: Exception) {
            null
        } finally {
            kek.fill(0)
        }
    }

    /**
     * Accepts a master key that the secure element just released after a successful
     * biometric check. There is no password path here and no way to reach it without
     * the hardware having said yes first.
     */
    suspend fun adoptKeyFromBiometric(master: ByteArray) {
        masterKey = master
        store.setFailedAttempts(0)
        store.setLockoutUntil(0)
        store.disarmDuress()
        _state.value = VaultState.UNLOCKED
    }

    /** Seals the current master key for biometric unlock. Vault must already be open. */
    fun currentKeyForBiometricEnrollment(): ByteArray = requireKey()

    // --------------------------------------------------------------- duress

    /**
     * The decoy secret is the same kind of thing as the real one — a pattern if the
     * vault uses a pattern, a password if it uses a password. A four-digit PIN sitting
     * behind a pattern lock was a tell in itself, and it meant the weakest secret in
     * the app was the one an attacker would be handed first.
     *
     * Refuses a decoy that is the real secret. Someone who set them the same would have
     * silently destroyed their own ability to open the vault at all.
     */
    suspend fun setDuressSecret(secret: CharArray): DuressResult = withContext(Dispatchers.Default) {
        if (deriveMaster(secret.copyOf()) != null) {
            secret.fill('\u0000')
            return@withContext DuressResult.SameAsReal
        }
        val salt = Kdf.newSalt()
        val hash = Kdf.derive(secret, salt, 60_000)
        store.writeDuress(CryptoBox.encode(hash), CryptoBox.encode(salt))
        hash.fill(0)
        secret.fill('\u0000')
        DuressResult.Saved
    }

    private suspend fun matchesDuress(
        secret: CharArray
    ): Boolean = withContext(Dispatchers.Default) {
        val (hashEncoded, saltEncoded) = store.duressEnvelope() ?: return@withContext false
        val expected = CryptoBox.decode(hashEncoded)
        val actual = Kdf.derive(secret, CryptoBox.decode(saltEncoded), 60_000)
        val match = Kdf.constantTimeEquals(expected, actual)
        actual.fill(0)
        match
    }

    /** True while the 24-hour blackout from a duress entry is still running. */
    suspend fun duressActive(): Boolean = System.currentTimeMillis() < store.duressUntil()

    // ----------------------------------------------------------------- lock

    fun lock() {
        masterKey?.fill(0)
        masterKey = null
        _state.value = VaultState.LOCKED
        clearStagedFiles()
    }

    fun clearStagedFiles() {
        val staged = File(appContext.cacheDir, "staged")
        if (staged.exists()) Shredder.shredDirectory(staged)
    }

    // ----------------------------------------------------------------- wipe

    /**
     * Removes the hardware key first. Even if the shredding of individual blobs is
     * interrupted, what is left on disk is already mathematically dead.
     */
    suspend fun wipeVault() {
        KeystoreVault.destroy()
        runCatching { VaultDatabase.get(appContext).vaultDao().deleteAll() }
        VaultDatabase.close()
        runCatching { appContext.getDatabasePath("vault.db").let { Shredder.shred(it) } }
        Shredder.shredDirectory(vaultDir())
        clearStagedFiles()
        store.wipeEverything()
        masterKey?.fill(0)
        masterKey = null
        _state.value = VaultState.LOCKED
    }
}
