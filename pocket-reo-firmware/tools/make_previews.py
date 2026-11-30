#!/usr/bin/env python3
"""Builds docs/previews/ from the FIRMWARE's own rendering (host/anim_host + host/faces_host)."""
import os, sys, math, subprocess, struct
HERE = os.path.dirname(os.path.abspath(__file__)); ROOT = os.path.join(HERE, "..")
sys.path.insert(0, HERE)
from PIL import Image, ImageDraw
import reo_faces_v4 as v4
import reo_faces_v5 as r5
out = os.path.join(ROOT, "docs", "previews"); os.makedirs(os.path.join(out, "gif"), exist_ok=True)

def img_from(buf):
    img = Image.new("1", (128, 64), 0); p = img.load()
    for page in range(8):
        for x in range(128):
            b = buf[page * 128 + x]
            for bit in range(8):
                if b >> bit & 1: p[x, page * 8 + bit] = 1
    return img

raw = open("/tmp/reo_host/anim.bin", "rb").read()
names = [f["name"] for f in r5.FACES]
def frame(id, girl, i): return img_from(raw[((id * 2 + girl) * 40 + i) * 1024:((id * 2 + girl) * 40 + i + 1) * 1024])
for girl, tag in ((0, "boy"), (1, "girl")):
    cols, s, pad, lab, top = 6, 3, 18, 34, 70
    rows = math.ceil(36 / cols)
    S = Image.new("RGB", (cols * (128 * s + pad) + pad, top + rows * (64 * s + lab + pad) + pad), (24, 26, 32))
    d = ImageDraw.Draw(S)
    d.text((pad, 20), f"Pocket Reo v3.0 - all 36 faces ({'Girl' if girl else 'Boy'}) - drawn by the firmware's own face code", fill=(235, 235, 240), font=v4.font(28))
    for id in range(36):
        x, y = pad + (id % cols) * (128 * s + pad), top + (id // cols) * (64 * s + lab + pad)
        S.paste(v4.oled(frame(id, girl, 3), s), (x, y))     # frame 3: eyes open, centred
        d.text((x + 2, y + 64 * s + 6), f"{id:>2}  {names[id]}", fill=(200, 205, 215), font=v4.font(22))
    S.save(os.path.join(out, f"faces_{tag}.png"))
    for id in range(36):
        fr = [v4.oled(frame(id, girl, i), 4) for i in range(40)]
        fr[0].save(os.path.join(out, "gif", f"{id:02d}_{names[id].lower().replace('-', '_')}_{tag}.gif"),
                   save_all=True, append_images=fr[1:], duration=105, loop=0)
print("previews written to", out)
