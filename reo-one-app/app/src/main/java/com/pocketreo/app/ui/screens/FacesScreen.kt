package com.pocketreo.app.ui.screens

import androidx.compose.animation.*
import androidx.compose.animation.core.*
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.pocketreo.app.core.Haptic
import com.pocketreo.app.core.Sound
import com.pocketreo.app.ui.LocalSfx
import com.pocketreo.app.ui.LocalVm
import com.pocketreo.app.ui.components.*
import com.pocketreo.app.ui.theme.Reo

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun FacesScreen() {
    val c = Reo.c
    val vm = LocalVm.current
    val sfx = LocalSfx.current
    val pet by vm.pet.collectAsStateWithLifecycle()
    val profile by vm.profile.collectAsStateWithLifecycle()
    val current = pet?.settings?.face ?: 0
    val girl = pet?.settings?.girl ?: false
    var group by remember { mutableStateOf("All") }
    var open by remember { mutableStateOf<Int?>(null) }
    var heroPos by remember { mutableStateOf(Offset.Zero) }

    LazyVerticalGrid(GridCells.Fixed(3), Modifier.fillMaxSize().statusBarsPadding(), contentPadding = PaddingValues(16.dp, 8.dp, 16.dp, 120.dp),
        horizontalArrangement = Arrangement.spacedBy(10.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        item(span = { GridItemSpan(3) }) {
            Column {
                Text("Faces", style = MaterialTheme.typography.headlineLarge, color = c.ink, modifier = Modifier.padding(top = 8.dp))
                Text("36 moods, drawn for a 128 × 64 screen. Pick one and your pet wears it.", style = MaterialTheme.typography.bodyMedium, color = c.ink2)
                Spacer(Modifier.height(14.dp))
                // hero: what your pet wears now
                ReoCard(Modifier.fillMaxWidth().onPos { heroPos = it }) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Box(Modifier.weight(1.15f).clip(RoundedCornerShape(16.dp)).background(Color(0xFF0D0C10)).padding(8.dp)) {
                            AnimatedContent(current, transitionSpec = { (scaleIn(spring(0.5f, 300f), 0.8f) + fadeIn()) togetherWith fadeOut() }, label = "face") { f ->
                                PetFace(vm.atlas, f, girl, Modifier.fillMaxWidth())
                            }
                        }
                        Spacer(Modifier.width(14.dp))
                        Column(Modifier.weight(1f)) {
                            Text("Wearing now", style = MaterialTheme.typography.labelMedium, color = c.ink3)
                            Text(vm.atlas.faces.getOrNull(current)?.name ?: "", style = MaterialTheme.typography.titleLarge, color = c.ink)
                            Spacer(Modifier.height(10.dp))
                            Row(Modifier.clip(CircleShape).background(c.ink.copy(alpha = 0.06f)).padding(3.dp)) {
                                listOf(false to "Boy", true to "Girl").forEach { (g, l) ->
                                    val sel = g == girl
                                    Text(l, style = MaterialTheme.typography.labelLarge, color = if (sel) Color.White else c.ink2,
                                        modifier = Modifier.clip(CircleShape).background(if (sel) c.pinkDeep else Color.Transparent)
                                            .pressable(sound = Sound.Toggle) { vm.setGirl(g) }.padding(horizontal = 14.dp, vertical = 7.dp))
                                }
                            }
                        }
                    }
                }
                Spacer(Modifier.height(12.dp))
                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(faceGroups.keys.toList()) { g ->
                        val sel = g == group
                        Text(g, style = MaterialTheme.typography.labelLarge, color = if (sel) Color.White else c.ink,
                            modifier = Modifier.clip(CircleShape).background(if (sel) c.plum else c.card).pressable { group = g }.padding(horizontal = 16.dp, vertical = 9.dp))
                    }
                }
                Spacer(Modifier.height(4.dp))
            }
        }
        items(faceGroups[group]!!, key = { it }) { i ->
            val f = vm.atlas.faces[i]
            val sel = i == current
            Column(Modifier.animateItem().clip(RoundedCornerShape(20.dp)).background(c.card)
                .border(if (sel) 2.5.dp else 0.dp, if (sel) c.pinkDeep else Color.Transparent, RoundedCornerShape(20.dp))
                .pressable { open = i }.padding(8.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                Box(Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(Color(0xFF0D0C10)).padding(4.dp)) {
                    PetFace(vm.atlas, i, girl, Modifier.fillMaxWidth(), extras = false, glow = false, fps = 12)
                }
                Text(f.name, style = MaterialTheme.typography.labelMedium, color = if (sel) c.pinkDeep else c.ink, modifier = Modifier.padding(top = 6.dp), maxLines = 1)
            }
        }
    }

    open?.let { i ->
        ModalBottomSheet(onDismissRequest = { open = null }, containerColor = c.bg, dragHandle = { BottomSheetDefaults.DragHandle(color = c.ink3) }) {
            Column(Modifier.fillMaxWidth().padding(horizontal = 22.dp).navigationBarsPadding(), horizontalAlignment = Alignment.CenterHorizontally) {
                PetDevice(width = 250.dp, label = profile.petName.uppercase().take(8)) { o, t -> vm.atlas.compose(o, i, girl, vm.atlas.poseAt(i, t, 0)) }
                Text(vm.atlas.faces[i].name, style = MaterialTheme.typography.headlineMedium, color = c.ink)
                Spacer(Modifier.height(16.dp))
                BigButton("Wear this face", Modifier.fillMaxWidth(), Icons.Rounded.AutoAwesome, sound = Sound.Sparkle) {
                    vm.setFace(i); sfx.buzz(Haptic.Success); FxBus.bursts.tryEmit(Burst(heroPos, Fx.Sparkles, 22)); open = null
                }
                Spacer(Modifier.height(10.dp))
                GhostButton("Send to ${profile.partnerName}", Modifier.fillMaxWidth(), Icons.Rounded.Send, c.pinkDeep) {
                    vm.sendFace(i); open = null
                }
                Spacer(Modifier.height(20.dp))
            }
        }
    }
}
