package com.example.photoclique

import android.app.Activity
import android.app.Application
import android.content.Context
import android.os.Build
import android.os.LocaleList
import android.widget.TextView
import java.util.Locale

/**
 * Runtime-only language switcher:
 * - Force English at app start (via MyApp.forceEnglish()).
 * - From Settings, call applyAfrikaans(activity) or applyEnglish(activity) to switch *without* recreation.
 * - No SharedPreferences => app always starts in English again.
 */
object LanguageManager {

    /** Call this in Application.onCreate() to ensure app starts in English every time. */
    fun forceEnglish(app: Application) {
        applyToContext(app, Locale("en"))
    }

    /** Apply Afrikaans to the given Activity only (no recreation). */
    fun applyAfrikaans(activity: Activity) {
        applyToContext(activity, Locale("af"))
        // After applying, re-bind visible texts in that screen
        if (activity is LanguageRefresher) activity.refreshStrings()
    }

    /** Apply English to the given Activity only (no recreation). */
    fun applyEnglish(activity: Activity) {
        applyToContext(activity, Locale("en"))
        if (activity is LanguageRefresher) activity.refreshStrings()
    }

    /** Update the locale on this Context's resources (in-place). */
    private fun applyToContext(ctx: Context, locale: Locale) {
        Locale.setDefault(locale)
        val res = ctx.resources
        val config = res.configuration

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) {
            config.setLocales(LocaleList(locale))
        } else {
            @Suppress("DEPRECATION")
            config.setLocale(locale)
        }

        @Suppress("DEPRECATION")
        res.updateConfiguration(config, res.displayMetrics)
    }
}

/**
 * Activity can implement this to re-bind its visible texts after a language switch,
 * without recreating the Activity.
 */
interface LanguageRefresher {
    fun refreshStrings()
}

/** Small helper if you ever need to update a TextView safely. */
fun TextView.rebind(stringRes: Int) {
    text = context.getString(stringRes)
}
