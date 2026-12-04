package com.aistudio.rafeeq.app.widget

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.Context
import android.content.Intent
import android.widget.RemoteViews
import com.aistudio.rafeeq.app.MainActivity
import com.aistudio.rafeeq.app.R
import com.aistudio.rafeeq.app.RafeeqApp
import com.aistudio.rafeeq.app.prayer.HijriCalendar
import com.aistudio.rafeeq.app.prayer.PrayerKey
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import java.time.Duration
import java.time.LocalDate
import java.time.LocalTime
import java.time.format.DateTimeFormatter

/**
 * Big widget: next prayer + countdown + Hijri date. Tapping it opens
 * the app. Updated on every widget update tick and whenever the app
 * re-schedules alarms (the app calls [requestUpdate] after scheduling).
 * The widget reads from the SAME single calculation path as the app.
 */
class PrayerWidgetProvider : AppWidgetProvider() {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    override fun onUpdate(context: Context, manager: AppWidgetManager, ids: IntArray) {
        for (id in ids) updateWidget(context, manager, id)
    }

    private fun updateWidget(context: Context, manager: AppWidgetManager, widgetId: Int) {
        scope.launch {
            val app = context.applicationContext as RafeeqApp
            val settings = app.settingsStore.current()
            val times = runCatching { app.prayerRepository.timesFor(LocalDate.now()) }.getOrNull()
            val views = RemoteViews(context.packageName, R.layout.prayer_widget)
            if (times != null) {
                val now = LocalTime.now()
                val ordered = listOf(
                    PrayerKey.FAJR to "الفجر",
                    PrayerKey.DHUHR to "الظهر",
                    PrayerKey.ASR to "العصر",
                    PrayerKey.MAGHRIB to "المغرب",
                    PrayerKey.ISHA to "العشاء",
                )
                val next = ordered.firstOrNull { (key, _) -> times.timeOf(key).isAfter(now) }
                val nextName = next?.second ?: "الفجر"
                val nextTime = next?.let { times.timeOf(it.first) } ?: times.fajr
                val remaining = if (next != null) {
                    Duration.between(now, nextTime)
                } else {
                    Duration.between(now, LocalTime.MAX).plus(Duration.between(LocalTime.MIN, nextTime)).plusSeconds(1)
                }
                val hours = remaining.toHours()
                val minutes = remaining.toMinutes() % 60
                views.setTextViewText(R.id.widget_next_prayer, "الصلاة القادمة: $nextName")
                views.setTextViewText(
                    R.id.widget_next_time,
                    "${nextTime.format(DateTimeFormatter.ofPattern("HH:mm"))} — بعد ${if (hours > 0) "$hours س " else ""}$minutes د",
                )
                views.setTextViewText(
                    R.id.widget_hijri,
                    HijriCalendar.fromGregorian(LocalDate.now(), settings.hijriCorrection).toString(),
                )
            } else {
                views.setTextViewText(R.id.widget_next_prayer, "الرفيق")
                views.setTextViewText(R.id.widget_next_time, "افتح التطبيق لعرض المواقيت")
                views.setTextViewText(R.id.widget_hijri, "")
            }
            val intent = Intent(context, MainActivity::class.java)
            val pending = PendingIntent.getActivity(
                context, 0, intent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
            )
            views.setOnClickPendingIntent(R.id.widget_root, pending)
            manager.updateAppWidget(widgetId, views)
        }
    }

    companion object {
        fun requestUpdate(context: Context) {
            val manager = AppWidgetManager.getInstance(context)
            val ids = manager.getAppWidgetIds(
                android.content.ComponentName(context, PrayerWidgetProvider::class.java),
            )
            if (ids.isNotEmpty()) {
                val intent = Intent(context, PrayerWidgetProvider::class.java).apply {
                    action = AppWidgetManager.ACTION_APPWIDGET_UPDATE
                    putExtra(AppWidgetManager.EXTRA_APPWIDGET_IDS, ids)
                }
                context.sendBroadcast(intent)
            }
        }
    }
}
