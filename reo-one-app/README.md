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
| My Reo | Pet colour (drives the app's colours), style, relationship, vibration, sounds, alerts, motion wake, brightness, clock, language, app sounds/tap sounds/haptics/theme, panel colour | Real via `…1201`/`…1202` |
| Tap-to-share sticker | Writes a link (website, Instagram, YouTube, X, LinkedIn, Snapchat, WhatsApp, phone call, UPI) to the NFC sticker inside the pet and password-protects it with a 12-character key | Real NFC (NTAG213/215/216) |
| Power | Normal / Battery saver / Deep saver (+ Always on in dev mode), auto saver, per-mode estimates | Real via `…1202` |
| Update | Checks `update.json` (falls back to the signed 3.2.0 bundled package), verifies hash + signature, rule checklist, streams over BLE with resume, rollback info | Real OTA |
| Developer | Developer mode, enrol / remove developer key, install `.reo` from file, update-server URL, live protocol log | Real via `…1304` |
| About / Help | Device info like a phone's About page; pairing, charging, battery safety, troubleshooting | — |

Effects: particle hearts, sparkles and confetti; OLED bloom and pixel grid; spring animations (liquid tab bar, staggered
cards, rolling numbers, stretching switches, pull to refresh); 34 sound effects (the pet's buzzer notes from `main.cpp`
plus UI sounds, `tools/make_sfx.py`; tap clicks are off by default); haptics.

## Colours and the drawn Reo

Pocket Reo comes in the five colourways of the product photos: Ivory, Sage green, Blush pink (default), Charcoal grey and
Royal blue (`core/PetColor.kt`: body, inside of the ears, cheeks, lanyard, clip and an accent for buttons). Pick one during
setup or in My Reo, and every screen fades to the matching palette (contrast-checked in light and dark). On Android 12+
"Use my phone's colours" switches to the wallpaper palette (Material You) instead.

The pet is drawn to its real dimensions. They live in one file, `pocket-reo-site/src/reo_spec.js` (millimetres,
measured from the product photos; see `pocket-reo-site/docs/reo-dimensions.svg`), which also drives the website's 3D model.
`tools/reo_shape.py` runs that file with Node and writes `ui/components/ReoShape.kt`, the launcher and splash icons and
the dimension drawing. After changing the spec: `python3 tools/reo_shape.py`.

The rule for screens: the pet is drawn in a frame 50 mm wide and 56.25 mm tall (body plus 2 mm each side, ring to base),
so `PetDevice(width = w)` is always `w × ReoShape.HEIGHT` tall, and screens use only two sizes, `PetSize.Hero` (250 dp)
and `PetSize.Small` (130 dp).

## Languages

English, Hindi, Bengali, Telugu, Marathi, Tamil, Urdu (right-to-left), Gujarati, Kannada, Malayalam and Punjabi. Change it
in My Reo → Language or in Android's per-app language settings. Each script has its own bundled Noto font and line height.
The pet's own screen stays English (its display only has English letters), so chat messages are limited to English letters.

Translations live in `tools/i18n/<lang>.txt` (one `key = text` line each, same order as `en.txt`):

```bash
cd tools
python3 i18n/build.py hi ta ur     # writes app/src/main/res/values-<lang>/strings.xml
python3 check_i18n.py              # keys, placeholders, plurals, script, brand names; writes i18n_review/<lang>.csv
```

**The translations were written without a native-speaker review.** Before selling, give each
`tools/i18n_review/<lang>.csv` (key, English, translation, notes) to a native speaker, fix the `.txt`, rebuild and re-check.
`ScreensTest.kt` has one screenshot tour per language (`*ScreensTest`, output in `app/build/shots/lang_*`) for checking
fit and font rendering after edits.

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
* Translations need native-speaker proofreading (see Languages).
* The NFC writer is tested against a simulated NTAG215, not a real sticker. Try write, protect, rewrite with the key and
  rewrite from a second phone on a real tag first.
* No iPhone app yet.
