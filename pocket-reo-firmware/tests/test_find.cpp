// g++ -std=c++17 -Isrc tests/test_find.cpp -o /tmp/tfi && /tmp/tfi
#include <cstdio>
#include "find_core.h"
using namespace Find;
static int fails = 0;
#define CHECK(c) do { if (!(c)) { printf("FAIL line %d: %s\n", __LINE__, #c); ++fails; } } while (0)
int main() {
    using PowerModes::Normal; using PowerModes::Saver; using PowerModes::Deep; using PowerModes::AlwaysOn;
    // deeper modes beacon less often; every period is a whole number of that mode's sleep periods
    CHECK(periodS(Normal) < periodS(Saver) && periodS(Saver) < periodS(Deep));
    CHECK(periodS(Normal) % PowerModes::params(Normal).periodS == 0);
    CHECK(periodS(Saver) % PowerModes::params(Saver).periodS == 0);
    CHECK(periodS(Deep) % PowerModes::params(Deep).periodS == 0);
    CHECK(periodS(AlwaysOn) > 0);
    // the window holds many advertising events, so a scanning phone hears it at once
    CHECK(WINDOW_MS / ADV_INTERVAL_MS >= 10);

    // payload
    const uint8_t mac[6] = {0x11, 0x22, 0x33, 0x44, 0x55, 0x66};
    uint8_t p[PAYLOAD_LEN];
    CHECK(payload(p, mac, 87, Charging | Ringing) == PAYLOAD_LEN);
    CHECK(p[0] == 0xff && p[1] == 0xff && p[2] == 'R' && p[3] == 'e' && p[4] == VERSION);
    CHECK(p[5] == 0x33 && p[6] == 0x44 && p[7] == 0x55 && p[8] == 0x66);
    CHECK(p[9] == 87 && p[10] == (Charging | Ringing));
    CHECK(isBeacon(p, sizeof p));
    payload(p, mac, 250, 0xff); CHECK(p[9] == 100 && p[10] == (Charging | Ringing | LowBattery));   // clamped, unknown bits dropped
    p[3] = 'x'; CHECK(!isBeacon(p, sizeof p));
    CHECK(!isBeacon(p, 10));
    // flags + manufacturer record + name must fit one 31-byte advertisement
    CHECK(3 + (2 + PAYLOAD_LEN) + (2 + 10) <= 31);

    // commands
    uint8_t secs = 0;
    const uint8_t ring[2] = {0xF1, 20}, stop[2] = {0xF0, 0}, zero[2] = {0xF1, 0}, tooLong[2] = {0xF1, 61}, bad[2] = {0xF0, 1};
    CHECK(parse(ring, 2, secs) == Ring && secs == 20);
    CHECK(parse(stop, 2, secs) == Stop);
    CHECK(parse(zero, 2, secs) == None && parse(tooLong, 2, secs) == None && parse(bad, 2, secs) == None);
    CHECK(parse(ring, 1, secs) == None && parse(ring, 3, secs) == None);
    const uint8_t settings[8] = {0x01, 0x01, 0, 0, 0, 0, 0, 0};                         // a normal …1202 settings write
    CHECK(parse(settings, 8, secs) == None);

    // deep-sleep bookkeeping: a beacon every periodS of sleep, whatever the peek period
    uint16_t acc = 0; int beacons = 0;
    for (int i = 0; i < 60; ++i) if (dueAfterSleep(acc, PowerModes::params(Normal).periodS, Normal)) ++beacons;   // 180 s
    CHECK(beacons == 180 / periodS(Normal));
    acc = 0; beacons = 0;
    for (int i = 0; i < 27; ++i) if (dueAfterSleep(acc, PowerModes::params(Deep).periodS, Deep)) ++beacons;      // 540 s
    CHECK(beacons == 540 / periodS(Deep));
    acc = 65530; CHECK(dueAfterSleep(acc, 20, Deep) && acc == 0);                                                 // no overflow

    printf(fails ? "FIND TESTS FAILED (%d)\n" : "find tests: all passed\n", fails);
    return fails ? 1 : 0;
}
