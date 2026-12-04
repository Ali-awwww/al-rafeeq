package com.aistudio.rafeeq.app.prayer

import android.app.NotificationManager
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import androidx.core.app.NotificationCompat
import androidx.room.Room
import com.aistudio.rafeeq.app.R
import com.aistudio.rafeeq.app.RafeeqApp
import com.aistudio.rafeeq.app.audio.AdhanPlayer
import com.aistudio.rafeeq.app.data.local.AlarmLogEntity
import com.aistudio.rafeeq.app.data.local.RafeeqDatabase
import com.aistudio.rafeeq.app.data.local.SettingsStore
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import java.time.LocalDate

/**
 * Fires when a prayer alarm goes off. Logging rules (A1/A2): the attempt
 * is recorded, and the outcome is recorded AFTER the effect — never
 * "FIRED" before the notification is actually posted.
 *
 * goAsync() (F16): the work is async (Room + adhan service), so the
 * receiver holds a pending result until the coroutine finishes — without
 * it the process could be killed the moment onReceive returns and the
 * notification/adhan would never happen.
 *
 * Self-perpetuation (F2): after firing, tomorrow's alarms are
 * re-scheduled, so alarms keep going even if the app is never opened
 * again. The app's own Room instance is reused when available instead
 * of building a new one per alarm (F16).
 */
class AlarmReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val keyName = intent.getStringExtra(PrayerAlarmScheduler.EXTRA_PRAYER_KEY) ?: return
        val triggerMillis = intent.getLongExtra(PrayerAlarmScheduler.EXTRA_TRIGGER_MILLIS, 0L)
        val requestCode = intent.getIntExtra(PrayerAlarmScheduler.EXTRA_REQUEST_CODE, 0)
        val key = runCatching { PrayerKey.valueOf(keyName) }.getOrNull() ?: return
        val pendingResult = goAsync()
        CoroutineScope(Dispatchers.IO).launch {
            val app = context.applicationContext as? RafeeqApp
            val db = app?.database
                ?: Room.databaseBuilder(context, RafeeqDatabase::class.java, "rafeeq.db").build()
            val ownsDb = app == null
            try {
                val settings = (app?.settingsStore ?: SettingsStore(context)).current()
                val now = System.currentTimeMillis()
                var outcome: String
                try {
                    val label = prayerLabel(key)
                    val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
                    val notification = NotificationCompat.Builder(context, NotificationChannels.CHANNEL_PRAYER)
                        .setSmallIcon(R.drawable.ic_mosque)
                        .setContentTitle("حان وقت $label")
                        .setContentText("تقبّل الله منا ومنكم")
                        .setPriority(NotificationCompat.PRIORITY_HIGH)
                        .setCategory(NotificationCompat.CATEGORY_ALARM)
                        .setAutoCancel(true)
                        .build()
                    manager.notify(requestCode, notification)
                    outcome = "FIRED"
                } catch (e: SecurityException) {
                    outcome = "NOTIFICATION_BLOCKED"
                } catch (e: Exception) {
                    outcome = "MISSED"
                }
                // The adhan plays AFTER the notification is posted, and a
                // failure to start its foreground service (F16: the
                // setAndAllowWhileIdle path has no exact-alarm exemption)
                // must NOT turn a posted notification into a "MISSED".
                if (outcome == "FIRED") {
                    runCatching { AdhanPlayer.play(context, key, settings) }
                }
                db.scheduleDao().logAlarm(
                    AlarmLogEntity(
                        prayerKey = key.name,
                        gregorianDate = LocalDate.now().toString(),
                        triggerAtMillis = triggerMillis,
                        requestCode = requestCode,
                        outcome = outcome,
                        recordedAtMillis = now,
                    ),
                )
                // Keep the log to 30 days (rule from the Adhan app).
                db.scheduleDao().pruneAlarmLog(now - 30L * 24 * 60 * 60 * 1000)
                db.scheduleDao().deleteOldAlarms(now - 24L * 60 * 60 * 1000)
                // Self-perpetuating reschedule: refresh tomorrow's alarms
                // (same per-day codes, so this only replaces them).
                runCatching {
                    val scheduler = app?.alarmScheduler
                        ?: PrayerAlarmScheduler(context, PrayerRepository(SettingsStore(context)), db)
                    scheduler.scheduleDays(LocalDate.now().plusDays(1), days = 1)
                }
            } finally {
                if (ownsDb) runCatching { db.close() }
                pendingResult.finish()
            }
        }
    }

    private fun prayerLabel(key: PrayerKey): String = when (key) {
        PrayerKey.FAJR -> "صلاة الفجر"
        PrayerKey.SUNRISE -> "الشروق"
        PrayerKey.DHUHR -> "صلاة الظهر"
        PrayerKey.ASR -> "صلاة العصر"
        PrayerKey.MAGHRIB -> "صلاة المغرب"
        PrayerKey.ISHA -> "صلاة العشاء"
        PrayerKey.QIYAM -> "قيام الليل"
    }
}
