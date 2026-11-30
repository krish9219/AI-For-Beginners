# What was verified, and how — and what was NOT

**No real board was available.** Everything below ran on a PC or in the compiler. Hardware-dependent behaviour is listed
at the end with the exact test to run when the parts arrive. Nothing here is a hardware test.

## Verified (PC / compiler)

| Area | How | Result |
|---|---|---|
| Builds | PlatformIO, espressif32@6.8.1, pinned U8g2 2.36.18 + NimBLE 1.4.3, **3 environments** | all succeed, no warnings; RAM 14.4 %, flash ≈ 34 % of the 3 MB slot (v2.9: 78 % of a 1.25 MB slot) |
| Faces = v5 artwork | `tools/face_parity.py`: 4,560 states (36 faces × Boy/Girl × frames × 4 gaze positions × 3 blink states × hop × sway) rendered by the Python v5 renderer **and** by the firmware's `faces.h` through the real U8g2 C library | **4,544 identical; 16 states differ by exactly 1 pixel** (a Worried/Scared sweat-drop edge touching a lash). 960 → 16 differing pixels after merging touching parts into shared sprites |
| Battery maths | `tests/test_battery.cpp` | percent curve monotonic and exact at the published top-of-curve points; trimmed median ignores spikes; one-tick spike rejected, real drop re-locks; low-battery hysteresis; fires once per crossing; **regression for the v2.9 bug** (ADC full scale ≈ 2.5 V, not 3.3 V) |
| Messages | `tests/test_messages.cpp` | presets fit; sanitising; 8-slot ring, newest first; unread/delivered marks; duplicate-id memory; flash record CRC rejects corruption and bad indexes |
| Message delivery | `tests/sim_messaging.cpp`: two simulated pets, lossy radio, receiver in the deep-sleep listen cycle, the **same engine the firmware uses** | clean channel 100 %; 5 % loss 99.95 %; 10 % 99.95 %; 20 % 99.67 %; 30 % 98.65 %; 50 % 91 %. Median latency ≈ 1.4 s, 95th percentile ≈ 2.7 s (clean). No duplicates even with 40 % loss and lost acks |
| Message screens | `host/ui_host.cpp` renders 22 screens with the firmware's `ui_msg.h` and real U8g2 fonts | caught and fixed: two footers running off the screen, captions over the boy's bow tie, a 23-character limit bug |

## Sources checked (not from memory)

* ESP32-C3 ADC range at 12 dB ≈ 2500 mV (ESP-IDF v4.4 docs; chip-dependent) — [docs.espressif.com ADC v4.4](https://docs.espressif.com/projects/esp-idf/en/v4.4.5/esp32c3/api-reference/peripherals/adc.html), newer docs defer to the datasheet — [ADC v6.0](https://docs.espressif.com/projects/esp-idf/en/v6.0/esp32c3/api-reference/peripherals/adc/index.html)
* Strapping pins GPIO 2 / 8 / 9 and GPIO 2 having no default pull-up — [esptool boot-mode selection](https://docs.espressif.com/projects/esptool/en/latest/esp32c3/advanced-topics/boot-mode-selection.html), [Espressif hardware guidelines](https://docs.espressif.com/projects/esp-hardware-design-guidelines/en/latest/esp32c3/hardware-development.html)
* ESP-NOW: broadcast cannot be encrypted; encrypted peers limited — [ESP-NOW API](https://docs.espressif.com/projects/esp-idf/en/stable/esp32s3/api-reference/network/esp_now.html), [ESP-NOW FAQ](https://docs.espressif.com/projects/espressif-esp-faq/en/latest/application-solution/esp-now.html)
* Deep sleep: wake from GPIO 0–5 only, Wi-Fi cannot be kept — [sleep modes](https://docs.espressif.com/projects/esp-idf/en/v4.4/esp32c3/api-reference/system/sleep_modes.html); deep-sleep 5 µA and Wi-Fi RX ≈ 84 mA (older datasheet) — [ESP32-C3 datasheet](https://documentation.espressif.com/esp32-c3_datasheet_en.html)
* MPU-6050 accelerometer-only cycle mode at 1.25 Hz (`PWR_MGMT_1`=0x28, `PWR_MGMT_2`=0x07); reports that motion interrupts do not work in that mode, so the firmware polls — [InvenSense/TDK forum](https://adm.invensense.tdk.com/mpu6050-low-power-mode)
* LiPo voltage → percent is only valid at rest and is a poor gauge under load — [fuel-gauging note](https://applied-ee.github.io/embedded/docs/power-battery/li-ion-integration/fuel-gauging-and-soc/), [Analog Devices](https://www.analog.com/en/resources/technical-articles/inaccuracies-of-estimating-remaining-cell-capacity-with-voltage-measurements-alone.html). Only the top of the curve is source-backed; the percent is a guide, the low-battery trigger uses volts
* TP4056 modules: sources disagree on charging while powering a load — see the check in `WIRING.md`
* Confirmed in the installed libraries: U8g2 has `drawFilledEllipse`; the Arduino core's `analogReadMilliVolts` uses the chip's eFuse ADC calibration; the SDK has deep-sleep GPIO wake, pin hold and RTC-backed system time

## Battery life — an ESTIMATE, not a measurement

Assumptions: LiPo 600 mAh, ~85 % usable. Datasheet-class figures: Wi-Fi RX ≈ 84 mA, CPU 80 MHz ≈ 15 mA, deep sleep 5 µA (chip only).

| Mode | Estimate |
|---|---|
| v2.9 (radio and CPU always on) | ≈ 95 mA → **about 5–6 hours** |
| v3.0 Saver, paired (0.25 s boot at ~20 mA + 0.22 s listen at ~84 mA every 3 s) | ≈ 8 mA → **about 2–3 days** |
| v3.0 Saver, not paired (no radio) | ≈ 2 mA → **about 10 days** |
| Slide switch OFF | 0 |

The sleeping floor of the other parts (MPU-6050 cycle mode, TTP223, SSD1306 off, regulator, divider) is **not** counted: measure it.
A 6 s listen period roughly halves the paired figure's power (latency up to ~6 s): change `REO_LISTEN_PERIOD_S` (the send burst follows it).

## NOT verified — needs the real board

1. **Battery calibration** — compare the Battery page with a multimeter at several charge levels.
2. **Deep sleep** — touch wake, 3 s peek timing, the MPU cycle-mode pick-up wake, pins held LOW (motor/buzzer silent in sleep), time kept through sleep.
3. **Sleeping-receiver messaging** — the simulation assumes the radio is ready 150 ms after a timer wake and listens 220 ms; measure the real value and adjust `REO_LISTEN_WINDOW_MS`.
4. **Sleep current** — put a meter in series with the battery: expect tens of µA to well under 1 mA asleep.
5. Pair games, pairing, auto-play, BLE app pairing — unchanged from v2.9 and still never run on two real boards.
6. Slide switch + TP4056 charging behaviour (see `WIRING.md`).
7. **ESP-NOW encryption is NOT implemented.** Pet-to-pet packets (messages included) are unencrypted; a nearby listener could read or spoof them. A proper fix (key exchange at pairing) needs two boards to validate.
8. The "hold, then the release selects the first menu item" wrinkle from v2.9 is still unexplained.
