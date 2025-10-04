package com.example.photoclique

import android.content.Intent
import android.os.Bundle
import android.util.Patterns
import android.widget.Button
import android.widget.EditText
import android.widget.Toast
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity
import com.google.android.gms.auth.api.signin.GoogleSignIn
import com.google.android.gms.auth.api.signin.GoogleSignInClient
import com.google.android.gms.auth.api.signin.GoogleSignInOptions
import com.google.android.gms.common.api.ApiException
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.FirebaseAuthException
import com.google.firebase.auth.FirebaseAuthInvalidCredentialsException
import com.google.firebase.auth.FirebaseAuthInvalidUserException
import com.google.firebase.auth.GoogleAuthProvider
import com.google.firebase.database.FirebaseDatabase

class SignInActivity : AppCompatActivity() {

    private lateinit var auth: FirebaseAuth
    private lateinit var gClient: GoogleSignInClient

    // Launcher for Google sign-in intent
    private val googleLauncher = registerForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) { result ->
        val task = GoogleSignIn.getSignedInAccountFromIntent(result.data)
        try {
            val account = task.getResult(ApiException::class.java)
            if (account == null || account.idToken.isNullOrEmpty()) {
                Toast.makeText(this, "No ID token. Check SHA-1 & google-services.json", Toast.LENGTH_LONG).show()
                return@registerForActivityResult
            }
            firebaseAuthWithGoogle(account.idToken!!)
        } catch (e: ApiException) {
            val code = e.statusCode
            Toast.makeText(this, "Google sign-in failed: code=$code", Toast.LENGTH_LONG).show()
            when (code) {
                7    -> Toast.makeText(this, "NETWORK_ERROR: check internet.", Toast.LENGTH_SHORT).show()
                10   -> Toast.makeText(this, "DEVELOPER_ERROR: SHA-1 / client ID mismatch.", Toast.LENGTH_SHORT).show()
                12500-> Toast.makeText(this, "Sign in failed (client config).", Toast.LENGTH_SHORT).show()
                12501-> Toast.makeText(this, "Canceled by user.", Toast.LENGTH_SHORT).show()
                12502-> Toast.makeText(this, "Sign-in already in progress.", Toast.LENGTH_SHORT).show()
            }
        } catch (e: Exception) {
            Toast.makeText(this, "Google sign-in failed: ${e.message}", Toast.LENGTH_LONG).show()
        }
    }

    // ---- NEW: central check to enforce presence in RTDB ----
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
                    // Block: not registered in your DB
                    FirebaseAuth.getInstance().signOut()
                    gClient.signOut()
                    Toast.makeText(
                        this,
                        "You do not have an account. Please create an account first.",
                        Toast.LENGTH_LONG
                    ).show()
                    // Optionally navigate:
                    // startActivity(Intent(this, CreateAccount::class.java))
                }
            }
            .addOnFailureListener { e ->
                // Fail closed
                FirebaseAuth.getInstance().signOut()
                gClient.signOut()
                Toast.makeText(this, "Sign-in check failed: ${e.message}", Toast.LENGTH_LONG).show()
            }
    }

    private fun firebaseAuthWithGoogle(idToken: String) {
        val credential = GoogleAuthProvider.getCredential(idToken, null)
        FirebaseAuth.getInstance().signInWithCredential(credential)
            .addOnSuccessListener {
                // IMPORTANT: do NOT create/update UserAccounts here.
                // Only allow if it already exists.
                verifyProfileOrBlock()
            }
            .addOnFailureListener { e ->
                Toast.makeText(this, "Google sign-in failed: ${e.message}", Toast.LENGTH_LONG).show()
            }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_sign_in)

        auth = FirebaseAuth.getInstance()

        // 1) Configure Google Sign-In
        val gso = GoogleSignInOptions.Builder(GoogleSignInOptions.DEFAULT_SIGN_IN)
            .requestIdToken(getString(R.string.default_web_client_id)) // from google-services.json
            .requestEmail()
            .build()
        gClient = GoogleSignIn.getClient(this, gso)

        // Email/password flow (unchanged UI; now also verifies DB presence)
        val etEmail = findViewById<EditText>(R.id.etEmail)
        val etPassword = findViewById<EditText>(R.id.etPassword)
        val btnSignIn = findViewById<Button>(R.id.btnSignIn)
        btnSignIn.setOnClickListener {
            val email = etEmail.text.toString().trim()
            val pass  = etPassword.text.toString().trim()

            if (!Patterns.EMAIL_ADDRESS.matcher(email).matches()) {
                etEmail.error = "Invalid email"; etEmail.requestFocus(); return@setOnClickListener
            }
            if (pass.isEmpty()) { etPassword.error = "Required"; etPassword.requestFocus(); return@setOnClickListener }

            btnSignIn.isEnabled = false
            auth.signInWithEmailAndPassword(email, pass)
                .addOnSuccessListener {
                    // After Firebase Auth OK, also enforce presence in RTDB
                    verifyProfileOrBlock {
                        Toast.makeText(this, "Signed in ✅", Toast.LENGTH_SHORT).show()
                        goHome()
                    }
                }
                .addOnFailureListener { e ->
                    btnSignIn.isEnabled = true
                    val msg = when (e) {
                        is FirebaseAuthInvalidUserException -> "No account found for that email."
                        is FirebaseAuthInvalidCredentialsException -> "Invalid email or password."
                        is FirebaseAuthException -> "Auth error: ${e.errorCode}"
                        else -> e.message ?: "Sign in failed."
                    }
                    Toast.makeText(this, msg, Toast.LENGTH_LONG).show()
                }
        }

        // 2) Google button
        val btnGoogle = findViewById<Button>(R.id.btnGoogle)
        btnGoogle.setOnClickListener {
            // Sign out cached account so user can choose if multiple accounts exist (optional)
            gClient.signOut().addOnCompleteListener {
                googleLauncher.launch(gClient.signInIntent)
            }
        }
    }

    private fun goHome() {
        startActivity(Intent(this, HomePage::class.java))
        finish()
    }
}
