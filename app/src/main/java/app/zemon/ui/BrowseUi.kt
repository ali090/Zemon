package app.zemon.ui

import uy.kohesive.injekt.Injekt
import uy.kohesive.injekt.api.get

import androidx.compose.foundation.clickable
import androidx.compose.material3.TextButton
import androidx.compose.material.icons.filled.Close
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.FilterList
import androidx.compose.material.icons.filled.Language
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Star
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.itemsIndexed
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.FilterChip
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import app.zemon.ext.ExtensionManager
import eu.kanade.tachiyomi.animesource.AnimeSource
import eu.kanade.tachiyomi.animesource.model.AnimeFilterList
import eu.kanade.tachiyomi.animesource.model.SAnime
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext

/** Browse tab: global search across every installed source + the source list. */
@Composable
fun BrowseTab(manager: ExtensionManager, modifier: Modifier, nav: Nav) {
    val store = remember { uy.kohesive.injekt.Injekt.get<app.zemon.data.Store>() }
    val searches by store.searches.collectAsState()
    val installed by manager.installed.collectAsState()
    val pinned by store.pinned.collectAsState()
    val sources = installed.flatMap { ext -> ext.sources.map { ext to it } }.sortedByDescending { (_, s) -> s.id in pinned }
    var text by remember { mutableStateOf("") }
    var query by remember { mutableStateOf("") }
    var feedMode by remember { mutableStateOf(false) }

    Column(modifier.fillMaxSize()) {
        OutlinedTextField(
            value = text,
            onValueChange = { text = it; if (it.isBlank()) query = "" },
            placeholder = { Text("Search all sources") },
            singleLine = true,
            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
            keyboardActions = KeyboardActions(onSearch = { query = text.trim(); store.addSearch(query) }),
            modifier = Modifier.fillMaxWidth().padding(12.dp),
        )
        // history / suggestions while typing
        if (query.isBlank() && searches.isNotEmpty()) {
            val shown = searches.filter { text.isBlank() || it.contains(text, true) }.take(8)
            if (shown.isNotEmpty()) {
                androidx.compose.foundation.layout.Row(
                    Modifier.padding(horizontal = 12.dp),
                    verticalAlignment = androidx.compose.ui.Alignment.CenterVertically,
                ) {
                    androidx.compose.foundation.lazy.LazyRow(
                        Modifier.weight(1f),
                        horizontalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(6.dp),
                    ) {
                        items(shown, key = { "s$it" }) { s ->
                            androidx.compose.material3.InputChip(
                                selected = false,
                                onClick = { text = s; query = s; store.addSearch(s) },
                                label = { androidx.compose.material3.Text(s) },
                                trailingIcon = {
                                    androidx.compose.material3.Icon(
                                        androidx.compose.material.icons.Icons.Default.Close, null,
                                        Modifier.size(16.dp).clickable { store.removeSearch(s) },
                                    )
                                },
                            )
                        }
                    }
                    TextButton(onClick = { store.clearSearches() }) { Text("Clear") }
                }
            }
        }
        if (query.isBlank() && sources.isNotEmpty()) {
            Row(Modifier.padding(horizontal = 12.dp, vertical = 4.dp), horizontalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(8.dp)) {
                androidx.compose.material3.FilterChip(selected = !feedMode, onClick = { feedMode = false }, label = { Text("Sources") })
                androidx.compose.material3.FilterChip(selected = feedMode, onClick = { feedMode = true }, label = { Text("New & Popular") })
            }
        }
        if (query.isNotBlank()) {
            GlobalSearch(sources.map { it.second }, query, nav)
        } else if (feedMode && sources.isNotEmpty()) {
            FeedTab(sources.map { it.second }.filterIsInstance<eu.kanade.tachiyomi.animesource.AnimeCatalogueSource>(), nav)
        } else if (sources.isEmpty()) {
            ErrorText("No sources yet. Install an extension from the Extensions tab.")
        } else {
            LazyColumn(Modifier.fillMaxSize()) {
                items(sources, key = { (_, s) -> "b" + s.id }) { (ext, s) ->
                    ListItem(
                        headlineContent = { Text(s.name) },
                        supportingContent = { Text("${s.lang}  •  ${ext.name} ${ext.versionName}") },
                        trailingContent = {
                            androidx.compose.material3.IconButton(onClick = { store.togglePin(s.id) }) {
                                androidx.compose.material3.Icon(
                                    Icons.Default.Star, null,
                                    tint = if (s.id in pinned) MaterialTheme.colorScheme.primary
                                    else MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.4f),
                                )
                            }
                        },
                        modifier = Modifier.clickable { nav.push(Screen.Source(s.id)) },
                    )
                }
            }
        }
    }
}

@Composable
fun SearchScreen(manager: app.zemon.ext.ExtensionManager, query: String, nav: Nav) {
    val installed by manager.installed.collectAsState()
    val sources = installed.flatMap { it.sources }.filterIsInstance<eu.kanade.tachiyomi.animesource.AnimeCatalogueSource>()
    Column(Modifier.fillMaxSize()) {
        Bar("Search: $query", nav.pop)
        GlobalSearch(sources, query, nav)
    }
}

@Composable
private fun GlobalSearch(sources: List<AnimeSource>, query: String, nav: Nav) {
    val results = remember(query, sources.size) { mutableStateMapOf<Long, List<SAnime>>() }
    val errors = remember(query, sources.size) { mutableStateMapOf<Long, String>() }

    LaunchedEffect(query, sources.size) {
        val gate = Semaphore(4)
        coroutineScope {
            sources.map { s ->
                async {
                    gate.withPermit {
                        try {
                            results[s.id] = withContext(Dispatchers.IO) {
                                s.getSearchAnime(1, query, AnimeFilterList()).animes.take(24)
                            }
                        } catch (e: Throwable) {
                            e.rethrowIfCancelled()
                            app.zemon.data.logError(s.name, "search", e)
                            errors[s.id] = e.readable()
                        }
                    }
                }
            }.awaitAll()
        }
    }

    val done = results.size + errors.size
    LazyColumn(Modifier.fillMaxSize()) {
        item {
            Text(
                if (done < sources.size) "Searching… $done/${sources.size}" else "Done · ${results.values.count { it.isNotEmpty() }} sources with results",
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp),
            )
        }
        items(sources.filter { results[it.id].orEmpty().isNotEmpty() }, key = { "r" + it.id }) { s ->
            Row(Modifier.fillMaxWidth().clickable { nav.push(Screen.Source(s.id, query)) }) {
                SectionTitle("${s.name}  ·  ${s.lang}")
            }
            val headers = rememberHeaders(s)
            PosterRow(results[s.id].orEmpty(), key = { it.url }) { a ->
                PosterCard(
                    title = a.title, thumb = a.thumbnail_url, headers = headers,
                    onClick = { nav.push(Screen.Details(s.id, a)) },
                )
            }
        }
    }
}

@Composable
fun SourceScreen(manager: ExtensionManager, sourceId: Long, initialQuery: String, nav: Nav) {
    val installed by manager.installed.collectAsState()
    val source: AnimeSource? = installed.flatMap { it.sources }.firstOrNull { it.id == sourceId }
    if (source == null) {
        Column { Bar("Source", nav.pop); ErrorText("Source not found") }
        return
    }

    val items = remember { mutableStateListOf<SAnime>() }
    var page by remember { mutableStateOf(1) }
    var hasNext by remember { mutableStateOf(true) }
    var loading by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    var latest by remember { mutableStateOf(false) }
    var queryText by remember { mutableStateOf(initialQuery) }
    var query by remember { mutableStateOf(initialQuery) }
    var reloadTick by remember { mutableStateOf(0) }
    var filters by remember(source) { mutableStateOf(runCatching { source.getFilterList() }.getOrDefault(AnimeFilterList())) }
    var useFilters by remember { mutableStateOf(false) }
    var showFilters by remember { mutableStateOf(false) }
    val ctx = androidx.compose.ui.platform.LocalContext.current
    val store = remember { uy.kohesive.injekt.Injekt.get<app.zemon.data.Store>() }

    suspend fun loadPage() {
        if (loading) return
        loading = true
        error = null
        try {
            val result = withContext(Dispatchers.IO) {
                when {
                    query.isNotBlank() || useFilters -> source.getSearchAnime(page, query, filters)
                    latest -> source.getLatestUpdates(page)
                    else -> source.getPopularAnime(page)
                }
            }
            items.addAll(result.animes)
            hasNext = result.hasNextPage
            page++
        } catch (e: Throwable) {
            e.rethrowIfCancelled()
            app.zemon.data.logError(source.name, "browse", e)
            error = e.readable()
        } finally {
            loading = false
        }
    }

    LaunchedEffect(latest, query, reloadTick) {
        items.clear(); page = 1; hasNext = true
        loadPage()
    }

    Column(Modifier.fillMaxSize()) {
        Bar(source.name, nav.pop) {
            if (source is eu.kanade.tachiyomi.animesource.online.AnimeHttpSource) {
                androidx.compose.material3.IconButton(onClick = { nav.push(Screen.Web(source.baseUrl)) }) {
                    androidx.compose.material3.Icon(androidx.compose.material.icons.Icons.Default.Language, null)
                }
            }
            if (filters.isNotEmpty()) {
                androidx.compose.material3.IconButton(onClick = { showFilters = true }) {
                    androidx.compose.material3.Icon(androidx.compose.material.icons.Icons.Default.FilterList, null)
                }
            }
            if (app.zemon.SourcePrefsActivity.isConfigurable(source)) {
                androidx.compose.material3.IconButton(onClick = { app.zemon.SourcePrefsActivity.open(ctx, sourceId) }) {
                    androidx.compose.material3.Icon(androidx.compose.material.icons.Icons.Default.Settings, null)
                }
            }
        }
        OutlinedTextField(
            value = queryText,
            onValueChange = { queryText = it },
            placeholder = { Text("Search") },
            singleLine = true,
            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
            keyboardActions = KeyboardActions(onSearch = { query = queryText.trim(); store.addSearch(query) }),
            modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp),
        )
        Row(Modifier.padding(horizontal = 12.dp)) {
            FilterChip(selected = !latest && query.isBlank() && !useFilters, onClick = { latest = false; useFilters = false; query = ""; queryText = ""; reloadTick++ }, label = { Text("Popular") })
            if (source.supportsLatest) {
                FilterChip(
                    selected = latest && query.isBlank() && !useFilters, onClick = { latest = true; useFilters = false; query = ""; queryText = ""; reloadTick++ },
                    label = { Text("Latest") }, modifier = Modifier.padding(start = 8.dp),
                )
            }
        }
        if (showFilters) {
            FilterDialog(
                filters = filters,
                onApply = { useFilters = true; showFilters = false; reloadTick++ },
                onReset = { filters = runCatching { source.getFilterList() }.getOrDefault(AnimeFilterList()); useFilters = false; showFilters = false; reloadTick++ },
                onDismiss = { showFilters = false },
            )
        }
        error?.let { e ->
            if (items.isEmpty()) ErrorWithActions(e, source, nav) { reloadTick++ }
            else Text(e, color = MaterialTheme.colorScheme.error, modifier = Modifier.padding(12.dp))
        }
        if (items.isEmpty() && loading) {
            Loading()
        } else {
            val headers = rememberHeaders(source)
            LazyVerticalGrid(
                columns = GridCells.Adaptive(posterMin()),
                contentPadding = PaddingValues(12.dp),
                horizontalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(10.dp),
                verticalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(10.dp),
                modifier = Modifier.fillMaxSize(),
            ) {
                itemsIndexed(items) { index, anime ->
                    if (index >= items.size - 4 && hasNext && !loading && error == null) {
                        LaunchedEffect(page) { loadPage() }
                    }
                    PosterCard(
                        title = anime.title, thumb = anime.thumbnail_url, headers = headers,
                        onClick = { nav.push(Screen.Details(sourceId, anime)) },
                    )
                }
            }
        }
    }
}
