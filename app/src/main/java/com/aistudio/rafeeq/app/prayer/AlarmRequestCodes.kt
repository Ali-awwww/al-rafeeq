package com.aistudio.rafeeq.app.prayer

/**
 * Pure alarm request codes (no Android — unit-tested locally in
 * AlarmRequestCodeTest). Kept OUT of PrayerAlarmScheduler on purpose:
 * the scheduler needs AlarmManager/PendingIntent, which cannot be
 * compiled locally; the code rule itself is pure and must stay
 * testable. The scheduler's companion keeps aliases so existing call
 * sites read PrayerAlarmScheduler.REQUEST_FAJR unchanged.
 *
 * Rule (reviewer F2): each prayer has a base code (2001–2007) and each
 * DAY adds 100 — today 2001–2007, tomorrow 2101–2107 — so tomorrow's
 * setAlarmClock never cancels today's alarms.
 */
object AlarmRequestCodes {
    const val REQUEST_FAJR = 2001
    const val REQUEST_SUNRISE = 2002
    const val REQUEST_DHUHR = 2003
    const val REQUEST_ASR = 2004
    const val REQUEST_MAGHRIB = 2005
    const val REQUEST_ISHA = 2006
    const val REQUEST_QIYAM = 2007

    /** Request code for [baseRequestCode] on a day [dayOffset] days from today. */
    fun requestCodeFor(baseRequestCode: Int, dayOffset: Int): Int =
        baseRequestCode + dayOffset * 100

    /**
     * True when exact alarms are available on this device. Below
     * Android 12 (API 31) every alarm is exact by the platform, so the
     * grant check only applies on API 31+. The scheduler MUST use this
     * rule — a silent fallback to setAndAllowWhileIdle is never
     * acceptable (reviewer N2 / Ali's «اشعارات لا تتاخر»): when this
     * is false the UI shows the honest "alarms are not exact" state
     * until the user grants the permission.
     */
    fun exactAlarmAvailable(sdkInt: Int, canScheduleExactAlarms: Boolean): Boolean =
        sdkInt < 31 || canScheduleExactAlarms
}
