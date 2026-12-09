#!/usr/bin/env python3
"""Checks the generated entity texture against the reference skin image.

Usage: python3 tools/verify_skin.py [reference.png]
Decodes the reference front/back views (16x32 skin pixels, ~10 screen px each), then compares:
  * head front  (base layer + crown layer composited) with reference rows 0-7
  * head back   with reference rows 0-7
  * torso / arm / leg faces with the reference body colour
Exits non-zero when anything differs by more than 4 per channel. Also writes tools/skin_compare.png.
"""
import os, sys
import numpy as np
from PIL import Image

ROOT = os.path.join(os.path.dirname(os.path.abspath(__file__)), "..")
REF = sys.argv[1] if len(sys.argv) > 1 else os.path.join(ROOT, "reference/wemmbu_skin_reference.png")
TEX = os.path.join(ROOT, "src/main/resources/assets/wemmbu_dweller/textures/entity/wemmbu_dweller.png")

ref = np.array(Image.open(REF).convert("RGB"))
tex = np.array(Image.open(TEX).convert("RGBA"))

def decode(x_left, x_right):
    cw, ch = (x_right + 1 - x_left) / 16, (530 - 208) / 32
    g = np.zeros((32, 16, 3), int)
    for r in range(32):
        for c in range(16):
            x, y = int(x_left + (c + .5) * cw), int(208 + (r + .5) * ch)
            g[r, c] = np.median(ref[y - 2:y + 3, x - 2:x + 3].reshape(-1, 3), axis=0)
    return g

front, back = decode(42, 200), decode(214, 372)

def composite(px, hat):
    out = px.copy().astype(int)
    a = hat[..., 3:4] / 255.0
    return (out[..., :3] * (1 - a) + hat[..., :3] * a).astype(int)

base_front = tex[8:16, 8:16, :]            # head front rows 0-7
hat_front = tex[100 + 8:100 + 16, 8:16, :]
comp_front = np.where(hat_front[..., 3:4] > 0, hat_front[..., :3], base_front[..., :3]).astype(int)
base_back = tex[8:16, 24:32, :3].astype(int)

ref_head_front = front[0:8, 4:12]
ref_head_back = back[0:8, 4:12]

def report(name, a, b):
    diff = np.abs(a - b).max(axis=-1)
    bad = np.argwhere(diff > 4)
    print(f"{name:34s} {a.shape[0]*a.shape[1]-len(bad)}/{a.shape[0]*a.shape[1]} pixels match")
    for r, c in bad[:10]:
        print("   mismatch at", (c, r), "ref", tuple(b[r, c]), "tex", tuple(a[r, c]))
    return len(bad)

errors = 0
errors += report("head front (base+crown) vs ref", comp_front, ref_head_front)
errors += report("head back vs ref", base_back, ref_head_back)

purple = np.array([131, 0, 203])
def flat(name, region):
    global errors
    diff = np.abs(region[..., :3].astype(int) - purple).max(axis=-1)
    bad = int((diff > 4).sum())
    print(f"{name:34s} {diff.size - bad}/{diff.size} pixels are reference purple")
    errors += bad

flat("torso front/back (0,20 box)", np.concatenate([tex[23:41, 3:9].reshape(-1, 4), tex[23:41, 12:18].reshape(-1, 4)]))
flat("legs front", np.concatenate([tex[23:41, 43:46].reshape(-1, 4), tex[23:41, 59:62].reshape(-1, 4)]))
flat("arms front", np.concatenate([tex[46:59, 2:4].reshape(-1, 4), tex[46:59, 18:20].reshape(-1, 4)]))

# side-by-side picture: reference head, texture head
scale = 24
a = np.kron(ref_head_front.astype(np.uint8), np.ones((scale, scale, 1), np.uint8))
b = np.kron(comp_front.astype(np.uint8), np.ones((scale, scale, 1), np.uint8))
Image.fromarray(np.concatenate([a, np.zeros((a.shape[0], 12, 3), np.uint8), b], axis=1)).save(os.path.join(ROOT, "tools/skin_compare.png"))
print("comparison image: tools/skin_compare.png (left reference, right generated)")
print("RESULT:", "PASS" if errors == 0 else f"FAIL ({errors} differing pixels)")
sys.exit(1 if errors else 0)
