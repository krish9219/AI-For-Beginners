# Pocket Reo v3.1 — battery-life estimate and sources

**This is a model, not a measurement.** No board was available. Every input below is tagged **[S]** sourced, **[S\*]** sourced from
a secondary copy, **[C]** calculated, or **[A]** my assumption. Re-run `python3 tools/battery_life.py` after you measure
(the boot time per peek and the sleeping floor matter most).

## Result (v3.1: 6 s peeks, sleep 10 s after the screen goes off)

| Situation | Estimated battery life (600 mAh, 85 % usable) |
|---|---|
| Switch OFF (soft off, like a phone) | ≈ 1.5–6 months, **not zero** (see below) |
| **Paired, Saver mode, light use** (6 wakes, 4 messages a day) | **≈ 4.7 days** |
| **Paired, Saver mode, typical use** (20 wakes, 10 messages, 10 min of games) | **≈ 3.6 days** (3.2–3.9 across the hardware range) |
| Paired, Saver mode, heavy use (60 wakes, 30 messages, 45 min of games) | ≈ 2.0 days |
| Paired, asleep and untouched | 4.3–5.7 days |
| **Not paired, Saver mode, typical use** | **≈ 7.5 days** (5.8–8.9) |
| Not paired, asleep and untouched | 11–32 days |
| Power mode "Always on" (v2.9 behaviour) | ≈ 4.6 hours |

**Switch OFF is no longer zero.** In v3.1 the slide switch is read by the firmware (phone-like off + charge screen). While OFF the chip, MPU, touch
module, battery divider and the board's regulator still draw about 0.1–0.45 mA (same floor as below), i.e. 510 mAh / 0.1–0.45 mA ≈ 47–200 days,
before the cell's own self-discharge. For months of storage disconnect the battery.

**Why paired is shorter than unpaired:** to receive messages the pet wakes every 6 s and listens with the Wi-Fi radio for 0.22 s. That peek is
about 3.1 mA on average, about half of the paired total. The 3 s period of v3.0 gave 2.1 days; 6 s gives 3.6.
The price is message delay: simulated median ≈ 2.8 s, 95th percentile ≈ 5.6 s (v3.0: 1.4 / 2.7 s). `tools/battery_options.py` compares other levers
(10 s peeks ≈ 4.9 days, a 1000 mAh cell ≈ +70 %, both ≈ 8 days).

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
| Peek period | 6 s | S | firmware constant `REO_LISTEN_PERIOD_S` |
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
  best       0.66 mA  32.3 d    3.74 mA   5.7 d
  typical    1.12 mA  19.1 d    4.20 mA   5.1 d
  worst      1.92 mA  11.1 d    5.00 mA   4.3 d

screen-on current 118 mA, awake-screen-off 110 mA, always-on mode (Power mode: Always on): 118/110 mA -> 4.6 h with the screen off

PAIRED, with daily use, sleep after 30 s of screen-off (typical hardware case):
  day        avg mA   battery life
  light        4.7     4.5 days
  typical      6.7     3.2 days
  heavy       12.9     1.6 days

PAIRED, with daily use, sleep after 10 s of screen-off (typical hardware case):
  day        avg mA   battery life
  light        4.5     4.7 days
  typical      5.9     3.6 days
  heavy       10.6     2.0 days

sensitivity, PAIRED typical day, sleep after 10 s:
  hardware best    :   5.5 mA ->  3.9 days
  hardware typical :   5.9 mA ->  3.6 days
  hardware worst   :   6.7 mA ->  3.2 days

UNPAIRED typical day, sleep after 10 s:
  hardware best    :   2.4 mA ->  8.9 days
  hardware typical :   2.8 mA ->  7.5 days
  hardware worst   :   3.6 mA ->  5.8 days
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
