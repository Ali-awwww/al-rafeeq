package com.aistudio.rafeeq.app.khatma

import org.junit.Assert.assertEquals
import org.junit.Test
import java.time.LocalDate

class KhatmaLogicTest {

    @Test
    fun pagesPerDay_matchesKnownPlanLengths() {
        assertEquals(21, KhatmaLogic.pagesPerDay(30))
        assertEquals(11, KhatmaLogic.pagesPerDay(60))
        assertEquals(7, KhatmaLogic.pagesPerDay(90))
        assertEquals(4, KhatmaLogic.pagesPerDay(180))
        assertEquals(2, KhatmaLogic.pagesPerDay(365))
    }

    @Test
    fun juzBoundaries_matchMadinahMushaf() {
        assertEquals(1, KhatmaLogic.juzForPage(1))
        assertEquals(1, KhatmaLogic.juzForPage(21))
        assertEquals(2, KhatmaLogic.juzForPage(22))
        assertEquals(2, KhatmaLogic.juzForPage(41))
        assertEquals(3, KhatmaLogic.juzForPage(42))
        assertEquals(29, KhatmaLogic.juzForPage(581))
        assertEquals(30, KhatmaLogic.juzForPage(582))
        assertEquals(30, KhatmaLogic.juzForPage(604))
    }

    @Test
    fun juzProgress_countsReadPages() {
        val completed = setOf(1, 2, 3, 22, 23)
        val (done, total) = KhatmaLogic.juzProgress(1, completed)
        assertEquals(3, done)
        assertEquals(21, total)
        val (done2, total2) = KhatmaLogic.juzProgress(2, completed)
        assertEquals(2, done2)
        assertEquals(20, total2)
    }

    @Test
    fun streak_countsConsecutiveDays() {
        val today = LocalDate.of(2026, 12, 4)
        val dates = setOf(
            LocalDate.of(2026, 12, 4),
            LocalDate.of(2026, 12, 3),
            LocalDate.of(2026, 12, 2),
            LocalDate.of(2026, 11, 30),
        )
        assertEquals(3, KhatmaLogic.currentStreak(dates, today))
    }

    @Test
    fun streak_survivesTodayNotReadYet() {
        val today = LocalDate.of(2026, 12, 4)
        val dates = setOf(
            LocalDate.of(2026, 12, 3),
            LocalDate.of(2026, 12, 2),
        )
        assertEquals(2, KhatmaLogic.currentStreak(dates, today))
    }

    @Test
    fun streak_isZeroWithNoHistory() {
        assertEquals(0, KhatmaLogic.currentStreak(emptySet(), LocalDate.of(2026, 12, 4)))
    }

    @Test
    fun streak_breaksOnGap() {
        val today = LocalDate.of(2026, 12, 4)
        val dates = setOf(
            LocalDate.of(2026, 12, 4),
            LocalDate.of(2026, 12, 2),
        )
        assertEquals(1, KhatmaLogic.currentStreak(dates, today))
    }

    @Test
    fun pagesRemainingToday() {
        assertEquals(21, KhatmaLogic.pagesRemainingToday(21, 0))
        assertEquals(0, KhatmaLogic.pagesRemainingToday(21, 21))
        assertEquals(0, KhatmaLogic.pagesRemainingToday(21, 30))
    }
}
