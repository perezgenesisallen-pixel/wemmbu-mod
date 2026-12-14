import sys, numpy as np
from PIL import Image, ImageDraw
import os
TEX = os.path.join(os.path.dirname(os.path.abspath(__file__)), "..", "..", "src", "main", "resources", "assets", "wemmbu_dweller", "textures", "entity", "wemmbu_dweller.png")
tex = np.array(Image.open(TEX).convert("RGBA")).astype(float)
S = 24
def base_face():
    # head front: base layer (8,8) 8x9, crown layer (8,108) over it
    f = tex[8:17, 8:16, :3].copy()
    hat = tex[108:117, 8:16, :]
    a = hat[..., 3:4] / 255.0
    f = f * (1 - a) + hat[..., :3] * a
    return f
BASE = base_face()
BELOW = 8          # extra rows under the chin: the neck, the collarbone line and the shoulder plates are drawn for reference, so a mouth reaching below the chin can be judged
SKINC = np.array([131.0, 0.0, 203.0])
def render(rects, jd=0.0, jw=1.0):
    H, W = (9 + BELOW) * S, 8 * S
    img = np.zeros((H, W, 3)); img[:] = (24, 24, 32)
    def topx(x, y): return (x + 4) * S, (y + 9) * S
    def fill(x0, y0, x1, y1, col):
        px0, py0 = topx(x0, y0); px1, py1 = topx(x1, y1)
        a, b, c, d = max(0, int(round(px0))), max(0, int(round(py0))), min(W, int(round(px1))), min(H, int(round(py1)))
        if c > a and d > b: img[b:d, a:c] = col
    # reference body below the chin (head-local px): neck, chest top, shoulder plates (chest top is at y = +6, the left plate pokes up to +5)
    fill(-1.0, 0.0, 1.0, 3.0, (70, 28, 96))
    fill(-1.5, 3.0, 1.5, 6.0, (62, 24, 86))
    fill(-3.0, 6.0, 3.0, 9.0, (80, 36, 108)); fill(-4.0, 6.0, -2.0, 8.0, (70, 30, 96)); fill(1.0, 5.0, 4.0, 7.0, (88, 40, 116))
    # the dropped jaw (front face), narrower while it drops
    fill(-3.0 * jw, -1.0 + jd, 3.0 * jw, 2.0 + jd, SKINC)
    for y in range(9 * S):
        for x in range(W):
            img[y, x] = BASE[y // S, x // S]
    for r in rects:
        k, x0, y0, x1, y1, cr, cg, cb, ca, u0, v0, u1, v1 = r
        px0, py0 = topx(x0, y0); px1, py1 = topx(x1, y1)
        ix0, iy0, ix1, iy1 = int(round(px0)), int(round(py0)), int(round(px1)), int(round(py1))
        ix0c, ix1c = max(0, ix0), min(W, ix1); iy0c, iy1c = max(0, iy0), min(H, iy1)
        if ix1c <= ix0c or iy1c <= iy0c: continue
        col = np.array([cr, cg, cb]) * 255
        if k == 0:
            img[iy0c:iy1c, ix0c:ix1c] = img[iy0c:iy1c, ix0c:ix1c] * (1 - ca) + col * ca
        elif k == 1:
            img[iy0c:iy1c, ix0c:ix1c] = np.minimum(255, img[iy0c:iy1c, ix0c:ix1c] + col * ca)
        else:
            row = int(round(v0 * 128)) - 8
            for xx in range(ix0c, ix1c):
                tx = min(7, max(0, int((xx - ix0) / max(1, (ix1 - ix0)) * 8)))
                img[iy0c:iy1c, xx] = BASE[row, tx]
    return img.clip(0, 255).astype(np.uint8)

frames = []
cur = None
for line in open(sys.argv[1]):
    if line.startswith("FRAME"):
        cur = {"label": line.strip(), "rects": []}
    elif line.startswith("R "):
        p = line.split(); cur["rects"].append([int(p[1])] + [float(v) for v in p[2:]])
    elif line.startswith("END"):
        frames.append(cur)
sel = sys.argv[3].split(",") if len(sys.argv) > 3 else None
if sel: frames = [f for f in frames if any(s in f["label"] for s in sel)]
cols = int(sys.argv[4]) if len(sys.argv) > 4 else 5
cell_w, cell_h = 8 * S + 10, (9 + BELOW) * S + 44
rows = (len(frames) + cols - 1) // cols
sheet = Image.new("RGB", (cols * cell_w, rows * cell_h), (20, 20, 28))
d = ImageDraw.Draw(sheet)
for i, fr in enumerate(frames):
    import re
    mj = re.search(r"jd=([-0-9.]+) jw=([-0-9.]+)", fr["label"])
    im = Image.fromarray(render(fr["rects"], float(mj.group(1)) if mj else 0.0, float(mj.group(2)) if mj else 1.0))
    cx, cy = (i % cols) * cell_w + 5, (i // cols) * cell_h + 40
    sheet.paste(im, (cx, cy))
    parts = fr["label"].split()
    d.text((cx, cy - 36), " ".join(parts[1:3]), fill=(255, 255, 255))
    d.text((cx, cy - 24), " ".join(parts[3:6]), fill=(190, 190, 210))
    d.text((cx, cy - 12), " ".join(parts[6:9]) + " " + " ".join(p for p in parts if p.startswith(("rage", "red=", "mouth", "jd"))), fill=(190, 190, 210))
sheet.save(sys.argv[2])
print(len(frames), "frames ->", sys.argv[2])
