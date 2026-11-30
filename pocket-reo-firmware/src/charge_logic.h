#pragma once
// Charge-state logic with no Arduino dependencies (unit-tested on a PC).
// The TP4056 charge LED pins are not wired by default, so "Full" is inferred from the battery
// voltage while USB is present. If you wire the TP4056 CHRG pin (through a divider), pass it as `chrg`.
#include <stdint.h>
#include "battery_logic.h"

namespace ChargeLogic {

enum State : uint8_t { NotCharging, Charging, Full };

struct Tracker {
    State s = NotCharging;
    uint8_t fullStreak = 0;
    // usb: USB 5 V present. volts: smoothed battery volts. chrg: -1 unknown, 0 = CHRG low (charging), 1 = released.
    void update(bool usb, float volts, int chrg = -1) {
        if (!usb) { s = NotCharging; fullStreak = 0; return; }
        if (chrg == 0) { s = Charging; fullStreak = 0; return; }
        if (chrg == 1 && volts >= 4.0f) { s = Full; fullStreak = 3; return; }
        if (volts >= REO_FULL_V) { if (fullStreak < 255) ++fullStreak; }
        else if (volts < REO_FULL_CLEAR_V) fullStreak = 0;
        s = fullStreak >= 3 ? Full : Charging;
    }
};

// Percent to show. While charging the cell voltage reads above its resting value, so a fixed offset is
// removed and the result is capped at 99 until the charger says Full. It is an approximation.
inline uint8_t displayPercent(State s, float volts) {
    if (s == Full) return 100;
    if (s == Charging) {
        const uint8_t p = BatteryLogic::percentFromVolts(volts - REO_CHARGE_OFFSET_V);
        return p > 99 ? 99 : p;
    }
    return BatteryLogic::percentFromVolts(volts);
}

}  // namespace ChargeLogic
