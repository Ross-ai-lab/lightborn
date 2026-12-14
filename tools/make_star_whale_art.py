"""Paint the Star Whale's materials atlas: 2048 by 768, twelve 512 by 256 tiles in StarWhaleModel's tile order.

The model is drawn four times over, so a texel here is a quarter of a block. The glow atlas carries the constellation
star-veins, golden shrine lanterns, eyes and sanctuary beacon crystal, so at night the whale drifts overhead as a lit
celestial shrine carved in starlit stone.
Run: py -3 -I tools/make_star_whale_art.py
"""

from pathlib import Path
import math
import random

from PIL import Image

ROOT = Path(__file__).resolve().parent.parent
OUT = ROOT / "src/main/resources/assets/lightborn/textures/entity"
W, H = 512, 256
HIDE, BELLY, FIN, STAR_VEIN, SHRINE, DARK, GOLD, ROOF, LANTERN, BANNER, EYE, BEACON = range(12)
GLOWING = (STAR_VEIN, LANTERN, EYE, BEACON)


def lerp(a, b, v):
    v = max(0.0, min(1.0, v))
    return tuple(round(x + (y - x) * v) for x, y in zip(a, b))


def value_noise(rng, cell):
    """Smooth noise: random values on a grid every `cell` texels, blended between."""
    gw, gh = W // cell + 2, H // cell + 2
    grid = [[rng.random() for _ in range(gw)] for _ in range(gh)]

    def at(x, y):
        gx, gy = x / cell, y / cell
        x0, y0 = int(gx), int(gy)
        fx, fy = gx - x0, gy - y0
        x0, y0 = x0 % (gw - 1), y0 % (gh - 1)
        fx, fy = fx * fx * (3 - 2 * fx), fy * fy * (3 - 2 * fy)
        top = grid[y0][x0] * (1 - fx) + grid[y0][x0 + 1] * fx
        bottom = grid[y0 + 1][x0] * (1 - fx) + grid[y0 + 1][x0 + 1] * fx
        return top * (1 - fy) + bottom * fy

    return at


def bricks(x, y, rng_cell, bw=8, bh=4):
    row = y // bh
    bx = (x + (row % 2) * (bw // 2)) // bw
    if y % bh == 0 or (x + (row % 2) * (bw // 2)) % bw == 0:
        return None, (bx, row)
    return rng_cell(bx, row), (bx, row)


def tile(i):
    rng = random.Random(9400 + i)
    img = Image.new("RGBA", (W, H))
    px = img.load()
    big, small = value_noise(rng, 36), value_noise(rng, 7)
    tone = {}

    def brick_tone(bx, row):
        key = (bx, row)
        if key not in tone:
            tone[key] = rng.random()
        return tone[key]

    stars = [(rng.randrange(W), rng.randrange(H), rng.random()) for _ in range(320)] if i in (HIDE, FIN) else []

    for y in range(H):
        for x in range(W):
            n = rng.random()
            if i == HIDE:
                # Deep cosmic indigo-slate stone hide with soft nebula swirls and fine chisel grain.
                v = .28 + .46 * big(x, y) + .18 * small(x, y) + n * .06
                if (y + int(5 * math.sin(x * .035))) % 24 < 2:
                    v -= .14
                c = lerp((22, 26, 56), (72, 92, 152), v)
                if big(x * 1.4 + 40, y * 1.4) > .76:
                    c = lerp(c, (108, 92, 176), .35)
            elif i == BELLY:
                # Pale silver-blue grooved whale belly (rorqual pleats running cleanly along x).
                pleat = math.sin(x * .42)
                v = .42 + .26 * pleat + .22 * big(x, y) + n * .06
                if x % 15 in (0, 1):
                    v -= .26
                c = lerp((102, 120, 154), (218, 228, 244), v)
            elif i == FIN:
                # Dark obsidian-indigo fins with teal-violet edge streaks.
                v = .25 + .48 * small(x * .5, y * .8) + .2 * big(x, y) + n * .06
                c = lerp((16, 20, 44), (62, 108, 156), v)
            elif i == STAR_VEIN:
                # Luminous cyan-gold constellation veins on midnight backing.
                wave = .5 + .5 * math.sin(x * .18 + math.sin(y * .12) * 2.5)
                v = .35 + .45 * wave + .2 * small(x, y) + n * .08
                c = lerp((96, 212, 255), (255, 240, 168), v)
            elif i == SHRINE:
                # Pale carved moonstone ashlar blocks with subtle bluish mortar and bright bevel edges.
                v, (bx, row) = bricks(x, y, brick_tone, bw=10, bh=5)
                if v is None:
                    c = lerp((96, 106, 128), (122, 132, 154), n)
                else:
                    edge = .14 if (y % 5 == 1 or (x + (row % 2) * 5) % 10 == 1) else 0
                    c = lerp((164, 174, 194), (236, 240, 248), .25 + .45 * v + .14 * small(x, y) + edge + n * .05)
            elif i == DARK:
                # Deep basalt-slate temple plinths and brow ridges.
                v, (bx, row) = bricks(x, y, brick_tone, bw=8, bh=4)
                if v is None:
                    c = lerp((18, 22, 34), (32, 38, 52), n)
                else:
                    c = lerp((36, 42, 62), (76, 86, 114), .25 + .5 * v + .15 * small(x, y) + n * .06)
            elif i == GOLD:
                # Burnished antique temple gold with horizontal fillet molding.
                v = .35 + .35 * big(x, y) + .2 * small(x, y) + n * .08
                if y % 8 in (0, 7):
                    v -= .22
                elif y % 8 in (2, 3):
                    v += .18
                c = lerp((144, 98, 26), (255, 226, 116), v)
            elif i == ROOF:
                # Overlapping celestial-blue glazed temple tiles with silver-gold ridge glints.
                row = y // 6
                sx = (x + (row % 2) * 4) // 8
                key = (sx, row)
                if key not in tone:
                    tone[key] = rng.random()
                v = .28 + .35 * tone[key] + .32 * (1 - (y % 6) / 6) + n * .06
                if (x + (row % 2) * 4) % 8 == 0:
                    v -= .26
                c = lerp((24, 52, 108), (94, 154, 224), v)
                if y % 6 == 1 and tone[key] > .72:
                    c = lerp(c, (238, 212, 128), .45)
            elif i == LANTERN:
                # Warm golden star-lantern glass with dark brass lattice mullions.
                if x % 8 == 0 or y % 8 == 0:
                    c = lerp((104, 72, 22), (168, 124, 42), n)
                else:
                    v = .55 + .35 * small(x, y) + n * .1
                    c = lerp((232, 156, 38), (255, 246, 186), v)
            elif i == BANNER:
                # Royal indigo temple cloth with gold edge trim and star diamonds.
                c = lerp((28, 34, 96), (62, 74, 168), .45 + .35 * small(x, y) + n * .08)
                if y % 24 in (1, 2) or x % 10 in (0, 9):
                    c = (242, 200, 88)
                elif abs((x % 10) - 4.5) + abs((y % 16) - 8) < 2.2:
                    c = (255, 236, 148)
            elif i == EYE:
                # Luminous golden-cyan whale eye with a serene dark horizontal pupil bar.
                v = .55 + .35 * small(x, y) + n * .1
                c = lerp((128, 228, 255), (255, 248, 190), v)
                if y % 12 in (5, 6):
                    c = (22, 28, 54)
            else:  # BEACON
                # Radiant sanctuary star-crystal: bright gold core blending to cyan-white facets.
                facet = .5 + .5 * math.sin((x + y) * .22) * math.cos((x - y) * .18)
                v = .4 + .45 * facet + .15 * small(x, y)
                c = lerp((132, 236, 255), (255, 250, 206), v)
            px[x, y] = (*c, 255)

    # Scatter faint starlight speckles across the whale's stone hide and fins.
    for sx, sy, bright in stars:
        col = (248, 242, 208, 255) if bright > .65 else (168, 218, 255, 255)
        px[sx, sy] = col
        if bright > .85 and sx + 1 < W and sy + 1 < H:
            px[sx + 1, sy] = (200, 220, 250, 255)
            px[sx, sy + 1] = (200, 220, 250, 255)

    return img


def main():
    atlas = Image.new("RGBA", (W * 4, H * 3))
    glow = Image.new("RGBA", atlas.size)
    for i in range(12):
        at = (i % 4 * W, i // 4 * H)
        t = tile(i)
        atlas.paste(t, at)
        if i in GLOWING:
            glow.paste(t, at)
    atlas.save(OUT / "star_whale_materials.png", optimize=True)
    glow.save(OUT / "star_whale_glow.png", optimize=True)
    print("star whale art written")


if __name__ == "__main__":
    main()
