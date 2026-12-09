#!/usr/bin/env python3
"""Checks the UV layout: no two cuboids overlap on the 128x128 sheet, everything fits, and every cube with literal
numbers in WemmbuDwellerModel.java has the same (u, v, w, h, d) as the texture generator expects."""
import os, re, sys, importlib.util
ROOT = os.path.join(os.path.dirname(os.path.abspath(__file__)), "..")
src = open(os.path.join(ROOT, "tools/generate_skin.py")).read()
start = src.index("BOXES = ["); end = src.index("BOX_BY_NAME")
ns = {}
exec(src[start:end], ns)
boxes = ns["BOXES"] + [ns["HAT"]]

def rect(b):
    _, u, v, w, h, d, _k = b
    return u, v, u + 2 * d + 2 * w, v + d + h

errors = 0
for i, a in enumerate(boxes):
    ax0, ay0, ax1, ay1 = rect(a)
    if ax1 > 128 or ay1 > 128:
        print("OUT OF SHEET", a[0], (ax0, ay0, ax1, ay1)); errors += 1
    for b in boxes[i + 1:]:
        bx0, by0, bx1, by1 = rect(b)
        if ax0 < bx1 and bx0 < ax1 and ay0 < by1 and by0 < ay1:
            print("OVERLAP", a[0], b[0], rect(a), rect(b)); errors += 1

java = open(os.path.join(ROOT, "src/main/java/com/wemmbudweller/client/model/WemmbuDwellerModel.java")).read()
lit = set()
for m in re.finditer(r"texOffs\((\d+),\s*(\d+)\)\s*\.addBox\(\s*-?[\d.]+F?,\s*-?[\d.]+F?,\s*-?[\d.]+F?,\s*(\d+),\s*(\d+),\s*(\d+)", java):
    lit.add(tuple(int(x) for x in m.groups()))
want = {(b[1], b[2], b[3], b[4], b[5]) for b in boxes}
for t in sorted(lit - want):
    print("Java cube not in texture layout:", t); errors += 1
print(f"{len(boxes)} texture boxes, {len(lit)} literal Java cubes checked")
print("UV RESULT:", "PASS" if not errors else f"FAIL ({errors})")
sys.exit(1 if errors else 0)
