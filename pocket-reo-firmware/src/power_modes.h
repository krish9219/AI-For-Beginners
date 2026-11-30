#pragma once
// Power modes (pure logic, unit-tested on a PC: tests/test_modes.cpp).
//
//   Normal         everything on; 3 s radio peeks while asleep          (model: ~2 days typical)
//   Battery saver  most things work; 6 s peeks, dimmer, shorter timeouts, no auto-play      (~3.6 days)
//   Deep saver     only the essentials: messages, faces, clock, battery, settings.
//                  20 s peeks, dim static face, no games / auto-play / pick-up wake / tap sounds (~10+ days)
//   Always on      developer only (USB serial debugging); never sleeps
//
// Auto saver (like a phone): at <= 20 % the pet moves up to Battery saver, at <= 10 % to Deep saver, unless a
// charger is plugged in. The user's own choice is never made *less* saving by the automatic level.
#include <stdint.h>

namespace PowerModes {

enum Mode : uint8_t { Normal = 0, Saver = 1, Deep = 2, AlwaysOn = 3 };

struct Params {
    const char *name;
    uint8_t periodS;          // deep-sleep peek period (0 = never sleeps)
    uint16_t displayMs;       // Home screen stays lit this long
    uint16_t menuMs;          // menu screens stay lit this long
    uint16_t sleepAfterMs;    // screen off -> deep sleep after this long
    uint8_t maxBrightness;    // highest Brightness setting index allowed (0..4)
    uint16_t frameMs;         // screen redraw interval
    bool animate;             // blink / look-around / hop / sway
    bool autoPlay;            // idle pets play by themselves
    bool pickupWake;          // wake the screen on a pick-up
    bool games;               // pair games
    bool feedback;            // tap chirps and buzzes (message alerts always work)
    const char *blurb;        // one line shown under the picker (<= 25 characters); life figures come from tools/battery_modes.py
};

constexpr uint8_t DEEP_PERIOD_S = 20;     // the longest period: senders keep trying for this long + margin

constexpr Params table[4] = {
    //  name             period display menu   sleep  bright frame anim   auto   pickup games  feedback  blurb
    {"Normal",           3,     10000, 45000, 10000, 4,     105,  true,  true,  true,  true,  true,   "All features. ~2 days"},
    {"Battery saver",    6,      8000, 30000,  8000, 2,     140,  true,  false, true,  true,  true,   "Fewer extras. ~3-4 days"},
    {"Deep saver",       DEEP_PERIOD_S, 5000, 20000, 4000, 1, 400, false, false, false, false, false,  "Essentials only. ~10 days"},
    {"Always on",        0,     10000, 45000,     0, 4,     105,  true,  true,  true,  true,  true,   "Developer. Never sleeps"},
};

inline const Params &params(Mode m) { return table[m <= AlwaysOn ? m : Normal]; }

struct Auto {
    uint8_t level = 0;        // 0 none, 1 -> Battery saver, 2 -> Deep saver
    void update(bool usb, uint8_t pct) {
        if (usb) { level = 0; return; }                 // charging: back to the user's mode
        if (pct <= 10) level = 2;
        else if (pct <= 20 && level < 1) level = 1;
    }
};

// The mode actually used: the deeper of the user's choice and the automatic level. Always on is never overridden.
inline Mode effective(Mode user, uint8_t autoLevel, bool autoEnabled) {
    if (user == AlwaysOn || !autoEnabled) return user;
    const Mode a = autoLevel >= 2 ? Deep : autoLevel == 1 ? Saver : Normal;
    return a > user ? a : user;
}

// Brightness index actually applied (the user's setting, capped by the mode).
inline uint8_t brightnessIndex(uint8_t userIdx, Mode m) {
    const uint8_t cap = params(m).maxBrightness;
    return userIdx > cap ? cap : userIdx;
}

}  // namespace PowerModes
