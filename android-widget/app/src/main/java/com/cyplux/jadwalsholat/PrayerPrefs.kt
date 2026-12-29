package com.cyplux.jadwalsholat

import android.content.Context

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

        // Sama dengan bawaan di config.php repo ini
        const val DEFAULT_PROV = "JAWA TIMUR"
        const val DEFAULT_KABKO = "KABUPATEN BONDOWOSO"
    }
}
