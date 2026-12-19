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

private class Petal(val x: Float, val phase: Float, val speed: Float, val size: Float, val sway: Float, val spin: Float)

private val petals = Random(7).let { r ->
    List(16) { Petal(r.nextFloat(), r.nextFloat(), 0.6f + r.nextFloat() * 0.8f, 5f + r.nextFloat() * 6f, 20f + r.nextFloat() * 40f, r.nextFloat() * 360f) }
}

private val petalPink = Color(0xFFFFC2D6)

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

/** Gradient background, hanging blossom branches and falling petals. */
@Composable
fun SakuraBackdrop(showDecor: Boolean, content: @Composable () -> Unit) {
    Box(
        Modifier.fillMaxSize().background(
            Brush.verticalGradient(listOf(Color(0xFF1A0F14), Color(0xFF241420), Color(0xFF1A0F14))),
        ),
    ) {
        content()
        if (showDecor) {
            val t = rememberInfiniteTransition(label = "petals")
            val time by t.animateFloat(
                0f, 1f,
                infiniteRepeatable(tween(18000, easing = LinearEasing), RepeatMode.Restart),
                label = "t",
            )
            Canvas(Modifier.fillMaxSize()) {
                val d = density
                branch(false, 1.35f * d / 2.6f * 2f)
                branch(true, 1.35f * d / 2.6f * 2f)
                petals.forEach { p ->
                    val prog = (time * p.speed + p.phase) % 1f
                    val y = -20f + prog * (size.height + 40f)
                    val x = p.x * size.width + sin((prog * 2f * PI + p.phase * 6f).toFloat()) * p.sway
                    val s = p.size * d / 2.6f * 2f
                    withTransform({ rotate(p.spin + prog * 360f * 1.5f, Offset(x, y)) }) {
                        val path = Path().apply {
                            moveTo(x, y - s)
                            quadraticTo(x + s * 0.9f, y - s * 0.2f, x, y + s)
                            quadraticTo(x - s * 0.9f, y - s * 0.2f, x, y - s)
                            close()
                        }
                        drawPath(path, petalPink.copy(alpha = 0.55f))
                    }
                }
            }
        }
    }
}
