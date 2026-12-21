package app.zemon.ui

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue

/** Opacity of the warm night-filter layer for a level 0..3 (0 = off). */
fun nightAlpha(level: Int): Float = when (level) { 1 -> 0.10f; 2 -> 0.20f; 3 -> 0.30f; else -> 0f }

/** Shared between the player screen and MainActivity (Picture-in-Picture). */
object PlayerState {
    var active by mutableStateOf(false)
    var inPip by mutableStateOf(false)
    var enterPip: (() -> Unit)? = null
}
