"""Generate the new expansion assets without rewriting unrelated textures:
- 2 new tome icons + open variants + models (event_horizon, sky_anvil)
- 6 new boss spawn eggs (with shimmer strip + .mcmeta for the 4 giant/cosmic bosses)
- Custom 3D item display models & painted ring textures for Singularity, Skybreaker, and Stained Seraph.
Zero runes anywhere. Run: py -3 -I tools/make_expansion_models.py
"""
import json
import math
import sys
import zipfile
from pathlib import Path
from PIL import Image

ROOT = Path(__file__).resolve().parent.parent
JAR = Path.home() / ".gradle/caches/fabric-loom/26.3/minecraft-client.jar"
sys.argv = [sys.argv[0], str(JAR), str(ROOT)]
sys.path.insert(0, str(Path(__file__).resolve().parent))
import make_textures as mt  # noqa: E402
import world_boss_glow  # noqa: E402

NEW_TOMES = ("event_horizon", "sky_anvil")
NEW_EGGS = (
    "cinder_mantis",
    "stained_seraph",
    "forge_colossus",
    "coral_nautilus",
    "astral_sentinel",
    "astral_choir",
)
SIDES = ("north", "east", "south", "west", "up", "down")


def tilt(x, y, z, angle, axis="x"):
    assert angle in (-45, -22.5, 0, 22.5, 45), f"Illegal MC 26.3 rotation angle: {angle}"
    return {"origin": [x, y, z], "axis": axis, "angle": angle}


def block_model(name, textures, pieces, unshaded=()):
    elements = []
    for piece in pieces:
        lo, hi, tex = piece[:3]
        el = {"from": lo, "to": hi, "faces": {s: {"texture": "#" + tex} for s in SIDES}}
        if len(piece) > 3:
            el["rotation"] = piece[3]
        if tex in unshaded:
            el["shade"] = False
        elements.append(el)
    first = next(iter(textures))
    mt.write_json(f"models/item/{name}.json", {"textures": {**textures, "particle": "#" + first}, "elements": elements})
    mt.write_json(f"items/{name}.json", {"model": {"type": "minecraft:model", "model": f"lightborn:item/{name}"}})


def save_ring(img, name):
    mt.save(img, f"textures/item/{name}.png")
    mt.item_model(name, "minecraft:item/generated")


def make_tomes():
    for spell in NEW_TOMES:
        cover, glow, core, emblem = mt.TOMES[spell]
        mt.save(mt.tome(cover, glow, core, emblem), f"textures/item/tome_{spell}.png")
        mt.save(mt.open_tome(cover, glow, core, emblem), f"textures/item/tome_{spell}_open.png")
        mt.tome_models(f"tome_{spell}")


def make_eggs():
    with zipfile.ZipFile(mt.JAR) as zf:
        names = set(zf.namelist())
        for name in NEW_EGGS:
            base, ramp = mt.EGGS[name]
            egg_path = f"assets/minecraft/textures/item/{base}_spawn_egg.png"
            if egg_path not in names:
                egg_path = "assets/minecraft/textures/item/ender_dragon_spawn_egg.png"
            src = mt.read(zf, egg_path)
            egg = mt.gradient_map(src, ramp)
            if name in mt.WORLD_EGGS:
                mt.save(world_boss_glow.shimmer(egg), f"textures/item/{name}_spawn_egg.png")
                world_boss_glow.mcmeta(mt.ASSETS / f"textures/item/{name}_spawn_egg.png")
            else:
                mt.save(egg, f"textures/item/{name}_spawn_egg.png")
            mt.item_model(f"{name}_spawn_egg", "minecraft:item/generated")


def make_singularity():
    # Core: obsidian sphere-like cube wrapped with violet-gold rim ribs and incandescent slit.
    core_tex = {
        "void": "minecraft:block/black_concrete",
        "obs": "minecraft:block/obsidian",
        "violet": "minecraft:block/purple_concrete",
        "gold": "minecraft:block/yellow_concrete",
    }
    block_model("singularity_core", core_tex, [
        ([3.5, 3.5, 3.5], [12.5, 12.5, 12.5], "void"),
        ([2.5, 7.2, 2.5], [13.5, 8.8, 13.5], "gold"),
        ([4.5, 2.5, 4.5], [11.5, 13.5, 11.5], "obs", tilt(8, 8, 8, 45, "y")),
        ([3, 3, 7.3], [13, 13, 8.7], "violet", tilt(8, 8, 8, 45, "z")),
    ], unshaded=("gold", "violet"))

    # Shard: faceted obsidian-and-amethyst shard tipped with glowing gold.
    shard_tex = {
        "obs": "minecraft:block/obsidian",
        "am": "minecraft:block/amethyst_block",
        "gold": "minecraft:block/gold_block",
    }
    block_model("singularity_shard", shard_tex, [
        ([6.5, 2, 6.5], [9.5, 11, 9.5], "obs"),
        ([7, 5, 7], [9, 13.5, 9], "am", tilt(8, 8, 8, 45, "y")),
        ([7.3, 11.5, 7.3], [8.7, 15.5, 8.7], "gold"),
    ], unshaded=("gold",))

    # Accretion ring: painted crimson-violet-gold vortex disk (pure geometric spirals, ZERO runes).
    size = 128
    ring = Image.new("RGBA", (size, size), (0, 0, 0, 0))
    px = ring.load()
    for y in range(size):
        for x in range(size):
            dx, dy = (x - 63.5) / 62, (y - 63.5) / 62
            r = math.hypot(dx, dy)
            if r < 0.24 or r > 0.99:
                continue
            a = math.atan2(dy, dx)
            swirl = 0.5 + 0.5 * math.sin(a * 6 + r * 20)
            swirl2 = 0.5 + 0.5 * math.cos(a * 3 - r * 14)
            inner_hot = max(0.0, 1 - abs(r - 0.30) * 10)
            outer_fade = max(0.0, min(1.0, (0.99 - r) * 4.5))
            inner_fade = max(0.0, min(1.0, (r - 0.24) * 12))
            alpha = int(min(245, (145 + 95 * swirl + 45 * swirl2) * outer_fade * inner_fade + 180 * inner_hot))
            if alpha < 12:
                continue
            cr = int(min(255, 110 + 145 * inner_hot + 115 * swirl + 30 * swirl2))
            cg = int(min(255, 22 + 210 * inner_hot + 52 * swirl2))
            cb = int(min(255, 148 + 90 * swirl2 + 60 * inner_hot))
            px[x, y] = (cr, cg, cb, alpha)
    save_ring(ring, "singularity_ring")

    # Nova shock ring: razor white-gold-violet burst ring with radial rays.
    nova = Image.new("RGBA", (size, size), (0, 0, 0, 0))
    px = nova.load()
    for y in range(size):
        for x in range(size):
            dx, dy = (x - 63.5) / 62, (y - 63.5) / 62
            r = math.hypot(dx, dy)
            if r < 0.38 or r > 1.0:
                continue
            a = math.atan2(dy, dx)
            band = max(0.0, 1 - abs(r - 0.90) * 18)
            band2 = max(0.0, 1 - abs(r - 0.68) * 14) * 0.65
            rays = (max(0.0, math.cos(a * 16)) ** 10) * max(0.0, 1 - abs(r - 0.80) * 5) * 0.85
            val = band + band2 + rays
            if val < 0.08:
                continue
            alpha = int(min(248, val * 245))
            cr = int(min(255, 200 + 55 * band))
            cg = int(min(255, 128 + 122 * band + 40 * rays))
            cb = int(min(255, 232 + 23 * band))
            px[x, y] = (cr, cg, cb, alpha)
    save_ring(nova, "singularity_nova")


def make_skybreaker():
    # Colossal storm warhammer (built vertically along Y, head near top at y=10..15.5, shaft down to y=0.5).
    tex = {
        "iron": "minecraft:block/deepslate_tiles",
        "copper": "minecraft:block/cut_copper",
        "brass": "minecraft:block/gold_block",
        "core": "minecraft:block/light_blue_concrete",
        "white": "minecraft:block/white_concrete",
    }
    block_model("skybreaker_hammer", tex, [
        # Reinforced shaft & pommel
        ([7.2, 0.5, 7.2], [8.8, 12.0, 8.8], "iron"),
        ([6.6, 0.0, 6.6], [9.4, 1.4, 9.4], "brass"),
        ([6.9, 3.2, 6.9], [9.1, 4.0, 9.1], "copper"),
        ([6.9, 6.2, 6.9], [9.1, 7.0, 9.1], "brass"),
        # Massive double-bevel warhammer head centered around y=12.5
        ([2.0, 10.2, 5.2], [14.0, 14.8, 10.8], "iron"),
        ([1.2, 10.7, 5.7], [3.0, 14.3, 10.3], "copper"),
        ([13.0, 10.7, 5.7], [14.8, 14.3, 10.3], "copper"),
        ([3.2, 9.8, 4.9], [4.4, 15.2, 11.1], "brass"),
        ([11.6, 9.8, 4.9], [12.8, 15.2, 11.1], "brass"),
        # Blazing electric storm-core channel + white hot top spike
        ([4.5, 11.3, 4.6], [11.5, 13.7, 11.4], "core"),
        ([6.8, 14.6, 6.8], [9.2, 16.0, 9.2], "white"),
    ], unshaded=("core", "white"))

    # Zigzag electric lightning bolt chain (0..16 along Y).
    arc_tex = {
        "blue": "minecraft:block/light_blue_concrete",
        "white": "minecraft:block/white_concrete",
    }
    block_model("skybreaker_arc", arc_tex, [
        ([7.2, 0.0, 7.2], [8.8, 4.5, 8.8], "white", tilt(8, 2.2, 8, 22.5, "z")),
        ([7.0, 3.8, 7.0], [9.0, 8.6, 9.0], "blue", tilt(8, 6.2, 8, -22.5, "z")),
        ([7.2, 7.9, 7.2], [8.8, 12.6, 8.8], "white", tilt(8, 10.2, 8, 22.5, "x")),
        ([7.0, 11.8, 7.0], [9.0, 16.0, 9.0], "blue", tilt(8, 14.0, 8, -22.5, "z")),
    ], unshaded=("blue", "white"))

    # Tempest forge-ring: copper geometric arc frame + crackling cyan-white storm ring (ZERO runes).
    size = 128
    ring = Image.new("RGBA", (size, size), (0, 0, 0, 0))
    px = ring.load()
    for y in range(size):
        for x in range(size):
            dx, dy = (x - 63.5) / 62, (y - 63.5) / 62
            r = math.hypot(dx, dy)
            if r < 0.36 or r > 1.0:
                continue
            a = math.atan2(dy, dx)
            outer = max(0.0, 1 - abs(r - 0.90) * 16)
            inner = max(0.0, 1 - abs(r - 0.62) * 20)
            spokes = (max(0.0, math.cos(a * 8)) ** 18) * max(0.0, 1 - abs(r - 0.76) * 8)
            crackle = (max(0.0, math.sin(a * 24 + r * 30)) ** 12) * max(0.0, 1 - abs(r - 0.74) * 9)
            if outer + inner + spokes + crackle < 0.1:
                continue
            if spokes > 0.25 and inner < 0.4 and outer < 0.4:
                col = (224, 152, 76, int(min(242, spokes * 240)))
            else:
                v = min(1.0, outer + inner * 0.9 + crackle)
                col = (
                    int(min(255, 86 + 168 * crackle + 80 * inner)),
                    int(min(255, 178 + 76 * crackle + 45 * outer)),
                    255,
                    int(min(248, v * 242)),
                )
            px[x, y] = col
    save_ring(ring, "skybreaker_ring")

    # Electric shock ring: blazing white-cyan jagged ring on impact.
    shock = Image.new("RGBA", (size, size), (0, 0, 0, 0))
    px = shock.load()
    for y in range(size):
        for x in range(size):
            dx, dy = (x - 63.5) / 62, (y - 63.5) / 62
            r = math.hypot(dx, dy)
            if r < 0.48 or r > 1.0:
                continue
            a = math.atan2(dy, dx)
            jitter = 0.04 * math.sin(a * 22) + 0.025 * math.cos(a * 37)
            band = max(0.0, 1 - abs(r - (0.86 + jitter)) * 18)
            rays = (max(0.0, math.cos(a * 12)) ** 14) * max(0.0, 1 - abs(r - 0.76) * 6)
            val = band + rays * 0.75
            if val < 0.08:
                continue
            px[x, y] = (
                int(min(255, 155 + 100 * band)),
                int(min(255, 224 + 31 * band)),
                255,
                int(min(248, val * 245)),
            )
    save_ring(shock, "skybreaker_shock")


def make_seraph_shard():
    tex = {
        "sap": "minecraft:block/blue_stained_glass",
        "ruby": "minecraft:block/red_stained_glass",
        "gold": "minecraft:block/gold_block",
    }
    block_model("stained_shard", tex, [
        ([6.2, 3.0, 6.2], [9.8, 13.0, 9.8], "sap"),
        ([7.0, 0.5, 7.0], [9.0, 15.5, 9.0], "ruby", tilt(8, 8, 8, 45, "y")),
        ([6.0, 7.4, 6.0], [10.0, 8.6, 10.0], "gold"),
    ], unshaded=("sap", "ruby", "gold"))


def main():
    make_tomes()
    make_eggs()
    make_singularity()
    make_skybreaker()
    make_seraph_shard()
    print("Wrote expansion tomes, eggs, and custom 3D spell/boss models.")


if __name__ == "__main__":
    main()
