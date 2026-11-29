"""Pocket Reo v5 faces - matched to the reference product photo.

Reference style (read from the photo's five screens):
  * Eyes = SOLID WHITE ovals with SMALL black pupils that look toward the
    middle (slightly cross-eyed = cute). No outlines, no big black pupils.
  * Nose = chunky white rounded blob between the eyes.
  * Mouth = small cat "w" tucked right under the nose (or smile / open mouth).
  * Everything bold, solid and clustered in the middle of the screen.
  * Sunglasses = pixel-art shades with a checkered pixel shine.

Built with the same pipeline as v4 (smooth shapes drawn at 8x, snapped to
the 128x64 grid). Run:  python3 reo_faces_v5.py
"""
import math, os, sys
from PIL import Image, ImageDraw, ImageChops, ImageFilter, ImageFont

HERE = os.path.dirname(os.path.abspath(__file__))
sys.path.insert(0, os.path.join(HERE, "..", "v4"))
import reo_faces_v4 as v4
from reo_faces_v4 import (W, H, P, blank, ell, rect, rrect, poly, stroke, arc, Cv, finish,
                          heart, star5, sparkle, drop, zee, bow, oled, font)

LX, RX, EY = 37, 91, 28
EW, EH = 30, 32

# ------------------------------------------------------------------ eyes
WHITE = {"open", "wide", "scared", "hungry", "teary", "sad", "angry", "determined",
         "flat", "bored", "up", "aside", "proud", "shy", "big"}
LIDS = {"sad": (0.04, 0.42), "teary_sad": (0.04, 0.42), "angry": (0.42, 0.04),
        "determined": (0.30, 0.10), "flat": (0.46, 0.46), "bored": (0.50, 0.50), "shy": (0.10, 0.34)}
BROW_TILT = {"sad", "angry", "determined", "shy"}


def esize(kind, o):
    if kind in ("wide", "scared"):
        return o.get("w", 31), o.get("h", 34)
    return o.get("w", EW), o.get("h", EH)


def eye(cv, kind, cx, cy, s, st, o):
    f, (lx, ly), blink = st["f"], st["look"], st["blink"]
    inward = -s
    L = blank()
    if kind in WHITE:
        w, h = esize(kind, o)
        if blink == 2:
            stroke(L, arc(cx, cy, 12, 6, 15, 165), 3.8)
            cv.add(L)
            return
        sq = 0.4 if blink == 1 else 1.0
        S = blank()
        ell(S, cx, cy + (1 - sq) * h * 0.2, w, h * sq)
        top = cy - h / 2
        lid = "sad" if kind == "teary" and o.get("sad") else kind
        if lid in LIDS:
            fi, fo = LIDS[lid]
            yi, yo = top + h * fi, top + h * fo
            xo, xi = cx + s * (w / 2 + 2), cx - s * (w / 2 + 2)
            poly(S, [(xi, top - 5), (xo, top - 5), (xo, yo), (xi, yi)], 0)
            if lid in BROW_TILT and blink == 0:
                pts = [(xi + (xo - xi) * t, yi + (yo - yi) * t - 5.2) for t in (0.12, 0.78)]
                stroke(L, pts, 2.8)
        if kind in ("flat", "bored") and blink == 0:   # heavy eyelid bar, wider than the eye
            yl = top + h * LIDS[kind][0] + 0.4
            stroke(L, [(cx - w / 2 - 1.5, yl), (cx + w / 2 + 1.5, yl)], 3.0)
        if kind == "proud":
            ell(S, cx, cy + h * 0.72, w * 1.5, h * 0.55, 0)
        # pupils: small, looking toward the middle
        pw, ph, pin, pdy, glint = 10, 13, 2.5, 2, 3.2
        if kind == "wide":
            pw, ph, pin, pdy, glint = 8, 9.5, 1, 0, 2.6
        elif kind == "scared":
            pw, ph, pin, pdy, glint = 6, 7, 0, 0, 0
            lx += 1.2 if f % 2 else -1.2
        elif kind in ("hungry", "teary", "big"):
            pw, ph, pin, pdy, glint = 14, 16, 1.5, 2, 4.4
        fixed = {"up": (3, -5.5), "aside": (5, 1), "bored": (4, 3), "proud": (0, -5),
                 "shy": (inward * 3, 4.5), "flat": (inward * 1.5, 3)}
        if kind in ("flat", "bored"):
            pw, ph, pdy, glint = 9, 10, 4, 2.8
        if kind in fixed:
            lx, ly = fixed[kind]
            pin = 0 if kind in ("up", "aside", "bored") else pin
        px, py = cx + inward * pin + lx, cy + pdy + ly
        E = S.copy()
        ell(E, px, py, pw, ph, 0)
        if glint:
            ell(E, px - pw * 0.22, py - ph * 0.24, glint, glint)
        if kind in ("hungry", "teary", "big"):
            ell(E, px + pw * 0.25, py + ph * 0.26, glint * 0.55, glint * 0.55)
        cv.add(ImageChops.multiply(E, S))
        if kind in ("wide", "scared") and blink == 0:
            if kind == "wide":
                stroke(L, arc(cx, top - 1.5, w * 0.36, 4, 205, 335, 24), 2.6)
            else:
                xo, xi = cx + s * 12, cx - s * 10
                stroke(L, [(xi, top - 6.5), (xo, top - 2)], 2.6)
        if o.get("raise") and blink == 0:
            stroke(L, arc(cx, top - 2.5, w * 0.34, 3.5, 205, 335, 24), 2.6)
        cv.add(L)
        return
    if kind == "happy":                       # bold white crescent  (mint photo, left eye)
        C = blank()
        ell(C, cx, cy + 3, 28, 24)
        ell(C, cx, cy + 11.5, 31, 22, 0)
        cv.add(C)
    elif kind == "wink":                      # chevron pointing to the middle  (> <)
        d = inward
        stroke(L, [(cx - d * 8, cy - 8), (cx + d * 6, cy - 0.5), (cx - d * 8, cy + 7)], 3.8)
    elif kind == "closed":
        stroke(L, arc(cx, cy, 12, 6, 15, 165), 3.8)
    elif kind == "flatline":
        stroke(L, [(cx - 10, cy + 2), (cx + 10, cy + 2)], 3.8)
    elif kind == "heart":
        heart(L, cx, cy + 1, 33 if f % 2 == 0 else 29, shine=False)
    elif kind == "star":
        star5(L, cx, cy + 1, 16.5 if f % 2 == 0 else 14)
    elif kind == "sparkle":
        sparkle(L, cx, cy, 18 if f % 2 == 0 else 15)
    elif kind == "spiral":
        rot, pts = f * 1.3, []
        for i in range(130):
            t = i / 129
            a = rot + t * 2.4 * 2 * math.pi
            r = 1.2 + 12.5 * t
            pts.append((cx + s * r * math.cos(a), cy + r * math.sin(a)))
        stroke(L, pts, 2.6)
    elif kind == "patch":
        D = blank()
        ell(D, cx, cy, 31, 31)
        cv.addd(D)
        ell(L, cx, cy, 32.5, 32.5)
        ell(L, cx, cy, 28.5, 28.5, 0)
        stroke(L, [(cx - s * 12, cy - 10), (cx - s * 31, cy - 22)], 2.2)
        stroke(L, [(cx + s * 14, cy - 6), (cx + s * 29, cy - 13)], 2.2)
    cv.add(L)


def pixel_shades(img, f, top=18):
    """Pixel-art 'deal with it' shades with a checkered shine (grey photo)."""
    px = img.load()
    for x in range(16, 112):
        for y in range(top, top + 3):
            px[x, y] = 1
    for x0 in (22, 74):
        rows = [(0, 32)] * 9 + [(1, 31), (2, 30), (4, 28), (7, 25)]
        for j, (a, b) in enumerate(rows):
            for x in range(x0 + a, x0 + b + 1):
                px[x, top + 3 + j] = 1
        shift = (f % 2) * 6
        for j in range(len(rows)):
            y = top + 3 + j
            for x in range(x0, x0 + 33):
                u = (x - x0) + j - shift
                if (5 <= u <= 12 or 16 <= u <= 18) and (x + y) % 2 == 0 and px[x, y]:
                    px[x, y] = 0


# ------------------------------------------------------------------ nose & mouth
def nose(cv, y=36.0):
    L = blank()
    ell(L, 64, y, 11, 6.6)
    poly(L, [(59, y + 0.6), (69, y + 0.6), (64, y + 4.6)])
    stroke(L, [(59.6, y + 0.8), (64, y + 4.2), (68.4, y + 0.8)], 1.8)
    cv.add(L)


def mouth(cv, k, girl):
    L, D = blank(), blank()
    lw = 3.0 if girl else 2.2
    y0 = 42.4
    if k in ("w", "w_up"):
        y = y0 if k == "w" else y0 - 0.8
        stroke(L, arc(60.5, y, 3.5, 3.3, 5, 175), lw)
        stroke(L, arc(67.5, y, 3.5, 3.3, 5, 175), lw)
    elif k == "smile":
        stroke(L, arc(64, y0 - 0.6, 6.8, 4.4, 15, 165), lw)
    elif k == "small":
        stroke(L, arc(64, y0, 4.4, 3.2, 15, 165), lw)
    elif k == "small_low":
        stroke(L, arc(64, 48.6, 3.8, 2.4, 15, 165), lw)
    elif k == "chew":
        stroke(L, arc(64, y0 + 1.2, 5.4, 2.2, 10, 170), lw)
    elif k in ("grin", "grin_big", "talk", "open"):
        rx, ry = {"grin": (7.5, 7.4), "grin_big": (8.5, 9), "talk": (5.6, 6.4), "open": (7, 7.2)}[k]
        top = y0 + 0.4
        poly(L, arc(64, top, rx, ry, 0, 180))
        rxi, ryi = rx - 2.1, ry - 3.9
        poly(L, arc(64, top + 2.0, rxi, ryi, 0, 180), 0)
        if k in ("grin_big", "open"):
            ell(D, 64, top + 2.0 + ryi - 0.9, rxi * 1.5, 3.0)
    elif k == "o":
        ell(L, 64, 46.2, 8, 9)
        ell(L, 64, 46.2, 3.8, 4.8, 0)
    elif k == "o_small":
        ell(L, 64, 45.4, 6.4, 6.4)
        ell(L, 64, 45.4, 2.4, 2.4, 0)
    elif k == "o_tiny":
        ell(L, 64, 45.4, 4.6, 4.6)
    elif k in ("yawn", "yawn_mid"):
        w, h, cy = (11, 12.5, 47.4) if k == "yawn" else (9.4, 9.8, 46.4)
        ell(L, 64, cy, w, h)
        ell(L, 64, cy, w - 4.2, h - 4.2, 0)
        ell(D, 64, cy + h / 2 - 3.2, w - 4.6, 3)
    elif k == "frown":
        stroke(L, arc(64, 48.6, 5.8, 4.2, 200, 340), lw)
    elif k == "flat":
        stroke(L, [(59.5, 44.6), (68.5, 44.6)], lw)
    elif k == "smirk":
        stroke(L, [(58.6, 45.2), (62.4, 45.8), (66, 45.3), (69, 43.9), (70.8, 42)], lw)
    elif k == "cigar_mouth":
        stroke(L, [(58.4, 43.4), (61, 45.2), (66, 45.4)], lw)
    elif k == "wobble":
        stroke(L, [(57.5 + i * 0.54, 45 + 1.3 * math.sin(i * 0.54 / 13 * 3 * math.pi)) for i in range(25)], lw)
    elif k == "zigzag":
        stroke(L, [(57, 46.4), (60.5, 43.6), (64, 46.4), (67.5, 43.6), (71, 46.4)], lw)
    elif k == "zigzag_small":
        stroke(L, [(58.6, 46), (61.3, 43.8), (64, 46), (66.7, 43.8), (69.4, 46)], lw * 0.95)
    elif k == "tongue":
        U, I = blank(), blank()
        ell(U, 66.4, 49.4, 7.4, 7.4)
        rect(U, 62.7, 45.4, 70.1, 49.4)
        ell(I, 66.4, 49.4, 3.8, 3.8)
        rect(I, 64.5, 45.4, 68.3, 49.4)
        L.paste(ImageChops.subtract(U, I))
        D.paste(I)
        stroke(L, arc(64, y0 - 0.8, 6.6, 3.8, 15, 165), lw)
    cv.add(L)
    cv.addd(D)


# ------------------------------------------------------------------ marks & accessories
def mark(cv, k, f, ey, flip):
    if k == "sparkles":
        L = blank()
        big = f % 2 == 0
        for x, y in ((11, 22), (117, 22)):
            sparkle(L, x, y, 6 if big else 4.5)
        for x, y in ((7, 38), (121, 38)):
            sparkle(L, x, y, 3 if big else 4)
        cv.add(L)
        return
    if k == "yawn_tear":
        L = blank()
        drop(L, 110, 37 + f % 2, 5.4)
        cv.add(L)
        return
    v4.mark(cv, k, f, ey, flip)


def accessory(cv, k, f, ey):
    L, D = blank(), blank()
    if k == "glasses":
        for cx in (LX, RX):
            ell(L, cx, ey, 37, 39)
            ell(L, cx, ey, 33.2, 35.2, 0)
        stroke(L, arc(64, ey - 2, 9.2, 4, 205, 335, 20), 2.2)
        stroke(L, [(LX - 18.5, ey - 4), (LX - 23, ey - 8)], 2.2)
        stroke(L, [(RX + 18.5, ey - 4), (RX + 23, ey - 8)], 2.2)
    elif k == "monocle":
        ell(L, RX, ey, 39, 41)
        ell(L, RX, ey, 35, 37, 0)
        for i in range(6):
            t = i / 5
            ell(L, RX + 14 + 8 * t, ey + 17 + 12 * t - 2 * math.sin(math.pi * t), 2, 2)
    elif k == "cigar":
        rrect(L, 66.5, 43.2, 82, 47.6, 1.6)
        rect(L, 69.6, 43.2, 70.4, 47.6, 0)
        rect(L, 79, 43.2, 82.4, 47.6, 0)
        rrect(D, 79, 43.2, 82.6, 47.6, 1.4)
        pts = []
        for i in range(40):
            t = i / 39
            pts.append((85 + 28 * t, 46.4 - 22 * max(0.0, t - 0.55) ** 2 + 1.4 * math.sin(t * 9 + f * 2.1)))
        stroke(L, pts[:18], 1.6)
        stroke(L, pts[22:], 1.6)
    elif k == "pipe":
        stroke(L, [(69.6, 44.6), (73.6, 46.8), (78, 47.6)], 2.2)
        rrect(L, 77, 42.6, 85.4, 52.6, 2.2)
        rect(L, 79, 42.6, 83.4, 50.8, 0)
        for i, (x, y, r) in enumerate([(90.5, 50, 1.6), (97.5, 48.5, 2.4), (106, 46, 3.2)]):
            if i <= f % 3:
                ell(L, x, y, 2 * r + 1.4, 2 * r + 1.4)
                ell(L, x, y, 2 * r - 1.4, 2 * r - 1.4, 0)
    elif k == "mustache":
        for s in (-1, 1):
            up, lo = [], []
            for i in range(30):
                t = i / 29
                x = 64 + s * (0.6 + 10.2 * t)
                yc = 42.6 + 2.4 * math.sin(math.pi * t * 0.85) - 5.0 * t ** 3
                th = 4.4 * (1 - t) ** 0.6 + 1.5
                up.append((x, yc - th / 2))
                lo.append((x, yc + th / 2))
            poly(L, up + lo[::-1])
            stroke(L, arc(64 + s * 9.6, 38.9, 1.8, 1.8, 90 - s * 90, 90 - s * 300, 16), 1.6)
        poly(L, [(62.4, 46.6), (65.6, 46.6), (64, 43.8)], 0)
    cv.add(L)
    cv.addd(D)


# ------------------------------------------------------------------ gender extras
def lashes(cv, kind, cx, cy, s, o, blink):
    if kind in ("heart", "star", "sparkle", "spiral", "shades", "patch"):
        return
    m = (lambda a: a) if s < 0 else (lambda a: 180 - a)
    rays = []
    if kind in WHITE and blink >= 1:
        kind = "closed"
    if kind == "happy":
        rays = [(cx + s * 13.4, cy + 6.4, m(a)) for a in (158, 182, 206)]
    elif kind == "closed":
        rays = [(cx + s * 11.6, cy + 1.6, m(a)) for a in (150, 176, 202)]
    elif kind in ("wink", "flatline"):
        rays = [(cx + s * 9.5, cy, m(a)) for a in (160, 184, 208)]
    elif kind in LIDS:
        w, h = esize(kind, o)
        yo = cy - h / 2 + h * LIDS[kind][1]
        dx = (w / 2) * math.sqrt(max(0.0, 1 - ((yo - cy) / (h / 2)) ** 2))
        rays = [(cx + s * (dx - 0.5), yo + 0.5, m(a)) for a in (190, 214)]
    else:
        w, h = esize(kind, o)
        for a in (198, 221, 244):
            ar = math.radians(m(a))
            rays.append((cx + (w / 2) * math.cos(ar), cy + (h / 2) * math.sin(ar), m(a)))
    L = blank()
    for x, y, a in rays:
        ar = math.radians(a)
        stroke(L, [(x, y), (x + 4.4 * math.cos(ar), y + 4.4 * math.sin(ar))], 1.9)
    cv.add(L)


def gender(cv, g, face, ey, st):
    L = blank()
    if g == "girl":
        (el, er), (ol, orr) = face["eyes"], face["eo"]
        if "glasses" not in face["acc"]:
            lashes(cv, el, LX, ey, -1, ol, st["blink"])
            if "monocle" not in face["acc"]:
                lashes(cv, er, RX, ey, 1, orr, st["blink"])
        bow(L, 115, 7, 14)
    elif g == "boy":
        bow(L, 64, 58.4, 14)
        stroke(L, [(13.5, 8.6), (15, 5.2), (18.5, 2.6)], 2.1)
        stroke(L, [(19.5, 8.6), (21, 5.4), (24.5, 2.8)], 2.1)
    cv.add(L)


# ------------------------------------------------------------------ the 36 faces
def F(i, name, eyes, mouth, marks=(), acc=(), eo=({}, {}), anim=None, frames=2):
    return dict(id=i, name=name, eyes=eyes, mouth=list(mouth), marks=list(marks), acc=list(acc),
                eo=eo, anim=anim or {}, frames=max(frames, len(mouth)))


SMALL = {"w": 25, "h": 28}
FACES = [
    F(0, "Happy", ("open", "open"), ["w"]),
    F(1, "Sleepy", ("closed", "closed"), ["o_small", "o_tiny", "o_small"], ["z"], frames=3),
    F(2, "Excited", ("sparkle", "sparkle"), ["grin"], ["sparkles"]),
    F(3, "Love", ("heart", "heart"), ["smile"], ["hearts"]),
    F(4, "Worried", ("sad", "sad"), ["frown"], ["sweat"]),
    F(5, "Winking", ("happy", "wink"), ["w"]),
    F(6, "Blinking", ("open", "open"), ["flat"], anim={"blinky": 1}),
    F(7, "Talking", ("open", "open"), ["talk", "o_small", "small"]),
    F(8, "Thinking", ("up", "up"), ["smirk"], ["thought"], eo=({}, {"raise": 1}), frames=3),
    F(9, "Laughing", ("happy", "happy"), ["grin_big"], anim={"beat": 1}),
    F(10, "Crying", ("teary", "teary"), ["frown"], ["tears"], eo=({"sad": 1}, {"sad": 1}), frames=3),
    F(11, "Hungry", ("hungry", "hungry"), ["o"], ["drool"]),
    F(12, "Eating", ("open", "open"), ["chew", "w", "w_up"]),
    F(13, "Dancing", ("open", "wink"), ["grin"], anim={"sway": 1}),
    F(14, "Shy", ("shy", "shy"), ["small"], ["blush"]),
    F(15, "Angry", ("angry", "angry"), ["zigzag"]),
    F(16, "Dizzy", ("spiral", "spiral"), ["wobble"], anim={"sway": 1}, frames=3),
    F(17, "Surprised", ("wide", "wide"), ["open"]),
    F(18, "Bored", ("bored", "bored"), ["flat"]),
    F(19, "Proud", ("proud", "proud"), ["grin"]),
    F(20, "Determined", ("determined", "determined"), ["flat"]),
    F(21, "Scared", ("scared", "scared"), ["zigzag_small"], ["sweat"]),
    F(22, "Blushing", ("happy", "happy"), ["smile"], ["blush"]),
    F(23, "Blep", ("aside", "aside"), ["tongue"]),
    F(24, "Starry-eyed", ("star", "star"), ["smile"]),
    F(25, "Confused", ("open", "flatline"), ["wobble"], ["question"], eo=({"raise": 1}, {})),
    F(26, "Yawning", ("closed", "closed"), ["yawn", "yawn_mid", "yawn"], ["yawn_tear"]),
    F(27, "Celebrating", ("star", "star"), ["grin_big"], anim={"beat": 1}),
    F(28, "Miss-you", ("teary", "teary"), ["small"], ["tear_one"], eo=({"sad": 1}, {"sad": 1})),
    F(29, "Cool", ("shades", "shades"), ["small"]),
    F(30, "Glasses", ("open", "open"), ["smile"], acc=["glasses"], eo=(SMALL, SMALL)),
    F(31, "Cigar", ("flat", "flat"), ["cigar_mouth"], acc=["cigar"], frames=3),
    F(32, "Pipe", ("open", "open"), ["small"], acc=["pipe"], frames=3),
    F(33, "Monocle", ("open", "big"), ["small"], acc=["monocle"], eo=({"w": 27, "h": 30}, {})),
    F(34, "Eyepatch", ("patch", "open"), ["smirk"]),
    F(35, "Mustache", ("open", "open"), ["small_low"], acc=["mustache"]),
]


def render(face, f=0, g="none", look=(0, 0), blink=0, bounce=0, shift=(0, 0)):
    cv = Cv()
    ey = EY - bounce
    st = dict(f=f, look=look, blink=blink)
    (el, er), (ol, orr) = face["eyes"], face["eo"]
    if el != "shades":
        eye(cv, el, LX, ey, -1, st, ol)
        eye(cv, er, RX, ey, 1, st, orr)
    for a in face["acc"]:
        accessory(cv, a, f, ey)
    nose(cv, 36.0 if el != "shades" else 37.4)
    mouth(cv, face["mouth"][f % len(face["mouth"])], g == "girl")
    for m in face["marks"]:
        mark(cv, m, f, ey, g == "girl" and m in ("z", "thought", "question", "hearts", "sweat"))
    gender(cv, g, face, ey, st)
    img = finish(cv)
    if el == "shades":
        pixel_shades(img, f, 18 - bounce)
    if shift != (0, 0):
        out = Image.new("1", (W, H), 0)
        out.paste(img, shift)
        img = out
    return img


# ------------------------------------------------------------------ outputs
def slug(face):
    return f"{face['id']:02d}_{face['name'].lower().replace('-', '_')}"


def sheet(g, path, s=3, cols=6):
    tw, th, pad, lab, top = W * s, H * s, 18, 34, 70
    rows = math.ceil(len(FACES) / cols)
    S = Image.new("RGB", (cols * (tw + pad) + pad, top + rows * (th + lab + pad) + pad), (24, 26, 32))
    d = ImageDraw.Draw(S)
    lbl = {"none": "no gender extras", "girl": "Gender: Girl", "boy": "Gender: Boy"}[g]
    d.text((pad, 20), f"Pocket Reo v5 faces (photo style)  -  128x64 OLED  -  {lbl}", fill=(235, 235, 240), font=font(30))
    for i, face in enumerate(FACES):
        x, y = pad + (i % cols) * (tw + pad), top + (i // cols) * (th + lab + pad)
        S.paste(oled(render(face, 0, g), s), (x, y))
        d.text((x + 2, y + th + 6), f"{face['id']:>2}  {face['name']}", fill=(200, 205, 215), font=font(22))
    S.save(path)


def timeline(face, g="none"):
    looks = [(0, 0), (-4, 0), (0, 0), (4, 0), (0, -3), (0, 0)]
    blinks = {0: 2, 1: 1, 28: 1, 29: 2, 30: 1}
    if face["anim"].get("blinky"):
        blinks.update({10: 1, 11: 2, 12: 1, 19: 1, 20: 2, 21: 1})
    out = []
    for i in range(40):
        t = i * 105
        f = (t // 300) % face["frames"]
        look = looks[(t // 700) % len(looks)]
        bounce = 2 if 210 <= t < 700 else 0
        sx = round(2 * math.sin(t / 1000 * 2 * math.pi * 1.2)) if face["anim"].get("sway") else 0
        sy = -1 if face["anim"].get("beat") and (t // 300) % 2 else 0
        out.append(render(face, f, g, look, blinks.get(i, 0), bounce, (sx, sy)))
    return out


def mockup(path):
    S = Image.new("RGB", (5 * 430 + 40, 560), (233, 226, 214))
    sd = ImageDraw.Draw(S)
    for i, (n, col, fid) in enumerate(v4.BODIES):
        x = 20 + i * 430
        sd.ellipse([x + 70, 470, x + 370, 510], fill=(210, 202, 190))
        dev = v4.device(render(FACES[fid]), col)
        S.paste(dev, (x - 5, 20), dev)
        sd.text((x + 215, 530), f"{n}: {FACES[fid]['name']}", fill=(90, 84, 76), font=font(22), anchor="mm")
    S.save(path)


if __name__ == "__main__":
    for sub in ("png", "gif", "raw"):
        os.makedirs(os.path.join(HERE, sub), exist_ok=True)
    for face in FACES:
        img = render(face)
        img.save(os.path.join(HERE, "raw", slug(face) + ".png"))
        oled(img).save(os.path.join(HERE, "png", slug(face) + ".png"))
        fr = [oled(x) for x in timeline(face)]
        fr[0].save(os.path.join(HERE, "gif", slug(face) + ".gif"), save_all=True,
                   append_images=fr[1:], duration=105, loop=0)
    for g in ("none", "girl", "boy"):
        sheet(g, os.path.join(HERE, f"sheet_{g}.png"))
    mockup(os.path.join(HERE, "mockup.png"))
    print("done")
