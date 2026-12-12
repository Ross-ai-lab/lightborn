"""Paint the Hoarfrost Owl's materials atlas: 1280 by 256, eight 320 by 128 tiles in HoarfrostOwlModel's tile order.

The glow atlas carries the eyes and the icicle ear-tufts whole, so at night the owl shows as two great ice-blue eyes
under two lit horns of ice.
"""

from pathlib import Path
import math
import random

from PIL import Image

ROOT = Path(__file__).resolve().parent.parent
OUT = ROOT / "src/main/resources/assets/lightborn/textures/entity"
SIZE = W, H = 320, 128
PLUME, DOWN, FACE, EYE, BEAK, TALON, ICE, QUILL = range(8)
PAL = {
    PLUME: ((150, 160, 172), (252, 252, 255)),   # white plumage, barred grey
    DOWN: ((196, 204, 214), (255, 255, 255)),    # soft pale down
    FACE: ((214, 220, 228), (255, 255, 255)),    # facial disc
    EYE: ((90, 210, 255), (230, 252, 255)),      # full-bright ice-blue eyes
    BEAK: ((10, 10, 14), (54, 54, 62)),          # black beak and pupils
    TALON: ((30, 30, 36), (90, 90, 100)),        # dark talons
    ICE: ((140, 220, 255), (240, 252, 255)),     # full-bright icicle tufts
    QUILL: ((110, 122, 138), (230, 236, 244)),   # barred flight feathers
}


def tile(i):
    dark, light = PAL[i]
    rng = random.Random(1100 + i)
    img = Image.new("RGBA", SIZE)
    broad = [[rng.uniform(.25, .85) for _ in range(W // 8 + 1)] for _ in range(H // 8 + 1)]
    for y in range(H):
        for x in range(W):
            v = broad[y // 8][x // 8] * .3 + rng.random() * .15 + .55
            if i in (PLUME, QUILL):
                # Grey chevron bars across white feathers, a snowy owl's markings.
                bar = (y + abs((x % 12) - 6)) % (9 if i == PLUME else 6)
                v = .1 if bar == 0 else .85 + rng.random() * .15
            if i == FACE:
                v = .75 + .25 * (math.sin(math.hypot(x % 40 - 20, y % 40 - 20) * .8) * .5 + .5)
            if i in (EYE, ICE):
                v = .6 + .4 * (math.sin(y * .5 + x * .2) * .5 + .5)
            if i in (BEAK, TALON):
                v = .3 + rng.random() * .5
            img.putpixel((x, y), (*(round(a + (b - a) * max(0, min(1, v))) for a, b in zip(dark, light)), 255))
    return img


def main():
    atlas = Image.new("RGBA", (W * 4, H * 2))
    glow = Image.new("RGBA", atlas.size)
    for i in range(8):
        at = (i % 4 * W, i // 4 * H)
        t = tile(i)
        atlas.paste(t, at)
        if i in (EYE, ICE):
            glow.paste(t, at)
    atlas.save(OUT / "hoarfrost_owl_materials.png")
    glow.save(OUT / "hoarfrost_owl_glow.png")
    print("hoarfrost owl art written")


if __name__ == "__main__":
    main()
