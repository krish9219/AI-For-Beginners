// Host unit tests for battery_logic.h:  g++ -std=c++17 -Isrc tests/test_battery.cpp -o /tmp/tb && /tmp/tb
#include <cstdio>
#include <cstdlib>
#include "battery_logic.h"
using namespace BatteryLogic;
static int fails = 0;
#define CHECK(c) do { if (!(c)) { printf("FAIL line %d: %s\n", __LINE__, #c); ++fails; } } while (0)

int main() {
    // percent curve: monotonic, exact at published top-of-curve points
    CHECK(percentFromVolts(4.20f) == 100);
    CHECK(percentFromVolts(4.15f) == 95);
    CHECK(percentFromVolts(4.10f) == 90);
    CHECK(percentFromVolts(4.05f) == 84);
    CHECK(percentFromVolts(4.00f) == 78);
    CHECK(percentFromVolts(3.95f) == 72);
    CHECK(percentFromVolts(5.00f) == 100);
    CHECK(percentFromVolts(2.50f) == 0);
    uint8_t prev = 255;
    for (int mv = 4300; mv >= 2900; mv -= 5) {
        const uint8_t p = percentFromVolts(mv/1000.0f);
        CHECK(p <= prev); prev = p;
    }
    // the v2.9 bug: ADC full scale is ~2.5 V, not 3.3 V. A 3.7 V battery halved is
    // 1.85 V at the pin; reading it as raw/4095*3300 would give 4.88 V -> 100%.
    // Calibrated mV must give ~3.7 V -> a mid percent.
    CHECK(percentFromVolts(1850*2/1000.0f) > 15 && percentFromVolts(1850*2/1000.0f) < 30);
    // trimmed median ignores spikes
    uint16_t a[17] = {1850,1851,1849,1850,1852,1848,1850,1851,1849,1850,1850,9,4095,1850,1849,1851,1850};
    const uint16_t med = trimmedMedian(a, 17, 4);
    CHECK(med >= 1848 && med <= 1852);
    uint16_t b[3] = {5,1,3};
    CHECK(trimmedMedian(b, 3, 4) == 3);   // too few for the trim: plain median
    // filter: spike rejected, real move re-locked after two agreeing reads
    Filter f;
    f.update(3.90f);
    CHECK(fabsf(f.volts - 3.90f) < 1e-4f);
    CHECK(!f.update(2.00f));                       // one-tick spike
    CHECK(fabsf(f.volts - 3.90f) < 1e-4f);
    f.update(3.90f);
    CHECK(!f.update(3.40f));                       // first of a real drop
    CHECK(f.update(3.41f));                        // second agrees -> accepted
    CHECK(fabsf(f.volts - 3.41f) < 1e-3f);
    // low battery hysteresis in volts
    Filter g; bool nl = false;
    g.update(3.70f); CHECK(!g.low);
    for (int i = 0; i < 60; ++i) g.update(3.45f, &nl);
    CHECK(g.low);
    for (int i = 0; i < 60; ++i) g.update(3.58f);  // above LOW but below CLEAR: stays low
    CHECK(g.low);
    for (int i = 0; i < 60; ++i) g.update(3.70f);
    CHECK(!g.low);
    // newlyLow fires exactly once per crossing
    Filter h; int fired = 0; bool n2 = false;
    h.update(3.80f);
    for (int i = 0; i < 80; ++i) { h.update(3.40f, &n2); fired += n2; }
    CHECK(fired == 1);
    // display deadband: a 1-point wobble never moves the shown percent
    Filter d; d.update(3.85f); const uint8_t shown = d.pct;
    d.update(3.851f); d.update(3.849f);
    CHECK(d.pct == shown);
    printf(fails ? "BATTERY TESTS FAILED (%d)\n" : "battery tests: all passed\n", fails);
    return fails ? 1 : 0;
}
