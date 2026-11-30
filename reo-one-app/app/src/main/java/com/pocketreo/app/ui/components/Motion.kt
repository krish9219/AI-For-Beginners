package com.pocketreo.app.ui.components

import androidx.compose.animation.*
import androidx.compose.animation.core.*
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.dp
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.border
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.material.icons.rounded.Check
import kotlinx.coroutines.delay

/** Cards float up and fade in one after another the first time a screen appears. */
fun Modifier.stagger(index: Int): Modifier = composed {
    val a = remember { Animatable(0f) }
    LaunchedEffect(Unit) { delay(40L * index.coerceAtMost(12)); a.animateTo(1f, spring(0.78f, 260f)) }
    val dy = with(LocalDensity.current) { 26.dp.toPx() }
    graphicsLayer { alpha = a.value.coerceIn(0f, 1f); translationY = (1f - a.value) * dy; scaleX = 0.96f + 0.04f * a.value; scaleY = scaleX }
}

/** A number that rolls up or down when it changes (battery %, counters). */
@Composable
fun RollingNumber(value: Int, style: TextStyle, color: Color, suffix: String = "") {
    AnimatedContent(value, transitionSpec = {
        val up = targetState > initialState
        (slideInVertically(spring(0.7f, 380f)) { if (up) it else -it } + fadeIn()) togetherWith
            (slideOutVertically(spring(0.7f, 380f)) { if (up) -it else it } + fadeOut()) using SizeTransform(clip = true)
    }, label = "roll") { v -> Text("$v$suffix", style = style, color = color) }
}

/** A gentle breathing scale for things that are waiting (scan radar, "tap now" prompts). */
@Composable
fun breathing(min: Float = 0.96f, max: Float = 1.04f, ms: Int = 1400): Float {
    val inf = rememberInfiniteTransition(label = "breath")
    val v by inf.animateFloat(min, max, infiniteRepeatable(tween(ms, easing = FastOutSlowInEasing), RepeatMode.Reverse), label = "b")
    return v
}

/** Round colour swatches for the pet's shell; the chosen one grows and gets a ring. */
@Composable
fun PetColorSwatches(selected: com.pocketreo.app.core.PetColor, enabled: Boolean = true, onPick: (com.pocketreo.app.core.PetColor) -> Unit) {
    val c = com.pocketreo.app.ui.theme.Reo.c
    val sfx = com.pocketreo.app.ui.LocalSfx.current
    @OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)
    androidx.compose.foundation.layout.FlowRow(horizontalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(10.dp),
        verticalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(10.dp)) {
        com.pocketreo.app.core.PetColor.entries.forEach { p ->
            val sel = p == selected && enabled
            val s by androidx.compose.animation.core.animateFloatAsState(if (sel) 1.12f else 1f, spring(0.45f, 500f), label = "sw")
            val label = androidx.compose.ui.res.stringResource(p.label)
            androidx.compose.foundation.layout.Box(Modifier.size(46.dp).graphicsLayer { scaleX = s; scaleY = s }
                .then(if (sel) Modifier.border(3.dp, c.ink, androidx.compose.foundation.shape.CircleShape) else Modifier)
                .padding(4.dp).clip(androidx.compose.foundation.shape.CircleShape)
                .background(androidx.compose.ui.graphics.Brush.linearGradient(listOf(Color(p.shell), Color(p.shell), Color(p.accent))))
                .semantics { contentDescription = label; this.selected = sel }
                .clickable { sfx.play(com.pocketreo.app.core.Sound.Magic, 0.45f); sfx.buzz(com.pocketreo.app.core.Haptic.Click); onPick(p) },
                contentAlignment = androidx.compose.ui.Alignment.Center) {
                if (sel) androidx.compose.material3.Icon(androidx.compose.material.icons.Icons.Rounded.Check, null,
                    tint = if (p == com.pocketreo.app.core.PetColor.Midnight) Color.White else c.ink, modifier = Modifier.size(20.dp))
            }
        }
    }
}
