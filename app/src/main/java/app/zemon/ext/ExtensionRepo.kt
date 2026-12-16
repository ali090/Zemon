package app.zemon.ext

import eu.kanade.tachiyomi.network.NetworkHelper
import eu.kanade.tachiyomi.network.awaitSuccess
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import okhttp3.Request
import uy.kohesive.injekt.injectLazy

/**
 * Reads an Aniyomi-style repo: `<base>/index.min.json`, APKs at `<base>/apk/<apk>`.
 */
class ExtensionRepo {

    private val network: NetworkHelper by injectLazy()
    private val json: Json by injectLazy()

    @Serializable
    private class Source(val name: String = "", val lang: String = "", val id: Long = 0, val baseUrl: String = "")

    @Serializable
    private class Entry(
        val name: String,
        val pkg: String,
        val apk: String,
        val lang: String = "",
        val code: Long = 0,
        val version: String = "",
        val nsfw: Int = 0,
        val sources: List<Source> = emptyList(),
    )

    suspend fun fetch(repoUrl: String): List<AvailableExtension> = withContext(Dispatchers.IO) {
        val indexUrl = normalize(repoUrl)
        val base = indexUrl.removeSuffix("/index.min.json").removeSuffix("/index.json")
        val body = network.client.newCall(Request.Builder().url(indexUrl).build()).awaitSuccess()
            .use { it.body.string() }
        json.decodeFromString<List<Entry>>(body).mapNotNull { e ->
            val lib = e.version.substringBeforeLast('.').toDoubleOrNull() ?: return@mapNotNull null
            if (lib !in ExtensionLoader.SUPPORTED_LIB_VERSIONS) return@mapNotNull null
            AvailableExtension(
                name = e.name.substringAfter("Aniyomi: "),
                pkgName = e.pkg,
                versionName = e.version,
                versionCode = e.code,
                libVersion = lib,
                lang = e.lang,
                isNsfw = e.nsfw == 1,
                apkName = e.apk,
                apkUrl = "$base/apk/${e.apk}",
                sourceNames = e.sources.map { it.name },
            )
        }
    }

    companion object {
        const val DEFAULT_REPO = "https://raw.githubusercontent.com/yuzono/anime-repo/repo/index.min.json"

        fun normalize(url: String): String {
            val u = url.trim().trimEnd('/')
            return if (u.endsWith(".json")) u else "$u/index.min.json"
        }
    }
}
