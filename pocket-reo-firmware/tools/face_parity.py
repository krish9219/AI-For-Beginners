#!/usr/bin/env python3
"""Proves the firmware draws what the v5 preview draws.

Renders thousands of face states two ways and compares every pixel:
  A) the Python v5 reference renderer (reo_faces_v5.render)
  B) the firmware's own src/faces.h compiled for the PC against the real U8g2 C library
Run from the project root after host/build_host.sh:   python3 tools/face_parity.py
"""
import os, sys, struct, subprocess, time
sys.path.insert(0, os.path.join(os.path.dirname(os.path.abspath(__file__))))
import reo_faces_v5 as r5

LOOKS = [(0, 0), (-4, 0), (4, 0), (0, -3)]
states, meta = [], []
for fc in r5.FACES:
    i = fc["id"]
    shifts = [(0, 0)]
    if fc["anim"].get("sway"): shifts += [(2, 0), (-2, 0)]
    if fc["anim"].get("beat"): shifts += [(0, -1)]
    for girl in (0, 1):
        for f in range(fc["frames"]):
            for l in range(4):
                for b in range(3):
                    for bounce in (0, 2):
                        for sx, sy in shifts:
                            states.append(struct.pack("8B", i, girl, f, l, b, bounce & 255, sx & 255, sy & 255))
                            meta.append((fc, girl, f, l, b, bounce, (sx, sy)))
print("states to compare:", len(states))
open("/tmp/reo_host/states.bin", "wb").write(b"".join(states))
subprocess.run(["/tmp/reo_host/faces_host", "/tmp/reo_host/states.bin", "/tmp/reo_host/frames.bin"], check=True)
raw = open("/tmp/reo_host/frames.bin", "rb").read()
assert len(raw) == 1024 * len(states)

def decode(buf):
    px = set()
    for page in range(8):
        for x in range(128):
            byte = buf[page * 128 + x]
            for bit in range(8):
                if byte >> bit & 1: px.add((x, page * 8 + bit))
    return px

t0 = time.time(); bad = 0; bad_px = 0; worst = (0, None); per_face = {}
for n, (fc, girl, f, l, b, bounce, shift) in enumerate(meta):
    ref = r5.render(fc, f, "girl" if girl else "boy", LOOKS[l], b, bounce, shift)
    rp = ref.load()
    refpx = {(x, y) for y in range(64) for x in range(128) if rp[x, y]}
    fw = decode(raw[n * 1024:(n + 1) * 1024])
    d = refpx ^ fw
    if d:
        bad += 1; bad_px += len(d)
        per_face[fc["name"]] = per_face.get(fc["name"], 0) + len(d)
        if len(d) > worst[0]: worst = (len(d), (fc["name"], girl, f, l, b, bounce, shift))
    if n % 500 == 0: print(f"  {n}/{len(meta)}  {time.time()-t0:.0f}s", flush=True)
print(f"\nstates compared      : {len(meta)}")
print(f"states with a diff   : {bad}")
print(f"differing pixels     : {bad_px}  (of {len(meta)*128*64:,} total)")
if bad: print("worst state          :", worst, "\nper face:", per_face)
sys.exit(1 if bad else 0)
