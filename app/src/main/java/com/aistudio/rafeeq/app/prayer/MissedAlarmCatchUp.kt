package com.aistudio.rafeeq.app.prayer

import android.app.NotificationManager
import android.content.Context
import androidx.core.app.NotificationCompat
import androidx.room.Room
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.aistudio.rafeeq.app.R
import com.aistudio.rafeeq.app.RafeeqApp
import com.aistudio.rafeeq.app.data.local.AlarmLogEntity
import com.aistudio.rafeeq.app.data.local.RafeeqDatabase
import com.aistudio.rafeeq.app.data.local.SettingsStore
import java.time.LocalDate
import java.util.concurrent.TimeUnit

/**
 * Missed-alarm catch-up (WorkManager — deferred, guaranteed work; never
 * for precise alarms). Every hour it checks today's scheduled alarms:
 * any alarm whose trigger passed without a FIRED log entry is delivered
 * late as a REAL notification and logged as MISSED-then-delivered.
 *
 * Window (F6): 6 hours, not 30 minutes — the old 30-minute window
 * against a 6-hourly worker meant a missed alarm was seen only ~8% of
 * the time. An hourly worker + 6-hour window covers every missed alarm
 * from today. After delivering, alarms are re-scheduled so the chain
 * does not break.
 */
class MissedAlarmCatchUp(
    appContext: Context,
    params: WorkerParameters,
) : CoroutineWorker(appContext, params) {

    companion object {
        const val WORK_NAME = "missed-alarm-catchup"
        /** A missed alarm is delivered late up to 6 hours after its time. */
        const val MISSED_WINDOW_MINUTES = 360L

        fun enqueue(context: Context) {
            val request = PeriodicWorkRequestBuilder<MissedAlarmCatchUp>(1, TimeUnit.HOURS).build()
            WorkManager.getInstance(context).enqueueUniquePeriodicWork(
                WORK_NAME, ExistingPeriodicWorkPolicy.KEEP, request,
            )
        }
    }

    override suspend fun doWork(): Result {
        return try {
            val app = applicationContext as? RafeeqApp
            val db = app?.database
                ?: Room.databaseBuilder(applicationContext, RafeeqDatabase::class.java, "rafeeq.db").build()
            val ownsDb = app == null
            try {
                val settings = (app?.settingsStore ?: SettingsStore(applicationContext)).current()
                if (!settings.notificationsEnabled) return Result.success()
                val repository = app?.prayerRepository ?: PrayerRepository(SettingsStore(applicationContext))
                val today = LocalDate.now()
                val times = repository.timesFor(today)
                val now = System.currentTimeMillis()
                val log = db.scheduleDao().recentAlarmLog()
                val keys = listOf(
                    PrayerKey.FAJR, PrayerKey.DHUHR, PrayerKey.ASR,
                    PrayerKey.MAGHRIB, PrayerKey.ISHA,
                )
                val manager = applicationContext.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
                for (key in keys) {
                    val time = times.timeOf(key)
                    val trigger = java.time.ZonedDateTime.of(today, time, repository.location().zoneId)
                        .minusMinutes(settings.reminderOffsetMinutes.toLong())
                        .toInstant().toEpochMilli()
                    val missed = trigger in (now - MISSED_WINDOW_MINUTES * 60_000)..now &&
                        log.none { it.prayerKey == key.name && it.outcome == "FIRED" && it.triggerAtMillis == trigger }
                    if (missed) {
                        // REAL late delivery (F6): a notification the user
                        // actually sees — not just a log row.
                        val label = when (key) {
                            PrayerKey.FAJR -> "صلاة الفجر"
                            PrayerKey.DHUHR -> "صلاة الظهر"
                            PrayerKey.ASR -> "صلاة العصر"
                            PrayerKey.MAGHRIB -> "صلاة المغرب"
                            PrayerKey.ISHA -> "صلاة العشاء"
                            else -> key.name
                        }
                        val notification = NotificationCompat.Builder(applicationContext, NotificationChannels.CHANNEL_PRAYER)
                            .setSmallIcon(R.drawable.ic_mosque)
                            .setContentTitle("فاتك تنبيه $label")
                            .setContentText("فات وقت $label — هذا تذكير متأخر من الرفيق")
                            .setPriority(NotificationCompat.PRIORITY_HIGH)
                            .setAutoCancel(true)
                            .build()
                        manager.notify(4000 + key.ordinal, notification)
                        db.scheduleDao().logAlarm(
                            AlarmLogEntity(
                                prayerKey = key.name,
                                gregorianDate = today.toString(),
                                triggerAtMillis = trigger,
                                requestCode = 4000 + key.ordinal,
                                outcome = "MISSED_DELIVERED",
                                recordedAtMillis = now,
                            ),
                        )
                    }
                }
                // Keep the chain alive: re-schedule today + tomorrow.
                runCatching {
                    val scheduler = app?.alarmScheduler
                        ?: PrayerAlarmScheduler(applicationContext, repository, db)
                    scheduler.scheduleDays(today, days = 2)
                }
            } finally {
                if (ownsDb) runCatching { db.close() }
            }
            Result.success()
        } catch (e: Exception) {
            Result.retry()
        }
    }
}
