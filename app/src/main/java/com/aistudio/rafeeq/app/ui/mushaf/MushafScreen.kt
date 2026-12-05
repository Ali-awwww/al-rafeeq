package com.aistudio.rafeeq.app.ui.mushaf

import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Bookmark
import androidx.compose.material.icons.filled.BookmarkBorder
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Replay10
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import com.aistudio.rafeeq.app.RafeeqApp
import com.aistudio.rafeeq.app.quran.QuranAudioService
import com.aistudio.rafeeq.app.quran.QuranData
import com.aistudio.rafeeq.app.quran.Reciters
import com.aistudio.rafeeq.app.theme.RafeeqColors
import com.aistudio.rafeeq.app.ui.components.EmptyState
import com.aistudio.rafeeq.app.ui.components.InfoRow
import com.aistudio.rafeeq.app.ui.components.RafeeqButton
import com.aistudio.rafeeq.app.ui.components.RafeeqCard
import kotlinx.coroutines.launch

/**
 * المصحف — Madani pages as SVG (alfurqan.online primary, quran.ws
 * mirror fallback, cached on device). SVG is rendered in a WebView —
 * the framework's own renderer, no extra dependency. Real ayah
 * medallions come from the bundled markers.json coordinates (drawn by
 * the page SVG itself). Tafsir is online-only, honestly labelled.
 * Audio: reciter picker + play/download per surah.
 */
@Composable
fun MushafScreen(app: RafeeqApp, onNavigate: (String) -> Unit) {
    val settings by app.settingsStore.settings.collectAsState(initial = null)
    val scope = rememberCoroutineScope()
    var mode by remember { mutableStateOf("pages") } // pages | surahs | bookmarks
    var page by remember { mutableStateOf(1) }
    var pageInput by remember { mutableStateOf("1") }
    var search by remember { mutableStateOf("") }
    var pageState by remember { mutableStateOf<PageLoad>(PageLoad.Loading) }
    var tafsirText by remember { mutableStateOf<String?>(null) }
    var tafsirLoading by remember { mutableStateOf(false) }

    var bookmarksRefresh by remember { mutableStateOf(0) }
    val bookmarks by produceState(initialValue = emptyList<com.aistudio.rafeeq.app.data.local.BookmarkEntity>(), bookmarksRefresh) {
        value = app.database.bookmarkDao().all()
    }
    // Audio playback state (F7): which surah is playing, pause state,
    // speed / repeat / sleep — the control bar below sends real intents
    // to QuranAudioService (play/pause/seek/speed/repeat/sleep).
    var playingSurah by remember { mutableStateOf<Int?>(null) }
    var playingName by remember { mutableStateOf("") }
    var isPaused by remember { mutableStateOf(false) }
    var speed by remember { mutableStateOf(1f) }
    var repeat by remember { mutableStateOf(false) }
    var sleepMinutes by remember { mutableStateOf(0) }
    var downloading by remember { mutableStateOf(setOf<Int>()) }
    var downloadedRefresh by remember { mutableStateOf(0) }

    LaunchedEffect(page) {
        pageState = PageLoad.Loading
        app.quranPageRepository.getPage(page)
            .onSuccess { file -> pageState = PageLoad.Ready(file.absolutePath) }
            .onFailure { e -> pageState = PageLoad.Error(e.message ?: "تعذّر تحميل الصفحة") }
        // Prefetch neighbours so flipping pages feels instant.
        app.quranPageRepository.prefetch(page + 1, page + 2)
    }

    Column(modifier = Modifier.fillMaxSize().padding(horizontal = 16.dp, vertical = 8.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            RafeeqButton(
                text = "الصفحات",
                onClick = { mode = "pages" },
                accent = mode == "pages",
                modifier = Modifier.weight(1f, fill = false),
            )
            RafeeqButton(
                text = "السور",
                onClick = { mode = "surahs" },
                accent = mode == "surahs",
                modifier = Modifier.weight(1f, fill = false),
            )
            RafeeqButton(
                text = "إشاراتي",
                onClick = { mode = "bookmarks" },
                accent = mode == "bookmarks",
                modifier = Modifier.weight(1f, fill = false),
            )
        }
        Spacer(modifier = Modifier.height(8.dp))

        // Audio control bar (F7): appears while a surah plays — pause/
        // resume, ±10 s, speed, repeat, sleep timer. Every button sends a
        // real intent to QuranAudioService.
        if (playingSurah != null) {
            Spacer(modifier = Modifier.height(8.dp))
            RafeeqCard {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = "يُشغَّل الآن: $playingName",
                        fontSize = 14.sp,
                        color = RafeeqColors.Text,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false),
                    )
                    IconButton(onClick = {
                        if (isPaused) {
                            app.startService(QuranAudioService.resumeIntent(app))
                        } else {
                            app.startService(QuranAudioService.pauseIntent(app))
                        }
                        isPaused = !isPaused
                    }) {
                        Icon(
                            if (isPaused) Icons.Filled.PlayArrow else Icons.Filled.Pause,
                            contentDescription = if (isPaused) "استئناف" else "إيقاف مؤقت",
                            tint = RafeeqColors.Teal,
                        )
                    }
                    IconButton(onClick = {
                        app.startService(QuranAudioService.seekIntent(app, -10_000))
                    }) {
                        Icon(Icons.Filled.Replay10, contentDescription = "رجوع 10 ثوانٍ", tint = RafeeqColors.TextSecondary)
                    }
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    RafeeqButton(
                        text = "السرعة ${speed}x",
                        onClick = {
                            speed = when (speed) {
                                1f -> 1.25f
                                1.25f -> 1.5f
                                1.5f -> 2f
                                2f -> 0.75f
                                else -> 1f
                            }
                            app.startService(QuranAudioService.speedIntent(app, speed))
                        },
                        accent = false,
                        modifier = Modifier.weight(1f, fill = false),
                    )
                    RafeeqButton(
                        text = if (repeat) "التكرار: مفعّل" else "التكرار: متوقف",
                        onClick = {
                            repeat = !repeat
                            app.startService(QuranAudioService.repeatIntent(app, repeat))
                        },
                        accent = repeat,
                        modifier = Modifier.weight(1f, fill = false),
                    )
                    RafeeqButton(
                        text = if (sleepMinutes == 0) "النوم: متوقف" else "النوم: $sleepMinutes د",
                        onClick = {
                            sleepMinutes = when (sleepMinutes) {
                                0 -> 15
                                15 -> 30
                                30 -> 60
                                else -> 0
                            }
                            app.startService(QuranAudioService.sleepIntent(app, sleepMinutes))
                        },
                        accent = sleepMinutes > 0,
                        modifier = Modifier.weight(1f, fill = false),
                    )
                }
            }
        }

        when (mode) {
            "pages" -> {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    OutlinedTextField(
                        value = pageInput,
                        onValueChange = { pageInput = it.filter { c -> c.isDigit() }.take(3) },
                        label = { Text("رقم الصفحة (1–604)") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        singleLine = true,
                        modifier = Modifier.weight(1f, fill = false),
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedTextColor = RafeeqColors.Text,
                            unfocusedTextColor = RafeeqColors.Text,
                            focusedBorderColor = RafeeqColors.Teal,
                            unfocusedBorderColor = RafeeqColors.Divider,
                        ),
                    )
                    IconButton(onClick = {
                        pageInput.toIntOrNull()?.takeIf { it in 1..604 }?.let { page = it }
                    }) {
                        Icon(Icons.Filled.Search, contentDescription = "اذهب", tint = RafeeqColors.Teal)
                    }
                    IconButton(onClick = {
                        scope.launch {
                            val existing = app.database.bookmarkDao().forPage(page)
                            if (existing == null) {
                                app.database.bookmarkDao().add(
                                    com.aistudio.rafeeq.app.data.local.BookmarkEntity(
                                        page = page,
                                        surahNumber = QuranData.surahForPage(page)?.number,
                                        createdAtMillis = System.currentTimeMillis(),
                                    ),
                                )
                                bookmarksRefresh++
                            }
                        }
                    }) {
                        val marked = bookmarks.any { it.page == page }
                        Icon(
                            if (marked) Icons.Filled.Bookmark else Icons.Filled.BookmarkBorder,
                            contentDescription = "إشارة",
                            tint = RafeeqColors.Gold,
                        )
                    }
                }
                Spacer(modifier = Modifier.height(8.dp))
                when (val ps = pageState) {
                    is PageLoad.Loading -> EmptyState("جارٍ تحميل الصفحة…", "إن تأخر التحميل تحقق من الاتصال — الصفحات المحفوظة تعمل دون إنترنت")
                    is PageLoad.Error -> EmptyState("تعذّر تحميل الصفحة", ps.message)
                    is PageLoad.Ready -> {
                        AndroidView(
                            modifier = Modifier
                                .fillMaxWidth()
                                .weight(1f, fill = false),
                            factory = { ctx ->
                                WebView(ctx).apply {
                                    // this.settings: the local `settings`
                                    // (RafeeqSettings?) shadows WebView.settings
                                    // inside apply — unqualified `settings`
                                    // does not compile (fix round 9).
                                    this.settings.builtInZoomControls = true
                                    this.settings.displayZoomControls = false
                                    this.settings.useWideViewPort = true
                                    this.settings.loadWithOverviewMode = true
                                    setBackgroundColor(0xFF050816.toInt())
                                    webViewClient = WebViewClient()
                                }
                            },
                            update = { webView ->
                                val path = ps.path
                                if (webView.url != "file://$path") {
                                    webView.loadUrl("file://$path")
                                }
                            },
                        )
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            RafeeqButton(
                                text = "السابقة",
                                onClick = { if (page > 1) { page--; pageInput = page.toString() } },
                                enabled = page > 1,
                                accent = false,
                            )
                            // F9 fix: the indicator takes the free space
                            // between the two buttons (weight) and ellipsises
                            // instead of squeezing them off-screen at 360dp.
                            Text(
                                text = "صفحة $page من 604 — ${QuranData.surahForPage(page)?.nameArabic ?: ""}",
                                fontSize = 14.sp,
                                color = RafeeqColors.TextSecondary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                textAlign = TextAlign.Center,
                                modifier = Modifier
                                    .weight(1f, fill = false)
                                    .padding(horizontal = 4.dp),
                            )
                            RafeeqButton(
                                text = "التالية",
                                onClick = { if (page < 604) { page++; pageInput = page.toString() } },
                                enabled = page < 604,
                                accent = false,
                            )
                        }
                        Spacer(modifier = Modifier.height(8.dp))
                        RafeeqButton(
                            // Honest label (F20): this fetches ayah 1 of
                            // the surah, not "this page".
                            text = "تفسير أول آية في هذه السورة (أونلاين)",
                            onClick = {
                                tafsirLoading = true
                                scope.launch {
                                    val surah = QuranData.surahForPage(page)
                                    val result = if (surah != null) {
                                        app.tafsirRepository.tafsirForAyah(surah.number, 1)
                                    } else null
                                    tafsirText = result?.getOrNull()?.text
                                        ?: "التفسير غير متاح دون إنترنت — التفسير في هذا الإصدار أونلاين فقط"
                                    tafsirLoading = false
                                }
                            },
                            accent = false,
                        )
                        if (tafsirLoading) {
                            Text(text = "جارٍ جلب التفسير…", fontSize = 14.sp, color = RafeeqColors.TextSecondary)
                        }
                        tafsirText?.let { text ->
                            Spacer(modifier = Modifier.height(8.dp))
                            RafeeqCard {
                                Text(text = "التفسير (أونلاين):", fontSize = 14.sp, color = RafeeqColors.Gold)
                                Spacer(modifier = Modifier.height(4.dp))
                                Text(
                                    text = text,
                                    fontSize = (settings?.quranFontSizeSp ?: 24f).sp,
                                    color = RafeeqColors.Text,
                                )
                            }
                        }
                    }
                }
            }
            "surahs" -> {
                OutlinedTextField(
                    value = search,
                    onValueChange = { search = it },
                    label = { Text("ابحث عن سورة…") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedTextColor = RafeeqColors.Text,
                        unfocusedTextColor = RafeeqColors.Text,
                        focusedBorderColor = RafeeqColors.Teal,
                        unfocusedBorderColor = RafeeqColors.Divider,
                    ),
                )
                Spacer(modifier = Modifier.height(8.dp))
                val list = remember(search) { QuranData.search(search) }
                val reciterId = settings?.reciterId ?: 112
                val reciter = Reciters.byId(reciterId)
                // Downloaded state per surah for the current reciter.
                val downloaded = remember(search, reciterId, downloadedRefresh) {
                    list.filter { app.surahDownloader.isDownloaded(reciterId, it.number) }
                        .map { it.number }.toSet()
                }
                LazyColumn(modifier = Modifier.fillMaxSize()) {
                    items(list) { surah ->
                        RafeeqCard(
                            onClick = { page = surah.startPage; pageInput = page.toString(); mode = "pages" },
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Column(modifier = Modifier.weight(1f, fill = false)) {
                                    InfoRow(
                                        title = "${surah.number}. ${surah.nameArabic}",
                                        subtitle = "${surah.ayahCount} آية — ${if (surah.isMakki) "مكية" else "مدنية"} — صفحات ${surah.startPage}–${surah.endPage}",
                                    )
                                    Text(
                                        text = if (surah.number in downloaded) {
                                            "القارئ: ${reciter?.name ?: "المنشاوي"} — منزّلة، تعمل دون إنترنت"
                                        } else {
                                            "القارئ: ${reciter?.name ?: "المنشاوي"} — اضغط للاستماع"
                                        },
                                        fontSize = 12.sp,
                                        color = RafeeqColors.TextSecondary,
                                    )
                                }
                                // Download (F7): SurahDownloader wired —
                                // a downloaded surah plays from the local
                                // file, offline.
                                if (surah.number in downloading) {
                                    CircularProgressIndicator(
                                        modifier = Modifier.padding(12.dp),
                                        color = RafeeqColors.Teal,
                                    )
                                } else if (surah.number in downloaded) {
                                    IconButton(onClick = { /* already downloaded */ }) {
                                        Icon(Icons.Filled.Check, contentDescription = "منزّلة", tint = RafeeqColors.Teal)
                                    }
                                } else {
                                    IconButton(onClick = {
                                        downloading = downloading + surah.number
                                        scope.launch {
                                            val result = app.surahDownloader.download(
                                                reciterId, surah.number,
                                                reciter?.server ?: Reciters.ALL.first().server,
                                            )
                                            downloading = downloading - surah.number
                                            if (result.isSuccess) downloadedRefresh++
                                        }
                                    }) {
                                        Icon(Icons.Filled.Download, contentDescription = "تنزيل للاستماع دون إنترنت", tint = RafeeqColors.Gold)
                                    }
                                }
                                IconButton(onClick = {
                                    val local = app.surahDownloader.localFile(reciterId, surah.number)
                                    val url = if (surah.number in downloaded && local.exists()) {
                                        local.absolutePath
                                    } else {
                                        Reciters.surahAudioUrl(reciter?.server ?: Reciters.ALL.first().server, surah.number)
                                    }
                                    playingSurah = surah.number
                                    playingName = surah.nameArabic
                                    isPaused = false
                                    app.startService(QuranAudioService.playIntent(app, url, surah.nameArabic))
                                }) {
                                    Icon(Icons.Filled.PlayArrow, contentDescription = "استمع", tint = RafeeqColors.Teal)
                                }
                            }
                        }
                        Spacer(modifier = Modifier.height(8.dp))
                    }
                }
            }
            "bookmarks" -> {
                if (bookmarks.isEmpty()) {
                    EmptyState("لا إشارات بعد", "اضغط أيقونة الإشارة في أي صفحة لحفظها هنا")
                } else {
                    LazyColumn(modifier = Modifier.fillMaxSize()) {
                        items(bookmarks) { mark ->
                            RafeeqCard(onClick = { page = mark.page; pageInput = page.toString(); mode = "pages" }) {
                                InfoRow(
                                    title = "صفحة ${mark.page}",
                                    subtitle = QuranData.surahForPage(mark.page)?.nameArabic,
                                )
                            }
                            Spacer(modifier = Modifier.height(8.dp))
                        }
                    }
                }
            }
        }
    }
}

private sealed interface PageLoad {
    data object Loading : PageLoad
    data class Ready(val path: String) : PageLoad
    data class Error(val message: String) : PageLoad
}
