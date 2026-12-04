package com.aistudio.rafeeq.app.update

import com.aistudio.rafeeq.app.BuildConfig
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.net.HttpURLConnection
import java.net.URL

/**
 * Update check against the apps showcase (https://apps-showcase.pages.dev).
 * The showcase lists every app with its latest tag + apkUrl; this app
 * looks for the "al-rafeeq" entry and compares its versionCode with
 * the installed one. No Firebase, no in-app update library — the user
 * is sent to the release page when a newer version exists.
 *
 * Minimal JSON extraction (no extra dependency): the response is a flat
 * object of app entries; we find the al-rafeeq block and read its
 * versionCode / versionName / apkUrl fields.
 */
object UpdateChecker {

    const val API_URL = "https://apps-showcase.pages.dev/api/latest"
    const val APP_KEY = "al-rafeeq"

    data class UpdateInfo(
        val available: Boolean,
        val latestVersionName: String?,
        val latestVersionCode: Int?,
        val apkUrl: String?,
        val error: String? = null,
    )

    suspend fun check(): UpdateInfo = withContext(Dispatchers.IO) {
        runCatching {
            val connection = (URL(API_URL).openConnection() as HttpURLConnection).apply {
                connectTimeout = 15_000
                readTimeout = 15_000
                setRequestProperty("Accept", "application/json")
            }
            if (connection.responseCode != HttpURLConnection.HTTP_OK) {
                return@runCatching UpdateInfo(false, null, null, null, "HTTP ${connection.responseCode}")
            }
            val body = connection.inputStream.bufferedReader().readText()
            // Find the al-rafeeq entry block: "al-rafeeq": { ... }
            val keyIndex = body.indexOf("\"$APP_KEY\"")
            if (keyIndex < 0) {
                return@runCatching UpdateInfo(false, null, null, null, "al-rafeeq not listed yet")
            }
            val blockEnd = body.indexOf("}", keyIndex).coerceAtLeast(keyIndex)
            val block = body.substring(keyIndex, blockEnd)
            fun field(name: String): String? =
                Regex("\"$name\"\\s*:\\s*\"([^\"]*)\"").find(block)?.groupValues?.get(1)
            fun intField(name: String): Int? =
                Regex("\"$name\"\\s*:\\s*(\\d+)").find(block)?.groupValues?.get(1)?.toIntOrNull()
            val latestCode = intField("versionCode")
            val latestName = field("versionName") ?: field("tag")
            val apkUrl = field("apkUrl")
            val available = latestCode != null && latestCode > BuildConfig.VERSION_CODE
            UpdateInfo(available, latestName, latestCode, apkUrl)
        }.getOrElse { e ->
            UpdateInfo(false, null, null, null, e.message)
        }
    }
}
