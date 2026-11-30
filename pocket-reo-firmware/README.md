# Pocket Reo — firmware v3.2

Keychain panda pet: ESP32-C3 SuperMini, 0.96" 128×64 OLED, MPU-6050, TTP223 touch, buzzer, vibration motor, LiPo.
36 faces, 7 pair games, **pair messaging**, deep-sleep **Saver** mode, BLE app settings (Reo One), slide on/off switch,
**Find my Reo**.

## What is new in v3.2

| | |
|---|---|
| **Reo One app protocol** | live status, extra settings and messages over Bluetooth (`…1202`, `…1203`); the app can read the inbox and send texts or faces through the pet (`docs/APP_PROTOCOL.md`). App Pair stays open while the app is in use. |
| **Find my Reo** | a 1-second Bluetooth beacon every 30 / 60 / 180 s (by power mode) lets the owner's phone record where it last saw the pet, show a hot/cold radar, and make it ring (even when muted; a touch stops it). Only the bonded phone can connect; about 10 % of battery life; can be switched off (`src/find_core.h`). |
| **Signed 3.2.0 package** | `release/PocketReo-3.2.0.reo` (development key) for app updates; `release/update.json`. |

Battery figures with the beacon on (model, typical paired day): Normal ≈ 1.9 d, Battery saver ≈ 3.4 d, Deep saver ≈ 10.3 d
(`docs/POWER_MODES.md`).

## What was new in v3.1 (on top of v3.0)

| | |
|---|---|
| **Three power modes + Auto saver** | *Normal* (all features, ~2 days), *Battery saver* (most features, ~3.7 days), *Deep saver* (essentials only, ~11 days), model estimates. Auto saver steps up at 20 % / 10 % battery and returns when charging (`docs/POWER_MODES.md`). |
| **About screen** | seven phone-style pages: what it is, device/ID/firmware, hardware, memory and storage, status, pairing, legal + developer. |
| **Phone-like power switch** | switch OFF + charger plugged in shows a charge screen and does **not** boot; touch is dead while OFF. Needs the v3.1 wiring (`WIRING.md`). |
| **OTA updates from the phone** | signed packages streamed over Bluetooth; only with the charger connected, ≥ 50 % battery, switch ON, pet idle; hash checked, automatic rollback (`docs/OTA_PROTOCOL.md`). |
| **Developer mode** | set from the app; accepts developer-signed builds. (USB flashing itself cannot be locked by firmware — see the OTA doc.) |
| Business docs | `docs/COST_AND_PRICING.md`, `docs/AI_AND_SPEAKER.md`, `docs/USP_AND_GAPS.md`, `docs/sound_demos/`. |

## What was new in v3.0

| | |
|---|---|
| **New faces** | all 36 faces redrawn in the v5 style (big solid eyes, small inward pupils, chunky nose, cat mouth), animated: blink, look-around, wake hop, dance sway, laugh bounce. |
| **Messaging** | paired pets can talk: 22 quick messages, a write-your-own wheel (20 characters), "send my face", an 8-message inbox saved in flash, chime + buzz on arrival, an envelope on the Home face while unread. Delivery is acknowledged and retried. |
| **Power** | deep sleep between short radio "peeks" (touch wakes at once; a sleeping pet still receives messages). 80 MHz CPU. Battery estimates by mode in `docs/BATTERY_LIFE.md` (a model, not yet measured). |
| **Battery** | calibrated millivolt reads (the v2.9 ADC scale was wrong for the C3), real LiPo curve, volt-based low-battery warning, non-blocking sampling. |
| **Pins** | I2C on GPIO 6/7, battery on GPIO 0; GPIO 2 left free (strapping pin). |
| **Robustness** | flash record with CRC, task watchdog, no blocking delays, pocket-proof wake (no sound, needs a quiet period, can be turned off), 3 MB app partition, pinned libraries. |

See `CHANGELOG.md` for every change and `TESTING.md` for exactly what was verified and what still needs a real board.

## Controls (unchanged)

Tap = wake / change face / select. **Hold 2 s** = open the Menu (on Home) or go back (anywhere else).
Tilt = move in lists. **Right tilt = jump 5** on long lists (faces, quick messages, the write wheel). Sustained left tilt = back.
**Tap on Home while the envelope blinks = open the inbox.**

Menu → **Messages**: Quick message · Write message · Send my face · Inbox · Back.
Menu → Settings: Gender · Vibration · Sound · Brightness · **Motion wake** · **Power mode** · **Auto saver** · **Msg alerts** · App Pair · **About** · Pair day · Unpair.

## Build and flash

```bash
pip install platformio
pio run -e pocket-reo            # real board (v3.1+ wiring): USB serial monitor works, OTA, soft power switch
pio run -e pocket-reo-hardswitch # v3.0 wiring (switch in series with OUT+): no charge sensing, no OTA
pio run -e pocket-reo-wokwi      # simulator build (UART0 serial, deep sleep disabled)
pio run -e pocket-reo-legacy-pins   # v2.9 wiring (I2C 0/1, battery GPIO 2)
```

Ready-made images are in `release/` (`SHA256SUMS.txt`, rebuilt by `tools/make_release.sh`). **The first flash of a v3.0 unit must be over USB** (v3.1 introduced a two-slot partition table); a 3.1 unit can update to 3.2 over the air from the Reo One app (`release/PocketReo-3.2.0.reo`). Flash a merged image at offset 0:

```bash
esptool.py --chip esp32c3 --port <PORT> write_flash 0x0 release/PocketReo-v3.2-pocket-reo-merged.bin
```

If the upload fails, hold BOOT (GPIO 9) while pressing RESET. **Deep sleep drops the USB serial connection**: while developing use the `pocket-reo-wokwi` build (never sleeps) or switch on developer mode in the app and pick Power mode → *Always on (dev)*.

## Tests you can run on a PC

```bash
g++ -std=c++17 -Isrc tests/test_battery.cpp  -o /tmp/tb  && /tmp/tb      # battery maths, incl. the v2.9 ADC bug
g++ -std=c++17 -Isrc tests/test_messages.cpp -o /tmp/tm  && /tmp/tm      # inbox, dedupe, CRC, sanitising
g++ -std=c++17 -Isrc tests/test_charge.cpp   -o /tmp/tc  && /tmp/tc      # charging / full detection
g++ -std=c++17 -Isrc tests/test_modes.cpp    -o /tmp/tmo && /tmp/tmo     # power modes + auto saver rules
g++ -std=c++17 -Isrc tests/test_find.cpp     -o /tmp/tfi && /tmp/tfi     # Find my Reo beacon, payload, ring commands
./tests/run_ota_test.sh                                                  # OTA rules + attacks, real ECDSA (needs libmbedtls-dev, python cryptography)
python3 tools/battery_life.py; python3 tools/battery_options.py; python3 tools/pricing.py   # sourced battery + price models
g++ -std=c++17 -O2 -Isrc tests/sim_messaging.cpp -o /tmp/sim && /tmp/sim # two pets + lossy radio + sleeping receiver
python3 tools/export_faces.py                                            # regenerate src/faces_data.h from the v5 artwork
./host/build_host.sh && python3 tools/face_parity.py                     # firmware faces vs v5 reference, 4,560 states
python3 tools/make_previews.py                                           # sheets + GIFs rendered by the firmware code
```

## Layout

```
src/main.cpp          program (screens, gestures, games, pairing, BLE, power)
src/faces.h           face compositor            src/faces_data.h   GENERATED sprites (tools/export_faces.py)
src/messages.h        presets, inbox             src/msg_engine.h   send/ack/dedupe logic (PC-tested)
src/ui_msg.h          message screens            src/battery*.h     calibrated battery + maths (PC-tested)
src/config.h          pins and timing            src/games.h        the 7 pair games
src/ota_core.h        update rules (PC-tested)   src/ota_crypto.h   SHA-256 + ECDSA-P256     src/ota_pubkey.h  vendor public key
src/charge_logic.h    charging state             src/ui_power.h     charge, update, power-mode screens
src/power_modes.h     the three modes + auto saver   src/ui_about.h  About pages
src/find_core.h       Find my Reo beacon + ring (PC-tested)
tools/  host/  tests/ face exporter, PC harnesses, unit tests      docs/previews/  images drawn by the firmware code
```
