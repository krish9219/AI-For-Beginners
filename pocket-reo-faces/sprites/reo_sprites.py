"""Pocket Reo v3 faces - hand-drawn pixel sprite parts.

Every eye, pupil, mouth, nose and mark is a small pixel grid ('#' = lit).
A face = parts placed on the 128x64 1-bit screen, so firmware can still
blink, move pupils, bounce and cycle mouth frames by swapping/moving parts.

Run:  python3 reo_sprites.py
Out:  png/ gif/ raw/ sheet_none.png sheet_girl.png sheet_boy.png
      reo_sprites_xbm.h  (every part as a U8g2 drawXBMP array)
"""
import math, os
from PIL import Image, ImageDraw, ImageFont

W, H = 128, 64
LX, RX, EY = 42, 86, 24          # eye centres
NY, MY = 41, 51                  # nose / mouth centres
OUT = os.path.dirname(os.path.abspath(__file__))


def G(s):
    return [r for r in s.strip("\n").split("\n")]


def sym(half):  # mirror a left half into a full symmetric grid
    return [r + r[::-1] for r in G(half)]


# ============================================================ EYES
EYE_WHITE = G("""
......########......
....############....
...##############...
..################..
.##################.
.##################.
####################
####################
####################
####################
####################
####################
####################
####################
####################
####################
.##################.
.##################.
..################..
...##############...
....############....
......########......""")

PUPIL = G("""
....######....
..##########..
.############.
.############.
##############
##############
##############
##############
##############
##############
##############
##############
.############.
.############.
..##########..
....######....""")

SHINE_BIG = G("""
.##.
####
####
.##.""")

SHINE_SMALL = G("""
##
##""")

WIDE_WHITE = G("""
.......########.......
.....############.....
....##############....
...################...
..##################..
.####################.
.####################.
######################
######################
######################
######################
######################
######################
######################
######################
######################
######################
.####################.
.####################.
..##################..
...################...
....##############....
.....############.....
.......########.......""")

SMALL_PUPIL = G("""
..####..
.######.
########
########
########
########
.######.
..####..""")

EYE_HAPPY = G("""
.......######.......
.....##########.....
...####......####...
..###..........###..
.###............###.
.##..............##.
##................##""")

EYE_CLOSED = G("""
##................##
.###............###.
..######....######..
.....##########.....""")

HEART = G("""
...#####....#####...
..#######..#######..
.##################.
###..###############
###..###############
####################
####################
.##################.
..################..
...##############...
....############....
.....##########.....
......########......
.......######.......
........####........
.........##.........""")

HEART_SMALL = G("""
..####....####..
.######..######.
################
##..############
################
.##############.
..############..
...##########...
....########....
.....######.....
......####......
.......##.......""")


def star(n):
    c = n // 2
    rows = []
    for r in range(n):
        d = abs(r - c)
        h = round((c - d) ** 2 / c)
        rows.append("".join("#" if abs(x - c) <= h else "." for x in range(n)))
    return rows


STAR_BIG, STAR_SMALL = star(21), star(17)

SHADES = G("""
############################################################
############################################################
########################............########################
########################............########################
########################............########################
.######################..............######################.
.######################..............######################.
..####################................####################..
....################....................################....
.......##########..........................##########.......""")

TEAR = G("""
..#..
..#..
.###.
#####
#####
#####
.###.""")

# ============================================================ NOSE / MOUTHS
NOSE = G("""
######
.####.
..##..""")

M_W = G("""
##.....#.....##
##....###....##
.##..##.##..##.
..####...####..
...##.....##...""")

M_SMILE = G("""
##..........##
###........###
.###......###.
..##########..
....######....""")

M_SMILE_FULL = G("""
##..........##
##############
.############.
..##########..
....######....""")

M_SMALL = G("""
#........#
##......##
.########.
..######..""")

M_SMALL_FULL = G("""
#........#
##########
.########.
..######..""")

M_O = G("""
..####..
.######.
##....##
##....##
##....##
.######.
..####..""")

M_O_SMALL = G("""
.####.
##..##
#....#
##..##
.####.""")

M_GRIN = G("""
################
################
##............##
.##..........##.
..##..####..##..
...##########...
.....######.....""")

M_FROWN = G("""
....######....
..##########..
.###......###.
###........###
##..........##""")

M_FLAT = G("""
############
############""")

M_YAWN = G("""
...####...
.########.
.##....##.
##......##
##......##
##......##
##..##..##
##.####.##
.########.
...####...""")

M_YAWN_MID = G("""
...####...
.########.
##......##
##......##
##.####.##
.########.
...####...""")

M_TALK = G("""
############
##........##
.##.####.##.
..########..""")

M_WAVE = G("""
..###.........
.##.##.....##.
##...##...##..
......#####...""")

M_SMIRK = G("""
...........##
..........###
.........###.
##########...
.#######.....""")


def wavy(w=16):
    rows = [["."] * w for _ in range(4)]
    for x in range(w):
        y = round(1 + math.sin(x * 2 * math.pi / 8))
        rows[y][x] = "#"
        rows[y + 1][x] = "#"
    return ["".join(r) for r in rows]


M_ZIGZAG = wavy()

M_TONGUE = G("""
##..........##
.###......###.
...########...
.....##.##....
.....##.##....
.....#####....
......###.....""")

# ============================================================ MARKS & ACCESSORIES
Z_BIG = G("""
######
....##
...##.
..##..
.##...
######""")

Z_SMALL = G("""
####
..#.
.#..
####""")

SPARKLE = G("""
...#...
...#...
..###..
#######
..###..
...#...
...#...""")

SPARKLE_SMALL = G("""
..#..
..#..
#####
..#..
..#..""")

MINI_HEART = G("""
.##.##.
#######
#######
.#####.
..###..
...#...""")

SWEAT = G("""
..#..
..#..
.###.
#####
#####
#####
.###.""")

QUESTION = G("""
.####.
##..##
....##
...##.
..##..
..##..
......
..##..
..##..""")

BLUSH = G("""
..##..##..##
.##..##..##.
##..##..##..""")

CIGAR = G("""
############.#.
#..........###.
#..........####
############.#.""")

PIPE = G("""
.........#####
.........#...#
##.......#...#
.##......#...#
..####...#...#
.....#####...#
.........#####""")

MUSTACHE = sym("""
........###.
#.....######
##..########
.###########
...######...""")

BOW = G("""
##...........##
####.......####
#####.###.#####
#####.###.#####
####.......####
##...........##""")

LASH = G("""
#...#..
.#...#.
..#...#""")

TUFT = G("""
....##....##
...##....##.
..##....##..
..#....##...
..#...##....""")


# ============================================================ drawing helpers
def blit(px, g, x0, y0, val=1, mirror=False):
    for j, r in enumerate(g):
        if mirror:
            r = r[::-1]
        for i, c in enumerate(r):
            x, y = x0 + i, y0 + j
            if c == "#" and 0 <= x < W and 0 <= y < H:
                px[x, y] = val


def blitc(px, g, cx, cy, val=1, mirror=False):
    blit(px, g, cx - len(g[0]) // 2, cy - len(g) // 2, val, mirror)


def ellipse_ring(px, cx, cy, rx, ry, t=1):
    for y in range(cy - ry - 1, cy + ry + 2):
        for x in range(cx - rx - 1, cx + rx + 2):
            v = ((x - cx) / rx) ** 2 + ((y - cy) / ry) ** 2
            vi = ((x - cx) / (rx - t)) ** 2 + ((y - cy) / (ry - t)) ** 2
            if v <= 1 and vi > 1 and 0 <= x < W and 0 <= y < H:
                px[x, y] = 1


# ============================================================ eyes
BLINKABLE = {"open", "wide", "up", "aside", "worried", "angry", "half", "teary"}


def eye(px, kind, cx, cy, side, st):
    f, dx, dy = st["f"], st["dx"], st["dy"]
    mir = side == "R"
    if st["blink"] and kind in BLINKABLE:
        blitc(px, EYE_CLOSED, cx, cy + 3)
        return
    if kind in ("open", "up", "aside", "worried", "angry", "half", "teary"):
        blitc(px, EYE_WHITE, cx, cy)
        pdx, pdy = dx, dy
        if kind == "up":
            pdx, pdy = 1, -2
        if kind == "aside":
            pdx, pdy = 2, 1
        if kind == "half":
            pdy = 3
        blitc(px, PUPIL, cx + pdx, cy + pdy, 0)
        blit(px, SHINE_BIG, cx + pdx - 5, cy + pdy - 6)
        blit(px, SHINE_SMALL, cx + pdx + 2, cy + pdy + 3)
        x0, y0 = cx - 10, cy - 11
        if kind in ("worried", "angry"):
            for i in range(20):
                xl = i if not mir else 19 - i          # 0 = outer corner
                lid = 9 - 8 * xl / 19 if kind == "worried" else 1 + 8 * xl / 19
                lid = round(lid)
                for y in range(0, lid):
                    px[x0 + i, y0 + y] = 0
                if 2 <= xl <= 17:
                    for t in (4, 5):
                        if 0 <= y0 + lid - t:
                            px[x0 + i, y0 + lid - t] = 1
        if kind == "half":   # heavy lid: white half-oval + small pupil
            blitc(px, EYE_WHITE, cx, cy)
            for y in range(0, 10):
                for i in range(20):
                    px[x0 + i, y0 + y] = 0
            for i in range(-1, 21):
                px[x0 + i, y0 + 8] = 1
                px[x0 + i, y0 + 9] = 1
            for y in range(10, 12):
                for i in range(20):
                    px[x0 + i, y0 + y] = 0
            blitc(px, SMALL_PUPIL, cx + dx, cy + 5, 0)
            blit(px, SHINE_SMALL, cx + dx - 2, cy + 3)
    elif kind == "wide":
        blitc(px, WIDE_WHITE, cx, cy)
        blitc(px, SMALL_PUPIL, cx + dx, cy + dy, 0)
        blit(px, SHINE_SMALL, cx + dx - 2, cy + dy - 2)
    elif kind == "happy":
        blitc(px, EYE_HAPPY, cx, cy + 2)
    elif kind == "closed":
        blitc(px, EYE_CLOSED, cx, cy + 3)
    elif kind == "star":
        blitc(px, STAR_BIG if f % 2 == 0 else STAR_SMALL, cx, cy)
    elif kind == "heart":
        blitc(px, HEART if f % 2 == 0 else HEART_SMALL, cx, cy)
    elif kind == "spiral":
        rot = f * 2.0 * (1 if side == "L" else -1)
        for i in range(160):
            t = i / 159 * 2.5 * math.pi
            r = 1 + 8 * i / 159
            x = cx + r * math.cos(t + rot)
            y = cy + r * math.sin(t + rot)
            for ox, oy in ((0, 0), (0.5, 0.5)):
                xi, yi = int(round(x + ox)), int(round(y + oy))
                px[xi, yi] = 1
    elif kind == "shades" and side == "L":
        blitc(px, SHADES, 64, cy + 1)
        g = (f % 2) * 6
        for gx0 in (36, 80):            # pixel glints
            for k in range(4):
                for t in (0, 3):
                    px[gx0 + g + k + t, cy - 1 + 3 - k] = 0
    elif kind == "patch":
        for y in range(cy - 11, cy + 12):
            for x in range(cx - 10, cx + 11):
                if ((x - cx) / 10.5) ** 2 + ((y - cy) / 11.5) ** 2 <= 1 and (x + y) % 2 == 0:
                    px[x, y] = 1
        ellipse_ring(px, cx, cy, 11, 12, 2)
        for i in range(14):            # strap
            px[cx + 9 + i, cy - 8 - i // 2] = 1
            px[cx + 9 + i, cy - 9 - i // 2] = 1
            px[cx - 10 - i, cy - 6 - i // 3] = 1
            px[cx - 10 - i, cy - 7 - i // 3] = 1


# ============================================================ faces
# id, name, left eye, right eye, mouth frames, mark
FACES = [
    (0, "Happy", "open", "open", [M_W], None),
    (1, "Sleepy", "closed", "closed", [M_O_SMALL, M_YAWN_MID, M_O_SMALL], "z"),
    (2, "Excited", "star", "star", [M_GRIN], "sparkles"),
    (3, "Love", "heart", "heart", [M_SMILE], "hearts"),
    (4, "Worried", "worried", "worried", [M_FROWN], "sweat"),
    (5, "Winking", "open", "happy", [M_W], None),
    (6, "Blinking", "open", "open", [M_FLAT], None),
    (7, "Talking", "open", "open", [M_TALK, M_SMALL, M_O_SMALL], None),
    (8, "Thinking", "up", "up", [M_SMIRK], "thought"),
    (9, "Laughing", "happy", "happy", [M_GRIN], None),
    (10, "Crying", "teary", "teary", [M_FROWN], "tears"),
    (11, "Hungry", "wide", "wide", [M_O, M_O_SMALL], None),
    (12, "Eating", "open", "open", [M_W, M_WAVE, M_SMALL], None),
    (13, "Dancing", "open", "happy", [M_GRIN], "sparkles_small"),
    (14, "Shy", "worried", "worried", [M_SMALL], "blush"),
    (15, "Angry", "angry", "angry", [M_ZIGZAG], None),
    (16, "Dizzy", "spiral", "spiral", [M_O, M_O_SMALL, M_O], None),
    (17, "Surprised", "wide", "wide", [M_O], None),
    (18, "Bored", "aside", "aside", [M_FLAT], None),
    (19, "Proud", "up", "up", [M_GRIN], None),
    (20, "Determined", "angry", "angry", [M_FLAT], None),
    (21, "Scared", "wide", "wide", [M_ZIGZAG], "sweat"),
    (22, "Blushing", "happy", "happy", [M_SMILE], "blush"),
    (23, "Blep", "aside", "aside", [M_TONGUE], None),
    (24, "Starry-eyed", "star", "star", [M_SMILE], None),
    (25, "Confused", "open", "happy", [M_ZIGZAG], "question"),
    (26, "Yawning", "closed", "closed", [M_YAWN, M_YAWN_MID, M_YAWN], "sweat"),
    (27, "Celebrating", "star", "star", [M_GRIN], "sparkles"),
    (28, "Miss-you", "teary", "teary", [M_SMALL], "tear_one"),
    (29, "Cool", "shades", "shades", [M_SMIRK], None),
    (30, "Glasses", "open", "open", [M_SMILE], "glasses"),
    (31, "Cigar", "half", "half", [M_SMIRK], "cigar"),
    (32, "Pipe", "open", "open", [M_SMALL], "pipe"),
    (33, "Monocle", "open", "open", [M_SMALL], "monocle"),
    (34, "Eyepatch", "patch", "open", [M_SMILE], None),
    (35, "Mustache", "open", "open", [M_SMALL], "mustache"),
]
NFRAMES = {f[0]: (3 if f[0] in (1, 7, 8, 10, 12, 16, 26, 31, 32) else 2) for f in FACES}


def mark(px, kind, f, ey):
    if kind == "z":
        blit(px, Z_BIG, 100, 22 - f * 2)
        if f >= 1:
            blit(px, Z_SMALL, 108, 14 - f)
    elif kind in ("sparkles", "sparkles_small"):
        g = SPARKLE if (f % 2 == 0) == (kind == "sparkles") else SPARKLE_SMALL
        blitc(px, g, 22, ey - 8)
        blitc(px, g, 106, ey - 8)
    elif kind == "hearts":
        blitc(px, MINI_HEART, 104, ey - 10 - f % 2)
    elif kind == "sweat":
        blit(px, SWEAT, 100, ey - 12 + f % 2)
    elif kind == "thought":
        n = f % 3 + 1
        for x, y, r in [(99, 19, 1), (103, 15, 2), (108, 10, 3)][:n]:
            for yy in range(y - r, y + r + 1):
                for xx in range(x - r, x + r + 1):
                    if (xx - x) ** 2 + (yy - y) ** 2 <= r * r + 0.5:
                        px[xx, yy] = 1
    elif kind == "blush":
        blitc(px, BLUSH, LX - 6, 38)
        blitc(px, BLUSH, RX + 6, 38)
    elif kind == "question":
        blit(px, QUESTION, 101, 12 - f % 2)
    elif kind == "tears":
        for cx, o in ((LX - 7, 0), (RX + 7, 1)):
            blitc(px, TEAR, cx, ey + 15 + ((f + o) % 3) * 2)
    elif kind == "tear_one":
        blitc(px, TEAR, RX + 7, ey + 15 + f % 2)
    elif kind == "glasses":
        for cx in (LX, RX):
            ellipse_ring(px, cx, ey, 14, 15, 2)
        for x in range(LX + 14, RX - 13):
            px[x, ey - 4] = 1
            px[x, ey - 3] = 1
    elif kind == "monocle":
        ellipse_ring(px, RX, ey, 14, 15, 2)
        for i in range(8):
            px[RX + 11 + i // 2, ey + 12 + i * 2] = 1
    elif kind == "cigar":
        blit(px, CIGAR, 70, MY - 2)
        for i in range(4):
            sx = 86 + round(1.6 * math.sin(i * 1.5 + f * 1.4))
            px[sx, MY - 5 - i * 2] = 1
            px[sx + 1, MY - 5 - i * 2] = 1
    elif kind == "pipe":
        blit(px, PIPE, 69, MY - 3)
        r = 1 + f % 3
        cx, cy = 80, MY - 7 - r * 2
        ellipse_ring(px, cx, cy, r + 1, r + 1, 1)
    elif kind == "mustache":
        blitc(px, MUSTACHE, 64, 45)


def gender(px, g, face, ey, mouth_y):
    le, re, mk = face[2], face[3], face[5]
    if g == "girl":
        low = {"happy": 6, "closed": 9}
        if le not in ("shades", "patch") and mk != "glasses":
            blit(px, LASH, LX - 16, ey - 9 + low.get(le, 0), mirror=False)
        if re != "shades" and mk not in ("glasses", "monocle"):
            blit(px, LASH, RX + 9, ey - 9 + low.get(re, 0), mirror=True)
        blitc(px, BOW, 106, 6)
    elif g == "boy":
        blitc(px, BOW, 64, 60)
        blitc(px, TUFT, LX - 2, 8)


def girl_mouth(m):
    return {id(M_SMILE): M_SMILE_FULL, id(M_SMALL): M_SMALL_FULL}.get(id(m), m)


def render(face, f=0, g="none", dx=0, dy=0, blink=False, bounce=0):
    img = Image.new("1", (W, H), 0)
    px = img.load()
    ey = EY - bounce
    st = {"f": f, "dx": dx, "dy": dy, "blink": blink}
    eye(px, face[2], LX, ey, "L", st)
    eye(px, face[3], RX, ey, "R", st)
    blitc(px, NOSE, 64, NY)
    m = face[4][f % len(face[4])]
    if g == "girl":
        m = girl_mouth(m)
    my = MY + (1 if face[5] == "mustache" else 0)
    blitc(px, m, 64, my)
    if face[5]:
        mark(px, face[5], f, ey)
    gender(px, g, face, ey, my)
    return img


# ============================================================ output
ON, DIM, BG = (226, 240, 255), (16, 20, 28), (6, 8, 12)


def oled(img, s=4):
    out = Image.new("RGB", (W * s, H * s), BG)
    d, p = ImageDraw.Draw(out), img.load()
    for y in range(H):
        for x in range(W):
            d.rectangle([x * s, y * s, x * s + s - 2, y * s + s - 2], fill=ON if p[x, y] else DIM)
    return out


def slug(face):
    return f"{face[0]:02d}_{face[1].lower().replace('-', '_')}"


def font(n):
    return ImageFont.load_default(size=n)


def sheet(g, path, s=3, cols=6):
    tw, th, pad, lab, top = W * s, H * s, 18, 34, 70
    rows = math.ceil(len(FACES) / cols)
    S = Image.new("RGB", (cols * (tw + pad) + pad, top + rows * (th + lab + pad) + pad), (24, 26, 32))
    d = ImageDraw.Draw(S)
    lbl = {"none": "no gender extras", "girl": "Gender: Girl", "boy": "Gender: Boy"}[g]
    d.text((pad, 20), f"Pocket Reo v3 sprite faces  -  128x64 OLED  -  {lbl}", fill=(235, 235, 240), font=font(30))
    for i, face in enumerate(FACES):
        x, y = pad + (i % cols) * (tw + pad), top + (i // cols) * (th + lab + pad)
        S.paste(oled(render(face, 0, g), s), (x, y))
        d.text((x + 2, y + th + 6), f"{face[0]:>2}  {face[1]}", fill=(200, 205, 215), font=font(22))
    S.save(path)


def anim(face, g="none"):
    look = [(0, 0), (-2, 0), (0, 0), (2, 0), (0, -2), (0, 0)]
    fr = []
    for i in range(40):
        t = i * 105
        f = (t // 300) % NFRAMES[face[0]]
        dx, dy = look[(t // 700) % len(look)]
        blink = t < 170 or 3800 <= t < 3970
        bounce = 2 if 200 <= t < 700 else 0
        fr.append(oled(render(face, f, g, dx, dy, blink, bounce), 4))
    return fr


def to_xbm(g, name):
    w, h = len(g[0]), len(g)
    data = []
    for r in g:
        for xb in range(0, w, 8):
            b = 0
            for k in range(8):
                if xb + k < w and r[xb + k] == "#":
                    b |= 1 << k
            data.append(b)
    body = ", ".join(f"0x{b:02x}" for b in data)
    return f"#define {name.upper()}_W {w}\n#define {name.upper()}_H {h}\nstatic const unsigned char {name}[] U8X8_PROGMEM = {{{body}}};\n\n"


if __name__ == "__main__":
    for sub in ("png", "gif", "raw"):
        os.makedirs(os.path.join(OUT, sub), exist_ok=True)
    for face in FACES:
        img = render(face)
        img.save(os.path.join(OUT, "raw", slug(face) + ".png"))
        oled(img).save(os.path.join(OUT, "png", slug(face) + ".png"))
        fr = anim(face)
        fr[0].save(os.path.join(OUT, "gif", slug(face) + ".gif"), save_all=True,
                   append_images=fr[1:], duration=105, loop=0)
    for g in ("none", "girl", "boy"):
        sheet(g, os.path.join(OUT, f"sheet_{g}.png"))
    parts = {k: v for k, v in globals().items() if isinstance(v, list) and v and isinstance(v[0], str)
             and k.isupper() and k != "FACES"}
    with open(os.path.join(OUT, "reo_sprites_xbm.h"), "w") as fh:
        fh.write("// Pocket Reo v3 sprite parts - generated by reo_sprites.py\n#pragma once\n#include <U8g2lib.h>\n\n")
        for k, v in parts.items():
            fh.write(to_xbm(v, "spr_" + k.lower()))
    print("done", len(parts), "parts")
