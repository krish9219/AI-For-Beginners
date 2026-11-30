package com.pocketreo.app

import com.pocketreo.app.core.*
import com.pocketreo.app.face.FaceAtlas
import com.pocketreo.app.face.Oled
import com.pocketreo.app.face.PixelFont
import org.junit.Assert.*
import org.junit.Test
import java.io.File
import java.security.MessageDigest

/** Byte-level checks against the firmware's rules (main.cpp validWrite / ExtCallbacks / ota_core.h). */
class ProtocolTest {
    private val assets = File("src/main/assets")

    @Test fun settingsFrameRoundTrip() {
        val f = SettingsFrame.build(0x3f, face = 35, girl = true, relation = 3, vibration = true, brightness = 4, clock = 1_800_000_000)
        assertEquals(12, f.size); assertEquals(0x12, f[0].toInt())
        assertTrue(SettingsFrame.valid(f))
        val s = SettingsFrame.parse(f)!!
        assertEquals(35, s.face); assertTrue(s.girl); assertEquals(Relation.Rivals, s.relation); assertTrue(s.vibration); assertEquals(4, s.brightness)
        assertEquals(1_800_000_000L, s.clock)
    }

    @Test fun settingsFrameRejectsWhatThePetRejects() {
        assertFalse(SettingsFrame.valid(SettingsFrame.build(1, face = 36)))          // only 36 faces
        assertFalse(SettingsFrame.valid(SettingsFrame.build(4, relation = 4)))       // 4 relations
        assertFalse(SettingsFrame.valid(SettingsFrame.build(16, brightness = 5)))    // 5 levels
        assertFalse(SettingsFrame.valid(SettingsFrame.build(32, clock = 100)))       // clock before 2000
        val f = SettingsFrame.build(1, face = 1); f[7] = 1; assertFalse(SettingsFrame.valid(f))   // reserved byte
        val g = SettingsFrame.build(1, face = 1); g[0] = 0x11; assertFalse(SettingsFrame.valid(g))
        assertTrue(SettingsFrame.valid(SettingsFrame.build(SettingsFrame.M_CLOCK, clock = 1_764_500_000)))
    }

    @Test fun extFrames() {
        val w = ExtFrame.write(ExtFrame.M_POWER or ExtFrame.M_QUIET, power = PowerMode.Deep, msgQuiet = true)
        assertEquals(8, w.size); assertTrue(ExtFrame.validWrite(w))
        assertEquals(2, w[2].toInt()); assertEquals(1, w[5].toInt())
        val bad = w.copyOf(); bad[2] = 4; assertFalse(ExtFrame.validWrite(bad))
        val bad2 = w.copyOf(); bad2[1] = 0x40; assertFalse(ExtFrame.validWrite(bad2))   // 0x20 is the Find my Reo switch since 3.2
        val st = ExtFrame.Status(73, 3912, true, ChargeState.Charging, true, true, false, false, true, PowerMode.Saver, PowerMode.Deep, 2,
            true, false, true, false, 3, 8, 1_760_000_000, 300, 12, true, 27)
        assertEquals(st, ExtFrame.parse(ExtFrame.encode(st)))
        assertEquals(24, ExtFrame.encode(st).size)
    }

    @Test fun messageFrames() {
        assertEquals("Hi! ?", MsgFrame.sanitize("Hi! ❤"))
        assertEquals(22, MsgFrame.sanitize("x".repeat(40)).length)
        val t = MsgFrame.sendText("Miss you")
        assertArrayEquals(byteArrayOf(2, 0, 0) + "Miss you".toByteArray(), t)
        assertArrayEquals(byteArrayOf(2, 1, 9, 0), MsgFrame.sendFace(9))
        val e = MsgFrame.Entry(2, 5, false, 0, true, true, 0xdeadbeefL, 1_764_000_000, "Good night")
        assertEquals(e, MsgFrame.parse(MsgFrame.encode(e)))
        val full = MsgFrame.Entry(0, 1, false, 0, false, false, 1, 1, "x".repeat(22))
        assertEquals(full.text, MsgFrame.parse(MsgFrame.encode(full))!!.text)
    }

    @Test fun otaInfoAndRules() {
        val i = Ota.Info(FwVersion.parse("3.1.0"), 1, 64, true, true, false, false, true, true, 0x1E0000, Ota.Err.Ok)
        assertEquals(i, Ota.parseInfo(Ota.encodeInfo(i)))
        assertEquals(0x00030100L, FwVersion.parse("3.1.0").raw)
        // same order as Ota::preconditions
        assertEquals(Ota.Err.NotAuthorized, Ota.preconditions(Ota.Env(10, false, false, false, false)))
        assertEquals(Ota.Err.NotIdle, Ota.preconditions(Ota.Env(10, false, false, false, true)))
        assertEquals(Ota.Err.SwitchOff, Ota.preconditions(Ota.Env(10, false, false, true, true)))
        assertEquals(Ota.Err.NotCharging, Ota.preconditions(Ota.Env(10, false, true, true, true)))
        assertEquals(Ota.Err.LowBattery, Ota.preconditions(Ota.Env(49, true, true, true, true)))
        assertEquals(Ota.Err.Ok, Ota.preconditions(Ota.Env(50, true, true, true, true)))
        assertEquals(24, Ota.Err.entries.size)   // Ota::Err has 24 codes
        assertArrayEquals(byteArrayOf(5, 1, 9), Ota.data(0x105, byteArrayOf(9)))
    }

    @Test fun bundledPackageIsGenuine() {
        val bytes = File(assets, "PocketReo-3.2.0.reo").readBytes()
        val pkg = OtaPackage.parse(bytes)!!
        assertEquals("3.2.0", pkg.manifest.version.toString())
        assertEquals("3.1.0", pkg.manifest.minFrom.toString())
        assertTrue(pkg.firmwareHashValid())
        assertTrue("vendor signature", pkg.signatureValid(OtaPackage.VENDOR_PUBKEY))
        assertEquals(Ota.Err.Ok, pkg.check(FwVersion.parse("3.1.0"), 0x1E0000, false, false))
        assertEquals(Ota.Err.Downgrade, pkg.check(FwVersion.parse("3.2.0"), 0x1E0000, false, false))
        assertEquals(Ota.Err.TooOldToUpdate, pkg.check(FwVersion.parse("3.0.0"), 0x1E0000, false, false))
        assertEquals(Ota.Err.TooBig, pkg.check(FwVersion.parse("3.1.0"), 1000, false, false))
        // one flipped bit anywhere in the manifest breaks the signature
        val bad = bytes.copyOf(); bad[10] = (bad[10].toInt() xor 1).toByte()
        assertFalse(OtaPackage.parse(bad)!!.signatureValid(OtaPackage.VENDOR_PUBKEY))
        // ...and in the firmware breaks the hash
        val bad2 = bytes.copyOf(); bad2[5000] = (bad2[5000].toInt() xor 0x80).toByte()
        assertFalse(OtaPackage.parse(bad2)!!.firmwareHashValid())
        val json = File(assets, "update.json").readText()
        val hex = MessageDigest.getInstance("SHA-256").digest(bytes).joinToString("") { "%02x".format(it) }
        assertTrue(json.contains(hex))
    }

    @Test fun facesMatchTheFirmware() {
        val atlas = File(assets, "faces.bin").inputStream().use { FaceAtlas(it) }
        assertEquals(36, atlas.count)
        assertEquals("Happy", atlas.faces[0].name); assertEquals("Mustache", atlas.faces[35].name)
        val o = Oled()
        for (i in 0 until 36) for (f in 0 until 3) {
            o.clear(); atlas.compose(o, i, i % 2 == 0, FaceAtlas.Pose(frame = f % atlas.faces[i].frames, look = f % 4, blink = f % 3))
            val lit = o.px.count { it }
            assertTrue("face $i lights pixels ($lit)", lit in 200..4000)
        }
        // blink: the shut pose lights fewer pixels than the open one
        o.clear(); atlas.compose(o, 0, false, FaceAtlas.Pose()); val open = o.px.count { it }
        o.clear(); atlas.compose(o, 0, false, FaceAtlas.Pose(blink = 2)); val shut = o.px.count { it }
        assertTrue(shut < open)
    }

    @Test fun fontsMatchU8g2() {
        val fonts = File(assets, "fonts.txt").inputStream().use { PixelFont.load(it) }
        assertEquals(setOf("f5x7", "f6x10", "f10x20"), fonts.keys)
        val o = Oled(); fonts["f6x10"]!!.draw(o, 1, 28, "A")
        assertTrue(o.get(3, 21))   // the apex of 'A' (row 0 = 0x04 -> x 2 + 1)
    }

    @Test fun findMyReo() {
        // beacon record as Android returns it (after the 0xFFFF company id): 'R' 'e' v1, id, battery, flags
        val rec = byteArrayOf('R'.code.toByte(), 'e'.code.toByte(), 1, 0x33, 0x44, 0x55, 0x66, 87, 3)
        val b = FindFrame.parseBeacon(rec)!!
        assertEquals("33445566", b.id); assertEquals(87, b.batteryPct); assertTrue(b.charging && b.ringing && !b.lowBattery)
        assertNull(FindFrame.parseBeacon(rec.copyOf(8)))
        assertNull(FindFrame.parseBeacon(rec.copyOf().also { it[1] = 'x'.code.toByte() }))
        assertNull(FindFrame.parseBeacon(null))
        // ring / stop frames match the firmware's parser (find_core.h)
        assertArrayEquals(byteArrayOf(0xF1.toByte(), 30), FindFrame.ring(30))
        assertArrayEquals(byteArrayOf(0xF0.toByte(), 0), FindFrame.stop())
        assertThrows(IllegalArgumentException::class.java) { FindFrame.ring(0) }
        assertThrows(IllegalArgumentException::class.java) { FindFrame.ring(61) }
        // beacon periods match the firmware
        assertEquals(30, FindFrame.beaconPeriodS(PowerMode.Normal)); assertEquals(60, FindFrame.beaconPeriodS(PowerMode.Saver))
        assertEquals(180, FindFrame.beaconPeriodS(PowerMode.Deep))
        // the beacon switch: mask 32, byte 7; status byte 22 bits
        val w = ExtFrame.write(ExtFrame.M_FIND, findOff = true)
        assertEquals(32, w[1].toInt()); assertEquals(1, w[7].toInt()); assertTrue(ExtFrame.validWrite(w))
        assertFalse(ExtFrame.validWrite(w.copyOf().also { it[7] = 2 }))
        assertFalse(ExtFrame.validWrite(w.copyOf().also { it[1] = 64 }))
        val st = ExtFrame.parse(ByteArray(24).also { it[0] = 1; it[22] = 6 })!!
        assertTrue(st.findOff && st.ringing && !st.peerOnline)
        assertEquals(st, ExtFrame.parse(ExtFrame.encode(st)))
        // signal bands
        assertEquals(FindFrame.Band.VeryClose, FindFrame.band(-55)); assertEquals(FindFrame.Band.Near, FindFrame.band(-70))
        assertEquals(FindFrame.Band.Far, FindFrame.band(-90))
    }
}
