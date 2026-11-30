// g++ -std=c++17 -Isrc tests/test_modes.cpp -o /tmp/tmo && /tmp/tmo
#include <cstdio>
#include "power_modes.h"
#include "config.h"
using namespace PowerModes;
static int fails = 0;
#define CHECK(c) do { if (!(c)) { printf("FAIL line %d: %s\n", __LINE__, #c); ++fails; } } while (0)
int main() {
    // each deeper mode saves more: longer period, shorter timeouts, fewer features
    CHECK(params(Normal).periodS < params(Saver).periodS && params(Saver).periodS < params(Deep).periodS);
    CHECK(params(Normal).displayMs >= params(Saver).displayMs && params(Saver).displayMs > params(Deep).displayMs);
    CHECK(params(Normal).maxBrightness > params(Saver).maxBrightness && params(Saver).maxBrightness > params(Deep).maxBrightness);
    CHECK(params(Normal).autoPlay && !params(Saver).autoPlay && !params(Deep).autoPlay);
    CHECK(params(Saver).games && !params(Deep).games && !params(Deep).pickupWake && !params(Deep).animate && !params(Deep).feedback);
    CHECK(params(AlwaysOn).periodS == 0 && params(AlwaysOn).sleepAfterMs == 0);
    CHECK(params((Mode)9).periodS == params(Normal).periodS);              // out-of-range value is safe
    // the message sender keeps trying longer than the longest sleep period + listen window
    CHECK(REO_MSG_BURST_MS > (uint32_t)DEEP_PERIOD_S * 1000 + REO_LISTEN_WINDOW_MS);
    CHECK(DEEP_PERIOD_S == params(Deep).periodS);
    // auto saver
    Auto a;
    a.update(false, 50); CHECK(a.level == 0);
    a.update(false, 20); CHECK(a.level == 1);
    a.update(false, 12); CHECK(a.level == 1);
    a.update(false, 10); CHECK(a.level == 2);
    a.update(false, 15); CHECK(a.level == 2);                // never relaxes by itself while unplugged
    a.update(true, 15);  CHECK(a.level == 0);                // charger: back to normal at once
    a.update(false, 15); CHECK(a.level == 1);
    // effective mode: deeper of user's choice and automatic level
    CHECK(effective(Normal, 0, true) == Normal);
    CHECK(effective(Normal, 1, true) == Saver && effective(Normal, 2, true) == Deep);
    CHECK(effective(Saver, 1, true) == Saver && effective(Saver, 2, true) == Deep);
    CHECK(effective(Deep, 0, true) == Deep && effective(Deep, 1, true) == Deep);     // never made LESS saving
    CHECK(effective(Normal, 2, false) == Normal);                                      // auto saver switched off
    CHECK(effective(AlwaysOn, 2, true) == AlwaysOn);                                   // developer mode wins
    // brightness cap
    CHECK(brightnessIndex(4, Normal) == 4 && brightnessIndex(4, Saver) == 2 && brightnessIndex(4, Deep) == 1);
    CHECK(brightnessIndex(0, Deep) == 0);
    printf(fails ? "MODE TESTS FAILED (%d)\n" : "mode tests: all passed\n", fails);
    return fails ? 1 : 0;
}
