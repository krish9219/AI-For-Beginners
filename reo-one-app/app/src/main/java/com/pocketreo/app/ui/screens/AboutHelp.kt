package com.pocketreo.app.ui.screens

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
            TopBar("About this pet", onBack)
            Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 18.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                PetDevice(width = 220.dp) { o, _ ->
                    screens.text(o, 1, 9, "About Pocket Reo"); screens.text(o, 1, 22, "A pocket pet for two."); screens.text(o, 1, 32, "Pair it with a friend,")
                    screens.text(o, 1, 42, "chat, swap faces, play"); screens.text(o, 1, 52, "- no phone, Wi-Fi or"); screens.text(o, 1, 62, "account needed.")
                }
                Text("Pocket Reo", style = MaterialTheme.typography.headlineMedium, color = c.ink)
                Text("Model PR-1 · a keychain pet for two", style = MaterialTheme.typography.bodyMedium, color = c.ink2)
                Spacer(Modifier.height(8.dp))
                InfoCard("Device", Icons.Rounded.Pets, c.pinkDeep, listOf(
                    "Model" to "Pocket Reo PR-1",
                    "Firmware" to (p?.info?.version?.toString() ?: "—"),
                    "Hardware revision" to (p?.info?.hw?.toString() ?: "—"),
                    "Bluetooth address" to (if (link.demo) "Demo pet" else link.address.ifBlank { "—" }),
                ))
                InfoCard("Hardware", Icons.Rounded.Memory, c.sky, listOf(
                    "Chip" to "ESP32-C3 (RISC-V)", "Flash" to "4 MB · two update slots",
                    "Screen" to "0.96\" OLED, 128 × 64", "Motion" to "MPU-6050 accelerometer",
                    "Touch" to "Capacitive (TTP223)", "Radios" to "Bluetooth LE + ESP-NOW",
                    "Battery" to "3.7 V LiPo, 600 mAh", "Charging" to "USB-C, 5 V",
                ))
                InfoCard("Status", Icons.Rounded.MonitorHeart, c.mint, listOf(
                    "Battery" to (p?.status?.let { "${it.batteryPct}%" + if (it.batteryMv > 0) "  ${"%.2f".format(it.batteryMv / 1000.0)} V" else "" } ?: "—"),
                    "Charging" to (p?.status?.let { when (it.charge) { ChargeState.Full -> "Fully charged"; ChargeState.Charging -> "Charging"; else -> "Not charging" } } ?: "—"),
                    "Power mode" to (p?.status?.let { it.effectiveMode.title + if (it.autoLevel > 0) " (auto)" else "" } ?: "—"),
                    "Messages on pet" to (p?.status?.inboxCount?.toString() ?: "—"),
                    "Update slot size" to (p?.info?.maxSize?.let { "${it / 1024} KB" } ?: "—"),
                ))
                InfoCard("Pairing", Icons.Rounded.Favorite, c.peach, if (p?.status?.paired == true) listOf(
                    "Relationship" to p.settings.relation.label,
                    "Since" to (if (p.status.pairingDate > 0) SimpleDateFormat("d MMM yyyy", Locale.getDefault()).format(Date(p.status.pairingDate * 1000)) else "—"),
                    "Games" to "Won ${p.status.wins} · Lost ${p.status.losses}",
                ) else listOf("Paired" to "Not yet · shake both pets to pair"))
                InfoCard("Legal and developer", Icons.Rounded.Gavel, c.plum, listOf(
                    "Certification" to "Pending (BIS / WPC not yet issued)",
                    "Developer mode" to (if (p?.info?.devMode == true) "On" else "Off"),
                    "Developer key" to (if (p?.info?.devKey == true) "Enrolled" else "None"),
                ))
                InfoCard("Reo One app", Icons.Rounded.PhoneAndroid, c.pinkDeep, listOf(
                    "Version" to "${BuildConfig.VERSION_NAME} (${BuildConfig.VERSION_CODE})",
                    "Protocol" to "Pocket Reo BLE v3.2",
                    "Open-source" to "AndroidX & Jetpack Compose (Apache 2.0), Nunito font (SIL OFL 1.1), U8g2 fonts (BSD-2)",
                ))
                Text("Made with care for people who miss each other.", style = MaterialTheme.typography.bodySmall, color = c.ink3, modifier = Modifier.padding(16.dp).navigationBarsPadding())
            }
        }
    }
}

@Composable
private fun InfoCard(title: String, icon: ImageVector, tint: Color, rows: List<Pair<String, String>>) {
    val c = Reo.c
    ReoCard(Modifier.fillMaxWidth().padding(vertical = 6.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            IconBubble(icon, tint, 36.dp); Spacer(Modifier.width(10.dp))
            Text(title, style = MaterialTheme.typography.titleMedium, color = c.ink)
        }
        Spacer(Modifier.height(8.dp))
        rows.forEach { (k, v) ->
            Row(Modifier.fillMaxWidth().padding(vertical = 5.dp)) {
                Text(k, style = MaterialTheme.typography.bodyMedium, color = c.ink2, modifier = Modifier.weight(0.42f))
                Text(v, style = MaterialTheme.typography.bodyMedium, color = c.ink, modifier = Modifier.weight(0.58f), textAlign = TextAlign.End)
            }
        }
    }
}

private data class Topic(val icon: ImageVector, val title: String, val body: String)

private val topics = listOf(
    Topic(Icons.Rounded.Bluetooth, "Connecting your pet to this phone",
        "1. Slide the switch ON and tap your pet to wake it.\n2. Hold to open the Menu, then Settings → App Pair.\n3. In Reo One, open My Reo → Connect, pick your pet and type the 6-digit code shown on its screen.\n\n" +
        "The App Pair window stays open while you use the app and closes 30 seconds after you stop, so your pet can go back to sleep and save power."),
    Topic(Icons.Rounded.Favorite, "Pairing two pets",
        "Hold both pets close and shake them gently. They pair over their own radio (no phone needed) and remember each other. " +
        "Pick a relationship (Friends, Siblings, Couple or Rivals) and both pets show it."),
    Topic(Icons.Rounded.ChatBubble, "How messages travel",
        "Your phone → your pet (Bluetooth) → your pair's pet (ESP-NOW radio). Messages are up to 22 characters: letters, numbers and punctuation. " +
        "A sleeping pet wakes briefly to listen: in Normal a message usually arrives in a few seconds, in Deep saver it can take up to 20 seconds. " +
        "If the other pet doesn't answer within about 22 seconds you'll see “Not delivered”. Your pet keeps its last 8 messages; the app keeps the whole conversation."),
    Topic(Icons.Rounded.BatteryChargingFull, "Charging and battery care",
        "Charge through the pet's USB-C port with any phone charger. Turn the switch OFF while charging and the pet shows a charging screen like a switched-off phone. " +
        "Charge when it reaches about 20%. Don't leave it in a hot car or in direct sun. If the pet ever gets hot, swells or smells unusual, unplug it, stop using it and contact the seller."),
    Topic(Icons.Rounded.Eco, "Making the battery last",
        "Normal lasts about 2 days, Battery saver 3–4 days and Deep saver up to about 10 days. Auto saver switches to a saver mode at 20% and 10% and goes back to your choice on the charger."),
    Topic(Icons.Rounded.SystemUpdate, "Software updates",
        "Updates come through this app. For safety your pet only updates while it's switched ON, on the charger and at least 50% charged. " +
        "Every update is signed and checked twice; if anything goes wrong your pet rolls back to the previous version on its own."),
    Topic(Icons.Rounded.Build, "Something's not right",
        "Pet not found: open App Pair again and keep it within a metre of your phone.\nCode rejected: in Android Bluetooth settings forget “Pocket Reo”, then connect again.\n" +
        "Touch doesn't work: check the switch is ON (touch is disabled when OFF).\nMessages not delivered: the other pet may be off, out of range or its battery is flat."),
    Topic(Icons.Rounded.VerifiedUser, "Warranty and safety",
        "Pocket Reo contains a lithium battery and small parts: not for children under 14. Keep away from water. " +
        "Warranty terms are given by the seller you bought from; keep your order details."),
)

@Composable
fun HelpScreen(onBack: () -> Unit) {
    val c = Reo.c
    var open by remember { mutableIntStateOf(0) }
    Box(Modifier.fillMaxSize()) {
        BlobBackground()
        Column(Modifier.fillMaxSize()) {
            TopBar("Help and care", onBack)
            Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 18.dp)) {
                topics.forEachIndexed { i, t ->
                    val exp = open == i
                    val rot by animateFloatAsState(if (exp) 180f else 0f, label = "r")
                    ReoCard(Modifier.fillMaxWidth().padding(vertical = 5.dp), onClick = { open = if (exp) -1 else i }) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            IconBubble(t.icon, listOf(c.pinkDeep, c.peach, c.sky, c.mint)[i % 4], 38.dp)
                            Spacer(Modifier.width(12.dp))
                            Text(t.title, style = MaterialTheme.typography.titleMedium, color = c.ink, modifier = Modifier.weight(1f))
                            Icon(Icons.Rounded.ExpandMore, null, tint = c.ink3, modifier = Modifier.rotate(rot))
                        }
                        AnimatedVisibility(exp) {
                            Text(t.body, style = MaterialTheme.typography.bodyMedium, color = c.ink2, modifier = Modifier.padding(top = 10.dp))
                        }
                    }
                }
                Spacer(Modifier.height(40.dp).navigationBarsPadding())
            }
        }
    }
}
