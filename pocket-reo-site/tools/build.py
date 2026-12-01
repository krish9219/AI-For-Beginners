#!/usr/bin/env python3
"""Builds the single-file website.

  src/index.html (page markup with {{...}} slots) + style.css + site.js + reo3d.js + partials
  + faces.json + img/*.webp + clips/*.mp4 + Reo One screenshots  ->  index.html  (complete page, host it anywhere)
                                                                      preview.html (same content without <html>/<head>)
  python3 tools/build.py
Re-render the video clips first if the 3D model changed:  node tools/render_clips.js   (see README.md)
"""
import base64, io, json, os
from PIL import Image
HERE = os.path.dirname(os.path.abspath(__file__)); ROOT = os.path.join(HERE, ".."); SRC = os.path.join(ROOT, "src")
SHOTS = os.path.join(ROOT, "..", "reo-one-app", "app", "build", "shots")
PICK = [("Home", "01_home.png"), ("Chat", "03c_chat_reply.png"), ("Faces", "04_faces.png"), ("Find my Reo", "20_find.png"),
        ("Power", "10_power.png"), ("हिन्दी", "lang_hi_01_home.png")]
CLIPS = ["hello", "pat", "pair", "message", "find", "colours"]

read = lambda *p: open(os.path.join(SRC, *p), encoding="utf-8").read()
b64 = lambda path: base64.b64encode(open(path, "rb").read()).decode()

def shots():
    res = []
    for label, f in PICK:
        p = os.path.join(SHOTS, f)
        if not os.path.exists(p): print("  missing screenshot", f); continue
        im = Image.open(p).convert("RGB"); w = 400; im = im.resize((w, int(im.height * w / im.width)), Image.LANCZOS)
        buf = io.BytesIO(); im.save(buf, "WEBP", quality=78, method=6)
        res.append({"label": label, "src": "data:image/webp;base64," + base64.b64encode(buf.getvalue()).decode()})
    return res

def mini_reo():
    """The flat Reo used for small icons (loader, mini Reos): the app icon's geometry with the colours as CSS variables."""
    import re
    xml = open(os.path.join(ROOT, "..", "reo-one-app", "app", "src", "main", "res", "drawable", "ic_pet.xml"), encoding="utf-8").read()
    fills = {"#1E1E22": "#1e1e22", "#EBBABD": "var(--b)", "#F2E1C9": "var(--e)", "#DA6B6D": "var(--k)"}
    paths, screen = [], None
    for m in re.finditer(r'<path android:fillColor="(#[0-9A-F]+)" android:pathData="([^"]+)"', xml):
        col, d = m.group(1), m.group(2)
        if col == "#050507" and screen is None:
            xy = [tuple(map(float, m2)) for m2 in re.findall(r"(-?[\d.]+),(-?[\d.]+)", d)]
            xs, ys = [p[0] for p in xy], [p[1] for p in xy]
            screen = (min(xs), min(ys), max(xs) - min(xs), max(ys) - min(ys)); paths.append(f'<path fill="#040506" d="{d}"/>'); continue
        if col in fills and (screen is None or col == "#DA6B6D"): paths.append(f'<path fill="{fills[col]}" d="{d}"/>')
    x0, x1, y0, y1 = 29.0, 79.0, 22.0, 84.0
    sx, sy, sw, sh = screen; pct = lambda v, a, n: f"{(v - a) / n * 100:.2f}%"
    svg = f'<svg viewBox="{x0} {y0} {x1 - x0} {y1 - y0}" aria-hidden="true">{"".join(paths)}</svg>'
    iw = sw * 22 / 24; ih = iw / 2                      # the 128 x 64 OLED, 1 mm inside the 24 x 13 mm window
    return {"svg": svg, "screen": [pct(sx + (sw - iw) / 2, x0, x1 - x0), pct(sy + (sh - ih) / 2, y0, y1 - y0), pct(sx + (sw + iw) / 2, x0, x1 - x0), pct(sy + (sh + ih) / 2, y0, y1 - y0)]}

faces = json.loads(read("faces.json"))
data = {
    "faces": faces["faces"], "frames": faces["frames"],
    "img": {n[:-5]: "data:image/webp;base64," + b64(os.path.join(SRC, "img", n)) for n in sorted(os.listdir(os.path.join(SRC, "img"))) if n.endswith(".webp")},
    "clips": [{"id": c, "src": "data:video/mp4;base64," + b64(os.path.join(SRC, "clips", c + ".mp4"))} for c in CLIPS if os.path.exists(os.path.join(SRC, "clips", c + ".mp4"))],
    "shots": shots(),
    "mini": mini_reo(),
    "seller": {},          # fill in business name, address, email, phone, GSTIN, grievance officer, orderUrl, appUrl here or in site.js
}
js = lambda s: s.replace("</script", "<\\/script")
html = read("index.html")
for k, v in {"STYLE": read("style.css"), "MANUAL": read("partials", "manual.html"), "FAQ": read("partials", "faq.html"),
             "POLICIES": read("partials", "policies.html"), "DIMENSIONS": open(os.path.join(ROOT, "docs", "reo-dimensions.svg"), encoding="utf-8").read(), "REO3D": js(read("reo_spec.js") + "\n" + read("reo3d.js")), "SITE": js(read("site.js")),
             "DATA": js(json.dumps(data, ensure_ascii=False, separators=(",", ":")))}.items():
    assert "{{" + k + "}}" in html, k
    html = html.replace("{{" + k + "}}", v)

head, body = html.split("</style>", 1)
full = ('<!doctype html>\n<html lang="en">\n<head>\n<meta charset="utf-8">\n'
        '<meta name="viewport" content="width=device-width, initial-scale=1, viewport-fit=cover">\n<meta name="theme-color" content="#D5566C">\n'
        + head + "</style>\n</head>\n<body>\n" + body + "\n</body>\n</html>\n")
open(os.path.join(ROOT, "index.html"), "w", encoding="utf-8").write(full)
open(os.path.join(ROOT, "preview.html"), "w", encoding="utf-8").write(html)
print(f"index.html {len(full.encode()) // 1024} KB: {len(data['faces'])} faces, {len(data['img'])} photos, {len(data['clips'])} clips, {len(data['shots'])} app screens")
