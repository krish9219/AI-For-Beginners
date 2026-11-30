package com.pocketreo.app

import com.pocketreo.app.core.nfc.*
import org.junit.Assert.*
import org.junit.Test
import java.io.IOException

/** A software NTAG215 that follows the NXP datasheet rules the writer relies on. */
class FakeNtag215(blank: Boolean = true) : TagIo {
    val mem = ByteArray(135 * 4)
    private var authed = false
    var writes = 0
    init {
        // UID / serial, static lock bytes clear, CC blank (factory) or pre-formatted
        byteArrayOf(0x04, 0x11, 0x22, 0x88.toByte(), 0x33, 0x44, 0x55, 0x66, 0x77, 0x48, 0, 0).copyInto(mem)
        if (!blank) byteArrayOf(0xE1.toByte(), 0x10, 0x3E, 0x00).copyInto(mem, 12)
        val cfg = 0x83 * 4
        mem[cfg + 3] = 0xFF.toByte()         // AUTH0: no protection
        mem[cfg + 4] = 0x00                  // ACCESS
    }
    private val auth0 get() = mem[0x83 * 4 + 3].toInt() and 0xff
    override fun transceive(cmd: ByteArray): ByteArray {
        val op = cmd[0].toInt() and 0xff
        return when (op) {
            0x60 -> byteArrayOf(0x00, 0x04, 0x04, 0x02, 0x01, 0x00, 0x11, 0x03)
            0x30 -> { val p = cmd[1].toInt() and 0xff; if (p >= 135) throw IOException("NAK")
                ByteArray(16) { i -> val a = ((p + i / 4) % 135) * 4 + i % 4
                    if ((p + i / 4) % 135 in 0x85..0x86) 0 else mem[a] } }       // PWD and PACK always read as 0
            0xA2 -> { val p = cmd[1].toInt() and 0xff
                if (p < 3 || p >= 135) throw IOException("NAK")
                if (p >= auth0 && !authed) throw IOException("NAK auth")
                if (p == 3) for (i in 0..3) mem[12 + i] = (mem[12 + i].toInt() or cmd[2 + i].toInt()).toByte()   // OTP: bits only set
                else cmd.copyInto(mem, p * 4, 2, 6)
                writes++; byteArrayOf(0x0A) }
            0x1B -> { val pwd = mem.copyOfRange(0x85 * 4, 0x85 * 4 + 4)
                if (!cmd.copyOfRange(1, 5).contentEquals(pwd)) throw IOException("NAK pwd")
                authed = true; mem.copyOfRange(0x86 * 4, 0x86 * 4 + 2) }
            else -> throw IOException("unknown")
        }
    }
    fun reset() { authed = false }     // a new tap
}

class NfcTest {
    @Test fun links() {
        assertEquals(LinkResult.Ok("https://pocketreo.in/shop"), NfcLinks.build(LinkKind.Website, "pocketreo.in/shop"))
        assertEquals(LinkResult.Ok("https://instagram.com/reo.pet"), NfcLinks.build(LinkKind.Instagram, "@reo.pet"))
        assertEquals(LinkResult.Ok("https://instagram.com/reo.pet"), NfcLinks.build(LinkKind.Instagram, "https://instagram.com/reo.pet"))
        assertEquals(LinkResult.Ok("https://youtube.com/@reo"), NfcLinks.build(LinkKind.YouTube, "reo"))
        assertEquals(LinkResult.Ok("https://wa.me/919876543210"), NfcLinks.build(LinkKind.WhatsApp, "98765 43210"))
        assertEquals(LinkResult.Ok("tel:+919876543210"), NfcLinks.build(LinkKind.Phone, "+91 98765-43210"))
        assertEquals(LinkResult.Ok("https://wa.me/14155550123"), NfcLinks.build(LinkKind.WhatsApp, "+1 415 555 0123"))
        assertEquals(LinkResult.Ok("upi://pay?pa=aravind%40okicici&pn=Aravind%20K&cu=INR"), NfcLinks.build(LinkKind.Upi, "aravind@okicici", "Aravind K"))
        assertTrue(NfcLinks.build(LinkKind.Upi, "aravind") is LinkResult.Bad)
        assertTrue(NfcLinks.build(LinkKind.WhatsApp, "12345") is LinkResult.Bad)
        assertTrue(NfcLinks.build(LinkKind.Website, "hello") is LinkResult.Bad)
        assertTrue(NfcLinks.build(LinkKind.Instagram, "bad name!") is LinkResult.Bad)
        assertTrue(NfcLinks.build(LinkKind.Website, "") is LinkResult.Bad)
    }

    @Test fun ndefEncoding() {
        // NFC Forum URI RTD: https:// is prefix code 0x04
        val m = NdefCodec.uriMessage("https://x.com/reo")
        assertArrayEquals(byteArrayOf(0xD1.toByte(), 1, 10, 'U'.code.toByte(), 4) + "x.com/reo".toByteArray(), m)
        val t = NdefCodec.tlv(m)
        assertEquals(0x03, t[0].toInt()); assertEquals(m.size, t[1].toInt()); assertEquals(0, t.size % 4)
        assertEquals("https://x.com/reo", NdefCodec.parseUri(t))
        assertEquals("upi://pay?pa=a%40b&cu=INR", NdefCodec.parseUri(NdefCodec.tlv(NdefCodec.uriMessage("upi://pay?pa=a%40b&cu=INR"))))
        assertEquals("tel:+919876543210", NdefCodec.parseUri(NdefCodec.tlv(NdefCodec.uriMessage("tel:+919876543210"))))
    }

    @Test fun writeProtectRewrite() {
        val tag = FakeNtag215(blank = true)
        val w = NtagWriter(tag)
        val key = StickerKey.parse("1A2B-3C4D-5E6F")!!
        assertEquals(NtagWriter.Model.NTAG215, w.writeLink("https://instagram.com/reo", StickerKey.pwd(key), StickerKey.pack(key)))
        // capability container written once, link readable, now protected from page 4
        assertEquals(0xE1, tag.mem[12].toInt() and 0xff); assertEquals(0x3E, tag.mem[14].toInt())
        tag.reset()
        val info = w.inspect()
        assertTrue(info.protected); assertEquals("https://instagram.com/reo", info.uri)
        // a stranger can't overwrite it
        tag.reset()
        val stranger = StickerKey.parse("0000-0000-0001")!!
        try { w.writeLink("https://evil.example", StickerKey.pwd(stranger), StickerKey.pack(stranger)); fail("must refuse") }
        catch (e: NtagException) { assertEquals(NtagException.Code.WrongKey, e.code) }
        tag.reset(); assertEquals("https://instagram.com/reo", w.inspect().uri)
        // ...but the owner's key works (also from a new phone with the written-down key)
        tag.reset()
        w.writeLink("upi://pay?pa=reo%40upi&cu=INR", StickerKey.pwd(key), StickerKey.pack(key))
        tag.reset(); assertEquals("upi://pay?pa=reo%40upi&cu=INR", w.inspect().uri)
        // removing protection
        tag.reset(); w.unprotect(StickerKey.pwd(key), StickerKey.pack(key)); tag.reset(); assertFalse(w.inspect().protected)
    }

    @Test fun preformattedStickerKeepsItsCapabilityContainer() {
        val tag = FakeNtag215(blank = false)
        val k = StickerKey.new()
        NtagWriter(tag).writeLink("https://wa.me/919876543210", StickerKey.pwd(k), StickerKey.pack(k))
        tag.reset(); assertEquals("https://wa.me/919876543210", NtagWriter(tag).inspect().uri)
    }

    @Test fun stickerKeyFormat() {
        val k = byteArrayOf(0x1A, 0x2B, 0x3C, 0x4D, 0x5E, 0x6F)
        assertEquals("1A2B-3C4D-5E6F", StickerKey.format(k))
        assertArrayEquals(k, StickerKey.parse("1a2b 3c4d 5e6f"))
        assertNull(StickerKey.parse("1A2B-3C4D"))
    }
}
