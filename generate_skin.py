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


# ---------------------------------------------------------------- skin parts
box_uv(0, 0, 8, 9, 8, PURPLE)                 # head (8x9x8)
box_uv(36, 0, 6, 3, 6, PURPLE, top=PAL["g"])  # jaw: purple outside, dark inside the open mouth
box_uv(0, 20, 6, 18, 3, PURPLE)               # torso
box_uv(72, 20, 3, 10, 1, PURPLE)              # cloth strips (same purple)
box_uv(72, 32, 3, 8, 1, PURPLE)
box_uv(40, 20, 3, 18, 3, PURPLE)              # legs
box_uv(56, 20, 3, 18, 3, PURPLE)
for u in (0, 16, 32, 48):                     # arms / forearms
    box_uv(u, 44, 2, 13, 2, PURPLE)
box_uv(80, 44, 3, 3, 3, PURPLE)               # hands
box_uv(96, 44, 3, 3, 3, PURPLE)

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

# ---------------------------------------------------------------- flail (weapon, not part of the skin)
RUST, METAL, WOOD = (70, 52, 48), (66, 68, 76), (58, 40, 36)

def noisy(x0, y0, w, h, base, var):
    for y in range(y0, y0 + h):
        for x in range(x0, x0 + w):
            n = int(rng.integers(-var, var + 1))
            px[x, y] = (max(0, min(255, base[0] + n)), max(0, min(255, base[1] + n)), max(0, min(255, base[2] + n)), 255)

def noisy_box(u, v, w, h, d, base, var):
    noisy(u + d, v, w, d, base, var); noisy(u + d + w, v, w, d, base, var)
    noisy(u, v + d, d, h, base, var); noisy(u + d, v + d, w, h, base, var)
    noisy(u + d + w, v + d, d, h, base, var); noisy(u + 2 * d + w, v + d, w, h, base, var)

noisy_box(0, 64, 1, 8, 1, (48, 36, 34), 6)    # handle
noisy_box(8, 64, 1, 7, 1, WOOD, 6)            # crooked section
noisy_box(16, 64, 2, 4, 1, METAL, 10)         # link A
noisy_box(24, 64, 1, 4, 2, METAL, 10)         # link B
noisy_box(0, 80, 6, 6, 6, RUST, 14)           # ball
noisy_box(32, 80, 1, 3, 1, (84, 80, 86), 8)   # spikes
noisy_box(40, 80, 3, 1, 1, (84, 80, 86), 8)
noisy_box(40, 84, 1, 1, 3, (84, 80, 86), 8)
for _ in range(40):                            # glowing cracks on the ball
    x, y = int(rng.integers(0, 24)), int(rng.integers(80, 92))
    if px[x, y][3] and rng.random() < .5:
        gx[x, y] = (150, 70, 255, 200)

img.save(os.path.join(TEX_DIR, "wemmbu_dweller.png"))
glow.save(os.path.join(TEX_DIR, "wemmbu_dweller_glow.png"))
glow_face.save(os.path.join(TEX_DIR, "wemmbu_dweller_glow_face.png"))
print("textures written to", TEX_DIR)
