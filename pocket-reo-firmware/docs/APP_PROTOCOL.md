# Reo One app protocol (firmware 3.2)

The Reo One Android app (`../reo-one-app`) talks to the pet over Bluetooth LE. Every characteristic needs the **bonded,
authenticated, encrypted** link that App Pair creates (6-digit passkey shown on the pet, LE Secure Connections), the App Pair
window must be open, and only one phone is accepted at a time. The window closes 60 s after it opens, or **30 s after the
app's last request** while the app is connected (v3.2), so the pet goes back to sleep soon after you close the app.

BLE callbacks only copy bytes into a queue; everything is applied on the main loop (`appTick` / `appExtTick`).

## Settings service `da7e1200-4ee7-49b0-a913-29a94b245e10`

### `…1201` settings (12 bytes, since v3.0)

| Byte | Write | Read |
|---|---|---|
| 0 | `0x12` | `0x12` |
| 1 | mask: 1 face, 2 girl, 4 relation, 8 vibration, 16 brightness, 32 clock | `0x3f` |
| 2 | face 0..35 | face |
| 3 | girl 0/1 | girl |
| 4 | relation 0 Friends, 1 Siblings, 2 Couple, 3 Rivals | relation |
| 5 | vibration 0/1 | vibration |
| 6 | brightness 0..4 | brightness |
| 7 | 0 | flags: 1 clock set, 2 paired, 4 relation change pending, 8 sound on |
| 8..11 | clock, u32 LE (local wall-clock seconds, 2000..2099) | clock |

A write that fails `validWrite()` is dropped silently.

### `…1202` status / extra settings (new in 3.2)

Read (24 bytes, LE):

| Byte | Meaning |
|---|---|
| 0 | version `0x01` |
| 1 | battery % |
| 2..3 | battery mV |
| 4 | flags: 1 USB, 2 charging, 4 full, 8 switch ON, 16 paired, 32 developer mode, 64 low battery, 128 a message is being sent |
| 5 | power mode chosen (0 Normal, 1 Battery saver, 2 Deep saver, 3 Always on) |
| 6 | power mode in force (after auto saver) |
| 7 | auto-saver level (0, 1, 2) |
| 8..11 | sound, motion-wake OFF, message alerts quiet, auto saver OFF (0/1 each) |
| 12 | unread messages · 13 messages stored |
| 14..17 | pairing date (u32) |
| 18..19 | games won · 20..21 games lost (u16) |
| 22 | bit 0 partner pet heard in the last 2.7 s · bit 1 Find my Reo beacon OFF · bit 2 ringing now |
| 23 | face on screen now (a received face shows for 6 s) |

Write (8 bytes): `01, mask, powerMode, sound, motionWakeOff, msgQuiet, autoSaverOff, findOff`. Mask: 1 power, 2 sound,
4 motion, 8 quiet, 16 auto saver, 32 Find my Reo beacon (byte 7: 1 = off). "Always on" (3) is accepted only in developer mode.

Write (2 bytes) `F1 s`: ring for `s` seconds (1..60); `F0 00`: stop ringing. Accepted on the app connection and on a
*find connection* (below). The ring sounds even when the pet is muted; a touch on the pet also stops it.

### `…1203` messages (new in 3.2)

* Write `01 k`: select inbox entry k (0 = newest) for the next read.
* Write `02 type b text…`: the pet sends it to its partner (type 0 text: up to 22 printable ASCII; type 1 face: `b` = face id).
* Write `03`: mark all received messages read.
* Read (40 bytes): `k, count, type, face, dir (1 = sent), flag (received: read / sent: delivered), id u32, time u32, text[23]`.
* Notify (4 bytes): `evt, err, count, unread`. `91` a message arrived, `92` a delivery state changed, `93` result of a send
  (err 0 ok, 1 not paired, 2 radio unavailable, 3 still sending the previous one, 4 bad message).

## Find my Reo beacon (new in 3.2, `src/find_core.h`)

The pet has no GPS. Outside App Pair, once a phone has bonded, it advertises for **1 s** every **30 s** (Normal),
**60 s** (Battery saver) or **180 s** (Deep saver), including while it naps. The advertisement carries the name
"Pocket Reo" and manufacturer data (AD type `0xFF`, 11 bytes):

| Byte | Meaning |
|---|---|
| 0..1 | company ID `0xFFFF` (Bluetooth SIG test ID; replace with a registered ID for production) |
| 2..4 | `'R'`, `'e'`, version `1` |
| 5..8 | last 4 bytes of the pet's Bluetooth address |
| 9 | battery % |
| 10 | flags: 1 charging, 2 ringing, 4 low battery |

* During a beacon the pet accepts **one connection**. It must encrypt with an existing bond from App Pair (a new pairing
  is refused: outside App Pair the passkey is a fresh random number nobody can see) and send `F1 s` / `F0 00` to `…1202`
  within 4 s, or it is dropped. A find connection can do nothing else (no settings, messages or updates).
* The app records **the phone's own location** each time it hears the beacon or connects ("last seen"), shows a
  signal-strength radar while it can hear it, and can ask the pet to ring.
* Switch it off with `…1202` mask 32. Cost: about 10 % of the battery life (`tools/battery_modes.py`).

## Update service `da7e1300-…`

Unchanged from 3.1; see `OTA_PROTOCOL.md`.

## Asset export (so the app draws exactly what the pet draws)

```bash
g++ -std=c++17 -Isrc tools/export_app_faces.cpp -o /tmp/expf && /tmp/expf ../reo-one-app/app/src/main/assets/faces.bin
gcc -I<U8g2>/src/clib tools/export_app_fonts.c <u8g2 objects> -o /tmp/fontdump && /tmp/fontdump   # writes fonts.txt
```
