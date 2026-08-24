package com.beworkall.medialocker.data

import android.content.Context
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map

private val Context.securityDataStore by preferencesDataStore(name = "locker_config")

/** Bland enough that nobody opens it, specific enough that the owner remembers it. */
const val DEFAULT_KEY_NOTE = "Router"

enum class LockType { PATTERN, PIN, PASSWORD }

enum class ThemeMode { SYSTEM, LIGHT, DARK }

/**
 * Everything here is either public configuration or already-encrypted key material.
 * No plaintext secret is ever written to this store.
 */
class SecurityStore(private val context: Context) {

    private object K {
        val displayName = stringPreferencesKey("display_name")
        val setupComplete = booleanPreferencesKey("setup_complete")
        val lockType = stringPreferencesKey("lock_type")

        // Master key, wrapped by the password key, then wrapped again by hardware.
        val wrappedMaster = stringPreferencesKey("wrapped_master")
        val kdfSalt = stringPreferencesKey("kdf_salt")
        val kdfIterations = intPreferencesKey("kdf_iterations")

        val biometricEnabled = booleanPreferencesKey("biometric_enabled")
        val biometricEnvelope = stringPreferencesKey("biometric_envelope")
        val autoSubmit = booleanPreferencesKey("auto_submit")

        // Duress PIN — verifier only, it unwraps nothing.
        val duressHash = stringPreferencesKey("duress_hash")
        val duressSalt = stringPreferencesKey("duress_salt")
        val duressUntil = longPreferencesKey("duress_until")

        val idleTimeoutSeconds = intPreferencesKey("idle_timeout_seconds")
        val lockOnBackground = booleanPreferencesKey("lock_on_background")
        val allowPickerGrace = booleanPreferencesKey("allow_picker_grace")
        val blockScreenshots = booleanPreferencesKey("block_screenshots")
        val panicWipeEnabled = booleanPreferencesKey("panic_wipe_enabled")
        val panicWipeAttempts = intPreferencesKey("panic_wipe_attempts")

        val failedAttempts = intPreferencesKey("failed_attempts")
        val lockoutUntil = longPreferencesKey("lockout_until")

        val decoyEnabled = booleanPreferencesKey("decoy_enabled")
        val decoyCode = stringPreferencesKey("decoy_code")

        // Which note in the Notes cover is the door. The user picks it, so an intruder
        // reading the list sees five ordinary notes and no reason to hold any of them.
        val coverKeyNote = stringPreferencesKey("cover_key_note")

        // The decoy notes themselves. Plain on purpose — they are meant to be read.
        val coverNotes = stringPreferencesKey("cover_notes")

        val tutorialSeen = booleanPreferencesKey("cover_tutorial_seen")

        val disguiseIndex = intPreferencesKey("disguise_index")
        val themeMode = stringPreferencesKey("theme_mode")
    }

    val displayName: Flow<String> =
        context.securityDataStore.data.map { it[K.displayName] ?: "" }

    val setupComplete: Flow<Boolean> =
        context.securityDataStore.data.map { it[K.setupComplete] ?: false }

    val themeMode: Flow<ThemeMode> = context.securityDataStore.data.map {
        runCatching { ThemeMode.valueOf(it[K.themeMode] ?: "SYSTEM") }.getOrDefault(ThemeMode.SYSTEM)
    }

    val autoSubmit: Flow<Boolean> =
        context.securityDataStore.data.map { it[K.autoSubmit] ?: true }

    val biometricEnabled: Flow<Boolean> =
        context.securityDataStore.data.map { it[K.biometricEnabled] ?: false }

    val idleTimeoutSeconds: Flow<Int> =
        context.securityDataStore.data.map { it[K.idleTimeoutSeconds] ?: 40 }

    val lockOnBackground: Flow<Boolean> =
        context.securityDataStore.data.map { it[K.lockOnBackground] ?: true }

    /** Stay unlocked while the user is in the system file picker or a share sheet. */
    val allowPickerGrace: Flow<Boolean> =
        context.securityDataStore.data.map { it[K.allowPickerGrace] ?: true }

    val blockScreenshots: Flow<Boolean> =
        context.securityDataStore.data.map { it[K.blockScreenshots] ?: true }

    val decoyEnabled: Flow<Boolean> =
        context.securityDataStore.data.map { it[K.decoyEnabled] ?: false }

    val coverKeyNote: Flow<String> =
        context.securityDataStore.data.map { it[K.coverKeyNote] ?: DEFAULT_KEY_NOTE }

    val coverNotes: Flow<String?> =
        context.securityDataStore.data.map { it[K.coverNotes] }

    val tutorialSeen: Flow<Boolean> =
        context.securityDataStore.data.map { it[K.tutorialSeen] ?: false }

    val disguiseIndex: Flow<Int> =
        context.securityDataStore.data.map { it[K.disguiseIndex] ?: 0 }

    val panicWipeEnabled: Flow<Boolean> =
        context.securityDataStore.data.map { it[K.panicWipeEnabled] ?: false }

    val panicWipeAttempts: Flow<Int> =
        context.securityDataStore.data.map { it[K.panicWipeAttempts] ?: 10 }

    val duressConfigured: Flow<Boolean> =
        context.securityDataStore.data.map { it[K.duressHash] != null }

    suspend fun lockType(): LockType =
        runCatching {
            LockType.valueOf(context.securityDataStore.data.first()[K.lockType] ?: "PIN")
        }.getOrDefault(LockType.PIN)

    suspend fun setDisplayName(name: String) =
        edit { it[K.displayName] = name }

    suspend fun setThemeMode(mode: ThemeMode) =
        edit { it[K.themeMode] = mode.name }

    suspend fun setAutoSubmit(value: Boolean) = edit { it[K.autoSubmit] = value }
    suspend fun setBiometricEnabled(value: Boolean) = edit { it[K.biometricEnabled] = value }
    suspend fun setIdleTimeout(seconds: Int) = edit { it[K.idleTimeoutSeconds] = seconds }
    suspend fun setLockOnBackground(value: Boolean) = edit { it[K.lockOnBackground] = value }
    suspend fun setAllowPickerGrace(value: Boolean) = edit { it[K.allowPickerGrace] = value }
    suspend fun setBlockScreenshots(value: Boolean) = edit { it[K.blockScreenshots] = value }
    suspend fun setDisguiseIndex(index: Int) = edit { it[K.disguiseIndex] = index }
    suspend fun setCoverKeyNote(title: String) = edit { it[K.coverKeyNote] = title }
    suspend fun setCoverNotes(json: String) = edit { it[K.coverNotes] = json }
    suspend fun setTutorialSeen(seen: Boolean) = edit { it[K.tutorialSeen] = seen }
    suspend fun setPanicWipe(enabled: Boolean, attempts: Int) = edit {
        it[K.panicWipeEnabled] = enabled
        it[K.panicWipeAttempts] = attempts
    }

    /**
     * The cover screen is now just on or off. There is no secret code to type into a
     * fake calculator any more — that was a second password to remember, it locked
     * people out of their own app when it was never set, and the way in is now a long
     * press that works the same on every cover.
     */
    suspend fun setDecoy(enabled: Boolean) = edit {
        it[K.decoyEnabled] = enabled
        it.remove(K.decoyCode)
    }

    suspend fun writeMasterEnvelope(
        wrapped: String,
        salt: String,
        iterations: Int,
        lockType: LockType
    ) = edit {
        it[K.wrappedMaster] = wrapped
        it[K.kdfSalt] = salt
        it[K.kdfIterations] = iterations
        it[K.lockType] = lockType.name
    }

    suspend fun masterEnvelope(): Triple<String, String, Int>? {
        val prefs = context.securityDataStore.data.first()
        val wrapped = prefs[K.wrappedMaster] ?: return null
        val salt = prefs[K.kdfSalt] ?: return null
        val iterations = prefs[K.kdfIterations] ?: 210_000
        return Triple(wrapped, salt, iterations)
    }

    suspend fun writeBiometricEnvelope(envelope: String?) = edit {
        if (envelope != null) it[K.biometricEnvelope] = envelope else it.remove(K.biometricEnvelope)
    }

    suspend fun biometricEnvelope(): String? =
        context.securityDataStore.data.first()[K.biometricEnvelope]

    suspend fun completeSetup() = edit { it[K.setupComplete] = true }

    suspend fun writeDuress(hash: String, salt: String) = edit {
        it[K.duressHash] = hash
        it[K.duressSalt] = salt
    }

    suspend fun clearDuressConfig() = edit {
        it.remove(K.duressHash)
        it.remove(K.duressSalt)
        it.remove(K.duressUntil)
    }

    suspend fun duressEnvelope(): Pair<String, String>? {
        val prefs = context.securityDataStore.data.first()
        val hash = prefs[K.duressHash] ?: return null
        val salt = prefs[K.duressSalt] ?: return null
        return hash to salt
    }

    suspend fun armDuress(untilEpochMillis: Long) = edit { it[K.duressUntil] = untilEpochMillis }
    suspend fun disarmDuress() = edit { it[K.duressUntil] = 0L }
    suspend fun duressUntil(): Long = context.securityDataStore.data.first()[K.duressUntil] ?: 0L

    suspend fun failedAttempts(): Int = context.securityDataStore.data.first()[K.failedAttempts] ?: 0
    suspend fun setFailedAttempts(value: Int) = edit { it[K.failedAttempts] = value }
    suspend fun lockoutUntil(): Long = context.securityDataStore.data.first()[K.lockoutUntil] ?: 0L
    suspend fun setLockoutUntil(value: Long) = edit { it[K.lockoutUntil] = value }

    suspend fun wipeEverything() {
        context.securityDataStore.edit { it.clear() }
    }

    private suspend fun edit(block: (androidx.datastore.preferences.core.MutablePreferences) -> Unit) {
        context.securityDataStore.edit(block)
    }
}
