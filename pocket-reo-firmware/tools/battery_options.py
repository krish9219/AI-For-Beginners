#!/usr/bin/env python3
"""What design changes buy battery life (uses tools/battery_life.py; same inputs and caveats)."""
import battery_life as bl

def life(period, cap, boot=None, listen=None, paired=True, case="typical", tail=10.0):
    bl.PERIOD_S = period
    bl.USABLE_MAH = cap * bl.USABLE
    old_boot, old_listen = dict(bl.BOOT_S), bl.LISTEN_S
    if boot is not None: bl.BOOT_S = {k: boot for k in bl.BOOT_S}
    if listen is not None: bl.LISTEN_S = listen
    n, a, d = bl.report(tail, paired, case)[1]          # "typical" day
    peek = bl.peek_avg(case, paired)
    bl.BOOT_S, bl.LISTEN_S = old_boot, old_listen
    return a, d, peek

OPTIONS = [
    ("today: 3 s peeks, 600 mAh", 3, 600, None, None),
    ("6 s peeks (messages up to ~6 s late)", 6, 600, None, None),
    ("10 s peeks (messages up to ~10 s late)", 10, 600, None, None),
    ("3 s peeks, 1000 mAh cell (bigger body)", 3, 1000, None, None),
    ("6 s peeks + 1000 mAh", 6, 1000, None, None),
    ("10 s peeks + 1000 mAh", 10, 1000, None, None),
    ("10 s + 1000 mAh + faster peek (0.15 s boot, 0.12 s listen)", 10, 1000, 0.15, 0.12),
]
if __name__ == "__main__":
    print("PAIRED, typical day (20 wakes, 10 messages, 10 min games), typical hardware, sleep 10 s after screen-off")
    print(f"{'option':62s} {'avg mA':>7s} {'life':>9s}")
    for name, per, cap, boot, lis in OPTIONS:
        a, d, _ = life(per, cap, boot, lis)
        print(f"{name:62s} {a:7.1f} {d:6.1f} d")
    print("\nNOT PAIRED, typical day")
    for name, per, cap, boot, lis in OPTIONS[:1] + OPTIONS[3:4]:
        a, d, _ = life(per, cap, boot, lis, paired=False)
        print(f"{name:62s} {a:7.1f} {d:6.1f} d")
