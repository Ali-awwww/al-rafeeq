package com.aistudio.rafeeq.app.ui.onboarding

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.aistudio.rafeeq.app.RafeeqApp
import com.aistudio.rafeeq.app.data.local.SettingsStore
import com.aistudio.rafeeq.app.prayer.PrayerRepository
import com.aistudio.rafeeq.app.theme.RafeeqColors
import com.aistudio.rafeeq.app.ui.components.InfoRow
import com.aistudio.rafeeq.app.ui.components.NotificationHealthCard
import com.aistudio.rafeeq.app.ui.components.RafeeqButton
import com.aistudio.rafeeq.app.ui.components.RafeeqCard
import kotlinx.coroutines.launch

/**
 * Onboarding — three short cards, then the city picker (Damascus is
 * the default). No sign-in here: sign-in is for the quiz only.
 *
 * Fix round 2 (QA N1/N2/N3): the notification-health card sits between
 * the feature cards and the city picker — the user grants the
 * notification permission, the exact-alarm grant and the battery
 * exemption with the explanation in front of them, before the first
 * prayer alarm is ever scheduled.
 */
@Composable
fun OnboardingScreen(app: RafeeqApp, onDone: () -> Unit) {
    val settingsStore: SettingsStore = app.settingsStore
    val scope = rememberCoroutineScope()
    val scroll = rememberScrollState()

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(scroll)
            .padding(horizontal = 16.dp, vertical = 24.dp),
    ) {
        Text(
            text = "أهلاً بك في الرفيق",
            fontSize = 26.sp,
            fontWeight = FontWeight.Bold,
            color = RafeeqColors.Text,
        )
        Spacer(modifier = Modifier.height(8.dp))
        Text(
            text = "رفيقك اليومي للصلاة والقرآن والمسابقة — كل شيء على جهازك، ولا تسجيل دخول إلا للمسابقة.",
            fontSize = 16.sp,
            color = RafeeqColors.TextSecondary,
        )
        Spacer(modifier = Modifier.height(16.dp))

        RafeeqCard {
            InfoRow(
                title = "مواقيت الصلاة والتنبيهات",
                subtitle = "حساب دقيق على جهازك، وتنبيه أذان لكل صلاة، مع تذكير بالصيام",
            )
        }
        Spacer(modifier = Modifier.height(8.dp))
        RafeeqCard {
            InfoRow(
                title = "المصحف والختمة",
                subtitle = "صفحات المصحف المدني، وتتبّع ختمتك صفحة صفحة، مع تفسير أونلاين",
            )
        }
        Spacer(modifier = Modifier.height(8.dp))
        RafeeqCard {
            InfoRow(
                title = "المسابقة ومشكاة النور",
                subtitle = "تحدَّ أصدقاءك أو لاعبين من العالم، أو العب ضد الذكاء الاصطناعي — وآية وحديث كل يوم",
            )
        }

        Spacer(modifier = Modifier.height(16.dp))
        Text(
            text = "التنبيهات في وقتها",
            fontSize = 17.sp,
            fontWeight = FontWeight.Bold,
            color = RafeeqColors.Text,
        )
        Spacer(modifier = Modifier.height(8.dp))
        Text(
            text = "تنبيهات الصلاة تحتاج ثلاثة أذونات من النظام — فعّلها الآن حتى لا يفوتك أذان:",
            fontSize = 14.sp,
            color = RafeeqColors.TextSecondary,
        )
        Spacer(modifier = Modifier.height(8.dp))
        NotificationHealthCard(app = app)
        Spacer(modifier = Modifier.height(16.dp))
        Text(
            text = "اختر مدينتك",
            fontSize = 17.sp,
            fontWeight = FontWeight.Bold,
            color = RafeeqColors.Text,
        )
        Spacer(modifier = Modifier.height(8.dp))
        for (city in PrayerRepository.POPULAR_CITIES) {
            RafeeqCard(
                onClick = {
                    scope.launch {
                        settingsStore.update {
                            it.copy(
                                latitude = city.latitude,
                                longitude = city.longitude,
                                cityName = city.cityName,
                                timeZoneId = city.zoneId.id,
                            )
                        }
                    }
                },
            ) {
                Text(text = city.cityName, fontSize = 16.sp, color = RafeeqColors.Text)
            }
            Spacer(modifier = Modifier.height(8.dp))
        }

        Spacer(modifier = Modifier.height(16.dp))
        RafeeqButton(
            text = "ابدأ",
            onClick = {
                scope.launch {
                    settingsStore.update { it.copy(onboardingDone = true) }
                    onDone()
                }
            },
            modifier = Modifier.fillMaxWidth(),
        )
        Spacer(modifier = Modifier.height(8.dp))
        Text(
            text = "المدينة الافتراضية دمشق — يمكنك تغييرها لاحقاً من الإعدادات.",
            fontSize = 13.sp,
            color = RafeeqColors.TextSecondary,
        )
    }
}
