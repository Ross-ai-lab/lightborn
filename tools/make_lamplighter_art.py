"""Paint the Lamplighter's materials atlas: 1280 by 256, eight 320 by 128 tiles in LamplighterModel's tile order.

The glow atlas carries the soul flame, the eyes and the candle wax whole, plus the faint embroidered sigils on the
robe, so in a dark forest the Lamplighter shows as a floating lantern, two eyes and a ring of candles.
"""

from pathlib import Path
import math
import random

from PIL import Image

ROOT = Path(__file__).resolve().parent.parent
OUT = ROOT / "src/main/resources/assets/lightborn/textures/entity"
SIZE = W, H = 320, 128
ROBE, HEM, IRON, FLAME, BONE, HOOD, EYE, WAX = range(8)
PAL = {
    ROBE: ((52, 62, 58), (132, 146, 134)),          # moss-grey robe
    HEM: ((40, 50, 44), (110, 124, 106)),           # wet, frayed hem
    IRON: ((14, 12, 16), (70, 66, 72)),          # black iron
    FLAME: ((90, 220, 255), (236, 255, 255)),    # full-bright soul flame
    BONE: ((150, 144, 128), (222, 216, 196)),    # bone-thin hands
    HOOD: ((58, 64, 66), (146, 156, 150)),        # deep cowl
    EYE: ((180, 250, 255), (255, 255, 255)),     # pale eyes in the dark
    WAX: ((220, 206, 170), (255, 248, 226)),     # candle wax
}
SIGIL = (120, 230, 255, 255)


def tile(i):
    dark, light = PAL[i]
    rng = random.Random(4400 + i)
    img = Image.new("RGBA", SIZE)
    lit = Image.new("RGBA", SIZE)
    broad = [[rng.uniform(.25, .85) for _ in range(W // 8 + 1)] for _ in range(H // 8 + 1)]
    for y in range(H):
        for x in range(W):
            v = broad[y // 8][x // 8] * .5 + rng.random() * .25 + .15
            if i in (ROBE, HOOD):
                # Heavy cloth folds running down, with a faint embroidered sigil band.
                v = .3 + .45 * (math.sin(x * .35 + math.sin(y * .05) * 2) * .5 + .5) + rng.random() * .12
                if i == ROBE and 40 <= y % 64 <= 42 and (x // 3) % 4 != 0:
                    img.putpixel((x, y), SIGIL)
                    lit.putpixel((x, y), SIGIL)
                    continue
            if i == HEM:
                v = .25 + .45 * (math.sin(x * .5) * .5 + .5) * (1 - (y % 32) / 48) + rng.random() * .15
            if i == IRON:
                v = .3 + .4 * (1 if (x % 8 == 0 or y % 8 == 0) else .5) + rng.random() * .15
            if i == FLAME:
                v = .55 + .45 * (math.sin(y * .3 + math.sin(x * .4) * 2) * .5 + .5)
            if i == BONE:
                v = .45 + .4 * (math.sin(y * .7) * .5 + .5) + rng.random() * .1
            if i == WAX:
                v = .7 + .2 * ((y % 12) > 9) + rng.random() * .1
            if i == EYE:
                v = .8 + rng.random() * .2
            img.putpixel((x, y), (*(round(a + (b - a) * max(0, min(1, v))) for a, b in zip(dark, light)), 255))
    if i in (FLAME, EYE, WAX):
        lit = img
    return img, lit


def main():
    atlas = Image.new("RGBA", (W * 4, H * 2))
    glow = Image.new("RGBA", atlas.size)
    for i in range(8):
        at = (i % 4 * W, i // 4 * H)
        t, lit = tile(i)
        atlas.paste(t, at)
        glow.paste(lit, at)
    atlas.save(OUT / "lamplighter_materials.png")
    glow.save(OUT / "lamplighter_glow.png")
    print("lamplighter art written")


if __name__ == "__main__":
    main()
