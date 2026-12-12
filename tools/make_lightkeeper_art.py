"""Paint the Lightkeeper's materials atlas: 1280 by 256, eight 320 by 128 tiles in LightkeeperModel's tile order.

The glow atlas carries the lens and the lantern and window panes whole, so at night the Lightkeeper shows as a
lit lantern room and two lit windows walking along the shore.
"""

from pathlib import Path
import math
import random

from PIL import Image

ROOT = Path(__file__).resolve().parent.parent
OUT = ROOT / "src/main/resources/assets/lightborn/textures/entity"
SIZE = W, H = 320, 128
STONE, STRIPE, BRASS, LENS, PANE, BARNACLE, IRON, WEED = range(8)
PAL = {
    STONE: ((178, 172, 160), (246, 242, 232)),   # whitewashed stone
    STRIPE: ((140, 30, 30), (214, 70, 56)),      # red bands
    BRASS: ((120, 84, 30), (226, 184, 90)),      # brass gallery, dome and mullions
    LENS: ((255, 230, 140), (255, 255, 240)),    # full-bright lens
    PANE: ((200, 236, 255), (250, 255, 255)),    # lit panes
    BARNACLE: ((96, 96, 90), (196, 192, 176)),   # barnacle crust
    IRON: ((24, 26, 30), (80, 84, 92)),          # iron rail
    WEED: ((30, 70, 40), (90, 140, 70)),         # sea weed
}


def tile(i):
    dark, light = PAL[i]
    rng = random.Random(5150 + i)
    img = Image.new("RGBA", SIZE)
    broad = [[rng.uniform(.25, .85) for _ in range(W // 8 + 1)] for _ in range(H // 8 + 1)]
    for y in range(H):
        for x in range(W):
            v = broad[y // 8][x // 8] * .5 + rng.random() * .25 + .15
            if i in (STONE, STRIPE):
                # Courses of dressed stone: mortar lines every few pixels, offset each row.
                row = y // 6
                mortar = y % 6 == 0 or (x + row * 5) % 12 == 0
                v = .25 if mortar else .65 + rng.random() * .3
            if i == BARNACLE:
                d = math.hypot(x % 7 - 3, y % 7 - 3)
                v = .9 if d < 1.5 else .35 if d < 3 else .6 + rng.random() * .2
            if i == WEED:
                v = .3 + .55 * (math.sin(x * .7 + math.sin(y * .3) * 2) * .5 + .5)
            if i in (LENS, PANE):
                v = .6 + .4 * (math.sin(x * .5) * math.cos(y * .5) * .5 + .5)
            if i == BRASS:
                v = .35 + .55 * (y % 10) / 10 + rng.random() * .1
            img.putpixel((x, y), (*(round(a + (b - a) * max(0, min(1, v))) for a, b in zip(dark, light)), 255))
    return img


def main():
    atlas = Image.new("RGBA", (W * 4, H * 2))
    glow = Image.new("RGBA", atlas.size)
    for i in range(8):
        at = (i % 4 * W, i // 4 * H)
        t = tile(i)
        atlas.paste(t, at)
        if i in (LENS, PANE):
            glow.paste(t, at)
    atlas.save(OUT / "lightkeeper_materials.png")
    glow.save(OUT / "lightkeeper_glow.png")
    print("lightkeeper art written")


if __name__ == "__main__":
    main()
