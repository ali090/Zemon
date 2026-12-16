package app.zemon.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import app.zemon.data.DlStatus
import app.zemon.data.DownloadManager
import app.zemon.ext.ExtensionManager
import uy.kohesive.injekt.Injekt
import uy.kohesive.injekt.api.get

@Composable
fun DownloadsScreen(manager: ExtensionManager, nav: Nav) {
    val dm = remember { Injekt.get<DownloadManager>() }
    val entries by dm.entries.collectAsState()
    val progress by dm.progress.collectAsState()
    val installed by manager.installed.collectAsState()
    val sources = installed.flatMap { it.sources }.associateBy { it.id }

    Column(Modifier.fillMaxSize()) {
        Bar("Downloads", nav.pop)
        Row(
            Modifier.fillMaxWidth().padding(horizontal = 16.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                "${entries.count { it.status == DlStatus.DONE }} downloaded · ${formatBytes(dm.totalBytes())}",
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.weight(1f),
            )
            if (entries.isNotEmpty()) TextButton(onClick = { dm.deleteAll() }) { Text("Delete all") }
        }
        if (entries.isEmpty()) {
            ErrorText("No downloads yet. Tap the download icon next to an episode.")
        } else {
            LazyColumn(Modifier.fillMaxSize()) {
                items(entries.sortedByDescending { it.status == DlStatus.DOWNLOADING }, key = { it.id }) { e ->
                    ListItem(
                        colors = ListItemDefaults.colors(containerColor = Color.Transparent),
                        headlineContent = { Text(e.animeTitle, maxLines = 1) },
                        supportingContent = {
                            Column {
                                Text(
                                    when (e.status) {
                                        DlStatus.DONE -> "${e.episodeName} · ${formatBytes(e.sizeBytes)}"
                                        DlStatus.FAILED -> "${e.episodeName} · ${e.error ?: "Failed"}"
                                        DlStatus.QUEUED -> "${e.episodeName} · queued"
                                        DlStatus.DOWNLOADING -> "${e.episodeName} · downloading"
                                    },
                                    maxLines = 2,
                                    color = if (e.status == DlStatus.FAILED) MaterialTheme.colorScheme.error else Color.Unspecified,
                                )
                                if (e.status == DlStatus.DOWNLOADING) {
                                    val p = progress[e.id]
                                    if (p != null) LinearProgressIndicator(progress = { p }, modifier = Modifier.fillMaxWidth().padding(top = 4.dp))
                                    else LinearProgressIndicator(modifier = Modifier.fillMaxWidth().padding(top = 4.dp))
                                }
                            }
                        },
                        trailingContent = {
                            Row {
                                if (e.status == DlStatus.DONE) {
                                    IconButton(onClick = {
                                        nav.push(Screen.Watch(e.sourceId, e.toAnime(), listOf(e.toEpisode()), 0))
                                    }) { Icon(Icons.Default.PlayArrow, null) }
                                }
                                if (e.status == DlStatus.FAILED) {
                                    val src = sources[e.sourceId]
                                    if (src != null) IconButton(onClick = { dm.retry(src, e) }) { Icon(Icons.Default.Refresh, null) }
                                }
                                IconButton(onClick = { dm.cancelOrDelete(e.id) }) {
                                    Icon(if (e.status == DlStatus.DONE || e.status == DlStatus.FAILED) Icons.Default.Delete else Icons.Default.Close, null)
                                }
                            }
                        },
                        modifier = Modifier.clickable(enabled = e.status == DlStatus.DONE) {
                            nav.push(Screen.Watch(e.sourceId, e.toAnime(), listOf(e.toEpisode()), 0))
                        },
                    )
                }
            }
        }
    }
}
