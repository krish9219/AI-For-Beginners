package com.pocketreo.app.ui.components

import androidx.compose.animation.core.*
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.pocketreo.app.face.Oled
import com.pocketreo.app.ui.theme.Nunito
import com.pocketreo.app.ui.theme.Reo
import kotlin.math.PI
import kotlin.math.sin

/**
 * The Pocket Reo keychain, drawn in the shape of the product render: blush shell, panda ears, dark visor with the
 * live OLED, cheeks, embossed name, strap loop with a gold ring. Tap it to pat the pet.
 */
@Composable
fun PetDevice(
    modifier: Modifier = Modifier,
    width: Dp = 260.dp,
    float: Boolean = true,
    charging: Boolean = false,
    asleep: Boolean = false,
    label: String = "REO",
    onPat: ((Offset) -> Unit)? = null,
    screen: (Oled, Long) -> Unit,
) {
    val c = Reo.c
    val inf = rememberInfiniteTransition(label = "pet")
    val bob by inf.animateFloat(0f, 1f, infiniteRepeatable(tween(3600, easing = LinearEasing)), label = "bob")
    val glow by inf.animateFloat(0.35f, 1f, infiniteRepeatable(tween(1300, easing = FastOutSlowInEasing), RepeatMode.Reverse), label = "glow")
    val squish = remember { Animatable(1f) }
    var press by remember { mutableIntStateOf(0) }
    LaunchedEffect(press) { if (press > 0) { squish.animateTo(0.92f, tween(70)); squish.animateTo(1f, spring(0.32f, 420f)) } }
    var origin by remember { mutableStateOf(Offset.Zero) }
    val density = LocalDensity.current
    val tm = rememberTextMeasurer()
    val h = width * 0.98f
    val dy = if (float) (sin(bob * 2 * PI) * 5).toFloat() else 0f
    val tilt = if (float) (sin(bob * 2 * PI + 1.2) * 1.4).toFloat() else 0f

    Box(modifier.size(width, h + 26.dp).onGloballyPositioned { origin = it.positionInRoot() }, contentAlignment = Alignment.TopCenter) {
        // ground shadow
        Canvas(Modifier.matchParentSize()) {
            val s = 1f - (dy + 5f) / 40f
            drawOval(Color.Black.copy(alpha = if (c.dark) 0.45f else 0.13f), Offset(size.width * (0.5f - 0.3f * s), size.height - 22.dp.toPx()),
                Size(size.width * 0.6f * s, 14.dp.toPx()))
        }
        val inter = remember { MutableInteractionSource() }
        Box(
            Modifier.size(width, h).graphicsLayerCompat(dy, tilt, squish.value)
                .then(if (onPat != null) Modifier.clickable(inter, null) {
                    press++
                    onPat(origin + Offset(with(density) { width.toPx() } / 2, with(density) { h.toPx() } * 0.45f))
                } else Modifier)
        ) {
            Canvas(Modifier.matchParentSize()) { drawShell(this, c.shell, c.shellShade, c.earDark, c.cream, c.gold, c.dark, tm, label, charging, glow, c.mint) }
            // the visor + live OLED
            val vw = width * 0.66f; val vh = vw * 0.56f
            Box(Modifier.align(Alignment.TopCenter).padding(top = h * 0.30f).size(vw, vh).clip(RoundedCornerShape(vh * 0.42f)), contentAlignment = Alignment.Center) {
                Canvas(Modifier.matchParentSize()) {
                    drawRect(Brush.verticalGradient(listOf(Color(0xFF1B1A20), Color(0xFF0B0A0E))))
                }
                Box(Modifier.width(vw * 0.80f)) {
                    OledView(Modifier.fillMaxWidth(), glow = !asleep) { o, t -> if (!asleep) screen(o, t) }
                }
                Canvas(Modifier.matchParentSize()) {   // glass reflection
                    drawRoundRect(Brush.linearGradient(listOf(Color.White.copy(alpha = 0.13f), Color.Transparent), Offset(0f, 0f), Offset(size.width * 0.5f, size.height)),
                        cornerRadius = CornerRadius(size.height * 0.42f))
                    drawRoundRect(Color.White.copy(alpha = 0.07f), style = Stroke(1.5.dp.toPx()), cornerRadius = CornerRadius(size.height * 0.42f))
                }
            }
        }
    }
}

private fun Modifier.graphicsLayerCompat(dy: Float, tilt: Float, s: Float) = this.then(
    Modifier.graphicsLayer { translationY = dy * density; rotationZ = tilt; scaleX = s * (2f - s).coerceAtMost(1.04f); scaleY = s; transformOrigin = TransformOrigin(0.5f, 1f) }
)

private fun drawShell(d: DrawScope, shell: Color, shade: Color, earDark: Color, cream: Color, gold: Color, dark: Boolean, tm: TextMeasurer,
                      label: String, charging: Boolean, glow: Float, mint: Color) = with(d) {
    val w = size.width; val h = size.height
    // strap loop + gold ring
    drawRoundRect(shade, Offset(w * 0.43f, h * 0.0f), Size(w * 0.14f, h * 0.16f), CornerRadius(w * 0.07f), style = Stroke(w * 0.035f))
    drawCircle(gold, w * 0.045f, Offset(w * 0.5f, h * 0.02f), style = Stroke(w * 0.016f))
    // ears
    for (sx in listOf(0.2f, 0.8f)) {
        drawCircle(earDark, w * 0.135f, Offset(w * sx, h * 0.17f))
        if (dark) drawCircle(Color.White.copy(alpha = 0.16f), w * 0.135f, Offset(w * sx, h * 0.17f), style = Stroke(w * 0.008f))
        drawCircle(cream, w * 0.075f, Offset(w * sx + (if (sx < 0.5f) 0.012f else -0.012f) * w, h * 0.185f))
    }
    // body
    val body = Path().apply {
        addRoundRect(androidx.compose.ui.geometry.RoundRect(w * 0.06f, h * 0.12f, w * 0.94f, h * 0.98f,
            CornerRadius(w * 0.38f, h * 0.36f), CornerRadius(w * 0.38f, h * 0.36f), CornerRadius(w * 0.30f, h * 0.24f), CornerRadius(w * 0.30f, h * 0.24f)))
    }
    drawPath(body, Brush.verticalGradient(listOf(shell, shell, shade), startY = h * 0.1f, endY = h))
    // soft top highlight + side shading (matte plastic)
    drawPath(body, Brush.radialGradient(listOf(Color.White.copy(alpha = 0.32f), Color.Transparent), Offset(w * 0.38f, h * 0.24f), w * 0.5f))
    drawPath(body, Brush.horizontalGradient(listOf(Color.Black.copy(alpha = 0.06f), Color.Transparent, Color.Transparent, Color.Black.copy(alpha = 0.08f))))
    // side slide switch
    drawRoundRect(shade, Offset(w * 0.925f, h * 0.48f), Size(w * 0.03f, h * 0.12f), CornerRadius(w * 0.015f))
    // cheeks
    for (sx in listOf(0.22f, 0.78f)) drawOval(Brush.radialGradient(listOf(Color(0xFFFF6F8E).copy(alpha = 0.75f), Color(0xFFFF6F8E).copy(alpha = 0f)),
        Offset(w * sx, h * 0.78f), w * 0.085f), Offset(w * sx - w * 0.085f, h * 0.78f - w * 0.05f), Size(w * 0.17f, w * 0.1f))
    // embossed name
    val r = tm.measure(label, TextStyle(fontFamily = Nunito, fontWeight = FontWeight.Black, fontSize = (w / 13f / density).sp, letterSpacing = (w / 120f / density).sp))
    drawText(r, shade.copy(alpha = 0.95f), Offset((w - r.size.width) / 2f, h * 0.83f))
    drawText(r, Color.White.copy(alpha = 0.35f), Offset((w - r.size.width) / 2f - 1.2f, h * 0.83f - 1.2f))
    // USB-C port + charging glow
    drawRoundRect(Color(0xFF3A2B33).copy(alpha = 0.5f), Offset(w * 0.45f, h * 0.955f), Size(w * 0.1f, h * 0.018f), CornerRadius(w * 0.01f))
    if (charging) drawCircle(mint.copy(alpha = 0.35f * glow), w * 0.06f, Offset(w * 0.5f, h * 0.965f))
}

private fun Modifier.size(w: Dp, h: Dp) = this.width(w).height(h)
