package com.aistudio.rafeeq.app.ui.components

import android.Manifest
import android.app.Activity
import android.content.Intent
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.aistudio.rafeeq.app.RafeeqApp
import com.aistudio.rafeeq.app.prayer.BatteryGuidanceKind
import com.aistudio.rafeeq.app.prayer.NotificationHealthChecker
import com.aistudio.rafeeq.app.prayer.XOS_STEPS_NOTE
import com.aistudio.rafeeq.app.prayer.batteryGuidanceKind
import com.aistudio.rafeeq.app.prayer.batteryStepsFor
import com.aistudio.rafeeq.app.theme.RafeeqColors

/**
 * Notification-health card (fix round 2 — reviewer N2 + QA N1/N2/N3,
 * Ali's binding requirement «اشعارات لا تتاخر»).
 *
 * Full mode (Settings + onboarding): one row per guarantee —
 * notification permission, exact-alarm grant, battery exemption — each
 * with an honest state and a button that opens the real fix (runtime
 * permission request, exact-alarm grant screen, battery-exemption
 * request, Phone Master deep link on Infinix/XOS + guided steps).
 * Nothing is silent: a denied grant stays visible until it is fixed.
 *
 * Compact mode (Home + Prayer screen): renders NOTHING when everything
 * is fine, and a short persistent warning + a button to Settings when
 * any gap exists — the user sees the state instead of discovering it
 * by a missed prayer.
 */
@Composable
fun NotificationHealthCard(
    app: RafeeqApp,
    compact: Boolean = false,
    onOpenSettings: (() -> Unit)? = null,
) {
    val health by app.notificationHealth.collectAsState()
    if (compact && health.allOk) return
    val context = LocalContext.current
    val manufacturer = remember { Build.MANUFACTURER }

    val notificationLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission(),
    ) {
        NotificationHealthChecker.markNotificationPermissionAsked(context)
        app.refreshNotificationHealth()
    }

    fun requestNotifications() {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) return
        val activity = context as? Activity
        val asked = NotificationHealthChecker.wasNotificationPermissionAsked(context)
        val canAskAgain = activity?.let {
            NotificationHealthChecker.canAskNotificationPermissionAgain(it)
        } ?: false
        if (!asked || canAskAgain) {
            notificationLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
        } else {
            // Permanently denied: the system dialog will not appear
            // again — open the app's notification settings instead.
            context.startActivity(NotificationHealthChecker.appNotificationSettingsIntent(context))
        }
    }

    fun openSafely(intent: Intent) {
        runCatching { context.startActivity(intent) }.onFailure {
            runCatching {
                context.startActivity(NotificationHealthChecker.appDetailsIntent(context))
            }
        }
    }

    RafeeqCard {
        if (compact) {
            val gaps = buildList {
                if (!health.notificationsGranted) add("إذن الإشعارات مرفوض")
                if (!health.exactAlarmGranted) add("المنبّه الدقيق مرفوض")
                if (!health.batteryExempt) add("البطارية غير معفاة")
            }
            Text(
                text = "تنبيهات الصلاة قد تتأخر",
                fontSize = 16.sp,
                fontWeight = FontWeight.Bold,
                color = RafeeqColors.Text,
            )
            Spacer(modifier = Modifier.height(4.dp))
            Text(
                text = gaps.joinToString(" — ") + " — أصلحها من الإعدادات حتى ترنّ التنبيهات في وقتها.",
                fontSize = 13.sp,
                color = RafeeqColors.TextSecondary,
            )
            if (onOpenSettings != null) {
                Spacer(modifier = Modifier.height(8.dp))
                RafeeqButton(text = "فتح الإعدادات", onClick = onOpenSettings, accent = true)
            }
            return@RafeeqCard
        }

        Text(
            text = "صحّة التنبيهات",
            fontSize = 16.sp,
            fontWeight = FontWeight.Bold,
            color = RafeeqColors.Text,
        )
        Spacer(modifier = Modifier.height(4.dp))
        Text(
            text = if (health.allOk) {
                "كل شيء جاهز — التنبيهات دقيقة ومعفاة من تحسين البطارية، فترنّ في وقتها بإذن الله."
            } else {
                "حتى ترنّ تنبيهات الصلاة في وقتها، يجب أن تكون البنود الثلاثة أدناه مفعّلة — وأي بند مرفوض يبقى ظاهراً هنا حتى يُصلَح."
            },
            fontSize = 13.sp,
            color = RafeeqColors.TextSecondary,
        )

        // 1 — Notification permission (Android 13+: off by default on a
        // fresh install; without it the user sees/hears nothing at all).
        Spacer(modifier = Modifier.height(12.dp))
        Text(
            text = "إذن الإشعارات: " + if (health.notificationsGranted) "مفعّل" else "مرفوض",
            fontSize = 15.sp,
            color = RafeeqColors.Text,
        )
        Text(
            text = if (health.notificationsGranted) {
                "التنبيهات تظهر في وقتها."
            } else {
                "بدون هذا الإذن لن يظهر أي تنبيه صلاة ولن يُسمع الأذان — فعّله من هنا."
            },
            fontSize = 13.sp,
            color = RafeeqColors.TextSecondary,
        )
        if (!health.notificationsGranted) {
            Spacer(modifier = Modifier.height(8.dp))
            RafeeqButton(text = "تفعيل الإشعارات", onClick = { requestNotifications() }, accent = true)
        }

        // 2 — Exact-alarm grant. Without it the scheduler falls back to
        // an inexact alarm Doze may delay — and the state below stays
        // visible instead of failing silently (reviewer N2).
        Spacer(modifier = Modifier.height(12.dp))
        Text(
            text = "المنبّه الدقيق: " + if (health.exactAlarmGranted) "مفعّل" else "مرفوض",
            fontSize = 15.sp,
            color = RafeeqColors.Text,
        )
        Text(
            text = if (health.exactAlarmGranted) {
                "المنبّهات في دقيقتها."
            } else {
                "المنبّهات غير دقيقة الآن وقد تتأخر — امنح الإذن من شاشة النظام."
            },
            fontSize = 13.sp,
            color = RafeeqColors.TextSecondary,
        )
        if (!health.exactAlarmGranted) {
            Spacer(modifier = Modifier.height(8.dp))
            RafeeqButton(
                text = "منح إذن المنبّه الدقيق",
                onClick = { openSafely(NotificationHealthChecker.exactAlarmGrantIntent()) },
                accent = true,
            )
        }

        // 3 — Battery-optimisation exemption. Without it XOS may freeze
        // the app in the background and kill even exact alarms.
        Spacer(modifier = Modifier.height(12.dp))
        Text(
            text = "إعفاء تحسين البطارية: " + if (health.batteryExempt) "مفعّل" else "غير مفعّل",
            fontSize = 15.sp,
            color = RafeeqColors.Text,
        )
        Text(
            text = if (health.batteryExempt) {
                "النظام لن يجمّد التطبيق في الخلفية."
            } else {
                "تحسين البطارية قد يؤخر التنبيهات أو يوقفها — اطلب الإعفاء، واتبع خطوات جهازك أدناه."
            },
            fontSize = 13.sp,
            color = RafeeqColors.TextSecondary,
        )
        if (!health.batteryExempt) {
            Spacer(modifier = Modifier.height(8.dp))
            RafeeqButton(
                text = "طلب إعفاء البطارية",
                onClick = { openSafely(NotificationHealthChecker.batteryExemptionIntent(context)) },
                accent = true,
            )
            val kind = batteryGuidanceKind(manufacturer)
            Spacer(modifier = Modifier.height(12.dp))
            Text(
                text = if (kind == BatteryGuidanceKind.TRANSSION_XOS) {
                    "خطوات إنفينكس / تكنو / آيتل (XOS / HiOS):"
                } else {
                    "خطوات جهازك:"
                },
                fontSize = 14.sp,
                fontWeight = FontWeight.Bold,
                color = RafeeqColors.Text,
            )
            for (step in batteryStepsFor(manufacturer)) {
                Spacer(modifier = Modifier.height(6.dp))
                Text(
                    text = "• $step",
                    fontSize = 13.sp,
                    color = RafeeqColors.TextSecondary,
                    modifier = Modifier.fillMaxWidth(),
                )
            }
            if (kind == BatteryGuidanceKind.TRANSSION_XOS) {
                Spacer(modifier = Modifier.height(8.dp))
                Text(text = XOS_STEPS_NOTE, fontSize = 12.sp, color = RafeeqColors.TextSecondary)
                Spacer(modifier = Modifier.height(8.dp))
                RafeeqButton(
                    text = "فتح Phone Master",
                    onClick = {
                        val intent = NotificationHealthChecker.phoneMasterIntent(context)
                        if (intent != null) openSafely(intent) else openSafely(
                            NotificationHealthChecker.appDetailsIntent(context),
                        )
                    },
                    accent = false,
                )
                Spacer(modifier = Modifier.height(6.dp))
                Text(
                    text = "إن لم يكن Phone Master مثبّتاً، يُفتح بديلاً صفحة تفاصيل التطبيق.",
                    fontSize = 12.sp,
                    color = RafeeqColors.TextSecondary,
                )
            }
        }
    }
}
