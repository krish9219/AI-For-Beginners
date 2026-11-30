package com.pocketreo.app.ui.screens

import androidx.compose.material.icons.automirrored.rounded.VolumeUp
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import com.pocketreo.app.R
import androidx.compose.ui.res.stringResource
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
import androidx.compose.ui.unit.sp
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
    val tapSounds by vm.tapSounds.collectAsStateWithLifecycle()
    val appHaptics by vm.appHaptics.collectAsStateWithLifecycle()
    val dark by vm.darkMode.collectAsStateWithLifecycle()
    val tint by vm.panelTint.collectAsStateWithLifecycle()
    val upd by vm.update.collectAsStateWithLifecycle()
    val s = pet?.settings; val st = pet?.status
    val ok = pet != null && link.phase == LinkPhase.Connected
    var relSheet by remember { mutableStateOf(false) }
    var editNames by remember { mutableStateOf(false) }
    var forget by remember { mutableStateOf(false) }
    val lang = com.pocketreo.app.core.Lang.current()

    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).statusBarsPadding().padding(horizontal = 18.dp)) {
        Text(stringResource(R.string.tab_my_reo), style = MaterialTheme.typography.headlineLarge, color = c.ink, modifier = Modifier.padding(top = 8.dp))
        Spacer(Modifier.height(10.dp))
        ReoCard(Modifier.fillMaxWidth().stagger(0), onClick = { editNames = true }) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.size(64.dp).clip(RoundedCornerShape(20.dp)).background(Color(0xFF0D0C10)).padding(6.dp), contentAlignment = Alignment.Center) {
                    PetFace(vm.atlas, st?.shownFace ?: 0, s?.girl ?: false, Modifier.fillMaxWidth(), glow = false, fps = 15)
                }
                Spacer(Modifier.width(14.dp))
                Column(Modifier.weight(1f)) {
                    Text(profile.petName, style = MaterialTheme.typography.titleLarge, color = c.ink)
                    Text(if (link.demo) stringResource(R.string.demo_pet_version, pet?.info?.version?.toString() ?: "") else "${link.deviceName} · ${link.address}",
                        style = MaterialTheme.typography.bodySmall, color = c.ink2)
                    Text(stringResource(R.string.paired_with, profile.partnerName), style = MaterialTheme.typography.bodySmall, color = c.pinkDeep)
                }
                Icon(Icons.Rounded.Edit, stringResource(R.string.edit_names_cd), tint = c.ink3)
            }
        }
        if (!ok) Text(stringResource(R.string.settings_offline_hint), style = MaterialTheme.typography.bodySmall, color = c.peach, modifier = Modifier.padding(8.dp))

        SectionLabel(stringResource(R.string.pet_colour))
        val petColor by vm.petColor.collectAsStateWithLifecycle()
        val matchPhone by vm.matchPhone.collectAsStateWithLifecycle()
        ReoCard(Modifier.fillMaxWidth().stagger(1)) {
            Text(stringResource(R.string.pet_colour_sub), style = MaterialTheme.typography.bodySmall, color = c.ink2)
            Spacer(Modifier.height(10.dp))
            PetColorSwatches(petColor, !matchPhone) { vm.setPetColor(it); if (matchPhone) vm.setMatchPhone(false) }
            Text(stringResource(petColor.label), style = MaterialTheme.typography.titleSmall, color = c.ink, modifier = Modifier.padding(top = 8.dp))
            if (android.os.Build.VERSION.SDK_INT >= 31) {
                Spacer(Modifier.height(4.dp))
                ToggleRow(Icons.Rounded.Wallpaper, c.sky, stringResource(R.string.match_phone), stringResource(R.string.match_phone_sub), matchPhone) { vm.setMatchPhone(it) }
            }
        }

        SectionLabel(stringResource(R.string.sec_personality))
        ReoCard(Modifier.fillMaxWidth().stagger(1), pad = 8.dp) {
            SegmentRow(Icons.Rounded.Face, c.pinkDeep, stringResource(R.string.style), stringResource(if (s?.girl == true) R.string.style_girl else R.string.style_boy),
                listOf(stringResource(R.string.boy), stringResource(R.string.girl)), if (s?.girl == true) 1 else 0, ok) { vm.setGirl(it == 1) }
            SettingRow(Icons.Rounded.Favorite, c.peach, stringResource(R.string.relationship),
                s?.let { stringResource(R.string.two_parts, stringResource(it.relation.label), stringResource(it.relation.blurb)) } ?: "—",
                onClick = if (ok) ({ relSheet = true }) else null)
        }

        SectionLabel(stringResource(R.string.sec_alerts))
        ReoCard(Modifier.fillMaxWidth().stagger(2), pad = 8.dp) {
            ToggleRow(Icons.Rounded.Vibration, c.sky, stringResource(R.string.vibration), stringResource(R.string.vibration_sub), s?.vibration ?: false, ok) { vm.setVibration(it) }
            ToggleRow(Icons.AutoMirrored.Rounded.VolumeUp, c.mint, stringResource(R.string.pet_sounds), stringResource(R.string.pet_sounds_sub), st?.sound ?: false, ok) { vm.setPetSound(it) }
            ToggleRow(Icons.Rounded.NotificationsActive, c.pinkDeep, stringResource(R.string.msg_alerts), stringResource(R.string.msg_alerts_sub), st?.let { !it.msgQuiet } ?: false, ok) { vm.setMsgQuiet(!it) }
            ToggleRow(Icons.Rounded.BackHand, c.peach, stringResource(R.string.wake_pickup), stringResource(R.string.wake_pickup_sub), st?.let { !it.motionWakeOff } ?: false, ok) { vm.setMotionWake(it) }
        }

        SectionLabel(stringResource(R.string.sec_screen))
        ReoCard(Modifier.fillMaxWidth().stagger(3)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                IconBubble(Icons.Rounded.LightMode, c.gold)
                Spacer(Modifier.width(14.dp))
                Column(Modifier.weight(1f)) {
                    Text(stringResource(R.string.brightness), style = MaterialTheme.typography.titleMedium, color = c.ink)
                    Text(if (st != null && st.effectiveMode != PowerMode.Normal) stringResource(R.string.brightness_capped, stringResource(st.effectiveMode.title))
                        else stringResource(R.string.brightness_sub), style = MaterialTheme.typography.bodySmall, color = c.ink2)
                }
            }
            Spacer(Modifier.height(10.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                (0..4).forEach { l ->
                    val sel = (s?.brightness ?: 2) >= l
                    val h by animateDpAsState(if (sel) 36.dp else 28.dp, spring(0.5f, 400f), label = "bh")
                    Box(Modifier.weight(1f).height(36.dp), contentAlignment = Alignment.BottomCenter) {
                        Box(Modifier.fillMaxWidth().height(h).clip(RoundedCornerShape(12.dp))
                            .background(if (sel) c.gold.copy(alpha = 0.25f + l * 0.17f) else c.ink.copy(alpha = 0.06f))
                            .pressable(enabled = ok, sound = Sound.Tick) { vm.setBrightness(l) })
                    }
                }
            }
        }

        SectionLabel(stringResource(R.string.sec_power_updates))
        ReoCard(Modifier.fillMaxWidth().stagger(4), pad = 8.dp) {
            SettingRow(Icons.Rounded.BatteryChargingFull, c.mint, stringResource(R.string.power_mode),
                st?.let { if (it.autoLevel > 0) stringResource(R.string.power_mode_auto, stringResource(it.effectiveMode.title)) else stringResource(it.effectiveMode.title) } ?: "—",
                onClick = { nav.navigate(Routes.POWER) })
            val newer = upd != null && pet != null && upd!!.version > pet!!.info.version
            SettingRow(Icons.Rounded.SystemUpdate, c.sky, stringResource(R.string.sw_update),
                pet?.let { p -> if (newer) stringResource(R.string.upd_available, upd!!.version.toString()) else stringResource(R.string.up_to_date_ver, p.info.version.toString()) } ?: "—",
                onClick = { nav.navigate(Routes.UPDATE) },
                trailing = if (newer) ({ Chip(stringResource(R.string.chip_new), c.danger, filled = true) }) else ({ Icon(Icons.AutoMirrored.Rounded.KeyboardArrowRight, null, tint = c.ink3) }))
            SettingRow(Icons.Rounded.Schedule, c.peach, stringResource(R.string.set_clock), stringResource(R.string.set_clock_sub), onClick = if (ok) ({ vm.syncClock() }) else null)
        }

        SectionLabel(stringResource(R.string.find_title))
        ReoCard(Modifier.fillMaxWidth(), pad = 6.dp) {
            SettingRow(Icons.Rounded.Radar, c.mint, stringResource(R.string.find_title), stringResource(R.string.find_sub), onClick = { nav.navigate(Routes.FIND) })
        }
        SectionLabel(stringResource(R.string.nfc_title))
        ReoCard(Modifier.fillMaxWidth().stagger(5), pad = 8.dp) {
            SettingRow(Icons.Rounded.Nfc, c.pinkDeep, stringResource(R.string.nfc_title), stringResource(R.string.nfc_sub), onClick = { nav.navigate(Routes.NFC) })
        }

        SectionLabel(stringResource(R.string.sec_app))
        ReoCard(Modifier.fillMaxWidth().stagger(6), pad = 8.dp) {
            SettingRow(Icons.Rounded.Translate, c.sky, stringResource(R.string.language), (lang ?: com.pocketreo.app.core.Lang.entries.firstOrNull {
                it.tag == androidx.compose.ui.platform.LocalConfiguration.current.locales[0].language })?.native ?: stringResource(R.string.language_system),
                onClick = { nav.navigate(Routes.LANG) })
            ToggleRow(Icons.Rounded.MusicNote, c.pinkDeep, stringResource(R.string.app_sounds), stringResource(R.string.app_sounds_sub), appSound) { vm.setAppSound(it) }
            ToggleRow(Icons.Rounded.TouchApp, c.peach, stringResource(R.string.tap_sounds), stringResource(R.string.tap_sounds_sub), tapSounds, appSound) { vm.setTapSounds(it) }
            ToggleRow(Icons.Rounded.Vibration, c.sky, stringResource(R.string.haptics), stringResource(R.string.haptics_sub), appHaptics) { vm.setAppHaptics(it) }
            SegmentRow(Icons.Rounded.DarkMode, c.plum, stringResource(R.string.theme), null,
                listOf(stringResource(R.string.theme_auto), stringResource(R.string.theme_light), stringResource(R.string.theme_dark)), dark, true) { vm.setDark(it) }
            SegmentRow(Icons.Rounded.Palette, c.sky, stringResource(R.string.screen_colour), stringResource(R.string.screen_colour_sub),
                PanelTint.entries.map { stringResource(it.label) }, tint.ordinal, true) { vm.setTint(PanelTint.entries[it]) }
        }

        SectionLabel(stringResource(R.string.sec_more))
        ReoCard(Modifier.fillMaxWidth().stagger(7), pad = 8.dp) {
            SettingRow(Icons.Rounded.Info, c.sky, stringResource(R.string.about_pet), stringResource(R.string.about_pet_sub), onClick = { nav.navigate(Routes.ABOUT) })
            SettingRow(Icons.AutoMirrored.Rounded.HelpOutline, c.mint, stringResource(R.string.help), stringResource(R.string.help_sub), onClick = { nav.navigate(Routes.HELP) })
            SettingRow(Icons.Rounded.Code, c.plum, stringResource(R.string.developer), stringResource(R.string.developer_sub), onClick = { nav.navigate(Routes.DEV) })
            SettingRow(Icons.Rounded.BluetoothSearching, c.pinkDeep, stringResource(if (link.demo) R.string.connect_real else R.string.connect_another), null, onClick = { nav.navigate(Routes.CONNECT) })
            if (!link.demo) SettingRow(Icons.Rounded.LinkOff, c.danger, stringResource(R.string.forget_pet), stringResource(R.string.forget_pet_sub), onClick = { forget = true })
        }
        Spacer(Modifier.height(120.dp))
    }

    if (relSheet) RelationshipDialog(s?.relation ?: Relation.Friends, onDismiss = { relSheet = false }) { vm.setRelation(it); relSheet = false }
    if (editNames) NamesDialog(profile, onDismiss = { editNames = false }) { vm.setProfile(it); editNames = false }
    if (forget) AlertDialog(onDismissRequest = { forget = false }, containerColor = c.card,
        title = { Text(stringResource(R.string.forget_title), color = c.ink) },
        text = { Text(stringResource(R.string.forget_body), color = c.ink2) },
        confirmButton = { TextButton({ vm.forgetPet(); forget = false }) { Text(stringResource(R.string.forget), color = c.danger) } },
        dismissButton = { TextButton({ forget = false }) { Text(stringResource(R.string.cancel), color = c.ink2) } })
}

/** A setting with a segmented choice below its title (room for longer words in every language). */
@Composable
fun SegmentRow(icon: androidx.compose.ui.graphics.vector.ImageVector, tint: Color, title: String, sub: String?, options: List<String>, selected: Int,
               enabled: Boolean, onSelect: (Int) -> Unit) {
    SettingRow(icon, tint, title, sub, trailing = null)
    Row(Modifier.fillMaxWidth().padding(start = 62.dp, end = 6.dp, bottom = 8.dp)) { Segmented(options, selected, enabled, onSelect) }
}

@Composable
fun Segmented(options: List<String>, selected: Int, enabled: Boolean, onSelect: (Int) -> Unit) {
    val c = Reo.c
    Row(Modifier.clip(CircleShape).background(c.ink.copy(alpha = 0.06f)).padding(3.dp)) {
        options.forEachIndexed { i, l ->
            val sel = i == selected
            Text(l, style = MaterialTheme.typography.labelMedium, color = if (sel) Color.White else c.ink2.copy(alpha = if (enabled) 1f else 0.5f),
                maxLines = if (' ' in l.trim()) 2 else 1, textAlign = androidx.compose.ui.text.style.TextAlign.Center,
                // Each option gets a fair share of the row; long words shrink a little instead of being cut off.
                autoSize = androidx.compose.foundation.text.TextAutoSize.StepBased(minFontSize = 8.sp, maxFontSize = MaterialTheme.typography.labelMedium.fontSize, stepSize = 0.5.sp),
                modifier = Modifier.weight(1f, fill = false).clip(CircleShape).background(if (sel) c.pinkDeep.copy(alpha = if (enabled) 1f else 0.5f) else Color.Transparent)
                    .pressable(enabled = enabled, sound = Sound.Tick) { onSelect(i) }.padding(horizontal = 12.dp, vertical = 7.dp))
        }
    }
}

@Composable
private fun RelationshipDialog(current: Relation, onDismiss: () -> Unit, onPick: (Relation) -> Unit) {
    val c = Reo.c
    AlertDialog(onDismissRequest = onDismiss, containerColor = c.bg, confirmButton = {}, dismissButton = { TextButton(onDismiss) { Text(stringResource(R.string.cancel), color = c.ink2) } },
        title = { Text(stringResource(R.string.rel_dialog_title), color = c.ink) },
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
                            Text(stringResource(r.label), style = MaterialTheme.typography.titleMedium, color = c.ink)
                            Text(stringResource(r.blurb), style = MaterialTheme.typography.bodySmall, color = c.ink2)
                        }
                        if (sel) Icon(Icons.Rounded.CheckCircle, null, tint = c.pinkDeep)
                    }
                }
                Text(stringResource(R.string.rel_dialog_note), style = MaterialTheme.typography.bodySmall, color = c.ink3)
            }
        })
}

@Composable
private fun NamesDialog(p: Profile, onDismiss: () -> Unit, onSave: (Profile) -> Unit) {
    val c = Reo.c
    var pet by remember { mutableStateOf(p.petName) }; var partner by remember { mutableStateOf(p.partnerName) }; var owner by remember { mutableStateOf(p.ownerName) }
    AlertDialog(onDismissRequest = onDismiss, containerColor = c.bg,
        title = { Text(stringResource(R.string.names), color = c.ink) },
        text = { Column {
            Field(stringResource(R.string.field_your_name), owner, "", Icons.Rounded.Person) { owner = it }
            Field(stringResource(R.string.field_your_pet), pet, "Reo", Icons.Rounded.Pets) { pet = it }
            Field(stringResource(R.string.field_your_pair), partner, "", Icons.Rounded.Favorite) { partner = it }
        } },
        confirmButton = { val dp = stringResource(R.string.default_pair_name)
            TextButton({ onSave(Profile(pet.ifBlank { "Reo" }, partner.ifBlank { dp }, owner.trim())) }) { Text(stringResource(R.string.save), color = c.pinkDeep) } },
        dismissButton = { TextButton(onDismiss) { Text(stringResource(R.string.cancel), color = c.ink2) } })
}
