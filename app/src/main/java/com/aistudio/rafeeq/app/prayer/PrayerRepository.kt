package com.aistudio.rafeeq.app.prayer

import com.aistudio.rafeeq.app.data.local.ScheduleDao
import com.aistudio.rafeeq.app.data.local.SettingsStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId

/**
 * The ONE calculation path (rule L7). Both the displayed times and the
 * alarms read from here — never from a second calculation. The location
 * defaults to Damascus (33.5138 / 36.2765, Asia/Damascus, MWL) until the
 * user picks a city; the picker offers the built-in city list.
 *
 * Scanned schedule (F8): when the muezzin has approved a scanned monthly
 * table, that day's times from the table OVERRIDE the calculated ones
 * for the five prayers (sunrise / midnight / qiyam still come from the
 * calculation). Because the alarms read through this same path, an
 * approved scan feeds the alarms automatically.
 */
class PrayerRepository(
    val settingsStore: SettingsStore,
    private val scheduleDao: ScheduleDao? = null,
) {

    data class Location(
        val latitude: Double,
        val longitude: Double,
        val cityName: String,
        val zoneId: ZoneId,
    )

    companion object {
        val DAMASCUS = Location(33.5138, 36.2765, "دمشق", ZoneId.of("Asia/Damascus"))

        /** Built-in cities (latitude / longitude / zone / default method). */
        val POPULAR_CITIES = listOf(
            DAMASCUS,
            Location(31.9517, 35.9327, "عمّان", ZoneId.of("Asia/Amman")),
            Location(33.8938, 35.5018, "بيروت", ZoneId.of("Asia/Beirut")),
            Location(31.5017, 34.4668, "غزة", ZoneId.of("Asia/Gaza")),
            Location(31.7683, 35.2137, "القدس", ZoneId.of("Asia/Hebron")),
            Location(21.4225, 39.8262, "مكة المكرمة", ZoneId.of("Asia/Riyadh")),
            Location(24.5247, 39.5692, "المدينة المنورة", ZoneId.of("Asia/Riyadh")),
            Location(24.7136, 46.6753, "الرياض", ZoneId.of("Asia/Riyadh")),
            Location(31.9454, 35.9284, "إربد", ZoneId.of("Asia/Amman")),
            Location(36.2021, 37.1343, "حلب", ZoneId.of("Asia/Damascus")),
            Location(34.8021, 38.9965, "تدمر", ZoneId.of("Asia/Damascus")),
            Location(25.2048, 55.2708, "دبي", ZoneId.of("Asia/Dubai")),
            Location(25.2854, 51.5310, "الدوحة", ZoneId.of("Asia/Qatar")),
            Location(29.3759, 47.9774, "الكويت", ZoneId.of("Asia/Kuwait")),
            Location(30.0444, 31.2357, "القاهرة", ZoneId.of("Africa/Cairo")),
            Location(41.0082, 28.9784, "إسطنبول", ZoneId.of("Europe/Istanbul")),
        )
    }

    suspend fun location(): Location {
        val settings = settingsStore.current()
        val lat = settings.latitude
        val lng = settings.longitude
        if (lat != null && lng != null) {
            // A corrupt stored zone id must never crash the app (F20):
            // fall back to the Damascus zone.
            val zone = runCatching { ZoneId.of(settings.timeZoneId) }
                .getOrDefault(ZoneId.of("Asia/Damascus"))
            return Location(lat, lng, settings.cityName, zone)
        }
        return DAMASCUS
    }

    suspend fun timesFor(date: LocalDate): CalculatedPrayerTimes {
        val settings = settingsStore.current()
        val loc = location()
        val calculated = PrayerTimesCalculator.calculate(
            date = date,
            latitude = loc.latitude,
            longitude = loc.longitude,
            zoneId = loc.zoneId,
            method = settings.calculationMethod,
            asrShadowFactor = settings.asrShadowFactor,
            adjustments = settings.adjustments,
        )
        // Approved scanned table overrides the five prayers for this day.
        val scanned = runCatching { scheduleDao?.dayForDate(date.toString()) }.getOrNull()
        if (scanned == null) return calculated
        fun parse(value: String): LocalTime? = runCatching {
            val parts = value.split(":")
            require(parts.size == 2)
            LocalTime.of(parts[0].toInt(), parts[1].toInt())
        }.getOrNull()
        return calculated.copy(
            fajr = parse(scanned.fajr) ?: calculated.fajr,
            dhuhr = parse(scanned.dhuhr) ?: calculated.dhuhr,
            asr = parse(scanned.asr) ?: calculated.asr,
            maghrib = parse(scanned.maghrib) ?: calculated.maghrib,
            isha = parse(scanned.isha) ?: calculated.isha,
        )
    }

    fun todayTimes(): Flow<CalculatedPrayerTimes> =
        settingsStore.settings.map { settings ->
            val loc = location()
            PrayerTimesCalculator.calculate(
                date = LocalDate.now(loc.zoneId),
                latitude = loc.latitude,
                longitude = loc.longitude,
                zoneId = loc.zoneId,
                method = settings.calculationMethod,
                asrShadowFactor = settings.asrShadowFactor,
                adjustments = settings.adjustments,
            )
        }
}
