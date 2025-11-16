package com.example.photoclique

import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import java.nio.charset.Charset
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

/**
 * Wraps AES/GCM encryption/decryption using a key stored in Android Keystore
 * and protected by biometric authentication.
 */
data class CiphertextWrapper(
    val ciphertext: ByteArray,
    val initializationVector: ByteArray
)

object BiometricCryptographyManager {

    private const val ANDROID_KEYSTORE = "AndroidKeyStore"
    private const val TRANSFORMATION = "AES/GCM/NoPadding"
    private const val KEY_SIZE = 256

    fun getCipherForEncryption(keyName: String): Cipher {
        val cipher = Cipher.getInstance(TRANSFORMATION)
        val secretKey = getOrCreateSecretKey(keyName)
        cipher.init(Cipher.ENCRYPT_MODE, secretKey)
        return cipher
    }

    fun getCipherForDecryption(keyName: String, initializationVector: ByteArray): Cipher {
        val cipher = Cipher.getInstance(TRANSFORMATION)
        val secretKey = getOrCreateSecretKey(keyName)
        val spec = GCMParameterSpec(128, initializationVector)
        cipher.init(Cipher.DECRYPT_MODE, secretKey, spec)
        return cipher
    }

    fun encryptData(plaintext: String, cipher: Cipher): CiphertextWrapper {
        val bytes = plaintext.toByteArray(Charset.forName("UTF-8"))
        val ciphertext = cipher.doFinal(bytes)
        return CiphertextWrapper(ciphertext, cipher.iv)
    }

    fun decryptData(wrapper: CiphertextWrapper, cipher: Cipher): String {
        val plaintext = cipher.doFinal(wrapper.ciphertext)
        return String(plaintext, Charset.forName("UTF-8"))
    }

    private fun getOrCreateSecretKey(keyName: String): SecretKey {
        val keyStore = KeyStore.getInstance(ANDROID_KEYSTORE).apply {
            load(null)
        }

        // Reuse existing key if it exists
        (keyStore.getKey(keyName, null) as? SecretKey)?.let { return it }

        // Otherwise create a new key
        val params = KeyGenParameterSpec.Builder(
            keyName,
            KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT
        ).apply {
            setBlockModes(KeyProperties.BLOCK_MODE_GCM)
            setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
            setKeySize(KEY_SIZE)
            // Key can only be used after user authentication (biometrics / device credential)
            setUserAuthenticationRequired(true)
        }.build()

        val keyGenerator = KeyGenerator.getInstance(
            KeyProperties.KEY_ALGORITHM_AES,
            ANDROID_KEYSTORE
        )
        keyGenerator.init(params)
        return keyGenerator.generateKey()
    }
}
