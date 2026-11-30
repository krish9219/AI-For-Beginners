#!/usr/bin/env python3
"""Battery life per power mode (Normal / Battery saver / Deep saver). Same inputs and caveats as battery_life.py.

Per-mode inputs that are NOT in a datasheet are assumptions [A]: how much the screen draws at a lower brightness,
how long a typical wake lasts, how much play the mode allows. Change them and re-run.
"""
import battery_life as bl

MODES = {   # period s, screen-on s per wake, tail (awake, screen off) s, OLED mA, games allowed (min/day), pick-up/auto features
    "Normal":        dict(period=3,  screen=15, tail=10, oled=8.0, games=10, wakes=(6, 20, 60)),
    "Battery saver": dict(period=6,  screen=12, tail=8,  oled=6.0, games=10, wakes=(6, 20, 60)),   # [A] dimmer (cap = Medium), shorter timeout
    "Deep saver":    dict(period=20, screen=8,  tail=4,  oled=4.0, games=0,  wakes=(6, 20, 60)),   # [A] dim, static face, no games
}
MSG = (4, 10, 30)   # messages per day: light, typical, heavy

def life(mode, paired=True, day=1, case="typical"):
    p = MODES[mode]
    bl.PERIOD_S = p["period"]
    bl.I_OLED_ON = p["oled"]
    bl.I_ON = bl.I_CPU_PERI + bl.I_RX + bl.I_OLED_ON + bl.I_IMU_AWAKE
    wakes, msgs = p["wakes"][day], MSG[day]
    games = 0 if p["games"] == 0 else (0, p["games"], 45)[day]
    use = wakes * bl.per_wake_mah(p["screen"], p["tail"]) + msgs * bl.per_wake_mah(9, p["tail"]) + games * bl.per_game_min_mah()
    avg = bl.peek_avg(case, paired) + use / 24.0
    return avg, bl.USABLE_MAH / avg / 24.0

if __name__ == "__main__":
    print(f"{'mode':15s} {'paired light':>14s} {'typical':>10s} {'heavy':>10s}   {'unpaired typical':>17s}   {'paired idle':>12s}")
    for m, p in MODES.items():
        row = [life(m, True, d)[1] for d in range(3)]
        un = life(m, False, 1)[1]
        bl.PERIOD_S = p["period"]; idle = bl.USABLE_MAH / bl.peek_avg("typical", True) / 24
        print(f"{m:15s} {row[0]:12.1f} d {row[1]:8.1f} d {row[2]:8.1f} d   {un:15.1f} d   {idle:10.1f} d")
    print("\nhardware range (typical day, paired): ", end="")
    for m in MODES:
        v = [life(m, True, 1, c)[1] for c in bl.BOARD]
        print(f"{m} {min(v):.1f}-{max(v):.1f} d;  ", end="")
    print()
