package com.aistudio.rafeeq.app.prayer

/**
 * Pure notification-health model (no Android — unit-tested locally in
 * NotificationHealthTest). This is the single source of truth for Ali's
 * binding requirement «اشعارات لا تتاخر»: a prayer alarm is only
 * trustworthy when ALL THREE hold — the system notification permission
 * is granted (Android 13+ turns notifications OFF by default on a
 * fresh install, so without it the user hears/sees nothing at all),
 * the exact-alarm grant is held (without it the scheduler falls back
 * to an inexact alarm Doze may delay), and the app is exempt from
 * battery optimisation (without it XOS may freeze the app in the
 * background). Any gap is shown honestly in the UI — never silent.
 *
 * Battery guidance values/steps come from the AW app's item 185
 * (Transsion branch + XOS steps + Phone Master deep link,
 * phonemaster-first) — the VALUES and step texts only; this code is
 * written fresh for Al-Rafiq. The XOS steps come from secondary
 * guides, not from a real XOS 14.5 device — the UI says so.
 */
enum class NotificationHealthIssue {
    POST_NOTIFICATIONS_DENIED,
    EXACT_ALARM_DENIED,
    BATTERY_OPTIMIZATION_ON,
}

data class NotificationHealth(
    val notificationsGranted: Boolean,
    val exactAlarmGranted: Boolean,
    val batteryExempt: Boolean,
) {
    /** True only when all three guarantees hold. */
    val allOk: Boolean get() = notificationsGranted && exactAlarmGranted && batteryExempt

    /** Every gap, in the order the user should fix them. */
    fun issues(): List<NotificationHealthIssue> = buildList {
        if (!notificationsGranted) add(NotificationHealthIssue.POST_NOTIFICATIONS_DENIED)
        if (!exactAlarmGranted) add(NotificationHealthIssue.EXACT_ALARM_DENIED)
        if (!batteryExempt) add(NotificationHealthIssue.BATTERY_OPTIMIZATION_ON)
    }

    companion object {
        fun allOk() = NotificationHealth(
            notificationsGranted = true,
            exactAlarmGranted = true,
            batteryExempt = true,
        )

        fun allDenied() = NotificationHealth(
            notificationsGranted = false,
            exactAlarmGranted = false,
            batteryExempt = false,
        )
    }
}

/** Which battery-guidance text the device needs. */
enum class BatteryGuidanceKind {
    /** Infinix / Tecno / Itel (XOS / HiOS) — Ali's own phone. */
    TRANSSION_XOS,
    GENERIC,
}

/** Detects the Transsion branch from the device manufacturer string
 *  (Build.MANUFACTURER). Anything else gets the generic steps. */
fun batteryGuidanceKind(manufacturer: String): BatteryGuidanceKind {
    val m = manufacturer.lowercase()
    return if ("infinix" in m || "tecno" in m || "itel" in m || "transsion" in m) {
        BatteryGuidanceKind.TRANSSION_XOS
    } else {
        BatteryGuidanceKind.GENERIC
    }
}

/**
 * Phone Master deep link, phonemaster-first (AW item 185, fix-round
 * correction): com.transsion.phonemanager is the PhoneMaster services
 * APK with no launcher activity — launching it falls through to the
 * app-details page, so it is only the SECOND candidate. No component
 * name is invented anywhere: the link opens the app by package and
 * leaves navigation to the user.
 */
val PHONE_MASTER_PACKAGES = listOf(
    "com.transsion.phonemaster",
    "com.transsion.phonemanager",
)

/** XOS / HiOS battery steps (AW item 185 values). Menu names move
 *  between XOS versions, so each step names its nearest alternative;
 *  the UI carries the honest note below. */
val XOS_BATTERY_STEPS = listOf(
    "افتح تطبيق Phone Master (أو XManager في بعض أجهزة إنفينكس)، ثم «إدارة التشغيل التلقائي» (Auto-start management) وفعّل التطبيق — تجدها في Toolbox أو Accelerate أو Permission Manager حسب الإصدار.",
    "من الإعدادات ← إدارة التطبيقات ← قائمة التطبيقات ← التطبيق ← البطارية: فعّل «السماح بالنشاط في الخلفية» وأوقف «إيقاف التطبيق عند الخمول».",
    "من الإعدادات ← Battery Lab ← إعدادات توفير البطارية: أوقف «إدارة توفير الطاقة للتطبيقات» (Power Saving Management).",
    "في التطبيقات الحديثة اضغط السهم بجانب اسم التطبيق واختر القفل (Lock) حتى لا يمسحه التنظيف عند مسح الكل.",
)

/** Generic battery steps for any other manufacturer. */
val GENERIC_BATTERY_STEPS = listOf(
    "اضبط استخدام البطارية للتطبيق على «غير مقيد» (Unrestricted).",
    "أبقِ الإشعارات مفعلة لاستمرار التنبيهات في الخلفية.",
)

/** The battery steps for this device. */
fun batteryStepsFor(manufacturer: String): List<String> =
    when (batteryGuidanceKind(manufacturer)) {
        BatteryGuidanceKind.TRANSSION_XOS -> XOS_BATTERY_STEPS
        BatteryGuidanceKind.GENERIC -> GENERIC_BATTERY_STEPS
    }

/** Honest caveat shown under the XOS steps: they come from secondary
 *  guides (llcloud Nov 2026 + Infinix/Tecno notification guides) and
 *  were NOT verified on XOS 14.5 itself — that check waits for Ali's
 *  phone. */
const val XOS_STEPS_NOTE =
    "أسماء القوائم قد تختلف قليلاً بين إصدارات XOS — الخطوات من أدلة مستقلة ولم تُتحقَّق على جهاز XOS 14.5 نفسه بعد."
