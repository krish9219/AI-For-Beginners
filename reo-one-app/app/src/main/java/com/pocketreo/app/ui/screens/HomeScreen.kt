package com.pocketreo.app.ui.screens

import androidx.compose.ui.res.stringResource
import androidx.compose.ui.res.pluralStringResource
import com.pocketreo.app.R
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
import androidx.compose.ui.unit.sp
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import kotlinx.coroutines.launch
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.boundsInRoot
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavHostController
import com.pocketreo.app.core.*
import com.pocketreo.app.ui.*
import com.pocketreo.app.ui.components.*
import com.pocketreo.app.ui.theme.Reo
import java.util.Calendar

@Composable
fun leftText(pct: Int, m: PowerMode): String {
    val v = BatteryModel.left(pct, m)
    return when { v.isEmpty() -> stringResource(R.string.left_under_hour); v.startsWith("h:") -> stringResource(R.string.left_hours, v.drop(2).toInt())
        else -> stringResource(R.string.left_days, v) }
}

object BatteryModel {
    /** Typical paired-day life on a full 600 mAh cell (tools/battery_modes.py, model not measurement). */
    fun daysFull(m: PowerMode) = when (m) { PowerMode.Normal -> 2.1; PowerMode.Saver -> 3.7; PowerMode.Deep -> 11.3; PowerMode.AlwaysOn -> 0.45 }
    /** "2.4" (days), "h:17" (hours) or "" (under an hour); [leftText] turns it into words. */
    fun left(pct: Int, m: PowerMode): String {
        val h = daysFull(m) * 24 * pct / 100.0
        return when { h >= 48 -> "%.1f".format(h / 24); h >= 1 -> "h:${h.toInt()}"; else -> "" }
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

    val scroll = rememberScrollState()
    var refreshing by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    @OptIn(ExperimentalMaterial3Api::class)
    PullToRefreshBox(refreshing, onRefresh = {
        refreshing = true; sfx.play(Sound.Refresh, 0.6f)
        scope.launch { vm.refresh().join(); kotlinx.coroutines.delay(700); refreshing = false; vm.demo?.touch() }
    }, Modifier.fillMaxSize()) {
    Column(Modifier.fillMaxSize().verticalScroll(scroll).statusBarsPadding().padding(horizontal = 18.dp)) {
        // ---- header
        Row(Modifier.fillMaxWidth().padding(top = 10.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                val g = stringResource(greeting())
                Text(if (profile.ownerName.isNotBlank()) stringResource(R.string.greet_with_name, g, profile.ownerName) else g, style = MaterialTheme.typography.bodyMedium, color = c.ink2)
                Text(profile.petName, style = MaterialTheme.typography.headlineLarge, color = c.ink)
            }
            LinkChip(link) { if (link.demo) demoSheet = true else if (link.phase != LinkPhase.Connected) nav.navigate(Routes.CONNECT) }
        }

        // ---- the pet (drifts up and shrinks a little as you scroll: parallax)
        Box(Modifier.fillMaxWidth().padding(top = 10.dp).graphicsLayer {
            val k = (scroll.value / 900f).coerceIn(0f, 1f); translationY = scroll.value * 0.35f; scaleX = 1f - 0.12f * k; scaleY = scaleX; alpha = 1f - 0.4f * k
        }, contentAlignment = Alignment.Center) {
            val offCharging = st != null && !st.switchOn && st.usb
            val updating = ota?.phase == OtaPhase.Sending || ota?.phase == OtaPhase.Verifying
            PetDevice(width = PetSize.Hero, charging = st?.usb == true, label = profile.petName.uppercase().take(8),
                onPat = { pos ->
                    FxBus.bursts.tryEmit(Burst(pos, Fx.Hearts, 12)); sfx.pat(); vm.demo?.touch()
                }) { o, t ->
                when {
                    updating -> screens.updateScreen(o, ((ota?.fraction ?: 0f) * 100).toInt(), false)
                    offCharging -> screens.chargeScreen(o, st!!.batteryPct, st.charge == ChargeState.Full, t)
                    else -> vm.atlas.compose(o, shown, girl, vm.atlas.poseAt(shown, t, 0, st?.effectiveMode != PowerMode.Deep))
                }
            }
        }
        Text(moodLine(vm.faceName(shown), st), style = MaterialTheme.typography.bodyMedium, color = c.ink2,
            modifier = Modifier.align(Alignment.CenterHorizontally).padding(top = 2.dp, bottom = 14.dp))

        if (p == null && link.phase in listOf(LinkPhase.Connecting, LinkPhase.Pairing, LinkPhase.Syncing)) {
            ReoCard(Modifier.fillMaxWidth()) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    CircularProgressIndicator(Modifier.size(26.dp), color = c.pinkDeep, strokeWidth = 3.dp)
                    Spacer(Modifier.width(14.dp))
                    Column {
                        Text(stringResource(if (link.phase == LinkPhase.Pairing) R.string.home_pairing else R.string.home_connecting), style = MaterialTheme.typography.titleMedium, color = c.ink)
                        Text(stringResource(if (link.detail != 0) link.detail else R.string.home_moment), style = MaterialTheme.typography.bodySmall, color = c.ink2)
                    }
                }
            }
        } else if (p == null) {
            ReoCard(Modifier.fillMaxWidth()) {
                EmptyHint(stringResource(R.string.home_waiting_title), stringResource(R.string.home_waiting_body))
                BigButton(stringResource(R.string.btn_find_pet), Modifier.fillMaxWidth(), Icons.Rounded.BluetoothSearching) { nav.navigate(Routes.CONNECT) }
            }
        } else {
            // ---- battery + partner
            Row(Modifier.stagger(1).height(IntrinsicSize.Min), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                ReoCard(Modifier.weight(1f).fillMaxHeight().heightIn(min = 190.dp), onClick = { nav.navigate(Routes.POWER) }) {
                    BatteryRing(st!!.batteryPct, st.charge == ChargeState.Charging, st.charge == ChargeState.Full, Modifier.align(Alignment.CenterHorizontally))
                    Spacer(Modifier.height(10.dp))
                    Text(if (st.usb) stringResource(if (st.charge == ChargeState.Full) R.string.fully_charged else R.string.charging_now) else leftText(st.batteryPct, st.effectiveMode),
                        style = MaterialTheme.typography.titleSmall, color = c.ink, maxLines = 2, overflow = TextOverflow.Ellipsis,
                        autoSize = androidx.compose.foundation.text.TextAutoSize.StepBased(minFontSize = 10.sp, maxFontSize = MaterialTheme.typography.titleSmall.fontSize, stepSize = 0.5.sp))
                    Text(if (st.autoLevel > 0) stringResource(R.string.mode_auto, stringResource(st.effectiveMode.title)) else stringResource(st.effectiveMode.title), style = MaterialTheme.typography.bodySmall, color = c.ink2)
                }
                PartnerCard(Modifier.weight(1f).fillMaxHeight().heightIn(min = 190.dp), profile, p) { onTab(Tab.Chat) }
            }
            Spacer(Modifier.height(12.dp))
            // ---- quick actions
            Row(Modifier.stagger(2), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                QuickAction(Icons.Rounded.Favorite, stringResource(R.string.qa_send_love), c.pinkDeep, Modifier.weight(1f)) {
                    vm.sendFace(3); sfx.play(Sound.Love); FxBus.bursts.tryEmit(Burst(it, Fx.Hearts, 18))
                }
                QuickAction(Icons.Rounded.ChatBubble, stringResource(R.string.qa_message), c.sky, Modifier.weight(1f)) { onTab(Tab.Chat) }
                QuickAction(Icons.Rounded.EmojiEmotions, stringResource(R.string.qa_faces), c.peach, Modifier.weight(1f)) { onTab(Tab.Faces) }
                QuickAction(Icons.Rounded.Radar, stringResource(R.string.qa_find), c.mint, Modifier.weight(1f)) { vm.navigateTo.value = com.pocketreo.app.ui.Routes.FIND }
            }
            Spacer(Modifier.height(12.dp))
            // ---- update banner
            val offer = upd
            if (offer != null && offer.version > p.info.version) {
                ReoCard(Modifier.fillMaxWidth().stagger(3), color = c.plum, onClick = { nav.navigate(Routes.UPDATE) }) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        IconBubble(Icons.Rounded.SystemUpdate, if (c.dark) c.bg else Color.White)
                        Spacer(Modifier.width(12.dp))
                        Column(Modifier.weight(1f)) {
                            Text(stringResource(R.string.upd_ready_title, offer.version.toString()), style = MaterialTheme.typography.titleMedium, color = if (c.dark) c.bg else Color.White)
                            Text(stringResource(R.string.upd_ready_body, p.info.version.toString()), style = MaterialTheme.typography.bodySmall,
                                color = (if (c.dark) c.bg else Color.White).copy(alpha = 0.8f))
                        }
                    }
                }
                Spacer(Modifier.height(12.dp))
            }
            // ---- status details
            ReoCard(Modifier.fillMaxWidth().stagger(4)) {
                StatusLine(Icons.Rounded.ToggleOn, c.mint, stringResource(R.string.st_switch), stringResource(if (st!!.switchOn) R.string.on else R.string.st_switch_off))
                StatusLine(Icons.Rounded.Power, c.sky, stringResource(R.string.st_charger), stringResource(if (st.usb) R.string.st_connected else R.string.st_not_connected))
                StatusLine(Icons.Rounded.Memory, c.peach, stringResource(R.string.st_software), if (st.devMode) stringResource(R.string.st_dev_mode, p.info.version.toString()) else p.info.version.toString())
                StatusLine(Icons.Rounded.Sync, c.pinkDeep, stringResource(R.string.st_last_synced), ago(p.syncedAt))
            }
            if (link.demo) {
                Spacer(Modifier.height(12.dp))
                ReoCard(Modifier.fillMaxWidth().stagger(5), color = c.cardHi, onClick = { demoSheet = true }) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        IconBubble(Icons.Rounded.Science, c.pinkDeep)
                        Spacer(Modifier.width(12.dp))
                        Column(Modifier.weight(1f)) {
                            Text(stringResource(R.string.demo_card_title), style = MaterialTheme.typography.titleMedium, color = c.ink)
                            Text(stringResource(R.string.demo_card_body), style = MaterialTheme.typography.bodySmall, color = c.ink2)
                        }
                        Icon(Icons.Rounded.Tune, null, tint = c.pinkDeep)
                    }
                }
            }
        }
        Spacer(Modifier.height(120.dp))
    }
    }
    if (demoSheet) DemoControlsSheet { demoSheet = false }
}

private fun greeting(): Int = when (Calendar.getInstance().get(Calendar.HOUR_OF_DAY)) {
    in 5..11 -> R.string.greet_morning; in 12..16 -> R.string.greet_afternoon; in 17..21 -> R.string.greet_evening; else -> R.string.greet_night
}

@Composable
private fun moodLine(name: String, st: ExtFrame.Status?): String = when {
    st == null -> stringResource(R.string.mood_hello)
    !st.switchOn && st.usb -> stringResource(R.string.mood_off_charging)
    !st.switchOn -> stringResource(R.string.mood_off)
    st.effectiveMode == PowerMode.Deep -> stringResource(R.string.mood_deep, name)
    else -> stringResource(R.string.mood_tap, name)
}

@Composable
fun ago(t: Long): String {
    val s = (System.currentTimeMillis() - t) / 1000
    return when { s < 10 -> stringResource(R.string.just_now); s < 60 -> stringResource(R.string.ago_seconds, s.toInt()); s < 3600 -> stringResource(R.string.ago_minutes, (s / 60).toInt())
        s < 86400 -> stringResource(R.string.ago_hours, (s / 3600).toInt()); else -> pluralStringResource(R.plurals.ago_days, (s / 86400).toInt(), (s / 86400).toInt()) }
}

@Composable
fun LinkChip(link: LinkState, onClick: () -> Unit) {
    val c = Reo.c
    val (label, col) = when {
        link.demo && link.phase == LinkPhase.Connected -> stringResource(R.string.link_demo) to c.pinkDeep
        link.phase == LinkPhase.Connected -> stringResource(R.string.link_connected) to c.mint
        link.phase == LinkPhase.Pairing -> stringResource(R.string.link_pairing) to c.peach
        link.phase == LinkPhase.Connecting || link.phase == LinkPhase.Syncing -> stringResource(R.string.link_connecting) to c.peach
        link.phase == LinkPhase.Error -> stringResource(R.string.link_error) to c.danger
        else -> stringResource(R.string.link_not_connected) to c.ink3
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
                    Text(stringResource(if (!st.paired) R.string.partner_not_paired else if (st.peerOnline) R.string.partner_nearby else R.string.partner_away), style = MaterialTheme.typography.labelSmall, color = c.ink2)
                }
            }
        }
        Spacer(Modifier.height(8.dp))
        val vm = LocalVm.current
        val chat by vm.chat.collectAsStateWithLifecycle()
        val lastIn = chat.lastOrNull { !it.sent }
        if (lastIn != null) Text("“${if (lastIn.isFace) stringResource(R.string.face_word, vm.faceName(lastIn.face)) else "\u2066${lastIn.text}\u2069"}” · ${ago(lastIn.time)}",
            style = MaterialTheme.typography.bodySmall, color = c.ink2, maxLines = 2, overflow = TextOverflow.Ellipsis)
        Spacer(Modifier.weight(1f))
        if (st.paired) {
            Text(stringResource(p.settings.relation.label), style = MaterialTheme.typography.labelMedium, color = c.pinkDeep)
            Text(if (days >= 0) pluralStringResource(R.plurals.together_days, days.toInt(), days.toInt()) else stringResource(R.string.partner_paired), style = MaterialTheme.typography.titleMedium, color = c.ink)
            Text(stringResource(R.string.games_line, st.wins, st.losses), style = MaterialTheme.typography.bodySmall, color = c.ink2)
        } else {
            Text(stringResource(R.string.partner_pair_hint), style = MaterialTheme.typography.bodySmall, color = c.ink2)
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
        Text(label, style = MaterialTheme.typography.labelMedium, color = c.ink, maxLines = 2, textAlign = androidx.compose.ui.text.style.TextAlign.Center,
            modifier = Modifier.padding(horizontal = 4.dp))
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
        Text(k, style = MaterialTheme.typography.bodyMedium, color = c.ink2, modifier = Modifier.weight(0.45f))
        Text(v, style = MaterialTheme.typography.titleSmall, color = c.ink, modifier = Modifier.weight(0.55f), textAlign = androidx.compose.ui.text.style.TextAlign.End)
    }
}
