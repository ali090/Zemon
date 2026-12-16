package app.zemon.ui

import androidx.compose.foundation.clickable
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
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.height
import androidx.compose.material3.Card
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import app.zemon.ext.ExtensionManager
import coil3.compose.AsyncImage
import coil3.network.httpHeaders
import coil3.request.ImageRequest
import eu.kanade.tachiyomi.animesource.AnimeSource
import eu.kanade.tachiyomi.animesource.model.AnimeFilterList
import eu.kanade.tachiyomi.animesource.model.SAnime
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@Composable
fun BrowseTab(manager: ExtensionManager, modifier: Modifier, onOpen: (Long) -> Unit) {
    val installed by manager.installed.collectAsState()
    val sources = installed.flatMap { ext -> ext.sources.map { ext to it } }
    if (sources.isEmpty()) {
        ErrorText("No sources yet. Install an extension from the Extensions tab.", modifier)
        return
    }
    LazyColumn(modifier.fillMaxSize()) {
        items(sources, key = { (_, s) -> s.id }) { (ext, s) ->
            ListItem(
                headlineContent = { Text(s.name) },
                supportingContent = { Text("${s.lang}  •  ${ext.name} ${ext.versionName}") },
                modifier = Modifier.clickable { onOpen(s.id) },
            )
        }
    }
}

@Composable
fun SourceScreen(manager: ExtensionManager, sourceId: Long, onBack: () -> Unit, onOpen: (SAnime) -> Unit) {
    val installed by manager.installed.collectAsState()
    val source: AnimeSource? = installed.flatMap { it.sources }.firstOrNull { it.id == sourceId }
    if (source == null) {
        Column { Bar("Source", onBack); ErrorText("Source not found") }
        return
    }

    val scope = rememberCoroutineScope()
    val items = remember { mutableStateListOf<SAnime>() }
    var page by remember { mutableStateOf(1) }
    var hasNext by remember { mutableStateOf(true) }
    var loading by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    var latest by remember { mutableStateOf(false) }
    var queryText by remember { mutableStateOf("") }
    var query by remember { mutableStateOf("") }

    suspend fun loadPage() {
        if (loading) return
        loading = true
        error = null
        try {
            val result = withContext(Dispatchers.IO) {
                when {
                    query.isNotBlank() -> source.getSearchAnime(page, query, AnimeFilterList())
                    latest -> source.getLatestUpdates(page)
                    else -> source.getPopularAnime(page)
                }
            }
            items.addAll(result.animes)
            hasNext = result.hasNextPage
            page++
        } catch (e: Throwable) {
            error = e.readable()
        } finally {
            loading = false
        }
    }

    LaunchedEffect(latest, query) {
        items.clear(); page = 1; hasNext = true
        loadPage()
    }

    Column(Modifier.fillMaxSize()) {
        Bar(source.name, onBack)
        OutlinedTextField(
            value = queryText,
            onValueChange = { queryText = it },
            placeholder = { Text("Search") },
            singleLine = true,
            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
            keyboardActions = KeyboardActions(onSearch = { query = queryText.trim() }),
            modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp),
        )
        Row(Modifier.padding(horizontal = 12.dp)) {
            FilterChip(selected = !latest, onClick = { latest = false; query = ""; queryText = "" }, label = { Text("Popular") })
            if (source.supportsLatest) {
                FilterChip(
                    selected = latest, onClick = { latest = true; query = ""; queryText = "" },
                    label = { Text("Latest") }, modifier = Modifier.padding(start = 8.dp),
                )
            }
        }
        error?.let { Text(it, color = androidx.compose.material3.MaterialTheme.colorScheme.error, modifier = Modifier.padding(12.dp)) }
        if (items.isEmpty() && loading) {
            Loading()
        } else {
            val ctx = LocalContext.current
            val headers = remember(source) { source.imageHeaders() }
            LazyVerticalGrid(
                columns = GridCells.Adaptive(110.dp),
                contentPadding = PaddingValues(8.dp),
                modifier = Modifier.fillMaxSize(),
            ) {
                itemsIndexed(items) { index, anime ->
                    if (index >= items.size - 4 && hasNext && !loading && error == null) {
                        LaunchedEffect(page) { loadPage() }
                    }
                    Card(Modifier.padding(4.dp).clickable { onOpen(anime) }) {
                        AsyncImage(
                            model = ImageRequest.Builder(ctx).data(anime.thumbnail_url).httpHeaders(headers).build(),
                            contentDescription = null,
                            contentScale = ContentScale.Crop,
                            modifier = Modifier.fillMaxWidth().aspectRatio(2f / 3f),
                        )
                        Text(anime.title, maxLines = 2, modifier = Modifier.padding(6.dp).height(40.dp))
                    }
                }
            }
        }
    }
}
