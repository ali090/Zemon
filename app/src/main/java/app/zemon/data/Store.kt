package app.zemon.data

import android.content.Context
import eu.kanade.tachiyomi.animesource.model.SAnime
import eu.kanade.tachiyomi.animesource.model.SEpisode
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.serialization.Serializable
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.json.Json

@Serializable
data class LibraryEntry(
    val sourceId: Long,
    val url: String,
    val title: String,
    val thumb: String? = null,
    val inLibrary: Boolean = true,
    val favorite: Boolean = false,
    val addedAt: Long = System.currentTimeMillis(),
) {
    fun toAnime(): SAnime = SAnime.create().also {
        it.url = url
        it.title = title
        it.thumbnail_url = thumb
    }
}

@Serializable
data class HistoryEntry(
    val sourceId: Long,
    val animeUrl: String,
    val animeTitle: String,
    val thumb: String? = null,
    val episodeUrl: String,
    val episodeName: String,
    val positionMs: Long = 0,
    val durationMs: Long = 0,
    val updatedAt: Long = System.currentTimeMillis(),
) {
    val fraction: Float get() = if (durationMs > 0) (positionMs.toFloat() / durationMs).coerceIn(0f, 1f) else 0f
    val finished: Boolean get() = fraction > 0.93f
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

/** Small local persistence (SharedPreferences + JSON): library, favorites, history, theme. */
class Store(context: Context) {

    private val sp = context.getSharedPreferences("zemon_store", Context.MODE_PRIVATE)
    private val json = Json { ignoreUnknownKeys = true }

    private val libSer = ListSerializer(LibraryEntry.serializer())
    private val histSer = ListSerializer(HistoryEntry.serializer())

    private val _library = MutableStateFlow(readList(KEY_LIB, libSer))
    val library: StateFlow<List<LibraryEntry>> = _library

    private val _history = MutableStateFlow(readList(KEY_HIST, histSer))
    val history: StateFlow<List<HistoryEntry>> = _history

    private val _accent = MutableStateFlow(sp.getInt(KEY_ACCENT, DEFAULT_ACCENT))
    val accent: StateFlow<Int> = _accent

    private val _amoled = MutableStateFlow(sp.getBoolean(KEY_AMOLED, false))
    val amoled: StateFlow<Boolean> = _amoled

    private fun <T> readList(key: String, ser: kotlinx.serialization.KSerializer<List<T>>): List<T> =
        runCatching { sp.getString(key, null)?.let { json.decodeFromString(ser, it) } }.getOrNull().orEmpty()

    // ---- theme ----
    fun setAccent(argb: Int) { _accent.value = argb; sp.edit().putInt(KEY_ACCENT, argb).apply() }
    fun setAmoled(v: Boolean) { _amoled.value = v; sp.edit().putBoolean(KEY_AMOLED, v).apply() }

    // ---- library ----
    fun entry(sourceId: Long, url: String) = _library.value.firstOrNull { it.sourceId == sourceId && it.url == url }

    private fun saveLib(list: List<LibraryEntry>) {
        _library.value = list
        sp.edit().putString(KEY_LIB, json.encodeToString(libSer, list)).apply()
    }

    private fun update(sourceId: Long, anime: SAnime, change: (LibraryEntry) -> LibraryEntry) {
        val cur = entry(sourceId, anime.url)
            ?: LibraryEntry(sourceId, anime.url, anime.title, anime.thumbnail_url, inLibrary = false)
        val next = change(cur.copy(title = anime.title.ifBlank { cur.title }, thumb = anime.thumbnail_url ?: cur.thumb))
        val rest = _library.value.filterNot { it.sourceId == sourceId && it.url == anime.url }
        saveLib(if (next.inLibrary || next.favorite) rest + next else rest)
    }

    fun toggleLibrary(sourceId: Long, anime: SAnime) = update(sourceId, anime) { it.copy(inLibrary = !it.inLibrary) }
    fun toggleFavorite(sourceId: Long, anime: SAnime) = update(sourceId, anime) { it.copy(favorite = !it.favorite) }

    // ---- history ----
    private fun saveHist(list: List<HistoryEntry>) {
        _history.value = list
        sp.edit().putString(KEY_HIST, json.encodeToString(histSer, list)).apply()
    }

    fun progress(sourceId: Long, animeUrl: String, episodeUrl: String): HistoryEntry? =
        _history.value.firstOrNull { it.sourceId == sourceId && it.animeUrl == animeUrl && it.episodeUrl == episodeUrl }

    fun saveProgress(sourceId: Long, anime: SAnime, episode: SEpisode, positionMs: Long, durationMs: Long) {
        if (durationMs <= 0) return
        val e = HistoryEntry(
            sourceId, anime.url, anime.title, anime.thumbnail_url, episode.url, episode.name, positionMs, durationMs,
        )
        saveHist(
            _history.value.filterNot {
                it.sourceId == sourceId && it.animeUrl == anime.url && it.episodeUrl == episode.url
            } + e,
        )
    }

    fun clearHistory() = saveHist(emptyList())

    /** One entry per anime: the most recently watched, if not finished. */
    fun continueWatching(): List<HistoryEntry> =
        _history.value.groupBy { it.sourceId to it.animeUrl }
            .map { (_, v) -> v.maxBy { it.updatedAt } }
            .filter { !it.finished }
            .sortedByDescending { it.updatedAt }

    companion object {
        private const val KEY_LIB = "library"
        private const val KEY_HIST = "history"
        private const val KEY_ACCENT = "accent"
        private const val KEY_AMOLED = "amoled"
        const val DEFAULT_ACCENT = 0xFF8B5CF6.toInt()
    }
}
