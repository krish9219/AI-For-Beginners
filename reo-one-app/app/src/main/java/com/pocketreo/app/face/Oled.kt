package com.pocketreo.app.face

import java.io.InputStream
import kotlin.math.roundToInt
import kotlin.math.sin

/** A 128x64 one-bit frame buffer: the same canvas the pet's SSD1306 shows. */
class Oled {
    val px = BooleanArray(W * H)
    fun clear() = px.fill(false)
    fun set(x: Int, y: Int, on: Boolean = true) { if (x in 0 until W && y in 0 until H) px[y * W + x] = on }
    fun get(x: Int, y: Int) = x in 0 until W && y in 0 until H && px[y * W + x]
    fun hline(x: Int, y: Int, w: Int) { for (i in 0 until w) set(x + i, y) }
    fun vline(x: Int, y: Int, h: Int) { for (i in 0 until h) set(x, y + i) }
    fun box(x: Int, y: Int, w: Int, h: Int, on: Boolean = true) { for (j in 0 until h) for (i in 0 until w) set(x + i, y + j, on) }
    fun frame(x: Int, y: Int, w: Int, h: Int) { hline(x, y, w); hline(x, y + h - 1, w); vline(x, y, h); vline(x + w - 1, y, h) }
    fun rframe(x: Int, y: Int, w: Int, h: Int) { hline(x + 1, y, w - 2); hline(x + 1, y + h - 1, w - 2); vline(x, y + 1, h - 2); vline(x + w - 1, y + 1, h - 2) }
    fun copyFrom(o: Oled) = o.px.copyInto(px)

    companion object { const val W = 128; const val H = 64 }
}

/** The pet's U8g2 fonts (5x7, 6x10, 10x20), dumped glyph by glyph from the real U8g2 library (assets/fonts.txt). */
class PixelFont(val name: String, val w: Int, val h: Int, val ascent: Int, private val rows: Map<Int, IntArray>) {
    val advance = when (name) { "f5x7" -> 5; "f6x10" -> 6; else -> 10 }
    fun width(s: String) = s.length * advance

    /** Draws with the baseline at y, like u8g2.drawStr. */
    fun draw(o: Oled, x: Int, y: Int, s: String, invert: Boolean = false) {
        var cx = x
        for (ch in s) {
            val r = rows[ch.code] ?: rows['?'.code]!!
            for (j in r.indices) for (i in 0 until w) if ((r[j] shr i) and 1 == 1) o.set(cx + i, y - ascent + j, !invert)
            cx += advance
        }
    }

    companion object {
        fun load(input: InputStream): Map<String, PixelFont> {
            val out = HashMap<String, PixelFont>()
            var name = ""; var w = 0; var h = 0; var asc = 0; var map = HashMap<Int, IntArray>()
            input.bufferedReader().forEachLine { line ->
                if (line.startsWith("f")) {
                    if (name.isNotEmpty()) out[name] = PixelFont(name, w, h, asc, map)
                    val p = line.split(" "); name = p[0]; w = p[1].toInt(); h = p[2].toInt(); asc = p[3].toInt(); map = HashMap()
                } else if (line.isNotBlank()) {
                    val p = line.split(" ")
                    map[p[0].toInt()] = p[2].split(",").map { it.toInt(16) }.toIntArray()
                }
            }
            if (name.isNotEmpty()) out[name] = PixelFont(name, w, h, asc, map)
            return out
        }
    }
}

/**
 * Port of src/faces.h + the generated sprite atlas (assets/faces.bin, exported from faces_data.h by
 * tools/export_app_assets.cpp). Same sprites, same placement, same animation clock: the app shows what the pet shows.
 */
class FaceAtlas(input: InputStream) {
    data class Spr(val x: Int, val y: Int, val w: Int, val h: Int, val off: Int)
    data class EyeVar(val nb: Int, val nl: Int, val nf: Int, val base: Int)
    data class Face(val name: String, val eyeL: Int, val eyeR: Int, val eyeLg: Int, val eyeRg: Int, val mark: Int, val acc: Int,
                    val frames: Int, val flags: Int)
    data class Pose(val frame: Int = 0, val look: Int = 0, val blink: Int = 0, val bounce: Int = 0, val sx: Int = 0, val sy: Int = 0)

    val faces: List<Face>
    private val bits: ByteArray
    private val spr: List<Spr>
    private val eyevar: List<EyeVar>
    private val eyeidx: IntArray
    private val lowerIdx: IntArray   // [face][3][2]
    private val markIdx: IntArray    // [mark][3][2]
    private val accIdx: IntArray     // [acc][3]
    private val accMoves: IntArray
    private val girlBow: Int
    private val boyExtras: Int

    init {
        val b = input.readBytes(); var p = 4
        fun u8() = (b[p++].toInt() and 0xff)
        fun u16() = u8() or (u8() shl 8)
        fun u32() = u16() or (u16() shl 16)
        require(String(b, 0, 4) == "REOF")
        val nF = u16(); val nS = u16(); val nEV = u16(); val nEI = u16(); val nM = u16(); val nA = u16(); val nBits = u32()
        bits = b.copyOfRange(p, p + nBits); p += nBits
        spr = List(nS) { Spr(u8(), u8(), u8(), u8(), u32()) }
        eyevar = List(nEV) { EyeVar(u8(), u8(), u8(), u16()) }
        eyeidx = IntArray(nEI) { u16() }
        lowerIdx = IntArray(nF * 6) { u16() }
        markIdx = IntArray(nM * 6) { u16() }
        accIdx = IntArray(nA * 3) { u16() }
        accMoves = IntArray(nA) { u8() }
        girlBow = u16(); boyExtras = u16()
        faces = List(nF) {
            val len = u8(); val name = String(b, p, len); p += len
            Face(name, u8(), u8(), u8(), u8(), u8(), u8(), u8(), u8())
        }
    }

    val count get() = faces.size

    private fun blit(o: Oled, idx: Int, dx: Int, dy: Int) {
        if (idx == NONE) return
        val s = spr[idx]; val stride = (s.w + 7) / 8
        for (r in 0 until s.h) {
            val y = s.y + dy + r
            if (y !in 0 until Oled.H) continue
            for (c in 0 until s.w) {
                if ((bits[s.off + r * stride + c / 8].toInt() shr (c % 8)) and 1 == 1) o.set(s.x + dx + c, y)
            }
        }
    }

    fun compose(o: Oled, id0: Int, girl: Boolean, p: Pose, extras: Boolean = true) {
        val id = if (id0 in faces.indices) id0 else 0
        val f = faces[id]
        val dx = p.sx; val dy = p.sy; val ey = p.sy - p.bounce
        fun eye(vi: Int): Int {
            val v = eyevar[vi]
            val bl = if (v.nb == 1) 0 else p.blink; val l = if (v.nl == 1) 0 else p.look; val fr = if (v.nf == 1) 0 else p.frame
            return eyeidx[v.base + (bl * v.nl + l) * v.nf + fr]
        }
        blit(o, eye(if (girl) f.eyeLg else f.eyeL), dx, ey)
        blit(o, eye(if (girl) f.eyeRg else f.eyeR), dx, ey)
        if (f.acc != NOID && accMoves[f.acc] == 1) blit(o, accIdx[f.acc * 3 + p.frame], dx, ey)
        blit(o, lowerIdx[(id * 3 + p.frame) * 2 + (if (girl) 1 else 0)], dx, dy)
        if (f.mark != NOID) blit(o, markIdx[(f.mark * 3 + p.frame) * 2 + (if (girl && (f.flags and 64) != 0) 1 else 0)], dx, dy)
        if (extras) blit(o, if (girl) girlBow else boyExtras, dx, dy)
    }

    /** Port of Faces::poseAt (blink, look-around, wake hop, sway, beat). */
    fun poseAt(id: Int, now: Long, epoch: Long, animated: Boolean = true): Pose {
        if (!animated) return Pose()
        val f = faces[if (id in faces.indices) id else 0]
        val t = now - epoch; val ph = Math.floorMod(t, 4200L); val i = (ph / 105).toInt()
        val frame = ((now / 300) % f.frames).toInt()
        val look = intArrayOf(0, 1, 0, 2, 3, 0)[((ph / 700) % 6).toInt()]
        var blink = when (i) { 0, 29 -> 2; 1, 28, 30 -> 1; else -> 0 }
        if (f.flags and 1 != 0) { if (i == 11 || i == 20) blink = 2 else if (i in intArrayOf(10, 12, 19, 21)) blink = 1 }
        val bounce = if (t in 210 until 700) 2 else 0
        val sx = if (f.flags and 2 != 0) (2.0 * sin(now / 1000.0 * 6.2831853 * 1.2)).roundToInt() else 0
        val sy = if (f.flags and 4 != 0 && (now / 300) % 2 == 1L) -1 else 0
        return Pose(frame, look, blink, bounce, sx, sy)
    }

    companion object { const val NONE = 0xFFFF; const val NOID = 255 }
}
