package com.aistudio.rafeeq.app.scan

import java.time.LocalDate

/**
 * Pure validation of a scanned monthly prayer table (no Android
 * dependencies — unit-tested locally). The validator rejects impossible
 * values before the review screen: the five times must be strictly
 * ascending (Fajr < Dhuhr < Asr < Maghrib < Isha — sunrise is not part
 * of the scanned table, so no Fajr-after-sunrise check exists here),
 * unreadable cells are dropped rather than guessed, and the Hijri day
 * must be 1–30.
 */
data class ScannedDay(
    val gregorianDate: String, // yyyy-MM-dd
    val hijriDay: Int?,
    val fajr: String,
    val dhuhr: String,
    val asr: String,
    val maghrib: String,
    val isha: String,
)

data class ScanResult(
    val monthLabel: String,
    val days: List<ScannedDay>,
    /** Rows the validator flagged (index + reason) — shown in review. */
    val flags: List<String>,
)

object ScanValidation {

    fun validate(monthLabel: String, days: List<ScannedDay>): ScanResult {
        val flags = mutableListOf<String>()
        val kept = mutableListOf<ScannedDay>()
        for ((index, day) in days.withIndex()) {
            val problems = mutableListOf<String>()
            if (runCatching { LocalDate.parse(day.gregorianDate) }.isFailure) {
                problems.add("تاريخ غير صالح: ${day.gregorianDate}")
            }
            val times = listOf("الفجر" to day.fajr, "الظهر" to day.dhuhr, "العصر" to day.asr, "المغرب" to day.maghrib, "العشاء" to day.isha)
            val parsed = times.map { (name, value) ->
                name to runCatching {
                    val parts = value.split(":")
                    require(parts.size == 2)
                    val h = parts[0].toInt(); val m = parts[1].toInt()
                    require(h in 0..23 && m in 0..59)
                    h * 60 + m
                }.getOrNull()
            }
            for ((name, value) in parsed) {
                if (value == null) problems.add("$name: وقت غير مقروء")
            }
            val minutes = parsed.mapNotNull { it.second }
            if (minutes.size == 5 && minutes != minutes.sorted()) {
                problems.add("الأوقات ليست بترتيب تصاعدي")
            }
            if (day.hijriDay != null && day.hijriDay !in 1..30) {
                problems.add("اليوم الهجري خارج النطاق: ${day.hijriDay}")
            }
            if (problems.isEmpty()) kept.add(day) else flags.add("صف ${index + 1}: ${problems.joinToString("؛ ")}")
        }
        return ScanResult(monthLabel, kept, flags)
    }
}
