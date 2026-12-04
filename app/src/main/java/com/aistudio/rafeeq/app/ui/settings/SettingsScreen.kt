package com.aistudio.rafeeq.app.ui.settings

import android.content.Intent
import android.net.Uri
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
import com.aistudio.rafeeq.app.BuildConfig
import com.aistudio.rafeeq.app.RafeeqApp
import com.aistudio.rafeeq.app.backup.BackupManager
import com.aistudio.rafeeq.app.data.local.AdhanAudioSetting
import com.aistudio.rafeeq.app.prayer.CalculationMethod
import com.aistudio.rafeeq.app.prayer.HijriCorrection
import com.aistudio.rafeeq.app.prayer.PrayerKey
import com.aistudio.rafeeq.app.prayer.PrayerRepository
import com.aistudio.rafeeq.app.quran.Reciters
import com.aistudio.rafeeq.app.theme.RafeeqColors
import com.aistudio.rafeeq.app.ui.components.NotificationHealthCard
import com.aistudio.rafeeq.app.ui.components.RafeeqButton
import com.aistudio.rafeeq.app.ui.components.RafeeqCard
import com.aistudio.rafeeq.app.ui.components.SectionTitle
import com.aistudio.rafeeq.app.update.UpdateChecker
import kotlinx.coroutines.launch
import java.io.File

/**
 * الإعدادات — notification health first (fix round 2: Ali's
 * «اشعارات لا تتاخر»), then method (MWL default), city (15 built-in),
 * Asr factor, Hijri correction, reminder offset, per-prayer ±30
 * adjustments, reciter, Quran font size, adhan audio source (+ muezzin
 * recording pick), backup export/import, update check, rescan window,
 * Credits.
 *
 * Every control here is WIRED (fix round): nothing on this screen is a
 * dead label — each one persists a setting and, where it affects prayer
 * times or alarms, re-schedules them.
 */
@Composable
fun SettingsScreen(app: RafeeqApp, onBack: () -> Unit) {
    val settings by app.settingsStore.settings.collectAsState(initial = null)
    val scope = rememberCoroutineScope()
    val scroll = rememberScrollState()
    val context = LocalContext.current

    var backupMessage by remember { mutableStateOf<String?>(null) }
    var updateInfo by remember { mutableStateOf<UpdateChecker.UpdateInfo?>(null) }
    var updateChecking by remember { mutableStateOf(false) }
    var muezzinMessage by remember { mutableStateOf<String?>(null) }

    // Backup import: pick any JSON; only a file carrying the Rafeeq
    // format magic is accepted (BackupValidation) — anything else is
    // rejected with a real error, never "imported empty" (QA F8).
    val importLauncher = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri: Uri? ->
        if (uri == null) return@rememberLauncherForActivityResult
        scope.launch {
            val tmp = File(context.cacheDir, "import-backup.json")
            runCatching {
                context.contentResolver.openInputStream(uri)?.use { input ->
                    tmp.outputStream().use { output -> input.copyTo(output) }
                } ?: error("cannot read the chosen file")
                BackupManager.import(context, app.database, tmp).getOrThrow()
                backupMessage = "تم الاستيراد بنجاح — الختمة والإشارات والحملة والتحدي اليومي"
            }.onFailure { e ->
                backupMessage = "فشل الاستيراد: ${e.message ?: "ملف غير صالح"}"
            }
        }
    }
    // Backup export: the user picks where to save it.
    val exportLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("application/json"),
    ) { uri: Uri? ->
        if (uri == null) return@rememberLauncherForActivityResult
        scope.launch {
            runCatching {
                val file = BackupManager.export(context, app.database).getOrThrow()
                context.contentResolver.openOutputStream(uri)?.use { output ->
                    file.inputStream().use { input -> input.copyTo(output) }
                } ?: error("cannot write to the chosen location")
                backupMessage = "تم التصدير — احفظ الملف في مكان آمن"
            }.onFailure { e ->
                backupMessage = "فشل التصدير: ${e.message ?: "خطأ غير معروف"}"
            }
        }
    }
    // Muezzin recording: pick an existing audio file (v1.0.0 does not
    // record in-app — see FIXROUND). The file is copied into app storage
    // and becomes the adhan source.
    val muezzinLauncher = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri: Uri? ->
        if (uri == null) return@rememberLauncherForActivityResult
        scope.launch {
            runCatching {
                val dest = File(context.filesDir, "muezzin-recording.mp3")
                context.contentResolver.openInputStream(uri)?.use { input ->
                    dest.outputStream().use { output -> input.copyTo(output) }
                } ?: error("cannot read the chosen audio file")
                app.settingsStore.update {
                    it.copy(adhanAudio = AdhanAudioSetting.MUEZZIN_RECORDING, muezzinRecordingPath = dest.absolutePath)
                }
                muezzinMessage = "تم اختيار تسجيل المؤذن — سيُستخدم للأذان"
            }.onFailure { e ->
                muezzinMessage = "تعذّر نسخ التسجيل: ${e.message ?: "خطأ غير معروف"}"
            }
        }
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
                text = "الإعدادات",
                fontSize = 20.sp,
                fontWeight = FontWeight.Bold,
                color = RafeeqColors.Text,
                modifier = Modifier.weight(1f, fill = false),
            )
        }

        val s = settings ?: return@Column

        // Notification health FIRST (fix round 2 — Ali's binding
        // requirement «اشعارات لا تتاخر»): the three guarantees a
        // prayer alarm needs — notification permission, exact-alarm
        // grant, battery exemption — each with its honest state and
        // its fix button. A denied grant stays visible here until it
        // is granted; it is never a silent fallback.
        SectionTitle("صحّة التنبيهات")
        NotificationHealthCard(app = app)

        SectionTitle("طريقة حساب الصلاة")
        RafeeqCard {
            Column {
                for (method in CalculationMethod.entries) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = method.arabicName + if (method == CalculationMethod.MUSLIM_WORLD_LEAGUE) " (الافتراضية)" else "",
                            fontSize = 15.sp,
                            color = RafeeqColors.Text,
                            modifier = Modifier.weight(1f, fill = false),
                        )
                        RafeeqButton(
                            text = if (s.calculationMethod == method) "مختارة" else "اختيار",
                            onClick = {
                                scope.launch {
                                    app.settingsStore.update { it.copy(calculationMethod = method) }
                                    app.alarmScheduler.scheduleAll(scope)
                                }
                            },
                            accent = s.calculationMethod == method,
                        )
                    }
                }
            }
        }

        SectionTitle("المدينة")
        RafeeqCard {
            Column {
                for (city in PrayerRepository.POPULAR_CITIES) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = city.cityName,
                            fontSize = 15.sp,
                            color = RafeeqColors.Text,
                            modifier = Modifier.weight(1f, fill = false),
                        )
                        RafeeqButton(
                            text = if (s.cityName == city.cityName) "مختارة" else "اختيار",
                            onClick = {
                                scope.launch {
                                    app.settingsStore.update {
                                        it.copy(
                                            latitude = city.latitude,
                                            longitude = city.longitude,
                                            cityName = city.cityName,
                                            timeZoneId = city.zoneId.id,
                                        )
                                    }
                                    app.alarmScheduler.scheduleAll(scope)
                                }
                            },
                            accent = s.cityName == city.cityName,
                        )
                    }
                }
            }
        }

        SectionTitle("العصر")
        RafeeqCard {
            Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = if (s.asrShadowFactor == 2.0) "حنفي (ظلان)" else "شافعي (ظل واحد)",
                    fontSize = 15.sp,
                    color = RafeeqColors.Text,
                    modifier = Modifier.weight(1f, fill = false),
                )
                RafeeqButton(
                    text = "تبديل",
                    onClick = {
                        scope.launch {
                            app.settingsStore.update { it.copy(asrShadowFactor = if (it.asrShadowFactor == 2.0) 1.0 else 2.0) }
                            app.alarmScheduler.scheduleAll(scope)
                        }
                    },
                    accent = false,
                )
            }
        }

        SectionTitle("التاريخ الهجري")
        RafeeqCard {
            Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = "تصحيح التاريخ: ${when (s.hijriCorrection) { HijriCorrection.MINUS_ONE -> "−1 يوم"; HijriCorrection.PLUS_ONE -> "+1 يوم"; else -> "بدون تصحيح" }}",
                    fontSize = 15.sp,
                    color = RafeeqColors.Text,
                    modifier = Modifier.weight(1f, fill = false),
                )
                RafeeqButton(
                    text = "تبديل",
                    onClick = {
                        scope.launch {
                            app.settingsStore.update {
                                it.copy(
                                    hijriCorrection = when (it.hijriCorrection) {
                                        HijriCorrection.NONE -> HijriCorrection.PLUS_ONE
                                        HijriCorrection.PLUS_ONE -> HijriCorrection.MINUS_ONE
                                        HijriCorrection.MINUS_ONE -> HijriCorrection.NONE
                                    },
                                )
                            }
                        }
                    },
                    accent = false,
                )
            }
        }

        SectionTitle("تعديل مواقيت الصلوات (±30 دقيقة)")
        RafeeqCard {
            Column {
                Text(
                    text = "إن كان وقت صلاة في مدينتك يختلف عن الحساب، عدّله هنا بخطوات 5 دقائق (بحد أقصى ±30). تُعاد جدولة التنبيهات فوراً.",
                    fontSize = 13.sp,
                    color = RafeeqColors.TextSecondary,
                )
                Spacer(modifier = Modifier.height(8.dp))
                val prayers = listOf(
                    PrayerKey.FAJR to "الفجر",
                    PrayerKey.DHUHR to "الظهر",
                    PrayerKey.ASR to "العصر",
                    PrayerKey.MAGHRIB to "المغرب",
                    PrayerKey.ISHA to "العشاء",
                )
                for ((key, name) in prayers) {
                    val value = s.adjustments.forKey(key)
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = name,
                            fontSize = 15.sp,
                            color = RafeeqColors.Text,
                            modifier = Modifier.weight(1f, fill = false),
                        )
                        RafeeqButton(
                            text = "−5",
                            onClick = {
                                scope.launch {
                                    app.settingsStore.update {
                                        it.copy(adjustments = it.adjustments.withKey(key, (value - 5).coerceIn(-30, 30)))
                                    }
                                    app.alarmScheduler.scheduleAll(scope)
                                }
                            },
                            accent = false,
                        )
                        Text(
                            text = if (value == 0) "0" else if (value > 0) "+$value" else "$value",
                            fontSize = 15.sp,
                            color = RafeeqColors.Teal,
                            modifier = Modifier.padding(horizontal = 8.dp),
                        )
                        RafeeqButton(
                            text = "+5",
                            onClick = {
                                scope.launch {
                                    app.settingsStore.update {
                                        it.copy(adjustments = it.adjustments.withKey(key, (value + 5).coerceIn(-30, 30)))
                                    }
                                    app.alarmScheduler.scheduleAll(scope)
                                }
                            },
                            accent = false,
                        )
                    }
                }
                Spacer(modifier = Modifier.height(8.dp))
                RafeeqButton(
                    text = "إعادة كل التعديلات إلى الصفر",
                    onClick = {
                        scope.launch {
                            app.settingsStore.update {
                                it.copy(adjustments = it.adjustments.reset())
                            }
                            app.alarmScheduler.scheduleAll(scope)
                        }
                    },
                    accent = false,
                )
            }
        }

        SectionTitle("التذكير قبل الصلاة")
        RafeeqCard {
            Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = "ذكّرني قبل الصلاة بـ ${s.reminderOffsetMinutes} دقيقة",
                    fontSize = 15.sp,
                    color = RafeeqColors.Text,
                    modifier = Modifier.weight(1f, fill = false),
                )
                RafeeqButton(
                    text = "−5",
                    onClick = {
                        scope.launch {
                            app.settingsStore.update { it.copy(reminderOffsetMinutes = (it.reminderOffsetMinutes - 5).coerceIn(1, 60)) }
                            app.alarmScheduler.scheduleAll(scope)
                        }
                    },
                    accent = false,
                )
                RafeeqButton(
                    text = "+5",
                    onClick = {
                        scope.launch {
                            app.settingsStore.update { it.copy(reminderOffsetMinutes = (it.reminderOffsetMinutes + 5).coerceIn(1, 60)) }
                            app.alarmScheduler.scheduleAll(scope)
                        }
                    },
                    accent = false,
                )
            }
        }

        SectionTitle("حجم خط المصحف")
        RafeeqCard {
            Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = "حجم الخط: ${s.quranFontSizeSp.toInt()}",
                    fontSize = 15.sp,
                    color = RafeeqColors.Text,
                    modifier = Modifier.weight(1f, fill = false),
                )
                for (size in listOf(20f, 24f, 28f)) {
                    RafeeqButton(
                        text = size.toInt().toString(),
                        onClick = {
                            scope.launch { app.settingsStore.update { it.copy(quranFontSizeSp = size) } }
                        },
                        accent = s.quranFontSizeSp == size,
                    )
                }
            }
        }

        SectionTitle("القارئ")
        RafeeqCard {
            Column {
                for (reciter in Reciters.ALL) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = reciter.name,
                            fontSize = 15.sp,
                            color = RafeeqColors.Text,
                            modifier = Modifier.weight(1f, fill = false),
                        )
                        RafeeqButton(
                            text = if (s.reciterId == reciter.mp3quranId) "مختار" else "اختيار",
                            onClick = {
                                scope.launch { app.settingsStore.update { it.copy(reciterId = reciter.mp3quranId) } }
                            },
                            accent = s.reciterId == reciter.mp3quranId,
                        )
                    }
                }
            }
        }

        SectionTitle("صوت الأذان")
        RafeeqCard {
            Text(
                text = "المصدر الحالي: ${when (s.adhanAudio) { AdhanAudioSetting.BUNDLED -> "التسجيل المضمّن (CC BY-SA 4.0)"; AdhanAudioSetting.MUEZZIN_RECORDING -> "تسجيل المؤذن"; AdhanAudioSetting.SYSTEM_TONE -> "نغمة النظام" }}",
                fontSize = 15.sp,
                color = RafeeqColors.Text,
            )
            Text(
                text = "التسجيل المضمّن بلا جملة الفجر — عند الفجر يُستخدم صوت النظام. تسجيل المؤذن: اختر ملف صوت من جهازك (تسجيل المؤذن داخل التطبيق يأتي في إصدار لاحق).",
                fontSize = 13.sp,
                color = RafeeqColors.TextSecondary,
            )
            Spacer(modifier = Modifier.height(8.dp))
            Row {
                RafeeqButton(
                    text = "المضمّن",
                    onClick = { scope.launch { app.settingsStore.update { it.copy(adhanAudio = AdhanAudioSetting.BUNDLED) } } },
                    accent = s.adhanAudio == AdhanAudioSetting.BUNDLED,
                )
                Spacer(modifier = Modifier.height(8.dp))
                RafeeqButton(
                    text = "نغمة النظام",
                    onClick = { scope.launch { app.settingsStore.update { it.copy(adhanAudio = AdhanAudioSetting.SYSTEM_TONE) } } },
                    accent = s.adhanAudio == AdhanAudioSetting.SYSTEM_TONE,
                )
            }
            Spacer(modifier = Modifier.height(8.dp))
            Row {
                RafeeqButton(
                    text = "اختيار تسجيل المؤذن…",
                    onClick = { muezzinLauncher.launch("audio/*") },
                    accent = s.adhanAudio == AdhanAudioSetting.MUEZZIN_RECORDING,
                )
                if (s.muezzinRecordingPath != null) {
                    Spacer(modifier = Modifier.height(8.dp))
                    RafeeqButton(
                        text = "حذف التسجيل",
                        onClick = {
                            scope.launch {
                                s.muezzinRecordingPath?.let { runCatching { File(it).delete() } }
                                app.settingsStore.update {
                                    it.copy(adhanAudio = AdhanAudioSetting.BUNDLED, muezzinRecordingPath = null)
                                }
                                muezzinMessage = "تم حذف تسجيل المؤذن وعُدنا للتسجيل المضمّن"
                            }
                        },
                        accent = false,
                    )
                }
            }
            muezzinMessage?.let { msg ->
                Spacer(modifier = Modifier.height(8.dp))
                Text(text = msg, fontSize = 13.sp, color = RafeeqColors.TextSecondary)
            }
        }

        SectionTitle("تذكير مسح الجدول")
        RafeeqCard {
            Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = "ذكّرني قبل انتهاء الجدول المعتمَد بـ ${s.rescanReminderDays} أيام",
                    fontSize = 15.sp,
                    color = RafeeqColors.Text,
                    modifier = Modifier.weight(1f, fill = false),
                )
                RafeeqButton(
                    text = "−1",
                    onClick = {
                        scope.launch { app.settingsStore.update { it.copy(rescanReminderDays = (it.rescanReminderDays - 1).coerceIn(1, 7)) } }
                    },
                    accent = false,
                )
                RafeeqButton(
                    text = "+1",
                    onClick = {
                        scope.launch { app.settingsStore.update { it.copy(rescanReminderDays = (it.rescanReminderDays + 1).coerceIn(1, 7)) } }
                    },
                    accent = false,
                )
            }
        }

        SectionTitle("النسخ الاحتياطي")
        RafeeqCard {
            Text(
                text = "نسخة من بياناتك داخل الرفيق فقط (الختمة، الإشارات، الحملة، التحدي اليومي). لا تشمل أي بيانات من تطبيقات أخرى.",
                fontSize = 13.sp,
                color = RafeeqColors.TextSecondary,
            )
            Spacer(modifier = Modifier.height(8.dp))
            Row {
                RafeeqButton(
                    text = "تصدير نسخة…",
                    onClick = { exportLauncher.launch("rafeeq-backup.json") },
                    accent = true,
                )
                Spacer(modifier = Modifier.height(8.dp))
                RafeeqButton(
                    text = "استيراد نسخة…",
                    onClick = { importLauncher.launch("application/json") },
                    accent = false,
                )
            }
            backupMessage?.let { msg ->
                Spacer(modifier = Modifier.height(8.dp))
                Text(text = msg, fontSize = 13.sp, color = RafeeqColors.TextSecondary)
            }
        }

        SectionTitle("التحديثات")
        RafeeqCard {
            Text(
                text = "الإصدار الحالي: ${BuildConfig.VERSION_NAME} (${BuildConfig.VERSION_CODE})",
                fontSize = 15.sp,
                color = RafeeqColors.Text,
            )
            Spacer(modifier = Modifier.height(8.dp))
            RafeeqButton(
                text = if (updateChecking) "جارٍ الفحص…" else "التحقق من وجود تحديث",
                onClick = {
                    updateChecking = true
                    scope.launch {
                        updateInfo = UpdateChecker.check()
                        updateChecking = false
                    }
                },
                accent = false,
            )
            updateInfo?.let { info ->
                Spacer(modifier = Modifier.height(8.dp))
                Text(
                    text = when {
                        info.error != null -> "تعذّر التحقق: ${info.error}"
                        info.available -> "يوجد تحديث: ${info.latestVersionName ?: ""} — افتح صفحة الإصدار من المتجر/الموقع للتنزيل"
                        else -> "أنت على أحدث إصدار (${BuildConfig.VERSION_NAME})"
                    },
                    fontSize = 13.sp,
                    color = RafeeqColors.TextSecondary,
                )
                if (info.available && info.apkUrl != null) {
                    Spacer(modifier = Modifier.height(8.dp))
                    RafeeqButton(
                        text = "فتح صفحة التنزيل",
                        onClick = {
                            context.startActivity(
                                Intent(Intent.ACTION_VIEW, Uri.parse(info.apkUrl)).apply {
                                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                                },
                            )
                        },
                        accent = true,
                    )
                }
            }
        }

        SectionTitle("حول التطبيق")
        RafeeqCard {
            Text(text = "الرفيق — الإصدار ${BuildConfig.VERSION_NAME} (${BuildConfig.VERSION_CODE})", fontSize = 15.sp, color = RafeeqColors.Text)
            val report = app.quizLaunchReport
            Text(
                text = if (app.isQuizConfigured) {
                    if (report == null) "المسابقة: جارٍ فحص الاتصال…"
                    else if (report.ready) "المسابقة: متصلة — ${report.questionsCount ?: "?"} سؤالاً في الخادم"
                    else "المسابقة: غير جاهزة — ${report.error ?: "تحقق من الاتصال"}"
                } else {
                    "المسابقة: غير مفعّلة (لا يوجد مفتاح اتصال في هذا البناء)"
                },
                fontSize = 13.sp,
                color = RafeeqColors.TextSecondary,
            )
            Text(
                text = "التفسير أونلاين فقط في هذا الإصدار. الأحاديث من صحيح البخاري وصحيح مسلم مع أرقامها.",
                fontSize = 13.sp,
                color = RafeeqColors.TextSecondary,
            )
        }

        SectionTitle("الحقوق والمصادر")
        RafeeqCard {
            Text(
                text = "تسجيل الأذان: Aaqib Azeez (Atcovi)، ويكيميديا كومنز، برخصة CC BY-SA 4.0 — https://commons.wikimedia.org/wiki/File:Adhan_Cairo.ogg",
                fontSize = 13.sp,
                color = RafeeqColors.TextSecondary,
            )
            Spacer(modifier = Modifier.height(8.dp))
            Text(
                text = "خط المصحف KFGQPC (مجمع الملك فهد لطباعة المصحف الشريف) — خط مجاني للاستخدام في المصحف، يُوزَّع مع التطبيق كما هو دون تعديل.",
                fontSize = 13.sp,
                color = RafeeqColors.TextSecondary,
            )
            Spacer(modifier = Modifier.height(8.dp))
            Text(
                text = "الأحاديث: صحيح البخاري وصحيح مسلم (الأرقام كما في sunnah.com). برنامج «مشكاة»: 30 يوماً من صحيح البخاري وصحيح مسلم وكتب السنن.",
                fontSize = 13.sp,
                color = RafeeqColors.TextSecondary,
            )
            Spacer(modifier = Modifier.height(8.dp))
            Text(
                text = "نص القرآن ومواقيت الصلاة: إحداثيات وعلامات الآيات من مشروع Tanzil وبيانات المصحف المدني (KFGQPC)؛ حساب المواقيت بخوارزمية PrayTimes (MWL افتراضياً).",
                fontSize = 13.sp,
                color = RafeeqColors.TextSecondary,
            )
            Spacer(modifier = Modifier.height(8.dp))
            Text(
                text = "أسئلة المسابقة المضمّنة: كُتبت جديدة للرفيق مع مصادرها (القرآن الكريم، صحيح البخاري، صحيح مسلم، جامع الترمذي، كتب السيرة والفقه) — لا سؤال بلا مصدر.",
                fontSize = 13.sp,
                color = RafeeqColors.TextSecondary,
            )
        }
        Spacer(modifier = Modifier.height(24.dp))
    }
}
