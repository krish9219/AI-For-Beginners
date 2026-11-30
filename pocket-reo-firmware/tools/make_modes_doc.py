#!/usr/bin/env python3
"""Writes docs/POWER_MODES.md from src/power_modes.h (the feature table) and tools/battery_modes.py (the battery model)."""
import os, re, battery_life as bl, battery_modes as bm
ROOT = os.path.join(os.path.dirname(os.path.abspath(__file__)), "..")
src = open(os.path.join(ROOT, "src", "power_modes.h")).read()
rows = re.findall(r'\{"([^"]+)",\s*([\w_]+),\s*(\d+),\s*(\d+),\s*(\d+),\s*(\d),\s*(\d+),\s*(true|false),\s*(true|false),\s*(true|false),\s*(true|false),\s*(true|false),\s*"([^"]*)"\}', src)
assert len(rows) == 4, rows
P = {r[0]: dict(period=20 if r[1] == "DEEP_PERIOD_S" else int(r[1]), display=int(r[2]) / 1000, menu=int(r[3]) / 1000, sleep=int(r[4]) / 1000,
                bright=int(r[5]), frame=int(r[6]), anim=r[7] == "true", auto=r[8] == "true", pick=r[9] == "true", games=r[10] == "true",
                fb=r[11] == "true", blurb=r[12]) for r in rows}
yn = lambda b: "yes" if b else "**no**"
L = []; A = L.append
A("# Power modes — Normal, Battery saver, Deep saver\n")
A("Settings → **Power mode** (and **Auto saver**). Like a phone: choose how much the pet does versus how long it lasts.\n")
A("| | **Normal** | **Battery saver** | **Deep saver** |\n|---|---|---|---|")
def row(label, f): A(f"| {label} | " + " | ".join(f(P[m]) for m in ("Normal", "Battery saver", "Deep saver")) + " |")
A("| *Idea* | everything on | most things work, fewer extras | essentials only |")
row("Radio peek while asleep (messages arrive within…)", lambda p: f"every {p['period']} s")
row("Screen stays on (Home / menus)", lambda p: f"{p['display']:.0f} s / {p['menu']:.0f} s")
row("Sleeps after the screen goes off", lambda p: f"{p['sleep']:.0f} s")
row("Maximum screen brightness", lambda p: ["Dimmest", "Low", "Medium", "High", "Max"][p["bright"]])
row("Animated face (blink, look-around, hop)", lambda p: yn(p["anim"]))
row("Pair games", lambda p: yn(p["games"]))
row("Auto-play between idle pets", lambda p: yn(p["auto"]))
row("Wake the screen on a pick-up", lambda p: yn(p["pick"]))
row("Tap chirps and buzzes", lambda p: yn(p["fb"]))
A("| Messages (quick, write, face, inbox) and message alerts | yes | yes | yes (alert still sounds and buzzes) |")
A("| Faces, clock, battery, settings, About, App Pair / updates | yes | yes | yes |")
A("| *Battery life, typical paired day (model)* | " + " | ".join(f"**≈ {bm.life(m, True, 1)[1]:.1f} days**" for m in ("Normal", "Battery saver", "Deep saver")) + " |")
A("| Range: light day … heavy day | " + " | ".join(f"{bm.life(m, True, 0)[1]:.1f} … {bm.life(m, True, 2)[1]:.1f} d" for m in ("Normal", "Battery saver", "Deep saver")) + " |")
A("| Not paired, typical day | " + " | ".join(f"≈ {bm.life(m, False, 1)[1]:.1f} d" for m in ("Normal", "Battery saver", "Deep saver")) + " |")
A("| Hardware uncertainty (typical day, paired) | " + " | ".join("{:.1f}–{:.1f} d".format(*(lambda v: (min(v), max(v)))([bm.life(m, True, 1, c)[1] for c in bl.BOARD])) for m in ("Normal", "Battery saver", "Deep saver")) + " |")
A("| Message delay when the partner is asleep in this mode (simulation, clean channel) | median ≈ 1.3 s, worst ≈ 2.7 s | median ≈ 2.8 s, worst ≈ 5.6 s | median ≈ 10 s, worst ≈ 19 s |")
A("")
A("**Normal ≈ 1½–2½ days** is the planned everyday mode. *Battery saver* keeps almost everything and roughly adds a day or two. *Deep saver* is for trips and long days away from a charger.\n")
A("These are **model estimates, not measurements** (see `docs/BATTERY_LIFE.md`): the screen current at lower brightness and the wake lengths per mode are my assumptions, and the board's sleeping overhead is unknown until measured.\n")
A("## Auto saver (on by default)\n")
A("* At **20 %** battery the pet moves to *Battery saver*; at **10 %** to *Deep saver* — never to a less saving mode than you chose.")
A("* **Plug in a charger and it returns to your own mode at once.** Turn it off under Settings → Auto saver.")
A("* The Battery page and About page show *(auto)* when the saver was applied automatically; the low-battery face and beeps work as before.\n")
A("## What each limit means in practice\n")
A("* **Deep saver games:** the Games menu says *Not in Deep saver*, and invitations from the partner are ignored (the partner just sees no reply).")
A("* **Deep saver messages:** still delivered while the pet sleeps. The *sender* cannot know your mode, so it keeps trying for up to **21.6 s**; it stops at the first reply. An unreachable partner therefore shows *Not delivered* after ~22 s (it was ~5 s in v3.0).")
A("* **Brightness** is capped by the mode (your own Brightness setting still applies below the cap).")
A("* **Find my Reo** beacon (on by default, `src/find_core.h`): a 1-second Bluetooth beacon every 30 s (Normal), 60 s (Battery saver) or 180 s (Deep saver). It is included in the figures above and costs about 10 % of the life; with it switched off in the app the typical figures are " + ", ".join(f"{m} {bm.life(m, True, 1, find=False)[1]:.1f} d" for m in bm.MODES) + ".\n")
A("* **Always on** exists only in developer mode (it never sleeps, for USB debugging; about 4–5 hours of battery).\n")
A("## Where it is implemented\n\n`src/power_modes.h` (the table and auto-saver logic, unit-tested by `tests/test_modes.cpp`), applied in `src/main.cpp` (`curMode()` / `mp()`): sleep period, screen timeouts, redraw rate, brightness, auto-play, games, pick-up wake, tap feedback, still face. The mode in force is kept in RTC memory so a napping pet uses the right peek period, and the battery is re-read every ~30 peeks so the auto saver can react while asleep.\n")
open(os.path.join(ROOT, "docs", "POWER_MODES.md"), "w").write("\n".join(L))
print("wrote docs/POWER_MODES.md")
