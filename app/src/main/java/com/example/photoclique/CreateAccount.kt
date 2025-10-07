package com.example.photoclique

import android.content.Intent
import android.os.Bundle
import android.util.Patterns
import android.view.View
import android.widget.*
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity
import com.google.android.gms.auth.api.signin.GoogleSignIn
import com.google.android.gms.auth.api.signin.GoogleSignInAccount
import com.google.android.gms.auth.api.signin.GoogleSignInClient
import com.google.android.gms.auth.api.signin.GoogleSignInOptions
import com.google.android.gms.common.api.ApiException
import com.google.android.material.textfield.TextInputEditText
import com.google.firebase.auth.*
import com.google.firebase.database.FirebaseDatabase

/**
 * CreateAccount
 *
 * Lets users register with email/password OR sign up with Google.
 * On success, a profile is stored under Realtime DB: /UserAccounts/{uid}.
 */
/**(Firebase, n.d)*/
class CreateAccount : AppCompatActivity() {

    // Firebase Auth instance and Google Sign-In client
    private lateinit var auth: FirebaseAuth
    private lateinit var gClient: GoogleSignInClient

    /**
     * Activity Result API launcher for Google Sign-In Intent.
     * Receives the result intent, extracts the Google account and ID token,
     * then authenticates with Firebase.
     */
    private val googleLauncher = registerForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) { result ->
        val task = GoogleSignIn.getSignedInAccountFromIntent(result.data)
        try {
            val account: GoogleSignInAccount = task.getResult(ApiException::class.java)
            val idToken = account.idToken
            if (idToken.isNullOrEmpty()) {
                toast("Google sign-in failed: missing ID token")
                return@registerForActivityResult
            }
            firebaseAuthWithGoogle(idToken)
        } catch (e: ApiException) {
            toast("Google sign-in failed: code=${e.statusCode}")
        } catch (e: Exception) {
            toast("Google sign-in failed: ${e.message}")
        }
    }

    /**
     * Standard Android lifecycle callback.
     * - Sets layout
     * - Initializes FirebaseAuth and GoogleSignInClient
     * - Wires up UI events for both email/password and Google sign-up flows
     */
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_create_account)

        auth = FirebaseAuth.getInstance()

        // Configure Google Sign-In to request the user's ID token and email.
        // default_web_client_id is generated from google-services.json
        val gso = GoogleSignInOptions.Builder(GoogleSignInOptions.DEFAULT_SIGN_IN)
            .requestEmail()
            .requestIdToken(getString(R.string.default_web_client_id))
            .build()
        gClient = GoogleSignIn.getClient(this, gso)

        // --- UI references ---
        val etFirst = findViewById<TextInputEditText>(R.id.etFirstName)
        val etLast = findViewById<TextInputEditText>(R.id.etLastName)
        val etEmail = findViewById<TextInputEditText>(R.id.etEmail)
        val etPass = findViewById<TextInputEditText>(R.id.etPassword)
        val etRepeat = findViewById<TextInputEditText>(R.id.etRepeatPassword)
        val cbTerms = findViewById<CheckBox>(R.id.cbTerms)
        val btnSignUp = findViewById<Button>(R.id.btnSignUp)
        val btnGoogle = findViewById<Button>(R.id.btnGoogleSignUp)
        val progress = findViewById<ProgressBar>(R.id.progress)

        /**
         * Email/Password sign-up:
         * - Validates inputs
         * - Creates FirebaseAuth user
         * - Writes a profile document under /UserAccounts/{uid}
         */
        btnSignUp.setOnClickListener {
            val first = etFirst.text?.toString()?.trim().orEmpty()
            val last = etLast.text?.toString()?.trim().orEmpty()
            val email = etEmail.text?.toString()?.trim().orEmpty()
            val pass = etPass.text?.toString()?.trim().orEmpty()
            val repeat = etRepeat.text?.toString()?.trim().orEmpty()

            // Basic validation
            if (first.isEmpty()) { etFirst.error = "Required"; return@setOnClickListener }
            if (last.isEmpty()) { etLast.error = "Required"; return@setOnClickListener }
            if (!Patterns.EMAIL_ADDRESS.matcher(email).matches()) { etEmail.error = "Invalid email"; return@setOnClickListener }
            if (pass.length < 6) { etPass.error = "Min 6 characters"; return@setOnClickListener }
            if (pass != repeat) { etRepeat.error = "Passwords do not match"; return@setOnClickListener }
            if (!cbTerms.isChecked) { toast("Please accept Terms & Conditions"); return@setOnClickListener }

            btnSignUp.isEnabled = false
            progress.visibility = View.VISIBLE

            auth.createUserWithEmailAndPassword(email, pass)
                .addOnSuccessListener { result ->
                    val uid = result.user?.uid ?: return@addOnSuccessListener run {
                        // Very unlikely, but handle gracefully
                        btnSignUp.isEnabled = true
                        progress.visibility = View.GONE
                        toast("Signup failed: missing UID")
                    }

                    // Profile payload to store in Realtime Database
                    val profile = mapOf(
                        "userID" to uid,
                        "userName" to first,
                        "userSurname" to last,
                        "userEmail" to email,
                        "authProvider" to "password",
                        "createdAt" to System.currentTimeMillis()
                    )

                    // Persist profile to /UserAccounts/{uid}
                    FirebaseDatabase.getInstance()
                        .getReference("UserAccounts")
                        .child(uid)
                        .setValue(profile)
                        .addOnSuccessListener {
                            btnSignUp.isEnabled = true
                            progress.visibility = View.GONE
                            toast("Account created 🎉")
                            finish() // return to previous screen
                        }
                        .addOnFailureListener { e ->
                            btnSignUp.isEnabled = true
                            progress.visibility = View.GONE
                            toast("Saved profile failed: ${e.message}")
                        }
                }
                .addOnFailureListener { e ->
                    btnSignUp.isEnabled = true
                    progress.visibility = View.GONE
                    toast("Signup failed: ${e.message}")
                }
        }

        /**
         * Google Sign-Up:
         * - Ensures Terms are accepted
         * - Launches the Google account picker
         * - The result is handled in googleLauncher above
         */
        btnGoogle.setOnClickListener {
            if (!cbTerms.isChecked) {
                toast("Please accept Terms & Conditions")
                return@setOnClickListener
            }
            // Optional: sign out to force account chooser every time
            gClient.signOut().addOnCompleteListener {
                googleLauncher.launch(gClient.signInIntent)
            }
        }
    }

    /**
     * Authenticates with Firebase using the Google ID token.
     * If the user profile doesn't exist in Realtime DB, it is created.
     * Otherwise the user is simply signed in and taken home.
     */
    /**(Firebase, n.d)*/
    private fun firebaseAuthWithGoogle(idToken: String) {
        val credential = GoogleAuthProvider.getCredential(idToken, null)
        auth.signInWithCredential(credential)
            .addOnSuccessListener { result ->
                val user = result.user
                if (user == null) {
                    toast("Google auth failed: no user")
                    return@addOnSuccessListener
                }

                val uid = user.uid
                // Split displayName into first/last (best-effort)
                val display = (user.displayName ?: "").trim()
                val parts = if (display.isNotEmpty()) display.split(" ", limit = 2) else emptyList()
                val first = parts.getOrNull(0) ?: ""
                val last = parts.getOrNull(1) ?: ""

                // Check if profile exists; if not, create it
                val dbRef = FirebaseDatabase.getInstance().getReference("UserAccounts").child(uid)
                dbRef.get()
                    .addOnSuccessListener { snap ->
                        if (!snap.exists()) {
                            val profile = mapOf(
                                "userID" to uid,
                                "userName" to first,
                                "userSurname" to last,
                                "userEmail" to (user.email ?: ""),
                                "authProvider" to "google",
                                "createdAt" to System.currentTimeMillis()
                            )
                            dbRef.setValue(profile)
                                .addOnCompleteListener {
                                    toast("Signed up with Google ✅")
                                    goHome()
                                }
                        } else {
                            // Already had a profile—just sign in
                            toast("Signed in with Google ✅")
                            goHome()
                        }
                    }
                    .addOnFailureListener {
                        // If DB read fails, still proceed—user is already authenticated
                        toast("Signed in with Google ✅")
                        goHome()
                    }
            }
            .addOnFailureListener { e ->
                // If email already exists with a different provider (like password), Firebase throws a collision
                if (e is FirebaseAuthUserCollisionException) {
                    toast("This email already exists. Please use Sign In with Google.")
                } else {
                    toast("Google sign-in failed: ${e.message}")
                }
            }
    }

    /** Navigates to the Home screen and finishes this activity. */
    private fun goHome() {
        startActivity(Intent(this, HomePage::class.java))
        finish()
    }

    /** Small helper for toasts. */
    private fun toast(msg: String) = Toast.makeText(this, msg, Toast.LENGTH_LONG).show()
}

//References
//Firebase, n.d. Authenticate with Google on Android. [Online]
//Available at: https://firebase.google.com/docs/auth/android/google-signin
//[Accessed 26 September 2025].


