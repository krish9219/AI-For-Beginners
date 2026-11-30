#pragma once
// Pure battery maths (no Arduino dependencies) so it can be unit-tested on a PC.
#include <stdint.h>
#include <math.h>
#include "config.h"

namespace BatteryLogic {

// Approximate single-cell LiPo open-circuit curve. The top of the curve
// (4.20/4.15/4.10/4.05/4.00/3.95 V -> 100/95/90/84/78/72 %) matches published
// lookup tables; the lower points are typical values. Voltage is a poor
// state-of-charge gauge, especially under load, so the percent is a guide.
// The low-battery trigger uses volts (REO_BATT_LOW_V), not this table.
struct Pt { uint16_t mv; uint8_t pct; };
constexpr Pt curve[] = {
    {4200,100},{4150,95},{4100,90},{4050,84},{4000,78},{3950,72},
    {3900,65},{3850,56},{3800,46},{3750,34},{3700,22},{3650,14},
    {3600,9},{3500,4},{3300,1},{3000,0}
};
constexpr int curveN = sizeof(curve)/sizeof(curve[0]);

inline uint8_t percentFromVolts(float volts) {
    const float mv = volts*1000.0f;
    if (mv >= curve[0].mv) return 100;
    if (mv <= curve[curveN-1].mv) return 0;
    for (int i = 1; i < curveN; ++i) {
        if (mv >= curve[i].mv) {
            const float span = curve[i-1].mv - curve[i].mv;
            const float t = (mv - curve[i].mv)/span;
            return (uint8_t)(curve[i].pct + t*(curve[i-1].pct - curve[i].pct) + 0.5f);
        }
    }
    return 0;
}

// Sort s[0..n) in place, drop `trim` from each end, return the median of the rest.
inline uint16_t trimmedMedian(uint16_t *s, uint8_t n, uint8_t trim) {
    for (uint8_t i = 1; i < n; ++i) {
        const uint16_t v = s[i]; int j = i-1;
        while (j >= 0 && s[j] > v) { s[j+1] = s[j]; --j; }
        s[j+1] = v;
    }
    if (n <= 2*trim) trim = 0;
    return s[(trim + (n-trim))/2];
}

struct Filter {
    float volts = 0.0f;       // smoothed volts
    uint8_t pct = 100;        // displayed percent (dead-banded)
    bool low = false;         // low-battery state (hysteresis)
    float outlierV = 0.0f;
    uint8_t outlierStreak = 0;
    uint32_t rejected = 0;

    // Feed one new trimmed-median reading (volts). Returns true if it was accepted.
    bool update(float v, bool *newlyLow = nullptr) {
        if (newlyLow) *newlyLow = false;
        if (volts > 0.01f && fabsf(v - volts) > REO_BATT_OUTLIER_V) {
            if (outlierStreak && fabsf(v - outlierV) < REO_BATT_RELOCK_V) {
                outlierStreak = 0; volts = v; pct = percentFromVolts(volts);   // real fast move
            } else {
                outlierV = v; ++outlierStreak; ++rejected; return false;       // spike
            }
        } else {
            outlierStreak = 0;
            volts = (volts <= 0.01f) ? v : volts*0.85f + v*0.15f;
            const uint8_t cand = percentFromVolts(volts);
            const int d = (int)cand - (int)pct;
            if (d >= REO_BATT_DEADBAND_PCT || -d >= REO_BATT_DEADBAND_PCT || cand == 100 || cand == 0)
                pct = cand;
        }
        if (!low && volts <= REO_BATT_LOW_V) { low = true; if (newlyLow) *newlyLow = true; }
        else if (low && volts >= REO_BATT_LOW_CLEAR_V) low = false;
        return true;
    }
};

}  // namespace BatteryLogic
