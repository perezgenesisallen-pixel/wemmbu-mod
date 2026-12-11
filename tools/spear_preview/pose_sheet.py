"""Draws side and front stick-figure views of the Dweller holding the spear in several poses (from PoseDump output).
Usage: python3 tools/spear_preview/pose_sheet.py dump.txt out.png"""
import sys
from PIL import Image, ImageDraw

LINKS = [(0, 1), (1, 2), (2, 3), (3, 4), (1, 5), (5, 6), (6, 7), (1, 8), (8, 9), (9, 10), (0, 11), (11, 12), (12, 13), (0, 14), (14, 15), (15, 16)]
rows = [l.split() for l in open(sys.argv[1]) if l.strip()]
S = 4.2
W, H = 330, 340
img = Image.new("RGB", (W * 5, H * 4), (20, 22, 28))
d = ImageDraw.Draw(img)
for i, r in enumerate(rows):
    label = " ".join(r[:4])
    pts = [tuple(float(v) for v in tok.split(",")) for tok in r[4:]]
    for view in range(2):
        ox = (i % 5) * W + 40 + view * 150
        oy = (i // 5) * 2 * H // 2 + (0 if view == 0 else 0)
        oy = (i // 5) * H * 2 + 0
        base = oy + (H - 20) if True else 0
        def pt(p):
            a = -p[2] if view == 0 else -p[0]          # side view: forward to the right; front view: entity's left to the right
            return (ox + 60 + a * S, oy + H * 0.5 + (p[1] - 24) * S + 120)
        # ground
        d.line([(ox, pt((0, 24, 0))[1]), (ox + 140, pt((0, 24, 0))[1])], fill=(70, 70, 70))
        for a, b in LINKS:
            d.line([pt(pts[a]), pt(pts[b])], fill=(200, 200, 200), width=2)
        g, tip, butt = pts[17], pts[18], pts[19]
        d.line([pt(butt), pt(tip)], fill=(80, 240, 240), width=3)
        gx, gy = pt(g)
        d.ellipse([gx - 3, gy - 3, gx + 3, gy + 3], outline=(255, 120, 120))
    d.text(((i % 5) * W + 6, (i // 5) * H * 2 + 4), label, fill=(240, 240, 240))
img.save(sys.argv[2])
print("saved", sys.argv[2])
