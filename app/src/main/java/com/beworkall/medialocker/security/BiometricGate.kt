package com.beworkall.medialocker.security

import android.content.Context
import androidx.biometric.BiometricManager
import androidx.biometric.BiometricPrompt
import androidx.core.content.ContextCompat
import androidx.fragment.app.FragmentActivity
import com.beworkall.medialocker.crypto.BiometricKey
import javax.crypto.Cipher

/**
 * Thin wrapper over BiometricPrompt that always carries a CryptoObject.
 *
 * A prompt without a CryptoObject only returns "the user authenticated" — a boolean,
 * and booleans can be patched. With one, the hardware hands back a cipher that is
 * useless unless the check really passed. Never call this without the cipher.
 */
object BiometricGate {

    private const val AUTHENTICATORS = BiometricManager.Authenticators.BIOMETRIC_STRONG

    fun available(context: Context): Boolean =
        BiometricManager.from(context).canAuthenticate(AUTHENTICATORS) ==
            BiometricManager.BIOMETRIC_SUCCESS

    fun statusMessage(context: Context): String =
        when (BiometricManager.from(context).canAuthenticate(AUTHENTICATORS)) {
            BiometricManager.BIOMETRIC_SUCCESS -> "Ready"
            BiometricManager.BIOMETRIC_ERROR_NO_HARDWARE -> "This phone has no fingerprint sensor"
            BiometricManager.BIOMETRIC_ERROR_HW_UNAVAILABLE -> "The sensor is busy right now"
            BiometricManager.BIOMETRIC_ERROR_NONE_ENROLLED -> "Add a fingerprint in phone settings first"
            else -> "Not available on this device"
        }

    fun prompt(
        activity: FragmentActivity,
        title: String,
        subtitle: String,
        cipher: Cipher,
        onSuccess: (Cipher) -> Unit,
        onFailure: (String) -> Unit
    ) {
        val executor = ContextCompat.getMainExecutor(activity)
        val prompt = BiometricPrompt(
            activity,
            executor,
            object : BiometricPrompt.AuthenticationCallback() {
                override fun onAuthenticationSucceeded(result: BiometricPrompt.AuthenticationResult) {
                    val authorised = result.cryptoObject?.cipher
                    if (authorised == null) onFailure("The sensor returned nothing usable")
                    else onSuccess(authorised)
                }

                override fun onAuthenticationError(code: Int, message: CharSequence) {
                    onFailure(message.toString())
                }
            }
        )

        val info = BiometricPrompt.PromptInfo.Builder()
            .setTitle(title)
            .setSubtitle(subtitle)
            .setNegativeButtonText("Use password")
            .setAllowedAuthenticators(AUTHENTICATORS)
            .setConfirmationRequired(false)
            .build()

        runCatching {
            prompt.authenticate(info, BiometricPrompt.CryptoObject(cipher))
        }.onFailure { onFailure(it.message ?: "Could not start the sensor") }
    }

    fun invalidate() = BiometricKey.drop()
}
