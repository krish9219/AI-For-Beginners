#!/usr/bin/env python3
"""Export the v5 Pocket Reo faces as a sprite atlas for the firmware.

Every eye / mouth / nose / mark / accessory state is rendered with the SAME v5
renderer that produced the preview sheets, cropped to its bounding box and stored
as an XBM bitmap. The firmware only has to place sprites with U8g2's drawXBM, so
what the OLED shows is the v5 artwork, pixel for pixel.

Writes  ../src/faces_data.h   (generated - do not edit by hand)
Run:    python3 export_faces.py
"""
import os, sys
from PIL import Image

HERE = os.path.dirname(os.path.abspath(__file__))
sys.path.insert(0, HERE)
import reo_faces_v5 as r5
from reo_faces_v4 import Cv, finish, blank, stroke, bow

W, H = 128, 64
LX, RX, EY = r5.LX, r5.RX, r5.EY
LOOKS = [(0, 0), (-4, 0), (4, 0), (0, -3)]     # look index 0..3 (see Faces::lookIndex)
NF = 3                                          # frame slots per part

# ---------------------------------------------------------------- sprite store
bits = bytearray()
sprites = []            # (x, y, w, h, off)
sprite_key = {}
NONE = 0xFFFF


def add(img):
    """img: PIL image (any mode) the size of the screen. Returns sprite index or NONE."""
    im = img.convert("L").point(lambda v: 255 if v else 0)
    box = im.getbbox()
    if box is None:
        return NONE
    crop = im.crop(box)
    w, h = crop.size
    stride = (w + 7) // 8
    data = bytearray(stride * h)
    px = crop.load()
    for y in range(h):
        for x in range(w):
            if px[x, y]:
                data[y * stride + x // 8] |= 1 << (x % 8)
    key = (box[0], box[1], w, h, bytes(data))
    if key not in sprite_key:
        off = len(bits)
        bits.extend(data)
        sprites.append((box[0], box[1], w, h, off))
        sprite_key[key] = len(sprites) - 1
    return sprite_key[key]


def render_with(fn):
    cv = Cv()
    fn(cv)
    return finish(cv)


# ---------------------------------------------------------------- eyes
def render_eye(kind, side, opts, f, look, blink, lash=False):
    if kind == "shades":
        img = Image.new("1", (W, H), 0)
        if side == "L":
            r5.pixel_shades(img, f, 18)
        return img
    cx, s = (LX, -1) if side == "L" else (RX, 1)
    st = dict(f=f, look=look, blink=blink)

    def fn(cv):
        r5.eye(cv, kind, cx, EY, s, st, dict(opts))
        if lash:   # lashes share the eye's sprite so touching edges round together
            r5.lashes(cv, kind, cx, EY, s, dict(opts), blink)
    return render_with(fn)


eye_vars = {}           # (kind, side, opts) -> id
eye_var_list = []       # dicts


def eye_var(kind, side, opts, lash=False):
    key = (kind, side, tuple(sorted(opts.items())), lash)
    if key in eye_vars:
        return eye_vars[key]
    grid = [[[add(render_eye(kind, side, opts, f, LOOKS[l], b, lash)) for f in range(NF)]
             for l in range(len(LOOKS))] for b in range(3)]
    nb = 1 if all(grid[b][l][f] == grid[0][l][f] for b in range(3) for l in range(4) for f in range(NF)) else 3
    nl = 1 if all(grid[b][l][f] == grid[b][0][f] for b in range(nb) for l in range(4) for f in range(NF)) else 4
    nf = 1 if all(grid[b][l][f] == grid[b][l][0] for b in range(nb) for l in range(nl) for f in range(NF)) else 3
    flat = [grid[b][l][f] for b in range(nb) for l in range(nl) for f in range(nf)]
    eye_vars[key] = len(eye_var_list)
    eye_var_list.append(dict(nb=nb, nl=nl, nf=nf, idx=flat, name=f"{kind}/{side}/{dict(opts)}{'/lash' if lash else ''}"))
    return eye_vars[key]


# ---------------------------------------------------------------- the 36 faces
faces = r5.FACES
mouth_kinds = sorted({m for f in faces for m in f["mouth"]})
mark_kinds = sorted({m for f in faces for m in f["marks"]})
acc_kinds = sorted({a for f in faces for a in f["acc"]})
FLIP_ON_GIRL = ("z", "thought", "question", "hearts", "sweat")

face_rows = []
for fc in faces:
    (el, er), (ol, orr) = fc["eyes"], fc["eo"]
    vl, vr = eye_var(el, "L", ol), eye_var(er, "R", orr)
    glasses, monocle = "glasses" in fc["acc"], "monocle" in fc["acc"]
    vlg = eye_var(el, "L", ol, lash=not glasses)
    vrg = eye_var(er, "R", orr, lash=not glasses and not monocle)
    flags = 0
    if fc["anim"].get("blinky"): flags |= 1
    if fc["anim"].get("sway"): flags |= 2
    if fc["anim"].get("beat"): flags |= 4
    if el == "shades": flags |= 8
    if "glasses" in fc["acc"]: flags |= 16
    if "monocle" in fc["acc"]: flags |= 32
    mk = mark_kinds.index(fc["marks"][0]) if fc["marks"] else 255
    if fc["marks"] and fc["marks"][0] in FLIP_ON_GIRL: flags |= 64
    ac = acc_kinds.index(fc["acc"][0]) if fc["acc"] else 255
    face_rows.append(dict(name=fc["name"], vl=vl, vr=vr, vlg=vlg, vrg=vrg,
                          mark=mk, acc=ac, frames=fc["frames"], flags=flags))

mark_idx = [[[add(render_with(lambda cv, k=k, f=f, fl=fl: r5.mark(cv, k, f, EY, fl))) for fl in (False, True)]
             for f in range(NF)] for k in mark_kinds]


def acc_image(k, f, ey):
    return render_with(lambda cv: r5.accessory(cv, k, f, ey))


acc_moves = []          # does the accessory ride with the eyes when they hop?
for k in acc_kinds:
    moved = True
    for f in range(NF):
        a, b = acc_image(k, f, EY), acc_image(k, f, EY - 2)
        shifted = Image.new("1", (W, H), 0)
        shifted.paste(a, (0, -2))
        if shifted.tobytes() != b.tobytes():
            moved = False
    acc_moves.append(1 if moved else 0)
acc_idx = [[add(acc_image(k, f, EY)) if acc_moves[n] else NONE for f in range(NF)] for n, k in enumerate(acc_kinds)]


def lower_face(fc, f, girl):
    """nose + mouth + any fixed accessory in ONE sprite (so touching parts round together)."""
    def fn(cv):
        r5.nose(cv, 37.4 if fc["eyes"][0] == "shades" else 36.0)
        r5.mouth(cv, fc["mouth"][f % len(fc["mouth"])], girl)
        for a in fc["acc"]:
            if not acc_moves[acc_kinds.index(a)]:
                r5.accessory(cv, a, f, EY)
    return add(render_with(fn))


lower_idx = [[[lower_face(fc, f, g) for g in (False, True)] for f in range(NF)] for fc in faces]


def girl_bow():
    L = blank(); bow(L, 115, 7, 14)
    cv = Cv(); cv.add(L); return finish(cv)


def boy_extras():
    L = blank()
    bow(L, 64, 58.4, 14)
    stroke(L, [(13.5, 8.6), (15, 5.2), (18.5, 2.6)], 2.1)
    stroke(L, [(19.5, 8.6), (21, 5.4), (24.5, 2.8)], 2.1)
    cv = Cv(); cv.add(L); return finish(cv)


girl_bow_idx, boy_extras_idx = add(girl_bow()), add(boy_extras())

# ---------------------------------------------------------------- write the header
eye_idx_flat, eye_base = [], []
for v in eye_var_list:
    eye_base.append(len(eye_idx_flat))
    eye_idx_flat.extend(v["idx"])


def arr(vals, per=14):
    out, line = [], []
    for i, v in enumerate(vals):
        line.append(str(v))
        if len(line) == per:
            out.append(",".join(line)); line = []
    if line: out.append(",".join(line))
    return ",\n    ".join(out)


def cname(s):
    return "".join(c if c.isalnum() else "_" for c in s)


lines = []
A = lines.append
A("// GENERATED by tools/export_faces.py from the v5 face renderer - do not edit by hand.")
A("#pragma once")
A("#include <stdint.h>")
A("namespace FaceData {")
A("constexpr uint16_t NONE = 0xFFFF;")
A("constexpr uint8_t NOID = 255;")
A("struct Spr { uint8_t x, y, w, h; uint32_t off; };")
A("struct EyeVar { uint8_t nb, nl, nf; uint16_t base; };")
A("struct Face { const char *name; uint8_t eyeL, eyeR, eyeLg, eyeRg, mark, acc, frames, flags; };")
A(f"// flags: 1 blinky, 2 sway, 4 beat, 8 shades, 16 glasses, 32 monocle, 64 marks flip on Girl")
A(f"constexpr uint8_t FACE_COUNT = {len(faces)};")
A(f"constexpr uint16_t SPRITE_COUNT = {len(sprites)};")
A("static const uint8_t bits[] = {\n    " + arr(list(bits), 20) + "\n};")
A("static const Spr spr[] = {\n    " + ",\n    ".join("{%d,%d,%d,%d,%d}" % s for s in sprites) + "\n};")
A("static const EyeVar eyevar[] = {\n    " + ",\n    ".join(
    "{%d,%d,%d,%d}  /* %s */" % (v["nb"], v["nl"], v["nf"], eye_base[i], v["name"].replace("*/", ""))
    for i, v in enumerate(eye_var_list)) + "\n};")
A("static const uint16_t eyeidx[] = {\n    " + arr(eye_idx_flat) + "\n};")
A(f"static const uint16_t lowerIdx[FACE_COUNT][{NF}][2] = {{\n    " + ",\n    ".join(
    "{" + ",".join("{%d,%d}" % tuple(g) for g in fr) + "}" for fr in lower_idx) + "\n};")
A(f"static const uint16_t markIdx[{len(mark_kinds)}][{NF}][2] = {{\n    " + ",\n    ".join(
    "{" + ",".join("{%d,%d}" % tuple(fl) for fl in fr) + "}" for fr in mark_idx) + "\n};")
A("// mark kinds: " + ", ".join(f"{i}={k}" for i, k in enumerate(mark_kinds)))
A(f"static const uint16_t accIdx[{len(acc_kinds)}][{NF}] = {{\n    " + ",\n    ".join(
    "{" + ",".join(str(x) for x in a) + "}" for a in acc_idx) + "\n};")
A(f"static const uint8_t accMoves[{len(acc_kinds)}] = {{" + ",".join(str(x) for x in acc_moves) + "};")
A("// accessory kinds: " + ", ".join(f"{i}={k}" for i, k in enumerate(acc_kinds)))
A("constexpr uint16_t girlBow = %d, boyExtras = %d;" % (girl_bow_idx, boy_extras_idx))
A("static const Face faces[FACE_COUNT] = {\n    " + ",\n    ".join(
    '{"%s",%d,%d,%d,%d,%d,%d,%d,%d}' % (f["name"], f["vl"], f["vr"], f["vlg"], f["vrg"],
                                         f["mark"], f["acc"], f["frames"], f["flags"]) for f in face_rows) + "\n};")
A("}  // namespace FaceData")

out = os.path.join(HERE, "..", "src", "faces_data.h")
open(out, "w").write("\n".join(lines) + "\n")
print(f"sprites: {len(sprites)}, bitmap bytes: {len(bits)}, eye variants: {len(eye_var_list)}, "
      f"mouth kinds {len(mouth_kinds)}, marks {len(mark_kinds)}, accessories {len(acc_kinds)}")
print("eye index entries:", len(eye_idx_flat), "-> header", os.path.getsize(out), "bytes")
