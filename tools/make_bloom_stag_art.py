"""Paint the Bloom Stag's materials atlas: 1280 by 256, eight 320 by 128 tiles in BloomStagModel's tile order.

The glow atlas carries the blossom hearts and the eyes, drawn full-bright, so the antler tree glows softly at night.
"""

from pathlib import Path
import math
import random

from PIL import Image, ImageDraw

ROOT = Path(__file__).resolve().parent.parent
OUT = ROOT / "src/main/resources/assets/lightborn/textures/entity"
SIZE = W, H = 320, 128
HIDE, BELLY, BARK, BLOSSOM, PETAL, HOOF, EYE, MOSS = range(8)
PAL = {
    HIDE: ((150, 96, 58), (214, 162, 112)),      # warm fawn hide
    BELLY: ((210, 186, 156), (246, 234, 214)),   # cream belly, muzzle and ruff
    BARK: ((58, 36, 34), (120, 82, 70)),         # cherry bark
    BLOSSOM: ((230, 120, 170), (255, 210, 232)),  # blossom clouds
    PETAL: ((255, 196, 226), (255, 250, 252)),   # full-bright blossom hearts
    HOOF: ((40, 30, 30), (90, 70, 64)),
    EYE: ((255, 210, 236), (255, 255, 255)),     # pale glowing eyes
    MOSS: ((70, 104, 50), (140, 180, 90)),       # moss along the spine
}


def tile(i):
    dark, light = PAL[i]
    rng = random.Random(5500 + i)
    img = Image.new("RGBA", SIZE)
    broad = [[rng.uniform(.2, .85) for _ in range(W // 8 + 1)] for _ in range(H // 8 + 1)]
    for y in range(H):
        for x in range(W):
            v = broad[y // 8][x // 8] * .55 + rng.random() * .3 + .1
            if i == HIDE:
                # A few pale dapples on the fawn, as on a young deer.
                if math.hypot((x * 7 + y * 3) % 23 - 11, (y * 5) % 19 - 9) < 2.2:
                    v = 1.15
            if i == BARK:
                v = .3 + .5 * (math.sin(y * .7 + math.sin(x * .2) * 2) * .5 + .5) + rng.random() * .15
            if i == BLOSSOM:
                # Petal clusters: bright five-petal flowers on a deeper pink.
                d = math.hypot((x % 12) - 6, (y % 12) - 6)
                v = .95 if d < 3.5 else .45 + rng.random() * .25
            if i in (PETAL, EYE):
                v = .7 + rng.random() * .3
            img.putpixel((x, y), (*(round(a + (b - a) * min(1, v)) for a, b in zip(dark, light)), 255))
    if i == BLOSSOM:
        draw = ImageDraw.Draw(img)
        for _ in range(160):
            x, y = rng.randrange(W), rng.randrange(H)
            draw.point((x, y), fill=(255, 245, 120, 255))  # yellow stamens
    return img


def main():
    atlas = Image.new("RGBA", (W * 4, H * 2))
    glow = Image.new("RGBA", atlas.size)
    for i in range(8):
        at = (i % 4 * W, i // 4 * H)
        t = tile(i)
        atlas.paste(t, at)
        if i in (PETAL, EYE):
            glow.paste(t, at)
    atlas.save(OUT / "bloom_stag_materials.png")
    glow.save(OUT / "bloom_stag_glow.png")
    print("bloom stag art written")


if __name__ == "__main__":
    main()
