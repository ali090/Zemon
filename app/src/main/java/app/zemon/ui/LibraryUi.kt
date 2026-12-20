package app.zemon.ui

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.combinedClickable
import androidx.compose.ui.draw.clip
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import coil3.network.httpHeaders
import androidx.compose.material.icons.Icons
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.SortByAlpha
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.zemon.data.LibraryEntry
import app.zemon.data.Store
import app.zemon.ext.ExtensionManager

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun LibraryTab(manager: ExtensionManager, store: Store, modifier: Modifier, nav: Nav) {
    val library by store.library.collectAsState()
    val installed by manager.installed.collectAsState()
    val sourceById = installed.flatMap { it.sources }.associateBy { it.id }
    var onlyFav by remember { mutableStateOf(false) }
    var showDl by remember { mutableStateOf(false) }
    val sort by store.libSort.collectAsState()
    val listMode by store.libList.collectAsState()
    val history by store.history.collectAsState()
    var sortMenu by remember { mutableStateOf(false) }
    var onlyStarted by remember { mutableStateOf(false) }
    var query by remember { mutableStateOf("") }
    var menuFor by remember { mutableStateOf<LibraryEntry?>(null) }

    val libCount = library.count { it.inLibrary }
    val favCount = library.count { it.favorite }
    val shown = library
        .filter { if (onlyFav) it.favorite else it.inLibrary }
        .filter { query.isBlank() || it.title.contains(query, ignoreCase = true) }
        .filter { e ->
            !onlyStarted || history.any { it.sourceId == e.sourceId && it.animeUrl == e.url && !it.finished }
        }
        .let { l ->
            when (sort) {
                "alpha" -> l.sortedBy { it.title.lowercase() }
                "oldest" -> l.sortedBy { it.addedAt }
                "watched" -> {
                    val last = history.groupBy { it.sourceId to it.animeUrl }.mapValues { (_, v) -> v.maxOf { it.updatedAt } }
                    l.sortedByDescending { last[it.sourceId to it.url] ?: 0L }
                }
                else -> l.sortedByDescending { it.addedAt }
            }
        }

    Column(modifier.fillMaxSize()) {
        Row(Modifier.padding(horizontal = 12.dp, vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            FilterChip(selected = !onlyFav && !showDl, onClick = { onlyFav = false; showDl = false }, label = { Text("Library $libCount") })
            FilterChip(
                selected = onlyFav && !showDl, onClick = { onlyFav = true; showDl = false }, label = { Text("Favorites $favCount") },
                leadingIcon = { Icon(Icons.Default.Favorite, null, Modifier.size(16.dp)) },
                modifier = Modifier.padding(start = 8.dp),
            )
            FilterChip(
                selected = showDl, onClick = { showDl = true }, label = { Text("Downloads") },
                leadingIcon = { Icon(Icons.Default.Download, null, Modifier.size(16.dp)) },
                modifier = Modifier.padding(start = 8.dp),
            )
            Box(Modifier.weight(1f))
            Box {
                IconButton(onClick = { sortMenu = true }) {
                    Icon(if (sort == "alpha") Icons.Default.SortByAlpha else Icons.Default.Schedule, null)
                }
                DropdownMenu(expanded = sortMenu, onDismissRequest = { sortMenu = false }) {
                    listOf(
                        "added" to "Recently added", "oldest" to "Oldest first",
                        "alpha" to "A-Z", "watched" to "Last watched",
                    ).forEach { (k, label) ->
                        DropdownMenuItem(
                            text = { Text((if (sort == k) "✓ " else "") + label) },
                            onClick = { store.setLibSort(k); sortMenu = false },
                        )
                    }
                    DropdownMenuItem(
                        text = { Text((if (onlyStarted) "✓ " else "") + "In progress only") },
                        onClick = { onlyStarted = !onlyStarted; sortMenu = false },
                    )
                    DropdownMenuItem(
                        text = { Text(if (listMode) "Grid view" else "List view") },
                        onClick = { store.setLibList(!listMode); sortMenu = false },
                    )
                }
            }
        }
        if (showDl) {
            DownloadsContent(manager, nav)
        } else {
        OutlinedTextField(
            value = query, onValueChange = { query = it },
            placeholder = { Text("Search in ${if (onlyFav) "favorites" else "library"}") },
            singleLine = true,
            modifier = Modifier.fillMaxWidth().padding(start = 12.dp, end = 12.dp, top = 12.dp),
        )
        if (shown.isEmpty()) {
            ErrorText(
                when {
                    query.isNotBlank() -> "Nothing matches “$query”."
                    onlyFav -> "No favorites yet. Tap the heart on an anime page."
                    else -> "Library is empty. Tap the bookmark on an anime page."
                },
            )
        } else if (listMode) {
            androidx.compose.foundation.lazy.LazyColumn(
                contentPadding = PaddingValues(12.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.fillMaxSize(),
            ) {
                items(shown, key = { it.sourceId.toString() + it.url }) { e ->
                    val lctx = androidx.compose.ui.platform.LocalContext.current
                    val hdr = rememberHeaders(sourceById[e.sourceId])
                    Box {
                        Row(
                            Modifier.fillMaxWidth()
                                .clip(androidx.compose.foundation.shape.RoundedCornerShape(12.dp))
                                .glass(androidx.compose.foundation.shape.RoundedCornerShape(12.dp))
                                .combinedClickable(
                                    onLongClick = { menuFor = e },
                                    onClick = { nav.push(Screen.Details(e.sourceId, e.toAnime())) },
                                )
                                .padding(8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            coil3.compose.AsyncImage(
                                model = coil3.request.ImageRequest.Builder(lctx).data(e.thumb)
                                    .apply { hdr?.let { httpHeaders(it) } }.build(),
                                contentDescription = null,
                                contentScale = androidx.compose.ui.layout.ContentScale.Crop,
                                modifier = Modifier.size(width = 52.dp, height = 74.dp)
                                    .clip(androidx.compose.foundation.shape.RoundedCornerShape(8.dp)),
                            )
                            Column(Modifier.padding(start = 12.dp).weight(1f)) {
                                Text(e.title, maxLines = 2, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis)
                                sourceById[e.sourceId]?.let {
                                    Text(it.name, color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 12.sp)
                                }
                            }
                            if (e.favorite) Icon(Icons.Default.Favorite, null, Modifier.size(18.dp), tint = MaterialTheme.colorScheme.primary)
                        }
                        DropdownMenu(expanded = menuFor == e, onDismissRequest = { menuFor = null }) {
                            DropdownMenuItem(
                                text = { Text(if (e.favorite) "Remove from favorites" else "Add to favorites") },
                                onClick = { store.toggleFavorite(e.sourceId, e.toAnime()); menuFor = null },
                            )
                            DropdownMenuItem(
                                text = { Text("Remove from library", color = MaterialTheme.colorScheme.error) },
                                onClick = { store.removeFromLibrary(e); menuFor = null },
                            )
                        }
                    }
                }
            }
        } else {
            LazyVerticalGrid(
                columns = GridCells.Adaptive(posterMin()),
                contentPadding = PaddingValues(12.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
                modifier = Modifier.fillMaxSize(),
            ) {
                items(shown, key = { it.sourceId.toString() + it.url }) { e ->
                    Box {
                        PosterCard(
                            title = e.title, thumb = e.thumb, headers = rememberHeaders(sourceById[e.sourceId]),
                            badge = if (e.favorite) "Fav" else null,
                            onLongClick = { menuFor = e },
                            onClick = { nav.push(Screen.Details(e.sourceId, e.toAnime())) },
                        )
                        DropdownMenu(expanded = menuFor == e, onDismissRequest = { menuFor = null }) {
                            DropdownMenuItem(
                                text = { Text(if (e.favorite) "Remove from favorites" else "Add to favorites") },
                                onClick = { store.toggleFavorite(e.sourceId, e.toAnime()); menuFor = null },
                            )
                            DropdownMenuItem(
                                text = { Text("Remove from library", color = MaterialTheme.colorScheme.error) },
                                onClick = { store.removeFromLibrary(e); menuFor = null },
                            )
                        }
                    }
                }
            }
        }
        }
    }
}
