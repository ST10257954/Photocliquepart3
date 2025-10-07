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
import com.google.firebase.auth.*
import com.google.firebase.database.FirebaseDatabase

/**
 * SignInActivity
 *
 * This activity allows users to sign in using either:
 *  - Email and password authentication, or
 *  - Google Sign-In.
 *
 * It also includes an extra security layer to verify that the signed-in user
 * actually exists in the app’s Realtime Database (UserAccounts node).
 * If the user does not exist in the database, access is denied even if Firebase Auth succeeds.
 */
class SignInActivity : AppCompatActivity() {

    private lateinit var auth: FirebaseAuth
    private lateinit var gClient: GoogleSignInClient

    /**
     * Launcher for Google Sign-In intent.
     * This handles the result of the Google sign-in flow and exchanges
     * the returned ID token for Firebase credentials.
     */
    /** (Firebase, n.d) */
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
            // Authenticate with Firebase using the retrieved ID token
            firebaseAuthWithGoogle(account.idToken!!)
        } catch (e: ApiException) {
            // Handle different Google sign-in failure scenarios
            val code = e.statusCode
            Toast.makeText(this, "Google sign-in failed: code=$code", Toast.LENGTH_LONG).show()
            when (code) {
                7     -> Toast.makeText(this, "NETWORK_ERROR: check internet.", Toast.LENGTH_SHORT).show()
                10    -> Toast.makeText(this, "DEVELOPER_ERROR: SHA-1 / client ID mismatch.", Toast.LENGTH_SHORT).show()
                12500 -> Toast.makeText(this, "Sign in failed (client config).", Toast.LENGTH_SHORT).show()
                12501 -> Toast.makeText(this, "Canceled by user.", Toast.LENGTH_SHORT).show()
                12502 -> Toast.makeText(this, "Sign-in already in progress.", Toast.LENGTH_SHORT).show()
            }
        } catch (e: Exception) {
            Toast.makeText(this, "Google sign-in failed: ${e.message}", Toast.LENGTH_LONG).show()
        }
    }

    /**
     * Verifies that the signed-in Firebase user also exists in the Realtime Database.
     * If the user record is missing, access is blocked, and the user is signed out.
     *
     * This method acts as a safeguard against unauthorized access
     * (e.g., if someone signs in with Google but never registered in your app).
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
                    // User exists in the DB → allow access
                    onAllowed()
                } else {
                    // User not found → block access and sign them out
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
                // In case of failure, assume invalid access and sign out
                FirebaseAuth.getInstance().signOut()
                gClient.signOut()
                Toast.makeText(this, "Sign-in check failed: ${e.message}", Toast.LENGTH_LONG).show()
            }
    }

    /**
     * Authenticates the Google user with Firebase using the provided ID token.
     * After authentication, ensures that the user is registered in the app’s database.
     */
    private fun firebaseAuthWithGoogle(idToken: String) {
        val credential = GoogleAuthProvider.getCredential(idToken, null)
        FirebaseAuth.getInstance().signInWithCredential(credential)
            .addOnSuccessListener {
                // Do not create a new user record here — verify existing record only
                verifyProfileOrBlock()
            }
            .addOnFailureListener { e ->
                Toast.makeText(this, "Google sign-in failed: ${e.message}", Toast.LENGTH_LONG).show()
            }
    }

    /**(Softacom Information , 2024)*/
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_sign_in)

        auth = FirebaseAuth.getInstance()

        // --- Configure Google Sign-In ---
        val gso = GoogleSignInOptions.Builder(GoogleSignInOptions.DEFAULT_SIGN_IN)
            .requestIdToken(getString(R.string.default_web_client_id)) // Must match Firebase project credentials
            .requestEmail()
            .build()
        gClient = GoogleSignIn.getClient(this, gso)

        // --- Email/Password Sign-In ---
        val etEmail = findViewById<EditText>(R.id.etEmail)
        val etPassword = findViewById<EditText>(R.id.etPassword)
        val btnSignIn = findViewById<Button>(R.id.btnSignIn)

        btnSignIn.setOnClickListener {
            val email = etEmail.text.toString().trim()
            val pass  = etPassword.text.toString().trim()

            // Validate email and password inputs
            if (!Patterns.EMAIL_ADDRESS.matcher(email).matches()) {
                etEmail.error = "Invalid email"
                etEmail.requestFocus()
                return@setOnClickListener
            }
            if (pass.isEmpty()) {
                etPassword.error = "Required"
                etPassword.requestFocus()
                return@setOnClickListener
            }

            // Disable button to prevent duplicate clicks
            btnSignIn.isEnabled = false

            // Authenticate user with Firebase
            auth.signInWithEmailAndPassword(email, pass)
                .addOnSuccessListener {
                    // After successful sign-in, verify if user exists in database
                    verifyProfileOrBlock {
                        Toast.makeText(this, "Signed in ✅", Toast.LENGTH_SHORT).show()
                        goHome()
                    }
                }
                .addOnFailureListener { e ->
                    btnSignIn.isEnabled = true
                    // Provide user-friendly error messages for various failure types
                    val msg = when (e) {
                        is FirebaseAuthInvalidUserException -> "No account found for that email."
                        is FirebaseAuthInvalidCredentialsException -> "Invalid email or password."
                        is FirebaseAuthException -> "Auth error: ${e.errorCode}"
                        else -> e.message ?: "Sign in failed."
                    }
                    Toast.makeText(this, msg, Toast.LENGTH_LONG).show()
                }
        }

        // --- Google Sign-In Button ---
        val btnGoogle = findViewById<Button>(R.id.btnGoogle)
        btnGoogle.setOnClickListener {
            // Optional: sign out any cached account to allow user to choose account each time
            gClient.signOut().addOnCompleteListener {
                googleLauncher.launch(gClient.signInIntent)
            }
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

//References
//Firebase, n.d. Authenticate with Google on Android. [Online]
//Available at: https://firebase.google.com/docs/auth/android/google-signin
//[Accessed 26 September 2025].
//Softacom Information , 2024. How To Use The Firebase API To Add, Read, and Delete Data In A Realtime Document-Oriented Database. [Online]
//Available at: https://blogs.embarcadero.com/how-to-use-the-firebase-api-to-add-read-and-delete-data-in-a-realtime-document-oriented-database/
//[Accessed 26 September 2025].


