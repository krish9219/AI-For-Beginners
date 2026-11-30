# Pocket Reo: first build, step by step (for a first-time solderer)

Rule for every step: **do not go on until the check at the end of the step passes.** If it fails, stop and send a photo or the exact message.

## 0. Safety and setup (10 minutes)
- Work on a heat-proof surface with a window open. Wash your hands after soldering (solder contains lead unless it says lead-free).
- **Never solder anything while the LiPo battery is connected.** Disconnect it first, every time.
- A LiPo can catch fire if its two wires touch. Tape over the bare ends of the battery leads as soon as you unpack it and keep them covered until you wire them.
- Never heat the battery body, never pierce it, and stop using any cell that swells or gets hot.
- Eye protection is cheap and a good idea; solder can spit.

## 1. Resistors: what you need and where to get it
| Use | Value | From your box? |
|---|---|---|
| Battery divider (2 pieces) | 100 kΩ | yes |
| Switch pull-down on GPIO 3 | 100 kΩ | yes |
| Motor and buzzer driver (if used) | 1 kΩ | yes |
| Touch sensor pull-down / GPIO 8 pull-up | 10 kΩ | yes |
| USB-sense divider, top | 100 kΩ | yes |
| USB-sense divider, bottom | **180 kΩ (not in the box)** | no |

You do not have to buy 180 kΩ. Build the bottom resistor from two box resistors in series, for example **100 kΩ + 47 kΩ ≈ 147 kΩ** or **100 kΩ + 82 kΩ = 182 kΩ**.
Measure the pair with the multimeter before using it, and aim for 140–190 kΩ. If 47 kΩ and 82 kΩ are not in your box, any local electronics component shop sells 1/4 W
resistors for about ₹1 each, and a 150 kΩ or 180 kΩ pair is fine. A Robocraze search I did did not find a 150 kΩ or 180 kΩ listing, so check their site search or a local shop.

Resistors have no polarity. Reading the colour bands is slow; **measure each one with the multimeter** on the Ω range instead.

## 2. Learn to solder before touching the pet (1 evening)
1. Use the ElectroPi flashing-lights practice kit you ordered. Do not practise on the SuperMini.
2. Set the 60 W iron to about 330–350 °C (if it has no dial, let it heat 3 minutes). Tin the tip: a thin shiny coat of solder. Wipe it on the damp sponge before each joint.
3. One joint: touch the tip to **both** the pad and the lead for 1–2 seconds, feed solder to the joint (not the tip) for 1–2 seconds, remove the solder, then remove the iron, and hold still for 3 seconds.
4. A good joint is **shiny, cone-shaped (like a tiny volcano) and covers the pad**. A dull, ball-shaped or cracked joint is a cold joint: reheat it and add a little solder.
5. Pass mark: 10 good joints in a row, then move on.

## 3. Prove the software on a breadboard first (no soldering)
1. Plug the SuperMini into your PC with a USB-C data cable.
2. Flash with PlatformIO: `pio run -e pocket-reo -t upload` (first flash needs the SuperMini's own USB port).
3. Wire the OLED and the MPU-6050 to GPIO 6 (SDA) and 7 (SCL) with jumper wires. The OLED should show the face.
4. Add the TTP223 to GPIO 4. Tapping it should wake the pet.
5. **Check:** face shows, touch works, tilt moves the menu. Do the buzzer, motor and switch only after this passes.

## 4. Check the TP4056 before the battery touches it
1. Look at the board: you want **two small chips next to the big TP4056 chip** (one 6-pin, one 8-pin). That is the protection circuit. The Robocraze listing says "with protection", but I could not read its specs page, so verify on the board.
2. The pads are `IN+ / IN−` (USB side), `OUT+ / OUT−` (load) and `B+ / B−` (battery). **Battery red goes to B+.**
3. Connect only the USB cable first. The red LED should light with no battery attached (some boards blink). That is normal.
4. **Charge current:** many boards ship at about 1 A, too fast for a 600 mAh cell. Charge-current resistors are marked `122` (1.2 kΩ). For about 300 mA you need roughly 4 kΩ (the TP4056 datasheet gives current ≈ 1200 ÷ resistance in kΩ). Do this **after** you have passed step 2, with a fine tip, or skip it and use a 500 mAh cell with a short first charge while you watch the temperature.
5. **Check:** with a charger plugged into the USB-C and no battery connected, measure OUT+ to OUT−. You should see about 4 V or more. Test a USB-C-to-C cable as well, because some boards have no CC resistors and give no power.

## 5. Build, then power from the battery
1. Solder wires to the SuperMini only after step 3 passes. For a keychain, solder thin wires straight into the SuperMini's holes. Pin headers are optional.
2. Wire power exactly as in `WIRING.md`.
3. **Battery last.** Check polarity twice with the multimeter, then connect it.
4. **Check:** switch ON starts the pet, switch OFF with USB plugged in shows the charge screen and does not boot.

## 6. When it fails
Send me: a photo of the solder side, what you expected, what happened, and the serial monitor text (`pio device monitor`). Do not guess at the wiring; the common faults are a cold joint, a reversed LED/diode, or a loose breadboard wire.
