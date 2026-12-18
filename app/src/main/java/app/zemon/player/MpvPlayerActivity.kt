package app.zemon.player

import android.content.Intent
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
                },
        ) {
            if (loading && errorText == null) {
                CircularProgressIndicator(Modifier.align(Alignment.Center), color = accent)
            }
            errorText?.let {
                Column(Modifier.align(Alignment.Center).padding(24.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                    Text("mpv error:\n$it", color = Color.White)
                }
            }

            if (showControls || errorText != null) {
                Box(
                    Modifier
                        .fillMaxWidth()
                        .align(Alignment.TopCenter)
                        .background(Brush.verticalGradient(listOf(Color(0xDD000000), Color.Transparent)))
                        .padding(horizontal = 16.dp, vertical = 10.dp),
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        IconButton(onClick = { finish() }) { Icon(Icons.AutoMirrored.Filled.ArrowBack, null, tint = Color.White) }
                        Text(
                            intent.getStringExtra(EXTRA_TITLE).orEmpty(),
                            color = Color.White, maxLines = 1, style = MaterialTheme.typography.titleMedium,
                            modifier = Modifier.padding(start = 8.dp),
                        )
                    }
                }

                Row(
                    Modifier.align(Alignment.Center),
                    horizontalArrangement = Arrangement.spacedBy(36.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    IconButton(onClick = { seekBy(-10); tick++ }) { Icon(Icons.Default.Replay10, null, tint = Color.White, modifier = Modifier.size(40.dp)) }
                    Box(
                        Modifier.size(76.dp).clip(CircleShape).background(accent.copy(alpha = 0.92f))
                            .clickable { togglePause(); tick++ },
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            if (paused) Icons.Default.PlayArrow else Icons.Default.Pause, null,
                            tint = MaterialTheme.colorScheme.onPrimary, modifier = Modifier.size(46.dp),
                        )
                    }
                    IconButton(onClick = { seekBy(10); tick++ }) { Icon(Icons.Default.Forward10, null, tint = Color.White, modifier = Modifier.size(40.dp)) }
                }

                Column(
                    Modifier
                        .fillMaxWidth()
                        .align(Alignment.BottomCenter)
                        .background(Brush.verticalGradient(listOf(Color.Transparent, Color(0xDD000000))))
                        .padding(start = 20.dp, end = 20.dp, top = 28.dp, bottom = 10.dp),
                ) {
                    val shown = if (dragging) dragPos.toLong() else positionS
                    Slider(
                        value = shown.toFloat().coerceAtMost(durationS.coerceAtLeast(1).toFloat()),
                        onValueChange = { dragging = true; dragPos = it },
                        onValueChangeFinished = { seekTo(dragPos.toLong()); dragging = false; tick++ },
                        valueRange = 0f..durationS.coerceAtLeast(1).toFloat(),
                        colors = SliderDefaults.colors(thumbColor = accent, activeTrackColor = accent, inactiveTrackColor = Color(0x55FFFFFF)),
                    )
                    Row(
                        Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Text("${fmt(shown)} / ${fmt(durationS)}", color = Color.White, style = MaterialTheme.typography.labelLarge)
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Pill("${if (speed % 1f == 0f) speed.toInt().toString() else speed.toString()}x") {
                                val steps = listOf(0.5f, 0.75f, 1f, 1.25f, 1.5f, 2f)
                                val next = steps.firstOrNull { it > speed + 0.001f } ?: steps.first()
                                MPVLib.setPropertyDouble("speed", next.toDouble()); tick++
                            }
                            Pill(listOf("Fit", "Zoom", "Stretch")[aspectMode]) {
                                aspectMode = (aspectMode + 1) % 3; applyAspect(aspectMode); tick++
                            }
                            Box {
                                Pill("Audio") { audioMenu = true; tick++ }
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
                                Pill("Subtitles") { subMenu = true; tick++ }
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
                        }
                    }
                }
            }
        }
    }

    @Composable
    private fun Pill(text: String, onClick: () -> Unit) {
        Text(
            text,
            color = Color.White,
            style = MaterialTheme.typography.labelLarge,
            modifier = Modifier
                .clip(RoundedCornerShape(50))
                .background(Color(0x55000000))
                .clickable(onClick = onClick)
                .padding(horizontal = 14.dp, vertical = 7.dp),
        )
    }

    private fun fmt(s: Long): String {
        val t = s.coerceAtLeast(0)
        val h = t / 3600
        val m = (t % 3600) / 60
        val sec = t % 60
        return if (h > 0) "%d:%02d:%02d".format(h, m, sec) else "%02d:%02d".format(m, sec)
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

    override fun onPause() {
        if (loaded) runCatching { MPVLib.setPropertyBoolean("pause", true) }
        super.onPause()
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
