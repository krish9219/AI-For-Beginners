package com.pocketreo.app.ui.screens

import android.app.Activity
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Intent
import android.net.Uri
import android.nfc.NfcAdapter
import android.provider.Settings
import androidx.compose.animation.*
import androidx.compose.animation.core.*
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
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
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.pocketreo.app.R
import com.pocketreo.app.core.*
import com.pocketreo.app.core.ReoViewModel.NfcUi
import com.pocketreo.app.core.nfc.LinkKind
import com.pocketreo.app.core.nfc.LinkResult
import com.pocketreo.app.core.nfc.NfcLinks
import com.pocketreo.app.core.nfc.StickerKey
import com.pocketreo.app.ui.LocalSfx
import com.pocketreo.app.ui.LocalVm
import com.pocketreo.app.ui.components.*
import com.pocketreo.app.ui.theme.Reo
import kotlinx.coroutines.delay

private data class KindUi(val kind: LinkKind, val label: Int, val icon: ImageVector, val field: Int, val hint: Int?, val keyboard: KeyboardType)

private val kinds = listOf(
    KindUi(LinkKind.Website, R.string.nk_website, Icons.Rounded.Language, R.string.nf_website, null, KeyboardType.Uri),
    KindUi(LinkKind.Instagram, R.string.nk_instagram, Icons.Rounded.PhotoCamera, R.string.nf_username, null, KeyboardType.Text),
    KindUi(LinkKind.YouTube, R.string.nk_youtube, Icons.Rounded.PlayCircle, R.string.nf_username, null, KeyboardType.Text),
    KindUi(LinkKind.X, R.string.nk_x, Icons.Rounded.AlternateEmail, R.string.nf_username, null, KeyboardType.Text),
    KindUi(LinkKind.LinkedIn, R.string.nk_linkedin, Icons.Rounded.Work, R.string.nf_username, null, KeyboardType.Text),
    KindUi(LinkKind.Snapchat, R.string.nk_snapchat, Icons.Rounded.CameraAlt, R.string.nf_username, null, KeyboardType.Text),
    KindUi(LinkKind.WhatsApp, R.string.nk_whatsapp, Icons.Rounded.Chat, R.string.nf_phone, R.string.nh_phone, KeyboardType.Phone),
    KindUi(LinkKind.Phone, R.string.nk_phone, Icons.Rounded.Call, R.string.nf_phone, R.string.nh_phone, KeyboardType.Phone),
    KindUi(LinkKind.Upi, R.string.nk_upi, Icons.Rounded.CurrencyRupee, R.string.nf_upi, R.string.nh_upi, KeyboardType.Email),
)

private fun reasonRes(r: LinkResult.Reason) = when (r) {
    LinkResult.Reason.Empty -> R.string.nb_empty; LinkResult.Reason.BadUrl -> R.string.nb_url; LinkResult.Reason.BadUsername -> R.string.nb_user
    LinkResult.Reason.BadPhone -> R.string.nb_phone; LinkResult.Reason.BadUpi -> R.string.nb_upi; LinkResult.Reason.TooLong -> R.string.nb_long
}

@Composable
fun NfcScreen(onBack: () -> Unit) {
    val c = Reo.c
    val vm = LocalVm.current
    val sfx = LocalSfx.current
    val ctx = LocalContext.current
    val adapter = remember { NfcAdapter.getDefaultAdapter(ctx) }
    val state by vm.nfc.collectAsStateWithLifecycle()
    val now by vm.stickerNow.collectAsStateWithLifecycle()
    var kind by remember { mutableStateOf(kinds[1]) }
    var input by remember { mutableStateOf("") }
    var extra by remember { mutableStateOf("") }
    var touched by remember { mutableStateOf(false) }
    var keyDialog by remember { mutableStateOf(false) }
    val result = NfcLinks.build(kind.kind, input, extra)
    var nfcOn by remember { mutableStateOf(adapter?.isEnabled == true) }

    // Reader mode: while this screen is open, any tap is handled here (write when waiting, otherwise read what's on the sticker).
    DisposableEffect(adapter) {
        val act = ctx as? Activity
        if (adapter != null && act != null) runCatching {
            adapter.enableReaderMode(act, { tag -> vm.onTag(tag) },
                NfcAdapter.FLAG_READER_NFC_A or NfcAdapter.FLAG_READER_NO_PLATFORM_SOUNDS, null)
        }
        onDispose { if (adapter != null && act != null) runCatching { adapter.disableReaderMode(act) }; vm.nfcReset() }
    }
    LaunchedEffect(Unit) { while (true) { delay(1500); nfcOn = adapter?.isEnabled == true } }

    Box(Modifier.fillMaxSize()) {
        BlobBackground()
        Column(Modifier.fillMaxSize()) {
            TopBar(stringResource(R.string.nfc_title), onBack)
            Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 18.dp).imePadding()) {
                ReoCard(Modifier.fillMaxWidth().stagger(0), color = c.cardHi) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        IconBubble(Icons.Rounded.Nfc, c.pinkDeep, 46.dp)
                        Spacer(Modifier.width(12.dp))
                        Text(stringResource(R.string.nfc_intro), style = MaterialTheme.typography.bodyMedium, color = c.ink)
                    }
                }
                when {
                    adapter == null -> Notice(stringResource(R.string.nfc_none), c.peach)
                    !nfcOn -> {
                        Notice(stringResource(R.string.nfc_off), c.peach)
                        GhostButton(stringResource(R.string.nfc_open_settings), Modifier.fillMaxWidth(), Icons.Rounded.Settings) { ctx.startActivity(Intent(Settings.ACTION_NFC_SETTINGS)) }
                    }
                }
                if (now != null) {
                    SectionLabel(stringResource(R.string.nfc_current))
                    ReoCard(Modifier.fillMaxWidth()) {
                        Text(now!!.ifBlank { stringResource(R.string.nfc_nothing_yet) }, style = MaterialTheme.typography.bodyMedium, color = c.ink, fontFamily = FontFamily.Monospace)
                    }
                }
                SectionLabel(stringResource(R.string.nfc_what))
                // link kinds
                @OptIn(ExperimentalLayoutApi::class)
                FlowRow(Modifier.stagger(1), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    kinds.forEach { k ->
                        val sel = k == kind
                        val bg by animateColorAsState(if (sel) c.pinkDeep else c.card, label = "k")
                        Row(Modifier.clip(CircleShape).background(bg).pressable(sound = Sound.Tick) { kind = k; input = ""; extra = ""; touched = false }
                            .padding(horizontal = 14.dp, vertical = 9.dp), verticalAlignment = Alignment.CenterVertically) {
                            Icon(k.icon, null, tint = if (sel) Color.White else c.pinkDeep, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text(stringResource(k.label), style = MaterialTheme.typography.labelLarge, color = if (sel) Color.White else c.ink)
                        }
                    }
                }
                Spacer(Modifier.height(12.dp))
                AnimatedContent(kind, transitionSpec = { (fadeIn() + slideInVertically { it / 4 }) togetherWith fadeOut() }, label = "form") { k ->
                    Column {
                        OutlinedTextField(input, { input = it; touched = true }, Modifier.fillMaxWidth(), label = { Text(stringResource(k.field)) },
                            leadingIcon = { Icon(k.icon, null, tint = c.pinkDeep) }, singleLine = true, shape = RoundedCornerShape(18.dp),
                            supportingText = k.hint?.let { h -> { Text(stringResource(h)) } },
                            keyboardOptions = KeyboardOptions(keyboardType = k.keyboard),
                            textStyle = MaterialTheme.typography.bodyLarge.copy(fontFamily = com.pocketreo.app.ui.theme.Nunito),
                            isError = touched && result is LinkResult.Bad,
                            colors = OutlinedTextFieldDefaults.colors(focusedBorderColor = c.pinkDeep, unfocusedBorderColor = c.line, focusedContainerColor = c.card, unfocusedContainerColor = c.card))
                        if (k.kind == LinkKind.Upi) {
                            Spacer(Modifier.height(6.dp))
                            OutlinedTextField(extra, { extra = it.take(40) }, Modifier.fillMaxWidth(), label = { Text(stringResource(R.string.nf_upi_name)) }, singleLine = true,
                                shape = RoundedCornerShape(18.dp), leadingIcon = { Icon(Icons.Rounded.Person, null, tint = c.pinkDeep) },
                                colors = OutlinedTextFieldDefaults.colors(focusedBorderColor = c.pinkDeep, unfocusedBorderColor = c.line, focusedContainerColor = c.card, unfocusedContainerColor = c.card))
                            Text(stringResource(R.string.nfc_upi_note), style = MaterialTheme.typography.bodySmall, color = c.ink3, modifier = Modifier.padding(6.dp))
                        }
                    }
                }
                AnimatedVisibility(touched && result is LinkResult.Bad) {
                    Text(stringResource(reasonRes((result as? LinkResult.Bad)?.reason ?: LinkResult.Reason.Empty)), style = MaterialTheme.typography.bodySmall, color = c.danger,
                        modifier = Modifier.padding(6.dp))
                }
                AnimatedVisibility(result is LinkResult.Ok) {
                    val uri = (result as? LinkResult.Ok)?.uri ?: ""
                    Column {
                        Spacer(Modifier.height(10.dp))
                        ReoCard(Modifier.fillMaxWidth()) {
                            Text(stringResource(R.string.nfc_opens), style = MaterialTheme.typography.labelMedium, color = c.ink3)
                            Text(uri, style = MaterialTheme.typography.bodyMedium, color = c.ink, fontFamily = FontFamily.Monospace)
                            Spacer(Modifier.height(8.dp))
                            GhostButton(stringResource(R.string.nfc_test), Modifier.fillMaxWidth(), Icons.Rounded.OpenInNew, c.pinkDeep) {
                                runCatching { ctx.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(uri))) }
                            }
                        }
                        Spacer(Modifier.height(12.dp))
                        BigButton(stringResource(R.string.nfc_write), Modifier.fillMaxWidth(), Icons.Rounded.Nfc, enabled = adapter != null && nfcOn, sound = Sound.Pop) { vm.nfcPrepare(uri) }
                    }
                }
                Spacer(Modifier.height(10.dp))
                TextButton({ keyDialog = true }, Modifier.align(Alignment.CenterHorizontally)) {
                    Icon(Icons.Rounded.Key, null, tint = c.pinkDeep); Spacer(Modifier.width(6.dp))
                    Text(stringResource(R.string.nfc_enter_key), color = c.pinkDeep, style = MaterialTheme.typography.labelLarge)
                }
                Spacer(Modifier.height(40.dp).navigationBarsPadding())
            }
        }
        // the tap sheet
        AnimatedVisibility(state !is NfcUi.Idle, enter = fadeIn(), exit = fadeOut()) {
            Box(Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.45f)).pressable(sound = null, haptic = null) { }, contentAlignment = Alignment.BottomCenter) {
                TapPanel(state, onClose = { vm.nfcReset() })
            }
        }
    }
    if (keyDialog) KeyDialog(onDismiss = { keyDialog = false }) { vm.setManualKey(it); keyDialog = false }
}

@Composable
internal fun Notice(text: String, col: Color) {
    val c = Reo.c
    Row(Modifier.fillMaxWidth().padding(vertical = 8.dp).clip(RoundedCornerShape(18.dp)).background(col.copy(alpha = 0.14f)).padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
        Icon(Icons.Rounded.Info, null, tint = col); Spacer(Modifier.width(10.dp))
        Text(text, style = MaterialTheme.typography.bodyMedium, color = c.ink)
    }
}

/** Phone-meets-pet animation while waiting for the tap, then the result. */
@Composable
private fun TapPanel(state: NfcUi, onClose: () -> Unit) {
    val c = Reo.c
    val ctx = LocalContext.current
    val vm = LocalVm.current
    Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(topStart = 32.dp, topEnd = 32.dp)).background(c.bg).padding(24.dp).navigationBarsPadding(),
        horizontalAlignment = Alignment.CenterHorizontally) {
        when (state) {
            is NfcUi.Waiting, NfcUi.Writing -> {
                val inf = rememberInfiniteTransition(label = "tap")
                val t by inf.animateFloat(0f, 1f, infiniteRepeatable(tween(1800, easing = LinearEasing)), label = "t")
                val phoneY by inf.animateFloat(-26f, 4f, infiniteRepeatable(tween(1100, easing = FastOutSlowInEasing), RepeatMode.Reverse), label = "y")
                Box(Modifier.size(220.dp), contentAlignment = Alignment.Center) {
                    Canvas(Modifier.matchParentSize()) {
                        for (k in 0 until 3) { val p = (t + k / 3f) % 1f
                            drawCircle(c.pinkDeep.copy(alpha = (1 - p) * 0.45f), size.minDimension * (0.18f + 0.32f * p), Offset(size.width / 2, size.height * 0.62f), style = Stroke(4f)) }
                    }
                    Box(Modifier.offset(y = 34.dp)) { PetDevice(width = PetSize.Small, float = false) { o, now -> vm.atlas.compose(o, 2, false, vm.atlas.poseAt(2, now, 0)) } }
                    Box(Modifier.offset(y = (-40).dp).graphicsLayer { translationY = phoneY * density; rotationZ = -8f }.size(70.dp, 120.dp)
                        .clip(RoundedCornerShape(14.dp)).background(c.plum).padding(5.dp)) {
                        Box(Modifier.fillMaxSize().clip(RoundedCornerShape(10.dp)).background(c.cardHi), contentAlignment = Alignment.Center) {
                            Icon(Icons.Rounded.Nfc, null, tint = c.pinkDeep, modifier = Modifier.size(30.dp))
                        }
                    }
                }
                Text(stringResource(if (state is NfcUi.Writing) R.string.nfc_writing else R.string.nfc_tap_now), style = MaterialTheme.typography.headlineSmall, color = c.ink, textAlign = TextAlign.Center)
                Text(stringResource(R.string.nfc_tap_body), style = MaterialTheme.typography.bodyMedium, color = c.ink2, textAlign = TextAlign.Center, modifier = Modifier.padding(8.dp))
                GhostButton(stringResource(R.string.nfc_cancel), Modifier.fillMaxWidth(), Icons.Rounded.Close) { onClose() }
            }
            is NfcUi.Done -> {
                LaunchedEffect(Unit) { FxBus.bursts.tryEmit(Burst(Offset(ctx.resources.displayMetrics.widthPixels / 2f, ctx.resources.displayMetrics.heightPixels * 0.55f), Fx.Sparkles, 26)) }
                val b = breathing()
                Icon(Icons.Rounded.CheckCircle, null, tint = c.mint, modifier = Modifier.size(64.dp).graphicsLayer { scaleX = b; scaleY = b })
                Text(stringResource(R.string.nfc_done), style = MaterialTheme.typography.headlineSmall, color = c.ink, textAlign = TextAlign.Center)
                Text(stringResource(R.string.nfc_done_body), style = MaterialTheme.typography.bodyMedium, color = c.ink2, textAlign = TextAlign.Center, modifier = Modifier.padding(8.dp))
                ReoCard(Modifier.fillMaxWidth(), color = c.cardHi) {
                    Text(stringResource(R.string.nfc_key_title), style = MaterialTheme.typography.titleMedium, color = c.ink)
                    Text(stringResource(R.string.nfc_key_body), style = MaterialTheme.typography.bodySmall, color = c.ink2)
                    Spacer(Modifier.height(8.dp))
                    Text(state.key, style = MaterialTheme.typography.headlineSmall.copy(fontFamily = FontFamily.Monospace), color = c.pinkDeep,
                        modifier = Modifier.align(Alignment.CenterHorizontally))
                    val copied = stringResource(R.string.nfc_key_copied)
                    GhostButton(stringResource(R.string.nfc_key_copy), Modifier.fillMaxWidth(), Icons.Rounded.ContentCopy) {
                        ctx.getSystemService(ClipboardManager::class.java)?.setPrimaryClip(ClipData.newPlainText("key", state.key))
                        android.widget.Toast.makeText(ctx, copied, android.widget.Toast.LENGTH_SHORT).show()
                    }
                }
                Spacer(Modifier.height(10.dp))
                BigButton(stringResource(R.string.great), Modifier.fillMaxWidth(), Icons.Rounded.Celebration) { onClose() }
            }
            is NfcUi.Failed -> {
                Icon(Icons.Rounded.ErrorOutline, null, tint = c.danger, modifier = Modifier.size(56.dp))
                Text(stringResource(state.res), style = MaterialTheme.typography.titleMedium, color = c.ink, textAlign = TextAlign.Center, modifier = Modifier.padding(12.dp))
                BigButton(stringResource(R.string.try_again), Modifier.fillMaxWidth(), Icons.Rounded.Refresh) { onClose() }
            }
            else -> {}
        }
    }
}

@Composable
private fun KeyDialog(onDismiss: () -> Unit, onOk: (ByteArray) -> Unit) {
    val c = Reo.c
    var t by remember { mutableStateOf("") }
    val k = StickerKey.parse(t)
    AlertDialog(onDismissRequest = onDismiss, containerColor = c.bg,
        title = { Text(stringResource(R.string.nfc_enter_key), color = c.ink) },
        text = { Column {
            Text(stringResource(R.string.nfc_enter_key_body), color = c.ink2, style = MaterialTheme.typography.bodyMedium)
            Spacer(Modifier.height(10.dp))
            OutlinedTextField(t, { t = it.take(14) }, singleLine = true, label = { Text(stringResource(R.string.nfc_key_field)) },
                textStyle = MaterialTheme.typography.titleMedium.copy(fontFamily = FontFamily.Monospace), placeholder = { Text("1A2B-3C4D-5E6F", color = c.ink3) })
        } },
        confirmButton = { TextButton({ k?.let(onOk) }, enabled = k != null) { Text(stringResource(R.string.save), color = c.pinkDeep) } },
        dismissButton = { TextButton(onDismiss) { Text(stringResource(R.string.cancel), color = c.ink2) } })
}

// ---------------------------------------------------------------- language

@Composable
private fun LanguageList(onPicked: () -> Unit) {
    val c = Reo.c
    val sfx = LocalSfx.current
    val current = Lang.current()
    val sysLang = LocalConfiguration.current.locales[0].language
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        LangRow(stringResource(R.string.language_system), null, current == null, 0) { sfx.play(Sound.Magic, 0.6f); Lang.set(null); onPicked() }
        Lang.entries.forEachIndexed { i, l ->
            LangRow(l.native, if (l != Lang.English) l.english else null, current == l, i + 1) { sfx.play(Sound.Magic, 0.6f); Lang.set(l); onPicked() }
        }
    }
}

@Composable
private fun LangRow(name: String, sub: String?, selected: Boolean, index: Int, onClick: () -> Unit) {
    val c = Reo.c
    val bg by animateColorAsState(if (selected) c.pinkDeep.copy(alpha = 0.14f) else c.card, label = "lb")
    Row(Modifier.fillMaxWidth().stagger(index).clip(RoundedCornerShape(18.dp)).background(bg)
        .border(if (selected) 2.dp else 0.dp, if (selected) c.pinkDeep else Color.Transparent, RoundedCornerShape(18.dp))
        .pressable(sound = null) { onClick() }.padding(horizontal = 18.dp, vertical = 14.dp), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            // each name is written in its own script, so it is shown in its own font
            Text(name, style = MaterialTheme.typography.titleMedium, color = c.ink)
            if (sub != null) Text(sub, style = MaterialTheme.typography.bodySmall, color = c.ink3)
        }
        AnimatedVisibility(selected, enter = scaleIn(spring(0.4f, 500f)) + fadeIn(), exit = scaleOut() + fadeOut()) {
            Icon(Icons.Rounded.CheckCircle, null, tint = c.pinkDeep)
        }
    }
}

@Composable
fun LanguageScreen(onBack: () -> Unit) {
    val c = Reo.c
    Box(Modifier.fillMaxSize()) {
        BlobBackground()
        Column(Modifier.fillMaxSize()) {
            TopBar(stringResource(R.string.language_title), onBack)
            Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 18.dp)) {
                Text(stringResource(R.string.language_note), style = MaterialTheme.typography.bodyMedium, color = c.ink2, modifier = Modifier.padding(6.dp, 4.dp, 6.dp, 14.dp))
                LanguageList { }
                Spacer(Modifier.height(40.dp).navigationBarsPadding())
            }
        }
    }
}

@Composable
fun LanguagePickerDialog(onDismiss: () -> Unit) {
    val c = Reo.c
    AlertDialog(onDismissRequest = onDismiss, containerColor = c.bg, confirmButton = { TextButton(onDismiss) { Text(stringResource(R.string.close), color = c.pinkDeep) } },
        title = { Text(stringResource(R.string.language_title), color = c.ink) },
        text = { Column(Modifier.heightIn(max = 460.dp).verticalScroll(rememberScrollState())) { LanguageList(onDismiss) } })
}
