#!/usr/bin/env python3
"""Pocket Reo v3.0 battery-life model. Every input is tagged [S] sourced, [C] calculated or [A] assumption.
Run:  python3 tools/battery_life.py          (edit the numbers to match what you measure)
"""
CAP_MAH = 600.0          # [S] Witty Fox LiPo rating (your BOM)
USABLE = 0.85            # [A] usable share: board browns out near 3.4 V (3.3 V LDO), warning at 3.5 V
USABLE_MAH = CAP_MAH * USABLE

# ---- chip currents: ESP32-C3 Series Datasheet v2.5, section 5.6 (3.3 V, 25 C) -------------------------------
I_RX = 84.0              # [S] Table 5-7: Wi-Fi RX 802.11b/g/n HT20 (listed as PEAK, so a continuous-listening average may be lower)
I_CPU = 17.0             # [S] Table 5-8: 80 MHz, CPU running, peripheral clocks disabled (22 mA with clocks enabled)
I_CPU_PERI = 22.0        # [S] Table 5-8: 80 MHz, CPU running, peripheral clocks enabled
I_DEEP = 0.005           # [S] Table 5-9: deep sleep (chip only: RTC timer + RTC memory)

# ---- other parts ---------------------------------------------------------------------------------------------
I_MPU_CYCLE = 0.010      # [S*] MPU-6000/6050 spec rev 3.3 (mirror): accel-only cycle mode 1.25 Hz = 10 uA (3.3 vs 3.4 copies disagree at 20/40 Hz, not at 1.25 Hz)
I_TTP = 0.005            # [S*] TTP223: 1.5-3 uA low-power mode, 3.5-13 uA fast mode (third-party copies of the Tontek datasheet); module default unknown
I_OLED_SLEEP = 0.010     # [S*] SSD1306 sleep < 10 uA (Adafruit driver docs)
I_DIVIDER = 3.7 / 200e3 * 1000   # [C] 100k+100k from the switched rail at 3.7 V = 18.5 uA
I_OLED_ON = 8.0          # [S*] 3-8 mA for text (bitbanksoftware blog, unofficial); faces light more pixels, so 8 mA is used. High case 12.
I_IMU_AWAKE = 4.0        # [A] MPU-6050 with gyros left on while awake (not sourced here; datasheet-class value). Could be ~0.5 mA with gyros in standby

# SuperMini board overhead while asleep (LDO quiescent, power LED, USB bridge): NOT in any datasheet. The only evidence is forum reports:
#   "SuperMini deep sleep 400 uA" (esp32.com p=144468), "C3 dev board 430 uA; 61 uA after removing an RGB LED" (esp32.com p=106467/113801).
BOARD = {"best": 0.06, "typical": 0.15, "worst": 0.40}   # mA  [A, bounded by those reports]
BOOT_S = {"best": 0.15, "typical": 0.25, "worst": 0.40}  # s awake per peek before the radio listens  [A: MEASURE THIS]
LISTEN_S = 0.22          # [S] firmware constant REO_LISTEN_WINDOW_MS
PERIOD_S = 6.0           # [S] firmware constant REO_LISTEN_PERIOD_S (v3.1 default; v3.0 was 3 s)

def floor(case):
    return I_DEEP + I_MPU_CYCLE + I_TTP + I_OLED_SLEEP + I_DIVIDER + BOARD[case]

def peek_avg(case, paired):
    """Average mA of the sleep/peek cycle."""
    boot = BOOT_S[case] * I_CPU_PERI
    listen = LISTEN_S * I_RX if paired else 0.0
    return floor(case) + (boot + listen) / PERIOD_S

# ---- usage costs (mAh each) ----------------------------------------------------------------------------------
I_ON = I_CPU_PERI + I_RX + I_OLED_ON + I_IMU_AWAKE       # screen on: CPU + radio listening + OLED + IMU
I_TAIL = I_CPU_PERI + I_RX + I_IMU_AWAKE                  # screen off, still awake, before sleeping
def per_wake_mah(screen_s, tail_s):
    return (screen_s * I_ON + tail_s * I_TAIL) / 3600.0
def per_message_mah(tail_s):                              # incoming message: 9 s popup + normal tail
    return per_wake_mah(9, tail_s)
def per_game_min_mah():
    return I_ON * 60 / 3600.0

DAYS = {   # name: (wakes/day with ~15 s screen, messages/day, game minutes/day)
    "light":   (6, 4, 0),
    "typical": (20, 10, 10),
    "heavy":   (60, 30, 45),
}

def report(tail_s, paired, case="typical"):
    rows = []
    for name, (wakes, msgs, game) in DAYS.items():
        use = wakes * per_wake_mah(15, tail_s) + msgs * per_message_mah(tail_s) + game * per_game_min_mah()
        avg_ma = peek_avg(case, paired) + use / 24.0
        rows.append((name, avg_ma, USABLE_MAH / avg_ma / 24.0))
    return rows

if __name__ == "__main__":
    print(f"usable capacity {USABLE_MAH:.0f} mAh ({USABLE:.0%} of {CAP_MAH:.0f})\n")
    print("sleeping floor (everything but the chip's peeks):")
    for c in BOARD: print(f"  {c:8s} {floor(c)*1000:6.0f} uA")
    print("\nsleep/peek cycle only (no use), average current and life:")
    print("  case       unpaired            paired")
    for c in BOARD:
        u, p = peek_avg(c, False), peek_avg(c, True)
        print(f"  {c:8s}  {u:5.2f} mA {USABLE_MAH/u/24:5.1f} d   {p:5.2f} mA {USABLE_MAH/p/24:5.1f} d")
    print(f"\nscreen-on current {I_ON:.0f} mA, awake-screen-off {I_TAIL:.0f} mA, always-on mode (Power mode: Always on): "
          f"{I_ON:.0f}/{I_TAIL:.0f} mA -> {USABLE_MAH/I_TAIL:.1f} h with the screen off")
    for tail in (30.0, 10.0):
        print(f"\nPAIRED, with daily use, sleep after {tail:.0f} s of screen-off (typical hardware case):")
        print("  day        avg mA   battery life")
        for n, a, d in report(tail, True): print(f"  {n:8s}   {a:5.1f}    {d:4.1f} days")
    print("\nsensitivity, PAIRED typical day, sleep after 10 s:")
    for c in BOARD:
        n, a, d = report(10.0, True, c)[1]
        print(f"  hardware {c:8s}: {a:5.1f} mA -> {d:4.1f} days")
    print("\nUNPAIRED typical day, sleep after 10 s:")
    for c in BOARD:
        n, a, d = report(10.0, False, c)[1]
        print(f"  hardware {c:8s}: {a:5.1f} mA -> {d:4.1f} days")
