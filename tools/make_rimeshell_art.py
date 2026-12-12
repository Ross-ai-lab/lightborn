"""Paint Rimeshell's materials atlas: a glacier tortoise with a frozen shrine on its back.

Eight 320x128 tiles on a 1280x256 sheet, in RimeshellModel's tile order. The glow atlas carries only the two lit
tiles (the shrine crystal and the frost runes and eyes), drawn full-bright by the renderer's eyes layer.
"""

from pathlib import Path
import math
import random

from PIL import Image, ImageDraw

ROOT = Path(__file__).resolve().parent.parent
OUT = ROOT / "src/main/resources/assets/lightborn/textures/entity"
SIZE = 320, 128
SHELL, PLATE, SKIN, SNOW, ICE, CRYSTAL, RUNE, BONE = range(8)
PALETTES = {
    SHELL: ((44, 74, 96), (112, 156, 178)),    # old slate-blue shell, sea-worn
    PLATE: ((78, 120, 142), (170, 208, 222)),  # raised scutes, frosted
    SKIN: ((70, 84, 100), (150, 166, 182)),    # thick grey-blue hide
    SNOW: ((176, 196, 214), (250, 253, 255)),  # snowpack
    ICE: ((130, 206, 245), (232, 252, 255)),   # glacier ice
    CRYSTAL: ((60, 200, 255), (230, 255, 255)),  # the shrine's heart
    RUNE: ((120, 220, 255), (255, 255, 255)),  # frost runes and eyes
    BONE: ((150, 146, 128), (232, 226, 204)),  # beak, claws, shrine pillars
}


def tile(index):
    dark, light = PALETTES[index]
    rng = random.Random(4100 + index)
    img = Image.new("RGBA", SIZE)
    broad = [[rng.uniform(.15, .85) for _ in range(SIZE[0] // 8 + 1)] for _ in range(SIZE[1] // 8 + 1)]
    for y in range(SIZE[1]):
        for x in range(SIZE[0]):
            v = broad[y // 8][x // 8] * .6 + rng.random() * .25 + .1
            if index in (CRYSTAL, RUNE):
                v = .62 + v * .38
            if index == ICE:
                # Long pale streaks through the ice, as in a glacier face.
                v = min(1, v * .8 + .25 * (math.sin(x * .09 + y * .31) * .5 + .5))
            if index == SNOW:
                v = .55 + v * .45
            img.putpixel((x, y), (*(round(a + (b - a) * v) for a, b in zip(dark, light)), 255))
    draw = ImageDraw.Draw(img)
    if index in (SHELL, PLATE):
        # Scute seams: a hexagon net, dark on the shell, pale frost on the plates.
        seam = (12, 20, 30, 255) if index == SHELL else (196, 232, 246, 255)
        for cy in range(0, SIZE[1] + 24, 22):
            for cx in range(-12 if (cy // 22) % 2 else 0, SIZE[0] + 24, 26):
                pts = [(cx + 12 * math.cos(a * math.pi / 3), cy + 12 * math.sin(a * math.pi / 3)) for a in range(7)]
                draw.line(pts, fill=seam, width=1)
    if index == SKIN:
        for _ in range(260):
            x, y = rng.randrange(SIZE[0]), rng.randrange(SIZE[1])
            draw.ellipse((x, y, x + 3, y + 2), outline=(28, 34, 44, 255))
    if index == RUNE:
        for _ in range(26):
            x, y = rng.randrange(8, SIZE[0] - 16), rng.randrange(8, SIZE[1] - 16)
            draw.line([(x, y), (x + 6, y + 6), (x + 12, y)], fill=(255, 255, 255, 255), width=1)
            draw.line([(x + 6, y + 6), (x + 6, y + 13)], fill=(255, 255, 255, 255), width=1)
    if index == CRYSTAL:
        for _ in range(40):
            x, y = rng.randrange(SIZE[0]), rng.randrange(SIZE[1])
            draw.line([(x, y), (x + rng.randint(-9, 9), y + rng.randint(4, 14))], fill=(255, 255, 255, 255))
    return img


def main():
    atlas = Image.new("RGBA", (SIZE[0] * 4, SIZE[1] * 2))
    glow = Image.new("RGBA", atlas.size)
    for index in range(8):
        point = (index % 4 * SIZE[0], index // 4 * SIZE[1])
        texels = tile(index)
        atlas.paste(texels, point)
        if index in (CRYSTAL, RUNE):
            glow.paste(texels, point)
    atlas.save(OUT / "rimeshell_materials.png")
    glow.save(OUT / "rimeshell_glow.png")
    print("rimeshell art written")


if __name__ == "__main__":
    main()
