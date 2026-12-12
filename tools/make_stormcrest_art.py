"""Paint the Stormcrest Roc's materials atlas: 1280 by 256, eight 320 by 128 tiles in StormcrestModel's tile order.

The glow atlas carries the lightning streaks and the eyes whole, plus the thin bright edges of the primaries and the
lightning veins inside the thundercloud crest, so the bird crackles at night.
"""

from pathlib import Path
import math
import random

from PIL import Image

ROOT = Path(__file__).resolve().parent.parent
OUT = ROOT / "src/main/resources/assets/lightborn/textures/entity"
SIZE = W, H = 320, 128
PLUMAGE, BREAST, STORM, BOLT, BEAK, TALON, EYE, QUILL = range(8)
PAL = {
    PLUMAGE: ((48, 58, 84), (118, 132, 164)),    # slate storm plumage
    BREAST: ((168, 176, 196), (236, 240, 248)),  # pale breast, a gull's
    STORM: ((120, 128, 156), (236, 240, 252)),      # thundercloud crest and ruff
    BOLT: ((255, 236, 120), (255, 255, 236)),    # full-bright lightning
    BEAK: ((176, 120, 30), (250, 206, 96)),      # gold horn beak and claws
    TALON: ((40, 36, 40), (104, 96, 92)),        # scaled legs
    EYE: ((150, 236, 255), (250, 255, 255)),     # electric eyes
    QUILL: ((26, 30, 46), (82, 92, 124)),        # dark flight feathers
}
SPARK = (255, 246, 170, 255)


def tile(i):
    dark, light = PAL[i]
    rng = random.Random(9100 + i)
    img = Image.new("RGBA", SIZE)
    lit = Image.new("RGBA", SIZE)
    broad = [[rng.uniform(.25, .85) for _ in range(W // 8 + 1)] for _ in range(H // 8 + 1)]
    for y in range(H):
        for x in range(W):
            v = broad[y // 8][x // 8] * .5 + rng.random() * .25 + .15
            if i in (PLUMAGE, QUILL):
                # Overlapping feather scallops, each with a darker shaft.
                fx, fy = x % 10, (y + (x // 10) * 5) % 12
                v = .3 + .55 * (fy / 12) + (.15 if fx in (4, 5) else 0) * -1 + rng.random() * .1
                if i == QUILL and fy == 11:
                    img.putpixel((x, y), SPARK)  # a bright edge on every flight feather
                    lit.putpixel((x, y), SPARK)
                    continue
            if i == BREAST:
                v = .5 + .4 * (((y // 4) + (x // 6)) % 2) * .4 + rng.random() * .2
            if i == STORM:
                # Billowing cloud, with forked lightning veins inside.
                v = .2 + .6 * (math.sin(x * .15 + math.sin(y * .2) * 2) * math.cos(y * .12) * .5 + .5)
                if abs((x + int(8 * math.sin(y * .3) + 4 * math.sin(y * 1.1))) % 18 - 9) < 1:
                    img.putpixel((x, y), SPARK)
                    lit.putpixel((x, y), SPARK)
                    continue
            if i == BOLT:
                v = .6 + rng.random() * .4
            if i == TALON:
                v = .3 + .5 * (1 if (x % 6 == 0 or y % 5 == 0) else .6) * rng.uniform(.6, 1)
            if i == BEAK:
                v = .4 + .5 * (y % 32) / 32 + rng.random() * .1
            if i == EYE:
                v = .7 + rng.random() * .3
            img.putpixel((x, y), (*(round(a + (b - a) * max(0, min(1, v))) for a, b in zip(dark, light)), 255))
    if i in (BOLT, EYE):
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
    atlas.save(OUT / "stormcrest_roc_materials.png")
    glow.save(OUT / "stormcrest_roc_glow.png")
    print("stormcrest roc art written")


if __name__ == "__main__":
    main()
