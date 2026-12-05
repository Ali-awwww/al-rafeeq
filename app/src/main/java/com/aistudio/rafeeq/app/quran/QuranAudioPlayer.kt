package com.aistudio.rafeeq.app.quran

import android.app.Service
import android.content.Context
import android.content.Intent
import android.media.AudioAttributes
import android.media.MediaPlayer
import android.os.IBinder
import androidx.core.app.NotificationCompat
import androidx.media.app.NotificationCompat.MediaStyle
import android.support.v4.media.session.MediaSessionCompat
import com.aistudio.rafeeq.app.R
import com.aistudio.rafeeq.app.prayer.NotificationChannels
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import java.io.File
import java.io.FileOutputStream
import java.net.HttpURLConnection
import java.net.URL

/**
 * Surah audio: full-surah playback with repeat (ayah / surah), sleep
 * timer, playback speed, lock-screen controls (MediaSession), and
 * downloads for offline listening. Downloads live in app storage.
 *
 * Ayah-by-ayah sync uses mp3quran ayat_timing (24h cache) — see
 * [AyahTimingCache].
 */
class QuranAudioService : Service() {

    companion object {
        const val ACTION_PLAY_SURAH = "play_surah"
        const val ACTION_PAUSE = "pause"
        const val ACTION_RESUME = "resume"
        const val ACTION_STOP = "stop"
        const val ACTION_SEEK = "seek"
        const val ACTION_SPEED = "speed"
        const val ACTION_REPEAT = "repeat"
        const val ACTION_SLEEP = "sleep"
        const val EXTRA_AUDIO_URL = "audio_url"
        const val EXTRA_SURAH_NAME = "surah_name"
        const val EXTRA_SEEK_MILLIS = "seek_millis"
        const val EXTRA_SPEED = "speed"
        const val EXTRA_REPEAT = "repeat"
        const val EXTRA_SLEEP_MINUTES = "sleep_minutes"
        const val NOTIFICATION_ID = 3002

        fun playIntent(context: Context, audioUrl: String, surahName: String): Intent =
            Intent(context, QuranAudioService::class.java).apply {
                action = ACTION_PLAY_SURAH
                putExtra(EXTRA_AUDIO_URL, audioUrl)
                putExtra(EXTRA_SURAH_NAME, surahName)
            }

        fun pauseIntent(context: Context): Intent =
            Intent(context, QuranAudioService::class.java).apply { action = ACTION_PAUSE }

        fun resumeIntent(context: Context): Intent =
            Intent(context, QuranAudioService::class.java).apply { action = ACTION_RESUME }

        /** Relative seek (positive = forward, negative = back), milliseconds. */
        fun seekIntent(context: Context, offsetMillis: Int): Intent =
            Intent(context, QuranAudioService::class.java).apply {
                action = ACTION_SEEK
                putExtra(EXTRA_SEEK_MILLIS, offsetMillis)
            }

        fun speedIntent(context: Context, speed: Float): Intent =
            Intent(context, QuranAudioService::class.java).apply {
                action = ACTION_SPEED
                putExtra(EXTRA_SPEED, speed)
            }

        fun repeatIntent(context: Context, repeat: Boolean): Intent =
            Intent(context, QuranAudioService::class.java).apply {
                action = ACTION_REPEAT
                putExtra(EXTRA_REPEAT, repeat)
            }

        /** Sleep timer in minutes (0 = off). */
        fun sleepIntent(context: Context, minutes: Int): Intent =
            Intent(context, QuranAudioService::class.java).apply {
                action = ACTION_SLEEP
                putExtra(EXTRA_SLEEP_MINUTES, minutes)
            }

        fun stopIntent(context: Context): Intent =
            Intent(context, QuranAudioService::class.java).apply { action = ACTION_STOP }
    }

    private var player: MediaPlayer? = null
    private var mediaSession: MediaSessionCompat? = null
    private var repeatSurah: Boolean = false
    private var speed: Float = 1f
    private var sleepJob: kotlinx.coroutines.Job? = null
    private var currentName: String = ""

    override fun onCreate() {
        super.onCreate()
        mediaSession = MediaSessionCompat(this, "RafeeqAudio").apply {
            isActive = true
            // Lock-screen / headset controls (F7): without a callback
            // the buttons do nothing.
            setCallback(object : MediaSessionCompat.Callback() {
                override fun onPlay() {
                    player?.takeIf { !it.isPlaying }?.start()
                }

                override fun onPause() {
                    player?.takeIf { it.isPlaying }?.pause()
                }

                override fun onStop() {
                    stopSelf()
                }

                override fun onSeekTo(pos: Long) {
                    player?.seekTo(pos.toInt().coerceIn(0, player?.duration ?: 0))
                }

                override fun onSkipToNext() {
                    seekBy(10_000)
                }

                override fun onSkipToPrevious() {
                    seekBy(-10_000)
                }
            })
        }
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_PLAY_SURAH -> {
                val url = intent.getStringExtra(EXTRA_AUDIO_URL) ?: return START_NOT_STICKY
                val name = intent.getStringExtra(EXTRA_SURAH_NAME) ?: ""
                currentName = name
                startForeground(NOTIFICATION_ID, buildNotification(name))
                play(url)
            }
            ACTION_PAUSE -> player?.takeIf { it.isPlaying }?.pause()
            ACTION_RESUME -> player?.takeIf { !it.isPlaying }?.start()
            ACTION_SEEK -> seekBy(intent.getIntExtra(EXTRA_SEEK_MILLIS, 0))
            ACTION_SPEED -> setSpeed(intent.getFloatExtra(EXTRA_SPEED, 1f))
            ACTION_REPEAT -> setRepeatSurah(intent.getBooleanExtra(EXTRA_REPEAT, false))
            ACTION_SLEEP -> setSleepTimer(intent.getIntExtra(EXTRA_SLEEP_MINUTES, 0))
            ACTION_STOP -> stopSelf()
        }
        return START_NOT_STICKY
    }

    private fun seekBy(offsetMillis: Int) {
        val p = player ?: return
        val target = (p.currentPosition + offsetMillis).coerceIn(0, p.duration.coerceAtLeast(0))
        p.seekTo(target)
    }

    private fun play(url: String) {
        player?.release()
        player = MediaPlayer().apply {
            setAudioAttributes(
                AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_MEDIA)
                    .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC)
                    .build(),
            )
            setDataSource(url)
            setOnCompletionListener {
                if (repeatSurah) {
                    start()
                } else {
                    stopSelf()
                }
            }
            setOnErrorListener { _, _, _ -> stopSelf(); true }
            prepareAsync()
            setOnPreparedListener {
                if (speed != 1f) {
                    runCatching { it.playbackParams = it.playbackParams.setSpeed(speed) }
                }
                start()
            }
        }
    }

    fun setRepeatSurah(repeat: Boolean) {
        repeatSurah = repeat
    }

    fun setSpeed(newSpeed: Float) {
        speed = newSpeed.coerceIn(0.5f, 2.0f)
        player?.let {
            if (it.isPlaying) {
                runCatching { it.playbackParams = it.playbackParams.setSpeed(speed) }
            }
        }
    }

    fun setSleepTimer(minutes: Int) {
        sleepJob?.cancel()
        sleepJob = null
        if (minutes > 0) {
            sleepJob = CoroutineScope(Dispatchers.Main).launch {
                kotlinx.coroutines.delay(minutes * 60_000L)
                player?.takeIf { it.isPlaying }?.pause()
            }
        }
    }

    private fun buildNotification(surahName: String): android.app.Notification {
        return NotificationCompat.Builder(this, NotificationChannels.CHANNEL_QURAN)
            .setSmallIcon(R.drawable.ic_mosque)
            .setContentTitle("سورة $surahName")
            .setContentText("تشغيل القرآن")
            .setStyle(MediaStyle().setMediaSession(mediaSession?.sessionToken))
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .build()
    }

    override fun onDestroy() {
        sleepJob?.cancel()
        player?.release()
        player = null
        mediaSession?.release()
        super.onDestroy()
    }

    override fun onBind(intent: Intent?): IBinder? = null
}

/** Downloads a full surah for offline listening. */
class SurahDownloader(private val context: Context) {
    private val audioDir: File by lazy {
        File(context.filesDir, "surah-audio").apply { mkdirs() }
    }

    fun localFile(reciterId: Int, surahNumber: Int): File =
        File(audioDir, "${reciterId}_%03d.mp3".format(surahNumber))

    fun isDownloaded(reciterId: Int, surahNumber: Int): Boolean =
        localFile(reciterId, surahNumber).let { it.exists() && it.length() > 0 }

    suspend fun download(reciterId: Int, surahNumber: Int, server: String): Result<File> =
        kotlinx.coroutines.withContext(Dispatchers.IO) {
            runCatching {
                val file = localFile(reciterId, surahNumber)
                if (isDownloaded(reciterId, surahNumber)) return@runCatching file
                val url = Reciters.surahAudioUrl(server, surahNumber)
                val connection = (URL(url).openConnection() as HttpURLConnection).apply {
                    connectTimeout = 15_000
                    readTimeout = 60_000
                }
                if (connection.responseCode != HttpURLConnection.HTTP_OK) {
                    throw IllegalStateException("HTTP ${connection.responseCode} for surah $surahNumber")
                }
                // Atomic download (F14): write to a temp file and rename
                // only on success — a failed download must never leave a
                // partial file that isCached() would serve forever.
                val tmp = File(audioDir, file.name + ".tmp")
                try {
                    connection.inputStream.use { input ->
                        FileOutputStream(tmp).use { output -> input.copyTo(output) }
                    }
                    if (tmp.length() <= 0) throw IllegalStateException("empty download for surah $surahNumber")
                    if (!tmp.renameTo(file)) throw IllegalStateException("could not store surah $surahNumber")
                } finally {
                    if (tmp.exists()) tmp.delete()
                }
                file
            }
        }
}

/** Ayah timing cache (mp3quran ayat_timing), 24h in memory + file. */
object AyahTimingCache {
    private var cachedAtMillis: Long = 0L
    private var cachedSurah: Int = -1
    private var cachedTimings: Map<Int, Long> = emptyMap()

    fun isFresh(surah: Int, nowMillis: Long): Boolean =
        surah == cachedSurah && nowMillis - cachedAtMillis < 24L * 60 * 60 * 1000

    fun put(surah: Int, timings: Map<Int, Long>, nowMillis: Long) {
        cachedSurah = surah
        cachedTimings = timings
        cachedAtMillis = nowMillis
    }

    fun get(surah: Int, nowMillis: Long): Map<Int, Long>? =
        if (isFresh(surah, nowMillis)) cachedTimings else null
}
