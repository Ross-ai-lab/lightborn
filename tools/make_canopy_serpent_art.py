"""Paint the Canopy Serpent's materials atlas: 1280 by 256, eight tiles in CanopySerpentModel's tile order.

The glow atlas carries the venom-green eye stripes, eyes and the centre crest tip, so at night the Serpent shows as
two green slashes and a green spark swaying high in the dark.
"""

from pathlib import Path
import math
import random

from PIL import Image

ROOT = Path(__file__).resolve().parent.parent
OUT = ROOT / "src/main/resources/assets/lightborn/textures/entity"
SIZE = W, H = 320, 128
SCALE, BELLY, SCARLET, VENOM, GOLD, BLUE, FANG, DARK = range(8)
PAL = {
    SCALE: ((20, 92, 54), (70, 176, 98)),       # emerald scales
    BELLY: ((196, 160, 60), (246, 220, 120)),   # gold belly plates
    SCARLET: ((150, 24, 30), (236, 70, 56)),    # scarlet feathers
    VENOM: ((120, 255, 80), (230, 255, 190)),   # full-bright venom green
    GOLD: ((214, 156, 30), (255, 220, 90)),     # gold feathers
    BLUE: ((24, 70, 170), (80, 160, 240)),      # blue feathers
    FANG: ((214, 210, 196), (252, 250, 240)),   # ivory fangs
    DARK: ((10, 36, 22), (30, 70, 44)),         # dark brow scales
}


def tile(i):
    dark, light = PAL[i]
    rng = random.Random(4100 + i)
    img = Image.new("RGBA", SIZE)
    for y in range(H):
        for x in range(W):
            v = .45 + rng.random() * .25
            if i in (SCALE, DARK):
                # Overlapping scales: each 6 by 4 scale lit at its top, dark at its edge, rows offset.
                sx = (x + (y // 4 % 2) * 3) % 6
                sy = y % 4
                v = .25 + .6 * (1 - sy / 4) * (1 - abs(sx - 3) / 4) + rng.random() * .1
                if (x // 6 + y // 24) % 7 == 0:
                    v += .2  # a brighter diamond band
            if i == BELLY:
                v = .3 if y % 5 == 0 else .7 + rng.random() * .2
            if i in (SCARLET, GOLD, BLUE):
                # Feather barbs: fine diagonal strokes off a central shaft.
                v = .45 + .4 * (((x + y) % 4) / 3) + rng.random() * .1
                if x % 16 in (7, 8):
                    v = .95
            if i == VENOM:
                v = .7 + .3 * (math.sin(x * .5 + y * .3) * .5 + .5)
            img.putpixel((x, y), (*(round(a + (b - a) * max(0, min(1, v))) for a, b in zip(dark, light)), 255))
    return img


def main():
    atlas = Image.new("RGBA", (W * 4, H * 2))
    glow = Image.new("RGBA", atlas.size)
    for i in range(8):
        at = (i % 4 * W, i // 4 * H)
        t = tile(i)
        atlas.paste(t, at)
        if i == VENOM:
            glow.paste(t, at)
    atlas.save(OUT / "canopy_serpent_materials.png")
    glow.save(OUT / "canopy_serpent_glow.png")
    print("canopy serpent art written")


if __name__ == "__main__":
    main()
