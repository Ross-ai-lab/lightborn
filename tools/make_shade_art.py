"""Paint the Shade Stalker atlas: 512 by 128, eight 128 by 64 tiles in ShadeStalkerModel's tile order.

Near-black with a violet sheen, a void face, bone claws and horns, and a tatters tile with real holes so the cloak
strips read as rags. The glow atlas carries only the eyes.
"""

from pathlib import Path
import random

from PIL import Image, ImageDraw

ROOT = Path(__file__).resolve().parent.parent
OUT = ROOT / "src/main/resources/assets/lightborn/textures/entity"
W, H = 128, 64
SHADE, VOID, EYE, VEIL, BONE, SHEEN, SPARE1, SPARE2 = range(8)
PAL = {
    SHADE: ((10, 8, 16), (46, 36, 64)),       # shadow flesh with a violet cast
    VOID: ((0, 0, 0), (8, 6, 12)),             # the hollow face
    EYE: ((220, 210, 255), (255, 255, 255)),   # pale eyes
    VEIL: ((14, 10, 22), (52, 40, 74)),        # cloak tatters
    BONE: ((150, 140, 150), (214, 206, 214)),  # claws and horns
    SHEEN: ((40, 28, 66), (104, 80, 150)),     # violet sheen over the ribs
    SPARE1: ((0, 0, 0), (0, 0, 0)),
    SPARE2: ((0, 0, 0), (0, 0, 0)),
}


def tile(i):
    dark, light = PAL[i]
    rng = random.Random(9100 + i)
    img = Image.new("RGBA", (W, H))
    for y in range(H):
        for x in range(W):
            v = rng.random() * .45 + .25
            if i == SHEEN and (y % 5 == 0):
                v = 1  # rib lines
            a = 255
            if i == VEIL:
                # Ragged holes and a torn lower edge: alpha 0 where the cloth has gone.
                if rng.random() < .12 or (y > H * .7 and rng.random() < (y / H - .7) * 2.5):
                    a = 0
            img.putpixel((x, y), (*(round(c0 + (c1 - c0) * v) for c0, c1 in zip(dark, light)), a))
    if i == SHADE:
        draw = ImageDraw.Draw(img)
        for _ in range(60):
            x, y = rng.randrange(W), rng.randrange(H)
            draw.line([(x, y), (x + rng.randint(-2, 2), y + rng.randint(3, 8))], fill=(*light, 255))
    return img


def main():
    atlas = Image.new("RGBA", (W * 4, H * 2))
    glow = Image.new("RGBA", atlas.size)
    for i in range(6):
        at = (i % 4 * W, i // 4 * H)
        t = tile(i)
        atlas.paste(t, at)
        if i == EYE:
            glow.paste(t, at)
    atlas.save(OUT / "shade_stalker.png")
    glow.save(OUT / "shade_stalker_glow.png")
    print("shade art written")


if __name__ == "__main__":
    main()
