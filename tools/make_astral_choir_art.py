"""Paint the Astral Choir materials atlas: 2048 by 768, twelve 512 by 256 tiles.

Pearl-white, celestial cyan, amethyst, and rose-gold angelic prism sanctuary — zero runes.
Tiles: pearl alabaster, twilight indigo marble, brushed rose-gold, silver filigree,
aurora cyan (glow), amethyst crystal (glow), iridescent rose-gold (glow), pale starlight prism (glow),
radiant white-gold core (glow), deep astral glass, golden chime bell, halo light trim (glow).
Run: py -3 -I tools/make_astral_choir_art.py
"""

from pathlib import Path
import math
import random

from PIL import Image

ROOT = Path(__file__).resolve().parent.parent
OUT = ROOT / "src/main/resources/assets/lightborn/textures/entity"
W, H = 512, 256
PEARL, INDIGO, ROSE_GOLD, SILVER, CYAN, AMETHYST, ROSE_GLOW, PRISM, CORE, GLASS, BELL, HALO = range(12)
GLOWING = (CYAN, AMETHYST, ROSE_GLOW, PRISM, CORE, HALO)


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
    rng = random.Random(10600 + i)
    img = Image.new("RGBA", (W, H))
    px = img.load()
    big, med, small = value_noise(rng, 32), value_noise(rng, 10), value_noise(rng, 4)
    for y in range(H):
        for x in range(W):
            n = rng.random()
            if i == PEARL:
                v = 0.62 + 0.25 * big(x, y) + 0.08 * small(x, y) + n * 0.04
                c = lerp((196, 198, 218), (252, 248, 255), v)
                if y % 18 == 0:
                    c = lerp(c, (152, 152, 184), 0.3)
            elif i == INDIGO:
                v = 0.25 + 0.44 * big(x, y) + 0.2 * small(x, y) + n * 0.06
                c = lerp((30, 26, 68), (82, 74, 156), v)
                if n > 0.992:
                    c = (232, 216, 255)
            elif i == ROSE_GOLD:
                v = 0.38 + 0.34 * big(x, y) + 0.2 * small(x, y) + n * 0.06
                c = lerp((168, 104, 102), (248, 198, 182), v)
            elif i == SILVER:
                v = 0.45 + 0.32 * big(x, y) + 0.16 * small(x, y) + n * 0.05
                c = lerp((144, 154, 178), (232, 240, 252), v)
                if x % 14 == 0:
                    c = lerp(c, (96, 106, 132), 0.4)
            elif i == CYAN:
                wave = 0.5 + 0.5 * math.sin(x * 0.16 + math.sin(y * 0.12) * 3.0)
                c = lerp((68, 206, 248), (196, 254, 255), 0.25 + 0.7 * wave)
            elif i == AMETHYST:
                wave = 0.5 + 0.5 * math.sin((x + y) * 0.18 + med(x, y) * 3.5)
                c = lerp((156, 78, 232), (240, 188, 255), 0.25 + 0.7 * wave)
            elif i == ROSE_GLOW:
                wave = 0.5 + 0.5 * math.sin(y * 0.2 + med(x, y) * 3.0)
                c = lerp((244, 128, 168), (255, 224, 202), 0.25 + 0.7 * wave)
            elif i == PRISM:
                phase = (x * 0.025 + y * 0.03 + small(x, y) * 0.6) % 1.0
                if phase < 0.33:
                    c = lerp((116, 238, 255), (222, 162, 255), phase / 0.33)
                elif phase < 0.66:
                    c = lerp((222, 162, 255), (255, 208, 198), (phase - 0.33) / 0.33)
                else:
                    c = lerp((255, 208, 198), (116, 238, 255), (phase - 0.66) / 0.34)
            elif i == CORE:
                v = 0.68 + 0.28 * small(x, y) + n * 0.04
                c = lerp((216, 242, 255), (255, 252, 226), v)
            elif i == GLASS:
                v = 0.3 + 0.45 * med(x, y) + 0.2 * small(x, y)
                c = lerp((52, 68, 134), (144, 186, 238), v)
            elif i == BELL:
                v = 0.42 + 0.35 * big(x, y) + 0.16 * small(x, y)
                c = lerp((172, 124, 34), (255, 228, 124), v)
            else:  # HALO
                v = 0.55 + 0.35 * small(x, y) + n * 0.08
                c = lerp((232, 212, 255), (255, 248, 210), v)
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
    atlas.save(OUT / "astral_choir_materials.png", optimize=True)
    glow.save(OUT / "astral_choir_glow.png", optimize=True)
    print("Wrote astral_choir atlas and glow.")


if __name__ == "__main__":
    main()
