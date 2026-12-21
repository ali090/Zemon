package app.zemon.player

import android.content.Intent
import uy.kohesive.injekt.api.get
import uy.kohesive.injekt.Injekt
import android.content.pm.ActivityInfo
import android.net.Uri
import android.os.Bundle
import android.util.Base64
import android.view.SurfaceHolder
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import android.media.AudioManager
import androidx.compose.material.icons.rounded.PictureInPictureAlt
import androidx.compose.material.icons.rounded.NightsStay
import androidx.compose.runtime.collectAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Forward10
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Replay10
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import app.zemon.ui.LocalLang
import app.zemon.ui.PlayerControls
import app.zemon.ui.PlayerIconButton
import androidx.compose.material.icons.rounded.Audiotrack
import androidx.compose.material.icons.rounded.ClosedCaption
import androidx.compose.material.icons.rounded.LockOpen
import app.zemon.ui.Text
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.unit.dp
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import app.zemon.R
import `is`.xyz.mpv.MPVLib
import kotlinx.coroutines.delay
import java.io.File
import java.security.KeyStore
import java.security.cert.X509Certificate

/**
 * Full-screen player backed by libmpv, the engine Aniyomi uses. Used when ExoPlayer cannot play a stream
 * (or when the user picks mpv in Settings). Returns position / duration / ended to the caller.
 */
class MpvPlayerActivity : ComponentActivity() {

    private class Track(val id: Int, val type: String, val title: String, val lang: String)

    private var view: ZemonMpvView? = null
    private var url = ""
    private var startMs = 0L
    private var loaded = false
    private var finishedCleanly = false

    // ---- UI state (written from mpv threads via runOnUiThread)
    private var positionS by mutableLongStateOf(0L)
    private var durationS by mutableLongStateOf(0L)
    private var paused by mutableStateOf(true)
    private var loading by mutableStateOf(true)
    private var ended by mutableStateOf(false)
    private var errorText by mutableStateOf<String?>(null)
    private var speed by mutableFloatStateOf(1f)
    private var sid by mutableStateOf("no")
    private var aid by mutableStateOf("auto")
    private var remoteWake by mutableIntStateOf(0)
    private var inPip by mutableStateOf(false)
    private var controlsShownFlag = true
    private val tracks = mutableStateListOf<Track>()
    private var aspectMode by mutableIntStateOf(0)
    private var lastHttpError: String? = null

    private val observer = object : MPVLib.EventObserver, MPVLib.LogObserver {
        override fun eventProperty(property: String) {
            runOnUiThread { if (property == "track-list") loadTracks() }
        }

        override fun eventProperty(property: String, value: Long) {
            runOnUiThread {
                when (property) {
                    "time-pos" -> positionS = value
                    "duration" -> durationS = value
                }
            }
        }

        override fun eventProperty(property: String, value: Boolean) {
            runOnUiThread {
                when (property) {
                    "pause" -> {
                        paused = value
                        if (value) window.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
                        else window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
                    }
                    "paused-for-cache", "seeking" -> loading = value
                    "eof-reached" -> if (value) ended = true
                }
            }
        }

        override fun eventProperty(property: String, value: String) {
            runOnUiThread {
                when (property) {
                    "sid" -> sid = value
                    "aid" -> aid = value
                }
            }
        }

        override fun eventProperty(property: String, value: Double) {
            runOnUiThread { if (property == "speed") speed = value.toFloat() }
        }

        override fun event(eventId: Int) {
            runOnUiThread {
                if (eventId == MPVLib.mpvEventId.MPV_EVENT_FILE_LOADED) {
                    loading = false
                    MPVLib.setPropertyBoolean("pause", false)
                    addExtraTracks()
                }
            }
        }

        override fun efEvent(err: String?) {
            var msg = err ?: "Error: file ended"
            lastHttpError?.let { msg += ": $it"; lastHttpError = null }
            runOnUiThread { errorText = msg; loading = false }
        }

        override fun logMessage(prefix: String, level: Int, text: String) {
            if (text.contains("HTTP error")) lastHttpError = text.trim()
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        url = intent.getStringExtra(EXTRA_URL) ?: run { finishWithError("No video URL"); return }
        startMs = intent.getLongExtra(EXTRA_START_MS, 0L)

        requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        WindowCompat.setDecorFitsSystemWindows(window, false)
        WindowInsetsControllerCompat(window, window.decorView).apply {
            systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
            hide(WindowInsetsCompat.Type.systemBars())
        }

        try {
            setContentView(R.layout.mpv_player)
            val v = findViewById<ZemonMpvView>(R.id.mpv)
            view = v
            setupMpv(v)
            findViewById<ComposeView>(R.id.controls).setContent {
                androidx.compose.runtime.CompositionLocalProvider(LocalLang provides (intent.getStringExtra(EXTRA_LANG) ?: "en")) {
                    MaterialTheme(colorScheme = darkColorScheme(primary = Color(intent.getIntExtra(EXTRA_ACCENT, 0xFF7C5CFF.toInt())))) {
                        Controls()
                    }
                }
            }
            if (v.holder.surface.isValid) {
                load()
            } else {
                v.holder.addCallback(object : SurfaceHolder.Callback {
                    override fun surfaceCreated(holder: SurfaceHolder) { load() }
                    override fun surfaceChanged(holder: SurfaceHolder, format: Int, width: Int, height: Int) {}
                    override fun surfaceDestroyed(holder: SurfaceHolder) {}
                })
            }
        } catch (t: Throwable) {
            finishWithError("mpv could not start: ${t.javaClass.simpleName}: ${t.message}")
        }
    }

    private fun setupMpv(v: ZemonMpvView) {
        val dir = File(filesDir, "mpv").apply { mkdirs() }
        File(dir, "mpv.conf").writeText("")
        File(dir, "input.conf").writeText("")
        writeCaBundle(File(dir, "cacert.pem"))
        v.initialize(
            configDir = dir.path,
            cacheDir = cacheDir.path,
            logLvl = "warn",
        )
        MPVLib.addLogObserver(observer)
        MPVLib.addObserver(observer)
    }

    /** mpv needs a PEM file; build it from Android's own trust store. */
    private fun writeCaBundle(file: File) {
        if (file.exists() && file.length() > 0) return
        val ks = KeyStore.getInstance("AndroidCAStore").apply { load(null) }
        val sb = StringBuilder()
        for (alias in ks.aliases()) {
            val cert = ks.getCertificate(alias) as? X509Certificate ?: continue
            sb.append("-----BEGIN CERTIFICATE-----\n")
            sb.append(Base64.encodeToString(cert.encoded, Base64.NO_WRAP).chunked(64).joinToString("\n"))
            sb.append("\n-----END CERTIFICATE-----\n")
        }
        file.writeText(sb.toString())
    }

    private fun load() {
        if (loaded) return
        loaded = true
        // headers exactly like Aniyomi's setHttpOptions
        val flat = intent.getStringArrayExtra(EXTRA_HEADERS).orEmpty()
        val headerString = flat.toList().chunked(2).filter { it.size == 2 }
            .joinToString(",") { it[0] + ": " + it[1].replace(",", "\\,") }
        if (headerString.isNotBlank()) MPVLib.setOptionString("http-header-fields", headerString)

        MPVLib.command(arrayOf("set", "start", "${startMs / 1000F}"))
        val target = if (url.startsWith("file://")) Uri.parse(url).path ?: url else url
        MPVLib.command(arrayOf("loadfile", target, "replace", "0", ""))
    }

    private fun addExtraTracks() {
        val subs = intent.getStringArrayExtra(EXTRA_SUBS).orEmpty().toList().chunked(2)
        subs.filter { it.size == 2 }.forEach { MPVLib.command(arrayOf("sub-add", it[0], "auto", it[1])) }
    }

    private fun loadTracks() {
        try {
            val count = MPVLib.getPropertyInt("track-list/count") ?: 0
            val list = ArrayList<Track>()
            for (i in 0 until count) {
                val type = MPVLib.getPropertyString("track-list/$i/type") ?: continue
                if (type != "audio" && type != "sub") continue
                val id = MPVLib.getPropertyInt("track-list/$i/id") ?: continue
                list += Track(
                    id, type,
                    MPVLib.getPropertyString("track-list/$i/title").orEmpty(),
                    MPVLib.getPropertyString("track-list/$i/lang").orEmpty(),
                )
            }
            tracks.clear()
            tracks.addAll(list)
        } catch (_: Throwable) {
        }
    }

    private fun seekTo(seconds: Long) {
        MPVLib.command(arrayOf("seek", "$seconds", "absolute"))
    }

    private fun seekBy(seconds: Int) {
        MPVLib.command(arrayOf("seek", "$seconds", "relative"))
    }

    private fun togglePause() {
        MPVLib.setPropertyBoolean("pause", !paused)
    }

    private fun applyAspect(mode: Int) {
        when (mode) {
            0 -> { MPVLib.setPropertyString("keepaspect", "yes"); MPVLib.setPropertyDouble("panscan", 0.0) }
            1 -> { MPVLib.setPropertyString("keepaspect", "yes"); MPVLib.setPropertyDouble("panscan", 1.0) }
            else -> { MPVLib.setPropertyString("keepaspect", "no"); MPVLib.setPropertyDouble("panscan", 0.0) }
        }
    }

    private fun trackLabel(t: Track, index: Int): String =
        listOf(t.title, t.lang).filter { it.isNotBlank() }.joinToString(" · ").ifBlank { "Track ${index + 1}" }

    @Composable
    private fun Controls() {
        var showControls by remember { mutableStateOf(true) }
        var tick by remember { mutableIntStateOf(0) }
        var dragging by remember { mutableStateOf(false) }
        var dragPos by remember { mutableFloatStateOf(0f) }
        var audioMenu by remember { mutableStateOf(false) }
        var subMenu by remember { mutableStateOf(false) }
        var locked by remember { mutableStateOf(false) }
        var hud by remember { mutableStateOf<String?>(null) }
        val store = remember { Injekt.get<app.zemon.data.Store>() }
        val night by store.nightLevel.collectAsState()
        var hudTick by remember { mutableIntStateOf(0) }
        val audio = remember { getSystemService(AUDIO_SERVICE) as AudioManager }
        val maxVol = remember { audio.getStreamMaxVolume(AudioManager.STREAM_MUSIC).coerceAtLeast(1) }
        var volF by remember { mutableFloatStateOf(audio.getStreamVolume(AudioManager.STREAM_MUSIC).toFloat()) }
        var bright by remember {
            mutableFloatStateOf(window.attributes.screenBrightness.takeIf { it >= 0f } ?: 0.5f)
        }
        fun showHud(t: String) { hud = t; hudTick++ }
        LaunchedEffect(hudTick) { if (hud != null) { delay(900); hud = null } }
        androidx.compose.runtime.SideEffect { controlsShownFlag = showControls }
        androidx.compose.runtime.LaunchedEffect(remoteWake) { if (remoteWake > 0) { showControls = true; tick++ } }
        val accent = MaterialTheme.colorScheme.primary

        LaunchedEffect(showControls, tick, paused, dragging) {
            if (showControls && !paused && !dragging) {
                delay(3500)
                showControls = false
            }
        }

        Box(
            Modifier
                .fillMaxSize()
                .pointerInput(Unit) {
                    detectTapGestures(
                        onTap = { showControls = !showControls; tick++ },
                        onDoubleTap = { off ->
                            val w = size.width
                            when {
                                off.x < w / 3f -> seekBy(-10)
                                off.x > 2f * w / 3f -> seekBy(10)
                                else -> togglePause()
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
                                val lp = window.attributes
                                lp.screenBrightness = bright
                                window.attributes = lp
                                showHud("Brightness ${(bright * 100).toInt()}%")
                            }
                        },
                    )
                }
                .pointerInput(locked) {
                    if (locked) return@pointerInput
                    var acc = 0f
                    detectHorizontalDragGestures(
                        onDragStart = { acc = 0f },
                        onHorizontalDrag = { _, dx ->
                            acc += dx
                            val secs = (acc / size.width * 120f).toInt()
                            showHud((if (secs >= 0) "+" else "") + "${secs}s")
                        },
                        onDragEnd = { seekBy((acc / size.width * 120f).toInt()) },
                    )
                },
        ) {
            hud?.let {
                Text(
                    it, color = Color.White,
                    modifier = Modifier.align(Alignment.Center)
                        .background(Color(0x99000000), CircleShape)
                        .padding(horizontal = 18.dp, vertical = 10.dp),
                )
            }
            if (night > 0) Box(Modifier.fillMaxSize().background(Color(0xFFFF9800).copy(alpha = app.zemon.ui.nightAlpha(night))))
            if (inPip) return@Box
            if (loading && errorText == null) {
                CircularProgressIndicator(Modifier.align(Alignment.Center), color = accent)
            }
            errorText?.let {
                Column(Modifier.align(Alignment.Center).padding(24.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                    Text("mpv error:\n$it", color = Color.White)
                }
            }

            if (locked) {
                if (showControls) {
                    PlayerIconButton(
                        Icons.Rounded.LockOpen,
                        modifier = Modifier.align(Alignment.CenterStart).padding(start = 28.dp).background(Color(0x66000000), CircleShape),
                        size = 52.dp, iconSize = 26.dp,
                    ) { locked = false; tick++ }
                }
            } else if ((showControls || errorText != null) && !inPip) {
                PlayerControls(
                    title = intent.getStringExtra(EXTRA_TITLE).orEmpty(),
                    subtitle = "",
                    playing = !paused,
                    loading = loading && errorText == null,
                    positionMs = positionS * 1000L,
                    durationMs = durationS * 1000L,
                    bufferedMs = 0L,
                    speedLabel = "${if (speed % 1f == 0f) speed.toInt().toString() else speed.toString()}x",
                    hasPrev = false,
                    hasNext = false,
                    onBack = { finish() },
                    onPlayPause = { togglePause(); tick++ },
                    onPrev = {},
                    onNext = {},
                    onSeekTo = { seekTo(it / 1000L) },
                    onSeekBy = { seekBy((it / 1000L).toInt()) },
                    onSpeed = {
                        val steps = listOf(0.5f, 0.75f, 1f, 1.25f, 1.5f, 2f)
                        val next = steps.firstOrNull { it > speed + 0.001f } ?: steps.first()
                        MPVLib.setPropertyDouble("speed", next.toDouble()); tick++
                    },
                    onSkip = { seekBy(85); tick++ },
                    onAspect = { aspectMode = (aspectMode + 1) % 3; applyAspect(aspectMode); tick++ },
                    onLock = { locked = true; showControls = false },
                    onInteract = { tick++ },
                    topActions = {
                        PlayerIconButton(Icons.Rounded.NightsStay) {
                            val n = (night + 1) % 4
                            store.setNightLevel(n)
                            showHud("Night filter: " + listOf("Off", "Low", "Medium", "High")[n]); tick++
                        }
                        PlayerIconButton(Icons.Rounded.PictureInPictureAlt) { enterPip() }
                        Box {
                            PlayerIconButton(Icons.Rounded.Audiotrack) { audioMenu = true; tick++ }
                            DropdownMenu(expanded = audioMenu, onDismissRequest = { audioMenu = false }) {
                                tracks.filter { it.type == "audio" }.forEachIndexed { i, t ->
                                    DropdownMenuItem(
                                        text = { Text(trackLabel(t, i)) },
                                        onClick = { audioMenu = false; MPVLib.setPropertyInt("aid", t.id) },
                                    )
                                }
                            }
                        }
                        Box {
                            PlayerIconButton(Icons.Rounded.ClosedCaption) { subMenu = true; tick++ }
                            DropdownMenu(expanded = subMenu, onDismissRequest = { subMenu = false }) {
                                DropdownMenuItem(
                                    text = { Text("Off") },
                                    onClick = { subMenu = false; MPVLib.setPropertyString("sid", "no") },
                                )
                                tracks.filter { it.type == "sub" }.forEachIndexed { i, t ->
                                    DropdownMenuItem(
                                        text = { Text(trackLabel(t, i)) },
                                        onClick = { subMenu = false; MPVLib.setPropertyInt("sid", t.id) },
                                    )
                                }
                            }
                        }
                    },
                )
            }
        }
    }

    private fun finishWithError(message: String) {
        finishedCleanly = true
        setResult(RESULT_OK, Intent().putExtra(RESULT_ERROR, message))
        finish()
    }

    override fun finish() {
        if (!finishedCleanly) {
            finishedCleanly = true
            setResult(
                RESULT_OK,
                Intent()
                    .putExtra(RESULT_POSITION_MS, positionS * 1000L)
                    .putExtra(RESULT_DURATION_MS, durationS * 1000L)
                    .putExtra(RESULT_ENDED, ended)
                    .apply { errorText?.let { putExtra(RESULT_ERROR, it) } },
            )
        }
        super.finish()
    }

    /** Remote / keyboard control while the on-screen controls are hidden (Android TV). */
    override fun dispatchKeyEvent(event: android.view.KeyEvent): Boolean {
        if (event.action == android.view.KeyEvent.ACTION_DOWN) {
            when (event.keyCode) {
                android.view.KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE, android.view.KeyEvent.KEYCODE_SPACE -> { togglePause(); remoteWake++; return true }
                android.view.KeyEvent.KEYCODE_DPAD_CENTER, android.view.KeyEvent.KEYCODE_ENTER, android.view.KeyEvent.KEYCODE_NUMPAD_ENTER ->
                    if (!controlsShownFlag) { togglePause(); remoteWake++; return true }
                android.view.KeyEvent.KEYCODE_DPAD_LEFT -> if (!controlsShownFlag) { seekBy(-10); return true }
                android.view.KeyEvent.KEYCODE_DPAD_RIGHT -> if (!controlsShownFlag) { seekBy(10); return true }
                android.view.KeyEvent.KEYCODE_DPAD_UP, android.view.KeyEvent.KEYCODE_DPAD_DOWN ->
                    if (!controlsShownFlag) { remoteWake++; return true }
            }
        }
        return super.dispatchKeyEvent(event)
    }

    private fun enterPip() {
        if (android.os.Build.VERSION.SDK_INT < 26 || !loaded) return
        runCatching {
            enterPictureInPictureMode(
                android.app.PictureInPictureParams.Builder().setAspectRatio(android.util.Rational(16, 9)).build(),
            )
        }
    }

    override fun onUserLeaveHint() {
        super.onUserLeaveHint()
        if (!paused) enterPip()
    }

    override fun onPictureInPictureModeChanged(isInPictureInPictureMode: Boolean, newConfig: android.content.res.Configuration) {
        super.onPictureInPictureModeChanged(isInPictureInPictureMode, newConfig)
        inPip = isInPictureInPictureMode
    }

    override fun onStop() {
        // In Picture-in-Picture the activity is paused but must keep playing.
        if (loaded && !inPip) runCatching { MPVLib.setPropertyBoolean("pause", true) }
        super.onStop()
    }

    override fun onDestroy() {
        runCatching {
            MPVLib.removeLogObserver(observer)
            MPVLib.removeObserver(observer)
            view?.destroy()
        }
        super.onDestroy()
    }

    companion object {
        const val EXTRA_URL = "url"
        const val EXTRA_TITLE = "title"
        const val EXTRA_START_MS = "startMs"
        const val EXTRA_HEADERS = "headers"
        const val EXTRA_SUBS = "subs"
        const val EXTRA_ACCENT = "accent"
        const val EXTRA_LANG = "lang"
        const val RESULT_POSITION_MS = "positionMs"
        const val RESULT_DURATION_MS = "durationMs"
        const val RESULT_ENDED = "ended"
        const val RESULT_ERROR = "error"
    }
}
