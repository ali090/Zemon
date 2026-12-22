package app.zemon

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.Row
import androidx.compose.ui.draw.clip
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.verticalScroll
import androidx.compose.ui.unit.dp
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Explore
import androidx.compose.material.icons.filled.Extension
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.VideoLibrary
import androidx.compose.material3.Icon
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import app.zemon.ui.Text
import app.zemon.ui.ErrorLogScreen
import app.zemon.ui.WebViewScreen
import app.zemon.ui.PlayerState
import androidx.core.splashscreen.SplashScreen.Companion.installSplashScreen
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import app.zemon.data.Store
import app.zemon.ext.ExtensionManager
import app.zemon.ui.BrowseTab
import app.zemon.ui.DetailsScreen
import app.zemon.ui.DownloadsScreen
import app.zemon.ui.ExtensionsTab
import app.zemon.ui.HomeTab
import app.zemon.ui.LibraryTab
import app.zemon.ui.Nav
import app.zemon.ui.Screen
import app.zemon.ui.SearchScreen
import app.zemon.ui.SettingsScreen
import app.zemon.ui.SourceScreen
import app.zemon.ui.WatchScreen
import app.zemon.ui.ZemonTheme
import uy.kohesive.injekt.Injekt
import uy.kohesive.injekt.api.get

class MainActivity : ComponentActivity() {
    private var pendingShare by mutableStateOf<String?>(null)
    private var pendingOpen by mutableStateOf<Pair<Long, eu.kanade.tachiyomi.animesource.model.SAnime>?>(null)

    /** Text shared from another app (an anime name or a link) becomes a search query. */
    private fun readShare(i: android.content.Intent?) {
        if (i?.action == ContinueWidget.ACTION_OPEN) {
            val url = i.getStringExtra("url") ?: return
            val a = eu.kanade.tachiyomi.animesource.model.SAnime.create().also {
                it.url = url
                it.title = i.getStringExtra("title").orEmpty()
                it.thumbnail_url = i.getStringExtra("thumb")
            }
            pendingOpen = i.getLongExtra("sid", 0L) to a
            return
        }
        if (i?.action != android.content.Intent.ACTION_SEND) return
        val raw = i.getStringExtra(android.content.Intent.EXTRA_TEXT)?.trim().orEmpty()
        if (raw.isEmpty()) return
        val url = Regex("https?://\\S+").find(raw)?.value
        val q = if (url != null) {
            val slug = runCatching { android.net.Uri.parse(url).pathSegments.lastOrNull { it.any { c -> c.isLetter() } } }.getOrNull().orEmpty()
            slug.substringBeforeLast('.').replace(Regex("[-_+]+"), " ").replace(Regex("\\b(episode|ep|watch)\\b.*", RegexOption.IGNORE_CASE), "").trim()
                .ifEmpty { raw.replace(url, "").trim() }
        } else raw
        if (q.isNotEmpty()) pendingShare = q.take(120)
    }

    override fun onNewIntent(intent: android.content.Intent) {
        super.onNewIntent(intent)
        readShare(intent)
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        installSplashScreen()
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        requestNotificationPermission()
        PlayerState.enterPip = { enterPip() }
        if (savedInstanceState == null) readShare(intent)
        val manager = Injekt.get<ExtensionManager>()
        val store = Injekt.get<Store>()
        setContent {
            val accent by store.accent.collectAsState()
            val amoled by store.amoled.collectAsState()
            val themeId by store.theme.collectAsState()
            val fontScale by store.fontScale.collectAsState()
            val lang by store.lang.collectAsState()
            val updates by manager.updates.collectAsState()
            ZemonTheme(accent, amoled, lang, themeId, fontScale) {
                var tab by remember { mutableIntStateOf(0) }
                var stack by remember { mutableStateOf(listOf<Screen>()) }
                val top = stack.lastOrNull()
                val wideScreen = app.zemon.ui.isWide()
                // On wide screens an anime opened from Browse / Search shows next to the list.
                var paneDetail by remember { mutableStateOf<Screen.Details?>(null) }
                BackHandler(enabled = stack.isNotEmpty() || paneDetail != null) {
                    if (paneDetail != null) paneDetail = null else stack = stack.dropLast(1)
                }
                val nav = Nav(
                    push = { sc ->
                        if (wideScreen && sc is Screen.Details && (top is Screen.Source || top is Screen.Search)) paneDetail = sc
                        else stack = stack + sc
                    },
                    pop = { paneDetail = null; stack = stack.dropLast(1) },
                    openTab = { tab = it; stack = emptyList(); paneDetail = null },
                )
                val paneNav = Nav(
                    push = { sc -> if (sc !is Screen.Watch) paneDetail = null; stack = stack + sc },
                    pop = { paneDetail = null },
                    openTab = { tab = it; stack = emptyList(); paneDetail = null },
                )
                @androidx.compose.runtime.Composable
                fun Split(content: @androidx.compose.runtime.Composable () -> Unit) {
                    if (!wideScreen) { content(); return }
                    val d = paneDetail
                    Row(Modifier.fillMaxSize()) {
                        Box(Modifier.weight(if (d != null) 0.45f else 1f).fillMaxSize()) { content() }
                        if (d != null) {
                            Box(Modifier.weight(0.55f).fillMaxSize()) {
                                androidx.compose.runtime.key(d.sourceId, d.anime.url) {
                                    DetailsScreen(manager, store, d.sourceId, d.anime, paneNav)
                                }
                            }
                        }
                    }
                }
                CrashDialog()
                androidx.compose.runtime.LaunchedEffect(pendingShare) {
                    pendingShare?.let { nav.push(Screen.Search(it)); pendingShare = null }
                }
                androidx.compose.runtime.LaunchedEffect(pendingOpen) {
                    pendingOpen?.let { (sid, a) -> nav.push(Screen.Details(sid, a)); pendingOpen = null }
                }

                val floatingBar = true
                val bgColor = androidx.compose.ui.graphics.Color.Transparent
                val body: @Composable () -> Unit = {
                androidx.compose.material3.Surface(color = bgColor, contentColor = androidx.compose.material3.MaterialTheme.colorScheme.onBackground) {
                    when (top) {
                        null -> {
                            val wide = app.zemon.ui.isWide()
                            Row(Modifier.fillMaxSize()) {
                                if (wide) app.zemon.ui.GlassNavRail(tab, updates.size) { tab = it }
                                Scaffold(
                                    modifier = Modifier.weight(1f),
                                    containerColor = bgColor,
                                    bottomBar = {
                                        if (!wide) app.zemon.ui.GlassNavBar(tab = tab, updates = updates.size, onTab = { tab = it })
                                    },
                                ) { pad ->
                                    val m = Modifier.padding(pad)
                                    when (tab) {
                                        0 -> HomeTab(manager, store, m, nav)
                                        1 -> BrowseTab(manager, m, nav)
                                        2 -> LibraryTab(manager, store, m, nav)
                                        3 -> Box(m.fillMaxSize(), contentAlignment = androidx.compose.ui.Alignment.TopCenter) {
                                            Box(Modifier.widthIn(max = 860.dp)) { ExtensionsTab(manager, Modifier) }
                                        }
                                        else -> Box(m.fillMaxSize(), contentAlignment = androidx.compose.ui.Alignment.TopCenter) {
                                            Box(Modifier.widthIn(max = 860.dp)) { SettingsScreen(manager, store, nav, asTab = true) }
                                        }
                                    }
                                }
                            }
                        }
                        is Screen.Search -> Split { SearchScreen(manager, top.query, nav) }
                        is Screen.Source -> Split { SourceScreen(manager, top.sourceId, top.query, nav) }
                        is Screen.Details -> DetailsScreen(manager, store, top.sourceId, top.anime, nav)
                        is Screen.Watch -> WatchScreen(manager, store, top.sourceId, top.anime, top.episodes, top.index, nav)
                        Screen.Settings -> SettingsScreen(manager, store, nav)
                        Screen.Downloads -> DownloadsScreen(manager, nav)
                        Screen.ErrorLog -> ErrorLogScreen(nav)
                        Screen.Health -> app.zemon.ui.HealthScreen(manager, nav)
                        Screen.Stats -> app.zemon.ui.StatsScreen(store, nav)
                        Screen.History -> app.zemon.ui.HistoryScreen(manager, store, nav)
                        is Screen.Web -> WebViewScreen(top.url, nav)
                    }
                }
                }
                val perfMode by store.perfMode.collectAsState()
                app.zemon.ui.ThemeBackdrop(themeId, amoled, showDecor = top !is Screen.Watch && !perfMode, content = body)
            }
        }
    }

    private fun requestNotificationPermission() {
        if (android.os.Build.VERSION.SDK_INT >= 33 &&
            checkSelfPermission(android.Manifest.permission.POST_NOTIFICATIONS) != android.content.pm.PackageManager.PERMISSION_GRANTED
        ) {
            requestPermissions(arrayOf(android.Manifest.permission.POST_NOTIFICATIONS), 7)
        }
    }

    private fun enterPip() {
        if (android.os.Build.VERSION.SDK_INT < 26 || !PlayerState.active) return
        runCatching {
            enterPictureInPictureMode(
                android.app.PictureInPictureParams.Builder().setAspectRatio(android.util.Rational(16, 9)).build(),
            )
        }
    }

    override fun onUserLeaveHint() {
        super.onUserLeaveHint()
        enterPip()
    }

    override fun onPictureInPictureModeChanged(isInPictureInPictureMode: Boolean, newConfig: android.content.res.Configuration) {
        super.onPictureInPictureModeChanged(isInPictureInPictureMode, newConfig)
        PlayerState.inPip = isInPictureInPictureMode
    }

    @androidx.compose.runtime.Composable
    private fun CrashDialog() {
        val file = remember { java.io.File(filesDir, ZemonApp.CRASH_FILE) }
        var text by remember { mutableStateOf(runCatching { if (file.exists()) file.readText() else null }.getOrNull()) }
        val t = text ?: return
        androidx.compose.material3.AlertDialog(
            onDismissRequest = { file.delete(); text = null },
            title = { Text("The app crashed last time") },
            text = {
                androidx.compose.foundation.layout.Column(
                    Modifier.heightIn(max = 360.dp).verticalScroll(androidx.compose.foundation.rememberScrollState()),
                ) { Text(t.take(4000), style = androidx.compose.material3.MaterialTheme.typography.bodySmall) }
            },
            confirmButton = {
                androidx.compose.material3.TextButton(onClick = {
                    val cm = getSystemService(CLIPBOARD_SERVICE) as android.content.ClipboardManager
                    cm.setPrimaryClip(android.content.ClipData.newPlainText("crash", t))
                }) { Text("Copy") }
            },
            dismissButton = {
                androidx.compose.material3.TextButton(onClick = { file.delete(); text = null }) { Text("Dismiss") }
            },
        )
    }
}
