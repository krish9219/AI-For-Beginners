package com.pocketreo.app.ui.screens

import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.HelpOutline
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavHostController
import com.pocketreo.app.core.*
import com.pocketreo.app.ui.LocalVm
import com.pocketreo.app.ui.Routes
import com.pocketreo.app.ui.components.*
import com.pocketreo.app.ui.theme.Reo

@Composable
fun PetSettingsScreen(nav: NavHostController) {
    val c = Reo.c
    val vm = LocalVm.current
    val pet by vm.pet.collectAsStateWithLifecycle()
    val profile by vm.profile.collectAsStateWithLifecycle()
    val link by vm.linkState.collectAsStateWithLifecycle()
    val appSound by vm.appSound.collectAsStateWithLifecycle()
    val appHaptics by vm.appHaptics.collectAsStateWithLifecycle()
    val dark by vm.darkMode.collectAsStateWithLifecycle()
    val tint by vm.panelTint.collectAsStateWithLifecycle()
    val upd by vm.update.collectAsStateWithLifecycle()
    val s = pet?.settings; val st = pet?.status
    val ok = pet != null && link.phase == LinkPhase.Connected
    var relSheet by remember { mutableStateOf(false) }
    var editNames by remember { mutableStateOf(false) }
    var forget by remember { mutableStateOf(false) }

    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).statusBarsPadding().padding(horizontal = 18.dp)) {
        Text("My Reo", style = MaterialTheme.typography.headlineLarge, color = c.ink, modifier = Modifier.padding(top = 8.dp))
        // profile card
        Spacer(Modifier.height(10.dp))
        ReoCard(Modifier.fillMaxWidth(), onClick = { editNames = true }) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.size(64.dp).clip(RoundedCornerShape(20.dp)).background(Color(0xFF0D0C10)).padding(6.dp), contentAlignment = Alignment.Center) {
                    PetFace(vm.atlas, st?.shownFace ?: 0, s?.girl ?: false, Modifier.fillMaxWidth(), glow = false, fps = 15)
                }
                Spacer(Modifier.width(14.dp))
                Column(Modifier.weight(1f)) {
                    Text(profile.petName, style = MaterialTheme.typography.titleLarge, color = c.ink)
                    Text(if (link.demo) "Demo pet · ${pet?.info?.version ?: ""}" else "${link.deviceName} · ${link.address}", style = MaterialTheme.typography.bodySmall, color = c.ink2)
                    Text("Paired with ${profile.partnerName}", style = MaterialTheme.typography.bodySmall, color = c.pinkDeep)
                }
                Icon(Icons.Rounded.Edit, "Edit names", tint = c.ink3)
            }
        }
        if (!ok) Text("Settings change on the pet while it's connected. Open App Pair on your pet to connect.", style = MaterialTheme.typography.bodySmall,
            color = c.peach, modifier = Modifier.padding(8.dp))

        SectionLabel("Personality")
        ReoCard(Modifier.fillMaxWidth(), pad = 8.dp) {
            SettingRow(Icons.Rounded.Face, c.pinkDeep, "Style", if (s?.girl == true) "Girl · with a bow" else "Boy · bow tie and tuft",
                trailing = { Segmented(listOf("Boy", "Girl"), if (s?.girl == true) 1 else 0, ok) { vm.setGirl(it == 1) } })
            SettingRow(Icons.Rounded.Favorite, c.peach, "Relationship", s?.let { "${it.relation.label} · ${it.relation.blurb}" } ?: "—", onClick = if (ok) ({ relSheet = true }) else null)
        }

        SectionLabel("Alerts and feel")
        ReoCard(Modifier.fillMaxWidth(), pad = 8.dp) {
            ToggleRow(Icons.Rounded.Vibration, c.sky, "Vibration", "Buzz on messages and taps", s?.vibration ?: false, ok) { vm.setVibration(it) }
            ToggleRow(Icons.Rounded.VolumeUp, c.mint, "Pet sounds", "Chimes, chirps and game tunes", st?.sound ?: false, ok) { vm.setPetSound(it) }
            ToggleRow(Icons.Rounded.NotificationsActive, c.pinkDeep, "Message alerts", "Off = messages arrive silently", st?.let { !it.msgQuiet } ?: false, ok) { vm.setMsgQuiet(!it) }
            ToggleRow(Icons.Rounded.BackHand, c.peach, "Wake when picked up", "Lift your pet to see its face", st?.let { !it.motionWakeOff } ?: false, ok) { vm.setMotionWake(it) }
        }

        SectionLabel("Screen")
        ReoCard(Modifier.fillMaxWidth()) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                IconBubble(Icons.Rounded.LightMode, c.gold)
                Spacer(Modifier.width(14.dp))
                Column(Modifier.weight(1f)) {
                    Text("Brightness", style = MaterialTheme.typography.titleMedium, color = c.ink)
                    Text(if (st != null && st.effectiveMode != PowerMode.Normal) "Capped by ${st.effectiveMode.title}" else "5 levels, as on the pet", style = MaterialTheme.typography.bodySmall, color = c.ink2)
                }
            }
            Spacer(Modifier.height(10.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                (0..4).forEach { l ->
                    val sel = (s?.brightness ?: 2) >= l
                    Box(Modifier.weight(1f).height(36.dp).clip(RoundedCornerShape(12.dp)).background(if (sel) c.gold.copy(alpha = 0.25f + l * 0.17f) else c.ink.copy(alpha = 0.06f))
                        .pressable(enabled = ok) { vm.setBrightness(l) })
                }
            }
        }

        SectionLabel("Power and updates")
        ReoCard(Modifier.fillMaxWidth(), pad = 8.dp) {
            SettingRow(Icons.Rounded.BatteryChargingFull, c.mint, "Power mode", st?.let { it.effectiveMode.title + if (it.autoLevel > 0) " (auto saver)" else "" } ?: "—", onClick = { nav.navigate(Routes.POWER) })
            SettingRow(Icons.Rounded.SystemUpdate, c.sky, "Software update",
                pet?.let { p -> upd?.let { if (it.version > p.info.version) "Update ${it.version} available" else "Up to date · ${p.info.version}" } ?: p.info.version.toString() } ?: "—",
                onClick = { nav.navigate(Routes.UPDATE) },
                trailing = if (upd != null && pet != null && upd!!.version > pet!!.info.version) ({ Chip("New", c.danger, filled = true) }) else ({ Icon(Icons.Rounded.KeyboardArrowRight, null, tint = c.ink3) }))
            SettingRow(Icons.Rounded.Schedule, c.peach, "Set the clock", "Uses your phone's time (done each time you connect)", onClick = if (ok) ({ vm.syncClock() }) else null)
        }

        SectionLabel("App")
        ReoCard(Modifier.fillMaxWidth(), pad = 8.dp) {
            ToggleRow(Icons.Rounded.MusicNote, c.pinkDeep, "App sounds", "Taps, chimes and celebrations", appSound) { vm.setAppSound(it) }
            ToggleRow(Icons.Rounded.TouchApp, c.sky, "Haptics", "Little buzzes as you use the app", appHaptics) { vm.setAppHaptics(it) }
            SettingRow(Icons.Rounded.DarkMode, c.plum, "Theme", listOf("System", "Light", "Dark")[dark],
                trailing = { Segmented(listOf("Auto", "Light", "Dark"), dark, true) { vm.setDark(it) } })
            SettingRow(Icons.Rounded.Palette, c.sky, "Screen colour in the app", "Match your pet's OLED panel", trailing = null)
            Row(Modifier.fillMaxWidth().padding(start = 62.dp, end = 6.dp, bottom = 8.dp)) {
                Segmented(PanelTint.entries.map { it.label }, tint.ordinal, true) { vm.setTint(PanelTint.entries[it]) }
            }
        }

        SectionLabel("More")
        ReoCard(Modifier.fillMaxWidth(), pad = 8.dp) {
            SettingRow(Icons.Rounded.Info, c.sky, "About this pet", "Model, firmware, chip, battery, pairing", onClick = { nav.navigate(Routes.ABOUT) })
            SettingRow(Icons.AutoMirrored.Rounded.HelpOutline, c.mint, "Help and care", "Pairing, charging, battery safety, FAQ", onClick = { nav.navigate(Routes.HELP) })
            SettingRow(Icons.Rounded.Code, c.plum, "Developer", "Developer mode, your own builds, protocol log", onClick = { nav.navigate(Routes.DEV) })
            SettingRow(Icons.Rounded.BluetoothSearching, c.pinkDeep, if (link.demo) "Connect my real Pocket Reo" else "Connect another pet", null, onClick = { nav.navigate(Routes.CONNECT) })
            if (!link.demo) SettingRow(Icons.Rounded.LinkOff, c.danger, "Forget this pet", "Removes it from the app", onClick = { forget = true })
        }
        Spacer(Modifier.height(120.dp))
    }

    if (relSheet) RelationshipDialog(s?.relation ?: Relation.Friends, onDismiss = { relSheet = false }) { vm.setRelation(it); relSheet = false }
    if (editNames) NamesDialog(profile, onDismiss = { editNames = false }) { vm.setProfile(it); editNames = false }
    if (forget) AlertDialog(onDismissRequest = { forget = false }, containerColor = c.card,
        title = { Text("Forget this pet?", color = c.ink) },
        text = { Text("The app stops connecting to it. To also remove the pairing from your phone, open Android Bluetooth settings and tap Forget.", color = c.ink2) },
        confirmButton = { TextButton({ vm.forgetPet(); forget = false }) { Text("Forget", color = c.danger) } },
        dismissButton = { TextButton({ forget = false }) { Text("Cancel", color = c.ink2) } })
}

@Composable
fun Segmented(options: List<String>, selected: Int, enabled: Boolean, onSelect: (Int) -> Unit) {
    val c = Reo.c
    Row(Modifier.clip(CircleShape).background(c.ink.copy(alpha = 0.06f)).padding(3.dp)) {
        options.forEachIndexed { i, l ->
            val sel = i == selected
            Text(l, style = MaterialTheme.typography.labelMedium, color = if (sel) Color.White else c.ink2.copy(alpha = if (enabled) 1f else 0.5f),
                modifier = Modifier.clip(CircleShape).background(if (sel) c.pinkDeep.copy(alpha = if (enabled) 1f else 0.5f) else Color.Transparent)
                    .pressable(enabled = enabled, sound = Sound.Toggle) { onSelect(i) }.padding(horizontal = 10.dp, vertical = 6.dp))
        }
    }
}

@Composable
private fun RelationshipDialog(current: Relation, onDismiss: () -> Unit, onPick: (Relation) -> Unit) {
    val c = Reo.c
    AlertDialog(onDismissRequest = onDismiss, containerColor = c.bg, confirmButton = {}, dismissButton = { TextButton(onDismiss) { Text("Cancel", color = c.ink2) } },
        title = { Text("You and your pair are…", color = c.ink) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Relation.entries.forEach { r ->
                    val sel = r == current
                    Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(18.dp)).background(if (sel) c.pinkDeep.copy(alpha = 0.14f) else c.card).pressable { onPick(r) }.padding(14.dp),
                        verticalAlignment = Alignment.CenterVertically) {
                        Icon(when (r) { Relation.Friends -> Icons.Rounded.Groups; Relation.Siblings -> Icons.Rounded.FamilyRestroom
                            Relation.Couple -> Icons.Rounded.Favorite; Relation.Rivals -> Icons.Rounded.SportsMma }, null, tint = c.pinkDeep)
                        Spacer(Modifier.width(12.dp))
                        Column(Modifier.weight(1f)) {
                            Text(r.label, style = MaterialTheme.typography.titleMedium, color = c.ink)
                            Text(r.blurb, style = MaterialTheme.typography.bodySmall, color = c.ink2)
                        }
                        if (sel) Icon(Icons.Rounded.CheckCircle, null, tint = c.pinkDeep)
                    }
                }
                Text("Both pets update the next time they meet.", style = MaterialTheme.typography.bodySmall, color = c.ink3)
            }
        })
}

@Composable
private fun NamesDialog(p: Profile, onDismiss: () -> Unit, onSave: (Profile) -> Unit) {
    val c = Reo.c
    var pet by remember { mutableStateOf(p.petName) }; var partner by remember { mutableStateOf(p.partnerName) }; var owner by remember { mutableStateOf(p.ownerName) }
    AlertDialog(onDismissRequest = onDismiss, containerColor = c.bg,
        title = { Text("Names", color = c.ink) },
        text = { Column {
            Field("Your name", owner, "", Icons.Rounded.Person) { owner = it }
            Field("Your pet", pet, "Reo", Icons.Rounded.Pets) { pet = it }
            Field("Your pair", partner, "", Icons.Rounded.Favorite) { partner = it }
        } },
        confirmButton = { TextButton({ onSave(Profile(pet.ifBlank { "Reo" }, partner.ifBlank { "Your pair" }, owner.trim())) }) { Text("Save", color = c.pinkDeep) } },
        dismissButton = { TextButton(onDismiss) { Text("Cancel", color = c.ink2) } })
}
