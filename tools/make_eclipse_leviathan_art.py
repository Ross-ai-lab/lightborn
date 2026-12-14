"""Paint the Eclipse Leviathan's materials atlas: 2048 by 768, twelve 512 by 256 tiles.

Tiles: cosmic obsidian, dark antique gold, bright gold, eclipse serpent scale, blazing solar gold, crimson corona,
black-sun core, ivory fang marble, blazing eye, glowing pylon runes, golden halo, maw fire.
Run: py -3 -I tools/make_eclipse_leviathan_art.py
"""

from pathlib import Path
import math
import random

from PIL import Image

ROOT = Path(__file__).resolve().parent.parent
OUT = ROOT / "src/main/resources/assets/lightborn/textures/entity"
W, H = 512, 256
OBSIDIAN, DARK_GOLD, GOLD, SCALE, SOLAR, CRIMSON, BLACK_CORE, MARBLE, EYE, RUNE, HALO, FLAME = range(12)
GLOWING = (SOLAR, CRIMSON, EYE, RUNE, HALO, FLAME)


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
        bottom = grid[y0 + 1][x0] * (1 - fx) + grid[y0 + 1][x0 + 1] * fx
        return top * (1 - fy) + bottom * fy

    return at


def tile(i):
    rng = random.Random(9950 + i)
    img = Image.new("RGBA", (W, H))
    px = img.load()
    big, small = value_noise(rng, 32), value_noise(rng, 6)

    for y in range(H):
        for x in range(W):
            n = rng.random()
            if i == OBSIDIAN:
                v = .2 + .45 * big(x, y) + .22 * small(x, y) + n * .08
                c = lerp((14, 10, 24), (56, 38, 78), v)
                if n > .992:
                    c = (242, 186, 72)
            elif i == DARK_GOLD:
                v = .25 + .45 * big(x, y) + .2 * small(x, y) + n * .08
                if y % 10 == 0:
                    v -= .2
                c = lerp((76, 48, 16), (176, 122, 38), v)
            elif i == GOLD:
                v = .35 + .35 * big(x, y) + .2 * small(x, y) + n * .08
                if y % 8 in (0, 7):
                    v -= .22
                c = lerp((156, 98, 20), (255, 228, 108), v)
            elif i == SCALE:
                row = y // 8
                sx = (x + (row % 2) * 4) % 8
                sy = y % 8
                rim = .22 if (sx == 0 or sy == 0) else 0
                v = .25 + .45 * big(x, y) + rim + n * .06
                c = lerp((20, 12, 32), (82, 42, 92), v)
                if sx == 1 and sy == 1:
                    c = lerp(c, (230, 162, 48), .5)
            elif i == SOLAR:
                wave = .5 + .5 * math.sin((x + y) * .18)
                v = .45 + .4 * wave + .15 * small(x, y)
                c = lerp((244, 148, 22), (255, 250, 188), v)
            elif i == CRIMSON:
                wave = .5 + .5 * math.sin(x * .22 + math.sin(y * .15) * 2)
                v = .35 + .45 * wave + .2 * small(x, y)
                c = lerp((176, 22, 18), (255, 118, 42), v)
            elif i == BLACK_CORE:
                v = .2 + .4 * big(x, y) + n * .06
                c = lerp((6, 4, 10), (24, 10, 32), v)
            elif i == MARBLE:
                v = .5 + .35 * small(x, y) + n * .06
                c = lerp((204, 196, 180), (254, 250, 240), v)
            elif i == EYE:
                v = .6 + .3 * small(x, y) + n * .1
                c = lerp((255, 168, 26), (255, 254, 210), v)
                if y % 12 in (5, 6):
                    c = (24, 8, 18)
            elif i == RUNE:
                if x % 12 in (3, 4, 8, 9) or y % 12 in (3, 8):
                    v = .45 + .45 * small(x, y)
                    c = lerp((244, 122, 24), (255, 238, 140), v)
                else:
                    c = lerp((16, 10, 26), (42, 26, 56), small(x, y))
            elif i == HALO:
                v = .5 + .4 * small(x, y) + n * .1
                c = lerp((248, 184, 42), (255, 250, 204), v)
            else:  # FLAME
                v = .4 + .45 * small(x, y) + n * .15
                c = lerp((232, 62, 18), (255, 236, 126), v)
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
    atlas.save(OUT / "eclipse_leviathan_materials.png", optimize=True)
    glow.save(OUT / "eclipse_leviathan_glow.png", optimize=True)
    print("eclipse leviathan art written")


if __name__ == "__main__":
    main()
