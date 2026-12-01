package com.pocketreo.app.ui.screens

import androidx.compose.ui.res.stringResource
import androidx.compose.ui.res.pluralStringResource
import com.pocketreo.app.R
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
            OtaPhase.Done -> { sfx.play(Sound.Fanfare); sfx.play(Sound.Magic, 0.5f); sfx.buzz(Haptic.Success)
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
            TopBar(stringResource(R.string.upd_title), if (running) null else onBack)
            Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 18.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                val p = pet
                val o = ota
                when {
                    o != null && o.phase != OtaPhase.Failed && o.phase != OtaPhase.Done -> Progress(o)
                    o?.phase == OtaPhase.Done -> Done(p?.info?.version, link.demo) { vm.clearOta(); onBack() }
                    else -> {
                        // ---- current version
                        val screens = LocalScreens.current
                        PetDevice(width = PetSize.Hero, label = "REO") { oled, t ->
                            screens.center(oled, 12, "Firmware"); screens.center(oled, 40, p?.info?.version?.toString() ?: "?.?.?", 10)
                            screens.center(oled, 60, if (offer != null && p != null && offer!!.version > p.info.version) "Update ready" else "Up to date")
                        }
                        if (o?.phase == OtaPhase.Failed) FailedCard(o) { vm.clearOta() }
                        when {
                            checking -> { Spacer(Modifier.height(12.dp)); CircularProgressIndicator(color = c.pinkDeep); Text(stringResource(R.string.checking_updates), color = c.ink2, modifier = Modifier.padding(8.dp)) }
                            offer == null || p == null -> GhostButton(stringResource(R.string.check_updates), icon = Icons.Rounded.Refresh) { vm.checkForUpdate() }
                            offer!!.version <= p.info.version && !p.status.devMode -> {
                                Text(stringResource(R.string.up_to_date), style = MaterialTheme.typography.headlineSmall, color = c.ink)
                                Text(stringResource(R.string.up_to_date_body, p.info.version.toString()), style = MaterialTheme.typography.bodyMedium, color = c.ink2)
                                Spacer(Modifier.height(12.dp))
                                GhostButton(stringResource(R.string.check_again), icon = Icons.Rounded.Refresh) { vm.checkForUpdate() }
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
    Text(stringResource(R.string.pkg_title, o.version.toString()), style = MaterialTheme.typography.headlineMedium, color = c.ink)
    Text(stringResource(R.string.pkg_size, "%.1f".format(o.size / 1048576.0), when (o.source) { "" -> stringResource(R.string.source_bundled)
        "file" -> stringResource(R.string.source_file); else -> stringResource(R.string.source_server, o.source) }), style = MaterialTheme.typography.bodySmall, color = c.ink2)
    Spacer(Modifier.height(12.dp))
    ReoCard(Modifier.fillMaxWidth()) {
        Text(stringResource(R.string.whats_new), style = MaterialTheme.typography.titleMedium, color = c.ink)
        Spacer(Modifier.height(6.dp))
        Text(when { o.source == "file" -> stringResource(R.string.notes_file); o.version.toString() == "3.2.0" -> stringResource(R.string.notes_3_2_0); else -> o.notes }, style = MaterialTheme.typography.bodyMedium, color = c.ink2)
        Spacer(Modifier.height(12.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Chip(stringResource(if (o.signatureOk) R.string.signed_ok else R.string.signed_bad), if (o.signatureOk) c.mint else c.peach, icon = Icons.Rounded.Verified)
            Chip(stringResource(if (o.packageOk) R.string.pkg_ok else R.string.pkg_bad), if (o.packageOk) c.mint else c.danger, icon = Icons.Rounded.Shield)
        }
    }
    SectionLabel(stringResource(R.string.before_start), Modifier.align(Alignment.Start))
    ReoCard(Modifier.fillMaxWidth(), pad = 12.dp) {
        Rule(stringResource(R.string.rule_connected), connected, stringResource(R.string.rule_connected_fix))
        Rule(stringResource(R.string.rule_idle), !st.sending, stringResource(R.string.rule_idle_fix))
        Rule(stringResource(R.string.rule_switch), st.switchOn, stringResource(R.string.rule_switch_fix))
        Rule(stringResource(R.string.rule_charger), st.usb, stringResource(R.string.rule_charger_fix))
        Rule(stringResource(R.string.rule_battery), st.batteryPct >= 50, stringResource(R.string.rule_battery_fix, st.batteryPct))
        Rule(stringResource(R.string.rule_fits), man == Ota.Err.Ok, stringResource(man.help))
    }
    Text(stringResource(R.string.rollback_note),
        style = MaterialTheme.typography.bodySmall, color = c.ink3, textAlign = TextAlign.Center, modifier = Modifier.padding(10.dp))
    val ready = pre == Ota.Err.Ok && man == Ota.Err.Ok && o.packageOk
    BigButton(if (ready) stringResource(R.string.update_now) else stringResource(pre.takeIf { it != Ota.Err.Ok }?.help ?: man.help), Modifier.fillMaxWidth(), Icons.Rounded.SystemUpdate, ready, sound = Sound.Whoosh, onClick = onStart)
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
        PetDevice(width = PetSize.Hero, charging = true, float = false) { oled, _ ->
            screens.updateScreen(oled, (o.fraction * 100).toInt(), o.phase == OtaPhase.Restarting)
        }
    }
    Text(stringResource(when (o.phase) { OtaPhase.Preparing -> R.string.ph_preparing; OtaPhase.Sending -> R.string.ph_sending; OtaPhase.Verifying -> R.string.ph_verifying
        else -> R.string.ph_restarting }), style = MaterialTheme.typography.headlineSmall, color = c.ink, textAlign = androidx.compose.ui.text.style.TextAlign.Center)
    Text(when (o.phase) {
        OtaPhase.Sending -> stringResource(R.string.progress_line, (o.sent / 1024).toInt(), (o.total / 1024).toInt(), (o.bytesPerSec / 1024).toInt()) +
            if (o.etaSec >= 0) " · " + stringResource(R.string.eta, o.etaSec) else ""
        OtaPhase.Restarting -> stringResource(R.string.restart_line)
        else -> stringResource(R.string.keep_close) }, style = MaterialTheme.typography.bodyMedium, color = c.ink2, textAlign = androidx.compose.ui.text.style.TextAlign.Center)
    if (o.resumes > 0) Text(stringResource(R.string.resumed, o.resumes), style = MaterialTheme.typography.bodySmall, color = c.peach)
    Spacer(Modifier.height(18.dp))
    ReoCard(Modifier.fillMaxWidth(), color = c.cardHi) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.Rounded.Info, null, tint = c.sky)
            Spacer(Modifier.width(10.dp))
            Text(stringResource(R.string.safe_note), style = MaterialTheme.typography.bodySmall, color = c.ink2)
        }
    }
    if (o.phase == OtaPhase.Sending || o.phase == OtaPhase.Preparing) {
        Spacer(Modifier.height(12.dp))
        GhostButton(stringResource(R.string.cancel_update), icon = Icons.Rounded.Close, color = c.danger) { vm.abortUpdate() }
    }
}

@Composable
private fun Done(v: FwVersion?, demo: Boolean, onClose: () -> Unit) {
    val c = Reo.c
    val vm = LocalVm.current
    Spacer(Modifier.height(10.dp))
    PetDevice(width = PetSize.Hero) { o, t -> vm.atlas.compose(o, 27, false, vm.atlas.poseAt(27, t, 0)) }
    Text(stringResource(R.string.all_done), style = MaterialTheme.typography.displayMedium, color = c.ink)
    Text(if (demo && v != null) stringResource(R.string.now_on, v.toString()) else stringResource(R.string.done_confirm), style = MaterialTheme.typography.bodyLarge, color = c.ink2,
        textAlign = androidx.compose.ui.text.style.TextAlign.Center)
    Spacer(Modifier.height(20.dp))
    BigButton(stringResource(R.string.great), Modifier.fillMaxWidth(), Icons.Rounded.Celebration, onClick = onClose)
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
                Text(stringResource(R.string.upd_stopped), style = MaterialTheme.typography.titleSmall, color = c.ink)
                Text(stringResource(e.help), style = MaterialTheme.typography.bodySmall, color = c.ink2)
            }
        }
    }
}
