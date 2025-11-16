package com.example.photoclique

import androidx.appcompat.app.AppCompatActivity
import androidx.biometric.BiometricPrompt
import androidx.core.content.ContextCompat

/**
 * Shared helpers to create BiometricPrompt & PromptInfo, similar to the codelab.
 */
object BiometricPromptUtils {

    fun createBiometricPrompt(
        activity: AppCompatActivity,
        onSuccess: (BiometricPrompt.AuthenticationResult) -> Unit
    ): BiometricPrompt {
        val executor = ContextCompat.getMainExecutor(activity)

        val callback = object : BiometricPrompt.AuthenticationCallback() {
            override fun onAuthenticationSucceeded(result: BiometricPrompt.AuthenticationResult) {
                super.onAuthenticationSucceeded(result)
                onSuccess(result)
            }
            // You can add logging for error / failed if you want
        }

        return BiometricPrompt(activity, executor, callback)
    }

    fun createPromptInfoForEnrollment(activity: AppCompatActivity): BiometricPrompt.PromptInfo {
        return BiometricPrompt.PromptInfo.Builder()
            .setTitle("Confirm fingerprint")
            .setSubtitle("Use your fingerprint to enable quick sign-in")
            .setNegativeButtonText("Cancel")
            .build()
    }

    fun createPromptInfoForLogin(activity: AppCompatActivity): BiometricPrompt.PromptInfo {
        return BiometricPrompt.PromptInfo.Builder()
            .setTitle("Sign in with fingerprint")
            .setSubtitle("Use your fingerprint to sign in")
            .setNegativeButtonText("Use password instead")
            .build()
    }
}
