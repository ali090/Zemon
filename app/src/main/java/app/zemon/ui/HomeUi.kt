package app.zemon.ui

import androidx.compose.foundation.clickable
import coil3.network.httpHeaders
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.background
import androidx.compose.ui.draw.clip
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Extension
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Checkbox
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import app.zemon.data.Store
import app.zemon.ext.ExtensionManager
import eu.kanade.tachiyomi.animesource.AnimeSource
import eu.kanade.tachiyomi.animesource.model.SAnime
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** Keeps the Home rows between tab switches. */
object HomeCache {
    val popular = mutableStateMapOf<Long, List<SAnime>>()
    val errors = mutableStateMapOf<Long, String>()
}

@Composable
fun HomeTab(manager: ExtensionManager, store: Store, modifier: Modifier, nav: Nav) {
    val installed by manager.installed.collectAsState()
    val history by store.history.collectAsState()
    val library by store.library.collectAsState()
    val homeAll by store.homeAll.collectAsState()
    val homeSel by store.homeSources.collectAsState()
    val profiles by store.profiles.collectAsState()
    val activeId by store.activeId.collectAsState()
    val sources = installed.flatMap { it.sources }
    val sourceById = sources.associateBy { it.id }
    val shownSources = if (homeAll) sources else sources.filter { it.id in homeSel }
    val continueList = remember(history) { store.continueWatching() }
    val favorites = library.filter { it.favorite }
    var showPicker by remember { mutableStateOf(false) }
    var showProfiles by remember { mutableStateOf(false) }

    LazyColumn(modifier.fillMaxSize()) {
        item {
            Row(
                Modifier.fillMaxWidth().padding(start = 16.dp, end = 4.dp, top = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(Modifier.weight(1f)) {
                    val who = profiles.firstOrNull { it.id == activeId }?.name.orEmpty()
                    val hour = java.util.Calendar.getInstance().get(java.util.Calendar.HOUR_OF_DAY)
                    val greet = when { hour < 5 -> "Good night"; hour < 12 -> "Good morning"; hour < 18 -> "Good afternoon"; else -> "Good evening" }
                    Text(
                        Tr.t(LocalLang.current, greet).let { g -> if (who.isBlank()) g else "$g، $who" },
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Text(
                        "Zemon",
                        style = MaterialTheme.typography.headlineMedium,
                        fontWeight = FontWeight.ExtraBold,
                        color = MaterialTheme.colorScheme.primary,
                    )
                }
                IconButton(onClick = { showPicker = true }) { Icon(Icons.Default.Extension, null) }
                IconButton(onClick = { nav.push(Screen.Downloads) }) { Icon(Icons.Default.Download, null) }
                IconButton(onClick = { nav.push(Screen.Settings) }) { Icon(Icons.Default.Settings, null) }
                Avatar(
                    profiles.firstOrNull { it.id == activeId }?.name.orEmpty(),
                    modifier = Modifier.padding(horizontal = 8.dp).clickable { showProfiles = true },
                )
            }
        }

        if (continueList.isNotEmpty()) {
            item {
                val hero = continueList.first()
                Box(
                    Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp)
                        .height(210.dp)
                        .clip(androidx.compose.foundation.shape.RoundedCornerShape(22.dp))
                        .background(MaterialTheme.colorScheme.surfaceVariant)
                        .clickable { nav.push(Screen.Details(hero.sourceId, hero.toAnime())) },
                ) {
                    val heroCtx = androidx.compose.ui.platform.LocalContext.current
                    val heroHeaders = rememberHeaders(sourceById[hero.sourceId])
                    coil3.compose.AsyncImage(
                        model = coil3.request.ImageRequest.Builder(heroCtx).data(hero.thumb)
                            .apply { heroHeaders?.let { httpHeaders(it) } }.build(),
                        contentDescription = null,
                        contentScale = androidx.compose.ui.layout.ContentScale.Crop,
                        modifier = Modifier.fillMaxSize(),
                    )
                    Box(
                        Modifier.fillMaxSize().background(
                            androidx.compose.ui.graphics.Brush.verticalGradient(
                                listOf(androidx.compose.ui.graphics.Color.Transparent, androidx.compose.ui.graphics.Color(0xE6000000)),
                            ),
                        ),
                    )
                    Column(Modifier.align(Alignment.BottomStart).padding(16.dp)) {
                        Text("Continue watching", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary)
                        Text(
                            hero.animeTitle, maxLines = 2, color = androidx.compose.ui.graphics.Color.White,
                            style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold,
                        )
                        Text(hero.episodeName, maxLines = 1, color = androidx.compose.ui.graphics.Color(0xCCFFFFFF), style = MaterialTheme.typography.bodySmall)
                        androidx.compose.material3.Button(
                            onClick = { nav.push(Screen.Details(hero.sourceId, hero.toAnime())) },
                            modifier = Modifier.padding(top = 8.dp),
                        ) {
                            Icon(Icons.Default.PlayArrow, null)
                            Text("Watch now", modifier = Modifier.padding(start = 4.dp))
                        }
                    }
                }
            }
            item { SectionTitle("Continue watching") }
            item {
                PosterRow(continueList, key = { it.sourceId.toString() + it.animeUrl }) { h ->
                    PosterCard(
                        title = h.animeTitle,
                        thumb = h.thumb,
                        headers = rememberHeaders(sourceById[h.sourceId]),
                        subtitle = h.episodeName,
                        progress = h.fraction,
                        onClick = { nav.push(Screen.Details(h.sourceId, h.toAnime())) },
                    )
                }
            }
        }

        if (favorites.isNotEmpty()) {
            item { SectionTitle("Favorites") }
            item {
                PosterRow(favorites, key = { it.sourceId.toString() + it.url }) { e ->
                    PosterCard(
                        title = e.title, thumb = e.thumb, headers = rememberHeaders(sourceById[e.sourceId]),
                        onClick = { nav.push(Screen.Details(e.sourceId, e.toAnime())) },
                    )
                }
            }
        }

        if (sources.isEmpty()) {
            item {
                Text(
                    "No sources yet. Open the Extensions tab and install one.",
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(16.dp),
                )
            }
        } else if (shownSources.isEmpty()) {
            item {
                Text(
                    "No extension selected for Home. Tap the extensions button above to choose.",
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(16.dp),
                )
            }
        }

        items(shownSources, key = { "src" + it.id }) { source -> SourceRow(source, nav) }
    }

    if (showPicker) {
        val exts by manager.installed.collectAsState()
        AlertDialog(
            onDismissRequest = { showPicker = false },
            confirmButton = { TextButton(onClick = { showPicker = false }) { Text("Done") } },
            title = { Text("Extensions on Home") },
            text = {
                androidx.compose.foundation.lazy.LazyColumn {
                    item {
                        Row(
                            Modifier.fillMaxWidth().padding(vertical = 4.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                        ) {
                            Text("Show all extensions")
                            Switch(checked = homeAll, onCheckedChange = { store.setHomeAll(it) })
                        }
                        HorizontalDivider()
                    }
                    if (exts.isEmpty()) item { Text("No extensions installed.", modifier = Modifier.padding(8.dp)) }
                    exts.forEach { ext ->
                        item(key = "e" + ext.pkgName) {
                            Text(
                                "${ext.name}  ·  ${ext.lang}",
                                color = MaterialTheme.colorScheme.primary,
                                style = MaterialTheme.typography.labelLarge,
                                modifier = Modifier.padding(top = 8.dp),
                            )
                        }
                        items(ext.sources, key = { "s" + it.id }) { s ->
                            val checked = homeAll || s.id in homeSel
                            ListItem(
                                colors = ListItemDefaults.colors(containerColor = Color.Transparent),
                                headlineContent = { Text(s.name + if (s.lang != ext.lang) " (${s.lang})" else "") },
                                trailingContent = {
                                    Checkbox(
                                        checked = checked, enabled = !homeAll,
                                        onCheckedChange = { on -> store.setHomeSources(if (on) homeSel + s.id else homeSel - s.id) },
                                    )
                                },
                                modifier = Modifier.clickable(enabled = !homeAll) {
                                    store.setHomeSources(if (s.id in homeSel) homeSel - s.id else homeSel + s.id)
                                },
                            )
                        }
                    }
                }
            },
        )
    }

    if (showProfiles) {
        AlertDialog(
            onDismissRequest = { showProfiles = false },
            confirmButton = { TextButton(onClick = { showProfiles = false; nav.push(Screen.Settings) }) { Text("Manage") } },
            dismissButton = { TextButton(onClick = { showProfiles = false }) { Text("Close") } },
            title = { Text("Switch profile") },
            text = {
                androidx.compose.foundation.layout.Column {
                    profiles.forEach { p ->
                        ListItem(
                            colors = ListItemDefaults.colors(containerColor = Color.Transparent),
                            leadingContent = { Avatar(p.name) },
                            headlineContent = {
                                Text(p.name, color = if (p.id == activeId) MaterialTheme.colorScheme.primary else Color.Unspecified)
                            },
                            modifier = Modifier.clickable { store.switchProfile(p.id); showProfiles = false },
                        )
                    }
                }
            },
        )
    }
}

@Composable
private fun SourceRow(source: AnimeSource, nav: Nav) {
    LaunchedEffect(source.id) {
        if (HomeCache.popular.containsKey(source.id) || HomeCache.errors.containsKey(source.id)) return@LaunchedEffect
        try {
            HomeCache.popular[source.id] = withContext(Dispatchers.IO) { source.getPopularAnime(1).animes.take(20) }
        } catch (e: Throwable) {
            if (e is kotlinx.coroutines.CancellationException) throw e
            HomeCache.errors[source.id] = e.readable()
        }
    }
    Row(
        Modifier.fillMaxWidth().clickable { nav.push(Screen.Source(source.id)) }.padding(end = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        SectionTitle("${source.name}  ·  ${source.lang}", Modifier.weight(1f))
        Icon(Icons.Default.ChevronRight, null)
    }
    val items = HomeCache.popular[source.id]
    val err = HomeCache.errors[source.id]
    when {
        items != null -> {
            val headers = rememberHeaders(source)
            PosterRow(items, key = { it.url }) { a ->
                PosterCard(
                    title = a.title, thumb = a.thumbnail_url, headers = headers,
                    onClick = { nav.push(Screen.Details(source.id, a)) },
                )
            }
        }
        err != null -> Text(
            err, color = MaterialTheme.colorScheme.error, maxLines = 2,
            style = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(horizontal = 16.dp),
        )
        else -> Text("Loading…", modifier = Modifier.padding(horizontal = 16.dp), color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}
