package com.aistudio.rafeeq.app.ui.mishkat

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.aistudio.rafeeq.app.RafeeqApp
import com.aistudio.rafeeq.app.theme.RafeeqColors
import com.aistudio.rafeeq.app.theme.quranTextStyle
import com.aistudio.rafeeq.app.ui.components.RafeeqCard
import java.time.LocalDate

/**
 * مشكاة النور — 30 يوماً: آية + حديث + تأمل. المحتوى الحالي مسودة
 * (DRAFT) بانتظار موافقة علي قبل الشحن — الشاشة تعرض ذلك بصراحة.
 * الآيات من نص تنزيل العثماني، والأحاديث من صحيح البخاري وصحيح مسلم
 * ومن الأربعين النووية مع مصادرها وأرقامها.
 */
@Composable
fun MishkatScreen(app: RafeeqApp, onBack: () -> Unit) {
    val today = remember { app.mishkatRepository.dayForDate(LocalDate.now()) }
    val days = remember { app.mishkatRepository.allDays() }
    val status = remember { app.mishkatRepository.statusLine() }

    Column(modifier = Modifier.fillMaxSize().padding(horizontal = 16.dp, vertical = 8.dp)) {
        Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = onBack) {
                Icon(Icons.Filled.ArrowBack, contentDescription = "رجوع", tint = RafeeqColors.Text)
            }
            Text(
                text = "مشكاة النور",
                fontSize = 20.sp,
                fontWeight = FontWeight.Bold,
                color = RafeeqColors.Text,
                modifier = Modifier.weight(1f, fill = false),
            )
        }
        Text(
            text = "دورة 30 يوماً — آية وحديث وتأمل كل يوم",
            fontSize = 14.sp,
            color = RafeeqColors.TextSecondary,
        )
        if (status.contains("DRAFT", ignoreCase = true)) {
            Spacer(modifier = Modifier.height(8.dp))
            RafeeqCard {
                Text(
                    text = "المحتوى مسودة بانتظار المراجعة والموافقة قبل النشر النهائي.",
                    fontSize = 13.sp,
                    color = RafeeqColors.Gold,
                )
            }
        }
        Spacer(modifier = Modifier.height(12.dp))
        LazyColumn(modifier = Modifier.fillMaxSize()) {
            item {
                RafeeqCard {
                    Text(text = "اليوم ${today.day} — ${today.title}", fontSize = 17.sp, fontWeight = FontWeight.Bold, color = RafeeqColors.Text)
                    Spacer(modifier = Modifier.height(8.dp))
                    Text(
                        text = today.verse_text,
                        style = quranTextStyle(20f),
                        color = RafeeqColors.Text,
                    )
                    Text(
                        text = "سورة ${today.surah_name} (${today.ayah_start}${if (today.ayah_end != today.ayah_start) "–${today.ayah_end}" else ""})",
                        fontSize = 13.sp,
                        color = RafeeqColors.TextSecondary,
                    )
                    Spacer(modifier = Modifier.height(12.dp))
                    Text(text = today.hadith_text, fontSize = 16.sp, color = RafeeqColors.Text)
                    Text(
                        text = "${today.hadith_source}${today.hadith_number?.let { " — رقم $it" } ?: ""}",
                        fontSize = 13.sp,
                        color = RafeeqColors.Gold,
                    )
                    if (today.hadith_source_note.isNotBlank()) {
                        Text(text = today.hadith_source_note, fontSize = 12.sp, color = RafeeqColors.TextSecondary)
                    }
                    Spacer(modifier = Modifier.height(12.dp))
                    Text(text = today.reflection, fontSize = 15.sp, color = RafeeqColors.Text)
                    today.note?.let {
                        Spacer(modifier = Modifier.height(8.dp))
                        Text(text = it, fontSize = 12.sp, color = RafeeqColors.TextSecondary)
                    }
                }
                Spacer(modifier = Modifier.height(12.dp))
            }
            items(days) { day ->
                RafeeqCard {
                    Text(text = "اليوم ${day.day} — ${day.title}", fontSize = 15.sp, fontWeight = FontWeight.Bold, color = RafeeqColors.Text)
                    Text(text = "سورة ${day.surah_name} — ${day.hadith_source}", fontSize = 13.sp, color = RafeeqColors.TextSecondary)
                }
                Spacer(modifier = Modifier.height(8.dp))
            }
        }
    }
}
