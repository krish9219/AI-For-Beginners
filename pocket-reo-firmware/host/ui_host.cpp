// PC preview of the message screens, drawn by the same src/ui_msg.h the firmware uses,
// through the real U8g2 C library and fonts.  out: 1024-byte buffer per screen.
#include <cstdio>
#include <cstdint>
#include <cstring>
extern "C" {
#include "u8g2.h"
}
#include "ui_msg.h"
#include "ui_power.h"
#include "ui_about.h"

struct HostGfx {
    u8g2_t u;
    HostGfx() { u8g2_Setup_ssd1306_i2c_128x64_noname_f(&u, U8G2_R0, u8x8_byte_empty, u8x8_dummy_cb); u8g2_ClearBuffer(&u); u8g2_SetFont(&u, u8g2_font_5x7_tr); }
    void clear() { u8g2_ClearBuffer(&u); u8g2_SetFont(&u, u8g2_font_5x7_tr); u8g2_SetBitmapMode(&u, 0); u8g2_SetDrawColor(&u, 1); }
    void setFont(const uint8_t *f) { u8g2_SetFont(&u, f); }
    void drawStr(int x, int y, const char *s) { u8g2_DrawStr(&u, x, y, s); }
    void drawHLine(int x, int y, int w) { u8g2_DrawHLine(&u, x, y, w); }
    void drawFrame(int x, int y, int w, int h) { u8g2_DrawFrame(&u, x, y, w, h); }
    void drawBox(int x, int y, int w, int h) { u8g2_DrawBox(&u, x, y, w, h); }
    int getStrWidth(const char *s) { return u8g2_GetStrWidth(&u, s); }
    void setBitmapMode(uint8_t m) { u8g2_SetBitmapMode(&u, m); }
    void setDrawColor(uint8_t c) { u8g2_SetDrawColor(&u, c); }
    void drawXBM(int x, int y, int w, int h, const uint8_t *b) { u8g2_DrawXBM(&u, x, y, w, h, b); }
    void drawPixel(int x, int y) { u8g2_DrawPixel(&u, x, y); }
};

static Msg::Entry mk(uint32_t id, uint8_t dir, uint8_t type, uint8_t face, uint32_t when, const char *t, uint8_t flag) {
    Msg::Entry e; e.id = id; e.dir = dir; e.type = type; e.face = face; e.when = when; e.flag = flag;
    Msg::sanitize(e.text, t, Msg::TEXT_CAP); return e;
}

int main(int argc, char **argv) {
    FILE *out = fopen(argc > 1 ? argv[1] : "/tmp/reo_host/ui.bin", "wb");
    static HostGfx g;
    Msg::Inbox in;
    in.add(mk(1, 1, 0, 0, 13 * 3600 + 58 * 60, "Where are you?", 1));
    in.add(mk(2, 0, 0, 0, 14 * 3600 + 2 * 60, "Thinking of you", 1));
    in.add(mk(3, 1, 0, 0, 14 * 3600 + 3 * 60, "On my way, be right back!", 0));
    in.add(mk(4, 0, 0, 0, 14 * 3600 + 5 * 60, "Wanna play? Rematch?", 0));
    in.add(mk(5, 0, 1, 29, 14 * 3600 + 6 * 60, "Cool", 0));
    auto shot = [&](auto fn) { g.clear(); fn(); fwrite(u8g2_GetBufferPtr(&g.u), 1, 1024, out); };
    const uint32_t T = 450;   // makes blinking cursors visible

    shot([&] { UiMsg::menu(g, 0, in); });                                   // 0 messages menu
    shot([&] { UiMsg::pick(g, 0, true); });                                 // 1 quick list, top
    shot([&] { UiMsg::pick(g, Msg::presetCount - 1, true); });              // 2 quick list, wraps to Back
    shot([&] { UiMsg::faceSend(g, 29, 0, T); });                            // 3 send my face (Cool)
    shot([&] { UiMsg::faceSend(g, 3, 1, T); });                             // 4 send my face (Love, girl)
    shot([&] { UiMsg::compose(g, 0, "", 0, T); });                          // 5 compose empty
    shot([&] { UiMsg::compose(g, 7, "HI MOM", 6, T); });                    // 6 compose typing
    shot([&] { UiMsg::compose(g, Msg::wheelSend, "SEE YOU AT 5", 12, T); });// 7 compose at SEND
    shot([&] { UiMsg::compose(g, 26 + 3, "0123456789ABCDEFGHIJ", 20, T); });// 8 compose full line
    shot([&] { UiMsg::inboxPage(g, 0, in); });                              // 9 inbox newest (face msg)
    shot([&] { UiMsg::inboxPage(g, 1, in); });                              // 10 inbox received text
    shot([&] { UiMsg::inboxPage(g, 2, in); });                              // 11 inbox sent, not delivered
    shot([&] { UiMsg::inboxPage(g, 3, in); });                              // 12 inbox sent, delivered
    shot([&] { Msg::Inbox empty; UiMsg::inboxPage(g, 0, empty); });         // 13 inbox empty
    shot([&] { UiMsg::view(g, *in.newest(1), 0, T); });                     // 14 popup text
    shot([&] { UiMsg::view(g, *in.newest(0), 0, T); });                     // 15 popup face (boy)
    shot([&] { UiMsg::view(g, *in.newest(0), 1, T); });                     // 16 popup face (girl)
    shot([&] { UiMsg::sending(g, "Thinking of you", 700); });               // 17 sending
    shot([&] { UiMsg::sending(g, "ON MY WAY BE RIGHT BACK", 1000); });      // 18 sending long
    shot([&] { Faces::panda(g, 0, 0, T); UiMsg::envelope(g, 115, 56); });   // 19 Home with envelope (boy)
    shot([&] { Faces::panda(g, 0, 1, T); UiMsg::envelope(g, 115, 56); });   // 20 Home with envelope (girl)
    shot([&] { Msg::Inbox none; UiMsg::menu(g, 3, none); });                // 21 menu, inbox row, no mail
    shot([&] { UiPower::chargeScreen(g, 0, ChargeLogic::Charging, 100); });    // 22 charge: empty
    shot([&] { UiPower::chargeScreen(g, 37, ChargeLogic::Charging, 100); });   // 23 charge: 37 %
    shot([&] { UiPower::chargeScreen(g, 37, ChargeLogic::Charging, 500); });   // 24 charge: pulse phase
    shot([&] { UiPower::chargeScreen(g, 88, ChargeLogic::Charging, 100); });   // 25 charge: 88 %
    shot([&] { UiPower::chargeScreen(g, 100, ChargeLogic::Full, 100); });      // 26 full
    shot([&] { UiPower::updateScreen(g, 42, false, 100); });                   // 27 updating 42 %
    shot([&] { UiPower::updateScreen(g, 100, true, 100); });                   // 28 installed
    UiAbout::Info ab;
    snprintf(ab.deviceId, sizeof ab.deviceId, "REO-A1B2C3");
    ab.built = "Nov 30 2026"; snprintf(ab.chip, sizeof ab.chip, "ESP32-C3 rev 4");
    ab.heapFreeKB = 271; ab.heapTotalKB = 320; ab.appKB = 1060; ab.slotKB = 1920; ab.slot = 'A'; ab.messages = 6;
    ab.batteryPct = 82; ab.volts = 3.97f; ab.chargeText = "Not charging"; ab.modeName = "Battery saver"; ab.modeAuto = false; ab.uptimeS = 8040;
    ab.paired = true; ab.relation = "Couple"; snprintf(ab.since, sizeof ab.since, "2026-11-30"); ab.wins = 3; ab.losses = 2;
    for (int p = 0; p < UiAbout::PAGES; ++p) shot([&] { UiAbout::page(g, p, ab); });        // 29..35 about pages
    shot([&] { UiAbout::Info u = ab; u.paired = false; u.devMode = true; u.devKey = true; UiAbout::page(g, 5, u); });   // 36 unpaired
    shot([&] { UiPower::powerModes(g, 0, 3, 0, false); });                                  // 37 power: Normal
    shot([&] { UiPower::powerModes(g, 1, 3, 0, false); });                                  // 38 power: Battery saver highlighted
    shot([&] { UiPower::powerModes(g, 2, 3, 2, true); });                                   // 39 power: Deep saver, in force by auto saver
    shot([&] { UiPower::powerModes(g, 3, 4, 2, false); });                                  // 40 power: Always on (developer)
    fclose(out);
    fprintf(stderr, "rendered 41 screens\n");
    return 0;
}
