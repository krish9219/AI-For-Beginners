// g++ -std=c++17 -Isrc tests/test_charge.cpp -o /tmp/tc && /tmp/tc
#include <cstdio>
#include "charge_logic.h"
using namespace ChargeLogic;
static int fails = 0;
#define CHECK(c) do { if (!(c)) { printf("FAIL line %d: %s\n", __LINE__, #c); ++fails; } } while (0)
int main() {
    Tracker t;
    t.update(false, 4.20f); CHECK(t.s == NotCharging);                 // no USB: never "charging", even at 4.2 V
    t.update(true, 3.80f);  CHECK(t.s == Charging);                    // USB + mid battery
    t.update(true, 4.18f); t.update(true, 4.18f); CHECK(t.s == Charging);   // 2 readings: not yet
    t.update(true, 4.18f);  CHECK(t.s == Full);                        // 3rd: full
    t.update(true, 4.12f);  CHECK(t.s == Full);                        // small dip: stays full (hysteresis)
    t.update(true, 4.05f);  CHECK(t.s == Charging);                    // real drop: back to charging
    t.update(false, 4.05f); CHECK(t.s == NotCharging && t.fullStreak == 0);   // unplugged
    Tracker c;                                                          // CHRG pin overrides the inference
    c.update(true, 4.19f, 0); CHECK(c.s == Charging);
    c.update(true, 4.19f, 1); CHECK(c.s == Full);
    c.update(true, 3.5f, 1);  CHECK(c.s == Charging);                  // CHRG released but battery low: don't claim Full
    // displayed percent
    CHECK(displayPercent(Full, 4.1f) == 100);
    CHECK(displayPercent(NotCharging, 3.95f) == BatteryLogic::percentFromVolts(3.95f));
    CHECK(displayPercent(Charging, 4.19f) <= 99);                      // never shows 100 until Full
    CHECK(displayPercent(Charging, 3.90f) < BatteryLogic::percentFromVolts(3.90f));   // charge offset removed
    // OFF-screen style single read: 3 identical updates decide Full
    Tracker o; for (int i = 0; i < 3; ++i) o.update(true, 4.19f); CHECK(o.s == Full);
    printf(fails ? "CHARGE TESTS FAILED (%d)\n" : "charge tests: all passed\n", fails);
    return fails ? 1 : 0;
}
