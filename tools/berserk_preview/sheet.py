"""Draws side-view and front-view stick figures of the Berserker poses (BerserkDump output). Usage: python3 sheet.py dump.txt out.png [filter]"""
import sys
from PIL import Image, ImageDraw

# indices: 0 pel,1 chest,2 neckA,3 head,4 headTop,5 rArm,6 rFore,7 rWr,8 rTip,9 lArm,10 lFore,11 lWr,12 lTip,13 rHip,14 rKnee,15 rAnk,16 lHip,17 lKnee,18 lAnk,19 face,20 chin
LINKS = [(0, 1), (1, 2), (2, 3), (3, 4), (1, 5), (5, 6), (6, 7), (7, 8), (1, 9), (9, 10), (10, 11), (11, 12), (0, 13), (13, 14), (14, 15), (0, 16), (16, 17), (17, 18), (3, 19), (3, 20)]
flt = sys.argv[3] if len(sys.argv) > 3 else ""
ZOOM = float(sys.argv[4]) if len(sys.argv) > 4 else 1.0
COLS = int(sys.argv[5]) if len(sys.argv) > 5 else 8
rows = [l.split() for l in open(sys.argv[1]) if l.strip() and flt in l.split()[0]]
S = 2.6 * ZOOM
W, H = int(190 * ZOOM), int(190 * ZOOM)
cols = COLS
n = len(rows)
img = Image.new("RGB", (W * cols, H * ((n + cols - 1) // cols) * 2), (20, 22, 28))
d = ImageDraw.Draw(img)
for i, r in enumerate(rows):
    name, t, mouth = r[0], r[1], r[2]
    pts = [tuple(float(v) for v in tok.split(",")) for tok in r[3:]]
    cx, cy = i % cols, (i // cols) * 2
    for view in (0, 1):
        ox, oy = cx * W, (cy + view) * H
        ground = oy + H - int(22 * ZOOM)
        def pt(p):
            u = (-p[2]) if view == 0 else p[0]
            return (ox + W * 0.45 + u * S, ground + (p[1] - 24) * S)
        d.line([(ox + 4, ground), (ox + W - 4, ground)], fill=(110, 110, 110))
        for a, b in LINKS:
            col = (210, 210, 210)
            if view == 0 and a in (5, 6, 7) or a == 7: col = (255, 150, 90)
            if a in (3,) and b in (19, 20): col = (255, 90, 90)
            d.line([pt(pts[a]), pt(pts[b])], fill=col, width=2)
        x, y = pt(pts[3])
        d.ellipse([x - 3, y - 3, x + 3, y + 3], outline=(120, 200, 255))
        d.text((ox + 4, oy + 3), f"{name} {t} {mouth}" if view == 0 else "front", fill=(240, 240, 240))
img.save(sys.argv[2])
print("saved", sys.argv[2], len(rows), "frames")
