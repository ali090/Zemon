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
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Tune
import androidx.compose.ui.unit.sp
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
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.material.icons.filled.History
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
    var version by mutableIntStateOf(0)
    val popular = mutableStateMapOf<Long, List<SAnime>>()
    val errors = mutableStateMapOf<Long, String>()
}

@OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)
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
    val pinned by store.pinned.collectAsState()
    val incognito by store.incognito.collectAsState()
    val shownSources = (if (homeAll) sources else sources.filter { it.id in homeSel }).sortedByDescending { it.id in pinned }
    val continueList = remember(history) { store.continueWatching() }
    val favorites = library.filter { it.favorite }
    var showPicker by remember { mutableStateOf(false) }
    var showProfiles by remember { mutableStateOf(false) }
    var removing by remember { mutableStateOf<app.zemon.data.HistoryEntry?>(null) }

    var chip by remember { mutableStateOf(0) } // 0 = All, otherwise index+1 into shownSources
    val lang = LocalLang.current
    val heroItems = remember(continueList, shownSources.size, HomeCache.popular.size, installed) {
        val out = ArrayList<HeroItem>()
        continueList.take(2).forEach { hh ->
            out.add(HeroItem(hh.sourceId, sourceById[hh.sourceId]?.name.orEmpty(), hh.toAnime().also { a -> if (a.thumbnail_url == null) a.thumbnail_url = hh.thumb }, "Continue watching"))
        }
        val lists = shownSources.mapNotNull { s -> HomeCache.popular[s.id]?.let { s to it } }
        var i = 0
        while (out.size < 6 && lists.any { it.second.size > i }) {
            lists.forEach { (s, l) ->
                if (out.size < 6 && l.size > i && out.none { it.sourceId == s.id && it.anime.url == l[i].url }) {
                    out.add(HeroItem(s.id, s.name, l[i], "Now streaming"))
                }
            }
            i++
        }
        out
    }

    val safe by app.zemon.data.SafeMode.active.collectAsState()
    var refreshing by remember { mutableStateOf(false) }
    LaunchedEffect(refreshing) { if (refreshing) { kotlinx.coroutines.delay(900); refreshing = false } }
    androidx.compose.material3.pulltorefresh.PullToRefreshBox(
        isRefreshing = refreshing,
        onRefresh = { refreshing = true; HomeCache.popular.clear(); HomeCache.errors.clear(); HomeCache.version++ },
        modifier = modifier.fillMaxSize(),
    ) {
    LazyColumn(Modifier.fillMaxSize()) {
        if (safe) item {
            Column(
                Modifier.fillMaxWidth().padding(16.dp)
                    .glass(androidx.compose.foundation.shape.RoundedCornerShape(18.dp), base = MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.5f))
                    .padding(16.dp),
            ) {
                Text("Safe mode", fontWeight = FontWeight.Bold)
                Text(
                    "The app crashed because of an extension, so extensions were not loaded.",
                    style = MaterialTheme.typography.bodySmall,
                )
                app.zemon.data.SafeMode.culpritName?.let {
                    Text("Suspected: $it", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error)
                }
                Row(Modifier.padding(top = 8.dp)) {
                    androidx.compose.material3.Button(onClick = {
                        app.zemon.data.SafeMode.active.value = false
                        manager.reloadInstalled()
                    }) { Text("Load extensions") }
                    app.zemon.data.SafeMode.culpritPkg?.let { pkg ->
                        androidx.compose.material3.OutlinedButton(
                            onClick = { manager.uninstall(pkg); app.zemon.data.SafeMode.culpritPkg = null },
                            modifier = Modifier.padding(start = 8.dp),
                        ) { Text("Uninstall suspect") }
                    }
                }
            }
        }
        item {
            Row(
                Modifier.fillMaxWidth().padding(start = 8.dp, end = 16.dp, top = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                IconButton(onClick = { nav.openTab(1) }) { Icon(Icons.Default.Search, null) }
                IconButton(onClick = { nav.push(Screen.History) }) { Icon(Icons.Default.History, null) }
                Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
                    val who = profiles.firstOrNull { it.id == activeId }?.name.orEmpty()
                    val hour = java.util.Calendar.getInstance().get(java.util.Calendar.HOUR_OF_DAY)
                    val greet = when { hour < 5 -> "Good night"; hour < 12 -> "Good morning"; hour < 18 -> "Good afternoon"; else -> "Good evening" }
                    Text(
                        Tr.t(lang, greet).let { g -> if (who.isBlank()) g else "$g, $who" },
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    BrandTitle()
                    if (incognito) Text("Incognito", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary)
                }
                Avatar(
                    profiles.firstOrNull { it.id == activeId }?.name.orEmpty(),
                    size = 38.dp,
                    modifier = Modifier.clickable { showProfiles = true },
                )
            }
        }

        if (heroItems.isNotEmpty()) {
            item {
                HeroCarousel(
                    items = heroItems,
                    headersOf = { id -> sourceById[id]?.imageHeaders() },
                    inList = { hi -> library.any { it.sourceId == hi.sourceId && it.url == hi.anime.url && it.inLibrary } },
                    onOpen = { hi -> nav.push(Screen.Details(hi.sourceId, hi.anime)) },
                    onList = { hi -> store.toggleLibrary(hi.sourceId, hi.anime) },
                )
            }
        }

        if (shownSources.isNotEmpty()) {
            item {
                GlassChips(
                    options = listOf(Tr.t(lang, "All")) + shownSources.map { it.name },
                    selected = chip.coerceAtMost(shownSources.size),
                    onSelect = { chip = it },
                    trailing = { IconButton(onClick = { showPicker = true }) { Icon(Icons.Default.Tune, null) } },
                )
            }
        }

        item {
            val genres = listOf(
                "Action", "Adventure", "Comedy", "Drama", "Fantasy", "Romance", "Sci-Fi",
                "Slice of Life", "Horror", "Mecha", "Sports", "Isekai",
            )
            GlassChips(options = genres, selected = -1, onSelect = { nav.push(Screen.Search(genres[it])) })
        }

        if (continueList.isNotEmpty()) {
            item { SectionTitle("Continue watching") }
            item {
                PosterRow(continueList, key = { it.sourceId.toString() + it.animeUrl }) { hh ->
                    GlassPosterCard(
                        title = hh.animeTitle, subtitle = hh.episodeName, thumb = hh.thumb,
                        headers = rememberHeaders(sourceById[hh.sourceId]), progress = hh.fraction,
                        onLongClick = { removing = hh },
                        onClick = { nav.push(Screen.Details(hh.sourceId, hh.toAnime())) },
                    )
                }
            }
        }

        if (favorites.isNotEmpty()) {
            item { SectionTitle("Favorites") }
            item {
                PosterRow(favorites, key = { it.sourceId.toString() + it.url }) { e ->
                    GlassPosterCard(
                        title = e.title, subtitle = sourceById[e.sourceId]?.name, thumb = e.thumb,
                        headers = rememberHeaders(sourceById[e.sourceId]),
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

        val rows = if (chip == 0) shownSources else shownSources.getOrNull(chip - 1)?.let { listOf(it) } ?: shownSources
        items(rows, key = { "src" + it.id }) { source -> SourceRow(source, nav) }
    }
    }

    removing?.let { hh ->
        AlertDialog(
            onDismissRequest = { removing = null },
            title = { Text("Remove from continue watching?") },
            text = { Text(hh.animeTitle, maxLines = 2) },
            confirmButton = {
                TextButton(onClick = { store.removeFromContinue(hh.sourceId, hh.animeUrl); removing = null }) { Text("Remove") }
            },
            dismissButton = { TextButton(onClick = { removing = null }) { Text("Cancel") } },
        )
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
            confirmButton = { TextButton(onClick = { showProfiles = false; nav.openTab(4) }) { Text("Manage") } },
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
    LaunchedEffect(source.id, HomeCache.version) {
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
        Text("See all", color = MaterialTheme.colorScheme.primary, fontSize = 14.sp, modifier = Modifier.padding(end = 8.dp))
    }
    val items = HomeCache.popular[source.id]
    val err = HomeCache.errors[source.id]
    when {
        items != null -> {
            val headers = rememberHeaders(source)
            PosterRow(items, key = { it.url }) { a ->
                GlassPosterCard(
                    title = a.title,
                    subtitle = a.genre?.split(',')?.map { it.trim() }?.filter { it.isNotEmpty() }?.take(2)?.joinToString(", ") ?: source.name,
                    thumb = a.thumbnail_url, headers = headers,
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
