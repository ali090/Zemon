package app.zemon.ext

import android.graphics.drawable.Drawable
import eu.kanade.tachiyomi.animesource.AnimeSource

data class InstalledExtension(
    val name: String,
    val pkgName: String,
    val versionName: String,
    val versionCode: Long,
    val libVersion: Double,
    val lang: String,
    val isNsfw: Boolean,
    val sources: List<AnimeSource>,
    val icon: Drawable?,
)

data class AvailableExtension(
    val name: String,
    val pkgName: String,
    val versionName: String,
    val versionCode: Long,
    val libVersion: Double,
    val lang: String,
    val isNsfw: Boolean,
    val apkName: String,
    val apkUrl: String,
    val sourceNames: List<String>,
)

sealed interface InstallState {
    data object Downloading : InstallState
    data object Installing : InstallState
    data class Error(val message: String) : InstallState
}
