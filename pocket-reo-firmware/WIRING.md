# Pocket Reo v3.1 — wiring, soft power switch and parts

Board: **ESP32-C3 SuperMini**. Everything runs at 3.3 V. The battery goes to the **TP4056 BAT pins only**.

## What changed from v3.0, and why

You asked for the pet to behave like a phone: **switched OFF + charger plugged in must show the charging state and must NOT turn on.**
A switch that cuts the pet's power cannot do that (nothing is left running to draw a screen), so in v3.1 the slide switch is a
**soft power switch**: the pet stays powered through the TP4056 at all times, *reads* the switch, and a USB-sense wire tells it a charger is in.

| Switch | USB | What happens |
|---|---|---|
| OFF | not plugged | deep sleep, touch dead, screen dark |
| OFF | **plugged in** | **charge screen for ~8 s** (battery, % and Charging / Fully charged), then screen off. **Does not boot.** Touch is dead |
| ON | not plugged | normal pet (Saver mode) |
| ON | plugged in | normal pet, charging bolt on Home, Battery page says Charging / Fully charged |
| ON → OFF while running | any | sleepy face for ~1 s, then powers down |
| OFF → ON | any | boots, hello face |

**Trade-off:** OFF is now a phone-style "off", not a disconnected battery. The chip, MPU, touch module, battery divider and the
board's regulator still draw a little. My estimate is **about 0.1–0.45 mA → roughly 1.5–6 months** from full to flat (plus the cell's own
self-discharge), not the zero of a hard switch. See `docs/BATTERY_LIFE.md`. For long storage or shipping, disconnect the battery lead
(or build the hard-switch variant, below).

## Pin map (v3.1)

| GPIO | Connects to | Notes |
|---|---|---|
| 6 | OLED SDA + MPU6050 SDA | shared I2C (OLED 0x3C, MPU 0x68) |
| 7 | OLED SCL + MPU6050 SCL | |
| 0 | battery divider midpoint | ADC1, no boot role |
| **1** | **USB 5 V sense** | TP4056 IN+ —100 kΩ— GPIO 1 —**180 kΩ**— GND (≈ 3.2 V at 5 V; wakes the pet from deep sleep) |
| **3** | **slide switch** | 100 kΩ to GND; switch connects it to 3V3. **HIGH = ON**. (Was the unused MPU INT: do not wire MPU INT) |
| 4 | TTP223 OUT | tap / wake (RTC pin); keep the 10 k pull-down |
| 5 | 1 kΩ → 2N2222 base → buzzer | passive piezo, never direct |
| 10 | 1 kΩ → 2N2222 base → vibration motor | 1N4148 flyback across the motor |
| 2 | **leave unconnected** | strapping pin, no internal pull-up |
| 8 / 9 | 10 kΩ pull-up on 8 / BOOT | leave alone |
| 20 / 21 | free (UART0 on the no-CDC test build) | candidates for I2S audio later |

## Power path

```
USB-C ──► TP4056 IN ───────────────── also ──[100k]──┬── GPIO 1          (USB sense)
                                                     └──[180k]── GND
          TP4056 B+/B− ── Battery                    (charging path)
          TP4056 OUT+ ───────────────────────────► SuperMini 5V pin       (always connected: NO switch in this line)
          TP4056 OUT− ───────────────────────────► SuperMini GND

SuperMini 3V3 ──[ slide switch ]──┬── GPIO 3
                                  └──[100k]── GND
```

* The slide switch carries **no power**, only a logic level: any small SPDT/SPST slide switch works.
* ⚠ Do not plug USB into the SuperMini's own USB-C port while the TP4056 is also connected to a charger. Charge through the TP4056's port;
  use the SuperMini's port only for flashing the first time (new partition table) or recovering a bricked unit.
* ⚠ Sources disagree on whether a TP4056 module can power a load and charge at the same time. Check on your board with a meter (CHRG LED on,
  5V pin ≈ battery voltage while charging).
* The **charging state** is inferred from USB present + battery voltage (the TP4056's charge LED pins are not wired). The percent shown while
  charging is approximate (a ~0.08 V charging offset is removed; capped at 99 until "Fully charged"). Optional exactness: wire the CHRG pin through a
  divider and call `ChargeLogic::Tracker::update(..., chrg)`.

## Battery divider (GPIO 0)

```
TP4056 OUT+ (battery rail) ──[100 kΩ]──┬──[100 kΩ]── GND
                                       ├── GPIO 0
                                       └──[100 nF]── GND   (right at the pin: required)
```

The divider now sits on the always-on rail, so it draws ~18 µA permanently (3.7 V ÷ 200 kΩ). 4.2 V → 2.1 V at the pin. The firmware reads
millivolts with the chip's factory ADC calibration.

## Motor and buzzer drivers (unchanged)

```
GPIO 10 ──[1 kΩ]──┬── 2N2222 base            GPIO 5 ──[1 kΩ]──┬── 2N2222 base
                  └──[100 kΩ]── GND                           └──[100 kΩ]── GND
3V3 ── motor + ── motor − ── 2N2222 collector;  emitter → GND;  1N4148 across the motor (stripe/cathode to +)
3V3 ── buzzer + ── buzzer − ── 2N2222 collector;  emitter → GND
```

> **Flyback diode:** the motor is an inductor; when the 2N2222 switches off, the coil kicks the collector above the supply and can kill the
> transistor over time. The 1N4148 (fast, ~300 mA, plenty for a ~80 mA coin motor) clamps that spike. Fit it **backwards across the motor**:
> cathode (the striped end) to the + side, anode to the transistor side. A diode fitted the wrong way round shorts the motor supply.
>
> **Robocraze passive buzzer MODULE (blue board, VCC/IO/GND):** it has its own transistor, so it does NOT need the 2N2222 + 1 kΩ. Many of these
> boards are *low-level trigger*. Before wiring, test with the buzzer's IO pin to GND and to 3V3 and see which one makes it sound. If it is
> low-trigger, tell me and I will invert the buzzer pin in config.h. A bare 12 mm piezo disc still uses the 2N2222 drive shown above.

## Bill of materials (changes from v3.0 in bold)

| Qty | Part | Note |
|---|---|---|
| 1 | ESP32-C3 SuperMini | |
| 1 | OLED 128×64 SSD1306, I2C | 0.96", 0x3C |
| 1 | MPU-6050 | 0x68, AD0 → GND; INT not used |
| 1 | TTP223 touch module | 10 kΩ pull-down on OUT |
| 1 | TP4056 board **with protection (DW01)**, USB-C | |
| 1 | LiPo 3.7 V 600 mAh | to B+/B− only |
| 1 | SPDT mini slide switch | **now a logic input, not in the power line** |
| **1 + 1** | **100 kΩ + 180 kΩ resistors** | **USB-sense divider** |
| **1** | **100 kΩ resistor** | **switch pull-down on GPIO 3** |
| 1 | Coin vibration motor 10 mm + 1N4148 flyback diode | |
| 1 | Passive piezo buzzer 12 mm | |
| 2 | 2N2222 + 2 × 1 kΩ + 2 × 100 kΩ | motor and buzzer drivers |
| 2 | 100 kΩ (1 %) | battery divider |
| 1 | 100 nF ceramic capacitor | ADC pin filter |
| 1 | 10 kΩ resistor | GPIO 8 pull-up |
| 1 | NTAG215 sticker | passive NFC |

## Hard-switch alternative (v3.0 wiring)

Slide switch in series with TP4056 OUT+ → 5V pin (true zero drain when OFF, but the pet cannot show charging while OFF, cannot sense the
charger, so **no OTA**). Build `pio run -e pocket-reo-hardswitch`.

## Bring-up order

1. Wire the power path with the SuperMini disconnected. Meter: OUT+ ≈ battery voltage; USB in → CHRG LED on; GPIO 1 divider ≈ 3.2 V with USB.
2. Flash `release/PocketReo-v3.1-pocket-reo-merged.bin` over USB (first time; new partition table).
3. Switch OFF, plug the charger: you should see the charge screen and **no boot**. Unplug: screen stays dark.
4. Switch ON: hello face. Battery page: compare the volts with a meter (±0.05 V).
