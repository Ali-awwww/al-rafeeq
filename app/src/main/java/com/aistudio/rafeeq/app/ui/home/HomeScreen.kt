package com.aistudio.rafeeq.app.ui.home

import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.material.icons.filled.Book
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material.icons.filled.Lightbulb
import androidx.compose.material.icons.filled.MenuBook
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.text.style.TextOverflow
import com.aistudio.rafeeq.app.RafeeqApp
import com.aistudio.rafeeq.app.data.local.KhatmaProgressEntity
import com.aistudio.rafeeq.app.hadith.AyahOfDayData
import com.aistudio.rafeeq.app.prayer.HijriCalendar
import com.aistudio.rafeeq.app.prayer.PrayerKey
import com.aistudio.rafeeq.app.theme.RafeeqColors
import com.aistudio.rafeeq.app.theme.quranTextStyle
import com.aistudio.rafeeq.app.ui.components.InfoRow
import com.aistudio.rafeeq.app.ui.components.NotificationHealthCard
import com.aistudio.rafeeq.app.ui.components.RafeeqButton
import com.aistudio.rafeeq.app.ui.components.RafeeqCard
import com.aistudio.rafeeq.app.ui.components.SectionTitle
import java.time.Duration
import java.time.LocalDate
import java.time.LocalTime
import java.time.format.DateTimeFormatter

/**
 * يومك — the home tab. One screen, grouped cards (Ali's cleanliness
 * standard): next prayer + today's times, Hijri date, ayah of the day,
 * hadith of the day, Mishkat of the day, khatma progress. Links out to
 * prayer details, Mishkat, khatma and settings.
 */
@Composable
fun HomeScreen(app: RafeeqApp, onNavigate: (String) -> Unit) {
    val settings by app.settingsStore.settings.collectAsState(initial = null)
    val times by app.prayerRepository.todayTimes().collectAsState(initial = null)
    val khatma by produceState<KhatmaProgressEntity?>(initialValue = null) {
        value = app.database.khatmaDao().getProgress()
    }
    val today = LocalDate.now()
    val scroll = rememberScrollState()

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(scroll)
            .padding(horizontal = 16.dp, vertical = 8.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = "الرفيق",
                fontSize = 24.sp,
                fontWeight = FontWeight.Bold,
                color = RafeeqColors.Text,
                modifier = Modifier.weight(1f, fill = false),
            )
            IconButton(onClick = { onNavigate("settings") }) {
                Icon(Icons.Filled.Settings, contentDescription = "الإعدادات", tint = RafeeqColors.TextSecondary)
            }
        }

        // Persistent notification-health warning (fix round 2 — QA N1):
        // renders nothing when everything is fine, and a short warning
        // with a button to Settings when any of the three guarantees is
        // missing — a denied permission is visible, never silent.
        NotificationHealthCard(app = app, compact = true, onOpenSettings = { onNavigate("settings") })

        val t = times
        val s = settings
        if (t != null && s != null) {
            val now = LocalTime.now()
            val ordered = listOf(
                PrayerKey.FAJR to "الفجر",
                PrayerKey.DHUHR to "الظهر",
                PrayerKey.ASR to "العصر",
                PrayerKey.MAGHRIB to "المغرب",
                PrayerKey.ISHA to "العشاء",
            )
            val nextEntry = ordered.firstOrNull { (key, _) -> t.timeOf(key).isAfter(now) }
            val nextName = nextEntry?.second ?: "الفجر"
            val nextTime = nextEntry?.let { t.timeOf(it.first) } ?: t.fajr
            val remaining = if (nextEntry != null) {
                Duration.between(now, nextTime)
            } else {
                Duration.between(now, LocalTime.MAX).plus(Duration.between(LocalTime.MIN, nextTime)).plusSeconds(1)
            }
            val hours = remaining.toHours()
            val minutes = remaining.toMinutes() % 60

            val hijri = HijriCalendar.fromGregorian(today, s.hijriCorrection)
            RafeeqCard {
                Text(
                    text = "الصلاة القادمة: $nextName",
                    fontSize = 18.sp,
                    fontWeight = FontWeight.Bold,
                    color = RafeeqColors.Text,
                )
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = "${nextTime.format(DateTimeFormatter.ofPattern("HH:mm"))} — بعد ${if (hours > 0) "$hours س " else ""}$minutes د",
                    fontSize = 15.sp,
                    color = RafeeqColors.Teal,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.fillMaxWidth(),
                )
                Spacer(modifier = Modifier.height(12.dp))
                for ((key, name) in ordered) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 3.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = name,
                            fontSize = 15.sp,
                            color = RafeeqColors.Text,
                            modifier = Modifier.weight(1f, fill = false),
                        )
                        Text(
                            text = t.timeOf(key).format(DateTimeFormatter.ofPattern("HH:mm")),
                            fontSize = 15.sp,
                            color = if (key == nextEntry?.first) RafeeqColors.Teal else RafeeqColors.TextSecondary,
                        )
                    }
                }
                Spacer(modifier = Modifier.height(8.dp))
                RafeeqButton(text = "تفاصيل الصلوات والتنبيهات", onClick = { onNavigate("prayer") })
            }

            Spacer(modifier = Modifier.height(4.dp))
            RafeeqCard {
                InfoRow(
                    title = hijri.toString(),
                    subtitle = "التاريخ الهجري — ${today.format(DateTimeFormatter.ofPattern("yyyy/MM/dd"))} م",
                    icon = Icons.Filled.CalendarMonth,
                )
            }
        }

        // Ayah of the day (reference only — the text lives in the Mushaf).
        // F1 fix: forDate lives on the AyahOfDayData object, NOT on
        // DailyHadithRepository (which only has hadithForDate/Today).
        val ayah = remember { AyahOfDayData.forDate(today) }
        SectionTitle("آية اليوم")
        RafeeqCard(onClick = { onNavigate("mushaf") }) {
            Text(
                text = ayah.reference,
                style = quranTextStyle(settings?.quranFontSizeSp ?: 24f),
                color = RafeeqColors.Text,
            )
            Spacer(modifier = Modifier.height(4.dp))
            Text(text = ayah.theme, fontSize = 14.sp, color = RafeeqColors.TextSecondary)
            Spacer(modifier = Modifier.height(4.dp))
            Text(text = "افتح المصحف لقراءتها", fontSize = 13.sp, color = RafeeqColors.Teal)
        }

        // Hadith of the day — bundled, sourced, never invented.
        val hadith = remember { app.dailyHadithRepository.hadithForToday() }
        SectionTitle("حديث اليوم")
        RafeeqCard {
            Text(text = hadith.text, fontSize = 16.sp, color = RafeeqColors.Text)
            Spacer(modifier = Modifier.height(8.dp))
            Text(
                text = "${hadith.source} — رقم ${hadith.number}",
                fontSize = 13.sp,
                color = RafeeqColors.Gold,
            )
        }

        // Mishkat of the day (DRAFT content — Ali approves before ship).
        val mishkat = remember { app.mishkatRepository.dayForDate(today) }
        SectionTitle("مشكاة اليوم")
        RafeeqCard(onClick = { onNavigate("mishkat") }) {
            Text(text = mishkat.title, fontSize = 16.sp, fontWeight = FontWeight.Bold, color = RafeeqColors.Text)
            Spacer(modifier = Modifier.height(4.dp))
            Text(text = mishkat.reflection, fontSize = 14.sp, color = RafeeqColors.TextSecondary, maxLines = 3)
        }

        // Khatma progress.
        SectionTitle("ختمتي")
        RafeeqCard(onClick = { onNavigate("khatma") }) {
            val done = khatma?.completedPagesJson?.let { json ->
                json.removeSurrounding("[", "]").split(",").count { it.trim().toIntOrNull() != null }
            } ?: 0
            InfoRow(
                title = "أكملت $done من 604 صفحات",
                subtitle = if (khatma?.planDays != null) "خطة ${khatma!!.planDays} يوماً — ${com.aistudio.rafeeq.app.khatma.KhatmaLogic.pagesPerDay(khatma!!.planDays!!)} صفحات في اليوم" else "بدون خطة — اختر خطة من شاشة الختمة",
                icon = Icons.Filled.MenuBook,
            )
        }

        SectionTitle("أقسام")
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            RafeeqCard(
                modifier = Modifier.weight(1f, fill = false),
                onClick = { onNavigate("mishkat") },
            ) {
                Icon(Icons.Filled.Lightbulb, contentDescription = null, tint = RafeeqColors.Gold)
                Spacer(modifier = Modifier.height(8.dp))
                Text(text = "مشكاة", fontSize = 15.sp, color = RafeeqColors.Text)
                Text(text = "30 يوماً من النور", fontSize = 12.sp, color = RafeeqColors.TextSecondary)
            }
            RafeeqCard(
                modifier = Modifier.weight(1f, fill = false),
                onClick = { onNavigate("khatma") },
            ) {
                Icon(Icons.Filled.Book, contentDescription = null, tint = RafeeqColors.Teal)
                Spacer(modifier = Modifier.height(8.dp))
                Text(text = "الختمة", fontSize = 15.sp, color = RafeeqColors.Text)
                Text(text = "تتبّع قراءتك", fontSize = 12.sp, color = RafeeqColors.TextSecondary)
            }
            RafeeqCard(
                modifier = Modifier.weight(1f, fill = false),
                onClick = { onNavigate("prayer") },
            ) {
                Icon(Icons.Filled.Notifications, contentDescription = null, tint = RafeeqColors.Teal)
                Spacer(modifier = Modifier.height(8.dp))
                Text(text = "التنبيهات", fontSize = 15.sp, color = RafeeqColors.Text)
                Text(text = "الأذان والتذكير", fontSize = 12.sp, color = RafeeqColors.TextSecondary)
            }
        }
        Spacer(modifier = Modifier.height(24.dp))
    }
}
