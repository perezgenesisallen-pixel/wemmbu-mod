#!/usr/bin/env python3
"""
Offline emulation of assets/wemmbu_dweller/shaders/program/sonic_warp.fsh (same maths, numpy instead of GLSL) on a synthetic test scene, to judge the size of
the warp at the different strengths and to check for NaNs / tearing. This is NOT a GLSL compile check: the shader itself is only ever compiled by the game.

usage: shader_preview.py <out.png> [W H]
"""
import sys
import numpy as np
from PIL import Image, ImageDraw, ImageFont

def fract(x):
    return x - np.floor(x)

def hash21(px, py):
    # vec3 p3 = fract(vec3(p.xyx) * 0.1031); p3 += dot(p3, p3.yzx + 33.33); return fract((p3.x + p3.y) * p3.z);
    p3x, p3y, p3z = fract(px * 0.1031), fract(py * 0.1031), fract(px * 0.1031)
    d = p3x * (p3y + 33.33) + p3y * (p3z + 33.33) + p3z * (p3x + 33.33)
    p3x, p3y, p3z = p3x + d, p3y + d, p3z + d
    return fract((p3x + p3y) * p3z)

def smoothstep(e0, e1, x):
    t = np.clip((x - e0) / (e1 - e0), 0.0, 1.0)
    return t * t * (3.0 - 2.0 * t)

def sample(img, u, v):
    """bilinear sample of img (H,W,3 float) at uv in [0,1]^2 with clamp (texel centres at (i+0.5)/W)"""
    h, w, _ = img.shape
    x = np.clip(u, 0.0, 1.0) * w - 0.5
    y = np.clip(v, 0.0, 1.0) * h - 0.5
    x0 = np.clip(np.floor(x).astype(int), 0, w - 1); y0 = np.clip(np.floor(y).astype(int), 0, h - 1)
    x1 = np.clip(x0 + 1, 0, w - 1); y1 = np.clip(y0 + 1, 0, h - 1)
    fx = (x - np.floor(x))[..., None]; fy = (y - np.floor(y))[..., None]
    a = img[y0, x0] * (1 - fx) + img[y0, x1] * fx
    b = img[y1, x0] * (1 - fx) + img[y1, x1] * fx
    return a * (1 - fy) + b * fy

def warp(img, params, head, extra, stats=None):
    s_, loud_, gl_, t = params
    hx, hy, hz, hw = head
    aspect = max(extra[0], 0.1)
    chroma = extra[2]
    h, w, _ = img.shape
    # texCoord: v up (GL), so row 0 of the image is v = 1
    xs = (np.arange(w) + 0.5) / w
    ys = 1.0 - (np.arange(h) + 0.5) / h
    uvx, uvy = np.meshgrid(xs, ys)
    s = float(np.clip(s_, 0.0, 1.8)); loud = float(np.clip(loud_, 0.0, 1.0)); gl = float(np.clip(gl_, 0.0, 1.0))
    offx = np.zeros_like(uvx); offy = np.zeros_like(uvx)
    amp = WAVE * s * (0.55 + 0.45 * loud)
    offx += amp * np.sin(uvy * 34.0 + t * 11.0) + amp * 0.45 * np.sin(uvy * 87.0 - t * 17.0)
    offy += amp * 0.8 * np.sin(uvx * 27.0 - t * 9.0 + uvy * 6.0) + amp * 0.3 * np.sin(uvx * 71.0 + t * 15.0)
    hdx = (uvx - hx) * aspect; hdy = (uvy - hy)
    r = np.sqrt(hdx * hdx + hdy * hdy)
    ring = np.sin(r * 46.0 - t * 26.0) * np.exp(-r * 2.4)
    safe = np.where(r > 0.0001, r, 1.0)
    dx = np.where(r > 0.0001, hdx / safe, 0.0); dy = np.where(r > 0.0001, hdy / safe, 0.0)
    k = ring * RING * s * (0.25 + 0.75 * loud)
    offx += dx / aspect * k; offy += dy * k
    band = np.floor(uvy * 26.0); slot = np.floor(t * 14.0)
    hit = (hash21(band, np.full_like(band, slot)) >= 1.0 - 0.28 * gl).astype(float)
    offx += hit * (hash21(band + 7.0, np.full_like(band, slot)) - 0.5) * 0.09 * gl
    hzx = (uvx - hx) * aspect; hzy = (uvy - (hy - hz * 0.9))
    hr = np.sqrt((hzx / max(hz * 0.9, 0.001)) ** 2 + (hzy / max(hz * 1.9, 0.001)) ** 2)
    hm = smoothstep(1.0, 0.0, hr) * hw
    offx += hm * 0.0065 * np.sin(uvy * 130.0 - t * 9.0 + uvx * 40.0)
    offy += hm * 0.0035 * np.sin(uvx * 96.0 + t * 12.0 - uvy * 28.0)
    ca = (0.0018 + 0.0042 * s) * s * chroma
    shx = ca + (uvx - 0.5) * ca * 1.4
    shy = ca * 0.35 * np.sin(t * 2.3 + uvy * 9.0) + (uvy - 0.5) * ca * 1.4
    bx, by = uvx + offx, uvy + offy
    # image rows run top to bottom, so v -> 1 - v for sampling
    def tex(u, v):
        return sample(img, u, 1.0 - v)
    rc = tex(bx + shx, by + shy)[..., 0]
    gc = tex(bx, by)[..., 1]
    bc = tex(bx - shx, by - shy)[..., 2]
    out = np.stack([rc, gc, bc], axis=-1)
    if stats is not None:
        stats['max_dx_px'] = float(np.abs(offx).max() * w); stats['max_dy_px'] = float(np.abs(offy).max() * h)
        stats['rms_px'] = float(np.sqrt(((offx * w) ** 2 + (offy * h) ** 2).mean()))
        stats['chroma_px'] = float(ca * w)
        stats['nan'] = bool(np.isnan(out).any())
    return out

# tunables, mirrored in the .fsh
WAVE = 0.0045
RING = 0.010

def scene(w, h):
    """sky gradient, ground, a grid, a tall dark figure with a pale head, a HUD-like bar"""
    img = np.zeros((h, w, 3), np.float32)
    ys = np.linspace(0, 1, h)[:, None]
    img[..., 0] = 0.35 + 0.25 * (1 - ys); img[..., 1] = 0.42 + 0.3 * (1 - ys); img[..., 2] = 0.6 + 0.3 * (1 - ys)
    horizon = int(h * 0.62)
    img[horizon:, 0] = 0.20; img[horizon:, 1] = 0.30; img[horizon:, 2] = 0.12
    for gx in range(0, w, w // 16):
        img[:, gx:gx + 2] = (0.05, 0.05, 0.08)
    for gy in range(0, h, h // 9):
        img[gy:gy + 2, :] = (0.05, 0.05, 0.08)
    pil = Image.fromarray((img * 255).astype(np.uint8)); d = ImageDraw.Draw(pil)
    cx = int(w * 0.5); top = int(h * 0.18); bottom = int(h * 0.80); bw = int(w * 0.035)
    d.rectangle([cx - bw, top + 30, cx + bw, bottom], fill=(14, 12, 14))
    d.ellipse([cx - bw, top - 10, cx + bw, top + 60], fill=(210, 190, 190))
    d.rectangle([cx - 4, top + 8, cx + 14, top + 14], fill=(255, 60, 40))
    d.rectangle([w // 2 - 120, h - 40, w // 2 + 120, h - 22], fill=(30, 30, 30))
    return np.asarray(pil).astype(np.float32) / 255.0

def main():
    out = sys.argv[1] if len(sys.argv) > 1 else '/tmp/shader_out/sonic_warp_preview.png'
    W = int(sys.argv[2]) if len(sys.argv) > 2 else 960
    H = int(sys.argv[3]) if len(sys.argv) > 3 else 540
    base = scene(W, H)
    head = (0.5, 1.0 - (0.18 * 1.0 + 0.04), 0.2, 1.0)
    # (label, strength, loud, glitch, haze)
    cases = [("off", 0.0, 0.0, 0.0, 0.0), ("far 0.11", 0.11, 0.4, 0.0, 0.2), ("medium 0.33", 0.33, 0.7, 0.0, 0.5),
             ("close 0.63", 0.63, 0.9, 0.0, 0.8), ("very close 1.24", 1.24, 1.0, 0.0, 1.0), ("peak 1.35 + glitch", 1.35, 1.0, 0.9, 1.0)]
    tiles = []
    for label, s, lo, gl, hz in cases:
        st = {}
        hd = (head[0], head[1], head[2], hz)
        img = warp(base, (s, lo, gl, 3.37), hd, (W / H, 0.0, 1.0, 0.0), st)
        pil = Image.fromarray((np.clip(img, 0, 1) * 255).astype(np.uint8))
        ImageDraw.Draw(pil).text((8, 6), label, fill=(255, 255, 0))
        tiles.append(pil)
        print("%-20s max|dx|=%6.1f px  max|dy|=%6.1f px  rms=%5.1f px  chroma=%5.1f px (at %dx%d)  nan=%s" %
              (label, st.get('max_dx_px', 0) * 0 or st.get('max_dx_px', 0), st.get('max_dy_px', 0), st.get('rms_px', 0), st.get('chroma_px', 0), W, H, st.get('nan', False)))
    cols = 3
    rows = (len(tiles) + cols - 1) // cols
    sheet = Image.new('RGB', (W * cols // 2, H * rows // 2))
    for i, t in enumerate(tiles):
        sheet.paste(t.resize((W // 2, H // 2), Image.LANCZOS), ((i % cols) * W // 2, (i // cols) * H // 2))
    sheet.save(out)
    print("wrote", out)

if __name__ == '__main__':
    main()
