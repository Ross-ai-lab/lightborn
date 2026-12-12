"""Paint the Tidebell's materials atlas: 1280 by 256, eight 320 by 128 tiles in TidebellModel's tile order.

The glow atlas carries the heart, the eye-spots and the ruffled arms whole, plus only the vein lines of the bell and
the light dots of the legs, so at night the jellyfish shows as a lantern of veins and spots.
"""

from pathlib import Path
import math
import random

from PIL import Image, ImageDraw

ROOT = Path(__file__).resolve().parent.parent
OUT = ROOT / "src/main/resources/assets/lightborn/textures/entity"
SIZE = W, H = 320, 128
BELL, RIM, CORE, TENTACLE, FRILL, SPOT, CORAL, SHELL = range(8)
PAL = {
    BELL: ((34, 70, 128), (110, 190, 226)),       # sea-glass bell
    RIM: ((62, 34, 112), (168, 116, 226)),        # violet frilled skirt
    CORE: ((236, 92, 186), (255, 232, 250)),      # full-bright pink heart
    TENTACLE: ((40, 82, 138), (150, 206, 236)),   # banded legs
    FRILL: ((132, 96, 226), (236, 214, 255)),     # lavender ruffles
    SPOT: ((96, 240, 232), (236, 255, 255)),      # cyan eye-spots
    CORAL: ((190, 62, 58), (255, 150, 110)),      # coral on the crown
    SHELL: ((150, 128, 104), (240, 226, 196)),    # barnacles and foot shells
}
VEIN = (196, 252, 255, 255)
DOT = (150, 255, 240, 255)


def tile(i):
    dark, light = PAL[i]
    rng = random.Random(7700 + i)
    img = Image.new("RGBA", SIZE)
    lit = Image.new("RGBA", SIZE)
    broad = [[rng.uniform(.25, .85) for _ in range(W // 8 + 1)] for _ in range(H // 8 + 1)]
    for y in range(H):
        for x in range(W):
            v = broad[y // 8][x // 8] * .5 + rng.random() * .25 + .15
            if i == BELL:
                # Soft rings like the growth bands of a bell, with radial veins running down it.
                v = .35 + .35 * (math.sin(y * .45) * .5 + .5) + rng.random() * .15
                if (x + int(math.sin(y * .25) * 3)) % 14 in (0, 1):
                    img.putpixel((x, y), VEIN)
                    lit.putpixel((x, y), VEIN)
                    continue
            if i == RIM:
                v = .3 + .6 * (math.sin(x * .9) * .5 + .5) * (.6 + .4 * math.sin(y * .5)) + rng.random() * .1
            if i == TENTACLE:
                v = .3 + .45 * (math.sin(y * .8) * .5 + .5) + rng.random() * .15
                if (x % 9, y % 7) in ((4, 3), (5, 3), (4, 4), (5, 4)):
                    img.putpixel((x, y), DOT)
                    lit.putpixel((x, y), DOT)
                    continue
            if i == FRILL:
                v = .45 + .5 * (math.sin(x * 1.3 + math.sin(y * .4) * 2) * .5 + .5)
            if i == CORE:
                d = math.hypot((x % 16) - 8, (y % 16) - 8)
                v = 1 - d / 14 + rng.random() * .2
            if i == SPOT:
                v = .75 + rng.random() * .25
            if i == CORAL:
                v = .3 + .6 * (1 if (x // 3 + y // 3) % 4 == 0 else rng.random() * .6)
            if i == SHELL:
                v = .35 + .55 * (math.sin(math.hypot(x % 10 - 5, y % 10 - 5) * 1.6) * .5 + .5)
            img.putpixel((x, y), (*(round(a + (b - a) * max(0, min(1, v))) for a, b in zip(dark, light)), 255))
    if i == CORE:
        draw = ImageDraw.Draw(img)
        for _ in range(140):
            x, y = rng.randrange(W), rng.randrange(H)
            draw.point((x, y), fill=(255, 236, 150, 255))  # gold flecks in the heart
    if i in (CORE, SPOT, FRILL):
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
    atlas.save(OUT / "tidebell_materials.png")
    glow.save(OUT / "tidebell_glow.png")
    print("tidebell art written")


if __name__ == "__main__":
    main()
