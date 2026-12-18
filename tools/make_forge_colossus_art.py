"""Paint the Forge Colossus materials atlas: 2048 by 768, twelve 512 by 256 tiles.

Tiles: forged black basalt, riveted iron plate, tarnished brass trim, soot firebrick,
molten slag core (glow), white-gold crucible heart (glow), glowing grate (glow), ember vent (glow),
oxidized copper pipe, obsidian anvil, amber eye (glow), smokestack lip (glow).
Run: py -3 -I tools/make_forge_colossus_art.py
"""

from pathlib import Path
import math
import random

from PIL import Image

ROOT = Path(__file__).resolve().parent.parent
OUT = ROOT / "src/main/resources/assets/lightborn/textures/entity"
W, H = 512, 256
BASALT, IRON, BRASS, FIREBRICK, SLAG, CRUCIBLE, GRATE, VENT, COPPER, ANVIL, EYE, STACK = range(12)
GLOWING = (SLAG, CRUCIBLE, GRATE, VENT, EYE, STACK)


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


def tile(i):
    rng = random.Random(10300 + i)
    img = Image.new("RGBA", (W, H))
    px = img.load()
    big, med, small = value_noise(rng, 34), value_noise(rng, 12), value_noise(rng, 5)
    for y in range(H):
        for x in range(W):
            n = rng.random()
            if i == BASALT:
                v = 0.22 + 0.42 * big(x, y) + 0.2 * small(x, y) + n * 0.08
                if x % 24 == 0:
                    v -= 0.16
                c = lerp((26, 24, 30), (74, 70, 78), v)
            elif i == IRON:
                v = 0.24 + 0.42 * big(x, y) + 0.2 * small(x, y) + n * 0.06
                bx, by = x % 32, y % 24
                if bx == 0 or by == 0:
                    c = (18, 18, 22)
                else:
                    c = lerp((42, 44, 52), (108, 112, 124), v)
                    if (bx in (4, 28) and by in (4, 20)):
                        c = (146, 150, 162)
            elif i == BRASS:
                v = 0.3 + 0.36 * big(x, y) + 0.2 * small(x, y) + n * 0.08
                if y % 12 in (0, 11):
                    v -= 0.22
                c = lerp((112, 74, 26), (222, 166, 72), v)
            elif i == FIREBRICK:
                row = y // 8
                bx = (x + (row % 2) * 8) % 16
                by = y % 8
                if bx == 0 or by == 0:
                    c = (38, 24, 20)
                else:
                    v = 0.25 + 0.4 * big(x, y) + 0.2 * small(x, y) + n * 0.08
                    c = lerp((88, 36, 26), (156, 68, 42), v)
            elif i == SLAG:
                wave = 0.5 + 0.5 * math.sin(x * 0.12 + med(x, y) * 4.5)
                v = 0.3 + 0.45 * wave + 0.2 * small(x, y)
                c = lerp((212, 62, 14), (255, 212, 74), v)
            elif i == CRUCIBLE:
                v = 0.5 + 0.35 * small(x, y) + 0.12 * med(x, y)
                c = lerp((255, 168, 38), (255, 252, 204), v)
            elif i == GRATE:
                if x % 14 in (0, 1, 2) or y % 18 in (0, 1):
                    c = (28, 22, 24)
                else:
                    v = 0.35 + 0.45 * med(x, y) + 0.15 * small(x, y)
                    c = lerp((232, 82, 18), (255, 226, 98), v)
            elif i == VENT:
                wave = 0.5 + 0.5 * math.sin(y * 0.22 + small(x, y) * 3.0)
                c = lerp((168, 32, 14), (255, 168, 48), wave)
            elif i == COPPER:
                v = 0.25 + 0.45 * big(x, y) + 0.2 * small(x, y) + n * 0.06
                c = lerp((48, 108, 96), (112, 184, 158), v)
                if med(x, y) > 0.62:
                    c = lerp(c, (158, 92, 54), 0.55)
            elif i == ANVIL:
                v = 0.22 + 0.38 * big(x, y) + 0.2 * small(x, y) + n * 0.07
                c = lerp((18, 16, 26), (58, 54, 72), v)
            elif i == EYE:
                v = 0.55 + 0.35 * small(x, y) + n * 0.08
                c = lerp((255, 134, 24), (255, 248, 190), v)
            else:  # STACK
                if (y % 24) < 8:
                    v = 0.35 + 0.45 * small(x, y)
                    c = lerp((226, 76, 18), (255, 212, 82), v)
                else:
                    v = 0.2 + 0.35 * big(x, y)
                    c = lerp((32, 24, 26), (84, 48, 36), v)
            px[x, y] = (*c, 255)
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
    OUT.mkdir(parents=True, exist_ok=True)
    atlas.save(OUT / "forge_colossus_materials.png", optimize=True)
    glow.save(OUT / "forge_colossus_glow.png", optimize=True)
    print("Wrote forge_colossus atlas and glow.")


if __name__ == "__main__":
    main()
