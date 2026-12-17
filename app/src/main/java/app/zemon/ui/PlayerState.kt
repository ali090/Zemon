package app.zemon.ui

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue

/** Shared between the player screen and MainActivity (Picture-in-Picture). */
object PlayerState {
    var active by mutableStateOf(false)
    var inPip by mutableStateOf(false)
    var enterPip: (() -> Unit)? = null
}
