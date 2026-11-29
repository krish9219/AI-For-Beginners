"""Pocket Reo - hand-drawn pixel sprite prototype (method B).

Each eye / mouth / nose is a hand-made pixel grid ('#' = lit pixel). The face
is assembled from parts, so blink and look-around still work in firmware.
The grids can be redrawn in any pixel editor (Piskel, Aseprite, Lospec) and
re-exported; to_xbm() turns them into U8g2 drawXBMP() arrays.
"""
import os, sys
from PIL import Image, ImageDraw
sys.path.insert(0, os.path.join(os.path.dirname(os.path.abspath(__file__)), ".."))
from render_faces import oled

OUT = os.path.dirname(os.path.abspath(__file__))

EYE_OPEN = """
......########......
....############....
...##############...
..######....######..
.####..........####.
.###............###.
###...##.........###
###..####........###
###..####........###
###...##.........###
###..............###
###..............###
###..............###
###..............###
###...........##.###
###...........##.###
.###............###.
.####..........####.
..######....######..
...##############...
....############....
......########......"""

# looking up-right: pupil (black) shifted, highlight follows
EYE_SHUT = """
.......######.......
.....##########.....
...####......####...
..###..........###..
.###............###.
.##..............##.
##................##"""

EYE_HEART = """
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
.........##........."""

SHADES = """
############################################################
############################################################
########################............########################
##..###..###############............##..###..###############
###..###..##############............###..###..##############
.###..###..############..............###..###..############.
.######################..............######################.
..####################................####################..
....################....................################....
.......##########..........................##########......."""

MOUTH_W = """
##.....#.....##
##....###....##
.##..##.##..##.
..####...####..
...##.....##..."""

MOUTH_SMILE = """
##..........##
###........###
.###......###.
..##########..
....######...."""

MOUTH_SMALL_SMILE = """
#........#
##......##
.########.
..######.."""

MOUTH_O = """
..####..
.######.
##....##
##....##
##....##
.######.
..####.."""

NOSE = """
######
.####.
..##.."""


def grid(s):
    return [r for r in s.strip("\n").split("\n")]


def blit(img, s, cx, cy, mirror=False):
    rows = grid(s)
    h, w = len(rows), max(len(r) for r in rows)
    x0, y0 = cx - w // 2, cy - h // 2
    px = img.load()
    for j, r in enumerate(rows):
        if mirror:
            r = r[::-1]
        for i, c in enumerate(r):
            if c == "#":
                px[x0 + i, y0 + j] = 1


LX, RX, EY, NY, MY = 42, 86, 24, 41, 51


def face(left, right, mouth, nose_y=NY, mirror_right=True):
    img = Image.new("1", (128, 64), 0)
    if left is SHADES:
        blit(img, SHADES, 64, EY + 1)
    else:
        blit(img, left, LX, EY if left is not EYE_SHUT else EY + 3)
        blit(img, right, RX, EY if right is not EYE_SHUT else EY + 3, mirror=mirror_right and right is EYE_OPEN and False)
    blit(img, NOSE, 64, nose_y)
    blit(img, mouth, 64, MY)
    return img


FACES = [
    ("White - Surprised", face(EYE_OPEN, EYE_OPEN, MOUTH_W)),
    ("Mint - Winking", face(EYE_OPEN, EYE_SHUT, MOUTH_W)),
    ("Pink - Love", face(EYE_HEART, EYE_HEART, MOUTH_SMILE)),
    ("Grey - Cool", face(SHADES, SHADES, MOUTH_SMALL_SMILE)),
    ("Blue - Surprised O", face(EYE_OPEN, EYE_OPEN, MOUTH_O)),
]


def to_xbm(img, name):
    """U8g2 drawXBMP array (LSB first, rows padded to bytes)."""
    w, h = img.size
    px, data = img.load(), []
    for y in range(h):
        for xb in range(0, w, 8):
            b = 0
            for k in range(8):
                if xb + k < w and px[xb + k, y]:
                    b |= 1 << k
            data.append(b)
    body = ",".join(f"0x{b:02x}" for b in data)
    return f"static const unsigned char {name}[] U8X8_PROGMEM = {{{body}}};\n"


if __name__ == "__main__":
    from PIL import ImageFont
    sc, pad, lab = 3, 16, 30
    S = Image.new("RGB", (5 * (128 * sc + pad) + pad, 64 * sc + lab + 2 * pad), (24, 26, 32))
    d = ImageDraw.Draw(S)
    xbm = []
    for i, (n, img) in enumerate(FACES):
        x = pad + i * (128 * sc + pad)
        S.paste(oled(img, sc), (x, pad))
        d.text((x + 2, pad + 64 * sc + 6), n, fill=(210, 215, 225), font=ImageFont.load_default(size=22))
        slug = n.split(" - ")[0].lower()
        oled(img, 4).save(os.path.join(OUT, f"sprite_{slug}.png"))
        xbm.append(to_xbm(img, f"face_{slug}"))
    S.save(os.path.join(OUT, "sprite_sheet.png"))
    open(os.path.join(OUT, "sprite_faces_xbm.h"), "w").write("".join(xbm))
    print("ok")
