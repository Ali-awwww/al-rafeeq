package com.aistudio.rafeeq.app.prayer

import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.acos
import kotlin.math.asin
import kotlin.math.atan
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.sin
import kotlin.math.tan

/**
 * Prayer-times calculation, written fresh for Al-Rafiq.
 *
 * Knowledge carried over (values only, no copied code): the eleven
 * calculation methods and their Fajr/Isha angles, the Shafi/Hanafi Asr
 * shadow factors (1 / 2), per-prayer adjustments of ±30 minutes, and the
 * +2 minute Maghrib margin. Method: standard solar-position arithmetic —
 * Julian day, solar declination, equation of time, hour angle — computed
 * on the phone for any location, fully offline.
 *
 * One calculation path serves both the displayed times and the alarms
 * (experience rule L7): [PrayerAlarmScheduler] calls [calculate] and
 * never recomputes times by any other route.
 */

enum class PrayerKey {
    FAJR, SUNRISE, DHUHR, ASR, MAGHRIB, ISHA, QIYAM
}

/**
 * One calculation method. [ishaAngle] is null when Isha is defined as a
 * fixed number of minutes after Maghrib instead ([ishaMinutesAfterMaghrib]).
 */
enum class CalculationMethod(
    val fajrAngle: Double,
    val ishaAngle: Double?,
    val ishaMinutesAfterMaghrib: Int?,
    val arabicName: String,
) {
    MUSLIM_WORLD_LEAGUE(18.0, 17.0, null, "رابطة العالم الإسلامي"),
    UMM_AL_QURA(18.5, null, 90, "أم القرى"),
    EGYPTIAN(19.5, 17.5, null, "الهيئة المصرية"),
    ISNA(15.0, 15.0, null, "أمريكا الشمالية"),
    KARACHI(18.0, 18.0, null, "جامعة كراتشي"),
    DUBAI(18.2, 18.2, null, "دبي"),
    DIYANET(18.0, 17.0, null, "تركيا"),
    KUWAIT(18.0, 17.5, null, "الكويت"),
    QATAR(18.0, null, 90, "قطر"),
    SINGAPORE(20.0, 18.0, null, "سنغافورة"),
    MOON_SIGHTING(18.0, 18.0, null, "لجنة رؤية الهلال"),
}

data class PrayerAdjustments(
    val fajr: Int = 0,
    val dhuhr: Int = 0,
    val asr: Int = 0,
    val maghrib: Int = 0,
    val isha: Int = 0,
) {
    init {
        require(fajr in -30..30) { "fajr adjustment out of ±30" }
        require(dhuhr in -30..30) { "dhuhr adjustment out of ±30" }
        require(asr in -30..30) { "asr adjustment out of ±30" }
        require(maghrib in -30..30) { "maghrib adjustment out of ±30" }
        require(isha in -30..30) { "isha adjustment out of ±30" }
    }

    fun forKey(key: PrayerKey): Int = when (key) {
        PrayerKey.FAJR -> fajr
        PrayerKey.DHUHR -> dhuhr
        PrayerKey.ASR -> asr
        PrayerKey.MAGHRIB -> maghrib
        PrayerKey.ISHA -> isha
        else -> 0
    }

    /** Returns a copy with [key] set to [value] (coerced to ±30). */
    fun withKey(key: PrayerKey, value: Int): PrayerAdjustments {
        val v = value.coerceIn(-30, 30)
        return when (key) {
            PrayerKey.FAJR -> copy(fajr = v)
            PrayerKey.DHUHR -> copy(dhuhr = v)
            PrayerKey.ASR -> copy(asr = v)
            PrayerKey.MAGHRIB -> copy(maghrib = v)
            PrayerKey.ISHA -> copy(isha = v)
            else -> this
        }
    }

    /** All adjustments back to zero. */
    fun reset(): PrayerAdjustments = PrayerAdjustments()
}

data class CalculatedPrayerTimes(
    val date: LocalDate,
    val fajr: LocalTime,
    val sunrise: LocalTime,
    val dhuhr: LocalTime,
    val asr: LocalTime,
    val maghrib: LocalTime,
    val isha: LocalTime,
    /** Middle of the night (Maghrib → next Fajr midpoint). */
    val midnight: LocalTime,
    /** Start of the last third of the night (Qiyam / Suhoor alarm). */
    val qiyamStart: LocalTime,
    val method: CalculationMethod,
    val latitude: Double,
    val longitude: Double,
) {
    fun timeOf(key: PrayerKey): LocalTime = when (key) {
        PrayerKey.FAJR -> fajr
        PrayerKey.SUNRISE -> sunrise
        PrayerKey.DHUHR -> dhuhr
        PrayerKey.ASR -> asr
        PrayerKey.MAGHRIB -> maghrib
        PrayerKey.ISHA -> isha
        PrayerKey.QIYAM -> qiyamStart
    }

    /** The prayer in progress now and the next one, with minutes remaining. */
    fun currentAndNext(now: LocalTime): Pair<PrayerKey, Int> {
        val ordered = listOf(
            PrayerKey.FAJR to fajr,
            PrayerKey.SUNRISE to sunrise,
            PrayerKey.DHUHR to dhuhr,
            PrayerKey.ASR to asr,
            PrayerKey.MAGHRIB to maghrib,
            PrayerKey.ISHA to isha,
        )
        for ((key, time) in ordered) {
            if (!now.isAfter(time)) {
                val minutes = java.time.Duration.between(now, time).toMinutes().toInt()
                return key to minutes
            }
        }
        // After Isha: next is tomorrow's Fajr.
        val minutes = java.time.Duration.between(now, LocalTime.MAX).toMinutes().toInt() + 1 +
            java.time.Duration.between(LocalTime.MIN, fajr).toMinutes().toInt()
        return PrayerKey.FAJR to minutes
    }
}

object PrayerTimesCalculator {

    /** Maghrib safety margin, minutes (knowledge value). */
    const val MAGHRIB_MARGIN_MINUTES = 2

    /** Solar depression angle used for sunrise / sunset (refraction). */
    const val SUNRISE_SUNSET_ANGLE = 0.833

    /** Default method for the app (Damascus uses MWL). */
    val DEFAULT_METHOD = CalculationMethod.MUSLIM_WORLD_LEAGUE

    /** Default Asr shadow factor: Shafi'i = 1, Hanafi = 2. */
    const val DEFAULT_ASR_SHADOW_FACTOR = 1.0

    fun calculate(
        date: LocalDate,
        latitude: Double,
        longitude: Double,
        zoneId: ZoneId,
        method: CalculationMethod = DEFAULT_METHOD,
        asrShadowFactor: Double = DEFAULT_ASR_SHADOW_FACTOR,
        adjustments: PrayerAdjustments = PrayerAdjustments(),
    ): CalculatedPrayerTimes {
        require(latitude in -90.0..90.0) { "latitude out of range" }
        require(longitude in -180.0..180.0) { "longitude out of range" }
        require(asrShadowFactor == 1.0 || asrShadowFactor == 2.0) {
            "asr shadow factor must be 1 (Shafi'i) or 2 (Hanafi)"
        }

        val tzHours = zoneId.rules.getOffset(date.atStartOfDay()).totalSeconds / 3600.0
        val sun = sunPosition(date)
        val midDay = fixHour(12.0 - sun.equationOfTime)

        fun angleTime(angleDeg: Double, afterMidday: Boolean): Double {
            val cosH = (sinDeg(-angleDeg) - sinDeg(latitude) * sinDeg(sun.declination)) /
                (cosDeg(latitude) * cosDeg(sun.declination))
            val hourAngle = acosDeg(cosH.coerceIn(-1.0, 1.0)) / 15.0
            return if (afterMidday) midDay + hourAngle else midDay - hourAngle
        }

        fun asrTime(): Double {
            val diff = abs(latitude - sun.declination)
            val asrAltitude = atanDeg(1.0 / (asrShadowFactor + tanDeg(diff)))
            val cosH = (sinDeg(asrAltitude) - sinDeg(latitude) * sinDeg(sun.declination)) /
                (cosDeg(latitude) * cosDeg(sun.declination))
            return midDay + acosDeg(cosH.coerceIn(-1.0, 1.0)) / 15.0
        }

        fun toLocal(rawHours: Double): LocalTime {
            val adjusted = fixHour(rawHours + tzHours - longitude / 15.0)
            return fromHours(adjusted)
        }

        val fajrRaw = angleTime(method.fajrAngle, afterMidday = false)
        val sunriseRaw = angleTime(SUNRISE_SUNSET_ANGLE, afterMidday = false)
        val sunsetRaw = angleTime(SUNRISE_SUNSET_ANGLE, afterMidday = true)
        val maghribRaw = sunsetRaw + MAGHRIB_MARGIN_MINUTES / 60.0
        val ishaRaw = if (method.ishaAngle != null) {
            angleTime(method.ishaAngle, afterMidday = true)
        } else {
            maghribRaw + (method.ishaMinutesAfterMaghrib ?: 90) / 60.0
        }

        // Night boundaries need tomorrow's Fajr (raw hours, same longitude math).
        val tomorrowSun = sunPosition(date.plusDays(1))
        val tomorrowMidDay = fixHour(12.0 - tomorrowSun.equationOfTime)
        val tomorrowFajrCosH = (sinDeg(-method.fajrAngle) -
            sinDeg(latitude) * sinDeg(tomorrowSun.declination)) /
            (cosDeg(latitude) * cosDeg(tomorrowSun.declination))
        val tomorrowFajrRaw = tomorrowMidDay -
            acosDeg(tomorrowFajrCosH.coerceIn(-1.0, 1.0)) / 15.0
        val nightLength = (tomorrowFajrRaw + 24.0) - maghribRaw
        val midnightRaw = maghribRaw + nightLength / 2.0
        val qiyamRaw = maghribRaw + nightLength * 2.0 / 3.0

        fun adjusted(key: PrayerKey, raw: Double): LocalTime {
            val minutes = adjustments.forKey(key)
            return toLocal(raw + minutes / 60.0)
        }

        return CalculatedPrayerTimes(
            date = date,
            fajr = adjusted(PrayerKey.FAJR, fajrRaw),
            sunrise = toLocal(sunriseRaw),
            dhuhr = adjusted(PrayerKey.DHUHR, midDay),
            asr = adjusted(PrayerKey.ASR, asrTime()),
            maghrib = adjusted(PrayerKey.MAGHRIB, maghribRaw),
            isha = adjusted(PrayerKey.ISHA, ishaRaw),
            midnight = toLocal(midnightRaw),
            qiyamStart = toLocal(qiyamRaw),
            method = method,
            latitude = latitude,
            longitude = longitude,
        )
    }

    private data class SunPosition(val declination: Double, val equationOfTime: Double)

    private fun sunPosition(date: LocalDate): SunPosition {
        val julianDay = julianDayAtMidnightUtc(date)
        val d = julianDay - 2451545.0
        val g = fixAngle(357.529 + 0.98560028 * d)
        val q = fixAngle(280.459 + 0.98564736 * d)
        val lambda = fixAngle(q + 1.915 * sinDeg(g) + 0.020 * sinDeg(2.0 * g))
        val e = 23.439 - 0.00000036 * d
        val raHours = fixAngle(atan2Deg(cosDeg(e) * sinDeg(lambda), cosDeg(lambda))) / 15.0
        val declination = asinDeg(sinDeg(e) * sinDeg(lambda))
        var equationOfTime = q / 15.0 - raHours
        if (equationOfTime > 12.0) equationOfTime -= 24.0
        if (equationOfTime < -12.0) equationOfTime += 24.0
        return SunPosition(declination, equationOfTime)
    }

    /** Julian day at 00:00 UTC of the given date. */
    fun julianDayAtMidnightUtc(date: LocalDate): Double {
        var y = date.year
        var m = date.monthValue
        val d = date.dayOfMonth
        if (m <= 2) {
            y -= 1
            m += 12
        }
        val a = floor(y / 100.0)
        val b = 2 - a + floor(a / 4.0)
        return floor(365.25 * (y + 4716)) + floor(30.6001 * (m + 1)) + d + b - 1524.5
    }

    private fun fixHour(hours: Double): Double {
        var h = hours % 24.0
        if (h < 0) h += 24.0
        return h
    }

    private fun fixAngle(angle: Double): Double {
        var a = angle % 360.0
        if (a < 0) a += 360.0
        return a
    }

    private fun fromHours(hours: Double): LocalTime {
        val totalMinutes = (hours * 60.0).let { kotlin.math.round(it).toInt() }
        val normalized = ((totalMinutes % (24 * 60)) + 24 * 60) % (24 * 60)
        return LocalTime.of(normalized / 60, normalized % 60)
    }

    private fun sinDeg(x: Double) = sin(x * PI / 180.0)
    private fun cosDeg(x: Double) = cos(x * PI / 180.0)
    private fun tanDeg(x: Double) = tan(x * PI / 180.0)
    private fun asinDeg(x: Double) = asin(x.coerceIn(-1.0, 1.0)) * 180.0 / PI
    private fun acosDeg(x: Double) = acos(x.coerceIn(-1.0, 1.0)) * 180.0 / PI
    private fun atanDeg(x: Double) = atan(x) * 180.0 / PI
    private fun atan2Deg(y: Double, x: Double) = atan2(y, x) * 180.0 / PI
}
