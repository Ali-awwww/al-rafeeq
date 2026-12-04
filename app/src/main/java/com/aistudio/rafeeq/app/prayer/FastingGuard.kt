package com.aistudio.rafeeq.app.prayer

import java.time.LocalDate

/**
 * Pure fasting-reminder guard (no Android — unit-tested locally in
 * FastingGuardTest).
 *
 * Rule (reviewer N3 — the old receiver checked ONE date for BOTH
 * actions, which silenced voluntary Mon/Thu suhoor forever):
 * - the EVENING reminder (21:00 the day before) fires for TOMORROW's
 *   fast, so its guard date is today + 1;
 * - the SUHOOR reminder fires at Fajr − 45 min ON the fast day itself,
 *   so its guard date is TODAY.
 * Checking tomorrow for suhoor suppressed every Mon/Thu suhoor (Mon →
 * Tue is not a fast day; Thu → Fri is not a fast day) and only passed
 * by accident in Ramadan, when every day is a fast day.
 */
object FastingGuard {

    /** Which date the receiver must test for a given fasting action. */
    fun guardDateFor(action: String, today: LocalDate): LocalDate =
        if (action == FastingReminderActions.ACTION_SUHUR) today else today.plusDays(1)

    /** True when the reminder for [action] may fire today. */
    fun shouldSend(action: String, today: LocalDate, isFastDay: (LocalDate) -> Boolean): Boolean =
        isFastDay(guardDateFor(action, today))
}

/** Fasting-reminder action strings, kept in one place so the guard and
 *  the receiver can never drift apart. */
object FastingReminderActions {
    const val ACTION_EVENING = "com.aistudio.rafeeq.app.FASTING_EVENING"
    const val ACTION_SUHUR = "com.aistudio.rafeeq.app.FASTING_SUHUR"
}
