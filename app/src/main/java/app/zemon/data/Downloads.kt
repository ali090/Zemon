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
import uy.kohesive.injekt.api.get
import uy.kohesive.injekt.injectLazy
import java.io.File
import java.net.URI

enum class DlStatus { QUEUED, DOWNLOADING, DONE, FAILED, PAUSED }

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
    /** -1 = source default, 0 = best, otherwise the wanted height in pixels. */
    val quality: Int = -1,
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
    private val waiting = java.util.concurrent.ConcurrentHashMap.newKeySet<String>()
    private val slotLock = Any()
    private var running = 0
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

    // ---- settings (stored next to the list) ----
    private val _wifiOnly = MutableStateFlow(sp.getBoolean("wifi_only", false))
    val wifiOnly: StateFlow<Boolean> = _wifiOnly
    fun setWifiOnly(v: Boolean) { _wifiOnly.value = v; sp.edit().putBoolean("wifi_only", v).apply() }

    /** 0 = unlimited. */
    private val _limitGb = MutableStateFlow(sp.getInt("limit_gb", 0))
    val limitGb: StateFlow<Int> = _limitGb
    fun setLimitGb(v: Int) { _limitGb.value = v; sp.edit().putInt("limit_gb", v).apply() }

    private val _autoDelete = MutableStateFlow(sp.getBoolean("auto_delete", false))
    val autoDelete: StateFlow<Boolean> = _autoDelete
    fun setAutoDelete(v: Boolean) { _autoDelete.value = v; sp.edit().putBoolean("auto_delete", v).apply() }

    private val _askQuality = MutableStateFlow(sp.getBoolean("ask_quality", true))
    val askQuality: StateFlow<Boolean> = _askQuality
    fun setAskQuality(v: Boolean) { _askQuality.value = v; sp.edit().putBoolean("ask_quality", v).apply() }

    private val _quality = MutableStateFlow(sp.getInt("quality", -1))
    val quality: StateFlow<Int> = _quality
    fun setQuality(v: Int) { _quality.value = v; sp.edit().putInt("quality", v).apply() }

    // ---- storage location (app-specific dir of a chosen volume: internal or SD card) ----
    class Volume(val label: String, val dir: File)

    fun volumes(): List<Volume> {
        val dirs = runCatching { context.getExternalFilesDirs(null).filterNotNull() }.getOrDefault(emptyList())
        val list = dirs.mapIndexed { i, d -> Volume(if (i == 0) "Internal storage" else "SD card" + if (i > 1) " $i" else "", d) }
        return list.ifEmpty { listOf(Volume("Internal storage", context.filesDir)) }
    }

    private val _dir = MutableStateFlow(sp.getString("dir", null) ?: volumes().first().dir.absolutePath)
    val dir: StateFlow<String> = _dir
    fun setDir(path: String) { _dir.value = path; sp.edit().putString("dir", path).apply() }

    private fun baseDir(): File {
        val f = File(_dir.value)
        return if (volumes().any { it.dir.absolutePath == f.absolutePath } && (f.exists() || f.mkdirs())) f else volumes().first().dir
    }

    private fun metered(): Boolean = runCatching {
        (context.getSystemService(Context.CONNECTIVITY_SERVICE) as android.net.ConnectivityManager).isActiveNetworkMetered
    }.getOrDefault(false)

    /** Removes downloaded episodes that were already watched (when the setting is on). */
    fun deleteWatched() {
        if (!_autoDelete.value) return
        val hist = runCatching { uy.kohesive.injekt.Injekt.get<Store>().history.value }.getOrNull() ?: return
        _entries.value
            .filter { e -> e.status == DlStatus.DONE && hist.any { h -> h.sourceId == e.sourceId && h.episodeUrl == e.episodeUrl && h.finished } }
            .forEach { cancelOrDelete(it.id) }
    }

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

    fun find(id: String) = _entries.value.firstOrNull { it.id == id }

    fun find(sourceId: Long, episodeUrl: String) = _entries.value.firstOrNull { it.id == idOf(sourceId, episodeUrl) }

    fun localFile(sourceId: Long, episodeUrl: String): File? =
        find(sourceId, episodeUrl)?.takeIf { it.status == DlStatus.DONE }?.filePath?.let { File(it) }?.takeIf { it.exists() }

    private fun mutate(id: String, f: (DownloadEntry) -> DownloadEntry) {
        _entries.update { l -> l.map { if (it.id == id) f(it) else it } }
        persist()
    }

    fun enqueue(source: AnimeSource, anime: SAnime, episode: SEpisode, quality: Int = _quality.value) {
        val id = idOf(source.id, episode.url)
        val existing = find(source.id, episode.url)
        if (existing != null && (existing.status == DlStatus.DONE || existing.status == DlStatus.DOWNLOADING || existing.status == DlStatus.QUEUED)) return
        val entry = DownloadEntry(id, source.id, anime.url, anime.title, anime.thumbnail_url, episode.url, episode.name, quality = quality)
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

    fun pause(id: String) {
        jobs.remove(id)?.cancel()
        mutate(id) { it.copy(status = DlStatus.PAUSED, error = null) }
        _progress.update { it - id }
    }

    private fun start(source: AnimeSource, episode: SEpisode, id: String) {
        jobs[id]?.cancel()
        jobs[id] = scope.launch {
            while (_wifiOnly.value && metered()) {
                mutate(id) { it.copy(status = DlStatus.QUEUED, error = "Waiting for Wi-Fi") }
                kotlinx.coroutines.delay(4000)
            }
            slot(id) {
                var attempt = 0
                while (true) {
                    try {
                        val limit = _limitGb.value
                        if (limit > 0 && totalBytes() >= limit * 1024L * 1024L * 1024L) {
                            throw IllegalStateException("Storage limit reached ($limit GB)")
                        }
                        mutate(id) { it.copy(status = DlStatus.DOWNLOADING, error = null) }
                        val video = resolve(source, episode, find(id)?.quality ?: -1)
                        val file = target(id, video)
                        file.parentFile?.mkdirs()
                        val written = if (video.videoUrl.contains(".m3u8", true)) {
                            downloadHls(video, file, id)
                        } else {
                            downloadDirect(video, file, id)
                            file
                        }
                        mutate(id) { it.copy(status = DlStatus.DONE, filePath = written.absolutePath, sizeBytes = written.length(), error = null) }
                        break
                    } catch (e: CancellationException) {
                        throw e
                    } catch (e: Throwable) {
                        if (e is java.io.IOException && attempt < 3) {
                            attempt++
                            Log.w("Downloads", "retry $attempt after ${e.message}")
                            mutate(id) { it.copy(status = DlStatus.QUEUED, error = "Retrying ($attempt/3)") }
                            _progress.update { it - id }
                            kotlinx.coroutines.delay(3000L * attempt)
                            continue
                        }
                        Log.e("Downloads", "download failed", e)
                        logError(source.name, "download", e)
                        mutate(id) { it.copy(status = DlStatus.FAILED, error = e.message ?: e.javaClass.simpleName) }
                        break
                    } finally {
                        _progress.update { it - id }
                    }
                }
            }
        }
    }

    /** Runs [block] when one of the 2 download slots is free and this entry is first in the list order. */
    private suspend fun <T> slot(id: String, block: suspend () -> T): T {
        waiting.add(id)
        try {
            while (true) {
                val ok = synchronized(slotLock) {
                    if (running < 2 && _entries.value.firstOrNull { it.id in waiting }?.id == id) {
                        running++; waiting.remove(id); true
                    } else false
                }
                if (ok) break
                kotlinx.coroutines.delay(300)
            }
        } catch (t: Throwable) {
            waiting.remove(id)
            throw t
        }
        try {
            return block()
        } finally {
            synchronized(slotLock) { running-- }
        }
    }

    /** Moves a queued download up (-1) or down (+1) among the queued ones. */
    fun move(id: String, delta: Int) {
        _entries.update { l ->
            val q = l.filter { it.status == DlStatus.QUEUED && it.id in waiting }
            val qi = q.indexOfFirst { it.id == id }
            val ti = qi + delta
            if (qi < 0 || ti !in q.indices) return@update l
            val a = l.indexOfFirst { it.id == id }
            val b = l.indexOfFirst { it.id == q[ti].id }
            l.toMutableList().also { java.util.Collections.swap(it, a, b) }
        }
        persist()
    }

    fun pauseAll() = _entries.value
        .filter { it.status == DlStatus.QUEUED || it.status == DlStatus.DOWNLOADING }
        .forEach { pause(it.id) }

    fun cancelAllActive() = _entries.value
        .filter { it.status == DlStatus.QUEUED || it.status == DlStatus.DOWNLOADING }
        .forEach { cancelOrDelete(it.id) }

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

    private fun heightOf(v: Video): Int? =
        v.resolution ?: Regex("(\\d{3,4})p", RegexOption.IGNORE_CASE).find(v.videoTitle)?.groupValues?.get(1)?.toIntOrNull()

    private fun pick(vids: List<Video>, q: Int): Video? {
        if (vids.isEmpty()) return null
        val known = vids.filter { heightOf(it) != null }
        if (q < 0 || known.isEmpty()) return vids.firstOrNull { it.preferred } ?: vids.first()
        if (q == 0) return known.maxByOrNull { heightOf(it)!! }
        return known.minByOrNull { kotlin.math.abs(heightOf(it)!! - q) }
    }

    private suspend fun resolve(source: AnimeSource, episode: SEpisode, quality: Int): Video {
        val hosters = EpisodeLoader.getHosters(episode, source)
        var lastError: Throwable? = null
        for (h in hosters) {
            try {
                val vids = EpisodeLoader.getVideos(source, h)
                val v = pick(vids, quality)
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
        val dir = File(baseDir(), "downloads")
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
