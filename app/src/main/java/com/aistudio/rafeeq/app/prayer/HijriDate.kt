package com.aistudio.rafeeq.app.prayer

import java.time.LocalDate
import kotlin.math.ceil

/**
 * Tabular (arithmetic) Islamic calendar — the Kuwaiti algorithm family.
 *
 * Written fresh for Al-Rafiq. The tabular calendar is an approximation:
 * real months follow moon sighting, so the displayed Hijri date can differ
 * from the locally observed date by about a day. The app therefore offers
 * a Hijri correction setting of −1 / 0 / +1 day ([HijriCorrection]), and
 * the UI labels the date as an approximation. Never present it as the
 * sighted date.
 */
data class HijriDate(val year: Int, val month: Int, val day: Int) {
    val monthNameArabic: String
        get() = HIJRI_MONTHS[month - 1]

    override fun toString(): String = "$day $monthNameArabic $year"

    companion object {
        val HIJRI_MONTHS = listOf(
            "محرم", "صفر", "ربيع الأول", "ربيع الآخر", "جمادى الأولى",
            "جمادى الآخرة", "رجب", "شعبان", "رمضان", "شوال",
            "ذو القعدة", "ذو الحجة",
        )
    }
}

enum class HijriCorrection(val days: Int) {
    MINUS_ONE(-1),
    NONE(0),
    PLUS_ONE(1),
}

object HijriCalendar {

    /** Julian Day Number of 1 Muharram 1 AH (tabular epoch). */
    private const val ISLAMIC_EPOCH_JDN = 1948439

    fun fromGregorian(date: LocalDate, correction: HijriCorrection = HijriCorrection.NONE): HijriDate {
        val target = gregorianJdn(date) + correction.days
        return fromJdn(target)
    }

    fun fromJdn(jdn: Int): HijriDate {
        val daysSinceEpoch = jdn - ISLAMIC_EPOCH_JDN
        // Binary search over years: the tabular year length is 354 or 355 days.
        var low = 1
        var high = daysSinceEpoch / 354 + 2
        while (low < high) {
            val mid = (low + high + 1) / 2
            if (islamicJdn(mid, 1, 1) - ISLAMIC_EPOCH_JDN <= daysSinceEpoch) low = mid else high = mid - 1
        }
        val year = low
        var remaining = daysSinceEpoch - (islamicJdn(year, 1, 1) - ISLAMIC_EPOCH_JDN)
        var month = 1
        while (month < 12) {
            val monthLength = islamicMonthLength(year, month)
            if (remaining < monthLength) break
            remaining -= monthLength
            month++
        }
        return HijriDate(year, month, remaining + 1)
    }

    fun toGregorian(hijri: HijriDate): LocalDate {
        val jdn = islamicJdn(hijri.year, hijri.month, hijri.day)
        return gregorianFromJdn(jdn)
    }

    fun islamicMonthLength(year: Int, month: Int): Int {
        // Odd months have 30 days, even months 29 — except Dhu al-Hijja
        // in a leap year, which has 30.
        if (month == 12) return if (isIslamicLeapYear(year)) 30 else 29
        return if (month % 2 == 1) 30 else 29
    }

    fun isIslamicLeapYear(year: Int): Boolean {
        // Leap years in the 30-year cycle: 2, 5, 7, 10, 13, 16, 18, 21, 24, 26, 29.
        return (11 * year + 14) % 30 < 11
    }

    /** Julian Day Number of a tabular Islamic date. */
    fun islamicJdn(year: Int, month: Int, day: Int): Int {
        return day + ceil(29.5 * (month - 1)).toInt() +
            (year - 1) * 354 + (3 + 11 * year) / 30 + ISLAMIC_EPOCH_JDN
    }

    /** Julian Day Number of a Gregorian date. */
    fun gregorianJdn(date: LocalDate): Int {
        val y = date.year
        val m = date.monthValue
        val d = date.dayOfMonth
        val a = (14 - m) / 12
        val y2 = y + 4800 - a
        val m2 = m + 12 * a - 3
        return d + (153 * m2 + 2) / 5 + 365 * y2 + y2 / 4 - y2 / 100 + y2 / 400 - 32045
    }

    private fun gregorianFromJdn(jdn: Int): LocalDate {
        // Fliegel–Van Flandern inverse.
        val l = jdn + 68569
        val n = 4 * l / 146097
        val l2 = l - (146097 * n + 3) / 4
        val i = 4000 * (l2 + 1) / 1461001
        val l3 = l2 - 1461 * i / 4 + 31
        val j = 80 * l3 / 2447
        val day = l3 - 2447 * j / 80
        val l4 = j / 11
        val month = j + 2 - 12 * l4
        val year = 100 * (n - 49) + i + l4
        return LocalDate.of(year, month, day)
    }
}
