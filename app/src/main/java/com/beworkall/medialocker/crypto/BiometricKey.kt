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
 * Fingerprint unlock, done the only honest way.
 *
 * A fingerprint is not a secret you can derive a key from, so we do not pretend to.
 * Instead the master key is sealed a second time under a Keystore key that the
 * hardware refuses to use until a biometric has been verified. The check happens in
 * the secure element, not in our code, so there is no boolean anywhere in this app
 * that an attacker could flip to skip it.
 *
 * Enrolling a new fingerprint invalidates the key on purpose: someone who adds their
 * own finger to a seized phone gets nothing, and the owner falls back to the password.
 */
object BiometricKey {

    private const val ANDROID_KEYSTORE = "AndroidKeyStore"
    private const val ALIAS = "medialocker.biometric.v1"
    private const val TRANSFORM = "AES/GCM/NoPadding"
    private const val TAG_BITS = 128

    private fun keystore(): KeyStore =
        KeyStore.getInstance(ANDROID_KEYSTORE).apply { load(null) }

    fun exists(): Boolean = runCatching { keystore().containsAlias(ALIAS) }.getOrDefault(false)

    fun drop() {
        runCatching { keystore().deleteEntry(ALIAS) }
    }

    private fun create(): SecretKey {
        val generator = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, ANDROID_KEYSTORE)
        val builder = KeyGenParameterSpec.Builder(
            ALIAS,
            KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT
        )
            .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
            .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
            .setKeySize(256)
            .setUserAuthenticationRequired(true)
            .setRandomizedEncryptionRequired(true)

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) {
            builder.setInvalidatedByBiometricEnrollment(true)
        }
        generator.init(builder.build())
        return generator.generateKey()
    }

    private fun key(): SecretKey {
        val ks = keystore()
        (ks.getEntry(ALIAS, null) as? KeyStore.SecretKeyEntry)?.let { return it.secretKey }
        return create()
    }

    /** Cipher to hand to BiometricPrompt when turning the feature on. */
    fun encryptCipher(): Cipher {
        drop()   // always a fresh key, so re-enrolling cannot reuse an old envelope
        return Cipher.getInstance(TRANSFORM).apply { init(Cipher.ENCRYPT_MODE, create()) }
    }

    /** Cipher to hand to BiometricPrompt when unlocking. Throws if the key was invalidated. */
    fun decryptCipher(envelope: String): Cipher {
        val raw = Base64.decode(envelope, Base64.NO_WRAP)
        val iv = raw.copyOfRange(0, 12)
        return Cipher.getInstance(TRANSFORM).apply {
            init(Cipher.DECRYPT_MODE, key(), GCMParameterSpec(TAG_BITS, iv))
        }
    }

    /** Called after the prompt succeeds, with the cipher the hardware just authorised. */
    fun seal(cipher: Cipher, master: ByteArray): String {
        val sealed = cipher.doFinal(master)
        return Base64.encodeToString(cipher.iv + sealed, Base64.NO_WRAP)
    }

    fun open(cipher: Cipher, envelope: String): ByteArray {
        val raw = Base64.decode(envelope, Base64.NO_WRAP)
        return cipher.doFinal(raw.copyOfRange(12, raw.size))
    }
}
