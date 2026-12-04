package com.aistudio.rafeeq.app.hadith

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

/**
 * Fix round (reviewer F1): HomeScreen calls AyahOfDayData.forDate —
 * the member that actually exists. This test pins that call: every
 * day of the 30-day cycle returns a valid ayah, deterministically,
 * and consecutive days differ.
 */
class AyahOfDayTest {

    @Test
    fun everyDayReturnsValidAyah() {
        val start = LocalDate.of(2026, 12, 1)
        for (i in 0 until 30) {
            val ayah = AyahOfDayData.forDate(start.plusDays(i.toLong()))
            assertTrue("day $i reference blank", ayah.reference.isNotBlank())
            assertTrue("day $i theme blank", ayah.theme.isNotBlank())
        }
    }

    @Test
    fun deterministic() {
        val date = LocalDate.of(2026, 12, 4)
        assertEquals(AyahOfDayData.forDate(date), AyahOfDayData.forDate(date))
    }

    @Test
    fun consecutiveDaysDiffer() {
        val first = AyahOfDayData.forDate(LocalDate.of(2026, 12, 1))
        val second = AyahOfDayData.forDate(LocalDate.of(2026, 12, 2))
        assertNotEquals(first, second)
    }

    @Test
    fun cycleRepeatsAfterThirtyDays() {
        val a = AyahOfDayData.forDate(LocalDate.of(2026, 12, 1))
        val b = AyahOfDayData.forDate(LocalDate.of(2026, 12, 31))
        assertEquals(a, b)
    }
}
