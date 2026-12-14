"""Paint the Elder World-Tree's materials atlas: 2048 by 768, twelve 512 by 256 tiles.

Tiles: ancient bark, dark bark, moss, deep leaves, bright leaves, autumn-gold leaves, bridge timber, mossy stone,
glowing golden heart, golden sap veins, amber eye, glowing World-Blossom.
Run: py -3 -I tools/make_elder_world_tree_art.py
"""

from pathlib import Path
import math
import random

from PIL import Image

ROOT = Path(__file__).resolve().parent.parent
OUT = ROOT / "src/main/resources/assets/lightborn/textures/entity"
W, H = 512, 256
BARK, DARK_BARK, MOSS, LEAF_DEEP, LEAF_BRIGHT, LEAF_GOLD, BRIDGE, STONE, HEART, SAP, EYE, BLOSSOM = range(12)
GLOWING = (HEART, SAP, EYE, BLOSSOM)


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
    rng = random.Random(9800 + i)
    img = Image.new("RGBA", (W, H))
    px = img.load()
    big, small = value_noise(rng, 32), value_noise(rng, 6)

    for y in range(H):
        for x in range(W):
            n = rng.random()
            if i == BARK:
                furrow = .5 + .5 * math.sin(x * .45 + math.sin(y * .08) * 2.5)
                v = .22 + .36 * big(x, y) + .3 * furrow + n * .08
                c = lerp((44, 28, 18), (122, 84, 52), v)
            elif i == DARK_BARK:
                furrow = .5 + .5 * math.sin(x * .55 + math.sin(y * .1) * 2)
                v = .2 + .35 * big(x, y) + .3 * furrow + n * .08
                c = lerp((26, 18, 12), (82, 56, 36), v)
            elif i == MOSS:
                v = .25 + .45 * big(x, y) + .22 * small(x, y) + n * .08
                c = lerp((36, 78, 24), (118, 174, 54), v)
            elif i == LEAF_DEEP:
                cluster = small(x * 1.4, y * 1.4)
                v = .2 + .45 * big(x, y) + .3 * cluster + n * .1
                c = lerp((16, 54, 24), (66, 134, 52), v)
            elif i == LEAF_BRIGHT:
                cluster = small(x * 1.4, y * 1.4)
                v = .25 + .4 * big(x, y) + .3 * cluster + n * .1
                c = lerp((38, 108, 36), (132, 204, 72), v)
            elif i == LEAF_GOLD:
                cluster = small(x * 1.4, y * 1.4)
                v = .25 + .4 * big(x, y) + .3 * cluster + n * .1
                c = lerp((166, 106, 22), (246, 212, 74), v)
            elif i == BRIDGE:
                board = y // 6
                v = .3 + .3 * ((board * 29) % 10) / 10 + .2 * small(x, y) + n * .08
                if y % 6 == 0:
                    v -= .26
                c = lerp((78, 48, 26), (168, 118, 68), v)
            elif i == STONE:
                row = y // 6
                if y % 6 == 0 or (x + (row % 2) * 5) % 10 == 0:
                    c = (52, 56, 52)
                else:
                    v = .3 + .45 * big(x, y) + .18 * small(x, y) + n * .07
                    c = lerp((96, 102, 98), (176, 180, 172), v)
                    if big(x * 1.3, y * 1.3) > .72:
                        c = lerp(c, (68, 128, 44), .55)
            elif i == HEART:
                pulse = .5 + .5 * math.sin(y * .15 + math.sin(x * .1) * 2)
                v = .45 + .4 * pulse + .15 * small(x, y)
                c = lerp((232, 148, 22), (255, 250, 182), v)
            elif i == SAP:
                stream = .5 + .5 * math.sin(x * .3 + math.sin(y * .12) * 2.5)
                v = .4 + .45 * stream + .15 * small(x, y)
                c = lerp((206, 142, 24), (255, 240, 138), v)
            elif i == EYE:
                v = .55 + .35 * small(x, y) + n * .1
                c = lerp((232, 168, 24), (255, 252, 196), v)
                if y % 12 in (5, 6):
                    c = (38, 22, 6)
            else:  # BLOSSOM
                petal = .5 + .5 * math.sin((x + y) * .25) * math.cos((x - y) * .25)
                v = .4 + .45 * petal + .15 * small(x, y)
                c = lerp((246, 186, 54), (255, 250, 210), v)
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
    atlas.save(OUT / "elder_world_tree_materials.png", optimize=True)
    glow.save(OUT / "elder_world_tree_glow.png", optimize=True)
    print("elder world tree art written")


if __name__ == "__main__":
    main()
