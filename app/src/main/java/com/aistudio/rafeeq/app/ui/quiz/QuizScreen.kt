package com.aistudio.rafeeq.app.ui.quiz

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
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.aistudio.rafeeq.app.RafeeqApp
import com.aistudio.rafeeq.app.quiz.Campaign
import com.aistudio.rafeeq.app.quiz.QuizMode
import com.aistudio.rafeeq.app.quiz.QuizViewModel
import com.aistudio.rafeeq.app.quiz.RoomOptions
import com.aistudio.rafeeq.app.theme.RafeeqColors
import com.aistudio.rafeeq.app.ui.components.InfoRow
import com.aistudio.rafeeq.app.ui.components.RafeeqButton
import com.aistudio.rafeeq.app.ui.components.RafeeqCard
import com.aistudio.rafeeq.app.ui.components.SectionTitle

/**
 * المسابقة — the quiz tab. Signed-out users get the campaign (local,
 * 50 levels, bundled questions — works offline) + the local daily
 * challenge + a clear sign-in prompt (Q2-a): friend rooms, random
 * matchmaking, async and the leaderboard need sign-in. Campaign matches
 * NEVER enter the `matches` table.
 */
@Composable
fun QuizScreen(viewModel: QuizViewModel, app: RafeeqApp) {
    val state by viewModel.state.collectAsState()
    val scroll = rememberScrollState()
    var joinCode by remember { mutableStateOf("") }
    var questionCount by remember { mutableStateOf(10) }
    var questionSeconds by remember { mutableStateOf(15) }
    var matchSeconds by remember { mutableStateOf<Int?>(null) }

    fun roomOptions() = RoomOptions(
        questionCount = questionCount,
        questionSeconds = questionSeconds,
        matchSeconds = matchSeconds,
    )

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(scroll)
            .padding(horizontal = 16.dp, vertical = 8.dp),
    ) {
        Text(
            text = "المسابقة",
            fontSize = 24.sp,
            fontWeight = FontWeight.Bold,
            color = RafeeqColors.Text,
        )
        Spacer(modifier = Modifier.height(8.dp))

        if (!state.configured) {
            RafeeqCard {
                Text(text = "المسابقة غير مفعّلة بعد", fontSize = 16.sp, color = RafeeqColors.Text)
                Text(
                    text = "لم يتم إعداد الاتصال بخادم المسابقة في هذا الإصدار — الحملة والتحدي اليومي المحلي يعملان دون اتصال.",
                    fontSize = 14.sp,
                    color = RafeeqColors.TextSecondary,
                )
            }
        }

        // --- Live match play ---
        if (state.playing) {
            val q = viewModel.currentQuestion()
            if (q != null) {
                RafeeqCard {
                    Text(
                        text = "السؤال ${state.questionIndex + 1} من ${viewModel.currentQuestionCount()}",
                        fontSize = 13.sp,
                        color = RafeeqColors.TextSecondary,
                    )
                    Text(
                        text = "المتبقي: ${state.secondsLeft} ث",
                        fontSize = 14.sp,
                        color = RafeeqColors.Teal,
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    Text(text = q.question_text, fontSize = 17.sp, color = RafeeqColors.Text)
                    Spacer(modifier = Modifier.height(12.dp))
                    for ((index, option) in q.options.withIndex()) {
                        RafeeqButton(
                            text = option,
                            onClick = { viewModel.answer(index) },
                            accent = false,
                            modifier = Modifier.fillMaxWidth(),
                        )
                        Spacer(modifier = Modifier.height(8.dp))
                    }
                    Text(
                        text = "نقاطي: ${state.myScore} — الخصم: ${state.opponentScore}",
                        fontSize = 14.sp,
                        color = RafeeqColors.TextSecondary,
                    )
                    q.source?.let { src ->
                        Text(
                            text = "المصدر: $src",
                            fontSize = 12.sp,
                            color = RafeeqColors.TextSecondary,
                        )
                    }
                }
            }
            return@Column
        }

        if (state.matchFinished) {
            RafeeqCard {
                Text(text = "انتهت المباراة", fontSize = 18.sp, fontWeight = FontWeight.Bold, color = RafeeqColors.Text)
                Text(
                    text = "نتيجتك: ${state.myScore} — الخصم: ${state.opponentScore}",
                    fontSize = 15.sp,
                    color = RafeeqColors.Text,
                )
                val won = state.winnerId != null && state.myScore > state.opponentScore
                Text(
                    text = when {
                        state.myScore > state.opponentScore -> "فزت!"
                        state.myScore < state.opponentScore -> "خسرت — جرّب مرة أخرى"
                        else -> "تعادل"
                    },
                    fontSize = 15.sp,
                    color = if (won) RafeeqColors.Gold else RafeeqColors.TextSecondary,
                )
                state.campaignLevel?.let { level ->
                    val stars = state.campaignStars[level] ?: 0
                    Text(
                        text = "مستوى $level — نجومك: $stars من 3" + if (stars >= 1 && level < 50) " — فُتح المستوى ${level + 1}" else "",
                        fontSize = 14.sp,
                        color = RafeeqColors.Teal,
                    )
                }
                if (state.localDaily) {
                    Text(
                        text = "سُجّل تحدي اليوم — عُد غداً لتحدٍ جديد",
                        fontSize = 14.sp,
                        color = RafeeqColors.Teal,
                    )
                }
            }
            Spacer(modifier = Modifier.height(8.dp))
        }

        // --- Campaign (works signed-out, offline, bundled questions) ---
        SectionTitle("حملة الذكاء الاصطناعي — 50 مستوى")
        RafeeqCard {
            Text(
                text = "أعلى مستوى مفتوح: ${state.campaignUnlocked} من 50 — النجوم: ${state.campaignStars.values.sum()}",
                fontSize = 15.sp,
                color = RafeeqColors.Text,
            )
            Spacer(modifier = Modifier.height(8.dp))
            // All 50 levels, 5 per row; locked levels are disabled.
            for (chunk in (1..Campaign.TOTAL_LEVELS).chunked(5)) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    for (level in chunk) {
                        val stars = state.campaignStars[level] ?: 0
                        RafeeqButton(
                            text = if (stars > 0) "$level ★$stars" else "$level",
                            onClick = { viewModel.playCampaignLevel(level) },
                            enabled = level <= state.campaignUnlocked,
                            modifier = Modifier.weight(1f, fill = false),
                        )
                    }
                }
                Spacer(modifier = Modifier.height(8.dp))
            }
            Text(
                text = "المستويات: سهل حتى 15، متوسط حتى 35، صعب 36–50. النجوم: 3 للإجابة الكاملة، نجمتان لـ 80% فأكثر، ونجمة لـ 60% فأكثر — ولا يُفتح المستوى التالي إلا بنجمة واحدة على الأقل. الأسئلة مضمّنة في التطبيق وتعمل دون اتصال.",
                fontSize = 12.sp,
                color = RafeeqColors.TextSecondary,
            )
        }

        // --- Daily challenge ---
        SectionTitle("التحدي اليومي")
        RafeeqCard {
            if (state.dailyPlayedToday) {
                Text(text = "لعبت تحدي اليوم — عُد غداً لتحدٍ جديد", fontSize = 15.sp, color = RafeeqColors.Text)
            } else {
                Text(text = "10 أسئلة — تحدٍ واحد في اليوم (يعمل دون اتصال)", fontSize = 15.sp, color = RafeeqColors.Text)
                Spacer(modifier = Modifier.height(8.dp))
                RafeeqButton(text = "ابدأ التحدي اليومي", onClick = { viewModel.playLocalDailyChallenge() })
            }
            if (state.signedIn) {
                Spacer(modifier = Modifier.height(8.dp))
                RafeeqButton(
                    text = "التحدي اليومي على الخادم",
                    onClick = { viewModel.playServerDailyChallenge() },
                    accent = false,
                )
            }
        }

        // --- Online (needs sign-in) ---
        SectionTitle("اللعب مع الآخرين")
        if (!state.signedIn) {
            RafeeqCard {
                Text(text = "سجّل دخولك لتلعب مع الأصدقاء واللاعبين", fontSize = 15.sp, color = RafeeqColors.Text)
                Text(
                    text = "تسجيل الدخول للمسابقة فقط — لا يُطلب منك تسجيل دخول لأي قسم آخر في التطبيق.",
                    fontSize = 13.sp,
                    color = RafeeqColors.TextSecondary,
                )
                Spacer(modifier = Modifier.height(8.dp))
                RafeeqButton(text = "تسجيل الدخول بحساب Google", onClick = { viewModel.signIn() })
            }
        } else {
            RafeeqCard {
                InfoRow(title = "تقييمك (Elo)", subtitle = "${state.myRating} — يبدأ من 1200")
                Spacer(modifier = Modifier.height(8.dp))
                // Room options (SPEC §7(a)): count / per-question time /
                // total match time — shown to the host before creating.
                Text(text = "عدد الأسئلة:", fontSize = 14.sp, color = RafeeqColors.Text)
                for (countChunk in RoomOptions.QUESTION_COUNTS.chunked(5)) {
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        for (count in countChunk) {
                            RafeeqButton(
                                text = if (count == RoomOptions.QUESTION_COUNT_ALL) "الكل" else "$count",
                                onClick = { questionCount = count },
                                accent = questionCount == count,
                                modifier = Modifier.weight(1f, fill = false),
                            )
                        }
                    }
                    Spacer(modifier = Modifier.height(6.dp))
                }
                Spacer(modifier = Modifier.height(8.dp))
                Text(text = "وقت السؤال (ثوانٍ):", fontSize = 14.sp, color = RafeeqColors.Text)
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    for (seconds in RoomOptions.QUESTION_SECONDS) {
                        RafeeqButton(
                            text = "$seconds",
                            onClick = { questionSeconds = seconds },
                            accent = questionSeconds == seconds,
                            modifier = Modifier.weight(1f, fill = false),
                        )
                    }
                }
                Spacer(modifier = Modifier.height(8.dp))
                Text(text = "الوقت الكلي للمباراة:", fontSize = 14.sp, color = RafeeqColors.Text)
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    RafeeqButton(
                        text = "بلا حد",
                        onClick = { matchSeconds = null },
                        accent = matchSeconds == null,
                        modifier = Modifier.weight(1f, fill = false),
                    )
                    for (total in RoomOptions.MATCH_SECONDS) {
                        RafeeqButton(
                            text = "$total ث",
                            onClick = { matchSeconds = total },
                            accent = matchSeconds == total,
                            modifier = Modifier.weight(1f, fill = false),
                        )
                    }
                }
                Spacer(modifier = Modifier.height(12.dp))
                if (state.waitingForRandom) {
                    Text(text = "جارٍ البحث عن خصم قريب من تقييمك…", fontSize = 14.sp, color = RafeeqColors.Teal)
                    Spacer(modifier = Modifier.height(8.dp))
                    RafeeqButton(text = "إلغاء البحث", onClick = { viewModel.cancelRandomSearch() }, accent = false)
                } else {
                    RafeeqButton(
                        text = "مباراة عشوائية",
                        onClick = { viewModel.startRandomSearch(roomOptions()) },
                    )
                }
                Spacer(modifier = Modifier.height(8.dp))
                RafeeqButton(
                    text = "إنشاء غرفة أصدقاء",
                    onClick = { viewModel.createRoom(QuizMode.FRIEND, roomOptions()) },
                    accent = false,
                )
                Spacer(modifier = Modifier.height(8.dp))
                RafeeqButton(
                    text = "مباراة غير متزامنة (ألعب متى شئت)",
                    onClick = { viewModel.createRoom(QuizMode.ASYNC, roomOptions()) },
                    accent = false,
                )
                state.room?.let { room ->
                    Spacer(modifier = Modifier.height(8.dp))
                    Text(text = "رمز الغرفة: ${room.code}", fontSize = 18.sp, fontWeight = FontWeight.Bold, color = RafeeqColors.Gold)
                    Text(text = "شارك الرمز مع صديقك — يلعب كلاكما نفس الأسئلة", fontSize = 13.sp, color = RafeeqColors.TextSecondary)
                    Spacer(modifier = Modifier.height(8.dp))
                    RafeeqButton(
                        text = "ابدأ المباراة",
                        onClick = { viewModel.startMatchFromRoom() },
                    )
                }
                Spacer(modifier = Modifier.height(12.dp))
                // Join by code (F4): the friend's side of the flow.
                Text(text = "الانضمام إلى غرفة صديق:", fontSize = 14.sp, color = RafeeqColors.Text)
                Spacer(modifier = Modifier.height(8.dp))
                OutlinedTextField(
                    value = joinCode,
                    onValueChange = { joinCode = it.filter { c -> c.isLetterOrDigit() }.take(6).uppercase() },
                    label = { Text("رمز الغرفة (6 أحرف)") },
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
                    text = "انضم إلى الغرفة",
                    onClick = { viewModel.joinRoomByCode(joinCode) },
                    enabled = joinCode.length == 6,
                    accent = false,
                )
                Spacer(modifier = Modifier.height(8.dp))
                RafeeqButton(text = "تسجيل الخروج", onClick = { viewModel.signOut() }, accent = false)
            }
        }

        // --- Leaderboard ---
        SectionTitle("المتصدرون")
        if (state.leaderboard.isEmpty()) {
            RafeeqButton(
                text = "عرض المتصدرين",
                onClick = { viewModel.loadLeaderboard() },
                accent = false,
                enabled = state.signedIn,
            )
            if (!state.signedIn) {
                Text(text = "المتصدرون يحتاجون تسجيل دخول", fontSize = 13.sp, color = RafeeqColors.TextSecondary)
            }
        } else {
            Column {
                for (row in state.leaderboard) {
                    InfoRow(
                        title = "#${row.rank_position} — ${row.display_name ?: row.username ?: "لاعب"}",
                        subtitle = "النقاط: ${row.total_score} — الفوز: ${row.games_won}/${row.games_played} — التقييم: ${row.rating}",
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                }
            }
        }

        state.error?.let { err ->
            Spacer(modifier = Modifier.height(8.dp))
            Text(text = err, fontSize = 13.sp, color = RafeeqColors.Error)
        }
        Spacer(modifier = Modifier.height(24.dp))
    }
}
