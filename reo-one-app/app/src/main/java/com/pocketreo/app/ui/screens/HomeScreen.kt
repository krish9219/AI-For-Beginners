package com.pocketreo.app.ui.screens

import androidx.compose.animation.*
import androidx.compose.animation.core.*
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
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.boundsInRoot
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavHostController
import com.pocketreo.app.core.*
import com.pocketreo.app.ui.*
import com.pocketreo.app.ui.components.*
import com.pocketreo.app.ui.theme.Reo
import java.util.Calendar

object BatteryModel {
    /** Typical paired-day life on a full 600 mAh cell (tools/battery_modes.py, model not measurement). */
    fun daysFull(m: PowerMode) = when (m) { PowerMode.Normal -> 2.1; PowerMode.Saver -> 3.7; PowerMode.Deep -> 11.3; PowerMode.AlwaysOn -> 0.45 }
    fun left(pct: Int, m: PowerMode): String {
        val h = daysFull(m) * 24 * pct / 100.0
        return when { h >= 48 -> "≈ ${"%.1f".format(h / 24)} days left"; h >= 1 -> "≈ ${h.toInt()} h left"; else -> "under an hour left" }
    }
}

@Composable
fun HomeScreen(nav: NavHostController, onTab: (Tab) -> Unit) {
    val c = Reo.c
    val vm = LocalVm.current
    val sfx = LocalSfx.current
    val screens = LocalScreens.current
    val pet by vm.pet.collectAsStateWithLifecycle()
    val last by vm.lastPet.collectAsStateWithLifecycle()
    val link by vm.linkState.collectAsStateWithLifecycle()
    val profile by vm.profile.collectAsStateWithLifecycle()
    val ota by vm.ota.collectAsStateWithLifecycle()
    val upd by vm.update.collectAsStateWithLifecycle()
    var demoSheet by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) { if (vm.update.value == null) vm.checkForUpdate() }
    val p = pet ?: last
    val st = p?.status
    val shown = st?.shownFace ?: p?.settings?.face ?: 0
    val girl = p?.settings?.girl ?: false

    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).statusBarsPadding().padding(horizontal = 18.dp)) {
        // ---- header
        Row(Modifier.fillMaxWidth().padding(top = 10.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(greeting() + if (profile.ownerName.isNotBlank()) ", ${profile.ownerName}" else "", style = MaterialTheme.typography.bodyMedium, color = c.ink2)
                Text(profile.petName, style = MaterialTheme.typography.headlineLarge, color = c.ink)
            }
            LinkChip(link) { if (link.demo) demoSheet = true else if (link.phase != LinkPhase.Connected) nav.navigate(Routes.CONNECT) }
        }

        // ---- the pet
        Box(Modifier.fillMaxWidth().padding(top = 10.dp), contentAlignment = Alignment.Center) {
            val offCharging = st != null && !st.switchOn && st.usb
            val updating = ota?.phase == OtaPhase.Sending || ota?.phase == OtaPhase.Verifying
            PetDevice(width = 270.dp, charging = st?.usb == true, label = profile.petName.uppercase().take(8),
                onPat = { pos ->
                    FxBus.bursts.tryEmit(Burst(pos, Fx.Hearts, 12)); sfx.both(Sound.PetPat, Haptic.Heartbeat); vm.demo?.touch()
                }) { o, t ->
                when {
                    updating -> screens.updateScreen(o, ((ota?.fraction ?: 0f) * 100).toInt(), false)
                    offCharging -> screens.chargeScreen(o, st!!.batteryPct, st.charge == ChargeState.Full, t)
                    else -> vm.atlas.compose(o, shown, girl, vm.atlas.poseAt(shown, t, 0, st?.effectiveMode != PowerMode.Deep))
                }
            }
        }
        Text(moodLine(vm.atlas.faces.getOrNull(shown)?.name ?: "Happy", st), style = MaterialTheme.typography.bodyMedium, color = c.ink2,
            modifier = Modifier.align(Alignment.CenterHorizontally).padding(top = 2.dp, bottom = 14.dp))

        if (p == null && link.phase in listOf(LinkPhase.Connecting, LinkPhase.Pairing, LinkPhase.Syncing)) {
            ReoCard(Modifier.fillMaxWidth()) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    CircularProgressIndicator(Modifier.size(26.dp), color = c.pinkDeep, strokeWidth = 3.dp)
                    Spacer(Modifier.width(14.dp))
                    Column {
                        Text(if (link.phase == LinkPhase.Pairing) "Pairing securely…" else "Saying hello to your pet…", style = MaterialTheme.typography.titleMedium, color = c.ink)
                        Text(link.detail.ifBlank { "This takes a moment" }, style = MaterialTheme.typography.bodySmall, color = c.ink2)
                    }
                }
            }
        } else if (p == null) {
            ReoCard(Modifier.fillMaxWidth()) {
                EmptyHint("Waiting for your pet", "On your Pocket Reo open Menu → Settings → App Pair. Keep it close to your phone.")
                BigButton("Find my pet", Modifier.fillMaxWidth(), Icons.Rounded.BluetoothSearching) { nav.navigate(Routes.CONNECT) }
            }
        } else {
            // ---- battery + partner
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                ReoCard(Modifier.weight(1f).height(190.dp), onClick = { nav.navigate(Routes.POWER) }) {
                    BatteryRing(st!!.batteryPct, st.charge == ChargeState.Charging, st.charge == ChargeState.Full, Modifier.align(Alignment.CenterHorizontally))
                    Spacer(Modifier.height(10.dp))
                    Text(if (st.usb) (if (st.charge == ChargeState.Full) "Fully charged" else "Charging…") else BatteryModel.left(st.batteryPct, st.effectiveMode),
                        style = MaterialTheme.typography.titleSmall, color = c.ink, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text(st.effectiveMode.title + if (st.autoLevel > 0) " (auto)" else "", style = MaterialTheme.typography.bodySmall, color = c.ink2)
                }
                PartnerCard(Modifier.weight(1f).height(190.dp), profile, p) { onTab(Tab.Chat) }
            }
            Spacer(Modifier.height(12.dp))
            // ---- quick actions
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                QuickAction(Icons.Rounded.Favorite, "Send love", c.pinkDeep, Modifier.weight(1f)) {
                    vm.sendFace(3); FxBus.bursts.tryEmit(Burst(it, Fx.Hearts, 16))
                }
                QuickAction(Icons.Rounded.ChatBubble, "Message", c.sky, Modifier.weight(1f)) { onTab(Tab.Chat) }
                QuickAction(Icons.Rounded.EmojiEmotions, "Faces", c.peach, Modifier.weight(1f)) { onTab(Tab.Faces) }
                QuickAction(Icons.Rounded.Schedule, "Sync clock", c.mint, Modifier.weight(1f)) { vm.syncClock(); FxBus.bursts.tryEmit(Burst(it, Fx.Sparkles, 10)) }
            }
            Spacer(Modifier.height(12.dp))
            // ---- update banner
            val offer = upd
            if (offer != null && offer.version > p.info.version) {
                ReoCard(Modifier.fillMaxWidth(), color = c.plum, onClick = { nav.navigate(Routes.UPDATE) }) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        IconBubble(Icons.Rounded.SystemUpdate, if (c.dark) c.bg else Color.White)
                        Spacer(Modifier.width(12.dp))
                        Column(Modifier.weight(1f)) {
                            Text("Update ${offer.version} is ready", style = MaterialTheme.typography.titleMedium, color = if (c.dark) c.bg else Color.White)
                            Text("Your pet is on ${p.info.version}. Tap to see what's new.", style = MaterialTheme.typography.bodySmall,
                                color = (if (c.dark) c.bg else Color.White).copy(alpha = 0.8f))
                        }
                    }
                }
                Spacer(Modifier.height(12.dp))
            }
            // ---- status details
            ReoCard(Modifier.fillMaxWidth()) {
                StatusLine(Icons.Rounded.ToggleOn, c.mint, "Switch", if (st!!.switchOn) "On" else "Off — touch is disabled")
                StatusLine(Icons.Rounded.Power, c.sky, "Charger", if (st.usb) "Connected" else "Not connected")
                StatusLine(Icons.Rounded.Memory, c.peach, "Firmware", p.info.version.toString() + if (st.devMode) " · developer mode" else "")
                StatusLine(Icons.Rounded.Sync, c.pinkDeep, "Last synced", ago(p.syncedAt))
            }
            if (link.demo) {
                Spacer(Modifier.height(12.dp))
                ReoCard(Modifier.fillMaxWidth(), color = c.cardHi, onClick = { demoSheet = true }) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        IconBubble(Icons.Rounded.Science, c.pinkDeep)
                        Spacer(Modifier.width(12.dp))
                        Column(Modifier.weight(1f)) {
                            Text("You're using the demo pet", style = MaterialTheme.typography.titleMedium, color = c.ink)
                            Text("Plug in its charger, flip its switch or make your pair send a message.", style = MaterialTheme.typography.bodySmall, color = c.ink2)
                        }
                        Icon(Icons.Rounded.Tune, null, tint = c.pinkDeep)
                    }
                }
            }
        }
        Spacer(Modifier.height(120.dp))
    }
    if (demoSheet) DemoControlsSheet { demoSheet = false }
}

private fun greeting(): String = when (Calendar.getInstance().get(Calendar.HOUR_OF_DAY)) {
    in 5..11 -> "Good morning"; in 12..16 -> "Good afternoon"; in 17..21 -> "Good evening"; else -> "Hello, night owl"
}

private fun moodLine(name: String, st: ExtFrame.Status?): String = when {
    st == null -> "Tap your pet to say hi"
    !st.switchOn && st.usb -> "Switched off · charging like a phone"
    !st.switchOn -> "Switched off"
    st.effectiveMode == PowerMode.Deep -> "Feeling $name · resting (Deep saver)"
    else -> "Feeling $name · tap to pat"
}

fun ago(t: Long): String {
    val s = (System.currentTimeMillis() - t) / 1000
    return when { s < 10 -> "Just now"; s < 60 -> "${s}s ago"; s < 3600 -> "${s / 60} min ago"; s < 86400 -> "${s / 3600} h ago"; else -> "${s / 86400} days ago" }
}

@Composable
fun LinkChip(link: LinkState, onClick: () -> Unit) {
    val c = Reo.c
    val (label, col) = when {
        link.demo && link.phase == LinkPhase.Connected -> "Demo pet" to c.pinkDeep
        link.phase == LinkPhase.Connected -> "Connected" to c.mint
        link.phase == LinkPhase.Pairing -> "Pairing…" to c.peach
        link.phase == LinkPhase.Connecting || link.phase == LinkPhase.Syncing -> "Connecting…" to c.peach
        link.phase == LinkPhase.Error -> "Can't connect" to c.danger
        else -> "Not connected" to c.ink3
    }
    val inf = rememberInfiniteTransition(label = "dot")
    val a by inf.animateFloat(0.3f, 1f, infiniteRepeatable(tween(900), RepeatMode.Reverse), label = "a")
    Row(Modifier.clip(CircleShape).background(col.copy(alpha = 0.13f)).pressable(onClick = onClick).padding(horizontal = 12.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.size(8.dp).clip(CircleShape).background(col.copy(alpha = if (link.phase == LinkPhase.Connected) 1f else a)))
        Spacer(Modifier.width(7.dp))
        Text(label, style = MaterialTheme.typography.labelMedium, color = col)
    }
}

@Composable
private fun PartnerCard(modifier: Modifier, profile: Profile, p: PetSnapshot, onClick: () -> Unit) {
    val c = Reo.c
    val st = p.status
    val days = if (st.pairingDate > 0) ((System.currentTimeMillis() / 1000 - st.pairingDate) / 86400).coerceAtLeast(0) else -1
    ReoCard(modifier, color = c.cardHi, onClick = onClick) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(40.dp).clip(CircleShape).background(Brush.linearGradient(listOf(c.pink, c.peach))), contentAlignment = Alignment.Center) {
                Text(profile.partnerName.take(1).uppercase(), color = Color.White, style = MaterialTheme.typography.titleMedium)
            }
            Spacer(Modifier.width(8.dp))
            Column {
                Text(profile.partnerName, style = MaterialTheme.typography.titleSmall, color = c.ink, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(Modifier.size(7.dp).clip(CircleShape).background(if (st.peerOnline) c.mint else c.ink3))
                    Spacer(Modifier.width(4.dp))
                    Text(if (!st.paired) "Not paired" else if (st.peerOnline) "Nearby" else "Napping / away", style = MaterialTheme.typography.labelSmall, color = c.ink2)
                }
            }
        }
        Spacer(Modifier.height(8.dp))
        val vm = LocalVm.current
        val chat by vm.chat.collectAsStateWithLifecycle()
        val lastIn = chat.lastOrNull { !it.sent }
        if (lastIn != null) Text("“${if (lastIn.isFace) vm.atlas.faces.getOrNull(lastIn.face)?.name + " face" else lastIn.text}” · ${ago(lastIn.time)}",
            style = MaterialTheme.typography.bodySmall, color = c.ink2, maxLines = 2, overflow = TextOverflow.Ellipsis)
        Spacer(Modifier.weight(1f))
        if (st.paired) {
            Text(p.settings.relation.label, style = MaterialTheme.typography.labelMedium, color = c.pinkDeep)
            Text(if (days >= 0) "Together $days ${if (days == 1L) "day" else "days"}" else "Paired", style = MaterialTheme.typography.titleMedium, color = c.ink)
            Text("Games ${st.wins} won · ${st.losses} lost", style = MaterialTheme.typography.bodySmall, color = c.ink2)
        } else {
            Text("Shake both pets close together to pair them", style = MaterialTheme.typography.bodySmall, color = c.ink2)
        }
    }
}

@Composable
private fun QuickAction(icon: ImageVector, label: String, tint: Color, modifier: Modifier, onClick: (androidx.compose.ui.geometry.Offset) -> Unit) {
    val c = Reo.c
    var pos by remember { mutableStateOf(androidx.compose.ui.geometry.Offset.Zero) }
    Column(modifier.clip(RoundedCornerShape(22.dp)).background(c.card).onPos { pos = it }.pressable { onClick(pos) }.padding(vertical = 14.dp),
        horizontalAlignment = Alignment.CenterHorizontally) {
        IconBubble(icon, tint, 40.dp)
        Spacer(Modifier.height(6.dp))
        Text(label, style = MaterialTheme.typography.labelMedium, color = c.ink, maxLines = 1)
    }
}

fun Modifier.onPos(f: (androidx.compose.ui.geometry.Offset) -> Unit) =
    this.then(Modifier.onGloballyPositioned { f(it.boundsInRoot().center) })

@Composable
private fun StatusLine(icon: ImageVector, tint: Color, k: String, v: String) {
    val c = Reo.c
    Row(Modifier.fillMaxWidth().padding(vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
        Icon(icon, null, tint = tint, modifier = Modifier.size(20.dp))
        Spacer(Modifier.width(10.dp))
        Text(k, style = MaterialTheme.typography.bodyMedium, color = c.ink2, modifier = Modifier.weight(1f))
        Text(v, style = MaterialTheme.typography.titleSmall, color = c.ink)
    }
}
