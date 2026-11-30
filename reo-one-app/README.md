# Reo One: the Pocket Reo companion app (Android)

Native Kotlin + Jetpack Compose. It speaks the pet's real Bluetooth LE protocol (firmware 3.2, `../pocket-reo-firmware/docs/APP_PROTOCOL.md`
and `OTA_PROTOCOL.md`). Until hardware exists it runs a **demo pet**: a software Pocket Reo that applies the firmware's own rules
to the same byte frames. That covers frame validation, the OTA preconditions, the manifest checks, ECDSA-P256 signature
verification and the streamed SHA-256.

## What's in it

| Area | What it does | Real or demo |
|---|---|---|
| Connect | Scans for pets with App Pair open (service `da7e1200`), bonds with the 6-digit passkey (LE Secure Connections), MTU 247 | Real BLE |
| Home | Live animated pet (the firmware's own face sprites), battery ring and life estimate, partner card, quick actions, status | Real + demo |
| Chat | Full history (pet keeps 8, app keeps all), presets, 22-char composer with ASCII rules, faces, delivery ticks, live OLED preview | Real via `…1203` |
| Faces | 36 animated faces, categories, boy/girl, wear or send | Real via `…1201` |
| My Reo | Style, relationship, vibration, sounds, alerts, motion wake, brightness, clock, app sounds/haptics/theme, panel colour | Real via `…1201`/`…1202` |
| Power | Normal / Battery saver / Deep saver (+ Always on in dev mode), auto saver, per-mode estimates | Real via `…1202` |
| Update | Checks `update.json` (falls back to the signed 3.2.0 bundled package), verifies hash + signature, rule checklist, streams over BLE with resume, rollback info | Real OTA |
| Developer | Developer mode, enrol / remove developer key, install `.reo` from file, update-server URL, live protocol log | Real via `…1304` |
| About / Help | Device info like a phone's About page; pairing, charging, battery safety, troubleshooting | — |

Effects: particle hearts, sparkles and confetti; OLED bloom and pixel grid; spring animations; 19 sound effects (the pet's
buzzer notes from `main.cpp` plus UI sounds, `tools/make_sfx.py`); haptics.

## Build

```bash
export ANDROID_HOME=/path/to/android-sdk        # platform 36, build-tools 35
./gradlew :app:testDebugUnitTest                 # protocol, signature, face and font tests
./gradlew :app:assembleRelease                   # needs keystore.properties (not in git)
```

`keystore.properties` and `keys/` hold the release signing key and are git-ignored. **Back them up**: every future version
of the app must be signed with the same key, or users have to uninstall to upgrade.

## Honest limits

* The real BLE path (`BleLink.kt`) compiles and follows the protocol byte for byte, but it has **never talked to a real pet**.
  Test it on two units before selling (bonding dialog, MTU, OTA throughput, reconnect after the pet restarts).
* Messages and status need firmware 3.2. A 3.1 pet still connects: the app reads INFO, shows battery and version, and offers the 3.2 update.
* Battery-life numbers are model estimates, not measurements.
* The bundled 3.2.0 update is signed with the **development** vendor key. Replace the key in the firmware and the app
  (`OtaPackage.VENDOR_PUBKEY`) before selling.
* No iPhone app yet.
