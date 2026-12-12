"""Paint the Moth Queen's materials atlas: 1280 by 256, eight 320 by 128 tiles in MothQueenModel's tile order.

The glow atlas carries the wing eye-spots and her eyes whole, plus the pale scale lines of the wing pattern, so at
night her raised wings show as two great staring eyes over a lace of faint light.
"""

from pathlib import Path
import math
import random

from PIL import Image

ROOT = Path(__file__).resolve().parent.parent
OUT = ROOT / "src/main/resources/assets/lightborn/textures/entity"
SIZE = W, H = 320, 128
FUR, BODY, WING, SPOT, EDGE, ANTENNA, EYE, LEG = range(8)
PAL = {
    FUR: ((200, 190, 176), (252, 248, 240)),     # white fur collar and head
    BODY: ((70, 52, 60), (150, 120, 128)),       # dusky body
    WING: ((44, 32, 92), (128, 96, 186)),        # deep indigo wings
    SPOT: ((255, 200, 70), (255, 252, 220)),     # full-bright eye-spots
    EDGE: ((150, 120, 70), (236, 214, 160)),     # pale gold edges and spot rings
    ANTENNA: ((170, 130, 50), (250, 220, 130)),  # feathery gold antennae
    EYE: ((170, 90, 255), (240, 210, 255)),      # violet eyes
    LEG: ((30, 22, 26), (90, 70, 76)),
}
LACE = (190, 170, 255, 255)


def tile(i):
    dark, light = PAL[i]
    rng = random.Random(2200 + i)
    img = Image.new("RGBA", SIZE)
    lit = Image.new("RGBA", SIZE)
    broad = [[rng.uniform(.25, .85) for _ in range(W // 8 + 1)] for _ in range(H // 8 + 1)]
    for y in range(H):
        for x in range(W):
            v = broad[y // 8][x // 8] * .5 + rng.random() * .25 + .15
            if i == WING:
                # Wavy bands of scales, crossed by pale lace lines that glow faintly at night.
                v = .3 + .5 * (math.sin(y * .25 + math.sin(x * .12) * 3) * .5 + .5) + rng.random() * .1
                if abs(math.sin(x * .09 + y * .04) * 14 - (y % 28) + 14) < .6:
                    img.putpixel((x, y), LACE)
                    lit.putpixel((x, y), LACE)
                    continue
            if i == FUR:
                v = .55 + .4 * (math.sin(x * 1.3 + y * .7) * .5 + .5) * rng.uniform(.6, 1)
            if i == SPOT:
                # A pupil, iris and highlight repeated so any face shows an eye.
                d = math.hypot(x % 20 - 10, y % 20 - 10)
                v = .15 if d < 3 else .65 if d < 7 else 1
            if i == EYE:
                v = .7 + rng.random() * .3
            img.putpixel((x, y), (*(round(a + (b - a) * max(0, min(1, v))) for a, b in zip(dark, light)), 255))
    if i in (SPOT, EYE):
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
    atlas.save(OUT / "moth_queen_materials.png")
    glow.save(OUT / "moth_queen_glow.png")
    print("moth queen art written")


if __name__ == "__main__":
    main()
