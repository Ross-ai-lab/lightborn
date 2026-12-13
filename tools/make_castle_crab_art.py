"""Paint the Castle Crab's materials atlas: 2048 by 768, twelve 512 by 256 tiles in CastleCrabModel's tile order.

The model is drawn four times over, so a texel here is a quarter of a block: castle bricks are 8 by 4 texels (two
blocks by one), slates 8 by 6. The glow atlas carries the lit windows and the eyes, so at night the crab shows as a
castle's lit windows walking in the dark under two amber eyes.
Run: py -3 -I tools/make_castle_crab_art.py
"""

from pathlib import Path
import math
import random

from PIL import Image

ROOT = Path(__file__).resolve().parent.parent
OUT = ROOT / "src/main/resources/assets/lightborn/textures/entity"
W, H = 512, 256
SHELL, UNDER, CLAW, BARNACLE, STONE, MOSSY, ROOF, WOOD, WINDOW, BANNER, EYE, KELP = range(12)
GLOWING = (WINDOW, EYE)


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
    """Brick value at a texel: mortar lines dark, each brick its own tone."""
    row = y // bh
    bx = (x + (row % 2) * (bw // 2)) // bw
    if y % bh == 0 or (x + (row % 2) * (bw // 2)) % bw == 0:
        return None, (bx, row)
    return rng_cell(bx, row), (bx, row)


def tile(i):
    rng = random.Random(9100 + i)
    img = Image.new("RGBA", (W, H))
    px = img.load()
    big, small = value_noise(rng, 32), value_noise(rng, 6)
    tone = {}

    def brick_tone(bx, row):
        key = (bx, row)
        if key not in tone:
            tone[key] = rng.random()
        return tone[key]

    rings = [(rng.randrange(W), rng.randrange(H), rng.uniform(2.5, 5)) for _ in range(900)] if i == BARNACLE else []
    for y in range(H):
        for x in range(W):
            n = rng.random()
            if i == SHELL:
                # Coral mottled with darker blotches, fine growth ridges and pale speckle.
                v = .35 + .45 * big(x, y) + .15 * small(x, y)
                if (y + int(6 * math.sin(x * .05))) % 18 < 2:
                    v -= .18
                c = lerp((132, 34, 26), (244, 118, 72), v + n * .06)
                if n > .985:
                    c = (250, 214, 176)
            elif i == UNDER:
                v = .3 + .4 * big(x, y) + (.2 if y % 10 > 1 else -.1) + n * .08
                c = lerp((58, 24, 22), (156, 82, 62), v)
            elif i == CLAW:
                # Black tips warming to deep red, with streaks along the length.
                v = .25 + .5 * small(x, y * .3) + n * .08
                c = lerp((18, 10, 12), (132, 34, 28), v)
            elif i == BARNACLE:
                c = lerp((96, 92, 84), (150, 144, 128), .4 * big(x, y) + n * .15)
            elif i in (STONE, MOSSY):
                v, (bx, row) = bricks(x, y, brick_tone)
                if v is None:
                    c = lerp((46, 46, 50), (70, 70, 74), n)
                else:
                    edge = .12 if (y % 4 == 1 or (x + (row % 2) * 4) % 8 == 1) else 0
                    c = lerp((86, 88, 92), (176, 176, 178), .25 + .45 * v + .15 * small(x, y) + edge + n * .06)
                if i == MOSSY and big(x * 1.3, y * 1.3) + small(x, y) * .4 > .78:
                    c = lerp((44, 86, 30), (120, 168, 58), small(x + 50, y) + n * .2)
            elif i == ROOF:
                # Overlapping slates, rows offset, each slate darker toward its lower edge.
                row = y // 6
                sx = (x + (row % 2) * 4) // 8
                key = (sx, row)
                if key not in tone:
                    tone[key] = rng.random()
                v = .3 + .35 * tone[key] + .3 * (1 - (y % 6) / 6) + n * .06
                if (x + (row % 2) * 4) % 8 == 0:
                    v -= .25
                c = lerp((30, 36, 50), (112, 124, 142), v)
            elif i == WOOD:
                # Dark planks in vertical boards with grain, crossed by iron bands with rivets.
                board = x // 6
                v = .3 + .3 * ((board * 37) % 10) / 10 + .2 * math.sin(y * .4 + board * 2.1) * .5 + n * .08
                if x % 6 == 0:
                    v -= .25
                c = lerp((48, 30, 18), (128, 88, 50), v)
                if y % 40 in (18, 19, 20):
                    c = lerp((40, 40, 44), (90, 90, 96), n)
                    if x % 6 == 3:
                        c = (150, 150, 156)
            elif i == WINDOW:
                v = .55 + .35 * small(x, y) + n * .1
                c = lerp((210, 120, 30), (255, 226, 140), v)
            elif i == BANNER:
                c = lerp((104, 12, 22), (196, 34, 44), .5 + .3 * small(x, y) + n * .1)
                # Gold trim at the hem and edges, and a gold chevron sigil, where the banners' fronts sample.
                if y in (1, 2) or x in (1, 9) and y < 25 or (y > 10 and y < 21 and abs((x - 5.5) - (y - 15) * .6) < .8):
                    c = (232, 184, 70)
            elif i == EYE:
                v = .6 + .4 * small(x, y) + n * .1
                c = lerp((224, 150, 20), (255, 246, 170), v)
                if y % 10 in (4, 5):
                    c = (40, 18, 6)
            else:  # KELP
                strand = math.sin(x * .9 + math.sin(y * .1) * 2)
                c = lerp((22, 56, 18), (96, 152, 52), .45 + .35 * strand + n * .1)
            px[x, y] = (*c, 255)
    for cx, cy, r in rings:
        for dy in range(-6, 7):
            for dx in range(-6, 7):
                d = math.hypot(dx, dy)
                x, y = cx + dx, cy + dy
                if 0 <= x < W and 0 <= y < H:
                    if abs(d - r) < .8:
                        px[x, y] = (232, 226, 204, 255)
                    elif d < r - 1.2:
                        px[x, y] = (70, 64, 58, 255)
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
    atlas.save(OUT / "castle_crab_materials.png", optimize=True)
    glow.save(OUT / "castle_crab_glow.png", optimize=True)
    print("castle crab art written")


if __name__ == "__main__":
    main()
