package com.pocketreo.app.ui.screens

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

private fun perms() = if (Build.VERSION.SDK_INT >= 31) arrayOf(Manifest.permission.BLUETOOTH_SCAN, Manifest.permission.BLUETOOTH_CONNECT)
    else arrayOf(Manifest.permission.ACCESS_FINE_LOCATION)

@Composable
fun ConnectScreen(onBack: () -> Unit, onConnected: () -> Unit) {
    val c = Reo.c
    val vm = LocalVm.current
    val sfx = LocalSfx.current
    val ctx = LocalContext.current
    val screens = LocalScreens.current
    var granted by remember { mutableStateOf(perms().all { ContextCompat.checkSelfPermission(ctx, it) == PackageManager.PERMISSION_GRANTED }) }
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { r -> granted = r.values.all { it } }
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
            TopBar("Connect your pet", onBack)
            Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 20.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                Radar(scanning || (chose && link.phase != LinkPhase.Connected && link.phase != LinkPhase.Error))
                when {
                    !vm.scanner.available -> Message("This phone has no Bluetooth LE", "Reo One needs Bluetooth LE to talk to a Pocket Reo. You can still use the demo pet.")
                    !granted -> {
                        Message("Allow Bluetooth", "Reo One uses Bluetooth only to find and talk to your pet. It never uses it to find your location.")
                        BigButton("Allow", Modifier.fillMaxWidth(), Icons.Rounded.Bluetooth) { launcher.launch(perms()) }
                    }
                    !vm.scanner.enabled -> {
                        Message("Turn on Bluetooth", "Bluetooth is off on this phone.")
                        BigButton("Open Bluetooth settings", Modifier.fillMaxWidth(), Icons.Rounded.Settings) { ctx.startActivity(Intent(Settings.ACTION_BLUETOOTH_SETTINGS)) }
                    }
                    chose && !link.demo -> Pairing(link.phase, link.detail)
                    else -> {
                        Text(if (found.isEmpty()) "Looking for your pet…" else "Found ${found.size} pet${if (found.size > 1) "s" else ""}", style = MaterialTheme.typography.headlineSmall, color = c.ink)
                        Spacer(Modifier.height(10.dp))
                        found.forEach { p ->
                            ReoCard(Modifier.fillMaxWidth().padding(vertical = 5.dp), onClick = { chose = true; vm.connect(p) }) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    IconBubble(Icons.Rounded.Pets, c.pinkDeep)
                                    Spacer(Modifier.width(12.dp))
                                    Column(Modifier.weight(1f)) {
                                        Text(p.name, style = MaterialTheme.typography.titleMedium, color = c.ink)
                                        Text("${p.device.address} · ${signal(p.rssi)}${if (p.bonded) " · paired before" else ""}", style = MaterialTheme.typography.bodySmall, color = c.ink2)
                                    }
                                    Icon(Icons.Rounded.ChevronRight, null, tint = c.ink3)
                                }
                            }
                        }
                        Spacer(Modifier.height(10.dp))
                        ReoCard(Modifier.fillMaxWidth(), color = c.cardHi) {
                            Text("On your Pocket Reo", style = MaterialTheme.typography.titleMedium, color = c.ink)
                            Spacer(Modifier.height(8.dp))
                            Step(1, "Slide the switch ON and tap to wake it")
                            Step(2, "Hold to open the Menu, then Settings → App Pair")
                            Step(3, "A 6-digit code appears. Pick your pet here, then type the code when Android asks")
                            Spacer(Modifier.height(10.dp))
                            Box(Modifier.fillMaxWidth(0.75f).align(Alignment.CenterHorizontally).clip(RoundedCornerShape(14.dp)).background(androidx.compose.ui.graphics.Color(0xFF0D0C10)).padding(8.dp)) {
                                var secs by remember { mutableIntStateOf(60) }
                                LaunchedEffect(Unit) { while (true) { delay(1000); secs = if (secs <= 1) 60 else secs - 1 } }
                                OledView(Modifier.fillMaxWidth()) { o, _ -> screens.appPair(o, "482913", secs) }
                            }
                            Text("The window stays open 60 seconds. Your phone and pet bond securely (LE Secure Connections), so only your phone can change your pet.",
                                style = MaterialTheme.typography.bodySmall, color = c.ink3, modifier = Modifier.padding(top = 8.dp))
                        }
                    }
                }
                Spacer(Modifier.height(16.dp))
                GhostButton("Use the demo pet instead", Modifier.fillMaxWidth(), Icons.Rounded.AutoAwesome, c.pinkDeep) { vm.startDemo(); onConnected() }
                Spacer(Modifier.height(30.dp).navigationBarsPadding())
            }
        }
    }
}

private fun signal(rssi: Int) = when { rssi > -60 -> "very close"; rssi > -75 -> "nearby"; else -> "far away" }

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
private fun Pairing(phase: LinkPhase, detail: String) {
    val c = Reo.c
    val steps = listOf(LinkPhase.Connecting to "Connecting", LinkPhase.Pairing to "Pairing securely", LinkPhase.Syncing to "Reading your pet", LinkPhase.Connected to "Connected!")
    val cur = steps.indexOfFirst { it.first == phase }
    Text(if (phase == LinkPhase.Error) "Couldn't connect" else steps.getOrNull(cur)?.second ?: "Connecting", style = MaterialTheme.typography.headlineSmall, color = if (phase == LinkPhase.Error) c.danger else c.ink)
    if (detail.isNotBlank()) Text(detail, style = MaterialTheme.typography.bodyMedium, color = c.ink2, textAlign = TextAlign.Center, modifier = Modifier.padding(8.dp))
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
                Text(l, style = MaterialTheme.typography.titleSmall, color = if (i <= cur) c.ink else c.ink3)
            }
        }
    }
}
