#pragma once
// Battery sensing: calibrated millivolt reads, taken one sample per loop pass
// (2 ms apart) so the main loop never blocks. See battery_logic.h for the maths.
#include <Arduino.h>
#include "battery_logic.h"

namespace Battery {

constexpr uint8_t BURST = 17;      // samples per measurement
constexpr uint8_t TRIM = 4;        // dropped from each end before the median

inline BatteryLogic::Filter f;
inline uint16_t buf[BURST];
inline uint8_t n = 0;
inline bool bursting = false;
inline uint32_t nextAt = 0, sampleAt = 0;
inline uint8_t tries = 0;
inline float lastPinMv = 0.0f;
inline uint32_t measurements = 0;   // completed measurements since boot
inline bool newLowFlag = false;    // set when the battery just crossed into low

inline float volts() { return f.volts; }
inline uint8_t pct() { return f.pct; }
inline bool low() { return f.low; }

inline void begin() {
    analogSetPinAttenuation(REO_BATTERY_PIN, ADC_11db);  // ~0..2.5 V at the pin
    pinMode(REO_BATTERY_PIN, ANALOG);
}

// Blocking read used once at boot / wake (about 40 ms).
inline float readOnce() {
    uint16_t s[BURST];
    (void)analogReadMilliVolts(REO_BATTERY_PIN);  // settling sample
    uint8_t k = 0;
    for (uint8_t i = 0; i < BURST; ++i) {
        const uint32_t mv = analogReadMilliVolts(REO_BATTERY_PIN);
        if (mv > 0) s[k++] = (uint16_t)mv;
        delay(2);
    }
    if (k < 9) return -1.0f;
    lastPinMv = BatteryLogic::trimmedMedian(s, k, TRIM);
    return lastPinMv/1000.0f*REO_BATT_DIVIDER;
}

inline void primeFromBoot() {
    const float v = readOnce();
    if (v > 0) { f.update(v); f.pct = BatteryLogic::percentFromVolts(f.volts); f.low = f.volts <= REO_BATT_LOW_V; }
}

inline void tick(uint32_t now) {
    newLowFlag = false;
    if (!bursting) {
        if (static_cast<int32_t>(now - nextAt) >= 0) { bursting = true; n = 0; sampleAt = now; (void)analogReadMilliVolts(REO_BATTERY_PIN); }
        return;
    }
    if (static_cast<int32_t>(now - sampleAt) < 0) return;
    sampleAt = now + 2;
    const uint32_t mv = analogReadMilliVolts(REO_BATTERY_PIN);
    if (mv > 0) buf[n++] = (uint16_t)mv;          // a 0 reading is an ADC fault, not "empty"

    if (n < BURST && ++tries < BURST + 6) return;
    bursting = false; nextAt = now + REO_BATT_PERIOD_MS;
    const uint8_t got = n; tries = 0;
    if (got < 9) { Serial.println("Reo: battery ADC fault, keeping last value"); return; }
    lastPinMv = BatteryLogic::trimmedMedian(buf, got, TRIM);
    bool newly = false;
    const bool ok = f.update(lastPinMv/1000.0f*REO_BATT_DIVIDER, &newly);
    newLowFlag = newly;
    ++measurements;
    Serial.printf("Reo: battery pin %.0f mV -> %.2f V %u%%%s\n", lastPinMv, f.volts, f.pct, ok ? "" : " (spike rejected)");
}

}  // namespace Battery
