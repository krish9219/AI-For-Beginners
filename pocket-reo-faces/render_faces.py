"""Pocket Reo v2.9 face renderer (small-eye look).

Draws every face at the real OLED resolution (128x64, 1-bit, white on black),
using only primitives the U8g2 firmware has (ellipse, triangle, line, pixel),
then scales it up with an OLED-style pixel grid for review.

Outputs (next to this script):
  png/<id>_<name>.png        each face, still (frame 0), 4x
  gif/<id>_<name>.gif        each face animated (frames, blink, look-around, bounce)
  sheet_none.png / sheet_girl.png / sheet_boy.png   contact sheets of all 36
  raw/<id>_<name>.png        true 128x64 1-bit bitmaps
"""
import math, os
from PIL import Image, ImageDraw, ImageFont

W, H = 128, 64
LX, RX, EY = 44, 84, 30          # eye centres
NOSE_Y = 38
MOUTH_Y = 50
OUT = os.path.dirname(os.path.abspath(__file__))

# id, name, left eye, right eye, mouth, mark, frames
FACES = [
    (0, "Happy", "open", "open", "w", None, 2),
    (1, "Sleepy", "shut", "shut", "yawn", "z", 3),
    (2, "Excited", "star", "star", "grin", "sparkles", 2),
    (3, "Love", "heart", "heart", "smile", "hearts", 2),
    (4, "Worried", "droop", "droop", "frown", "sweat", 2),
    (5, "Winking", "open", "shut", "w", None, 2),
    (6, "Blinking", "open", "open", "flat", None, 2),
    (7, "Talking", "open", "open", "talk", None, 3),
    (8, "Thinking", "lookup", "lookup", "smirk", "thought", 3),
    (9, "Laughing", "shut", "shut", "grin", None, 2),
    (10, "Crying", "tearing", "tearing", "frown", "tears", 3),
    (11, "Hungry", "wide", "wide", "o", None, 2),
    (12, "Eating", "open", "open", "chew", None, 3),
    (13, "Dancing", "open", "shut", "grin", None, 2),
    (14, "Shy", "droop", "droop", "smile", "blush", 2),
    (15, "Angry", "slant", "slant", "zigzag", None, 2),
    (16, "Dizzy", "spiral", "spiral", "o", None, 3),
    (17, "Surprised", "wide", "wide", "o", None, 2),
    (18, "Bored", "aside", "aside", "flat", None, 2),
    (19, "Proud", "lookup", "lookup", "grin", None, 2),
    (20, "Determined", "slant", "slant", "flat", None, 2),
    (21, "Scared", "wide", "wide", "zigzag", "sweat", 2),
    (22, "Blushing", "shut", "shut", "smile", "blush", 2),
    (23, "Blep", "aside", "aside", "tongue", None, 2),
    (24, "Starry-eyed", "star", "star", "smile", None, 2),
    (25, "Confused", "open", "shut", "zigzag", "question", 2),
    (26, "Yawning", "shut", "shut", "yawn", "sweat", 3),
    (27, "Celebrating", "star", "star", "grin", None, 2),
    (28, "Miss-you", "tearing", "tearing", "smile", None, 2),
    (29, "Cool", "shades", "shades", "smirk", None, 2),
    (30, "Glasses", "open", "open", "smile", "glasses", 2),
    (31, "Cigar", "half", "half", "smirk", "cigar", 3),
    (32, "Pipe", "open", "open", "smile", "pipe", 3),
    (33, "Monocle", "open", "open", "smile", "monocle", 2),
    (34, "Eyepatch", "patch", "open", "smile", None, 2),
    (35, "Mustache", "open", "open", "smile", "mustache", 2),
]

BLINKABLE = {"open", "wide", "lookup", "aside", "droop", "slant", "tearing", "half"}


def bitmap(d, x, y, rows):
    for j, row in enumerate(rows):
        for i, c in enumerate(row):
            if c == "#":
                d.point((x + i, y + j), 1)


# ---------------------------------------------------------------- eyes
def pupil(d, x, y, big=False):
    if big:
        d.ellipse([x - 2, y - 3, x + 2, y + 3], fill=0)
    else:
        d.ellipse([x - 2, y - 2, x + 1, y + 2], fill=0)
    d.point((x - 1, y - 1), 1)            # highlight


def eye(d, kind, cx, cy, side, s):
    lx, ly, f = s["dx"], s["dy"], s["f"]
    out = -1 if side == "L" else 1          # direction of the outer corner
    if s["blink"] and kind in BLINKABLE:
        d.line([cx - 5, cy + 2, cx + 5, cy + 2], fill=1, width=2)
        return
    if kind in ("open", "lookup", "aside", "droop", "slant", "tearing", "half"):
        d.ellipse([cx - 5, cy - 7, cx + 5, cy + 7], fill=1)
        px, py = cx + lx, cy + 1 + ly
        if kind == "lookup":
            px, py = cx + 1 + lx // 2, cy - 3
        if kind == "aside":
            px, py = cx + 2 + lx // 2, cy + 1
        if kind == "half":
            py = cy + 3
        pupil(d, px, py, big=(kind == "tearing"))
        if kind == "tearing":
            d.point((px + 1, py + 2), 1)
            # watery lower lid: shimmering line inside the bottom of the eye
            d.line([cx - 3, cy + 5, cx + 3, cy + 5], fill=0)
        if kind == "droop":      # sad: outer top corner cut away
            d.polygon([(cx - 7 * -out, cy - 9), (cx + 7 * out, cy - 9),
                       (cx + 7 * out, cy - 2)] if False else
                      [(cx + 7 * out, cy - 9), (cx - 7 * out, cy - 9),
                       (cx + 7 * out, cy - 2)], fill=0)
        if kind == "slant":      # angry: inner top corner cut away
            d.polygon([(cx - 7 * out, cy - 9), (cx + 7 * out, cy - 9),
                       (cx - 7 * out, cy - 1)], fill=0)
        if kind == "half":       # heavy lid
            d.rectangle([cx - 6, cy - 8, cx + 6, cy - 1], fill=0)
            d.line([cx - 5, cy - 1, cx + 5, cy - 1], fill=1)
    elif kind == "wide":
        d.ellipse([cx - 6, cy - 8, cx + 6, cy + 8], fill=1)
        d.ellipse([cx - 1 + lx, cy - 1 + ly, cx + 2 + lx, cy + 2 + ly], fill=0)
    elif kind == "shut":         # happy ^ arc
        d.arc([cx - 6, cy - 3, cx + 6, cy + 9], 200, 340, fill=1, width=2)
    elif kind == "star":
        r = 7 if f % 2 == 0 else 6
        k = 2
        d.polygon([(cx, cy - r), (cx + k, cy - k), (cx + r, cy), (cx + k, cy + k),
                   (cx, cy + r), (cx - k, cy + k), (cx - r, cy), (cx - k, cy - k)], fill=1)
    elif kind == "heart":
        g = 0 if f % 2 == 0 else 1
        d.ellipse([cx - 6 - g, cy - 5 - g, cx, cy + 1], fill=1)
        d.ellipse([cx, cy - 5 - g, cx + 6 + g, cy + 1], fill=1)
        d.polygon([(cx - 6 - g, cy - 1), (cx + 6 + g, cy - 1), (cx, cy + 6 + g)], fill=1)
    elif kind == "spiral":
        pts = []
        rot = f * 2.1 * (1 if side == "L" else -1)
        for i in range(60):
            t = i / 59 * 2.6 * math.pi
            r = 0.6 + 5.4 * i / 59
            pts.append((cx + r * math.cos(t + rot), cy + r * math.sin(t + rot)))
        d.line(pts, fill=1)
    elif kind == "shades":
        if side == "L":           # draw the whole pair once
            top = cy - 6
            d.line([34, top, 94, top], fill=1, width=2)
            for x0 in (34, 74):
                d.rectangle([x0, top, x0 + 20, top + 6], fill=1)
                d.rectangle([x0 + 2, top + 7, x0 + 18, top + 8], fill=1)
                d.rectangle([x0 + 5, top + 9, x0 + 15, top + 9], fill=1)
                # pixel glint
                g = 3 + (f % 2) * 4
                d.line([x0 + g, top + 5, x0 + g + 3, top + 2], fill=0)
                d.line([x0 + g + 2, top + 5, x0 + g + 5, top + 2], fill=0)
    elif kind == "patch":
        # dithered (grey-looking) patch with white rim + strap to the side
        for y in range(cy - 7, cy + 8):
            for x in range(cx - 6, cx + 7):
                if ((x - cx) / 6.5) ** 2 + ((y - cy) / 7.5) ** 2 <= 1 and (x + y) % 2 == 0:
                    d.point((x, y), 1)
        d.ellipse([cx - 7, cy - 8, cx + 7, cy + 8], outline=1)
        d.line([cx + 5, cy - 6, cx + 16, cy - 13], fill=1)
        d.line([cx - 6, cy - 5, cx - 13, cy - 9], fill=1)


# ---------------------------------------------------------------- nose & mouth
def nose(d, oy=0):
    d.polygon([(62, NOSE_Y + oy), (66, NOSE_Y + oy), (64, NOSE_Y + 2 + oy)], fill=1)


def mouth(d, kind, f, oy):
    y = MOUTH_Y + oy
    if kind == "w":
        d.arc([57, y - 4, 64, y + 2], 0, 180, fill=1)
        d.arc([64, y - 4, 71, y + 2], 0, 180, fill=1)
    elif kind == "smile":
        d.arc([58, y - 7, 70, y + 2], 25, 155, fill=1, width=1)
    elif kind == "grin":
        d.pieslice([57, y - 6, 71, y + 5], 0, 180, fill=1)
        d.line([60, y + 3, 68, y + 3], fill=0)       # tongue line
    elif kind == "frown":
        d.arc([58, y - 1, 70, y + 8], 205, 335, fill=1)
    elif kind == "flat":
        d.line([59, y, 69, y], fill=1)
    elif kind == "o":
        r = 3 if f % 2 == 0 else 2
        d.ellipse([64 - r, y - r - 1, 64 + r, y + r - 1], outline=1)
    elif kind == "yawn":
        hh = [4, 5, 3][f % 3]
        d.ellipse([60, y - hh, 68, y + hh], outline=1)
        d.ellipse([62, y, 66, y + hh - 1], fill=1)     # little tongue
    elif kind == "talk":
        hh = [3, 0, 2][f % 3]
        if hh == 0:
            d.line([60, y, 68, y], fill=1)
        else:
            d.ellipse([60, y - hh, 68, y + hh], fill=1)
            d.line([62, y + hh - 1, 66, y + hh - 1], fill=0)
    elif kind == "chew":
        o = [0, 2, 1][f % 3]
        d.arc([58 + o, y - 4, 66 + o, y + 2], 20, 160, fill=1)
        d.line([66 + o, y - 1, 69 + o, y - 2], fill=1)
    elif kind == "smirk":
        d.line([59, y, 66, y], fill=1)
        d.arc([62, y - 8, 71, y + 1], 20, 90, fill=1)
    elif kind == "zigzag":
        d.line([(58, y), (60, y - 2), (62, y), (64, y - 2), (66, y), (68, y - 2), (70, y)], fill=1)
    elif kind == "tongue":
        d.arc([58, y - 6, 70, y + 1], 25, 155, fill=1)
        d.ellipse([62, y - 1, 69, y + 6], fill=1)
        d.line([65, y + 1, 65, y + 4], fill=0)


# ---------------------------------------------------------------- marks / accessories
def mark(d, kind, f, ey):
    if kind == "z":
        x, y = [(94, 19), (96, 16), (98, 13)][f % 3]
        bitmap(d, x, y, ["####", "..#.", ".#..", "####"])
    elif kind == "sparkles":
        a = 2 if f % 2 == 0 else 3
        for x, y in ((LX - 12, ey - 8), (RX + 12, ey - 8)):
            d.line([x - a, y, x + a, y], fill=1)
            d.line([x, y - a, x, y + a], fill=1)
    elif kind == "hearts":
        y = 16 - (f % 2)
        bitmap(d, 93, y, [".#.#.", "#####", "#####", ".###.", "..#.."])
    elif kind == "sweat":
        y = 19 + (f % 2)
        bitmap(d, 93, y, ["..#..", ".#.#.", "#...#", "#...#", ".###."])
    elif kind == "thought":
        n = f % 3 + 1
        dots = [(92, 21, 0), (94, 17, 1), (95, 11, 2)]
        for x, y, r in dots[:n]:
            d.ellipse([x - r, y - r, x + r, y + r], fill=1)
    elif kind == "blush":
        for cx in (LX - 6, RX + 6):
            for k in (-3, 0, 3):
                d.line([cx + k - 1, 42, cx + k + 1, 40], fill=1)
    elif kind == "question":
        bitmap(d, 91, 9 - (f % 2), [".###.", "#...#", "....#", "..##.", "..#..", ".....", "..#.."])
    elif kind == "tears":
        for cx, o in ((LX - 4, 0), (RX + 4, 1)):
            t = (f + o) % 3
            d.line([cx, ey + 8, cx, ey + 9 + t * 2], fill=1)
            d.ellipse([cx - 1, ey + 9 + t * 2, cx + 1, ey + 11 + t * 2], fill=1)
    elif kind == "glasses":
        for cx in (LX, RX):
            d.ellipse([cx - 8, ey - 10, cx + 8, ey + 10], outline=1)
        d.arc([LX + 8, ey - 6, RX - 8, ey + 2], 200, 340, fill=1)
        d.line([LX - 8, ey - 3, LX - 12, ey - 5], fill=1)
        d.line([RX + 8, ey - 3, RX + 12, ey - 5], fill=1)
    elif kind == "monocle":
        d.ellipse([RX - 8, ey - 10, RX + 8, ey + 10], outline=1)
        for i in range(6):
            d.point((RX + 7 + i // 2, ey + 10 + i * 2), 1)
    elif kind == "cigar":
        y = MOUTH_Y
        d.rectangle([68, y - 2, 80, y + 1], outline=1)
        d.rectangle([79, y - 2, 80, y + 1], fill=1)          # glowing tip
        for i in range(4):
            sx = 82 + round(1.5 * math.sin(i * 1.6 + f * 1.4))
            d.point((sx, y - 4 - i * 2), 1)
    elif kind == "pipe":
        y = MOUTH_Y
        d.line([69, y - 1, 76, y + 2], fill=1)
        d.line([76, y - 3, 76, y + 4], fill=1)
        d.line([82, y - 3, 82, y + 4], fill=1)
        d.line([76, y + 4, 82, y + 4], fill=1)
        d.line([75, y - 3, 83, y - 3], fill=1)
        r = 1 + f % 3
        d.ellipse([79 - r, y - 7 - r * 2, 79 + r, y - 7], outline=1)
    elif kind == "mustache":
        for s in (-1, 1):
            d.polygon([(64, 42), (64 + 5 * s, 41), (64 + 8 * s, 42), (64 + 10 * s, 41),
                       (64 + 9 * s, 44), (64 + 5 * s, 45), (64, 44)], fill=1)


def gender_extras(d, g, face, ey):
    fid, _, le, re, mk, mrk = face[0], face[1], face[2], face[3], face[4], face[5]
    if g == "girl":
        # eyelashes on outer top corners (skip where glasses/shades/patch/rings sit)
        if mrk not in ("glasses",) and le not in ("shades", "patch"):
            d.line([LX - 5, ey - 3, LX - 8, ey - 5], fill=1)
            d.line([LX - 6, ey, LX - 9, ey - 1], fill=1)
        if mrk not in ("glasses", "monocle") and re != "shades":
            d.line([RX + 5, ey - 3, RX + 8, ey - 5], fill=1)
            d.line([RX + 6, ey, RX + 9, ey - 1], fill=1)
        # bow above right eye
        d.polygon([(106, 10), (99, 6), (99, 14)], fill=1)
        d.polygon([(106, 10), (113, 6), (113, 14)], fill=1)
        d.rectangle([105, 8, 107, 12], fill=0)
        d.rectangle([105, 9, 107, 11], fill=1)
    elif g == "boy":
        d.polygon([(64, 61), (58, 58), (58, 63)], fill=1)
        d.polygon([(64, 61), (70, 58), (70, 63)], fill=1)
        d.rectangle([63, 59, 65, 62], fill=1)
        d.point((63, 60), 0)
        # tuft curl above left eye
        d.line([(41, 16), (42, 13), (44, 11), (47, 11), (48, 13), (46, 14)], fill=1)


def render(face, f=0, g="none", dx=0, dy=0, blink=False, bounce=0):
    img = Image.new("1", (W, H), 0)
    d = ImageDraw.Draw(img)
    ey = EY - bounce
    s = {"dx": dx, "dy": dy, "f": f, "blink": blink}
    fid, name, le, re, mk, mrk, _ = face
    eye(d, le, LX, ey, "L", s)
    eye(d, re, RX, ey, "R", s)
    if mrk in ("glasses", "monocle"):
        mark(d, mrk, f, ey)
    nose(d)
    m = mk
    mouth(d, m, f, 0)
    if g == "girl" and m not in ("yawn", "o", "talk"):   # fuller lipstick lips
        mouth(d, m, f, 1)
    if mrk and mrk not in ("glasses", "monocle"):
        mark(d, mrk, f, ey)
    gender_extras(d, g, face, ey)
    return img


# ---------------------------------------------------------------- output helpers
ON = (226, 240, 255)
OFF = (6, 8, 12)
DIM = (16, 20, 28)


def oled(img, scale=4):
    """Scale 1-bit image up with a subtle pixel-gap like a real OLED."""
    out = Image.new("RGB", (W * scale, H * scale), OFF)
    px = img.load()
    d = ImageDraw.Draw(out)
    gap = 1 if scale >= 3 else 0
    for y in range(H):
        for x in range(W):
            c = ON if px[x, y] else DIM
            d.rectangle([x * scale, y * scale, x * scale + scale - 1 - gap,
                         y * scale + scale - 1 - gap], fill=c)
    return out


def slug(face):
    return f"{face[0]:02d}_{face[1].lower().replace('-', '_')}"


def anim_frames(face, g="none"):
    """~4.2 s loop at 105 ms per frame mirroring the firmware timings."""
    frames = []
    look = [(0, 0), (-2, 0), (0, 0), (2, 0), (0, -1), (0, 0)]
    for i in range(40):
        t = i * 105
        f = (t // 300) % face[6]
        dx, dy = look[(t // 700) % len(look)]
        blink = (t < 170) or (3800 <= t < 3970)    # change-blink + periodic blink
        bounce = 2 if 200 <= t < 700 else 0
        frames.append(oled(render(face, f, g, dx, dy, blink, bounce), 4))
    return frames


def font(size):
    try:
        return ImageFont.load_default(size=size)
    except TypeError:
        return ImageFont.load_default()


def sheet(g, path, scale=3, cols=6):
    tw, th = W * scale, H * scale
    pad, lab = 18, 34
    rows = math.ceil(len(FACES) / cols)
    title_h = 70
    S = Image.new("RGB", (cols * (tw + pad) + pad, title_h + rows * (th + lab + pad) + pad), (24, 26, 32))
    d = ImageDraw.Draw(S)
    gl = {"none": "no gender extras", "girl": "Gender: Girl", "boy": "Gender: Boy"}[g]
    d.text((pad, 20), f"Pocket Reo v2.9 faces  -  128x64 OLED  -  {gl}", fill=(235, 235, 240), font=font(30))
    for i, face in enumerate(FACES):
        c, r = i % cols, i // cols
        x, y = pad + c * (tw + pad), title_h + r * (th + lab + pad)
        S.paste(oled(render(face, 0, g), scale), (x, y))
        d.text((x + 2, y + th + 6), f"{face[0]:>2}  {face[1]}", fill=(200, 205, 215), font=font(22))
    S.save(path)


if __name__ == "__main__":
    for sub in ("png", "gif", "raw"):
        os.makedirs(os.path.join(OUT, sub), exist_ok=True)
    for face in FACES:
        raw = render(face)
        raw.save(os.path.join(OUT, "raw", slug(face) + ".png"))
        oled(raw, 4).save(os.path.join(OUT, "png", slug(face) + ".png"))
        fr = anim_frames(face)
        fr[0].save(os.path.join(OUT, "gif", slug(face) + ".gif"), save_all=True,
                   append_images=fr[1:], duration=105, loop=0)
    for g in ("none", "girl", "boy"):
        sheet(g, os.path.join(OUT, f"sheet_{g}.png"))
    print("done")
