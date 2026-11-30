package com.pocketreo.app.ui.screens

import androidx.compose.animation.*
import androidx.compose.animation.core.*
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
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
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.pocketreo.app.core.*
import com.pocketreo.app.ui.LocalScreens
import com.pocketreo.app.ui.LocalSfx
import com.pocketreo.app.ui.LocalVm
import com.pocketreo.app.ui.components.*
import com.pocketreo.app.ui.theme.Reo

@Composable
fun UpdateScreen(onBack: () -> Unit) {
    val c = Reo.c
    val vm = LocalVm.current
    val sfx = LocalSfx.current
    val pet by vm.pet.collectAsStateWithLifecycle()
    val offer by vm.update.collectAsStateWithLifecycle()
    val checking by vm.checkingUpdate.collectAsStateWithLifecycle()
    val ota by vm.ota.collectAsStateWithLifecycle()
    val link by vm.linkState.collectAsStateWithLifecycle()
    LaunchedEffect(Unit) { if (vm.update.value == null) vm.checkForUpdate() }
    val density = LocalDensity.current
    val w = LocalConfiguration.current.screenWidthDp
    LaunchedEffect(ota?.phase) {
        when (ota?.phase) {
            OtaPhase.Done -> { sfx.play(Sound.Fanfare); sfx.buzz(Haptic.Success)
                val x = with(density) { (w / 2).dp.toPx() }
                FxBus.bursts.tryEmit(Burst(Offset(x, with(density) { 260.dp.toPx() }), Fx.Confetti, 90))
                vm.checkForUpdate() }
            OtaPhase.Failed -> sfx.both(Sound.Error, Haptic.Error)
            else -> {}
        }
    }
    val running = ota?.phase in listOf(OtaPhase.Preparing, OtaPhase.Sending, OtaPhase.Verifying, OtaPhase.Restarting)

    Box(Modifier.fillMaxSize()) {
        BlobBackground()
        Column(Modifier.fillMaxSize()) {
            TopBar("Software update", if (running) null else onBack)
            Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 18.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                val p = pet
                val o = ota
                when {
                    o != null && o.phase != OtaPhase.Failed && o.phase != OtaPhase.Done -> Progress(o)
                    o?.phase == OtaPhase.Done -> Done(p?.info?.version) { vm.clearOta(); onBack() }
                    else -> {
                        // ---- current version
                        val screens = LocalScreens.current
                        PetDevice(width = 210.dp, label = "REO") { oled, t ->
                            screens.center(oled, 12, "Firmware"); screens.center(oled, 40, p?.info?.version?.toString() ?: "?.?.?", 10)
                            screens.center(oled, 60, if (offer != null && p != null && offer!!.version > p.info.version) "Update ready" else "Up to date")
                        }
                        if (o?.phase == OtaPhase.Failed) FailedCard(o) { vm.clearOta() }
                        when {
                            checking -> { Spacer(Modifier.height(12.dp)); CircularProgressIndicator(color = c.pinkDeep); Text("Checking for updates…", color = c.ink2, modifier = Modifier.padding(8.dp)) }
                            offer == null || p == null -> GhostButton("Check for updates", icon = Icons.Rounded.Refresh) { vm.checkForUpdate() }
                            offer!!.version <= p.info.version && !p.status.devMode -> {
                                Text("Your pet is up to date", style = MaterialTheme.typography.headlineSmall, color = c.ink)
                                Text("Version ${p.info.version}. Checked just now.", style = MaterialTheme.typography.bodyMedium, color = c.ink2)
                                Spacer(Modifier.height(12.dp))
                                GhostButton("Check again", icon = Icons.Rounded.Refresh) { vm.checkForUpdate() }
                            }
                            else -> Offer(offer!!, p, link.phase == LinkPhase.Connected) { vm.startUpdate() }
                        }
                    }
                }
                Spacer(Modifier.height(40.dp).navigationBarsPadding())
            }
        }
    }
}

@Composable
private fun ColumnScope.Offer(o: UpdateOffer, p: PetSnapshot, connected: Boolean, onStart: () -> Unit) {
    val c = Reo.c
    val i = p.info; val st = p.status
    val pre = Ota.preconditions(Ota.Env(st.batteryPct, st.usb, st.switchOn, !st.sending, connected))
    val man = o.pkg?.check(i.version, i.maxSize, i.devMode, i.devKey) ?: Ota.Err.BadFrame
    Text("Pocket Reo ${o.version}", style = MaterialTheme.typography.headlineMedium, color = c.ink)
    Text("${"%.1f".format(o.size / 1048576.0)} MB · from ${o.source}", style = MaterialTheme.typography.bodySmall, color = c.ink2)
    Spacer(Modifier.height(12.dp))
    ReoCard(Modifier.fillMaxWidth()) {
        Text("What's new", style = MaterialTheme.typography.titleMedium, color = c.ink)
        Spacer(Modifier.height(6.dp))
        Text(o.notes, style = MaterialTheme.typography.bodyMedium, color = c.ink2)
        Spacer(Modifier.height(12.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Chip(if (o.signatureOk) "Signed by Pocket Reo" else "Not vendor-signed", if (o.signatureOk) c.mint else c.peach, icon = Icons.Rounded.Verified)
            Chip(if (o.packageOk) "Download intact" else "Damaged", if (o.packageOk) c.mint else c.danger, icon = Icons.Rounded.Shield)
        }
    }
    SectionLabel("Before we start", Modifier.align(Alignment.Start))
    ReoCard(Modifier.fillMaxWidth(), pad = 12.dp) {
        Rule("Your pet is connected", connected, "Open App Pair on your pet")
        Rule("Your pet isn't busy", !st.sending, "Wait for the message to finish sending")
        Rule("Switch is ON", st.switchOn, "Slide your pet's switch to ON")
        Rule("Charger connected", st.usb, "Plug your pet into a charger")
        Rule("Battery at least 50%", st.batteryPct >= 50, "Now ${st.batteryPct}%. Charge a little longer")
        Rule("Update fits this pet", man == Ota.Err.Ok, man.help)
    }
    Text("Your pet keeps its old software until the new one has been checked and has run for 8 seconds. If anything goes wrong it rolls back by itself.",
        style = MaterialTheme.typography.bodySmall, color = c.ink3, textAlign = TextAlign.Center, modifier = Modifier.padding(10.dp))
    val ready = pre == Ota.Err.Ok && man == Ota.Err.Ok && o.packageOk
    BigButton(if (ready) "Update now" else pre.takeIf { it != Ota.Err.Ok }?.help ?: man.help, Modifier.fillMaxWidth(), Icons.Rounded.SystemUpdate, ready, sound = Sound.Whoosh, onClick = onStart)
}

@Composable
private fun Rule(label: String, ok: Boolean, fix: String) {
    val c = Reo.c
    val col by animateColorAsState(if (ok) c.mint else c.peach, label = "r")
    Row(Modifier.fillMaxWidth().padding(vertical = 7.dp), verticalAlignment = Alignment.CenterVertically) {
        AnimatedContent(ok, transitionSpec = { scaleIn(spring(0.45f, 500f)) togetherWith scaleOut() }, label = "ic") { k ->
            Icon(if (k) Icons.Rounded.CheckCircle else Icons.Rounded.RadioButtonUnchecked, null, tint = col, modifier = Modifier.size(24.dp))
        }
        Spacer(Modifier.width(12.dp))
        Column {
            Text(label, style = MaterialTheme.typography.titleSmall, color = c.ink)
            if (!ok) Text(fix, style = MaterialTheme.typography.bodySmall, color = c.peach)
        }
    }
}

@Composable
private fun Progress(o: OtaProgress) {
    val c = Reo.c
    val vm = LocalVm.current
    val screens = LocalScreens.current
    val anim by animateFloatAsState(o.fraction, tween(400), label = "p")
    val inf = rememberInfiniteTransition(label = "spin")
    val spin by inf.animateFloat(0f, 360f, infiniteRepeatable(tween(1400, easing = LinearEasing)), label = "s")
    Spacer(Modifier.height(6.dp))
    Box(contentAlignment = Alignment.Center) {
        Canvas(Modifier.size(300.dp)) {
            val st = 12.dp.toPx()
            drawArc(c.ink.copy(alpha = 0.07f), 0f, 360f, false, Offset(st, st), Size(size.width - 2 * st, size.height - 2 * st), style = Stroke(st))
            drawArc(Brush.sweepGradient(listOf(c.pink, c.pinkDeep, c.peach, c.pink)), -90f, 360f * anim, false, Offset(st, st),
                Size(size.width - 2 * st, size.height - 2 * st), style = Stroke(st, cap = StrokeCap.Round))
            if (o.phase != OtaPhase.Sending) drawArc(c.mint, spin, 40f, false, Offset(st, st), Size(size.width - 2 * st, size.height - 2 * st), style = Stroke(st * 0.5f, cap = StrokeCap.Round))
        }
        PetDevice(width = 190.dp, charging = true, float = false) { oled, _ ->
            screens.updateScreen(oled, (o.fraction * 100).toInt(), o.phase == OtaPhase.Restarting)
        }
    }
    Text(when (o.phase) { OtaPhase.Preparing -> "Checking the signature…"; OtaPhase.Sending -> "Sending to your pet"; OtaPhase.Verifying -> "Your pet is checking the update…"
        OtaPhase.Restarting -> "Installing and restarting…"; else -> "" }, style = MaterialTheme.typography.headlineSmall, color = c.ink)
    Text(when (o.phase) {
        OtaPhase.Sending -> "${o.sent / 1024} of ${o.total / 1024} KB · ${"%.0f".format(o.bytesPerSec / 1024)} KB/s" + if (o.etaSec >= 0) " · ${o.etaSec}s left" else ""
        OtaPhase.Restarting -> "Your pet restarts into the new version"
        else -> "Keep your phone close and the charger in" }, style = MaterialTheme.typography.bodyMedium, color = c.ink2)
    if (o.resumes > 0) Text("Resumed ${o.resumes}× after a hiccup", style = MaterialTheme.typography.bodySmall, color = c.peach)
    Spacer(Modifier.height(18.dp))
    ReoCard(Modifier.fillMaxWidth(), color = c.cardHi) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.Rounded.Info, null, tint = c.sky)
            Spacer(Modifier.width(10.dp))
            Text("Unplugging the charger or switching the pet off stops the update safely. Nothing changes until the very end.", style = MaterialTheme.typography.bodySmall, color = c.ink2)
        }
    }
    if (o.phase == OtaPhase.Sending || o.phase == OtaPhase.Preparing) {
        Spacer(Modifier.height(12.dp))
        GhostButton("Cancel update", icon = Icons.Rounded.Close, color = c.danger) { vm.abortUpdate() }
    }
}

@Composable
private fun Done(v: FwVersion?, onClose: () -> Unit) {
    val c = Reo.c
    val vm = LocalVm.current
    Spacer(Modifier.height(10.dp))
    PetDevice(width = 240.dp) { o, t -> vm.atlas.compose(o, 27, false, vm.atlas.poseAt(27, t, 0)) }
    Text("All done!", style = MaterialTheme.typography.displayMedium, color = c.ink)
    Text("Your pet is now on ${v ?: "the new version"}.", style = MaterialTheme.typography.bodyLarge, color = c.ink2)
    Spacer(Modifier.height(20.dp))
    BigButton("Great", Modifier.fillMaxWidth(), Icons.Rounded.Celebration, onClick = onClose)
}

@Composable
private fun FailedCard(o: OtaProgress, onDismiss: () -> Unit) {
    val c = Reo.c
    val e = o.error ?: Ota.Err.Aborted
    ReoCard(Modifier.fillMaxWidth().padding(vertical = 10.dp), color = c.danger.copy(alpha = 0.12f), onClick = onDismiss) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.Rounded.ErrorOutline, null, tint = c.danger)
            Spacer(Modifier.width(10.dp))
            Column {
                Text("Update stopped: ${e.text}", style = MaterialTheme.typography.titleSmall, color = c.ink)
                Text(e.help, style = MaterialTheme.typography.bodySmall, color = c.ink2)
            }
        }
    }
}
