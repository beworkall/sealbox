package com.beworkall.medialocker.crypto

import java.security.SecureRandom
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.PBEKeySpec

/**
 * Turns a human secret into a 256-bit key.
 *
 * PBKDF2-HMAC-SHA512 at 210k iterations (OWASP 2023 floor). It is deliberately slow:
 * on a modern phone one guess costs ~200-400ms, so an offline dictionary run against a
 * stolen container is measured in years, not minutes.
 *
 * If you want to go further, swap this for Argon2id (com.lambdapioneer.argon2kt) —
 * it is memory-hard, which also defeats GPU rigs. Everything else in the app is
 * written against the Kdf interface so the swap is a one-file change.
 */
object Kdf {

    const val ITERATIONS = 210_000
    const val SALT_LEN = 16
    private const val KEY_BITS = 256

    private val rng = SecureRandom()

    fun newSalt(): ByteArray = ByteArray(SALT_LEN).also { rng.nextBytes(it) }

    fun newKey(): ByteArray = ByteArray(32).also { rng.nextBytes(it) }

    fun derive(secret: CharArray, salt: ByteArray, iterations: Int = ITERATIONS): ByteArray {
        val spec = PBEKeySpec(secret, salt, iterations, KEY_BITS)
        try {
            val factory = SecretKeyFactory.getInstance("PBKDF2WithHmacSHA512")
            return factory.generateSecret(spec).encoded
        } finally {
            spec.clearPassword()
        }
    }

    /** Constant-time compare. Never use Arrays.equals on secrets. */
    fun constantTimeEquals(a: ByteArray, b: ByteArray): Boolean {
        if (a.size != b.size) return false
        var diff = 0
        for (i in a.indices) diff = diff or (a[i].toInt() xor b[i].toInt())
        return diff == 0
    }
}
