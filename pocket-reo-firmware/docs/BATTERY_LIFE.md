# Pocket Reo v3.0 — battery-life estimate and sources

**This is a model, not a measurement.** No board was available. Every input below is tagged **[S]** sourced, **[S\*]** sourced from
a secondary copy, **[C]** calculated, or **[A]** my assumption. Re-run `python3 tools/battery_life.py` after you measure
(the boot time per peek and the sleeping floor matter most).

## Result

| Situation | Estimated battery life (600 mAh, 85 % usable) |
|---|---|
| Slide switch OFF | no drain (the whole pet is unpowered) |
| **Paired, Saver mode, light use** (6 wakes, 4 messages a day) | **≈ 2.5 days** |
| **Paired, Saver mode, typical use** (20 wakes, 10 messages, 10 min of games) | **≈ 2 days** (1.9–2.3 across the hardware range) |
| Paired, Saver mode, heavy use (60 wakes, 30 messages, 45 min of games) | ≈ 1.5 days |
| Paired, asleep and untouched | 2.2–2.9 days |
| **Not paired, Saver mode, typical use** | **≈ 5–6 days** (4–7) |
| Not paired, asleep and untouched | 6–18 days |
| Power mode "Always on" (v2.9 behaviour) | ≈ 4–5 hours |

**Why paired is so much shorter than unpaired:** to receive messages the pet wakes every 3 s and listens with the Wi-Fi radio for
0.22 s. That peek costs about 7–9 mA on average, which is 85 % of the paired total. The radio, not the screen, is the battery.
Doubling the peek period (`REO_LISTEN_PERIOD_S` = 6) roughly halves that, to about 4 days paired, at the price of messages arriving up to ~6 s late
(the sender's burst follows the period automatically, but both pets must be built with the same value).

## Inputs and sources

| Input | Value | Tag | Source |
|---|---|---|---|
| Wi-Fi receive, 802.11b/g/n HT20 | 84 mA (listed as *peak*) | S | ESP32-C3 Series Datasheet **v2.5**, Table 5-7, [datasheet PDF](https://documentation.espressif.com/esp32-c3_datasheet_en.pdf) (I read the PDF itself) |
| CPU running at 80 MHz | 17 mA (22 mA with peripheral clocks on) | S | same, Table 5-8 |
| Deep sleep (chip only) | 5 µA | S | same, Table 5-9 |
| MPU-6050 accelerometer-only cycle mode, 1.25 Hz | 10 µA | S\* | MPU-6000/6050 Product Specification rev 3.3 as mirrored by [Datasheetq](https://datasheetq.com//pdf-html/140215/Unspecified/14page/MPU6000.html), [TDK/InvenSense page](https://invensense.tdk.com/?p=559); mirrors disagree at 20/40 Hz but not at 1.25 Hz |
| TTP223 low-power / fast mode | 1.5–3 µA / 3.5–13 µA | S\* | third-party copies of the Tontek datasheet, e.g. [TTP223-BA6](https://www.datasheetspdf.com/pdf/770045/TT/TTP223-BA6/1), [Components101](https://components101.com/ics/ttp223-single-channel-touch-detector-ic); which mode your module uses is unknown |
| SSD1306 sleep | < 10 µA | S\* | [CircuitPython displayio_ssd1306 docs](https://docs.circuitpython.org/projects/displayio_ssd1306/en/latest/api.html) |
| OLED lit, text/face | 8 mA (12 mA high case) | S\* | [bitbanksoftware: how much current do OLED displays use](https://bitbanksoftware.blogspot.com/2019/06/how-much-current-do-oled-displays-use.html) (3–8 mA for ~15 % of pixels; unofficial) |
| Battery divider | 18.5 µA | C | 3.7 V / 200 kΩ |
| SuperMini board overhead asleep | 60 / 150 / 400 µA | A | **not in any datasheet.** Only forum reports: [SuperMini deep sleep ≈ 400 µA](https://esp32.com/viewtopic.php?p=144468), [C3 board 430 µA, 61 µA after removing an RGB LED](https://esp32.com/viewtopic.php?p=106467) / [p=113801](https://esp32.com/viewtopic.php?p=113801); Espressif warns dev boards hide extra draw: [current-consumption measurement guide](https://docs.espressif.com/projects/esp-idf/en/v5.2/esp32c3/api-guides/current-consumption-measurement-modules.html) |
| Awake time per peek before the radio listens | 0.15 / 0.25 / 0.40 s | A | **measure this** — deep-sleep wake + Arduino start + Wi-Fi init |
| MPU-6050 awake (gyros on) | 4 mA | A | datasheet-class value, not re-checked here |
| Usable share of 600 mAh | 85 % | A | the 3.3 V regulator stops regulating near 3.4 V; low-battery warning is at 3.5 V |
| Screen-on use per wake / per message / games | 15 s / 9 s popup / minutes | A | the "typical day" is my guess at use, not data |

## Model output (this run)

```
usable capacity 510 mAh (85% of 600)

sleeping floor (everything but the chip's peeks):
  best        108 uA
  typical     198 uA
  worst       448 uA

sleep/peek cycle only (no use), average current and life:
  case       unpaired            paired
  best       1.21 mA  17.6 d    7.37 mA   2.9 d
  typical    2.03 mA  10.5 d    8.19 mA   2.6 d
  worst      3.38 mA   6.3 d    9.54 mA   2.2 d

screen-on current 118 mA, awake-screen-off 110 mA, always-on mode (Power mode: Always on): 118/110 mA -> 4.6 h with the screen off

PAIRED, with daily use, sleep after 30 s of screen-off (typical hardware case):
  day        avg mA   battery life
  light        8.7     2.4 days
  typical     10.7     2.0 days
  heavy       16.9     1.3 days

PAIRED, with daily use, sleep after 10 s of screen-off (typical hardware case):
  day        avg mA   battery life
  light        8.5     2.5 days
  typical      9.9     2.1 days
  heavy       14.6     1.5 days

sensitivity, PAIRED typical day, sleep after 10 s:
  hardware best    :   9.1 mA ->  2.3 days
  hardware typical :   9.9 mA ->  2.1 days
  hardware worst   :  11.3 mA ->  1.9 days

UNPAIRED typical day, sleep after 10 s:
  hardware best    :   2.9 mA ->  7.2 days
  hardware typical :   3.8 mA ->  5.6 days
  hardware worst   :   5.1 mA ->  4.2 days
```

## What would change the answer most

1. **The board's sleeping overhead** (0.06–0.40 mA): moves unpaired life from ~18 days to ~6 days. Measure it with the board in Saver mode.
2. **Awake time per peek**: each extra 0.1 s adds ~0.7 mA while paired.
3. **Whether 84 mA is the real average** while listening for 0.22 s (the datasheet value is a peak).
4. **Charging habits**: a charger that tops up every night makes the 2-day paired figure irrelevant for most people.

## How to measure it (about 20 minutes)

1. Put a multimeter (µA/mA range) or a USB power meter in series with the battery's + lead, slide switch ON, Saver mode, USB not connected.
2. Leave the pet untouched for 60 s so it sleeps, then read the **average**: that is your idle figure (compare with the table).
3. For the peek itself use a meter with min/max/average or a current-profiling tool; note the time between wake and the end of the listen window.
4. Put the numbers into `tools/battery_life.py` and re-run.
