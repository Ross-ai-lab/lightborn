"""Paint the Coral Nautilus materials atlas: 2048 by 768, twelve 512 by 256 tiles.

Tiles: pearlescent shell, terracotta shell stripe, dark prismarine, sea-glass dome,
living pink coral (glow), amber fire coral (glow), cyan bio-vein (glow), kelp moss,
gilded brass, deep mantle, amber-aqua eye (glow), pearl lantern core (glow).
Run: py -3 -I tools/make_coral_nautilus_art.py
"""

from pathlib import Path
import math
import random

from PIL import Image

ROOT = Path(__file__).resolve().parent.parent
OUT = ROOT / "src/main/resources/assets/lightborn/textures/entity"
W, H = 512, 256
SHELL, STRIPE, PRISMARINE, GLASS, PINK_CORAL, FIRE_CORAL, BIO_VEIN, KELP, BRASS, MANTLE, EYE, PEARL = range(12)
GLOWING = (PINK_CORAL, FIRE_CORAL, BIO_VEIN, EYE, PEARL)


def lerp(a, b, v):
    v = max(0.0, min(1.0, v))
    return tuple(round(x + (y - x) * v) for x, y in zip(a, b))


def value_noise(rng, cell):
    gw, gh = W // cell + 2, H // cell + 2
    grid = [[rng.random() for _ in range(gw)] for _ in range(gh)]

    def at(x, y):
        gx, gy = x / cell, y / cell
        x0, y0 = int(gx), int(gy)
        fx, fy = gx - x0, gy - y0
        x0, y0 = x0 % (gw - 1), y0 % (gh - 1)
        fx, fy = fx * fx * (3 - 2 * fx), fy * fy * (3 - 2 * fy)
        top = grid[y0][x0] * (1 - fx) + grid[y0][x0 + 1] * fx
        bot = grid[y0 + 1][x0] * (1 - fx) + grid[y0 + 1][x0 + 1] * fx
        return top * (1 - fy) + bot * fy

    return at


def tile(i):
    rng = random.Random(10400 + i)
    img = Image.new("RGBA", (W, H))
    px = img.load()
    big, med, small = value_noise(rng, 32), value_noise(rng, 10), value_noise(rng, 4)
    for y in range(H):
        for x in range(W):
            n = rng.random()
            if i == SHELL:
                # Pearlescent cream-ivory shell with subtle curved ridge lines.
                band = 0.5 + 0.5 * math.sin((x + math.sin(y * 0.05) * 14) * 0.24)
                v = 0.42 + 0.3 * big(x, y) + 0.2 * band + n * 0.05
                c = lerp((168, 152, 134), (246, 238, 222), v)
                if band < 0.08:
                    c = lerp(c, (124, 96, 78), 0.45)
            elif i == STRIPE:
                # Warm coral-terracotta nautilus chamber bands.
                band = 0.5 + 0.5 * math.sin(x * 0.16 + big(x, y) * 3.0)
                v = 0.3 + 0.4 * big(x, y) + 0.25 * band + n * 0.06
                c = lerp((132, 54, 38), (224, 126, 78), v)
            elif i == PRISMARINE:
                row = y // 8
                bx = (x + (row % 2) * 8) % 16
                by = y % 8
                if bx == 0 or by == 0:
                    c = (20, 48, 52)
                else:
                    v = 0.28 + 0.42 * big(x, y) + 0.2 * small(x, y) + n * 0.06
                    c = lerp((36, 92, 96), (92, 168, 160), v)
            elif i == GLASS:
                v = 0.35 + 0.45 * med(x, y) + 0.15 * small(x, y)
                c = lerp((48, 146, 172), (168, 236, 246), v)
                if x % 16 == 0 or y % 16 == 0:
                    c = (32, 92, 112)
            elif i == PINK_CORAL:
                # Brain-coral undulating bioluminescent pink grooves.
                ridge = 0.5 + 0.5 * math.sin(x * 0.28 + med(x, y) * 6.0)
                c = lerp((198, 48, 116), (255, 166, 212), 0.25 + 0.65 * ridge)
            elif i == FIRE_CORAL:
                wave = 0.5 + 0.5 * math.sin(y * 0.24 + med(x, y) * 5.0)
                c = lerp((226, 86, 30), (255, 206, 96), 0.3 + 0.6 * wave)
            elif i == BIO_VEIN:
                wave = 0.5 + 0.5 * math.sin(x * 0.2 + math.sin(y * 0.15) * 3.0)
                c = lerp((32, 176, 210), (164, 252, 248), 0.3 + 0.6 * wave)
            elif i == KELP:
                v = 0.25 + 0.45 * big(x, y) + 0.2 * small(x, y) + n * 0.06
                c = lerp((24, 68, 46), (82, 144, 78), v)
            elif i == BRASS:
                v = 0.35 + 0.35 * big(x, y) + 0.2 * small(x, y) + n * 0.06
                c = lerp((128, 86, 28), (238, 188, 82), v)
            elif i == MANTLE:
                # Deep abyssal navy-violet mantle and tentacles.
                v = 0.22 + 0.45 * big(x, y) + 0.2 * small(x, y) + n * 0.06
                c = lerp((24, 28, 62), (76, 62, 128), v)
                if y % 20 == 0:
                    c = lerp(c, (112, 198, 224), 0.3)
            elif i == EYE:
                v = 0.55 + 0.35 * small(x, y) + n * 0.08
                c = lerp((76, 222, 242), (255, 248, 196), v)
            else:  # PEARL
                v = 0.6 + 0.3 * big(x, y) + 0.1 * small(x, y)
                c = lerp((216, 238, 255), (255, 246, 232), v)
            px[x, y] = (*c, 255)
    return img


def main():
    atlas = Image.new("RGBA", (W * 4, H * 3))
    glow = Image.new("RGBA", atlas.size)
    for i in range(12):
        at = (i % 4 * W, i // 4 * H)
        t = tile(i)
        atlas.paste(t, at)
        if i in GLOWING:
            glow.paste(t, at)
    OUT.mkdir(parents=True, exist_ok=True)
    atlas.save(OUT / "coral_nautilus_materials.png", optimize=True)
    glow.save(OUT / "coral_nautilus_glow.png", optimize=True)
    print("Wrote coral_nautilus atlas and glow.")


if __name__ == "__main__":
    main()
