package com.cyplux.jadwalsholat

import android.app.AlarmManager
import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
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
                val views = buildSuccessViews(appContext, daily, theme)
                for (id in widgetIds) {
                    manager.updateAppWidget(id, views)
                }
                scheduleNextTick(appContext, daily)
            } catch (e: Exception) {
                val prefs = PrayerPrefs(appContext)
                val views = buildErrorViews(appContext, prefs.kabko, prefs.widgetTheme)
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
        theme: WidgetTheme
    ): RemoteViews {
        val views = RemoteViews(context.packageName, R.layout.widget_prayer)
        wireClickActions(context, views)

        val bgBitmap = theme.renderRoundedBackground(context)
        views.setImageViewBitmap(R.id.widget_bg, bgBitmap)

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
        theme: WidgetTheme
    ): RemoteViews {
        val views = RemoteViews(context.packageName, R.layout.widget_prayer)
        wireClickActions(context, views)
        views.setImageViewBitmap(R.id.widget_bg, theme.renderRoundedBackground(context))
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
