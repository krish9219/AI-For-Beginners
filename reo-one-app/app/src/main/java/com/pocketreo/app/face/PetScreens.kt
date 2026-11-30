package com.pocketreo.app.face

/**
 * Ports of the pet's own screens (src/ui_msg.h, src/ui_power.h) using the real U8g2 fonts, so previews in the app are
 * pixel-for-pixel what appears on the OLED.
 */
class PetScreens(private val atlas: FaceAtlas, fonts: Map<String, PixelFont>) {
    private val f5 = fonts["f5x7"]!!
    private val f6 = fonts["f6x10"]!!
    private val f10 = fonts["f10x20"]!!

    private fun wrapped(o: Oled, s: String, x: Int, y: Int, cols: Int, lineH: Int, maxLines: Int) {
        var pos = 0
        for (ln in 0 until maxLines) {
            if (pos >= s.length) break
            var take = minOf(s.length - pos, cols)
            if (pos + take < s.length) { var sp = take; while (sp > 0 && s[pos + sp] != ' ') sp--; if (sp > 0) take = sp }
            f6.draw(o, x, y + ln * lineH, s.substring(pos, pos + take))
            pos += take
            while (pos < s.length && s[pos] == ' ') pos++
        }
    }

    private fun caption(o: Oled, x: Int, y: Int, s: String) {
        o.box(x - 1, y - 8, f5.width(s) + 3, 9, false)
        f5.draw(o, x, y, s)
    }

    /** UiMsg::view: what the pet shows when a text arrives. */
    fun messageView(o: Oled, text: String, clock: String, from: String = "Reo") {
        val who = from.takeIf { n -> n.isNotBlank() && n.all { it.code in 32..126 } }?.take(8) ?: "Reo"   // the pet has English letters only
        f5.draw(o, 1, 8, ("$who says:").padEnd(18) + clock)
        wrapped(o, text, 1, 28, 21, 12, 3)
        f5.draw(o, 1, 62, "Knock: reply  Hold: close")
    }

    fun faceMessageView(o: Oled, face: Int, girl: Boolean, now: Long, epoch: Long) {
        atlas.compose(o, face, girl, atlas.poseAt(face, now, epoch), false)
        caption(o, 1, 63, "Reo sent you this!")
    }

    fun sending(o: Oled, text: String, now: Long) {
        f6.draw(o, 1, 12, "Sending" + ".".repeat(((now / 300) % 4).toInt()))
        wrapped(o, text, 1, 30, 21, 12, 3)
        f5.draw(o, 1, 62, "Hold to cancel")
    }

    private val boltRows = arrayOf("....##", "...###", "..###.", ".###..", "######", "######", "..###.", ".###..", "###...", "##....", "#.....")
    private fun bolt(o: Oled, x: Int, y: Int) { for (r in boltRows.indices) for (c in boltRows[r].indices) if (boltRows[r][c] == '#') o.set(x + c, y + r) }

    /** UiPower::chargeScreen */
    fun chargeScreen(o: Oled, pct: Int, full: Boolean, now: Long) {
        val title = if (full) "Fully charged" else "Charging"
        f5.draw(o, (128 - f5.width(title)) / 2, 8, title)
        val bx = 30; val by = 14; val bw = 66; val bh = 30
        o.frame(bx, by, bw, bh); o.frame(bx + 1, by + 1, bw - 2, bh - 2); o.box(bx + bw, by + 9, 4, 12)
        var fill = (bw - 8) * pct.coerceIn(0, 100) / 100
        if (!full && (now / 400) % 2 == 1L && fill > 4) fill -= 4
        if (fill > 0) o.box(bx + 4, by + 4, fill, bh - 8)
        if (!full) bolt(o, bx - 14, by + 9)
        val t = "$pct%"; f10.draw(o, (128 - f10.width(t)) / 2, 62, t)
    }

    /** UiPower::updateScreen */
    fun updateScreen(o: Oled, pct: Int, installed: Boolean) {
        val title = if (installed) "Update installed" else "Updating firmware"
        f5.draw(o, (128 - f5.width(title)) / 2, 9, title)
        o.frame(14, 18, 100, 14)
        val fill = 96 * (if (installed) 100 else pct.coerceIn(0, 100)) / 100
        if (fill > 0) o.box(16, 20, fill, 10)
        val t = "${if (installed) 100 else pct}%"; f10.draw(o, (128 - f10.width(t)) / 2, 54, t)
        f5.draw(o, if (installed) 26 else 6, 63, if (installed) "Restarting..." else "Keep charger on. Don't switch off")
    }

    /** The App Pair screen (passkey), as on the pet. */
    fun appPair(o: Oled, code: String, secondsLeft: Int) {
        f5.draw(o, 1, 8, "App Pair")
        f5.draw(o, 1, 20, "Enter this code")
        f5.draw(o, 1, 29, "on your phone:")
        f10.draw(o, (128 - f10.width(code)) / 2, 52, code)
        f5.draw(o, 1, 63, "Open ${secondsLeft}s  Hold: close")
    }

    fun text(o: Oled, x: Int, y: Int, s: String, big: Boolean = false) = (if (big) f10 else f5).draw(o, x, y, s)
    fun center(o: Oled, y: Int, s: String, size: Int = 5) { val f = when (size) { 10 -> f10; 6 -> f6; else -> f5 }; f.draw(o, (128 - f.width(s)) / 2, y, s) }
}
