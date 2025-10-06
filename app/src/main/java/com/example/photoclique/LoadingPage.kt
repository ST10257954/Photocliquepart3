package com.example.photoclique

import android.content.Intent
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import androidx.appcompat.app.AppCompatActivity

/**
 * LoadingPage
 *
 * A simple splash/loading screen shown briefly when the app starts.
 * Purpose:
 *  - Displays a loading animation or logo for a few seconds.
 *  - Automatically navigates to the LandingPage afterward.
 */
class LoadingPage : AppCompatActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_loading_page)

        // Delay navigation by 3 seconds to display the splash screen
        Handler(Looper.getMainLooper()).postDelayed({
            // Navigate to the LandingPage (main entry point for the app)
            startActivity(Intent(this, LandingPage::class.java))
            // Finish this activity so the user cannot return to it via the back button
            finish()
        }, 3000)
    }
}
