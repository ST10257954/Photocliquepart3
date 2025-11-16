package com.example.photoclique

import android.app.Application
import androidx.appcompat.app.AppCompatDelegate
import androidx.core.os.LocaleListCompat
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

class PhotoCliqueApp : Application() {

    // App-wide scope for background init tasks
    private val appScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    override fun onCreate() {
        super.onCreate()

        // (Optional) your language code – keep or comment out
        val lang = getSharedPreferences("prefs", MODE_PRIVATE)
            .getString("app_lang", "") ?: ""
        val locales = if (lang.isBlank()) {
            LocaleListCompat.getEmptyLocaleList()
        } else {
            LocaleListCompat.forLanguageTags(lang) // "en", "af", etc.
        }
        AppCompatDelegate.setApplicationLocales(locales)

        // 👉 Force Room DB + tables to be created and opened
        appScope.launch {
            val db = AppDatabase.get(applicationContext)
            // This query will open the DB and ensure `pending_uploads` is actually created
            db.pendingUploadDao().getAll()
        }
    }
}
