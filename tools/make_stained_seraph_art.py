"""Paint the Stained Seraph materials atlas: 1280 by 256, eight 320 by 128 tiles.

Pure gothic rose-window stained glass & geometric leading — zero runes.
Tiles: alabaster marble, dark lead tracery, gilt gold halo, ruby stained glass (glow),
sapphire stained glass (glow), emerald stained glass (glow), amber stained glass (glow),
blinding face-slit light (glow).
Run: py -3 -I tools/make_stained_seraph_art.py
"""

from pathlib import Path
import math
import random

from PIL import Image

ROOT = Path(__file__).resolve().parent.parent
OUT = ROOT / "src/main/resources/assets/lightborn/textures/entity"
W, H = 320, 128
MARBLE, LEAD, GOLD, RUBY, SAPPHIRE, EMERALD, AMBER, SLIT = range(8)
GLOWING = (RUBY, SAPPHIRE, EMERALD, AMBER, SLIT)


def lerp(a, b, v):
    v = max(0.0, min(1.0, v))
    return tuple(round(x + (y - x) * v) for x, y in zip(a, b))


def value_noise(rng, cell):
    gw, gh = W // cell + 2, H // cell + 2
    grid = [[rng.random() for _ in range(gw)] for _ in range(gh)]

    def at(x, y):
        gx, gy = x / cell, y / cell
        x0, y0 = int(gx), int(gy)
        fx, fy = gx - x0, gy - y0
        x0, y0 = x0 % (gw - 1), y0 % (gh - 1)
        fx, fy = fx * fx * (3 - 2 * fx), fy * fy * (3 - 2 * fy)
        top = grid[y0][x0] * (1 - fx) + grid[y0][x0 + 1] * fx
        bot = grid[y0 + 1][x0] * (1 - fx) + grid[y0 + 1][x0 + 1] * fx
        return top * (1 - fy) + bot * fy

    return at


def glass_tile(x, y, small, dark, bright, accent):
    # Diamond-leaded cathedral glass mosaic with circular rose accents.
    gx = (x % 24) - 12
    gy = (y % 24) - 12
    diam = abs(gx) + abs(gy)
    ring = abs(math.hypot(gx, gy) - 7.5)
    if abs(diam - 11.5) < 1.1 or ring < 0.85:
        return (26, 26, 36)
    v = 0.35 + 0.45 * small(x, y) + (0.2 if diam < 6 else 0.0)
    c = lerp(dark, bright, v)
    if diam < 4.5:
        c = lerp(c, accent, 0.55)
    return c


def tile(i):
    rng = random.Random(10200 + i)
    img = Image.new("RGBA", (W, H))
    px = img.load()
    big, med, small = value_noise(rng, 28), value_noise(rng, 10), value_noise(rng, 4)
    for y in range(H):
        for x in range(W):
            n = rng.random()
            if i == MARBLE:
                vein = abs(math.sin(x * 0.08 + big(x, y) * 5.0))
                v = 0.58 + 0.25 * big(x, y) + 0.1 * small(x, y) + n * 0.04
                c = lerp((176, 174, 184), (246, 244, 240), v)
                if vein < 0.06:
                    c = lerp(c, (124, 128, 148), 0.45)
                if y % 20 == 0:
                    c = lerp(c, (112, 110, 122), 0.35)
            elif i == LEAD:
                v = 0.25 + 0.4 * big(x, y) + 0.2 * small(x, y) + n * 0.06
                c = lerp((24, 26, 36), (68, 74, 92), v)
                if x % 12 == 0 or y % 12 == 0:
                    c = lerp(c, (14, 14, 20), 0.55)
            elif i == GOLD:
                v = 0.4 + 0.35 * big(x, y) + 0.18 * small(x, y) + n * 0.06
                c = lerp((168, 118, 28), (255, 232, 128), v)
                if y % 10 == 0:
                    c = lerp(c, (118, 76, 18), 0.45)
            elif i == RUBY:
                c = glass_tile(x, y, med, (160, 24, 62), (255, 86, 126), (255, 204, 196))
            elif i == SAPPHIRE:
                c = glass_tile(x, y, med, (24, 72, 196), (96, 198, 255), (214, 248, 255))
            elif i == EMERALD:
                c = glass_tile(x, y, med, (20, 134, 88), (88, 244, 168), (222, 255, 224))
            elif i == AMBER:
                c = glass_tile(x, y, med, (208, 116, 20), (255, 214, 78), (255, 250, 206))
            else:  # SLIT
                v = 0.72 + 0.22 * small(x, y) + n * 0.06
                c = lerp((232, 238, 255), (255, 252, 224), v)
            px[x, y] = (*c, 255)
    return img


def main():
    atlas = Image.new("RGBA", (W * 4, H * 2))
    glow = Image.new("RGBA", atlas.size)
    for i in range(8):
        at = (i % 4 * W, i // 4 * H)
        t = tile(i)
        atlas.paste(t, at)
        if i in GLOWING:
            glow.paste(t, at)
    OUT.mkdir(parents=True, exist_ok=True)
    atlas.save(OUT / "stained_seraph_materials.png", optimize=True)
    glow.save(OUT / "stained_seraph_glow.png", optimize=True)
    print("Wrote stained_seraph atlas and glow.")


if __name__ == "__main__":
    main()
