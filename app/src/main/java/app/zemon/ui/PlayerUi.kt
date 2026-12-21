package app.zemon.ui

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.content.Intent
import android.content.pm.ActivityInfo
import android.media.AudioManager
import android.net.Uri
import android.view.WindowManager
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.toArgb
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.LockOpen
import androidx.compose.material.icons.rounded.NightsStay
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.VideoSettings
import androidx.compose.material.icons.rounded.ClosedCaption
import androidx.compose.material.icons.rounded.PictureInPictureAlt
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.LockOpen
import androidx.compose.material.icons.filled.PictureInPictureAlt
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.ClosedCaption
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.SkipNext
import androidx.compose.material.icons.filled.SkipPrevious
import androidx.compose.material.icons.filled.Speed
import androidx.compose.material.icons.filled.VideoSettings
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.foundation.focusable
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.MimeTypes
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.TrackSelectionOverride
import androidx.media3.common.Tracks
import androidx.media3.datasource.DefaultDataSource
import androidx.media3.datasource.DefaultHttpDataSource
import app.zemon.data.DownloadManager
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import androidx.media3.ui.PlayerView
import app.zemon.data.Store
import app.zemon.ext.ExtensionManager
import app.zemon.player.EpisodeLoader
import eu.kanade.tachiyomi.animesource.AnimeSource
import eu.kanade.tachiyomi.animesource.model.Hoster
import eu.kanade.tachiyomi.animesource.model.SAnime
import eu.kanade.tachiyomi.animesource.model.SEpisode
import eu.kanade.tachiyomi.animesource.model.Video
import eu.kanade.tachiyomi.network.NetworkHelper
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import uy.kohesive.injekt.Injekt
import uy.kohesive.injekt.api.get
import kotlin.math.abs

private fun Context.findActivity(): Activity? {
    var c: Context? = this
    while (c is ContextWrapper) {
        if (c is Activity) return c
        c = c.baseContext
    }
    return null
}

private fun fmt(ms: Long): String {
    val s = (ms / 1000).coerceAtLeast(0)
    val h = s / 3600
    val m = (s % 3600) / 60
    val sec = s % 60
    return if (h > 0) "%d:%02d:%02d".format(h, m, sec) else "%02d:%02d".format(m, sec)
}

/** Hosters (and the first hoster's videos) of the next episode, fetched while the current one finishes. */
object PreloadCache {
    val hosters = java.util.concurrent.ConcurrentHashMap<String, List<Hoster>>()
    val firstVideos = java.util.concurrent.ConcurrentHashMap<String, List<Video>>()
}

private data class ExtSub(val uri: Uri, val mime: String, val label: String)

@Composable
fun WatchScreen(
    manager: ExtensionManager,
    store: Store,
    sourceId: Long,
    anime: SAnime,
    episodes: List<SEpisode>,
    startIndex: Int,
    nav: Nav,
) {
    val ctx = LocalContext.current
    val view = LocalView.current
    val installed by manager.installed.collectAsState()
    val source = installed.flatMap { it.sources }.firstOrNull { it.id == sourceId }
    var index by remember { mutableIntStateOf(startIndex.coerceIn(0, (episodes.size - 1).coerceAtLeast(0))) }
    val autoplay by store.autoplay.collectAsState()
    val skipFiller by store.skipFiller.collectAsState()
    var pendingNext by remember { mutableStateOf<Int?>(null) }
    var secs by remember { mutableIntStateOf(5) }
    // The list is ordered oldest-first here, so "next" is index + 1 (skipping filler when asked).
    fun nextTarget(): Int? {
        var i = index + 1
        while (i < episodes.size) {
            if (!skipFiller || !episodes[i].fillermark) return i
            i++
        }
        return null
    }
    androidx.compose.runtime.LaunchedEffect(pendingNext) {
        val t = pendingNext ?: return@LaunchedEffect
        if (!autoplay) return@LaunchedEffect
        secs = 5
        while (secs > 0) { delay(1000); secs-- }
        index = t
        pendingNext = null
    }

    // Full screen landscape like a real player.
    DisposableEffect(Unit) {
        val activity = ctx.findActivity()
        val window = activity?.window
        val controller = window?.let { WindowCompat.getInsetsController(it, view) }
        activity?.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE
        controller?.systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
        controller?.hide(WindowInsetsCompat.Type.systemBars())
        window?.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        onDispose {
            controller?.show(WindowInsetsCompat.Type.systemBars())
            window?.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
            window?.attributes = window?.attributes?.also { it.screenBrightness = WindowManager.LayoutParams.BRIGHTNESS_OVERRIDE_NONE }
            activity?.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
        }
    }

    DisposableEffect(Unit) {
        PlayerState.active = true
        onDispose {
            PlayerState.active = false; PlayerState.inPip = false
            runCatching { Injekt.get<app.zemon.data.DownloadManager>().deleteWatched() }
            runCatching { app.zemon.ContinueWidget.refresh(ctx) }
        }
    }

    androidx.compose.runtime.CompositionLocalProvider(
        androidx.compose.ui.platform.LocalLayoutDirection provides androidx.compose.ui.unit.LayoutDirection.Ltr,
    ) {
    Box(Modifier.fillMaxSize().background(Color.Black)) {
        if (source == null || episodes.isEmpty()) {
            ErrorText("Source or episodes not available")
        } else {
            androidx.compose.runtime.key(index) {
                EpisodePlayer(
                    source = source,
                    store = store,
                    anime = anime,
                    episode = episodes[index],
                    hasPrev = index > 0,
                    hasNext = index < episodes.size - 1,
                    nextEpisode = episodes.getOrNull(index + 1),
                    onPrev = { index-- },
                    onNext = { index++ },
                    onEnded = {
                        val t = nextTarget()
                        if (t == null) nav.pop() else pendingNext = t
                    },
                    onBack = nav.pop,
                )
            }
            pendingNext?.let { t ->
                androidx.compose.foundation.layout.Column(
                    Modifier.align(Alignment.BottomEnd).padding(24.dp)
                        .background(Color(0xCC000000), androidx.compose.foundation.shape.RoundedCornerShape(16.dp))
                        .padding(16.dp),
                ) {
                    Text("Next episode", color = Color.White.copy(alpha = 0.7f))
                    Text(episodes[t].name, color = Color.White, maxLines = 2)
                    if (autoplay) Text("Playing in $secs", color = Color.White.copy(alpha = 0.7f), modifier = Modifier.padding(top = 4.dp))
                    Row(Modifier.padding(top = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        androidx.compose.material3.OutlinedButton(onClick = { pendingNext = null }) { Text("Cancel", color = Color.White) }
                        androidx.compose.material3.Button(onClick = { index = t; pendingNext = null }) { Text("Play now") }
                    }
                }
            }
        }
    }
    }
}

@Composable
private fun EpisodePlayer(
    source: AnimeSource,
    store: Store,
    anime: SAnime,
    episode: SEpisode,
    hasPrev: Boolean,
    hasNext: Boolean,
    nextEpisode: SEpisode?,
    onPrev: () -> Unit,
    onNext: () -> Unit,
    onEnded: () -> Unit,
    onBack: () -> Unit,
) {
    val ctx = LocalContext.current
    val activity = remember { ctx.findActivity() }
    val network = remember { Injekt.get<NetworkHelper>() }
    val scope = rememberCoroutineScope()

    // ---------- resolving hosters / videos (Aniyomi's EpisodeLoader) ----------
    var hosters by remember { mutableStateOf<List<Hoster>?>(null) }
    var loadError by remember { mutableStateOf<String?>(null) }
    val videosByHoster = remember { mutableStateMapOf<Int, List<Video>>() }
    val hosterErrors = remember { mutableStateMapOf<Int, String>() }
    var pending by remember { mutableIntStateOf(0) }
    val downloads = remember { Injekt.get<DownloadManager>() }
    val localFile = remember { downloads.localFile(source.id, episode.url) }
    var current by remember {
        mutableStateOf<Video?>(
            localFile?.let { Video(videoUrl = Uri.fromFile(it).toString(), videoTitle = "Offline") },
        )
    }
    var currentLabel by remember { mutableStateOf(if (localFile != null) "Downloaded" else "") }
    val saved = remember { store.progress(source.id, anime.url, episode.url) }
    var resumeMs by remember { mutableLongStateOf(if (saved != null && !saved.finished) saved.positionMs else 0L) }
    var playerRef by remember { mutableStateOf<ExoPlayer?>(null) }
    val gate = remember { Semaphore(3) }

    fun selectVideo(v: Video, label: String) {
        playerRef?.let { resumeMs = it.currentPosition }
        current = v
        currentLabel = label
    }

    suspend fun loadHoster(i: Int, h: Hoster) {
        pending++
        hosterErrors.remove(i)
        try {
            val cached = if (i == 0) PreloadCache.firstVideos.remove("${source.id}|${episode.url}") else null
            val vids = cached ?: gate.withPermit { withContext(Dispatchers.IO) { EpisodeLoader.getVideos(source, h) } }
            videosByHoster[i] = vids
            if (current == null && vids.isNotEmpty()) {
                val v = vids.firstOrNull { it.preferred } ?: vids.first()
                selectVideo(v, "${h.hosterName.ifBlank { "Hoster ${i + 1}" }} · ${v.videoTitle}")
            }
        } catch (e: Throwable) {
            if (e is kotlinx.coroutines.CancellationException) throw e
            app.zemon.data.logError(source.name, "hoster ${h.hosterName}", e)
            hosterErrors[i] = e.readable()
        } finally {
            pending--
        }
    }

    LaunchedEffect(Unit) {
        if (localFile != null) return@LaunchedEffect
        try {
            val hs = PreloadCache.hosters.remove("${source.id}|${episode.url}")
                ?: withContext(Dispatchers.IO) { EpisodeLoader.getHosters(episode, source) }
            hosters = hs
            hs.forEachIndexed { i, h -> if (!h.lazy) launch { loadHoster(i, h) } }
        } catch (e: Throwable) {
            if (e is kotlinx.coroutines.CancellationException) throw e
            app.zemon.data.logError(source.name, "episode load", e)
            loadError = e.readable()
        }
    }

    // ---------- the player ----------
    val extSubs = remember { mutableStateListOf<ExtSub>() }
    // Playback engine: ExoPlayer by default, libmpv (the engine Aniyomi uses) as setting or automatic fallback.
    val engine by store.engine.collectAsState()
    val forcedMpv = remember { mutableStateListOf<String>() }
    var mpvOpenFor by remember { mutableStateOf<String?>(null) }
    fun wantsMpv(v: Video?) = v != null && localFile == null && (engine == "mpv" || v.videoUrl in forcedMpv)
    // Many extensions return HLS/DASH URLs without a .m3u8/.mpd extension: look at what the server sends.
    var sniffedMime by remember(current) { mutableStateOf<String?>(null) }
    var sniffDone by remember(current) { mutableStateOf(false) }
    LaunchedEffect(current) {
        val v = current
        if (v != null) {
            sniffedMime = sniffMime(network, v)
            sniffDone = true
        }
    }
    val built = remember(current, extSubs.size, sniffDone, engine, forcedMpv.size) {
        if (wantsMpv(current) || !sniffDone) null else current?.let { v -> runCatching { buildPlayer(ctx, network, v, resumeMs, extSubs.toList(), sniffedMime) } }
    }
    val player = built?.getOrNull()
    val buildError = built?.exceptionOrNull()?.readable()
    var playing by remember(player) { mutableStateOf(false) }
    var buffering by remember(player) { mutableStateOf(true) }
    var playerError by remember(player) { mutableStateOf<String?>(null) }
    var tracks by remember(player) { mutableStateOf<Tracks?>(null) }
    var speed by remember { mutableFloatStateOf(1f) }
    var position by remember(player) { mutableLongStateOf(0L) }
    var duration by remember(player) { mutableLongStateOf(0L) }
    var ended by remember(player) { mutableStateOf(false) }
    var firstFrame by remember(player) { mutableStateOf(false) }

    val lifecycleOwner = androidx.lifecycle.compose.LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner, player) {
        val obs = androidx.lifecycle.LifecycleEventObserver { _, ev ->
            if (ev == androidx.lifecycle.Lifecycle.Event.ON_STOP) player?.pause()
        }
        lifecycleOwner.lifecycle.addObserver(obs)
        onDispose { lifecycleOwner.lifecycle.removeObserver(obs) }
    }

    DisposableEffect(player) {
        playerRef = player
        val l = object : Player.Listener {
            override fun onIsPlayingChanged(isPlaying: Boolean) { playing = isPlaying }
            override fun onPlaybackStateChanged(state: Int) {
                buffering = state == Player.STATE_BUFFERING
                if (state == Player.STATE_ENDED) ended = true
            }
            override fun onTracksChanged(t: Tracks) { tracks = t }
            override fun onRenderedFirstFrame() { firstFrame = true }
            override fun onPlayerError(error: PlaybackException) {
                playerError = "${error.errorCodeName}: ${error.cause?.message ?: error.message}"
            }
        }
        player?.addListener(l)
        player?.setPlaybackSpeed(speed)
        onDispose {
            player?.let {
                store.saveProgress(source.id, anime, episode, it.currentPosition, it.duration.coerceAtLeast(0))
                it.removeListener(l)
                it.release()
            }
        }
    }

    LaunchedEffect(player) {
        var tick = 0
        while (player != null) {
            position = player.currentPosition
            duration = player.duration.takeIf { it > 0 } ?: 0L
            if (++tick % 10 == 0 && duration > 0) {
                store.saveProgress(source.id, anime, episode, position, duration)
            }
            delay(500)
        }
    }

    var sleepEnd by remember { mutableStateOf(false) }
    LaunchedEffect(ended) {
        if (ended) {
            store.saveProgress(source.id, anime, episode, duration, duration)
            if (sleepEnd) { sleepEnd = false } else if (hasNext) onEnded()
        }
    }

    // ---------- UI state ----------
    var controls by remember { mutableStateOf(true) }
    var touchTick by remember { mutableIntStateOf(0) }
    var hud by remember { mutableStateOf<String?>(null) }
    var hudTick by remember { mutableIntStateOf(0) }
    var showSources by remember { mutableStateOf(false) }
    var showSpeed by remember { mutableStateOf(false) }
    var showSubs by remember { mutableStateOf(false) }
    var dragging by remember { mutableStateOf(false) }
    var dragPos by remember { mutableFloatStateOf(0f) }
    var locked by remember { mutableStateOf(false) }
    var resizeIdx by remember { mutableIntStateOf(0) }
    var subScale by remember { mutableFloatStateOf(1f) }
    var moreMenu by remember { mutableStateOf(false) }
    var showSleep by remember { mutableStateOf(false) }
    var showInfo by remember { mutableStateOf(false) }
    val failedVideos = remember { mutableStateListOf<String>() }
    var sleepAt by remember { mutableLongStateOf(0L) }
    val resizeModes = remember {
        listOf(
            androidx.media3.ui.AspectRatioFrameLayout.RESIZE_MODE_FIT,
            androidx.media3.ui.AspectRatioFrameLayout.RESIZE_MODE_ZOOM,
            androidx.media3.ui.AspectRatioFrameLayout.RESIZE_MODE_FILL,
        )
    }
    val subPicker = androidx.activity.compose.rememberLauncherForActivityResult(
        androidx.activity.result.contract.ActivityResultContracts.OpenDocument(),
    ) { uri: Uri? ->
        if (uri != null) {
            val name = runCatching {
                ctx.contentResolver.query(uri, null, null, null, null)?.use { c ->
                    val idx = c.getColumnIndex(android.provider.OpenableColumns.DISPLAY_NAME)
                    if (c.moveToFirst() && idx >= 0) c.getString(idx) else null
                }
            }.getOrNull() ?: uri.lastPathSegment.orEmpty()
            val mime = when {
                name.endsWith(".srt", true) -> MimeTypes.APPLICATION_SUBRIP
                name.endsWith(".ass", true) || name.endsWith(".ssa", true) -> MimeTypes.TEXT_SSA
                else -> MimeTypes.TEXT_VTT
            }
            playerRef?.let { resumeMs = it.currentPosition }
            extSubs.add(ExtSub(uri, mime, name))
        }
    }

    // sleep timer
    LaunchedEffect(sleepAt) {
        if (sleepAt > 0) {
            delay((sleepAt - System.currentTimeMillis()).coerceAtLeast(0))
            player?.pause()
            sleepAt = 0
            hud = "Sleep timer: paused"; hudTick++
        }
    }

    val mpvLauncher = androidx.activity.compose.rememberLauncherForActivityResult(
        androidx.activity.result.contract.ActivityResultContracts.StartActivityForResult(),
    ) { res ->
        mpvOpenFor = null
        val d = res.data
        val pos = d?.getLongExtra(app.zemon.player.MpvPlayerActivity.RESULT_POSITION_MS, 0L) ?: 0L
        val dur = d?.getLongExtra(app.zemon.player.MpvPlayerActivity.RESULT_DURATION_MS, 0L) ?: 0L
        val err = d?.getStringExtra(app.zemon.player.MpvPlayerActivity.RESULT_ERROR)
        val finished = d?.getBooleanExtra(app.zemon.player.MpvPlayerActivity.RESULT_ENDED, false) == true
        if (dur > 0) store.saveProgress(source.id, anime, episode, if (finished) dur else pos, dur)
        when {
            finished -> if (hasNext) onEnded() else onBack()
            err != null -> {
                app.zemon.data.logError(source.name, "mpv", IllegalStateException(err))
                playerError = "mpv: $err"
            }
            else -> onBack()
        }
    }
    val uiLang = LocalLang.current
    val accentArgb = MaterialTheme.colorScheme.primary.toArgb()
    LaunchedEffect(current, engine, forcedMpv.size) {
        val v = current
        if (v != null && wantsMpv(v) && mpvOpenFor != v.videoUrl) {
            mpvOpenFor = v.videoUrl
            val h = v.headers ?: (source as? eu.kanade.tachiyomi.animesource.online.AnimeHttpSource)?.headers
            val flat = h?.names()?.flatMap { listOf(it, h[it].orEmpty()) }.orEmpty().toMutableList()
            if (flat.none { it.equals("User-Agent", true) }) { flat += "User-Agent"; flat += network.defaultUserAgentProvider() }
            mpvLauncher.launch(
                Intent(ctx, app.zemon.player.MpvPlayerActivity::class.java)
                    .addFlags(Intent.FLAG_ACTIVITY_NO_USER_ACTION)
                    .putExtra(app.zemon.player.MpvPlayerActivity.EXTRA_URL, v.videoUrl)
                    .putExtra(app.zemon.player.MpvPlayerActivity.EXTRA_TITLE, anime.title + " · " + episode.name)
                    .putExtra(app.zemon.player.MpvPlayerActivity.EXTRA_START_MS, resumeMs)
                    .putExtra(app.zemon.player.MpvPlayerActivity.EXTRA_HEADERS, flat.toTypedArray())
                    .putExtra(app.zemon.player.MpvPlayerActivity.EXTRA_SUBS, v.subtitleTracks.flatMap { listOf(it.url, it.lang) }.toTypedArray())
                    .putExtra(app.zemon.player.MpvPlayerActivity.EXTRA_ACCENT, accentArgb)
                    .putExtra(app.zemon.player.MpvPlayerActivity.EXTRA_LANG, uiLang),
            )
        }
    }

    fun trackSummary(): String {
        val t = tracks ?: return "no track info"
        return t.groups.filter { it.type == C.TRACK_TYPE_VIDEO || it.type == C.TRACK_TYPE_AUDIO }.joinToString("\n") { g ->
            val f = g.getTrackFormat(0)
            val kind = if (g.type == C.TRACK_TYPE_VIDEO) "video" else "audio"
            "$kind: ${f.sampleMimeType} ${f.codecs.orEmpty()} " +
                (if (f.width > 0) "${f.width}x${f.height} " else "") +
                if (g.isSupported) "(supported)" else "(NOT supported by this device)"
        }.ifBlank { "no audio/video tracks found" }
    }

    // Playing but nothing is drawn: the clock runs while every track is undecodable (black + silent).
    LaunchedEffect(player, playing) {
        if (player != null && playing && !firstFrame) {
            delay(7000)
            if (!firstFrame && player.isPlaying && playerError == null) {
                playerError = "No picture or sound after 7 s.\n" + trackSummary() + "\n" + current?.let { probe(network, it) }.orEmpty()
            }
        }
    }

    // On a failure, move on to the next untried video automatically.
    LaunchedEffect(playerError) {
        if (playerError == null) return@LaunchedEffect
        current?.let { if (it.videoUrl !in failedVideos) failedVideos.add(it.videoUrl) }
        val cur = current
        if (engine == "auto" && localFile == null && cur != null && cur.videoUrl !in forcedMpv) {
            delay(800)
            playerRef?.let { resumeMs = it.currentPosition }
            playerError = null
            forcedMpv.add(cur.videoUrl)
            return@LaunchedEffect
        }
        val alt = videosByHoster.values.flatten().firstOrNull { it.videoUrl !in failedVideos }
        if (alt != null && localFile == null) {
            hud = "Trying another source…"; hudTick++
            delay(1200)
            playerError = null
            selectVideo(alt, "Auto · ${alt.videoTitle}")
        } else if (alt == null && localFile == null) {
            // Every loaded video failed: load hosters that were not opened yet and try those.
            val hs = hosters
            if (hs != null) {
                for (i in hs.indices) {
                    if (videosByHoster.containsKey(i) || hosterErrors.containsKey(i)) continue
                    hud = "Trying another source…"; hudTick++
                    loadHoster(i, hs[i])
                    val v = videosByHoster[i]?.firstOrNull { it.videoUrl !in failedVideos }
                    if (v != null) {
                        playerError = null
                        selectVideo(v, "Auto · ${v.videoTitle}")
                        break
                    }
                }
            }
        }
    }

    // warm up the next episode once this one is almost over
    var preloaded by remember(player) { mutableStateOf(false) }
    LaunchedEffect(position, duration) {
        val next = nextEpisode
        if (!preloaded && next != null && duration > 0 && position > duration * 0.85 && localFile == null) {
            preloaded = true
            if (downloads.localFile(source.id, next.url) == null) {
                runCatching {
                    withContext(Dispatchers.IO) {
                        val key = "${source.id}|${next.url}"
                        val hs = EpisodeLoader.getHosters(next, source)
                        PreloadCache.hosters[key] = hs
                        hs.firstOrNull()?.takeIf { !it.lazy }?.let { PreloadCache.firstVideos[key] = EpisodeLoader.getVideos(source, it) }
                    }
                }
            }
        }
    }

    LaunchedEffect(controls, touchTick, playing, dragging) {
        if (controls && playing && !dragging) {
            delay(3500)
            controls = false
        }
    }
    LaunchedEffect(hudTick) {
        if (hud != null) {
            delay(900)
            hud = null
        }
    }
    fun showHud(text: String) { hud = text; hudTick++ }

    val audio = remember { ctx.getSystemService(Context.AUDIO_SERVICE) as AudioManager }
    val maxVol = remember { audio.getStreamMaxVolume(AudioManager.STREAM_MUSIC) }
    var volF by remember { mutableFloatStateOf(audio.getStreamVolume(AudioManager.STREAM_MUSIC).toFloat()) }
    var bright by remember {
        mutableFloatStateOf(
            activity?.window?.attributes?.screenBrightness?.takeIf { it >= 0 } ?: 0.5f,
        )
    }

    val keyFocus = remember { androidx.compose.ui.focus.FocusRequester() }
    LaunchedEffect(Unit) { runCatching { keyFocus.requestFocus() } }
    Box(
        Modifier
            .fillMaxSize()
            .background(Color.Black)
            .focusRequester(keyFocus)
            .focusable()
            .onPreviewKeyEvent { ev ->
                // remote / keyboard control while the on-screen controls are hidden
                if (ev.type != KeyEventType.KeyDown || locked) return@onPreviewKeyEvent false
                val p = player ?: return@onPreviewKeyEvent false
                when (ev.key) {
                    Key.MediaPlayPause, Key.Spacebar -> { if (p.isPlaying) p.pause() else p.play(); true }
                    Key.DirectionCenter, Key.Enter -> if (!controls) {
                        if (p.isPlaying) p.pause() else p.play()
                        controls = true; touchTick++; true
                    } else false
                    Key.DirectionLeft -> if (!controls) { p.seekTo((p.currentPosition - 10_000).coerceAtLeast(0)); showHud("−10s"); true } else false
                    Key.DirectionRight -> if (!controls) { p.seekTo(p.currentPosition + 10_000); showHud("+10s"); true } else false
                    Key.DirectionUp, Key.DirectionDown -> if (!controls) { controls = true; touchTick++; true } else false
                    else -> false
                }
            },
    ) {
        AndroidView(
            factory = {
                PlayerView(it).apply {
                    useController = false
                    setShowBuffering(PlayerView.SHOW_BUFFERING_NEVER)
                    resizeMode = androidx.media3.ui.AspectRatioFrameLayout.RESIZE_MODE_FIT
                    setBackgroundColor(android.graphics.Color.BLACK)
                }
            },
            update = {
                it.player = player
                it.resizeMode = resizeModes[resizeIdx]
                it.subtitleView?.setFractionalTextSize(androidx.media3.ui.SubtitleView.DEFAULT_TEXT_SIZE_FRACTION * subScale)
            },
            modifier = Modifier.fillMaxSize(),
        )

        val night by store.nightLevel.collectAsState()
        if (night > 0) Box(Modifier.fillMaxSize().background(Color(0xFFFF9800).copy(alpha = nightAlpha(night))))

        // gestures layer
        Box(
            Modifier
                .fillMaxSize()
                .pointerInput(player, locked) {
                    if (locked) {
                        detectTapGestures(onTap = { controls = !controls; touchTick++ })
                        return@pointerInput
                    }
                    var held = false
                    detectTapGestures(
                        onPress = {
                            tryAwaitRelease()
                            if (held) { held = false; player?.setPlaybackSpeed(speed); hud = null }
                        },
                        onLongPress = {
                            val p = player
                            if (p != null && p.isPlaying) { held = true; p.setPlaybackSpeed(2f); showHud("2x") }
                        },
                        onTap = { controls = !controls; touchTick++ },
                        onDoubleTap = { off ->
                            val p = player ?: return@detectTapGestures
                            val w = size.width
                            when {
                                off.x < w / 3f -> { p.seekTo((p.currentPosition - 10_000).coerceAtLeast(0)); showHud("−10s") }
                                off.x > 2f * w / 3f -> { p.seekTo(p.currentPosition + 10_000); showHud("+10s") }
                                else -> { if (p.isPlaying) p.pause() else p.play() }
                            }
                        },
                    )
                }
                .pointerInput(locked) {
                    if (locked) return@pointerInput
                    var right = false
                    detectVerticalDragGestures(
                        onDragStart = { right = it.x > size.width / 2f },
                        onVerticalDrag = { _, dy ->
                            val delta = -dy / size.height * 1.3f
                            if (right) {
                                volF = (volF + delta * maxVol).coerceIn(0f, maxVol.toFloat())
                                audio.setStreamVolume(AudioManager.STREAM_MUSIC, volF.toInt(), 0)
                                showHud("Volume ${(volF / maxVol * 100).toInt()}%")
                            } else {
                                bright = (bright + delta).coerceIn(0.02f, 1f)
                                activity?.window?.let { w ->
                                    val lp = w.attributes
                                    lp.screenBrightness = bright
                                    w.attributes = lp
                                }
                                showHud("Brightness ${(bright * 100).toInt()}%")
                            }
                        },
                    )
                }
                .pointerInput(player, locked) {
                    if (locked) return@pointerInput
                    var acc = 0f
                    detectHorizontalDragGestures(
                        onDragStart = { acc = 0f },
                        onHorizontalDrag = { _, dx ->
                            acc += dx
                            val secs = (acc / size.width * 120f).toInt()
                            showHud((if (secs >= 0) "+" else "") + "${secs}s")
                        },
                        onDragEnd = {
                            val p = player
                            if (p != null) {
                                val secs = (acc / size.width * 120f).toInt()
                                p.seekTo((p.currentPosition + secs * 1000L).coerceIn(0, p.duration.coerceAtLeast(0)))
                            }
                        },
                    )
                },
        )

        // loading / error states
        val hsNow = hosters
        val allTried = hsNow != null && hsNow.indices.all {
            videosByHoster.containsKey(it) || hosterErrors.containsKey(it) || hsNow[it].lazy
        }
        val statusText: String? = when {
            loadError != null -> "Failed to load sources:\n$loadError"
            localFile == null && hsNow == null -> "Loading sources…"
            current == null && !allTried -> "Loading videos…"
            current == null -> buildString {
                append("No playable video found. Open the sources menu (top right) to pick a hoster.")
                hosterErrors.values.firstOrNull()?.let { append("\n").append(it) }
            }
            buildError != null -> "Could not start the player:\n$buildError"
            playerError != null -> "Playback error:\n$playerError\nOpen the sources menu to try another one."
            else -> null
        }
        if (statusText != null) {
            Column(Modifier.align(Alignment.Center).padding(24.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                if (loadError == null && playerError == null && buildError == null && localFile == null && (hsNow == null || !allTried)) CircularProgressIndicator()
                Text(statusText, color = Color.White, style = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(top = 12.dp))
                if (playerError != null || buildError != null) {
                    androidx.compose.material3.Button(
                        onClick = { current?.let { forcedMpv.add(it.videoUrl) }; playerError = null },
                        modifier = Modifier.padding(top = 8.dp),
                    ) { Text("Play with mpv") }
                    androidx.compose.material3.Button(
                        onClick = { current?.let { openExternal(ctx, it) } },
                        modifier = Modifier.padding(top = 8.dp),
                    ) { Text("Play in external player") }
                }
            }
        } else if (buffering) {
            CircularProgressIndicator(Modifier.align(Alignment.Center))
        }

        hud?.let {
            Text(
                it, color = Color.White, fontWeight = FontWeight.Medium,
                style = MaterialTheme.typography.bodyMedium,
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .padding(top = 24.dp)
                    .clip(RoundedCornerShape(50))
                    .background(Color(0x99000000))
                    .padding(horizontal = 18.dp, vertical = 8.dp),
            )
        }

        // skip intro / outro button from the video's timestamps
        val posSec = position / 1000.0
        val skip = current?.timestamps?.firstOrNull { posSec >= it.start && posSec < it.end - 1 }
        if (skip != null) {
            Text(
                "Skip ${skip.name.ifBlank { "intro" }}",
                color = Color.Black, fontWeight = FontWeight.SemiBold,
                style = MaterialTheme.typography.labelLarge,
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .padding(end = 24.dp, bottom = if (controls) 120.dp else 28.dp)
                    .clip(RoundedCornerShape(50))
                    .background(Color.White.copy(alpha = 0.92f))
                    .clickable { player?.seekTo((skip.end * 1000).toLong()) }
                    .padding(horizontal = 18.dp, vertical = 9.dp),
            )
        }

        // unlock button while the screen is locked
        AnimatedVisibility(visible = locked && controls && !PlayerState.inPip, enter = fadeIn(), exit = fadeOut()) {
            Box(Modifier.fillMaxSize()) {
                PlayerIconButton(
                    Icons.Rounded.LockOpen,
                    modifier = Modifier.align(Alignment.CenterStart).padding(start = 28.dp).background(Color(0x66000000), androidx.compose.foundation.shape.CircleShape),
                    size = 52.dp, iconSize = 26.dp,
                ) { locked = false; touchTick++ }
            }
        }

        // controls
        AnimatedVisibility(
            visible = (controls || statusText != null) && !PlayerState.inPip && !locked,
            enter = fadeIn(androidx.compose.animation.core.tween(180)),
            exit = fadeOut(androidx.compose.animation.core.tween(180)),
        ) {
            PlayerControls(
                title = anime.title,
                subtitle = episode.name + if (currentLabel.isNotBlank()) "  ·  $currentLabel" else "",
                playing = playing,
                loading = buffering && statusText == null,
                positionMs = position,
                durationMs = duration,
                bufferedMs = player?.bufferedPosition ?: 0L,
                speedLabel = "${if (speed % 1f == 0f) speed.toInt().toString() else speed.toString()}x",
                hasPrev = hasPrev,
                hasNext = hasNext,
                onBack = onBack,
                onPlayPause = { player?.let { if (it.isPlaying) it.pause() else it.play() }; touchTick++ },
                onPrev = onPrev,
                onNext = onNext,
                onSeekTo = { player?.seekTo(it) },
                onSeekBy = { d -> player?.seekTo((position + d).coerceIn(0L, duration.coerceAtLeast(0L))) },
                onSpeed = { showSpeed = true; touchTick++ },
                onSkip = { player?.seekTo((position + 85_000L).coerceIn(0L, duration.coerceAtLeast(0L))); touchTick++ },
                onAspect = {
                    resizeIdx = (resizeIdx + 1) % resizeModes.size
                    showHud(listOf("Fit", "Zoom", "Stretch")[resizeIdx])
                    touchTick++
                },
                onLock = { locked = true; controls = false },
                onInteract = { touchTick++ },
                topActions = {
                    PlayerIconButton(Icons.Rounded.NightsStay) {
                        val n = (night + 1) % 4
                        store.setNightLevel(n)
                        showHud("Night filter: " + listOf("Off", "Low", "Medium", "High")[n])
                    }
                    PlayerIconButton(Icons.Rounded.PictureInPictureAlt) { PlayerState.enterPip?.invoke() }
                    PlayerIconButton(Icons.Rounded.ClosedCaption) { showSubs = true; touchTick++ }
                    PlayerIconButton(Icons.Rounded.VideoSettings) { showSources = true; touchTick++ }
                    Box {
                        PlayerIconButton(Icons.Rounded.MoreVert) { moreMenu = true; touchTick++ }
                        androidx.compose.material3.DropdownMenu(expanded = moreMenu, onDismissRequest = { moreMenu = false }) {
                            androidx.compose.material3.DropdownMenuItem(
                                text = { Text("Sleep timer") },
                                onClick = { moreMenu = false; showSleep = true },
                            )
                            androidx.compose.material3.DropdownMenuItem(
                                text = { Text("Playback info") },
                                onClick = { moreMenu = false; showInfo = true },
                            )
                        }
                    }
                },
            )
        }
    }

    // ---------- dialogs ----------
    if (showSpeed) {
        AlertDialog(
            onDismissRequest = { showSpeed = false },
            confirmButton = { TextButton(onClick = { showSpeed = false }) { Text("Close") } },
            title = { Text("Playback speed") },
            text = {
                Column {
                    listOf(0.5f, 0.75f, 1f, 1.25f, 1.5f, 2f).forEach { s ->
                        ListItem(
                            colors = ListItemDefaults.colors(containerColor = Color.Transparent),
                            headlineContent = {
                                Text("${s}x", color = if (s == speed) MaterialTheme.colorScheme.primary else Color.Unspecified)
                            },
                            modifier = Modifier.clickable { speed = s; player?.setPlaybackSpeed(s); showSpeed = false },
                        )
                    }
                }
            },
        )
    }

    if (showInfo) {
        AlertDialog(
            onDismissRequest = { showInfo = false },
            confirmButton = { TextButton(onClick = { showInfo = false }) { Text("Close") } },
            dismissButton = { TextButton(onClick = { current?.let { openExternal(ctx, it) } }) { Text("Play in external player") } },
            title = { Text("Playback info") },
            text = {
                androidx.compose.material3.Text(
                    "URL: ${current?.videoUrl.orEmpty().take(160)}\n\n" + trackSummary(),
                    style = MaterialTheme.typography.bodySmall,
                )
            },
        )
    }

    if (showSleep) {
        AlertDialog(
            onDismissRequest = { showSleep = false },
            confirmButton = { TextButton(onClick = { showSleep = false }) { Text("Close") } },
            title = { Text("Sleep timer") },
            text = {
                Column {
                    listOf(0 to "Off", 15 to "15 min", 30 to "30 min", 45 to "45 min", 60 to "60 min", -1 to "End of episode").forEach { (m, label) ->
                        ListItem(
                            colors = ListItemDefaults.colors(containerColor = Color.Transparent),
                            headlineContent = { Text(label) },
                            modifier = Modifier.clickable {
                                sleepAt = if (m > 0) System.currentTimeMillis() + m * 60_000L else 0L
                                sleepEnd = m < 0
                                showSleep = false
                            },
                        )
                    }
                }
            },
        )
    }

    if (showSubs) {
        val textGroups = tracks?.groups.orEmpty().filter { it.type == C.TRACK_TYPE_TEXT }
        AlertDialog(
            onDismissRequest = { showSubs = false },
            confirmButton = { TextButton(onClick = { showSubs = false }) { Text("Close") } },
            title = { Text("Subtitles") },
            text = {
                LazyColumn {
                    item {
                        ListItem(
                            colors = ListItemDefaults.colors(containerColor = Color.Transparent),
                            headlineContent = { Text("Add subtitle file (SRT / VTT / ASS)") },
                            modifier = Modifier.clickable { showSubs = false; subPicker.launch(arrayOf("*/*")) },
                        )
                    }
                    item {
                        Row(
                            Modifier.fillMaxWidth().padding(horizontal = 16.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                        ) {
                            Text("Subtitle size ${(subScale * 100).toInt()}%")
                            Row {
                                TextButton(onClick = { subScale = (subScale - 0.15f).coerceAtLeast(0.5f) }) { Text("−") }
                                TextButton(onClick = { subScale = (subScale + 0.15f).coerceAtMost(2.5f) }) { Text("+") }
                            }
                        }
                    }
                    item {
                        ListItem(
                            colors = ListItemDefaults.colors(containerColor = Color.Transparent),
                            headlineContent = { Text("Off") },
                            modifier = Modifier.clickable {
                                player?.let {
                                    it.trackSelectionParameters = it.trackSelectionParameters.buildUpon()
                                        .setTrackTypeDisabled(C.TRACK_TYPE_TEXT, true).build()
                                }
                                showSubs = false
                            },
                        )
                    }
                    items(textGroups.size) { gi ->
                        val g = textGroups[gi]
                        val f = g.getTrackFormat(0)
                        ListItem(
                            colors = ListItemDefaults.colors(containerColor = Color.Transparent),
                            headlineContent = {
                                Text(
                                    f.label ?: f.language ?: "Track ${gi + 1}",
                                    color = if (g.isSelected) MaterialTheme.colorScheme.primary else Color.Unspecified,
                                )
                            },
                            modifier = Modifier.clickable {
                                player?.let {
                                    it.trackSelectionParameters = it.trackSelectionParameters.buildUpon()
                                        .setTrackTypeDisabled(C.TRACK_TYPE_TEXT, false)
                                        .setOverrideForType(TrackSelectionOverride(g.mediaTrackGroup, 0))
                                        .build()
                                }
                                showSubs = false
                            },
                        )
                    }
                    if (textGroups.isEmpty()) item { Text("No subtitle tracks in this video.", modifier = Modifier.padding(8.dp)) }
                }
            },
        )
    }

    if (showSources) {
        val hs = hosters.orEmpty()
        AlertDialog(
            onDismissRequest = { showSources = false },
            confirmButton = { TextButton(onClick = { showSources = false }) { Text("Close") } },
            title = { Text("Sources & quality") },
            text = {
                LazyColumn {
                    hs.forEachIndexed { i, h ->
                        val name = h.hosterName.ifBlank { "Hoster ${i + 1}" }
                        item(key = "h$i") {
                            ListItem(
                                colors = ListItemDefaults.colors(containerColor = Color.Transparent),
                                headlineContent = { Text(name, color = MaterialTheme.colorScheme.primary) },
                                supportingContent = {
                                    Text(
                                        hosterErrors[i] ?: if (videosByHoster[i] != null) "${videosByHoster[i]!!.size} videos" else "tap to load",
                                        maxLines = 2,
                                    )
                                },
                                modifier = Modifier.clickable { if (videosByHoster[i] == null) scope.launch { loadHoster(i, h) } },
                            )
                        }
                        videosByHoster[i]?.let { vids ->
                            items(vids.size, key = { "v$i-$it" }) { vi ->
                                val v = vids[vi]
                                ListItem(
                                    colors = ListItemDefaults.colors(containerColor = Color.Transparent),
                                    headlineContent = {
                                        Text(
                                            v.videoTitle.ifBlank { v.videoUrl },
                                            maxLines = 1,
                                            color = if (v == current) MaterialTheme.colorScheme.primary else Color.Unspecified,
                                        )
                                    },
                                    modifier = Modifier.padding(start = 16.dp).clickable {
                                        playerError = null
                                        selectVideo(v, "$name · ${v.videoTitle}")
                                        showSources = false
                                    },
                                )
                            }
                        }
                    }
                    if (hs.isEmpty()) item { Text("No sources yet.", modifier = Modifier.padding(8.dp)) }
                }
            },
        )
    }
}

private fun buildPlayer(ctx: Context, network: NetworkHelper, video: Video, startMs: Long, extra: List<ExtSub>, sniffed: String?): ExoPlayer {
    val headerMap = video.headers?.let { h -> h.names().associateWith { n -> h[n].orEmpty() } }.orEmpty()
    val ua = headerMap.entries.firstOrNull { it.key.equals("User-Agent", true) }?.value
        ?: network.defaultUserAgentProvider()
    // Plain HttpURLConnection data source: media3's OkHttp module is built for OkHttp 4, the app runs OkHttp 5.
    val http = DefaultHttpDataSource.Factory()
        .setAllowCrossProtocolRedirects(true)
        .setConnectTimeoutMs(20_000)
        .setReadTimeoutMs(30_000)
        .setUserAgent(ua)
        .setDefaultRequestProperties(headerMap.filterKeys { !it.equals("User-Agent", true) })
    val baseFactory = DefaultDataSource.Factory(ctx, http)
    // Some sites hide HLS/TS segments behind a fake image header (PNG/JPEG/GIF); skip it like ffmpeg/mpv do.
    val dataSource = androidx.media3.datasource.DataSource.Factory { JunkSkippingDataSource(baseFactory.createDataSource()) }
    val subs = video.subtitleTracks.map {
        val mime = when {
            it.url.contains(".srt", true) -> MimeTypes.APPLICATION_SUBRIP
            it.url.contains(".ass", true) || it.url.contains(".ssa", true) -> MimeTypes.TEXT_SSA
            else -> MimeTypes.TEXT_VTT
        }
        MediaItem.SubtitleConfiguration.Builder(Uri.parse(it.url))
            .setMimeType(mime).setLanguage(it.lang).setLabel(it.lang).build()
    }
    val external = extra.map {
        MediaItem.SubtitleConfiguration.Builder(it.uri)
            .setMimeType(it.mime).setLabel(it.label).setSelectionFlags(C.SELECTION_FLAG_DEFAULT).build()
    }
    val item = MediaItem.Builder()
        .setUri(video.videoUrl)
        .apply {
            when {
                video.videoUrl.contains(".m3u8", true) -> setMimeType(MimeTypes.APPLICATION_M3U8)
                video.videoUrl.contains(".mpd", true) -> setMimeType(MimeTypes.APPLICATION_MPD)
                sniffed != null -> setMimeType(sniffed)
            }
        }
        .setSubtitleConfigurations(external + subs)
        .build()
    val renderers = androidx.media3.exoplayer.DefaultRenderersFactory(ctx)
        .setEnableDecoderFallback(true)
        .setExtensionRendererMode(androidx.media3.exoplayer.DefaultRenderersFactory.EXTENSION_RENDERER_MODE_OFF)
    return ExoPlayer.Builder(ctx, renderers)
        .setMediaSourceFactory(DefaultMediaSourceFactory(dataSource))
        .build()
        .apply {
            setMediaItem(item, startMs)
            prepare()
            playWhenReady = true
        }
}

private fun openExternal(ctx: Context, video: Video) {
    val h = video.headers
    val hdr = h?.names()?.flatMap { listOf(it, h[it].orEmpty()) }?.toTypedArray()
    val intent = Intent(Intent.ACTION_VIEW).apply {
        setDataAndType(Uri.parse(video.videoUrl), "video/*")
        if (hdr != null && hdr.isNotEmpty()) putExtra("headers", hdr)
        putExtra("title", video.videoTitle)
    }
    try {
        ctx.startActivity(Intent.createChooser(intent, null))
    } catch (e: Throwable) {
        android.widget.Toast.makeText(ctx, "No external player installed", android.widget.Toast.LENGTH_LONG).show()
    }
}

/** Fetches the first bytes of the stream (playlist -> first segment) to explain why ExoPlayer cannot decode it. */
private suspend fun probe(network: NetworkHelper, video: Video): String = withContext(Dispatchers.IO) {
    fun peek(url: String): Pair<String, ByteArray> {
        val req = okhttp3.Request.Builder().url(url).apply { video.headers?.let { headers(it) } }.build()
        network.client.newCall(req).execute().use { r ->
            val ct = "HTTP ${r.code} ${r.header("Content-Type").orEmpty()}"
            val buf = ByteArray(8192)
            var n = 0
            val st = r.body.byteStream()
            while (n < buf.size) {
                val k = st.read(buf, n, buf.size - n)
                if (k < 0) break
                n += k
            }
            return ct to buf.copyOf(n)
        }
    }
    fun isPlaylist(b: ByteArray) = String(b, Charsets.ISO_8859_1).trimStart().startsWith("#EXTM3U")
    fun firstUri(text: String, base: String) =
        text.lines().map { it.trim() }.firstOrNull { it.isNotEmpty() && !it.startsWith("#") }
            ?.let { java.net.URI(base).resolve(it).toString() }
    runCatching {
        val sb = StringBuilder()
        var url = video.videoUrl
        var (ct, bytes) = peek(url)
        sb.append("1) ").append(ct).append('\n')
        var depth = 0
        while (isPlaylist(bytes) && depth < 3) {
            val text = String(bytes, Charsets.ISO_8859_1)
            val tags = text.lines().filter { it.startsWith("#EXT-X-KEY") || it.startsWith("#EXT-X-MAP") || it.startsWith("#EXT-X-STREAM-INF") }.take(3)
            tags.forEach { sb.append("   ").append(it.take(120)).append('\n') }
            val next = firstUri(text, url) ?: break
            url = next
            val r = peek(url)
            ct = r.first; bytes = r.second
            depth++
            sb.append("${depth + 1}) ").append(ct).append(" ").append(url.substringAfterLast('/').take(50)).append('\n')
        }
        sb.append("first bytes: ").append(bytes.take(24).joinToString(" ") { "%02X".format(it) })
        sb.toString()
    }.getOrElse { "probe failed: ${it.message}" }
}

/** Skips a fake PNG/JPEG/GIF header in front of the real payload (MPEG-TS), which ExoPlayer cannot parse. */
private class JunkSkippingDataSource(private val upstream: androidx.media3.datasource.DataSource) : androidx.media3.datasource.DataSource {
    private var head: ByteArray? = null
    private var headPos = 0
    private var headEnd = 0

    override fun addTransferListener(transferListener: androidx.media3.datasource.TransferListener) =
        upstream.addTransferListener(transferListener)

    private fun fill(buf: ByteArray, from: Int, to: Int): Int {
        var n = from
        while (n < to) {
            val k = upstream.read(buf, n, to - n)
            if (k < 0) break
            n += k
        }
        return n
    }

    private fun looksLikeImage(b: ByteArray, n: Int): Boolean {
        if (n < 4) return false
        fun u(i: Int) = b[i].toInt() and 0xFF
        return (u(0) == 0x89 && u(1) == 0x50 && u(2) == 0x4E && u(3) == 0x47) ||
            (u(0) == 0xFF && u(1) == 0xD8 && u(2) == 0xFF) ||
            (u(0) == 0x47 && u(1) == 0x49 && u(2) == 0x46 && u(3) == 0x38) ||
            (u(0) == 0x42 && u(1) == 0x4D)
    }

    override fun open(dataSpec: androidx.media3.datasource.DataSpec): Long {
        head = null; headPos = 0; headEnd = 0
        val len = upstream.open(dataSpec)
        if (dataSpec.position != 0L) return len
        val buf = ByteArray(32 * 1024)
        var n = fill(buf, 0, 16)
        head = buf; headPos = 0; headEnd = n
        if (!looksLikeImage(buf, n)) return len
        n = fill(buf, n, buf.size)
        headEnd = n
        var p = 1
        while (p + 376 < n) {
            if (buf[p] == 0x47.toByte() && buf[p + 188] == 0x47.toByte() && buf[p + 376] == 0x47.toByte()) {
                headPos = p
                return if (len == androidx.media3.common.C.LENGTH_UNSET.toLong()) len else (len - p).coerceAtLeast(0)
            }
            p++
        }
        return len
    }

    override fun read(target: ByteArray, offset: Int, length: Int): Int {
        val h = head
        if (h != null && headPos < headEnd) {
            val c = minOf(length, headEnd - headPos)
            System.arraycopy(h, headPos, target, offset, c)
            headPos += c
            return c
        }
        return upstream.read(target, offset, length)
    }

    override fun getUri() = upstream.uri
    override fun getResponseHeaders() = upstream.responseHeaders
    override fun close() {
        head = null
        upstream.close()
    }
}

/** Detects HLS / DASH behind URLs that have no telling extension (returns null for plain files). */
private suspend fun sniffMime(network: NetworkHelper, video: Video): String? = withContext(Dispatchers.IO) {
    val u = video.videoUrl
    if (!u.startsWith("http") || u.contains(".m3u8", true) || u.contains(".mpd", true)) return@withContext null
    runCatching {
        val req = okhttp3.Request.Builder().url(u).apply { video.headers?.let { headers(it) } }.build()
        network.client.newCall(req).execute().use { r ->
            val ct = r.header("Content-Type").orEmpty().lowercase()
            val buf = ByteArray(1024)
            var n = 0
            val st = r.body.byteStream()
            while (n < buf.size) {
                val k = st.read(buf, n, buf.size - n)
                if (k < 0) break
                n += k
            }
            val head = String(buf, 0, n, Charsets.ISO_8859_1).trimStart()
            when {
                head.startsWith("#EXTM3U") || ct.contains("mpegurl") -> MimeTypes.APPLICATION_M3U8
                ct.contains("dash+xml") || head.contains("<MPD") -> MimeTypes.APPLICATION_MPD
                else -> null
            }
        }
    }.getOrNull()
}
