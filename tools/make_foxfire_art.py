"""Paint the Foxfire's materials atlas: 1280 by 256, eight 320 by 128 tiles in FoxfireModel's tile order.

The glow atlas carries the foxfire tufts, the eyes and the red spirit markings whole, so at night the fox shows as
nine blue flames, two gold eyes and a red sign on its brow.
"""

from pathlib import Path
import math
import random

from PIL import Image

ROOT = Path(__file__).resolve().parent.parent
OUT = ROOT / "src/main/resources/assets/lightborn/textures/entity"
SIZE = W, H = 320, 128
FUR, CREAM, SOCK, FLAME, EYE, MARK, NOSE, RUFF = range(8)
PAL = {
    FUR: ((168, 70, 26), (236, 136, 58)),        # russet fur
    CREAM: ((214, 196, 172), (252, 246, 236)),   # cream chest, cheeks and tail tips
    SOCK: ((22, 18, 18), (70, 58, 54)),          # black socks and ear tips
    FLAME: ((120, 220, 255), (240, 255, 255)),   # full-bright foxfire
    EYE: ((255, 196, 60), (255, 246, 190)),      # gold eyes
    MARK: ((220, 30, 40), (255, 110, 100)),      # red spirit markings
    NOSE: ((16, 12, 12), (50, 40, 40)),
    RUFF: ((196, 96, 40), (250, 190, 120)),      # lighter neck ruff
}


def tile(i):
    dark, light = PAL[i]
    rng = random.Random(6600 + i)
    img = Image.new("RGBA", SIZE)
    broad = [[rng.uniform(.25, .85) for _ in range(W // 8 + 1)] for _ in range(H // 8 + 1)]
    for y in range(H):
        for x in range(W):
            v = broad[y // 8][x // 8] * .5 + rng.random() * .25 + .15
            if i in (FUR, RUFF, CREAM):
                # Fur strands: short diagonal streaks.
                v = .35 + .45 * (math.sin((x + y * .6) * .9 + math.sin(y * .3)) * .5 + .5) + rng.random() * .15
            if i == FLAME:
                v = .5 + .5 * (math.sin(y * .35 + math.sin(x * .3) * 2) * .5 + .5)
            if i in (EYE, MARK):
                v = .7 + rng.random() * .3
            img.putpixel((x, y), (*(round(a + (b - a) * max(0, min(1, v))) for a, b in zip(dark, light)), 255))
    return img


def main():
    atlas = Image.new("RGBA", (W * 4, H * 2))
    glow = Image.new("RGBA", atlas.size)
    for i in range(8):
        at = (i % 4 * W, i // 4 * H)
        t = tile(i)
        atlas.paste(t, at)
        if i in (FLAME, EYE, MARK):
            glow.paste(t, at)
    atlas.save(OUT / "foxfire_materials.png")
    glow.save(OUT / "foxfire_glow.png")
    print("foxfire art written")


if __name__ == "__main__":
    main()
