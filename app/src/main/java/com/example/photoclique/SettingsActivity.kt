package com.example.photoclique

import android.content.Intent
import android.os.Bundle
import android.text.InputType
import android.view.LayoutInflater
import android.widget.*
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.database.FirebaseDatabase

class SettingsActivity : AppCompatActivity() {

    private val auth by lazy { FirebaseAuth.getInstance() }
    private val db by lazy { FirebaseDatabase.getInstance().reference }

    private lateinit var tvUserName: TextView
    private lateinit var tvUserEmail: TextView

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_settings)

        tvUserName = findViewById(R.id.tvUserName)
        tvUserEmail = findViewById(R.id.tvUserEmail)

        loadProfile()

        findViewById<ImageButton>(R.id.btnEditProfile).setOnClickListener { showEditProfileDialog() }
        findViewById<Button>(R.id.btnBiometrics).setOnClickListener { showComingSoon("Enable Biometrics") }
        findViewById<Button>(R.id.btnLanguage).setOnClickListener { showComingSoon("Change Language") }
        findViewById<Button>(R.id.btnSupport).setOnClickListener { showSupportDialog() }
        findViewById<Button>(R.id.btnPrivacy).setOnClickListener { showPrivacyDialog() }
        findViewById<Button>(R.id.btnRate).setOnClickListener { showComingSoon("Rate us on the App Store") }
        findViewById<Button>(R.id.btnSignOut).setOnClickListener { signOut() }
    }

    private fun loadProfile() {
        val u = auth.currentUser ?: return
        tvUserEmail.text = u.email ?: ""

        db.child("UserAccounts").child(u.uid).get()
            .addOnSuccessListener { snap ->
                val first = snap.child("userName").getValue(String::class.java).orEmpty()
                val last = snap.child("userSurname").getValue(String::class.java).orEmpty()
                tvUserName.text = listOf(first, last).filter { it.isNotBlank() }.joinToString(" ")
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

        // Inflate small form
        val view = LayoutInflater.from(this).inflate(android.R.layout.simple_list_item_2, null)
        // We'll create our own simple layout with two EditTexts:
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

        // Pre-fill with current
        etFirst.setText(tvUserName.text.toString().split(" ").firstOrNull() ?: "")
        val parts = tvUserName.text.toString().split(" ")
        if (parts.size > 1) etLast.setText(parts.drop(1).joinToString(" "))

        container.addView(etFirst)
        container.addView(etLast)

        AlertDialog.Builder(this)
            .setTitle("Edit profile")
            .setView(container)
            .setNegativeButton("Cancel", null)
            .setPositiveButton("Confirm") { _, _ ->
                val first = etFirst.text.toString().trim()
                val last = etLast.text.toString().trim()
                if (first.isEmpty()) {
                    Toast.makeText(this, "First name required", Toast.LENGTH_LONG).show()
                    return@setPositiveButton
                }
                db.child("UserAccounts").child(u.uid)
                    .updateChildren(mapOf("userName" to first, "userSurname" to last))
                    .addOnSuccessListener {
                        tvUserName.text = listOf(first, last).filter { it.isNotBlank() }.joinToString(" ")
                        Toast.makeText(this, "Profile updated", Toast.LENGTH_SHORT).show()
                    }
                    .addOnFailureListener { e ->
                        Toast.makeText(this, "Update failed: ${e.message}", Toast.LENGTH_LONG).show()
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
            
            • We collect your name, surname, and email to create your account and show contributors on albums.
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
        // also sign out Google (harmless if not signed in with Google)
        try {
            com.google.android.gms.auth.api.signin.GoogleSignIn.getClient(
                this,
                com.google.android.gms.auth.api.signin.GoogleSignInOptions.Builder(
                    com.google.android.gms.auth.api.signin.GoogleSignInOptions.DEFAULT_SIGN_IN
                ).build()
            ).signOut()
        } catch (_: Exception) { }

        Toast.makeText(this, "Signed out", Toast.LENGTH_SHORT).show()
        startActivity(Intent(this, LandingPage::class.java))
        finish()
    }
}
