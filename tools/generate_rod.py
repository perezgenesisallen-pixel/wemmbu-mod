"""Paints the fishing rod + hook texture (original art, 64x64) and its emissive glow map.

client/model/RodModels.java uses a small material atlas, every cube takes its texOffs from one of these regions:

    WOOD   (0,0)   8x60    the bent, bone-pale rod blank
    GRIP   (8,0)   12x24   dark wrapped handle
    METAL  (20,0)  16x16   rusted iron: guides, reel flanges, hook
    ACCENT (36,0)  16x16   the glowing line / bead / hook thread
    DARK   (20,16) 16x16   corrupted core, reel spool, barb

Run from the repo root:  python3 tools/generate_rod.py
"""
import random
from PIL import Image

OUT = "src/main/resources/assets/wemmbu_dweller/textures/entity/"
REG = {"wood": (0, 0, 8, 60), "grip": (8, 0, 12, 24), "metal": (20, 0, 16, 16), "accent": (36, 0, 16, 16), "dark": (20, 16, 16, 16)}


def clamp(v):
    return max(0, min(255, int(v)))


def mix(a, b, t):
    return tuple(clamp(a[i] + (b[i] - a[i]) * t) for i in range(3)) + (255,)


def main():
    rnd = random.Random(21)
    img = Image.new("RGBA", (64, 64), (0, 0, 0, 255))
    glow = Image.new("RGBA", (64, 64), (0, 0, 0, 0))
    wood, wood2, wood3 = (88, 74, 64), (120, 104, 90), (58, 46, 42)
    grip, grip2 = (26, 20, 22), (48, 36, 36)
    iron, iron2, rust = (74, 76, 82), (118, 120, 126), (96, 54, 38)
    dark, vein = (14, 10, 18), (150, 40, 60)
    accent, accent_hi = (200, 40, 56), (255, 150, 150)

    def paint(name, fn):
        x0, y0, w, h = REG[name]
        for y in range(h):
            for x in range(w):
                col, g = fn(x, y, w, h)
                img.putpixel((x0 + x, y0 + y), col)
                if g:
                    glow.putpixel((x0 + x, y0 + y), g + (255,))

    def f_wood(x, y, w, h):
        c = mix(wood, wood2, 0.5 if (x + (y // 3)) % 4 == 0 else 0.1 * rnd.random())
        if y % 11 in (0, 1):
            c = mix(wood3, wood, 0.3)                          # knots / wear bands
        g = None
        if rnd.random() < 0.03:
            c, g = vein, (110, 20, 40)                         # corruption veins
        return c, g

    def f_grip(x, y, w, h):
        c = mix(grip, grip2, 0.7 if (y + x) % 3 == 0 else 0.15 * rnd.random())   # diagonal wrapping
        return c, None

    def f_metal(x, y, w, h):
        c = mix(iron, iron2, rnd.random() * 0.45)
        if rnd.random() < 0.18:
            c = mix(c, rust, 0.7)
        if y == 0 or x == 0:
            c = mix(c, iron2, 0.5)
        return c, None

    def f_accent(x, y, w, h):
        t = 0.5 + 0.5 * ((x * 3 + y * 5) % 7) / 6.0
        c = mix(accent, accent_hi, t * 0.6)
        return c, (int(c[0]), int(c[1] * 0.6), int(c[2] * 0.6))

    def f_dark(x, y, w, h):
        c = mix(dark, (34, 22, 40), rnd.random() * 0.5)
        g = None
        if (x * 5 + y * 3) % 13 == 0:
            c, g = vein, (110, 20, 40)
        return c, g

    for n, f in (("wood", f_wood), ("grip", f_grip), ("metal", f_metal), ("accent", f_accent), ("dark", f_dark)):
        paint(n, f)
    img.save(OUT + "rod.png")
    glow.save(OUT + "rod_glow.png")
    print("wrote rod.png, rod_glow.png")


if __name__ == "__main__":
    main()
