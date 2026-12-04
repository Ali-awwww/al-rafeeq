package com.aistudio.rafeeq.app.prayer

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

/**
 * Tabular Islamic calendar. The tabular date can differ from the observed
 * (sighted) date by about a day — the app exposes a ±1 day correction
 * for exactly that reason. Tests assert the tabular formula itself.
 */
class HijriDateTest {

    @Test
    fun december2026_isJumadaTheSecond_tabular() {
        // Tabular value (verified in Python against the same formula):
        // 2026-12-04 = 23 Jumada II 1448. The Adhan built-in timetable
        // puts Rajab 1 on 2026-12-10, one day later than tabular — the
        // ±1 correction exists for this gap.
        val hijri = HijriCalendar.fromGregorian(LocalDate.of(2026, 12, 4))
        assertEquals(1448, hijri.year)
        assertEquals(6, hijri.month)
        assertEquals(23, hijri.day)
    }

    @Test
    fun correctionShiftsByOneDay() {
        val base = HijriCalendar.fromGregorian(LocalDate.of(2026, 12, 4))
        val plus = HijriCalendar.fromGregorian(
            LocalDate.of(2026, 12, 4), HijriCorrection.PLUS_ONE,
        )
        assertEquals(base.day + 1, plus.day)
        assertEquals(base.month, plus.month)
    }

    @Test
    fun roundTrip_gregorianHijriGregorian() {
        val dates = listOf(
            LocalDate.of(2026, 12, 4),
            LocalDate.of(2026, 2, 19),
            LocalDate.of(2027, 1, 8),
            LocalDate.of(2025, 6, 15),
            LocalDate.of(2030, 3, 1),
        )
        for (date in dates) {
            val hijri = HijriCalendar.fromGregorian(date)
            assertEquals(date, HijriCalendar.toGregorian(hijri))
        }
    }

    @Test
    fun monthLengths_followOddEvenRule() {
        assertEquals(30, HijriCalendar.islamicMonthLength(1448, 1)) // Muharram
        assertEquals(29, HijriCalendar.islamicMonthLength(1448, 2)) // Safar
        assertEquals(30, HijriCalendar.islamicMonthLength(1448, 7)) // Rajab
        assertEquals(29, HijriCalendar.islamicMonthLength(1448, 8)) // Shaban
        assertEquals(30, HijriCalendar.islamicMonthLength(1448, 9)) // Ramadan
    }

    @Test
    fun dhuAlHijja_hasThirtyDaysInLeapYearsOnly() {
        // 1447 is a leap year in the 30-year cycle; 1448 is not.
        assertTrue(HijriCalendar.isIslamicLeapYear(1447))
        assertEquals(30, HijriCalendar.islamicMonthLength(1447, 12))
        assertEquals(29, HijriCalendar.islamicMonthLength(1448, 12))
    }

    @Test
    fun monthNames_areTwelveArabicNames() {
        assertEquals(12, HijriDate.HIJRI_MONTHS.size)
        assertEquals("رمضان", HijriDate.HIJRI_MONTHS[8])
        assertEquals("رجب", HijriDate.HIJRI_MONTHS[6])
    }
}
