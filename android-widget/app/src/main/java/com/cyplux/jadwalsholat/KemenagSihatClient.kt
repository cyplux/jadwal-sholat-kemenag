package com.cyplux.jadwalsholat

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import java.util.TimeZone

data class RegionItem(
    val id: String,
    val name: String
)

data class DailyPrayer(
    val provinsi: String,
    val kabko: String,
    val tanggal: String, // YYYY-MM-DD
    val zona: String,    // WIB / WITA / WIT
    val timeZoneId: String,
    val waktu: Map<String, String>
)

data class NextPrayerInfo(
    val key: String,
    val label: String,
    val time: String,
    val triggerAtMillis: Long
)

/**
 * Klien langsung ke API SIHAT Bimas Islam Kemenag RI,
 * mengikuti logika & etika cache dari KemenagSihat.php.
 */
class KemenagSihatClient(private val context: Context) {

    companion object {
        private const val BASE_URL = "https://bimasislam.kemenag.go.id/api/sihat"
        private const val REFERER = "https://bimasislam.kemenag.go.id/jadwal-sholat"
        private const val USER_AGENT =
            "jadwal-sholat-kemenag-android/1.0 (+https://github.com/cyplux/jadwal-sholat-kemenag)"

        private const val TTL_WILAYAH_MS = 7L * 24 * 3600 * 1000   // 7 hari
        private const val TTL_JADWAL_MS = 30L * 24 * 3600 * 1000   // 30 hari

        val KOLOM_WAKTU = listOf(
            "imsak", "subuh", "terbit", "dhuha",
            "dzuhur", "ashar", "maghrib", "isya"
        )

        val LABEL_WAKTU = mapOf(
            "imsak" to "Imsak",
            "subuh" to "Subuh",
            "terbit" to "Terbit",
            "dhuha" to "Dhuha",
            "dzuhur" to "Dzuhur",
            "ashar" to "Ashar",
            "maghrib" to "Maghrib",
            "isya" to "Isya"
        )

        val WAJIB = listOf("subuh", "dzuhur", "ashar", "maghrib", "isya")

        fun zonaWaktu(namaProvinsi: String): Pair<String, String> {
            val p = namaProvinsi.trim().uppercase(Locale.ROOT)
            val wit = listOf("MALUKU", "PAPUA")
            val wita = listOf(
                "BALI", "NUSA TENGGARA", "KALIMANTAN SELATAN", "KALIMANTAN TIMUR",
                "KALIMANTAN UTARA", "SULAWESI", "GORONTALO"
            )
            if (wit.any { p.startsWith(it) }) return "Asia/Jayapura" to "WIT"
            if (wita.any { p.startsWith(it) }) return "Asia/Makassar" to "WITA"
            return "Asia/Jakarta" to "WIB"
        }

        fun normalizeName(raw: String): String {
            var s = raw.trim().uppercase(Locale.ROOT).replace(Regex("\\s+"), " ")
            s = s.replace(Regex("^KAB(\\.\\s*|\\s+)"), "KABUPATEN ")
            s = s.replace(Regex("^(DKI|DAERAH KHUSUS)\\s+(?!IBUKOTA)"), "DAERAH KHUSUS IBUKOTA ")
            s = s.replace(Regex("^D\\.?\\s*I\\.?\\s+"), "DAERAH ISTIMEWA ")
            return s
        }

        fun samaNama(a: String, b: String): Boolean = normalizeName(a) == normalizeName(b)

        fun hariIni(namaProvinsi: String): String {
            val (tzId, _) = zonaWaktu(namaProvinsi)
            val sdf = SimpleDateFormat("yyyy-MM-dd", Locale.US)
            sdf.timeZone = TimeZone.getTimeZone(tzId)
            return sdf.format(Date())
        }

        fun formatTanggalIndonesia(yyyyMmDd: String): String {
            val parts = yyyyMmDd.split("-")
            if (parts.size != 3) return yyyyMmDd
            val bulanIndo = arrayOf(
                "", "Jan", "Feb", "Mar", "Apr", "Mei", "Jun",
                "Jul", "Agu", "Sep", "Okt", "Nov", "Des"
            )
            val hari = parts[2].toIntOrNull() ?: return yyyyMmDd
            val bulan = parts[1].toIntOrNull() ?: return yyyyMmDd
            val tahun = parts[0]
            val namaBulan = if (bulan in 1..12) bulanIndo[bulan] else parts[1]
            return "$hari $namaBulan $tahun"
        }

        /**
         * Menentukan sholat wajib berikutnya berdasarkan jam di zona wilayah jadwal.
         * Jika sudah melewati Isya, mengembalikan null (semua sholat hari ini sudah lewat).
         */
        fun findNextPrayer(daily: DailyPrayer): NextPrayerInfo? {
            val tz = TimeZone.getTimeZone(daily.timeZoneId)
            val nowCal = Calendar.getInstance(tz)
            val nowHHmm = String.format(
                Locale.US, "%02d:%02d",
                nowCal.get(Calendar.HOUR_OF_DAY),
                nowCal.get(Calendar.MINUTE)
            )
            for (key in WAJIB) {
                val timeStr = daily.waktu[key] ?: continue
                if (timeStr > nowHHmm) {
                    val parts = timeStr.split(":")
                    val targetCal = Calendar.getInstance(tz).apply {
                        set(Calendar.HOUR_OF_DAY, parts[0].toInt())
                        set(Calendar.MINUTE, parts[1].toInt())
                        set(Calendar.SECOND, 0)
                        set(Calendar.MILLISECOND, 0)
                    }
                    return NextPrayerInfo(
                        key = key,
                        label = LABEL_WAKTU[key] ?: key,
                        time = timeStr,
                        triggerAtMillis = targetCal.timeInMillis
                    )
                }
            }
            return null
        }

        /** Waktu tengah malam + 1 menit di zona wilayah untuk auto-refresh ganti hari. */
        fun nextMidnightMillis(timeZoneId: String): Long {
            val tz = TimeZone.getTimeZone(timeZoneId)
            return Calendar.getInstance(tz).apply {
                add(Calendar.DAY_OF_YEAR, 1)
                set(Calendar.HOUR_OF_DAY, 0)
                set(Calendar.MINUTE, 1)
                set(Calendar.SECOND, 0)
                set(Calendar.MILLISECOND, 0)
            }.timeInMillis
        }
    }

    private val cacheDir: File by lazy {
        File(context.cacheDir, "sihat_cache").apply { mkdirs() }
    }

    fun getProvinsi(forceRefresh: Boolean = false): List<RegionItem> {
        val raw = getCachedJson("provinsi", TTL_WILAYAH_MS, forceRefresh) {
            httpGet("provinsi")
        }
        return parseRegionList(raw)
    }

    fun getKabko(namaProvinsi: String, forceRefresh: Boolean = false): List<RegionItem> {
        val prov = findRegion(getProvinsi(false), namaProvinsi, "Provinsi")
        val key = "kabko_${slug(prov.name)}"
        val raw = getCachedJson(key, TTL_WILAYAH_MS, forceRefresh) {
            httpGet("kabko", mapOf("prov" to prov.id))
        }
        return parseRegionList(raw)
    }

    fun getDailyPrayer(
        namaProvinsi: String,
        namaKabko: String,
        forceRefresh: Boolean = false
    ): DailyPrayer {
        val (tzId, zona) = zonaWaktu(namaProvinsi)
        val tanggal = hariIni(namaProvinsi)
        val parts = tanggal.split("-")
        val tahun = parts[0].toInt()
        val bulan = parts[1].toInt()

        val cacheKey = String.format(
            Locale.US, "jadwal_%s_%s_%04d_%02d",
            slug(namaProvinsi), slug(namaKabko), tahun, bulan
        )

        val monthlyJson = getCachedJson(cacheKey, TTL_JADWAL_MS, forceRefresh) {
            try {
                fetchMonthlySchedule(namaProvinsi, namaKabko, tahun, bulan, refreshRegions = false)
            } catch (e: Exception) {
                // Token wilayah mungkin kedaluwarsa: segarkan daftar wilayah lalu coba sekali lagi.
                fetchMonthlySchedule(namaProvinsi, namaKabko, tahun, bulan, refreshRegions = true)
            }
        }

        val dataObj = monthlyJson.optJSONObject("data")
            ?: throw IllegalStateException("Data jadwal tidak ditemukan di respons.")
        val dayObj = dataObj.optJSONObject(tanggal)
            ?: throw IllegalStateException("Jadwal untuk tanggal $tanggal tidak tersedia.")

        val waktu = LinkedHashMap<String, String>()
        for (col in KOLOM_WAKTU) {
            val v = dayObj.optString(col, "")
            waktu[col] = if (v.matches(Regex("^\\d{2}:\\d{2}$"))) v else "--:--"
        }

        val provName = monthlyJson.optString("prov", namaProvinsi).ifBlank { namaProvinsi }
        val kabkoName = monthlyJson.optString("kabko", namaKabko).ifBlank { namaKabko }
        val (resolvedTz, resolvedZona) = zonaWaktu(provName)

        return DailyPrayer(
            provinsi = provName,
            kabko = kabkoName,
            tanggal = tanggal,
            zona = resolvedZona.ifBlank { zona },
            timeZoneId = resolvedTz.ifBlank { tzId },
            waktu = waktu
        )
    }

    private fun fetchMonthlySchedule(
        namaProvinsi: String,
        namaKabko: String,
        tahun: Int,
        bulan: Int,
        refreshRegions: Boolean
    ): JSONObject {
        val prov = findRegion(getProvinsi(refreshRegions), namaProvinsi, "Provinsi")
        val kabko = findRegion(getKabko(prov.name, refreshRegions), namaKabko, "Kab/Kota")
        val resp = httpGet(
            "jadwal",
            mapOf(
                "prov" to prov.id,
                "kabko" to kabko.id,
                "thn" to tahun.toString(),
                "bln" to String.format(Locale.US, "%02d", bulan)
            )
        )
        if (resp.optInt("status", 0) != 1 || resp.optJSONObject("data") == null) {
            val msg = resp.optString("message", "tanpa keterangan")
            throw IllegalStateException("API Kemenag menolak permintaan jadwal ($msg).")
        }
        return resp
    }

    private fun parseRegionList(json: JSONObject): List<RegionItem> {
        val arr: JSONArray = json.optJSONArray("data")
            ?: throw IllegalStateException("Format daftar wilayah tidak dikenali.")
        val list = ArrayList<RegionItem>(arr.length())
        for (i in 0 until arr.length()) {
            val item = arr.optJSONObject(i) ?: continue
            val id = item.optString("id", "")
            val name = item.optString("name", "").trim()
            if (id.isNotEmpty() && name.isNotEmpty()) {
                list.add(RegionItem(id, name))
            }
        }
        if (list.isEmpty()) throw IllegalStateException("Daftar wilayah kosong.")
        return list
    }

    private fun findRegion(list: List<RegionItem>, target: String, label: String): RegionItem {
        return list.firstOrNull { samaNama(it.name, target) }
            ?: throw IllegalArgumentException("$label \"$target\" tidak ditemukan.")
    }

    private fun getCachedJson(
        key: String,
        ttlMs: Long,
        forceRefresh: Boolean,
        fetcher: () -> JSONObject
    ): JSONObject {
        val file = File(cacheDir, "$key.json")
        if (!forceRefresh && file.exists() && (System.currentTimeMillis() - file.lastModified()) < ttlMs) {
            runCatching { return JSONObject(file.readText(Charsets.UTF_8)) }
        }
        return try {
            val fresh = fetcher()
            val tmp = File(cacheDir, "$key.tmp")
            tmp.writeText(fresh.toString(), Charsets.UTF_8)
            tmp.renameTo(file)
            fresh
        } catch (e: Exception) {
            // Fallback ke cache lama bila offline / server Kemenag sedang gangguan
            if (file.exists()) {
                runCatching { return JSONObject(file.readText(Charsets.UTF_8)) }
            }
            throw e
        }
    }

    private fun httpGet(path: String, params: Map<String, String> = emptyMap()): JSONObject {
        val urlBuilder = StringBuilder("$BASE_URL/$path")
        if (params.isNotEmpty()) {
            urlBuilder.append("?")
            urlBuilder.append(
                params.entries.joinToString("&") { (k, v) ->
                    "${URLEncoder.encode(k, "UTF-8")}=${URLEncoder.encode(v, "UTF-8")}"
                }
            )
        }
        val conn = (URL(urlBuilder.toString()).openConnection() as HttpURLConnection).apply {
            requestMethod = "GET"
            connectTimeout = 10_000
            readTimeout = 20_000
            instanceFollowRedirects = false
            setRequestProperty("Accept", "application/json")
            setRequestProperty("Accept-Language", "id-ID,id;q=0.9")
            setRequestProperty("Referer", REFERER)
            setRequestProperty("User-Agent", USER_AGENT)
        }
        try {
            val code = conn.responseCode
            if (code != HttpURLConnection.HTTP_OK) {
                throw IllegalStateException("Server Kemenag membalas HTTP $code untuk /$path.")
            }
            val body = conn.inputStream.bufferedReader(Charsets.UTF_8).use { it.readText() }
            return JSONObject(body)
        } finally {
            conn.disconnect()
        }
    }

    private fun slug(s: String): String {
        return s.trim()
            .uppercase(Locale.ROOT)
            .replace(Regex("[^A-Z0-9]+"), "-")
            .trim('-')
            .lowercase(Locale.ROOT)
            .ifEmpty { "x" }
    }
}
