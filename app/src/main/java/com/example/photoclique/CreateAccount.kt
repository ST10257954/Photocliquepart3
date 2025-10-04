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

class CreateAccount : AppCompatActivity() {

    private lateinit var auth: FirebaseAuth
    private lateinit var gClient: GoogleSignInClient

    // Google activity result launcher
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

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_create_account)

        auth = FirebaseAuth.getInstance()

        // --- Google Sign-In config (uses default_web_client_id from google-services.json) ---
        val gso = GoogleSignInOptions.Builder(GoogleSignInOptions.DEFAULT_SIGN_IN)
            .requestEmail()
            .requestIdToken(getString(R.string.default_web_client_id))
            .build()
        gClient = GoogleSignIn.getClient(this, gso)

        val etFirst = findViewById<TextInputEditText>(R.id.etFirstName)
        val etLast = findViewById<TextInputEditText>(R.id.etLastName)
        val etEmail = findViewById<TextInputEditText>(R.id.etEmail)
        val etPass = findViewById<TextInputEditText>(R.id.etPassword)
        val etRepeat = findViewById<TextInputEditText>(R.id.etRepeatPassword)
        val cbTerms = findViewById<CheckBox>(R.id.cbTerms)
        val btnSignUp = findViewById<Button>(R.id.btnSignUp)
        val btnGoogle = findViewById<Button>(R.id.btnGoogleSignUp)
        val progress = findViewById<ProgressBar>(R.id.progress)

        // ---------------- Email/Password sign-up (unchanged) ----------------
        btnSignUp.setOnClickListener {
            val first = etFirst.text?.toString()?.trim().orEmpty()
            val last = etLast.text?.toString()?.trim().orEmpty()
            val email = etEmail.text?.toString()?.trim().orEmpty()
            val pass = etPass.text?.toString()?.trim().orEmpty()
            val repeat = etRepeat.text?.toString()?.trim().orEmpty()

            // validate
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
                        btnSignUp.isEnabled = true
                        progress.visibility = View.GONE
                        toast("Signup failed: missing UID")
                    }

                    val profile = mapOf(
                        "userID" to uid,
                        "userName" to first,
                        "userSurname" to last,
                        "userEmail" to email,
                        "authProvider" to "password",
                        "createdAt" to System.currentTimeMillis()
                    )
                    FirebaseDatabase.getInstance()
                        .getReference("UserAccounts")
                        .child(uid)
                        .setValue(profile)
                        .addOnSuccessListener {
                            btnSignUp.isEnabled = true
                            progress.visibility = View.GONE
                            toast("Account created 🎉")
                            finish()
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

        // ---------------- Google Sign-UP button ----------------
        btnGoogle.setOnClickListener {
            if (!cbTerms.isChecked) {
                toast("Please accept Terms & Conditions")
                return@setOnClickListener
            }
            // Optional: ensure user can pick account each time
            gClient.signOut().addOnCompleteListener {
                googleLauncher.launch(gClient.signInIntent)
            }
        }
    }

    // Sign in (or sign up) to Firebase with Google, then write profile to DB if missing
    private fun firebaseAuthWithGoogle(idToken: String) {
        val credential = GoogleAuthProvider.getCredential(idToken, null)
        auth.signInWithCredential(credential)
            .addOnSuccessListener { result ->
                val user = result.user
                if (user == null) {
                    toast("Google auth failed: no user")
                    return@addOnSuccessListener
                }

                // If this email already existed with password, Firebase may throw collision BEFORE this point.
                // Since we reached here, credential is accepted and user is signed in.

                val uid = user.uid
                val display = (user.displayName ?: "").trim()
                val parts = if (display.isNotEmpty()) display.split(" ", limit = 2) else emptyList()
                val first = parts.getOrNull(0) ?: ""
                val last = parts.getOrNull(1) ?: ""

                val dbRef = FirebaseDatabase.getInstance().getReference("UserAccounts").child(uid)
                dbRef.get().addOnSuccessListener { snap ->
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
                        // Already had a profile
                        toast("Signed in with Google ✅")
                        goHome()
                    }
                }.addOnFailureListener {
                    // If read failed, still proceed (user is signed-in)
                    toast("Signed in with Google ✅")
                    goHome()
                }
            }
            .addOnFailureListener { e ->
                if (e is FirebaseAuthUserCollisionException) {
                    // An account already exists with same email but different provider (likely password).
                    // Suggest using Sign In with Google (on Sign In screen) or linking flows in settings.
                    toast("This email already exists. Please use Sign In with Google.")
                } else {
                    toast("Google sign-in failed: ${e.message}")
                }
            }
    }

    private fun goHome() {
        startActivity(Intent(this, HomePage::class.java))
        finish()
    }

    private fun toast(msg: String) = Toast.makeText(this, msg, Toast.LENGTH_LONG).show()
}
