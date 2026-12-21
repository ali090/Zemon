package app.zemon.ui

import androidx.compose.foundation.clickable
import androidx.compose.material3.TextButton
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Bookmark
import androidx.compose.material.icons.filled.BookmarkBorder
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.FavoriteBorder
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.OpenInBrowser
import androidx.compose.material.icons.filled.SwapVert
import androidx.compose.material3.Button
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.material.icons.filled.Search
import androidx.compose.ui.unit.sp
import androidx.compose.foundation.background
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import app.zemon.data.DlStatus
import app.zemon.data.DownloadManager
import app.zemon.data.Store
import uy.kohesive.injekt.Injekt
import uy.kohesive.injekt.api.get
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.DownloadDone
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material3.CircularProgressIndicator
import app.zemon.ext.ExtensionManager
import coil3.compose.AsyncImage
import coil3.network.httpHeaders
import coil3.request.ImageRequest
import eu.kanade.tachiyomi.animesource.model.SAnime
import eu.kanade.tachiyomi.animesource.model.SEpisode
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * Extensions return a *new* SAnime from getAnimeDetails that usually has no url/title set
 * (the app is expected to merge it into the existing entry, like Aniyomi's copyFrom).
 */
private fun mergeAnime(base: SAnime, remote: SAnime): SAnime {
    fun <T> safe(f: () -> T): T? = runCatching(f).getOrNull()
    return base.copy().also { m ->
        safe { remote.title }?.takeIf { it.isNotBlank() }?.let { m.title = it }
        safe { remote.thumbnail_url }?.takeIf { it.isNotBlank() }?.let { m.thumbnail_url = it }
        safe { remote.background_url }?.takeIf { it.isNotBlank() }?.let { m.background_url = it }
        safe { remote.author }?.takeIf { it.isNotBlank() }?.let { m.author = it }
        safe { remote.artist }?.takeIf { it.isNotBlank() }?.let { m.artist = it }
        safe { remote.description }?.takeIf { it.isNotBlank() }?.let { m.description = it }
        safe { remote.genre }?.takeIf { it.isNotBlank() }?.let { m.genre = it }
        safe { remote.status }?.takeIf { it != 0 }?.let { m.status = it }
    }
}

/** Episodes in playback order (oldest first). Extensions usually return newest first. */
private fun playbackOrder(eps: List<SEpisode>): List<SEpisode> {
    if (eps.size < 2) return eps
    val first = eps.first().episode_number
    val last = eps.last().episode_number
    return if (first > last || (first == last)) eps.reversed() else eps
}

@Composable
fun DetailsScreen(manager: ExtensionManager, store: Store, sourceId: Long, initial: SAnime, nav: Nav) {
    val installed by manager.installed.collectAsState()
    val library by store.library.collectAsState()
    val history by store.history.collectAsState()
    val dm = remember { Injekt.get<DownloadManager>() }
    val dEntries by dm.entries.collectAsState()
    val dProgress by dm.progress.collectAsState()
    val askQuality by dm.askQuality.collectAsState()
    val defaultQuality by dm.quality.collectAsState()
    var pendingDl by remember { mutableStateOf<List<SEpisode>?>(null) }
    val source = installed.flatMap { it.sources }.firstOrNull { it.id == sourceId }

    var anime by remember { mutableStateOf(initial) }
    var ordered by remember { mutableStateOf<List<SEpisode>?>(null) }
    var error by remember { mutableStateOf<String?>(null) }
    var reload by remember { mutableStateOf(0) }
    var descending by remember { mutableStateOf(true) }
    var expandDesc by remember { mutableStateOf(false) }
    var unwatchedOnly by remember { mutableStateOf(false) }
    var hideFiller by remember { mutableStateOf(false) }
    val epHeaders = rememberHeaders(source)
    var menu by remember { mutableStateOf(false) }
    var jumpDialog by remember { mutableStateOf(false) }
    var showCover by remember { mutableStateOf(false) }
    var jumpText by remember { mutableStateOf("") }
    val listState = androidx.compose.foundation.lazy.rememberLazyListState()
    val uiScope = androidx.compose.runtime.rememberCoroutineScope()
    var epMenu by remember { mutableStateOf<SEpisode?>(null) }
    val ctxD = LocalContext.current
    val langD = LocalLang.current

    LaunchedEffect(source, reload) {
        if (source == null) return@LaunchedEffect
        try {
            // The same call Aniyomi's UpdateAnimeFromRemote makes.
            val update = withContext(Dispatchers.IO) {
                source.getAnimeEpisodeUpdate(initial, emptyList(), fetchDetails = true, fetchEpisodes = true)
            }
            anime = mergeAnime(initial, update.anime)
            ordered = playbackOrder(update.episodes)
        } catch (e: Throwable) {
            e.rethrowIfCancelled()
            app.zemon.data.logError(source.name, "details", e)
            error = e.readable()
        }
    }

    val entry = library.firstOrNull { it.sourceId == sourceId && it.url == anime.url }
    val watched = history.filter { it.sourceId == sourceId && it.animeUrl == anime.url }.associateBy { it.episodeUrl }
    val last = watched.values.maxByOrNull { it.updatedAt }

    epMenu?.let { ep ->
        val isWatched = watched[ep.url]?.finished == true
        androidx.compose.material3.AlertDialog(
            onDismissRequest = { epMenu = null },
            title = { Text(ep.name, maxLines = 2) },
            text = {
                Column {
                    TextButton(onClick = { copyText(ctxD, ep.name, langD); epMenu = null }) { Text("Copy name") }
                    TextButton(onClick = { store.setWatched(sourceId, anime, ep, !isWatched); epMenu = null }) {
                        Text(if (isWatched) "Mark as unwatched" else "Mark as watched")
                    }
                    ordered?.let { all ->
                        TextButton(onClick = {
                            val idx = all.indexOfFirst { it.url == ep.url }
                            if (idx >= 0) store.setWatchedMany(sourceId, anime, all.take(idx + 1), true)
                            epMenu = null
                        }) { Text("Mark this and previous as watched") }
                    }
                }
            },
            confirmButton = { TextButton(onClick = { epMenu = null }) { Text("Close") } },
        )
    }

    if (showCover) {
        anime.thumbnail_url?.takeIf { it.isNotBlank() }?.let { u ->
            CoverDialog(u, rememberHeaders(source), source, anime.title) { showCover = false }
        }
    }

    Column(Modifier.fillMaxSize()) {
        Bar(anime.title, nav.pop)
        val eps = ordered
        when {
            error != null -> ErrorWithActions(error!!, source, nav) { error = null; reload++ }
            eps == null -> Loading()
            else -> {
                val resumeIndex = remember(eps, last) {
                    if (last == null) 0 else {
                        val i = eps.indexOfFirst { it.url == last.episodeUrl }
                        if (i < 0) 0 else if (last.finished && i + 1 < eps.size) i + 1 else i
                    }
                }
                val ordered2 = eps.filter { (!unwatchedOnly || watched[it.url]?.finished != true) && (!hideFiller || !it.fillermark) }
                val shown = if (descending) ordered2.asReversed() else ordered2
                fun doDownload(list: List<SEpisode>, q: Int) {
                    if (source == null) return
                    list.forEach { ep -> if (dEntries.none { it.id == "$sourceId|${ep.url}" && it.status != DlStatus.FAILED && it.status != DlStatus.PAUSED }) dm.enqueue(source, anime, ep, q) }
                }
                fun download(list: List<SEpisode>) {
                    if (list.isEmpty()) return
                    if (askQuality) pendingDl = list else doDownload(list, defaultQuality)
                }
                pendingDl?.let { list ->
                    QualityDialog(list.size, onPick = { q -> pendingDl = null; doDownload(list, q) }, onDismiss = { pendingDl = null })
                }
                if (jumpDialog) {
                    androidx.compose.material3.AlertDialog(
                        onDismissRequest = { jumpDialog = false },
                        title = { Text("Go to episode") },
                        text = {
                            androidx.compose.material3.OutlinedTextField(
                                value = jumpText, onValueChange = { jumpText = it.filter { c -> c.isDigit() || c == '.' } },
                                singleLine = true, placeholder = { Text("Episode number") },
                                keyboardOptions = androidx.compose.foundation.text.KeyboardOptions(keyboardType = androidx.compose.ui.text.input.KeyboardType.Number),
                            )
                        },
                        confirmButton = {
                            TextButton(onClick = {
                                val n = jumpText.toFloatOrNull()
                                jumpDialog = false
                                if (n != null) {
                                    val i = shown.indexOfFirst { it.episode_number == n }
                                        .takeIf { it >= 0 }
                                        ?: shown.indexOfFirst { Regex("(?<![0-9.])" + Regex.escape(jumpText) + "(?![0-9])").containsMatchIn(it.name) }
                                    if (i >= 0) uiScope.launch { listState.animateScrollToItem(i + 1) }
                                }
                            }) { Text("Go") }
                        },
                        dismissButton = { TextButton(onClick = { jumpDialog = false }) { Text("Cancel") } },
                    )
                }
                LazyColumn(Modifier.fillMaxSize(), state = listState) {
                    item {
                        Row(Modifier.padding(16.dp)) {
                            val ctx = LocalContext.current
                            val headers = rememberHeaders(source)
                            AsyncImage(
                                model = ImageRequest.Builder(ctx).data(anime.thumbnail_url)
                                    .apply { headers?.let { httpHeaders(it) } }.build(),
                                contentDescription = null,
                                contentScale = ContentScale.Crop,
                                modifier = Modifier.width(120.dp).height(180.dp).clip(androidx.compose.foundation.shape.RoundedCornerShape(12.dp))
                                    .clickable { showCover = true },
                            )
                            Column(Modifier.padding(start = 14.dp)) {
                                val cctx = LocalContext.current
                                val clang = LocalLang.current
                                Text(
                                    anime.title, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold,
                                    modifier = Modifier.combinedClickable(onClick = {}, onLongClick = { copyText(cctx, anime.title, clang) }),
                                )
                                anime.author?.takeIf { it.isNotBlank() }?.let {
                                    Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                                anime.artist?.takeIf { it.isNotBlank() && it != anime.author }?.let {
                                    Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                                val statusText = when (anime.status) {
                                    1 -> "Ongoing"; 2 -> "Completed"; 3 -> "Licensed"; 4 -> "Publishing finished"
                                    5 -> "Cancelled"; 6 -> "On hiatus"; 7 -> "Upcoming"; else -> null
                                }
                                if (statusText != null || eps.isNotEmpty()) {
                                    val sl = LocalLang.current
                                    Text(
                                        listOfNotNull(statusText?.let { Tr.t(sl, it) }, if (eps.isNotEmpty()) Tr.t(sl, "${eps.size} episodes") else null).joinToString("  ·  "),
                                        style = MaterialTheme.typography.labelMedium,
                                        color = MaterialTheme.colorScheme.primary,
                                        modifier = Modifier.padding(top = 4.dp),
                                    )
                                }
                                Row(Modifier.padding(top = 8.dp)) {
                                    IconButton(onClick = { store.toggleFavorite(sourceId, anime) }) {
                                        Icon(
                                            if (entry?.favorite == true) Icons.Default.Favorite else Icons.Default.FavoriteBorder, null,
                                            tint = if (entry?.favorite == true) MaterialTheme.colorScheme.primary else LocalContentColorFallback(),
                                        )
                                    }
                                    IconButton(onClick = { store.toggleLibrary(sourceId, anime) }) {
                                        Icon(
                                            if (entry?.inLibrary == true) Icons.Default.Bookmark else Icons.Default.BookmarkBorder, null,
                                            tint = if (entry?.inLibrary == true) MaterialTheme.colorScheme.primary else LocalContentColorFallback(),
                                        )
                                    }
                                }
                            }
                        }
                        anime.description?.takeIf { it.isNotBlank() }?.let {
                            Text(
                                it,
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = if (expandDesc) Int.MAX_VALUE else 4,
                                modifier = Modifier.padding(horizontal = 16.dp).combinedClickable(
                                    onClick = { expandDesc = !expandDesc },
                                    onLongClick = { copyText(ctxD, it, langD) },
                                ),
                            )
                        }
                        val genres = anime.genre?.split(',')?.map { it.trim() }?.filter { it.isNotEmpty() }.orEmpty()
                        if (genres.isNotEmpty()) {
                            androidx.compose.foundation.lazy.LazyRow(
                                Modifier.padding(top = 8.dp),
                                contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 16.dp),
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                            ) {
                                items(genres) { g ->
                                    androidx.compose.material3.AssistChip(onClick = { nav.push(Screen.Search(g)) }, label = { Text(g) })
                                }
                            }
                        }
                        androidx.compose.material3.TextButton(
                            onClick = { nav.push(Screen.Search(anime.title)) },
                            modifier = Modifier.padding(horizontal = 8.dp),
                        ) {
                            Icon(Icons.Default.Search, null, Modifier.size(18.dp))
                            Text("Find in other sources", modifier = Modifier.padding(start = 6.dp))
                        }
                        val link = remember(anime, source) {
                            runCatching { (source as? eu.kanade.tachiyomi.animesource.online.AnimeHttpSource)?.getAnimeUrl(anime) }.getOrNull()
                        }
                        if (link != null) {
                            val linkCtx = LocalContext.current
                            val linkLang = LocalLang.current
                            Row(Modifier.padding(horizontal = 8.dp)) {
                                IconButton(onClick = {
                                    val send = android.content.Intent(android.content.Intent.ACTION_SEND).apply {
                                        type = "text/plain"
                                        putExtra(android.content.Intent.EXTRA_TEXT, "${anime.title}\n$link")
                                    }
                                    linkCtx.startActivity(android.content.Intent.createChooser(send, null))
                                }) { Icon(Icons.Default.Share, null) }
                                IconButton(onClick = {
                                    (linkCtx.getSystemService(android.content.Context.CLIPBOARD_SERVICE) as android.content.ClipboardManager)
                                        .setPrimaryClip(android.content.ClipData.newPlainText("link", link))
                                    android.widget.Toast.makeText(linkCtx, Tr.t(linkLang, "Link copied"), android.widget.Toast.LENGTH_SHORT).show()
                                }) { Icon(Icons.Default.ContentCopy, null) }
                                IconButton(onClick = { nav.push(Screen.Web(link)) }) { Icon(Icons.Default.OpenInBrowser, null) }
                            }
                        }
                        if (eps.isNotEmpty()) {
                            Button(
                                onClick = { nav.push(Screen.Watch(sourceId, anime, eps, resumeIndex)) },
                                modifier = Modifier.fillMaxWidth().padding(16.dp),
                            ) {
                                Icon(Icons.Default.PlayArrow, null)
                                Text(
                                    if (last == null) "Start watching" else "Resume · ${eps[resumeIndex].name}",
                                    maxLines = 1, modifier = Modifier.padding(start = 6.dp),
                                )
                            }
                        }
                        Row(
                            Modifier.fillMaxWidth().padding(start = 16.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                        ) {
                            Text("${eps.size} episodes", style = MaterialTheme.typography.titleSmall)
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                androidx.compose.material3.FilterChip(
                                    selected = unwatchedOnly, onClick = { unwatchedOnly = !unwatchedOnly },
                                    label = { Text("Unwatched only") },
                                )
                                if (eps.any { it.fillermark }) {
                                    androidx.compose.material3.FilterChip(
                                        selected = hideFiller, onClick = { hideFiller = !hideFiller },
                                        label = { Text("Hide filler") },
                                        modifier = Modifier.padding(start = 6.dp),
                                    )
                                }
                                IconButton(onClick = { descending = !descending }) { Icon(Icons.Default.SwapVert, null) }
                                Box {
                                    IconButton(onClick = { menu = true }) { Icon(Icons.Default.MoreVert, null) }
                                    androidx.compose.material3.DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
                                        val unwatched = eps.filter { watched[it.url]?.finished != true }
                                        androidx.compose.material3.DropdownMenuItem(
                                            text = { Text("Go to episode") },
                                            onClick = { menu = false; jumpText = ""; jumpDialog = true },
                                        )
                                        androidx.compose.material3.DropdownMenuItem(
                                            text = { Text("Download all") },
                                            onClick = { menu = false; download(eps) },
                                        )
                                        androidx.compose.material3.DropdownMenuItem(
                                            text = { Text("Download unwatched") },
                                            onClick = { menu = false; download(unwatched) },
                                        )
                                        androidx.compose.material3.DropdownMenuItem(
                                            text = { Text("Download next 5") },
                                            onClick = { menu = false; download(unwatched.take(5)) },
                                        )
                                        androidx.compose.material3.DropdownMenuItem(
                                            text = { Text("Download next 10") },
                                            onClick = { menu = false; download(unwatched.take(10)) },
                                        )
                                        androidx.compose.material3.DropdownMenuItem(
                                            text = { Text("Mark all as watched") },
                                            onClick = { menu = false; store.setWatchedMany(sourceId, anime, eps, true) },
                                        )
                                        androidx.compose.material3.DropdownMenuItem(
                                            text = { Text("Mark all as unwatched") },
                                            onClick = { menu = false; store.setWatchedMany(sourceId, anime, eps, false) },
                                        )
                                    }
                                }
                            }
                        }
                        HorizontalDivider()
                    }
                    itemsIndexed(shown, key = { i, ep -> ep.url + i }) { _, ep ->
                        val h = watched[ep.url]
                        val dim = h?.finished == true
                        ListItem(
                            colors = ListItemDefaults.colors(containerColor = Color.Transparent),
                            leadingContent = ep.preview_url?.takeIf { it.isNotBlank() }?.let { pu ->
                                @Composable {
                                    AsyncImage(
                                        model = ImageRequest.Builder(LocalContext.current).data(pu)
                                            .apply { epHeaders?.let { httpHeaders(it) } }.build(),
                                        contentDescription = null,
                                        contentScale = androidx.compose.ui.layout.ContentScale.Crop,
                                        modifier = Modifier.size(width = 96.dp, height = 54.dp)
                                            .clip(androidx.compose.foundation.shape.RoundedCornerShape(10.dp)),
                                    )
                                }
                            },
                            headlineContent = {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Text(
                                        ep.name, modifier = Modifier.weight(1f, fill = false),
                                        color = if (dim) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.onSurface,
                                    )
                                    if (ep.fillermark) {
                                        Text(
                                            "Filler", fontSize = 10.sp, color = MaterialTheme.colorScheme.onSecondaryContainer,
                                            modifier = Modifier.padding(start = 8.dp)
                                                .clip(androidx.compose.foundation.shape.RoundedCornerShape(6.dp))
                                                .background(MaterialTheme.colorScheme.secondaryContainer)
                                                .padding(horizontal = 6.dp, vertical = 2.dp),
                                        )
                                    }
                                }
                            },
                            supportingContent = {
                                Column {
                                    ep.summary?.takeIf { it.isNotBlank() }?.let {
                                        Text(it, maxLines = 2, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis)
                                    }
                                    ep.scanlator?.takeIf { it.isNotBlank() }?.let { Text(it) }
                                    if (h != null && !h.finished) {
                                        LinearProgressIndicator(
                                            progress = { h.fraction },
                                            modifier = Modifier.fillMaxWidth().padding(top = 4.dp),
                                        )
                                    }
                                }
                            },
                            trailingContent = {
                                val d = dEntries.firstOrNull { it.id == "$sourceId|${ep.url}" }
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    if (dim) Icon(Icons.Default.CheckCircle, null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(20.dp))
                                    when (d?.status) {
                                        null -> IconButton(onClick = { download(listOf(ep)) }) { Icon(Icons.Default.Download, null) }
                                        DlStatus.PAUSED -> IconButton(onClick = { source?.let { dm.retry(it, d!!) } }) { Icon(Icons.Default.PlayArrow, null) }
                                        DlStatus.QUEUED, DlStatus.DOWNLOADING -> IconButton(onClick = { dm.cancelOrDelete(d!!.id) }) {
                                            val pr = dProgress[d!!.id]
                                            if (pr != null) CircularProgressIndicator(progress = { pr }, modifier = Modifier.size(22.dp), strokeWidth = 2.dp)
                                            else CircularProgressIndicator(modifier = Modifier.size(22.dp), strokeWidth = 2.dp)
                                        }
                                        DlStatus.DONE -> Icon(Icons.Default.DownloadDone, null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.padding(12.dp))
                                        DlStatus.FAILED -> IconButton(onClick = { source?.let { dm.retry(it, d!!) } }) {
                                            Icon(Icons.Default.ErrorOutline, null, tint = MaterialTheme.colorScheme.error)
                                        }
                                    }
                                }
                            },
                            modifier = Modifier.combinedClickable(
                                onLongClick = { epMenu = ep },
                                onClick = { nav.push(Screen.Watch(sourceId, anime, eps, eps.indexOf(ep).coerceAtLeast(0))) },
                            ),
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun LocalContentColorFallback(): Color = androidx.compose.material3.LocalContentColor.current
