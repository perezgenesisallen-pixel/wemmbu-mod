"""Paints the Diamond and Netherite spear textures (original art, 64x64 each) plus their emissive glow maps.

The models (client/model/SpearModels.java) use a small material atlas: every cube takes its texOffs from one of these
regions, so the same layout is used by both spears but painted completely differently:

    SHAFT   (0,0)   12x40   handle / pole
    CRYSTAL (12,0)  32x24   head material (diamond crystal / netherite alloy)
    TRIM    (44,0)  20x24   collar, caps, grip wraps
    DARK    (12,24) 32x20   corrupted core / obsidian, with veins
    ACCENT  (44,24) 20x20   emissive gem / glowing inlay

Run from the repo root:  python3 tools/generate_spears.py
"""
import random
from PIL import Image

OUT = "src/main/resources/assets/wemmbu_dweller/textures/entity/"
REG = {"shaft": (0, 0, 12, 40), "crystal": (12, 0, 32, 24), "trim": (44, 0, 20, 24),
       "dark": (12, 24, 32, 20), "accent": (44, 24, 20, 20)}


def clamp(v):
    return max(0, min(255, int(v)))


def shade(c, f):
    return tuple(clamp(x * f) for x in c[:3]) + (255,)


def mix(a, b, t):
    return tuple(clamp(a[i] + (b[i] - a[i]) * t) for i in range(3)) + (255,)


def paint(img, glow, name, fn):
    x0, y0, w, h = REG[name]
    for y in range(h):
        for x in range(w):
            col, g = fn(x, y, w, h)
            img.putpixel((x0 + x, y0 + y), col)
            if g is not None:
                glow.putpixel((x0 + x, y0 + y), g + (255,))


def make(kind):
    rnd = random.Random(7 if kind == "diamond" else 13)
    img = Image.new("RGBA", (64, 64), (0, 0, 0, 255))
    glow = Image.new("RGBA", (64, 64), (0, 0, 0, 0))
    if kind == "diamond":
        wood, wood2 = (30, 46, 54), (46, 72, 82)
        cry_hi, cry_mid, cry_lo = (190, 255, 250), (60, 220, 225), (18, 120, 150)
        trim, trim_hi = (52, 74, 84), (96, 140, 150)
        dark, dark_vein = (14, 56, 76), (150, 70, 220)
        accent = (170, 255, 255)
        vein_glow = (120, 50, 190)
    else:
        wood, wood2 = (22, 20, 27), (46, 42, 54)
        cry_hi, cry_mid, cry_lo = (104, 96, 110), (58, 53, 64), (26, 23, 31)
        trim, trim_hi = (14, 12, 18), (74, 38, 112)
        dark, dark_vein = (12, 8, 20), (150, 58, 235)
        accent = (196, 100, 255)
        vein_glow = (150, 58, 235)

    def shaft(x, y, w, h):
        base = wood2 if (x + (y // 2) * 3) % 5 == 0 else wood      # vertical grain
        c = mix(base, wood2, 0.15 * rnd.random())
        g = None
        if y % 8 in (0, 1):                                         # worn bands
            c = shade(trim, 1.2)
        if rnd.random() < 0.025:                                    # corruption veins
            c = dark_vein if kind == "diamond" else dark_vein
            g = vein_glow
        return c, g

    def crystal(x, y, w, h):
        t = y / (h - 1)
        c = mix(cry_hi, cry_lo, t)
        facet = (x * 2 + y) % 11
        if facet < 3:
            c = mix(c, cry_hi, 0.55)                                 # lit facets
        elif facet > 8:
            c = mix(c, cry_lo, 0.55)                                 # shadowed facets
        if kind == "netherite":
            c = mix(cry_mid, cry_lo, t * 0.7)
            if facet < 2:
                c = mix(c, cry_hi, 0.7)
            if (x + y * 2) % 13 == 0:
                c = trim_hi
        if x in (0, w - 1) or y in (0, h - 1):
            c = shade(c, 0.7)
        g = None
        if kind == "diamond" and facet < 2:
            g = (35, 120, 130)                                       # faint inner light along the facet edges
        if kind == "netherite" and (x + y) % 17 == 0:
            g = (60, 24, 96)
        return c, g

    def trimf(x, y, w, h):
        c = mix(trim, trim_hi, 0.3 * rnd.random())
        if (x % 5 == 2 and y % 6 == 3):
            c = shade(trim_hi, 1.25)                                 # rivets
        if kind == "netherite" and y % 12 == 11:
            return trim_hi, (70, 30, 105)
        return c, None

    def darkf(x, y, w, h):
        c = mix(dark, shade(dark, 1.6), 0.5 * rnd.random())
        g = None
        d = (x * 3 + y * 2) % 14
        if d in (0, 1):
            c = dark_vein
            g = vein_glow
        return c, g

    def accentf(x, y, w, h):
        cx, cy = (w - 1) / 2, (h - 1) / 2
        r = ((x - cx) ** 2 + (y - cy) ** 2) ** 0.5 / max(cx, cy)
        c = mix(accent, shade(accent, 0.5), min(1.0, r))
        return c, tuple(clamp(v * (1.0 - 0.4 * min(1.0, r))) for v in accent)

    paint(img, glow, "shaft", shaft)
    paint(img, glow, "crystal", crystal)
    paint(img, glow, "trim", trimf)
    paint(img, glow, "dark", darkf)
    paint(img, glow, "accent", accentf)
    # the glow map must be black (not transparent-black with alpha 0 only) where nothing glows
    g2 = Image.new("RGBA", (64, 64), (0, 0, 0, 255))
    g2.paste(glow, (0, 0), glow)
    img.save(OUT + "spear_%s.png" % kind)
    g2.save(OUT + "spear_%s_glow.png" % kind)


if __name__ == "__main__":
    make("diamond")
    make("netherite")
    print("spear textures written")
