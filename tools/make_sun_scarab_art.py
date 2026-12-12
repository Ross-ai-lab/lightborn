"""Paint the Sun Scarab's materials atlas: 1280 by 256, eight 320 by 128 tiles in SunScarabModel's tile order.

The glow atlas carries the sun disc, its rays, the eyes and the shell glyphs whole, so the scarab carries its own
daylight into the night.
"""

from pathlib import Path
import math
import random

from PIL import Image

ROOT = Path(__file__).resolve().parent.parent
OUT = ROOT / "src/main/resources/assets/lightborn/textures/entity"
SIZE = W, H = 320, 128
SHELL, PLATE, LEG, SUN, RAY, EYE, GLYPH, HORN = range(8)
PAL = {
    SHELL: ((60, 96, 40), (232, 196, 70)),       # iridescent gold-green
    PLATE: ((40, 30, 16), (118, 88, 40)),        # dark bronze underplates
    LEG: ((14, 12, 10), (60, 52, 44)),           # black legs
    SUN: ((255, 186, 40), (255, 250, 200)),      # full-bright sun disc
    RAY: ((255, 110, 20), (255, 210, 90)),       # flame rays and the sun's core
    EYE: ((255, 60, 30), (255, 200, 140)),       # ember eyes
    GLYPH: ((40, 220, 200), (190, 255, 245)),    # turquoise glyphs
    HORN: ((120, 84, 30), (220, 176, 90)),       # horn and rake
}


def tile(i):
    dark, light = PAL[i]
    rng = random.Random(3300 + i)
    img = Image.new("RGBA", SIZE)
    broad = [[rng.uniform(.25, .85) for _ in range(W // 8 + 1)] for _ in range(H // 8 + 1)]
    for y in range(H):
        for x in range(W):
            v = broad[y // 8][x // 8] * .5 + rng.random() * .25 + .15
            if i == SHELL:
                # Iridescence: the hue band shifts green to gold across the shell, with fine punctures.
                v = .25 + .7 * (math.sin(x * .05 + y * .09) * .5 + .5) + (-.2 if (x * 7 + y * 13) % 29 == 0 else 0)
            if i == SUN:
                v = .6 + .4 * (math.sin(math.hypot(x % 32 - 16, y % 32 - 16) * .5) * .5 + .5)
            if i == RAY:
                v = .4 + .6 * (math.sin(y * .5 + math.sin(x * .3) * 2) * .5 + .5)
            if i == GLYPH:
                v = .8 + rng.random() * .2
            if i == HORN:
                v = .3 + .55 * (y % 24) / 24 + rng.random() * .1
            img.putpixel((x, y), (*(round(a + (b - a) * max(0, min(1, v))) for a, b in zip(dark, light)), 255))
    return img


def main():
    atlas = Image.new("RGBA", (W * 4, H * 2))
    glow = Image.new("RGBA", atlas.size)
    for i in range(8):
        at = (i % 4 * W, i // 4 * H)
        t = tile(i)
        atlas.paste(t, at)
        if i in (SUN, RAY, EYE, GLYPH):
            glow.paste(t, at)
    atlas.save(OUT / "sun_scarab_materials.png")
    glow.save(OUT / "sun_scarab_glow.png")
    print("sun scarab art written")


if __name__ == "__main__":
    main()
