package com.example.photoclique

import android.content.Intent
import android.os.Bundle
import android.view.View
import android.widget.*
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity
import androidx.biometric.BiometricPrompt
import com.google.android.gms.auth.api.signin.GoogleSignIn
import com.google.android.gms.auth.api.signin.GoogleSignInClient
import com.google.android.gms.auth.api.signin.GoogleSignInOptions
import com.google.android.gms.common.api.ApiException
import com.google.firebase.auth.*
import com.google.firebase.database.FirebaseDatabase

class SignInActivity : AppCompatActivity() {

    private lateinit var auth: FirebaseAuth
    private lateinit var gClient: GoogleSignInClient

    private lateinit var etEmail: EditText
    private lateinit var etPassword: EditText
    private lateinit var btnSignIn: Button
    private lateinit var btnFingerprintSignIn: Button
    private lateinit var progressBar: ProgressBar

    private val BIOMETRIC_KEY_NAME = "photoclique_biometric_key"

    // --- Google Sign-In launcher (from old code) ---
    private val googleLauncher = registerForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) { result ->
        val task = GoogleSignIn.getSignedInAccountFromIntent(result.data)
        try {
            val account = task.getResult(ApiException::class.java)
            if (account == null || account.idToken.isNullOrEmpty()) {
                Toast.makeText(
                    this,
                    "No ID token. Check SHA-1 & google-services.json",
                    Toast.LENGTH_LONG
                ).show()
                return@registerForActivityResult
            }
            // Authenticate with Firebase using the retrieved ID token
            firebaseAuthWithGoogle(account.idToken!!)
        } catch (e: ApiException) {
            val code = e.statusCode
            Toast.makeText(
                this,
                "Google sign-in failed: code=$code",
                Toast.LENGTH_LONG
            ).show()
            when (code) {
                7 -> Toast.makeText(
                    this,
                    "NETWORK_ERROR: check internet.",
                    Toast.LENGTH_SHORT
                ).show()

                10 -> Toast.makeText(
                    this,
                    "DEVELOPER_ERROR: SHA-1 / client ID mismatch.",
                    Toast.LENGTH_SHORT
                ).show()

                12500 -> Toast.makeText(
                    this,
                    "Sign in failed (client config).",
                    Toast.LENGTH_SHORT
                ).show()

                12501 -> Toast.makeText(
                    this,
                    "Canceled by user.",
                    Toast.LENGTH_SHORT
                ).show()

                12502 -> Toast.makeText(
                    this,
                    "Sign-in already in progress.",
                    Toast.LENGTH_SHORT
                ).show()
            }
        } catch (e: Exception) {
            Toast.makeText(
                this,
                "Google sign-in failed: ${e.message}",
                Toast.LENGTH_LONG
            ).show()
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_sign_in)

        auth = FirebaseAuth.getInstance()

        // --- Configure Google Sign-In (from old code) ---
        val gso = GoogleSignInOptions.Builder(GoogleSignInOptions.DEFAULT_SIGN_IN)
            .requestIdToken(getString(R.string.default_web_client_id))
            .requestEmail()
            .build()
        gClient = GoogleSignIn.getClient(this, gso)

        etEmail = findViewById(R.id.etEmail)
        etPassword = findViewById(R.id.etPassword)
        btnSignIn = findViewById(R.id.btnSignIn)
        btnFingerprintSignIn = findViewById(R.id.btnFingerprintSignIn)
        progressBar = findViewById(R.id.progressBar)

        // Normal email/password sign in
        btnSignIn.setOnClickListener {
            signInWithEmailPassword()
        }

        // Go to create account
        findViewById<TextView>(R.id.tvCreateAccount).setOnClickListener {
            startActivity(Intent(this, CreateAccount::class.java))
        }

        // Forgot password
        findViewById<TextView>(R.id.tvForgotPassword)?.setOnClickListener {
            val email = etEmail.text.toString().trim()
            if (email.isEmpty()) {
                Toast.makeText(this, "Enter email first", Toast.LENGTH_SHORT).show()
            } else {
                auth.sendPasswordResetEmail(email)
                    .addOnCompleteListener { task ->
                        if (task.isSuccessful) {
                            Toast.makeText(
                                this,
                                "Password reset email sent",
                                Toast.LENGTH_LONG
                            ).show()
                        } else {
                            Toast.makeText(
                                this,
                                "Failed: ${task.exception?.localizedMessage}",
                                Toast.LENGTH_LONG
                            ).show()
                        }
                    }
            }
        }

        // --- Google Sign-In Button (from old code) ---
        val btnGoogle = findViewById<Button>(R.id.btnGoogle)
        btnGoogle.setOnClickListener {
            // Optional: sign out cached account so user can choose each time
            gClient.signOut().addOnCompleteListener {
                googleLauncher.launch(gClient.signInIntent)
            }
        }

        // Fingerprint sign in – require email typed & matching stored biometric entry
        btnFingerprintSignIn.setOnClickListener {
            startBiometricLogin()
        }
    }

    // Collect from EditTexts & validate
    private fun signInWithEmailPassword() {
        val email = etEmail.text.toString().trim()
        val password = etPassword.text.toString().trim()

        if (email.isEmpty()) {
            etEmail.error = "Email required"
            etEmail.requestFocus()
            return
        }
        if (password.isEmpty()) {
            etPassword.error = "Password required"
            etPassword.requestFocus()
            return
        }

        signInWithCredentials(email, password)
    }

    // Shared sign-in logic used by normal + biometric flows
    private fun signInWithCredentials(email: String, password: String) {
        progressBar.visibility = View.VISIBLE
        btnSignIn.isEnabled = false
        btnFingerprintSignIn.isEnabled = false

        auth.signInWithEmailAndPassword(email, password)
            .addOnCompleteListener { task ->
                progressBar.visibility = View.GONE
                btnSignIn.isEnabled = true
                btnFingerprintSignIn.isEnabled = true

                if (task.isSuccessful) {
                    // After successful sign-in, verify user exists in UserAccounts
                    verifyProfileOrBlock {
                        Toast.makeText(this, "Signed in ✅", Toast.LENGTH_SHORT).show()
                        goHome()
                    }
                } else {
                    Toast.makeText(
                        this,
                        task.exception?.localizedMessage ?: "Sign-in failed",
                        Toast.LENGTH_LONG
                    ).show()
                }
            }
    }

    private fun startBiometricLogin() {
        val typedEmail = etEmail.text.toString().trim()

        // Require email to be typed
        if (typedEmail.isEmpty()) {
            Toast.makeText(
                this,
                "Enter the email linked to your fingerprint first.",
                Toast.LENGTH_LONG
            ).show()
            return
        }

        // Load the encrypted password for THIS email
        val wrapper = BiometricStorage.load(this, typedEmail)
        if (wrapper == null) {
            Toast.makeText(
                this,
                "No fingerprint login configured for $typedEmail. Enable it in Settings.",
                Toast.LENGTH_LONG
            ).show()
            return
        }

        // Prepare cipher for decryption using the stored IV
        val cipher = BiometricCryptographyManager.getCipherForDecryption(
            BIOMETRIC_KEY_NAME,
            wrapper.initializationVector
        )
        val cryptoObject = BiometricPrompt.CryptoObject(cipher)

        val biometricPrompt = BiometricPromptUtils.createBiometricPrompt(
            activity = this
        ) { result ->
            val authCipher = result.cryptoObject?.cipher
            if (authCipher != null) {
                val password =
                    BiometricCryptographyManager.decryptData(wrapper, authCipher)

                // Use typed email + decrypted password
                signInWithCredentials(typedEmail, password)
            } else {
                Toast.makeText(
                    this,
                    "No cipher from biometric result",
                    Toast.LENGTH_LONG
                ).show()
            }
        }

        val promptInfo = BiometricPromptUtils.createPromptInfoForLogin(this)
        biometricPrompt.authenticate(promptInfo, cryptoObject)
    }

    // ---------- GOOGLE SIGN-IN HELPERS (from old code) ----------

    /**
     * Verifies that the signed-in Firebase user also exists in the Realtime Database
     * under UserAccounts/<uid>. If not, sign out and block access.
     */
    private fun verifyProfileOrBlock(onAllowed: () -> Unit = { goHome() }) {
        val user = FirebaseAuth.getInstance().currentUser
        val uid = user?.uid
        if (uid.isNullOrEmpty()) {
            Toast.makeText(this, "Auth error: missing user.", Toast.LENGTH_LONG).show()
            return
        }

        FirebaseDatabase.getInstance()
            .getReference("UserAccounts")
            .child(uid)
            .get()
            .addOnSuccessListener { snap ->
                if (snap.exists()) {
                    onAllowed()
                } else {
                    FirebaseAuth.getInstance().signOut()
                    gClient.signOut()
                    Toast.makeText(
                        this,
                        "You do not have an account. Please create an account first.",
                        Toast.LENGTH_LONG
                    ).show()
                }
            }
            .addOnFailureListener { e ->
                FirebaseAuth.getInstance().signOut()
                gClient.signOut()
                Toast.makeText(
                    this,
                    "Sign-in check failed: ${e.message}",
                    Toast.LENGTH_LONG
                ).show()
            }
    }

    /**
     * Authenticates the Google user with Firebase using the provided ID token
     * and then checks the Realtime Database profile.
     */
    private fun firebaseAuthWithGoogle(idToken: String) {
        val credential = GoogleAuthProvider.getCredential(idToken, null)
        FirebaseAuth.getInstance().signInWithCredential(credential)
            .addOnSuccessListener {
                verifyProfileOrBlock()
            }
            .addOnFailureListener { e ->
                Toast.makeText(
                    this,
                    "Google sign-in failed: ${e.message}",
                    Toast.LENGTH_LONG
                ).show()
            }
    }

    /**
     * Navigates to the HomePage activity and closes the sign-in screen.
     */
    private fun goHome() {
        startActivity(Intent(this, HomePage::class.java))
        finish()
    }
}
