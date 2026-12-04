package com.aistudio.rafeeq.app.prayer

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Build
import com.aistudio.rafeeq.app.data.local.RafeeqDatabase
import com.aistudio.rafeeq.app.data.local.ScheduledAlarmEntity
import com.aistudio.rafeeq.app.widget.PrayerWidgetProvider
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import java.time.LocalDate
import java.time.ZonedDateTime
import java.time.temporal.ChronoUnit

/**
 * Prayer alarms. Pattern (knowledge): AlarmManager.setAlarmClock when
 * exact alarms are allowed, setAndAllowWhileIdle fallback; schedule today
 * + tomorrow; reschedule after boot; missed-alarm catch-up. Request codes
 * are PER DAY: today 2001–2007, tomorrow 2101–2107, day+2 2201–2207…
 * (F2: reusing 2001–2007 for both days made tomorrow's setAlarmClock
 * cancel today's — today never rang).
 *
 * The times come from [PrayerRepository] — the single calculation path
 * (rule L7). This scheduler never computes prayer times itself.
 *
 * Self-perpetuation (F2): every alarm fire re-schedules the next day
 * (see AlarmReceiver), so alarms never stop two days after the last
 * app launch. The app launch / boot only TOPS UP the same schedule.
 */
class PrayerAlarmScheduler(
    private val context: Context,
    private val prayerRepository: PrayerRepository,
    private val database: RafeeqDatabase,
) {

    companion object {
        // Aliases to pure AlarmRequestCodes (same package) so existing
        // call sites read PrayerAlarmScheduler.REQUEST_FAJR unchanged.
        const val REQUEST_FAJR = AlarmRequestCodes.REQUEST_FAJR
        const val REQUEST_SUNRISE = AlarmRequestCodes.REQUEST_SUNRISE
        const val REQUEST_DHUHR = AlarmRequestCodes.REQUEST_DHUHR
        const val REQUEST_ASR = AlarmRequestCodes.REQUEST_ASR
        const val REQUEST_MAGHRIB = AlarmRequestCodes.REQUEST_MAGHRIB
        const val REQUEST_ISHA = AlarmRequestCodes.REQUEST_ISHA
        const val REQUEST_QIYAM = AlarmRequestCodes.REQUEST_QIYAM

        const val EXTRA_PRAYER_KEY = "prayer_key"
        const val EXTRA_TRIGGER_MILLIS = "trigger_millis"
        const val EXTRA_REQUEST_CODE = "request_code"

        /**
         * Distinct request code per prayer per day: base + 100 per day
         * offset from today. Delegates to pure AlarmRequestCodes —
         * unit-tested locally (AlarmRequestCodeTest): today and tomorrow
         * NEVER share a code.
         */
        fun requestCodeFor(baseRequestCode: Int, dayOffset: Int): Int =
            AlarmRequestCodes.requestCodeFor(baseRequestCode, dayOffset)
    }

    private val alarmManager = context.getSystemService(Context.ALARM_SERVICE) as AlarmManager

    /** Schedule today + tomorrow for every enabled prayer. */
    fun scheduleAll(scope: CoroutineScope = CoroutineScope(Dispatchers.IO)) {
        scope.launch {
            scheduleDays(LocalDate.now(), days = 2)
            PrayerWidgetProvider.requestUpdate(context)
        }
    }

    suspend fun scheduleDays(fromDate: LocalDate, days: Int) {
        val settings = prayerRepository.settingsStore.current()
        if (!settings.notificationsEnabled) return
        val loc = prayerRepository.location()
        val zoneId = loc.zoneId
        val enabled = mapOf(
            PrayerKey.FAJR to (settings.fajrAlarmEnabled to REQUEST_FAJR),
            PrayerKey.DHUHR to (settings.dhuhrAlarmEnabled to REQUEST_DHUHR),
            PrayerKey.ASR to (settings.asrAlarmEnabled to REQUEST_ASR),
            PrayerKey.MAGHRIB to (settings.maghribAlarmEnabled to REQUEST_MAGHRIB),
            PrayerKey.ISHA to (settings.ishaAlarmEnabled to REQUEST_ISHA),
            PrayerKey.QIYAM to (settings.qiyamAlarmEnabled to REQUEST_QIYAM),
        )
        val today = LocalDate.now()
        for (offset in 0 until days) {
            val date = fromDate.plusDays(offset.toLong())
            // Day offset is measured from TODAY, not from fromDate: a
            // re-schedule of tomorrow (fromDate = tomorrow) must reuse
            // tomorrow's codes (2101–2107), never today's (2001–2007),
            // or tomorrow would ring twice.
            val dayOffset = ChronoUnit.DAYS.between(today, date).toInt()
            if (dayOffset < 0) continue
            val times = prayerRepository.timesFor(date)
            for ((key, pair) in enabled) {
                val (isEnabled, baseCode) = pair
                if (!isEnabled) continue
                val requestCode = requestCodeFor(baseCode, dayOffset)
                val time = times.timeOf(key)
                val trigger = ZonedDateTime.of(date, time, zoneId)
                    .minusMinutes(settings.reminderOffsetMinutes.toLong())
                val triggerMillis = trigger.toInstant().toEpochMilli()
                if (triggerMillis <= System.currentTimeMillis()) continue
                scheduleOne(key, requestCode, date, triggerMillis)
            }
        }
    }

    private fun scheduleOne(key: PrayerKey, requestCode: Int, date: LocalDate, triggerMillis: Long) {
        val intent = Intent(context, AlarmReceiver::class.java).apply {
            putExtra(EXTRA_PRAYER_KEY, key.name)
            putExtra(EXTRA_TRIGGER_MILLIS, triggerMillis)
            putExtra(EXTRA_REQUEST_CODE, requestCode)
        }
        val pending = PendingIntent.getBroadcast(
            context, requestCode, intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        val info = AlarmManager.AlarmClockInfo(triggerMillis, pending)
        // Exact alarms when the grant is held (API 31+: the grant is
        // checked by AlarmRequestCodes.exactAlarmAvailable — below API
        // 31 every alarm is exact by the platform). When the grant is
        // MISSING the inexact setAndAllowWhileIdle below is a LAST
        // RESORT, never a silent fallback (reviewer N2): the app shows
        // the persistent honest "alarms are not exact" state (see
        // NotificationHealthCard) until the user grants it, and the
        // exact-alarm grant screen is one tap away in Settings and
        // onboarding. An inexact alarm is still better than no alarm.
        if (AlarmRequestCodes.exactAlarmAvailable(
                Build.VERSION.SDK_INT,
                Build.VERSION.SDK_INT >= Build.VERSION_CODES.S && alarmManager.canScheduleExactAlarms(),
            )
        ) {
            alarmManager.setAlarmClock(info, pending)
        } else {
            alarmManager.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerMillis, pending)
        }
        CoroutineScope(Dispatchers.IO).launch {
            database.scheduleDao().saveAlarm(
                ScheduledAlarmEntity(
                    scheduleId = "calc",
                    prayerKey = key.name,
                    gregorianDate = date.toString(),
                    triggerAtMillis = triggerMillis,
                    requestCode = requestCode,
                ),
            )
        }
    }

    /** Cancels every scheduled prayer alarm (today + tomorrow codes). */
    fun cancelAll() {
        for (dayOffset in 0..1) {
            for (base in REQUEST_FAJR..REQUEST_QIYAM) {
                val code = requestCodeFor(base, dayOffset)
                val intent = Intent(context, AlarmReceiver::class.java)
                val pending = PendingIntent.getBroadcast(
                    context, code, intent,
                    PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
                )
                alarmManager.cancel(pending)
            }
        }
    }
}
