package com.aistudio.rafeeq.app.prayer

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId

/**
 * Prayer calculation vs an independent reference: PyEphem solar transit
 * for Damascus 2026-12-04 (MWL, Shafi'i) — Fajr 05:55, Sunrise 07:23,
 * Dhuhr 12:25, Asr 15:08, Maghrib 17:28, Isha 18:49, Midnight 23:42,
 * Qiyam 01:46. Success criterion §11.3 allows 1–2 minutes.
 */
class PrayerTimesCalculatorTest {

    private val damascus = PrayerTimesCalculator.calculate(
        date = LocalDate.of(2026, 12, 4),
        latitude = 33.5138,
        longitude = 36.2765,
        zoneId = ZoneId.of("Asia/Damascus"),
        method = CalculationMethod.MUSLIM_WORLD_LEAGUE,
    )

    private fun assertWithinMinutes(expected: LocalTime, actual: LocalTime, tolerance: Long = 2) {
        val diff = kotlin.math.abs(
            java.time.Duration.between(expected, actual).toMinutes(),
        )
        assertTrue("expected $expected ±${tolerance}m but got $actual", diff <= tolerance)
    }

    @Test
    fun damascus_mwl_matchesIndependentReference() {
        assertWithinMinutes(LocalTime.of(5, 55), damascus.fajr)
        assertWithinMinutes(LocalTime.of(7, 23), damascus.sunrise)
        assertWithinMinutes(LocalTime.of(12, 25), damascus.dhuhr)
        assertWithinMinutes(LocalTime.of(15, 8), damascus.asr)
        assertWithinMinutes(LocalTime.of(17, 28), damascus.maghrib)
        assertWithinMinutes(LocalTime.of(18, 49), damascus.isha)
        assertWithinMinutes(LocalTime.of(23, 42), damascus.midnight)
        assertWithinMinutes(LocalTime.of(1, 46), damascus.qiyamStart)
    }

    @Test
    fun timesAreOrderedThroughTheDay() {
        val times = listOf(
            damascus.fajr, damascus.sunrise, damascus.dhuhr,
            damascus.asr, damascus.maghrib, damascus.isha,
        )
        for (i in 0 until times.size - 1) {
            assertTrue("times out of order at $i: ${times[i]} vs ${times[i + 1]}", times[i] < times[i + 1])
        }
        assertTrue(damascus.qiyamStart < damascus.fajr || damascus.qiyamStart > damascus.isha)
    }

    @Test
    fun allElevenMethodsProduceOrderedTimes() {
        for (method in CalculationMethod.entries) {
            val t = PrayerTimesCalculator.calculate(
                date = LocalDate.of(2026, 12, 4),
                latitude = 33.5138,
                longitude = 36.2765,
                zoneId = ZoneId.of("Asia/Damascus"),
                method = method,
            )
            assertTrue("$method: fajr before sunrise", t.fajr < t.sunrise)
            assertTrue("$method: sunrise before dhuhr", t.sunrise < t.dhuhr)
            assertTrue("$method: dhuhr before asr", t.dhuhr < t.asr)
            assertTrue("$method: asr before maghrib", t.asr < t.maghrib)
            assertTrue("$method: maghrib before isha", t.maghrib < t.isha)
        }
    }

    @Test
    fun perPrayerAdjustmentShiftsExactly() {
        val adjusted = PrayerTimesCalculator.calculate(
            date = LocalDate.of(2026, 12, 4),
            latitude = 33.5138,
            longitude = 36.2765,
            zoneId = ZoneId.of("Asia/Damascus"),
            adjustments = PrayerAdjustments(fajr = 10, maghrib = -5),
        )
        assertEquals(damascus.fajr.plusMinutes(10), adjusted.fajr)
        assertEquals(damascus.maghrib.minusMinutes(5), adjusted.maghrib)
        assertEquals(damascus.dhuhr, adjusted.dhuhr)
        assertEquals(damascus.sunrise, adjusted.sunrise)
    }

    @Test
    fun hanafiAsrIsLaterThanShafiiAsr() {
        val hanafi = PrayerTimesCalculator.calculate(
            date = LocalDate.of(2026, 12, 4),
            latitude = 33.5138,
            longitude = 36.2765,
            zoneId = ZoneId.of("Asia/Damascus"),
            asrShadowFactor = 2.0,
        )
        assertTrue(hanafi.asr > damascus.asr)
    }

    @Test
    fun ummAlQuraIshaIsNinetyMinutesAfterMaghrib() {
        val t = PrayerTimesCalculator.calculate(
            date = LocalDate.of(2026, 12, 4),
            latitude = 33.5138,
            longitude = 36.2765,
            zoneId = ZoneId.of("Asia/Damascus"),
            method = CalculationMethod.UMM_AL_QURA,
        )
        assertEquals(t.maghrib.plusMinutes(90), t.isha)
    }

    @Test
    fun maghribMarginIsTwoMinutesAfterSunset() {
        // Sunset is not exposed; the margin is verified by comparing the
        // maghrib time against the raw sunset implied by the reference:
        // PyEphem sunset 17:26 + 2 min = 17:28 (already covered above).
        // Here we assert the constant itself so a future change is loud.
        assertEquals(2, PrayerTimesCalculator.MAGHRIB_MARGIN_MINUTES)
    }

    @Test
    fun southernHemisphereStillOrders() {
        val t = PrayerTimesCalculator.calculate(
            date = LocalDate.of(2026, 12, 4),
            latitude = -33.9,
            longitude = 151.2,
            zoneId = ZoneId.of("Australia/Sydney"),
        )
        assertTrue(t.fajr < t.sunrise && t.sunrise < t.dhuhr && t.dhuhr < t.asr)
        assertTrue(t.asr < t.maghrib && t.maghrib < t.isha)
    }
}
