package app.zemon.ui

import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.items
import kotlinx.coroutines.launch
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Switch
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.core.graphics.drawable.toBitmap
import app.zemon.data.DownloadManager
import app.zemon.data.Store
import app.zemon.ext.ExtensionManager
import app.zemon.ext.InstallState
import uy.kohesive.injekt.Injekt
import uy.kohesive.injekt.api.get
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
private fun Section(title: String, content: @Composable () -> Unit) {
    Column(
        Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 8.dp)
            .clip(RoundedCornerShape(16.dp))
            .background(MaterialTheme.colorScheme.surfaceVariant)
            .padding(16.dp),
    ) {
        Text(title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.primary)
        Column(Modifier.padding(top = 8.dp)) { content() }
    }
}

@Composable
fun SettingsScreen(manager: ExtensionManager, store: Store, nav: Nav, asTab: Boolean = false) {
    val ctx = LocalContext.current
    val accent by store.accent.collectAsState()
    val amoled by store.amoled.collectAsState()
    val themeId by store.theme.collectAsState()
    val lang by store.lang.collectAsState()
    val engine by store.engine.collectAsState()
    val profiles by store.profiles.collectAsState()
    val activeId by store.activeId.collectAsState()
    val installed by manager.installed.collectAsState()
    val installStates by manager.installer.states.collectAsState()
    val dm = remember { Injekt.get<DownloadManager>() }
    val dEntries by dm.entries.collectAsState()
    val c = Color(accent)

    var newProfile by remember { mutableStateOf(false) }
    var renaming by remember { mutableStateOf<String?>(null) }
    var deleting by remember { mutableStateOf<String?>(null) }
    var nameText by remember { mutableStateOf("") }
    var restoreText by remember { mutableStateOf<String?>(null) }

    fun toast(m: String) = Toast.makeText(ctx, Tr.t(lang, m), Toast.LENGTH_LONG).show()

    val backupLauncher = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/json")) { uri ->
        if (uri != null) {
            try {
                ctx.contentResolver.openOutputStream(uri)!!.use { it.write(store.exportBackup(manager.repoUrl, app.zemon.data.SettingsBackup.collect()).toByteArray()) }
                toast("Backup saved")
            } catch (e: Exception) {
                toast("Backup failed: ${e.message}")
            }
        }
    }
    val restoreLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) {
            try {
                restoreText = ctx.contentResolver.openInputStream(uri)!!.use { it.readBytes().toString(Charsets.UTF_8) }
            } catch (e: Exception) {
                toast("Cannot read file: ${e.message}")
            }
        }
    }
    val apkLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) manager.installLocal(uri)
    }

    Column(Modifier.fillMaxSize()) {
        if (asTab) {
            Text("Settings", style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold, modifier = Modifier.padding(start = 16.dp, top = 16.dp, bottom = 4.dp))
        } else Bar("Settings", nav.pop)
        Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(bottom = 24.dp)) {

            Section("Profiles") {
                profiles.forEach { p ->
                    ListItem(
                        colors = ListItemDefaults.colors(containerColor = Color.Transparent),
                        leadingContent = { Avatar(p.name) },
                        headlineContent = {
                            Text(p.name, color = if (p.id == activeId) MaterialTheme.colorScheme.primary else Color.Unspecified)
                        },
                        supportingContent = if (p.id == activeId) ({ Text("Active") }) else null,
                        trailingContent = {
                            Row {
                                IconButton(onClick = { nameText = p.name; renaming = p.id }) { Icon(Icons.Default.Edit, null) }
                                if (profiles.size > 1) IconButton(onClick = { deleting = p.id }) { Icon(Icons.Default.Delete, null) }
                            }
                        },
                        modifier = Modifier.clickable { store.switchProfile(p.id) },
                    )
                }
                OutlinedButton(onClick = { nameText = ""; newProfile = true }, modifier = Modifier.padding(top = 8.dp)) {
                    Text("Add profile")
                }
                Text(
                    "Each profile has its own library, favorites, watch history and look.",
                    style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(top = 6.dp),
                )
            }

            Section("Language") {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    androidx.compose.material3.FilterChip(selected = lang == "ar", onClick = { store.setLang("ar") }, label = { androidx.compose.material3.Text("العربية") })
                    androidx.compose.material3.FilterChip(selected = lang == "en", onClick = { store.setLang("en") }, label = { androidx.compose.material3.Text("English") })
                }
            }

            Section("Player engine") {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    androidx.compose.material3.FilterChip(selected = engine == "auto", onClick = { store.setEngine("auto") }, label = { Text("Auto") })
                    androidx.compose.material3.FilterChip(selected = engine == "exo", onClick = { store.setEngine("exo") }, label = { Text("ExoPlayer") })
                    androidx.compose.material3.FilterChip(selected = engine == "mpv", onClick = { store.setEngine("mpv") }, label = { Text("mpv") })
                }
                Text(
                    "Auto: ExoPlayer first, then mpv (the engine Aniyomi uses) when a stream fails.",
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    style = MaterialTheme.typography.bodySmall,
                    modifier = Modifier.padding(top = 6.dp),
                )
                val autoplayOn by store.autoplay.collectAsState()
                val skipFillerOn by store.skipFiller.collectAsState()
                Row(Modifier.fillMaxWidth().padding(top = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text("Autoplay next episode", modifier = Modifier.weight(1f))
                    Switch(checked = autoplayOn, onCheckedChange = { store.setAutoplay(it) })
                }
                Row(Modifier.fillMaxWidth().padding(top = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text("Skip filler episodes", modifier = Modifier.weight(1f))
                    Switch(checked = skipFillerOn, onCheckedChange = { store.setSkipFiller(it) })
                }
            }

            Section("Appearance") {
                val perfOn by store.perfMode.collectAsState()
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text("Light performance mode")
                        Text("Turns off animated backgrounds. Recommended for weak devices.", color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodySmall)
                    }
                    Switch(checked = perfOn, onCheckedChange = { store.setPerfMode(it) })
                }
                Text("Theme", modifier = Modifier.padding(top = 8.dp))
                androidx.compose.foundation.lazy.LazyRow(
                    Modifier.padding(vertical = 12.dp),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    items(ThemePresets.size) { i ->
                        val p = ThemePresets[i]
                        val sel = p.id == themeId
                        Column(
                            Modifier
                                .width(84.dp)
                                .clip(RoundedCornerShape(14.dp))
                                .background(Color(p.bg))
                                .border(if (sel) 2.dp else 1.dp, if (sel) Color(p.accent) else Color(p.textDim).copy(alpha = 0.4f), RoundedCornerShape(14.dp))
                                .clickable { store.setTheme(p.id); store.setAccent(p.accent) }
                                .padding(8.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                        ) {
                            Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                                Box(Modifier.size(16.dp).clip(CircleShape).background(Color(p.accent)))
                                Box(Modifier.size(16.dp).clip(CircleShape).background(Color(p.surfaceHigh)))
                                Box(Modifier.size(16.dp).clip(CircleShape).background(Color(p.text)))
                            }
                            Text(p.name, color = Color(p.text), style = MaterialTheme.typography.labelMedium, modifier = Modifier.padding(top = 6.dp))
                        }
                    }
                }
                val fs by store.fontScale.collectAsState()
                Text("Text size")
                androidx.compose.foundation.lazy.LazyRow(
                    Modifier.padding(vertical = 8.dp),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    items(listOf(0.85f, 1f, 1.15f, 1.3f, 1.5f)) { v ->
                        androidx.compose.material3.FilterChip(
                            selected = fs == v, onClick = { store.setFontScale(v) },
                            label = { Text("${(v * 100).toInt()}%") },
                        )
                    }
                }
                Text("Accent color")
                Row(Modifier.padding(vertical = 12.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    AccentPresets.forEach { p ->
                        Column(
                            Modifier
                                .size(34.dp)
                                .clip(CircleShape)
                                .background(Color(p))
                                .border(if (p == accent) 3.dp else 0.dp, MaterialTheme.colorScheme.onSurface, CircleShape)
                                .clickable { store.setAccent(p) },
                        ) {}
                    }
                }
                fun set(r: Float = c.red, g: Float = c.green, b: Float = c.blue) = store.setAccent(Color(r, g, b).toArgb())
                ColorSlider("R", c.red, Color.Red) { set(r = it) }
                ColorSlider("G", c.green, Color.Green) { set(g = it) }
                ColorSlider("B", c.blue, Color(0xFF4D8DFF)) { set(b = it) }
                Text("#%06X".format(accent and 0xFFFFFF), color = c)
                Row(
                    Modifier.fillMaxWidth().padding(top = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Text("Pure black (AMOLED)")
                    Switch(checked = amoled, onCheckedChange = { store.setAmoled(it) })
                }
            }

            Section("Installed extensions (${installed.size})") {
                if (installed.isEmpty()) Text("Nothing installed yet.", color = MaterialTheme.colorScheme.onSurfaceVariant)
                installed.forEach { ext ->
                    ListItem(
                        colors = ListItemDefaults.colors(containerColor = Color.Transparent),
                        leadingContent = {
                            ext.icon?.let { Image(it.toBitmap(96, 96).asImageBitmap(), null, Modifier.size(40.dp)) }
                        },
                        headlineContent = { Text(ext.name) },
                        supportingContent = { Text("${ext.lang} · v${ext.versionName} · ${ext.sources.size} sources") },
                        trailingContent = { TextButton(onClick = { manager.uninstall(ext.pkgName) }) { Text("Uninstall") } },
                    )
                }
                Row(Modifier.padding(top = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(onClick = { nav.openTab(3) }) { Text("Add extension") }
                    OutlinedButton(onClick = { apkLauncher.launch(arrayOf("application/vnd.android.package-archive", "*/*")) }) {
                        Text("From APK file")
                    }
                }
                installStates["local"]?.let { st ->
                    Text(
                        when (st) {
                            InstallState.Downloading -> "Preparing…"
                            InstallState.Installing -> "Installing…"
                            is InstallState.Error -> "Error: ${st.message}"
                        },
                        modifier = Modifier.padding(top = 6.dp),
                    )
                }
            }

            Section("Downloads") {
                Text("${dEntries.count { it.status == app.zemon.data.DlStatus.DONE }} episodes · ${formatBytes(dm.totalBytes())}")
                val wifiOnly by dm.wifiOnly.collectAsState()
                val autoDelete by dm.autoDelete.collectAsState()
                val askQ by dm.askQuality.collectAsState()
                val defQ by dm.quality.collectAsState()
                val limit by dm.limitGb.collectAsState()
                @Composable
                fun SwitchRow(label: String, v: Boolean, on: (Boolean) -> Unit) = Row(
                    Modifier.fillMaxWidth().padding(top = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) { Text(label, modifier = Modifier.weight(1f)); Switch(checked = v, onCheckedChange = on) }
                SwitchRow("Download on Wi-Fi only", wifiOnly) { dm.setWifiOnly(it) }
                SwitchRow("Delete episodes after watching", autoDelete) { dm.setAutoDelete(it) }
                SwitchRow("Ask quality before downloading", askQ) { dm.setAskQuality(it) }
                Text("Default quality", modifier = Modifier.padding(top = 12.dp))
                androidx.compose.foundation.lazy.LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    items(listOf(-1, 0, 1080, 720, 480, 360)) { q ->
                        androidx.compose.material3.FilterChip(selected = defQ == q, onClick = { dm.setQuality(q) }, label = { Text(qualityLabel(q)) })
                    }
                }
                Text("Storage limit", modifier = Modifier.padding(top = 12.dp))
                androidx.compose.foundation.lazy.LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    items(listOf(0, 5, 10, 20, 50)) { g ->
                        androidx.compose.material3.FilterChip(selected = limit == g, onClick = { dm.setLimitGb(g) }, label = { Text(if (g == 0) "No limit" else "$g GB") })
                    }
                }
                val dlDir by dm.dir.collectAsState()
                val vols = remember { dm.volumes() }
                if (vols.size > 1) {
                    Text("Download location", modifier = Modifier.padding(top = 12.dp))
                    androidx.compose.foundation.lazy.LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        items(vols) { v ->
                            androidx.compose.material3.FilterChip(
                                selected = dlDir == v.dir.absolutePath, onClick = { dm.setDir(v.dir.absolutePath) },
                                label = { Text(v.label + " · " + formatBytes(v.dir.usableSpace) + " free") },
                            )
                        }
                    }
                    Text("Earlier downloads stay where they are.", color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                Row(Modifier.padding(top = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(onClick = { nav.push(Screen.Downloads) }) { Text("Open downloads") }
                    OutlinedButton(onClick = { dm.deleteAll() }) { Text("Delete all") }
                }
            }

            Section("Storage") {
                val scopeS = androidx.compose.runtime.rememberCoroutineScope()
                var cacheBytes by remember { mutableStateOf(-1L) }
                var tick by remember { mutableStateOf(0) }
                androidx.compose.runtime.LaunchedEffect(tick) {
                    cacheBytes = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
                        ctx.cacheDir.walkTopDown().filter { it.isFile }.sumOf { it.length() } +
                            (ctx.externalCacheDir?.walkTopDown()?.filter { it.isFile }?.sumOf { it.length() } ?: 0L)
                    }
                }
                Text("Cache (images, network): " + if (cacheBytes < 0) "…" else formatBytes(cacheBytes))
                Text("Downloaded episodes: " + formatBytes(dm.totalBytes()), color = MaterialTheme.colorScheme.onSurfaceVariant)
                Row(Modifier.padding(top = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(onClick = {
                        scopeS.launch {
                            kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
                                listOfNotNull(ctx.cacheDir, ctx.externalCacheDir).forEach { d ->
                                    d.listFiles()?.filter { it.name != "ext-downloads" }?.forEach { it.deleteRecursively() }
                                }
                            }
                            runCatching { coil3.SingletonImageLoader.get(ctx).memoryCache?.clear() }
                            tick++
                            toast("Cache cleared")
                        }
                    }) { Text("Clear cache") }
                    OutlinedButton(onClick = {
                        dm.setAutoDelete(true); dm.deleteWatched()
                        toast("Watched downloads deleted")
                    }) { Text("Delete watched downloads") }
                }
            }

            Section("Network") {
                val np = remember { Injekt.get<eu.kanade.tachiyomi.network.NetworkPreferences>() }
                var doh by remember { mutableStateOf(np.dohProvider().get()) }
                Text("DNS over HTTPS")
                androidx.compose.foundation.lazy.LazyRow(
                    Modifier.padding(vertical = 8.dp),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    items(listOf(-1 to "Off", 1 to "Cloudflare", 2 to "Google", 3 to "AdGuard", 4 to "Quad9")) { (v, n) ->
                        androidx.compose.material3.FilterChip(
                            selected = doh == v,
                            onClick = { doh = v; np.dohProvider().set(v); toast("Restart the app to apply") },
                            label = { Text(n) },
                        )
                    }
                }
                var ua by remember { mutableStateOf(np.defaultUserAgent().get()) }
                OutlinedTextField(
                    value = ua, onValueChange = { ua = it }, label = { Text("User-Agent") },
                    modifier = Modifier.fillMaxWidth().padding(top = 8.dp),
                )
                Row(Modifier.padding(top = 8.dp)) {
                    Button(onClick = { np.defaultUserAgent().set(ua.trim()); toast("Saved") }) { Text("Save") }
                    OutlinedButton(
                        onClick = { np.defaultUserAgent().delete(); ua = np.defaultUserAgent().get(); toast("Saved") },
                        modifier = Modifier.padding(start = 8.dp),
                    ) { Text("Reset") }
                }
            }

            Section("Cheat code") {
                val adultOn by store.adult.collectAsState()
                var code by remember { mutableStateOf("") }
                if (adultOn) {
                    Text("Hidden content is unlocked.", color = MaterialTheme.colorScheme.onSurfaceVariant)
                    OutlinedButton(onClick = { store.setAdult(false); toast("Hidden content locked") }, modifier = Modifier.padding(top = 8.dp)) {
                        Text("Lock again")
                    }
                } else {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        OutlinedTextField(
                            value = code, onValueChange = { code = it.filter { c -> c.isDigit() } },
                            label = { Text("Cheat code") }, singleLine = true,
                            visualTransformation = androidx.compose.ui.text.input.PasswordVisualTransformation(),
                            keyboardOptions = androidx.compose.foundation.text.KeyboardOptions(keyboardType = androidx.compose.ui.text.input.KeyboardType.NumberPassword),
                            modifier = Modifier.weight(1f),
                        )
                        Button(
                            onClick = {
                                if (code == "787898") { store.setAdult(true); toast("Unlocked") } else toast("Wrong code")
                                code = ""
                            },
                            modifier = Modifier.padding(start = 8.dp),
                        ) { Text("Apply") }
                    }
                }
            }

            Section("Backup & restore") {
                Text(
                    "Saves all profiles (library, favorites, history, look) and the extension repository URL to a file. " +
                        "Extensions and downloaded videos are not included.",
                    style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Row(Modifier.padding(top = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(onClick = {
                        backupLauncher.launch("zemon-backup-" + SimpleDateFormat("yyyyMMdd-HHmm", Locale.US).format(Date()) + ".json")
                    }) { Text("Create backup") }
                    OutlinedButton(onClick = { restoreLauncher.launch(arrayOf("application/json", "*/*")) }) { Text("Restore") }
                }
            }

            Section("Data") {
                val incognito by store.incognito.collectAsState()
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text("Incognito mode")
                        Text("Watch history is not saved.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    Switch(checked = incognito, onCheckedChange = { store.setIncognito(it) })
                }
                OutlinedButton(onClick = { nav.push(Screen.ErrorLog) }) { Text("Source error log") }
                OutlinedButton(onClick = { nav.push(Screen.Health) }) { Text("Source health check") }
                OutlinedButton(onClick = { nav.push(Screen.Stats) }) { Text("Statistics") }
                OutlinedButton(onClick = { nav.push(Screen.History) }) { Text("Watch history") }
                OutlinedButton(onClick = { store.clearHistory(); toast("History cleared") }) { Text("Clear watch history (this profile)") }
                Text(
                    "Zemon 0.4 · runs Aniyomi extensions",
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(top = 12.dp),
                )
            }
        }
    }

    if (newProfile || renaming != null) {
        AlertDialog(
            onDismissRequest = { newProfile = false; renaming = null },
            title = { Text(if (renaming != null) "Rename profile" else "New profile") },
            text = { OutlinedTextField(value = nameText, onValueChange = { nameText = it }, singleLine = true, label = { Text("Name") }) },
            confirmButton = {
                TextButton(onClick = {
                    val r = renaming
                    if (r != null) store.renameProfile(r, nameText) else store.switchProfile(store.addProfile(nameText).id)
                    newProfile = false; renaming = null
                }) { Text("OK") }
            },
            dismissButton = { TextButton(onClick = { newProfile = false; renaming = null }) { Text("Cancel") } },
        )
    }

    deleting?.let { id ->
        AlertDialog(
            onDismissRequest = { deleting = null },
            title = { Text("Delete profile?") },
            text = { Text("Its library, favorites and history will be removed.") },
            confirmButton = { TextButton(onClick = { store.deleteProfile(id); deleting = null }) { Text("Delete") } },
            dismissButton = { TextButton(onClick = { deleting = null }) { Text("Cancel") } },
        )
    }

    restoreText?.let { text ->
        AlertDialog(
            onDismissRequest = { restoreText = null },
            title = { Text("Restore backup?") },
            text = { Text("This replaces all current profiles, libraries and history with the backup.") },
            confirmButton = {
                TextButton(onClick = {
                    try {
                        store.importBackup(text)?.let { manager.repoUrl = it; manager.refreshAvailable() }
                        app.zemon.data.SettingsBackup.apply(store.lastImportedSettings)
                        toast("Restored")
                    } catch (e: Exception) {
                        toast("Invalid backup: ${e.message}")
                    }
                    restoreText = null
                }) { Text("Restore") }
            },
            dismissButton = { TextButton(onClick = { restoreText = null }) { Text("Cancel") } },
        )
    }
}

@Composable
private fun ColorSlider(label: String, value: Float, tint: Color, onChange: (Float) -> Unit) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text(label, modifier = Modifier.size(24.dp))
        Slider(
            value = value, onValueChange = onChange, modifier = Modifier.weight(1f),
            colors = SliderDefaults.colors(thumbColor = tint, activeTrackColor = tint),
        )
    }
}
