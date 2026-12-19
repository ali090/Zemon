package app.zemon

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.border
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
import app.zemon.ui.SettingsScreen
import app.zemon.ui.SourceScreen
import app.zemon.ui.WatchScreen
import app.zemon.ui.ZemonTheme
import uy.kohesive.injekt.Injekt
import uy.kohesive.injekt.api.get

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        installSplashScreen()
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        requestNotificationPermission()
        PlayerState.enterPip = { enterPip() }
        val manager = Injekt.get<ExtensionManager>()
        val store = Injekt.get<Store>()
        setContent {
            val accent by store.accent.collectAsState()
            val amoled by store.amoled.collectAsState()
            val themeId by store.theme.collectAsState()
            val lang by store.lang.collectAsState()
            val updates by manager.updates.collectAsState()
            ZemonTheme(accent, amoled, lang, themeId) {
                var tab by remember { mutableIntStateOf(0) }
                var stack by remember { mutableStateOf(listOf<Screen>()) }
                val top = stack.lastOrNull()
                BackHandler(enabled = stack.isNotEmpty()) { stack = stack.dropLast(1) }
                val nav = Nav(
                    push = { stack = stack + it },
                    pop = { stack = stack.dropLast(1) },
                    openTab = { tab = it; stack = emptyList() },
                )
                CrashDialog()

                val floatingBar = true
                val bgColor = androidx.compose.ui.graphics.Color.Transparent
                val body: @Composable () -> Unit = {
                androidx.compose.material3.Surface(color = bgColor) {
                    when (top) {
                        null -> Scaffold(
                            containerColor = bgColor,
                            bottomBar = {
                                val barMod = if (floatingBar) Modifier.padding(horizontal = 16.dp, vertical = 10.dp)
                                    .clip(androidx.compose.foundation.shape.RoundedCornerShape(28.dp))
                                    .border(1.dp, androidx.compose.material3.MaterialTheme.colorScheme.primary.copy(alpha = 0.35f), androidx.compose.foundation.shape.RoundedCornerShape(28.dp))
                                else Modifier
                                NavigationBar(
                                    modifier = barMod,
                                    containerColor = if (floatingBar) androidx.compose.material3.MaterialTheme.colorScheme.surface.copy(alpha = 0.85f) else androidx.compose.material3.NavigationBarDefaults.containerColor,
                                ) {
                                    NavigationBarItem(selected = tab == 0, onClick = { tab = 0 }, icon = { Icon(Icons.Default.Home, null) }, label = { Text("Home") })
                                    NavigationBarItem(selected = tab == 1, onClick = { tab = 1 }, icon = { Icon(Icons.Default.Explore, null) }, label = { Text("Browse") })
                                    NavigationBarItem(selected = tab == 2, onClick = { tab = 2 }, icon = { Icon(Icons.Default.VideoLibrary, null) }, label = { Text("Library") })
                                    NavigationBarItem(
                                        selected = tab == 3, onClick = { tab = 3 },
                                        icon = {
                                            androidx.compose.material3.BadgedBox(badge = {
                                                if (updates.isNotEmpty()) androidx.compose.material3.Badge { androidx.compose.material3.Text("${updates.size}") }
                                            }) { Icon(Icons.Default.Extension, null) }
                                        },
                                        label = { Text("Extensions") },
                                    )
                                }
                            },
                        ) { pad ->
                            val m = Modifier.padding(pad)
                            when (tab) {
                                0 -> HomeTab(manager, store, m, nav)
                                1 -> BrowseTab(manager, m, nav)
                                2 -> LibraryTab(manager, store, m, nav)
                                else -> ExtensionsTab(manager, m)
                            }
                        }
                        is Screen.Source -> SourceScreen(manager, top.sourceId, top.query, nav)
                        is Screen.Details -> DetailsScreen(manager, store, top.sourceId, top.anime, nav)
                        is Screen.Watch -> WatchScreen(manager, store, top.sourceId, top.anime, top.episodes, top.index, nav)
                        Screen.Settings -> SettingsScreen(manager, store, nav)
                        Screen.Downloads -> DownloadsScreen(manager, nav)
                        Screen.ErrorLog -> ErrorLogScreen(nav)
                        Screen.Health -> app.zemon.ui.HealthScreen(manager, nav)
                        is Screen.Web -> WebViewScreen(top.url, nav)
                    }
                }
                }
                app.zemon.ui.ThemeBackdrop(themeId, amoled, showDecor = top !is Screen.Watch, content = body)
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
