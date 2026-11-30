package com.pocketreo.app.ui.components

import androidx.compose.animation.*
import androidx.compose.animation.core.*
import androidx.compose.foundation.*
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.stateDescription
import com.pocketreo.app.core.Haptic
import com.pocketreo.app.core.Sound
import com.pocketreo.app.ui.LocalSfx
import com.pocketreo.app.ui.theme.Reo

/** Scale-on-press for anything tappable: the app's tactile feel. */
@Composable
fun Modifier.pressable(enabled: Boolean = true, sound: Sound? = Sound.Tap, haptic: Haptic? = Haptic.Tick, onClick: () -> Unit): Modifier {
    val sfx = LocalSfx.current
    val src = remember { MutableInteractionSource() }
    val pressed by src.collectIsPressedAsState()
    val s by animateFloatAsState(if (pressed) 0.955f else 1f, spring(0.5f, 900f), label = "press")
    return this.scale(s).clickable(src, null, enabled) { sound?.let { sfx.play(it, 0.55f) }; haptic?.let { sfx.buzz(it) }; onClick() }
}

@Composable
fun ReoCard(modifier: Modifier = Modifier, color: Color = Reo.c.card, pad: Dp = 18.dp, onClick: (() -> Unit)? = null, content: @Composable ColumnScope.() -> Unit) {
    val c = Reo.c
    Column(
        modifier.shadow(if (c.dark) 0.dp else 10.dp, RoundedCornerShape(26.dp), ambientColor = c.pink.copy(alpha = 0.25f), spotColor = c.pink.copy(alpha = 0.18f))
            .clip(RoundedCornerShape(26.dp)).background(color)
            .then(if (onClick != null) Modifier.pressable(onClick = onClick) else Modifier).padding(pad),
        content = content,
    )
}

@Composable
fun BigButton(text: String, modifier: Modifier = Modifier, icon: ImageVector? = null, enabled: Boolean = true, color: Color = Reo.c.pinkDeep,
              textColor: Color = Color.White, sound: Sound = Sound.Pop, onClick: () -> Unit) {
    val c = Reo.c
    val bg = if (enabled) color else c.ink3.copy(alpha = 0.35f)
    Row(
        modifier.height(58.dp).shadow(if (enabled && !c.dark) 14.dp else 0.dp, RoundedCornerShape(22.dp), spotColor = color.copy(alpha = 0.5f))
            .clip(RoundedCornerShape(22.dp))
            .background(Brush.verticalGradient(listOf(bg.copy(alpha = 0.92f).compositeOver(Color.White.copy(alpha = 0.15f)), bg)))
            .pressable(enabled, sound, Haptic.Click, onClick).padding(horizontal = 22.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.Center,
    ) {
        if (icon != null) { Icon(icon, null, tint = textColor, modifier = Modifier.size(22.dp)); Spacer(Modifier.width(10.dp)) }
        Text(text, color = textColor, style = MaterialTheme.typography.labelLarge, fontSize = 16.sp)
    }
}

@Composable
fun GhostButton(text: String, modifier: Modifier = Modifier, icon: ImageVector? = null, color: Color = Reo.c.ink, onClick: () -> Unit) {
    val c = Reo.c
    Row(modifier.height(52.dp).clip(RoundedCornerShape(20.dp)).background(c.ink.copy(alpha = 0.06f)).pressable(onClick = onClick).padding(horizontal = 18.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.Center) {
        if (icon != null) { Icon(icon, null, tint = color, modifier = Modifier.size(20.dp)); Spacer(Modifier.width(8.dp)) }
        Text(text, color = color, style = MaterialTheme.typography.labelLarge)
    }
}

@Composable
fun TopBar(title: String, onBack: (() -> Unit)?, modifier: Modifier = Modifier, actions: @Composable RowScope.() -> Unit = {}) {
    val c = Reo.c
    Row(modifier.fillMaxWidth().statusBarsPadding().padding(horizontal = 12.dp, vertical = 6.dp).height(52.dp), verticalAlignment = Alignment.CenterVertically) {
        if (onBack != null) {
            Box(Modifier.size(44.dp).clip(CircleShape).background(c.card).pressable(onClick = onBack), contentAlignment = Alignment.Center) {
                Icon(Icons.AutoMirrored.Rounded.ArrowBack, androidx.compose.ui.res.stringResource(com.pocketreo.app.R.string.back), tint = c.ink)
            }
            Spacer(Modifier.width(12.dp))
        } else Spacer(Modifier.width(8.dp))
        Text(title, style = MaterialTheme.typography.headlineSmall, color = c.ink, modifier = Modifier.weight(1f))
        actions()
    }
}

@Composable
fun SectionLabel(text: String, modifier: Modifier = Modifier) {
    Text(text.uppercase(), style = MaterialTheme.typography.labelMedium, color = Reo.c.ink3, modifier = modifier.padding(start = 6.dp, top = 18.dp, bottom = 8.dp))
}

@Composable
fun IconBubble(icon: ImageVector, tint: Color, size: Dp = 42.dp) {
    Box(Modifier.size(size).clip(RoundedCornerShape(size * 0.36f)).background(tint.copy(alpha = 0.16f)), contentAlignment = Alignment.Center) {
        Icon(icon, null, tint = tint, modifier = Modifier.size(size * 0.55f))
    }
}

@Composable
fun SettingRow(icon: ImageVector, tint: Color, title: String, sub: String? = null, modifier: Modifier = Modifier, onClick: (() -> Unit)? = null,
               trailing: @Composable (() -> Unit)? = { Icon(Icons.AutoMirrored.Rounded.KeyboardArrowRight, null, tint = Reo.c.ink3) }) {
    val c = Reo.c
    Row(modifier.fillMaxWidth().clip(RoundedCornerShape(18.dp)).then(if (onClick != null) Modifier.pressable(onClick = onClick) else Modifier)
        .padding(horizontal = 6.dp, vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
        IconBubble(icon, tint)
        Spacer(Modifier.width(14.dp))
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.titleMedium, color = c.ink)
            if (sub != null) Text(sub, style = MaterialTheme.typography.bodySmall, color = c.ink2)
        }
        trailing?.invoke()
    }
}

@Composable
fun ReoSwitch(checked: Boolean, onChange: (Boolean) -> Unit, enabled: Boolean = true) {
    val c = Reo.c
    val sfx = LocalSfx.current
    // The thumb stretches while it travels and settles with a little overshoot.
    val pos by animateFloatAsState(if (checked) 1f else 0f, spring(0.55f, 420f), label = "sw")
    val stretch = 1f + 0.45f * (1f - kotlin.math.abs(pos * 2f - 1f)).coerceIn(0f, 1f)
    val bg by animateColorAsState(if (checked) c.pinkDeep else c.ink3.copy(alpha = 0.35f), tween(220), label = "swc")
    Box(Modifier.size(50.dp, 30.dp).clip(CircleShape).background(if (enabled) bg else bg.copy(alpha = 0.4f))
        .semantics { role = androidx.compose.ui.semantics.Role.Switch; stateDescription = if (checked) "on" else "off" }
        .clickable(enabled = enabled) { sfx.play(if (checked) Sound.ToggleOff else Sound.ToggleOn, 0.45f); sfx.buzz(Haptic.Click); onChange(!checked) }) {
        val w = 26.dp * stretch
        Box(Modifier.offset(x = 2.dp + (22.dp + 26.dp - w) * pos, y = 2.dp).size(w, 26.dp).shadow(3.dp, CircleShape).clip(CircleShape).background(Color.White))
    }
}

@Composable
fun ToggleRow(icon: ImageVector, tint: Color, title: String, sub: String?, checked: Boolean, enabled: Boolean = true, onChange: (Boolean) -> Unit) =
    SettingRow(icon, tint, title, sub, trailing = { ReoSwitch(checked, onChange, enabled) })

@Composable
fun Chip(text: String, color: Color, modifier: Modifier = Modifier, icon: ImageVector? = null, filled: Boolean = false) {
    Row(modifier.clip(CircleShape).background(if (filled) color else color.copy(alpha = 0.14f)).padding(horizontal = 11.dp, vertical = 5.dp),
        verticalAlignment = Alignment.CenterVertically) {
        if (icon != null) { Icon(icon, null, tint = if (filled) Color.White else color, modifier = Modifier.size(14.dp)); Spacer(Modifier.width(5.dp)) }
        Text(text, style = MaterialTheme.typography.labelMedium, color = if (filled) Color.White else color)
    }
}

/** Battery ring with a liquid sweep and an animated charging bolt. */
@Composable
fun BatteryRing(pct: Int, charging: Boolean, full: Boolean, modifier: Modifier = Modifier, size: Dp = 92.dp) {
    val c = Reo.c
    val anim by animateFloatAsState(pct / 100f, tween(1100, easing = FastOutSlowInEasing), label = "bat")
    val inf = rememberInfiniteTransition(label = "chg")
    val pulse by inf.animateFloat(0f, 1f, infiniteRepeatable(tween(1600, easing = LinearEasing)), label = "p")
    val col = when { full || charging -> c.mint; pct <= 15 -> c.danger; pct <= 30 -> c.peach; else -> c.pinkDeep }
    Box(modifier.size(size), contentAlignment = Alignment.Center) {
        Canvas(Modifier.matchParentSize()) {
            val st = size.toPx() * 0.1f
            drawArc(c.ink.copy(alpha = 0.07f), 0f, 360f, false, Offset(st / 2, st / 2), Size(this.size.width - st, this.size.height - st), style = Stroke(st, cap = StrokeCap.Round))
            drawArc(Brush.sweepGradient(listOf(col.copy(alpha = 0.55f), col, col.copy(alpha = 0.55f))), -90f, 360f * anim, false, Offset(st / 2, st / 2),
                Size(this.size.width - st, this.size.height - st), style = Stroke(st, cap = StrokeCap.Round))
            if (charging && !full) {
                val a = -90f + 360f * anim * pulse
                drawArc(Color.White.copy(alpha = 0.7f * (1 - pulse)), a - 6, 12f, false, Offset(st / 2, st / 2), Size(this.size.width - st, this.size.height - st), style = Stroke(st * 0.7f, cap = StrokeCap.Round))
            }
        }
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            RollingNumber(pct, MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Black), c.ink, "%")
            Text(androidx.compose.ui.res.stringResource(when { full -> com.pocketreo.app.R.string.battery_full; charging -> com.pocketreo.app.R.string.battery_charging
                else -> com.pocketreo.app.R.string.battery }), style = MaterialTheme.typography.labelSmall, color = if (charging || full) c.mint else c.ink3, maxLines = 1)
        }
    }
}

@Composable
fun EmptyHint(title: String, body: String, modifier: Modifier = Modifier) {
    Column(modifier.fillMaxWidth().padding(24.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Text(title, style = MaterialTheme.typography.titleMedium, color = Reo.c.ink, textAlign = TextAlign.Center)
        Spacer(Modifier.height(6.dp))
        Text(body, style = MaterialTheme.typography.bodyMedium, color = Reo.c.ink2, textAlign = TextAlign.Center)
    }
}

/** Soft animated blobs behind content. */
@Composable
fun BlobBackground(modifier: Modifier = Modifier) {
    val c = Reo.c
    val inf = rememberInfiniteTransition(label = "blob")
    val t by inf.animateFloat(0f, 6.2832f, infiniteRepeatable(tween(14000, easing = LinearEasing)), label = "t")
    Canvas(modifier.fillMaxSize()) {
        drawRect(Brush.verticalGradient(listOf(c.bg2, c.bg)))
        drawCircle(c.pink.copy(alpha = if (c.dark) 0.14f else 0.22f), size.width * 0.55f, Offset(size.width * (0.15f + 0.05f * kotlin.math.sin(t)), size.height * 0.12f))
        drawCircle(c.peach.copy(alpha = if (c.dark) 0.10f else 0.20f), size.width * 0.45f, Offset(size.width * (0.95f + 0.04f * kotlin.math.cos(t)), size.height * (0.30f + 0.02f * kotlin.math.sin(t * 2))))
        drawCircle(c.mint.copy(alpha = if (c.dark) 0.07f else 0.12f), size.width * 0.5f, Offset(size.width * 0.2f, size.height * (0.85f + 0.03f * kotlin.math.cos(t))))
    }
}
