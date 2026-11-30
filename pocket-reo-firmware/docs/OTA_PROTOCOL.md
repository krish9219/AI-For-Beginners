# Over-the-air updates and developer mode (v3.1)

The pet needs **no internet and no Wi-Fi password** to update. The phone app checks for updates, downloads a signed package
over the internet, then streams it to the pet over Bluetooth LE. (The C3's Wi-Fi radio could download directly, but that would
mean storing Wi-Fi credentials on a keyless device, a TLS stack and CA list in flash, and ~100 mA for the whole download.
Phone-mediated BLE is simpler, safer and cheaper in battery.)

## The standard rules (all enforced by the pet, in this order)

1. The phone is **bonded** (6-digit passkey shown on the pet during Settings → App Pair; LE Secure Connections) — `not authorised`
2. The pet is **idle** (no game, pairing or message in flight) — `pet is busy`
3. The **slide switch is ON** — `switch is OFF`
4. The **charger is connected** (USB present) — `connect the charger`
5. **Battery ≥ 50 %** — `battery below 50%`
6. The manifest is for this **hardware revision**, fits the slot, and is **newer** than the running version (and the running version ≥ `minFrom`)
7. The **ECDSA-P256 signature** over the manifest verifies against the key inside the firmware
8. While receiving: if the charger is removed, the link drops, or 20 s pass without data, the update is **aborted** and nothing is installed
9. At the end the **SHA-256 of what was written must equal the signed hash**, otherwise the new image is discarded
10. The new image boots on **probation**: it must run 8 s healthily, otherwise the bootloader **rolls back** to the old image automatically

These rules live in `src/ota_core.h` and are covered by `tests/run_ota_test.sh` (real signatures; 40+ checks including flipped-bit
payloads, wrong key, truncated/extra data, downgrade, resume after a dropped link).

## Update flow (what the app does)

1. App fetches `update.json` from your server: `{version, minFrom, hardware, size, sha256, package, packageSha256, notes}`.
   If `version` > the pet's version (read from the INFO characteristic) the app shows "Update available" with `notes`.
2. User taps **Update**. App downloads `PocketReo-x.y.z.reo`, checks `packageSha256`.
3. App checks the pet's INFO flags (bit 5 = "ready"); if not ready it tells the user which rule is unmet (charger? battery?).
4. App connects, writes BEGIN, streams DATA, writes END. The pet shows a progress screen ("Keep charger on. Don't switch off").
5. The pet restarts into the new firmware and confirms it after 8 s. App reads INFO again to show the new version.

## Package and manifest

```
package   = manifest(52) + signature(64) + firmware.bin
manifest  = "REOFW1" | hw u8 | keyId u8 | version u32 | minFrom u32 | size u32 | sha256(firmware) 32      (little endian)
signature = ECDSA-P256 over SHA-256(manifest), raw r||s (32+32)
version   = 0x00MMmmpp  (3.1.0 = 0x00030100)       keyId: 0 = vendor key, 1 = developer key
```

## BLE (service `da7e1300-4ee7-49b0-a913-29a94b245e10`; all need the bonded, authenticated link)

| Char | UUID suffix | Use |
|---|---|---|
| CTRL | `...1301` | write: `01`+manifest+sig (BEGIN) · `02` (END) · `03` (ABORT). notify: `[evt][err][u32]` |
| DATA | `...1302` | write without response: `seq u16` + payload (≤ MTU−5, 242 with MTU 247). Sequence starts at 0 |
| INFO | `...1303` | read: `version u32, hw u8, battery % u8, flags u8, maxSize u32, lastError u8`. flags: 1 USB, 2 switch ON, 4 dev mode, 8 dev key, 16 idle, **32 ready to update** |
| DEV  | `...1304` | write: `10 xx` developer mode off/on · `11`+65-byte key (enrol) · `12` (forget key) |

Events: `81` BEGIN result · `82` progress (value = bytes received, every ~15 KB) · `83` final result / error · `84` out of order (value = the
sequence the pet expects: resume from there). Error codes are `Ota::Err` in `src/ota_core.h` (`errText()` has the wording).

Throughput: depends on the phone's MTU and connection interval. Public reports range from about 17 to 49 kB/s
([Espressif forum](https://esp32.com/viewtopic.php?p=74071), [NimBLE throughput](https://esp32.com/viewtopic.php?p=84433)), so a ~1.1 MB image takes
roughly **25–65 s**. iOS may cap the MTU lower (a report of 185) so expect the slow end there. Measure on your phones.

## Signing

```bash
python3 tools/ota_keygen.py                       # once: keys/vendor_private.pem + src/ota_pubkey.h   (rebuild the firmware after!)
pio run -e pocket-reo
python3 tools/ota_sign.py .pio/build/pocket-reo/firmware.bin --version 3.2.0 --min-from 3.1.0 \
        --key keys/vendor_private.pem --notes "What's new"
```

⚠ The repo ships a **development** public key in `src/ota_pubkey.h`; its private key is only in the zip (`keys/`, git-ignored).
**Before selling anything, generate a new key, keep the private half offline (HSM / hardware key / offline laptop), rebuild and flash.**
Whoever holds that private key can update every pet.

## Developer mode — what it does and what it cannot do

The app can switch **developer mode** on or off (DEV characteristic, authenticated, only while the App Pair window is open). It is stored in flash
and syncs to the pet automatically. When ON the pet:

* accepts packages signed with a **developer key you enrol** from the app (`keyId = 1`), so hobbyists can install their own builds
  with the same safety rules (charger, ≥ 50 %, hash, rollback). Make a key with `python3 tools/ota_keygen.py --dev myname`;
* allows reinstalling the same or an older version (no anti-rollback);
* shows **DEV** on the Battery page.

When OFF (the default) only vendor-signed, newer images are accepted.

**What developer mode cannot do: lock USB flashing.** The ESP32-C3's ROM bootloader accepts a USB/serial flash (BOOT + RESET, or the
USB download mode) no matter what the firmware says. Making that depend on "developer mode" is only possible with Espressif's
**irreversible** eFuse features: Secure Boot v2 and flash encryption in *release* mode (which disable USB JTAG and plaintext flashing;
[Espressif flash-encryption docs](https://docs.espressif.com/projects/esp-idf/en/v4.4/esp32c3/security/flash-encryption.html)).
That is a production decision (lose the keys = bricked units, no hobbyist flashing at all), so v3.1 does **not** burn any eFuses.
Recommendation: ship v3.1-style open USB for the first batch; move to Secure Boot v2 + release-mode flash encryption for volume,
and make "developer mode" the supported way to run your own signed builds.

## Limits

* v3.0 units have a single big app partition and cannot be updated over the air into v3.1: flash v3.1 once over USB (new partition table).
* The first USB-flashed image has no rollback target; OTA images do.
* Nothing here has run on a real pet or phone yet. `tools/ota_push.py` is a reference client and is untested on hardware.
* Hard-switch builds (v3.0 wiring, `-DREO_HARD_SWITCH`) cannot sense the charger, so they refuse OTA ("connect the charger").
