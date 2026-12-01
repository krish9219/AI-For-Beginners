package com.pocketreo.app.ui.screens

import androidx.compose.animation.animateContentSize
import com.pocketreo.app.R
import androidx.compose.ui.res.stringResource
import androidx.compose.animation.*
import androidx.compose.animation.core.*
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.pocketreo.app.BuildConfig
import com.pocketreo.app.core.ChargeState
import com.pocketreo.app.ui.LocalScreens
import com.pocketreo.app.ui.LocalVm
import com.pocketreo.app.ui.components.*
import com.pocketreo.app.ui.theme.Reo
import java.text.SimpleDateFormat
import java.util.*

@Composable
fun AboutScreen(onBack: () -> Unit) {
    val c = Reo.c
    val vm = LocalVm.current
    val screens = LocalScreens.current
    val pet by vm.pet.collectAsStateWithLifecycle()
    val last by vm.lastPet.collectAsStateWithLifecycle()
    val link by vm.linkState.collectAsStateWithLifecycle()
    val p = pet ?: last
    Box(Modifier.fillMaxSize()) {
        BlobBackground()
        Column(Modifier.fillMaxSize()) {
            TopBar(stringResource(R.string.about_title), onBack)
            Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 18.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                PetDevice(width = PetSize.Hero) { o, _ ->
                    screens.text(o, 1, 9, "About Pocket Reo"); screens.text(o, 1, 22, "A pocket pet for two."); screens.text(o, 1, 32, "Pair it with a friend,")
                    screens.text(o, 1, 42, "chat, swap faces, play"); screens.text(o, 1, 52, "- no phone, Wi-Fi or"); screens.text(o, 1, 62, "account needed.")
                }
                Text("Pocket Reo", style = MaterialTheme.typography.headlineMedium, color = c.ink)
                Text(stringResource(R.string.about_tagline), style = MaterialTheme.typography.bodyMedium, color = c.ink2)
                Spacer(Modifier.height(8.dp))
                InfoCard(0, stringResource(R.string.sec_device), Icons.Rounded.Pets, c.pinkDeep, listOf(
                    stringResource(R.string.info_model) to "Pocket Reo PR-1",
                    stringResource(R.string.info_software) to (p?.info?.version?.toString() ?: "—"),
                    stringResource(R.string.info_hw_version) to (p?.info?.hw?.toString() ?: "—"),
                    stringResource(R.string.info_bt_address) to (if (link.demo) stringResource(R.string.demo_pet) else link.address.ifBlank { "—" }),
                ))
                InfoCard(1, stringResource(R.string.sec_inside), Icons.Rounded.AutoAwesome, c.sky, listOf(
                    stringResource(R.string.info_display) to stringResource(R.string.info_display_v),
                    stringResource(R.string.info_battery) to stringResource(R.string.info_battery_v),
                    stringResource(R.string.info_connect) to stringResource(R.string.info_connect_v),
                    stringResource(R.string.info_sensors) to stringResource(R.string.info_sensors_v),
                    stringResource(R.string.info_updates) to stringResource(R.string.info_updates_v),
                ))
                InfoCard(2, stringResource(R.string.sec_status), Icons.Rounded.MonitorHeart, c.mint, listOf(
                    stringResource(R.string.battery) to (p?.status?.let { "${it.batteryPct}%" } ?: "—"),
                    stringResource(R.string.info_charging) to (p?.status?.let { stringResource(when (it.charge) { ChargeState.Full -> R.string.fully_charged
                        ChargeState.Charging -> R.string.battery_charging; else -> R.string.not_charging }) } ?: "—"),
                    stringResource(R.string.power_mode) to (p?.status?.let { if (it.autoLevel > 0) stringResource(R.string.mode_auto, stringResource(it.effectiveMode.title))
                        else stringResource(it.effectiveMode.title) } ?: "—"),
                    stringResource(R.string.info_messages_on_pet) to (p?.status?.inboxCount?.toString() ?: "—"),
                ))
                InfoCard(3, stringResource(R.string.sec_pairing), Icons.Rounded.Favorite, c.peach, if (p?.status?.paired == true) listOf(
                    stringResource(R.string.relationship) to stringResource(p.settings.relation.label),
                    stringResource(R.string.info_since) to (if (p.status.pairingDate > 0) java.text.DateFormat.getDateInstance(java.text.DateFormat.MEDIUM).format(Date(p.status.pairingDate * 1000)) else "—"),
                    stringResource(R.string.info_games) to stringResource(R.string.games_won_lost, p.status.wins, p.status.losses),
                ) else listOf(stringResource(R.string.partner_paired) to stringResource(R.string.not_paired_yet)))
                InfoCard(4, stringResource(R.string.sec_legal), Icons.Rounded.Gavel, c.plum, listOf(
                    stringResource(R.string.info_certification) to stringResource(R.string.cert_pending),
                    stringResource(R.string.info_dev_mode) to stringResource(if (p?.info?.devMode == true) R.string.on else R.string.off),
                    stringResource(R.string.dev_key) to stringResource(if (p?.info?.devKey == true) R.string.dev_key_enrolled else R.string.none),
                ))
                InfoCard(5, stringResource(R.string.sec_app_info), Icons.Rounded.PhoneAndroid, c.pinkDeep, listOf(
                    stringResource(R.string.info_version) to "${BuildConfig.VERSION_NAME} (${BuildConfig.VERSION_CODE})",
                    stringResource(R.string.info_open_source) to stringResource(R.string.info_open_source_v),
                ))
                Text(stringResource(R.string.about_footer), style = MaterialTheme.typography.bodySmall, color = c.ink3, modifier = Modifier.padding(16.dp).navigationBarsPadding(),
                    textAlign = TextAlign.Center)
            }
        }
    }
}

@Composable
private fun InfoCard(index: Int, title: String, icon: ImageVector, tint: Color, rows: List<Pair<String, String>>) {
    val c = Reo.c
    ReoCard(Modifier.fillMaxWidth().padding(vertical = 6.dp).stagger(index)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            IconBubble(icon, tint, 36.dp); Spacer(Modifier.width(10.dp))
            Text(title, style = MaterialTheme.typography.titleMedium, color = c.ink)
        }
        Spacer(Modifier.height(8.dp))
        rows.forEach { (k, v) ->
            Row(Modifier.fillMaxWidth().padding(vertical = 5.dp)) {
                Text(k, style = MaterialTheme.typography.bodyMedium, color = c.ink2, modifier = Modifier.weight(0.42f).padding(end = 8.dp))
                Text(v, style = MaterialTheme.typography.bodyMedium, color = c.ink, modifier = Modifier.weight(0.58f), textAlign = TextAlign.End)
            }
        }
    }
}

private data class Topic(val icon: ImageVector, val title: Int, val body: Int)

private val topics = listOf(
    Topic(Icons.Rounded.Bluetooth, R.string.h_connect_t, R.string.h_connect_b),
    Topic(Icons.Rounded.Favorite, R.string.h_pair_t, R.string.h_pair_b),
    Topic(Icons.Rounded.ChatBubble, R.string.h_msg_t, R.string.h_msg_b),
    Topic(Icons.Rounded.BatteryChargingFull, R.string.h_charge_t, R.string.h_charge_b),
    Topic(Icons.Rounded.Eco, R.string.h_battery_t, R.string.h_battery_b),
    Topic(Icons.Rounded.SystemUpdate, R.string.h_update_t, R.string.h_update_b),
    Topic(Icons.Rounded.Radar, R.string.h_find_t, R.string.h_find_b),
    Topic(Icons.Rounded.Nfc, R.string.h_nfc_t, R.string.h_nfc_b),
    Topic(Icons.Rounded.Build, R.string.h_trouble_t, R.string.h_trouble_b),
    Topic(Icons.Rounded.VerifiedUser, R.string.h_safety_t, R.string.h_safety_b),
)

@Composable
fun HelpScreen(onBack: () -> Unit) {
    val c = Reo.c
    var open by remember { mutableIntStateOf(0) }
    Box(Modifier.fillMaxSize()) {
        BlobBackground()
        Column(Modifier.fillMaxSize()) {
            TopBar(stringResource(R.string.help_title), onBack)
            Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 18.dp)) {
                topics.forEachIndexed { i, t ->
                    val exp = open == i
                    val rot by animateFloatAsState(if (exp) 180f else 0f, label = "r")
                    ReoCard(Modifier.fillMaxWidth().padding(vertical = 5.dp).stagger(i).animateContentSize(spring(0.8f, 320f)), onClick = { open = if (exp) -1 else i }) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            IconBubble(t.icon, listOf(c.pinkDeep, c.peach, c.sky, c.mint)[i % 4], 38.dp)
                            Spacer(Modifier.width(12.dp))
                            Text(stringResource(t.title), style = MaterialTheme.typography.titleMedium, color = c.ink, modifier = Modifier.weight(1f))
                            Icon(Icons.Rounded.ExpandMore, null, tint = c.ink3, modifier = Modifier.rotate(rot))
                        }
                        AnimatedVisibility(exp) {
                            Text(stringResource(t.body), style = MaterialTheme.typography.bodyMedium, color = c.ink2, modifier = Modifier.padding(top = 10.dp))
                        }
                    }
                }
                Spacer(Modifier.height(40.dp).navigationBarsPadding())
            }
        }
    }
}
