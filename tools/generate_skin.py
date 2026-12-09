#!/usr/bin/env python3
"""Builds the Wemmbu Dweller entity textures from the supplied reference skin.

The reference (reference/wemmbu_skin_reference.png) is a front/back view of Wemmbu's skin:
flat purple (131,0,203) everywhere, a gold crown with a magenta gem, two black side eyes and
a black U-shaped smile. The 16x32 pixel grids below were decoded from that image
(tools/verify_skin.py re-decodes the image and checks the generated texture against it).

The horror model has its own UV layout (128x128, see WemmbuDwellerModel.createBodyLayer),
so the reference pixels are mapped onto it:
  * head front  <- reference front head rows 0-7 (+1 extra chin row in the base purple)
  * head back   <- reference back head rows 0-7
  * crown       <- separate outset "hat" box (UV at 0,100), exactly like a skin's second layer
  * everything else flat reference purple
Only the flail (a weapon, not part of the skin) keeps its own rusty-metal look.

Usage: python3 tools/generate_skin.py        (from the project root)
"""
import os
import numpy as np
from PIL import Image

ROOT = os.path.join(os.path.dirname(os.path.abspath(__file__)), "..")
TEX_DIR = os.path.join(ROOT, "src/main/resources/assets/wemmbu_dweller/textures/entity")
os.makedirs(TEX_DIR, exist_ok=True)

# palette decoded from the reference
PAL = {
    "d": (131, 0, 203),   # main purple
    "h": (131, 0, 200), "j": (131, 0, 204), "k": (132, 0, 204),   # near-identical purple variants in the reference
    "b": (49, 0, 75),     # dark purple crown shadow pixels
    "c": (190, 179, 20),  # gold
    "e": (191, 178, 20),  # gold
    "f": (207, 0, 242),   # crown gem
    "g": (33, 0, 40),     # eyes / mouth
    "i": (33, 0, 43),     # mouth
}
PURPLE = PAL["d"]

# Head 8x8 as seen from the front and from the back (decoded from the reference, head columns 4-11).
HEAD_FRONT = [
    "bcdeedcb",
    "eccffeee",
    "dddddddd",
    "dddddddd",
    "gddddddg",
    "hdiddgjd",
    "ddgiigkd",
    "dddddddd",
]
HEAD_BACK = [
    "hddddddd",
    "hddddddd",
    "dddddddd",
    "dddddddd",
    "dddddddd",
    "dddddddd",
    "dddddddd",
    "dddddddd",
]
CROWN_ROWS = 2  # crown lives on rows 0-1 of the head front

SIZE = 128
img = Image.new("RGBA", (SIZE, SIZE), (0, 0, 0, 0))
glow = Image.new("RGBA", (SIZE, SIZE), (0, 0, 0, 0))       # always-on glow: crown gem + flail cracks
glow_face = Image.new("RGBA", (SIZE, SIZE), (0, 0, 0, 0))  # eyes + mouth, only shown while hunting / glitching
px, gx, fx = img.load(), glow.load(), glow_face.load()
rng = np.random.default_rng(2026)


def rect(x0, y0, w, h, c):
    for y in range(y0, y0 + h):
        for x in range(x0, x0 + w):
            px[x, y] = (*c, 255)


def box_uv(u, v, w, h, d, c, top=None):
    """Fills all six faces of a cuboid using Minecraft's UV layout."""
    rect(u + d, v, w, d, top or c)          # top
    rect(u + d + w, v, w, d, c)             # bottom
    rect(u, v + d, d, h, c)                 # right
    rect(u + d, v + d, w, h, c)             # front
    rect(u + d + w, v + d, d, h, c)         # left
    rect(u + 2 * d + w, v + d, w, h, c)     # back


# ---------------------------------------------------------------- UV layout
# (name, u, v, w, h, d, kind). Must match WemmbuDwellerModel.createBodyLayer; tools/check_uv.py verifies that
# every box exists in the Java file and that no two boxes overlap on the 128x128 sheet.
BOXES = [
    ("head", 0, 0, 8, 9, 8, "head"), ("jaw", 36, 0, 6, 3, 6, "jaw"),
    ("pelvis", 0, 20, 6, 3, 3, "skin"), ("waist", 20, 20, 5, 6, 3, "skin"), ("chest", 40, 20, 6, 9, 3, "skin"),
    ("hump", 60, 20, 4, 4, 2, "skin"), ("plate_r", 76, 20, 4, 2, 4, "plate"), ("plate_l", 94, 20, 5, 2, 4, "plate"),
    ("rag_a", 0, 32, 3, 10, 1, "cloth"), ("rag_b", 10, 32, 3, 8, 1, "cloth"), ("cape", 20, 32, 5, 12, 1, "cloth"),
    ("knot", 34, 32, 1, 2, 1, "bone"), ("neck_a", 40, 34, 3, 3, 3, "skin"), ("neck_b", 54, 34, 2, 3, 2, "skin"),
    ("cheek", 64, 34, 1, 3, 3, "skin"), ("skull_lump", 72, 34, 3, 3, 1, "skin"),
    ("thigh_r", 0, 46, 3, 12, 2, "skin"), ("thigh_l", 12, 46, 3, 12, 2, "skin"),
    ("shin_r", 24, 46, 2, 13, 2, "skin"), ("shin_l", 34, 46, 2, 13, 2, "skin"),
    ("foot_r", 44, 46, 3, 2, 7, "skin"), ("foot_l", 66, 46, 3, 2, 7, "skin"), ("knee", 88, 46, 3, 3, 2, "plate"),
    ("arm_r", 0, 62, 2, 11, 2, "skin"), ("arm_l", 10, 62, 2, 11, 2, "skin"),
    ("fore_r", 20, 62, 2, 12, 2, "skin"), ("fore_l", 30, 62, 2, 12, 2, "skin"), ("elbow", 40, 62, 1, 2, 1, "bone"),
    ("palm_r", 44, 62, 4, 3, 2, "skin"), ("palm_l", 58, 62, 4, 3, 2, "skin"),
    ("finger_a", 72, 62, 1, 4, 1, "bone"), ("finger_b", 78, 62, 1, 3, 1, "bone"), ("thumb_b", 84, 62, 1, 2, 1, "bone"),
    ("handle1", 0, 80, 1, 10, 1, "wood"), ("handle2", 6, 80, 1, 6, 1, "wood"), ("band", 12, 80, 2, 1, 2, "metal"),
    ("link_a", 20, 80, 2, 4, 1, "metal"), ("link_b", 28, 80, 1, 4, 2, "metal"), ("ball", 36, 80, 7, 7, 7, "rust"),
    ("spike_v", 66, 80, 1, 3, 1, "spike"), ("spike_h", 72, 80, 3, 1, 1, "spike"), ("spike_z", 82, 80, 1, 1, 3, "spike"),
]
HAT = ("hat", 0, 100, 8, 9, 8, "hat")
BOX_BY_NAME = {b[0]: b for b in BOXES}

METAL_C, RUST_C, WOOD_C = (66, 68, 76), (70, 52, 48), (58, 40, 36)


def faces(u, v, w, h, d):
    """The six faces of a box in Minecraft UV layout as (name, x, y, width, height)."""
    return [("top", u + d, v, w, d), ("bottom", u + d + w, v, w, d), ("right", u, v + d, d, h),
            ("front", u + d, v + d, w, h), ("left", u + d + w, v + d, d, h), ("back", u + 2 * d + w, v + d, w, h)]


def clampc(c):
    return tuple(max(0, min(255, int(x))) for x in c)


def paint_box(box):
    name, u, v, w, h, d, kind = box
    base = {"skin": PURPLE, "head": PURPLE, "jaw": PURPLE, "plate": (104, 0, 166), "cloth": (112, 0, 176),
            "bone": (150, 36, 214), "wood": (52, 38, 34), "metal": METAL_C, "rust": RUST_C, "spike": (84, 80, 86)}[kind]
    for fname, x0, y0, fw, fh in faces(u, v, w, h, d):
        for y in range(y0, y0 + fh):
            for x in range(x0, x0 + fw):
                c = base
                if kind == "jaw" and fname == "top":
                    c = PAL["g"]                       # dark inside of the open mouth
                elif kind in ("skin", "plate", "cloth", "bone"):
                    n = int(rng.integers(-3, 4))        # subtle surface irregularity
                    c = (c[0] + n, c[1], c[2] + n * 2)
                    ry = y - y0
                    if kind == "skin" and fname in ("front", "back", "left", "right") and fh >= 6:
                        if ry % 6 == 5:                 # layered clothing seams: a darker stitched line every 6 px
                            c = (c[0] - 20, c[1], c[2] - 40)
                        elif ry % 6 == 0 and ry > 0:    # and a lighter fold right under it
                            c = (c[0] + 6, c[1], c[2] + 10)
                    if kind == "plate" and (x == x0 or y == y0):
                        c = (c[0] + 30, c[1] + 6, c[2] + 40)   # bevel highlight on shoulder / knee plates
                elif kind in ("wood", "metal", "rust", "spike"):
                    n = int(rng.integers(-12, 13)) if kind != "rust" else int(rng.integers(-16, 17))
                    c = (c[0] + n, c[1] + n, c[2] + n)
                    if kind == "wood" and (x + y) % 5 == 0:
                        c = (c[0] - 14, c[1] - 12, c[2] - 12)   # grain
                    if kind == "rust" and rng.random() < 0.12:
                        c = (150, 70, 30)                       # rust patches
                    if kind == "metal" and rng.random() < 0.1:
                        c = (30, 28, 34)                        # soot / damage
                if kind == "cloth" and fname in ("front", "back") and y >= y0 + fh - 2 and rng.random() < 0.5:
                    continue                                    # ragged, tattered hem (transparent pixels)
                px[x, y] = (*clampc(c), 255)


for _box in BOXES:
    paint_box(_box)

# head front face is at (8,8) size 8x9; head back at (24,8)
for r in range(8):
    for c in range(8):
        px[8 + c, 8 + r] = (*PAL[HEAD_FRONT[r][c]], 255)
        px[24 + c, 8 + r] = (*PAL[HEAD_BACK[r][c]], 255)
for c in range(8):                             # extra chin row of the taller horror head
    px[8 + c, 16] = (*PURPLE, 255)
    px[24 + c, 16] = (*PURPLE, 255)

# face glow (eyes + mouth), used in hunt mode / glitches
for (x, y) in [(0, 4), (7, 4), (2, 5), (5, 5), (2, 6), (3, 6), (4, 6), (5, 6)]:
    fx[8 + x, 8 + y] = (255, 245, 255, 255)

# ---------------------------------------------------------------- crown (outset hat box, UV at 0,100)
HAT_U, HAT_V = 0, 100
GOLD = PAL["c"]
# front face of the hat box: (HAT_U+8, HAT_V+8)
for r in range(CROWN_ROWS):
    for c in range(8):
        ch = HEAD_FRONT[r][c]
        if ch in "dhjk":
            continue                           # purple in the flat view = transparent hat pixel
        px[HAT_U + 8 + c, HAT_V + 8 + r] = (*PAL[ch], 255)
        if ch == "f":
            gx[HAT_U + 8 + c, HAT_V + 8 + r] = (*PAL["f"], 255)
# sides (reconstructed from the 3D render: band wraps 4px from the front, one spike, and a
# 1x2 gold tab at the back of the character's right side; mirrored on the left)
right_u, left_u = HAT_U, HAT_U + 16            # 'right' face region starts at u, 'left' at u+d+w
def hat_px(x, y):
    px[x, y] = (*GOLD, 255)
for c in range(4, 8):                          # right face: column 7 touches the front
    hat_px(right_u + c, HAT_V + 8 + 1)
hat_px(right_u + 5, HAT_V + 8)
hat_px(right_u + 0, HAT_V + 8 + 1); hat_px(right_u + 0, HAT_V + 8 + 2)
for c in range(0, 4):                          # left face: column 0 touches the front
    hat_px(left_u + c, HAT_V + 8 + 1)
hat_px(left_u + 2, HAT_V + 8)
hat_px(left_u + 7, HAT_V + 8 + 1); hat_px(left_u + 7, HAT_V + 8 + 2)
# back / top / bottom of the crown box stay transparent (the back view shows no crown)

# ---------------------------------------------------------------- glowing cracks on the flail head
ball = BOX_BY_NAME["ball"]
for _ in range(60):
    x, y = int(rng.integers(ball[1], ball[1] + 28)), int(rng.integers(ball[2], ball[2] + 14))
    if px[x, y][3] and rng.random() < .5:
        gx[x, y] = (150, 70, 255, 200)

img.save(os.path.join(TEX_DIR, "wemmbu_dweller.png"))
glow.save(os.path.join(TEX_DIR, "wemmbu_dweller_glow.png"))
glow_face.save(os.path.join(TEX_DIR, "wemmbu_dweller_glow_face.png"))
print("textures written to", TEX_DIR)
