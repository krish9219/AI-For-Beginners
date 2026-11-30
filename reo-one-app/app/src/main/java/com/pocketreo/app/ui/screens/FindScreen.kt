package com.pocketreo.app.ui.screens

import android.Manifest
import android.content.Intent
import android.net.Uri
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
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.pocketreo.app.R
import com.pocketreo.app.core.*
import com.pocketreo.app.ui.LocalSfx
import com.pocketreo.app.ui.LocalVm
import com.pocketreo.app.ui.components.*
import com.pocketreo.app.ui.theme.Reo
import kotlinx.coroutines.delay
import java.util.Locale

/** Find my Reo: hot/cold radar while the phone can hear the pet, ring it, and where it was last seen. */
@Composable
fun FindScreen(onBack: () -> Unit) {
    val c = Reo.c
    val vm = LocalVm.current
    val sfx = LocalSfx.current
    val ctx = LocalContext.current
    val fs by vm.findState.collectAsStateWithLifecycle()
    val seen by vm.lastSeen.collectAsStateWithLifecycle()
    val pet by vm.pet.collectAsStateWithLifecycle()
    val link by vm.linkState.collectAsStateWithLifecycle()
    val watch by vm.findWatch.collectAsStateWithLifecycle()
    val alert by vm.findAlert.collectAsStateWithLifecycle()
    val name = vm.profile.collectAsStateWithLifecycle().value.petName
    var locOk by remember { mutableStateOf(Locator.allowed(ctx)) }
    var bgOk by remember { mutableStateOf(Locator.backgroundAllowed(ctx)) }
    var here by remember { mutableStateOf<android.location.Location?>(null) }
    var tick by remember { mutableIntStateOf(0) }

    val askLoc = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { locOk = Locator.allowed(ctx) }
    val askBg = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { ok ->
        bgOk = Locator.backgroundAllowed(ctx)
        if (ok) vm.setFindWatch(true)
        else ctx.startActivity(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.fromParts("package", ctx.packageName, null)))
    }

    DisposableEffect(Unit) { vm.startFinding(); onDispose { vm.stopFinding() } }
    LaunchedEffect(locOk) { if (locOk) here = Locator.current(ctx, 8000) }
    LaunchedEffect(Unit) { while (true) { delay(1000); tick++; locOk = Locator.allowed(ctx); bgOk = Locator.backgroundAllowed(ctx) } }
    LaunchedEffect(fs.ring) { when (fs.ring) { RingPhase.Ringing -> sfx.both(Sound.Love, Haptic.Success); RingPhase.Failed -> sfx.both(Sound.Error, Haptic.Error); else -> {} } }

    val heardRecently = fs.heardAt > 0 && System.currentTimeMillis() - fs.heardAt < 12_000 + 0 * tick
    val beaconOff = pet?.status?.findOff == true

    Box(Modifier.fillMaxSize()) {
        BlobBackground()
        Column(Modifier.fillMaxSize()) {
            TopBar(stringResource(R.string.find_title), onBack)
            Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 18.dp)) {
                // ---- radar
                ReoCard(Modifier.fillMaxWidth().stagger(0), color = c.cardHi) {
                    Radar(rssi = if (heardRecently) fs.rssi else null, ringing = fs.ring == RingPhase.Ringing, modifier = Modifier.fillMaxWidth().height(230.dp))
                    val band = fs.rssi?.let { FindFrame.band(it) }
                    Text(
                        when { !heardRecently -> stringResource(R.string.find_not_heard)
                            band == FindFrame.Band.VeryClose -> stringResource(R.string.find_very_close)
                            band == FindFrame.Band.Near -> stringResource(R.string.find_near)
                            else -> stringResource(R.string.find_far) },
                        style = MaterialTheme.typography.headlineSmall, color = c.ink, textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth())
                    Text(
                        if (heardRecently) stringResource(R.string.find_hint_warmer)
                        else if (fs.heardAt > 0) stringResource(R.string.find_heard_ago, ago(fs.heardAt))
                        else stringResource(R.string.find_searching),
                        style = MaterialTheme.typography.bodySmall, color = c.ink2, textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth().padding(top = 4.dp))
                    if (heardRecently && fs.batteryPct != null) Row(Modifier.fillMaxWidth().padding(top = 10.dp), horizontalArrangement = Arrangement.Center) {
                        Chip("${fs.batteryPct}%", if (fs.charging) c.mint else c.ink2, icon = if (fs.charging) Icons.Rounded.BatteryChargingFull else Icons.Rounded.BatteryStd)
                    }
                }
                if (!heardRecently && fs.ring == RingPhase.Idle) Notice(stringResource(R.string.find_not_heard_body), c.sky)
                if (beaconOff) Notice(stringResource(R.string.find_beacon_off_note), c.peach)

                // ---- ring
                Spacer(Modifier.height(10.dp))
                AnimatedContent(fs.ring, label = "ring") { r ->
                    Column(Modifier.fillMaxWidth()) {
                        when (r) {
                            RingPhase.Ringing -> {
                                Text(stringResource(R.string.find_ringing), style = MaterialTheme.typography.titleMedium, color = c.pinkDeep,
                                    textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth().padding(bottom = 8.dp))
                                GhostButton(stringResource(R.string.find_ring_stop), Modifier.fillMaxWidth(), Icons.Rounded.NotificationsOff) { vm.stopRing() }
                            }
                            RingPhase.Waiting, RingPhase.Connecting -> {
                                Row(Modifier.fillMaxWidth().padding(vertical = 14.dp), horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically) {
                                    CircularProgressIndicator(Modifier.size(20.dp), color = c.pinkDeep, strokeWidth = 2.5.dp)
                                    Spacer(Modifier.width(10.dp))
                                    Text(stringResource(if (r == RingPhase.Waiting) R.string.find_waiting else R.string.find_connecting), style = MaterialTheme.typography.bodyMedium, color = c.ink)
                                }
                                GhostButton(stringResource(R.string.cancel), Modifier.fillMaxWidth()) { vm.stopRing() }
                            }
                            else -> {
                                if (r == RingPhase.Failed) Text(stringResource(R.string.find_ring_failed), style = MaterialTheme.typography.bodySmall, color = c.danger,
                                    textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth().padding(bottom = 8.dp))
                                BigButton(stringResource(R.string.find_ring), Modifier.fillMaxWidth(), Icons.Rounded.NotificationsActive, enabled = !beaconOff || link.phase == LinkPhase.Connected) { vm.ring() }
                            }
                        }
                    }
                }

                // ---- last seen
                SectionLabel(stringResource(R.string.find_last_seen))
                if (!locOk && !vm.isDemo) {
                    ReoCard(Modifier.fillMaxWidth()) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            IconBubble(Icons.Rounded.LocationOn, c.pinkDeep, 44.dp); Spacer(Modifier.width(12.dp))
                            Column(Modifier.weight(1f)) {
                                Text(stringResource(R.string.find_loc_off_title), style = MaterialTheme.typography.titleSmall, color = c.ink)
                                Text(stringResource(R.string.find_loc_off_body), style = MaterialTheme.typography.bodySmall, color = c.ink2)
                            }
                        }
                        Spacer(Modifier.height(12.dp))
                        BigButton(stringResource(R.string.find_allow), Modifier.fillMaxWidth(), Icons.Rounded.MyLocation) {
                            askLoc.launch(arrayOf(Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION))
                        }
                    }
                } else {
                    val s = seen
                    ReoCard(Modifier.fillMaxWidth().stagger(2)) {
                        MiniMap(found = s != null, modifier = Modifier.fillMaxWidth().height(150.dp).clip(RoundedCornerShape(18.dp)))
                        Spacer(Modifier.height(12.dp))
                        if (s == null) Text(stringResource(R.string.find_last_seen_never), style = MaterialTheme.typography.bodyMedium, color = c.ink2)
                        else {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Text(ago(s.time), style = MaterialTheme.typography.titleMedium, color = c.ink, modifier = Modifier.weight(1f))
                                if (vm.isDemo) Chip(stringResource(R.string.find_demo_place), c.sky)
                            }
                            Text(stringResource(R.string.find_last_seen_acc, s.accuracyM.toInt().coerceAtLeast(5)) +
                                if (s.viaApp) " · " + stringResource(R.string.find_last_seen_via_app) else "",
                                style = MaterialTheme.typography.bodySmall, color = c.ink2)
                            here?.let { h -> if (!vm.isDemo) Text(stringResource(R.string.find_distance, distanceText(s.distanceTo(h))), style = MaterialTheme.typography.bodySmall, color = c.ink2) }
                            Spacer(Modifier.height(12.dp))
                            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                GhostButton(stringResource(R.string.find_open_maps), Modifier.weight(1f), Icons.Rounded.Map) {
                                    runCatching { ctx.startActivity(Intent(Intent.ACTION_VIEW, s.mapUri(name))) }
                                }
                                GhostButton(stringResource(R.string.find_directions), Modifier.weight(1f), Icons.Rounded.Directions) {
                                    runCatching { ctx.startActivity(Intent(Intent.ACTION_VIEW,
                                        Uri.parse("https://www.google.com/maps/dir/?api=1&destination=${s.lat},${s.lon}&travelmode=walking"))) }
                                }
                            }
                        }
                    }
                }

                // ---- settings
                SectionLabel(stringResource(R.string.find_sec_settings))
                ReoCard(Modifier.fillMaxWidth(), pad = 6.dp) {
                    ToggleRow(Icons.Rounded.Sensors, c.pinkDeep, stringResource(R.string.find_beacon), stringResource(R.string.find_beacon_sub),
                        checked = !beaconOff, enabled = link.phase == LinkPhase.Connected) { vm.setFindBeacon(it) }
                    ToggleRow(Icons.Rounded.Radar, c.sky, stringResource(R.string.find_watch), stringResource(R.string.find_watch_sub),
                        checked = watch && bgOk, enabled = !vm.isDemo) { on ->
                        if (!on) vm.setFindWatch(false)
                        else if (!locOk) askLoc.launch(arrayOf(Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION))
                        else if (!bgOk && Build.VERSION.SDK_INT >= 29) askBg.launch(Manifest.permission.ACCESS_BACKGROUND_LOCATION)
                        else vm.setFindWatch(true)
                    }
                    ToggleRow(Icons.Rounded.NotificationImportant, c.peach, stringResource(R.string.find_alert), stringResource(R.string.find_alert_sub),
                        checked = alert, enabled = watch && !vm.isDemo) { vm.setFindAlert(it) }
                }

                // ---- how it works
                SectionLabel(stringResource(R.string.find_how_title))
                ReoCard(Modifier.fillMaxWidth()) {
                    listOf(R.string.find_how_1, R.string.find_how_2, R.string.find_how_3, R.string.find_how_4).forEachIndexed { i, r ->
                        Row(Modifier.padding(vertical = 6.dp)) {
                            Box(Modifier.size(24.dp).clip(CircleShape).background(c.pinkDeep), contentAlignment = Alignment.Center) {
                                Text("${i + 1}", style = MaterialTheme.typography.labelMedium, color = Color.White)
                            }
                            Spacer(Modifier.width(12.dp))
                            Text(stringResource(r), style = MaterialTheme.typography.bodyMedium, color = c.ink)
                        }
                    }
                }
                Spacer(Modifier.height(40.dp))
            }
        }
    }
}

private fun distanceText(m: Float): String = if (m < 1000) "${(m / 10).toInt() * 10 + 10} m" else String.format(Locale.US, "%.1f km", m / 1000)

/** Pulsing rings; the filled circle grows as the signal gets stronger, and shakes while the pet rings. */
@Composable
private fun Radar(rssi: Int?, ringing: Boolean, modifier: Modifier) {
    val c = Reo.c
    val inf = rememberInfiniteTransition(label = "radar")
    val sweep by inf.animateFloat(0f, 1f, infiniteRepeatable(tween(2200, easing = LinearEasing)), label = "sweep")
    val wobble by inf.animateFloat(-6f, 6f, infiniteRepeatable(tween(90), RepeatMode.Reverse), label = "wob")
    val closeness = rssi?.let { ((it + 92f) / 47f).coerceIn(0.12f, 1f) } ?: 0f
    val grow by animateFloatAsState(closeness, spring(0.55f, 120f), label = "grow")
    val label = stringResource(R.string.find_title)
    Box(modifier.semantics { contentDescription = label }, contentAlignment = Alignment.Center) {
        Canvas(Modifier.fillMaxSize()) {
            val r = size.minDimension / 2f * 0.95f
            val ctr = center
            for (i in 1..4) drawCircle(c.ink.copy(alpha = 0.07f), r * i / 4f, ctr, style = Stroke(1.5.dp.toPx()))
            for (k in 0..2) {                                   // expanding pulses
                val p = (sweep + k / 3f) % 1f
                drawCircle(c.pink.copy(alpha = (1f - p) * 0.35f), r * p, ctr, style = Stroke(3.dp.toPx()))
            }
            if (rssi != null) drawCircle(Brush.radialGradient(listOf(c.pinkDeep.copy(alpha = 0.55f), c.pink.copy(alpha = 0.08f)), ctr, r * grow), r * grow, ctr)
        }
        Box(Modifier.size(74.dp).graphicsLayer { rotationZ = if (ringing) wobble else 0f; val b = 1f + 0.06f * grow; scaleX = b; scaleY = b }
            .clip(CircleShape).background(Brush.linearGradient(listOf(c.pink, c.pinkDeep))), contentAlignment = Alignment.Center) {
            Icon(if (ringing) Icons.Rounded.NotificationsActive else Icons.Rounded.Pets, null, tint = Color.White, modifier = Modifier.size(36.dp))
        }
    }
}

/** A friendly, stylised map tile with a bouncing pin (the real map opens in the phone's maps app). */
@Composable
private fun MiniMap(found: Boolean, modifier: Modifier) {
    val c = Reo.c
    val inf = rememberInfiniteTransition(label = "pin")
    val hop by inf.animateFloat(0f, 1f, infiniteRepeatable(tween(900, easing = FastOutSlowInEasing), RepeatMode.Reverse), label = "hop")
    Box(modifier.background(c.mint.copy(alpha = 0.16f))) {
        Canvas(Modifier.fillMaxSize()) {
            val w = size.width; val h = size.height
            drawRect(c.sky.copy(alpha = 0.18f), Offset(w * 0.62f, 0f), Size(w * 0.38f, h * 0.42f))        // a pond
            drawRect(c.mint.copy(alpha = 0.25f), Offset(0f, h * 0.6f), Size(w * 0.3f, h * 0.4f))           // a park
            val road = Stroke(10.dp.toPx(), cap = StrokeCap.Round)
            drawLine(Color.White.copy(alpha = 0.9f), Offset(0f, h * 0.45f), Offset(w, h * 0.38f), road.width, StrokeCap.Round)
            drawLine(Color.White.copy(alpha = 0.9f), Offset(w * 0.4f, 0f), Offset(w * 0.47f, h), road.width, StrokeCap.Round)
            drawLine(Color.White.copy(alpha = 0.7f), Offset(w * 0.75f, h * 0.4f), Offset(w * 0.9f, h), 6.dp.toPx(), StrokeCap.Round)
            if (found) {
                val px = w * 0.44f; val py = h * 0.42f - 10.dp.toPx() * hop
                drawCircle(c.pinkDeep.copy(alpha = 0.18f), 26.dp.toPx() * (0.7f + 0.3f * (1 - hop)), Offset(px, h * 0.42f + 14.dp.toPx()))
                val pin = Path().apply {
                    moveTo(px, py + 18.dp.toPx())
                    cubicTo(px - 16.dp.toPx(), py, px - 14.dp.toPx(), py - 22.dp.toPx(), px, py - 22.dp.toPx())
                    cubicTo(px + 14.dp.toPx(), py - 22.dp.toPx(), px + 16.dp.toPx(), py, px, py + 18.dp.toPx())
                    close()
                }
                drawPath(pin, c.pinkDeep)
                drawCircle(Color.White, 5.dp.toPx(), Offset(px, py - 8.dp.toPx()))
            }
        }
    }
}
