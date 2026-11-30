package com.pocketreo.app.core

import java.util.UUID

/**
 * Byte-exact mirror of the Pocket Reo firmware's BLE protocol (pocket-reo-firmware/src/main.cpp, docs/APP_PROTOCOL.md,
 * docs/OTA_PROTOCOL.md). Everything here is pure Kotlin so it is unit-tested on the JVM (see ProtocolTest).
 */
object ReoUuids {
    private fun u(s: String) = UUID.fromString("da7e$s-4ee7-49b0-a913-29a94b245e10")
    val SETTINGS_SERVICE: UUID = u("1200")
    val SETTINGS_VALUE: UUID = u("1201")   // 12-byte frame (face, gender, relation, vibration, brightness, clock)
    val SETTINGS_EXT: UUID = u("1202")     // 24-byte live status / 8-byte settings write
    val SETTINGS_MSG: UUID = u("1203")     // 40-byte inbox entry / commands / notify
    val OTA_SERVICE: UUID = u("1300")
    val OTA_CTRL: UUID = u("1301")
    val OTA_DATA: UUID = u("1302")
    val OTA_INFO: UUID = u("1303")
    val OTA_DEV: UUID = u("1304")
    val CCCD: UUID = UUID.fromString("00002902-0000-1000-8000-00805f9b34fb")
}

internal fun ByteArray.u8(i: Int) = this[i].toInt() and 0xff
internal fun ByteArray.u16(i: Int) = u8(i) or (u8(i + 1) shl 8)
internal fun ByteArray.u32(i: Int): Long = (u8(i).toLong()) or (u8(i + 1).toLong() shl 8) or
        (u8(i + 2).toLong() shl 16) or (u8(i + 3).toLong() shl 24)
internal fun ByteArray.put32(i: Int, v: Long) { for (k in 0..3) this[i + k] = (v shr (8 * k)).toByte() }

/** Firmware version 0x00MMmmpp. */
data class FwVersion(val raw: Long) : Comparable<FwVersion> {
    val major get() = ((raw shr 16) and 0xff).toInt()
    val minor get() = ((raw shr 8) and 0xff).toInt()
    val patch get() = (raw and 0xff).toInt()
    override fun toString() = "$major.$minor.$patch"
    override fun compareTo(other: FwVersion) = raw.compareTo(other.raw)
    companion object {
        fun parse(s: String): FwVersion {
            val p = s.trim().split(".").map { it.toInt() }
            require(p.size == 3 && p.all { it in 0..255 }) { "bad version $s" }
            return FwVersion((p[0].toLong() shl 16) or (p[1].toLong() shl 8) or p[2].toLong())
        }
    }
}

enum class Relation(val label: String, val blurb: String) {
    Friends("Friends", "High-fives when you meet"),
    Siblings("Siblings", "Playful teasing, endless love"),
    Couple("Couple", "Hearts every time you're near"),
    Rivals("Rivals", "Every game counts. Every win matters");
}

/** The original 12-byte settings frame (APP_VERSION 0x12). */
object SettingsFrame {
    const val VERSION = 0x12
    const val M_FACE = 1; const val M_GIRL = 2; const val M_RELATION = 4
    const val M_VIBRATION = 8; const val M_LIGHT = 16; const val M_CLOCK = 32
    const val CLOCK_MIN = 946684800L; const val CLOCK_MAX = 4102444799L

    data class Snapshot(
        val face: Int, val girl: Boolean, val relation: Relation, val vibration: Boolean, val brightness: Int,
        val clockSet: Boolean, val paired: Boolean, val relationPending: Boolean, val sound: Boolean, val clock: Long,
    )

    fun build(mask: Int, face: Int = 0, girl: Boolean = false, relation: Int = 0, vibration: Boolean = false,
              brightness: Int = 0, clock: Long = 0): ByteArray {
        require(mask in 1..0x3f)
        val b = ByteArray(12)
        b[0] = VERSION.toByte(); b[1] = mask.toByte()
        b[2] = face.toByte(); b[3] = (if (girl) 1 else 0).toByte(); b[4] = relation.toByte()
        b[5] = (if (vibration) 1 else 0).toByte(); b[6] = brightness.toByte(); b[7] = 0
        b.put32(8, clock)
        return b
    }

    /** Mirror of the firmware's validWrite(): a frame failing this is silently dropped by the pet. */
    fun valid(b: ByteArray, faceCount: Int = 36): Boolean {
        if (b.size != 12) return false
        val m = b.u8(1); val clock = b.u32(8)
        return b.u8(0) == VERSION && m != 0 && (m and 0x3f.inv()) == 0 && b.u8(7) == 0 &&
                ((m and 1) == 0 || b.u8(2) < faceCount) && ((m and 2) == 0 || b.u8(3) <= 1) &&
                ((m and 4) == 0 || b.u8(4) < 4) && ((m and 8) == 0 || b.u8(5) <= 1) &&
                ((m and 16) == 0 || b.u8(6) < 5) && ((m and 32) == 0 || clock in CLOCK_MIN..CLOCK_MAX)
    }

    fun parse(b: ByteArray): Snapshot? {
        if (b.size != 12 || b.u8(0) != VERSION) return null
        val st = b.u8(7)
        return Snapshot(b.u8(2), b.u8(3) == 1, Relation.entries[b.u8(4).coerceIn(0, 3)], b.u8(5) == 1, b.u8(6),
            st and 1 != 0, st and 2 != 0, st and 4 != 0, st and 8 != 0, b.u32(8))
    }
}

enum class PowerMode(val title: String, val blurb: String) {
    Normal("Normal", "All features. ~2 days"),
    Saver("Battery saver", "Fewer extras. ~3-4 days"),
    Deep("Deep saver", "Essentials only. ~10 days"),
    AlwaysOn("Always on", "Developer. Never sleeps");
}

enum class ChargeState { NotCharging, Charging, Full }

/** v3.2 extended status (read, 24 bytes) and settings (write, 8 bytes). */
object ExtFrame {
    const val VERSION = 0x01
    const val M_POWER = 1; const val M_SOUND = 2; const val M_MOTION = 4; const val M_QUIET = 8; const val M_AUTOSAVER = 16

    data class Status(
        val batteryPct: Int, val batteryMv: Int, val usb: Boolean, val charge: ChargeState, val switchOn: Boolean,
        val paired: Boolean, val devMode: Boolean, val lowBattery: Boolean, val sending: Boolean,
        val userMode: PowerMode, val effectiveMode: PowerMode, val autoLevel: Int,
        val sound: Boolean, val motionWakeOff: Boolean, val msgQuiet: Boolean, val autoSaverOff: Boolean,
        val unread: Int, val inboxCount: Int, val pairingDate: Long, val wins: Int, val losses: Int,
        val peerOnline: Boolean, val shownFace: Int,
    )

    fun parse(b: ByteArray): Status? {
        if (b.size != 24 || b.u8(0) != VERSION) return null
        val f = b.u8(4)
        val charge = when { f and 4 != 0 -> ChargeState.Full; f and 2 != 0 -> ChargeState.Charging; else -> ChargeState.NotCharging }
        return Status(b.u8(1), b.u16(2), f and 1 != 0, charge, f and 8 != 0, f and 16 != 0, f and 32 != 0, f and 64 != 0,
            f and 128 != 0, PowerMode.entries[b.u8(5).coerceIn(0, 3)], PowerMode.entries[b.u8(6).coerceIn(0, 3)], b.u8(7),
            b.u8(8) == 1, b.u8(9) == 1, b.u8(10) == 1, b.u8(11) == 1, b.u8(12), b.u8(13), b.u32(14), b.u16(18), b.u16(20),
            b.u8(22) == 1, b.u8(23))
    }

    fun encode(s: Status): ByteArray {
        val b = ByteArray(24)
        b[0] = VERSION.toByte(); b[1] = s.batteryPct.toByte(); b[2] = s.batteryMv.toByte(); b[3] = (s.batteryMv shr 8).toByte()
        b[4] = ((if (s.usb) 1 else 0) or (if (s.charge == ChargeState.Charging) 2 else 0) or (if (s.charge == ChargeState.Full) 4 else 0) or
                (if (s.switchOn) 8 else 0) or (if (s.paired) 16 else 0) or (if (s.devMode) 32 else 0) or
                (if (s.lowBattery) 64 else 0) or (if (s.sending) 128 else 0)).toByte()
        b[5] = s.userMode.ordinal.toByte(); b[6] = s.effectiveMode.ordinal.toByte(); b[7] = s.autoLevel.toByte()
        b[8] = s.sound.b(); b[9] = s.motionWakeOff.b(); b[10] = s.msgQuiet.b(); b[11] = s.autoSaverOff.b()
        b[12] = s.unread.toByte(); b[13] = s.inboxCount.toByte(); b.put32(14, s.pairingDate)
        b[18] = s.wins.toByte(); b[19] = (s.wins shr 8).toByte(); b[20] = s.losses.toByte(); b[21] = (s.losses shr 8).toByte()
        b[22] = s.peerOnline.b(); b[23] = s.shownFace.toByte()
        return b
    }

    fun write(mask: Int, power: PowerMode = PowerMode.Normal, sound: Boolean = false, motionWakeOff: Boolean = false,
              msgQuiet: Boolean = false, autoSaverOff: Boolean = false): ByteArray {
        require(mask in 1..0x1f)
        return byteArrayOf(VERSION.toByte(), mask.toByte(), power.ordinal.toByte(), sound.b(), motionWakeOff.b(), msgQuiet.b(),
            autoSaverOff.b(), 0)
    }

    /** Mirror of the firmware's write validation (ExtCallbacks::onWrite). */
    fun validWrite(p: ByteArray): Boolean = p.size == 8 && p.u8(0) == VERSION && p.u8(1) != 0 && (p.u8(1) and 0x1f.inv()) == 0 &&
            p.u8(2) <= 3 && p.u8(3) <= 1 && p.u8(4) <= 1 && p.u8(5) <= 1 && p.u8(6) <= 1 && p.u8(7) == 0

    private fun Boolean.b(): Byte = (if (this) 1 else 0).toByte()
}

/** Messages: one inbox entry per read; commands; notify events. */
object MsgFrame {
    const val MAX_TEXT = 22
    const val INBOX_N = 8
    const val EVT_NEW = 0x91; const val EVT_DELIVERY = 0x92; const val EVT_SEND_RESULT = 0x93

    data class Entry(val index: Int, val count: Int, val isFace: Boolean, val face: Int, val sent: Boolean, val flag: Boolean,
                     val id: Long, val time: Long, val text: String)

    fun parse(b: ByteArray): Entry? {
        if (b.size != 40) return null
        val count = b.u8(1)
        if (b.u8(0) >= count) return Entry(b.u8(0), count, false, 0, false, false, 0, 0, "")
        val end = (14 until 37).firstOrNull { b[it].toInt() == 0 } ?: 37
        return Entry(b.u8(0), count, b.u8(2) == 1, b.u8(3), b.u8(4) == 1, b.u8(5) == 1, b.u32(6), b.u32(10),
            String(b, 14, end - 14, Charsets.US_ASCII))
    }

    fun encode(e: Entry): ByteArray {
        val b = ByteArray(40)
        b[0] = e.index.toByte(); b[1] = e.count.toByte(); b[2] = (if (e.isFace) 1 else 0).toByte(); b[3] = e.face.toByte()
        b[4] = (if (e.sent) 1 else 0).toByte(); b[5] = (if (e.flag) 1 else 0).toByte(); b.put32(6, e.id); b.put32(10, e.time)
        sanitize(e.text).toByteArray(Charsets.US_ASCII).copyInto(b, 14)
        return b
    }

    fun select(index: Int): ByteArray { require(index in 0 until INBOX_N); return byteArrayOf(1, index.toByte()) }
    fun sendText(text: String): ByteArray {
        val t = sanitize(text); require(t.isNotEmpty())
        return byteArrayOf(2, 0, 0) + t.toByteArray(Charsets.US_ASCII)
    }
    fun sendFace(face: Int): ByteArray = byteArrayOf(2, 1, face.toByte(), 0)
    fun markRead(): ByteArray = byteArrayOf(3)

    /** Same rule as Msg::sanitize on the pet: printable ASCII only, anything else becomes '?', max 22 characters. */
    fun sanitize(s: String): String = buildString {
        for (ch in s) { if (length >= MAX_TEXT) break; append(if (ch.code in 32..126) ch else '?') }
    }

    data class Event(val type: Int, val error: Int, val count: Int, val unread: Int)
    fun parseEvent(b: ByteArray): Event? = if (b.size == 4) Event(b.u8(0), b.u8(1), b.u8(2), b.u8(3)) else null

    fun sendErrorText(e: Int) = when (e) {
        0 -> "Sent to your pet"
        1 -> "Your pet isn't paired with a partner yet"
        2 -> "Your pet's radio is unavailable"
        3 -> "Your pet is still sending the last message"
        else -> "That message can't be sent"
    }

    val presets = listOf(
        "Hi!", "Miss you", "Love you", "Thinking of you", "Good morning", "Good night",
        "Come play!", "Wanna play?", "On my way", "I'm hungry", "So sleepy", "Ha ha ha",
        "You win!", "Rematch?", "Thank you", "Sorry", "Big hug!", "Be right back",
        "Where are you?", "Yay!", "I'm bored", "Smile!",
    )
}

/** OTA: error codes (Ota::Err), INFO, CTRL events, DEV commands. */
object Ota {
    const val HW_REV = 1
    const val EVT_BEGIN = 0x81; const val EVT_PROGRESS = 0x82; const val EVT_FINAL = 0x83; const val EVT_OUT_OF_ORDER = 0x84
    const val CMD_BEGIN = 0x01; const val CMD_END = 0x02; const val CMD_ABORT = 0x03

    enum class Err(val text: String, val help: String) {
        Ok("ok", "Done"),
        BadFrame("bad frame", "The update package is damaged. Download it again."),
        BadMagic("bad magic", "This isn't a Pocket Reo update file."),
        WrongHardware("wrong hardware", "This update is for a different Pocket Reo model."),
        BadSignature("bad signature", "The update isn't signed by Pocket Reo. It was refused for your safety."),
        KeyNotAllowed("key not allowed", "Developer-signed updates need developer mode and an enrolled key."),
        Downgrade("downgrade refused", "Your pet already has this version or newer."),
        TooOldToUpdate("update an older step first", "Install the previous update first, then this one."),
        TooBig("image too big", "This update doesn't fit in your pet's memory."),
        LowBattery("battery below 50%", "Charge your pet to at least 50% and try again."),
        NotCharging("connect the charger", "Plug your pet into a charger. Updates only run while charging."),
        SwitchOff("switch is OFF", "Slide your pet's switch to ON."),
        NotIdle("pet is busy", "Finish the game or message on your pet first."),
        NotAuthorized("not authorised", "Pair this phone again from Settings → App Pair on the pet."),
        NoSpace("no space", "Your pet couldn't prepare space for the update."),
        OutOfOrder("out of order", "Resuming from where the pet left off."),
        WriteFailed("flash write failed", "Your pet couldn't save the update. Try again."),
        HashMismatch("hash mismatch", "The update arrived damaged and was discarded. Your pet is unchanged."),
        InstallFailed("install failed", "The update couldn't be installed. Your pet is unchanged."),
        Timeout("timed out", "The connection stalled. Keep the phone close and try again."),
        Aborted("aborted", "Update cancelled. Your pet is unchanged."),
        ChargerRemoved("charger removed", "The charger was unplugged, so the update stopped safely."),
        SizeMismatch("size mismatch", "The update size didn't match. Your pet is unchanged."),
        NotStarted("not started", "The update didn't start.");
        companion object { fun of(i: Int) = entries.getOrElse(i) { BadFrame } }
    }

    data class Info(val version: FwVersion, val hw: Int, val batteryPct: Int, val usb: Boolean, val switchOn: Boolean,
                    val devMode: Boolean, val devKey: Boolean, val idle: Boolean, val ready: Boolean, val maxSize: Long,
                    val lastError: Err)

    fun parseInfo(b: ByteArray): Info? {
        if (b.size < 12) return null
        val f = b.u8(6)
        return Info(FwVersion(b.u32(0)), b.u8(4), b.u8(5), f and 1 != 0, f and 2 != 0, f and 4 != 0, f and 8 != 0,
            f and 16 != 0, f and 32 != 0, b.u32(7), Err.of(b.u8(11)))
    }

    fun encodeInfo(i: Info): ByteArray {
        val b = ByteArray(14)
        b.put32(0, i.version.raw); b[4] = i.hw.toByte(); b[5] = i.batteryPct.toByte()
        b[6] = ((if (i.usb) 1 else 0) or (if (i.switchOn) 2 else 0) or (if (i.devMode) 4 else 0) or (if (i.devKey) 8 else 0) or
                (if (i.idle) 16 else 0) or (if (i.ready) 32 else 0)).toByte()
        b.put32(7, i.maxSize); b[11] = i.lastError.ordinal.toByte()
        return b
    }

    data class Event(val type: Int, val err: Err, val value: Long)
    fun parseEvent(b: ByteArray): Event? = if (b.size >= 6) Event(b.u8(0), Err.of(b.u8(1)), b.u32(2)) else null

    fun begin(manifestAndSig: ByteArray) = byteArrayOf(CMD_BEGIN.toByte()) + manifestAndSig
    fun end() = byteArrayOf(CMD_END.toByte())
    fun abort() = byteArrayOf(CMD_ABORT.toByte())
    fun data(seq: Int, payload: ByteArray) = byteArrayOf(seq.toByte(), (seq shr 8).toByte()) + payload

    fun devMode(on: Boolean) = byteArrayOf(0x10, if (on) 1 else 0)
    fun devEnroll(pub65: ByteArray): ByteArray { require(pub65.size == 65 && pub65[0].toInt() == 4); return byteArrayOf(0x11) + pub65 }
    fun devForget() = byteArrayOf(0x12)

    /** Same order as Ota::preconditions() on the pet: the first rule that fails is the one reported. */
    data class Env(val batteryPct: Int, val usb: Boolean, val switchOn: Boolean, val idle: Boolean, val authorized: Boolean)
    fun preconditions(e: Env): Err = when {
        !e.authorized -> Err.NotAuthorized
        !e.idle -> Err.NotIdle
        !e.switchOn -> Err.SwitchOff
        !e.usb -> Err.NotCharging
        e.batteryPct < 50 -> Err.LowBattery
        else -> Err.Ok
    }
}
