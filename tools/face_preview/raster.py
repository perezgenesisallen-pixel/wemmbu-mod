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
def render(rects):
    H, W = 9 * S, 8 * S
    img = np.zeros((H, W, 3))
    for y in range(H):
        for x in range(W):
            img[y, x] = BASE[y // S, x // S]
    def topx(x, y): return (x + 4) * S, (y + 9) * S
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
cell_w, cell_h = 8 * S + 10, 9 * S + 44
rows = (len(frames) + cols - 1) // cols
sheet = Image.new("RGB", (cols * cell_w, rows * cell_h), (20, 20, 28))
d = ImageDraw.Draw(sheet)
for i, fr in enumerate(frames):
    im = Image.fromarray(render(fr["rects"]))
    cx, cy = (i % cols) * cell_w + 5, (i // cols) * cell_h + 40
    sheet.paste(im, (cx, cy))
    parts = fr["label"].split()
    d.text((cx, cy - 36), " ".join(parts[1:3]), fill=(255, 255, 255))
    d.text((cx, cy - 24), " ".join(parts[3:6]), fill=(190, 190, 210))
    d.text((cx, cy - 12), " ".join(parts[6:9]), fill=(190, 190, 210))
sheet.save(sys.argv[2])
print(len(frames), "frames ->", sys.argv[2])
