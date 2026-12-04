package com.aistudio.rafeeq.app.prayer

import android.Manifest
import android.app.Activity
import android.app.AlarmManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.PowerManager
import android.provider.Settings
import androidx.core.app.ActivityCompat
import androidx.core.app.NotificationManagerCompat

/**
 * Reads the LIVE notification-health state from the system and builds
 * the intents that fix each gap. Thin Android shell over the pure
 * [NotificationHealth] model — all decisions (what counts as a gap,
 * which steps a manufacturer gets, Phone Master package order) live in
 * the pure file and are unit-tested there; this file only reads
 * system services and starts activities.
 *
 * Every gap has a real fix path — nothing here is a dead permission
 * declaration (the old manifest declared REQUEST_IGNORE_BATTERY_OPTIMIZATIONS
 * with zero code using it, QA N3):
 * - POST_NOTIFICATIONS denied → runtime request, then app notification
 *   settings when permanently denied;
 * - exact alarm denied → ACTION_REQUEST_SCHEDULE_EXACT_ALARM;
 * - battery optimisation on → ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS
 *   + Phone Master deep link (Transsion) + guided steps.
 */
object NotificationHealthChecker {

    private const val PREFS = "rafeeq_notif_health"
    private const val KEY_NOTIFICATION_ASKED = "post_notifications_asked"

    /** Reads the three live facts from the system. */
    fun check(context: Context): NotificationHealth {
        val notificationsGranted = NotificationManagerCompat.from(context).areNotificationsEnabled()
        val alarmManager = context.getSystemService(Context.ALARM_SERVICE) as AlarmManager
        val exactGranted = AlarmRequestCodes.exactAlarmAvailable(
            Build.VERSION.SDK_INT,
            Build.VERSION.SDK_INT >= Build.VERSION_CODES.S && alarmManager.canScheduleExactAlarms(),
        )
        val powerManager = context.getSystemService(Context.POWER_SERVICE) as PowerManager
        val batteryExempt = powerManager.isIgnoringBatteryOptimizations(context.packageName)
        return NotificationHealth(
            notificationsGranted = notificationsGranted,
            exactAlarmGranted = exactGranted,
            batteryExempt = batteryExempt,
        )
    }

    /** True once the app has asked for POST_NOTIFICATIONS at least once
     *  (first launch / onboarding). The system will not show the dialog
     *  again after a denial, so a second tap must open app settings. */
    fun wasNotificationPermissionAsked(context: Context): Boolean =
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .getBoolean(KEY_NOTIFICATION_ASKED, false)

    fun markNotificationPermissionAsked(context: Context) {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit()
            .putBoolean(KEY_NOTIFICATION_ASKED, true).apply()
    }

    /** True when the system would still show the permission dialog if
     *  we asked again (false on the very first ask AND after a
     *  permanent "don't ask again" denial — the caller disambiguates
     *  with [wasNotificationPermissionAsked]). */
    fun canAskNotificationPermissionAgain(activity: Activity): Boolean =
        ActivityCompat.shouldShowRequestPermissionRationale(
            activity,
            Manifest.permission.POST_NOTIFICATIONS,
        )

    /** Opens the system exact-alarm grant screen (API 31+). */
    fun exactAlarmGrantIntent(): Intent =
        Intent(Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }

    /** Opens the system battery-exemption request for this app. */
    fun batteryExemptionIntent(context: Context): Intent =
        Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS).apply {
            data = Uri.parse("package:${context.packageName}")
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }

    /** Opens this app's notification-settings page. */
    fun appNotificationSettingsIntent(context: Context): Intent =
        Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).apply {
            putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }

    /** Opens this app's details page (last-resort fallback). */
    fun appDetailsIntent(context: Context): Intent =
        Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS).apply {
            data = Uri.parse("package:${context.packageName}")
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }

    /**
     * Phone Master deep link, phonemaster-first (AW item 185): returns
     * the first launchable Phone Master intent, or null when Phone
     * Master is not installed — the caller then falls back to the
     * app-details page. Opens the app by package only; no Activity
     * component name is invented (none is documented).
     */
    fun phoneMasterIntent(context: Context): Intent? {
        for (pkg in PHONE_MASTER_PACKAGES) {
            val intent = context.packageManager.getLaunchIntentForPackage(pkg) ?: continue
            intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            return intent
        }
        return null
    }
}
