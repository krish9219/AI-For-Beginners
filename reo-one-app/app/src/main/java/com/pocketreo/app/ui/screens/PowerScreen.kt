package com.pocketreo.app.ui.screens

import androidx.compose.animation.*
import androidx.compose.animation.core.*
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.pocketreo.app.core.*
import com.pocketreo.app.ui.LocalVm
import com.pocketreo.app.ui.components.*
import com.pocketreo.app.ui.theme.Reo

private data class ModeInfo(val mode: PowerMode, val icon: ImageVector, val days: String, val range: String, val peek: String,
                            val screen: String, val features: List<Pair<String, Boolean>>)

private val modes = listOf(
    ModeInfo(PowerMode.Normal, Icons.Rounded.Bolt, "≈ 2 days", "1.5–2.5 days", "checks for messages every 3 s", "screen 10 s · full brightness",
        listOf("Animated face" to true, "Games" to true, "Auto-play with your pair" to true, "Wake when picked up" to true, "Tap sounds" to true)),
    ModeInfo(PowerMode.Saver, Icons.Rounded.Eco, "≈ 3.7 days", "2.1–4.8 days", "checks every 6 s", "screen 8 s · medium brightness",
        listOf("Animated face" to true, "Games" to true, "Auto-play with your pair" to false, "Wake when picked up" to true, "Tap sounds" to true)),
    ModeInfo(PowerMode.Deep, Icons.Rounded.Bedtime, "≈ 11 days", "7.5–13.6 days", "checks every 20 s (messages take ~10 s)", "screen 5 s · low brightness",
        listOf("Animated face" to false, "Games" to false, "Auto-play with your pair" to false, "Wake when picked up" to false, "Tap sounds" to false)),
)

@Composable
fun PowerScreen(onBack: () -> Unit) {
    val c = Reo.c
    val vm = LocalVm.current
    val pet by vm.pet.collectAsStateWithLifecycle()
    val st = pet?.status
    Box(Modifier.fillMaxSize()) {
        BlobBackground()
        Column(Modifier.fillMaxSize()) {
            TopBar("Power", onBack)
            Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 18.dp)) {
                if (st != null) {
                    ReoCard(Modifier.fillMaxWidth()) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            BatteryRing(st.batteryPct, st.charge == ChargeState.Charging, st.charge == ChargeState.Full, size = 86.dp)
                            Spacer(Modifier.width(16.dp))
                            Column {
                                Text(if (st.usb) "Charging" else BatteryModel.left(st.batteryPct, st.effectiveMode), style = MaterialTheme.typography.titleLarge, color = c.ink)
                                Text("Running in ${st.effectiveMode.title}", style = MaterialTheme.typography.bodyMedium, color = c.ink2)
                                if (st.batteryMv > 0) Text("${"%.2f".format(st.batteryMv / 1000.0)} V", style = MaterialTheme.typography.bodySmall, color = c.ink3)
                                if (st.autoLevel > 0) Chip("Auto saver is on · battery low", c.peach, Modifier.padding(top = 6.dp), Icons.Rounded.AutoMode)
                            }
                        }
                    }
                }
                SectionLabel("Choose a mode")
                modes.forEach { m ->
                    ModeCard(m, st?.userMode == m.mode, st?.effectiveMode == m.mode && st.userMode != m.mode, st != null) { vm.setPower(m.mode) }
                    Spacer(Modifier.height(10.dp))
                }
                if (st?.devMode == true) {
                    ReoCard(Modifier.fillMaxWidth(), onClick = { vm.setPower(PowerMode.AlwaysOn) }) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            IconBubble(Icons.Rounded.Code, c.plum)
                            Spacer(Modifier.width(12.dp))
                            Column(Modifier.weight(1f)) {
                                Text("Always on (developer)", style = MaterialTheme.typography.titleMedium, color = c.ink)
                                Text("Never sleeps. For testing on the bench: about half a day.", style = MaterialTheme.typography.bodySmall, color = c.ink2)
                            }
                            if (st.userMode == PowerMode.AlwaysOn) Icon(Icons.Rounded.CheckCircle, null, tint = c.plum)
                        }
                    }
                }
                SectionLabel("Automatic")
                ReoCard(Modifier.fillMaxWidth(), pad = 8.dp) {
                    ToggleRow(Icons.Rounded.AutoMode, c.peach, "Auto saver", "Battery saver at 20%, Deep saver at 10%, back to your choice on the charger",
                        st?.let { !it.autoSaverOff } ?: true, st != null) { vm.setAutoSaver(it) }
                }
                Text("Battery life figures come from a power model of the Pocket Reo hardware (ESP32-C3 and SSD1306 datasheets, 600 mAh cell), " +
                    "not from measurements. Real life depends on how often you play and message.",
                    style = MaterialTheme.typography.bodySmall, color = c.ink3, modifier = Modifier.padding(8.dp, 14.dp, 8.dp, 40.dp).navigationBarsPadding())
            }
        }
    }
}

@Composable
private fun ModeCard(m: ModeInfo, selected: Boolean, autoActive: Boolean, enabled: Boolean, onClick: () -> Unit) {
    val c = Reo.c
    val col = when (m.mode) { PowerMode.Normal -> c.pinkDeep; PowerMode.Saver -> c.peach; else -> c.mint }
    val border by animateDpAsState(if (selected) 2.5.dp else 0.dp, label = "b")
    ReoCard(Modifier.fillMaxWidth().border(border, col, RoundedCornerShape(26.dp)), onClick = if (enabled) onClick else null) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            IconBubble(m.icon, col, 46.dp)
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text(m.mode.title, style = MaterialTheme.typography.titleLarge, color = c.ink)
                Text("${m.days} · ${m.range}", style = MaterialTheme.typography.bodySmall, color = col)
            }
            when {
                selected -> Icon(Icons.Rounded.CheckCircle, "Selected", tint = col, modifier = Modifier.size(28.dp))
                autoActive -> Chip("Auto", col)
            }
        }
        AnimatedVisibility(selected) {
            Column(Modifier.padding(top = 12.dp)) {
                Text("${m.peek.replaceFirstChar { it.uppercase() }} · ${m.screen}", style = MaterialTheme.typography.bodySmall, color = c.ink2)
                Spacer(Modifier.height(8.dp))
                m.features.forEach { (f, on) ->
                    Row(Modifier.padding(vertical = 2.dp), verticalAlignment = Alignment.CenterVertically) {
                        Icon(if (on) Icons.Rounded.Check else Icons.Rounded.Remove, null, tint = if (on) c.mint else c.ink3, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(8.dp))
                        Text(f, style = MaterialTheme.typography.bodyMedium, color = if (on) c.ink else c.ink3)
                    }
                }
                Text("Messages, faces, clock and battery always work.", style = MaterialTheme.typography.bodySmall, color = c.ink3, modifier = Modifier.padding(top = 6.dp))
            }
        }
    }
}
