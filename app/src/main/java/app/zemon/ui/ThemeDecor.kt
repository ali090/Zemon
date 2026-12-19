package app.zemon.ui

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.withTransform
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin
import kotlin.random.Random

private class Particle(val x: Float, val phase: Float, val speed: Float, val size: Float, val sway: Float, val spin: Float)

private fun makeParticles(n: Int, minS: Float, maxS: Float, seed: Int) = Random(seed).let { r ->
    List(n) { Particle(r.nextFloat(), r.nextFloat(), 0.6f + r.nextFloat() * 0.8f, minS + r.nextFloat() * (maxS - minS), 20f + r.nextFloat() * 40f, r.nextFloat() * 360f) }
}

private enum class Motion { FALL, RISE, DRIFT, TWINKLE }
private enum class Shape { PETAL, DOT }

private class Look(
    val top: Color, val mid: Color, val bottom: Color,
    val color: Color, val shape: Shape, val motion: Motion,
    val count: Int, val minSize: Float, val maxSize: Float, val alpha: Float, val seconds: Int,
)

private fun lookOf(id: String) = when (id) {
    "sakura" -> Look(Color(0xFF1A0F14), Color(0xFF241420), Color(0xFF1A0F14), Color(0xFFFFC2D6), Shape.PETAL, Motion.FALL, 16, 5f, 11f, 0.55f, 18)
    "snow" -> Look(Color(0xFFF4F8FD), Color(0xFFE3EDF8), Color(0xFFF4F8FD), Color(0xFFFFFFFF), Shape.DOT, Motion.FALL, 34, 1.5f, 4.5f, 1f, 14)
    "desert" -> Look(Color(0xFF2A1A0E), Color(0xFF1C140C), Color(0xFF18130C), Color(0xFFE8C48A), Shape.DOT, Motion.DRIFT, 26, 1f, 3f, 0.5f, 16)
    "forest" -> Look(Color(0xFF0B130F), Color(0xFF0F1D15), Color(0xFF0B130F), Color(0xFFD7F56B), Shape.DOT, Motion.TWINKLE, 20, 2f, 4f, 0.9f, 5)
    "ocean" -> Look(Color(0xFF08202E), Color(0xFF0A1118), Color(0xFF07131C), Color(0xFF9EE0FF), Shape.DOT, Motion.RISE, 18, 2f, 7f, 0.35f, 14)
    "mocha" -> Look(Color(0xFF21160F), Color(0xFF15100E), Color(0xFF1A110C), Color(0xFFE2B48F), Shape.DOT, Motion.RISE, 14, 1.5f, 3.5f, 0.4f, 20)
    "lavender" -> Look(Color(0xFFF7F4FC), Color(0xFFEAE2F8), Color(0xFFF7F4FC), Color(0xFFB79BEA), Shape.PETAL, Motion.FALL, 14, 4f, 9f, 0.6f, 20)
    else -> Look(Color(0xFF0E0E13), Color(0xFF14121F), Color(0xFF0E0E13), Color(0xFFFFFFFF), Shape.DOT, Motion.TWINKLE, 28, 1f, 2.6f, 0.9f, 6)
}

private fun DrawScope.blossom(c: Offset, r: Float, turn: Float, alpha: Float = 1f) {
    rotate(turn, c) {
        for (i in 0 until 5) {
            val a = (i * 72f - 90f) * (PI / 180f).toFloat()
            val tip = Offset(c.x + cos(a) * r, c.y + sin(a) * r)
            val path = Path().apply {
                moveTo(c.x, c.y)
                val l = Offset(c.x + cos(a - 0.75f) * r * 0.95f, c.y + sin(a - 0.75f) * r * 0.95f)
                val rr = Offset(c.x + cos(a + 0.75f) * r * 0.95f, c.y + sin(a + 0.75f) * r * 0.95f)
                quadraticTo(l.x, l.y, tip.x, tip.y)
                quadraticTo(rr.x, rr.y, c.x, c.y)
                close()
            }
            drawPath(path, Brush.radialGradient(listOf(Color(0xFFFF7FA8).copy(alpha = alpha), Color(0xFFFFD6E4).copy(alpha = alpha)), c, r))
        }
        drawCircle(Color(0xFFD94A7B).copy(alpha = alpha), r * 0.14f, c)
        for (i in 0 until 6) {
            val a = (i * 60f) * (PI / 180f).toFloat()
            drawCircle(Color(0xFFFFE9A8).copy(alpha = alpha), r * 0.06f, Offset(c.x + cos(a) * r * 0.3f, c.y + sin(a) * r * 0.3f))
        }
    }
}

/** A branch entering from the top corner. [flip] mirrors it for the right-hand side. */
private fun DrawScope.branch(flip: Boolean, scale: Float) {
    val w = size.width
    fun p(x: Float, y: Float) = Offset(if (flip) w - x * scale else x * scale, y * scale)
    val wood = Color(0xFF4A2B33)
    fun twig(a: Offset, b: Offset, c: Offset, width: Float) {
        val path = Path().apply { moveTo(a.x, a.y); quadraticTo(b.x, b.y, c.x, c.y) }
        drawPath(path, wood, style = Stroke(width * scale, cap = StrokeCap.Round))
    }
    twig(p(-10f, 70f), p(60f, 40f), p(170f, 60f), 7f)
    twig(p(60f, 48f), p(90f, 100f), p(140f, 135f), 4f)
    twig(p(110f, 52f), p(130f, 20f), p(190f, 8f), 3.5f)
    twig(p(-10f, 120f), p(30f, 110f), p(75f, 150f), 4f)
    val flowers = listOf(
        Triple(p(60f, 48f), 17f, 10f), Triple(p(112f, 55f), 15f, 30f), Triple(p(168f, 60f), 14f, 0f),
        Triple(p(140f, 135f), 14f, 18f), Triple(p(188f, 10f), 12f, 40f), Triple(p(75f, 150f), 13f, 5f),
        Triple(p(25f, 100f), 15f, 22f), Triple(p(128f, 22f), 11f, 15f),
    )
    flowers.forEach { (c, r, t) -> blossom(c, r * scale, t) }
    listOf(p(150f, 95f), p(95f, 120f), p(200f, 40f)).forEach {
        drawCircle(Color(0xFFFF7FA8), 4.5f * scale, it)
    }
}

/** Themed gradient background with branches / particles drawn over the content. */
@Composable
fun ThemeBackdrop(themeId: String, amoled: Boolean, showDecor: Boolean, content: @Composable () -> Unit) {
    val look = remember(themeId) { lookOf(themeId) }
    val light = themeById(themeId).light
    val parts = remember(themeId) { makeParticles(look.count, look.minSize, look.maxSize, themeId.hashCode()) }
    val base = if (amoled && !light) Brush.verticalGradient(listOf(Color.Black, Color.Black))
    else Brush.verticalGradient(listOf(look.top, look.mid, look.bottom))
    Box(Modifier.fillMaxSize().background(base)) {
        content()
        if (showDecor) {
            val t = rememberInfiniteTransition(label = "decor")
            val time by t.animateFloat(
                0f, 1f,
                infiniteRepeatable(tween(look.seconds * 1000, easing = LinearEasing), RepeatMode.Restart),
                label = "t",
            )
            Canvas(Modifier.fillMaxSize()) {
                val d = density
                val unit = d / 2.6f * 2f
                if (themeId == "sakura") {
                    branch(false, 1.35f * unit)
                    branch(true, 1.35f * unit)
                }
                if (themeId == "desert") {
                    drawCircle(
                        Brush.radialGradient(listOf(Color(0x66FFB347), Color.Transparent), Offset(size.width * 0.85f, size.height * 0.05f), size.width * 0.7f),
                        size.width * 0.7f, Offset(size.width * 0.85f, size.height * 0.05f),
                    )
                }
                if (themeId == "ocean") {
                    for (k in 0 until 3) {
                        val path = Path()
                        val y0 = 30f * unit + k * 14f * unit
                        path.moveTo(0f, y0)
                        var x = 0f
                        while (x <= size.width) {
                            path.lineTo(x, y0 + sin((x / size.width * 6f + time * 2f * PI.toFloat() * (k + 1) / 2f)) * 6f * unit)
                            x += 12f
                        }
                        drawPath(path, Color(0x2238BDF8), style = Stroke(1.5f * unit))
                    }
                }
                parts.forEach { p ->
                    val prog = (time * p.speed + p.phase) % 1f
                    val s = p.size * unit
                    val a = look.alpha
                    when (look.motion) {
                        Motion.FALL, Motion.RISE -> {
                            val y = if (look.motion == Motion.FALL) -20f + prog * (size.height + 40f) else size.height + 20f - prog * (size.height + 40f)
                            val x = p.x * size.width + sin((prog * 2f * PI + p.phase * 6f).toFloat()) * p.sway
                            drawParticle(look, Offset(x, y), s, p.spin + prog * 540f, a, themeId == "ocean")
                        }
                        Motion.DRIFT -> {
                            val x = -20f + prog * (size.width + 40f)
                            val y = p.x * size.height + sin((prog * 2f * PI + p.phase * 6f).toFloat()) * p.sway
                            drawParticle(look, Offset(x, y), s, 0f, a, false)
                        }
                        Motion.TWINKLE -> {
                            val pulse = (0.5f + 0.5f * sin((time * 2f * PI + p.phase * 6.28f).toFloat() * (1 + (p.speed * 2).toInt()))).coerceIn(0f, 1f)
                            val x = p.x * size.width + sin((time * 2f * PI + p.phase * 6f).toFloat()) * p.sway * 0.4f
                            val y = ((p.phase * 7f) % 1f) * size.height
                            drawParticle(look, Offset(x, y), s, 0f, a * pulse, false)
                        }
                    }
                }
            }
        }
    }
}

private fun DrawScope.drawParticle(look: Look, at: Offset, s: Float, spin: Float, alpha: Float, ring: Boolean) {
    val c = look.color.copy(alpha = alpha)
    if (look.shape == Shape.PETAL) {
        withTransform({ rotate(spin, at) }) {
            val path = Path().apply {
                moveTo(at.x, at.y - s)
                quadraticTo(at.x + s * 0.9f, at.y - s * 0.2f, at.x, at.y + s)
                quadraticTo(at.x - s * 0.9f, at.y - s * 0.2f, at.x, at.y - s)
                close()
            }
            drawPath(path, c)
        }
    } else if (ring) {
        drawCircle(c, s, at, style = Stroke(1.2f))
    } else {
        drawCircle(c, s, at)
    }
}
