# Pocket Reo: 3D print prompt

Paste everything inside the block below into an AI CAD assistant (OpenSCAD, CadQuery, Fusion script, Blender) or hand
it to a designer. Sizes come from `pocket-reo-site/src/reo_spec.js` (the single source of the Reo's shape). Part sizes
marked "typical" are from common modules and **must be checked with calipers on the parts you actually buy**.
Items marked **(proposal)** are my design choices, not measured from a photo, so change them freely.

```text
TASK
Design the full 3D-printable case for "Pocket Reo", a keychain pet. Deliver: (1) a parametric script (OpenSCAD or
CadQuery) with every number below as a named variable, (2) one STL per part, (3) a STEP of the assembly, (4) a
front/side/back/exploded render, (5) a short print guide. Before you model, list anything you had to guess. If a
dimension you need is missing, ask me instead of assuming.

UNITS AND AXES
Millimetres. Origin = centre of the body (ears, loop and ring excluded). x = right, y = up, z = towards the viewer
(front face). Front surface of the body is at z = +18, back at z = -18.

1. BODY (a rounded "gumdrop" / bean, like a plump bear head with a flat base)
- Bounding box: 46 wide (x) x 44 tall (y, from -22 to +22) x 36 deep (z).
- Front silhouette, full width in mm at each height y:
    y +20: 24.4   +18: 30.5   +15: 36.1   +12: 39.8   +8: 43.1   +4: 44.9   0: 45.8
    -4: 46.0 (widest)   -8: 45.6   -12: 44.2   -16: 41.5   -19: 37.8   -21: 27.1   -22: flat base
- The top is rounded and about 5% narrower than the bottom (also in depth). The base is gently flattened, not sharp.
- The same shape in side view (depth 36), smooth superellipse-like curves, no hard edges. Fillet all outside edges 1 mm
  or more.
- Hollow shell, wall 1.6 mm (never below 1.2 mm). Print-friendly: no sealed voids.

2. SCREEN POCKET ("peanut" mask) AND SUNKEN SCREEN
- The OLED window (the part you see) is a rounded rectangle 24 x 13 mm, corner radius 1.5, centre at (0, +1.5).
  The OLED glass sits **7 mm below** the front surface (z = +11).
- The mouth of the pocket on the front surface is a peanut / goggles outline, centred on the window:
    reaches x = -16 to +16 (4 mm past each side of the window), y from -7.2 to +10.2.
    Two round lobes with peaks at x = +/-7.3 (top y +10.2, bottom y -7.2), small dips in the centre (top y +8.6,
    bottom y -5.6). Ends are semicircular. Smooth curves, no corners.
- Between the mouth and the window runs a black funnel (concave walls). Blend from the peanut outline to the window
  outline by depth: at 0 mm deep 0%, 0.7 mm 32%, 1.75 mm 59%, 3.5 mm 85%, 5.25 mm 97%, 6.3 mm to 7 mm 100%
  (the last 1 mm is straight, vertical walls). Wall surface smooth; edge of the mouth chamfer 0.5 mm.
- The funnel is a separate black insert (part C) that glues into the front shell. Make the black visible surface
  matte-sanded or painted matte black.
- Behind the window, a seat for the OLED module (typical 0.96 in, I2C, 4 pin): PCB 27.3 x 27.8 x about 3.6 including
  glass. Pocket 27.6 x 28.1 x 3.8 with four corner clips or 1 mm shelves. Active area is 21.7 x 10.9, centred on the
  window (0, +1.5). Leave 4 mm free on the edge where the 4 wires leave.

3. SLIDE SWITCH (power on/off) **(proposal for position)**
- Position: right side wall (the +x side as seen from the front), centred at y = -6, z = 0. The lever slides **up/down
  (along y)**. ON = lever up, OFF = lever down.
- Switch (typical SS12D00 style, 3 pin, 2.5 mm pitch): body 8.6 x 3.6 x 3.5, lever about 2 mm wide, lever travel 3 mm.
  **Use my measured switch if I send it.**
- Wall cut-out: slot 2.6 wide (x-height across) x 6.0 long (along y), centred at y = -6. Around it a shallow finger
  recess 9 x 5 x 0.8 deep. The lever tip stands 0.4 mm proud of the recess floor, so it can be slid with a thumbnail but
  cannot be moved by a pocket (two guard ribs 0.8 high, 1 wide, each side of the slot, along y).
- Tiny moulded marks: a dot above the slot (ON) and a ring below it (OFF), 0.4 mm deep.
- Inside: a cradle 8.8 x 3.8 x 3.8 that holds the switch body against the wall, with 4 mm of free space behind the
  three solder tabs for wires. Two small screw or glue pads.

4. USB-C CHARGING OPENING
- On the flat base, centred at x = 0, z = 0. Visual opening in the spec: 9 x 3.2. For printing use **9.6 x 3.8** (real
  connector 8.9 x 3.3 plus clearance), corners rounded 1.2, chamfer 0.4.
- The charging module (typical TP4056 USB-C, 26.6 x 17 x 4.2) stands upright behind it with the connector pointing down,
  long side along y: x -8.5 to 8.5, y from -20.5 up to +6, z from -2 to +2.2. Include rails or a shelf so cable pulls
  do not push the board in.
- Only this USB-C is exposed. The ESP32-C3 board's own USB-C is needed once for the first flash; the case must open for
  that (see part B).

5. TOUCH SENSOR (forehead)
- Capacitive touch module (typical TTP223, 11.5 x 10.5 x 1.6) stuck flat behind the front wall at (0, +16, z of the wall).
  Thin the wall to **1.2 mm** in a 14 mm circle on the inside so touch works through the plastic. Keep it clear of the
  ears (x = +/-15.2) and of the pocket (top at y +10.2).

6. EARS, CHEEKS, LABEL, LOOP
- Ears: two round bear ears at (x = +/-15.2, y = +20.3), outer radius 7.1, depth 6.4 into the body. Black rim, and a
  body-coloured inside disc of radius 4.4 shifted 0.4 mm towards the centre. Separate parts for multi-colour printing;
  pin or glue.
- Cheeks: two solid ovals at (x = +/-13.6, y = -11.4), 8.4 wide x 4.0 tall (rx 4.2, ry 2.0), slightly domed, raised
  about 0.8 mm **(proposal)**, separate colour (pink).
- Label: "REO" engraved 0.4 mm deep, rounded bold letters, 3.0 mm cap height, centred at (0, -14.8).
- Loop: an arch (half ring) on top, centred at y = +21.4, in the front-view plane (x-y plane) at z = 0. Spec: centre-line
  radius 3.2, tube radius 1.1. **For printing make the tube 3.0 mm diameter, centre-line radius 3.6, feet sunk 2 mm
  into the body, hole about 4.2 mm.** A 2.2 mm tube snaps.
- Ring: a real stainless split ring through the loop, centre y = +27.9, centre-line radius 3.8, wire 1.1 mm. Model it for
  the render only; do not print it.

7. INSIDE (layers behind the OLED, from the front; shift to suit the calipered parts)
- z +7 to +2.5: ESP32-C3 SuperMini (typical 22.5 x 18 x 4.5) on the right of centre, USB-C facing down but not
  used; MPU-6050 (typical 20 x 16 x 3.3) on the left.
- z +2.2 to -2: charging module (section 4).
- z -2.5 to -7.5: LiPo 600 mAh, type 502535 (5 x 25 x 35). Flat, 25 wide, 35 tall, centred about y = 0. A tray with a
  0.3 mm gap, hold-down tabs, and a channel for wires. **Never place anything sharp against the cell.**
- Vibration motor (typical 10 mm coin, 2.7 thick) on a shelf near the ear side, with a 1 mm foam gap.
- Buzzer (typical round 9 mm, 5 mm tall): on the left side wall at y = -6, z = 0, with 3 sound holes of 1.0 mm
  diameter (the switch is on the right) **(proposal)**.
- 2 mm of free space for wiring around every board. No part may press on the screen glass.

8. PARTS TO EXPORT (STL each)
  A. Front shell, body colour (includes the loop, switch cradle, USB rails, side cut-outs, OLED seat, touch thinning)
  B. Back cover, body colour: the body below z = -8 (about 10 mm deep). Two M1.6 x 5 self-tapping screws in bosses
     at about x = +/-15, y = -2, plus 4 snap tabs. The cover must open easily for the first USB flash and for service.
     The seam follows the shell outline with a 1 mm tongue-and-groove lip.
  C. Black funnel insert (section 2)
  D. Ear rims x2 (black) and ear inners x2 (body colour)
  E. Cheek pads x2 (pink)
  F. Button guard ribs are part of A.

9. PRINT SETTINGS AND CHECKS
- FDM, 0.4 mm nozzle, 0.16-0.20 mm layers, PLA or PETG. Resin is also fine (then wall 1.4 mm).
- Print A with the front face UP (the funnel opens upwards, no supports), B flat on its outer face, C with its mouth
  up, D/E flat. Supports only where unavoidable (loop, ears). Minimum 3 perimeters. Fit clearance 0.2 mm on moving or
  sliding fits, 0.1 mm on glued fits.
- Colourways: five (the body, ear and cheek colours change; the funnel is always black).
- Check and report: wall thickness map, no overhang over 50 degrees without supports, boolean check for every
  component (no overlaps), a clearance table for each part, the interior volume, and a bill of the screws, glue and
  tape needed.
- Do not add Wi-Fi, cameras or a speaker. Keep the case free of any text other than "REO".
```

## What I decided for you

* The slide switch is on the **right side, lower middle, sliding up/down**. Nothing in the firmware or site says where it
  goes, so move it in the prompt if you prefer another place.
* The screen is sunk 7 mm as in the 3D model and the website; the OLED window stays 24 x 13.
* The loop is thicker than the render so it survives printing.
* The back cover is below z = -8 so the loop and the ears stay on one piece.
