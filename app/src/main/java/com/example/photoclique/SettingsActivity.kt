package com.example.photoclique

import android.content.Intent
import android.os.Bundle
import android.text.InputType
import android.widget.*
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import androidx.biometric.BiometricManager
import androidx.biometric.BiometricPrompt
import com.google.firebase.auth.EmailAuthProvider
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.database.FirebaseDatabase

class SettingsActivity : AppCompatActivity() {

    private val auth by lazy { FirebaseAuth.getInstance() }
    private val db by lazy { FirebaseDatabase.getInstance().reference }

    private lateinit var tvUserName: TextView
    private lateinit var tvUserEmail: TextView

    private val BIOMETRIC_KEY_NAME = "photoclique_biometric_key"

    override fun onCreate(savedInstanceState: Bundle?) {

        // ---------------------------------------------------------
        // LOAD LANGUAGE BEFORE EVERYTHING ELSE (FIXED)
        // ---------------------------------------------------------
        val prefs = getSharedPreferences("app_settings", MODE_PRIVATE)
        val lang = prefs.getString("language", "en") ?: "en"

        val locale = java.util.Locale(lang)
        java.util.Locale.setDefault(locale)

        val config = resources.configuration
        config.setLocale(locale)
        config.setLayoutDirection(locale)     // <-- IMPORTANT FIX
        @Suppress("DEPRECATION")
        resources.updateConfiguration(config, resources.displayMetrics)

        // Continue activity creation
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_settings)

        // UI references
        tvUserName = findViewById(R.id.tvUserName)
        tvUserEmail = findViewById(R.id.tvUserEmail)

        loadProfile()

        // Edit profile
        findViewById<Button>(R.id.btnEditProfile).setOnClickListener {
            showEditProfileDialog()
        }

        // Biometrics
        val btnBiometrics = findViewById<Button>(R.id.btnBiometrics)
        updateBiometricsButtonText(btnBiometrics)
        btnBiometrics.setOnClickListener {
            onBiometricsClicked(btnBiometrics)
        }

        // ---------------------------------------------------------
        // CHANGE LANGUAGE (FIXED RESTART + NO GLITCH)
        // ---------------------------------------------------------
        findViewById<Button>(R.id.btnLanguage).setOnClickListener {

            val languages = arrayOf("English", "Zulu", "Afrikaans")
            val codes = arrayOf("en", "zu", "af")

            AlertDialog.Builder(this)
                .setTitle("Select Language")
                .setItems(languages) { _, which ->

                    val selectedCode = codes[which]

                    prefs.edit().putString("language", selectedCode).apply()

                    // Restart with NO animation
                    val intent = intent
                    finish()
                    startActivity(intent.addFlags(Intent.FLAG_ACTIVITY_NO_ANIMATION))
                    overridePendingTransition(0, 0)
                }
                .show()
        }

        // Support + Privacy + Rate
        findViewById<Button>(R.id.btnSupport).setOnClickListener {
            showSupportDialog()
        }

        findViewById<Button>(R.id.btnPrivacy).setOnClickListener {
            showPrivacyDialog()
        }

        findViewById<Button>(R.id.btnRate).setOnClickListener {
            showComingSoon("Rate us on the App Store")
        }

        // Sign out
        findViewById<Button>(R.id.btnSignOut).setOnClickListener {
            signOut()
        }
    }

    // ============================================================
    // PROFILE
    // ============================================================
    private fun loadProfile() {
        val u = auth.currentUser ?: return
        tvUserEmail.text = u.email ?: ""

        db.child("UserAccounts").child(u.uid).get()
            .addOnSuccessListener { snap ->
                val first = snap.child("userName").getValue(String::class.java).orEmpty()
                val last = snap.child("userSurname").getValue(String::class.java).orEmpty()
                tvUserName.text = "$first $last".trim()
            }
            .addOnFailureListener {
                tvUserName.text = "User"
            }
    }

    private fun showEditProfileDialog() {
        val u = auth.currentUser ?: return

        val container = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(24, 12, 24, 0)
        }

        val etFirst = EditText(this).apply {
            hint = "First name"
        }
        val etLast = EditText(this).apply {
            hint = "Surname"
        }

        val parts = tvUserName.text.split(" ")
        if (parts.isNotEmpty()) etFirst.setText(parts.first())
        if (parts.size > 1) etLast.setText(parts.drop(1).joinToString(" "))

        container.addView(etFirst)
        container.addView(etLast)

        AlertDialog.Builder(this)
            .setTitle("Edit profile")
            .setView(container)
            .setNegativeButton("Cancel", null)
            .setPositiveButton("Save") { _, _ ->
                val first = etFirst.text.toString().trim()
                val last = etLast.text.toString().trim()

                if (first.isEmpty()) {
                    Toast.makeText(this, "First name required", Toast.LENGTH_LONG).show()
                    return@setPositiveButton
                }

                db.child("UserAccounts").child(u.uid)
                    .updateChildren(
                        mapOf("userName" to first, "userSurname" to last)
                    )
                    .addOnSuccessListener {
                        tvUserName.text = "$first $last".trim()
                        Toast.makeText(this, "Profile updated", Toast.LENGTH_SHORT).show()
                    }
            }
            .show()
    }

    private fun showComingSoon(feature: String) {
        AlertDialog.Builder(this)
            .setTitle(feature)
            .setMessage("Feature coming soon")
            .setPositiveButton("OK", null)
            .show()
    }

    private fun showSupportDialog() {
        AlertDialog.Builder(this)
            .setTitle("Support Center")
            .setMessage("www.photoclique.co.za")
            .setPositiveButton("OK", null)
            .show()
    }

    private fun showPrivacyDialog() {
        val text = """
            Photo Clique Privacy Policy
            • We collect your email
            • Photos stored under your album
            • We never sell your data
            • Contact support to delete your account
        """.trimIndent()

        AlertDialog.Builder(this)
            .setTitle("Privacy Policy")
            .setMessage(text)
            .setPositiveButton("Close", null)
            .show()
    }

    private fun signOut() {
        auth.signOut()
        startActivity(Intent(this, LandingPage::class.java))
        finish()
    }

    // ============================================================
    // BIOMETRICS
    // ============================================================
    private fun isGoogleOnlyAccount(): Boolean {
        val user = auth.currentUser ?: return false
        val providers = user.providerData.map { it.providerId }.toSet()
        return providers.contains("google.com") &&
                !providers.contains(EmailAuthProvider.PROVIDER_ID)
    }

    private fun updateBiometricsButtonText(button: Button) {
        val email = auth.currentUser?.email
        if (email.isNullOrBlank()) {
            button.text = "Enable biometrics"
            button.isEnabled = false
            return
        }

        if (isGoogleOnlyAccount()) {
            button.text = "Biometrics not available for Google accounts"
            button.isEnabled = false
            return
        }

        if (BiometricStorage.isConfigured(this, email)) {
            button.text = "Disable biometrics for $email"
        } else {
            button.text = "Enable biometrics for $email"
        }
    }

    private fun onBiometricsClicked(button: Button) {
        val email = auth.currentUser?.email ?: return

        if (isGoogleOnlyAccount()) {
            Toast.makeText(this, "Only for email/password accounts", Toast.LENGTH_LONG).show()
            return
        }

        if (BiometricStorage.isConfigured(this, email)) {
            BiometricStorage.clear(this, email)
            updateBiometricsButtonText(button)
        } else {
            startEnableBiometricsFlow(button, email)
        }
    }

    private fun canAuthenticateWithBiometrics(): Boolean {
        val biometricManager = BiometricManager.from(this)
        val authenticators =
            BiometricManager.Authenticators.BIOMETRIC_STRONG or
                    BiometricManager.Authenticators.DEVICE_CREDENTIAL

        return biometricManager.canAuthenticate(authenticators) ==
                BiometricManager.BIOMETRIC_SUCCESS
    }

    private fun startEnableBiometricsFlow(button: Button, email: String) {
        if (!canAuthenticateWithBiometrics()) {
            Toast.makeText(this, "Biometrics not available", Toast.LENGTH_LONG).show()
            return
        }
        promptVerifyExistingPassword(button, email)
    }

    private fun promptVerifyExistingPassword(button: Button, email: String) {
        val user = auth.currentUser ?: return

        val passwordInput = EditText(this).apply {
            hint = "Enter your password"
        }

        AlertDialog.Builder(this)
            .setTitle("Enable fingerprint login")
            .setView(passwordInput)
            .setPositiveButton("Continue") { _, _ ->
                val password = passwordInput.text.toString()
                if (password.isBlank()) return@setPositiveButton

                val credential = EmailAuthProvider.getCredential(email, password)
                user.reauthenticate(credential)
                    .addOnSuccessListener {
                        showBiometricPromptForEnrollment(email, password, button)
                    }
            }
            .setNegativeButton("Cancel", null)
            .show()
    }

    private fun showBiometricPromptForEnrollment(
        email: String,
        password: String,
        button: Button
    ) {
        val cipher =
            BiometricCryptographyManager.getCipherForEncryption(BIOMETRIC_KEY_NAME)
        val cryptoObject = BiometricPrompt.CryptoObject(cipher)

        val biometricPrompt = BiometricPromptUtils.createBiometricPrompt(
            activity = this
        ) { result ->
            val authCipher = result.cryptoObject?.cipher
            if (authCipher != null) {
                val wrapper =
                    BiometricCryptographyManager.encryptData(password, authCipher)
                BiometricStorage.save(this, email, wrapper)
                updateBiometricsButtonText(button)
            }
        }

        val promptInfo = BiometricPromptUtils.createPromptInfoForEnrollment(this)
        biometricPrompt.authenticate(promptInfo, cryptoObject)
    }
}
