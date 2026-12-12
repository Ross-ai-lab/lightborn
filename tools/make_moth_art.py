"""Paint the Lantern Moth atlas: 512 by 128, eight 128 by 64 tiles in LanternMothModel's tile order.

The glow atlas carries the amber eye-spots, the pale wing dust and the eyes, drawn full-bright by the eyes layer, so
the moth reads at night as two burning eyes on its wings.
"""

from pathlib import Path
import math
import random

from PIL import Image, ImageDraw

ROOT = Path(__file__).resolve().parent.parent
OUT = ROOT / "src/main/resources/assets/lightborn/textures/entity"
W, H = 128, 64
FUR, WING, SPOT, FEATHER, BELLY, DUST, LEG, EYE = range(8)
PAL = {
    FUR: ((74, 58, 44), (150, 126, 98)),       # dusty brown fur
    WING: ((58, 44, 50), (132, 104, 96)),      # dusk-brown wing with violet in the dark
    SPOT: ((255, 150, 30), (255, 236, 150)),   # amber eye-spot
    FEATHER: ((170, 150, 96), (236, 222, 170)),  # pale gold antenna plumes
    BELLY: ((60, 46, 40), (120, 96, 80)),      # ringed abdomen
    DUST: ((210, 196, 150), (255, 248, 210)),  # pale scale dust
    LEG: ((40, 30, 26), (80, 64, 54)),
    EYE: ((255, 210, 90), (255, 255, 220)),    # lantern eyes
}


def tile(i):
    dark, light = PAL[i]
    rng = random.Random(7300 + i)
    img = Image.new("RGBA", (W, H))
    for y in range(H):
        for x in range(W):
            v = rng.random() * .35 + .35
            if i == WING:
                # Wavy dark bands across the wing, as on a real moth.
                v = .35 + .4 * (math.sin(x * .32 + math.sin(y * .5) * 1.5) * .5 + .5) + rng.random() * .15
            if i == SPOT:
                # A ringed eye: a dark pupil, a bright ring, a soft rim, repeated so any box face shows one.
                d = math.hypot((x % 10) - 4.5, (y % 10) - 4.5)
                v = .1 if d < 1.3 else 1 if d < 3.2 else .55
            if i in (EYE, DUST):
                v = .6 + rng.random() * .4
            img.putpixel((x, y), (*(round(a + (b - a) * min(1, v)) for a, b in zip(dark, light)), 255))
    if i == FUR:
        draw = ImageDraw.Draw(img)
        for _ in range(300):
            x, y = rng.randrange(W), rng.randrange(H)
            draw.line([(x, y), (x + 1, y + 2)], fill=(*light, 255))
    return img


def main():
    atlas = Image.new("RGBA", (W * 4, H * 2))
    glow = Image.new("RGBA", atlas.size)
    for i in range(8):
        at = (i % 4 * W, i // 4 * H)
        t = tile(i)
        atlas.paste(t, at)
        if i in (SPOT, EYE, DUST):
            glow.paste(t, at)
    atlas.save(OUT / "lantern_moth.png")
    glow.save(OUT / "lantern_moth_glow.png")
    print("moth art written")


if __name__ == "__main__":
    main()
