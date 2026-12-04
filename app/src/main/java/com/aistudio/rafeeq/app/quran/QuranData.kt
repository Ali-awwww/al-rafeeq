package com.aistudio.rafeeq.app.quran

/**
 * The 114 surahs: Arabic name, ayah count, Madinah-mushaf page range,
 * and Makki/Madani origin. Source: quran.com API v4 chapters, fetched
 * live on 2026-12-04 (pages are the printed mushaf pages 1–604).
 * No Quran text is bundled: pages come as SVG from alfurqan.online and
 * are cached as files on first download (see [QuranPageRepository]).
 */
data class SurahInfo(
    val number: Int,
    val nameArabic: String,
    val ayahCount: Int,
    val startPage: Int,
    val endPage: Int,
    val isMakki: Boolean,
)

object QuranData {

    const val TOTAL_PAGES = 604
    const val TOTAL_SURAHS = 114

    // number, name, ayahs, startPage, endPage, isMakki
    private val RAW: List<List<Any>> = listOf(
        listOf(1, "الفاتحة", 7, 1, 1, true),
        listOf(2, "البقرة", 286, 2, 49, false),
        listOf(3, "آل عمران", 200, 50, 76, false),
        listOf(4, "النساء", 176, 77, 106, false),
        listOf(5, "المائدة", 120, 106, 127, false),
        listOf(6, "الأنعام", 165, 128, 150, true),
        listOf(7, "الأعراف", 206, 151, 176, true),
        listOf(8, "الأنفال", 75, 177, 186, false),
        listOf(9, "التوبة", 129, 187, 207, false),
        listOf(10, "يونس", 109, 208, 221, true),
        listOf(11, "هود", 123, 221, 235, true),
        listOf(12, "يوسف", 111, 235, 248, true),
        listOf(13, "الرعد", 43, 249, 255, false),
        listOf(14, "إبراهيم", 52, 255, 261, true),
        listOf(15, "الحجر", 99, 262, 267, true),
        listOf(16, "النحل", 128, 267, 281, true),
        listOf(17, "الإسراء", 111, 282, 293, true),
        listOf(18, "الكهف", 110, 293, 304, true),
        listOf(19, "مريم", 98, 305, 312, true),
        listOf(20, "طه", 135, 312, 321, true),
        listOf(21, "الأنبياء", 112, 322, 331, true),
        listOf(22, "الحج", 78, 332, 341, false),
        listOf(23, "المؤمنون", 118, 342, 349, true),
        listOf(24, "النور", 64, 350, 359, false),
        listOf(25, "الفرقان", 77, 359, 366, true),
        listOf(26, "الشعراء", 227, 367, 376, true),
        listOf(27, "النمل", 93, 377, 385, true),
        listOf(28, "القصص", 88, 385, 396, true),
        listOf(29, "العنكبوت", 69, 396, 404, true),
        listOf(30, "الروم", 60, 404, 410, true),
        listOf(31, "لقمان", 34, 411, 414, true),
        listOf(32, "السجدة", 30, 415, 417, true),
        listOf(33, "الأحزاب", 73, 418, 427, false),
        listOf(34, "سبإ", 54, 428, 434, true),
        listOf(35, "فاطر", 45, 434, 440, true),
        listOf(36, "يس", 83, 440, 445, true),
        listOf(37, "الصافات", 182, 446, 452, true),
        listOf(38, "ص", 88, 453, 458, true),
        listOf(39, "الزمر", 75, 458, 467, true),
        listOf(40, "غافر", 85, 467, 476, true),
        listOf(41, "فصلت", 54, 477, 482, true),
        listOf(42, "الشورى", 53, 483, 489, true),
        listOf(43, "الزخرف", 89, 489, 495, true),
        listOf(44, "الدخان", 59, 496, 498, true),
        listOf(45, "الجاثية", 37, 499, 502, true),
        listOf(46, "الأحقاف", 35, 502, 506, true),
        listOf(47, "محمد", 38, 507, 510, false),
        listOf(48, "الفتح", 29, 511, 515, false),
        listOf(49, "الحجرات", 18, 515, 517, false),
        listOf(50, "ق", 45, 518, 520, true),
        listOf(51, "الذاريات", 60, 520, 523, true),
        listOf(52, "الطور", 49, 523, 525, true),
        listOf(53, "النجم", 62, 526, 528, true),
        listOf(54, "القمر", 55, 528, 531, true),
        listOf(55, "الرحمن", 78, 531, 534, false),
        listOf(56, "الواقعة", 96, 534, 537, true),
        listOf(57, "الحديد", 29, 537, 541, false),
        listOf(58, "المجادلة", 22, 542, 545, false),
        listOf(59, "الحشر", 24, 545, 548, false),
        listOf(60, "الممتحنة", 13, 549, 551, false),
        listOf(61, "الصف", 14, 551, 552, false),
        listOf(62, "الجمعة", 11, 553, 554, false),
        listOf(63, "المنافقون", 11, 554, 555, false),
        listOf(64, "التغابن", 18, 556, 557, false),
        listOf(65, "الطلاق", 12, 558, 559, false),
        listOf(66, "التحريم", 12, 560, 561, false),
        listOf(67, "الملك", 30, 562, 564, true),
        listOf(68, "القلم", 52, 564, 566, true),
        listOf(69, "الحاقة", 52, 566, 568, true),
        listOf(70, "المعارج", 44, 568, 570, true),
        listOf(71, "نوح", 28, 570, 571, true),
        listOf(72, "الجن", 28, 572, 573, true),
        listOf(73, "المزمل", 20, 574, 575, true),
        listOf(74, "المدثر", 56, 575, 577, true),
        listOf(75, "القيامة", 40, 577, 578, true),
        listOf(76, "الإنسان", 31, 578, 580, false),
        listOf(77, "المرسلات", 50, 580, 581, true),
        listOf(78, "النبإ", 40, 582, 583, true),
        listOf(79, "النازعات", 46, 583, 584, true),
        listOf(80, "عبس", 42, 585, 585, true),
        listOf(81, "التكوير", 29, 586, 586, true),
        listOf(82, "الانفطار", 19, 587, 587, true),
        listOf(83, "المطففين", 36, 587, 589, true),
        listOf(84, "الانشقاق", 25, 589, 589, true),
        listOf(85, "البروج", 22, 590, 590, true),
        listOf(86, "الطارق", 17, 591, 591, true),
        listOf(87, "الأعلى", 19, 591, 592, true),
        listOf(88, "الغاشية", 26, 592, 592, true),
        listOf(89, "الفجر", 30, 593, 594, true),
        listOf(90, "البلد", 20, 594, 594, true),
        listOf(91, "الشمس", 15, 595, 595, true),
        listOf(92, "الليل", 21, 595, 596, true),
        listOf(93, "الضحى", 11, 596, 596, true),
        listOf(94, "الشرح", 8, 596, 596, true),
        listOf(95, "التين", 8, 597, 597, true),
        listOf(96, "العلق", 19, 597, 597, true),
        listOf(97, "القدر", 5, 598, 598, true),
        listOf(98, "البينة", 8, 598, 599, false),
        listOf(99, "الزلزلة", 8, 599, 599, false),
        listOf(100, "العاديات", 11, 599, 600, true),
        listOf(101, "القارعة", 11, 600, 600, true),
        listOf(102, "التكاثر", 8, 600, 600, true),
        listOf(103, "العصر", 3, 601, 601, true),
        listOf(104, "الهمزة", 9, 601, 601, true),
        listOf(105, "الفيل", 5, 601, 601, true),
        listOf(106, "قريش", 4, 602, 602, true),
        listOf(107, "الماعون", 7, 602, 602, true),
        listOf(108, "الكوثر", 3, 602, 602, true),
        listOf(109, "الكافرون", 6, 603, 603, true),
        listOf(110, "النصر", 3, 603, 603, false),
        listOf(111, "المسد", 5, 603, 603, true),
        listOf(112, "الإخلاص", 4, 604, 604, true),
        listOf(113, "الفلق", 5, 604, 604, true),
        listOf(114, "الناس", 6, 604, 604, true),
    )

    val surahs: List<SurahInfo> = RAW.map { row ->
        SurahInfo(
            number = row[0] as Int,
            nameArabic = row[1] as String,
            ayahCount = row[2] as Int,
            startPage = row[3] as Int,
            endPage = row[4] as Int,
            isMakki = row[5] as Boolean,
        )
    }

    fun surah(number: Int): SurahInfo? = surahs.firstOrNull { it.number == number }

    /** The surah that starts on (or contains) the given mushaf page. */
    fun surahForPage(page: Int): SurahInfo? {
        require(page in 1..TOTAL_PAGES) { "page out of range" }
        return surahs.lastOrNull { it.startPage <= page }
    }

    fun search(query: String): List<SurahInfo> {
        val q = query.trim()
        if (q.isEmpty()) return surahs
        return surahs.filter { it.nameArabic.contains(q) || it.number.toString() == q }
    }
}
