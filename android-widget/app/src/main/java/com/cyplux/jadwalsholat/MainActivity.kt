package com.cyplux.jadwalsholat

import android.Manifest
import android.appwidget.AppWidgetManager
import android.content.ComponentName
import android.content.pm.PackageManager
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.os.Build
import android.os.Bundle
import android.view.Gravity
import android.view.View
import android.widget.AdapterView
import android.widget.ArrayAdapter
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.Spinner
import android.widget.TextView
import android.widget.Toast
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity
import androidx.appcompat.app.AppCompatDelegate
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

    private lateinit var tvDateFull: TextView
    private lateinit var tvSunnah: TextView
    private lateinit var tvStatus: TextView
    private lateinit var previewBg: ImageView
    private lateinit var previewCity: TextView
    private lateinit var previewHijri: TextView
    private lateinit var themePickerRow: LinearLayout
    private lateinit var spinnerProv: Spinner
    private lateinit var spinnerKabko: Spinner
    private lateinit var btnToggleAppMode: MaterialButton
    private lateinit var btnDetect: MaterialButton
    private lateinit var btnSave: MaterialButton
    private lateinit var btnPinWidget: MaterialButton

    private var provinces: List<String> = emptyList()
    private var kabkos: List<String> = emptyList()
    private var lastSelectedProvPos = -1
    private var kabkoLoadJob: kotlinx.coroutines.Job? = null
    private var currentDaily: DailyPrayer? = null

    private data class ColViews(
        val container: LinearLayout,
        val label: TextView,
        val value: TextView
    )

    private lateinit var colViews: Map<String, ColViews>

    private val requestLocationPermission = registerForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) {
            runDetectLocation()
        } else {
            tvStatus.text = "Izin lokasi ditolak. Pilih wilayah secara manual."
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        prefs = PrayerPrefs(this)
        applyAppThemeMode(prefs.appThemeMode)
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_main)

        client = KemenagSihatClient(applicationContext)

        tvDateFull = findViewById(R.id.app_tv_date_full)
        tvSunnah = findViewById(R.id.app_tv_sunnah)
        tvStatus = findViewById(R.id.tv_status)
        previewBg = findViewById(R.id.preview_bg)
        previewCity = findViewById(R.id.preview_tv_city)
        previewHijri = findViewById(R.id.preview_tv_hijri)
        themePickerRow = findViewById(R.id.theme_picker_row)
        spinnerProv = findViewById(R.id.spinner_provinsi)
        spinnerKabko = findViewById(R.id.spinner_kabko)
        btnToggleAppMode = findViewById(R.id.btn_toggle_app_mode)
        btnDetect = findViewById(R.id.btn_detect_location)
        btnSave = findViewById(R.id.btn_save_refresh)
        btnPinWidget = findViewById(R.id.btn_pin_widget)

        colViews = mapOf(
            "subuh" to ColViews(findViewById(R.id.app_col_subuh), findViewById(R.id.app_lbl_subuh), findViewById(R.id.app_val_subuh)),
            "terbit" to ColViews(findViewById(R.id.app_col_terbit), findViewById(R.id.app_lbl_terbit), findViewById(R.id.app_val_terbit)),
            "dzuhur" to ColViews(findViewById(R.id.app_col_dzuhur), findViewById(R.id.app_lbl_dzuhur), findViewById(R.id.app_val_dzuhur)),
            "ashar" to ColViews(findViewById(R.id.app_col_ashar), findViewById(R.id.app_lbl_ashar), findViewById(R.id.app_val_ashar)),
            "maghrib" to ColViews(findViewById(R.id.app_col_maghrib), findViewById(R.id.app_lbl_maghrib), findViewById(R.id.app_val_maghrib)),
            "isya" to ColViews(findViewById(R.id.app_col_isya), findViewById(R.id.app_lbl_isya), findViewById(R.id.app_val_isya))
        )

        updateAppModeButtonLabel()
        btnToggleAppMode.setOnClickListener {
            val nextMode = (prefs.appThemeMode + 1) % 3
            prefs.appThemeMode = nextMode
            updateAppModeButtonLabel()
            applyAppThemeMode(nextMode)
        }

        buildThemePicker()
        renderPreviewTheme(prefs.widgetTheme)

        spinnerProv.onItemSelectedListener = object : AdapterView.OnItemSelectedListener {
            override fun onItemSelected(parent: AdapterView<*>?, view: View?, pos: Int, id: Long) {
                if (pos == lastSelectedProvPos || pos !in provinces.indices) return
                lastSelectedProvPos = pos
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

    private fun applyAppThemeMode(mode: Int) {
        val delegateMode = when (mode) {
            1 -> AppCompatDelegate.MODE_NIGHT_NO
            2 -> AppCompatDelegate.MODE_NIGHT_YES
            else -> AppCompatDelegate.MODE_NIGHT_FOLLOW_SYSTEM
        }
        AppCompatDelegate.setDefaultNightMode(delegateMode)
    }

    private fun updateAppModeButtonLabel() {
        btnToggleAppMode.text = when (prefs.appThemeMode) {
            1 -> "Terang"
            2 -> "Gelap"
            else -> "Otomatis"
        }
    }

    private fun buildThemePicker() {
        themePickerRow.removeAllViews()
        val selected = prefs.widgetTheme
        val density = resources.displayMetrics.density
        val cardW = (118 * density).toInt()
        val thumbH = (56 * density).toInt()
        val gap = (10 * density).toInt()
        val pad = (4 * density).toInt()

        for (theme in WidgetTheme.entries) {
            val isSelected = (theme == selected)
            val card = LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL
                gravity = Gravity.CENTER_HORIZONTAL
                setPadding(pad, pad, pad, (8 * density).toInt())
                layoutParams = LinearLayout.LayoutParams(cardW, LinearLayout.LayoutParams.WRAP_CONTENT).apply {
                    marginEnd = gap
                }
                background = GradientDrawable().apply {
                    cornerRadius = 14 * density
                    setColor(ContextCompat.getColor(this@MainActivity, R.color.bg_card))
                    setStroke(
                        if (isSelected) (2 * density).toInt() else (1 * density).toInt(),
                        if (isSelected) ContextCompat.getColor(this@MainActivity, R.color.teal_primary)
                        else ContextCompat.getColor(this@MainActivity, R.color.border_card)
                    )
                }
                setOnClickListener {
                    prefs.widgetTheme = theme
                    buildThemePicker()
                    renderPreviewTheme(theme)
                    currentDaily?.let { renderDaily(it) }
                    PrayerWidgetProvider.triggerUpdateAll(this@MainActivity, forceRefresh = false)
                }
            }

            val thumb = ImageView(this).apply {
                layoutParams = FrameLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT,
                    thumbH
                )
                scaleType = ImageView.ScaleType.CENTER_CROP
                setImageBitmap(theme.renderPreviewThumb(this@MainActivity, 320, 140, 26f))
            }

            val title = TextView(this).apply {
                text = theme.title
                textSize = 11f
                setTypeface(null, if (isSelected) Typeface.BOLD else Typeface.NORMAL)
                setTextColor(
                    ContextCompat.getColor(
                        this@MainActivity,
                        if (isSelected) R.color.teal_primary else R.color.text_primary
                    )
                )
                gravity = Gravity.CENTER
                setPadding(0, (6 * density).toInt(), 0, 0)
            }

            card.addView(thumb)
            card.addView(title)
            themePickerRow.addView(card)
        }
    }

    private fun renderPreviewTheme(theme: WidgetTheme) {
        previewBg.setImageBitmap(theme.renderPreviewThumb(this, 960, 280, 52f))
        val shadowColor = if (theme.isLightSurface) Color.TRANSPARENT else Color.parseColor("#66000000")
        val shadowRadius = if (theme.isLightSurface) 0f else 2f

        previewCity.setTextColor(theme.textSecondaryColor)
        previewCity.setShadowLayer(shadowRadius, 0f, 1f, shadowColor)
        previewHijri.setTextColor(theme.textSecondaryColor)
        previewHijri.setShadowLayer(shadowRadius, 0f, 1f, shadowColor)

        for ((_, col) in colViews) {
            col.label.setShadowLayer(shadowRadius, 0f, 1f, shadowColor)
            col.value.setShadowLayer(shadowRadius, 0f, 1f, shadowColor)
            col.label.setTextColor(theme.textPrimaryColor)
            col.value.setTextColor(theme.textPrimaryColor)
        }
    }

    private fun loadInitialData() {
        loadPrayerSchedule(forceRefresh = false)
        scope.launch {
            tvStatus.text = "Memuat daftar provinsi…"
            try {
                val list = withContext(Dispatchers.IO) { client.getProvinsi().map { it.name } }
                provinces = list
                val savedIdx = provinces.indexOfFirst { KemenagSihatClient.samaNama(it, prefs.provinsi) }
                    .takeIf { it >= 0 } ?: 0
                lastSelectedProvPos = savedIdx
                spinnerProv.adapter = ArrayAdapter(
                    this@MainActivity,
                    android.R.layout.simple_spinner_dropdown_item,
                    provinces
                )
                spinnerProv.setSelection(savedIdx, false)
                loadKabkoList(provinces[savedIdx], selectTarget = prefs.kabko)
            } catch (e: Exception) {
                tvStatus.text = "Gagal memuat wilayah: ${e.message}"
            }
        }
    }

    private fun loadKabkoList(provName: String, selectTarget: String?) {
        kabkoLoadJob?.cancel()
        kabkoLoadJob = scope.launch {
            tvStatus.text = "Memuat kabupaten/kota…"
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
                tvStatus.text = "Siap. Ketuk tema di atas untuk langsung mengganti tampilan widget."
            } catch (e: kotlinx.coroutines.CancellationException) {
                throw e
            } catch (e: Exception) {
                tvStatus.text = "Gagal memuat kab/kota: ${e.message}"
            }
        }
    }

    private fun loadPrayerSchedule(forceRefresh: Boolean) {
        scope.launch {
            try {
                val daily = withContext(Dispatchers.IO) {
                    client.getDailyPrayer(prefs.provinsi, prefs.kabko, forceRefresh)
                }
                currentDaily = daily
                renderDaily(daily)
                PrayerWidgetProvider.triggerUpdateAll(this@MainActivity, forceRefresh = false)
            } catch (e: Exception) {
                previewCity.text = PrayerPrefs.formatShortCity(prefs.kabko)
                previewHijri.text = "Offline"
                tvStatus.text = "Gagal memuat jadwal: ${e.message}"
            }
        }
    }

    private fun renderDaily(daily: DailyPrayer) {
        val theme = prefs.widgetTheme
        renderPreviewTheme(theme)

        val dateIndo = KemenagSihatClient.formatTanggalIndonesia(daily.tanggal)
        val hijri = HijriDateHelper.fromGregorian(daily.tanggal, daily.timeZoneId)
        tvDateFull.text = "$dateIndo · $hijri · ${daily.zona}"

        previewCity.text = PrayerPrefs.formatShortCity(daily.kabko)
        previewHijri.text = hijri

        val imsak = daily.waktu["imsak"] ?: "--:--"
        val dhuha = daily.waktu["dhuha"] ?: "--:--"
        tvSunnah.text = "Imsak $imsak   ·   Dhuha $dhuha"

        val next = KemenagSihatClient.findNextPrayer(daily)
        val activePillRes = if (theme.isLightSurface) {
            R.drawable.bg_active_prayer_pill_light
        } else {
            R.drawable.bg_active_prayer_pill
        }

        for ((key, col) in colViews) {
            col.value.text = daily.waktu[key] ?: "--:--"
            val isNext = (next != null && next.key == key)
            if (isNext) {
                col.container.setBackgroundResource(activePillRes)
                col.label.setTextColor(theme.activeAccentColor)
                col.value.setTextColor(theme.activeAccentColor)
            } else {
                col.container.setBackgroundResource(0)
                col.label.setTextColor(theme.textPrimaryColor)
                col.value.setTextColor(theme.textPrimaryColor)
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
                    lastSelectedProvPos = provIdx
                    spinnerProv.setSelection(provIdx, false)
                    loadKabkoList(provinces[provIdx], selectTarget = detected.kabko)
                }
                tvStatus.text = "Lokasi terdeteksi: ${PrayerPrefs.formatShortCity(detected.kabko)}"
                loadPrayerSchedule(forceRefresh = false)
            } catch (e: Exception) {
                tvStatus.text = "Deteksi gagal: ${e.message}"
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
