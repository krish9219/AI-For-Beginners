# Two ideas, judged: "bring your own AI key" and a real speaker

## 1. AI replies with the user's own cloud API key

**Verdict: a good idea, but not for launch — and not on the pet.** Build it later as a **phone gateway** (v3.2+). Doing it directly on the pet is possible
but is the wrong place for it. Reasons, with numbers.

### What the pet could do with it (be realistic about a 128×64 mono screen)

* Reply to the partner's message with a **short text (≤ 22 characters — the current message limit)** and **one of the 36 faces**, instead of a fixed preset.
* "Create its own emojis/accessories": a language model cannot draw good 1-bit art at that size on demand. What works is the model **choosing** from what exists
  (36 faces, 5 accessories, gender extras) with a small JSON answer. Genuinely new artwork is better done as **drawn icons**: the user draws a 16×16 icon in the app and sends it.

### Battery — it is NOT the blocker (my estimate)

One query from the pet itself = join Wi-Fi + DHCP (~2–4 s), TLS handshake (ECDHE; ~1–2 s of CPU with the radio on), send, wait, receive (~1–3 s).
At roughly 110–130 mA average (CPU 22 mA + radio; datasheet: Wi-Fi RX 84 mA, TX peaks 276–335 mA, [ESP32-C3 datasheet v2.5](https://documentation.espressif.com/esp32-c3_datasheet_en.pdf)) for ~6 s ≈ **0.2 mAh per query [A]**.
20 queries a day ≈ 4 mAh ≈ **2–3 % of a typical paired day** (~140 mAh/day at the model's 5.9 mA). Cheap *if it is on demand only* and never polled.

### Why it is still the wrong design on the pet

| Problem | Why it matters |
|---|---|
| **The pet would store the user's API key** in flash | keys are valuable (they are billed); a keychain gadget is easy to lose and the key can be read out of flash unless flash encryption (irreversible eFuses) is on |
| **Wi-Fi credentials** | no keyboard: provisioning needs the app anyway |
| **Only works near a known Wi-Fi** | a keychain is in a bag, not at home; the **phone** is the thing that is online everywhere |
| **TLS in the firmware** | CA bundle and certificate expiry to maintain (tens of KB of flash, plus updates), heap use |
| **Content safety** | a language model can say anything; a gift for couples/children needs filtering, an age position and a way to switch it off |
| **Cost and support** | the *user* pays their provider; every failed call ("invalid key", "quota exceeded", provider outage) becomes *your* support ticket |
| **Legal** | storing keys and sending message text to third parties needs a privacy policy; if children are users, India's data-protection rules for minors apply (not researched here — ask a lawyer) |

### The version I would build (phone gateway)

```
partner's pet ──(ESP-NOW)──► my pet ──(BLE, already bonded)──► phone app ──(HTTPS, key in the phone's secure keystore)──► LLM
                                                          ◄── reply: {"face": 3, "text": "Miss you too!"} ──┘
```

* The key never reaches the pet; the pet needs **no Wi-Fi code at all**; battery cost on the pet is just BLE.
* Firmware work is small: a BLE "relay" characteristic that (a) notifies the app when a message arrives and (b) accepts a reply to send. The message engine, inbox and
  ESP-NOW delivery already exist and are tested (`msg_engine.h`).
* Limits: only works while the phone is nearby with the app alive; show it as "Reo AI (phone)" and let the user turn it off.
* Order: ship v3.1 → Reo One app (settings, updates, free-text messages typed on the phone keyboard) → **then** the AI relay as an optional extra.

## 2. A real speaker instead of the buzzer

**Verdict: worth doing as the "premium" hardware revision (after the first batch validates demand), not as a v3.1 firmware change.** It makes the pet feel alive — but
it adds cost, a hard enclosure problem and an amplifier that can silently ruin battery life.

### Cost (from `tools/pricing.py`)
Speaker (0.5 W ≈ ₹35, 1 W 20 mm ≈ ₹170 incl. duties) + MAX98357A I2S amplifier (≈ ₹175 basic breakout) − buzzer and its driver parts:
**+₹77 to +₹173 build cost, i.e. about ₹90–230 more on the shelf per pet (₹180–460 per pair)** to keep the same ₹500 margin. Details in `docs/COST_AND_PRICING.md`.

### The amplifier trap (battery)
The MAX98357A is rated 2.5–5.5 V supply and **2.4 mA quiescent** ([Analog Devices datasheet](https://www.analog.com/en/products/max98357a.html); the search result did not say at which VDD, and I could not confirm its shutdown current).
Left enabled it would burn 2.4 mA × 24 h ≈ **58 mAh a day — about 40 % of the pet's whole typical daily use**. So the design **must** put the amplifier in shutdown (its SD pin) or power-gate it whenever it is not playing.
Playing itself is cheap: ~0.25 W for 0.4 s ≈ 0.008 mAh per sound; 200 sounds a day ≈ 1.5 mAh (≈ 1 %).

### Other things to settle before committing
* **Size:** 20–28 mm speakers need a sealed back volume and an acoustic port in a keychain-sized body; tiny speakers give little below ~500–700 Hz, so "cute" sounds must be designed for that range.
* **Pins:** I2S needs three GPIOs (BCLK, LRCLK, DIN) plus a shutdown line. Free after v3.1: GPIO 20, 21 (UART0 on the no-CDC test build) and the buzzer's GPIO 5; GPIO 2 only with care (strapping pin).
* **Audio data:** about 16 kB per second of 8-bit 16 kHz PCM (or less with ADPCM); 10–20 short clips fit easily in the 1.9 MB slot (the app uses ~55 %).
* **Power rail:** feed the amplifier from the battery rail (5V pin net, 3.0–4.2 V), not the 3.3 V regulator, so peaks do not droop the chip.
* **Behaviour:** a mute switch and a "quiet hours" setting are mandatory (school, cinemas, night stands). `Sound` and `Msg alerts → Quiet` already exist.

### Hear the idea first
`docs/sound_demos/` has **synthesized stand-ins**: `speaker_*.wav` (cute chirps, coo, giggle, yawn, whimper, message pop, jingle) next to `buzzer_*.wav` (the current square-wave tones for the same events).
They are not what a real 20 mm speaker in a case will sound like (it will colour and thin the sound) — they are only to judge the *direction* before buying hardware. Regenerate/edit with `python3 tools/make_sounds.py`.

### Recommended path
1. v3.1 with the buzzer (done). 2. Order 5–10 speaker + amp sets (≈ ₹1,500) and prototype the enclosure and the audio engine on a bench pet. 3. Test with real people; if "the sound makes them smile", make it the premium edition and price it ~₹180–460 per pair higher.
