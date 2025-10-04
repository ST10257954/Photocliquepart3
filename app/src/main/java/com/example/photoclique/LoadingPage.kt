package com.example.photoclique


import android.content.Intent
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import androidx.appcompat.app.AppCompatActivity

class LoadingPage : AppCompatActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_loading_page)

        // Show for 5 seconds, then navigate (replace NextActivity with your sign-in page)
        Handler(Looper.getMainLooper()).postDelayed({
            startActivity(Intent(this, LandingPage::class.java))
            finish()
        }, 3000)
    }
}
