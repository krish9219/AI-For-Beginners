# Changelog

## 3.2.0 — Reo One app protocol

* New BLE characteristics for the Reo One app: `…1202` live status (battery, charging, switch, power mode, unread, pairing,
  games) and extra settings (power mode, sound, motion wake, message alerts, auto saver); `…1203` messages (read the inbox,
  send a text or face through the pet, mark read, notifications). See `docs/APP_PROTOCOL.md`.
* The App Pair window stays open while the app is in use and closes 30 s after its last request.
* **Find my Reo** (`src/find_core.h`): a 1-second Bluetooth beacon every 30 / 60 / 180 s (by power mode, also while
  napping) lets the owner's phone record where it last saw the pet and show a hot/cold radar. The bonded phone can make
  the pet ring (chime even when muted, buzz, "Here I am!"; a touch stops it). Pairing outside App Pair always fails.
  Switch it off from the app; about 10 % of battery life. Tests: `tests/test_find.cpp`. Battery model and
  `docs/POWER_MODES.md` include it.
* Version 3.2.0 (0x00030200). A signed 3.2.0 package (development key) ships inside the app for the demo and for testing.
* Tools to export the face atlas and the U8g2 fonts for the app (`tools/export_app_faces.cpp`, `tools/export_app_fonts.c`).

## 3.1

**Wiring changed:** the slide switch is now a *logic input* on GPIO 3 (100 kΩ pull-down, switch to 3V3) and USB 5 V is sensed on GPIO 1
(100 kΩ / 180 kΩ divider). TP4056 OUT+ goes straight to the 5V pin. MPU INT (GPIO 3) is no longer used. **Partition table changed:** flash over USB once.

### Added
* **Three power modes + Auto saver** (`power_modes.h`): Normal (3 s peeks), Battery saver (6 s peeks, dimmer, no auto-play, shorter timeouts), Deep saver (20 s peeks, essentials only: no games, auto-play, pick-up wake, tap sounds or animation; dim still face). Auto saver at 20 % / 10 %, back to your mode on charge. Brightness is capped per mode; the mode in force survives deep sleep and the battery is re-read every ~30 peeks while asleep.
* **About** screen (7 pages) in Settings: what it is, model / unique ID / firmware / hardware revision / build date, chip / CPU / flash / screen / radio, RAM and storage (active update slot), battery + charge + mode + uptime, pairing details, certification placeholder + developer status.
* Messages: a sender now keeps trying for 21.6 s (the longest peek period + margin) because it cannot know the partner's mode; it stops at the first ack.
* Soft power switch: OFF never boots; OFF + USB shows a charge screen (battery, %, Charging / Fully charged) for 8 s; ON/OFF transitions with a sleepy goodbye; touch dead while OFF.
* Charging state (USB present + voltage) with a tested tracker; Home bolt; Battery page shows Charging / Fully charged (percent while charging is approximate).
* OTA over BLE (phone-mediated): dual 1.9 MB app slots, signed packages (ECDSA-P256 + SHA-256), preconditions (charger, ≥ 50 %, switch ON, idle, bonded), resume, abort on charger removal / disconnect / 20 s stall, 8 s probation then rollback cancel.
* Developer mode (BLE, authenticated): accepts developer-key-signed images, allows reinstall/downgrade; DEV tag on the Battery page.
* Tools: `ota_keygen.py`, `ota_sign.py`, `ota_push.py` (reference client), `pricing.py`, `make_cost_doc.py`, `battery_options.py`, `make_sounds.py`.
* Tests: `test_charge`, `test_ota` (+ `run_ota_test.sh`, `verify_pkg`).

### Changed
* The radio peek period is now set by the power mode (3 / 6 / 20 s) instead of a single constant; "Always on" is developer-only.
* Sleep after the screen goes off: 10 / 8 / 4 s by mode (was 30 s).
* Settings menu is now 13 items, addressed by name (`SettingsItem`) instead of numbers.
* Hard-switch (v3.0 wiring) kept as `-DREO_HARD_SWITCH` / env `pocket-reo-hardswitch`; it cannot sense USB, so it refuses OTA.


## 3.0 — (this release)

**Breaking:** pairing and flash signature changed (`VERSION` 0x52454F30) and the packet grew (message text), so v3.0 pets do not
pair with v2.9 pets, and the saved settings start fresh once. Wiring changed (see `WIRING.md`).

### Added
* Pair messaging: quick messages, write wheel, send-my-face, inbox, acks + retries, alerts, Home envelope, "Msg alerts" setting.
* Deep-sleep Saver mode with touch wake, a 3 s peek (pick-up check + message listen) and a "Power mode" setting.
* Slide power switch (hardware; wiring + BOM), 100 kΩ transistor-base pull-downs, 100 nF ADC capacitor.
* "Motion wake" setting; right-tilt jump of 5 on long lists; face browsing without gender extras so captions stay readable.
* Clock now survives deep sleep (RTC-backed system time).
* Host tools: face exporter, parity test, battery / message unit tests, messaging simulation, preview renderers.

### Changed
* Faces: all 36 redrawn in the v5 style and rendered from generated sprites (`faces_data.h`); the animation clock is ported from the v5 timeline.
* Battery: `analogReadMilliVolts` (factory-calibrated) instead of raw/4095×3.3 V; LiPo curve; low battery decided in volts (3.50 V on, 3.65 V off); sampling spread over loop passes.
* Pins: I2C GPIO 6/7, battery GPIO 0 (GPIO 2 freed). `-DREO_PINS_LEGACY` keeps v2.9 wiring.
* Motion wake needs a quiet period, makes no sound, and is rate-limited; the 3 s shake and the pat/smack only act while the screen is awake.
* Boot: non-blocking splash (no 2 s delays), task watchdog (10 s), CPU 80 MHz.
* Flash record: explicit layout + CRC16, validated; 3 MB app partition (`huge_app.csv`); libraries pinned; C++17.
* Settings menu now 11 items; root menu 6 (Messages added).

### Removed
* Old procedural face drawing, the 52→56-byte flash migration, ~390 lines of changelog-style comments from `main.cpp`.

## 2.9 and earlier
See `PocketReo-v2.9-complete-guide.md` (supplied separately) for the v1.1 → v2.9 history.
