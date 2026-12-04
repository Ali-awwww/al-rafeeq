package com.aistudio.rafeeq.app.hadith

import android.content.Context
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import java.time.LocalDate

/**
 * Mishkat — 30 days bundled offline (assets/mishkat/mishkat-30-days.json).
 * Structure built in v1.0.0; content is the researcher's DRAFT and goes
 * to Ali for approval before ship (the JSON carries its own status line).
 *
 * Day number = (DAY_OF_YEAR − 1) % 30 + 1 (same pattern as the Muslim
 * Assistant's Mishkat) — no two consecutive days repeat.
 */
@Serializable
data class MishkatDay(
    val day: Int,
    val title: String,
    val surah_name: String,
    val surah: Int,
    val ayah_start: Int,
    val ayah_end: Int,
    val nawawi: Int,
    val verse_text: String,
    val hadith_text: String,
    val hadith_source: String,
    val hadith_number: String? = null,
    val hadith_source_note: String = "",
    val reflection: String,
    val note: String? = null,
    val verse_span_note: String? = null,
)

@Serializable
data class MishkatFile(
    val status: String,
    val cycle_days: Int,
    val verse_source: String,
    val hadith_source: String,
    val days: List<MishkatDay>,
)

class MishkatRepository(context: Context) {

    private val file: MishkatFile by lazy {
        val json = context.assets.open("mishkat/mishkat-30-days.json").bufferedReader().readText()
        Json { ignoreUnknownKeys = true }.decodeFromString<MishkatFile>(json)
    }

    /** True while the content is still the unapproved draft. */
    val isDraft: Boolean get() = file.status.startsWith("DRAFT")

    fun dayForDate(date: LocalDate = LocalDate.now()): MishkatDay {
        require(file.days.isNotEmpty()) { "mishkat content is empty" }
        return file.days[DailySelection.indexForDate(date, file.days.size)]
    }

    fun day(number: Int): MishkatDay? = file.days.firstOrNull { it.day == number }

    fun allDays(): List<MishkatDay> = file.days

    fun statusLine(): String = file.status
}
