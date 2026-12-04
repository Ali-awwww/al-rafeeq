package com.aistudio.rafeeq.app.quran

/**
 * The ten reciters (mp3quran identifiers) + audio sources.
 *
 * Surah audio: mp3quran v3 — <server>/<nnn>.mp3.
 * Ayah samples: cdn.islamic.network — real samples exist for four
 * reciters only (112, 109, 118, 123); the other six fall back to
 * Minshawi's sample, LABELLED "عينة بديلة" (rule M4: an honest labelled
 * fallback beats a false voice). Sample availability is re-checked live
 * in QA-1.0.0.
 */
data class ReciterInfo(
    val mp3quranId: Int,
    val name: String,
    /** Edition id on cdn.islamic.network, or null when no real sample exists. */
    val sampleEdition: String?,
    /** Primary mp3quran moshaf server — verified live from the mp3quran
     *  v3 reciters API (https://www.mp3quran.net/api/v3/reciters?language=ar)
     *  on 2026-12-04; Minshawi r4/001.mp3 spot-checked HTTP 200. */
    val server: String,
)

object Reciters {
    val ALL: List<ReciterInfo> = listOf(
        ReciterInfo(112, "محمد صديق المنشاوي", "ar.minshawi", "https://cdn.mp3quran.net/audio/muhammad-minshawi/r4/"),
        ReciterInfo(109, "محمد أيوب", "ar.muhammadayyoub", "https://cdn.mp3quran.net/audio/muhammad-ayyub/r2/"),
        ReciterInfo(92, "ياسر الدوسري", null, "https://cdn.mp3quran.net/audio/yasser-dosari/r1/"),
        ReciterInfo(137, "أحمد طالب بن حميد", null, "https://cdn.mp3quran.net/audio/ahmad-humaid/r1/"),
        ReciterInfo(81, "فارس عباد", null, "https://cdn.mp3quran.net/audio/fares-abbad/r1/"),
        ReciterInfo(118, "محمود خليل الحصري", "ar.husary", "https://cdn.mp3quran.net/audio/mahmoud-husary/r5/"),
        ReciterInfo(123, "مشاري راشد العفاسي", "ar.alafasy", "https://cdn.mp3quran.net/audio/mishary-alafasy/r2/"),
        ReciterInfo(51, "عبدالباسط عبدالصمد", null, "https://cdn.mp3quran.net/audio/abdulbasit-abdulsamad/r3/"),
        ReciterInfo(30, "سعد الغامدي", null, "https://cdn.mp3quran.net/audio/saad-ghamdi/r1/"),
        ReciterInfo(54, "عبدالرحمن السديس", null, "https://cdn.mp3quran.net/audio/abdulrahman-sudais/r1/"),
    )

    const val FALLBACK_SAMPLE_EDITION = "ar.minshawi" // Minshawi

    fun byId(id: Int): ReciterInfo? = ALL.firstOrNull { it.mp3quranId == id }

    /** mp3quran v3 surah audio URL: <server>/<nnn>.mp3 */
    fun surahAudioUrl(server: String, surahNumber: Int): String {
        return server.trimEnd('/') + "/%03d.mp3".format(surahNumber)
    }

    /** Ayah sample URL; returns (url, isFallback) so the UI can label it. */
    fun ayahSampleUrl(reciterId: Int, ayahNumber: Int): Pair<String, Boolean> {
        val reciter = byId(reciterId)
        val edition = reciter?.sampleEdition
        return if (edition != null) {
            "https://cdn.islamic.network/quran/audio/128/$edition/$ayahNumber.mp3" to false
        } else {
            "https://cdn.islamic.network/quran/audio/128/$FALLBACK_SAMPLE_EDITION/$ayahNumber.mp3" to true
        }
    }
}
