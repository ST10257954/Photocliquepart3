package com.example.photoclique

import android.content.Context
import android.util.Base64

/**
 * Stores encrypted passwords per email address.
 *
 * Each email gets its own ciphertext + IV entry in SharedPreferences:
 *   cipher_<email>
 *   iv_<email>
 *
 * NOTE: The actual biometric check is done by the OS via BiometricPrompt.
 */
object BiometricStorage {

    private const val PREFS_NAME = "biometric_prefs"

    private fun keyCipher(email: String) = "cipher_" + email.trim().lowercase()
    private fun keyIv(email: String) = "iv_" + email.trim().lowercase()

    fun save(
        context: Context,
        email: String,
        wrapper: CiphertextWrapper
    ) {
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

        val ciphertextBase64 =
            Base64.encodeToString(wrapper.ciphertext, Base64.NO_WRAP)
        val ivBase64 =
            Base64.encodeToString(wrapper.initializationVector, Base64.NO_WRAP)

        prefs.edit()
            .putString(keyCipher(email), ciphertextBase64)
            .putString(keyIv(email), ivBase64)
            .apply()
    }

    fun load(context: Context, email: String): CiphertextWrapper? {
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val ciphertextBase64 = prefs.getString(keyCipher(email), null)
        val ivBase64 = prefs.getString(keyIv(email), null)

        if (ciphertextBase64.isNullOrBlank() || ivBase64.isNullOrBlank()) {
            return null
        }

        val ciphertext = Base64.decode(ciphertextBase64, Base64.NO_WRAP)
        val iv = Base64.decode(ivBase64, Base64.NO_WRAP)

        return CiphertextWrapper(ciphertext, iv)
    }

    fun clear(context: Context, email: String) {
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        prefs.edit()
            .remove(keyCipher(email))
            .remove(keyIv(email))
            .apply()
    }

    fun isConfigured(context: Context, email: String): Boolean {
        return load(context, email) != null
    }
}
