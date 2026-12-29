package com.cyplux.jadwalsholat

import android.app.AlarmManager
import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.widget.RemoteViews
import androidx.core.content.ContextCompat
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

class PrayerWidgetProvider : AppWidgetProvider() {

    companion object {
        const val ACTION_REFRESH = "com.cyplux.jadwalsholat.ACTION_REFRESH"
        const val ACTION_TICK = "com.cyplux.jadwalsholat.ACTION_TICK"

        private data class TileIds(val containerId: Int, val labelId: Int, val valueId: Int)

        private val TILES = mapOf(
            "imsak" to TileIds(R.id.tile_imsak, R.id.lbl_imsak, R.id.val_imsak),
            "subuh" to TileIds(R.id.tile_subuh, R.id.lbl_subuh, R.id.val_subuh),
            "terbit" to TileIds(R.id.tile_terbit, R.id.lbl_terbit, R.id.val_terbit),
            "dhuha" to TileIds(R.id.tile_dhuha, R.id.lbl_dhuha, R.id.val_dhuha),
            "dzuhur" to TileIds(R.id.tile_dzuhur, R.id.lbl_dzuhur, R.id.val_dzuhur),
            "ashar" to TileIds(R.id.tile_ashar, R.id.lbl_ashar, R.id.val_ashar),
            "maghrib" to TileIds(R.id.tile_maghrib, R.id.lbl_maghrib, R.id.val_maghrib),
            "isya" to TileIds(R.id.tile_isya, R.id.lbl_isya, R.id.val_isya)
        )

        fun triggerUpdateAll(context: Context, forceRefresh: Boolean = false) {
            val intent = Intent(context, PrayerWidgetProvider::class.java).apply {
                action = if (forceRefresh) ACTION_REFRESH else ACTION_TICK
            }
            context.sendBroadcast(intent)
        }
    }

    override fun onUpdate(
        context: Context,
        appWidgetManager: AppWidgetManager,
        appWidgetIds: IntArray
    ) {
        updateWidgetsAsync(context, appWidgetManager, appWidgetIds, forceRefresh = false)
    }

    override fun onReceive(context: Context, intent: Intent) {
        super.onReceive(context, intent)
        val action = intent.action ?: return
        val shouldHandle = action == ACTION_REFRESH ||
            action == ACTION_TICK ||
            action == Intent.ACTION_TIME_CHANGED ||
            action == Intent.ACTION_DATE_CHANGED ||
            action == Intent.ACTION_TIMEZONE_CHANGED

        if (shouldHandle) {
            val manager = AppWidgetManager.getInstance(context)
            val ids = manager.getAppWidgetIds(ComponentName(context, PrayerWidgetProvider::class.java))
            if (ids.isNotEmpty()) {
                updateWidgetsAsync(context, manager, ids, forceRefresh = (action == ACTION_REFRESH))
            }
        }
    }

    override fun onDisabled(context: Context) {
        super.onDisabled(context)
        cancelNextAlarm(context)
    }

    private fun updateWidgetsAsync(
        context: Context,
        manager: AppWidgetManager,
        widgetIds: IntArray,
        forceRefresh: Boolean
    ) {
        val pendingResult = goAsync()
        val appContext = context.applicationContext

        CoroutineScope(Dispatchers.IO).launch {
            try {
                val prefs = PrayerPrefs(appContext)
                val client = KemenagSihatClient(appContext)
                val daily = client.getDailyPrayer(prefs.provinsi, prefs.kabko, forceRefresh)
                val views = buildSuccessViews(appContext, daily, prefs.isAutoLocation)
                for (id in widgetIds) {
                    manager.updateAppWidget(id, views)
                }
                scheduleNextTick(appContext, daily)
            } catch (e: Exception) {
                val prefs = PrayerPrefs(appContext)
                val views = buildErrorViews(appContext, prefs.kabko, e.message ?: "Gagal memuat")
                for (id in widgetIds) {
                    manager.updateAppWidget(id, views)
                }
            } finally {
                pendingResult.finish()
            }
        }
    }

    private fun buildSuccessViews(
        context: Context,
        daily: DailyPrayer,
        autoLoc: Boolean
    ): RemoteViews {
        val views = RemoteViews(context.packageName, R.layout.widget_prayer)
        wireClickActions(context, views)

        views.setTextViewText(R.id.tv_city, daily.kabko)
        val dateStr = KemenagSihatClient.formatTanggalIndonesia(daily.tanggal)
        val locTag = if (autoLoc) " · GPS" else ""
        views.setTextViewText(R.id.tv_date_zone, "$dateStr · ${daily.zona}$locTag")

        val next = KemenagSihatClient.findNextPrayer(daily)
        val badgeText = if (next != null) {
            "Berikutnya: ${next.label} ${next.time}"
        } else {
            "Selesai hari ini"
        }
        views.setTextViewText(R.id.tv_next_badge, badgeText)

        val colorPrimary = ContextCompat.getColor(context, R.color.text_primary)
        val colorSecondary = ContextCompat.getColor(context, R.color.text_secondary)
        val colorActiveText = ContextCompat.getColor(context, R.color.teal_on_active)
        val colorActiveLabel = ContextCompat.getColor(context, R.color.teal_label_on_active)

        for ((key, tile) in TILES) {
            val timeStr = daily.waktu[key] ?: "--:--"
            views.setTextViewText(tile.valueId, timeStr)
            val isNext = (next != null && next.key == key)
            if (isNext) {
                views.setInt(tile.containerId, "setBackgroundResource", R.drawable.bg_tile_active)
                views.setTextColor(tile.labelId, colorActiveLabel)
                views.setTextColor(tile.valueId, colorActiveText)
            } else {
                views.setInt(tile.containerId, "setBackgroundResource", R.drawable.bg_tile_normal)
                views.setTextColor(tile.labelId, colorSecondary)
                views.setTextColor(tile.valueId, colorPrimary)
            }
        }

        views.setTextViewText(R.id.tv_footer, "SIHAT Bimas Islam Kemenag RI")
        return views
    }

    private fun buildErrorViews(
        context: Context,
        kabko: String,
        errorMsg: String
    ): RemoteViews {
        val views = RemoteViews(context.packageName, R.layout.widget_prayer)
        wireClickActions(context, views)
        views.setTextViewText(R.id.tv_city, kabko)
        views.setTextViewText(R.id.tv_date_zone, "Offline / gagal memuat")
        views.setTextViewText(R.id.tv_next_badge, "Ketuk ↻")
        views.setTextViewText(R.id.tv_footer, errorMsg)
        return views
    }

    private fun wireClickActions(context: Context, views: RemoteViews) {
        val openAppIntent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        val openAppPending = PendingIntent.getActivity(
            context,
            100,
            openAppIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        views.setOnClickPendingIntent(R.id.widget_root, openAppPending)

        val refreshIntent = Intent(context, PrayerWidgetProvider::class.java).apply {
            action = ACTION_REFRESH
        }
        val refreshPending = PendingIntent.getBroadcast(
            context,
            101,
            refreshIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        views.setOnClickPendingIntent(R.id.btn_refresh, refreshPending)
    }

    private fun scheduleNextTick(context: Context, daily: DailyPrayer) {
        val next = KemenagSihatClient.findNextPrayer(daily)
        val triggerAt = if (next != null) {
            // 15 detik setelah waktu sholat masuk agar sorotan berpindah ke sholat berikutnya
            next.triggerAtMillis + 15_000L
        } else {
            KemenagSihatClient.nextMidnightMillis(daily.timeZoneId)
        }

        val alarmManager = context.getSystemService(Context.ALARM_SERVICE) as? AlarmManager ?: return
        val pending = tickPendingIntent(context)
        alarmManager.set(AlarmManager.RTC, triggerAt, pending)
    }

    private fun cancelNextAlarm(context: Context) {
        val alarmManager = context.getSystemService(Context.ALARM_SERVICE) as? AlarmManager ?: return
        alarmManager.cancel(tickPendingIntent(context))
    }

    private fun tickPendingIntent(context: Context): PendingIntent {
        val intent = Intent(context, PrayerWidgetProvider::class.java).apply {
            action = ACTION_TICK
        }
        return PendingIntent.getBroadcast(
            context,
            102,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
    }
}
