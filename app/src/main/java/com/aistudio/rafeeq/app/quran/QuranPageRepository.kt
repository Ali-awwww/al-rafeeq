package com.aistudio.rafeeq.app.quran

import android.content.Context
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import java.net.HttpURLConnection
import java.net.URL

/**
 * Mushaf pages (604) as SVG, downloaded once and cached as files.
 *
 * Primary: alfurqan.online — GET /api/v1/quran-text/page/{n} (v2 pages
 * carry real ayah-end marks, g.q-mark). Fallback mirror (independent):
 * quran.ws / GitHub quran-ws/quran-svg —
 * raw.githubusercontent.com/quran-ws/quran-svg/main/mushafs/hafs/kfqc/svg/NNN.svg
 * (R5: the single point of failure no longer stands).
 *
 * The pages are NOT bundled in the APK (size — rule L6, cap 25 MB).
 * Rate limit on alfurqan: 100 requests/minute per IP — the fetcher
 * downloads pages one at a time, on demand and for prefetch.
 */
class QuranPageRepository(private val context: Context) {

    companion object {
        const val PRIMARY_BASE = "https://alfurqan.online/api/v1/quran-text/page/"
        const val MIRROR_BASE =
            "https://raw.githubusercontent.com/quran-ws/quran-svg/main/mushafs/hafs/kfqc/svg/"
        const val TOTAL_PAGES = 604
    }

    private val pagesDir: File by lazy {
        File(context.filesDir, "mushaf-pages").apply { mkdirs() }
    }

    fun pageFile(page: Int): File {
        require(page in 1..TOTAL_PAGES) { "page out of range" }
        return File(pagesDir, "%03d.svg".format(page))
    }

    fun isCached(page: Int): Boolean = pageFile(page).let { it.exists() && it.length() > 0 }

    fun cachedCount(): Int = pagesDir.listFiles()?.count { it.name.endsWith(".svg") } ?: 0

    /** Returns the local SVG file, downloading it first if needed. */
    suspend fun getPage(page: Int): Result<File> = withContext(Dispatchers.IO) {
        val file = pageFile(page)
        if (isCached(page)) return@withContext Result.success(file)
        downloadTo(page, PRIMARY_BASE + page, file)
            .recoverCatching {
                // Primary failed — try the independent mirror (same mushaf).
                downloadTo(page, MIRROR_BASE + "%03d.svg".format(page), file).getOrThrow()
            }
    }

    /** Prefetch a range (e.g. the next juz) in the background. */
    suspend fun prefetch(fromPage: Int, toPage: Int) = withContext(Dispatchers.IO) {
        for (page in fromPage.coerceIn(1, TOTAL_PAGES)..toPage.coerceIn(1, TOTAL_PAGES)) {
            if (!isCached(page)) {
                runCatching { getPage(page) }
            }
        }
    }

    private fun downloadTo(page: Int, url: String, file: File): Result<File> {
        return runCatching {
            val connection = (URL(url).openConnection() as HttpURLConnection).apply {
                connectTimeout = 15_000
                readTimeout = 30_000
                setRequestProperty("Accept", "image/svg+xml")
                setRequestProperty("User-Agent", "Al-Rafiq/1.0.0")
            }
            if (connection.responseCode != HttpURLConnection.HTTP_OK) {
                throw IllegalStateException("HTTP ${connection.responseCode} for page $page from $url")
            }
            // Atomic download (F14): temp file + rename, so a failed
            // download never leaves a partial file that isCached() serves.
            val tmp = File(file.parentFile, file.name + ".tmp")
            try {
                connection.inputStream.use { input ->
                    FileOutputStream(tmp).use { output -> input.copyTo(output) }
                }
                if (tmp.length() <= 0) throw IllegalStateException("empty download for page $page")
                if (!tmp.renameTo(file)) throw IllegalStateException("could not store page $page")
            } finally {
                if (tmp.exists()) tmp.delete()
            }
            if (!isCached(page)) throw IllegalStateException("empty download for page $page")
            file
        }
    }

    /** Deletes cached pages (storage management in Settings). */
    fun clearCache(): Int {
        var deleted = 0
        pagesDir.listFiles()?.forEach { if (it.delete()) deleted++ }
        return deleted
    }
}
