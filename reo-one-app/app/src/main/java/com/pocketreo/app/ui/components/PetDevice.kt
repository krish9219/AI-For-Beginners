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
import androidx.compose.ui.graphics.StrokeCap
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
import com.pocketreo.app.core.PetColor
import androidx.compose.ui.graphics.drawscope.clipPath
import com.pocketreo.app.ui.theme.Nunito
import com.pocketreo.app.ui.theme.Reo
import kotlin.math.PI
import kotlin.math.sin

/**
 * The Pocket Reo keychain, drawn from the product photos: a bean-shaped matte body, round bear ears with a coloured
 * inside, the black "mask" that frames the live OLED, solid cheeks, the engraved name, a top loop with a split ring and
 * the lanyard. Colours come from the pet's real colourway ([LocalPetColor]). Tap it to pat the pet.
 * All geometry is in fractions of the width ([ReoShape], generated from the website's 3D model).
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
    val pc = LocalPetColor.current
    val inf = rememberInfiniteTransition(label = "pet")
    val bob by inf.animateFloat(0f, 1f, infiniteRepeatable(tween(3600, easing = LinearEasing)), label = "bob")
    val glow by inf.animateFloat(0.35f, 1f, infiniteRepeatable(tween(1300, easing = FastOutSlowInEasing), RepeatMode.Reverse), label = "glow")
    val squish = remember { Animatable(1f) }
    var press by remember { mutableIntStateOf(0) }
    LaunchedEffect(press) { if (press > 0) { squish.animateTo(0.92f, tween(70)); squish.animateTo(1f, spring(0.32f, 420f)) } }
    var origin by remember { mutableStateOf(Offset.Zero) }
    val density = LocalDensity.current
    val tm = rememberTextMeasurer()
    val h = width * ReoShape.HEIGHT
    val dy = if (float) (sin(bob * 2 * PI) * 5).toFloat() else 0f
    val tilt = if (float) (sin(bob * 2 * PI + 1.2) * 1.4).toFloat() else 0f

    Box(modifier.size(width, h + 24.dp).onGloballyPositioned { origin = it.positionInRoot() }, contentAlignment = Alignment.TopCenter) {
        Canvas(Modifier.matchParentSize()) {   // ground shadow
            val s = 1f - (dy + 5f) / 40f
            drawOval(Color.Black.copy(alpha = if (c.dark) 0.45f else 0.14f), Offset(size.width * (0.5f - 0.32f * s), size.height - 20.dp.toPx()),
                Size(size.width * 0.64f * s, 14.dp.toPx()))
        }
        val inter = remember { MutableInteractionSource() }
        Box(
            Modifier.size(width, h).graphicsLayerCompat(dy, tilt, squish.value)
                .then(if (onPat != null) Modifier.clickable(inter, null) {
                    press++
                    onPat(origin + Offset(with(density) { width.toPx() } / 2, with(density) { h.toPx() } * 0.48f))
                } else Modifier)
        ) {
            Canvas(Modifier.matchParentSize()) { drawReo(this, pc, c.dark, tm, label, charging, glow, c.mint) }
            // the live OLED inside the mask
            Box(Modifier.offset(x = width * (0.5f - ReoShape.SCREEN_W * 0.47f), y = width * (ReoShape.SCREEN_Y - ReoShape.SCREEN_W * 0.235f)).width(width * ReoShape.SCREEN_W * 0.94f).clip(RoundedCornerShape(width * ReoShape.SCREEN_R * 0.6f))) {
                OledView(Modifier.fillMaxWidth(), glow = !asleep) { o, t -> if (!asleep) screen(o, t) }
                Canvas(Modifier.matchParentSize()) {   // glass reflection
                    drawRect(Brush.linearGradient(listOf(Color.White.copy(alpha = 0.10f), Color.Transparent), Offset.Zero, Offset(size.width * 0.45f, size.height)))
                }
            }
        }
    }
}

private fun Modifier.graphicsLayerCompat(dy: Float, tilt: Float, s: Float) = this.then(
    Modifier.graphicsLayer { translationY = dy * density; rotationZ = tilt; scaleX = s * (2f - s).coerceAtMost(1.04f); scaleY = s; transformOrigin = TransformOrigin(0.5f, 1f) }
)

private fun mixC(a: Color, b: Color, t: Float) = Color(a.red + (b.red - a.red) * t, a.green + (b.green - a.green) * t, a.blue + (b.blue - a.blue) * t, 1f)

/** The body outline: a smooth curve through [ReoShape.BODY] (the 3D model's silhouette). */
private fun bodyPath(w: Float) = Path().apply {
    val p = ReoShape.BODY; val n = p.size / 2
    fun x(i: Int) = p[(i % n) * 2] * w
    fun y(i: Int) = p[(i % n) * 2 + 1] * w
    moveTo((x(n - 1) + x(0)) / 2, (y(n - 1) + y(0)) / 2)
    for (i in 0 until n) quadraticTo(x(i), y(i), (x(i) + x(i + 1)) / 2, (y(i) + y(i + 1)) / 2)
    close()
}

/** The black mask: a peanut / goggle shape (two round lobes either side of the screen, a dip in the middle of the top
 *  and bottom edges), the same outline as the website's 3D model. */
private fun maskPath(w: Float) = Path().apply {
    fun p(x: Float) = x * w
    val S = ReoShape; val k = .552f
    val cx = S.MASK_CX; val rx = S.MASK_RX; val cy = S.MASK_CY; val ry = S.MASK_RY; val dt = S.MASK_DIP_TOP; val db = S.MASK_DIP_BOT
    val lx = .5f + cx + rx; val top = cy - ry; val bot = cy + ry; val cr = .5f + cx; val cl = .5f - cx
    moveTo(p(lx), p(cy))
    cubicTo(p(lx), p(cy - ry * k), p(cr + rx * k), p(top), p(cr), p(top))                         // right lobe
    cubicTo(p(cr - rx * .6f), p(top), p(.5f + cx * .32f), p(dt), p(.5f), p(dt))                    // top dip
    cubicTo(p(.5f - cx * .32f), p(dt), p(cl + rx * .6f), p(top), p(cl), p(top))
    cubicTo(p(cl - rx * k), p(top), p(1f - lx), p(cy - ry * k), p(1f - lx), p(cy))               // left lobe
    cubicTo(p(1f - lx), p(cy + ry * k), p(cl - rx * k), p(bot), p(cl), p(bot))
    cubicTo(p(cl + rx * .6f), p(bot), p(.5f - cx * .32f), p(db), p(.5f), p(db))                    // bottom dip
    cubicTo(p(.5f + cx * .32f), p(db), p(cr - rx * .6f), p(bot), p(cr), p(bot))
    cubicTo(p(cr + rx * k), p(bot), p(lx), p(cy + ry * k), p(lx), p(cy))
    close()
}

private fun drawReo(d: DrawScope, pc: PetColor, dark: Boolean, tm: TextMeasurer, label: String, charging: Boolean, glow: Float, mint: Color) = with(d) {
    val w = size.width
    val shell = Color(pc.shell); val black = Color(PetColor.BLACK)
    val shade = mixC(shell, Color.Black, 0.16f); val light = mixC(shell, Color.White, 0.35f)
    val S = ReoShape
    // top loop (body colour) + metal split ring, seen almost edge-on
    drawArc(shade, 180f, 180f, false, Offset(w * (.5f - S.LOOP_R), w * (S.LOOP_Y - S.LOOP_R)), Size(w * S.LOOP_R * 2, w * S.LOOP_R * 2), style = Stroke(w * S.LOOP_T, cap = StrokeCap.Round))
    drawOval(Color(pc.clip), Offset(w * (S.RING_X - S.RING_R * .42f), w * (S.RING_Y - S.RING_R)), Size(w * S.RING_R * .84f, w * S.RING_R * 2), style = Stroke(w * S.RING_T * 1.4f))
    // bear ears: black rim, coloured inside
    for (sgn in listOf(-1f, 1f)) {
        val ex = .5f + sgn * S.EAR_DX
        drawCircle(black, w * S.EAR_R, Offset(w * ex, w * S.EAR_Y))
        if (dark) drawCircle(Color.White.copy(alpha = 0.14f), w * S.EAR_R, Offset(w * ex, w * S.EAR_Y), style = Stroke(w * .006f))
        drawCircle(Color(pc.earInner), w * S.EAR_IN_R, Offset(w * (ex - sgn * S.EAR_IN_D), w * (S.EAR_Y + S.EAR_IN_D)))
    }
    // body
    val body = bodyPath(w)
    drawPath(body, Brush.verticalGradient(listOf(light, shell, shell, shade), startY = w * S.BODY_TOP, endY = w * S.BODY_BOTTOM))
    clipPath(body) {
        drawCircle(Brush.radialGradient(listOf(Color.White.copy(alpha = 0.30f), Color.Transparent), Offset(w * .34f, w * (S.BODY_TOP + .14f)), w * .5f), w * .5f, Offset(w * .34f, w * (S.BODY_TOP + .14f)))
        drawRect(Brush.horizontalGradient(listOf(Color.Black.copy(alpha = 0.10f), Color.Transparent, Color.Transparent, Color.Black.copy(alpha = 0.13f))))
        var y = w * S.BODY_TOP                            // fine 3D-print layer lines
        while (y < w * S.BODY_BOTTOM) { drawLine(Color.Black.copy(alpha = 0.018f), Offset(0f, y), Offset(w, y), w * .0025f); y += w * .011f }
    }
    if (dark) drawPath(body, Color.White.copy(alpha = 0.12f), style = Stroke(w * .006f))
    // side button
    drawRoundRect(shade, Offset(w * (.5f + S.BODY_HALF - .012f), w * (S.SCREEN_Y + .02f)), Size(w * .022f, w * .09f), CornerRadius(w * .011f))
    // mask + screen bezel
    val mask = maskPath(w)
    drawPath(mask, black)
    drawPath(mask, Brush.verticalGradient(listOf(Color.White.copy(alpha = 0.10f), Color.Transparent), startY = w * (S.MASK_CY - S.MASK_RY), endY = w * S.MASK_CY))
    drawRoundRect(Color(0xFF050507), Offset(w * (.5f - S.SCREEN_W / 2), w * (S.SCREEN_Y - S.SCREEN_H / 2)), Size(w * S.SCREEN_W, w * S.SCREEN_H), CornerRadius(w * S.SCREEN_R))
    // cheeks
    for (sgn in listOf(-1f, 1f)) {
        val cx = .5f + sgn * S.CHEEK_DX
        drawOval(Color(pc.cheek), Offset(w * (cx - S.CHEEK_RX), w * (S.CHEEK_Y - S.CHEEK_RY)), Size(w * S.CHEEK_RX * 2, w * S.CHEEK_RY * 2))
        drawOval(Color.White.copy(alpha = 0.18f), Offset(w * (cx - S.CHEEK_RX * .45f), w * (S.CHEEK_Y - S.CHEEK_RY * .7f)), Size(w * S.CHEEK_RX * .8f, w * S.CHEEK_RY * .5f))
    }
    // engraved name: dark cut with a light lower lip
    val r = tm.measure(label, TextStyle(fontFamily = Nunito, fontWeight = FontWeight.Black, fontSize = (w / 13.5f / density).sp, letterSpacing = (w / 140f / density).sp))
    val tx = (w - r.size.width) / 2f; val ty = w * S.LABEL_Y - r.size.height / 2f
    drawText(r, Color.White.copy(alpha = if (pc.darkShell) 0.12f else 0.45f), Offset(tx, ty + 1.2f))
    drawText(r, mixC(shell, Color.Black, if (pc.darkShell) 0.35f else 0.24f), Offset(tx, ty))
    // USB-C port + charging glow
    drawRoundRect(Color(0xFF26222A).copy(alpha = 0.55f), Offset(w * .45f, w * (S.BODY_BOTTOM - .024f)), Size(w * .1f, w * .016f), CornerRadius(w * .008f))
    if (charging) drawCircle(mint.copy(alpha = 0.35f * glow), w * .06f, Offset(w * .5f, w * (S.BODY_BOTTOM - .016f)))
}

private fun Modifier.size(w: Dp, h: Dp) = this.width(w).height(h)
