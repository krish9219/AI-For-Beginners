package com.pocketreo.app.ui.screens

import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.res.pluralStringResource
import com.pocketreo.app.R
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

private data class Page(val title: Int, val body: Int)

private val pages = listOf(
    Page(R.string.onb_title_1, R.string.onb_body_1), Page(R.string.onb_title_2, R.string.onb_body_2),
    Page(R.string.onb_title_3, R.string.onb_body_3), Page(R.string.onb_title_4, R.string.onb_body_4),
)

@Composable
fun OnboardingScreen(onDone: (demo: Boolean) -> Unit) {
    val c = Reo.c
    val vm = LocalVm.current
    val sfx = LocalSfx.current
    val pager = rememberPagerState { pages.size + 1 }
    val scope = rememberCoroutineScope()
    LaunchedEffect(pager.currentPage) { if (pager.currentPage > 0) sfx.play(Sound.Swipe, 0.5f) }
    var langOpen by remember { mutableStateOf(false) }
    Box(Modifier.fillMaxSize()) {
        BlobBackground()
        Column(Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding()) {
            Row(Modifier.fillMaxWidth().padding(20.dp, 12.dp), verticalAlignment = Alignment.CenterVertically) {
                Text("Reo One", style = MaterialTheme.typography.titleLarge, color = c.pinkDeep, modifier = Modifier.weight(1f))
                Row(Modifier.clip(CircleShape).background(c.card).pressable { langOpen = true }.padding(horizontal = 12.dp, vertical = 7.dp),
                    verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Rounded.Translate, stringResource(R.string.language), tint = c.pinkDeep, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text((com.pocketreo.app.core.Lang.current() ?: com.pocketreo.app.core.Lang.entries.firstOrNull {
                        it.tag == androidx.compose.ui.platform.LocalConfiguration.current.locales[0].language } ?: com.pocketreo.app.core.Lang.English).native,
                        style = MaterialTheme.typography.labelLarge, color = c.ink)
                }
                AnimatedVisibility(pager.currentPage < pages.size) {
                    Text(stringResource(R.string.skip), style = MaterialTheme.typography.labelLarge, color = c.ink2, modifier = Modifier.clip(CircleShape)
                        .pressable { scope.launch { pager.animateScrollToPage(pages.size) } }.padding(12.dp, 6.dp))
                }
            }
            HorizontalPager(pager, Modifier.weight(1f)) { i ->
                if (i < pages.size) IntroPage(i, pages[i]) else SetupPage(onDone = { profile, demo -> vm.finishOnboarding(profile, demo); onDone(demo) })
            }
            if (langOpen) LanguagePickerDialog { langOpen = false }
            AnimatedVisibility(pager.currentPage < pages.size, enter = fadeIn(), exit = fadeOut()) {
                Column(Modifier.padding(24.dp, 8.dp, 24.dp, 20.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        repeat(pages.size + 1) { k ->
                            val w by animateDpAsState(if (k == pager.currentPage) 26.dp else 8.dp, spring(0.6f, 400f), label = "dot")
                            Box(Modifier.height(8.dp).width(w).clip(CircleShape).background(if (k == pager.currentPage) c.pinkDeep else c.ink3.copy(alpha = 0.35f)))
                        }
                    }
                    Spacer(Modifier.height(18.dp))
                    BigButton(stringResource(if (pager.currentPage == pages.size - 1) R.string.onb_lets_set_up else R.string.next), Modifier.fillMaxWidth(), Icons.Rounded.ArrowForward) {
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
        Text(stringResource(p.title), style = MaterialTheme.typography.displayMedium, color = c.ink, textAlign = TextAlign.Center)
        Spacer(Modifier.height(12.dp))
        Text(stringResource(p.body), style = MaterialTheme.typography.bodyLarge, color = c.ink2, textAlign = TextAlign.Center)
    }
}

@Composable
private fun HeroCycle() {
    val vm = LocalVm.current
    val sfx = LocalSfx.current
    var face by remember { mutableIntStateOf(0) }
    LaunchedEffect(Unit) { val seq = listOf(0, 24, 3, 9, 29, 22, 2, 23); var k = 0; while (true) { delay(2200); k = (k + 1) % seq.size; face = seq[k] } }
    PetDevice(width = PetSize.Hero, onPat = { FxBus.bursts.tryEmit(Burst(it, Fx.Hearts, 10)); sfx.pat() }) { o, t ->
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
            Box(Modifier.rotate(-6f)) { PetDevice(width = PetSize.Small, label = "REO") { o, now -> vm.atlas.compose(o, 3, false, vm.atlas.poseAt(3, now, 0)) } }
            Box(Modifier.rotate(6f)) { PetDevice(width = PetSize.Small, label = "MIRA") { o, now -> vm.atlas.compose(o, 22, true, vm.atlas.poseAt(22, now, 300)) } }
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
            PetDevice(width = PetSize.Small, float = true) { o, t -> vm.atlas.compose(o, 9, false, vm.atlas.poseAt(9, t, 0)) }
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
        PetDevice(width = PetSize.Hero, charging = true) { o, t -> screens.chargeScreen(o, (fill * 100).toInt(), fill > 0.98f, t) }
        Spacer(Modifier.height(14.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Chip(stringResource(R.string.days_value, "2"), c.pinkDeep, icon = Icons.Rounded.Bolt)
            Chip(stringResource(R.string.days_value, "3.7"), c.peach, icon = Icons.Rounded.Eco)
            Chip(stringResource(R.string.days_value, "11"), c.mint, icon = Icons.Rounded.Bedtime)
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
        Text(stringResource(R.string.setup_title), style = MaterialTheme.typography.headlineLarge, color = c.ink)
        Spacer(Modifier.height(6.dp))
        Text(stringResource(R.string.setup_sub), style = MaterialTheme.typography.bodyMedium, color = c.ink2)
        Spacer(Modifier.height(20.dp))
        Field(stringResource(R.string.field_your_name), owner, stringResource(R.string.hint_your_name), Icons.Rounded.Person) { owner = it }
        Field(stringResource(R.string.field_pet_name), pet, "Reo", Icons.Rounded.Pets) { pet = it }
        Field(stringResource(R.string.field_pair_name), partner, stringResource(R.string.hint_pair_name), Icons.Rounded.Favorite) { partner = it }
        Spacer(Modifier.height(10.dp))
        Text(stringResource(R.string.setup_colour), style = MaterialTheme.typography.titleSmall, color = c.ink)
        Spacer(Modifier.height(8.dp))
        val vm = LocalVm.current
        val petColor by vm.petColor.collectAsStateWithLifecycle()
        PetColorSwatches(petColor) { vm.setPetColor(it) }
        val defaultPair = stringResource(R.string.default_pair_name)
        Spacer(Modifier.height(22.dp))
        BigButton(stringResource(R.string.btn_connect_my_pet), Modifier.fillMaxWidth(), Icons.Rounded.Bluetooth) {
            onDone(Profile(pet.ifBlank { "Reo" }, partner.ifBlank { defaultPair }, owner.trim()), false)
        }
        Spacer(Modifier.height(12.dp))
        GhostButton(stringResource(R.string.btn_try_demo), Modifier.fillMaxWidth(), Icons.Rounded.AutoAwesome, c.pinkDeep) {
            onDone(Profile(pet.ifBlank { "Reo" }, partner.ifBlank { "Mira" }, owner.trim()), true)
        }
        Spacer(Modifier.height(10.dp))
        Text(stringResource(R.string.setup_demo_note),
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
