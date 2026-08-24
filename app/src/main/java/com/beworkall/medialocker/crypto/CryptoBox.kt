package com.beworkall.medialocker.crypto

import android.util.Base64
import java.security.SecureRandom
import javax.crypto.Cipher
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.SecretKeySpec

/** Small-blob AES-256-GCM. Used for filenames, MIME types, notes — every metadata field. */
object CryptoBox {

    private const val TAG_BITS = 128
    private val rng = SecureRandom()

    fun seal(plain: ByteArray, key: ByteArray): ByteArray {
        val iv = ByteArray(12).also { rng.nextBytes(it) }
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.ENCRYPT_MODE, SecretKeySpec(key, "AES"), GCMParameterSpec(TAG_BITS, iv))
        return iv + cipher.doFinal(plain)
    }

    fun open(sealed: ByteArray, key: ByteArray): ByteArray {
        val iv = sealed.copyOfRange(0, 12)
        val body = sealed.copyOfRange(12, sealed.size)
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.DECRYPT_MODE, SecretKeySpec(key, "AES"), GCMParameterSpec(TAG_BITS, iv))
        return cipher.doFinal(body)
    }

    fun sealText(plain: String, key: ByteArray): String =
        Base64.encodeToString(seal(plain.toByteArray(Charsets.UTF_8), key), Base64.NO_WRAP)

    fun openText(sealed: String, key: ByteArray): String =
        String(open(Base64.decode(sealed, Base64.NO_WRAP), key), Charsets.UTF_8)

    fun encode(b: ByteArray): String = Base64.encodeToString(b, Base64.NO_WRAP)
    fun decode(s: String): ByteArray = Base64.decode(s, Base64.NO_WRAP)
}
