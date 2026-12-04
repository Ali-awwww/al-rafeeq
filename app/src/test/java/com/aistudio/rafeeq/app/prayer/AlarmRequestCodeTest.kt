package com.aistudio.rafeeq.app.prayer

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Fix round (reviewer F2): prayer alarms must use a DISTINCT request
 * code per day — reusing 2001–2007 for tomorrow cancels today's
 * alarms. requestCodeFor(base, dayOffset) = base + dayOffset*100.
 */
class AlarmRequestCodeTest {

    private val bases = listOf(
        AlarmRequestCodes.REQUEST_FAJR,
        AlarmRequestCodes.REQUEST_SUNRISE,
        AlarmRequestCodes.REQUEST_DHUHR,
        AlarmRequestCodes.REQUEST_ASR,
        AlarmRequestCodes.REQUEST_MAGHRIB,
        AlarmRequestCodes.REQUEST_ISHA,
        AlarmRequestCodes.REQUEST_QIYAM,
    )

    @Test
    fun todayAndTomorrowCodesDiffer() {
        for (base in bases) {
            assertNotEquals(
                "base $base collides across days",
                AlarmRequestCodes.requestCodeFor(base, 0),
                AlarmRequestCodes.requestCodeFor(base, 1),
            )
        }
    }

    @Test
    fun allSevenPrayersDistinctWithinADay() {
        val codes = bases.map { AlarmRequestCodes.requestCodeFor(it, 0) }
        assertEquals(7, codes.toSet().size)
    }

    @Test
    fun allFourteenCodesDistinctAcrossTwoDays() {
        val codes = bases.flatMap {
            listOf(
                AlarmRequestCodes.requestCodeFor(it, 0),
                AlarmRequestCodes.requestCodeFor(it, 1),
            )
        }
        assertEquals(14, codes.toSet().size)
    }

    @Test
    fun dayOffsetZeroIsTheBase() {
        assertEquals(2001, AlarmRequestCodes.requestCodeFor(2001, 0))
    }

    @Test
    fun dayOffsetOneAddsOneHundred() {
        assertEquals(2101, AlarmRequestCodes.requestCodeFor(2001, 1))
        assertEquals(2107, AlarmRequestCodes.requestCodeFor(2007, 1))
    }

    @Test
    fun codesStayPositiveForReasonableOffsets() {
        for (offset in 0..6) {
            for (base in bases) {
                assertTrue(AlarmRequestCodes.requestCodeFor(base, offset) > 0)
            }
        }
    }
}
