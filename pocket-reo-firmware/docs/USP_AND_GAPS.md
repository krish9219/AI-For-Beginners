# Pocket Reo v3.1 — what is strong, and where it still lags

## Unique selling points (only things that actually exist in this firmware)

1. **A pair that talks without phones, Wi-Fi or a subscription.** Quick messages, a write-your-own wheel, "send my face", an inbox, delivery acknowledgements — over a direct radio link (ESP-NOW). Even while one pet is napping it still receives (simulated: 100 % delivery on a clean channel, median 2.8 s, 95th percentile 5.6 s).
2. **36 expressive, animated faces** drawn pixel-for-pixel from the v5 artwork (blink, look-around, hop, dance, laugh), with Girl/Boy styling and 5 accessories.
3. **Behaves like a phone:** slide switch OFF + charger = a charge screen, no boot; ON/OFF at the slide of a switch; charging bolt and "Fully charged".
4. **Safe, signed over-the-air updates from the phone:** charger connected, ≥ 50 % battery, signature + hash checks, automatic rollback — the pet needs no Wi-Fi and no internet.
5. **Private by design:** no cloud, no account, no ads; settings over an authenticated Bluetooth link (LE Secure Connections + passkey).
6. **Seven pair games**, auto-play, pat/smack reactions, relationship modes (friends, siblings, couple, rivals).
7. **Phone-style battery management:** three power modes (Normal ≈ 2 days, Battery saver ≈ 3.7, Deep saver ≈ 11 — model), Auto saver at 20 % / 10 %, calibrated voltage reads, low-battery behaviour.
8. **An About screen like a phone's:** what the device is, ID, firmware / hardware revision, memory and storage, status, pairing, developer state.
9. **Tested like software:** unit tests, a messaging simulation, a firmware-vs-artwork parity test, OTA attack tests with real signatures (all on a PC).

## Where we still lag (most serious first)

| # | Gap | Why it matters | What closes it |
|---|---|---|---|
| 1 | **Nothing has run on a real pet or phone.** Deep sleep, touch wake, charge detection, BLE OTA, radio timing, battery calibration are all unproven | every "verified" claim is PC/compiler only | bench-test checklist in `TESTING.md`; build 2 units first |
| 2 | **Not a product body yet:** a stack of dev boards, no custom PCB, no designed case, no ears/skin, no ingress protection | the photo's keychain is a render; the module stack is bulky; reliability and size depend on a PCB | industrial design + custom PCB (build C), moulded case |
| 3 | **Everyday battery life ≈ 2 days (Normal, model); Deep saver ≈ 11 days** | a keychain gadget that needs charging every other day is a real objection; most people will not live in Deep saver | bigger cell (+70 %), faster peek, real measurements — see `tools/battery_options.py`, `docs/POWER_MODES.md` |
| 4 | **Economics:** ₹500 net per pet needs ≈ ₹1,800–2,500 per pet; the locked ₹1,499–1,599 does not reach it | a price/volume decision, not code | `docs/COST_AND_PRICING.md`; test pair prices with a landing page |
| 5 | **Compliance not started:** BIS (if sold as a toy), WPC ETA for the radio, battery/EMC testing, lithium shipping rules (≤ 30 % charge by air) | selling without them can mean forced takedowns; costs and lead times are real | get quotes; decide toy vs gadget positioning |
| 6 | **The Reo One app does not exist** (build stopped) | settings, updates, free-text messages and the AI relay all depend on it; OTA has a reference script only | an app MVP: pair, settings, update, messages |
| 7 | **ESP-NOW is unencrypted** — messages could be read/spoofed by someone nearby | privacy is a selling point | key exchange at pairing (X25519 → encrypted peer), needs 2 boards to validate |
| 8 | **Charging "Full" and % while charging are inferred**, not measured | a phone-like charge screen should be trustworthy | wire the TP4056 CHRG pin through a divider (hooks exist) or add a fuel-gauge IC |
| 9 | **Soft OFF still drains** (~0.1–0.45 mA → 1.5–6 months) | long storage / shipping | ship with the battery disconnected, or add a load switch |
| 10 | **Sound is a buzzer** | a speaker would make it feel alive | prototype per `docs/AI_AND_SPEAKER.md` |
| 11 | **USB flashing cannot be locked** by firmware (ROM bootloader) | "developer mode only" is partial | production decision: Secure Boot v2 + flash encryption (irreversible), see `docs/OTA_PROTOCOL.md` |
| 12 | **Support, warranty, returns, QA jig, manufacturing flow** not designed | unit economics assume them | pilot run of 50 pairs with a test fixture |
| 13 | **One unresolved v2.9 bug** (hold-release selects the first menu item) and no field data | small, but real | reproduce with logs on hardware |
| 14 | **Message entry is slow** (tilt + tap letter wheel) | people will want to type | free-text from the phone app; keep presets on the pet |
