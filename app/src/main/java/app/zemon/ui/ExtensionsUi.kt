package app.zemon.ui

import androidx.compose.foundation.Image
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Button
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.unit.dp
import androidx.core.graphics.drawable.toBitmap
import app.zemon.ext.ExtensionManager
import app.zemon.ext.InstallState

@Composable
fun ExtensionsTab(manager: ExtensionManager, modifier: Modifier) {
    val installed by manager.installed.collectAsState()
    val available by manager.available.collectAsState()
    val states by manager.installer.states.collectAsState()
    val loading by manager.loadingRepo.collectAsState()
    val repoError by manager.repoError.collectAsState()
    var repo by remember { mutableStateOf(manager.repoUrl) }
    var filter by remember { mutableStateOf("") }

    val installedPkgs = installed.associateBy { it.pkgName }
    val shown = available.filter {
        filter.isBlank() || it.name.contains(filter, true) || it.lang.equals(filter, true)
    }

    LazyColumn(modifier.fillMaxSize()) {
        item {
            Column(Modifier.padding(12.dp)) {
                OutlinedTextField(
                    value = repo, onValueChange = { repo = it }, label = { Text("Repository URL") },
                    modifier = Modifier.fillMaxWidth(),
                )
                Row {
                    Button(onClick = { manager.repoUrl = repo.trim(); manager.refreshAvailable() }) { Text("Load repo") }
                    OutlinedButton(onClick = { manager.reloadInstalled() }, modifier = Modifier.padding(start = 8.dp)) {
                        Text("Reload installed")
                    }
                }
                repoError?.let { Text(it, color = MaterialTheme.colorScheme.error) }
                if (loading) Text("Loading…")
            }
        }
        item { Text("Installed (${installed.size})", style = MaterialTheme.typography.titleSmall, modifier = Modifier.padding(12.dp)) }
        items(installed, key = { "i" + it.pkgName }) { ext ->
            ListItem(
                leadingContent = {
                    ext.icon?.let { Image(it.toBitmap(96, 96).asImageBitmap(), null, Modifier.size(40.dp)) }
                },
                headlineContent = { Text(ext.name) },
                supportingContent = { Text("${ext.lang} • v${ext.versionName} • ${ext.sources.size} sources") },
                trailingContent = { TextButton(onClick = { manager.uninstall(ext.pkgName) }) { Text("Uninstall") } },
            )
        }
        item {
            Column(Modifier.padding(12.dp)) {
                Text("Available (${available.size})", style = MaterialTheme.typography.titleSmall)
                OutlinedTextField(
                    value = filter, onValueChange = { filter = it }, label = { Text("Filter (name or language code, e.g. ar)") },
                    singleLine = true, modifier = Modifier.fillMaxWidth(),
                )
            }
        }
        items(shown, key = { "a" + it.pkgName }) { ext ->
            val have = installedPkgs[ext.pkgName]
            val st = states[ext.pkgName]
            ListItem(
                headlineContent = { Text(ext.name) },
                supportingContent = {
                    Text(
                        when (st) {
                            InstallState.Downloading -> "Downloading…"
                            InstallState.Installing -> "Installing…"
                            is InstallState.Error -> "Error: ${st.message}"
                            null -> "${ext.lang} • v${ext.versionName}" + if (ext.isNsfw) " • 18+" else ""
                        },
                    )
                },
                trailingContent = {
                    val upToDate = have != null && have.versionCode >= ext.versionCode
                    TextButton(
                        enabled = !upToDate && st != InstallState.Downloading && st != InstallState.Installing,
                        onClick = { manager.install(ext) },
                    ) { Text(if (have == null) "Install" else if (upToDate) "Installed" else "Update") }
                },
            )
        }
    }
}
