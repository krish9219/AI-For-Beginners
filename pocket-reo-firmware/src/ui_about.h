#pragma once
// "About" pages, like the About screen of a phone. Templated on the display so a PC preview can render them.
#include <stdio.h>
#include <string.h>

namespace UiAbout {

constexpr int PAGES = 7;

struct Info {
    const char *model = "Pocket Reo PR-1";
    char deviceId[16] = "REO-000000";
    const char *firmware = "3.1.0";
    uint8_t hwRev = 1;
    const char *built = "";
    char chip[24] = "ESP32-C3";
    uint32_t cpuMHz = 80, flashMB = 4;
    uint32_t heapFreeKB = 0, heapTotalKB = 0, appKB = 0, slotKB = 0;
    char slot = 'A';
    uint8_t messages = 0;
    uint8_t batteryPct = 0; float volts = 0;
    const char *chargeText = "Not charging";
    const char *modeName = "Normal"; bool modeAuto = false;
    uint32_t uptimeS = 0;
    bool paired = false; const char *relation = "-"; char since[12] = "-"; uint32_t wins = 0, losses = 0;
    bool devMode = false, devKey = false, clockSet = false;
    const char *cert = "Certification pending";
};

template <class G> inline void row(G &d, int y, const char *s) { d.drawStr(1, y, s); }

template <class G> void page(G &d, int p, const Info &in) {
    d.setFont(u8g2_font_5x7_tr);
    char b[40], h[32];
    if (p == 0) {   // what this device is
        row(d, 9, "About Pocket Reo");
        row(d, 22, "A pocket pet for two.");
        row(d, 32, "Pair it with a friend,");
        row(d, 42, "chat, swap faces, play");
        row(d, 52, "- no phone, Wi-Fi or");
        row(d, 62, "account needed.");
        return;
    }
    static const char *const titles[PAGES] = {"", "Device", "Hardware", "Memory and storage", "Status", "Pairing", "Legal and developer"};
    snprintf(h, sizeof h, "%s", titles[p]);
    row(d, 9, h);
    snprintf(b, sizeof b, "%d/%d", p + 1, PAGES);
    d.drawStr(128 - d.getStrWidth(b) - 1, 9, b);
    int y = 22;
    auto line = [&](const char *fmt, auto... a) { snprintf(b, sizeof b, fmt, a...); row(d, y, b); y += 10; };
    if (p == 1) {
        line("Model   %s", in.model);
        line("ID      %s", in.deviceId);
        line("Firmware %s  (hw %u)", in.firmware, in.hwRev);
        line("Built   %s", in.built);
    } else if (p == 2) {
        line("Chip    %s", in.chip);
        line("CPU %u MHz  Flash %u MB", (unsigned)in.cpuMHz, (unsigned)in.flashMB);
        line("%s", "Screen  OLED 128x64 mono");
        line("%s", "Radio   BLE + ESP-NOW");
    } else if (p == 3) {
        line("RAM free %u of %u KB", (unsigned)in.heapFreeKB, (unsigned)in.heapTotalKB);
        line("App %u of %u KB", (unsigned)in.appKB, (unsigned)in.slotKB);
        line("Update slot %c (2 slots)", in.slot);
        line("Messages saved %u", in.messages);
    } else if (p == 4) {
        line("Battery %u%%  %.2f V", in.batteryPct, in.volts);
        line("%s", in.chargeText);
        line("%s%s", in.modeName, in.modeAuto ? " (auto)" : "");
        line("Up %uh %02um", (unsigned)(in.uptimeS / 3600), (unsigned)((in.uptimeS / 60) % 60));
    } else if (p == 5) {
        if (!in.paired) { line("%s", "Not paired yet"); line("%s", "Shake both pets to pair"); }
        else { line("Paired: %s", in.relation); line("Since   %s", in.since); line("Games  W %u / L %u", (unsigned)in.wins, (unsigned)in.losses); }
    } else {
        line("%s", in.cert);
        line("Developer mode: %s", in.devMode ? "On" : "Off");
        line("Developer key: %s", in.devKey ? "enrolled" : "none");
        line("%s", "Data stays on the pets");
    }
    row(d, 62, "Tilt: page   Knock: next");
}

}  // namespace UiAbout
