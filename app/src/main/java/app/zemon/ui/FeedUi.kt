package app.zemon.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import eu.kanade.tachiyomi.animesource.AnimeCatalogueSource
import eu.kanade.tachiyomi.animesource.model.SAnime
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout

private class FeedItem(val sourceId: Long, val sourceName: String, val anime: SAnime)

/** Per-kind cache so switching tabs does not reload every source. kind 0 = popular, 1 = latest. */
private object FeedCache {
    val data = HashMap<Int, Map<Long, List<FeedItem>>>()
}

/** One page of Popular / Latest from every installed source, interleaved into a single grid. */
@Composable
fun FeedTab(sources: List<AnimeCatalogueSource>, nav: Nav, modifier: Modifier = Modifier) {
    var kind by remember { mutableIntStateOf(0) }
    var tick by remember { mutableIntStateOf(0) }
    var loading by remember { mutableStateOf(false) }
    var loaded by remember { mutableStateOf<Map<Long, List<FeedItem>>>(FeedCache.data[0].orEmpty()) }
    val headers = remember(sources) { sources.associate { it.id to it.imageHeaders() } }
    val key = sources.joinToString(",") { it.id.toString() }

    LaunchedEffect(kind, tick, key) {
        val cached = FeedCache.data[kind]
        if (cached != null) { loaded = cached; return@LaunchedEffect }
        loaded = emptyMap()
        loading = true
        val acc = HashMap<Long, List<FeedItem>>()
        try {
            val gate = Semaphore(4)
            coroutineScope {
                sources.map { s ->
                    async {
                        gate.withPermit {
                            try {
                                val page = withContext(Dispatchers.IO) {
                                    withTimeout(25_000) { if (kind == 0) s.getPopularAnime(1) else s.getLatestUpdates(1) }
                                }
                                acc[s.id] = page.animes.take(20).map { FeedItem(s.id, s.name, it) }
                                loaded = HashMap(acc)
                            } catch (e: Throwable) {
                                e.rethrowIfCancelled()
                                if (e !is kotlinx.coroutines.TimeoutCancellationException) app.zemon.data.logError(s.name, "feed", e)
                            }
                        }
                    }
                }.awaitAll()
            }
            FeedCache.data[kind] = HashMap(acc)
        } finally {
            loading = false
        }
    }

    // round-robin merge so one source does not fill the whole page
    val merged = remember(loaded) {
        val lists = loaded.values.map { it.iterator() }
        val out = ArrayList<FeedItem>()
        var any = true
        while (any) {
            any = false
            for (it in lists) if (it.hasNext()) { out.add(it.next()); any = true }
        }
        out
    }

    Column(modifier.fillMaxSize()) {
        Row(Modifier.fillMaxWidth().padding(horizontal = 12.dp), verticalAlignment = Alignment.CenterVertically) {
            Row(Modifier.weight(1f), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FilterChip(selected = kind == 0, onClick = { kind = 0 }, label = { Text("Popular") })
                FilterChip(selected = kind == 1, onClick = { kind = 1 }, label = { Text("Latest") })
            }
            IconButton(onClick = { FeedCache.data.remove(kind); tick++ }, enabled = !loading) { Icon(Icons.Default.Refresh, null) }
        }
        if (loading) LinearProgressIndicator(Modifier.fillMaxWidth())
        if (merged.isEmpty() && !loading) {
            ErrorText("Nothing loaded. Check the source health page.")
        } else {
            LazyVerticalGrid(
                columns = GridCells.Adaptive(posterMin()),
                contentPadding = PaddingValues(12.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
                modifier = Modifier.fillMaxSize(),
            ) {
                items(merged, key = { "${it.sourceId}|${it.anime.url}" }) { f ->
                    PosterCard(
                        title = f.anime.title, thumb = f.anime.thumbnail_url, headers = headers[f.sourceId],
                        badge = f.sourceName.take(14),
                        onClick = { nav.push(Screen.Details(f.sourceId, f.anime)) },
                    )
                }
            }
        }
    }
}
