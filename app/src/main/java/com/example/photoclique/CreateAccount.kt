package com.example.photoclique

import android.os.Bundle
import android.util.Patterns
import android.view.View
import android.widget.*
import androidx.appcompat.app.AppCompatActivity
import com.google.android.material.textfield.TextInputEditText
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.database.FirebaseDatabase

class CreateAccount : AppCompatActivity() {

    private lateinit var auth: FirebaseAuth

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_create_account)

        auth = FirebaseAuth.getInstance()

        val etFirst = findViewById<TextInputEditText>(R.id.etFirstName)
        val etLast = findViewById<TextInputEditText>(R.id.etLastName)
        val etEmail = findViewById<TextInputEditText>(R.id.etEmail)
        val etPass = findViewById<TextInputEditText>(R.id.etPassword)
        val etRepeat = findViewById<TextInputEditText>(R.id.etRepeatPassword)
        val cbTerms = findViewById<CheckBox>(R.id.cbTerms)
        val btnSignUp = findViewById<Button>(R.id.btnSignUp)
        val progress = findViewById<ProgressBar>(R.id.progress)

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

            // Create the user in Firebase Auth (handles password security for you)
            auth.createUserWithEmailAndPassword(email, pass)
                .addOnSuccessListener { result ->
                    val uid = result.user?.uid ?: return@addOnSuccessListener run {
                        btnSignUp.isEnabled = true
                        progress.visibility = View.GONE
                        toast("Signup failed: missing UID")
                    }

                    // Write profile to Realtime Database: /UserAccounts/{uid}
                    val profile = mapOf(
                        "userID" to uid,
                        "userName" to first,
                        "userSurname" to last,
                        "userEmail" to email,
                        // DO NOT store raw passwords. Let Firebase Auth handle hashing.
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
                            finish() // or navigate to your next screen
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
    }

    private fun toast(msg: String) = Toast.makeText(this, msg, Toast.LENGTH_LONG).show()
}
