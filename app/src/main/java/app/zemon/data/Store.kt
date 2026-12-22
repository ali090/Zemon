package app.zemon.data

import android.content.Context
import android.content.SharedPreferences
import eu.kanade.tachiyomi.animesource.model.SAnime
import eu.kanade.tachiyomi.animesource.model.SEpisode
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.serialization.Serializable
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.builtins.SetSerializer
import kotlinx.serialization.builtins.serializer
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
    val watched: Boolean = false,
) {
    val fraction: Float get() = if (durationMs > 0) (positionMs.toFloat() / durationMs).coerceIn(0f, 1f) else 0f
    val finished: Boolean get() = watched || fraction > 0.93f
    fun toAnime(): SAnime = SAnime.create().also {
        it.url = animeUrl
        it.title = animeTitle
        it.thumbnail_url = thumb
    }
}

@Serializable
data class Profile(val id: String, val name: String)

@Serializable
data class ProfileBackup(
    val profile: Profile,
    val library: String? = null,
    val history: String? = null,
    val accent: Int = Store.DEFAULT_ACCENT,
    val amoled: Boolean = false,
    val theme: String = "midnight",
    val homeAll: Boolean = true,
    val homeSources: String? = null,
)

@Serializable
data class BackupFile(
    val version: Int = 1,
    val createdAt: Long = System.currentTimeMillis(),
    val activeProfile: String = DEFAULT_PROFILE,
    val repoUrl: String? = null,
    val profiles: List<ProfileBackup>,
    val settings: Map<String, String> = emptyMap(),
)

const val DEFAULT_PROFILE = "default"

/**
 * Local persistence (SharedPreferences + JSON). Several local profiles ("accounts"), each with its
 * own library, favorites, history and look. Everything can be backed up to / restored from a file.
 */
class Store(private val context: Context) {

    private val meta = context.getSharedPreferences("zemon_meta", Context.MODE_PRIVATE)
    private val json = Json { ignoreUnknownKeys = true; encodeDefaults = true }

    private val libSer = ListSerializer(LibraryEntry.serializer())
    private val histSer = ListSerializer(HistoryEntry.serializer())
    private val profSer = ListSerializer(Profile.serializer())
    private val idsSer = SetSerializer(Long.serializer())

    // The first profile reuses the pre-profiles preference file so nothing is lost.
    private fun prefsOf(id: String): SharedPreferences =
        context.getSharedPreferences(if (id == DEFAULT_PROFILE) "zemon_store" else "zemon_store_$id", Context.MODE_PRIVATE)

    private val _profiles = MutableStateFlow(
        runCatching { meta.getString(KEY_PROFILES, null)?.let { json.decodeFromString(profSer, it) } }.getOrNull()
            ?.takeIf { it.isNotEmpty() } ?: listOf(Profile(DEFAULT_PROFILE, "Me")),
    )
    val profiles: StateFlow<List<Profile>> = _profiles

    private val _activeId = MutableStateFlow(
        (meta.getString(KEY_ACTIVE, null) ?: DEFAULT_PROFILE).takeIf { id -> _profiles.value.any { it.id == id } }
            ?: _profiles.value.first().id,
    )
    val activeId: StateFlow<String> = _activeId

    private var sp: SharedPreferences = prefsOf(_activeId.value)

    private val _library = MutableStateFlow<List<LibraryEntry>>(emptyList())
    val library: StateFlow<List<LibraryEntry>> = _library
    private val _history = MutableStateFlow<List<HistoryEntry>>(emptyList())
    val history: StateFlow<List<HistoryEntry>> = _history
    private val _accent = MutableStateFlow(DEFAULT_ACCENT)
    val accent: StateFlow<Int> = _accent
    private val _amoled = MutableStateFlow(false)
    val amoled: StateFlow<Boolean> = _amoled
    private val _theme = MutableStateFlow("midnight")
    val theme: StateFlow<String> = _theme
    private val _homeAll = MutableStateFlow(true)
    val homeAll: StateFlow<Boolean> = _homeAll
    private val _homeSources = MutableStateFlow<Set<Long>>(emptySet())
    val homeSources: StateFlow<Set<Long>> = _homeSources

    /** "auto" = ExoPlayer, then mpv when ExoPlayer fails; "exo"; "mpv". */
    private val _engine = MutableStateFlow(meta.getString("engine", "auto") ?: "auto")
    val engine: StateFlow<String> = _engine
    fun setEngine(e: String) { _engine.value = e; meta.edit().putString("engine", e).apply() }

    private val _lang = MutableStateFlow(meta.getString("lang", "ar") ?: "ar")
    val lang: StateFlow<String> = _lang
    fun setLang(l: String) { _lang.value = l; meta.edit().putString("lang", l).apply() }

    private val _fontScale = MutableStateFlow(meta.getFloat("font_scale", 1f))
    val fontScale: StateFlow<Float> = _fontScale
    fun setFontScale(v: Float) { _fontScale.value = v; meta.edit().putFloat("font_scale", v).apply() }

    private val _incognito = MutableStateFlow(meta.getBoolean("incognito", false))
    val incognito: StateFlow<Boolean> = _incognito
    fun setIncognito(v: Boolean) { _incognito.value = v; meta.edit().putBoolean("incognito", v).apply() }

    private val _pinned = MutableStateFlow(
        (meta.getString("pinned", "") ?: "").split(',').mapNotNull { it.toLongOrNull() }.toSet(),
    )
    val pinned: StateFlow<Set<Long>> = _pinned
    fun setPinned(ids: Set<Long>) { _pinned.value = ids; meta.edit().putString("pinned", ids.joinToString(",")).apply() }
    fun togglePin(id: Long) = setPinned(if (id in _pinned.value) _pinned.value - id else _pinned.value + id)

    private val _libSort = MutableStateFlow(meta.getString("lib_sort", "added") ?: "added")
    val libSort: StateFlow<String> = _libSort
    fun setLibSort(v: String) { _libSort.value = v; meta.edit().putString("lib_sort", v).apply() }

    private val _autoplay = MutableStateFlow(meta.getBoolean("autoplay", true))
    val autoplay: StateFlow<Boolean> = _autoplay
    fun setAutoplay(v: Boolean) { _autoplay.value = v; meta.edit().putBoolean("autoplay", v).apply() }

    private val _skipFiller = MutableStateFlow(meta.getBoolean("skip_filler", false))
    val skipFiller: StateFlow<Boolean> = _skipFiller
    fun setSkipFiller(v: Boolean) { _skipFiller.value = v; meta.edit().putBoolean("skip_filler", v).apply() }

    private val _night = MutableStateFlow(meta.getInt("night", 0))
    val nightLevel: StateFlow<Int> = _night
    fun setNightLevel(v: Int) { _night.value = v; meta.edit().putInt("night", v).apply() }

    // Animated backgrounds are pretty but cost battery and frames: off by default on low-RAM devices.
    private val _perf = MutableStateFlow(
        if (meta.contains("perf")) meta.getBoolean("perf", false)
        else (context.getSystemService(Context.ACTIVITY_SERVICE) as? android.app.ActivityManager)?.isLowRamDevice == true,
    )
    val perfMode: StateFlow<Boolean> = _perf
    fun setPerfMode(v: Boolean) { _perf.value = v; meta.edit().putBoolean("perf", v).apply() }

    private val _libList = MutableStateFlow(meta.getBoolean("lib_list", false))
    val libList: StateFlow<Boolean> = _libList
    fun setLibList(v: Boolean) { _libList.value = v; meta.edit().putBoolean("lib_list", v).apply() }

    /** Settings captured by the last [importBackup]; the caller applies them. */
    var lastImportedSettings: Map<String, String> = emptyMap()

    /** Unlocked with the cheat code in Settings; shows 18+ extensions. */
    private val _adult = MutableStateFlow(meta.getBoolean("adult", false))
    val adult: StateFlow<Boolean> = _adult
    fun setAdult(v: Boolean) { _adult.value = v; meta.edit().putBoolean("adult", v).apply() }

    init { loadActive() }

    private fun <T> readList(key: String, ser: kotlinx.serialization.KSerializer<List<T>>): List<T> =
        runCatching { sp.getString(key, null)?.let { json.decodeFromString(ser, it) } }.getOrNull().orEmpty()

    private fun loadActive() {
        sp = prefsOf(_activeId.value)
        _library.value = readList(KEY_LIB, libSer)
        _history.value = readList(KEY_HIST, histSer)
        _accent.value = sp.getInt(KEY_ACCENT, DEFAULT_ACCENT)
        _amoled.value = sp.getBoolean(KEY_AMOLED, false)
        _theme.value = sp.getString(KEY_THEME, "midnight") ?: "midnight"
        _homeAll.value = sp.getBoolean(KEY_HOME_ALL, true)
        _homeSources.value = runCatching {
            sp.getString(KEY_HOME_SOURCES, null)?.let { json.decodeFromString(idsSer, it) }
        }.getOrNull().orEmpty()
    }

    // ---------------- profiles ----------------
    private fun saveProfiles() {
        meta.edit().putString(KEY_PROFILES, json.encodeToString(profSer, _profiles.value))
            .putString(KEY_ACTIVE, _activeId.value).apply()
    }

    fun switchProfile(id: String) {
        if (_profiles.value.none { it.id == id }) return
        _activeId.value = id
        saveProfiles()
        loadActive()
    }

    fun addProfile(name: String): Profile {
        val p = Profile("p" + System.currentTimeMillis().toString(36), name.trim().ifBlank { "Profile" })
        _profiles.value = _profiles.value + p
        saveProfiles()
        return p
    }

    fun renameProfile(id: String, name: String) {
        _profiles.value = _profiles.value.map { if (it.id == id) it.copy(name = name.trim().ifBlank { it.name }) else it }
        saveProfiles()
    }

    fun deleteProfile(id: String) {
        if (_profiles.value.size <= 1) return
        prefsOf(id).edit().clear().apply()
        _profiles.value = _profiles.value.filterNot { it.id == id }
        if (_activeId.value == id) {
            _activeId.value = _profiles.value.first().id
            saveProfiles()
            loadActive()
        } else {
            saveProfiles()
        }
    }

    fun activeProfile(): Profile = _profiles.value.first { it.id == _activeId.value }

    // ---------------- backup / restore ----------------
    fun exportBackup(repoUrl: String?, settings: Map<String, String> = emptyMap()): String {
        val list = _profiles.value.map { p ->
            val s = prefsOf(p.id)
            ProfileBackup(
                profile = p,
                library = s.getString(KEY_LIB, null),
                history = s.getString(KEY_HIST, null),
                accent = s.getInt(KEY_ACCENT, DEFAULT_ACCENT),
                amoled = s.getBoolean(KEY_AMOLED, false),
                theme = s.getString(KEY_THEME, "midnight") ?: "midnight",
                homeAll = s.getBoolean(KEY_HOME_ALL, true),
                homeSources = s.getString(KEY_HOME_SOURCES, null),
            )
        }
        return json.encodeToString(BackupFile.serializer(), BackupFile(activeProfile = _activeId.value, repoUrl = repoUrl, profiles = list, settings = settings))
    }

    /** Replaces every profile with the content of the backup. Returns the saved repo url, if any. */
    fun importBackup(text: String): String? {
        val b = json.decodeFromString(BackupFile.serializer(), text)
        lastImportedSettings = b.settings
        require(b.profiles.isNotEmpty()) { "Backup has no profiles" }
        _profiles.value.forEach { prefsOf(it.id).edit().clear().apply() }
        b.profiles.forEach { pb ->
            prefsOf(pb.profile.id).edit()
                .putString(KEY_LIB, pb.library).putString(KEY_HIST, pb.history)
                .putInt(KEY_ACCENT, pb.accent).putBoolean(KEY_AMOLED, pb.amoled).putString(KEY_THEME, pb.theme)
                .putBoolean(KEY_HOME_ALL, pb.homeAll).putString(KEY_HOME_SOURCES, pb.homeSources)
                .apply()
        }
        _profiles.value = b.profiles.map { it.profile }
        _activeId.value = b.activeProfile.takeIf { id -> b.profiles.any { it.profile.id == id } } ?: b.profiles.first().profile.id
        saveProfiles()
        loadActive()
        return b.repoUrl
    }

    // ---------------- theme ----------------
    fun setAccent(argb: Int) { _accent.value = argb; sp.edit().putInt(KEY_ACCENT, argb).apply() }
    fun setTheme(id: String) { _theme.value = id; sp.edit().putString(KEY_THEME, id).apply() }
    fun setAmoled(v: Boolean) { _amoled.value = v; sp.edit().putBoolean(KEY_AMOLED, v).apply() }

    // ---------------- home sources filter ----------------
    fun setHomeAll(v: Boolean) { _homeAll.value = v; sp.edit().putBoolean(KEY_HOME_ALL, v).apply() }
    fun setHomeSources(ids: Set<Long>) {
        _homeSources.value = ids
        sp.edit().putString(KEY_HOME_SOURCES, json.encodeToString(idsSer, ids)).apply()
    }

    // ---------------- library ----------------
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

    fun removeFromLibrary(e: LibraryEntry) = update(e.sourceId, e.toAnime()) { it.copy(inLibrary = false, favorite = false) }

    // ---------------- history ----------------
    private fun saveHist(list: List<HistoryEntry>) {
        _history.value = list
        sp.edit().putString(KEY_HIST, json.encodeToString(histSer, list)).apply()
    }

    fun progress(sourceId: Long, animeUrl: String, episodeUrl: String): HistoryEntry? =
        _history.value.firstOrNull { it.sourceId == sourceId && it.animeUrl == animeUrl && it.episodeUrl == episodeUrl }

    fun saveProgress(sourceId: Long, anime: SAnime, episode: SEpisode, positionMs: Long, durationMs: Long) {
        if (durationMs <= 0 || _incognito.value) return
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

    fun removeHistoryEntry(e: HistoryEntry) =
        saveHist(_history.value.filterNot { it.sourceId == e.sourceId && it.animeUrl == e.animeUrl && it.episodeUrl == e.episodeUrl })

    /** Removes an anime from "Continue watching" (drops its unfinished history entries). */
    fun removeFromContinue(sourceId: Long, animeUrl: String) =
        saveHist(_history.value.filterNot { it.sourceId == sourceId && it.animeUrl == animeUrl && !it.finished })

    /** Manual "mark as watched / unwatched" for one episode. */
    fun setWatched(sourceId: Long, anime: SAnime, episode: SEpisode, watched: Boolean) {
        val rest = _history.value.filterNot {
            it.sourceId == sourceId && it.animeUrl == anime.url && it.episodeUrl == episode.url
        }
        saveHist(
            if (watched) {
                rest + HistoryEntry(
                    sourceId, anime.url, anime.title, anime.thumbnail_url, episode.url, episode.name,
                    positionMs = 0, durationMs = 0, watched = true,
                )
            } else {
                rest
            },
        )
    }

    fun setWatchedMany(sourceId: Long, anime: SAnime, episodes: List<SEpisode>, watched: Boolean) {
        val urls = episodes.map { it.url }.toSet()
        val rest = _history.value.filterNot { it.sourceId == sourceId && it.animeUrl == anime.url && it.episodeUrl in urls }
        saveHist(
            if (watched) {
                rest + episodes.map {
                    HistoryEntry(sourceId, anime.url, anime.title, anime.thumbnail_url, it.url, it.name, 0, 0, watched = true)
                }
            } else {
                rest
            },
        )
    }

    // ---- search history (global, shared by all profiles)
    private val _searches = MutableStateFlow(
        meta.getString("searches", "")!!.split('\n').filter { it.isNotBlank() },
    )
    val searches: StateFlow<List<String>> = _searches

    fun addSearch(q: String) {
        val t = q.trim()
        if (t.isBlank()) return
        _searches.value = (listOf(t) + _searches.value.filterNot { it.equals(t, true) }).take(15)
        meta.edit().putString("searches", _searches.value.joinToString("\n")).apply()
    }

    fun removeSearch(q: String) {
        _searches.value = _searches.value.filterNot { it == q }
        meta.edit().putString("searches", _searches.value.joinToString("\n")).apply()
    }

    fun clearSearches() {
        _searches.value = emptyList()
        meta.edit().remove("searches").apply()
    }

    /** One entry per anime: the most recently watched, if not finished. */
    fun continueWatching(): List<HistoryEntry> =
        _history.value.groupBy { it.sourceId to it.animeUrl }
            .map { (_, v) -> v.maxBy { it.updatedAt } }
            .filter { !it.finished }
            .sortedByDescending { it.updatedAt }

    companion object {
        private const val KEY_PROFILES = "profiles"
        private const val KEY_ACTIVE = "active"
        private const val KEY_LIB = "library"
        private const val KEY_HIST = "history"
        private const val KEY_ACCENT = "accent"
        private const val KEY_AMOLED = "amoled"
        private const val KEY_THEME = "theme"
        private const val KEY_HOME_ALL = "home_all"
        private const val KEY_HOME_SOURCES = "home_sources"
        const val DEFAULT_ACCENT = 0xFF8B5CF6.toInt()
    }
}
