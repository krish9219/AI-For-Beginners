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

/** The two sizes the pet is drawn at, so it looks the same from screen to screen. */
object PetSize { val Hero = 250.dp; val Small = 130.dp }

/**
 * The Pocket Reo keychain, drawn to its real dimensions (pocket-reo-site/src/reo_spec.js, via [ReoShape]): gumdrop matte
 * body, round bear ears with a coloured inside, the live OLED sunk 7 mm into the body at the bottom of a black
 * peanut-shaped pocket,
 * cheeks, the engraved name, a top loop with a split ring. Colours come from the pet's colourway ([LocalPetColor]).
 * The drawing is always [width] wide and width * [ReoShape.HEIGHT] tall (plus room for its shadow). Tap it to pat.
 */
@Composable
fun PetDevice(
    modifier: Modifier = Modifier,
    width: Dp = PetSize.Hero,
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
    val S = ReoShape
    val h = width * S.HEIGHT
    val dy = if (float) (sin(bob * 2 * PI) * 5).toFloat() else 0f
    val tilt = if (float) (sin(bob * 2 * PI + 1.2) * 1.4).toFloat() else 0f

    Box(modifier.size(width, h + 24.dp).onGloballyPositioned { origin = it.positionInRoot() }, contentAlignment = Alignment.TopCenter) {
        Canvas(Modifier.matchParentSize()) {   // ground shadow
            val s = 1f - (dy + 5f) / 40f
            drawOval(Color.Black.copy(alpha = if (c.dark) 0.45f else 0.14f), Offset(size.width * (0.5f - 0.36f * s), size.height - 20.dp.toPx()),
                Size(size.width * 0.72f * s, 14.dp.toPx()))
        }
        val inter = remember { MutableInteractionSource() }
        Box(
            Modifier.size(width, h).graphicsLayerCompat(dy, tilt, squish.value)
                .then(if (onPat != null) Modifier.clickable(inter, null) {
                    press++
                    onPat(origin + Offset(with(density) { width.toPx() } / 2, with(density) { width.toPx() } * (S.SCREEN_Y + S.SCREEN_H / 2)))
                } else Modifier)
        ) {
            Canvas(Modifier.matchParentSize()) { drawReo(this, pc, c.dark, tm, label, charging, glow, c.mint) }
            // the live OLED: 1 mm inside the screen window (128 x 64 pixels, 2:1)
            Box(Modifier.offset(x = width * (S.SCREEN_X + S.MM), y = width * (S.SCREEN_Y + (S.SCREEN_H - (S.SCREEN_W - 2 * S.MM) / 2) / 2))
                .width(width * (S.SCREEN_W - 2 * S.MM))) {
                OledView(Modifier.fillMaxWidth(), glow = !asleep) { o, t -> if (!asleep) screen(o, t) }
            }
            Canvas(Modifier.matchParentSize()) { drawRecess(this) }
        }
    }
}

private fun Modifier.graphicsLayerCompat(dy: Float, tilt: Float, s: Float) = this.then(
    Modifier.graphicsLayer { translationY = dy * density; rotationZ = tilt; scaleX = s * (2f - s).coerceAtMost(1.04f); scaleY = s; transformOrigin = TransformOrigin(0.5f, 1f) }
)

private fun mixC(a: Color, b: Color, t: Float) = Color(a.red + (b.red - a.red) * t, a.green + (b.green - a.green) * t, a.blue + (b.blue - a.blue) * t, 1f)

private fun smoothPath(p: FloatArray, w: Float) = Path().apply {      // closed curve through the points' midpoints
    val n = p.size / 2
    fun x(i: Int) = p[(i % n) * 2] * w
    fun y(i: Int) = p[(i % n) * 2 + 1] * w
    moveTo((x(n - 1) + x(0)) / 2, (y(n - 1) + y(0)) / 2)
    for (i in 0 until n) quadraticTo(x(i), y(i), (x(i) + x(i + 1)) / 2, (y(i) + y(i + 1)) / 2)
    close()
}
private fun polyPath(p: FloatArray, w: Float) = Path().apply {
    moveTo(p[0] * w, p[1] * w)
    for (i in 1 until p.size / 2) lineTo(p[i * 2] * w, p[i * 2 + 1] * w)
    close()
}

/** The screen sits [ReoShape.RECESS] deep inside the mask: shade the inside walls and add the glass. */
private fun drawRecess(d: DrawScope) = with(d) {
    val w = size.width; val S = ReoShape
    val opening = polyPath(S.OPENING, w)
    clipPath(opening) {
        val top = w * S.SCREEN_Y; val bot = w * (S.SCREEN_Y + S.SCREEN_H); val l = w * S.SCREEN_X; val r = w * (S.SCREEN_X + S.SCREEN_W)
        val wall = w * S.MM * 2.2f                         // the walls, seen from the front-ish, light from above
        drawRect(Brush.verticalGradient(listOf(Color.Black.copy(alpha = 0.85f), Color.Transparent), startY = top, endY = top + wall))
        drawRect(Brush.horizontalGradient(listOf(Color.Black.copy(alpha = 0.6f), Color.Transparent), startX = l, endX = l + wall * .7f))
        drawRect(Brush.horizontalGradient(listOf(Color.Transparent, Color.Black.copy(alpha = 0.6f)), startX = r - wall * .7f, endX = r))
        drawRect(Brush.verticalGradient(listOf(Color.Transparent, Color(0xFF2A2A30).copy(alpha = 0.9f)), startY = bot - wall * .45f, endY = bot))
        drawRect(Brush.linearGradient(listOf(Color.White.copy(alpha = 0.09f), Color.Transparent), Offset(l, top), Offset(l + (r - l) * .45f, bot)))
    }
    drawPath(opening, Color.White.copy(alpha = 0.10f), style = Stroke(w * S.MM * .35f))   // rounded lip of the opening
}

private fun drawReo(d: DrawScope, pc: PetColor, dark: Boolean, tm: TextMeasurer, label: String, charging: Boolean, glow: Float, mint: Color) = with(d) {
    val w = size.width
    val shell = Color(pc.shell); val black = Color(PetColor.BLACK)
    val shade = mixC(shell, Color.Black, 0.16f); val light = mixC(shell, Color.White, 0.35f)
    val S = ReoShape
    // top loop (body colour) + metal split ring, seen almost edge-on
    drawArc(shade, 180f, 180f, false, Offset(w * (.5f - S.LOOP_R), w * (S.LOOP_Y - S.LOOP_R)), Size(w * S.LOOP_R * 2, w * S.LOOP_R * 2), style = Stroke(w * S.LOOP_T * 2, cap = StrokeCap.Round))
    drawOval(Color(pc.clip), Offset(w * (.5f - S.RING_R * .42f), w * (S.RING_Y - S.RING_R)), Size(w * S.RING_R * .84f, w * S.RING_R * 2), style = Stroke(w * S.RING_T * 2))
    // bear ears: black rim, coloured inside
    for (sgn in listOf(-1f, 1f)) {
        val ex = .5f + sgn * S.EAR_DX
        drawCircle(black, w * S.EAR_R, Offset(w * ex, w * S.EAR_Y))
        if (dark) drawCircle(Color.White.copy(alpha = 0.14f), w * S.EAR_R, Offset(w * ex, w * S.EAR_Y), style = Stroke(w * .006f))
        drawCircle(Color(pc.earInner), w * S.EAR_IN_R, Offset(w * (ex - sgn * S.EAR_IN_SHIFT), w * (S.EAR_Y + S.EAR_IN_SHIFT)))
    }
    // body
    val body = smoothPath(S.BODY, w)
    drawPath(body, Brush.verticalGradient(listOf(light, shell, shell, shade), startY = w * S.BODY_TOP, endY = w * S.BODY_BOTTOM))
    clipPath(body) {
        drawCircle(Brush.radialGradient(listOf(Color.White.copy(alpha = 0.30f), Color.Transparent), Offset(w * .34f, w * (S.BODY_TOP + .12f)), w * .5f), w * .5f, Offset(w * .34f, w * (S.BODY_TOP + .12f)))
        drawRect(Brush.horizontalGradient(listOf(Color.Black.copy(alpha = 0.10f), Color.Transparent, Color.Transparent, Color.Black.copy(alpha = 0.13f))))
        var y = w * S.BODY_TOP                            // fine 3D-print layer lines
        while (y < w * S.BODY_BOTTOM) { drawLine(Color.Black.copy(alpha = 0.018f), Offset(0f, y), Offset(w, y), w * .0025f); y += w * .011f }
    }
    if (dark) drawPath(body, Color.White.copy(alpha = 0.12f), style = Stroke(w * .006f))
    // side button
    drawRoundRect(shade, Offset(w * (.5f + S.BODY_HALF - S.MM * .6f), w * (S.SCREEN_Y + S.MM * 2)), Size(w * S.MM * 1.1f, w * S.MM * 5), CornerRadius(w * S.MM * .55f))
    // mask + screen bezel
    // the peanut-shaped pocket: its sloped black walls run [ReoShape.RECESS] down into the body to the screen;
    // the top wall is in shadow, light catches the bottom wall (as in the product photos)
    val mask = polyPath(S.MASK, w)
    drawPath(mask, Color.Black.copy(alpha = 0.10f), style = Stroke(w * S.MM * 1.6f))                         // soft shadow round the mouth
    drawPath(mask, Brush.verticalGradient(listOf(Color(0xFF09090B), Color(0xFF141418), Color(0xFF25252B), Color(0xFF3A3A43)),
        startY = w * (S.SCREEN_Y - S.MM * 2.4f), endY = w * (S.SCREEN_Y + S.SCREEN_H + S.MM * 2.4f)))
    drawPath(mask, Brush.horizontalGradient(listOf(Color.Black.copy(alpha = 0.35f), Color.Transparent, Color.Transparent, Color.Black.copy(alpha = 0.35f)),
        startX = w * (.5f - S.SCREEN_W / 2 - S.MM * 4), endX = w * (.5f + S.SCREEN_W / 2 + S.MM * 4)))               // side walls turn away
    drawPath(mask, Color.White.copy(alpha = if (dark) 0.16f else 0.10f), style = Stroke(w * S.MM * .3f))      // the mouth's rounded edge
    drawPath(polyPath(S.OPENING, w), Color(0xFF050507))
    // cheeks
    for (sgn in listOf(-1f, 1f)) {
        val cx = .5f + sgn * S.CHEEK_DX
        drawOval(Color(pc.cheek), Offset(w * (cx - S.CHEEK_RX), w * (S.CHEEK_Y - S.CHEEK_RY)), Size(w * S.CHEEK_RX * 2, w * S.CHEEK_RY * 2))
        drawOval(Color.White.copy(alpha = 0.18f), Offset(w * (cx - S.CHEEK_RX * .45f), w * (S.CHEEK_Y - S.CHEEK_RY * .7f)), Size(w * S.CHEEK_RX * .8f, w * S.CHEEK_RY * .5f))
    }
    // engraved name: dark cut with a light lower lip
    val r = tm.measure(label, TextStyle(fontFamily = Nunito, fontWeight = FontWeight.Black, fontSize = (w * S.LABEL_H / 0.705f / density).sp, letterSpacing = (w * S.MM * .3f / density).sp))
    val tx = (w - r.size.width) / 2f; val ty = w * S.LABEL_Y - r.size.height / 2f
    drawText(r, Color.White.copy(alpha = if (pc.darkShell) 0.12f else 0.45f), Offset(tx, ty + 1.2f))
    drawText(r, mixC(shell, Color.Black, if (pc.darkShell) 0.35f else 0.24f), Offset(tx, ty))
    // USB-C port + charging glow
    drawRoundRect(Color(0xFF26222A).copy(alpha = 0.55f), Offset(w * (.5f - S.USB_W / 2), w * (S.BODY_BOTTOM - S.MM * 1.4f)), Size(w * S.USB_W, w * S.MM * .8f), CornerRadius(w * S.MM * .4f))
    if (charging) drawCircle(mint.copy(alpha = 0.35f * glow), w * S.MM * 3, Offset(w * .5f, w * (S.BODY_BOTTOM - S.MM)))
}

private fun Modifier.size(w: Dp, h: Dp) = this.width(w).height(h)
