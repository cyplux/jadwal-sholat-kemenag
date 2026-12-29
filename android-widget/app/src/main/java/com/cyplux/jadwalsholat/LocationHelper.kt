package com.cyplux.jadwalsholat

import android.annotation.SuppressLint
import android.content.Context
import android.location.Location
import android.location.LocationManager
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.util.Locale
import kotlin.math.round

/**
 * Deteksi wilayah pengguna menggunakan koordinat kasar (tanpa Play Services)
 * lalu mencocokkan nama wilayah lewat OpenStreetMap Nominatim ke daftar resmi Kemenag,
 * mengikuti cara kerja lokasi.js di repo ini.
 */
object LocationHelper {

    data class DetectedRegion(val provinsi: String, val kabko: String)

    @SuppressLint("MissingPermission")
    fun getLastKnownLocation(context: Context): Location? {
        val lm = context.getSystemService(Context.LOCATION_SERVICE) as? LocationManager ?: return null
        val providers = listOf(
            LocationManager.NETWORK_PROVIDER,
            LocationManager.GPS_PROVIDER,
            LocationManager.PASSIVE_PROVIDER
        )
        var best: Location? = null
        for (p in providers) {
            val loc = runCatching { lm.getLastKnownLocation(p) }.getOrNull() ?: continue
            if (best == null || loc.time > best.time) {
                best = loc
            }
        }
        return best
    }

    fun detectRegion(context: Context, client: KemenagSihatClient): DetectedRegion {
        val loc = getLastKnownLocation(context)
            ?: throw IllegalStateException("Lokasi belum tersedia. Pastikan GPS/Lokasi aktif lalu coba lagi.")

        // Bulatkan ke ~100 meter seperti di lokasi.js
        val lat = round(loc.latitude * 1000.0) / 1000.0
        val lon = round(loc.longitude * 1000.0) / 1000.0

        val url = "https://nominatim.openstreetmap.org/reverse?format=jsonv2" +
            "&lat=$lat&lon=$lon&zoom=10&addressdetails=1&accept-language=id"
        val conn = (URL(url).openConnection() as HttpURLConnection).apply {
            requestMethod = "GET"
            connectTimeout = 10_000
            readTimeout = 15_000
            setRequestProperty(
                "User-Agent",
                "jadwal-sholat-kemenag-android/1.0 (+https://github.com/cyplux/jadwal-sholat-kemenag)"
            )
            setRequestProperty("Accept", "application/json")
        }

        val addr = try {
            if (conn.responseCode != HttpURLConnection.HTTP_OK) {
                throw IllegalStateException("Gagal mengenali nama wilayah (HTTP ${conn.responseCode}).")
            }
            val body = conn.inputStream.bufferedReader(Charsets.UTF_8).use { it.readText() }
            JSONObject(body).optJSONObject("address")
                ?: throw IllegalStateException("Alamat tidak ditemukan untuk koordinat Anda.")
        } finally {
            conn.disconnect()
        }

        val stateCandidates = listOf(
            addr.optString("state", ""),
            addr.optString("region", ""),
            addr.optString("province", "")
        ).filter { it.isNotBlank() }

        val cityCandidates = listOf(
            addr.optString("city", ""),
            addr.optString("county", ""),
            addr.optString("regency", ""),
            addr.optString("municipality", ""),
            addr.optString("town", ""),
            addr.optString("state_district", "")
        ).filter { it.isNotBlank() }

        val provinces = client.getProvinsi()
        val matchedProv = matchBest(provinces.map { it.name }, stateCandidates)
            ?: throw IllegalStateException("Provinsi tidak dikenali di daftar Kemenag.")

        val kabkos = client.getKabko(matchedProv)
        val matchedKabko = matchBest(kabkos.map { it.name }, cityCandidates)
            ?: throw IllegalStateException("Kab/kota di $matchedProv belum dikenali. Silakan pilih manual.")

        return DetectedRegion(matchedProv, matchedKabko)
    }

    private fun clean(s: String): String {
        return s.uppercase(Locale.ROOT)
            .replace(Regex("^(PROVINSI|DAERAH KHUSUS IBUKOTA|DKI|DAERAH ISTIMEWA|DI|KABUPATEN|KAB\\.?|KOTA|ADMINISTRASI)\\s+"), "")
            .replace(Regex("[^A-Z0-9 ]"), " ")
            .replace(Regex("\\s+"), " ")
            .trim()
    }

    private fun matchBest(officialList: List<String>, candidates: List<String>): String? {
        for (cand in candidates) {
            val c = clean(cand)
            if (c.isEmpty()) continue
            // 1. Cocok persis setelah dibersihkan
            officialList.firstOrNull { clean(it) == c }?.let { return it }
            // 2. Cocok mengandung (mis. "Jakarta Selatan" -> "KOTA ADM. JAKARTA SELATAN")
            officialList.firstOrNull { clean(it).contains(c) || c.contains(clean(it)) }?.let { return it }
        }
        return null
    }
}
