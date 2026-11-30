# Power modes — Normal, Battery saver, Deep saver

Settings → **Power mode** (and **Auto saver**). Like a phone: choose how much the pet does versus how long it lasts.

| | **Normal** | **Battery saver** | **Deep saver** |
|---|---|---|---|
| *Idea* | everything on | most things work, fewer extras | essentials only |
| Radio peek while asleep (messages arrive within…) | every 3 s | every 6 s | every 20 s |
| Screen stays on (Home / menus) | 10 s / 45 s | 8 s / 30 s | 5 s / 20 s |
| Sleeps after the screen goes off | 10 s | 8 s | 4 s |
| Maximum screen brightness | Max | Medium | Low |
| Animated face (blink, look-around, hop) | yes | yes | **no** |
| Pair games | yes | yes | **no** |
| Auto-play between idle pets | yes | **no** | **no** |
| Wake the screen on a pick-up | yes | yes | **no** |
| Tap chirps and buzzes | yes | yes | **no** |
| Messages (quick, write, face, inbox) and message alerts | yes | yes | yes (alert still sounds and buzzes) |
| Faces, clock, battery, settings, About, App Pair / updates | yes | yes | yes |
| *Battery life, typical paired day (model)* | **≈ 2.1 days** | **≈ 3.7 days** | **≈ 11.3 days** |
| Range: light day … heavy day | 2.5 … 1.5 d | 4.8 … 2.1 d | 13.6 … 7.5 d |
| Not paired, typical day | ≈ 5.6 d | ≈ 8.0 d | ≈ 22.2 d |
| Hardware uncertainty (typical day, paired) | 1.9–2.3 d | 3.2–4.0 d | 9.3–12.6 d |
| Message delay when the partner is asleep in this mode (simulation, clean channel) | median ≈ 1.3 s, worst ≈ 2.7 s | median ≈ 2.8 s, worst ≈ 5.6 s | median ≈ 10 s, worst ≈ 19 s |

**Normal ≈ 1½–2½ days** is the planned everyday mode. *Battery saver* keeps almost everything and roughly adds a day or two. *Deep saver* is for trips and long days away from a charger.

These are **model estimates, not measurements** (see `docs/BATTERY_LIFE.md`): the screen current at lower brightness and the wake lengths per mode are my assumptions, and the board's sleeping overhead is unknown until measured.

## Auto saver (on by default)

* At **20 %** battery the pet moves to *Battery saver*; at **10 %** to *Deep saver* — never to a less saving mode than you chose.
* **Plug in a charger and it returns to your own mode at once.** Turn it off under Settings → Auto saver.
* The Battery page and About page show *(auto)* when the saver was applied automatically; the low-battery face and beeps work as before.

## What each limit means in practice

* **Deep saver games:** the Games menu says *Not in Deep saver*, and invitations from the partner are ignored (the partner just sees no reply).
* **Deep saver messages:** still delivered while the pet sleeps. The *sender* cannot know your mode, so it keeps trying for up to **21.6 s**; it stops at the first reply. An unreachable partner therefore shows *Not delivered* after ~22 s (it was ~5 s in v3.0).
* **Brightness** is capped by the mode (your own Brightness setting still applies below the cap).
* **Always on** exists only in developer mode (it never sleeps, for USB debugging; about 4–5 hours of battery).

## Where it is implemented

`src/power_modes.h` (the table and auto-saver logic, unit-tested by `tests/test_modes.cpp`), applied in `src/main.cpp` (`curMode()` / `mp()`): sleep period, screen timeouts, redraw rate, brightness, auto-play, games, pick-up wake, tap feedback, still face. The mode in force is kept in RTC memory so a napping pet uses the right peek period, and the battery is re-read every ~30 peeks so the auto saver can react while asleep.
