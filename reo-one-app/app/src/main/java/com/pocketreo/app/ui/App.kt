package com.pocketreo.app.ui

import android.os.Bundle
import androidx.appcompat.app.AppCompatActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.animation.*
import androidx.compose.animation.core.*
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.dp
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.layout.onGloballyPositioned
import com.pocketreo.app.R
import androidx.core.splashscreen.SplashScreen.Companion.installSplashScreen
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavHostController
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import com.pocketreo.app.core.*
import com.pocketreo.app.face.PetScreens
import com.pocketreo.app.ui.components.*
import com.pocketreo.app.ui.screens.*
import com.pocketreo.app.ui.theme.Reo
import com.pocketreo.app.ui.theme.ReoTheme
import kotlinx.coroutines.delay

val LocalSfx = staticCompositionLocalOf<Sfx> { error("no sfx") }
val LocalVm = staticCompositionLocalOf<ReoViewModel> { error("no vm") }
val LocalScreens = staticCompositionLocalOf<PetScreens> { error("no screens") }

class MainActivity : AppCompatActivity() {
    private val vm: ReoViewModel by viewModels()
    override fun onNewIntent(intent: android.content.Intent) {
        super.onNewIntent(intent)
        if (intent.getStringExtra("tab") == "chat") vm.openChat.value = true
        if (intent.getStringExtra("tab") == "find") vm.navigateTo.value = Routes.FIND
    }
    override fun onCreate(savedInstanceState: Bundle?) {
        installSplashScreen()
        super.onCreate(savedInstanceState)
        enableEdgeToEdge(SystemBarStyle.auto(android.graphics.Color.TRANSPARENT, android.graphics.Color.TRANSPARENT))
        val screens = PetScreens(vm.atlas, vm.fonts)
        if (intent?.getStringExtra("tab") == "chat") vm.openChat.value = true
        if (intent?.getStringExtra("tab") == "find") vm.navigateTo.value = Routes.FIND
        setContent {
            val dark by vm.darkMode.collectAsStateWithLifecycle()
            val tint by vm.panelTint.collectAsStateWithLifecycle()
            val petColor by vm.petColor.collectAsStateWithLifecycle()
            val matchPhone by vm.matchPhone.collectAsStateWithLifecycle()
            val (shellSeed, accentSeed) = seeds(petColor, matchPhone)
            ReoTheme(dark, shellSeed, accentSeed) {
                CompositionLocalProvider(LocalSfx provides vm.sfx, LocalVm provides vm, LocalScreens provides screens, LocalPanelTint provides tint,
                    com.pocketreo.app.ui.components.LocalPetColor provides petColor) {
                    Root(vm)
                }
            }
        }
    }
}

/** Shell and accent seeds: the pet's colour, or the phone's wallpaper colours (Android 12+) when "match my phone" is on. */
@Composable
fun seeds(p: PetColor, matchPhone: Boolean): Pair<Color, Color> {
    if (matchPhone && android.os.Build.VERSION.SDK_INT >= 31) {
        val ctx = androidx.compose.ui.platform.LocalContext.current
        val scheme = androidx.compose.material3.dynamicLightColorScheme(ctx)
        return androidx.compose.ui.graphics.lerp(scheme.primary, Color.White, 0.55f) to scheme.primary
    }
    return Color(p.shell) to Color(p.accent)
}

object Routes {
    const val ONBOARD = "onboard"; const val MAIN = "main"; const val CONNECT = "connect"; const val POWER = "power"
    const val UPDATE = "update"; const val DEV = "dev"; const val ABOUT = "about"; const val HELP = "help"; const val LOG = "log"
    const val NFC = "nfc"; const val LANG = "lang"; const val FIND = "find"
}

@Composable
fun Root(vm: ReoViewModel) {
    val c = Reo.c
    val onboarded by vm.onboarded.collectAsStateWithLifecycle()
    val nav = rememberNavController()
    val go by vm.navigateTo.collectAsStateWithLifecycle()
    LaunchedEffect(go) { go?.let { r -> vm.navigateTo.value = null; runCatching { nav.navigate(r) } } }
    Box(Modifier.fillMaxSize().background(c.bg)) {
        NavHost(nav, if (onboarded) Routes.MAIN else Routes.ONBOARD,
            enterTransition = { slideInHorizontally(tween(380, easing = FastOutSlowInEasing)) { it / 3 } + fadeIn(tween(300)) },
            exitTransition = { slideOutHorizontally(tween(380)) { -it / 6 } + fadeOut(tween(220)) },
            popEnterTransition = { slideInHorizontally(tween(380)) { -it / 6 } + fadeIn(tween(300)) },
            popExitTransition = { slideOutHorizontally(tween(380, easing = FastOutSlowInEasing)) { it / 3 } + fadeOut(tween(220)) },
        ) {
            composable(Routes.ONBOARD) { OnboardingScreen(onDone = { demo ->
                if (demo) nav.navigate(Routes.MAIN) { popUpTo(Routes.ONBOARD) { inclusive = true } }
                else nav.navigate(Routes.CONNECT) { popUpTo(Routes.ONBOARD) { inclusive = true } }
            }) }
            composable(Routes.MAIN) { MainScreen(nav) }
            composable(Routes.CONNECT) { ConnectScreen(onBack = { if (!nav.popBackStack()) nav.navigate(Routes.MAIN) }, onConnected = {
                nav.navigate(Routes.MAIN) { popUpTo(0) }
            }) }
            composable(Routes.POWER) { PowerScreen { nav.popBackStack() } }
            composable(Routes.UPDATE) { UpdateScreen { nav.popBackStack() } }
            composable(Routes.DEV) { DeveloperScreen(onBack = { nav.popBackStack() }, onLog = { nav.navigate(Routes.LOG) }) }
            composable(Routes.ABOUT) { AboutScreen { nav.popBackStack() } }
            composable(Routes.HELP) { HelpScreen { nav.popBackStack() } }
            composable(Routes.LOG) { LogScreen { nav.popBackStack() } }
            composable(Routes.NFC) { NfcScreen { nav.popBackStack() } }
            composable(Routes.LANG) { LanguageScreen { nav.popBackStack() } }
            composable(Routes.FIND) { FindScreen { nav.popBackStack() } }
        }
        ParticleLayer()
        NoticeBanner(vm)
    }
}

enum class Tab(val label: Int, val icon: ImageVector) { Home(R.string.tab_home, Icons.Rounded.Home), Chat(R.string.tab_chat, Icons.Rounded.ChatBubble),
    Faces(R.string.tab_faces, Icons.Rounded.EmojiEmotions), Pet(R.string.tab_my_reo, Icons.Rounded.Pets) }

@Composable
fun MainScreen(nav: NavHostController) {
    val vm = LocalVm.current
    var tab by rememberSaveable { mutableStateOf(Tab.Home) }
    val chat by vm.chat.collectAsStateWithLifecycle()
    val unread = chat.count { !it.sent && !it.read }
    val openChat by vm.openChat.collectAsStateWithLifecycle()
    LaunchedEffect(openChat) { if (openChat) { tab = Tab.Chat; vm.openChat.value = false } }
    val notifPerm = androidx.activity.compose.rememberLauncherForActivityResult(androidx.activity.result.contract.ActivityResultContracts.RequestPermission()) { }
    val ctx = androidx.compose.ui.platform.LocalContext.current
    LaunchedEffect(Unit) {
        if (android.os.Build.VERSION.SDK_INT >= 33 && androidx.core.content.ContextCompat.checkSelfPermission(ctx, android.Manifest.permission.POST_NOTIFICATIONS) !=
            android.content.pm.PackageManager.PERMISSION_GRANTED) { delay(2500); notifPerm.launch(android.Manifest.permission.POST_NOTIFICATIONS) }
    }
    Box(Modifier.fillMaxSize()) {
        BlobBackground()
        AnimatedContent(tab, transitionSpec = {
            (fadeIn(tween(260)) + scaleIn(tween(320), initialScale = 0.97f)) togetherWith fadeOut(tween(160))
        }, label = "tab") { t ->
            when (t) {
                Tab.Home -> HomeScreen(nav, onTab = { tab = it })
                Tab.Chat -> ChatScreen()
                Tab.Faces -> FacesScreen()
                Tab.Pet -> PetSettingsScreen(nav)
            }
        }
        MessagePopup(tab != Tab.Chat) { tab = Tab.Chat }
        @OptIn(ExperimentalLayoutApi::class) val ime = WindowInsets.isImeVisible
        AnimatedVisibility(!ime, Modifier.align(Alignment.BottomCenter), enter = slideInVertically { it } + fadeIn(), exit = slideOutVertically { it } + fadeOut()) {
            BottomBar(tab, unread, Modifier) { tab = it }
        }
    }
}

/** Tab bar with a liquid pill that slides and stretches between tabs; the chosen icon hops. */
@Composable
private fun BottomBar(current: Tab, unread: Int, modifier: Modifier, onTab: (Tab) -> Unit) {
    val c = Reo.c
    val sfx = LocalSfx.current
    val density = LocalDensity.current
    var barW by remember { mutableIntStateOf(0) }
    val n = Tab.entries.size
    val idx = current.ordinal.toFloat()
    val lead by animateFloatAsState(idx, spring(0.62f, 380f), label = "lead")
    val trail by animateFloatAsState(idx, spring(0.85f, 180f), label = "trail")   // lags behind: the pill stretches while moving
    Box(modifier.navigationBarsPadding().padding(horizontal = 16.dp, vertical = 10.dp).fillMaxWidth().height(70.dp)
        .shadow(18.dp, RoundedCornerShape(30.dp), spotColor = c.pink.copy(alpha = 0.35f)).clip(RoundedCornerShape(30.dp)).background(c.card)
        .onGloballyPositioned { barW = it.size.width }) {
        if (barW > 0) {
            val inner = barW - with(density) { 16.dp.toPx() }
            val slot = inner / n
            val left = minOf(lead, trail) * slot; val right = (maxOf(lead, trail) + 1) * slot
            val startPx = left   // offset {} is mirrored by Compose in right-to-left layouts, so no manual flip
            Box(Modifier.padding(start = 8.dp).offset { androidx.compose.ui.unit.IntOffset((startPx + with(density) { 4.dp.toPx() }).toInt(), with(density) { 11.dp.toPx() }.toInt()) }
                .size(with(density) { (right - left - 8.dp.toPx()).toDp() }, 48.dp).clip(RoundedCornerShape(20.dp))
                .background(androidx.compose.ui.graphics.Brush.horizontalGradient(listOf(c.pink, c.pinkDeep))))
        }
        Row(Modifier.fillMaxSize().padding(horizontal = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            Tab.entries.forEach { t ->
                val sel = t == current
                val hop = remember { Animatable(0f) }
                LaunchedEffect(sel) { if (sel) { hop.animateTo(-6f, tween(110)); hop.animateTo(0f, spring(0.35f, 500f)) } }
                val tint by animateColorAsState(if (sel) Color.White else c.ink3, tween(200), label = "tint")
                val label = stringResource(t.label)
                Column(Modifier.weight(1f).height(56.dp).clip(RoundedCornerShape(20.dp))
                    .pressable(sound = null, haptic = Haptic.Tick) { if (t != current) sfx.play(Sound.Tick, 0.5f); onTab(t) },
                    horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
                    Box(Modifier.offset(y = hop.value.dp)) {
                        Icon(t.icon, label, tint = tint, modifier = Modifier.size(24.dp))
                        if (t == Tab.Chat && unread > 0) Box(Modifier.align(Alignment.TopEnd).offset(7.dp, (-5).dp).size(17.dp).clip(CircleShape).background(c.danger),
                            contentAlignment = Alignment.Center) { Text("$unread", color = Color.White, style = MaterialTheme.typography.labelSmall) }
                    }
                    AnimatedVisibility(sel, enter = fadeIn() + expandVertically(), exit = fadeOut() + shrinkVertically()) {
                        Text(label, color = Color.White, style = MaterialTheme.typography.labelSmall, maxLines = 1,
                            overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis)
                    }
                }
            }
        }
    }
}

/** Slide-down banner for notices from the pet (errors, results). */
@Composable
private fun NoticeBanner(vm: ReoViewModel) {
    val c = Reo.c
    val n by vm.notice.collectAsStateWithLifecycle()
    var shown by remember { mutableStateOf<PetEvent.Notice?>(null) }
    LaunchedEffect(n) { if (n != null) { shown = n; delay(3200); shown = null; vm.notice.value = null } }
    Box(Modifier.fillMaxWidth().statusBarsPadding().padding(12.dp), contentAlignment = Alignment.TopCenter) {
        AnimatedVisibility(shown != null, enter = slideInVertically(spring(0.6f, 500f)) { -it * 2 } + fadeIn(), exit = slideOutVertically { -it * 2 } + fadeOut()) {
            val s = shown
            Row(Modifier.shadow(16.dp, RoundedCornerShape(22.dp)).clip(RoundedCornerShape(22.dp)).background(if (s?.bad == true) c.danger else c.plum)
                .padding(horizontal = 18.dp, vertical = 14.dp), verticalAlignment = Alignment.CenterVertically) {
                Icon(if (s?.bad == true) Icons.Rounded.ErrorOutline else Icons.Rounded.CheckCircle, null, tint = Color.White)
                Spacer(Modifier.width(10.dp))
                Text(if (s != null) stringResource(s.res) else "", color = if (c.dark && s?.bad != true) c.bg else Color.White, style = MaterialTheme.typography.bodyMedium)
            }
        }
    }
}

/** A message from your pair while you're on another tab: slides in from the top with the pet's own screen. */
@Composable
private fun BoxScope.MessagePopup(enabled: Boolean, onOpen: () -> Unit) {
    val c = Reo.c
    val vm = LocalVm.current
    val screens = LocalScreens.current
    val m by vm.incoming.collectAsStateWithLifecycle()
    val profile by vm.profile.collectAsStateWithLifecycle()
    var shown by remember { mutableStateOf<ChatMessage?>(null) }
    LaunchedEffect(m) { if (m != null && enabled) { shown = m; delay(4500); shown = null }; vm.incoming.value = null }
    AnimatedVisibility(shown != null, Modifier.align(Alignment.TopCenter).statusBarsPadding().padding(12.dp),
        enter = slideInVertically(spring(0.55f, 420f)) { -it * 2 } + fadeIn(), exit = slideOutVertically { -it * 2 } + fadeOut()) {
        val s = shown ?: return@AnimatedVisibility
        val epoch = remember(s.id) { System.currentTimeMillis() }
        Row(Modifier.fillMaxWidth().shadow(20.dp, RoundedCornerShape(26.dp), spotColor = c.pink).clip(RoundedCornerShape(26.dp)).background(c.card)
            .pressable(sound = Sound.Pop) { shown = null; onOpen() }.padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.width(120.dp).clip(RoundedCornerShape(14.dp)).background(Color(0xFF0D0C10)).padding(6.dp)) {
                OledView(Modifier.fillMaxWidth(), glow = false) { o, t ->
                    if (s.isFace) vm.atlas.compose(o, s.face, true, vm.atlas.poseAt(s.face, t, epoch), false)
                    else screens.messageView(o, s.text, java.text.SimpleDateFormat("HH:mm", java.util.Locale.US).format(java.util.Date(s.time)), profile.partnerName.take(8))
                }
            }
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text(profile.partnerName, style = MaterialTheme.typography.titleMedium, color = c.ink)
                Text(if (s.isFace) stringResource(R.string.popup_sent_face, vm.faceName(s.face)) else s.text, style = if (s.isFace) MaterialTheme.typography.bodyMedium else MaterialTheme.typography.bodyMedium.copy(textDirection = androidx.compose.ui.text.style.TextDirection.Ltr), color = c.ink2, maxLines = 2)
                Text(stringResource(R.string.popup_tap_reply), style = MaterialTheme.typography.labelSmall, color = c.pinkDeep)
            }
        }
    }
}
