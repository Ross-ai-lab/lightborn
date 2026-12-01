"""Paint the two roaming boss skins on Minecraft's ravager and skeleton UV layouts."""

from io import BytesIO
from pathlib import Path
import random
import sys
from zipfile import ZipFile

from PIL import Image, ImageDraw


ROOT = Path(__file__).resolve().parent.parent
ENTITY = ROOT / "src/main/resources/assets/lightborn/textures/entity"


def base(files, name):
    return Image.open(BytesIO(files.read(f"assets/minecraft/textures/entity/{name}.png"))).convert("RGBA")


def recolor(original, dark, light):
    result = original.copy()
    for y in range(result.height):
        for x in range(result.width):
            r, g, b, alpha = original.getpixel((x, y))
            if not alpha:
                continue
            value = min(1, (.21 * r + .72 * g + .07 * b) / 220)
            result.putpixel((x, y), (*(round(a + (b - a) * value) for a, b in zip(dark, light)), alpha))
    return result


def eyes(skin, name, pixels, color):
    mask = Image.new("RGBA", skin.size)
    for x, y in pixels:
        mask.putpixel((x, y), color)
        skin.putpixel((x, y), color)
    mask.save(ENTITY / f"{name}_eyes.png")
    skin.save(ENTITY / f"{name}.png")


def bramble(files):
    source = base(files, "illager/ravager")
    skin = recolor(source, (16, 24, 17), (146, 132, 67))
    rng = random.Random(917)
    draw = ImageDraw.Draw(skin)
    locations = ((3, 19), (23, 18), (38, 20), (70, 20), (92, 31), (29, 57),
                 (43, 81), (72, 89), (15, 111), (43, 118), (104, 87), (61, 12))
    for x, y in locations:
        for i in range(70):
            px, py = x + rng.randrange(-8, 9), y + rng.randrange(-6, 7)
            if 0 <= px < skin.width and 0 <= py < skin.height and source.getpixel((px, py))[3]:
                draw.point((px, py), rng.choice([(35, 62, 28, 255), (62, 96, 39, 255), (102, 124, 57, 255)]))
    # Amber cracks in the brow and woody spikes on the horns.
    draw.line([(20, 18), (22, 23), (21, 26), (23, 29)], fill=(160, 114, 58, 255))
    draw.line([(29, 18), (27, 22), (28, 25)], fill=(119, 94, 48, 255))
    for y in range(55, 69):
        for x in range(74, 82):
            if source.getpixel((x, y))[3] and (x + y) % 4 < 2:
                draw.point((x, y), (160 - (y - 55) * 4, 130 - (y - 55) * 3, 65, 255))
    eyes(skin, "briar_ravager", ((18, 29), (19, 29), (26, 29), (27, 29)), (242, 251, 143, 255))


def storm(files):
    skin = recolor(base(files, "skeleton/skeleton"), (15, 23, 54), (159, 194, 222))
    draw = ImageDraw.Draw(skin)
    # A split lightning sigil on the brow, and thin silver-blue cracks in the ribs.
    draw.line([(13, 8), (12, 9), (13, 10), (11, 12)], fill=(44, 193, 224, 255))
    draw.line([(22, 18), (23, 20), (21, 21), (23, 23), (22, 26)], fill=(82, 196, 232, 255))
    draw.line([(41, 22), (44, 23), (42, 26), (45, 29)], fill=(63, 169, 217, 255))
    draw.line([(5, 23), (6, 25), (5, 27), (7, 29)], fill=(38, 161, 213, 255))
    eyes(skin, "storm_skeleton", ((9, 12), (10, 12), (13, 12), (14, 12)), (144, 253, 255, 255))


if __name__ == "__main__":
    with ZipFile(sys.argv[1]) as jar:
        bramble(jar)
        storm(jar)
