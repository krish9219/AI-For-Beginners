"""Pocket Reo v4 faces - "bold kawaii" for a 0.96" 128x64 mono OLED.

Why this looks better than v2.9 / v3:
  * Big eyes (28x32) set low and wide, with nose + mouth clustered between
    them - the "baby face" proportions that read as cute.
  * Every shape is drawn as smooth vector art at 8x and then snapped to the
    128x64 grid (box-filter + threshold), so curves come out as clean pixel
    curves instead of jagged 1-px lines.
  * Strokes are 2-4 px, glints are big, no lone single pixels.
  * Grey tones via 50% dither (blush, tongue, eyepatch, cigar ember) - on the
    real OLED a checkerboard reads as soft half-brightness.
  * Expression comes from eye SHAPE (lids, brows, squints), not small marks.

Run:  python3 reo_faces_v4.py
Out:  png/ gif/ raw/  sheet_none|girl|boy.png  mockup.png
"""
import math, os
from PIL import Image, ImageDraw, ImageChops, ImageFilter, ImageFont

W, H, SS = 128, 64, 8
LX, RX, EY = 38, 90, 29
OUT = os.path.dirname(os.path.abspath(__file__))


# ------------------------------------------------------------------ vector helpers (screen units)
def P(v):
    return v * SS


def blank():
    return Image.new("L", (W * SS, H * SS), 0)


def ell(im, cx, cy, w, h, v=255):
    ImageDraw.Draw(im).ellipse([P(cx - w / 2), P(cy - h / 2), P(cx + w / 2) - 1, P(cy + h / 2) - 1], fill=v)


def rect(im, x0, y0, x1, y1, v=255):
    ImageDraw.Draw(im).rectangle([P(x0), P(y0), P(x1) - 1, P(y1) - 1], fill=v)


def rrect(im, x0, y0, x1, y1, r, v=255):
    ImageDraw.Draw(im).rounded_rectangle([P(x0), P(y0), P(x1) - 1, P(y1) - 1], radius=P(r), fill=v)


def poly(im, pts, v=255):
    ImageDraw.Draw(im).polygon([(P(x), P(y)) for x, y in pts], fill=v)


def stroke(im, pts, w, v=255):
    ImageDraw.Draw(im).line([(P(x), P(y)) for x, y in pts], fill=v, width=max(1, round(P(w))), joint="curve")
    for x, y in (pts[0], pts[-1]):
        ell(im, x, y, w, w, v)


def arc(cx, cy, rx, ry, a0, a1, n=48):
    out = []
    for i in range(n):
        a = math.radians(a0 + (a1 - a0) * i / (n - 1))
        out.append((cx + rx * math.cos(a), cy + ry * math.sin(a)))
    return out


class Cv:
    def __init__(self):
        self.sol, self.dit = blank(), blank()

    def add(self, L):
        self.sol = ImageChops.lighter(self.sol, L)

    def addd(self, L):
        self.dit = ImageChops.lighter(self.dit, L)


CHECK = Image.new("L", (W, H), 0)
for _y in range(H):
    for _x in range(W):
        if (_x + _y) % 2 == 0:
            CHECK.putpixel((_x, _y), 255)


def finish(cv):
    a = cv.sol.resize((W, H), Image.BOX).point(lambda v: 255 if v >= 128 else 0)
    b = cv.dit.resize((W, H), Image.BOX).point(lambda v: 255 if v >= 128 else 0)
    return ImageChops.lighter(a, ImageChops.multiply(b, CHECK)).convert("1")


# ------------------------------------------------------------------ shapes
def heart_pts(cx, cy, w):
    s, pts = w / 32, []
    for i in range(96):
        t = 2 * math.pi * i / 96
        x = 16 * math.sin(t) ** 3
        y = -(13 * math.cos(t) - 5 * math.cos(2 * t) - 2 * math.cos(3 * t) - math.cos(4 * t))
        pts.append((cx + x * s, cy + (y - 2.5) * s))
    return pts


def heart(L, cx, cy, w, shine=True):
    poly(L, heart_pts(cx, cy, w))
    if shine and w >= 14:
        k = w / 32
        stroke(L, arc(cx - 7.6 * k, cy - 5.6 * k, 4.2 * k, 4.2 * k, 190, 262, 16), max(1.6, 2.2 * k), 0)


def star5(L, cx, cy, R):
    pts = []
    for i in range(10):
        r = R if i % 2 == 0 else R * 0.5
        a = math.radians(-90 + i * 36)
        pts.append((cx + r * math.cos(a), cy + r * math.sin(a) + R * 0.1))
    poly(L, pts)
    stroke(L, pts + [pts[0]], 1.6)


def sparkle(L, cx, cy, R, p=3.0):
    pts = []
    for i in range(120):
        t = 2 * math.pi * i / 120
        c, s = math.cos(t), math.sin(t)
        pts.append((cx + R * math.copysign(abs(c) ** p, c), cy + R * math.copysign(abs(s) ** p, s)))
    poly(L, pts)


def drop(L, x, y, s, outline=False):
    def shape(im, sc, v):
        ell(im, x, y + s * 0.2, s * 0.8 * sc, s * 0.8 * sc, v)
        poly(im, [(x - s * 0.37 * sc, y + s * 0.12), (x + s * 0.37 * sc, y + s * 0.12),
                  (x, y + s * 0.2 - s * 0.75 * sc)], v)
    shape(L, 1.0, 255)
    if outline:
        I = blank()
        shape(I, (s - 3.4) / s, 255)
        I = ImageChops.offset(I, 0, int(P(0.5)))
        L.paste(ImageChops.subtract(L, I))


def zee(L, x, y, s, w=1.8):
    h = s / 2
    stroke(L, [(x - h, y - h), (x + h, y - h), (x - h, y + h), (x + h, y + h)], w)


# ------------------------------------------------------------------ eyes
OPENLIKE = {"open", "up", "aside", "proud", "shy", "bored", "sad", "sad_teary", "angry",
            "determined", "flat", "wide", "scared", "hungry"}
GAZE = {"up": (2, -3), "aside": (3, 1), "proud": (0, -3), "bored": (2, 2)}
LIDS = {"sad": (0.05, 0.40), "sad_teary": (0.05, 0.40), "angry": (0.40, 0.05),
        "determined": (0.30, 0.10), "flat": (0.36, 0.36), "bored": (0.40, 0.40), "shy": (0.05, 0.40)}
BROWS = {"sad", "sad_teary", "angry", "determined", "shy"}


def eye_size(kind, o):
    if kind in ("wide", "scared", "hungry"):
        return o.get("w", 30), o.get("h", 34)
    return o.get("w", 28), o.get("h", 32)


def closed_curve(cv, cx, cy):
    L = blank()
    stroke(L, arc(cx, cy + 1, 11.5, 6.5, 18, 162), 3.6)
    cv.add(L)


def eye(cv, kind, cx, cy, s, st, o):
    f, look, blink = st["f"], st["look"], st["blink"]
    if kind in OPENLIKE and blink == 2:
        closed_curve(cv, cx, cy)
        return
    L = blank()
    if kind in ("flat", "bored"):
        lx, ly = GAZE.get(kind, look) if kind == "bored" else (look[0], 0)
        if blink == 1:
            stroke(L, [(cx - 12, cy + 1), (cx + 12, cy + 1)], 3.4)
        else:
            stroke(L, [(cx - 12.5, cy - 1), (cx + 12.5, cy - 1)], 3.4)
            poly(L, arc(cx + lx, cy + 0.4, 6.8, 8.2, 0, 180, 32))
            ell(L, cx + lx - 2.6, cy + 2.6, 2.8, 2.8, 0)
        cv.add(L)
        return
    if kind in OPENLIKE:
        w, h = eye_size(kind, o)
        lx, ly = GAZE.get(kind, look)
        E, M = blank(), blank()
        ell(E, cx, cy, w, h)
        if kind in ("wide", "scared", "hungry"):
            pw = {"wide": 11, "scared": 8, "hungry": 19}[kind]
            ph = pw * 1.15
            if kind == "scared":
                lx += 1 if f % 2 else -1
            px, py = cx + lx, cy + 1 + ly
        else:
            pw, ph = o.get("pw", w * 0.72), o.get("ph", h * 0.75)
            px, py = cx + lx, cy + h * 0.07 + ly
        ell(E, px, py, pw, ph, 0)
        g = pw / 20
        if pw >= 14:
            ell(E, px - 4.5 * g, py - 5.6 * g, 7.6 * g, 7.6 * g)
            ell(E, px + 4.8 * g, py + 5.8 * g, 3.6 * g, 3.6 * g)
        else:
            d = max(3.2, pw * 0.4)
            ell(E, px - pw * 0.2, py - ph * 0.2, d, d)
        sq = 0.42 if blink == 1 else 1.0
        mcy = cy + (1 - sq) * h * 0.18
        S = blank()                      # eye silhouette (squashes on blink)
        ell(S, cx, mcy, w, h * sq)
        R = blank()                      # 2 px outline so the eye never merges with the screen
        ell(R, cx, mcy, w, h * sq)
        ell(R, cx, mcy, w - 3.8, h * sq - 3.8, 0)
        E = ImageChops.lighter(E, R)
        M = S.copy()
        top = cy - h / 2
        lidline = None
        if kind in LIDS:
            fi, fo = LIDS[kind]
            yi, yo = top + h * fi, top + h * fo
            xo, xi = cx + s * (w / 2 + 2), cx - s * (w / 2 + 2)
            poly(M, [(xi, top - 5), (xo, top - 5), (xo, yo), (xi, yi)], 0)
            lidline = blank()
            stroke(lidline, [(xi, yi + 1.1), (xo, yo + 1.1)], 2.4)
            lidline = ImageChops.multiply(lidline, S)
            if kind in BROWS and blink == 0:
                B = blank()
                pts = [(xi + (xo - xi) * t, yi + (yo - yi) * t - 5.6) for t in (0.14, 0.8)]
                stroke(B, pts, 3)
                cv.add(B)
        if kind == "proud":
            ell(M, cx, cy + h * 0.68, w * 1.5, h * 0.5, 0)
            C = blank()
            ell(C, cx, cy + h * 0.68, w * 1.5 + 3.6, h * 0.5 + 3.6)
            ell(C, cx, cy + h * 0.68, w * 1.5, h * 0.5, 0)
            cv.add(ImageChops.multiply(C, S))
        cv.add(ImageChops.multiply(E, M))
        if lidline is not None:
            cv.add(lidline)
        return
    if kind == "happy":
        stroke(L, arc(cx, cy + 7, 11.5, 10, 198, 342), 4.2)
    elif kind == "closed":
        stroke(L, arc(cx, cy + 1, 11.5, 6.5, 18, 162), 3.6)
    elif kind == "flatline":
        stroke(L, [(cx - 10, cy + 2), (cx + 10, cy + 2)], 3.6)
    elif kind == "heart":
        heart(L, cx, cy, 31 if f % 2 == 0 else 27)
    elif kind == "star":
        star5(L, cx, cy + 1, 15.5 if f % 2 == 0 else 13.5)
    elif kind == "sparkle":
        sparkle(L, cx, cy, 17.5 if f % 2 == 0 else 15)
    elif kind == "spiral":
        rot, pts = f * 1.3, []
        for i in range(120):
            t = i / 119
            a = rot + t * 2.3 * 2 * math.pi
            r = 1.2 + 11.5 * t
            pts.append((cx + s * r * math.cos(a), cy + r * math.sin(a)))
        stroke(L, pts, 2.6)
    elif kind == "shades" and s < 0:
        top = cy - 8
        rect(L, 14, top, 114, top + 3)
        for x0 in (20, 76):
            rect(L, x0, top, x0 + 32, top + 10)
            rect(L, x0 + 2, top + 10, x0 + 30, top + 12)
            rect(L, x0 + 5, top + 12, x0 + 27, top + 14)
            rect(L, x0 + 10, top + 14, x0 + 22, top + 15)
            gx = x0 + 6 + (f % 2) * 9
            poly(L, [(gx, top + 12), (gx + 3.2, top + 12), (gx + 10, top + 4), (gx + 6.8, top + 4)], 0)
            poly(L, [(gx + 6, top + 12), (gx + 7.6, top + 12), (gx + 14.4, top + 4), (gx + 12.8, top + 4)], 0)
    elif kind == "patch":
        D = blank()
        ell(D, cx, cy, 29, 29)
        cv.addd(D)
        ell(L, cx, cy, 30.5, 30.5)
        ell(L, cx, cy, 26.5, 26.5, 0)
        stroke(L, [(cx - s * 11, cy - 10), (cx - s * 30, cy - 22)], 2.2)
        stroke(L, [(cx + s * 13.5, cy - 6), (cx + s * 28, cy - 13)], 2.2)
    cv.add(L)


# ------------------------------------------------------------------ nose & mouths
NOSE = ["######", ".####.", "..##.."]


def mouth(cv, k, girl):
    L, D = blank(), blank()
    lw = 2.9 if girl else 2.0
    if k in ("w", "w_up"):
        y = 44.6 if k == "w" else 43.8
        stroke(L, arc(61, y, 3, 3, 5, 175), lw)
        stroke(L, arc(67, y, 3, 3, 5, 175), lw)
    elif k == "smile":
        stroke(L, arc(64, 43.2, 6, 4.2, 15, 165), lw)
    elif k == "small":
        stroke(L, arc(64, 43.8, 4.2, 3, 15, 165), lw)
    elif k == "small_low":
        stroke(L, arc(64, 49.0, 3.8, 2.4, 15, 165), lw)
    elif k == "chew":
        stroke(L, arc(64, 45, 5, 2, 10, 170), lw)
    elif k in ("grin", "grin_big", "talk"):
        rx, ry, top = {"grin": (7, 7, 43.6), "grin_big": (8, 8.6, 43.4), "talk": (5.5, 6.4, 43.8)}[k]
        poly(L, arc(64, top, rx, ry, 0, 180))
        rxi, ryi = rx - 2.1, ry - 3.9
        poly(L, arc(64, top + 1.9, rxi, ryi, 0, 180), 0)
        if k == "grin_big":
            ell(D, 64, top + 1.9 + ryi - 1.0, rxi * 1.5, 3.0)
    elif k == "o":
        ell(L, 64, 47, 7.4, 8.4)
        ell(L, 64, 47, 3.4, 4.4, 0)
    elif k == "o_small":
        ell(L, 64, 46.5, 6.2, 6.2)
        ell(L, 64, 46.5, 2.4, 2.4, 0)
    elif k == "o_tiny":
        ell(L, 64, 46.5, 4.4, 4.4)
    elif k in ("yawn", "yawn_mid"):
        w, h, cy = (10.4, 12, 48) if k == "yawn" else (9, 9.4, 47.4)
        ell(L, 64, cy, w, h)
        ell(L, 64, cy, w - 4, h - 4, 0)
        ell(D, 64, cy + h / 2 - 3.2, w - 4.5, 3)
    elif k == "frown":
        stroke(L, arc(64, 49.6, 5.5, 4, 200, 340), lw)
    elif k == "flat":
        stroke(L, [(60, 46), (68, 46)], lw)
    elif k == "cigar_mouth":
        stroke(L, [(58.6, 45.0), (61.2, 46.6), (66.5, 46.8)], lw)
    elif k == "smirk":
        stroke(L, [(59, 46.6), (62.5, 47.1), (66, 46.6), (69, 45.2), (70.6, 43.4)], lw)
    elif k == "wobble":
        stroke(L, [(58 + i * 0.5, 46 + 1.2 * math.sin(i * 0.5 / 12 * 3 * math.pi)) for i in range(25)], lw)
    elif k == "zigzag":
        stroke(L, [(57.5, 47.5), (60.75, 44.8), (64, 47.5), (67.25, 44.8), (70.5, 47.5)], lw)
    elif k == "zigzag_small":
        stroke(L, [(59, 47), (61.5, 45), (64, 47), (66.5, 45), (69, 47)], lw * 0.95)
    elif k == "tongue":
        U, I = blank(), blank()
        ell(U, 66, 50.2, 7.2, 7.2)
        rect(U, 62.4, 46.6, 69.6, 50.2)
        ell(I, 66, 50.2, 3.6, 3.6)
        rect(I, 64.2, 46.6, 67.8, 50.2)
        L.paste(ImageChops.subtract(U, I))
        D.paste(I)
        stroke(L, arc(64, 42.8, 6, 3.8, 15, 165), lw)
    cv.add(L)
    cv.addd(D)


# ------------------------------------------------------------------ marks & accessories
def mark(cv, k, f, ey, flip):
    L, D = blank(), blank()
    X = (lambda x: 128 - x) if flip else (lambda x: x)
    if k == "z":
        zee(L, X(112), 21 - f * 2, 7, 2.0)
        if f >= 1:
            zee(L, X(119.5), 10 - f, 5, 1.6)
    elif k == "sparkles":
        big = f % 2 == 0
        for x, y in ((12, 12), (116, 12)):
            sparkle(L, x, y, 6 if big else 4.5)
        for x, y in ((8, 31), (120, 31)):
            sparkle(L, x, y, 3 if big else 4)
    elif k == "hearts":
        heart(L, X(114), 14 - (f % 2) * 2, 10, shine=False)
        heart(L, X(121), 26 - (f % 2), 6.5, shine=False)
    elif k == "sweat":
        drop(L, X(114), 20 + f % 2, 11, outline=True)
    elif k == "thought":
        for i, (x, y, d) in enumerate([(107, 16, 3), (113.5, 10.5, 5), (120.5, 5.5, 7)]):
            if i <= f % 3:
                ell(L, X(x), y, d, d)
    elif k == "question":
        x, y = X(114), 12 - f % 2
        stroke(L, arc(x, y - 3, 3.2, 3.2, 185, 385, 24) + [(x, y + 1.0), (x, y + 2.2)], 2.0)
        ell(L, x, y + 5.6, 2.4, 2.4)
    elif k == "blush":
        ell(D, 25, 49, 14, 6.5)
        ell(D, 103, 49, 14, 6.5)
    elif k == "tears":
        for x in (25, 103):
            y0 = 46 + (f % 3) * 4
            drop(L, x, y0, 6.5)
            if y0 + 9 < 60:
                drop(L, x, y0 + 9, 5)
    elif k == "tear_one":
        drop(L, 104, 46 + (f % 2) * 2, 6.5)
    elif k == "drool":
        drop(L, 68.5, 53 + (f % 2), 4.6)
    elif k == "yawn_tear":
        drop(L, 105, 33 + (f % 2), 5.2)
    cv.add(L)
    cv.addd(D)


def accessory(cv, k, f, ey):
    L, D = blank(), blank()
    if k == "glasses":
        for cx in (LX, RX):
            ell(L, cx, ey, 36, 40)
            ell(L, cx, ey, 32.2, 36.2, 0)
        stroke(L, arc(64, ey - 1, 8.6, 4, 205, 335, 20), 2)
        stroke(L, [(LX - 18, ey - 4), (LX - 22.5, ey - 8)], 2)
        stroke(L, [(RX + 18, ey - 4), (RX + 22.5, ey - 8)], 2)
    elif k == "monocle":
        ell(L, RX, ey, 38, 42)
        ell(L, RX, ey, 34, 38, 0)
        for i in range(6):
            t = i / 5
            ell(L, RX + 13 + 8 * t, ey + 17.5 + 12 * t - 2 * math.sin(math.pi * t), 1.9, 1.9)
    elif k == "cigar":
        rrect(L, 66.5, 44.6, 81.5, 49.0, 1.6)
        rect(L, 69.6, 44.6, 70.4, 49.0, 0)
        rect(L, 78.6, 44.6, 82, 49.0, 0)
        rrect(D, 78.6, 44.6, 82.2, 49.0, 1.4)
        pts = []
        for i in range(40):
            t = i / 39
            x = 84.5 + 26 * t
            y = 46.5 - 10 * t ** 2 + 1.6 * math.sin(t * 9 + f * 2.1)
            pts.append((x, y))
        stroke(L, pts[:18], 1.5)
        stroke(L, pts[22:], 1.5)
    elif k == "pipe":
        stroke(L, [(69, 46.4), (73, 48.4), (77.5, 49.4)], 2)
        rrect(L, 76.5, 44.2, 84.7, 54, 2.2)
        rect(L, 78.4, 44.2, 82.8, 52.2, 0)
        for i, (x, y, r) in enumerate([(89.5, 51, 1.6), (96.5, 49, 2.4), (105, 46, 3.2)]):
            if i <= f % 3:
                ell(L, x, y, 2 * r + 1.3, 2 * r + 1.3)
                ell(L, x, y, 2 * r - 1.3, 2 * r - 1.3, 0)
    elif k == "mustache":
        for s in (-1, 1):
            up, lo = [], []
            for i in range(30):
                t = i / 29
                x = 64 + s * (0.6 + 9.8 * t)
                yc = 43.4 + 2.6 * math.sin(math.pi * t * 0.85) - 5.4 * t ** 3
                th = 4.2 * (1 - t) ** 0.6 + 1.5
                up.append((x, yc - th / 2))
                lo.append((x, yc + th / 2))
            poly(L, up + lo[::-1])
            stroke(L, arc(64 + s * 9.2, 39.6, 1.8, 1.8, 90 - s * 90, 90 - s * 300, 16), 1.6)
        poly(L, [(62.4, 47.4), (65.6, 47.4), (64, 44.6)], 0)
    cv.add(L)
    cv.addd(D)


# ------------------------------------------------------------------ gender extras
def lashes(cv, kind, cx, cy, s, o, blink):
    if kind in ("heart", "star", "sparkle", "spiral", "shades", "patch"):
        return
    if kind in OPENLIKE and blink >= 1:
        kind = "closed"
    L = blank()
    rays = []
    mirror = (lambda a: a) if s < 0 else (lambda a: 180 - a)
    if kind == "happy":
        a0 = math.radians(mirror(198))
        x0, y0 = cx + 11.5 * math.cos(a0), cy + 7 + 10 * math.sin(a0)
        rays = [(x0, y0, mirror(a)) for a in (150, 176, 202)]
    elif kind in ("closed", "flatline"):
        if kind == "closed":
            a0 = math.radians(mirror(162))
            x0, y0 = cx + 11.5 * math.cos(a0), cy + 1 + 6.5 * math.sin(a0)
        else:
            x0, y0 = cx + s * 10, cy + 2
        rays = [(x0, y0, mirror(a)) for a in (150, 176, 202)]
    elif kind in LIDS:
        w, h = eye_size(kind, o)
        yo = cy - h / 2 + h * LIDS[kind][1]
        dx = (w / 2) * math.sqrt(max(0.0, 1 - ((yo - cy) / (h / 2)) ** 2))
        rays = [(cx + s * (dx - 0.5), yo + 0.5, mirror(a)) for a in (188, 212)]
    else:
        w, h = eye_size(kind, o)
        for a in (198, 221, 244):
            ar = math.radians(mirror(a))
            rays.append((cx + (w / 2) * math.cos(ar), cy + (h / 2) * math.sin(ar), mirror(a)))
    for x, y, a in rays:
        ar = math.radians(a)
        stroke(L, [(x, y), (x + 4.4 * math.cos(ar), y + 4.4 * math.sin(ar))], 1.9)
    cv.add(L)


def bow(L, x, y, w):
    k = w / 18
    for d in (-1, 1):
        pts = [(x + d * 1.5 * k, y), (x + d * 8.6 * k, y - 4.6 * k), (x + d * 9.2 * k, y), (x + d * 8.6 * k, y + 4.6 * k)]
        poly(L, pts)
        stroke(L, pts + [pts[0]], 1.3 * k)
    ell(L, x, y, 6.2 * k, 6.2 * k, 0)
    ell(L, x, y, 3.8 * k, 3.8 * k)


def gender(cv, g, face, ey, st):
    if g == "girl":
        el, er = face["eyes"]
        ol, orr = face.get("eo", ({}, {}))
        if "glasses" not in face.get("acc", []):
            lashes(cv, el, LX, ey, -1, ol, st["blink"])
            if "monocle" not in face.get("acc", []):
                lashes(cv, er, RX, ey, 1, orr, st["blink"])
        L = blank()
        bow(L, 111, 6.6, 16)
        cv.add(L)
    elif g == "boy":
        L = blank()
        bow(L, 64, 58.4, 14)
        stroke(L, [(16.5, 8.6), (18, 5.2), (21.5, 2.6)], 2.1)
        stroke(L, [(22.5, 8.6), (24, 5.4), (27.5, 2.8)], 2.1)
        cv.add(L)


# ------------------------------------------------------------------ the 36 faces
def F(i, name, eyes, mouth, marks=(), acc=(), eo=({}, {}), anim=None, frames=2):
    return dict(id=i, name=name, eyes=eyes, mouth=list(mouth), marks=list(marks), acc=list(acc),
                eo=eo, anim=anim or {}, frames=max(frames, len(mouth)))


SMALL_EYE = {"w": 24, "h": 28}
FACES = [
    F(0, "Happy", ("open", "open"), ["w"]),
    F(1, "Sleepy", ("closed", "closed"), ["o_small", "o_tiny", "o_small"], ["z"], frames=3),
    F(2, "Excited", ("sparkle", "sparkle"), ["grin"], ["sparkles"]),
    F(3, "Love", ("heart", "heart"), ["smile"], ["hearts"]),
    F(4, "Worried", ("sad", "sad"), ["frown"], ["sweat"]),
    F(5, "Winking", ("open", "happy"), ["w"]),
    F(6, "Blinking", ("open", "open"), ["flat"], anim={"blinky": 1}),
    F(7, "Talking", ("open", "open"), ["talk", "o_small", "small"]),
    F(8, "Thinking", ("up", "up"), ["smirk"], ["thought"], frames=3),
    F(9, "Laughing", ("happy", "happy"), ["grin_big"], anim={"beat": 1}),
    F(10, "Crying", ("sad_teary", "sad_teary"), ["frown"], ["tears"], frames=3),
    F(11, "Hungry", ("hungry", "hungry"), ["o"], ["drool"]),
    F(12, "Eating", ("open", "open"), ["chew", "w", "w_up"]),
    F(13, "Dancing", ("open", "happy"), ["grin"], anim={"sway": 1}),
    F(14, "Shy", ("shy", "shy"), ["small"], ["blush"]),
    F(15, "Angry", ("angry", "angry"), ["zigzag"]),
    F(16, "Dizzy", ("spiral", "spiral"), ["o"], anim={"sway": 1}, frames=3),
    F(17, "Surprised", ("wide", "wide"), ["o"]),
    F(18, "Bored", ("bored", "bored"), ["flat"]),
    F(19, "Proud", ("proud", "proud"), ["grin"]),
    F(20, "Determined", ("determined", "determined"), ["flat"]),
    F(21, "Scared", ("scared", "scared"), ["zigzag_small"], ["sweat"]),
    F(22, "Blushing", ("happy", "happy"), ["smile"], ["blush"]),
    F(23, "Blep", ("aside", "aside"), ["tongue"]),
    F(24, "Starry-eyed", ("star", "star"), ["smile"]),
    F(25, "Confused", ("open", "flatline"), ["wobble"], ["question"]),
    F(26, "Yawning", ("closed", "closed"), ["yawn", "yawn_mid", "yawn"], ["yawn_tear"]),
    F(27, "Celebrating", ("star", "star"), ["grin_big"], anim={"beat": 1}),
    F(28, "Miss-you", ("sad_teary", "sad_teary"), ["small"], ["tear_one"]),
    F(29, "Cool", ("shades", "shades"), ["smirk"]),
    F(30, "Glasses", ("open", "open"), ["smile"], acc=["glasses"], eo=(SMALL_EYE, SMALL_EYE)),
    F(31, "Cigar", ("flat", "flat"), ["cigar_mouth"], acc=["cigar"], frames=3),
    F(32, "Pipe", ("open", "open"), ["small"], acc=["pipe"], frames=3),
    F(33, "Monocle", ("open", "open"), ["small"], acc=["monocle"], eo=({"w": 26, "h": 30}, {"w": 30, "h": 34})),
    F(34, "Eyepatch", ("patch", "open"), ["smile"]),
    F(35, "Mustache", ("open", "open"), ["small_low"], acc=["mustache"]),
]


def render(face, f=0, g="none", look=(0, 0), blink=0, bounce=0, shift=(0, 0)):
    cv = Cv()
    ey = EY - bounce
    st = dict(f=f, look=look, blink=blink)
    (el, er), (ol, orr) = face["eyes"], face["eo"]
    eye(cv, el, LX, ey, -1, st, ol)
    eye(cv, er, RX, ey, 1, st, orr)
    for a in face["acc"]:
        accessory(cv, a, f, ey)
    mouth(cv, face["mouth"][f % len(face["mouth"])], g == "girl")
    for m in face["marks"]:
        mark(cv, m, f, ey, g == "girl" and m in ("z", "thought", "question", "hearts", "sweat"))
    gender(cv, g, face, ey, st)
    img = finish(cv)
    px = img.load()
    for j, row in enumerate(NOSE):
        for i, c in enumerate(row):
            if c == "#":
                px[61 + i, 39 + j] = 1
    if shift != (0, 0):
        out = Image.new("1", (W, H), 0)
        out.paste(img, shift)
        img = out
    return img


# ------------------------------------------------------------------ outputs
ON, DIM, BG = (228, 240, 255), (14, 17, 24), (5, 6, 9)


def oled(img, s=4):
    out = Image.new("RGB", (W * s, H * s), BG)
    d, p = ImageDraw.Draw(out), img.load()
    for y in range(H):
        for x in range(W):
            d.rectangle([x * s, y * s, x * s + s - 2, y * s + s - 2], fill=ON if p[x, y] else DIM)
    return out


def slug(face):
    return f"{face['id']:02d}_{face['name'].lower().replace('-', '_')}"


def font(n):
    return ImageFont.load_default(size=n)


def sheet(g, path, s=3, cols=6):
    tw, th, pad, lab, top = W * s, H * s, 18, 34, 70
    rows = math.ceil(len(FACES) / cols)
    S = Image.new("RGB", (cols * (tw + pad) + pad, top + rows * (th + lab + pad) + pad), (24, 26, 32))
    d = ImageDraw.Draw(S)
    lbl = {"none": "no gender extras", "girl": "Gender: Girl", "boy": "Gender: Boy"}[g]
    d.text((pad, 20), f"Pocket Reo v4 faces  -  128x64 OLED  -  {lbl}", fill=(235, 235, 240), font=font(30))
    for i, face in enumerate(FACES):
        x, y = pad + (i % cols) * (tw + pad), top + (i // cols) * (th + lab + pad)
        S.paste(oled(render(face, 0, g), s), (x, y))
        d.text((x + 2, y + th + 6), f"{face['id']:>2}  {face['name']}", fill=(200, 205, 215), font=font(22))
    S.save(path)


def timeline(face, g="none"):
    """4.2 s loop at 105 ms/frame, mirroring firmware timings."""
    looks = [(0, 0), (-2, 0), (0, 0), (2, 0), (0, -2), (0, 0)]
    blinks = {0: 2, 1: 1, 28: 1, 29: 2, 30: 1}
    if face["anim"].get("blinky"):
        blinks.update({10: 1, 11: 2, 12: 1, 19: 1, 20: 2, 21: 1})
    frames = []
    for i in range(40):
        t = i * 105
        f = (t // 300) % face["frames"]
        look = looks[(t // 700) % len(looks)]
        bounce = 2 if 210 <= t < 700 else 0
        sx = round(2 * math.sin(t / 1000 * 2 * math.pi * 1.2)) if face["anim"].get("sway") else 0
        sy = -1 if face["anim"].get("beat") and (t // 300) % 2 else 0
        frames.append(render(face, f, g, look, blinks.get(i, 0), bounce, (sx, sy)))
    return frames


# ------------------------------------------------------------------ device mockup
BODIES = [("White", (238, 233, 224), 0), ("Mint", (163, 211, 182), 5), ("Pink", (241, 184, 193), 3),
          ("Grey", (86, 90, 98), 29), ("Blue", (38, 88, 212), 17)]


def device(img1, body, k=3):
    w, h = 440, 470
    D = Image.new("RGBA", (w * k, h * k), (0, 0, 0, 0))
    d = ImageDraw.Draw(D)
    K = lambda *v: [x * k for x in v]
    d.ellipse(K(186, 14, 254, 74), outline=(150, 154, 160, 255), width=9 * k)
    d.rounded_rectangle(K(206, 62, 234, 104), radius=8 * k, fill=(120, 124, 130, 255))
    for ex in (92, 348):
        d.ellipse(K(ex - 54, 70, ex + 54, 178), fill=(34, 34, 37, 255))
    d.rounded_rectangle(K(40, 96, 400, 450), radius=165 * k, fill=body + (255,))
    shade = Image.new("RGBA", D.size, (0, 0, 0, 0))
    sd = ImageDraw.Draw(shade)
    sd.ellipse(K(70, 112, 230, 200), fill=(255, 255, 255, 45))
    D = Image.alpha_composite(D, shade)
    d = ImageDraw.Draw(D)
    d.rounded_rectangle(K(66, 168, 374, 330), radius=66 * k, fill=(9, 10, 13, 255))
    scr = img1.convert("L").resize((256 * k, 128 * k), Image.NEAREST)
    glow = scr.filter(ImageFilter.GaussianBlur(4 * k)).point(lambda v: int(v * 0.55))
    lum = ImageChops.lighter(scr, glow)
    col = Image.new("RGBA", scr.size, ON + (255,))
    col.putalpha(lum)
    D.alpha_composite(col, (92 * k, 185 * k))
    blush = Image.new("RGBA", D.size, (0, 0, 0, 0))
    bd = ImageDraw.Draw(blush)
    for bx in (108, 332):
        bd.ellipse(K(bx - 30, 346, bx + 30, 372), fill=(255, 140, 160, 110))
    D = Image.alpha_composite(D, blush)
    d = ImageDraw.Draw(D)
    txt = tuple(max(0, c - 60) for c in body) + (255,)
    d.text((220 * k, 395 * k), "REO", fill=txt, font=font(24 * k), anchor="mm")
    return D.resize((w, h), Image.LANCZOS)


def mockup(path):
    S = Image.new("RGB", (5 * 430 + 40, 560), (233, 226, 214))
    sd = ImageDraw.Draw(S)
    for i, (n, col, fid) in enumerate(BODIES):
        x = 20 + i * 430
        sd.ellipse([x + 70, 470, x + 370, 510], fill=(210, 202, 190))
        dev = device(render(FACES[fid]), col)
        S.paste(dev, (x - 5, 20), dev)
        sd.text((x + 215, 530), f"{n}: {FACES[fid]['name']}", fill=(90, 84, 76), font=font(22), anchor="mm")
    S.save(path)


if __name__ == "__main__":
    for sub in ("png", "gif", "raw"):
        os.makedirs(os.path.join(OUT, sub), exist_ok=True)
    for face in FACES:
        img = render(face)
        img.save(os.path.join(OUT, "raw", slug(face) + ".png"))
        oled(img).save(os.path.join(OUT, "png", slug(face) + ".png"))
        fr = [oled(x) for x in timeline(face)]
        fr[0].save(os.path.join(OUT, "gif", slug(face) + ".gif"), save_all=True,
                   append_images=fr[1:], duration=105, loop=0)
    for g in ("none", "girl", "boy"):
        sheet(g, os.path.join(OUT, f"sheet_{g}.png"))
    mockup(os.path.join(OUT, "mockup.png"))
    print("done")
