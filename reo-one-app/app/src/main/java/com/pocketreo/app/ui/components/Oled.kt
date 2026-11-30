package com.pocketreo.app.ui.components

import android.graphics.Bitmap
import android.os.Build
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.blur
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.*
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import com.pocketreo.app.face.FaceAtlas
import com.pocketreo.app.face.Oled

/** OLED panel colours: the pet ships with a blue SSD1306/SSD1315; white and two-colour panels exist too. */
enum class PanelTint(val label: Int, val main: Color, val top: Color) {
    Blue(com.pocketreo.app.R.string.tint_blue, Color(0xFF7FD6FF), Color(0xFF7FD6FF)),
    White(com.pocketreo.app.R.string.tint_white, Color(0xFFEFF5FF), Color(0xFFEFF5FF)),
    Duo(com.pocketreo.app.R.string.tint_duo, Color(0xFF7FD6FF), Color(0xFFFFD45C)),
}

val LocalPanelTint = staticCompositionLocalOf { PanelTint.Blue }

/**
 * Draws a 128x64 buffer the way the real panel looks: crisp square pixels, a faint pixel grid, a soft bloom
 * (Android 12+), and the dark glass around it. [render] is called every frame with the frame time.
 */
@Composable
fun OledView(modifier: Modifier = Modifier, glow: Boolean = true, fps: Int = 30, render: (Oled, Long) -> Unit) {
    val tint = LocalPanelTint.current
    val oled = remember { Oled() }
    val bmp = remember { Bitmap.createBitmap(Oled.W, Oled.H, Bitmap.Config.ARGB_8888) }
    val img = remember { bmp.asImageBitmap() }
    val pixels = remember { IntArray(Oled.W * Oled.H) }
    var tick by remember { mutableLongStateOf(0L) }
    val renderNow by rememberUpdatedState(render)
    LaunchedEffect(fps) {
        val frameMs = 1000L / fps
        var last = 0L
        while (true) {
            withFrameMillis { t ->
                if (t - last >= frameMs) {
                    last = t
                    oled.clear(); renderNow(oled, System.currentTimeMillis())
                    val main = tint.main.toArgb(); val top = tint.top.toArgb()
                    for (i in pixels.indices) pixels[i] = if (oled.px[i]) (if (i < Oled.W * 16) top else main) else 0
                    bmp.setPixels(pixels, 0, Oled.W, 0, 0, Oled.W, Oled.H)
                    tick = t
                }
            }
        }
    }
    Box(modifier.aspectRatio(2f)) {
        if (glow && Build.VERSION.SDK_INT >= 31) {
            Canvas(Modifier.fillMaxSize().blur(7.dp)) {
                tick
                drawImage(img, dstSize = IntSize(size.width.toInt(), size.height.toInt()), filterQuality = FilterQuality.None, alpha = 0.85f)
            }
        }
        Canvas(Modifier.fillMaxSize()) {
            tick
            drawImage(img, dstOffset = IntOffset.Zero, dstSize = IntSize(size.width.toInt(), size.height.toInt()), filterQuality = FilterQuality.None)
            // pixel grid: the gaps between OLED pixels
            val px = size.width / Oled.W
            if (px >= 3f) {
                val g = Color.Black.copy(alpha = 0.32f); val w = px * 0.16f
                for (x in 1 until Oled.W) drawLine(g, Offset(x * px, 0f), Offset(x * px, size.height), w)
                for (y in 1 until Oled.H) drawLine(g, Offset(0f, y * px), Offset(size.width, y * px), w)
            }
        }
    }
}

/** A live, animated face exactly as the pet draws it (Faces::panda: blink, look-around, hop, sway, beat). */
@Composable
fun PetFace(atlas: FaceAtlas, face: Int, girl: Boolean, modifier: Modifier = Modifier, animated: Boolean = true, extras: Boolean = true,
            glow: Boolean = true, fps: Int = 30) {
    val epoch = remember(face) { System.currentTimeMillis() }
    OledView(modifier, glow, fps) { o, now ->
        atlas.compose(o, face, girl, atlas.poseAt(face, now, epoch, animated), extras)
    }
}
