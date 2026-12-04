package com.aistudio.rafeeq.app.prayer

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import androidx.core.app.NotificationCompat
import com.aistudio.rafeeq.app.R
import com.aistudio.rafeeq.app.data.local.SettingsStore
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import java.time.ZonedDateTime

/**
 * Fasting reminders — a NEW feature (no fasting reminders existed in the
 * Adhan app). When enabled in Settings, the user gets a reminder the
 * evening before a fast day (Mondays and Thursdays, plus Ramadan days)
 * and a Suhoor reminder before Fajr on the fast day itself. Ramadan
 * dates come from the Hijri calendar (approximate — labelled as such).
 *
 * GATING (F5 — the old code fired on every launch): [schedule] does
 * NOTHING unless the setting is enabled AND tomorrow is actually a fast
 * day. Turning the setting off cancels both pending alarms. All times
 * use the CITY's zone (the chosen city's zone, not the system zone).
 */
object FastingReminder {
    const val REQUEST_FASTING_EVENING = 2010
    const val REQUEST_FASTING_SUHUR = 2011
    // Single source of truth for the action strings is the pure
    // FastingReminderActions (FastingGuard.kt) — the guard and the
    // receiver read the same values, so they can never drift apart.
    const val ACTION_EVENING = FastingReminderActions.ACTION_EVENING
    const val ACTION_SUHUR = FastingReminderActions.ACTION_SUHUR

    fun isVoluntaryFastDay(date: LocalDate): Boolean {
        // Monday (1) and Thursday (4) — the Prophet's regular fast days.
        val dow = date.dayOfWeek.value
        return dow == 1 || dow == 4
    }

    fun isRamadan(date: LocalDate): Boolean {
        val hijri = HijriCalendar.fromGregorian(date)
        return hijri.month == 9
    }

    /** True when [date] is a fast day (voluntary Mon/Thu, or Ramadan). */
    fun isFastDay(date: LocalDate): Boolean = isVoluntaryFastDay(date) || isRamadan(date)

    /**
     * Schedules the evening + suhoor reminders for tomorrow's fast, but
     * ONLY when the user enabled the reminder AND tomorrow is a fast
     * day. Otherwise any pending fasting alarms are cancelled, so the
     * reminder can never fire on a non-fast day (F5).
     */
    suspend fun schedule(context: Context, date: LocalDate) {
        val settings = SettingsStore(context).current()
        if (!settings.fastingReminderEnabled) {
            cancel(context)
            return
        }
        val tomorrow = date.plusDays(1)
        if (!isFastDay(tomorrow)) {
            cancel(context)
            return
        }
        val zone: ZoneId = runCatching { ZoneId.of(settings.timeZoneId) }.getOrDefault(ZoneId.of("Asia/Damascus"))
        val manager = context.getSystemService(Context.ALARM_SERVICE) as AlarmManager
        // Evening-before reminder: today 21:00, city time.
        val eveningTrigger = ZonedDateTime.of(date, LocalTime.of(21, 0), zone)
            .toInstant().toEpochMilli()
        if (eveningTrigger > System.currentTimeMillis()) {
            val evening = PendingIntent.getBroadcast(
                context, REQUEST_FASTING_EVENING,
                Intent(context, FastingReceiver::class.java).setAction(ACTION_EVENING),
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
            )
            manager.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, eveningTrigger, evening)
        }
        // Suhoor reminder: 45 minutes before tomorrow's Fajr (from the
        // same calculation path — an approved scanned table overrides
        // Fajr there too).
        runCatching {
            val dao = (context.applicationContext as? com.aistudio.rafeeq.app.RafeeqApp)
                ?.database?.scheduleDao()
            val repository = PrayerRepository(SettingsStore(context), dao)
            val fajr = repository.timesFor(tomorrow).fajr
            val suhoorTrigger = ZonedDateTime.of(tomorrow, fajr, zone)
                .minusMinutes(45).toInstant().toEpochMilli()
            if (suhoorTrigger > System.currentTimeMillis()) {
                val suhoor = PendingIntent.getBroadcast(
                    context, REQUEST_FASTING_SUHUR,
                    Intent(context, FastingReceiver::class.java).setAction(ACTION_SUHUR),
                    PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
                )
                manager.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, suhoorTrigger, suhoor)
            }
        }
    }

    /** Cancels both pending fasting alarms (evening + suhoor). */
    fun cancel(context: Context) {
        val manager = context.getSystemService(Context.ALARM_SERVICE) as AlarmManager
        for ((code, action) in listOf(
            REQUEST_FASTING_EVENING to ACTION_EVENING,
            REQUEST_FASTING_SUHUR to ACTION_SUHUR,
        )) {
            val pending = PendingIntent.getBroadcast(
                context, code,
                Intent(context, FastingReceiver::class.java).setAction(action),
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
            )
            manager.cancel(pending)
        }
    }
}

class FastingReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        // Guard (reviewer N3): the guard date depends on the ACTION.
        // Suhoor fires ON the fast day itself (Fajr − 45 min), so it
        // checks TODAY; the evening reminder fires the day before, so
        // it checks TOMORROW. The old code checked tomorrow for both,
        // which silenced every voluntary Mon/Thu suhoor (Mon → Tue and
        // Thu → Fri are not fast days) and only passed by accident in
        // Ramadan. The pure rule lives in FastingGuard (unit-tested).
        val today = LocalDate.now()
        if (!FastingGuard.shouldSend(intent.action ?: "", today, FastingReminder::isFastDay)) return
        val tomorrow = today.plusDays(1)
        val isSuhoor = intent.action == FastingReminder.ACTION_SUHUR
        val text = if (isSuhoor) {
            "السحور الآن — تسحّروا فإن في السحور بركة"
        } else if (FastingReminder.isRamadan(tomorrow)) {
            "غداً يوم من رمضان — ذكّرك الله بالسحور والنية"
        } else {
            "غداً يوم صيام تطوع (الاثنين/الخميس) — إن أردت الصيام فانوِ من الليل"
        }
        val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as android.app.NotificationManager
        val notification = NotificationCompat.Builder(context, NotificationChannels.CHANNEL_REMINDER)
            .setSmallIcon(R.drawable.ic_mosque)
            .setContentTitle("تذكير بالصيام")
            .setContentText(text)
            .setPriority(NotificationCompat.PRIORITY_DEFAULT)
            .setAutoCancel(true)
            .build()
        val code = if (isSuhoor) FastingReminder.REQUEST_FASTING_SUHUR else FastingReminder.REQUEST_FASTING_EVENING
        manager.notify(code, notification)
    }
}
