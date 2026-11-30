package com.pocketreo.app.ui.screens

import androidx.compose.animation.*
import androidx.compose.animation.core.*
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.pocketreo.app.core.Profile
import com.pocketreo.app.core.Sound
import com.pocketreo.app.core.Haptic
import com.pocketreo.app.ui.LocalSfx
import com.pocketreo.app.ui.LocalVm
import com.pocketreo.app.ui.components.*
import com.pocketreo.app.ui.theme.Reo
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.sin

private data class Page(val title: String, val body: String)

private val pages = listOf(
    Page("Meet Reo", "A tiny pet that lives on your keys. It blinks, looks around, naps, and shows how it feels with 36 hand-drawn faces."),
    Page("Two pets, one bond", "Pair two Reos and they keep each other company: send messages, faces and hugs that arrive on your partner's keychain."),
    Page("Your pet, your phone", "Change faces, read and send messages, pick a power mode and install updates, all from Reo One."),
    Page("Made to last the day", "About 2 days in Normal, 3–4 in Battery saver and up to 10 in Deep saver. Reo naps between moments to save power."),
)

@Composable
fun OnboardingScreen(onDone: (demo: Boolean) -> Unit) {
    val c = Reo.c
    val vm = LocalVm.current
    val sfx = LocalSfx.current
    val pager = rememberPagerState { pages.size + 1 }
    val scope = rememberCoroutineScope()
    LaunchedEffect(pager.currentPage) { if (pager.currentPage > 0) sfx.play(Sound.Pop, 0.35f) }
    Box(Modifier.fillMaxSize()) {
        BlobBackground()
        Column(Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding()) {
            Row(Modifier.fillMaxWidth().padding(20.dp, 12.dp), verticalAlignment = Alignment.CenterVertically) {
                Text("Reo One", style = MaterialTheme.typography.titleLarge, color = c.pinkDeep, modifier = Modifier.weight(1f))
                AnimatedVisibility(pager.currentPage < pages.size) {
                    Text("Skip", style = MaterialTheme.typography.labelLarge, color = c.ink2, modifier = Modifier.clip(CircleShape)
                        .pressable { scope.launch { pager.animateScrollToPage(pages.size) } }.padding(12.dp, 6.dp))
                }
            }
            HorizontalPager(pager, Modifier.weight(1f)) { i ->
                if (i < pages.size) IntroPage(i, pages[i]) else SetupPage(onDone = { profile, demo -> vm.finishOnboarding(profile, demo); onDone(demo) })
            }
            AnimatedVisibility(pager.currentPage < pages.size, enter = fadeIn(), exit = fadeOut()) {
                Column(Modifier.padding(24.dp, 8.dp, 24.dp, 20.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        repeat(pages.size + 1) { k ->
                            val w by animateDpAsState(if (k == pager.currentPage) 26.dp else 8.dp, spring(0.6f, 400f), label = "dot")
                            Box(Modifier.height(8.dp).width(w).clip(CircleShape).background(if (k == pager.currentPage) c.pinkDeep else c.ink3.copy(alpha = 0.35f)))
                        }
                    }
                    Spacer(Modifier.height(18.dp))
                    BigButton(if (pager.currentPage == pages.size - 1) "Let's set up" else "Next", Modifier.fillMaxWidth(), Icons.Rounded.ArrowForward) {
                        scope.launch { pager.animateScrollToPage(pager.currentPage + 1) }
                    }
                }
            }
        }
    }
}

@Composable
private fun IntroPage(i: Int, p: Page) {
    val c = Reo.c
    val vm = LocalVm.current
    Column(Modifier.fillMaxSize().padding(horizontal = 26.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
        Box(Modifier.height(360.dp).fillMaxWidth(), contentAlignment = Alignment.Center) {
            when (i) {
                0 -> HeroCycle()
                1 -> HeroPair()
                2 -> HeroPhone()
                else -> HeroBattery()
            }
        }
        Spacer(Modifier.height(8.dp))
        Text(p.title, style = MaterialTheme.typography.displayMedium, color = c.ink, textAlign = TextAlign.Center)
        Spacer(Modifier.height(12.dp))
        Text(p.body, style = MaterialTheme.typography.bodyLarge, color = c.ink2, textAlign = TextAlign.Center)
    }
}

@Composable
private fun HeroCycle() {
    val vm = LocalVm.current
    val sfx = LocalSfx.current
    var face by remember { mutableIntStateOf(0) }
    LaunchedEffect(Unit) { val seq = listOf(0, 24, 3, 9, 29, 22, 2, 23); var k = 0; while (true) { delay(2200); k = (k + 1) % seq.size; face = seq[k] } }
    PetDevice(width = 250.dp, onPat = { FxBus.bursts.tryEmit(Burst(it, Fx.Hearts, 10)); sfx.both(Sound.PetPat, Haptic.Click) }) { o, t ->
        vm.atlas.compose(o, face, false, vm.atlas.poseAt(face, t, 0))
    }
}

@Composable
private fun HeroPair() {
    val vm = LocalVm.current
    val c = Reo.c
    val inf = rememberInfiniteTransition(label = "pair")
    val t by inf.animateFloat(0f, 1f, infiniteRepeatable(tween(2600, easing = LinearEasing)), label = "t")
    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        Row(horizontalArrangement = Arrangement.spacedBy(36.dp), verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.rotate(-6f)) { PetDevice(width = 140.dp, label = "REO") { o, now -> vm.atlas.compose(o, 3, false, vm.atlas.poseAt(3, now, 0)) } }
            Box(Modifier.rotate(6f)) { PetDevice(width = 140.dp, label = "MIRA") { o, now -> vm.atlas.compose(o, 22, true, vm.atlas.poseAt(22, now, 300)) } }
        }
        Canvas(Modifier.fillMaxWidth().height(200.dp)) {
            for (k in 0 until 3) {
                val p = ((t + k / 3f) % 1f)
                val x = size.width * (0.3f + 0.4f * p)
                val y = size.height * 0.42f - sin(p * Math.PI).toFloat() * 70f
                translateHeart(x, y, 18f + 6f * sin(p * Math.PI).toFloat(), c.pinkDeep.copy(alpha = sin(p * Math.PI).toFloat()))
            }
        }
    }
}

private fun androidx.compose.ui.graphics.drawscope.DrawScope.translateHeart(x: Float, y: Float, s: Float, col: Color) {
    drawContext.transform.translate(x, y); drawHeart(s, col); drawContext.transform.translate(-x, -y)
}

@Composable
private fun HeroPhone() {
    val vm = LocalVm.current
    val c = Reo.c
    val inf = rememberInfiniteTransition(label = "phone")
    val wob by inf.animateFloat(-1f, 1f, infiniteRepeatable(tween(2200, easing = FastOutSlowInEasing), RepeatMode.Reverse), label = "w")
    Box(contentAlignment = Alignment.Center) {
        Box(Modifier.size(190.dp, 330.dp).graphicsLayer { rotationZ = wob * 3f }.clip(RoundedCornerShape(34.dp)).background(c.plum).padding(9.dp)) {
            Column(Modifier.fillMaxSize().clip(RoundedCornerShape(27.dp)).background(c.bg).padding(12.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                Spacer(Modifier.height(16.dp))
                Box(Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(Color(0xFF0D0C10)).padding(8.dp)) { PetFace(vm.atlas, 9, false, Modifier.fillMaxWidth()) }
                Spacer(Modifier.height(10.dp))
                repeat(3) { k ->
                    Box(Modifier.padding(vertical = 4.dp).fillMaxWidth(if (k == 1) 0.7f else 0.9f).height(22.dp).clip(RoundedCornerShape(10.dp))
                        .background(if (k == 1) c.pinkDeep.copy(alpha = 0.85f) else c.card))
                }
                Spacer(Modifier.height(6.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) { repeat(3) { Box(Modifier.size(42.dp).clip(RoundedCornerShape(12.dp)).background(listOf(c.mint, c.peach, c.sky)[it].copy(alpha = 0.3f))) } }
            }
        }
        Box(Modifier.offset(118.dp, 90.dp).graphicsLayer { rotationZ = 10f + wob * 4f }) {
            PetDevice(width = 112.dp, float = true) { o, t -> vm.atlas.compose(o, 9, false, vm.atlas.poseAt(9, t, 0)) }
        }
    }
}

@Composable
private fun HeroBattery() {
    val c = Reo.c
    val screens = com.pocketreo.app.ui.LocalScreens.current
    val inf = rememberInfiniteTransition(label = "bat")
    val fill by inf.animateFloat(0.15f, 1f, infiniteRepeatable(tween(3200, easing = FastOutSlowInEasing), RepeatMode.Reverse), label = "f")
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        PetDevice(width = 200.dp, charging = true) { o, t -> screens.chargeScreen(o, (fill * 100).toInt(), fill > 0.98f, t) }
        Spacer(Modifier.height(14.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Chip("2 days", c.pinkDeep, icon = Icons.Rounded.Bolt)
            Chip("3.7 days", c.peach, icon = Icons.Rounded.Eco)
            Chip("11 days", c.mint, icon = Icons.Rounded.Bedtime)
        }
    }
}

@Composable
private fun SetupPage(onDone: (Profile, Boolean) -> Unit) {
    val c = Reo.c
    var pet by remember { mutableStateOf("Reo") }
    var partner by remember { mutableStateOf("") }
    var owner by remember { mutableStateOf("") }
    Column(Modifier.fillMaxSize().padding(horizontal = 24.dp).imePadding(), verticalArrangement = Arrangement.Center) {
        Text("Let's get to know you", style = MaterialTheme.typography.headlineLarge, color = c.ink)
        Spacer(Modifier.height(6.dp))
        Text("Names stay on this phone. They make the app feel like yours.", style = MaterialTheme.typography.bodyMedium, color = c.ink2)
        Spacer(Modifier.height(20.dp))
        Field("Your name", owner, "e.g. Aravind", Icons.Rounded.Person) { owner = it }
        Field("Your pet's name", pet, "Reo", Icons.Rounded.Pets) { pet = it }
        Field("Who is your pair?", partner, "e.g. Mira (optional)", Icons.Rounded.Favorite) { partner = it }
        Spacer(Modifier.height(22.dp))
        BigButton("Connect my Pocket Reo", Modifier.fillMaxWidth(), Icons.Rounded.Bluetooth) {
            onDone(Profile(pet.ifBlank { "Reo" }, partner.ifBlank { "Your pair" }, owner.trim()), false)
        }
        Spacer(Modifier.height(12.dp))
        GhostButton("Try the demo pet first", Modifier.fillMaxWidth(), Icons.Rounded.AutoAwesome, c.pinkDeep) {
            onDone(Profile(pet.ifBlank { "Reo" }, partner.ifBlank { "Mira" }, owner.trim()), true)
        }
        Spacer(Modifier.height(10.dp))
        Text("No pet yet? The demo pet runs the same software as a real Pocket Reo, so everything works the same way.",
            style = MaterialTheme.typography.bodySmall, color = c.ink3, textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth())
    }
}

@Composable
fun Field(label: String, value: String, hint: String, icon: androidx.compose.ui.graphics.vector.ImageVector, max: Int = 16, onChange: (String) -> Unit) {
    val c = Reo.c
    OutlinedTextField(value, { onChange(it.take(max)) }, Modifier.fillMaxWidth().padding(vertical = 6.dp), label = { Text(label) },
        placeholder = { Text(hint, color = c.ink3) }, leadingIcon = { Icon(icon, null, tint = c.pinkDeep) }, singleLine = true,
        shape = RoundedCornerShape(18.dp), keyboardOptions = KeyboardOptions(KeyboardCapitalization.Words, imeAction = ImeAction.Next),
        colors = OutlinedTextFieldDefaults.colors(focusedBorderColor = c.pinkDeep, unfocusedBorderColor = c.line, focusedContainerColor = c.card,
            unfocusedContainerColor = c.card, focusedLabelColor = c.pinkDeep, cursorColor = c.pinkDeep))
}
