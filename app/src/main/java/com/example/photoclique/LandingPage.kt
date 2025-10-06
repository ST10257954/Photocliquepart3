package com.example.photoclique

import android.content.Intent
import android.os.Bundle
import android.widget.Button
import androidx.appcompat.app.AppCompatActivity

/**
 * LandingPage
 *
 * This is the first screen shown when the app launches.
 * It provides navigation options for the user to either:
 *  - Create a new account, or
 *  - Sign in to an existing one.
 */
class LandingPage : AppCompatActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_landing_page)

        // Navigate to the CreateAccount activity when "Create Account" button is clicked
        findViewById<Button>(R.id.btnCreateAccount).setOnClickListener {
            startActivity(Intent(this, CreateAccount::class.java))
        }

        // Navigate to the SignInActivity when "Sign In" button is clicked
        findViewById<Button>(R.id.btnSignIn).setOnClickListener {
            startActivity(Intent(this, SignInActivity::class.java))
        }
    }
}
