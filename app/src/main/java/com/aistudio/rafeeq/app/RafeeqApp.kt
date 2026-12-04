package com.aistudio.rafeeq.app

import android.app.Application
import androidx.room.Room
import com.aistudio.rafeeq.app.data.local.RafeeqDatabase
import com.aistudio.rafeeq.app.data.local.SettingsStore
import com.aistudio.rafeeq.app.hadith.DailyHadithRepository
import com.aistudio.rafeeq.app.hadith.MishkatRepository
import com.aistudio.rafeeq.app.prayer.FastingReminder
import com.aistudio.rafeeq.app.prayer.MissedAlarmCatchUp
import com.aistudio.rafeeq.app.prayer.NotificationChannels
import com.aistudio.rafeeq.app.prayer.NotificationHealth
import com.aistudio.rafeeq.app.prayer.NotificationHealthChecker
import com.aistudio.rafeeq.app.prayer.PrayerAlarmScheduler
import com.aistudio.rafeeq.app.prayer.PrayerRepository
import com.aistudio.rafeeq.app.quran.QuranPageRepository
import com.aistudio.rafeeq.app.quran.SurahDownloader
import com.aistudio.rafeeq.app.quran.TafsirRepository
import com.aistudio.rafeeq.app.quiz.QuizLaunchCheck
import com.aistudio.rafeeq.app.quiz.QuizRepository
import com.aistudio.rafeeq.app.quiz.SupabaseClientProvider
import com.aistudio.rafeeq.app.quiz.SupabaseState
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import java.time.LocalDate

/**
 * Application. Wires the single instances every screen shares.
 * No Firebase, no google-services.json — Supabase only for the quiz
 * (and only when the anon key is configured; otherwise the quiz
 * section shows the honest "not configured" state, rule L1).
 */
class RafeeqApp : Application() {

    private val appScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    val settingsStore: SettingsStore by lazy { SettingsStore(this) }

    val database: RafeeqDatabase by lazy {
        Room.databaseBuilder(this, RafeeqDatabase::class.java, "rafeeq.db")
            .fallbackToDestructiveMigration() // v1: clean start, no migration
            .build()
    }

    val prayerRepository: PrayerRepository by lazy {
        PrayerRepository(settingsStore, database.scheduleDao())
    }

    val alarmScheduler: PrayerAlarmScheduler by lazy {
        PrayerAlarmScheduler(this, prayerRepository, database)
    }

    val quranPageRepository: QuranPageRepository by lazy { QuranPageRepository(this) }
    val surahDownloader: SurahDownloader by lazy { SurahDownloader(this) }

    val tafsirRepository: TafsirRepository by lazy { TafsirRepository() }

    val dailyHadithRepository: DailyHadithRepository by lazy { DailyHadithRepository(this) }

    val mishkatRepository: MishkatRepository by lazy { MishkatRepository(this) }

    /** Null when the Supabase anon key is not configured (rule L1). */
    val quizRepository: QuizRepository? by lazy {
        when (val state = SupabaseClientProvider.state()) {
            is SupabaseState.Ready -> QuizRepository(state.client)
            SupabaseState.NotConfigured -> null
        }
    }

    val isQuizConfigured: Boolean get() = quizRepository != null

    /** Last launch-check report (R1); null until it runs. */
    var quizLaunchReport: com.aistudio.rafeeq.app.quiz.QuizLaunchReport? = null
        private set

    /**
     * Live notification-health state (fix round 2 — Ali's «اشعارات لا
     * تتاخر»): notification permission + exact-alarm grant + battery
     * exemption, read from the system. Screens collect this flow, so a
     * grant made in system settings shows the moment the user comes
     * back (MainActivity refreshes it in onResume). Starts all-OK and
     * is corrected by [refreshNotificationHealth] in onCreate.
     */
    private val _notificationHealth = MutableStateFlow(NotificationHealth.allOk())
    val notificationHealth: StateFlow<NotificationHealth> = _notificationHealth.asStateFlow()

    /** Re-reads the three live facts from the system. */
    fun refreshNotificationHealth() {
        _notificationHealth.value = NotificationHealthChecker.check(this)
    }

    override fun onCreate() {
        super.onCreate()
        NotificationChannels.ensure(this)
        refreshNotificationHealth()
        MissedAlarmCatchUp.enqueue(this)
        alarmScheduler.scheduleAll(appScope)
        appScope.launch {
            // Fasting reminders are gated inside schedule(): nothing is
            // scheduled unless the setting is on AND tomorrow is a fast
            // day (F5 — the old call fired on every launch).
            FastingReminder.schedule(this@RafeeqApp, LocalDate.now())
            checkRescanReminder()
        }
        if (isQuizConfigured) {
            appScope.launch {
                // One client, read once (F20): the old code called
                // SupabaseClientProvider.state() twice, building two
                // clients and discarding one.
                val repo = quizRepository ?: return@launch
                quizLaunchReport = QuizLaunchCheck.run(repo.client)
                // Lazy expiry is best-effort: its result is intentionally
                // not surfaced — a failed sweep must not block launch.
                repo.expireStaleMatches()
            }
        }
    }

    /**
     * Rescan reminder (F8, §8): when the approved scanned schedule ends
     * within the user's rescan window (default 3 days), notify once per
     * schedule end-date that it is time to scan the next month's table.
     */
    private suspend fun checkRescanReminder() {
        runCatching {
            val settings = settingsStore.current()
            val approved = database.scheduleDao().approvedSchedule() ?: return@runCatching
            val days = database.scheduleDao().daysForSchedule(approved.id)
            val lastDay = days.maxOfOrNull { it.gregorianDate } ?: return@runCatching
            val end = LocalDate.parse(lastDay)
            val daysLeft = java.time.temporal.ChronoUnit.DAYS.between(LocalDate.now(), end)
            if (daysLeft < 0 || daysLeft > settings.rescanReminderDays) return@runCatching
            val prefs = getSharedPreferences("rafeeq_scan", MODE_PRIVATE)
            if (prefs.getString("rescan_notified_for", null) == lastDay) return@runCatching
            val manager = getSystemService(NOTIFICATION_SERVICE) as android.app.NotificationManager
            val notification = androidx.core.app.NotificationCompat.Builder(this, NotificationChannels.CHANNEL_REMINDER)
                .setSmallIcon(R.drawable.ic_mosque)
                .setContentTitle("حان وقت مسح الجدول الجديد")
                .setContentText("ينتهي جدولك المعتمَد خلال $daysLeft أيام — صوّر جدول الشهر القادم وراجعه")
                .setPriority(androidx.core.app.NotificationCompat.PRIORITY_DEFAULT)
                .setAutoCancel(true)
                .build()
            manager.notify(4010, notification)
            prefs.edit().putString("rescan_notified_for", lastDay).apply()
        }
    }
}
