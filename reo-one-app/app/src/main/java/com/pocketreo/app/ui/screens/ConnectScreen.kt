package com.pocketreo.app.ui.screens

import androidx.compose.ui.res.stringResource
import androidx.compose.ui.res.pluralStringResource
import com.pocketreo.app.R
import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.*
import androidx.compose.animation.core.*
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.pocketreo.app.core.LinkPhase
import com.pocketreo.app.core.Sound
import com.pocketreo.app.core.Haptic
import com.pocketreo.app.ui.LocalScreens
import com.pocketreo.app.ui.LocalSfx
import com.pocketreo.app.ui.LocalVm
import com.pocketreo.app.ui.components.*
import com.pocketreo.app.ui.theme.Reo
import kotlinx.coroutines.delay

/** Bluetooth permissions plus at least approximate location (the user may decline precise location). */
fun permsOk(ctx: android.content.Context) = perms().filter { it != Manifest.permission.ACCESS_FINE_LOCATION && it != Manifest.permission.ACCESS_COARSE_LOCATION }
    .all { ContextCompat.checkSelfPermission(ctx, it) == PackageManager.PERMISSION_GRANTED } && com.pocketreo.app.core.Locator.allowed(ctx)

// Location too: Android only delivers Bluetooth scan results to apps that may use them for location, and Find my Reo does
// (it remembers where the phone was when it last heard the pet).
private fun perms() = if (Build.VERSION.SDK_INT >= 31) arrayOf(Manifest.permission.BLUETOOTH_SCAN, Manifest.permission.BLUETOOTH_CONNECT,
    Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION)
    else arrayOf(Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION)

@Composable
fun ConnectScreen(onBack: () -> Unit, onConnected: () -> Unit) {
    val c = Reo.c
    val vm = LocalVm.current
    val sfx = LocalSfx.current
    val ctx = LocalContext.current
    val screens = LocalScreens.current
    var granted by remember { mutableStateOf(permsOk(ctx)) }
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { granted = permsOk(ctx) }
    val found by vm.scanner.found.collectAsStateWithLifecycle()
    val scanning by vm.scanner.scanning.collectAsStateWithLifecycle()
    val link by vm.linkState.collectAsStateWithLifecycle()
    var chose by remember { mutableStateOf(false) }

    LaunchedEffect(granted) { if (granted && vm.scanner.enabled) vm.scanner.start() }
    DisposableEffect(Unit) { onDispose { vm.scanner.stop() } }
    LaunchedEffect(link.phase, chose) {
        if (chose && link.phase == LinkPhase.Connected && !link.demo) { sfx.both(Sound.PetPair, Haptic.Success); delay(900); onConnected() }
    }

    Box(Modifier.fillMaxSize()) {
        BlobBackground()
        Column(Modifier.fillMaxSize()) {
            TopBar(stringResource(R.string.connect_title), onBack)
            Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 20.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                Radar(scanning || (chose && link.phase != LinkPhase.Connected && link.phase != LinkPhase.Error))
                when {
                    !vm.scanner.available -> Message(stringResource(R.string.no_ble_title), stringResource(R.string.no_ble_body))
                    !granted -> {
                        Message(stringResource(R.string.allow_bt_title), stringResource(R.string.allow_bt_body))
                        BigButton(stringResource(R.string.allow), Modifier.fillMaxWidth(), Icons.Rounded.Bluetooth) { launcher.launch(perms()) }
                    }
                    !vm.scanner.enabled -> {
                        Message(stringResource(R.string.bt_off_title), stringResource(R.string.bt_off_body))
                        BigButton(stringResource(R.string.open_bt_settings), Modifier.fillMaxWidth(), Icons.Rounded.Settings) { ctx.startActivity(Intent(Settings.ACTION_BLUETOOTH_SETTINGS)) }
                    }
                    chose && !link.demo -> Pairing(link.phase, link.detail)
                    else -> {
                        Text(if (found.isEmpty()) stringResource(R.string.looking_for_pet) else pluralStringResource(R.plurals.found_pets, found.size, found.size), style = MaterialTheme.typography.headlineSmall, color = c.ink)
                        Spacer(Modifier.height(10.dp))
                        found.forEach { p ->
                            ReoCard(Modifier.fillMaxWidth().padding(vertical = 5.dp), onClick = { chose = true; vm.connect(p) }) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    IconBubble(Icons.Rounded.Pets, c.pinkDeep)
                                    Spacer(Modifier.width(12.dp))
                                    Column(Modifier.weight(1f)) {
                                        Text(p.name, style = MaterialTheme.typography.titleMedium, color = c.ink)
                                        Text("${p.device.address} · ${stringResource(signal(p.rssi))}${if (p.bonded) " · " + stringResource(R.string.paired_before) else ""}", style = MaterialTheme.typography.bodySmall, color = c.ink2)
                                    }
                                    Icon(Icons.Rounded.ChevronRight, null, tint = c.ink3)
                                }
                            }
                        }
                        Spacer(Modifier.height(10.dp))
                        ReoCard(Modifier.fillMaxWidth(), color = c.cardHi) {
                            Text(stringResource(R.string.on_your_pet_steps), style = MaterialTheme.typography.titleMedium, color = c.ink)
                            Spacer(Modifier.height(8.dp))
                            Step(1, stringResource(R.string.step_1))
                            Step(2, stringResource(R.string.step_2))
                            Step(3, stringResource(R.string.step_3))
                            Spacer(Modifier.height(10.dp))
                            Box(Modifier.fillMaxWidth(0.75f).align(Alignment.CenterHorizontally).clip(RoundedCornerShape(14.dp)).background(androidx.compose.ui.graphics.Color(0xFF0D0C10)).padding(8.dp)) {
                                var secs by remember { mutableIntStateOf(60) }
                                LaunchedEffect(Unit) { while (true) { delay(1000); secs = if (secs <= 1) 60 else secs - 1 } }
                                OledView(Modifier.fillMaxWidth()) { o, _ -> screens.appPair(o, "482913", secs) }
                            }
                            Text(stringResource(R.string.pair_window_note),
                                style = MaterialTheme.typography.bodySmall, color = c.ink3, modifier = Modifier.padding(top = 8.dp))
                        }
                    }
                }
                Spacer(Modifier.height(16.dp))
                GhostButton(stringResource(R.string.use_demo_instead), Modifier.fillMaxWidth(), Icons.Rounded.AutoAwesome, c.pinkDeep) { vm.startDemo(); onConnected() }
                Spacer(Modifier.height(30.dp).navigationBarsPadding())
            }
        }
    }
}

private fun signal(rssi: Int) = when { rssi > -60 -> R.string.sig_close; rssi > -75 -> R.string.sig_near; else -> R.string.sig_far }

@Composable
private fun Radar(active: Boolean) {
    val c = Reo.c
    val inf = rememberInfiniteTransition(label = "radar")
    val t by inf.animateFloat(0f, 1f, infiniteRepeatable(tween(2200, easing = LinearEasing)), label = "t")
    Box(Modifier.size(210.dp), contentAlignment = Alignment.Center) {
        Canvas(Modifier.matchParentSize()) {
            if (active) for (k in 0 until 3) {
                val p = (t + k / 3f) % 1f
                drawCircle(c.pinkDeep.copy(alpha = (1 - p) * 0.5f), size.minDimension / 2 * p, style = Stroke(3.dp.toPx()))
            }
            drawCircle(c.pink.copy(alpha = 0.18f), size.minDimension * 0.28f)
        }
        Icon(Icons.Rounded.Bluetooth, null, tint = c.pinkDeep, modifier = Modifier.size(54.dp))
    }
}

@Composable
private fun Message(t: String, b: String) {
    val c = Reo.c
    Text(t, style = MaterialTheme.typography.headlineSmall, color = c.ink, textAlign = TextAlign.Center)
    Text(b, style = MaterialTheme.typography.bodyMedium, color = c.ink2, textAlign = TextAlign.Center, modifier = Modifier.padding(10.dp, 6.dp, 10.dp, 16.dp))
}

@Composable
private fun Step(n: Int, t: String) {
    val c = Reo.c
    Row(Modifier.padding(vertical = 5.dp), verticalAlignment = Alignment.Top) {
        Box(Modifier.size(24.dp).clip(CircleShape).background(c.pinkDeep), contentAlignment = Alignment.Center) {
            Text("$n", style = MaterialTheme.typography.labelMedium, color = androidx.compose.ui.graphics.Color.White)
        }
        Spacer(Modifier.width(10.dp))
        Text(t, style = MaterialTheme.typography.bodyMedium, color = c.ink)
    }
}

@Composable
private fun Pairing(phase: LinkPhase, detail: Int) {
    val c = Reo.c
    val steps = listOf(LinkPhase.Connecting to R.string.ph_connecting, LinkPhase.Pairing to R.string.ph_pairing, LinkPhase.Syncing to R.string.ph_reading, LinkPhase.Connected to R.string.ph_connected)
    val cur = steps.indexOfFirst { it.first == phase }
    Text(stringResource(if (phase == LinkPhase.Error) R.string.couldnt_connect else steps.getOrNull(cur)?.second ?: R.string.ph_connecting), style = MaterialTheme.typography.headlineSmall, color = if (phase == LinkPhase.Error) c.danger else c.ink)
    if (detail != 0) Text(stringResource(detail), style = MaterialTheme.typography.bodyMedium, color = c.ink2, textAlign = TextAlign.Center, modifier = Modifier.padding(8.dp))
    Spacer(Modifier.height(10.dp))
    ReoCard(Modifier.fillMaxWidth()) {
        steps.forEachIndexed { i, (_, l) ->
            Row(Modifier.padding(vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                when {
                    i < cur || phase == LinkPhase.Connected -> Icon(Icons.Rounded.CheckCircle, null, tint = c.mint)
                    i == cur -> CircularProgressIndicator(Modifier.size(22.dp), color = c.pinkDeep, strokeWidth = 2.5.dp)
                    else -> Icon(Icons.Rounded.RadioButtonUnchecked, null, tint = c.ink3)
                }
                Spacer(Modifier.width(12.dp))
                Text(stringResource(l), style = MaterialTheme.typography.titleSmall, color = if (i <= cur) c.ink else c.ink3)
            }
        }
    }
}
