package app.zemon.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import app.zemon.ext.ExtensionManager
import coil3.compose.AsyncImage
import coil3.network.httpHeaders
import coil3.request.ImageRequest
import eu.kanade.tachiyomi.animesource.model.SAnime
import eu.kanade.tachiyomi.animesource.model.SEpisode
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

@Composable
fun DetailsScreen(
    manager: ExtensionManager,
    sourceId: Long,
    initial: SAnime,
    onBack: () -> Unit,
    onWatch: (SEpisode) -> Unit,
) {
    val installed by manager.installed.collectAsState()
    val source = installed.flatMap { it.sources }.firstOrNull { it.id == sourceId }
    var anime by remember { mutableStateOf(initial) }
    var episodes by remember { mutableStateOf<List<SEpisode>?>(null) }
    var error by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(source) {
        if (source == null) return@LaunchedEffect
        try {
            // Same call Aniyomi's UpdateAnimeFromRemote makes.
            val update = withContext(Dispatchers.IO) {
                source.getAnimeEpisodeUpdate(initial, emptyList(), fetchDetails = true, fetchEpisodes = true)
            }
            anime = update.anime
            episodes = update.episodes
        } catch (e: Throwable) {
            error = e.readable()
        }
    }

    Column(Modifier.fillMaxSize()) {
        Bar(anime.title, onBack)
        val eps = episodes
        when {
            error != null -> ErrorText(error!!)
            eps == null -> Loading()
            else -> LazyColumn(Modifier.fillMaxSize()) {
                item {
                    Row(Modifier.padding(12.dp)) {
                        val ctx = LocalContext.current
                        val headers = remember(source) { source?.imageHeaders() }
                        AsyncImage(
                            model = ImageRequest.Builder(ctx).data(anime.thumbnail_url)
                                .apply { headers?.let { httpHeaders(it) } }.build(),
                            contentDescription = null,
                            contentScale = ContentScale.Crop,
                            modifier = Modifier.size(width = 110.dp, height = 165.dp),
                        )
                        Column(Modifier.padding(start = 12.dp)) {
                            Text(anime.title, style = MaterialTheme.typography.titleMedium)
                            anime.genre?.let { Text(it, style = MaterialTheme.typography.bodySmall) }
                            anime.description?.let {
                                Text(it, style = MaterialTheme.typography.bodySmall, maxLines = 8)
                            }
                        }
                    }
                    HorizontalDivider()
                    Text("${eps.size} episodes", modifier = Modifier.padding(12.dp))
                }
                items(eps) { ep ->
                    ListItem(
                        headlineContent = { Text(ep.name) },
                        supportingContent = if (ep.scanlator != null) { { Text(ep.scanlator!!) } } else null,
                        modifier = Modifier.fillMaxWidth().clickable { onWatch(ep) },
                    )
                }
            }
        }
    }
}
