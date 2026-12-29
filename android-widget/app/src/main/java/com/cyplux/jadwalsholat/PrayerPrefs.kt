package com.cyplux.jadwalsholat

import android.content.Context
import java.util.Locale

class PrayerPrefs(context: Context) {

    private val prefs = context.getSharedPreferences("jadwal_sholat_prefs", Context.MODE_PRIVATE)

    var provinsi: String
        get() = prefs.getString(KEY_PROV, DEFAULT_PROV) ?: DEFAULT_PROV
        set(value) = prefs.edit().putString(KEY_PROV, value).apply()

    var kabko: String
        get() = prefs.getString(KEY_KABKO, DEFAULT_KABKO) ?: DEFAULT_KABKO
        set(value) = prefs.edit().putString(KEY_KABKO, value).apply()

    var isAutoLocation: Boolean
        get() = prefs.getBoolean(KEY_AUTO_LOC, false)
        set(value) = prefs.edit().putBoolean(KEY_AUTO_LOC, value).apply()

    var widgetTheme: WidgetTheme
        get() = WidgetTheme.fromId(prefs.getString(KEY_WIDGET_THEME, WidgetTheme.SENJA.id))
        set(value) = prefs.edit().putString(KEY_WIDGET_THEME, value.id).apply()

    /** 0 = Ikuti Sistem, 1 = Light, 2 = Dark */
    var appThemeMode: Int
        get() = prefs.getInt(KEY_APP_THEME_MODE, 0)
        set(value) = prefs.edit().putInt(KEY_APP_THEME_MODE, value).apply()

    fun saveLocation(prov: String, kabko: String, autoDetected: Boolean = false) {
        prefs.edit()
            .putString(KEY_PROV, prov)
            .putString(KEY_KABKO, kabko)
            .putBoolean(KEY_AUTO_LOC, autoDetected)
            .apply()
    }

    companion object {
        private const val KEY_PROV = "provinsi"
        private const val KEY_KABKO = "kabko"
        private const val KEY_AUTO_LOC = "auto_loc"
        private const val KEY_WIDGET_THEME = "widget_theme"
        private const val KEY_APP_THEME_MODE = "app_theme_mode"

        const val DEFAULT_PROV = "JAWA TIMUR"
        const val DEFAULT_KABKO = "KABUPATEN BONDOWOSO"

        /**
         * Merapikan nama kab/kota untuk tampilan minimalis widget:
         * "KABUPATEN BONDOWOSO" -> "Bondowoso"
         * "KOTA ADM. JAKARTA SELATAN" -> "Jakarta Selatan"
         */
        fun formatShortCity(kabko: String): String {
            val cleaned = kabko.trim()
                .replace(Regex("^(KABUPATEN|KAB\\.?|KOTA\\s+ADM\\.?|KOTA)\\s+", RegexOption.IGNORE_CASE), "")
                .trim()
            if (cleaned.isEmpty()) return kabko
            return cleaned.lowercase(Locale.ROOT)
                .split(Regex("\\s+"))
                .joinToString(" ") { word ->
                    word.replaceFirstChar { ch ->
                        if (ch.isLowerCase()) ch.titlecase(Locale.ROOT) else ch.toString()
                    }
                }
        }
    }
}
