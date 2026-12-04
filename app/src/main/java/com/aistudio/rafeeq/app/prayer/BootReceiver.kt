package com.aistudio.rafeeq.app.prayer

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import androidx.room.Room
import com.aistudio.rafeeq.app.RafeeqApp
import com.aistudio.rafeeq.app.data.local.RafeeqDatabase
import com.aistudio.rafeeq.app.data.local.SettingsStore
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

/**
 * After boot (or a time/timezone change) all prayer alarms are lost —
 * reschedule today + tomorrow from the single calculation path.
 * Also enqueues the periodic missed-alarm catch-up worker.
 *
 * goAsync() (F16): rescheduling is async (Room + DataStore), so the
 * receiver holds a pending result until it finishes.
 */
class BootReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action !in listOf(
                Intent.ACTION_BOOT_COMPLETED,
                Intent.ACTION_TIME_CHANGED,
                Intent.ACTION_TIMEZONE_CHANGED,
                "android.intent.action.TIME_SET",
            )
        ) return
        val pendingResult = goAsync()
        CoroutineScope(Dispatchers.IO).launch {
            val app = context.applicationContext as? RafeeqApp
            val db = app?.database
                ?: Room.databaseBuilder(context, RafeeqDatabase::class.java, "rafeeq.db").build()
            val ownsDb = app == null
            try {
                val scheduler = app?.alarmScheduler
                    ?: PrayerAlarmScheduler(context, PrayerRepository(SettingsStore(context)), db)
                scheduler.scheduleAll()
                MissedAlarmCatchUp.enqueue(context)
            } finally {
                if (ownsDb) runCatching { db.close() }
                pendingResult.finish()
            }
        }
    }
}
