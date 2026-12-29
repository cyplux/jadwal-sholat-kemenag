package com.cyplux.jadwalsholat

import android.icu.util.Calendar as IcuCalendar
import android.icu.util.IslamicCalendar
import android.icu.util.TimeZone as IcuTimeZone

/**
 * Konversi tanggal Masehi (YYYY-MM-DD) ke tanggal Hijriah (Umm al-Qura)
 * dengan nama bulan berbahasa Indonesia, mis. "19 Rajab 1448 H".
 */
object HijriDateHelper {

    private val BULAN_HIJRIAH = arrayOf(
        "Muharram",
        "Safar",
        "Rabiul Awal",
        "Rabiul Akhir",
        "Jumadil Awal",
        "Jumadil Akhir",
        "Rajab",
        "Syaban",
        "Ramadan",
        "Syawal",
        "Zulkaidah",
        "Zulhijah"
    )

    fun fromGregorian(yyyyMmDd: String, timeZoneId: String = "Asia/Jakarta"): String {
        val parts = yyyyMmDd.split("-")
        if (parts.size != 3) return ""
        val year = parts[0].toIntOrNull() ?: return ""
        val month = parts[1].toIntOrNull() ?: return ""
        val day = parts[2].toIntOrNull() ?: return ""

        val tz = IcuTimeZone.getTimeZone(timeZoneId)
        val greg = IcuCalendar.getInstance(tz).apply {
            set(IcuCalendar.YEAR, year)
            set(IcuCalendar.MONTH, month - 1)
            set(IcuCalendar.DAY_OF_MONTH, day)
            set(IcuCalendar.HOUR_OF_DAY, 12)
            set(IcuCalendar.MINUTE, 0)
            set(IcuCalendar.SECOND, 0)
        }

        val hijri = IslamicCalendar(tz).apply {
            calculationType = IslamicCalendar.CalculationType.ISLAMIC_UMALQURA
            timeInMillis = greg.timeInMillis
        }

        val hDay = hijri.get(IcuCalendar.DAY_OF_MONTH)
        val hMonthIdx = hijri.get(IcuCalendar.MONTH).coerceIn(0, 11)
        val hYear = hijri.get(IcuCalendar.YEAR)

        return "$hDay ${BULAN_HIJRIAH[hMonthIdx]} $hYear H"
    }
}
