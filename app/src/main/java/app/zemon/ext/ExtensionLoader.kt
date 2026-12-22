package app.zemon.ext

import android.content.Context
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import android.content.pm.PackageInfo
import android.content.pm.PackageManager
import android.util.Log
import androidx.core.content.pm.PackageInfoCompat
import dalvik.system.PathClassLoader
import eu.kanade.tachiyomi.animesource.AnimeSource
import eu.kanade.tachiyomi.animesource.AnimeSourceFactory
import eu.kanade.tachiyomi.util.system.ChildFirstPathClassLoader

/**
 * Port of Aniyomi's AnimeExtensionLoader (shared/installed extensions).
 * Same metadata keys, same supported lib versions, same class loading strategy.
 */
object ExtensionLoader {

    private const val TAG = "ExtensionLoader"

    private const val EXTENSION_FEATURE = "tachiyomi.animeextension"
    private const val METADATA_SOURCE_CLASS = "tachiyomi.animeextension.class"
    private const val METADATA_SOURCE_FACTORY = "tachiyomi.animeextension.factory"
    private const val METADATA_NSFW = "tachiyomi.animeextension.nsfw"

    private const val METADATA_NAME = "aniyomix.name"
    private const val METADATA_EXTENSION_LIB = "aniyomix.extensionLib"
    private const val METADATA_CONTENT_WARNING = "aniyomix.contentWarning"

    val SUPPORTED_LIB_VERSIONS = listOf(14.0, 16.0, 17.0)

    private const val PACKAGE_FLAGS = PackageManager.GET_CONFIGURATIONS or PackageManager.GET_META_DATA

    fun loadAll(context: Context): List<InstalledExtension> {
        val pm = context.packageManager
        val pkgs = if (android.os.Build.VERSION.SDK_INT >= 33) {
            pm.getInstalledPackages(PackageManager.PackageInfoFlags.of(PACKAGE_FLAGS.toLong()))
        } else {
            @Suppress("DEPRECATION")
            pm.getInstalledPackages(PACKAGE_FLAGS)
        }
        val exts = pkgs.filter { isExtension(it) }
        // Class loading of each extension is independent: do a few at a time instead of one after another.
        return kotlinx.coroutines.runBlocking {
            val dispatcher = kotlinx.coroutines.Dispatchers.IO.limitedParallelism(4)
            val scope = this
            exts.map { p -> scope.async(dispatcher) { load(context, p) } }
                .awaitAll()
                .filterNotNull()
        }
    }

    fun loadOne(context: Context, pkgName: String): InstalledExtension? {
        val pm = context.packageManager
        val info = try {
            if (android.os.Build.VERSION.SDK_INT >= 33) {
                pm.getPackageInfo(pkgName, PackageManager.PackageInfoFlags.of(PACKAGE_FLAGS.toLong()))
            } else {
                @Suppress("DEPRECATION")
                pm.getPackageInfo(pkgName, PACKAGE_FLAGS)
            }
        } catch (_: PackageManager.NameNotFoundException) {
            return null
        }
        return if (isExtension(info)) load(context, info) else null
    }

    fun isExtension(info: PackageInfo): Boolean =
        info.reqFeatures.orEmpty().any { it.name == EXTENSION_FEATURE }

    private fun load(context: Context, pkgInfo: PackageInfo): InstalledExtension? {
        val pm = context.packageManager
        val appInfo = pkgInfo.applicationInfo ?: return null
        val meta = appInfo.metaData ?: return null
        val pkgName = pkgInfo.packageName

        val extName = meta.getString(METADATA_NAME)
            ?: pm.getApplicationLabel(appInfo).toString().substringAfter("Aniyomi: ")
        val versionName = pkgInfo.versionName
        if (versionName.isNullOrEmpty()) {
            Log.w(TAG, "Missing versionName for $extName")
            return null
        }
        val versionCode = PackageInfoCompat.getLongVersionCode(pkgInfo)

        val libVersion = meta.getInt(METADATA_EXTENSION_LIB)
            .takeUnless { it == 0 }
            ?.toString()
            ?.toDouble()
            ?: versionName.substringBeforeLast('.').toDoubleOrNull()
        if (libVersion == null || libVersion !in SUPPORTED_LIB_VERSIONS) {
            Log.w(TAG, "$pkgName: lib version $libVersion not in $SUPPORTED_LIB_VERSIONS")
            return null
        }

        val isNsfw = meta.getInt(METADATA_CONTENT_WARNING) > 0 || meta.getInt(METADATA_NSFW) == 1

        val classLoader = try {
            ChildFirstPathClassLoader(appInfo.sourceDir, null, context.classLoader)
        } catch (e: Exception) {
            Log.e(TAG, "Extension load error: $extName ($pkgName)", e)
            return null
        }

        val classes = meta.getString(METADATA_SOURCE_CLASS)
            ?.split(";")
            ?.map { it.trim() }
            ?.map { if (it.startsWith(".")) pkgName + it else it }
            ?: return null

        val sources = ArrayList<AnimeSource>()
        for (clazz in classes) {
            try {
                sources += instantiate(Class.forName(clazz, false, classLoader))
            } catch (e: LinkageError) {
                try {
                    val fallback = PathClassLoader(appInfo.sourceDir, null, context.classLoader)
                    sources += instantiate(Class.forName(clazz, false, fallback))
                } catch (e2: Throwable) {
                    Log.e(TAG, "Extension load error: $extName ($clazz)", e2)
                    return null
                }
            } catch (e: Throwable) {
                Log.e(TAG, "Extension load error: $extName ($clazz)", e)
                return null
            }
        }

        val langs = sources.map { it.lang }.toSet()
        val lang = when (langs.size) {
            0 -> ""
            1 -> langs.first()
            else -> "all"
        }

        return InstalledExtension(
            name = extName,
            pkgName = pkgName,
            versionName = versionName,
            versionCode = versionCode,
            libVersion = libVersion,
            lang = lang,
            isNsfw = isNsfw,
            sources = sources,
            icon = runCatching { appInfo.loadIcon(pm) }.getOrNull(),
        )
    }

    private fun instantiate(clazz: Class<*>): List<AnimeSource> {
        return when (val obj = clazz.getDeclaredConstructor().newInstance()) {
            is AnimeSource -> listOf(obj)
            is AnimeSourceFactory -> obj.createSources()
            else -> throw Exception("Unknown source class type: ${obj.javaClass}")
        }
    }
}
