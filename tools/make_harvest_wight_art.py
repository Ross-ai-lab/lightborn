"""Paint the Harvest Wight's materials atlas: 1280 by 256, eight 320 by 128 tiles in HarvestWightModel's tile order.

The glow atlas carries the lit eyes and grin of the pumpkin, the scythe's edge and the crows' eyes, so at night the
Wight shows as a carved face, a thin line of light and two pairs of red pinpricks.
"""

from pathlib import Path
import math
import random

from PIL import Image

ROOT = Path(__file__).resolve().parent.parent
OUT = ROOT / "src/main/resources/assets/lightborn/textures/entity"
SIZE = W, H = 320, 128
COAT, STRAW, PUMPKIN, GLOW, WOOD, IRON, CROW, PATCH = range(8)
PAL = {
    COAT: ((52, 40, 34), (118, 96, 74)),         # threadbare brown coat
    STRAW: ((170, 130, 50), (246, 214, 120)),    # straw and the hat
    PUMPKIN: ((176, 84, 14), (244, 150, 40)),    # pumpkin rind with ribs
    GLOW: ((255, 160, 30), (255, 246, 170)),     # the light inside
    WOOD: ((70, 50, 30), (140, 104, 66)),        # sticks, belt and snath
    IRON: ((70, 72, 78), (190, 194, 202)),       # scythe blade
    CROW: ((10, 10, 14), (46, 44, 60)),          # crows
    PATCH: ((96, 40, 40), (170, 90, 70)),        # red patches, trousers and hat band
}


def tile(i):
    dark, light = PAL[i]
    rng = random.Random(8800 + i)
    img = Image.new("RGBA", SIZE)
    broad = [[rng.uniform(.25, .85) for _ in range(W // 8 + 1)] for _ in range(H // 8 + 1)]
    for y in range(H):
        for x in range(W):
            v = broad[y // 8][x // 8] * .5 + rng.random() * .25 + .15
            if i == STRAW:
                # Straw: thin bright strands at a slant.
                v = .3 + .65 * (1 if (x + y * 2 + rng.randrange(3)) % 5 == 0 else .4) + rng.random() * .1
            if i == PUMPKIN:
                v = .35 + .55 * (math.cos(x * .4) * .5 + .5) + rng.random() * .1
            if i in (COAT, PATCH):
                # Woven cloth with stitches.
                v = .35 + .3 * ((x % 4 == 0) + (y % 4 == 0)) * .5 + rng.random() * .25
                if i == PATCH and (x % 16 in (0, 15) or y % 16 in (0, 15)) and (x + y) % 3 == 0:
                    v = 1.1
            if i == WOOD:
                v = .3 + .5 * (math.sin(x * .6 + math.sin(y * .1) * 3) * .5 + .5)
            if i == IRON:
                v = .3 + .6 * (y % 16) / 16 + rng.random() * .1
            if i == GLOW:
                v = .6 + .4 * (math.sin(y * .6 + x * .3) * .5 + .5)
            img.putpixel((x, y), (*(round(a + (b - a) * max(0, min(1, v))) for a, b in zip(dark, light)), 255))
    return img


def main():
    atlas = Image.new("RGBA", (W * 4, H * 2))
    glow = Image.new("RGBA", atlas.size)
    for i in range(8):
        at = (i % 4 * W, i // 4 * H)
        t = tile(i)
        atlas.paste(t, at)
        if i == GLOW:
            glow.paste(t, at)
    atlas.save(OUT / "harvest_wight_materials.png")
    glow.save(OUT / "harvest_wight_glow.png")
    print("harvest wight art written")


if __name__ == "__main__":
    main()
