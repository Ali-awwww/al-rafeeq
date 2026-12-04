package com.aistudio.rafeeq.app.hadith

import java.time.LocalDate

/**
 * Deterministic daily selection: ayah of the day and hadith of the day
 * are picked by the date, never at random (experience rule L8: any
 * "today" value must recompute when the date changes).
 *
 * Hadith rule: the same hadith never appears on two consecutive days.
 * With a 30-item cycle indexed by (dayOfYear − 1) % 30, consecutive days
 * always map to different indices — including the year boundary — which
 * the unit test proves for a full year. Every bundled hadith carries its
 * source and number; a hadith is never invented, generated or paraphrased.
 */
object DailySelection {

    /** Index into a cycle of [cycleSize] items for the given date. */
    fun indexForDate(date: LocalDate, cycleSize: Int): Int {
        require(cycleSize > 0) { "cycle size must be positive" }
        return (date.dayOfYear - 1) % cycleSize
    }

    /** True when two dates would select different items (no-repeat rule). */
    fun differsFromPreviousDay(date: LocalDate, cycleSize: Int): Boolean {
        return indexForDate(date, cycleSize) != indexForDate(date.minusDays(1), cycleSize)
    }
}

data class BundledHadith(
    val id: Int,
    val text: String,
    /** e.g. "صحيح البخاري" */
    val source: String,
    /** e.g. 6406 — sunnah.com numbering. */
    val number: Int,
) {
    init {
        require(text.isNotBlank()) { "hadith text must not be blank" }
        require(source.isNotBlank()) { "hadith source must not be blank" }
        require(number > 0) { "hadith number must be positive" }
    }

    val citation: String get() = "$source $number"
}

/** Ayah of the day: a reference (surah + ayahs), never a retyped text. */
data class AyahOfDay(
    val surahNumber: Int,
    val surahName: String,
    val ayahStart: Int,
    val ayahEnd: Int,
    val theme: String,
) {
    val reference: String get() = "سورة $surahName ($ayahStart" +
        (if (ayahEnd != ayahStart) "–$ayahEnd" else "") + ")"
}

/**
 * Ayah of the day — references only (surah + ayahs); the text is read
 * from the Mushaf page itself, never retyped. Lives in this pure file
 * (not in DailyHadithRepository, which needs Context) so it stays
 * unit-testable locally in AyahOfDayTest.
 */
object AyahOfDayData {
    val ALL: List<AyahOfDay> = listOf(
        AyahOfDay(2, "البقرة", 255, 255, "آية الكرسي"),
        AyahOfDay(2, "البقرة", 152, 152, "الذكر والشكر"),
        AyahOfDay(2, "البقرة", 186, 186, "الدعاء"),
        AyahOfDay(3, "آل عمران", 139, 139, "لا تهنوا"),
        AyahOfDay(13, "الرعد", 28, 28, "طمأنينة القلب"),
        AyahOfDay(94, "الشرح", 5, 6, "مع العسر يسرا"),
        AyahOfDay(93, "الضحى", 5, 5, "ولسوف يعطيك ربك"),
        AyahOfDay(39, "الزمر", 53, 53, "لا تقنطوا"),
        AyahOfDay(2, "البقرة", 153, 153, "الصبر والصلاة"),
        AyahOfDay(29, "العنكبوت", 45, 45, "الصلاة تنهى عن الفحشاء"),
        AyahOfDay(17, "الإسراء", 23, 23, "بر الوالدين"),
        AyahOfDay(31, "لقمان", 14, 14, "شكر الوالدين"),
        AyahOfDay(4, "النساء", 36, 36, "الإحسان"),
        AyahOfDay(24, "النور", 35, 35, "نور الله"),
        AyahOfDay(36, "يس", 58, 58, "سلام"),
        AyahOfDay(55, "الرحمن", 13, 13, "آلاء ربكما"),
        AyahOfDay(67, "الملك", 1, 2, "تبارك"),
        AyahOfDay(112, "الإخلاص", 1, 4, "التوحيد"),
        AyahOfDay(2, "البقرة", 201, 201, "دعاء الدنيا والآخرة"),
        AyahOfDay(3, "آل عمران", 8, 8, "الثبات"),
        AyahOfDay(7, "الأعراف", 55, 56, "ادعوا ربكم"),
        AyahOfDay(20, "طه", 114, 114, "زدني علما"),
        AyahOfDay(2, "البقرة", 286, 286, "لا يكلف الله نفسا"),
        AyahOfDay(59, "الحشر", 22, 24, "أسماء الله"),
        AyahOfDay(59, "الحشر", 18, 18, "اتقوا الله"),
        AyahOfDay(16, "النحل", 97, 97, "الحياة الطيبة"),
        AyahOfDay(2, "البقرة", 197, 197, "الحج"),
        AyahOfDay(103, "العصر", 1, 3, "والعصر"),
        AyahOfDay(2, "البقرة", 261, 261, "مثل الذين ينفقون"),
        AyahOfDay(18, "الكهف", 107, 107, "جنات الفردوس"),
    )

    fun forDate(date: LocalDate = LocalDate.now()): AyahOfDay {
        return ALL[DailySelection.indexForDate(date, ALL.size)]
    }
}
