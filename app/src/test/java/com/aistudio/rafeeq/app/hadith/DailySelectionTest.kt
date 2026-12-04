package com.aistudio.rafeeq.app.hadith

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

/**
 * Daily selection determinism + the no-repeat rule (§11.7). The bundled
 * hadith JSON itself is validated by [BundledHadithJsonTest]: 30 entries,
 * every one with a non-blank text, source and positive number.
 */
class DailySelectionTest {

    @Test
    fun index_isDeterministicForDate() {
        val date = LocalDate.of(2026, 12, 4)
        assertEquals(
            DailySelection.indexForDate(date, 30),
            DailySelection.indexForDate(date, 30),
        )
    }

    @Test
    fun index_staysInCycle() {
        for (day in 1..365) {
            val date = LocalDate.ofYearDay(2026, day)
            val index = DailySelection.indexForDate(date, 30)
            assertTrue(index in 0 until 30)
        }
    }

    @Test
    fun noRepeatOnAnyConsecutiveDaysOfTheYear() {
        // Includes the year boundary: 2026-12-31 → 2027-01-01.
        var previous = DailySelection.indexForDate(LocalDate.of(2026, 1, 1), 30)
        var date = LocalDate.of(2026, 1, 2)
        val end = LocalDate.of(2027, 1, 10)
        while (!date.isAfter(end)) {
            val current = DailySelection.indexForDate(date, 30)
            assertTrue("repeat on $date (index $current)", current != previous)
            previous = current
            date = date.plusDays(1)
        }
    }

    @Test
    fun differsFromPreviousDay_isTrueForCycle30() {
        assertTrue(DailySelection.differsFromPreviousDay(LocalDate.of(2026, 12, 4), 30))
        assertTrue(DailySelection.differsFromPreviousDay(LocalDate.of(2027, 1, 1), 30))
    }

    @Test
    fun bundledHadith_requiresSourceAndNumber() {
        val hadith = BundledHadith(1, "إنما الأعمال بالنيات", "صحيح البخاري", 1)
        assertEquals("صحيح البخاري 1", hadith.citation)
    }
}
