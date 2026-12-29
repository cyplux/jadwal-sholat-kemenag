package com.cyplux.jadwalsholat

import android.Manifest
import android.appwidget.AppWidgetManager
import android.content.ComponentName
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import android.view.View
import android.widget.AdapterView
import android.widget.ArrayAdapter
import android.widget.LinearLayout
import android.widget.Spinner
import android.widget.TextView
import android.widget.Toast
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat
import com.google.android.material.button.MaterialButton
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

class MainActivity : AppCompatActivity() {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)
    private lateinit var prefs: PrayerPrefs
    private lateinit var client: KemenagSihatClient

    private lateinit var tvCity: TextView
    private lateinit var tvSubtitle: TextView
    private lateinit var tvNextPill: TextView
    private lateinit var tvStatus: TextView
    private lateinit var spinnerProv: Spinner
    private lateinit var spinnerKabko: Spinner
    private lateinit var btnDetect: MaterialButton
    private lateinit var btnSave: MaterialButton
    private lateinit var btnPinWidget: MaterialButton

    private var provinces: List<String> = emptyList()
    private var kabkos: List<String> = emptyList()
    private var suppressProvListener = false

    private data class AppTileViews(
        val container: LinearLayout,
        val label: TextView,
        val value: TextView
    )

    private lateinit var tileViews: Map<String, AppTileViews>

    private val requestLocationPermission = registerForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) {
            runDetectLocation()
        } else {
            tvStatus.text = "Izin lokasi ditolak. Silakan pilih provinsi & kab/kota secara manual."
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_main)

        prefs = PrayerPrefs(this)
        client = KemenagSihatClient(applicationContext)

        tvCity = findViewById(R.id.app_tv_city)
        tvSubtitle = findViewById(R.id.app_tv_subtitle)
        tvNextPill = findViewById(R.id.app_tv_next_pill)
        tvStatus = findViewById(R.id.tv_status)
        spinnerProv = findViewById(R.id.spinner_provinsi)
        spinnerKabko = findViewById(R.id.spinner_kabko)
        btnDetect = findViewById(R.id.btn_detect_location)
        btnSave = findViewById(R.id.btn_save_refresh)
        btnPinWidget = findViewById(R.id.btn_pin_widget)

        tileViews = mapOf(
            "imsak" to AppTileViews(findViewById(R.id.app_tile_imsak), findViewById(R.id.app_lbl_imsak), findViewById(R.id.app_val_imsak)),
            "subuh" to AppTileViews(findViewById(R.id.app_tile_subuh), findViewById(R.id.app_lbl_subuh), findViewById(R.id.app_val_subuh)),
            "terbit" to AppTileViews(findViewById(R.id.app_tile_terbit), findViewById(R.id.app_lbl_terbit), findViewById(R.id.app_val_terbit)),
            "dhuha" to AppTileViews(findViewById(R.id.app_tile_dhuha), findViewById(R.id.app_lbl_dhuha), findViewById(R.id.app_val_dhuha)),
            "dzuhur" to AppTileViews(findViewById(R.id.app_tile_dzuhur), findViewById(R.id.app_lbl_dzuhur), findViewById(R.id.app_val_dzuhur)),
            "ashar" to AppTileViews(findViewById(R.id.app_tile_ashar), findViewById(R.id.app_lbl_ashar), findViewById(R.id.app_val_ashar)),
            "maghrib" to AppTileViews(findViewById(R.id.app_tile_maghrib), findViewById(R.id.app_lbl_maghrib), findViewById(R.id.app_val_maghrib)),
            "isya" to AppTileViews(findViewById(R.id.app_tile_isya), findViewById(R.id.app_lbl_isya), findViewById(R.id.app_val_isya))
        )

        spinnerProv.onItemSelectedListener = object : AdapterView.OnItemSelectedListener {
            override fun onItemSelected(parent: AdapterView<*>?, view: View?, pos: Int, id: Long) {
                if (suppressProvListener || pos !in provinces.indices) return
                loadKabkoList(provinces[pos], selectTarget = null)
            }

            override fun onNothingSelected(parent: AdapterView<*>?) = Unit
        }

        btnSave.setOnClickListener {
            val prov = provinces.getOrNull(spinnerProv.selectedItemPosition) ?: prefs.provinsi
            val kabko = kabkos.getOrNull(spinnerKabko.selectedItemPosition) ?: prefs.kabko
            prefs.saveLocation(prov, kabko, autoDetected = false)
            loadPrayerSchedule(forceRefresh = true)
            PrayerWidgetProvider.triggerUpdateAll(this, forceRefresh = false)
            Toast.makeText(this, "Lokasi disimpan & widget diperbarui", Toast.LENGTH_SHORT).show()
        }

        btnDetect.setOnClickListener {
            if (ContextCompat.checkSelfPermission(this, Manifest.permission.ACCESS_COARSE_LOCATION)
                == PackageManager.PERMISSION_GRANTED
            ) {
                runDetectLocation()
            } else {
                requestLocationPermission.launch(Manifest.permission.ACCESS_COARSE_LOCATION)
            }
        }

        btnPinWidget.setOnClickListener { pinWidgetToHomeScreen() }

        loadInitialData()
    }

    override fun onDestroy() {
        super.onDestroy()
        scope.cancel()
    }

    private fun loadInitialData() {
        loadPrayerSchedule(forceRefresh = false)
        scope.launch {
            tvStatus.text = "Memuat daftar provinsi Kemenag…"
            try {
                val list = withContext(Dispatchers.IO) { client.getProvinsi().map { it.name } }
                provinces = list
                suppressProvListener = true
                spinnerProv.adapter = ArrayAdapter(
                    this@MainActivity,
                    android.R.layout.simple_spinner_dropdown_item,
                    provinces
                )
                val savedIdx = provinces.indexOfFirst { KemenagSihatClient.samaNama(it, prefs.provinsi) }
                    .takeIf { it >= 0 } ?: 0
                spinnerProv.setSelection(savedIdx, false)
                suppressProvListener = false
                loadKabkoList(provinces[savedIdx], selectTarget = prefs.kabko)
            } catch (e: Exception) {
                tvStatus.text = "Gagal memuat daftar wilayah: ${e.message}"
            }
        }
    }

    private fun loadKabkoList(provName: String, selectTarget: String?) {
        scope.launch {
            tvStatus.text = "Memuat kabupaten/kota di $provName…"
            try {
                val list = withContext(Dispatchers.IO) { client.getKabko(provName).map { it.name } }
                kabkos = list
                spinnerKabko.adapter = ArrayAdapter(
                    this@MainActivity,
                    android.R.layout.simple_spinner_dropdown_item,
                    kabkos
                )
                val targetIdx = if (selectTarget != null) {
                    kabkos.indexOfFirst { KemenagSihatClient.samaNama(it, selectTarget) }.takeIf { it >= 0 } ?: 0
                } else {
                    0
                }
                spinnerKabko.setSelection(targetIdx, false)
                tvStatus.text = "Siap. Pilih wilayah lalu tekan Simpan & Muat."
            } catch (e: Exception) {
                tvStatus.text = "Gagal memuat kab/kota: ${e.message}"
            }
        }
    }

    private fun loadPrayerSchedule(forceRefresh: Boolean) {
        scope.launch {
            tvSubtitle.text = "Memuat jadwal hari ini…"
            try {
                val daily = withContext(Dispatchers.IO) {
                    client.getDailyPrayer(prefs.provinsi, prefs.kabko, forceRefresh)
                }
                renderDaily(daily)
                PrayerWidgetProvider.triggerUpdateAll(this@MainActivity, forceRefresh = false)
            } catch (e: Exception) {
                tvCity.text = prefs.kabko
                tvSubtitle.text = "Gagal memuat: ${e.message}"
                tvNextPill.text = "Offline"
            }
        }
    }

    private fun renderDaily(daily: DailyPrayer) {
        tvCity.text = daily.kabko
        val dateStr = KemenagSihatClient.formatTanggalIndonesia(daily.tanggal)
        tvSubtitle.text = "$dateStr · ${daily.zona} · ${daily.provinsi}"

        val next = KemenagSihatClient.findNextPrayer(daily)
        tvNextPill.text = if (next != null) {
            "Berikutnya: ${next.label} ${next.time}"
        } else {
            "Selesai hari ini"
        }

        val colorPrimary = ContextCompat.getColor(this, R.color.text_primary)
        val colorSecondary = ContextCompat.getColor(this, R.color.text_secondary)
        val colorActiveText = ContextCompat.getColor(this, R.color.teal_on_active)
        val colorActiveLabel = ContextCompat.getColor(this, R.color.teal_label_on_active)

        for ((key, tv) in tileViews) {
            tv.value.text = daily.waktu[key] ?: "--:--"
            val isNext = (next != null && next.key == key)
            if (isNext) {
                tv.container.setBackgroundResource(R.drawable.bg_tile_active)
                tv.label.setTextColor(colorActiveLabel)
                tv.value.setTextColor(colorActiveText)
            } else {
                tv.container.setBackgroundResource(R.drawable.bg_tile_normal)
                tv.label.setTextColor(colorSecondary)
                tv.value.setTextColor(colorPrimary)
            }
        }
    }

    private fun runDetectLocation() {
        scope.launch {
            tvStatus.text = "Mendeteksi lokasi Anda…"
            btnDetect.isEnabled = false
            try {
                val detected = withContext(Dispatchers.IO) {
                    LocationHelper.detectRegion(applicationContext, client)
                }
                prefs.saveLocation(detected.provinsi, detected.kabko, autoDetected = true)
                val provIdx = provinces.indexOfFirst { KemenagSihatClient.samaNama(it, detected.provinsi) }
                if (provIdx >= 0) {
                    suppressProvListener = true
                    spinnerProv.setSelection(provIdx, false)
                    suppressProvListener = false
                    loadKabkoList(provinces[provIdx], selectTarget = detected.kabko)
                }
                tvStatus.text = "Lokasi terdeteksi: ${detected.kabko}, ${detected.provinsi}"
                loadPrayerSchedule(forceRefresh = false)
            } catch (e: Exception) {
                tvStatus.text = "Deteksi lokasi gagal: ${e.message}"
            } finally {
                btnDetect.isEnabled = true
            }
        }
    }

    private fun pinWidgetToHomeScreen() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val manager = getSystemService(AppWidgetManager::class.java)
            val provider = ComponentName(this, PrayerWidgetProvider::class.java)
            if (manager != null && manager.isRequestPinAppWidgetSupported) {
                manager.requestPinAppWidget(provider, null, null)
                return
            }
        }
        Toast.makeText(
            this,
            "Tekan lama di layar utama HP → Widget → Jadwal Sholat Kemenag",
            Toast.LENGTH_LONG
        ).show()
    }
}
