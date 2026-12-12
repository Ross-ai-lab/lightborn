"""Paint the Skyray's materials atlas: 1280 by 256, eight 320 by 128 tiles in SkyrayModel's tile order.

The glow atlas carries the wing spots, the eyes and the tail barb whole, so at night the Skyray shows as rows of
pale lights gliding over the hills with a lit sting trailing behind.
"""

from pathlib import Path
import math
import random

from PIL import Image

ROOT = Path(__file__).resolve().parent.parent
OUT = ROOT / "src/main/resources/assets/lightborn/textures/entity"
SIZE = W, H = 320, 128
BACK, BELLY, EDGE, SPOT, FIN, EYE, TAIL, BARB = range(8)
PAL = {
    BACK: ((60, 120, 186), (150, 210, 246)),      # sky-blue back
    BELLY: ((206, 222, 236), (252, 254, 255)),   # pale belly
    EDGE: ((22, 48, 92), (70, 120, 180)),        # deep blue wing edges and ridge
    SPOT: ((220, 244, 255), (255, 255, 255)),    # full-bright cloud spots
    FIN: ((60, 110, 168), (150, 200, 240)),      # head fins
    EYE: ((255, 220, 120), (255, 250, 220)),     # gold eyes
    TAIL: ((30, 60, 110), (90, 140, 200)),       # tail segments
    BARB: ((160, 230, 255), (250, 255, 255)),    # full-bright barb
}


def tile(i):
    dark, light = PAL[i]
    rng = random.Random(7300 + i)
    img = Image.new("RGBA", SIZE)
    broad = [[rng.uniform(.25, .85) for _ in range(W // 8 + 1)] for _ in range(H // 8 + 1)]
    for y in range(H):
        for x in range(W):
            v = broad[y // 8][x // 8] * .5 + rng.random() * .25 + .15
            if i == BACK:
                # Soft streaks like wind over the skin, lighter toward the edges of each face.
                v = .35 + .45 * (math.sin(x * .08 + math.sin(y * .15) * 1.5) * .5 + .5) + rng.random() * .1
            if i == TAIL:
                v = .3 + .5 * (y % 8 < 2) + rng.random() * .2
            if i in (SPOT, BARB, EYE):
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
        if i in (SPOT, EYE, BARB):
            glow.paste(t, at)
    atlas.save(OUT / "skyray_materials.png")
    glow.save(OUT / "skyray_glow.png")
    print("skyray art written")


if __name__ == "__main__":
    main()
