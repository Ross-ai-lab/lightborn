"""Paint the Temple Mammoth's materials atlas: 2048 by 768, twelve 512 by 256 tiles in TempleMammothModel's tile order.

Tiles: wool stone, dark hide, ivory, sandstone, carved sandstone, gold trim, cloth rug, terracotta, brazier fire, eye,
dark stone, glowing sun-runes.
Run: py -3 -I tools/make_temple_mammoth_art.py
"""

from pathlib import Path
import math
import random

from PIL import Image

ROOT = Path(__file__).resolve().parent.parent
OUT = ROOT / "src/main/resources/assets/lightborn/textures/entity"
W, H = 512, 256
WOOL, HIDE, IVORY, SANDSTONE, CARVED, GOLD, RUG, TERRA, FIRE, EYE, DARK, RUNE = range(12)
GLOWING = (FIRE, EYE, RUNE)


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


def bricks(x, y, rng_cell, bw=10, bh=5):
    row = y // bh
    bx = (x + (row % 2) * (bw // 2)) // bw
    if y % bh == 0 or (x + (row % 2) * (bw // 2)) % bw == 0:
        return None, (bx, row)
    return rng_cell(bx, row), (bx, row)


def tile(i):
    rng = random.Random(9600 + i)
    img = Image.new("RGBA", (W, H))
    px = img.load()
    big, small = value_noise(rng, 32), value_noise(rng, 6)
    tone = {}

    def brick_tone(bx, row):
        key = (bx, row)
        if key not in tone:
            tone[key] = rng.random()
        return tone[key]

    for y in range(H):
        for x in range(W):
            n = rng.random()
            if i == WOOL:
                # Shaggy stone-umber mammoth coat with hanging fur streaks and dusty ochre highlights.
                streak = .5 + .5 * math.sin(x * .6 + math.sin(y * .15) * 1.8)
                v = .22 + .38 * big(x, y) + .26 * streak + n * .08
                c = lerp((58, 38, 26), (168, 120, 74), v)
            elif i == HIDE:
                # Weathered dark umber elephant hide with horizontal skin folds.
                fold = -.15 if (y + int(3 * math.sin(x * .08))) % 11 < 2 else .1
                v = .3 + .42 * big(x, y) + fold + n * .08
                c = lerp((48, 36, 28), (124, 96, 74), v)
            elif i == IVORY:
                # Warm aged cream ivory tusks with subtle lengthwise grain.
                v = .42 + .36 * small(x * .4, y * .8) + .16 * big(x, y) + n * .05
                c = lerp((194, 174, 134), (252, 246, 224), v)
            elif i in (SANDSTONE, CARVED):
                v, (bx, row) = bricks(x, y, brick_tone, bw=10, bh=5)
                if v is None:
                    c = lerp((132, 102, 62), (156, 124, 78), n)
                else:
                    edge = .12 if y % 5 == 1 else 0
                    c = lerp((188, 150, 92), (242, 214, 152), .25 + .45 * v + .14 * small(x, y) + edge + n * .05)
                if i == CARVED and (y % 12 in (2, 9) or (y % 12 in (4, 5, 6, 7) and x % 8 in (2, 5))):
                    c = lerp(c, (130, 86, 40), .45)
            elif i == GOLD:
                v = .35 + .35 * big(x, y) + .2 * small(x, y) + n * .08
                if y % 8 in (0, 7):
                    v -= .22
                c = lerp((152, 96, 18), (255, 224, 96), v)
            elif i == RUG:
                # Crimson and saffron desert tapestry cloth with gold diamond motifs.
                c = lerp((128, 20, 24), (206, 44, 34), .45 + .35 * small(x, y) + n * .08)
                if abs((x % 14) - 7) + abs((y % 14) - 7) in (3, 4):
                    c = (242, 194, 68)
                elif y % 28 in (1, 2):
                    c = (54, 118, 136)
            elif i == TERRA:
                v, (bx, row) = bricks(x, y, brick_tone, bw=8, bh=4)
                if v is None:
                    c = (94, 46, 30)
                else:
                    c = lerp((148, 70, 42), (210, 114, 66), .3 + .5 * v + n * .06)
            elif i == FIRE:
                # Blazing golden-orange brazier flames.
                lick = .5 + .5 * math.sin(x * .35 + math.sin(y * .2) * 2)
                v = .35 + .45 * lick + .2 * small(x, y) + n * .08
                c = lerp((232, 94, 16), (255, 246, 164), v)
            elif i == EYE:
                v = .6 + .3 * small(x, y) + n * .1
                c = lerp((244, 152, 24), (255, 246, 178), v)
                if y % 12 in (5, 6):
                    c = (44, 18, 6)
            elif i == DARK:
                v = .3 + .45 * big(x, y) + n * .1
                c = lerp((38, 32, 28), (82, 72, 62), v)
            else:  # RUNE
                # Glowing golden solar glyphs etched into the obelisk.
                v = .45 + .4 * small(x, y) + n * .1
                if x % 12 in (2, 3, 8, 9) or y % 10 in (2, 7):
                    c = lerp((238, 164, 32), (255, 248, 176), v)
                else:
                    c = lerp((164, 126, 72), (206, 170, 108), v)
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
    atlas.save(OUT / "temple_mammoth_materials.png", optimize=True)
    glow.save(OUT / "temple_mammoth_glow.png", optimize=True)
    print("temple mammoth art written")


if __name__ == "__main__":
    main()
