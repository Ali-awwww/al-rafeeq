package com.aistudio.rafeeq.app.scan

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ScanValidateTest {

    private fun day(
        date: String = "2026-12-04",
        fajr: String = "05:55",
        dhuhr: String = "12:25",
        asr: String = "15:08",
        maghrib: String = "17:28",
        isha: String = "18:49",
        hijriDay: Int? = 23,
    ) = ScannedDay(date, hijriDay, fajr, dhuhr, asr, maghrib, isha)

    @Test
    fun `valid day passes with no flags`() {
        val result = ScanValidation.validate("كانون الأول 2026", listOf(day()))
        assertEquals(1, result.days.size)
        assertTrue(result.flags.isEmpty())
    }

    @Test
    fun `out-of-order times are flagged and dropped`() {
        val bad = day(fajr = "18:49", isha = "05:55")
        val result = ScanValidation.validate("كانون الأول 2026", listOf(day(), bad))
        assertEquals(1, result.days.size)
        assertEquals(1, result.flags.size)
        assertTrue(result.flags[0].contains("ترتيب"))
    }

    @Test
    fun `unreadable time is flagged and dropped`() {
        val bad = day(asr = "")
        val result = ScanValidation.validate("كانون الأول 2026", listOf(bad))
        assertTrue(result.days.isEmpty())
        assertEquals(1, result.flags.size)
    }

    @Test
    fun `hijri day out of range is flagged`() {
        val bad = day(hijriDay = 31)
        val result = ScanValidation.validate("كانون الأول 2026", listOf(bad))
        assertTrue(result.days.isEmpty())
        assertTrue(result.flags[0].contains("الهجري"))
    }

    @Test
    fun `invalid date is flagged`() {
        val bad = day(date = "not-a-date")
        val result = ScanValidation.validate("كانون الأول 2026", listOf(bad))
        assertTrue(result.days.isEmpty())
    }
}
