package com.pocketreo.app.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.drawscope.scale
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlin.math.cos
import kotlin.math.sin
import kotlin.random.Random

enum class Fx { Hearts, Sparkles, Confetti, Bubbles, Zzz }

data class Burst(val at: Offset, val kind: Fx, val count: Int = 14, val spread: Float = 1f)

/** App-wide particle bus: any screen can emit a burst at a root position. */
object FxBus { val bursts = MutableSharedFlow<Burst>(extraBufferCapacity = 16) }

private class P(var x: Float, var y: Float, var vx: Float, var vy: Float, var rot: Float, val vr: Float, var life: Float,
                val max: Float, val size: Float, val color: Color, val kind: Fx, val g: Float)

private val palette = listOf(Color(0xFFFF7EA1), Color(0xFFFFB38A), Color(0xFF3FC9A6), Color(0xFF6CA8FF), Color(0xFFE7B354), Color(0xFFB98CFF))

/** Full-screen overlay that renders every burst with simple physics (gravity, drag, spin, fade). */
@Composable
fun ParticleLayer(modifier: Modifier = Modifier.fillMaxSize()) {
    val ps = remember { ArrayList<P>() }
    var frame by remember { mutableLongStateOf(0L) }
    LaunchedEffect(Unit) {
        FxBus.bursts.collect { b ->
            val d = b.spread
            repeat(b.count) {
                val a = when (b.kind) { Fx.Hearts, Fx.Bubbles, Fx.Zzz -> (-90 + Random.nextInt(-55, 55)).toFloat(); else -> Random.nextInt(0, 360).toFloat() }
                val sp = when (b.kind) { Fx.Confetti -> Random.nextFloat() * 900 + 500; Fx.Sparkles -> Random.nextFloat() * 420 + 160; Fx.Zzz -> 70f; else -> Random.nextFloat() * 260 + 180 } * d
                val rad = Math.toRadians(a.toDouble())
                val life = when (b.kind) { Fx.Confetti -> 2.4f; Fx.Zzz -> 2.2f; else -> 1.4f + Random.nextFloat() * 0.6f }
                val color = when (b.kind) { Fx.Hearts -> listOf(Color(0xFFFF6F91), Color(0xFFFF8FAB), Color(0xFFFF4F7B)).random()
                    Fx.Sparkles -> listOf(Color(0xFFFFD166), Color(0xFFFFF1B8), Color.White).random(); Fx.Bubbles -> Color(0xFF9EE6FF); Fx.Zzz -> Color(0xFFB9A7FF)
                    else -> palette.random() }
                ps += P(b.at.x + Random.nextFloat() * 10 - 5, b.at.y + Random.nextFloat() * 10 - 5, (cos(rad) * sp).toFloat(), (sin(rad) * sp).toFloat(),
                    Random.nextFloat() * 360, Random.nextFloat() * 360 - 180, life, life,
                    when (b.kind) { Fx.Confetti -> 9f + Random.nextFloat() * 6; Fx.Hearts -> 16f + Random.nextFloat() * 14; Fx.Zzz -> 18f; else -> 7f + Random.nextFloat() * 9 },
                    color, b.kind, when (b.kind) { Fx.Confetti -> 1300f; Fx.Hearts, Fx.Bubbles, Fx.Zzz -> -60f; else -> 240f })
            }
        }
    }
    LaunchedEffect(Unit) {
        var last = 0L
        while (true) withFrameNanos { t ->
            val dt = if (last == 0L) 0f else ((t - last) / 1e9f).coerceAtMost(0.05f); last = t
            if (ps.isNotEmpty()) {
                val it = ps.iterator()
                while (it.hasNext()) {
                    val p = it.next()
                    p.vy += p.g * dt; p.vx *= (1 - 1.6f * dt); if (p.kind != Fx.Confetti) p.vy *= (1 - 1.2f * dt)
                    p.x += p.vx * dt; p.y += p.vy * dt; p.rot += p.vr * dt; p.life -= dt
                    if (p.kind == Fx.Hearts || p.kind == Fx.Bubbles || p.kind == Fx.Zzz) p.x += sin(p.life * 6f) * 0.6f
                    if (p.life <= 0) it.remove()
                }
                frame = t
            }
        }
    }
    Canvas(modifier) {
        frame
        for (p in ps) {
            val a = (p.life / p.max).coerceIn(0f, 1f).let { if (p.kind == Fx.Confetti) minOf(1f, it * 3) else it }
            val grow = if (p.kind == Fx.Hearts) (1f - p.life / p.max).let { 0.6f + minOf(1f, it * 5f) * 0.4f } else 1f
            translate(p.x, p.y) { rotate(if (p.kind == Fx.Hearts || p.kind == Fx.Zzz) sin(p.life * 4f) * 14f else p.rot, Offset.Zero) { scale(grow, Offset.Zero) {
                when (p.kind) {
                    Fx.Hearts -> drawHeart(p.size, p.color.copy(alpha = a))
                    Fx.Sparkles -> drawStar(p.size, p.color.copy(alpha = a))
                    Fx.Confetti -> drawRect(p.color.copy(alpha = a), Offset(-p.size / 2, -p.size / 4), Size(p.size, p.size / 2))
                    Fx.Bubbles -> { drawCircle(p.color.copy(alpha = a * 0.5f), p.size); drawCircle(Color.White.copy(alpha = a * 0.8f), p.size * 0.3f, Offset(-p.size * 0.35f, -p.size * 0.35f)) }
                    Fx.Zzz -> drawZ(p.size, p.color.copy(alpha = a))
                }
            } } }
        }
    }
}

fun DrawScope.drawHeart(s: Float, c: Color) {
    val p = Path().apply {
        moveTo(0f, s * 0.35f)
        cubicTo(-s * 0.9f, -s * 0.25f, -s * 0.45f, -s * 0.85f, 0f, -s * 0.35f)
        cubicTo(s * 0.45f, -s * 0.85f, s * 0.9f, -s * 0.25f, 0f, s * 0.35f)
        close()
    }
    drawPath(p, c)
    drawCircle(Color.White.copy(alpha = c.alpha * 0.45f), s * 0.11f, Offset(-s * 0.28f, -s * 0.33f))
}

fun DrawScope.drawStar(s: Float, c: Color) {
    val p = Path()
    for (i in 0 until 8) {
        val r = if (i % 2 == 0) s else s * 0.28f
        val a = Math.PI / 4 * i - Math.PI / 2
        val x = (cos(a) * r).toFloat(); val y = (sin(a) * r).toFloat()
        if (i == 0) p.moveTo(x, y) else p.lineTo(x, y)
    }
    p.close(); drawPath(p, c)
}

private fun DrawScope.drawZ(s: Float, c: Color) {
    val w = s * 0.5f; val st = s * 0.12f
    drawLine(c, Offset(-w, -w), Offset(w, -w), st); drawLine(c, Offset(w, -w), Offset(-w, w), st); drawLine(c, Offset(-w, w), Offset(w, w), st)
}
