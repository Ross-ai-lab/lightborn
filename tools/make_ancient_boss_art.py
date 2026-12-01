"""Paint the original stone, metal, and glow atlas used by both ancient boss models."""

from pathlib import Path
import random

from PIL import Image, ImageDraw


ROOT = Path(__file__).resolve().parent.parent
OUT = ROOT / "src/main/resources/assets/lightborn/textures/entity"
SIZE = 320, 128
PALETTES = (
    ((29, 37, 49), (81, 101, 112)),     # worn tomb stone
    ((43, 57, 69), (129, 152, 157)),   # ribs and inlaid stone
    ((54, 51, 33), (168, 123, 66)),    # warm aged brass
    ((106, 66, 25), (248, 192, 85)),   # bright rims
    ((27, 145, 122), (144, 255, 208)), # jade crypt light
    ((199, 89, 23), (255, 250, 154)),  # sun and its lenses
    ((24, 26, 42), (67, 74, 111)),     # iron rings and door shadow
    ((82, 83, 70), (182, 184, 149)),   # carved ivory stone
)


def swatch(index, dark, light):
    rng = random.Random(1109 + index)
    tile = Image.new("RGBA", SIZE)
    broad = [[rng.uniform(.12, .87) for _ in range(SIZE[0] // 8)] for _ in range(16)]
    for y in range(SIZE[1]):
        for x in range(SIZE[0]):
            value = broad[y // 8][x // 8] * .62 + rng.random() * .28 + .1
            if index in (4, 5):
                value = .61 + value * .39
            if index in (2, 3, 6) and (x - y) % 19 == 0:
                value = min(1, value + .18)
            tile.putpixel((x, y), (*(round(a + (b - a) * value) for a, b in zip(dark, light)), 255))
    if index in (0, 1, 7):
        brush = ImageDraw.Draw(tile)
        for _ in range(80):
            x, y = rng.randrange(SIZE[0] - 8), rng.randrange(123)
            brush.line([(x, y), (x + 3, y + 1), (x + 4, y + 3), (x + 7, y + 3)], fill=(*dark, 255))
            brush.point((x + 4, y + 4), fill=(*light, 255))
    return tile


def main():
    atlas = Image.new("RGBA", (SIZE[0] * 4, SIZE[1] * 2))
    glow = Image.new("RGBA", atlas.size)
    for index, (dark, light) in enumerate(PALETTES):
        point = (index % 4 * SIZE[0], index // 4 * SIZE[1])
        texels = swatch(index, dark, light)
        atlas.paste(texels, point)
        if index in (4, 5):
            glow.paste(texels, point)
    atlas.save(OUT / "ancient_boss_materials.png")
    glow.save(OUT / "ancient_boss_glow.png")


if __name__ == "__main__":
    main()
