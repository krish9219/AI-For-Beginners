package com.pocketreo.app.ui.screens

import androidx.compose.ui.res.stringResource
import androidx.compose.ui.res.pluralStringResource
import com.pocketreo.app.R
import androidx.compose.animation.*
import androidx.compose.animation.core.*
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.animation.animateContentSize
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

private data class ModeInfo(val mode: PowerMode, val icon: ImageVector, val days: Int, val detail: Int, val features: List<Pair<Int, Boolean>>)

private val modes = listOf(
    ModeInfo(PowerMode.Normal, Icons.Rounded.Bolt, R.string.pm_normal_days, R.string.pm_normal_detail,
        listOf(R.string.feat_anim to true, R.string.feat_games to true, R.string.feat_autoplay to true, R.string.feat_wake to true, R.string.feat_tap_sounds to true)),
    ModeInfo(PowerMode.Saver, Icons.Rounded.Eco, R.string.pm_saver_days, R.string.pm_saver_detail,
        listOf(R.string.feat_anim to true, R.string.feat_games to true, R.string.feat_autoplay to false, R.string.feat_wake to true, R.string.feat_tap_sounds to true)),
    ModeInfo(PowerMode.Deep, Icons.Rounded.Bedtime, R.string.pm_deep_days, R.string.pm_deep_detail,
        listOf(R.string.feat_anim to false, R.string.feat_games to false, R.string.feat_autoplay to false, R.string.feat_wake to false, R.string.feat_tap_sounds to false)),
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
            TopBar(stringResource(R.string.power_title), onBack)
            Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 18.dp)) {
                if (st != null) {
                    ReoCard(Modifier.fillMaxWidth()) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            BatteryRing(st.batteryPct, st.charge == ChargeState.Charging, st.charge == ChargeState.Full, size = 86.dp)
                            Spacer(Modifier.width(16.dp))
                            Column {
                                Text(if (st.usb) stringResource(R.string.battery_charging) else leftText(st.batteryPct, st.effectiveMode), style = MaterialTheme.typography.titleLarge, color = c.ink)
                                Text(stringResource(R.string.running_in, stringResource(st.effectiveMode.title)), style = MaterialTheme.typography.bodyMedium, color = c.ink2)
                                if (st.batteryMv > 0) Text("${"%.2f".format(st.batteryMv / 1000.0)} V", style = MaterialTheme.typography.bodySmall, color = c.ink3)
                                if (st.autoLevel > 0) Chip(stringResource(R.string.auto_saver_active), c.peach, Modifier.padding(top = 6.dp), Icons.Rounded.AutoMode)
                            }
                        }
                    }
                }
                SectionLabel(stringResource(R.string.choose_mode))
                modes.forEachIndexed { i, m ->
                    Box(Modifier.stagger(i + 1)) { ModeCard(m, st?.userMode == m.mode, st?.effectiveMode == m.mode && st.userMode != m.mode, st != null) { vm.setPower(m.mode) } }
                    Spacer(Modifier.height(10.dp))
                }
                if (st?.devMode == true) {
                    ReoCard(Modifier.fillMaxWidth(), onClick = { vm.setPower(PowerMode.AlwaysOn) }) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            IconBubble(Icons.Rounded.Code, c.plum)
                            Spacer(Modifier.width(12.dp))
                            Column(Modifier.weight(1f)) {
                                Text(stringResource(R.string.always_on_title), style = MaterialTheme.typography.titleMedium, color = c.ink)
                                Text(stringResource(R.string.always_on_body), style = MaterialTheme.typography.bodySmall, color = c.ink2)
                            }
                            if (st.userMode == PowerMode.AlwaysOn) Icon(Icons.Rounded.CheckCircle, null, tint = c.plum)
                        }
                    }
                }
                SectionLabel(stringResource(R.string.sec_automatic))
                ReoCard(Modifier.fillMaxWidth(), pad = 8.dp) {
                    ToggleRow(Icons.Rounded.AutoMode, c.peach, stringResource(R.string.auto_saver), stringResource(R.string.auto_saver_sub),
                        st?.let { !it.autoSaverOff } ?: true, st != null) { vm.setAutoSaver(it) }
                }
                Text(stringResource(R.string.power_footnote),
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
    ReoCard(Modifier.fillMaxWidth().border(border, col, RoundedCornerShape(26.dp)).animateContentSize(spring(0.8f, 300f)), onClick = if (enabled) onClick else null) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            IconBubble(m.icon, col, 46.dp)
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text(stringResource(m.mode.title), style = MaterialTheme.typography.titleLarge, color = c.ink)
                Text(stringResource(m.days), style = MaterialTheme.typography.bodySmall, color = col)
            }
            when {
                selected -> Icon(Icons.Rounded.CheckCircle, null, tint = col, modifier = Modifier.size(28.dp))
                autoActive -> Chip(stringResource(R.string.theme_auto), col)
            }
        }
        AnimatedVisibility(selected) {
            Column(Modifier.padding(top = 12.dp)) {
                Text(stringResource(m.detail), style = MaterialTheme.typography.bodySmall, color = c.ink2)
                Spacer(Modifier.height(8.dp))
                m.features.forEach { (f, on) ->
                    Row(Modifier.padding(vertical = 2.dp), verticalAlignment = Alignment.CenterVertically) {
                        Icon(if (on) Icons.Rounded.Check else Icons.Rounded.Remove, null, tint = if (on) c.mint else c.ink3, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(8.dp))
                        Text(stringResource(f), style = MaterialTheme.typography.bodyMedium, color = if (on) c.ink else c.ink3)
                    }
                }
                Text(stringResource(R.string.feat_always), style = MaterialTheme.typography.bodySmall, color = c.ink3, modifier = Modifier.padding(top = 6.dp))
            }
        }
    }
}
