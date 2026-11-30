package com.pocketreo.app.ui.screens

import androidx.compose.ui.res.stringResource
import androidx.compose.ui.res.pluralStringResource
import com.pocketreo.app.R
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.pocketreo.app.core.PetEvent
import com.pocketreo.app.ui.LocalVm
import com.pocketreo.app.ui.components.*
import com.pocketreo.app.ui.theme.Reo

@Composable
fun DeveloperScreen(onBack: () -> Unit, onLog: () -> Unit) {
    val c = Reo.c
    val vm = LocalVm.current
    val ctx = LocalContext.current
    val pet by vm.pet.collectAsStateWithLifecycle()
    val url by vm.updateUrl.collectAsStateWithLifecycle()
    val info = pet?.info
    var confirm by remember { mutableStateOf(false) }
    var keyText by remember { mutableStateOf("") }
    var urlText by remember { mutableStateOf(url) }
    val pickReo = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { u -> if (u != null) vm.loadPackageFromFile(u) }
    val pickKey = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { u ->
        if (u != null) ctx.contentResolver.openInputStream(u)?.use { it.readBytes() }?.let { b ->
            if (b.size == 65 && b[0].toInt() == 4) keyText = b.joinToString("") { "%02x".format(it) }
            else vm.notice.value = PetEvent.Notice(R.string.dev_key_file_bad, true)
        }
    }
    Box(Modifier.fillMaxSize()) {
        BlobBackground()
        Column(Modifier.fillMaxSize()) {
            TopBar(stringResource(R.string.developer), onBack)
            Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 18.dp)) {
                ReoCard(Modifier.fillMaxWidth(), color = c.plum.copy(alpha = 0.1f)) {
                    Text(stringResource(R.string.dev_intro_title), style = MaterialTheme.typography.titleMedium, color = c.ink)
                    Text(stringResource(R.string.dev_intro_body), style = MaterialTheme.typography.bodySmall, color = c.ink2)
                }
                SectionLabel(stringResource(R.string.sec_on_pet))
                ReoCard(Modifier.fillMaxWidth(), pad = 8.dp) {
                    ToggleRow(Icons.Rounded.Code, c.plum, stringResource(R.string.dev_mode), stringResource(if (info?.devMode == true) R.string.dev_mode_on_sub else R.string.dev_mode_off_sub),
                        info?.devMode ?: false, info != null) { on -> if (on) confirm = true else vm.setDevMode(false) }
                    SettingRow(Icons.Rounded.Key, c.gold, stringResource(R.string.dev_key), stringResource(if (info?.devKey == true) R.string.dev_key_enrolled else R.string.dev_key_none), trailing = {
                        if (info?.devKey == true) TextButton({ vm.forgetDevKey() }) { Text(stringResource(R.string.remove), color = c.danger) }
                    })
                }
                if (info?.devMode == true && info.devKey != true) {
                    Spacer(Modifier.height(10.dp))
                    ReoCard(Modifier.fillMaxWidth()) {
                        Text(stringResource(R.string.dev_enrol_title), style = MaterialTheme.typography.titleMedium, color = c.ink)
                        Text(stringResource(R.string.dev_enrol_body),
                            style = MaterialTheme.typography.bodySmall, color = c.ink2)
                        OutlinedTextField(keyText, { keyText = it.filter { ch -> ch.isLetterOrDigit() }.take(130) }, Modifier.fillMaxWidth().padding(vertical = 8.dp),
                            textStyle = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace), placeholder = { Text("04ab…", color = c.ink3) },
                            shape = RoundedCornerShape(14.dp))
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            GhostButton(stringResource(R.string.dev_load_file), Modifier.weight(1f), Icons.Rounded.FileOpen) { pickKey.launch(arrayOf("*/*")) }
                            BigButton(stringResource(R.string.dev_enrol), Modifier.weight(1f), enabled = keyText.length == 130 && keyText.startsWith("04")) {
                                vm.enrollDevKey(keyText.chunked(2).map { it.toInt(16).toByte() }.toByteArray())
                            }
                        }
                    }
                }
                SectionLabel(stringResource(R.string.sec_own_builds))
                ReoCard(Modifier.fillMaxWidth(), pad = 8.dp) {
                    SettingRow(Icons.Rounded.UploadFile, c.sky, stringResource(R.string.dev_install_file), stringResource(R.string.dev_install_file_sub), onClick = { pickReo.launch(arrayOf("*/*")) })
                    SettingRow(Icons.Rounded.Terminal, c.mint, stringResource(R.string.protocol_log), stringResource(R.string.protocol_log_sub), onClick = onLog)
                }
                SectionLabel(stringResource(R.string.sec_update_server))
                ReoCard(Modifier.fillMaxWidth()) {
                    Text(stringResource(R.string.dev_server_body), style = MaterialTheme.typography.bodySmall, color = c.ink2)
                    OutlinedTextField(urlText, { urlText = it }, Modifier.fillMaxWidth().padding(vertical = 8.dp), singleLine = true,
                        textStyle = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace), shape = RoundedCornerShape(14.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        GhostButton(stringResource(R.string.reset), Modifier.weight(1f)) { urlText = com.pocketreo.app.core.ReoViewModel.DEFAULT_UPDATE_URL; vm.setUpdateUrl(urlText) }
                        BigButton(stringResource(R.string.save), Modifier.weight(1f)) { vm.setUpdateUrl(urlText.trim()); vm.checkForUpdate(); vm.notice.value = PetEvent.Notice(R.string.server_saved) }
                    }
                }
                SectionLabel(stringResource(R.string.sec_dev_limits))
                Text(stringResource(R.string.dev_limits_body), style = MaterialTheme.typography.bodySmall, color = c.ink3, modifier = Modifier.padding(horizontal = 6.dp))
                Spacer(Modifier.height(40.dp).navigationBarsPadding())
            }
        }
    }
    if (confirm) AlertDialog(onDismissRequest = { confirm = false }, containerColor = c.card,
        icon = { Icon(Icons.Rounded.Warning, null, tint = c.peach) },
        title = { Text(stringResource(R.string.dev_confirm_title), color = c.ink) },
        text = { Text(stringResource(R.string.dev_confirm_body), color = c.ink2) },
        confirmButton = { TextButton({ vm.setDevMode(true); confirm = false }) { Text(stringResource(R.string.turn_on), color = c.pinkDeep) } },
        dismissButton = { TextButton({ confirm = false }) { Text(stringResource(R.string.cancel), color = c.ink2) } })
}

@Composable
fun LogScreen(onBack: () -> Unit) {
    val c = Reo.c
    val vm = LocalVm.current
    val log by vm.protocolLog.collectAsStateWithLifecycle()
    val state = rememberLazyListState()
    LaunchedEffect(log.size) { if (log.isNotEmpty()) state.animateScrollToItem(log.size - 1) }
    Column(Modifier.fillMaxSize().background(Color(0xFF0E0B10))) {
        androidx.compose.runtime.CompositionLocalProvider(com.pocketreo.app.ui.theme.LocalReo provides com.pocketreo.app.ui.theme.DarkReo) {
            TopBar(stringResource(R.string.protocol_log), onBack)
        }
        LazyColumn(Modifier.fillMaxSize().padding(horizontal = 12.dp).horizontalScroll(rememberScrollState()), state) {
            items(log) { l ->
                Text(l, fontFamily = FontFamily.Monospace, fontSize = 11.sp, color = when {
                    "notify" in l -> Color(0xFF7FD6FF); "write" in l -> Color(0xFFFF9EBB); "rejected" in l || "failed" in l -> Color(0xFFFF6B6E); else -> Color(0xFFB8AFC0) },
                    modifier = Modifier.padding(vertical = 2.dp))
            }
            item { Spacer(Modifier.height(40.dp).navigationBarsPadding()) }
        }
    }
}
