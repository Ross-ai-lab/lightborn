"""Paint the Terracotta Titan's materials atlas: 1280 by 256, eight tiles in TerracottaTitanModel's tile order.

The glow atlas carries the gold veins and the eyes whole, so at night the Titan shows as a web of gold cracks and two
gold eyes walking through the canyon.
"""

from pathlib import Path
import math
import random

from PIL import Image

ROOT = Path(__file__).resolve().parent.parent
OUT = ROOT / "src/main/resources/assets/lightborn/textures/entity"
SIZE = W, H = 320, 128
RED, ORANGE, YELLOW, GOLD, GLAZE, EYE, BROWN, WHITE = range(8)
PAL = {
    RED: ((156, 66, 44), (214, 108, 76)),        # red terracotta
    ORANGE: ((196, 104, 44), (244, 156, 84)),    # orange terracotta
    YELLOW: ((206, 154, 52), (250, 206, 106)),   # yellow terracotta
    GOLD: ((255, 190, 40), (255, 246, 150)),    # full-bright gold veins
    GLAZE: ((50, 104, 196), (240, 244, 250)),    # glazed blue and white tile
    EYE: ((255, 210, 60), (255, 252, 200)),     # gold eyes
    BROWN: ((96, 62, 42), (150, 104, 74)),       # brown terracotta
    WHITE: ((214, 190, 174), (246, 232, 220)),  # white terracotta
}


def tile(i):
    dark, light = PAL[i]
    rng = random.Random(6200 + i)
    img = Image.new("RGBA", SIZE)
    broad = [[rng.uniform(.3, .8) for _ in range(W // 6 + 1)] for _ in range(H // 6 + 1)]
    for y in range(H):
        for x in range(W):
            # Fired clay: soft mottling, fine horizontal sediment lines, a few chips.
            v = broad[y // 6][x // 6] * .5 + rng.random() * .2 + .2
            if y % 5 == 0:
                v -= .12
            if rng.random() < .01:
                v = .1
            if i == GLAZE:
                # A glazed tile pattern: a blue diamond lattice on white.
                d = (abs((x % 12) - 6) + abs((y % 12) - 6))
                v = .95 if d > 4 else .1 if d in (3, 4) else .55
            if i in (GOLD, EYE):
                v = .6 + .4 * (math.sin(x * .4 + y * .7) * .5 + .5)
            img.putpixel((x, y), (*(round(a + (b - a) * max(0, min(1, v))) for a, b in zip(dark, light)), 255))
    return img


def main():
    atlas = Image.new("RGBA", (W * 4, H * 2))
    glow = Image.new("RGBA", atlas.size)
    for i in range(8):
        at = (i % 4 * W, i // 4 * H)
        t = tile(i)
        atlas.paste(t, at)
        if i in (GOLD, EYE):
            glow.paste(t, at)
    atlas.save(OUT / "terracotta_titan_materials.png")
    glow.save(OUT / "terracotta_titan_glow.png")
    print("terracotta titan art written")


if __name__ == "__main__":
    main()
