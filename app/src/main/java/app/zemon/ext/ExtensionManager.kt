package app.zemon.ext

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.util.Log
import eu.kanade.tachiyomi.animesource.AnimeSource
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import tachiyomi.core.common.preference.PreferenceStore
import uy.kohesive.injekt.Injekt
import uy.kohesive.injekt.api.get
import uy.kohesive.injekt.injectLazy

class ExtensionManager(private val context: Context) {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val prefs: PreferenceStore by injectLazy()
    private val repo = ExtensionRepo()
    val installer = ExtensionInstaller(context)

    private val adult: StateFlow<Boolean> = Injekt.get<app.zemon.data.Store>().adult

    private val _installed = MutableStateFlow<List<InstalledExtension>>(emptyList())
    /** 18+ extensions are hidden everywhere until the cheat code is entered in Settings. */
    val installed: StateFlow<List<InstalledExtension>> =
        kotlinx.coroutines.flow.combine(_installed, adult) { l, a -> if (a) l else l.filterNot { it.isNsfw } }
            .stateIn(scope, kotlinx.coroutines.flow.SharingStarted.Eagerly, emptyList())

    private val _available = MutableStateFlow<List<AvailableExtension>>(emptyList())
    val available: StateFlow<List<AvailableExtension>> =
        kotlinx.coroutines.flow.combine(_available, adult) { l, a -> if (a) l else l.filterNot { it.isNsfw } }
            .stateIn(scope, kotlinx.coroutines.flow.SharingStarted.Eagerly, emptyList())

    private val _loadingRepo = MutableStateFlow(false)
    val loadingRepo: StateFlow<Boolean> = _loadingRepo

    private val _repoError = MutableStateFlow<String?>(null)
    val repoError: StateFlow<String?> = _repoError

    private val repoPref get() = prefs.getString("repo_url", ExtensionRepo.DEFAULT_REPO)
    /** Stored as one string, one repository per line (keeps backups compatible). */
    var repoUrl: String
        get() = repoPref.get()
        set(value) = repoPref.set(value)

    var repoUrls: List<String>
        get() = repoUrl.lines().map { it.trim() }.filter { it.isNotBlank() }
        set(value) { repoUrl = value.map { it.trim() }.filter { it.isNotBlank() }.distinct().joinToString("\n") }

    /** Installed extensions that have a newer version in one of the repositories. */
    val updates: StateFlow<List<AvailableExtension>> = kotlinx.coroutines.flow.combine(installed, available) { inst, av ->
        val have = inst.associateBy { it.pkgName }
        av.filter { a -> have[a.pkgName]?.let { it.versionCode < a.versionCode } == true }
    }.stateIn(scope, kotlinx.coroutines.flow.SharingStarted.Eagerly, emptyList())

    fun updateAll() {
        scope.launch { updates.value.forEach { installer.install(it) } }
    }

    val sources: List<AnimeSource> get() = installed.value.flatMap { it.sources }

    fun findSource(id: Long): AnimeSource? = sources.firstOrNull { it.id == id }

    private val packageReceiver = object : BroadcastReceiver() {
        override fun onReceive(c: Context, intent: Intent) {
            val pkg = intent.data?.schemeSpecificPart ?: return
            if (intent.action == Intent.ACTION_PACKAGE_REMOVED &&
                intent.getBooleanExtra(Intent.EXTRA_REPLACING, false)
            ) return
            scope.launch { onPackageChanged(pkg, intent.action == Intent.ACTION_PACKAGE_REMOVED) }
        }
    }

    /** Safe mode: listen for package changes and fetch repositories, but do not load installed extensions yet. */
    fun initLight() {
        val filter = IntentFilter().apply {
            addAction(Intent.ACTION_PACKAGE_ADDED)
            addAction(Intent.ACTION_PACKAGE_REPLACED)
            addAction(Intent.ACTION_PACKAGE_REMOVED)
            addDataScheme("package")
        }
        context.registerReceiver(packageReceiver, filter)
        refreshAvailable()
    }

    fun init() {
        val filter = IntentFilter().apply {
            addAction(Intent.ACTION_PACKAGE_ADDED)
            addAction(Intent.ACTION_PACKAGE_REPLACED)
            addAction(Intent.ACTION_PACKAGE_REMOVED)
            addDataScheme("package")
        }
        context.registerReceiver(packageReceiver, filter)
        reloadInstalled()
        refreshAvailable()
    }

    fun reloadInstalled() {
        scope.launch {
            try {
                _installed.value = ExtensionLoader.loadAll(context).sortedBy { it.name.lowercase() }
            } catch (e: Throwable) {
                Log.e("ExtensionManager", "loadAll failed", e)
            }
        }
    }

    private fun onPackageChanged(pkg: String, removed: Boolean) {
        val without = _installed.value.filterNot { it.pkgName == pkg }
        if (removed) {
            _installed.value = without
            return
        }
        val loaded = try { ExtensionLoader.loadOne(context, pkg) } catch (e: Throwable) {
            Log.e("ExtensionManager", "loadOne failed", e); null
        }
        _installed.value = if (loaded != null) (without + loaded).sortedBy { it.name.lowercase() } else without
    }

    fun refreshAvailable() {
        scope.launch {
            _loadingRepo.value = true
            _repoError.value = null
            try {
                val all = ArrayList<AvailableExtension>()
                val errors = ArrayList<String>()
                for (url in repoUrls) {
                    try {
                        all += repo.fetch(url)
                    } catch (e: Throwable) {
                        Log.e("ExtensionManager", "repo fetch failed: $url", e)
                        app.zemon.data.logError("Repository", url, e)
                        errors += "$url: ${e.message ?: e.javaClass.simpleName}"
                    }
                }
                _available.value = all.groupBy { it.pkgName }
                    .map { (_, v) -> v.maxBy { it.versionCode } }
                    .sortedWith(compareBy({ it.lang }, { it.name.lowercase() }))
                _repoError.value = errors.joinToString("\n").ifBlank { null }
            } finally {
                _loadingRepo.value = false
            }
        }
    }

    fun install(ext: AvailableExtension) {
        scope.launch { installer.install(ext) }
    }

    fun installLocal(uri: android.net.Uri) {
        scope.launch { installer.installLocal(uri) }
    }

    fun uninstall(pkgName: String) = installer.uninstall(pkgName)
}
