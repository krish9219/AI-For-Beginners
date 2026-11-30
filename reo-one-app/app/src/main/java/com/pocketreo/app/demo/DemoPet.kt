package com.pocketreo.app.demo

import com.pocketreo.app.core.*
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.*
import java.security.MessageDigest
import kotlin.random.Random

/**
 * The demo pet: a software Pocket Reo that runs the same rules as the firmware and speaks the same byte frames
 * (every write is validated with the firmware's checks; every status is encoded and decoded through the codec).
 * It stands in for the hardware until real units exist. Physical things (charger, switch, the partner pet)
 * are driven from the Demo controls sheet.
 */
class DemoPet(private val scope: CoroutineScope, startVersion: FwVersion = FwVersion.parse("3.1.0")) : PetLink {
    private val _link = MutableStateFlow(LinkState(LinkPhase.Connecting, demo = true, deviceName = "Pocket Reo (demo)", address = "DE:M0:RE:00:00:01"))
    private val _pet = MutableStateFlow<PetSnapshot?>(null)
    private val _inbox = MutableStateFlow<List<ChatMessage>>(emptyList())
    private val _events = MutableSharedFlow<PetEvent>(extraBufferCapacity = 32)
    private val _ota = MutableStateFlow<OtaProgress?>(null)
    private val _log = MutableStateFlow<List<String>>(emptyList())
    override val link = _link.asStateFlow()
    override val pet = _pet.asStateFlow()
    override val inbox = _inbox.asStateFlow()
    override val events = _events.asSharedFlow()
    override val ota = _ota.asStateFlow()
    override val log = _log.asStateFlow()

    // ---- the simulated pet's flash + sensors
    private var version = startVersion
    private var face = 0; private var girl = false; private var relation = 2; private var vibration = true; private var light = 2
    private var sound = true; private var motionWakeOff = false; private var msgQuiet = false; private var autoSaverOff = false
    private var powerMode = PowerMode.Normal; private var devMode = false; private var devKey: ByteArray? = null
    private var battery = 64.0; private var usb = false; private var switchOn = true; private var full = false
    private var wins = 7; private var losses = 5
    private val pairingDate = System.currentTimeMillis() / 1000 - 23L * 86400 - 5 * 3600
    private var partnerAwake = true
    private var mood = -1; private var moodUntil = 0L
    private var autoLevel = 0
    private var findOff = false; private var ringUntil = 0L
    val ringing get() = System.currentTimeMillis() < ringUntil
    private var otaJob: Job? = null
    private val history = ArrayList<ChatMessage>()

    val controls = Controls()

    inner class Controls {
        val charger = MutableStateFlow(false)
        val switch = MutableStateFlow(true)
        val partnerAwake = MutableStateFlow(true)
        fun setCharger(on: Boolean) { usb = on; if (!on) full = false; charger.value = on; log("demo: charger ${if (on) "plugged in" else "unplugged"}"); publish() }
        fun setSwitch(on: Boolean) { switchOn = on; switch.value = on; log("demo: switch ${if (on) "ON" else "OFF"}"); publish() }
        fun setBattery(pct: Int) { battery = pct.toDouble(); full = false; publish() }
        fun setPartnerAwake(on: Boolean) { this@DemoPet.partnerAwake = on; partnerAwake.value = on; publish() }
        fun partnerSays(text: String? = null, faceId: Int? = null) = scope.launch { receive(text, faceId) }
        fun winGame(win: Boolean) { if (win) wins++ else losses++; publish() }
    }

    init {
        // Seed a believable conversation from "yesterday" so the app is never empty in the demo.
        val now = System.currentTimeMillis()
        seed(now - 26 * 3600_000L, false, "Good morning")
        seed(now - 26 * 3600_000L + 90_000, true, "Good morning")
        seed(now - 25 * 3600_000L, false, null, 3)
        seed(now - 20 * 3600_000L, true, "Wanna play?")
        seed(now - 20 * 3600_000L + 40_000, false, "Rematch?")
        seed(now - 3 * 3600_000L, false, "Thinking of you")
        scope.launch {
            log("demo: advertising da7e1200 · App Pair window open")
            delay(650); _link.value = _link.value.copy(phase = LinkPhase.Pairing, detail = com.pocketreo.app.R.string.d_enter_code)
            delay(700); _link.value = _link.value.copy(phase = LinkPhase.Syncing, detail = com.pocketreo.app.R.string.d_setting_up)
            log("demo: bonded (LE Secure Connections) · MTU 247")
            delay(500); syncClock(); publish()
            _link.value = _link.value.copy(phase = LinkPhase.Connected, detail = 0)
            tick()
        }
    }

    private var seedId = 0x5EED0000L
    private fun seed(t: Long, sent: Boolean, text: String?, f: Int = 0) {
        history += ChatMessage(++seedId, sent, text == null, f, text ?: "", t,
            if (sent) Delivery.Delivered else Delivery.Received, read = true)
        _inbox.value = history.toList()
    }

    private fun log(s: String) { _log.value = (_log.value + "${ts()} $s").takeLast(300) }
    private fun ts() = java.text.SimpleDateFormat("HH:mm:ss.SSS", java.util.Locale.US).format(java.util.Date())
    private fun hex(b: ByteArray) = b.joinToString(" ") { "%02x".format(it) }

    private suspend fun tick() {
        var n = 0
        while (scope.isActive) {
            delay(1000); n++
            // drain / charge: the per-mode ratios of tools/battery_modes.py, sped up ~15x so the demo visibly changes
            val drainPerSec = when (effMode()) { PowerMode.Normal -> 0.0083; PowerMode.Saver -> 0.0047; PowerMode.Deep -> 0.0015; PowerMode.AlwaysOn -> 0.05 }
            if (usb) { battery = (battery + 0.25).coerceAtMost(100.0); if (battery >= 99.9) full = true }
            else if (otaJob?.isActive != true) battery = (battery - drainPerSec).coerceAtLeast(1.0)
            if (usb) autoLevel = 0 else { val p = battery.toInt(); if (p <= 10) autoLevel = 2 else if (p <= 20 && autoLevel < 1) autoLevel = 1 }
            if (n % 3 == 0) publish()
        }
    }

    private fun effMode(): PowerMode {
        val u = if (powerMode == PowerMode.AlwaysOn && !devMode) PowerMode.Normal else powerMode
        if (u == PowerMode.AlwaysOn || autoSaverOff) return u
        return PowerMode.entries[maxOf(u.ordinal, autoLevel)]
    }

    private fun idle() = otaJob?.isActive != true && history.none { it.delivery == Delivery.Sending }

    private fun infoNow(): Ota.Info {
        val env = Ota.Env(battery.toInt(), usb, switchOn, idle(), authorized = true)
        return Ota.Info(version, Ota.HW_REV, battery.toInt(), usb, switchOn, devMode, devKey != null, env.idle,
            Ota.preconditions(env) == Ota.Err.Ok, 0x1E0000, Ota.Err.Ok)
    }

    private fun publish() {
        val clock = System.currentTimeMillis() / 1000
        // Everything goes through the real codecs, exactly as the BLE link would receive it.
        val s12 = SettingsFrame.build(0x3f, face, girl, relation, vibration, light, clock).also {
            it[7] = (1 or 2 or (if (sound) 8 else 0)).toByte()
        }
        val charge = when { usb && full -> ChargeState.Full; usb -> ChargeState.Charging; else -> ChargeState.NotCharging }
        val shown = if (System.currentTimeMillis() < moodUntil && mood >= 0) mood else face
        val st = ExtFrame.Status(battery.toInt(), (3300 + battery * 9).toInt(), usb, charge, switchOn, true, devMode, battery <= 15,
            history.any { it.delivery == Delivery.Sending }, powerMode, effMode(), autoLevel, sound, motionWakeOff, msgQuiet, autoSaverOff,
            history.count { !it.sent && !it.read }, minOf(history.size, 8), pairingDate, wins, losses, partnerAwake, shown, findOff, ringing)
        val settings = SettingsFrame.parse(s12)!!
        val status = ExtFrame.parse(ExtFrame.encode(st))!!
        val info = Ota.parseInfo(Ota.encodeInfo(infoNow()))!!
        _pet.value = PetSnapshot(settings, status, info, System.currentTimeMillis())
    }

    private fun syncClock() = log("demo: clock synced from phone")

    override suspend fun refresh() { delay(250); publish() }

    override suspend fun writeSettings(frame: ByteArray): Boolean {
        log("write 1201: ${hex(frame)}")
        if (!SettingsFrame.valid(frame)) { log("demo: frame rejected (validWrite)"); return false }
        val m = frame[1].toInt()
        if (m and 1 != 0) { face = frame[2].toInt(); mood = -1 }
        if (m and 2 != 0) girl = frame[3].toInt() == 1
        if (m and 4 != 0) relation = frame[4].toInt()
        if (m and 8 != 0) vibration = frame[5].toInt() == 1
        if (m and 16 != 0) light = frame[6].toInt()
        delay(120); publish(); return true
    }

    override suspend fun writeExt(frame: ByteArray): Boolean {
        log("write 1202: ${hex(frame)}")
        if (frame.size == 2 && frame[0] == 0xF1.toByte() && frame[1] in 1..FindFrame.RING_MAX_S) {   // Find my Reo: ring
            ringUntil = System.currentTimeMillis() + frame[1] * 1000L; log("demo: ringing for ${frame[1]} s"); publish()
            scope.launch { delay(frame[1] * 1000L + 50); publish() }
            return true
        }
        if (frame.size == 2 && frame[0] == 0xF0.toByte() && frame[1].toInt() == 0) { ringUntil = 0; log("demo: ring stopped"); publish(); return true }
        if (!ExtFrame.validWrite(frame)) { log("demo: frame rejected"); return false }
        val m = frame[1].toInt()
        if (m and 1 != 0 && (frame[2] < 3 || devMode)) powerMode = PowerMode.entries[frame[2].toInt()]
        if (m and 2 != 0) sound = frame[3].toInt() == 1
        if (m and 4 != 0) motionWakeOff = frame[4].toInt() == 1
        if (m and 8 != 0) msgQuiet = frame[5].toInt() == 1
        if (m and 16 != 0) autoSaverOff = frame[6].toInt() == 1
        if (m and 32 != 0) findOff = frame[7].toInt() == 1
        delay(120); publish(); return true
    }

    override suspend fun sendText(text: String) = send(MsgFrame.sendText(text))
    override suspend fun sendFace(face: Int) = send(MsgFrame.sendFace(face))

    private suspend fun send(cmd: ByteArray): Boolean {
        log("write 1203: ${hex(cmd)}")
        if (history.any { it.delivery == Delivery.Sending }) { _events.emit(PetEvent.Notice(MsgFrame.sendErrorText(3), true)); return false }
        val isFace = cmd[1].toInt() == 1
        val text = if (isFace) "" else MsgFrame.sanitize(String(cmd, 3, cmd.size - 3, Charsets.US_ASCII))
        val msg = ChatMessage(Random.nextLong(1, Long.MAX_VALUE), true, isFace, cmd[2].toInt(), text, System.currentTimeMillis(), Delivery.Sending)
        history += msg; _inbox.value = history.toList(); publish()
        log("notify 1203: 93 00 · pet is sending over ESP-NOW")
        scope.launch {
            // Delivery time follows the partner's listen period (3 s Normal); asleep partner -> no ack within 21.6 s.
            if (partnerAwake) delay(Random.nextLong(600, 3200)) else delay(21_600)
            replace(msg.id) { it.copy(delivery = if (partnerAwake) Delivery.Delivered else Delivery.NotDelivered) }
            log("notify 1203: 92 · ${if (partnerAwake) "delivered (ack)" else "not delivered (no ack in 21.6 s)"}")
            if (partnerAwake) {
                _events.emit(PetEvent.Delivered(msg.id))
                delay(Random.nextLong(2500, 6000))
                if (Random.nextInt(100) < 85) reply(msg)
            } else _events.emit(PetEvent.Notice(com.pocketreo.app.R.string.n_not_delivered, true))
        }
        return true
    }

    private suspend fun reply(to: ChatMessage) {
        val t = to.text.lowercase()
        val (text, faceId) = when {
            to.isFace -> if (Random.nextBoolean()) null to listOf(0, 3, 9, 22, 27).random() else "Ha ha ha" to null
            "love" in t || "miss" in t || "hug" in t -> listOf("Love you", "Miss you", "Big hug!").random() to null
            "play" in t || "rematch" in t -> listOf("Rematch?", "Come play!", "You win!").random() to null
            "morning" in t -> "Good morning" to null
            "night" in t || "sleepy" in t -> "Good night" to null
            "hungry" in t -> null to 12
            "sorry" in t -> "Big hug!" to null
            else -> listOf("Yay!", "Smile!", "Ha ha ha", "Thinking of you", "On my way").random() to null
        }
        receive(text, faceId)
    }

    private suspend fun receive(text: String?, faceId: Int?) {
        val msg = ChatMessage(Random.nextLong(1, Long.MAX_VALUE), false, faceId != null, faceId ?: 0, text?.let { MsgFrame.sanitize(it) } ?: "",
            System.currentTimeMillis(), Delivery.Received, read = false)
        history += msg; _inbox.value = history.toList()
        if (faceId != null) { mood = faceId; moodUntil = System.currentTimeMillis() + 6000 }
        log("notify 1203: 91 · new message from partner")
        publish(); _events.emit(PetEvent.Message(msg))
    }

    private fun replace(id: Long, f: (ChatMessage) -> ChatMessage) {
        val i = history.indexOfFirst { it.id == id }; if (i >= 0) history[i] = f(history[i]); _inbox.value = history.toList(); publish()
    }

    override suspend fun markRead() {
        for (i in history.indices) if (!history[i].sent) history[i] = history[i].copy(read = true)
        _inbox.value = history.toList(); publish()
    }

    override suspend fun dev(cmd: ByteArray): Boolean {
        log("write 1304: ${hex(cmd.copyOfRange(0, minOf(cmd.size, 8)))}${if (cmd.size > 8) " …" else ""}")
        when {
            cmd.size == 2 && cmd[0].toInt() == 0x10 -> { devMode = cmd[1].toInt() != 0; if (!devMode && powerMode == PowerMode.AlwaysOn) powerMode = PowerMode.Normal }
            cmd.size == 66 && cmd[0].toInt() == 0x11 && cmd[1].toInt() == 4 -> if (devMode) devKey = cmd.copyOfRange(1, 66) else return false
            cmd.size == 1 && cmd[0].toInt() == 0x12 -> devKey = null
            else -> return false
        }
        delay(150); publish(); return true
    }

    /** The pet's OTA receiver, rule for rule (ota_core.h): preconditions, manifest, signature, streamed hash, probation boot. */
    override fun startOta(pkg: OtaPackage) {
        if (otaJob?.isActive == true) return
        otaJob = scope.launch {
            val total = pkg.firmwareSize.toLong()
            _ota.value = OtaProgress(OtaPhase.Preparing, 0, total)
            log("write 1301: 01 + manifest(52) + signature(64)")
            delay(700)
            val info = infoNow()
            var e = Ota.preconditions(Ota.Env(info.batteryPct, usb, switchOn, true, true))
            if (e == Ota.Err.Ok) e = pkg.check(version, info.maxSize, devMode, devKey != null)
            if (e == Ota.Err.Ok) {
                val key = if (pkg.manifest.keyId == 1) devKey else OtaPackage.VENDOR_PUBKEY
                if (key == null || !pkg.signatureValid(key)) e = Ota.Err.BadSignature
            }
            log("notify 1301: 81 ${"%02x".format(e.ordinal)} · BEGIN ${e.text}")
            if (e != Ota.Err.Ok) { _ota.value = OtaProgress(OtaPhase.Failed, 0, total, error = e); return@launch }
            val fw = pkg.firmware; val sha = MessageDigest.getInstance("SHA-256")
            val chunk = 242; var off = 0; val t0 = System.currentTimeMillis(); var seq = 0
            val rate = 34_000.0   // bytes/s: middle of the 17-49 kB/s range reported for ESP32 BLE links
            while (off < fw.size) {
                if (!usb) { fail(Ota.Err.ChargerRemoved, off.toLong(), total); return@launch }
                if (!switchOn) { fail(Ota.Err.Aborted, off.toLong(), total); return@launch }
                val n = minOf(chunk * 24, fw.size - off)
                sha.update(fw, off, n); off += n; seq += (n + chunk - 1) / chunk
                delay((n / rate * 1000).toLong().coerceAtLeast(1))
                val el = (System.currentTimeMillis() - t0) / 1000.0
                _ota.value = OtaProgress(OtaPhase.Sending, off.toLong(), total, off / el.coerceAtLeast(0.05))
                if (seq and 63 < 24) log("notify 1301: 82 · ${off / 1024} KB received")
            }
            log("write 1301: 02 (END)")
            _ota.value = OtaProgress(OtaPhase.Verifying, total, total)
            delay(1400)
            if (!sha.digest().contentEquals(pkg.manifest.sha256)) { fail(Ota.Err.HashMismatch, total, total); return@launch }
            log("notify 1301: 83 00 · hash ok, installing · restarting into ${pkg.manifest.version}")
            _ota.value = OtaProgress(OtaPhase.Restarting, total, total)
            _link.value = _link.value.copy(phase = LinkPhase.Disconnected, detail = com.pocketreo.app.R.string.d_restarting)
            delay(2600)
            version = pkg.manifest.version
            _link.value = _link.value.copy(phase = LinkPhase.Syncing, detail = com.pocketreo.app.R.string.d_setting_up)
            delay(1200)
            log("demo: new firmware ${pkg.manifest.version} confirmed after 8 s probation (rollback cancelled)")
            _link.value = _link.value.copy(phase = LinkPhase.Connected, detail = 0)
            publish()
            _ota.value = OtaProgress(OtaPhase.Done, total, total)
        }
    }

    private fun fail(e: Ota.Err, sent: Long, total: Long) {
        log("notify 1301: 83 ${"%02x".format(e.ordinal)} · ${e.text}")
        _ota.value = OtaProgress(OtaPhase.Failed, sent, total, error = e)
    }

    override fun abortOta() {
        if (otaJob?.isActive == true) { otaJob?.cancel(); log("write 1301: 03 (ABORT)"); _ota.value = _ota.value?.copy(phase = OtaPhase.Failed, error = Ota.Err.Aborted) }
    }

    fun clearOta() { _ota.value = null }

    fun touch() {
        mood = listOf(0, 2, 3, 14, 22, 23).random(); moodUntil = System.currentTimeMillis() + 2500; publish()
    }

    override fun close() { otaJob?.cancel() }
}
