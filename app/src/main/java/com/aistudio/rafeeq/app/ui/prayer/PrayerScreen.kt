package com.aistudio.rafeeq.app.ui.prayer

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
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.aistudio.rafeeq.app.RafeeqApp
import com.aistudio.rafeeq.app.prayer.HijriCalendar
import com.aistudio.rafeeq.app.prayer.PrayerKey
import com.aistudio.rafeeq.app.theme.RafeeqColors
import com.aistudio.rafeeq.app.ui.components.NotificationHealthCard
import com.aistudio.rafeeq.app.ui.components.RafeeqCard
import com.aistudio.rafeeq.app.ui.components.SectionTitle
import kotlinx.coroutines.launch
import java.time.LocalDate
import java.time.format.DateTimeFormatter

/**
 * تفاصيل الصلوات — today's times (the single calculation path), the
 * Hijri date, per-prayer alarm toggles, and the fasting reminder.
 * Changing a toggle re-schedules alarms for today + tomorrow.
 */
@Composable
fun PrayerScreen(app: RafeeqApp, onBack: () -> Unit, onNavigate: (String) -> Unit = {}) {
    val settings by app.settingsStore.settings.collectAsState(initial = null)
    val times by app.prayerRepository.todayTimes().collectAsState(initial = null)
    val scope = rememberCoroutineScope()
    val scroll = rememberScrollState()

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
                text = "مواقيت الصلاة",
                fontSize = 20.sp,
                fontWeight = FontWeight.Bold,
                color = RafeeqColors.Text,
                modifier = Modifier.weight(1f, fill = false),
            )
        }

        val t = times
        val s = settings
        // Persistent notification-health warning (fix round 2 — reviewer
        // N2: the exact-alarm state is checked here, on the prayer
        // screen, as well as at launch and in Settings).
        NotificationHealthCard(app = app, compact = true, onOpenSettings = { onNavigate("settings") })
        if (t != null && s != null) {
            val hijri = HijriCalendar.fromGregorian(LocalDate.now(), s.hijriCorrection)
            RafeeqCard {
                Text(text = hijri.toString(), fontSize = 16.sp, color = RafeeqColors.Text)
                Text(
                    text = "${t.date.format(DateTimeFormatter.ofPattern("yyyy/MM/dd"))} م — ${t.method.arabicName} — ${s.cityName}",
                    fontSize = 13.sp,
                    color = RafeeqColors.TextSecondary,
                )
            }
            SectionTitle("الأوقات والتنبيهات")
            val rows = listOf(
                Triple(PrayerKey.FAJR, "الفجر", s.fajrAlarmEnabled),
                Triple(PrayerKey.DHUHR, "الظهر", s.dhuhrAlarmEnabled),
                Triple(PrayerKey.ASR, "العصر", s.asrAlarmEnabled),
                Triple(PrayerKey.MAGHRIB, "المغرب", s.maghribAlarmEnabled),
                Triple(PrayerKey.ISHA, "العشاء", s.ishaAlarmEnabled),
                Triple(PrayerKey.QIYAM, "القيام (آخر الليل)", s.qiyamAlarmEnabled),
            )
            for ((key, name, enabled) in rows) {
                RafeeqCard {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Column(modifier = Modifier.weight(1f, fill = false)) {
                            Text(text = name, fontSize = 16.sp, color = RafeeqColors.Text)
                            Text(
                                text = t.timeOf(key).format(DateTimeFormatter.ofPattern("HH:mm")),
                                fontSize = 14.sp,
                                color = RafeeqColors.Teal,
                            )
                        }
                        Switch(
                            checked = enabled,
                            onCheckedChange = { checked ->
                                scope.launch {
                                    app.settingsStore.update { cur ->
                                        when (key) {
                                            PrayerKey.FAJR -> cur.copy(fajrAlarmEnabled = checked)
                                            PrayerKey.DHUHR -> cur.copy(dhuhrAlarmEnabled = checked)
                                            PrayerKey.ASR -> cur.copy(asrAlarmEnabled = checked)
                                            PrayerKey.MAGHRIB -> cur.copy(maghribAlarmEnabled = checked)
                                            PrayerKey.ISHA -> cur.copy(ishaAlarmEnabled = checked)
                                            PrayerKey.QIYAM -> cur.copy(qiyamAlarmEnabled = checked)
                                            PrayerKey.SUNRISE -> cur
                                        }
                                    }
                                    app.alarmScheduler.scheduleAll(scope)
                                }
                            },
                            colors = SwitchDefaults.colors(
                                checkedThumbColor = RafeeqColors.Teal,
                                checkedTrackColor = RafeeqColors.SurfaceSecondary,
                            ),
                        )
                    }
                }
                Spacer(modifier = Modifier.height(8.dp))
            }
            SectionTitle("صيام التطوع")
            RafeeqCard {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(modifier = Modifier.weight(1f, fill = false)) {
                        Text(text = "تذكير بصيام الاثنين والخميس", fontSize = 15.sp, color = RafeeqColors.Text)
                        Text(
                            text = if (com.aistudio.rafeeq.app.prayer.FastingReminder.isVoluntaryFastDay(LocalDate.now())) "اليوم يوم صيام تطوع" else "التذكير يأتي مساء اليوم السابق",
                            fontSize = 13.sp,
                            color = RafeeqColors.TextSecondary,
                        )
                    }
                    Switch(
                        checked = s.fastingReminderEnabled,
                        onCheckedChange = { checked ->
                            scope.launch {
                                app.settingsStore.update { it.copy(fastingReminderEnabled = checked) }
                                if (checked) {
                                    com.aistudio.rafeeq.app.prayer.FastingReminder.schedule(app, LocalDate.now())
                                } else {
                                    // Turning the reminder off cancels the
                                    // pending evening + suhoor alarms (F5).
                                    com.aistudio.rafeeq.app.prayer.FastingReminder.cancel(app)
                                }
                            }
                        },
                        colors = SwitchDefaults.colors(
                            checkedThumbColor = RafeeqColors.Teal,
                            checkedTrackColor = RafeeqColors.SurfaceSecondary,
                        ),
                    )
                }
            }
            Spacer(modifier = Modifier.height(16.dp))
            Text(
                text = "الأوقات محسوبة على جهازك بطريقة ${t.method.arabicName} — نفس الحساب يغذّي العرض والتنبيهات.",
                fontSize = 13.sp,
                color = RafeeqColors.TextSecondary,
            )
            Spacer(modifier = Modifier.height(12.dp))
            RafeeqCard {
                Text(text = "للمؤذن: مسح جدول شهري مطبوع", fontSize = 15.sp, color = RafeeqColors.Text)
                Text(
                    text = "صوّر الجدول، راجع كل يوم، ثم اعتمده — لا يُحفظ شيء دون مراجعتك.",
                    fontSize = 13.sp,
                    color = RafeeqColors.TextSecondary,
                )
                Spacer(modifier = Modifier.height(8.dp))
                com.aistudio.rafeeq.app.ui.components.RafeeqButton(
                    text = "مسح جدول شهري",
                    onClick = { onNavigate("scan") },
                    accent = false,
                )
            }
            Spacer(modifier = Modifier.height(24.dp))
        }
    }
}
