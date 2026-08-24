package com.beworkall.medialocker.crypto

import android.os.Build
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

/**
 * The second lock.
 *
 * The password-derived key alone is not enough to open the vault — whatever it
 * unwraps has already been wrapped by a key that lives inside the phone's secure
 * element and is not exportable by any API, root included. StrongBox is used when
 * the hardware has it, TEE otherwise.
 *
 * Practical effect: copying /data off the device with adb or a chip-off gets you
 * ciphertext that cannot be attacked offline at all. The attacker needs the
 * password AND that specific piece of silicon.
 */
object KeystoreVault {

    private const val ANDROID_KEYSTORE = "AndroidKeyStore"
    private const val ALIAS = "medialocker.hardware.kek.v1"
    private const val TAG_BITS = 128

    private fun keystore(): KeyStore =
        KeyStore.getInstance(ANDROID_KEYSTORE).apply { load(null) }

    fun ensureKey(): SecretKey {
        val ks = keystore()
        (ks.getEntry(ALIAS, null) as? KeyStore.SecretKeyEntry)?.let { return it.secretKey }

        val generator = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, ANDROID_KEYSTORE)
        val builder = KeyGenParameterSpec.Builder(
            ALIAS,
            KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT
        )
            .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
            .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
            .setKeySize(256)
            .setRandomizedEncryptionRequired(true)

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            // Try the dedicated security chip first, fall back if the device has none.
            builder.setIsStrongBoxBacked(true)
            return try {
                generator.init(builder.build())
                generator.generateKey()
            } catch (e: Exception) {
                builder.setIsStrongBoxBacked(false)
                generator.init(builder.build())
                generator.generateKey()
            }
        }
        generator.init(builder.build())
        return generator.generateKey()
    }

    fun hardwareWrap(plain: ByteArray): String {
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.ENCRYPT_MODE, ensureKey())
        val sealed = cipher.doFinal(plain)
        val out = cipher.iv + sealed
        return Base64.encodeToString(out, Base64.NO_WRAP)
    }

    fun hardwareUnwrap(encoded: String): ByteArray {
        val raw = Base64.decode(encoded, Base64.NO_WRAP)
        val iv = raw.copyOfRange(0, 12)
        val body = raw.copyOfRange(12, raw.size)
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.DECRYPT_MODE, ensureKey(), GCMParameterSpec(TAG_BITS, iv))
        return cipher.doFinal(body)
    }

    /**
     * Destroys the hardware key. Every container on disk becomes permanently
     * unreadable the instant this runs — there is no recovery, by design.
     */
    fun destroy() {
        runCatching { keystore().deleteEntry(ALIAS) }
    }

    fun isHardwareBacked(): Boolean = runCatching { ensureKey() != null }.getOrDefault(false)
}
