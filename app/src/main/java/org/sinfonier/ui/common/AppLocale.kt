package org.sinfonier.ui.common

import android.app.Activity
import android.content.Context
import android.content.res.Configuration
import java.util.Locale

/**
 * In-app language override. Stored in plain SharedPreferences because it must
 * be readable synchronously in attachBaseContext, before anything else starts.
 */
object AppLocale {
    private const val PREFS = "locale"
    private const val KEY = "language"

    /** Languages the app ships translations for ("" = follow the system). */
    val supported = listOf("", "es", "en")

    fun get(context: Context): String =
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getString(KEY, "") ?: ""

    /** Wraps a base context so its resources use the chosen language. */
    fun wrap(base: Context): Context {
        val lang = get(base)
        if (lang.isEmpty()) return base
        val locale = Locale.forLanguageTag(lang)
        Locale.setDefault(locale)
        val config = Configuration(base.resources.configuration).apply { setLocale(locale) }
        return base.createConfigurationContext(config)
    }

    fun set(activity: Activity, lang: String) {
        activity.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putString(KEY, lang).apply()
        // Keep the application context (used for notifications and toasts) in sync too.
        val app = activity.applicationContext
        val locale = if (lang.isEmpty()) Locale.getDefault() else Locale.forLanguageTag(lang)
        @Suppress("DEPRECATION")
        app.resources.updateConfiguration(
            Configuration(app.resources.configuration).apply { setLocale(locale) },
            app.resources.displayMetrics,
        )
        activity.recreate()
    }
}
