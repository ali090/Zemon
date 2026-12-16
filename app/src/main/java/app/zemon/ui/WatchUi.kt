package app.zemon.ui

import android.content.res.Configuration
import android.net.Uri
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.media3.common.MediaItem
import androidx.media3.common.MimeTypes
import androidx.media3.datasource.okhttp.OkHttpDataSource
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import androidx.media3.ui.PlayerView
import app.zemon.ext.ExtensionManager
import app.zemon.player.EpisodeLoader
import eu.kanade.tachiyomi.animesource.model.Hoster
import eu.kanade.tachiyomi.animesource.model.SEpisode
import eu.kanade.tachiyomi.animesource.model.Video
import eu.kanade.tachiyomi.network.NetworkHelper
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import uy.kohesive.injekt.Injekt
import uy.kohesive.injekt.api.get

@Composable
fun WatchScreen(manager: ExtensionManager, sourceId: Long, episode: SEpisode, onBack: () -> Unit) {
    val installed by manager.installed.collectAsState()
    val source = installed.flatMap { it.sources }.firstOrNull { it.id == sourceId }
    val scope = rememberCoroutineScope()

    var hosters by remember { mutableStateOf<List<Hoster>?>(null) }
    var error by remember { mutableStateOf<String?>(null) }
    val videosByHoster = remember { mutableStateMapOf<Int, List<Video>>() }
    val hosterErrors = remember { mutableStateMapOf<Int, String>() }
    var current by remember { mutableStateOf<Video?>(null) }

    LaunchedEffect(source) {
        if (source == null) return@LaunchedEffect
        try {
            hosters = withContext(Dispatchers.IO) { EpisodeLoader.getHosters(episode, source) }
        } catch (e: Throwable) {
            error = e.readable()
        }
    }

    fun loadHoster(i: Int, h: Hoster) {
        if (source == null) return
        scope.launch {
            hosterErrors.remove(i)
            try {
                videosByHoster[i] = withContext(Dispatchers.IO) { EpisodeLoader.getVideos(source, h) }
            } catch (e: Throwable) {
                hosterErrors[i] = e.readable()
            }
        }
    }

    val landscape = LocalConfiguration.current.orientation == Configuration.ORIENTATION_LANDSCAPE
    Column(Modifier.fillMaxSize()) {
        current?.let { video ->
            VideoPlayer(
                video,
                if (landscape) Modifier.fillMaxSize() else Modifier.fillMaxWidth().aspectRatio(16f / 9f),
            )
        } ?: Bar(episode.name, onBack)

        if (!(current != null && landscape)) {
            val hs = hosters
            when {
                error != null -> ErrorText(error!!)
                hs == null -> Loading()
                hs.isEmpty() -> ErrorText("No hosters/videos returned by the extension")
                else -> LazyColumn(Modifier.fillMaxSize()) {
                    hs.forEachIndexed { i, h ->
                        item(key = "h$i") {
                            ListItem(
                                headlineContent = { Text(h.hosterName.ifBlank { "Hoster ${i + 1}" }) },
                                supportingContent = {
                                    val vids = videosByHoster[i]
                                    Text(
                                        hosterErrors[i] ?: when {
                                            vids != null -> "${vids.size} videos"
                                            h.videoList != null || !h.lazy -> "tap to load"
                                            else -> "tap to load (lazy)"
                                        },
                                    )
                                },
                                modifier = Modifier.clickable { loadHoster(i, h) },
                            )
                        }
                        videosByHoster[i]?.let { vids ->
                            items(vids.size, key = { "v$i-$it" }) { vi ->
                                val v = vids[vi]
                                ListItem(
                                    headlineContent = { Text(v.videoTitle.ifBlank { v.videoUrl }, maxLines = 1) },
                                    modifier = Modifier
                                        .padding(start = 24.dp)
                                        .clickable { current = v },
                                )
                            }
                        }
                        item(key = "d$i") { HorizontalDivider() }
                    }
                }
            }
        }
    }
}

@Composable
private fun VideoPlayer(video: Video, modifier: Modifier) {
    val ctx = LocalContext.current
    val network = remember { Injekt.get<NetworkHelper>() }

    val player = remember(video) {
        val headerMap = video.headers?.let { h -> h.names().associateWith { n -> h[n].orEmpty() } }.orEmpty()
        val dataSource = OkHttpDataSource.Factory(network.client).setDefaultRequestProperties(headerMap)
        val subs = video.subtitleTracks.map {
            val mime = when {
                it.url.contains(".srt", true) -> MimeTypes.APPLICATION_SUBRIP
                it.url.contains(".ass", true) || it.url.contains(".ssa", true) -> MimeTypes.TEXT_SSA
                else -> MimeTypes.TEXT_VTT
            }
            MediaItem.SubtitleConfiguration.Builder(Uri.parse(it.url))
                .setMimeType(mime).setLanguage(it.lang).setLabel(it.lang).build()
        }
        val item = MediaItem.Builder()
            .setUri(video.videoUrl)
            .apply { if (video.videoUrl.contains(".m3u8", true)) setMimeType(MimeTypes.APPLICATION_M3U8) }
            .setSubtitleConfigurations(subs)
            .build()
        ExoPlayer.Builder(ctx)
            .setMediaSourceFactory(DefaultMediaSourceFactory(dataSource))
            .build()
            .apply {
                setMediaItem(item)
                prepare()
                playWhenReady = true
            }
    }
    DisposableEffect(player) { onDispose { player.release() } }

    var playerError by remember(video) { mutableStateOf<String?>(null) }
    DisposableEffect(player) {
        val l = object : androidx.media3.common.Player.Listener {
            override fun onPlayerError(error: androidx.media3.common.PlaybackException) {
                playerError = "${error.errorCodeName}: ${error.cause?.message ?: error.message}"
            }
        }
        player.addListener(l)
        onDispose { player.removeListener(l) }
    }

    Column(modifier) {
        AndroidView(
            factory = { PlayerView(it).apply { this.player = player } },
            update = { it.player = player },
            modifier = Modifier.weight(1f).fillMaxWidth(),
        )
        playerError?.let { Text(it, color = MaterialTheme.colorScheme.error, modifier = Modifier.padding(8.dp)) }
    }
}
