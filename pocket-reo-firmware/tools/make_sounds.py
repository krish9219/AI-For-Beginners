#!/usr/bin/env python3
"""Synthetic previews of the "cute pet sounds" idea, next to the current passive-buzzer tones.
These are SYNTHESIZED stand-ins so you can judge the direction before buying hardware; a real 15-28 mm speaker in a small case
will not reproduce much below ~500-700 Hz and will colour the sound. Real clips would be recorded/composed and stored as 8-bit
16 kHz PCM (about 16 kB per second of audio).   python3 tools/make_sounds.py  ->  docs/sound_demos/*.wav
"""
import os, wave, numpy as np
SR = 16000
OUT = os.path.join(os.path.dirname(os.path.abspath(__file__)), "..", "docs", "sound_demos")
os.makedirs(OUT, exist_ok=True)
rng = np.random.default_rng(7)

def env(n, a=0.01, r=0.08):
    e = np.ones(n); na, nr = min(int(a * SR), n // 2), min(int(r * SR), n // 2)
    e[:na] = np.linspace(0, 1, na); e[-nr:] = np.minimum(e[-nr:], np.linspace(1, 0, nr)); return e

def glide(f0, f1, dur, vib=0.0, vib_hz=7, bell=False, curve=1.0):
    n = int(dur * SR); t = np.arange(n) / SR; u = (t / dur) ** curve
    f = f0 + (f1 - f0) * u
    if vib: f = f * (1 + vib * np.sin(2 * np.pi * vib_hz * t))
    ph = 2 * np.pi * np.cumsum(f) / SR
    s = np.sin(ph) + 0.35 * np.sin(2 * ph) + 0.12 * np.sin(3 * ph)          # soft harmonics = "toy" timbre
    if bell: s = np.sin(ph) + 0.5 * np.sin(2.76 * ph) * np.exp(-t * 9) + 0.25 * np.sin(5.4 * ph) * np.exp(-t * 14)
    return s * env(n) * 0.5

def gap(d): return np.zeros(int(d * SR))
def cat(*p): return np.concatenate(p)
def square(f, d, duty=0.25):
    n = int(d * SR); t = np.arange(n) / SR; return (((t * f) % 1.0) < duty).astype(float) * 0.5 * env(n, 0.002, 0.005)

def save(name, x):
    x = x / max(1e-9, np.abs(x).max()) * 0.85
    with wave.open(os.path.join(OUT, name + ".wav"), "wb") as w:
        w.setnchannels(1); w.setsampwidth(2); w.setframerate(SR); w.writeframes((x * 32767).astype("<i2").tobytes())

# ---- speaker-style ("cute") ----
save("speaker_happy_chirp", cat(glide(700, 1100, .10, .02), gap(.03), glide(900, 1500, .13, .03)))
save("speaker_love_coo", cat(glide(520, 820, .28, .04, 6), glide(820, 640, .30, .05, 6)))
save("speaker_giggle", cat(*[cat(glide(900 + 90 * (i % 2), 1250 + 80 * (i % 2), .07, .03), gap(.05)) for i in range(5)]))
save("speaker_sleepy_yawn", cat(glide(620, 780, .25, .02, 4), glide(780, 300, .55, .03, 5, curve=1.4)))
save("speaker_sad_whimper", cat(glide(760, 560, .22, .06, 8), gap(.05), glide(640, 430, .30, .07, 8)))
save("speaker_message_pop", cat(glide(880, 1320, .07, bell=True), gap(.03), glide(1320, 1760, .16, bell=True)))
save("speaker_wake_hello", cat(glide(600, 900, .09, .02), glide(900, 1350, .11, .02), gap(.05), glide(1700, 1700, .10, bell=True)))
save("speaker_win_jingle", cat(*[glide(f, f, .13, bell=True) for f in (523, 659, 784, 1047)], glide(1047, 1047, .35, bell=True)))
save("speaker_tap_boop", glide(520, 760, .07, .0))
# ---- what the passive buzzer does today (square wave, 25 % duty, same events) ----
save("buzzer_tap", square(1200, .06))
save("buzzer_wake", cat(square(880, .09), square(1320, .12)))
save("buzzer_message", cat(square(784, .09), square(988, .09), square(1319, .16)))
save("buzzer_win", cat(square(523, .1), square(659, .1), square(784, .1), square(1047, .1)))
print("wrote", len(os.listdir(OUT)), "files to", os.path.abspath(OUT))
