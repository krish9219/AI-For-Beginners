# Changelog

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
