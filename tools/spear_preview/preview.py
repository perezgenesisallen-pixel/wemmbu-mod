"""Draws an offline preview (front + side view) of both spear models by parsing client/model/SpearModels.java.

Not a renderer of the game: flat shaded boxes coloured by material, only meant to check silhouettes and proportions.
Usage (repo root):  python3 tools/spear_preview/preview.py out.png
"""
import math, re, sys
from PIL import Image, ImageDraw

SRC = "src/main/java/com/wemmbudweller/client/model/SpearModels.java"
COL = {"SHAFT": (46, 72, 82), "CRYSTAL": (110, 235, 235), "TRIM": (80, 110, 120), "DARK": (60, 40, 120), "ACCENT": (230, 255, 255)}
COL_N = {"SHAFT": (40, 36, 48), "CRYSTAL": (84, 78, 92), "TRIM": (30, 26, 38), "DARK": (36, 20, 60), "ACCENT": (200, 110, 255)}


def num(s):
    return float(s.strip().rstrip("fF"))


def rot(rx, ry, rz):
    cx, sx, cy, sy, cz, sz = math.cos(rx), math.sin(rx), math.cos(ry), math.sin(ry), math.cos(rz), math.sin(rz)
    return [[cz * cy, cz * sy * sx - sz * cx, cz * sy * cx + sz * sx],
            [sz * cy, sz * sy * sx + cz * cx, sz * sy * cx - cz * sx],
            [-sy, cy * sx, cy * cx]]


def parse():
    text = open(SRC).read()
    sections = {"diamond": text[text.index("diamond()"):text.index("netherite()")], "netherite": text[text.index("netherite()"):]}
    out = {}
    for k, body in sections.items():
        parts = []
        for m in re.finditer(r'part\(r, "([^"]+)", M_(\w+),([^;]*)\);', body):
            v = [num(x) for x in m.group(3).split(",")]
            parts.append((m.group(1), m.group(2), v))
        out[k] = parts
    return out


def boxes(parts):
    res = []
    for name, mat, v in parts:
        ox, oy, oz, rx, ry, rz, x, y, z, w, h, d = v
        R = rot(rx, ry, rz)
        corners = []
        for cx in (x, x + w):
            for cy in (y, y + h):
                for cz in (z, z + d):
                    p = [R[i][0] * cx + R[i][1] * cy + R[i][2] * cz for i in range(3)]
                    corners.append((p[0] + ox, p[1] + oy, p[2] + oz))
        res.append((name, mat, corners))
    return res


def draw(img, bx, kind, view, ox, scale=7):
    d = ImageDraw.Draw(img)
    pal = COL if kind == "diamond" else COL_N
    gy = 120
    def pt(p):
        a = p[0] if view == "front" else p[2]
        return (ox + a * scale, 480 - (p[1] + 14) * scale)   # tip up
    for name, mat, cs in bx:
        pts = [pt(c) for c in cs]
        # convex hull of the projected corners
        hull = convex(pts)
        d.polygon(hull, fill=pal[mat], outline=(10, 10, 10))


def convex(pts):
    pts = sorted(set(pts))
    def cross(o, a, b):
        return (a[0] - o[0]) * (b[1] - o[1]) - (a[1] - o[1]) * (b[0] - o[0])
    lo = []
    for p in pts:
        while len(lo) >= 2 and cross(lo[-2], lo[-1], p) <= 0: lo.pop()
        lo.append(p)
    up = []
    for p in reversed(pts):
        while len(up) >= 2 and cross(up[-2], up[-1], p) <= 0: up.pop()
        up.append(p)
    return lo[:-1] + up[:-1]


def main():
    out = sys.argv[1] if len(sys.argv) > 1 else "spear_preview.png"
    data = parse()
    img = Image.new("RGB", (880, 500), (22, 24, 30))
    x = 110
    for kind in ("diamond", "netherite"):
        bx = boxes(data[kind])
        draw(img, bx, kind, "front", x, 7)
        draw(img, bx, kind, "side", x + 190, 7)
        ImageDraw.Draw(img).text((x, 10), kind + " (front | side)", fill=(230, 230, 230))
        x += 440
    img.save(out)
    print("saved", out, {k: len(v) for k, v in data.items()})


main()
