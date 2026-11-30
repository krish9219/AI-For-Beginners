package com.pocketreo.app.core.nfc

import java.net.URLEncoder

/** What the pet's NFC sticker opens when a phone taps it. */
enum class LinkKind { Website, Instagram, YouTube, X, LinkedIn, Snapchat, WhatsApp, Phone, Upi }

sealed interface LinkResult {
    data class Ok(val uri: String) : LinkResult
    data class Bad(val reason: Reason) : LinkResult
    enum class Reason { Empty, BadUrl, BadUsername, BadPhone, BadUpi, TooLong }
}

object NfcLinks {
    private val userRe = Regex("^[A-Za-z0-9._-]{1,40}$")
    private val upiRe = Regex("^[A-Za-z0-9._-]{2,256}@[A-Za-z][A-Za-z0-9.-]{1,63}$")

    /** Builds the link from what the user typed. [extra] is the display name for UPI. */
    fun build(kind: LinkKind, input: String, extra: String = ""): LinkResult {
        val v = input.trim()
        if (v.isEmpty()) return LinkResult.Bad(LinkResult.Reason.Empty)
        val uri = when (kind) {
            LinkKind.Website -> {
                val u = if (v.startsWith("http://", true) || v.startsWith("https://", true)) v else "https://$v"
                val host = u.substringAfter("://").substringBefore('/').substringBefore('?')
                if (!host.contains('.') || host.any { it.isWhitespace() } || host.length < 4) return LinkResult.Bad(LinkResult.Reason.BadUrl)
                u
            }
            LinkKind.Instagram, LinkKind.YouTube, LinkKind.X, LinkKind.LinkedIn, LinkKind.Snapchat -> {
                val user = v.removePrefix("@").substringAfterLast('/').trim()
                if (!userRe.matches(user)) return LinkResult.Bad(LinkResult.Reason.BadUsername)
                when (kind) {
                    LinkKind.Instagram -> "https://instagram.com/$user"
                    LinkKind.YouTube -> "https://youtube.com/@$user"
                    LinkKind.X -> "https://x.com/$user"
                    LinkKind.LinkedIn -> "https://www.linkedin.com/in/$user"
                    else -> "https://snapchat.com/add/$user"
                }
            }
            LinkKind.WhatsApp, LinkKind.Phone -> {
                val digits = phoneDigits(v) ?: return LinkResult.Bad(LinkResult.Reason.BadPhone)
                if (kind == LinkKind.WhatsApp) "https://wa.me/$digits" else "tel:+$digits"
            }
            LinkKind.Upi -> {
                if (!upiRe.matches(v)) return LinkResult.Bad(LinkResult.Reason.BadUpi)
                val name = extra.trim().take(40)
                "upi://pay?pa=${enc(v)}" + (if (name.isNotEmpty()) "&pn=${enc(name)}" else "") + "&cu=INR"
            }
        }
        if (NdefCodec.uriMessage(uri).size + 4 > 492) return LinkResult.Bad(LinkResult.Reason.TooLong)
        return LinkResult.Ok(uri)
    }

    /** Indian numbers: 10 digits get +91. Anything else must already carry a country code (8-15 digits). */
    fun phoneDigits(s: String): String? {
        val d = s.filter { it.isDigit() }
        return when {
            s.trim().startsWith("+") && d.length in 8..15 -> d
            d.length == 10 && d[0] in "6789" -> "91$d"
            d.length == 11 && d.startsWith("0") && d[1] in "6789" -> "91" + d.drop(1)
            d.length == 12 && d.startsWith("91") -> d
            else -> null
        }
    }

    private fun enc(s: String) = URLEncoder.encode(s, "UTF-8").replace("+", "%20")
}

/** NDEF URI record (NFC Forum URI RTD) and the Type 2 tag TLV that wraps it. Pure Kotlin so it is unit-tested. */
object NdefCodec {
    private val prefixes = listOf("http://www." to 0x01, "https://www." to 0x02, "http://" to 0x03, "https://" to 0x04, "tel:" to 0x05, "mailto:" to 0x06)

    fun uriRecordPayload(uri: String): ByteArray {
        val (p, code) = prefixes.firstOrNull { uri.startsWith(it.first) } ?: ("" to 0x00)
        return byteArrayOf(code.toByte()) + uri.substring(p.length).toByteArray(Charsets.UTF_8)
    }

    /** One short record: MB|ME|SR, TNF well-known, type "U". */
    fun uriMessage(uri: String): ByteArray {
        val payload = uriRecordPayload(uri)
        require(payload.size <= 255)
        return byteArrayOf(0xD1.toByte(), 0x01, payload.size.toByte(), 'U'.code.toByte()) + payload
    }

    /** NDEF message TLV + terminator, padded to whole 4-byte pages. */
    fun tlv(message: ByteArray): ByteArray {
        val head = if (message.size < 0xFF) byteArrayOf(0x03, message.size.toByte())
            else byteArrayOf(0x03, 0xFF.toByte(), (message.size shr 8).toByte(), message.size.toByte())
        val body = head + message + byteArrayOf(0xFE.toByte())
        return body + ByteArray((4 - body.size % 4) % 4)
    }

    /** Reads the URI back from the tag's user memory (starting at page 4). */
    fun parseUri(mem: ByteArray): String? {
        var i = 0
        while (i < mem.size) {
            val t = mem[i].toInt() and 0xff
            if (t == 0x00) { i++; continue }
            if (t == 0xFE) return null
            var len = mem.getOrNull(i + 1)?.toInt()?.and(0xff) ?: return null
            var start = i + 2
            if (len == 0xFF) { len = ((mem[i + 2].toInt() and 0xff) shl 8) or (mem[i + 3].toInt() and 0xff); start = i + 4 }
            if (t != 0x03) { i = start + len; continue }
            if (start + len > mem.size || len < 4) return null
            val m = mem.copyOfRange(start, start + len)
            val sr = (m[0].toInt() and 0x10) != 0
            val typeLen = m[1].toInt() and 0xff
            val payLen = if (sr) m[2].toInt() and 0xff else return null
            val type = String(m, 3, typeLen, Charsets.US_ASCII)
            if (type != "U") return null
            val p = m.copyOfRange(3 + typeLen, 3 + typeLen + payLen)
            val code = p[0].toInt() and 0xff
            val prefix = prefixes.firstOrNull { it.second == code }?.first ?: ""
            return prefix + String(p, 1, p.size - 1, Charsets.UTF_8)
        }
        return null
    }
}

/** The raw link to a tag: one NFC-A command in, one response out (android.nfc.tech.NfcA.transceive in the app). */
fun interface TagIo { fun transceive(cmd: ByteArray): ByteArray }

class NtagException(val code: Code) : Exception(code.name) {
    enum class Code { NotNtag, Locked, WrongKey, TooSmall, WriteFailed, VerifyFailed, Lost }
}

/**
 * NTAG213/215/216 writer (NXP NTAG213/215/216 datasheet): GET_VERSION, READ, WRITE, PWD_AUTH and the configuration pages
 * (AUTH0, ACCESS, PWD, PACK). It writes the link, reads it back to verify, and then sets a password so only the holder of the
 * sticker key can change it. Reading stays open to every phone.
 */
class NtagWriter(private val io: TagIo) {
    enum class Model(val userPages: Int, val cfg: Int, val ccSize: Int) {
        NTAG213(36, 0x29, 0x12), NTAG215(126, 0x83, 0x3E), NTAG216(222, 0xE3, 0x6D)
    }

    data class Info(val model: Model, val protected: Boolean, val uri: String?)

    private fun cmd(vararg b: Int) = io.transceive(ByteArray(b.size) { b[it].toByte() })

    fun model(): Model {
        val v = runCatching { cmd(0x60) }.getOrNull() ?: throw NtagException(NtagException.Code.Lost)
        if (v.size < 8 || (v[0].toInt() and 0xff) != 0x00 || (v[1].toInt() and 0xff) != 0x04 || (v[2].toInt() and 0xff) != 0x04)
            throw NtagException(NtagException.Code.NotNtag)
        return when (v[6].toInt() and 0xff) { 0x0F -> Model.NTAG213; 0x11 -> Model.NTAG215; 0x13 -> Model.NTAG216; else -> throw NtagException(NtagException.Code.NotNtag) }
    }

    private fun read4(page: Int): ByteArray = runCatching { cmd(0x30, page) }.getOrNull()?.takeIf { it.size >= 16 }
        ?: throw NtagException(NtagException.Code.Lost)

    private fun write(page: Int, d: ByteArray) {
        val r = runCatching { io.transceive(byteArrayOf(0xA2.toByte(), page.toByte()) + d) }.getOrNull()
        // ACK is the 4-bit value 0xA; some phones hand back an empty array for it, a NAK comes back as 0x0/0x1/0x4/0x5 or an exception.
        if (r == null || (r.isNotEmpty() && (r[0].toInt() and 0x0F) != 0x0A)) throw NtagException(NtagException.Code.WriteFailed)
    }

    fun inspect(): Info {
        val m = model()
        val cfg = read4(m.cfg)
        val auth0 = cfg[3].toInt() and 0xff
        val mem = ByteArray(m.userPages * 4)
        var p = 0
        while (p < m.userPages) { read4(4 + p).copyInto(mem, p * 4, 0, minOf(16, mem.size - p * 4)); p += 4 }
        return Info(m, auth0 <= m.cfg + 3, NdefCodec.parseUri(mem))
    }

    /** Proves the password; returns false if the tag refuses it. */
    fun auth(key: ByteArray, pack: ByteArray): Boolean {
        val r = runCatching { io.transceive(byteArrayOf(0x1B) + key) }.getOrNull() ?: return false
        return r.size >= 2 && r[0] == pack[0] && r[1] == pack[1]
    }

    /**
     * Writes [uri]. If the sticker is protected, [key]/[pack] must open it. After writing and verifying, protection is turned
     * on with [key]/[pack] (write-protect from page 4; reads stay free; configuration is never locked).
     */
    fun writeLink(uri: String, key: ByteArray, pack: ByteArray): Model {
        require(key.size == 4 && pack.size == 2)
        val m = model()
        val cfg0 = read4(m.cfg)
        val protectedNow = (cfg0[3].toInt() and 0xff) <= m.cfg + 3
        if (protectedNow && !auth(key, pack)) throw NtagException(NtagException.Code.WrongKey)
        // Capability container (one-time programmable): only set it on a blank sticker.
        val cc = read4(3).copyOfRange(0, 4)
        if (cc.all { it.toInt() == 0 }) write(3, byteArrayOf(0xE1.toByte(), 0x10, m.ccSize.toByte(), 0x00))
        else if ((cc[0].toInt() and 0xff) != 0xE1) throw NtagException(NtagException.Code.NotNtag)
        else if ((cc[3].toInt() and 0xff) != 0x00) throw NtagException(NtagException.Code.Locked)
        val data = NdefCodec.tlv(NdefCodec.uriMessage(uri))
        if (data.size > m.userPages * 4) throw NtagException(NtagException.Code.TooSmall)
        for (i in data.indices step 4) write(4 + i / 4, data.copyOfRange(i, i + 4))
        // verify
        val back = ByteArray(((data.size + 15) / 16) * 16)
        var p = 0
        while (p * 4 < data.size) { read4(4 + p).copyInto(back, p * 4); p += 4 }
        if (NdefCodec.parseUri(back) != uri) throw NtagException(NtagException.Code.VerifyFailed)
        if (!protectedNow) {
            write(m.cfg + 2, key)                                        // PWD
            write(m.cfg + 3, byteArrayOf(pack[0], pack[1], 0, 0))         // PACK
            val cfg1 = read4(m.cfg + 1).copyOfRange(0, 4)
            cfg1[0] = (cfg1[0].toInt() and 0x07.inv() and 0x80.inv() and 0x40.inv()).toByte()   // PROT=0 (write only), CFGLCK=0, AUTHLIM=0
            write(m.cfg + 1, cfg1)
            val c0 = cfg0.copyOfRange(0, 4); c0[3] = 0x04                 // AUTH0: protect from page 4
            write(m.cfg, c0)
        }
        return m
    }

    /** Removes the password (the link stays). */
    fun unprotect(key: ByteArray, pack: ByteArray) {
        val m = model()
        val c0 = read4(m.cfg).copyOfRange(0, 4)
        if ((c0[3].toInt() and 0xff) > m.cfg + 3) return
        if (!auth(key, pack)) throw NtagException(NtagException.Code.WrongKey)
        c0[3] = 0xFF.toByte(); write(m.cfg, c0)
    }
}

/** A sticker key the user can write down: 4-byte password + 2-byte PACK as 12 hex digits, grouped for reading aloud. */
object StickerKey {
    fun new(rnd: java.security.SecureRandom = java.security.SecureRandom()): ByteArray = ByteArray(6).also { rnd.nextBytes(it) }
    fun format(k: ByteArray) = k.joinToString("") { "%02X".format(it) }.chunked(4).joinToString("-")
    fun parse(s: String): ByteArray? {
        val h = s.filter { it.isLetterOrDigit() }.uppercase()
        if (h.length != 12 || h.any { it !in "0123456789ABCDEF" }) return null
        return ByteArray(6) { h.substring(it * 2, it * 2 + 2).toInt(16).toByte() }
    }
    fun pwd(k: ByteArray) = k.copyOfRange(0, 4)
    fun pack(k: ByteArray) = k.copyOfRange(4, 6)
}
