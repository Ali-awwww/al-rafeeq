package com.aistudio.rafeeq.app.scan

import android.content.Context
import android.graphics.Bitmap
import android.util.Base64
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.ByteArrayOutputStream
import java.net.HttpURLConnection
import java.net.URL

/**
 * Photo-table analyzer for the muezzin: photograph a printed monthly
 * prayer-time table, Gemini reads the OCR, and the result lands on a
 * REVIEW screen — nothing is approved automatically. The validator
 * rejects impossible values (Fajr after sunrise, times out of order,
 * Hijri day out of range) before the review screen is even shown.
 *
 * The Gemini API key is the user's own key, stored in DataStore by the
 * scan screen (never in code, never logged). Without a key the feature
 * reports "no key configured" honestly.
 *
 * Model: gemini-2.0-flash (fast, cheap, good at OCR tables).
 */
object PhotoTableAnalyzer {

    /** Validator: rejects impossible values before the review screen. */
    fun validate(monthLabel: String, days: List<ScannedDay>): ScanResult =
        ScanValidation.validate(monthLabel, days)

    private const val MODEL = "gemini-2.0-flash"
    private const val API_BASE = "https://generativelanguage.googleapis.com/v1beta/models/"

    private val PROMPT = """
        اقرأ جدول مواقيت الصلاة في هذه الصورة (جدول شهري مطبوع).
        أعد JSON فقط بهذا الشكل، بدون أي نص آخر:
        {"month_label": "اسم الشهر كما في الصورة", "days": [
          {"date": "2026-12-04", "hijri_day": 23, "fajr": "05:55", "dhuhr": "12:25", "asr": "15:08", "maghrib": "17:28", "isha": "18:49"}
        ]}
        الأوقات بصيغة HH:MM (24 ساعة). إن لم تستطع قراءة خلية اتركها "" ولا تخمّن.
    """.trimIndent()

    suspend fun analyze(context: Context, bitmap: Bitmap, apiKey: String): Result<ScanResult> =
        withContext(Dispatchers.IO) {
            runCatching {
                require(apiKey.isNotBlank()) { "no Gemini API key configured" }
                val stream = ByteArrayOutputStream()
                bitmap.compress(Bitmap.CompressFormat.JPEG, 85, stream)
                val base64 = Base64.encodeToString(stream.toByteArray(), Base64.NO_WRAP)
                val requestBody = JSONObject().apply {
                    put("contents", org.json.JSONArray().put(JSONObject().apply {
                        put("parts", org.json.JSONArray().put(JSONObject().apply {
                            put("text", PROMPT)
                        }).put(JSONObject().apply {
                            put("inline_data", JSONObject().apply {
                                put("mime_type", "image/jpeg")
                                put("data", base64)
                            })
                        }))
                    }))
                    put("generationConfig", JSONObject().apply {
                        put("response_mime_type", "application/json")
                        put("temperature", 0.0)
                    })
                }
                val url = URL("$API_BASE$MODEL:generateContent?key=$apiKey")
                val connection = (url.openConnection() as HttpURLConnection).apply {
                    requestMethod = "POST"
                    connectTimeout = 30_000
                    readTimeout = 60_000
                    setRequestProperty("Content-Type", "application/json")
                    doOutput = true
                }
                connection.outputStream.use { it.write(requestBody.toString().toByteArray(Charsets.UTF_8)) }
                if (connection.responseCode != HttpURLConnection.HTTP_OK) {
                    val err = connection.errorStream?.bufferedReader()?.readText() ?: ""
                    throw IllegalStateException("Gemini HTTP ${connection.responseCode}: $err")
                }
                val body = connection.inputStream.bufferedReader().readText()
                val text = JSONObject(body)
                    .getJSONArray("candidates").getJSONObject(0)
                    .getJSONObject("content").getJSONArray("parts")
                    .getJSONObject(0).getString("text")
                val parsed = JSONObject(text)
                val monthLabel = parsed.optString("month_label", "")
                val daysJson = parsed.getJSONArray("days")
                val days = mutableListOf<ScannedDay>()
                for (i in 0 until daysJson.length()) {
                    val d = daysJson.getJSONObject(i)
                    days.add(
                        ScannedDay(
                            gregorianDate = d.optString("date", ""),
                            hijriDay = if (d.has("hijri_day") && !d.isNull("hijri_day")) d.optInt("hijri_day") else null,
                            fajr = d.optString("fajr", ""),
                            dhuhr = d.optString("dhuhr", ""),
                            asr = d.optString("asr", ""),
                            maghrib = d.optString("maghrib", ""),
                            isha = d.optString("isha", ""),
                        ),
                    )
                }
                validate(monthLabel, days)
            }
        }
}
