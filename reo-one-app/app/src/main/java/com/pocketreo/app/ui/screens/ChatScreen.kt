package com.pocketreo.app.ui.screens

import androidx.compose.ui.res.stringResource
import com.pocketreo.app.R
import androidx.compose.material.icons.automirrored.rounded.HelpOutline
import androidx.compose.material.icons.automirrored.rounded.Send
import androidx.compose.animation.*
import androidx.compose.animation.core.*
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.graphicsLayer
import kotlinx.coroutines.launch
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.pocketreo.app.core.*
import com.pocketreo.app.ui.*
import com.pocketreo.app.ui.components.*
import com.pocketreo.app.ui.theme.Reo
import java.text.SimpleDateFormat
import java.util.*

@Composable
fun ChatScreen() {
    val c = Reo.c
    val vm = LocalVm.current
    val sfx = LocalSfx.current
    val chat by vm.chat.collectAsStateWithLifecycle()
    val pet by vm.pet.collectAsStateWithLifecycle()
    val profile by vm.profile.collectAsStateWithLifecycle()
    val st = pet?.status
    var text by remember { mutableStateOf("") }
    var faceSheet by remember { mutableStateOf(false) }
    var howOpen by remember { mutableStateOf(false) }
    var preview by remember { mutableStateOf(false) }
    var previewMsg by remember { mutableStateOf<ChatMessage?>(null) }
    var sendPos by remember { mutableStateOf(Offset.Zero) }
    val list = rememberLazyListState()
    LaunchedEffect(chat.size) { if (chat.isNotEmpty()) list.animateScrollToItem(chat.size - 1) }
    LaunchedEffect(chat.count { !it.sent && !it.read }) { if (chat.any { !it.sent && !it.read }) vm.markRead() }
    val sending = chat.any { it.delivery == Delivery.Sending }

    Column(Modifier.fillMaxSize().statusBarsPadding().imePadding()) {
        // ---- header
        Row(Modifier.fillMaxWidth().padding(16.dp, 10.dp), verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(50.dp).clip(RoundedCornerShape(16.dp)).background(Color(0xFF0D0C10)).padding(5.dp), contentAlignment = Alignment.Center) {
                val lastFace = chat.lastOrNull { !it.sent && it.isFace }?.face ?: 0
                PetFace(vm.atlas, lastFace, true, Modifier.fillMaxWidth(), extras = false, glow = false, fps = 15)
            }
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text(profile.partnerName, style = MaterialTheme.typography.titleLarge, color = c.ink)
                Text(stringResource(when { st == null -> R.string.chat_status_none; !st.paired -> R.string.chat_status_unpaired
                    st.peerOnline -> R.string.chat_status_awake; else -> R.string.chat_status_napping }),
                    style = MaterialTheme.typography.bodySmall, color = if (st?.peerOnline == true) c.mint else c.ink2)
            }
            Box(Modifier.size(44.dp).clip(CircleShape).background(if (preview) c.pinkDeep else c.card).pressable { preview = !preview },
                contentAlignment = Alignment.Center) { Icon(Icons.Rounded.Visibility, stringResource(R.string.chat_preview_cd), tint = if (preview) Color.White else c.ink2) }
            Spacer(Modifier.width(8.dp))
            Box(Modifier.size(44.dp).clip(CircleShape).background(c.card).pressable(sound = Sound.SheetOpen) { howOpen = true },
                contentAlignment = Alignment.Center) { Icon(Icons.AutoMirrored.Rounded.HelpOutline, stringResource(R.string.chat_info_cd), tint = c.ink2) }
        }
        // ---- messages
        LazyColumn(Modifier.weight(1f).fillMaxWidth(), state = list, contentPadding = PaddingValues(14.dp, 6.dp, 14.dp, 8.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)) {
            if (chat.isEmpty()) item { EmptyHint(stringResource(R.string.chat_empty_title), stringResource(R.string.chat_empty_body, profile.partnerName)) }
            var lastDay = ""
            chat.forEachIndexed { i, m ->
                val day = dayLabel(m.time)
                if (day != lastDay) { lastDay = day; item(key = "d$i") { Text(dayText(day), style = MaterialTheme.typography.labelSmall, color = c.ink3,
                    textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp)) } }
                item(key = m.id) { Bubble(m, profile.partnerName) { previewMsg = m } }
            }
            item { Spacer(Modifier.height(4.dp)) }
        }
        // ---- live OLED preview of what you type
        AnimatedVisibility(preview, enter = expandVertically() + fadeIn(), exit = shrinkVertically() + fadeOut()) {
            Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                val screens = LocalScreens.current
                val t = MsgFrame.sanitize(text.ifBlank { stringResource(R.string.chat_preview_placeholder).takeIf { p -> p.all { it.code in 32..126 } } ?: "Type to preview" })
                Box(Modifier.fillMaxWidth(0.72f).clip(RoundedCornerShape(18.dp)).background(Color(0xFF0D0C10)).padding(10.dp)) {
                    OledView(Modifier.fillMaxWidth()) { o, _ -> screens.messageView(o, t, SimpleDateFormat("HH:mm", Locale.US).format(Date()), profile.petName.take(8)) }
                }
                Text(stringResource(R.string.chat_preview_note, profile.partnerName), style = MaterialTheme.typography.labelSmall, color = c.ink3, modifier = Modifier.padding(6.dp))
            }
        }
        // ---- quick messages
        LazyRow(contentPadding = PaddingValues(horizontal = 14.dp), horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.padding(vertical = 6.dp)) {
            items(MsgFrame.presets) { p ->
                Text(p, style = MaterialTheme.typography.labelLarge.copy(textDirection = androidx.compose.ui.text.style.TextDirection.Ltr), color = c.ink, modifier = Modifier.clip(CircleShape).background(c.card)
                    .border(1.dp, c.line, CircleShape).pressable(enabled = !sending) { vm.sendText(p); FxBus.bursts.tryEmit(Burst(sendPos, Fx.Sparkles, 8)) }
                    .padding(horizontal = 14.dp, vertical = 9.dp))
            }
        }
        // ---- composer
        val bad = text.any { it.code !in 32..126 }
        @OptIn(ExperimentalLayoutApi::class) val ime = WindowInsets.isImeVisible
        if (bad) Text(stringResource(R.string.chat_ascii_warn) + " " + stringResource(R.string.chat_ascii_tip), style = MaterialTheme.typography.labelSmall,
            color = c.danger, modifier = Modifier.padding(horizontal = 20.dp, vertical = 2.dp))
        Row(Modifier.fillMaxWidth().padding(start = 14.dp, end = 14.dp, bottom = if (ime) 10.dp else 100.dp, top = 2.dp), verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(50.dp).clip(CircleShape).background(c.peach.copy(alpha = 0.2f)).pressable { faceSheet = true }, contentAlignment = Alignment.Center) {
                Icon(Icons.Rounded.EmojiEmotions, stringResource(R.string.chat_send_face_cd), tint = c.peach)
            }
            Spacer(Modifier.width(8.dp))
            Row(Modifier.weight(1f).height(52.dp).clip(RoundedCornerShape(26.dp)).background(c.card).border(1.5.dp, if (bad) c.danger else c.line, RoundedCornerShape(26.dp))
                .padding(horizontal = 16.dp), verticalAlignment = Alignment.CenterVertically) {
                BasicTextField(text, { text = it.take(MsgFrame.MAX_TEXT) }, Modifier.weight(1f), singleLine = true,
                    textStyle = MaterialTheme.typography.bodyLarge.copy(color = c.ink, fontFamily = com.pocketreo.app.ui.theme.Nunito), cursorBrush = SolidColor(c.pinkDeep),
                    keyboardOptions = KeyboardOptions(KeyboardCapitalization.Sentences, imeAction = ImeAction.Send),
                    keyboardActions = KeyboardActions(onSend = { if (text.isNotBlank() && !sending) { vm.sendText(text); text = "" } }),
                    decorationBox = { inner -> if (text.isEmpty()) Text(stringResource(R.string.chat_type_hint), color = c.ink3, style = MaterialTheme.typography.bodyLarge, maxLines = 1); inner() })
                Text("${text.length}/${MsgFrame.MAX_TEXT}", style = MaterialTheme.typography.labelSmall, color = if (text.length >= MsgFrame.MAX_TEXT) c.peach else c.ink3)
            }
            Spacer(Modifier.width(8.dp))
            val can = text.isNotBlank() && !sending
            val s by animateFloatAsState(if (can) 1f else 0.85f, spring(0.5f, 500f), label = "send")
            Box(Modifier.size(52.dp).scale(s).clip(CircleShape).background(if (can) Brush.linearGradient(listOf(c.pink, c.pinkDeep)) else SolidColor(c.ink3.copy(alpha = 0.3f)))
                .onPos { sendPos = it }.pressable(enabled = can, sound = null) {
                    vm.sendText(text); text = ""; FxBus.bursts.tryEmit(Burst(sendPos, Fx.Hearts, 9)) }, contentAlignment = Alignment.Center) {
                if (sending) CircularProgressIndicator(Modifier.size(22.dp), color = Color.White, strokeWidth = 2.5.dp)
                else Icon(Icons.AutoMirrored.Rounded.Send, stringResource(R.string.chat_send_cd), tint = Color.White)
            }
        }
    }
    if (faceSheet) FacePickerSheet(stringResource(R.string.chat_face_sheet_title, profile.partnerName), onDismiss = { faceSheet = false }) { f ->
        faceSheet = false; vm.sendFace(f); FxBus.bursts.tryEmit(Burst(sendPos, Fx.Hearts, 14))
    }
    previewMsg?.let { m -> PetPreviewDialog(m, profile) { previewMsg = null } }
    if (howOpen) ChatHowSheet { howOpen = false }
}

private fun dayLabel(t: Long): String {
    if (t <= 0) return "@earlier"
    val cal = Calendar.getInstance(); val now = Calendar.getInstance(); cal.timeInMillis = t
    val d = now.get(Calendar.DAY_OF_YEAR) - cal.get(Calendar.DAY_OF_YEAR) + 365 * (now.get(Calendar.YEAR) - cal.get(Calendar.YEAR))
    return when (d) { 0 -> "@today"; 1 -> "@yesterday"; else -> SimpleDateFormat("EEE d MMM", Locale.getDefault()).format(Date(t)) }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun Bubble(m: ChatMessage, partner: String, onLong: () -> Unit) {
    val c = Reo.c
    val vm = LocalVm.current
    val appear = remember { Animatable(0.6f) }
    val slide = remember { Animatable(if (m.sent) 60f else -60f) }
    LaunchedEffect(Unit) { launch { slide.animateTo(0f, spring(0.62f, 300f)) }; appear.animateTo(1f, spring(0.55f, 420f)) }
    Row(Modifier.fillMaxWidth(), horizontalArrangement = if (m.sent) Arrangement.End else Arrangement.Start) {
        Column(horizontalAlignment = if (m.sent) Alignment.End else Alignment.Start, modifier = Modifier.fillMaxWidth(0.8f).scale(appear.value)
            .graphicsLayer { translationX = slide.value * density; alpha = appear.value.coerceIn(0f, 1f) }) {
            val shape = RoundedCornerShape(22.dp, 22.dp, if (m.sent) 6.dp else 22.dp, if (m.sent) 22.dp else 6.dp)
            Box(Modifier.clip(shape).background(if (m.sent) Brush.linearGradient(listOf(c.pink, c.pinkDeep)) else SolidColor(c.card))
                .combinedClickable(onClick = {}, onLongClick = onLong).padding(if (m.isFace) 8.dp else 0.dp)) {
                if (m.isFace) {
                    Column {
                        Box(Modifier.width(150.dp).clip(RoundedCornerShape(14.dp)).background(Color(0xFF0D0C10)).padding(6.dp)) {
                            PetFace(vm.atlas, m.face, !m.sent, Modifier.fillMaxWidth(), glow = false, fps = 15)
                        }
                        Text(vm.faceName(m.face), style = MaterialTheme.typography.labelMedium,
                            color = if (m.sent) Color.White else c.ink2, modifier = Modifier.padding(start = 6.dp, top = 5.dp))
                    }
                } else Text(m.text, style = MaterialTheme.typography.bodyLarge.copy(textDirection = androidx.compose.ui.text.style.TextDirection.Ltr), color = if (m.sent) Color.White else c.ink, modifier = Modifier.padding(16.dp, 11.dp))
            }
            Row(Modifier.padding(horizontal = 6.dp, vertical = 2.dp), verticalAlignment = Alignment.CenterVertically) {
                Text(if (m.time > 0) SimpleDateFormat("HH:mm", Locale.getDefault()).format(Date(m.time)) else "", style = MaterialTheme.typography.labelSmall, color = c.ink3)
                if (m.sent) {
                    Spacer(Modifier.width(5.dp))
                    when (m.delivery) {
                        Delivery.Sending -> { val inf = rememberInfiniteTransition(label = "s"); val r by inf.animateFloat(0f, 360f, infiniteRepeatable(tween(1200, easing = LinearEasing)), label = "r")
                            Icon(Icons.Rounded.Autorenew, null, tint = c.ink3, modifier = Modifier.size(14.dp).rotate(r))
                            Text(" " + stringResource(R.string.chat_via_pet), style = MaterialTheme.typography.labelSmall, color = c.ink3) }
                        Delivery.Delivered -> { Icon(Icons.Rounded.DoneAll, null, tint = c.mint, modifier = Modifier.size(15.dp)); Text(" " + stringResource(R.string.chat_delivered), style = MaterialTheme.typography.labelSmall, color = c.mint) }
                        Delivery.NotDelivered -> { Icon(Icons.Rounded.ErrorOutline, null, tint = c.danger, modifier = Modifier.size(14.dp)); Text(" " + stringResource(R.string.chat_not_delivered), style = MaterialTheme.typography.labelSmall, color = c.danger) }
                        else -> {}
                    }
                }
            }
        }
    }
}

@Composable
private fun PetPreviewDialog(m: ChatMessage, profile: Profile, onDismiss: () -> Unit) {
    val c = Reo.c
    val vm = LocalVm.current
    val screens = LocalScreens.current
    val epoch = remember { System.currentTimeMillis() }
    AlertDialog(onDismissRequest = onDismiss, confirmButton = { TextButton(onDismiss) { Text(stringResource(R.string.close), color = c.pinkDeep) } },
        containerColor = c.card, title = { Text(if (m.sent) stringResource(R.string.chat_on_their_pet, profile.partnerName) else stringResource(R.string.chat_on_your_pet), color = c.ink) },
        text = {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                PetDevice(width = PetSize.Hero, float = false, label = (if (m.sent) profile.partnerName else profile.petName).uppercase().take(8)) { o, t ->
                    if (m.isFace) screens.faceMessageView(o, m.face, m.sent, t, epoch)
                    else screens.messageView(o, m.text, if (m.time > 0) SimpleDateFormat("HH:mm", Locale.US).format(Date(m.time)) else "--:--")
                }
            }
        })
}

@Composable
private fun dayText(d: String) = when (d) {
    "@today" -> stringResource(R.string.day_today); "@yesterday" -> stringResource(R.string.day_yesterday)
    "@earlier" -> stringResource(R.string.day_earlier); else -> d
}

/** Explains the path a message takes: phone → pet (Bluetooth) → partner's pet (their own radio) → partner's phone. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ChatHowSheet(onDismiss: () -> Unit) {
    val c = Reo.c
    val sfx = LocalSfx.current
    ModalBottomSheet(onDismissRequest = { sfx.play(Sound.SheetClose, 0.5f); onDismiss() }, containerColor = c.bg) {
        Column(Modifier.padding(horizontal = 22.dp).navigationBarsPadding()) {
            Text(stringResource(R.string.chat_how_title), style = MaterialTheme.typography.headlineSmall, color = c.ink)
            Spacer(Modifier.height(12.dp))
            // the path, drawn
            Row(Modifier.fillMaxWidth().stagger(0), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
                listOf(Icons.Rounded.PhoneAndroid to c.sky, Icons.Rounded.Pets to c.pinkDeep, Icons.Rounded.Pets to c.peach, Icons.Rounded.PhoneAndroid to c.mint)
                    .forEachIndexed { i, (ic, col) ->
                        IconBubble(ic, col, 46.dp)
                        if (i < 3) Icon(Icons.Rounded.MoreHoriz, null, tint = c.ink3)
                    }
            }
            Spacer(Modifier.height(14.dp))
            listOf(R.string.chat_how_1, R.string.chat_how_2, R.string.chat_how_3, R.string.chat_how_4).forEachIndexed { i, r ->
                Row(Modifier.padding(vertical = 6.dp).stagger(i + 1)) {
                    Box(Modifier.size(24.dp).clip(CircleShape).background(c.pinkDeep), contentAlignment = Alignment.Center) {
                        Text("${i + 1}", style = MaterialTheme.typography.labelMedium, color = Color.White)
                    }
                    Spacer(Modifier.width(12.dp))
                    Text(stringResource(r), style = MaterialTheme.typography.bodyMedium, color = c.ink)
                }
            }
            Text(stringResource(R.string.chat_quick_note), style = MaterialTheme.typography.bodySmall, color = c.ink3, modifier = Modifier.padding(top = 8.dp, bottom = 24.dp))
        }
    }
}
