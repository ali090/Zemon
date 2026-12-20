package app.zemon.ui

import androidx.compose.animation.core.animateDpAsState
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.displayCutoutPadding
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.AspectRatio
import androidx.compose.material.icons.rounded.Forward10
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Replay10
import androidx.compose.material.icons.rounded.SkipNext
import androidx.compose.material.icons.rounded.SkipPrevious
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

fun formatClock(ms: Long): String {
    val t = (ms / 1000).coerceAtLeast(0)
    val h = t / 3600
    val m = (t % 3600) / 60
    val s = t % 60
    return if (h > 0) "%d:%02d:%02d".format(h, m, s) else "%02d:%02d".format(m, s)
}

/** Flat round icon button used all over the player; no boxes, no borders. */
@Composable
fun PlayerIconButton(
    icon: ImageVector,
    modifier: Modifier = Modifier,
    size: Dp = 44.dp,
    iconSize: Dp = 24.dp,
    enabled: Boolean = true,
    tint: Color = Color.White,
    onClick: () -> Unit,
) {
    Box(
        modifier
            .size(size)
            .clip(CircleShape)
            .clickable(enabled = enabled, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Icon(icon, null, tint = if (enabled) tint else tint.copy(alpha = 0.35f), modifier = Modifier.size(iconSize))
    }
}

/**
 * Controls overlay shared by the ExoPlayer screen and the mpv screen: soft gradients, a thin seek bar
 * that grows while dragging, one calm play button in the middle and plain icons everywhere else.
 */
@Composable
fun PlayerControls(
    title: String,
    subtitle: String,
    playing: Boolean,
    loading: Boolean,
    positionMs: Long,
    durationMs: Long,
    bufferedMs: Long,
    speedLabel: String,
    hasPrev: Boolean,
    hasNext: Boolean,
    onBack: () -> Unit,
    onPlayPause: () -> Unit,
    onPrev: () -> Unit,
    onNext: () -> Unit,
    onSeekTo: (Long) -> Unit,
    onSeekBy: (Long) -> Unit,
    onSpeed: () -> Unit,
    onSkip: (() -> Unit)? = null,
    onAspect: () -> Unit,
    onLock: () -> Unit,
    onInteract: () -> Unit,
    topActions: @Composable RowScope.() -> Unit,
) {
    var scrub by remember { mutableStateOf<Long?>(null) }
    Box(Modifier.fillMaxSize()) {
        // top
        Box(
            Modifier
                .fillMaxWidth()
                .height(110.dp)
                .align(Alignment.TopCenter)
                .background(Brush.verticalGradient(listOf(Color(0xB3000000), Color.Transparent))),
        )
        Row(
            Modifier.fillMaxWidth().align(Alignment.TopCenter).displayCutoutPadding().padding(horizontal = 10.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            PlayerIconButton(Icons.AutoMirrored.Rounded.ArrowBack, onClick = onBack)
            Column(Modifier.weight(1f).padding(horizontal = 8.dp)) {
                Text(title, color = Color.White, maxLines = 1, fontWeight = FontWeight.SemiBold, style = MaterialTheme.typography.titleMedium)
                if (subtitle.isNotBlank()) {
                    Text(subtitle, color = Color.White.copy(alpha = 0.7f), maxLines = 1, style = MaterialTheme.typography.bodySmall)
                }
            }
            topActions()
        }

        // centre
        Row(
            Modifier.align(Alignment.Center),
            horizontalArrangement = Arrangement.spacedBy(32.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            PlayerIconButton(Icons.Rounded.Replay10, size = 56.dp, iconSize = 34.dp) { onSeekBy(-10_000); onInteract() }
            Box(Modifier.size(76.dp), contentAlignment = Alignment.Center) {
                if (loading) {
                    CircularProgressIndicator(color = Color.White, strokeWidth = 2.5.dp, modifier = Modifier.size(52.dp))
                } else {
                    PlayerIconButton(
                        if (playing) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                        modifier = Modifier.background(Color.White.copy(alpha = 0.16f), CircleShape),
                        size = 76.dp, iconSize = 48.dp,
                    ) { onPlayPause() }
                }
            }
            PlayerIconButton(Icons.Rounded.Forward10, size = 56.dp, iconSize = 34.dp) { onSeekBy(10_000); onInteract() }
        }

        // bottom
        Box(
            Modifier
                .fillMaxWidth()
                .height(130.dp)
                .align(Alignment.BottomCenter)
                .background(Brush.verticalGradient(listOf(Color.Transparent, Color(0xB3000000)))),
        )
        Column(
            Modifier.fillMaxWidth().align(Alignment.BottomCenter).displayCutoutPadding().padding(horizontal = 18.dp, vertical = 6.dp),
        ) {
            SeekBar(
                positionMs = positionMs, durationMs = durationMs, bufferedMs = bufferedMs,
                onSeekTo = onSeekTo, onInteract = onInteract, onScrub = { scrub = it },
                modifier = Modifier.fillMaxWidth(),
            )
            Row(
                Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Text(
                    "${formatClock(scrub ?: positionMs)}  /  ${formatClock(durationMs)}",
                    color = Color.White.copy(alpha = 0.92f),
                    style = MaterialTheme.typography.labelLarge,
                )
                Row(verticalAlignment = Alignment.CenterVertically) {
                    if (onSkip != null) {
                        Text(
                            "+85s",
                            color = Color.White,
                            fontWeight = FontWeight.SemiBold,
                            style = MaterialTheme.typography.labelLarge,
                            modifier = Modifier
                                .clip(RoundedCornerShape(50))
                                .clickable { onSkip() }
                                .padding(horizontal = 12.dp, vertical = 8.dp),
                        )
                    }
                    Text(
                        speedLabel,
                        color = Color.White,
                        fontWeight = FontWeight.SemiBold,
                        style = MaterialTheme.typography.labelLarge,
                        modifier = Modifier
                            .clip(RoundedCornerShape(50))
                            .clickable { onSpeed() }
                            .padding(horizontal = 12.dp, vertical = 8.dp),
                    )
                    PlayerIconButton(Icons.Rounded.AspectRatio, size = 40.dp, iconSize = 22.dp) { onAspect() }
                    PlayerIconButton(Icons.Rounded.SkipPrevious, size = 40.dp, iconSize = 24.dp, enabled = hasPrev, onClick = onPrev)
                    PlayerIconButton(Icons.Rounded.SkipNext, size = 40.dp, iconSize = 24.dp, enabled = hasNext, onClick = onNext)
                    PlayerIconButton(Icons.Rounded.Lock, size = 40.dp, iconSize = 21.dp) { onLock() }
                }
            }
        }
    }
}

@Composable
private fun SeekBar(
    positionMs: Long,
    durationMs: Long,
    bufferedMs: Long,
    onSeekTo: (Long) -> Unit,
    onInteract: () -> Unit,
    onScrub: (Long?) -> Unit,
    modifier: Modifier = Modifier,
) {
    val accent = MaterialTheme.colorScheme.primary
    var drag by remember { mutableStateOf<Float?>(null) }
    val dur = durationMs.coerceAtLeast(1L)
    val frac = drag ?: (positionMs.toFloat() / dur).coerceIn(0f, 1f)
    val trackH by animateDpAsState(if (drag != null) 6.dp else 3.dp, label = "track")
    val thumbR by animateDpAsState(if (drag != null) 9.dp else 6.dp, label = "thumb")

    Box(
        modifier
            .height(34.dp)
            .pointerInput(durationMs) {
                detectTapGestures { off ->
                    onSeekTo(((off.x / size.width).coerceIn(0f, 1f) * dur).toLong())
                    onInteract()
                }
            }
            .pointerInput(durationMs) {
                detectHorizontalDragGestures(
                    onDragStart = { off ->
                        drag = (off.x / size.width).coerceIn(0f, 1f)
                        onScrub((drag!! * dur).toLong())
                    },
                    onDragEnd = {
                        drag?.let { onSeekTo((it * dur).toLong()) }
                        drag = null
                        onScrub(null)
                        onInteract()
                    },
                    onDragCancel = { drag = null; onScrub(null) },
                    onHorizontalDrag = { change, _ ->
                        change.consume()
                        drag = (change.position.x / size.width).coerceIn(0f, 1f)
                        onScrub((drag!! * dur).toLong())
                        onInteract()
                    },
                )
            },
    ) {
        Canvas(Modifier.fillMaxSize()) {
            val cy = size.height / 2f
            val h = trackH.toPx()
            val r = CornerRadius(h / 2f)
            val top = cy - h / 2f
            drawRoundRect(Color.White.copy(alpha = 0.22f), Offset(0f, top), Size(size.width, h), r)
            val buf = (bufferedMs.toFloat() / dur).coerceIn(0f, 1f)
            drawRoundRect(Color.White.copy(alpha = 0.38f), Offset(0f, top), Size(size.width * buf, h), r)
            drawRoundRect(accent, Offset(0f, top), Size(size.width * frac, h), r)
            drawCircle(Color.White, thumbR.toPx(), Offset(size.width * frac, cy))
        }
    }
}
