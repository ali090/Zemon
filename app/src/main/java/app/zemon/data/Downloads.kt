package app.zemon.data

import android.content.Context
import android.util.Log
import app.zemon.player.EpisodeLoader
import eu.kanade.tachiyomi.animesource.AnimeSource
import eu.kanade.tachiyomi.animesource.model.SAnime
import eu.kanade.tachiyomi.animesource.model.SEpisode
import eu.kanade.tachiyomi.animesource.model.Video
import eu.kanade.tachiyomi.network.NetworkHelper
import eu.kanade.tachiyomi.network.awaitSuccess
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.serialization.Serializable
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.json.Json
import okhttp3.Headers
import okhttp3.Request
import uy.kohesive.injekt.injectLazy
import java.io.File
import java.net.URI

enum class DlStatus { QUEUED, DOWNLOADING, DONE, FAILED }

@Serializable
data class DownloadEntry(
    val id: String,
    val sourceId: Long,
    val animeUrl: String,
    val animeTitle: String,
    val thumb: String? = null,
    val episodeUrl: String,
    val episodeName: String,
    val status: DlStatus = DlStatus.QUEUED,
    val filePath: String? = null,
    val error: String? = null,
    val sizeBytes: Long = 0,
) {
    fun toAnime(): SAnime = SAnime.create().also {
        it.url = animeUrl
        it.title = animeTitle
        it.thumbnail_url = thumb
    }
    fun toEpisode(): SEpisode = SEpisode.create().also {
        it.url = episodeUrl
        it.name = episodeName
    }
}

/**
 * Episode downloader. Direct files (mp4/mkv/...) are streamed to disk; unencrypted HLS playlists are
 * fetched segment by segment into a single .ts file. Runs in the app process (no foreground service).
 */
class DownloadManager(private val context: Context) {

    private val network: NetworkHelper by injectLazy()
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val gate = Semaphore(2)
    private val jobs = HashMap<String, Job>()
    private val json = Json { ignoreUnknownKeys = true }
    private val ser = ListSerializer(DownloadEntry.serializer())
    private val sp = context.getSharedPreferences("zemon_downloads", Context.MODE_PRIVATE)

    private val _entries = MutableStateFlow(
        (runCatching { sp.getString("list", null)?.let { json.decodeFromString(ser, it) } }.getOrNull().orEmpty())
            // anything that was running when the app died is now interrupted
            .map { if (it.status == DlStatus.QUEUED || it.status == DlStatus.DOWNLOADING) it.copy(status = DlStatus.FAILED, error = "Interrupted") else it },
    )
    val entries: StateFlow<List<DownloadEntry>> = _entries

    /** 0..1 live progress by entry id (not persisted). */
    private val _progress = MutableStateFlow<Map<String, Float>>(emptyMap())
    val progress: StateFlow<Map<String, Float>> = _progress

    private fun startService() {
        try {
            androidx.core.content.ContextCompat.startForegroundService(
                context, android.content.Intent(context, app.zemon.DownloadService::class.java),
            )
        } catch (e: Throwable) {
            Log.w("Downloads", "could not start service", e)
        }
    }

    private fun persist() = sp.edit().putString("list", json.encodeToString(ser, _entries.value)).apply()

    private fun idOf(sourceId: Long, episodeUrl: String) = "$sourceId|$episodeUrl"

    fun find(sourceId: Long, episodeUrl: String) = _entries.value.firstOrNull { it.id == idOf(sourceId, episodeUrl) }

    fun localFile(sourceId: Long, episodeUrl: String): File? =
        find(sourceId, episodeUrl)?.takeIf { it.status == DlStatus.DONE }?.filePath?.let { File(it) }?.takeIf { it.exists() }

    private fun mutate(id: String, f: (DownloadEntry) -> DownloadEntry) {
        _entries.update { l -> l.map { if (it.id == id) f(it) else it } }
        persist()
    }

    fun enqueue(source: AnimeSource, anime: SAnime, episode: SEpisode) {
        val id = idOf(source.id, episode.url)
        val existing = find(source.id, episode.url)
        if (existing != null && (existing.status == DlStatus.DONE || existing.status == DlStatus.DOWNLOADING || existing.status == DlStatus.QUEUED)) return
        val entry = DownloadEntry(id, source.id, anime.url, anime.title, anime.thumbnail_url, episode.url, episode.name)
        _entries.update { l -> l.filterNot { it.id == id } + entry }
        persist()
        start(source, episode, id)
        startService()
    }

    fun retry(source: AnimeSource, entry: DownloadEntry) {
        mutate(entry.id) { it.copy(status = DlStatus.QUEUED, error = null) }
        start(source, entry.toEpisode(), entry.id)
        startService()
    }

    private fun start(source: AnimeSource, episode: SEpisode, id: String) {
        jobs[id]?.cancel()
        jobs[id] = scope.launch {
            gate.withPermit {
                try {
                    mutate(id) { it.copy(status = DlStatus.DOWNLOADING) }
                    val video = resolve(source, episode)
                    val file = target(id, video)
                    file.parentFile?.mkdirs()
                    val written = if (video.videoUrl.contains(".m3u8", true)) {
                        downloadHls(video, file, id)
                    } else {
                        downloadDirect(video, file, id)
                        file
                    }
                    mutate(id) { it.copy(status = DlStatus.DONE, filePath = written.absolutePath, sizeBytes = written.length(), error = null) }
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Throwable) {
                    Log.e("Downloads", "download failed", e)
                    logError(source.name, "download", e)
                    mutate(id) { it.copy(status = DlStatus.FAILED, error = e.message ?: e.javaClass.simpleName) }
                } finally {
                    _progress.update { it - id }
                }
            }
        }
    }

    fun cancelOrDelete(id: String) {
        jobs.remove(id)?.cancel()
        _entries.value.firstOrNull { it.id == id }?.filePath?.let { File(it).delete() }
        _entries.update { l -> l.filterNot { it.id == id } }
        _progress.update { it - id }
        persist()
    }

    fun deleteAll() = _entries.value.map { it.id }.forEach { cancelOrDelete(it) }

    fun totalBytes(): Long = _entries.value.filter { it.status == DlStatus.DONE }.sumOf { it.sizeBytes }

    // ---------------------------------------------------------------------------------------

    private suspend fun resolve(source: AnimeSource, episode: SEpisode): Video {
        val hosters = EpisodeLoader.getHosters(episode, source)
        var lastError: Throwable? = null
        for (h in hosters) {
            try {
                val vids = EpisodeLoader.getVideos(source, h)
                val v = vids.firstOrNull { it.preferred } ?: vids.firstOrNull()
                if (v != null) return v
            } catch (e: CancellationException) {
                throw e
            } catch (e: Throwable) {
                lastError = e
            }
        }
        throw IllegalStateException("No downloadable video" + (lastError?.message?.let { ": $it" } ?: ""))
    }

    private fun target(id: String, video: Video): File {
        val dir = File(context.getExternalFilesDir(null) ?: context.filesDir, "downloads")
        val ext = when {
            video.videoUrl.contains(".m3u8", true) -> "ts"
            else -> video.videoUrl.substringBefore('?').substringAfterLast('.', "mp4").takeIf { it.length in 2..4 } ?: "mp4"
        }
        val name = id.replace(Regex("[^A-Za-z0-9._-]"), "_").takeLast(90)
        return File(dir, "$name.$ext")
    }

    private fun requestOf(url: String, headers: Headers?) =
        Request.Builder().url(url).apply { headers?.let { headers(it) } }.build()

    private suspend fun downloadDirect(video: Video, file: File, id: String) {
        network.client.newCall(requestOf(video.videoUrl, video.headers)).awaitSuccess().use { resp ->
            val total = resp.body.contentLength()
            var done = 0L
            resp.body.byteStream().use { input ->
                file.outputStream().use { out ->
                    val buf = ByteArray(64 * 1024)
                    while (true) {
                        val n = input.read(buf)
                        if (n < 0) break
                        out.write(buf, 0, n)
                        done += n
                        kotlinx.coroutines.currentCoroutineContext().ensureActive()
                        if (total > 0) _progress.update { it + (id to done.toFloat() / total) }
                    }
                }
            }
        }
    }

    private suspend fun text(url: String, headers: Headers?): String =
        network.client.newCall(requestOf(url, headers)).awaitSuccess().use { it.body.string() }

    private fun resolveUrl(base: String, ref: String) = URI(base).resolve(ref).toString()

    private class HlsSegment(val url: String, val keyUri: String?, val iv: ByteArray?, val seqNo: Long)

    private fun hexIv(hex: String): ByteArray {
        val h = hex.removePrefix("0x").removePrefix("0X").padStart(32, '0')
        return ByteArray(16) { h.substring(it * 2, it * 2 + 2).toInt(16).toByte() }
    }

    private fun seqIv(seq: Long): ByteArray {
        val b = ByteArray(16)
        for (k in 0 until 8) b[15 - k] = (seq shr (8 * k)).toByte()
        return b
    }

    /** Returns the file that was written (renamed to .mp4 for fragmented-MP4 playlists). */
    private suspend fun downloadHls(video: Video, file: File, id: String): File {
        var url = video.videoUrl
        var body = text(url, video.headers)
        if (body.contains("#EXT-X-STREAM-INF")) {
            // master playlist: take the highest bandwidth variant
            val lines = body.lines()
            var best = -1L
            var bestUrl: String? = null
            lines.forEachIndexed { i, l ->
                if (l.startsWith("#EXT-X-STREAM-INF")) {
                    val bw = Regex("BANDWIDTH=(\\d+)").find(l)?.groupValues?.get(1)?.toLongOrNull() ?: 0L
                    val next = lines.drop(i + 1).firstOrNull { it.isNotBlank() && !it.startsWith("#") }
                    if (next != null && bw > best) { best = bw; bestUrl = next.trim() }
                }
            }
            val chosen = bestUrl ?: throw IllegalStateException("Empty master playlist")
            url = resolveUrl(url, chosen)
            body = text(url, video.headers)
        }

        // parse segments, tracking the current key (AES-128) and init segment (fMP4)
        var seq = Regex("#EXT-X-MEDIA-SEQUENCE:(\\d+)").find(body)?.groupValues?.get(1)?.toLongOrNull() ?: 0L
        var keyUri: String? = null
        var keyIv: ByteArray? = null
        var mapUrl: String? = null
        val segments = ArrayList<HlsSegment>()
        for (raw in body.lines()) {
            val line = raw.trim()
            when {
                line.startsWith("#EXT-X-KEY:") -> {
                    val method = Regex("METHOD=([A-Za-z0-9-]+)").find(line)?.groupValues?.get(1) ?: "NONE"
                    when (method) {
                        "NONE" -> { keyUri = null; keyIv = null }
                        "AES-128" -> {
                            val u = Regex("URI=\"([^\"]+)\"").find(line)?.groupValues?.get(1)
                                ?: throw IllegalStateException("AES-128 key without URI")
                            keyUri = resolveUrl(url, u)
                            keyIv = Regex("IV=(0[xX][0-9A-Fa-f]+)").find(line)?.groupValues?.get(1)?.let { hexIv(it) }
                        }
                        else -> throw IllegalStateException("HLS encryption $method is not supported for download")
                    }
                }
                line.startsWith("#EXT-X-MAP:") -> {
                    val u = Regex("URI=\"([^\"]+)\"").find(line)?.groupValues?.get(1)
                    if (u != null) mapUrl = resolveUrl(url, u)
                }
                line.isNotEmpty() && !line.startsWith("#") ->
                    segments += HlsSegment(resolveUrl(url, line), keyUri, keyIv, seq++)
            }
        }
        if (segments.isEmpty()) throw IllegalStateException("No segments in playlist")

        val outFile = if (mapUrl != null) File(file.parentFile, file.nameWithoutExtension + ".mp4") else file
        val keys = HashMap<String, ByteArray>()
        suspend fun bytes(u: String): ByteArray =
            network.client.newCall(requestOf(u, video.headers)).awaitSuccess().use { it.body.bytes() }

        outFile.outputStream().use { out ->
            mapUrl?.let { out.write(bytes(it)) }
            segments.forEachIndexed { i, seg ->
                kotlinx.coroutines.currentCoroutineContext().ensureActive()
                var data = bytes(seg.url)
                if (seg.keyUri != null) {
                    val key = keys.getOrPut(seg.keyUri) { bytes(seg.keyUri) }
                    val cipher = javax.crypto.Cipher.getInstance("AES/CBC/PKCS5Padding")
                    cipher.init(
                        javax.crypto.Cipher.DECRYPT_MODE,
                        javax.crypto.spec.SecretKeySpec(key, "AES"),
                        javax.crypto.spec.IvParameterSpec(seg.iv ?: seqIv(seg.seqNo)),
                    )
                    data = cipher.doFinal(data)
                }
                out.write(data)
                _progress.update { it + (id to (i + 1).toFloat() / segments.size) }
            }
        }
        return outFile
    }
}
