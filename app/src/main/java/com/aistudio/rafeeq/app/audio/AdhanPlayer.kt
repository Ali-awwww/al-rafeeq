package com.aistudio.rafeeq.app.audio

import android.app.Notification
import android.app.Service
import android.content.Context
import android.content.Intent
import android.media.AudioAttributes
import android.media.MediaPlayer
import android.media.RingtoneManager
import android.os.IBinder
import androidx.core.app.NotificationCompat
import com.aistudio.rafeeq.app.R
import com.aistudio.rafeeq.app.data.local.AdhanAudioSetting
import com.aistudio.rafeeq.app.data.local.RafeeqSettings
import com.aistudio.rafeeq.app.prayer.NotificationChannels
import com.aistudio.rafeeq.app.prayer.PrayerKey
import java.io.File

/**
 * Plays the adhan at prayer time.
 *
 * - BUNDLED: the CC BY-SA 4.0 recording "The Adhan - Muslim Call to
 *   Prayer - Aaqib Azeez" (res/raw/adhan_default.mp3). It has NO Fajr
 *   line, so Fajr falls back to the system alarm tone — labelled honestly
 *   in Settings ("التسجيل المضمّن لا يحوي سطر الفجر").
 * - MUEZZIN_RECORDING: a recording of the village muezzin, made once by
 *   the user (file stored in app storage, never uploaded).
 * - SYSTEM_TONE: the user's system alarm tone.
 *
 * No fake adhan, no silent failure: if the chosen source cannot play,
 * the system tone is used and the failure is logged.
 */
object AdhanPlayer {

    fun play(context: Context, key: PrayerKey, settings: RafeeqSettings) {
        val intent = Intent(context, AdhanPlaybackService::class.java).apply {
            putExtra(AdhanPlaybackService.EXTRA_PRAYER_KEY, key.name)
            putExtra(AdhanPlaybackService.EXTRA_SETTING, settings.adhanAudio.name)
            putExtra(AdhanPlaybackService.EXTRA_MUEZZIN_PATH, settings.muezzinRecordingPath)
        }
        context.startForegroundService(intent)
    }

    /** Which source will actually play for this prayer (honest label). */
    fun effectiveSource(key: PrayerKey, settings: RafeeqSettings): String {
        return when {
            key == PrayerKey.FAJR && settings.adhanAudio == AdhanAudioSetting.BUNDLED ->
                "SYSTEM_TONE (no Fajr line in the bundled recording)"
            settings.adhanAudio == AdhanAudioSetting.MUEZZIN_RECORDING &&
                settings.muezzinRecordingPath.isNullOrBlank() -> "SYSTEM_TONE (no muezzin recording yet)"
            else -> settings.adhanAudio.name
        }
    }
}

class AdhanPlaybackService : Service() {
    companion object {
        const val EXTRA_PRAYER_KEY = "prayer_key"
        const val EXTRA_SETTING = "adhan_audio_setting"
        const val EXTRA_MUEZZIN_PATH = "muezzin_path"
        const val NOTIFICATION_ID = 3001
    }

    private var player: MediaPlayer? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        val keyName = intent?.getStringExtra(EXTRA_PRAYER_KEY) ?: "ISHA"
        val key = runCatching { PrayerKey.valueOf(keyName) }.getOrNull() ?: PrayerKey.ISHA
        val setting = runCatching {
            AdhanAudioSetting.valueOf(intent?.getStringExtra(EXTRA_SETTING) ?: "BUNDLED")
        }.getOrDefault(AdhanAudioSetting.BUNDLED)
        val muezzinPath = intent?.getStringExtra(EXTRA_MUEZZIN_PATH)
        startForeground(NOTIFICATION_ID, buildNotification())
        try {
            playInternal(key, setting, muezzinPath)
        } catch (e: Exception) {
            android.util.Log.w("AdhanPlayback", "adhan playback failed, using system tone", e)
            playSystemTone()
        }
        return START_NOT_STICKY
    }

    private fun playInternal(key: PrayerKey, setting: AdhanAudioSetting, muezzinPath: String?) {
        val useSystemTone = (key == PrayerKey.FAJR && setting == AdhanAudioSetting.BUNDLED) ||
            (setting == AdhanAudioSetting.MUEZZIN_RECORDING && muezzinPath.isNullOrBlank())
        if (useSystemTone || setting == AdhanAudioSetting.SYSTEM_TONE) {
            playSystemTone()
            return
        }
        val player = MediaPlayer().apply {
            setAudioAttributes(
                AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_ALARM)
                    .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC)
                    .build(),
            )
            if (setting == AdhanAudioSetting.MUEZZIN_RECORDING && muezzinPath != null) {
                setDataSource(muezzinPath)
            } else {
                val fd = resources.openRawResourceFd(R.raw.adhan_default)
                setDataSource(fd.fileDescriptor, fd.startOffset, fd.length)
                fd.close()
            }
            setOnCompletionListener { stopSelf() }
            setOnErrorListener { _, _, _ -> stopSelf(); true }
            prepare()
            start()
        }
        this.player = player
    }

    private fun playSystemTone() {
        val uri = RingtoneManager.getDefaultUri(RingtoneManager.TYPE_ALARM)
            ?: RingtoneManager.getDefaultUri(RingtoneManager.TYPE_NOTIFICATION)
        val tone = RingtoneManager.getRingtone(this, uri)
        tone?.play()
        // Stop the service shortly after; the ringtone plays independently.
        android.os.Handler(mainLooper).postDelayed({ stopSelf() }, 30_000)
    }

    private fun buildNotification(): Notification {
        return NotificationCompat.Builder(this, NotificationChannels.CHANNEL_PRAYER)
            .setSmallIcon(R.drawable.ic_mosque)
            .setContentTitle("الأذان")
            .setContentText("يُشغَّل الأذان الآن")
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setOngoing(true)
            .build()
    }

    override fun onDestroy() {
        player?.release()
        player = null
        super.onDestroy()
    }

    override fun onBind(intent: Intent?): IBinder? = null
}
