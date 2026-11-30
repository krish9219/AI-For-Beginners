#!/usr/bin/env python3
"""Builds the single-file site: src/template.html + face frames + app screenshots -> index.html.

  python3 tools/build.py            (faces from ../pocket-reo-firmware/docs/previews/gif, shots from ../reo-one-app/app/build/shots)
"""
import base64, glob, gzip, io, json, os
from PIL import Image
HERE = os.path.dirname(os.path.abspath(__file__)); ROOT = os.path.join(HERE, "..")
GIF = os.path.join(ROOT, "..", "pocket-reo-firmware", "docs", "previews", "gif")
SHOTS = os.path.join(ROOT, "..", "reo-one-app", "app", "build", "shots")
PICK = [("Home", "01_home.png"), ("Chat", "03c_chat_reply.png"), ("Faces", "04_faces.png"), ("Find my Reo", "20_find.png"),
        ("Power", "10_power.png"), ("हिन्दी", "lang_hi_01_home.png")]

def faces():
    frames, index, out = [], {}, []
    for f in sorted(glob.glob(os.path.join(GIF, "*_girl.gif"))):
        b = os.path.basename(f); im = Image.open(f); seq = []
        for k in range(im.n_frames):
            im.seek(k); g = im.convert("L").load(); bits = bytearray(1024)
            for y in range(64):
                for x in range(128):
                    if g[x * 4 + 2, y * 4 + 2] > 128: bits[y * 16 + x // 8] |= 0x80 >> (x % 8)
            key = bytes(bits)
            if key not in index: index[key] = len(frames); frames.append(key)
            seq.append(index[key])
        out.append({"n": int(b[:2]), "name": b[3:-9].replace("_", " "), "seq": seq, "ms": im.info.get("duration", 100)})
    return out, base64.b64encode(gzip.compress(b"".join(frames), 9)).decode()

def shots():
    res = []
    for label, f in PICK:
        p = os.path.join(SHOTS, f)
        if not os.path.exists(p): continue
        im = Image.open(p).convert("RGB"); w = 380; im = im.resize((w, int(im.height * w / im.width)), Image.LANCZOS)
        buf = io.BytesIO(); im.save(buf, "WEBP", quality=74, method=6)
        res.append({"label": label, "src": "data:image/webp;base64," + base64.b64encode(buf.getvalue()).decode()})
    return res

fc, fr = faces()
data = {"faces": fc, "frames": fr, "shots": shots()}
html = open(os.path.join(ROOT, "src", "template.html"), encoding="utf-8").read().replace("/*DATA*/null", json.dumps(data, separators=(",", ":")))
# index.html: a complete page for your own hosting; preview.html: the same content without the document skeleton
head = ('<!doctype html>\n<html lang="en">\n<head>\n<meta charset="utf-8">\n'
        '<meta name="viewport" content="width=device-width, initial-scale=1, viewport-fit=cover">\n'
        '<meta name="theme-color" content="#d13f6e">\n')
open(os.path.join(ROOT, "index.html"), "w", encoding="utf-8").write(head + html.replace("<nav ", "</head>\n<body>\n<nav ", 1) + "\n</body>\n</html>\n")
open(os.path.join(ROOT, "preview.html"), "w", encoding="utf-8").write(html)
print("index.html", len(html) // 1024, "KB;", len(fc), "faces;", len(data["shots"]), "screenshots")
