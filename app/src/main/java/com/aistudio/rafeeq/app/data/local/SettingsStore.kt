package com.aistudio.rafeeq.app.data.local

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.aistudio.rafeeq.app.prayer.CalculationMethod
import com.aistudio.rafeeq.app.prayer.HijriCorrection
import com.aistudio.rafeeq.app.prayer.PrayerAdjustments
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map

/**
 * App settings — ONE source of truth (rule L2). Everything the user
 * configures lives here; nothing is duplicated in a second store.
 */
val Context.settingsDataStore: DataStore<Preferences> by preferencesDataStore(name = "rafeeq_settings")

data class RafeeqSettings(
    val calculationMethod: CalculationMethod = CalculationMethod.MUSLIM_WORLD_LEAGUE,
    val asrShadowFactor: Double = 1.0, // 1 = Shafi'i, 2 = Hanafi
    val adjustments: PrayerAdjustments = PrayerAdjustments(),
    val reminderOffsetMinutes: Int = 10, // general reminder offset, 1..60
    val rescanReminderDays: Int = 3, // 1..7 days before a schedule expires
    val hijriCorrection: HijriCorrection = HijriCorrection.NONE,
    val latitude: Double? = null,
    val longitude: Double? = null,
    val cityName: String = "دمشق",
    val timeZoneId: String = "Asia/Damascus",
    val notificationsEnabled: Boolean = true,
    val fajrAlarmEnabled: Boolean = true,
    val dhuhrAlarmEnabled: Boolean = true,
    val asrAlarmEnabled: Boolean = true,
    val maghribAlarmEnabled: Boolean = true,
    val ishaAlarmEnabled: Boolean = true,
    val qiyamAlarmEnabled: Boolean = false,
    val reciterId: Int = 112, // Minshawi (default)
    val quranFontSizeSp: Float = 24f,
    val adhanAudio: AdhanAudioSetting = AdhanAudioSetting.BUNDLED,
    val muezzinRecordingPath: String? = null,
    val fastingReminderEnabled: Boolean = false,
    val onboardingDone: Boolean = false,
)

enum class AdhanAudioSetting {
    /** The bundled CC BY-SA 4.0 recording (no Fajr line — see AdhanPlayer). */
    BUNDLED,
    /** A recording of the village muezzin, made once by the user. */
    MUEZZIN_RECORDING,
    /** System alarm tone (fallback). */
    SYSTEM_TONE,
}

class SettingsStore(private val context: Context) {

    private object Keys {
        val METHOD = stringPreferencesKey("calculation_method")
        val ASR_FACTOR = floatPreferencesKey("asr_shadow_factor")
        val ADJ_FAJR = intPreferencesKey("prayer_adjust_fajr")
        val ADJ_DHUHR = intPreferencesKey("prayer_adjust_dhuhr")
        val ADJ_ASR = intPreferencesKey("prayer_adjust_asr")
        val ADJ_MAGHRIB = intPreferencesKey("prayer_adjust_maghrib")
        val ADJ_ISHA = intPreferencesKey("prayer_adjust_isha")
        val REMINDER_OFFSET = intPreferencesKey("reminder_offset_minutes")
        val RESCAN_DAYS = intPreferencesKey("rescan_reminder_days")
        val HIJRI_CORRECTION = intPreferencesKey("hijri_correction_days")
        val LATITUDE = floatPreferencesKey("latitude")
        val LONGITUDE = floatPreferencesKey("longitude")
        val CITY = stringPreferencesKey("city_name")
        val TIMEZONE = stringPreferencesKey("timezone_id")
        val NOTIFICATIONS = booleanPreferencesKey("notifications_enabled")
        val ALARM_FAJR = booleanPreferencesKey("alarm_fajr")
        val ALARM_DHUHR = booleanPreferencesKey("alarm_dhuhr")
        val ALARM_ASR = booleanPreferencesKey("alarm_asr")
        val ALARM_MAGHRIB = booleanPreferencesKey("alarm_maghrib")
        val ALARM_ISHA = booleanPreferencesKey("alarm_isha")
        val ALARM_QIYAM = booleanPreferencesKey("alarm_qiyam")
        val RECITER = intPreferencesKey("reciter_id")
        val QURAN_FONT_SIZE = floatPreferencesKey("quran_font_size_sp")
        val ADHAN_AUDIO = stringPreferencesKey("adhan_audio")
        val MUEZZIN_PATH = stringPreferencesKey("muezzin_recording_path")
        val FASTING_REMINDER = booleanPreferencesKey("fasting_reminder_enabled")
        val ONBOARDING_DONE = booleanPreferencesKey("onboarding_done")
    }

    val settings: Flow<RafeeqSettings> = context.settingsDataStore.data.map { prefs ->
        RafeeqSettings(
            calculationMethod = prefs[Keys.METHOD]?.let { runCatching { CalculationMethod.valueOf(it) }.getOrNull() }
                ?: CalculationMethod.MUSLIM_WORLD_LEAGUE,
            asrShadowFactor = (prefs[Keys.ASR_FACTOR] ?: 1f).toDouble().let { if (it == 2.0) 2.0 else 1.0 },
            adjustments = PrayerAdjustments(
                fajr = (prefs[Keys.ADJ_FAJR] ?: 0).coerceIn(-30, 30),
                dhuhr = (prefs[Keys.ADJ_DHUHR] ?: 0).coerceIn(-30, 30),
                asr = (prefs[Keys.ADJ_ASR] ?: 0).coerceIn(-30, 30),
                maghrib = (prefs[Keys.ADJ_MAGHRIB] ?: 0).coerceIn(-30, 30),
                isha = (prefs[Keys.ADJ_ISHA] ?: 0).coerceIn(-30, 30),
            ),
            reminderOffsetMinutes = (prefs[Keys.REMINDER_OFFSET] ?: 10).coerceIn(1, 60),
            rescanReminderDays = (prefs[Keys.RESCAN_DAYS] ?: 3).coerceIn(1, 7),
            hijriCorrection = when (prefs[Keys.HIJRI_CORRECTION] ?: 0) {
                -1 -> HijriCorrection.MINUS_ONE
                1 -> HijriCorrection.PLUS_ONE
                else -> HijriCorrection.NONE
            },
            latitude = prefs[Keys.LATITUDE]?.toDouble(),
            longitude = prefs[Keys.LONGITUDE]?.toDouble(),
            cityName = prefs[Keys.CITY] ?: "دمشق",
            timeZoneId = prefs[Keys.TIMEZONE] ?: "Asia/Damascus",
            notificationsEnabled = prefs[Keys.NOTIFICATIONS] ?: true,
            fajrAlarmEnabled = prefs[Keys.ALARM_FAJR] ?: true,
            dhuhrAlarmEnabled = prefs[Keys.ALARM_DHUHR] ?: true,
            asrAlarmEnabled = prefs[Keys.ALARM_ASR] ?: true,
            maghribAlarmEnabled = prefs[Keys.ALARM_MAGHRIB] ?: true,
            ishaAlarmEnabled = prefs[Keys.ALARM_ISHA] ?: true,
            qiyamAlarmEnabled = prefs[Keys.ALARM_QIYAM] ?: false,
            reciterId = prefs[Keys.RECITER] ?: 112,
            quranFontSizeSp = prefs[Keys.QURAN_FONT_SIZE] ?: 24f,
            adhanAudio = prefs[Keys.ADHAN_AUDIO]?.let { runCatching { AdhanAudioSetting.valueOf(it) }.getOrNull() }
                ?: AdhanAudioSetting.BUNDLED,
            muezzinRecordingPath = prefs[Keys.MUEZZIN_PATH],
            fastingReminderEnabled = prefs[Keys.FASTING_REMINDER] ?: false,
            onboardingDone = prefs[Keys.ONBOARDING_DONE] ?: false,
        )
    }

    suspend fun current(): RafeeqSettings = settings.first()

    suspend fun update(transform: (RafeeqSettings) -> RafeeqSettings) {
        val next = transform(current())
        context.settingsDataStore.edit { prefs ->
            prefs[Keys.METHOD] = next.calculationMethod.name
            prefs[Keys.ASR_FACTOR] = next.asrShadowFactor.toFloat()
            prefs[Keys.ADJ_FAJR] = next.adjustments.fajr
            prefs[Keys.ADJ_DHUHR] = next.adjustments.dhuhr
            prefs[Keys.ADJ_ASR] = next.adjustments.asr
            prefs[Keys.ADJ_MAGHRIB] = next.adjustments.maghrib
            prefs[Keys.ADJ_ISHA] = next.adjustments.isha
            prefs[Keys.REMINDER_OFFSET] = next.reminderOffsetMinutes
            prefs[Keys.RESCAN_DAYS] = next.rescanReminderDays
            prefs[Keys.HIJRI_CORRECTION] = next.hijriCorrection.days
            if (next.latitude != null) prefs[Keys.LATITUDE] = next.latitude.toFloat()
            if (next.longitude != null) prefs[Keys.LONGITUDE] = next.longitude.toFloat()
            prefs[Keys.CITY] = next.cityName
            prefs[Keys.TIMEZONE] = next.timeZoneId
            prefs[Keys.NOTIFICATIONS] = next.notificationsEnabled
            prefs[Keys.ALARM_FAJR] = next.fajrAlarmEnabled
            prefs[Keys.ALARM_DHUHR] = next.dhuhrAlarmEnabled
            prefs[Keys.ALARM_ASR] = next.asrAlarmEnabled
            prefs[Keys.ALARM_MAGHRIB] = next.maghribAlarmEnabled
            prefs[Keys.ALARM_ISHA] = next.ishaAlarmEnabled
            prefs[Keys.ALARM_QIYAM] = next.qiyamAlarmEnabled
            prefs[Keys.RECITER] = next.reciterId
            prefs[Keys.QURAN_FONT_SIZE] = next.quranFontSizeSp
            prefs[Keys.ADHAN_AUDIO] = next.adhanAudio.name
            if (next.muezzinRecordingPath != null) prefs[Keys.MUEZZIN_PATH] = next.muezzinRecordingPath
            prefs[Keys.FASTING_REMINDER] = next.fastingReminderEnabled
            prefs[Keys.ONBOARDING_DONE] = next.onboardingDone
        }
    }

    /** Clears user data. NOTE (rule A3): this only clears app storage; the
     *  caller must also cancel alarms and remove notification channels, or
     *  document the orphan — [PrayerAlarmScheduler.cancelAll] is called by
     *  the settings screen before this runs. */
    suspend fun clearAll() {
        context.settingsDataStore.edit { it.clear() }
    }
}
