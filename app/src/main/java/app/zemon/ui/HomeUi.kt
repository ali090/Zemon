package app.zemon.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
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
    val sources = installed.flatMap { it.sources }
    val sourceById = sources.associateBy { it.id }
    val continueList = remember(history) { store.continueWatching() }
    val favorites = library.filter { it.favorite }

    LazyColumn(modifier.fillMaxSize()) {
        item {
            Row(
                Modifier.fillMaxWidth().padding(start = 16.dp, end = 4.dp, top = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    "Zemon",
                    style = MaterialTheme.typography.headlineMedium,
                    fontWeight = FontWeight.ExtraBold,
                    color = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.weight(1f),
                )
                IconButton(onClick = { nav.push(Screen.Settings) }) { Icon(Icons.Default.Settings, null) }
            }
        }

        if (continueList.isNotEmpty()) {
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
        }

        items(sources, key = { "src" + it.id }) { source -> SourceRow(source, nav) }
    }
}

@Composable
private fun SourceRow(source: AnimeSource, nav: Nav) {
    LaunchedEffect(source.id) {
        if (HomeCache.popular.containsKey(source.id) || HomeCache.errors.containsKey(source.id)) return@LaunchedEffect
        try {
            HomeCache.popular[source.id] = withContext(Dispatchers.IO) { source.getPopularAnime(1).animes.take(20) }
        } catch (e: Throwable) {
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
