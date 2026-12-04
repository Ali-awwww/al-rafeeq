package com.aistudio.rafeeq.app.quran

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import java.net.HttpURLConnection
import java.net.URL

/**
 * Tafsir — ONLINE ONLY in v1.0.0, honestly labelled in the UI
 * ("التفسير يحتاج اتصالاً بالإنترنت"). Offline tafsir is V2.
 * Source: api.quran.com (Ibn Kathir default; Al-Muyassar, Al-Qurtubi,
 * Al-Jalalayn, Al-Baghawi, Al-Wasit also available).
 *
 * Parsing (F13): the response is decoded with kotlinx.serialization —
 * the old hand-rolled regex only unescaped \n and \" and left \uXXXX
 * escapes raw. The API returns {"tafsir": {"text": "...", ...}}.
 *
 * NOTE (fix round, spec deviation — see BUILD §5): the approximate
 * rule-based TajweedHighlighter was REMOVED. There is no bundled Quran
 * text in v1.0.0 to highlight (pages are SVG images), so the highlighter
 * had no reader to wire into and was dead code. Tajweed colouring
 * returns in V2 with the offline text.
 */
class TafsirRepository {
    companion object {
        const val TAFSIR_API_BASE = "https://api.quran.com/api/v4/tafsirs/"
        /** Ibn Kathir (id 169 in the quran.com catalogue). */
        const val DEFAULT_TAFSIR_ID = 169
        val TAFSIR_BOOKS = mapOf(
            169 to "تفسير ابن كثير",
            16 to "التفسير الميسر",
            90 to "تفسير القرطبي",
            91 to "تفسير الجلالين",
            92 to "تفسير البغوي",
            93 to "التفسير الوسيط",
        )
    }

    data class TafsirResult(val text: String, val bookName: String)

    @Serializable
    private data class TafsirApiResponse(val tafsir: TafsirEntry? = null)

    @Serializable
    private data class TafsirEntry(
        val text: String? = null,
        val language_name: String? = null,
        val author_name: String? = null,
    )

    private val json = Json { ignoreUnknownKeys = true }

    suspend fun tafsirForAyah(
        surah: Int,
        ayah: Int,
        tafsirId: Int = DEFAULT_TAFSIR_ID,
    ): Result<TafsirResult> = withContext(Dispatchers.IO) {
        runCatching {
            val url = "${TAFSIR_API_BASE}by_ayah/$surah:$ayah?tafsir_id=$tafsirId"
            val connection = (URL(url).openConnection() as HttpURLConnection).apply {
                connectTimeout = 15_000
                readTimeout = 30_000
                setRequestProperty("Accept", "application/json")
            }
            if (connection.responseCode != HttpURLConnection.HTTP_OK) {
                throw IllegalStateException("tafsir unavailable (HTTP ${connection.responseCode})")
            }
            val body = connection.inputStream.bufferedReader().readText()
            val text = json.decodeFromString<TafsirApiResponse>(body).tafsir?.text
                ?.takeIf { it.isNotBlank() }
                ?: throw IllegalStateException("tafsir text not found in response")
            TafsirResult(text, TAFSIR_BOOKS[tafsirId] ?: "التفسير")
        }
    }
}
