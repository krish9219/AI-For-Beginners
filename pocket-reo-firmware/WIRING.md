# Pocket Reo v3.0 — wiring, power switch and parts

Board: **ESP32-C3 SuperMini**. Everything runs at 3.3 V. The battery goes to the **TP4056 BAT pins only**.

## Pin map (v3.0)

| GPIO | Connects to | Notes |
|---|---|---|
| **6** | OLED SDA + MPU6050 SDA | shared I2C bus (OLED 0x3C, MPU 0x68) — *moved from GPIO 0* |
| **7** | OLED SCL + MPU6050 SCL | *moved from GPIO 1* |
| **0** | battery divider midpoint | ADC1 pin, no boot role — *moved from GPIO 2* |
| 3 | MPU6050 INT | optional (firmware polls) |
| 4 | TTP223 OUT | tap / wake from deep sleep (RTC pin); keep the 10 k pull-down |
| 5 | 1 kΩ → 2N2222 base → buzzer | passive piezo, never direct from the pin |
| 10 | 1 kΩ → 2N2222 base → vibration motor | with 1N4007 flyback across the motor |
| 1 | free | |
| **2** | **leave unconnected** | strapping pin, no internal pull-up; the old divider held it at 1.5–2.1 V |
| 8 | 10 kΩ → 3V3 | BOOT pull-up |
| 9 | BOOT button | leave alone |

Why the change: GPIO 2 must read HIGH at reset, but the v2.9 battery divider held it at 1.5–2.1 V. I2C can run on any
pins, so it moved to the free GPIO 6/7 and the divider uses ADC1 pin GPIO 0. Build `pocket-reo-legacy-pins` to keep the old wiring.

## Power path with the slide switch

```
USB-C ──► TP4056 IN
          TP4056 B+ ───── Battery +          (charging path: untouched by the switch)
          TP4056 B− ───── Battery −
          TP4056 OUT+ ──► [ SLIDE SWITCH ] ──► SuperMini 5V pin
          TP4056 OUT− ───────────────────────► SuperMini GND
```

* Use a small **SPDT slide switch wired as on/off** (common → TP4056 OUT+, one throw → SuperMini 5V; leave the other throw open).
  Typical parts: SS12D00-type or MSK-12C02, about ₹5–20.
* **OFF** = the pet is completely unpowered (no sleep current at all), so it is also the switch for storage and shipping.
  The clock resets after a real power-off ("Time needs setting"); pairing and settings stay in flash.
* The switch only interrupts OUT+. The battery stays connected to the charger, so **USB charging still works while the switch is off**.
* **Touch pad:** the TTP223 is powered from the board's 3V3, which is *after* the switch. Switch OFF = the touch pad is dead and nothing
  responds; switch ON = touch works. Pairing therefore needs **both** pets switched ON (then shake both and agree on the relationship).
* ⚠ Do not plug USB into the **SuperMini's own USB-C port** while the switch is OFF: that port powers the board directly and bypasses the switch.
  Charge through the TP4056's USB port; use the SuperMini's port only for flashing, with the switch ON.
* ⚠ Do not wire the load to B+/B−: that bypasses the board's protection chip.
* ⚠ Sources disagree on whether a TP4056 module can power a load *and* charge at the same time. Before you rely on it,
  check with a meter on your board: with USB plugged in and the switch ON, the 5V pin should stay ≈ battery voltage and the
  battery should still charge (CHRG LED on).

## Battery divider (GPIO 0)

```
Switch output (5V pin net) ──[100 kΩ]──┬──[100 kΩ]── GND
                                       ├── GPIO 0
                                       └──[100 nF]── GND   (right at the pin)
```

Take the top of the divider from the **switched** side so the divider draws nothing when the switch is off.
4.2 V → 2.1 V at the pin. The firmware reads millivolts with the chip's factory ADC calibration (`analogReadMilliVolts`).
The 100 nF capacitor is **not optional** with a 50 kΩ divider: the ADC needs it to settle.

## Motor and buzzer drivers

```
GPIO 10 ──[1 kΩ]──┬── 2N2222 base           GPIO 5 ──[1 kΩ]──┬── 2N2222 base
                  └──[100 kΩ]── GND                          └──[100 kΩ]── GND
3V3 ── motor + ── motor − ── 2N2222 collector;  emitter → GND;  1N4007 across the motor (stripe to +)
3V3 ── buzzer + ── buzzer − ── 2N2222 collector;  emitter → GND
```

The 100 kΩ pull-downs keep each transistor off while the pin is floating at power-up. During deep sleep the firmware
also holds both pins LOW.

## Bill of materials (changes from v2.9 in bold)

| Qty | Part | Note |
|---|---|---|
| 1 | ESP32-C3 SuperMini | |
| 1 | OLED 128×64 SSD1306, I2C | 0.96", 0x3C |
| 1 | MPU-6050 | 0x68, AD0 → GND |
| 1 | TTP223 touch module | with 10 kΩ pull-down on OUT |
| 1 | TP4056 board **with protection (DW01)**, USB-C | |
| 1 | LiPo 3.7 V 600 mAh | to B+/B− only |
| **1** | **SPDT mini slide switch** | **new: on/off** |
| 1 | Coin vibration motor 10 mm + 1N4007 | |
| 1 | Passive piezo buzzer 12 mm | passive, not active |
| 2 | 2N2222 + 2 × 1 kΩ | motor and buzzer drivers |
| **2** | **100 kΩ resistor** | **new: transistor-base pull-downs** |
| 2 | 100 kΩ resistor (1 %) | battery divider |
| **1** | **100 nF ceramic capacitor** | **new: ADC pin filter (was "optional")** |
| 1 | 10 kΩ resistor | GPIO 8 pull-up |
| 1 | NTAG215 sticker | passive NFC, no wires |

## Bring-up order (first power-up)

1. Wire the power path **without** the SuperMini connected. With a meter: OUT+ (switch ON) ≈ battery voltage, USB in → CHRG LED lights.
2. Connect the SuperMini, flash `PocketReo-v3.0-pocket-reo-merged.bin` (see README). Face should appear within ~2 s.
3. Battery page: compare the shown volts with a meter on the battery. They should agree within ~0.05 V.
4. Slide the switch off/on: the pet reboots into the boot face.
