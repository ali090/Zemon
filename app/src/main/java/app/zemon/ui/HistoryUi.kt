package app.zemon.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import app.zemon.data.Store
import app.zemon.ext.ExtensionManager
import coil3.compose.AsyncImage
import coil3.network.httpHeaders
import coil3.request.ImageRequest

/** Everything the user watched, newest first, grouped by day, with search and delete. */
@Composable
fun HistoryScreen(manager: ExtensionManager, store: Store, nav: Nav) {
    val history by store.history.collectAsState()
    val installed by manager.installed.collectAsState()
    val sources = installed.flatMap { it.sources }.associateBy { it.id }
    var query by remember { mutableStateOf("") }
    var confirmClear by remember { mutableStateOf(false) }
    val ctx = LocalContext.current

    val zone = java.time.ZoneId.systemDefault()
    val today = java.time.LocalDate.now(zone)
    val shown = history
        .filter { query.isBlank() || it.animeTitle.contains(query, true) || it.episodeName.contains(query, true) }
        .sortedByDescending { it.updatedAt }
    val grouped = shown.groupBy { java.time.Instant.ofEpochMilli(it.updatedAt).atZone(zone).toLocalDate() }

    if (confirmClear) {
        AlertDialog(
            onDismissRequest = { confirmClear = false },
            title = { Text("Clear watch history?") },
            confirmButton = { TextButton(onClick = { store.clearHistory(); confirmClear = false }) { Text("Clear") } },
            dismissButton = { TextButton(onClick = { confirmClear = false }) { Text("Cancel") } },
        )
    }

    Column(Modifier.fillMaxSize()) {
        Bar("Watch history", nav.pop) {
            if (history.isNotEmpty()) IconButton(onClick = { confirmClear = true }) { Icon(Icons.Default.Delete, null) }
        }
        OutlinedTextField(
            value = query, onValueChange = { query = it },
            placeholder = { Text("Search history") },
            singleLine = true,
            modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 8.dp),
        )
        if (shown.isEmpty()) {
            ErrorText("No watch history yet.")
        } else {
            LazyColumn(Modifier.fillMaxSize()) {
                grouped.forEach { (day, list) ->
                    item(key = "day$day") {
                        SectionTitle(
                            when (day) {
                                today -> "Today"
                                today.minusDays(1) -> "Yesterday"
                                else -> day.toString()
                            },
                        )
                    }
                    items(list, key = { it.sourceId.toString() + "|" + it.animeUrl + "|" + it.episodeUrl }) { e ->
                        val headers = rememberHeaders(sources[e.sourceId])
                        ListItem(
                            colors = ListItemDefaults.colors(containerColor = Color.Transparent),
                            leadingContent = {
                                AsyncImage(
                                    model = ImageRequest.Builder(ctx).data(e.thumb).apply { headers?.let { httpHeaders(it) } }.build(),
                                    contentDescription = null,
                                    contentScale = ContentScale.Crop,
                                    modifier = Modifier.size(width = 48.dp, height = 68.dp).clip(RoundedCornerShape(8.dp)),
                                )
                            },
                            headlineContent = { Text(e.animeTitle, maxLines = 1) },
                            supportingContent = {
                                Column {
                                    Text(e.episodeName, maxLines = 1, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                    if (e.finished) Text("Watched", color = MaterialTheme.colorScheme.primary)
                                    else if (e.durationMs > 0) LinearProgressIndicator(progress = { e.fraction }, modifier = Modifier.fillMaxWidth().padding(top = 4.dp))
                                }
                            },
                            trailingContent = {
                                IconButton(onClick = { store.removeHistoryEntry(e) }) { Icon(Icons.Default.Close, null) }
                            },
                            modifier = Modifier.clickable { nav.push(Screen.Details(e.sourceId, e.toAnime())) },
                        )
                    }
                }
            }
        }
    }
}
