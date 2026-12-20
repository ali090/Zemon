package app.zemon.data

import android.app.Application
import android.content.pm.PackageManager
import kotlinx.coroutines.flow.MutableStateFlow
import java.io.File

/**
 * If the previous launch crashed shortly before and the stack trace points into an extension,
 * extensions are not loaded on this launch so the app can start. The user can load them from the Home banner.
 */
object SafeMode {
    val active = MutableStateFlow(false)
    var culpritName: String? = null
    var culpritPkg: String? = null

    fun detect(app: Application, crashFile: String): Boolean {
        val f = File(app.filesDir, crashFile)
        if (!f.exists() || System.currentTimeMillis() - f.lastModified() > 90_000) return false
        val text = runCatching { f.readText() }.getOrDefault("")
        val extCrash = text.contains("eu.kanade.tachiyomi.animeextension") || text.contains("app.zemon.ext.ExtensionLoader")
        if (!extCrash) return false
        runCatching {
            val pm = app.packageManager
            val pkgs = pm.getInstalledPackages(PackageManager.GET_META_DATA)
                .filter { it.packageName.startsWith("eu.kanade.tachiyomi.animeextension") }
            val hit = pkgs.firstOrNull { text.contains(it.packageName) }
            if (hit != null) {
                culpritPkg = hit.packageName
                culpritName = hit.applicationInfo?.loadLabel(pm)?.toString()?.removePrefix("Aniyomi: ")
            }
        }
        active.value = true
        return true
    }
}
