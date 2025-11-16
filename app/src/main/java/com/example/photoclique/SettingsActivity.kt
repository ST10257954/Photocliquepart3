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

    // Firebase
    private val auth by lazy { FirebaseAuth.getInstance() }
    private val db by lazy { FirebaseDatabase.getInstance().reference }

    // UI
    private lateinit var tvUserName: TextView
    private lateinit var tvUserEmail: TextView

    // Biometric key name
    private val BIOMETRIC_KEY_NAME = "photoclique_biometric_key"

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_settings)

        tvUserName = findViewById(R.id.tvUserName)
        tvUserEmail = findViewById(R.id.tvUserEmail)

        // Load name + surname + email from Firebase
        loadProfile()

        // Edit profile
        findViewById<Button>(R.id.btnEditProfile)?.setOnClickListener {
            showEditProfileDialog()
        }

        // Biometrics
        val btnBiometrics = findViewById<Button>(R.id.btnBiometrics)
        updateBiometricsButtonText(btnBiometrics)
        btnBiometrics.setOnClickListener {
            onBiometricsClicked(btnBiometrics)
        }

        // Language placeholder
        findViewById<Button>(R.id.btnLanguage).setOnClickListener {
            showComingSoon("Change Language")
        }

        // Support / Privacy / Rate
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

    // ------------------------
    //  PROFILE
    // ------------------------

    private fun loadProfile() {
        val u = auth.currentUser ?: return
        tvUserEmail.text = u.email ?: ""

        db.child("UserAccounts").child(u.uid).get()
            .addOnSuccessListener { snap ->
                val first = snap.child("userName")
                    .getValue(String::class.java)
                    .orEmpty()
                val last = snap.child("userSurname")
                    .getValue(String::class.java)
                    .orEmpty()

                tvUserName.text = listOf(first, last)
                    .filter { it.isNotBlank() }
                    .joinToString(" ")
            }
            .addOnFailureListener {
                tvUserName.text = "User"
            }
    }

    private fun showEditProfileDialog() {
        val u = auth.currentUser ?: run {
            Toast.makeText(this, "Please sign in", Toast.LENGTH_LONG).show()
            return
        }

        val container = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(24, 12, 24, 0)
        }

        val etFirst = EditText(this).apply {
            hint = "First name"
            inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_CAP_WORDS
        }

        val etLast = EditText(this).apply {
            hint = "Surname"
            inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_CAP_WORDS
        }

        val currentName = tvUserName.text.toString()
        val parts = currentName.split(" ")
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
                    Toast.makeText(
                        this,
                        "First name required",
                        Toast.LENGTH_LONG
                    ).show()
                    return@setPositiveButton
                }

                db.child("UserAccounts").child(u.uid)
                    .updateChildren(
                        mapOf(
                            "userName" to first,
                            "userSurname" to last
                        )
                    )
                    .addOnSuccessListener {
                        tvUserName.text = listOf(first, last)
                            .filter { it.isNotBlank() }
                            .joinToString(" ")
                        Toast.makeText(
                            this,
                            "Profile updated",
                            Toast.LENGTH_SHORT
                        ).show()
                    }
                    .addOnFailureListener { e ->
                        Toast.makeText(
                            this,
                            "Update failed: ${e.message}",
                            Toast.LENGTH_LONG
                        ).show()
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
            Photo Clique Privacy Policy (Sample)
            
            • We collect your email address and basic profile information.
            • Photos you upload are stored under your albums and are visible to album members.
            • We never sell your personal data. We use analytics only to improve app performance.
            • You may delete your account and data by contacting support at support@photoclique.co.za.
            • By using this app you consent to this policy.
        """.trimIndent()

        AlertDialog.Builder(this)
            .setTitle("Privacy Policy")
            .setMessage(text)
            .setPositiveButton("Close", null)
            .show()
    }

    private fun signOut() {
        auth.signOut()

        try {
            com.google.android.gms.auth.api.signin.GoogleSignIn.getClient(
                this,
                com.google.android.gms.auth.api.signin.GoogleSignInOptions.Builder(
                    com.google.android.gms.auth.api.signin.GoogleSignInOptions.DEFAULT_SIGN_IN
                ).build()
            ).signOut()
        } catch (_: Exception) {
        }

        Toast.makeText(this, "Signed out", Toast.LENGTH_SHORT).show()
        startActivity(Intent(this, LandingPage::class.java))
        finish()
    }

    // ------------------------
    //  BIOMETRICS
    // ------------------------

    /**
     * Returns true if this user has a password provider (email/password account).
     * If they only have Google (google.com) and no password provider,
     * we treat them as "Google-only".
     */
    private fun userHasPasswordProvider(): Boolean {
        val user = auth.currentUser ?: return false
        return user.providerData.any { it.providerId == EmailAuthProvider.PROVIDER_ID } // "password"
    }

    private fun isGoogleOnlyAccount(): Boolean {
        val user = auth.currentUser ?: return false
        val providers = user.providerData.map { it.providerId }.toSet()
        val hasEmailPassword = providers.contains(EmailAuthProvider.PROVIDER_ID)   // "password"
        val hasGoogle = providers.contains("google.com")
        return hasGoogle && !hasEmailPassword
    }

    private fun updateBiometricsButtonText(button: Button) {
        val email = auth.currentUser?.email
        if (email.isNullOrBlank()) {
            button.text = "Enable biometrics"
            button.isEnabled = false
            return
        }

        // 🔒 Block Google-only accounts from using biometrics
        if (isGoogleOnlyAccount()) {
            button.text = "Biometrics not available for Google sign-in"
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
        val email = auth.currentUser?.email
        if (email.isNullOrBlank()) {
            Toast.makeText(this, "No email for current user", Toast.LENGTH_LONG).show()
            return
        }

        // If somehow clickable, still protect against Google-only
        if (isGoogleOnlyAccount()) {
            Toast.makeText(
                this,
                "Biometric sign-in is only available for email/password accounts.",
                Toast.LENGTH_LONG
            ).show()
            return
        }

        if (BiometricStorage.isConfigured(this, email)) {
            BiometricStorage.clear(this, email)
            Toast.makeText(
                this,
                "Biometric sign-in disabled for $email",
                Toast.LENGTH_SHORT
            ).show()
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
            Toast.makeText(
                this,
                "Biometrics not available or not enrolled on this device",
                Toast.LENGTH_LONG
            ).show()
            return
        }

        // At this point we know it’s an email/password account
        promptVerifyExistingPassword(button, email)
    }

    /**
     * Ask for their current password, reauthenticate, then enroll biometrics.
     */
    private fun promptVerifyExistingPassword(button: Button, email: String) {
        val user = auth.currentUser
        if (user == null || user.email.isNullOrBlank()) {
            Toast.makeText(
                this,
                "User session error. Please sign in again.",
                Toast.LENGTH_LONG
            ).show()
            return
        }

        val passwordInput = EditText(this).apply {
            hint = "Enter your password"
            inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_PASSWORD
        }

        AlertDialog.Builder(this)
            .setTitle("Enable fingerprint sign-in")
            .setMessage("Confirm your password so we can protect it with your fingerprint.")
            .setView(passwordInput)
            .setNegativeButton("Cancel", null)
            .setPositiveButton("Continue") { _, _ ->
                val password = passwordInput.text.toString()
                if (password.isBlank()) {
                    Toast.makeText(
                        this,
                        "Password required",
                        Toast.LENGTH_LONG
                    ).show()
                    return@setPositiveButton
                }

                val credential = EmailAuthProvider.getCredential(email, password)
                user.reauthenticate(credential)
                    .addOnSuccessListener {
                        showBiometricPromptForEnrollment(email, password, button)
                    }
                    .addOnFailureListener { e ->
                        Toast.makeText(
                            this,
                            "Incorrect password: ${e.localizedMessage ?: ""}",
                            Toast.LENGTH_LONG
                        ).show()
                    }
            }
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
                Toast.makeText(
                    this,
                    "Fingerprint sign-in enabled for $email",
                    Toast.LENGTH_LONG
                ).show()
                updateBiometricsButtonText(button)
            } else {
                Toast.makeText(
                    this,
                    "No cipher from biometric result",
                    Toast.LENGTH_LONG
                ).show()
            }
        }

        val promptInfo = BiometricPromptUtils.createPromptInfoForEnrollment(this)
        biometricPrompt.authenticate(promptInfo, cryptoObject)
    }
}
