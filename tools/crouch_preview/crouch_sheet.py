"""Draws side-view stick figures of the Dweller for every posture depth (lowering row, then rising), with the hit box and the roof
that posture needs. Usage: python3 tools/crouch_preview/crouch_sheet.py dump.txt out.png"""
import sys
from PIL import Image, ImageDraw

LINKS = [(0, 1), (1, 2), (2, 3), (3, 4), (1, 5), (5, 6), (6, 7), (1, 8), (8, 9), (9, 10), (0, 11), (11, 12), (12, 13), (0, 14), (14, 15), (15, 16)]
rows = [l.split() for l in open(sys.argv[1]) if l.strip()]
S = 4.0
W, H = 200, 300
cols = 5
img = Image.new("RGB", (W * cols, H * ((len(rows) + cols - 1) // cols)), (20, 22, 28))
d = ImageDraw.Draw(img)
for i, r in enumerate(rows):
    hit = float(r[2].split("=")[1])
    pts = [tuple(float(v) for v in tok.split(",")) for tok in r[3:]]
    ox, oy = (i % cols) * W + 30, (i // cols) * H
    ground = oy + H - 30

    def pt(p):
        return (ox + 60 + (-p[2]) * S * 0.7, ground + (p[1] - 24) * S * 0.7)

    d.line([(ox - 20, ground), (ox + 150, ground)], fill=(110, 110, 110))
    top = ground - hit * 16 * S * 0.7
    d.rectangle([ox + 60 - 0.35 * 16 * S * 0.7, top, ox + 60 + 0.35 * 16 * S * 0.7, ground], outline=(90, 160, 90))
    d.line([(ox - 20, top), (ox + 150, top)], fill=(160, 80, 80))
    for a, b in LINKS:
        d.line([pt(pts[a]), pt(pts[b])], fill=(210, 210, 210), width=2)
    d.line([pt(pts[17]), pt(pts[18])], fill=(80, 240, 240), width=2)
    bx, by = pt(pts[19])
    d.ellipse([bx - 3, by - 3, bx + 3, by + 3], outline=(255, 160, 80))
    d.text((ox - 20, oy + 4), " ".join(r[:3]), fill=(240, 240, 240))
img.save(sys.argv[2])
print("saved", sys.argv[2])
