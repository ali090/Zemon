package app.zemon.ui

import androidx.compose.foundation.Image
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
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
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.graphics.drawable.toBitmap
import app.zemon.ext.ExtensionManager
import app.zemon.ext.InstallState
import java.util.Locale

private fun langName(code: String): String = when (code) {
    "all" -> "All"
    "multi" -> "Multi"
    else -> Locale.forLanguageTag(code).getDisplayLanguage(Locale.getDefault())
        .replaceFirstChar { it.uppercase() }.ifBlank { code }
}

@Composable
private fun ExtCard(content: @Composable androidx.compose.foundation.layout.RowScope.() -> Unit) {
    Row(
        Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 5.dp)
            .glass(RoundedCornerShape(18.dp), 0.8f, base = MaterialTheme.colorScheme.surface.copy(alpha = 0.6f))
            .padding(12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) { content() }
}

@Composable
private fun Heading(text: String, trailing: @Composable () -> Unit = {}) {
    Row(Modifier.fillMaxWidth().padding(start = 16.dp, end = 8.dp, top = 14.dp, bottom = 2.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(text, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
        trailing()
    }
}

@OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)
@Composable
fun ExtensionsTab(manager: ExtensionManager, modifier: Modifier) {
    val ctx = androidx.compose.ui.platform.LocalContext.current
    val installed by manager.installed.collectAsState()
    val available by manager.available.collectAsState()
    val states by manager.installer.states.collectAsState()
    val loading by manager.loadingRepo.collectAsState()
    val repoError by manager.repoError.collectAsState()
    val updates by manager.updates.collectAsState()
    var repos by remember { mutableStateOf(manager.repoUrls) }
    var repo by remember { mutableStateOf("") }
    var query by remember { mutableStateOf("") }
    var langSel by remember { mutableStateOf("all") }
    var showRepos by remember { mutableStateOf(false) }

    val installedPkgs = installed.associateBy { it.pkgName }
    val langs = remember(available) {
        val byCount = available.groupingBy { it.lang }.eachCount().entries.sortedByDescending { it.value }.map { it.key }
        listOf("all") + listOf("ar", "en").filter { it in byCount } + byCount.filter { it != "ar" && it != "en" }.take(14)
    }
    val shown = available.filter {
        (langSel == "all" || it.lang == langSel) && (query.isBlank() || it.name.contains(query, true))
    }

    var refreshing by remember { mutableStateOf(false) }
    androidx.compose.runtime.LaunchedEffect(refreshing) { if (refreshing) { kotlinx.coroutines.delay(1200); refreshing = false } }
    androidx.compose.material3.pulltorefresh.PullToRefreshBox(
        isRefreshing = refreshing,
        onRefresh = { refreshing = true; manager.refreshAvailable(); manager.reloadInstalled() },
        modifier = modifier.fillMaxSize(),
    ) {
    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(bottom = 24.dp)) {
        item {
            Row(Modifier.fillMaxWidth().padding(start = 16.dp, end = 8.dp, top = 16.dp), verticalAlignment = Alignment.CenterVertically) {
                Text("Extensions", style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
                if (loading) CircularProgressIndicator(Modifier.size(20.dp), strokeWidth = 2.dp)
                IconButton(onClick = { manager.refreshAvailable(); manager.reloadInstalled() }) { Icon(Icons.Default.Refresh, null) }
            }
        }

        item {
            OutlinedTextField(
                value = query, onValueChange = { query = it },
                placeholder = { Text("Search extensions") },
                leadingIcon = { Icon(Icons.Default.Search, null) },
                singleLine = true, shape = RoundedCornerShape(50),
                modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp),
            )
        }
        item {
            GlassChips(
                options = langs.map { Tr.t(LocalLang.current, langName(it)) },
                selected = langs.indexOf(langSel).coerceAtLeast(0),
                onSelect = { langSel = langs[it] },
            )
        }
        repoError?.let { err -> item { Text(err, color = MaterialTheme.colorScheme.error, modifier = Modifier.padding(16.dp)) } }

        if (updates.isNotEmpty()) {
            item {
                Heading("Updates available (${updates.size})") {
                    Button(onClick = { manager.updateAll() }) { Text("Update all") }
                }
            }
            items(updates, key = { "u" + it.pkgName }) { ext ->
                val have = installedPkgs[ext.pkgName]
                ExtCard {
                    Column(Modifier.weight(1f)) {
                        Text(ext.name, fontWeight = FontWeight.SemiBold, maxLines = 1)
                        Text("v${have?.versionName}  >  v${ext.versionName}", fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    FilledTonalButton(onClick = { manager.install(ext) }) { Text("Update") }
                }
            }
        }

        item { Heading("Installed (${installed.size})") }
        if (installed.isEmpty()) {
            item { Text("Nothing installed yet.", color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp)) }
        }
        items(installed, key = { "i" + it.pkgName }) { ext ->
            ExtCard {
                ext.icon?.let { Image(it.toBitmap(96, 96).asImageBitmap(), null, Modifier.size(44.dp).clip(RoundedCornerShape(12.dp))) }
                    ?: Avatar(ext.name, 44.dp)
                Column(Modifier.weight(1f).padding(start = 12.dp)) {
                    Text(ext.name, fontWeight = FontWeight.SemiBold, maxLines = 1)
                    Text(
                        "${langName(ext.lang)}  ·  v${ext.versionName}  ·  ${ext.sources.size} sources",
                        fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1,
                    )
                }
                val cfg = ext.sources.firstOrNull { app.zemon.SourcePrefsActivity.isConfigurable(it) }
                if (cfg != null) IconButton(onClick = { app.zemon.SourcePrefsActivity.open(ctx, cfg.id) }) { Icon(Icons.Default.Settings, null) }
                IconButton(onClick = { manager.uninstall(ext.pkgName) }) { Icon(Icons.Default.Delete, null, tint = MaterialTheme.colorScheme.error) }
            }
        }

        item { Heading("Available (${shown.size})") }
        items(shown, key = { "a" + it.pkgName }) { ext ->
            val have = installedPkgs[ext.pkgName]
            val st = states[ext.pkgName]
            ExtCard {
                Avatar(ext.name, 44.dp)
                Column(Modifier.weight(1f).padding(start = 12.dp)) {
                    Text(ext.name, fontWeight = FontWeight.SemiBold, maxLines = 1)
                    Text(
                        when (st) {
                            InstallState.Downloading -> "Downloading…"
                            InstallState.Installing -> "Installing…"
                            is InstallState.Error -> "Error: ${st.message}"
                            null -> "${langName(ext.lang)}  ·  v${ext.versionName}" + if (ext.isNsfw) "  ·  18+" else ""
                        },
                        fontSize = 12.sp, maxLines = 2,
                        color = if (st is InstallState.Error) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                val upToDate = have != null && have.versionCode >= ext.versionCode
                val busy = st == InstallState.Downloading || st == InstallState.Installing
                if (busy) CircularProgressIndicator(Modifier.size(24.dp), strokeWidth = 2.dp)
                else FilledTonalButton(enabled = !upToDate, onClick = { manager.install(ext) }) {
                    Text(if (have == null) "Install" else if (upToDate) "Installed" else "Update")
                }
            }
        }

        item {
            Heading("Repositories (${repos.size})") {
                IconButton(onClick = { showRepos = !showRepos }) {
                    Icon(if (showRepos) Icons.Default.ExpandLess else Icons.Default.ExpandMore, null)
                }
            }
        }
        if (showRepos) item {
            Column(Modifier.padding(horizontal = 16.dp)) {
                repos.forEach { r ->
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                        androidx.compose.material3.Text(r, Modifier.weight(1f), maxLines = 2, style = MaterialTheme.typography.bodySmall)
                        TextButton(onClick = {
                            repos = repos - r
                            manager.repoUrls = repos
                            manager.refreshAvailable()
                        }) { Text("Remove") }
                    }
                }
                OutlinedTextField(
                    value = repo, onValueChange = { repo = it }, label = { Text("Add repository URL") },
                    singleLine = true, modifier = Modifier.fillMaxWidth(),
                )
                Row(Modifier.padding(top = 8.dp)) {
                    Button(onClick = {
                        if (repo.isNotBlank()) { repos = (repos + repo.trim()).distinct(); manager.repoUrls = repos; repo = "" }
                        manager.refreshAvailable()
                    }) { Text("Load repo") }
                    OutlinedButton(onClick = { manager.reloadInstalled() }, modifier = Modifier.padding(start = 8.dp)) {
                        Text("Reload installed")
                    }
                }
            }
        }
    }
    }
}
