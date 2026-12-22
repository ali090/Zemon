package app.zemon

import android.app.Application
import coil3.ImageLoader
import coil3.PlatformContext
import coil3.SingletonImageLoader
import coil3.network.okhttp.OkHttpNetworkFetcherFactory
import okio.Path.Companion.toPath
import app.zemon.data.DownloadManager
import app.zemon.data.ErrorLog
import app.zemon.data.Store
import app.zemon.ext.ExtensionManager
import eu.kanade.tachiyomi.network.JavaScriptEngine
import eu.kanade.tachiyomi.network.NetworkHelper
import eu.kanade.tachiyomi.network.NetworkPreferences
import kotlinx.serialization.json.Json
import tachiyomi.core.common.preference.AndroidPreferenceStore
import tachiyomi.core.common.preference.PreferenceStore
import uy.kohesive.injekt.Injekt
import uy.kohesive.injekt.api.addSingleton
import uy.kohesive.injekt.api.addSingletonFactory
import uy.kohesive.injekt.api.get

class ZemonApp : Application(), SingletonImageLoader.Factory {

    override fun onCreate() {
        super.onCreate()
        installCrashReporter()

        // Same registrations Aniyomi does in AppModule/PreferenceModule: extensions
        // resolve these through Injekt (Application, NetworkHelper, Json, ...).
        Injekt.addSingleton<Application>(this)
        Injekt.addSingleton<PreferenceStore>(AndroidPreferenceStore(this))
        Injekt.addSingletonFactory { NetworkPreferences(Injekt.get()) }
        Injekt.addSingletonFactory { NetworkHelper(this, Injekt.get()) }
        Injekt.addSingletonFactory { JavaScriptEngine(this) }
        Injekt.addSingletonFactory {
            Json {
                ignoreUnknownKeys = true
                explicitNulls = false
            }
        }
        Injekt.addSingleton(ErrorLog(this))
        Injekt.addSingleton(Store(this))
        Injekt.addSingleton(DownloadManager(this))
        Injekt.addSingleton(ExtensionManager(this))

        if (app.zemon.data.SafeMode.detect(this, CRASH_FILE)) Injekt.get<ExtensionManager>().initLight() else Injekt.get<ExtensionManager>().init()
    }

    /** Writes the stack trace of an uncaught crash to a file; MainActivity shows it on the next launch. */
    private fun installCrashReporter() {
        val previous = Thread.getDefaultUncaughtExceptionHandler()
        Thread.setDefaultUncaughtExceptionHandler { thread, error ->
            runCatching {
                val text = buildString {
                    append("Time: ").append(java.util.Date()).append('\n')
                    append("Thread: ").append(thread.name).append('\n')
                    append("Device: ").append(android.os.Build.MODEL).append(" / Android ").append(android.os.Build.VERSION.SDK_INT).append("\n\n")
                    append(android.util.Log.getStackTraceString(error))
                }
                java.io.File(filesDir, CRASH_FILE).writeText(text)
            }
            previous?.uncaughtException(thread, error)
        }
    }

    override fun newImageLoader(context: PlatformContext): ImageLoader {
        val network = Injekt.get<NetworkHelper>()
        return ImageLoader.Builder(context)
            .components { add(OkHttpNetworkFetcherFactory(callFactory = { network.client })) }
            .memoryCache { coil3.memory.MemoryCache.Builder().maxSizePercent(context, 0.2).build() }
            .diskCache {
                coil3.disk.DiskCache.Builder()
                    .directory(java.io.File(cacheDir, "image_cache").absolutePath.toPath())
                    .maxSizeBytes(200L * 1024 * 1024)
                    .build()
            }
            .build()
    }

    companion object {
        const val CRASH_FILE = "last_crash.txt"
    }
}
