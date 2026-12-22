package app.zemon.data

import eu.kanade.tachiyomi.network.NetworkPreferences
import uy.kohesive.injekt.Injekt
import uy.kohesive.injekt.api.get

/** App-wide settings that travel with a backup file (everything except the cheat-code unlock). */
object SettingsBackup {
    fun collect(): Map<String, String> {
        val s = Injekt.get<Store>()
        val d = Injekt.get<DownloadManager>()
        val n = Injekt.get<NetworkPreferences>()
        val m = linkedMapOf(
            "lang" to s.lang.value,
            "engine" to s.engine.value,
            "font_scale" to s.fontScale.value.toString(),
            "incognito" to s.incognito.value.toString(),
            "pinned" to s.pinned.value.joinToString(","),
            "autoplay" to s.autoplay.value.toString(),
            "perf" to s.perfMode.value.toString(),
            "skip_filler" to s.skipFiller.value.toString(),
            "dl_wifi_only" to d.wifiOnly.value.toString(),
            "dl_limit_gb" to d.limitGb.value.toString(),
            "dl_auto_delete" to d.autoDelete.value.toString(),
            "dl_ask_quality" to d.askQuality.value.toString(),
            "dl_quality" to d.quality.value.toString(),
            "doh" to n.dohProvider().get().toString(),
        )
        if (n.defaultUserAgent().isSet()) m["user_agent"] = n.defaultUserAgent().get()
        return m
    }

    fun apply(m: Map<String, String>) {
        if (m.isEmpty()) return
        val s = Injekt.get<Store>()
        val d = Injekt.get<DownloadManager>()
        val n = Injekt.get<NetworkPreferences>()
        m["lang"]?.let { s.setLang(it) }
        m["engine"]?.let { s.setEngine(it) }
        m["font_scale"]?.toFloatOrNull()?.let { s.setFontScale(it) }
        m["incognito"]?.toBooleanStrictOrNull()?.let { s.setIncognito(it) }
        m["pinned"]?.let { p -> s.setPinned(p.split(',').mapNotNull { it.toLongOrNull() }.toSet()) }
        m["perf"]?.toBooleanStrictOrNull()?.let { s.setPerfMode(it) }
        m["autoplay"]?.toBooleanStrictOrNull()?.let { s.setAutoplay(it) }
        m["skip_filler"]?.toBooleanStrictOrNull()?.let { s.setSkipFiller(it) }
        m["dl_wifi_only"]?.toBooleanStrictOrNull()?.let { d.setWifiOnly(it) }
        m["dl_limit_gb"]?.toIntOrNull()?.let { d.setLimitGb(it) }
        m["dl_auto_delete"]?.toBooleanStrictOrNull()?.let { d.setAutoDelete(it) }
        m["dl_ask_quality"]?.toBooleanStrictOrNull()?.let { d.setAskQuality(it) }
        m["dl_quality"]?.toIntOrNull()?.let { d.setQuality(it) }
        m["doh"]?.toIntOrNull()?.let { n.dohProvider().set(it) }
        m["user_agent"]?.let { n.defaultUserAgent().set(it) }
    }
}
