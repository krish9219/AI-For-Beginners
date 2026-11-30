#pragma once
// Find my Reo (pure logic, unit-tested on a PC: tests/test_find.cpp).
//
// The pet has no GPS. It helps the owner's phone find it instead:
//   * Beacon: every periodS() seconds the pet advertises for WINDOW_MS (connectable) with a small manufacturer-data
//     record (below). The Reo One app remembers WHERE THE PHONE WAS each time it hears this beacon ("last seen"),
//     and shows a hot/cold radar while it can hear it.
//   * Ring: during a beacon window the owner's phone (already bonded through App Pair; nobody else is accepted) may
//     connect and write  F1 <seconds>  to the …1202 characteristic. The pet then chimes (even when muted), buzzes
//     and shows "Here I am!" until a touch, F0 00, or the time runs out. A find connection may do nothing else and is
//     dropped after HOLD_MS without a valid command.
// Battery cost (tools/battery_modes.py): about 10 % of the life in each mode. The owner can switch it off in the app.
#include <stddef.h>
#include <stdint.h>
#include "power_modes.h"

namespace Find {

constexpr uint16_t COMPANY = 0xFFFF;       // Bluetooth SIG "no company / testing" ID until a company ID is registered
constexpr uint8_t MAGIC0 = 'R', MAGIC1 = 'e', VERSION = 1;
constexpr uint32_t WINDOW_MS = 1000;       // connectable advertising per beacon
constexpr uint16_t ADV_INTERVAL_MS = 60;   // ~16 advertising events per window: a scanning phone hears it at once
constexpr uint32_t HOLD_MS = 4000;         // a find connection must send a command within this
constexpr uint8_t RING_S_MAX = 60;
constexpr uint8_t PAYLOAD_LEN = 11;

inline uint16_t periodS(PowerModes::Mode m) {
    switch (m) {
        case PowerModes::Normal: return 30;
        case PowerModes::Saver:  return 60;
        case PowerModes::Deep:   return 180;
        default:                 return 15;   // Always on (developer): never sleeps, so beacons are cheap
    }
}

enum Flag : uint8_t { Charging = 1, Ringing = 2, LowBattery = 4 };

// Manufacturer-specific data (AD type 0xFF), 11 bytes:
//   company u16 LE, 'R', 'e', version, id[4] (last 4 bytes of the Bluetooth address), battery %, flags
inline size_t payload(uint8_t out[PAYLOAD_LEN], const uint8_t mac[6], uint8_t pct, uint8_t flags) {
    out[0] = COMPANY & 0xff; out[1] = COMPANY >> 8;
    out[2] = MAGIC0; out[3] = MAGIC1; out[4] = VERSION;
    for (int i = 0; i < 4; ++i) out[5 + i] = mac[2 + i];
    out[9] = pct > 100 ? 100 : pct;
    out[10] = flags & (Charging | Ringing | LowBattery);
    return PAYLOAD_LEN;
}

// Is this advertisement record a Pocket Reo find beacon? (the app does the same check)
inline bool isBeacon(const uint8_t *p, size_t n) {
    return n == PAYLOAD_LEN && p[0] == (COMPANY & 0xff) && p[1] == (COMPANY >> 8) && p[2] == MAGIC0 && p[3] == MAGIC1 && p[4] == VERSION;
}

enum Cmd : uint8_t { None = 0, Ring = 1, Stop = 2 };

// Commands written to …1202: F1 <1..60 s> ring, F0 00 stop. Anything else is not a find command.
inline Cmd parse(const uint8_t *p, size_t n, uint8_t &secs) {
    if (n != 2) return None;
    if (p[0] == 0xF1 && p[1] >= 1 && p[1] <= RING_S_MAX) { secs = p[1]; return Ring; }
    if (p[0] == 0xF0 && p[1] == 0) return Stop;
    return None;
}

// Deep-sleep bookkeeping: seconds slept since the last beacon live in RTC memory. Returns true when one is due.
inline bool dueAfterSleep(uint16_t &accumS, uint8_t sleptS, PowerModes::Mode m) {
    const uint32_t t = uint32_t(accumS) + sleptS;
    if (t >= periodS(m)) { accumS = 0; return true; }
    accumS = static_cast<uint16_t>(t);
    return false;
}

}  // namespace Find
