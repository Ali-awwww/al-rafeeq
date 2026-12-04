package com.aistudio.rafeeq.app.prayer

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

/**
 * Fix round 2 (reviewer N3): the fasting-reminder guard date depends
 * on the ACTION. Suhoor fires ON the fast day itself (Fajr − 45 min),
 * so it checks TODAY; the evening reminder fires the day before, so
 * it checks TOMORROW. The old receiver checked tomorrow for both,
 * which silenced every voluntary Mon/Thu suhoor (Mon → Tue and Thu →
 * Fri are not fast days) and wrongly fired suhoor on the day BEFORE a
 * fast day.
 *
 * 2026-12-07 is a Monday, 2026-12-10 is a Thursday (verified with
 * `date -d`). The fake fast-day rule here is the voluntary Mon/Thu
 * rule only (no Ramadan), so the discriminating cases are pure.
 */
class FastingGuardTest {

    private val monday = LocalDate.of(2026, 12, 7)
    private val tuesday = LocalDate.of(2026, 12, 8)
    private val sunday = LocalDate.of(2026, 12, 6)
    private val thursday = LocalDate.of(2026, 12, 10)

    /** Voluntary fast days only (Mon/Thu) — the rule under test. */
    private val isFastDay: (LocalDate) -> Boolean = { date ->
        date.dayOfWeek.value == 1 || date.dayOfWeek.value == 4
    }

    @Test
    fun suhoorGuardDateIsToday() {
        assertEquals(monday, FastingGuard.guardDateFor(FastingReminderActions.ACTION_SUHUR, monday))
        assertEquals(tuesday, FastingGuard.guardDateFor(FastingReminderActions.ACTION_SUHUR, tuesday))
    }

    @Test
    fun eveningGuardDateIsTomorrow() {
        assertEquals(tuesday, FastingGuard.guardDateFor(FastingReminderActions.ACTION_EVENING, monday))
        assertEquals(monday, FastingGuard.guardDateFor(FastingReminderActions.ACTION_EVENING, sunday))
    }

    @Test
    fun suhoorFiresOnMondayFastDay() {
        // THE discriminating case: the old tomorrow-check suppressed
        // this (Mon → Tue is not a fast day).
        assertTrue(FastingGuard.shouldSend(FastingReminderActions.ACTION_SUHUR, monday, isFastDay))
    }

    @Test
    fun suhoorFiresOnThursdayFastDay() {
        assertTrue(FastingGuard.shouldSend(FastingReminderActions.ACTION_SUHUR, thursday, isFastDay))
    }

    @Test
    fun suhoorDoesNotFireOnTuesday() {
        assertFalse(FastingGuard.shouldSend(FastingReminderActions.ACTION_SUHUR, tuesday, isFastDay))
    }

    @Test
    fun suhoorDoesNotFireOnSundayBeforeFastDay() {
        // The old tomorrow-check FIRED this wrongly (Sun → Mon is a
        // fast day) — suhoor must not fire the day before the fast.
        assertFalse(FastingGuard.shouldSend(FastingReminderActions.ACTION_SUHUR, sunday, isFastDay))
    }

    @Test
    fun eveningFiresOnSundayBeforeMondayFast() {
        assertTrue(FastingGuard.shouldSend(FastingReminderActions.ACTION_EVENING, sunday, isFastDay))
    }

    @Test
    fun eveningDoesNotFireOnMondayBeforeTuesday() {
        assertFalse(FastingGuard.shouldSend(FastingReminderActions.ACTION_EVENING, monday, isFastDay))
    }
}
