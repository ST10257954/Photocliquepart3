package com.example.photoclique

import android.content.Intent
import android.os.Bundle
import android.util.Patterns
import android.widget.Button
import android.widget.EditText
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.FirebaseAuthException
import com.google.firebase.auth.FirebaseAuthInvalidCredentialsException
import com.google.firebase.auth.FirebaseAuthInvalidUserException
import com.google.firebase.database.FirebaseDatabase

class SignInActivity : AppCompatActivity() {

    private lateinit var auth: FirebaseAuth

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_sign_in)

        auth = FirebaseAuth.getInstance()

        val etEmail = findViewById<EditText>(R.id.etEmail)
        val etPassword = findViewById<EditText>(R.id.etPassword)
        val btnSignIn = findViewById<Button>(R.id.btnSignIn)

        btnSignIn.setOnClickListener {
            val email = etEmail.text.toString().trim()
            val pass  = etPassword.text.toString().trim()

            // Basic validation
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

            btnSignIn.isEnabled = false

            auth.signInWithEmailAndPassword(email, pass)
                .addOnSuccessListener { result ->
                    val uid = result.user?.uid
                    // Optional: read profile (non-blocking for navigation)
                    if (uid != null) {
                        FirebaseDatabase.getInstance()
                            .getReference("UserAccounts")
                            .child(uid)
                            .get()
                            .addOnSuccessListener { snap ->
                                val name = snap.child("userName").getValue(String::class.java)
                                if (!name.isNullOrBlank()) {
                                    Toast.makeText(this, "Welcome $name!", Toast.LENGTH_SHORT).show()
                                } else {
                                    Toast.makeText(this, "Signed in ✅", Toast.LENGTH_SHORT).show()
                                }
                                goHome()
                            }
                            .addOnFailureListener {
                                Toast.makeText(this, "Signed in ✅", Toast.LENGTH_SHORT).show()
                                goHome()
                            }
                    } else {
                        // Shouldn’t happen, but handle gracefully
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
    }

    private fun goHome() {
        startActivity(Intent(this, HomePage::class.java))
        finish()
    }
}
