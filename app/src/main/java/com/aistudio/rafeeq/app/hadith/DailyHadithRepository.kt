package com.aistudio.rafeeq.app.hadith

import android.content.Context
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import java.time.LocalDate

/**
 * Bundled offline hadith dataset (assets/hadiths.json — Sahih al-Bukhari
 * and Sahih Muslim only). Every entry carries its source and number;
 * nothing is invented, generated or paraphrased. Selection is
 * deterministic by date; the same hadith never appears on two
 * consecutive days (see DailySelection + unit test).
 */
@Serializable
data class HadithJsonEntry(
    val id: Int,
    val number: Int,
    val source: String,
    val text: String,
)

class DailyHadithRepository(context: Context) {

    private val hadiths: List<BundledHadith> by lazy {
        val json = context.assets.open("hadiths.json").bufferedReader().readText()
        val entries = Json { ignoreUnknownKeys = true }
            .decodeFromString<HadithJsonWrapper>(json).hadiths
        entries.map { BundledHadith(it.id, it.text, it.source, it.number) }
    }

    @Serializable
    private data class HadithJsonWrapper(val hadiths: List<HadithJsonEntry>)

    fun count(): Int = hadiths.size

    fun hadithForDate(date: LocalDate = LocalDate.now()): BundledHadith {
        require(hadiths.isNotEmpty()) { "bundled hadith dataset is empty" }
        return hadiths[DailySelection.indexForDate(date, hadiths.size)]
    }

    fun hadithForToday(): BundledHadith = hadithForDate(LocalDate.now())
}
