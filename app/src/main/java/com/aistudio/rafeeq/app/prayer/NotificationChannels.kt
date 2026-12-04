package com.aistudio.rafeeq.app.prayer

import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.Context
import android.os.Build

/** Notification channels. Created once; never silently recreated (rule A3:
 *  clearing user data must account for channels, see SettingsStore). */
object NotificationChannels {
    const val CHANNEL_PRAYER = "rafeeq_prayer"
    const val CHANNEL_REMINDER = "rafeeq_reminder"
    const val CHANNEL_QURAN = "rafeeq_quran"

    fun ensure(context: Context) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
        val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        val prayer = NotificationChannel(
            CHANNEL_PRAYER, "مواقيت الصلاة", NotificationManager.IMPORTANCE_HIGH,
        ).apply {
            description = "تنبيهات مواقيت الصلاة والأذان"
            enableVibration(true)
            setBypassDnd(true)
        }
        val reminder = NotificationChannel(
            CHANNEL_REMINDER, "تذكيرات", NotificationManager.IMPORTANCE_DEFAULT,
        ).apply { description = "تذكير الورد والأذكار والصيام" }
        val quran = NotificationChannel(
            CHANNEL_QURAN, "القرآن", NotificationManager.IMPORTANCE_LOW,
        ).apply { description = "تشغيل القرآن" }
        manager.createNotificationChannel(prayer)
        manager.createNotificationChannel(reminder)
        manager.createNotificationChannel(quran)
    }
}
