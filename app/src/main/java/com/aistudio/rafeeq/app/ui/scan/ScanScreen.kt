package com.aistudio.rafeeq.app.ui.scan

import android.content.Context
import android.graphics.Bitmap
import android.graphics.ImageDecoder
import android.net.Uri
import android.os.Build
import android.provider.MediaStore
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.aistudio.rafeeq.app.RafeeqApp
import com.aistudio.rafeeq.app.data.local.MonthScheduleEntity
import com.aistudio.rafeeq.app.data.local.PrayerDayEntity
import com.aistudio.rafeeq.app.scan.PhotoTableAnalyzer
import com.aistudio.rafeeq.app.scan.ScanResult
import com.aistudio.rafeeq.app.theme.RafeeqColors
import com.aistudio.rafeeq.app.ui.components.RafeeqButton
import com.aistudio.rafeeq.app.ui.components.RafeeqCard
import com.aistudio.rafeeq.app.ui.components.SectionTitle
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch

private val Context.scanDataStore by preferencesDataStore(name = "rafeeq_scan")

/**
 * Photo-table scan for the muezzin: pick a photo of the printed monthly
 * table → Gemini reads it → REVIEW screen shows every day + every flag
 * → the muezzin approves, and only then is the schedule saved.
 * Nothing is approved automatically. The Gemini key is the user's own,
 * stored in a private DataStore (never in code, never logged).
 */
@Composable
fun ScanScreen(app: RafeeqApp, onBack: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val scroll = rememberScrollState()
    val apiKey by context.scanDataStore.data.map { it[stringPreferencesKey("gemini_api_key")] ?: "" }
        .collectAsState(initial = "")
    var keyInput by remember(apiKey) { mutableStateOf(apiKey) }
    var photoUri by remember { mutableStateOf<Uri?>(null) }
    var analyzing by remember { mutableStateOf(false) }
    var result by remember { mutableStateOf<ScanResult?>(null) }
    var error by remember { mutableStateOf<String?>(null) }
    var approved by remember { mutableStateOf(false) }

    val picker = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri ->
        photoUri = uri
        result = null
        approved = false
        error = null
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(scroll)
            .padding(horizontal = 16.dp, vertical = 8.dp),
    ) {
        Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = onBack) {
                Icon(Icons.Filled.ArrowBack, contentDescription = "رجوع", tint = RafeeqColors.Text)
            }
            Text(
                text = "مسح جدول شهري",
                fontSize = 20.sp,
                fontWeight = FontWeight.Bold,
                color = RafeeqColors.Text,
                modifier = Modifier.weight(1f, fill = false),
            )
        }
        Text(
            text = "صوّر الجدول المطبوع، وستقرأه الذكاء الاصطناعي — ثم تراجع كل يوم قبل الحفظ. لا يُحفظ شيء دون موافقتك.",
            fontSize = 14.sp,
            color = RafeeqColors.TextSecondary,
        )
        Spacer(modifier = Modifier.height(12.dp))

        SectionTitle("مفتاح Gemini (خاص بك)")
        OutlinedTextField(
            value = keyInput,
            onValueChange = { keyInput = it },
            label = { Text("مفتاح Gemini API") },
            singleLine = true,
            modifier = Modifier.fillMaxWidth(),
            colors = OutlinedTextFieldDefaults.colors(
                focusedTextColor = RafeeqColors.Text,
                unfocusedTextColor = RafeeqColors.Text,
                focusedBorderColor = RafeeqColors.Teal,
                unfocusedBorderColor = RafeeqColors.Divider,
            ),
        )
        Spacer(modifier = Modifier.height(8.dp))
        RafeeqButton(
            text = "حفظ المفتاح",
            onClick = {
                scope.launch {
                    context.scanDataStore.edit { prefs ->
                        prefs[stringPreferencesKey("gemini_api_key")] = keyInput.trim()
                    }
                }
            },
            accent = false,
        )

        SectionTitle("صورة الجدول")
        RafeeqButton(
            text = if (photoUri == null) "اختر صورة من المعرض" else "اختر صورة أخرى",
            onClick = { picker.launch("image/*") },
        )
        photoUri?.let {
            Spacer(modifier = Modifier.height(8.dp))
            Text(text = "تم اختيار الصورة — اضغط «تحليل الصورة»", fontSize = 14.sp, color = RafeeqColors.Text)
            Spacer(modifier = Modifier.height(8.dp))
            RafeeqButton(
                text = if (analyzing) "جارٍ التحليل…" else "تحليل الصورة",
                onClick = {
                    if (apiKey.isBlank()) {
                        error = "أدخل مفتاح Gemini أولاً واحفظه"
                        return@RafeeqButton
                    }
                    analyzing = true
                    error = null
                    scope.launch {
                        val bitmap = runCatching { decodeBitmap(context, it) }.getOrNull()
                        if (bitmap == null) {
                            error = "تعذّرت قراءة الصورة"
                            analyzing = false
                            return@launch
                        }
                        PhotoTableAnalyzer.analyze(context, bitmap, apiKey)
                            .onSuccess { scan -> result = scan }
                            .onFailure { e -> error = e.message }
                        analyzing = false
                    }
                },
                enabled = !analyzing,
            )
        }

        error?.let {
            Spacer(modifier = Modifier.height(8.dp))
            Text(text = it, fontSize = 14.sp, color = RafeeqColors.Error)
        }

        result?.let { scan ->
            SectionTitle("المراجعة — ${scan.monthLabel}")
            if (scan.flags.isNotEmpty()) {
                RafeeqCard {
                    Text(text = "ملاحظات التحقق (${scan.flags.size}):", fontSize = 14.sp, fontWeight = FontWeight.Bold, color = RafeeqColors.Gold)
                    for (flag in scan.flags) {
                        Text(text = "• $flag", fontSize = 13.sp, color = RafeeqColors.TextSecondary)
                    }
                    Text(text = "الصفوف التي فيها مشكلة لم تُحفظ.", fontSize = 13.sp, color = RafeeqColors.TextSecondary)
                }
                Spacer(modifier = Modifier.height(8.dp))
            }
            RafeeqCard {
                Text(text = "أيام صالحة: ${scan.days.size}", fontSize = 15.sp, color = RafeeqColors.Text)
                // ALL days are shown for review (F8): the old take(10)
                // meant days 11+ were approved blind.
                for (day in scan.days) {
                    Text(
                        text = "${day.gregorianDate}: الفجر ${day.fajr} — الظهر ${day.dhuhr} — العصر ${day.asr} — المغرب ${day.maghrib} — العشاء ${day.isha}",
                        fontSize = 13.sp,
                        color = RafeeqColors.TextSecondary,
                    )
                }
            }
            Spacer(modifier = Modifier.height(12.dp))
            if (approved) {
                Text(text = "تم الحفظ والاعتماد — الجدول ساري الآن", fontSize = 15.sp, color = RafeeqColors.Teal)
            } else {
                RafeeqButton(
                    text = "اعتماد الجدول وحفظه",
                    onClick = {
                        scope.launch {
                            val monthId = scan.days.firstOrNull()?.gregorianDate?.take(7) ?: return@launch
                            app.database.scheduleDao().saveSchedule(
                                MonthScheduleEntity(
                                    id = monthId,
                                    hijriMonthLabel = scan.monthLabel,
                                    createdAtMillis = System.currentTimeMillis(),
                                    status = "APPROVED",
                                ),
                            )
                            app.database.scheduleDao().saveDays(
                                scan.days.map { day ->
                                    PrayerDayEntity(
                                        scheduleId = monthId,
                                        gregorianDate = day.gregorianDate,
                                        hijriDay = day.hijriDay,
                                        fajr = day.fajr,
                                        dhuhr = day.dhuhr,
                                        asr = day.asr,
                                        maghrib = day.maghrib,
                                        isha = day.isha,
                                    )
                                },
                            )
                            approved = true
                            // The approved table now feeds times AND alarms
                            // through PrayerRepository's scanned override
                            // (F8): re-schedule so today's alarms use the
                            // scanned times immediately.
                            app.alarmScheduler.scheduleAll(scope)
                        }
                    },
                    enabled = scan.days.isNotEmpty(),
                )
            }
        }
        Spacer(modifier = Modifier.height(24.dp))
    }
}

private fun decodeBitmap(context: Context, uri: Uri): Bitmap {
    return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
        ImageDecoder.decodeBitmap(ImageDecoder.createSource(context.contentResolver, uri))
    } else {
        @Suppress("DEPRECATION")
        MediaStore.Images.Media.getBitmap(context.contentResolver, uri)
    }
}
