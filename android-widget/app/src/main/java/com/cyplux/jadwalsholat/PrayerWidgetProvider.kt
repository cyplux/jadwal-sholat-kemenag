package com.cyplux.jadwalsholat

import android.app.AlarmManager
import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.widget.RemoteViews
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

class PrayerWidgetProvider : AppWidgetProvider() {

    companion object {
        const val ACTION_REFRESH = "com.cyplux.jadwalsholat.ACTION_REFRESH"
        const val ACTION_TICK = "com.cyplux.jadwalsholat.ACTION_TICK"

        private data class PrayerColumnIds(val containerId: Int, val labelId: Int, val valueId: Int)

        private val COLUMNS = mapOf(
            "subuh" to PrayerColumnIds(R.id.col_subuh, R.id.lbl_subuh, R.id.val_subuh),
            "terbit" to PrayerColumnIds(R.id.col_terbit, R.id.lbl_terbit, R.id.val_terbit),
            "dzuhur" to PrayerColumnIds(R.id.col_dzuhur, R.id.lbl_dzuhur, R.id.val_dzuhur),
            "ashar" to PrayerColumnIds(R.id.col_ashar, R.id.lbl_ashar, R.id.val_ashar),
            "maghrib" to PrayerColumnIds(R.id.col_maghrib, R.id.lbl_maghrib, R.id.val_maghrib),
            "isya" to PrayerColumnIds(R.id.col_isya, R.id.lbl_isya, R.id.val_isya)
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

    /** Dipanggil otomatis setiap kali pengguna mengubah ukuran (resize) widget di Home Screen. */
    override fun onAppWidgetOptionsChanged(
        context: Context,
        appWidgetManager: AppWidgetManager,
        appWidgetId: Int,
        newOptions: Bundle
    ) {
        super.onAppWidgetOptionsChanged(context, appWidgetManager, appWidgetId, newOptions)
        updateWidgetsAsync(context, appWidgetManager, intArrayOf(appWidgetId), forceRefresh = false)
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
                val theme = prefs.widgetTheme
                val client = KemenagSihatClient(appContext)
                val daily = client.getDailyPrayer(prefs.provinsi, prefs.kabko, forceRefresh)
                for (id in widgetIds) {
                    val (wPx, hPx) = resolveWidgetPixels(appContext, manager.getAppWidgetOptions(id))
                    val views = buildSuccessViews(appContext, daily, theme, wPx, hPx)
                    manager.updateAppWidget(id, views)
                }
                scheduleNextTick(appContext, daily)
            } catch (e: Exception) {
                val prefs = PrayerPrefs(appContext)
                for (id in widgetIds) {
                    val (wPx, hPx) = resolveWidgetPixels(appContext, manager.getAppWidgetOptions(id))
                    val views = buildErrorViews(appContext, prefs.kabko, prefs.widgetTheme, wPx, hPx)
                    manager.updateAppWidget(id, views)
                }
            } finally {
                pendingResult.finish()
            }
        }
    }

    /** Menghitung ukuran piksel aktual widget (portrait) agar background proporsional tanpa stretch. */
    private fun resolveWidgetPixels(context: Context, options: Bundle?): Pair<Int, Int> {
        val density = context.resources.displayMetrics.density
        val minW = options?.getInt(AppWidgetManager.OPTION_APPWIDGET_MIN_WIDTH, 0) ?: 0
        val maxH = options?.getInt(AppWidgetManager.OPTION_APPWIDGET_MAX_HEIGHT, 0) ?: 0
        val minH = options?.getInt(AppWidgetManager.OPTION_APPWIDGET_MIN_HEIGHT, 0) ?: 0

        val widthDp = if (minW > 0) minW else 320
        val heightDp = when {
            maxH > 0 -> maxH
            minH > 0 -> minH
            else -> 84
        }

        // Skala ~2x agar tetap tajam sekaligus hemat memori RemoteViews
        val scale = density.coerceIn(1.5f, 2.5f)
        val wPx = (widthDp * scale).toInt().coerceIn(240, 1000)
        val hPx = (heightDp * scale).toInt().coerceIn(96, 680)
        return wPx to hPx
    }

    private fun buildSuccessViews(
        context: Context,
        daily: DailyPrayer,
        theme: WidgetTheme,
        widthPx: Int,
        heightPx: Int
    ): RemoteViews {
        val views = RemoteViews(context.packageName, R.layout.widget_prayer)
        wireClickActions(context, views)

        val radiusPx = (20f * context.resources.displayMetrics.density.coerceIn(1.5f, 2.5f))
        val bgBitmap = theme.renderRoundedBackground(context, widthPx, heightPx, radiusPx)
        if (bgBitmap != null) {
            views.setImageViewBitmap(R.id.widget_bg, bgBitmap)
        } else {
            views.setImageViewResource(R.id.widget_bg, 0)
        }

        val next = KemenagSihatClient.findNextPrayer(daily)
        val activePillRes = if (theme.isLightSurface) {
            R.drawable.bg_active_prayer_pill_light
        } else {
            R.drawable.bg_active_prayer_pill
        }

        for ((key, col) in COLUMNS) {
            val timeStr = daily.waktu[key] ?: "--:--"
            views.setTextViewText(col.valueId, timeStr)
            val isNext = (next != null && next.key == key)
            if (isNext) {
                views.setInt(col.containerId, "setBackgroundResource", activePillRes)
                views.setTextColor(col.labelId, theme.activeAccentColor)
                views.setTextColor(col.valueId, theme.activeAccentColor)
            } else {
                views.setInt(col.containerId, "setBackgroundResource", 0)
                views.setTextColor(col.labelId, theme.textPrimaryColor)
                views.setTextColor(col.valueId, theme.textPrimaryColor)
            }
        }

        views.setTextViewText(R.id.tv_city, PrayerPrefs.formatShortCity(daily.kabko))
        views.setTextColor(R.id.tv_city, theme.textSecondaryColor)

        val hijri = HijriDateHelper.fromGregorian(daily.tanggal, daily.timeZoneId)
        views.setTextViewText(R.id.tv_hijri, hijri)
        views.setTextColor(R.id.tv_hijri, theme.textSecondaryColor)

        return views
    }

    private fun buildErrorViews(
        context: Context,
        kabko: String,
        theme: WidgetTheme,
        widthPx: Int,
        heightPx: Int
    ): RemoteViews {
        val views = RemoteViews(context.packageName, R.layout.widget_prayer)
        wireClickActions(context, views)

        val radiusPx = (20f * context.resources.displayMetrics.density.coerceIn(1.5f, 2.5f))
        val bgBitmap = theme.renderRoundedBackground(context, widthPx, heightPx, radiusPx)
        if (bgBitmap != null) {
            views.setImageViewBitmap(R.id.widget_bg, bgBitmap)
        } else {
            views.setImageViewResource(R.id.widget_bg, 0)
        }

        for ((_, col) in COLUMNS) {
            views.setInt(col.containerId, "setBackgroundResource", 0)
            views.setTextColor(col.labelId, theme.textPrimaryColor)
            views.setTextColor(col.valueId, theme.textPrimaryColor)
        }
        views.setTextViewText(R.id.tv_city, PrayerPrefs.formatShortCity(kabko))
        views.setTextColor(R.id.tv_city, theme.textSecondaryColor)
        views.setTextViewText(R.id.tv_hijri, "Ketuk untuk muat ulang")
        views.setTextColor(R.id.tv_hijri, theme.textSecondaryColor)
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
    }

    private fun scheduleNextTick(context: Context, daily: DailyPrayer) {
        val next = KemenagSihatClient.findNextPrayer(daily)
        val triggerAt = if (next != null) {
            next.triggerAtMillis + 15_000L
        } else {
            KemenagSihatClient.nextMidnightMillis(daily.timeZoneId)
        }
        val alarmManager = context.getSystemService(Context.ALARM_SERVICE) as? AlarmManager ?: return
        alarmManager.set(AlarmManager.RTC, triggerAt, tickPendingIntent(context))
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
