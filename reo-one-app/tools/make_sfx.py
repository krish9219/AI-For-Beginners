#!/usr/bin/env python3
"""Generates the app's sound effects (res/raw/*.ogg via wav). Pet sounds reuse the firmware's exact buzzer notes
(src/main.cpp sound*()), softened so they are pleasant on a phone speaker. Pure Python, no dependencies."""
import math, random, struct, wave, os, sys
SR = 22050
OUT = sys.argv[1] if len(sys.argv) > 1 else "../app/src/main/res/raw"
os.makedirs(OUT, exist_ok=True)

def env(i, n, a=0.004, r=0.03):
    t = i / SR; d = n / SR
    return min(1.0, t / a) * min(1.0, max(0.0, (d - t) / r))

def piezo(freq, ms, vol=0.5, soft=False):
    n = int(SR * ms / 1000); out = []; lp = 0.0
    k = 0.35 if soft else 0.55
    for i in range(n):
        ph = (i * freq / SR) % 1.0
        sq = 1.0 if ph < 0.5 else -1.0
        s = 0.55 * sq + 0.45 * math.sin(2 * math.pi * ph)        # square + sine: buzzer character, less harsh
        lp += k * (s - lp)
        out.append(lp * vol * env(i, n, 0.003, 0.025))
    return out

def gap(ms): return [0.0] * int(SR * ms / 1000)

def bell(freq, ms, vol=0.45):
    n = int(SR * ms / 1000)
    return [vol * math.exp(-5 * i / n) * (math.sin(2 * math.pi * freq * i / SR) + 0.35 * math.sin(2 * math.pi * 2.01 * freq * i / SR)
            + 0.12 * math.sin(2 * math.pi * 3.02 * freq * i / SR)) * min(1, i / (SR * 0.002)) for i in range(n)]

def sweep(f0, f1, ms, vol=0.4, shape="sine"):
    n = int(SR * ms / 1000); ph = 0; out = []
    for i in range(n):
        f = f0 * (f1 / f0) ** (i / n); ph += f / SR
        out.append(vol * math.sin(2 * math.pi * ph) * env(i, n, 0.004, 0.04))
    return out

def noise(ms, vol, lp0, lp1):
    n = int(SR * ms / 1000); out = []; y = 0
    for i in range(n):
        k = lp0 + (lp1 - lp0) * i / n
        y += k * (random.uniform(-1, 1) - y)
        out.append(y * vol * math.sin(math.pi * i / n))
    return out

def mix(*parts):
    n = max(len(p) for p in parts); out = [0.0] * n
    for p in parts:
        for i, v in enumerate(p): out[i] += v
    return out

def seq(*parts):
    out = []
    for p in parts: out += p
    return out

def save(name, s):
    peak = max(1e-6, max(abs(v) for v in s)); g = min(1.0, 0.85 / peak)
    s = s + [0.0] * int(SR * 0.02)
    with wave.open(os.path.join(OUT, name + ".wav"), "wb") as w:
        w.setnchannels(1); w.setsampwidth(2); w.setframerate(SR)
        w.writeframes(b"".join(struct.pack("<h", int(max(-1, min(1, v * g)) * 32767)) for v in s))

random.seed(7)
# --- the pet's own sounds (same notes and lengths as the firmware)
save("pet_message", seq(piezo(784, 90), piezo(988, 90), piezo(1319, 160)))
save("pet_sent", seq(piezo(1047, 60, soft=True), piezo(1319, 90, soft=True)))
save("pet_pair", seq(piezo(880, 100), piezo(1108, 100), piezo(1319, 100), piezo(1760, 140)))
save("pet_win", seq(piezo(523, 110), piezo(659, 110), piezo(784, 110), piezo(1047, 180)))
save("pet_lose", seq(piezo(392, 140), piezo(262, 220)))
save("pet_tap", piezo(1200, 60, 0.35))
save("pet_wake", seq(piezo(880, 90), piezo(1320, 120)))
save("pet_pat", piezo(1000, 50, 0.35, soft=True))
save("pet_low", seq(piezo(660, 80), gap(80), piezo(660, 80), gap(80), piezo(660, 80)))
# --- app UI sounds
save("ui_tap", mix(noise(18, 0.25, 0.5, 0.2), sweep(1800, 1400, 25, 0.12)))
save("ui_toggle", seq(sweep(700, 900, 45, 0.3), sweep(1100, 1300, 55, 0.25)))
save("ui_whoosh", mix(noise(260, 0.6, 0.05, 0.6), sweep(500, 1600, 260, 0.12)))
save("ui_pop", seq(sweep(400, 1300, 55, 0.5), sweep(1300, 900, 35, 0.2)))
save("ui_heart", seq(sweep(900, 1500, 90, 0.35), gap(20), sweep(1100, 1900, 110, 0.3)))
save("ui_success", mix(seq(bell(1046.5, 180), bell(1318.5, 180), bell(1568, 420)), seq(gap(120), bell(2093, 500, 0.18))))
save("ui_error", seq(piezo(220, 110, 0.4, soft=True), gap(60), piezo(196, 160, 0.4, soft=True)))
save("ui_sparkle", mix(*[seq(gap(i * 55), bell(1568 * (1.122 ** (i % 5)), 260, 0.22)) for i in range(7)]))
save("ui_fanfare", mix(seq(bell(523.3, 150), bell(659.3, 150), bell(784, 150), bell(1046.5, 700, 0.5)),
                       seq(gap(450), bell(1318.5, 600, 0.22)), seq(gap(600), noise(500, 0.15, 0.3, 0.05))))
save("ui_connect", seq(bell(784, 140, 0.35), bell(1175, 360, 0.35)))
# --- v1.1: more sounds
save("ui_sheet_open", mix(noise(200, 0.35, 0.04, 0.35), sweep(380, 760, 200, 0.10)))
save("ui_sheet_close", mix(noise(170, 0.30, 0.35, 0.04), sweep(700, 360, 170, 0.09)))
save("ui_toggle_on", seq(sweep(620, 880, 40, 0.28), sweep(990, 1320, 60, 0.24)))
save("ui_toggle_off", seq(sweep(990, 760, 40, 0.24), sweep(700, 520, 60, 0.22)))
save("ui_swipe", mix(noise(140, 0.25, 0.08, 0.3), sweep(900, 1200, 140, 0.05)))
save("ui_receive", seq(sweep(500, 1400, 50, 0.45), sweep(1400, 1050, 40, 0.2), gap(30), bell(1760, 220, 0.25)))
save("ui_refresh", seq(sweep(300, 900, 90, 0.4), sweep(900, 600, 60, 0.15)))
save("ui_tick", sweep(2200, 2000, 14, 0.18))
save("ui_magic", mix(*[seq(gap(i * 40), bell(880 * (1.26 ** (i % 6)), 300, 0.16)) for i in range(9)]))
save("ui_love", seq(sweep(600, 1200, 120, 0.3), gap(10), sweep(800, 1700, 160, 0.28), gap(20), bell(2093, 260, 0.2)))
save("nfc_ready", seq(bell(1318.5, 160, 0.25), gap(140), bell(1318.5, 160, 0.18)))
save("nfc_success", mix(seq(bell(1046.5, 140), bell(1568, 140), bell(2093, 420)), seq(gap(260), noise(300, 0.08, 0.4, 0.05))))
save("pet_giggle", seq(*[piezo(f, 45, 0.4, soft=True) + gap(25) for f in (1200, 1350, 1500, 1350, 1650)]))
save("pet_pat2", piezo(1150, 45, 0.33, soft=True))
save("pet_pat3", seq(piezo(950, 35, 0.3, soft=True), piezo(1250, 45, 0.3, soft=True)))
print("ok", sorted(os.listdir(OUT)))
