"""Paint the Astral Sentinel materials atlas: 2048 by 768, twelve 512 by 256 tiles.

Pure geometric celestial temple stonework — zero runes.
Tiles: alabaster marble, midnight sapphire slate, cosmic bronze, radiant gold trim,
incandescent star-core (glow), aurora cyan vein (glow), royal violet nebula (glow),
prismatic crystal (glow), gilded halo (glow), crown eye (glow), deep starfield, bastion window (glow).
Run: py -3 -I tools/make_astral_sentinel_art.py
"""

from pathlib import Path
import math
import random

from PIL import Image

ROOT = Path(__file__).resolve().parent.parent
OUT = ROOT / "src/main/resources/assets/lightborn/textures/entity"
W, H = 512, 256
MARBLE, SAPPHIRE, BRONZE, GOLD, STAR_CORE, AURORA, NEBULA, PRISM, HALO, EYE, VOID, WINDOW = range(12)
GLOWING = (STAR_CORE, AURORA, NEBULA, PRISM, HALO, EYE, WINDOW)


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
    rng = random.Random(10500 + i)
    img = Image.new("RGBA", (W, H))
    px = img.load()
    big, med, small = value_noise(rng, 32), value_noise(rng, 10), value_noise(rng, 4)
    for y in range(H):
        for x in range(W):
            n = rng.random()
            if i == MARBLE:
                vein = abs(math.sin(x * 0.06 + big(x, y) * 5.0))
                v = 0.55 + 0.28 * big(x, y) + 0.1 * small(x, y) + n * 0.04
                c = lerp((168, 174, 194), (242, 244, 250), v)
                if vein < 0.055:
                    c = lerp(c, (108, 126, 168), 0.45)
                if x % 24 == 0 or y % 16 == 0:
                    c = lerp(c, (112, 118, 138), 0.32)
            elif i == SAPPHIRE:
                v = 0.24 + 0.44 * big(x, y) + 0.2 * small(x, y) + n * 0.06
                c = lerp((18, 28, 68), (58, 86, 164), v)
                if n > 0.992:
                    c = (206, 240, 255)
            elif i == BRONZE:
                v = 0.28 + 0.4 * big(x, y) + 0.2 * small(x, y) + n * 0.07
                c = lerp((88, 64, 34), (176, 136, 72), v)
            elif i == GOLD:
                v = 0.4 + 0.36 * big(x, y) + 0.18 * small(x, y) + n * 0.05
                c = lerp((164, 116, 26), (255, 234, 126), v)
                if y % 12 in (0, 11):
                    c = lerp(c, (112, 74, 18), 0.45)
            elif i == STAR_CORE:
                wave = 0.5 + 0.5 * math.sin((x + y) * 0.16 + small(x, y) * 3.0)
                c = lerp((184, 242, 255), (255, 246, 192), wave)
            elif i == AURORA:
                wave = 0.5 + 0.5 * math.sin(x * 0.14 + math.sin(y * 0.12) * 3.0)
                c = lerp((36, 196, 224), (144, 255, 238), 0.25 + 0.7 * wave)
            elif i == NEBULA:
                wave = 0.5 + 0.5 * math.sin(y * 0.14 + big(x, y) * 5.0)
                c = lerp((104, 56, 212), (222, 148, 255), 0.25 + 0.7 * wave)
            elif i == PRISM:
                phase = (x * 0.03 + y * 0.02 + med(x, y) * 1.4) % 1.0
                if phase < 0.33:
                    c = lerp((96, 224, 255), (220, 178, 255), phase / 0.33)
                elif phase < 0.66:
                    c = lerp((220, 178, 255), (255, 228, 164), (phase - 0.33) / 0.33)
                else:
                    c = lerp((255, 228, 164), (96, 224, 255), (phase - 0.66) / 0.34)
            elif i == HALO:
                v = 0.55 + 0.35 * small(x, y) + n * 0.08
                c = lerp((246, 196, 72), (255, 252, 214), v)
            elif i == EYE:
                v = 0.65 + 0.3 * small(x, y)
                c = lerp((136, 238, 255), (255, 255, 240), v)
            elif i == VOID:
                v = 0.18 + 0.35 * big(x, y) + n * 0.06
                c = lerp((8, 10, 26), (28, 26, 62), v)
                if n > 0.988:
                    c = (218, 238, 255)
            else:  # WINDOW
                if x % 14 in (0, 1) or y % 20 in (0, 1):
                    c = (22, 30, 56)
                else:
                    v = 0.45 + 0.45 * small(x, y)
                    c = lerp((102, 216, 255), (255, 236, 152), v)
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
    atlas.save(OUT / "astral_sentinel_materials.png", optimize=True)
    glow.save(OUT / "astral_sentinel_glow.png", optimize=True)
    print("Wrote astral_sentinel atlas and glow.")


if __name__ == "__main__":
    main()
