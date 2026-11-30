package com.pocketreo.app.ui.screens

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
                Text(when { st == null -> "Connect your pet to chat"; !st.paired -> "Your pet isn't paired yet"
                    st.peerOnline -> "Their pet is awake nearby"; else -> "Their pet may be napping · messages wait for it" },
                    style = MaterialTheme.typography.bodySmall, color = if (st?.peerOnline == true) c.mint else c.ink2)
            }
            Box(Modifier.size(44.dp).clip(CircleShape).background(if (preview) c.pinkDeep else c.card).pressable { preview = !preview },
                contentAlignment = Alignment.Center) { Icon(Icons.Rounded.Visibility, "Preview on pet", tint = if (preview) Color.White else c.ink2) }
        }
        // ---- messages
        LazyColumn(Modifier.weight(1f).fillMaxWidth(), state = list, contentPadding = PaddingValues(14.dp, 6.dp, 14.dp, 8.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)) {
            if (chat.isEmpty()) item { EmptyHint("No messages yet", "Say hi! Your message travels phone → your pet → ${profile.partnerName}'s pet.") }
            var lastDay = ""
            chat.forEachIndexed { i, m ->
                val day = dayLabel(m.time)
                if (day != lastDay) { lastDay = day; item(key = "d$i") { Text(day, style = MaterialTheme.typography.labelSmall, color = c.ink3,
                    textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp)) } }
                item(key = m.id) { Bubble(m, profile.partnerName) { previewMsg = m } }
            }
            item { Spacer(Modifier.height(4.dp)) }
        }
        // ---- live OLED preview of what you type
        AnimatedVisibility(preview, enter = expandVertically() + fadeIn(), exit = shrinkVertically() + fadeOut()) {
            Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                val screens = LocalScreens.current
                val t = MsgFrame.sanitize(text.ifBlank { "Type to preview" })
                Box(Modifier.fillMaxWidth(0.72f).clip(RoundedCornerShape(18.dp)).background(Color(0xFF0D0C10)).padding(10.dp)) {
                    OledView(Modifier.fillMaxWidth()) { o, _ -> screens.messageView(o, t, SimpleDateFormat("HH:mm", Locale.US).format(Date()), profile.petName.take(8)) }
                }
                Text("This is exactly how ${profile.partnerName}'s pet will show it", style = MaterialTheme.typography.labelSmall, color = c.ink3, modifier = Modifier.padding(6.dp))
            }
        }
        // ---- quick messages
        LazyRow(contentPadding = PaddingValues(horizontal = 14.dp), horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.padding(vertical = 6.dp)) {
            items(MsgFrame.presets) { p ->
                Text(p, style = MaterialTheme.typography.labelLarge, color = c.ink, modifier = Modifier.clip(CircleShape).background(c.card)
                    .border(1.dp, c.line, CircleShape).pressable(enabled = !sending) { vm.sendText(p); FxBus.bursts.tryEmit(Burst(sendPos, Fx.Sparkles, 8)) }
                    .padding(horizontal = 14.dp, vertical = 9.dp))
            }
        }
        // ---- composer
        val bad = text.any { it.code !in 32..126 }
        @OptIn(ExperimentalLayoutApi::class) val ime = WindowInsets.isImeVisible
        if (bad) Text("Your pet's screen shows plain letters, numbers and punctuation. Emoji become “?”.", style = MaterialTheme.typography.labelSmall,
            color = c.danger, modifier = Modifier.padding(horizontal = 20.dp, vertical = 2.dp))
        Row(Modifier.fillMaxWidth().padding(start = 14.dp, end = 14.dp, bottom = if (ime) 10.dp else 100.dp, top = 2.dp), verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(50.dp).clip(CircleShape).background(c.peach.copy(alpha = 0.2f)).pressable { faceSheet = true }, contentAlignment = Alignment.Center) {
                Icon(Icons.Rounded.EmojiEmotions, "Send a face", tint = c.peach)
            }
            Spacer(Modifier.width(8.dp))
            Row(Modifier.weight(1f).height(52.dp).clip(RoundedCornerShape(26.dp)).background(c.card).border(1.5.dp, if (bad) c.danger else c.line, RoundedCornerShape(26.dp))
                .padding(horizontal = 16.dp), verticalAlignment = Alignment.CenterVertically) {
                BasicTextField(text, { text = it.take(MsgFrame.MAX_TEXT) }, Modifier.weight(1f), singleLine = true,
                    textStyle = MaterialTheme.typography.bodyLarge.copy(color = c.ink), cursorBrush = SolidColor(c.pinkDeep),
                    keyboardOptions = KeyboardOptions(KeyboardCapitalization.Sentences, imeAction = ImeAction.Send),
                    keyboardActions = KeyboardActions(onSend = { if (text.isNotBlank() && !sending) { vm.sendText(text); text = "" } }),
                    decorationBox = { inner -> if (text.isEmpty()) Text(if (bad) "" else "Message ${profile.partnerName}…", color = c.ink3, style = MaterialTheme.typography.bodyLarge); inner() })
                Text("${text.length}/${MsgFrame.MAX_TEXT}", style = MaterialTheme.typography.labelSmall, color = if (text.length >= MsgFrame.MAX_TEXT) c.peach else c.ink3)
            }
            Spacer(Modifier.width(8.dp))
            val can = text.isNotBlank() && !sending
            val s by animateFloatAsState(if (can) 1f else 0.85f, spring(0.5f, 500f), label = "send")
            Box(Modifier.size(52.dp).scale(s).clip(CircleShape).background(if (can) Brush.linearGradient(listOf(c.pink, c.pinkDeep)) else SolidColor(c.ink3.copy(alpha = 0.3f)))
                .onPos { sendPos = it }.pressable(enabled = can, sound = null) {
                    vm.sendText(text); text = ""; FxBus.bursts.tryEmit(Burst(sendPos, Fx.Hearts, 9)) }, contentAlignment = Alignment.Center) {
                if (sending) CircularProgressIndicator(Modifier.size(22.dp), color = Color.White, strokeWidth = 2.5.dp)
                else Icon(Icons.Rounded.Send, "Send", tint = Color.White)
            }
        }
    }
    if (faceSheet) FacePickerSheet("Send a face to ${profile.partnerName}", onDismiss = { faceSheet = false }) { f ->
        faceSheet = false; vm.sendFace(f); FxBus.bursts.tryEmit(Burst(sendPos, Fx.Hearts, 14))
    }
    previewMsg?.let { m -> PetPreviewDialog(m, profile) { previewMsg = null } }
}

private fun dayLabel(t: Long): String {
    if (t <= 0) return "Earlier"
    val cal = Calendar.getInstance(); val now = Calendar.getInstance(); cal.timeInMillis = t
    val d = now.get(Calendar.DAY_OF_YEAR) - cal.get(Calendar.DAY_OF_YEAR) + 365 * (now.get(Calendar.YEAR) - cal.get(Calendar.YEAR))
    return when (d) { 0 -> "Today"; 1 -> "Yesterday"; else -> SimpleDateFormat("EEE d MMM", Locale.getDefault()).format(Date(t)) }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun Bubble(m: ChatMessage, partner: String, onLong: () -> Unit) {
    val c = Reo.c
    val vm = LocalVm.current
    val appear = remember { Animatable(0.6f) }
    LaunchedEffect(Unit) { appear.animateTo(1f, spring(0.55f, 420f)) }
    Row(Modifier.fillMaxWidth(), horizontalArrangement = if (m.sent) Arrangement.End else Arrangement.Start) {
        Column(horizontalAlignment = if (m.sent) Alignment.End else Alignment.Start, modifier = Modifier.fillMaxWidth(0.8f).scale(appear.value)) {
            val shape = RoundedCornerShape(22.dp, 22.dp, if (m.sent) 6.dp else 22.dp, if (m.sent) 22.dp else 6.dp)
            Box(Modifier.clip(shape).background(if (m.sent) Brush.linearGradient(listOf(c.pink, c.pinkDeep)) else SolidColor(c.card))
                .combinedClickable(onClick = {}, onLongClick = onLong).padding(if (m.isFace) 8.dp else 0.dp)) {
                if (m.isFace) {
                    Column {
                        Box(Modifier.width(150.dp).clip(RoundedCornerShape(14.dp)).background(Color(0xFF0D0C10)).padding(6.dp)) {
                            PetFace(vm.atlas, m.face, !m.sent, Modifier.fillMaxWidth(), glow = false, fps = 15)
                        }
                        Text(vm.atlas.faces.getOrNull(m.face)?.name ?: "", style = MaterialTheme.typography.labelMedium,
                            color = if (m.sent) Color.White else c.ink2, modifier = Modifier.padding(start = 6.dp, top = 5.dp))
                    }
                } else Text(m.text, style = MaterialTheme.typography.bodyLarge, color = if (m.sent) Color.White else c.ink, modifier = Modifier.padding(16.dp, 11.dp))
            }
            Row(Modifier.padding(horizontal = 6.dp, vertical = 2.dp), verticalAlignment = Alignment.CenterVertically) {
                Text(if (m.time > 0) SimpleDateFormat("HH:mm", Locale.getDefault()).format(Date(m.time)) else "", style = MaterialTheme.typography.labelSmall, color = c.ink3)
                if (m.sent) {
                    Spacer(Modifier.width(5.dp))
                    when (m.delivery) {
                        Delivery.Sending -> { val inf = rememberInfiniteTransition(label = "s"); val r by inf.animateFloat(0f, 360f, infiniteRepeatable(tween(1200, easing = LinearEasing)), label = "r")
                            Icon(Icons.Rounded.Autorenew, "Sending", tint = c.ink3, modifier = Modifier.size(14.dp).rotate(r))
                            Text(" via your pet", style = MaterialTheme.typography.labelSmall, color = c.ink3) }
                        Delivery.Delivered -> { Icon(Icons.Rounded.DoneAll, "Delivered", tint = c.mint, modifier = Modifier.size(15.dp)); Text(" Delivered", style = MaterialTheme.typography.labelSmall, color = c.mint) }
                        Delivery.NotDelivered -> { Icon(Icons.Rounded.ErrorOutline, null, tint = c.danger, modifier = Modifier.size(14.dp)); Text(" Not delivered", style = MaterialTheme.typography.labelSmall, color = c.danger) }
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
    AlertDialog(onDismissRequest = onDismiss, confirmButton = { TextButton(onDismiss) { Text("Close", color = c.pinkDeep) } },
        containerColor = c.card, title = { Text(if (m.sent) "On ${profile.partnerName}'s pet" else "On your pet", color = c.ink) },
        text = {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                PetDevice(width = 230.dp, float = false, label = (if (m.sent) profile.partnerName else profile.petName).uppercase().take(8)) { o, t ->
                    if (m.isFace) screens.faceMessageView(o, m.face, m.sent, t, epoch)
                    else screens.messageView(o, m.text, if (m.time > 0) SimpleDateFormat("HH:mm", Locale.US).format(Date(m.time)) else "--:--")
                }
            }
        })
}
