# Pocket Reo — firmware v3.0

Keychain panda pet: ESP32-C3 SuperMini, 0.96" 128×64 OLED, MPU-6050, TTP223 touch, buzzer, vibration motor, LiPo.
36 faces, 7 pair games, **pair messaging**, deep-sleep **Saver** mode, BLE app settings (Reo One), slide on/off switch.

## What is new in v3.0

| | |
|---|---|
| **New faces** | all 36 faces redrawn in the v5 style (big solid eyes, small inward pupils, chunky nose, cat mouth), animated: blink, look-around, wake hop, dance sway, laugh bounce. |
| **Messaging** | paired pets can talk: 22 quick messages, a write-your-own wheel (20 characters), "send my face", an 8-message inbox saved in flash, chime + buzz on arrival, an envelope on the Home face while unread. Delivery is acknowledged and retried. |
| **Power** | Saver mode: deep sleep between short "peeks" (touch wakes at once; a sleeping pet still receives messages). 80 MHz CPU. Slide switch = hard off. Estimated life: ≈ 2 days paired, ≈ 5–6 days unpaired (`docs/BATTERY_LIFE.md`, a model — not yet measured). |
| **Battery** | calibrated millivolt reads (the v2.9 ADC scale was wrong for the C3), real LiPo curve, volt-based low-battery warning, non-blocking sampling. |
| **Pins** | I2C on GPIO 6/7, battery on GPIO 0; GPIO 2 left free (strapping pin). |
| **Robustness** | flash record with CRC, task watchdog, no blocking delays, pocket-proof wake (no sound, needs a quiet period, can be turned off), 3 MB app partition, pinned libraries. |

See `CHANGELOG.md` for every change and `TESTING.md` for exactly what was verified and what still needs a real board.

## Controls (unchanged)

Tap = wake / change face / select. **Hold 2 s** = open the Menu (on Home) or go back (anywhere else).
Tilt = move in lists. **Right tilt = jump 5** on long lists (faces, quick messages, the write wheel). Sustained left tilt = back.
**Tap on Home while the envelope blinks = open the inbox.**

Menu → **Messages**: Quick message · Write message · Send my face · Inbox · Back.
Menu → Settings: Gender · Vibration · Sound · Brightness · **Motion wake** · **Power mode** · **Msg alerts** · App Pair · Pair day · Unpair.

## Build and flash

```bash
pip install platformio
pio run -e pocket-reo            # real board: USB serial monitor works
pio run -e pocket-reo-wokwi      # simulator build (UART0 serial, deep sleep disabled)
pio run -e pocket-reo-legacy-pins   # v2.9 wiring (I2C 0/1, battery GPIO 2)
```

Ready-made images are in `release/` (`SHA256SUMS.txt`). Flash a merged image at offset 0:

```bash
esptool.py --chip esp32c3 --port <PORT> write_flash 0x0 release/PocketReo-v3.0-pocket-reo-merged.bin
```

If the upload fails, hold BOOT (GPIO 9) while pressing RESET. **Deep sleep drops the USB serial connection**: while developing, set
Settings → Power mode → *Always on*.

## Tests you can run on a PC

```bash
g++ -std=c++17 -Isrc tests/test_battery.cpp  -o /tmp/tb  && /tmp/tb      # battery maths, incl. the v2.9 ADC bug
g++ -std=c++17 -Isrc tests/test_messages.cpp -o /tmp/tm  && /tmp/tm      # inbox, dedupe, CRC, sanitising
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
tools/  host/  tests/ face exporter, PC harnesses, unit tests      docs/previews/  images drawn by the firmware code
```
