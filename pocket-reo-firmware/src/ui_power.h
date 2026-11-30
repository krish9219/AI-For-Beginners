#pragma once
// Charge screen shown when the pet is switched OFF and USB is plugged in (like a switched-off phone),
// and the small charging bolt on Home. Templated on the display so a PC preview can render it.
#include <stdio.h>
#include "charge_logic.h"
#include "power_modes.h"

namespace UiPower {

template <class G> void bolt(G &d, int x, int y) {
    static const char *const rows[11] = {"....##", "...###", "..###.", ".###..", "######", "######", "..###.", ".###..", "###...", "##....", "#....."};
    for (int r = 0; r < 11; ++r)
        for (int c = 0; rows[r][c]; ++c)
            if (rows[r][c] == '#') d.drawPixel(x + c, y + r);
}

// pct 0..100, st: charging / full, now: ms (animates the leading edge of the fill)
template <class G> void chargeScreen(G &d, int pct, ChargeLogic::State st, uint32_t now) {
    d.setFont(u8g2_font_5x7_tr);
    const char *title = st == ChargeLogic::Full ? "Fully charged" : "Charging";
    d.drawStr((128 - d.getStrWidth(title)) / 2, 8, title);
    const int bx = 30, by = 14, bw = 66, bh = 30;               // battery body
    d.drawFrame(bx, by, bw, bh);
    d.drawFrame(bx + 1, by + 1, bw - 2, bh - 2);
    d.drawBox(bx + bw, by + 9, 4, 12);                           // terminal
    const int inner = bw - 8;
    int fill = inner * (pct < 0 ? 0 : pct > 100 ? 100 : pct) / 100;
    if (st == ChargeLogic::Charging && ((now / 400) & 1) && fill > 4) fill -= 4;   // pulsing leading edge
    if (fill > 0) d.drawBox(bx + 4, by + 4, fill, bh - 8);
    if (st == ChargeLogic::Charging) bolt(d, bx - 14, by + 9);
    char t[8];
    snprintf(t, sizeof t, "%d%%", pct);
    d.setFont(u8g2_font_10x20_tr);
    d.drawStr((128 - d.getStrWidth(t)) / 2, 62, t);
}

// Shown while a firmware update is being received / installed.
template <class G> void updateScreen(G &d, int pct, bool installed, uint32_t now) {
    d.setFont(u8g2_font_5x7_tr);
    const char *title = installed ? "Update installed" : "Updating firmware";
    d.drawStr((128 - d.getStrWidth(title)) / 2, 9, title);
    d.drawFrame(14, 18, 100, 14);
    const int fill = 96 * (installed ? 100 : (pct < 0 ? 0 : pct > 100 ? 100 : pct)) / 100;
    if (fill > 0) d.drawBox(16, 20, fill, 10);
    char t[8];
    snprintf(t, sizeof t, "%d%%", installed ? 100 : pct);
    d.setFont(u8g2_font_10x20_tr);
    d.drawStr((128 - d.getStrWidth(t)) / 2, 54, t);
    d.setFont(u8g2_font_5x7_tr);
    if (installed) d.drawStr(26, 63, "Restarting...");
    else d.drawStr((now / 700) & 1 ? 6 : 6, 63, "Keep charger on. Don't switch off");
}

// Power-mode picker: three rows visible, ">" on the highlighted one, "*" on the one in force, a one-line description below.
template <class G> void powerModes(G &d, int cursor, int n, int current, bool autoActive) {
    d.setFont(u8g2_font_5x7_tr);
    d.drawStr(1, 9, autoActive ? "Power mode (auto saver)" : "Power mode");
    for (int i = 0; i < (n < 3 ? n : 3); ++i) {
        const int k = (cursor + i) % n;
        d.drawStr(1, 22 + 12 * i, i == 0 ? ">" : " ");
        d.drawStr(11, 22 + 12 * i, PowerModes::table[k].name);
        if (k == current) d.drawStr(108, 22 + 12 * i, "*");
    }
    d.drawStr(1, 62, PowerModes::table[cursor].blurb);
}

}  // namespace UiPower
