package app.zemon

import android.app.Application
import coil3.ImageLoader
import coil3.PlatformContext
import coil3.SingletonImageLoader
import coil3.network.okhttp.OkHttpNetworkFetcherFactory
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
        Injekt.addSingleton(Store(this))
        Injekt.addSingleton(ExtensionManager(this))

        Injekt.get<ExtensionManager>().init()
    }

    override fun newImageLoader(context: PlatformContext): ImageLoader {
        val network = Injekt.get<NetworkHelper>()
        return ImageLoader.Builder(context)
            .components { add(OkHttpNetworkFetcherFactory(callFactory = { network.client })) }
            .build()
    }
}
