package com.aistudio.rafeeq.app.ui.khatma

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
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.aistudio.rafeeq.app.RafeeqApp
import com.aistudio.rafeeq.app.data.local.KhatmaProgressEntity
import com.aistudio.rafeeq.app.data.local.PageLogEntity
import com.aistudio.rafeeq.app.khatma.KhatmaLogic
import com.aistudio.rafeeq.app.theme.RafeeqColors
import com.aistudio.rafeeq.app.ui.components.InfoRow
import com.aistudio.rafeeq.app.ui.components.RafeeqButton
import com.aistudio.rafeeq.app.ui.components.RafeeqCard
import com.aistudio.rafeeq.app.ui.components.SectionTitle
import kotlinx.coroutines.launch
import java.time.LocalDate

/**
 * الختمة — plan (30/60/90/180/365 days → 21/11/7/4/2 pages a day),
 * today's remaining pages, streak, juz progress. Marking a page read
 * logs it locally; nothing leaves the device.
 */
@Composable
fun KhatmaScreen(app: RafeeqApp, onBack: () -> Unit) {
    val scope = rememberCoroutineScope()
    val scroll = rememberScrollState()
    var refresh by remember { mutableStateOf(0) }
    val progress by produceState<KhatmaProgressEntity?>(initialValue = null, refresh) {
        value = app.database.khatmaDao().getProgress()
    }
    val todayStr = LocalDate.now().toString()
    val readDates by produceState(initialValue = emptyList<String>(), refresh) {
        value = app.database.khatmaDao().readDates()
    }
    val pagesToday by produceState(initialValue = 0, refresh) {
        value = app.database.khatmaDao().pagesReadOn(todayStr)
    }

    val donePages: Set<Int> = remember(progress) {
        progress?.completedPagesJson
            ?.removeSurrounding("[", "]")
            ?.split(",")
            ?.mapNotNull { it.trim().toIntOrNull() }
            ?.toSet() ?: emptySet()
    }
    val streak = KhatmaLogic.currentStreak(readDates.mapNotNull { runCatching { LocalDate.parse(it) }.getOrNull() }.toSet())
    val dailyGoal = progress?.dailyGoalPages ?: 2
    val remaining = KhatmaLogic.pagesRemainingToday(dailyGoal, pagesToday)
    val currentJuz = progress?.let { KhatmaLogic.juzForPage(it.lastReadPage) } ?: 1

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
                text = "ختمتي",
                fontSize = 20.sp,
                fontWeight = FontWeight.Bold,
                color = RafeeqColors.Text,
                modifier = Modifier.weight(1f, fill = false),
            )
        }

        RafeeqCard {
            InfoRow(
                title = "أكملت ${donePages.size} من 604 صفحات",
                subtitle = "سلسلة القراءة: $streak يوماً متتالياً — الجزء الحالي: $currentJuz",
            )
            Spacer(modifier = Modifier.height(8.dp))
            Text(
                text = if (remaining > 0) "بقي عليك اليوم $remaining صفحات من هدفك ($dailyGoal)" else "أكملت هدف اليوم — بارك الله فيك",
                fontSize = 15.sp,
                color = if (remaining > 0) RafeeqColors.Text else RafeeqColors.Teal,
            )
        }

        SectionTitle("اختر خطة الختمة")
        Row(modifier = Modifier.fillMaxWidth()) {
            for (plan in KhatmaLogic.PLAN_DAYS) {
                RafeeqButton(
                    text = "$plan يوماً",
                    onClick = {
                        scope.launch {
                            val current = app.database.khatmaDao().getProgress()
                                ?: KhatmaProgressEntity()
                            app.database.khatmaDao().saveProgress(
                                current.copy(
                                    planDays = plan,
                                    dailyGoalPages = KhatmaLogic.pagesPerDay(plan),
                                    planStartedOn = todayStr,
                                    planStartCompleted = donePages.size,
                                ),
                            )
                            refresh++
                        }
                    },
                    accent = progress?.planDays == plan,
                    modifier = Modifier.weight(1f, fill = false),
                )
            }
        }
        Text(
            text = "30 يوماً = 21 صفحة في اليوم، 60 = 11، 90 = 7، 180 = 4، 365 = صفحتان.",
            fontSize = 13.sp,
            color = RafeeqColors.TextSecondary,
        )

        SectionTitle("سجّل قراءة اليوم")
        RafeeqCard {
            Text(
                text = "آخر صفحة قرأتها: ${progress?.lastReadPage ?: 1}",
                fontSize = 15.sp,
                color = RafeeqColors.Text,
            )
            Spacer(modifier = Modifier.height(8.dp))
            Row {
                RafeeqButton(
                    text = "قرأت صفحة",
                    onClick = {
                        scope.launch {
                            val current = app.database.khatmaDao().getProgress() ?: KhatmaProgressEntity()
                            // F20: the first press must record page 1 —
                            // the old code marked lastReadPage+1, so page 1
                            // could never be recorded (it starts at 1).
                            val nextPage = when {
                                donePages.isEmpty() -> 1
                                current.lastReadPage !in donePages -> current.lastReadPage
                                else -> (current.lastReadPage + 1).coerceAtMost(604)
                            }
                            val updated = (donePages + nextPage).sorted()
                            app.database.khatmaDao().saveProgress(
                                current.copy(
                                    completedPagesJson = updated.joinToString(",", "[", "]"),
                                    lastReadPage = nextPage,
                                    lastReadDate = todayStr,
                                ),
                            )
                            app.database.khatmaDao().logPage(
                                PageLogEntity(page = nextPage, date = todayStr, readAtMillis = System.currentTimeMillis()),
                            )
                            refresh++
                        }
                    },
                )
            }
        }

        SectionTitle("تقدّم الأجزاء")
        RafeeqCard {
            Column {
                for (juz in 1..30) {
                    val (done, total) = KhatmaLogic.juzProgress(juz, donePages)
                    // F19: one Text per juz row (no two Texts competing
                    // for width in the Row).
                    Text(
                        text = "الجزء $juz — $done / $total صفحة",
                        fontSize = 14.sp,
                        color = if (done == total) RafeeqColors.Teal else RafeeqColors.TextSecondary,
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 2.dp),
                    )
                }
            }
        }
        Spacer(modifier = Modifier.height(24.dp))
    }
}
