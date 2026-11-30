package com.pocketreo.app.ui.screens

import androidx.compose.ui.res.stringResource
import com.pocketreo.app.R
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.itemsIndexed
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.pocketreo.app.core.MsgFrame
import com.pocketreo.app.ui.LocalVm
import com.pocketreo.app.ui.components.*
import com.pocketreo.app.ui.theme.Reo

/** Face groups: the label is a string resource. */
val faceGroups = linkedMapOf(
    R.string.grp_all to (0 until 36).toList(),
    R.string.grp_happy to listOf(0, 2, 5, 6, 9, 13, 19, 23, 24, 27),
    R.string.grp_love to listOf(3, 14, 22, 28),
    R.string.grp_chill to listOf(1, 7, 8, 12, 18, 26, 29),
    R.string.grp_moody to listOf(4, 10, 11, 15, 16, 17, 20, 21, 25),
    R.string.grp_style to listOf(29, 30, 31, 32, 33, 34, 35),
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun FacePickerSheet(title: String, onDismiss: () -> Unit, onPick: (Int) -> Unit) {
    val c = Reo.c
    val vm = LocalVm.current
    val sfx = com.pocketreo.app.ui.LocalSfx.current
    LaunchedEffect(Unit) { sfx.play(com.pocketreo.app.core.Sound.SheetOpen, 0.5f) }
    ModalBottomSheet(onDismissRequest = { sfx.play(com.pocketreo.app.core.Sound.SheetClose, 0.5f); onDismiss() }, containerColor = c.bg, dragHandle = { BottomSheetDefaults.DragHandle(color = c.ink3) }) {
        Text(title, style = MaterialTheme.typography.titleLarge, color = c.ink, modifier = Modifier.padding(horizontal = 20.dp))
        Spacer(Modifier.height(10.dp))
        LazyVerticalGrid(GridCells.Fixed(3), Modifier.heightIn(max = 520.dp), contentPadding = PaddingValues(14.dp),
            horizontalArrangement = Arrangement.spacedBy(10.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            itemsIndexed(vm.atlas.faces) { i, f ->
                Column(Modifier.clip(RoundedCornerShape(18.dp)).background(c.card).pressable { onPick(i) }.padding(8.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                    Box(Modifier.fillMaxWidth().clip(RoundedCornerShape(10.dp)).background(Color(0xFF0D0C10)).padding(4.dp)) {
                        PetFace(vm.atlas, i, false, Modifier.fillMaxWidth(), extras = false, glow = false, fps = 10)
                    }
                    Text(vm.faceName(i), style = MaterialTheme.typography.labelMedium, color = c.ink, modifier = Modifier.padding(top = 5.dp), maxLines = 1,
                        overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis)
                }
            }
        }
        Spacer(Modifier.navigationBarsPadding().height(8.dp))
    }
}

/** The physical world of the demo pet: things you would do with your hands on a real one. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DemoControlsSheet(onDismiss: () -> Unit) {
    val c = Reo.c
    val vm = LocalVm.current
    val demo = vm.demo ?: run { onDismiss(); return }
    val charger by demo.controls.charger.collectAsStateWithLifecycle()
    val sw by demo.controls.switch.collectAsStateWithLifecycle()
    val awake by demo.controls.partnerAwake.collectAsStateWithLifecycle()
    val pet by vm.pet.collectAsStateWithLifecycle()
    ModalBottomSheet(onDismissRequest = onDismiss, containerColor = c.bg, dragHandle = { BottomSheetDefaults.DragHandle(color = c.ink3) }) {
        Column(Modifier.padding(horizontal = 20.dp).verticalScroll(rememberScrollState()).navigationBarsPadding()) {
            Text(stringResource(R.string.demo_title), style = MaterialTheme.typography.headlineSmall, color = c.ink)
            Text(stringResource(R.string.demo_body),
                style = MaterialTheme.typography.bodyMedium, color = c.ink2)
            SectionLabel(stringResource(R.string.demo_your_pet))
            ReoCard(Modifier.fillMaxWidth(), pad = 10.dp) {
                ToggleRow(Icons.Rounded.Power, c.mint, stringResource(R.string.demo_charger), stringResource(R.string.demo_charger_sub), charger) { demo.controls.setCharger(it) }
                ToggleRow(Icons.Rounded.ToggleOn, c.sky, stringResource(R.string.demo_switch), stringResource(R.string.demo_switch_sub), sw) { demo.controls.setSwitch(it) }
                Column(Modifier.padding(horizontal = 8.dp, vertical = 6.dp)) {
                    Text(stringResource(R.string.demo_battery, pet?.status?.batteryPct ?: 0), style = MaterialTheme.typography.titleSmall, color = c.ink)
                    Slider((pet?.status?.batteryPct ?: 50).toFloat(), { demo.controls.setBattery(it.toInt()) }, valueRange = 1f..100f,
                        colors = SliderDefaults.colors(thumbColor = c.pinkDeep, activeTrackColor = c.pinkDeep))
                }
            }
            SectionLabel(stringResource(R.string.demo_pair_pet))
            ReoCard(Modifier.fillMaxWidth(), pad = 10.dp) {
                ToggleRow(Icons.Rounded.Bedtime, c.peach, stringResource(R.string.demo_pair_awake), stringResource(R.string.demo_pair_awake_sub), awake) { demo.controls.setPartnerAwake(it) }
            }
            Spacer(Modifier.height(10.dp))
            Text(stringResource(R.string.demo_make_send), style = MaterialTheme.typography.titleSmall, color = c.ink, modifier = Modifier.padding(start = 6.dp, bottom = 6.dp))
            FlowRowCompat(listOf("Miss you", "Wanna play?", "Good night", "Big hug!", "Ha ha ha")) { demo.controls.partnerSays(it) }
            Spacer(Modifier.height(8.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                GhostButton(stringResource(R.string.demo_a_face), Modifier.weight(1f), Icons.Rounded.EmojiEmotions, c.pinkDeep) { demo.controls.partnerSays(null, listOf(3, 9, 22, 24, 27, 28).random()) }
                GhostButton(stringResource(R.string.demo_win), Modifier.weight(1f), Icons.Rounded.EmojiEvents, c.gold) { demo.controls.winGame(true) }
            }
            Spacer(Modifier.height(24.dp))
        }
    }
}

@Composable
fun FlowRowCompat(items: List<String>, onClick: (String) -> Unit) {
    val c = Reo.c
    @OptIn(ExperimentalLayoutApi::class)
    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        items.forEach { t ->
            Text(t, style = MaterialTheme.typography.labelLarge, color = c.ink, modifier = Modifier.clip(CircleShape).background(c.card).pressable { onClick(t) }
                .padding(horizontal = 14.dp, vertical = 9.dp))
        }
    }
}
