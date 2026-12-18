"""Paint the Cinder Mantis materials atlas: 1280 by 256, eight 320 by 128 tiles.

Tiles: obsidian chitin, volcanic charcoal plate, bronze joint trim, cracked slag,
molten magma seam (glow), amber scythe edge (glow), blazing eye (glow), ash wing-case.
Run: py -3 -I tools/make_cinder_mantis_art.py
"""

from pathlib import Path
import math
import random

from PIL import Image

ROOT = Path(__file__).resolve().parent.parent
OUT = ROOT / "src/main/resources/assets/lightborn/textures/entity"
W, H = 320, 128
CHITIN, PLATE, BRONZE, SLAG, MAGMA, EDGE, EYE, WING = range(8)
GLOWING = (MAGMA, EDGE, EYE)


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
    rng = random.Random(10100 + i)
    img = Image.new("RGBA", (W, H))
    px = img.load()
    big, med, small = value_noise(rng, 28), value_noise(rng, 10), value_noise(rng, 4)
    for y in range(H):
        for x in range(W):
            n = rng.random()
            if i == CHITIN:
                # Glossy volcanic obsidian carapace with overlapping diagonal plates.
                seam = 1 if (y % 12 == 0 or (x + y // 12 * 7) % 24 == 0) else 0
                v = 0.25 + 0.45 * big(x, y) + 0.2 * small(x, y) + n * 0.06
                c = lerp((16, 12, 20), (62, 46, 56), v)
                if seam:
                    c = lerp(c, (8, 6, 10), 0.65)
                elif y % 12 == 1:
                    c = lerp(c, (118, 86, 80), 0.3)
            elif i == PLATE:
                # Ribbed dark basalt-charcoal armor plates with faint heated edges.
                rib = 0.5 + 0.5 * math.sin(y * 0.42)
                v = 0.2 + 0.4 * big(x, y) + 0.25 * rib + n * 0.07
                c = lerp((26, 20, 24), (82, 58, 52), v)
                if y % 16 == 0:
                    c = (12, 8, 10)
            elif i == BRONZE:
                # Burnished copper-bronze exoskeleton joints.
                v = 0.3 + 0.4 * big(x, y) + 0.2 * small(x, y) + n * 0.07
                c = lerp((96, 54, 24), (198, 126, 58), v)
                if x % 14 == 0 or y % 14 == 0:
                    c = lerp(c, (48, 26, 14), 0.55)
            elif i == SLAG:
                # Cracked volcanic slag with faint orange embers glowing between fissures.
                fiss = abs(med(x, y) - 0.5)
                if fiss < 0.055:
                    c = lerp((216, 78, 18), (255, 198, 68), 1 - fiss / 0.055)
                else:
                    v = 0.2 + 0.45 * big(x, y) + 0.2 * small(x, y) + n * 0.08
                    c = lerp((22, 16, 18), (76, 50, 46), v)
            elif i == MAGMA:
                # Swirling molten core for the furnace abdomen & thorax cracks.
                wave = 0.5 + 0.5 * math.sin(x * 0.14 + med(x, y) * 5.0)
                v = 0.3 + 0.45 * wave + 0.2 * small(x, y) + n * 0.05
                c = lerp((210, 56, 14), (255, 224, 96), v)
            elif i == EDGE:
                # Razor white-gold-to-amber incandescent scythe edge.
                grad = abs(((y % 32) - 16) / 16.0)
                v = 0.35 + 0.45 * (1 - grad) + 0.2 * small(x, y)
                c = lerp((255, 118, 22), (255, 248, 188), v)
            elif i == EYE:
                # Faceted molten compound eyes with hexagonal glints.
                hx = (x + (y // 4 % 2) * 2) % 4
                hy = y % 4
                facet = 0.25 if (hx == 0 or hy == 0) else 0.78 + 0.18 * small(x, y)
                c = lerp((176, 36, 12), (255, 232, 108), facet)
            else:  # WING
                # Smoked obsidian-ember wing-cases with thin bronze veins.
                vein = abs(math.sin((x * 0.18 + y * 0.32) + big(x, y) * 3.0))
                v = 0.25 + 0.4 * big(x, y) + n * 0.06
                c = lerp((36, 20, 24), (108, 48, 36), v)
                if vein < 0.09:
                    c = lerp(c, (226, 126, 48), 0.7)
            px[x, y] = (*c, 255)
    return img


def main():
    atlas = Image.new("RGBA", (W * 4, H * 2))
    glow = Image.new("RGBA", atlas.size)
    for i in range(8):
        at = (i % 4 * W, i // 4 * H)
        t = tile(i)
        atlas.paste(t, at)
        if i in GLOWING:
            glow.paste(t, at)
    OUT.mkdir(parents=True, exist_ok=True)
    atlas.save(OUT / "cinder_mantis_materials.png", optimize=True)
    glow.save(OUT / "cinder_mantis_glow.png", optimize=True)
    print("Wrote cinder_mantis atlas and glow.")


if __name__ == "__main__":
    main()
