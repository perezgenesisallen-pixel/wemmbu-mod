"""Draws the 16x16 item icon of the Sovereign Crown of Wemmbu (original pixel art; colours taken from the skin reference)."""
from PIL import Image
OUT = "src/main/resources/assets/wemmbu_dweller/textures/item/wemmbu_crown.png"
O = (49, 0, 75, 255)        # outline (dark purple from the skin)
G = (190, 179, 20, 255)     # gold
H = (240, 228, 90, 255)     # gold highlight
S = (140, 125, 8, 255)      # gold shadow
P = (207, 0, 242, 255)      # gem
Q = (131, 0, 203, 255)      # gem shade
W = (255, 255, 255, 255)    # sparkle
rows = [
    "................",
    "................",
    "....O.....O.....",
    "...OHO...OHO..O.",
    "...OGO.O.OGO.OHO",
    "..OOGOOHOOGOOOGO",
    "..OGGGGGGGGGGGGO",
    "..OGHGGGPGGGGHGO",
    "..OGGGGPQPGGGGGO",
    "..OGHGGGQGGGGHGO",
    "..OSSSSSSSSSSSSO",
    "..OOOOOOOOOOOOOO",
    "................",
    "................",
    "................",
    "................",
]
# tidy the three-point silhouette
rows[2] = "....O...O...O...".replace("O", "O")
im = Image.new("RGBA", (16, 16), (0, 0, 0, 0))
pal = {"O": O, "G": G, "H": H, "S": S, "P": P, "Q": Q, "W": W}
for y, r in enumerate(rows):
    for x, c in enumerate(r):
        if c in pal:
            im.putpixel((x, y), pal[c])
im.save(OUT)
print("wrote", OUT)
