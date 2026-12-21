"""The mythology update's item art (2026-12-22): twelve spawn eggs, ten tomes, and the models its bosses' moves and its
spells draw with. Skins are tools/make_myth_art.py (run it first: the stone swatches are cut from its atlases); mounted
heads are tools/make_heads.py. Run: py -3 -I tools/make_myth_assets.py
"""

import sys
from pathlib import Path

import numpy as np
from PIL import Image

sys.path.insert(0, str(Path(__file__).resolve().parent))
import make_expansion_models as mx  # noqa: E402
import make_myth_art as art  # noqa: E402
import make_textures as mt  # noqa: E402

SKINS = Path(__file__).resolve().parent.parent / "src/main/resources/assets/lightborn/textures/entity"
CREATURES = ("jiangshi", "minotaur", "kelpie", "jackal_judge", "thunder_drummer", "witch_hut", "naglfar", "great_moai",
             "lamassu", "world_turtle", "anansi", "balors_eye")
TOMES = ("kraken_grasp", "sun_chariot", "fenrir_bite", "pandora_box", "trojan_horse", "hydra_bloom", "bifrost",
         "gorgon_aegis", "cornucopia", "cupid_arrow")
SIDES = ("north", "east", "south", "west", "up", "down")
B = "minecraft:block/"


def swatch(name, skin, tile, w=512, h=256):
    """A 64 pixel square of a creature's own material, for the pieces it throws."""
    atlas = Image.open(SKINS / f"{skin}_materials.png")
    x, y = tile % 4 * w + 128, tile // 4 * h + 96
    mt.save(atlas.crop((x, y, x + 64, y + 64)), f"textures/block/{name}.png")


def turn(angle, axis="x", at=(8, 8, 8)):
    return mx.tilt(*at, angle, axis)


def model(name, textures, pieces, lit=()):
    """An item model of boxes (from, to, texture[, rotation]); a box larger than its texture repeats no pixels past it."""
    elements = []
    for lo, hi, tex, *rot in pieces:
        dx, dy, dz = (min(16, max(.5, abs(b - a))) for a, b in zip(lo, hi))
        size = {"north": (dx, dy), "south": (dx, dy), "east": (dz, dy), "west": (dz, dy), "up": (dx, dz), "down": (dx, dz)}
        el = {"from": list(lo), "to": list(hi), "faces": {s: {"texture": "#" + tex, "uv": [0, 0, *size[s]]} for s in SIDES}}
        if rot:
            el["rotation"] = rot[0]
        if tex in lit:
            el["light_emission"] = 15
        elements.append(el)
        assert all(-16 <= v <= 32 for v in (*lo, *hi)), (name, lo, hi)
    first = next(iter(textures))
    mt.write_json(f"models/item/{name}.json", {"textures": {**textures, "particle": "#" + first}, "elements": elements})
    mt.write_json(f"items/{name}.json", {"model": {"type": "minecraft:model", "model": f"lightborn:item/{name}"}})


def boss_pieces():
    swatch("myth_scoria", "great_moai", 2)
    swatch("myth_megalith", "balors_eye", 0)
    swatch("myth_drumskin", "thunder_drummer", 4, 320, 128)
    gold = {"gold": B + "gold_block", "dark": B + "polished_blackstone", "heart": B + "redstone_block", "white": B + "white_wool",
            "chain": B + "chiseled_polished_blackstone"}
    for name, dish, load in (("judge_pan_gold", "gold", [((6.6, 3, 7.7), (9.4, 15, 8.3), "white"), ((5.8, 6, 7.8), (10.2, 13, 8.2), "white")]),
                             ("judge_pan_dark", "dark", [((5.5, 3, 6), (10.5, 7, 10), "heart"), ((5, 6, 6.4), (7.6, 8.6, 9.6), "heart"), ((8.4, 6, 6.4), (11, 8.6, 9.6), "heart")])):
        model(name, gold, [((1, 1, 1), (15, 2, 15), dish), ((2, 0, 2), (14, 1, 14), dish),
                           ((0, 2, 0), (16, 3, 1), "gold"), ((0, 2, 15), (16, 3, 16), "gold"), ((0, 2, 1), (1, 3, 15), "gold"), ((15, 2, 1), (16, 3, 15), "gold"),
                           *[((x, 3, z), (x + .6, 24, z + .6), "gold") for x in (.3, 15.1) for z in (.3, 15.1)], *load], ("heart", "white"))
    model("drummer_stick", {"wood": B + "dark_oak_log", "gold": B + "gold_block", "wrap": B + "red_wool"}, [
        ((7, -8, 7), (9, 18, 9), "wood"), ((6.6, -9, 6.6), (9.4, -7, 9.4), "gold"), ((6.6, 0, 6.6), (9.4, 6, 9.4), "wrap"),
        ((5.4, 17, 5.4), (10.6, 23, 10.6), "gold"), ((6, 16, 6), (10, 24, 10), "gold")])
    model("thunder_drum", {"shell": B + "red_concrete", "skin": "lightborn:block/myth_drumskin", "gold": B + "gold_block"}, [
        ((1, 1, 2), (15, 15, 14), "shell"), ((2, 2, 1.4), (14, 14, 14.6), "skin"),
        *[((a, b, z), (c, d, z + 1.6), "gold") for z in (2, 12.4) for a, b, c, d in ((0, 0, 16, 1.4), (0, 14.6, 16, 16), (0, 1.4, 1.4, 14.6), (14.6, 1.4, 16, 14.6))]])
    model("hut_pestle", {"stone": B + "andesite", "dark": B + "cobbled_deepslate", "band": B + "raw_iron_block"}, [
        ((6, 6, 6), (10, 31, 10), "stone"), ((4.6, -2, 4.6), (11.4, 7, 11.4), "stone"), ((3.6, -7, 3.6), (12.4, -1, 12.4), "dark"),
        ((5.6, 20, 5.6), (10.4, 22, 10.4), "band"), ((5.4, 28, 5.4), (10.6, 32, 10.6), "dark")])
    model("moai_topknot", {"scoria": "lightborn:block/myth_scoria"}, [
        ((1, 0, 1.6), (15, 11, 14.4), "scoria"), ((0, 1, 3.4), (16, 8, 12.6), "scoria"), ((3.4, 1, 0), (12.6, 8, 16), "scoria"), ((4.6, 11, 4.6), (11.4, 15, 11.4), "scoria")])
    model("balor_menhir", {"stone": "lightborn:block/myth_megalith", "moss": B + "moss_block"}, [
        ((3, -8, 4), (13, 8, 12), "stone"), ((3.8, 8, 4.4), (12.2, 24, 11.6), "stone"), ((4.6, 24, 5), (11, 30, 11), "stone"),
        ((2.4, -8, 3.4), (13.6, -4, 12.6), "moss"), ((2, 0, 5), (4, 12, 11), "stone")])


def paint(name, painter, size=32, alpha=255):
    """A square texture for the spell models, painted as the creatures' skins are."""
    t = painter(art.Tile(size, size, sum(map(ord, name)) * 7), 8)
    t.alpha = np.minimum(t.alpha, alpha)
    mt.save(t.image(), f"textures/block/{name}.png")
    return "lightborn:block/" + name


def disc(name, shade, size=128, glow=None):
    """A flat round picture: {@code shade(r, angle)} gives (red, green, blue, alpha), 0 to 1, r 0 at the middle and 1 at the rim."""
    y, x = np.mgrid[0:size, 0:size]
    dx, dy = (x - size / 2 + .5) / (size / 2 - 1), (y - size / 2 + .5) / (size / 2 - 1)
    r, a = np.hypot(dx, dy), np.arctan2(dy, dx)
    c = np.stack(np.broadcast_arrays(*shade(r, a)), axis=-1).astype(float)
    c[..., 3] = np.where(r > 1, 0, c[..., 3])
    c[..., 3] = np.where(c[..., 3] < .05, 0, c[..., 3])
    img = Image.fromarray((np.clip(c, 0, 1) * 255).astype(np.uint8), "RGBA")
    mt.save(img, f"textures/item/{name}.png")
    if glow is None:
        mt.item_model(name, "minecraft:item/generated")
        return
    # Drawn by GlowSheet as pure light that always faces the viewer: a display shades an ordinary model like an object.
    (mt.ASSETS / f"models/item/{name}.json").unlink(missing_ok=True)
    mt.write_json(f"items/{name}.json", {"model": {"type": "minecraft:special", "base": "minecraft:item/stick", "model": {
        "type": "lightborn:glow", "texture": f"lightborn:textures/item/{name}.png", "spin": glow[0], "nudge": glow[1]}}})


def both(x0, y0, z0, x1, y1, z1, tex, *rot):
    """The same box on the left and the right of the model's middle."""
    return [((x0, y0, z0), (x1, y1, z1), tex, *rot), ((16 - x1, y0, z0), (16 - x0, y1, z1), tex, *rot)]


def wheel(x, r, thick, rim, hub):
    """A spoked wheel that turns about the x axis, its middle at (y 8, z 8)."""
    out = [((x, 8 - r * .42, 8 - r), (x + thick, 8 + r * .42, 8 - r * .76), rim), ((x, 8 - r * .42, 8 + r * .76), (x + thick, 8 + r * .42, 8 + r), rim),
           ((x, 8 - r, 8 - r * .42), (x + thick, 8 - r * .76, 8 + r * .42), rim), ((x, 8 + r * .76, 8 - r * .42), (x + thick, 8 + r, 8 + r * .42), rim)]
    out += [(lo, hi, t, turn(45)) for lo, hi, t in out]
    mid = thick * .3
    for angle in (0, 45):
        out += [((x + mid, 8 - r * .8, 7.4), (x + thick - mid, 8 + r * .8, 8.6), hub, turn(angle)), ((x + mid, 7.4, 8 - r * .8), (x + thick - mid, 8.6, 8 + r * .8), hub, turn(angle))]
    return out + [((x - .3, 6.4, 6.4), (x + thick + .3, 9.6, 9.6), rim)]


def kraken():
    skin = paint("myth_kraken", art.flat(7, .42, .7, (12, 18, 34), (30, 52, 72), (62, 104, 118), (140, 190, 176)))
    pale = paint("myth_sucker", art.flat(5, .6, .5, (120, 82, 96), (186, 142, 146), (236, 204, 194)))
    lit = paint("myth_kraken_eye", art.flame((226, 160, 20), (255, 214, 70), (255, 250, 180)))
    t = {"skin": skin, "pale": pale, "lit": lit, "dark": B + "black_concrete"}
    cups = [((2.2, y, z), (3.6, y + 2.6, z + 2.6), "pale") for y in (1, 6.4, 11.8) for z in (4.6, 8.8)]
    model("kraken_arm", t, [((4, 0, 4), (12, 16.4, 12), "skin"), ((3, 0, 5.4), (13, 16.4, 10.6), "skin"), ((5.4, 0, 3), (10.6, 16.4, 13), "skin"), *cups])
    model("kraken_tip", t, [((4, 0, 4), (12, 5, 12), "skin"), ((5, 4.6, 5), (11, 9.6, 11), "skin"), ((6, 9.2, 6), (10, 13.4, 10), "skin"), ((7, 13, 7), (9, 16.4, 9), "skin"),
                            ((3, 1, 6.6), (4.4, 3.6, 9.4), "pale"), ((4, 6, 7), (5.2, 8, 9), "pale")])
    model("kraken_eye", t, [((2, 1, 2), (14, 13, 14), "skin"), ((0.6, 3, 4), (15.4, 11, 12), "skin"), ((4, 3, .6), (12, 11, 15.4), "skin"),
                            ((3.6, 12.8, 3.6), (12.4, 14, 12.4), "lit"), ((7, 13.8, 4), (9, 14.6, 12), "dark"), ((4, 3.6, -.2), (12, 11.6, 1), "lit"), ((7.1, 4, -.9), (8.9, 11.2, .2), "dark"),
                            ((2.6, 13, 2.4), (13.4, 15, 4), "skin"), ((2.6, 13, 12), (13.4, 15, 13.6), "skin")], ("lit",))

    def pool(r, a):
        arm = .5 + .5 * np.sin(a * 5 + r * 17)
        deep = np.clip(r * 1.3, 0, 1)
        edge = np.clip((1 - r) * 7, 0, 1)
        return .02 + .10 * arm * deep, .05 + .34 * arm * deep + .1 * deep, .10 + .36 * arm * deep + .14 * deep, edge * .96

    def foam(r, a):
        lace = np.clip(np.sin(a * 7 - r * 20) * 1.6 - .5, 0, 1) * np.clip((r - .35) * 3, 0, 1)
        rim = np.clip(1 - np.abs(r - .9 - .04 * np.sin(a * 9)) * 16, 0, 1)
        v = np.clip(lace * .75 + rim, 0, 1) * np.clip((1 - r) * 12, 0, 1)
        return .74 + .2 * v, .94 + .06 * v, .94 + .06 * v, v * .9

    disc("kraken_pool", pool)
    disc("kraken_foam", foam)


def chariot():
    hide = paint("myth_sunhide", art.flat(10, .6, .5, (206, 122, 40), (246, 186, 86), (255, 226, 154), (255, 248, 216)))
    fire = paint("myth_sunfire", art.flame((255, 86, 14), (255, 158, 30), (255, 222, 96), (255, 252, 210)))
    white = paint("myth_sunlight", art.flame((255, 224, 140), (255, 246, 206), (255, 255, 246)))
    t = {"hide": hide, "fire": fire, "white": white, "gold": B + "gold_block", "red": B + "red_wool"}
    neck, face = turn(-22.5, "x", (8, 10, 0)), turn(-22.5, "x", (8, 19, -6))
    model("sun_horse", t, [
        ((4.6, 5, -1), (11.4, 12.6, 18), "hide"), ((4.2, 5.6, 11), (11.8, 13, 18.4), "hide"), ((4.4, 5.4, -1.6), (11.6, 12.4, 4), "hide"),
        ((6, 9, -3), (10, 20.5, 2.6), "hide", neck), ((7.2, 9.5, 2.2), (8.8, 23, 6.4), "fire", neck), ((7.5, 13, 6), (8.5, 21, 9), "fire", neck),
        ((5.9, 17, -13.6), (10.1, 21.4, -4), "hide", face), ((6.3, 16.8, -15.2), (9.7, 20, -12.6), "hide", face), *both(5.7, 19.4, -8.4, 6.1, 20.6, -7, "white", face),
        *both(6.2, 21, -5.6, 7.4, 24, -4.6, "hide", face), ((7, 5.6, 17.6), (9, 12, 24), "fire", turn(22.5, "x", (8, 11, 18))), ((7.4, 3, 22), (8.6, 10, 29), "fire", turn(22.5, "x", (8, 11, 18))),
        ((4.1, 5, 4.4), (11.9, 13, 6.2), "gold"), ((4.3, 9, -1.9), (11.7, 10.6, 5), "gold"), ((5.6, 18, -11.4), (10.4, 19, -10.4), "gold", face)], ("fire", "white"))
    model("sun_legs", t, [*both(4.8, 1, 6.6, 7, 9, 9.6, "hide"), *both(5.1, -3, 7.2, 6.7, 1.4, 9, "hide"), *both(4.8, -4.6, 6.8, 7, -2.6, 9.4, "fire"), *both(4.6, -3, 8.6, 7.2, 0, 10.8, "fire")], ("fire",))
    model("sun_wheel", t, wheel(7, 8, 2, "gold", "fire"), ("fire",))
    model("sun_car", t, [
        ((1.6, 1, 1), (14.4, 2.4, 15), "gold"), ((1.6, 2, 0), (14.4, 11, 1.6), "red"), ((1.2, 10.4, -.4), (14.8, 12, 2), "gold"), *both(.8, 2, 1, 2.2, 9, 12, "red"), *both(.4, 8.4, .6, 2.6, 9.8, 13, "gold"),
        ((5, 3.6, -.8), (11, 9.6, .2), "white"), ((6, 4.6, -1.4), (10, 8.6, -.6), "fire", turn(45, "z", (8, 6.6, -1))),
        ((7.3, 1.4, -16), (8.7, 2.8, 1), "gold"), ((-4, 2.6, -16), (20, 4, -14.6), "gold"),
        ((5.8, 2.4, 6), (10.2, 11.6, 9.4), "white"), ((6.4, 11.4, 6), (9.6, 14.8, 9.2), "white"), *both(4.4, 9, .8, 5.8, 10.4, 8, "white"),
        *[((7.5, 14.4, 7), (8.5, 18.6, 8), "fire", turn(a, "z", (8, 13, 7.5))) for a in (-45, -22.5, 0, 22.5, 45)]], ("fire", "white"))

    def sun(r, a):
        wave = .86 + .06 * np.sin(a * 12)
        v = np.clip((wave - r) * 14, 0, 1)
        core = np.clip(1 - r * 1.05, 0, 1)
        ring = np.clip(1 - np.abs(r - .62) * 18, 0, 1) * .3
        return np.ones_like(r), .60 + .42 * core - ring * .5, .12 + .9 * core ** 1.3 - ring * .2, v

    def rays(r, a):
        long = np.clip(1 - np.abs(np.sin(a * 6)) * 2.6 - (r - .45) * .9, 0, 1)
        short = np.clip(1 - np.abs(np.cos(a * 6)) * 3.4 - (r - .3) * 2, 0, 1)
        v = np.clip(np.maximum(long, short) * 1.6, 0, 1) * np.clip((1 - r) * 5, 0, 1)
        return np.ones_like(r), .92 - .45 * r, .42 - .36 * r, v * .92

    disc("sun_disc", sun, glow=(0, .3))
    disc("sun_rays", rays, glow=(-.05, .1))


def fenrir():
    pelt = paint("myth_icefur", art.fur((60, 104, 150), (116, 168, 208), (182, 222, 242), (240, 252, 255)))
    dark = paint("myth_icedark", art.fur((22, 42, 74), (48, 82, 124), (92, 136, 176)))
    rime = paint("myth_rime", art.flat(6, .8, .3, (178, 220, 244), (226, 246, 255), (255, 255, 255)))
    lit = paint("myth_wolf_eye", art.flame((40, 200, 255), (150, 240, 255), (244, 255, 255)))
    t = {"pelt": pelt, "dark": dark, "rime": rime, "lit": lit, "ice": B + "packed_ice"}
    teeth = lambda y0, y1, zs, tex="rime": [b for z in zs for b in both(4.3, y0, z, 5.5, y1, z + 1.1, tex)]
    model("fenrir_upper", t, [
        ((2.4, 8, -3), (13.6, 15, 9), "pelt"), ((4, 8.2, -14), (12, 12.4, -2), "pelt"), ((4.6, 12, -12.6), (11.4, 13.4, -2), "dark"), ((5.8, 10.4, -15.4), (10.2, 13, -13.4), "dark"),
        ((2.8, 13.4, -4.4), (13.2, 16, 1), "dark"), *both(1.4, 11, -4, 4.4, 13, -1.4, "lit"),
        *both(2.4, 14.6, 3, 5.6, 21, 5.6, "pelt", turn(-22.5, "x", (4, 15, 4))), *both(3, 20, 3.4, 5, 24, 5.2, "dark", turn(-22.5, "x", (4, 15, 4))),
        *both(-.4, 6.4, 3, 3, 14, 8, "pelt", turn(22.5, "y", (2, 10, 4))), ((.6, 7, 8), (15.4, 17, 14), "dark"), ((2, 9, 13), (14, 19, 18), "pelt", turn(22.5, "x", (8, 12, 14))),
        *both(4, 3.6, -13.8, 5.8, 8.6, -12, "rime"), *teeth(6, 8.6, (-10.4, -8.4, -6.4, -4.4)), ((4.4, 7.2, -13.4), (11.6, 8.4, 4), "ice")], ("lit", "rime"))
    model("fenrir_lower", t, [
        ((4.2, 4.4, -12.6), (11.8, 7.4, 3), "pelt"), ((5, 3, -10), (11, 5, 2), "dark"), ((2.2, .6, 0), (13.8, 7.8, 10), "pelt"), ((1.4, -2.4, 5), (14.6, 6, 14), "dark"),
        ((5.6, 7, -11), (10.4, 8, 1), "ice"), *both(4.4, 7, -12.8, 6, 11.4, -11.2, "rime"), *teeth(7, 9, (-9.6, -7.6, -5.6, -3.6))], ("rime",))
    model("fenrir_link", {"gold": B + "gold_block"}, [((4, 2, 7), (6, 14, 9), "gold"), ((10, 2, 7), (12, 14, 9), "gold"), ((4, 1, 7), (12, 3, 9), "gold"), ((4, 13, 7), (12, 15, 9), "gold")])
    model("fenrir_spike", t, [((4, 0, 4), (12, 6, 12), "ice"), ((5.2, 5.6, 5.2), (10.8, 11, 10.8), "ice"), ((6.6, 10.6, 6.6), (9.4, 16, 9.4), "rime"), ((5, 0, 5), (11, 7, 11), "ice", turn(45, "y"))])


def pandora():
    enamel = paint("myth_enamel", art.inlay)
    light = paint("myth_boxlight", lambda t, u: fade(t.base(6, .7, .4).paint((190, 120, 255), (240, 200, 255), (255, 248, 226))))
    t = {"gold": B + "gold_block", "blue": enamel, "dark": B + "purple_concrete", "glow": B + "shroomlight"}
    model("pandora_box", t, [
        ((2, 1.6, 2.6), (14, 11, 13.4), "blue"), ((1.4, .8, 2), (14.6, 2.4, 14), "gold"), ((1.4, 10, 2), (14.6, 11.5, 14), "gold"), ((2.6, 10.8, 3.2), (13.4, 11.7, 12.8), "glow"),
        *both(1.2, 0, 1.8, 3.6, 11.4, 4, "gold"), *both(1.2, 0, 12, 3.6, 11.4, 14.2, "gold"), ((6.4, 5, 1.6), (9.6, 9.4, 3), "gold"), ((7.3, 5.8, 1.2), (8.7, 7.6, 2), "dark")], ("glow",))
    model("pandora_lid", t, [
        ((1.4, 8, -4.4), (14.6, 9.4, 8.4), "gold"), ((2, 9.2, -3.8), (14, 11.4, 7.8), "blue"), ((3.4, 11.2, -2.4), (12.6, 12.8, 6.4), "blue"), ((1.6, 9.2, 1), (14.4, 11.8, 3), "gold"),
        ((6.6, 12.6, .8), (9.4, 14.4, 3.2), "gold"), ((6.6, 7, -5), (9.4, 9.8, -4), "gold")])
    model("pandora_light", {"light": light}, [((1, 0, 7.9), (15, 16, 8.1), "light"), ((7.9, 0, 1), (8.1, 16, 15), "light"), ((1, 0, 7.9), (15, 16, 8.1), "light", turn(45, "y")), ((7.9, 0, 1), (8.1, 16, 15), "light", turn(45, "y"))], ("light",))
    for i, c in enumerate([(52, 46, 64), (112, 196, 50), (176, 146, 232), (74, 170, 226), (86, 58, 176), (232, 86, 168), (255, 112, 34)]):
        lo, hi = tuple(int(v * .45) for v in c), tuple(min(255, int(v * 1.35) + 24) for v in c)
        smoke = paint(f"myth_sorrow{i}", art.flat(7, .5, .8, lo, c, hi), alpha=232)
        model(f"pandora_sorrow{i}", {"smoke": smoke, "eye": B + "white_concrete", "maw": B + "black_concrete"}, [
            ((4.6, 5.4, 0), (11.4, 12.6, 6.6), "smoke"), ((4, 8.4, 1.4), (12, 13.4, 7.6), "smoke"), ((5.2, 5, 5.6), (10.8, 11.4, 11.4), "smoke"), ((6, 5.4, 11), (10, 9.8, 16.4), "smoke"),
            ((6.8, 5.8, 16), (9.2, 8.4, 21), "smoke"), ((7.4, 6.4, 20.6), (8.6, 7.8, 25), "smoke"), *both(2.8, 5, -4.4, 4.4, 6.8, 3.4, "smoke"), *both(2.6, 4.4, -6.4, 4.6, 6, -4, "smoke"),
            *both(5.6, 8.6, -.3, 7.2, 10.2, .4, "eye"), ((6.4, 5.8, -.3), (9.6, 7.8, .4), "maw")], ("smoke", "eye", "maw"))
    wing = paint("myth_hope", art.flame((255, 190, 70), (255, 232, 146), (255, 255, 236)))
    model("pandora_hope", {"wing": wing}, [((7.5, 6.8, 3), (8.5, 8.6, 12), "wing"), *both(1.6, 7.7, 3, 7.6, 8.2, 8, "wing"), *both(3.4, 7.7, 7.6, 7.6, 8.2, 12.6, "wing"), *both(.4, 7.7, 4.4, 2, 8.2, 6.6, "wing")], ("wing",))


def fade(t):
    """Thins a painted tile out toward its top, for a shaft of light."""
    t.alpha = 220.0 * np.clip((t.y / t.h) ** 1.3, 0, 1) * np.clip(np.sin(t.x / t.w * np.pi) * 1.6, 0, 1)
    return t


def trojan():
    t = {"plank": B + "oak_planks", "dark": B + "dark_oak_planks", "log": B + "stripped_oak_log", "rope": B + "hay_block_side", "iron": B + "iron_block", "gap": B + "black_concrete"}
    neck, face = turn(-22.5, "x", (8, 11, -4)), turn(-22.5, "x", (8, 24, -8))
    model("trojan_horse", t, [
        ((-2, -13.4, -12), (18, -10.6, 28), "dark"), *both(-3, -12.6, -13, -1, -9.6, 29, "log"),
        *[b for z in (-6, 18) for b in both(0, -10.6, z, 4.4, 3, z + 4.6, "log")], *[b for z in (-6.6, 17.4) for b in both(-.4, -10.8, z, 4.8, -8.4, z + 5.8, "dark")],
        ((-1, 1, -8), (17, 14, 24), "plank"), ((.6, -.6, -6), (15.4, 1.4, 22), "dark"), ((1, 13.6, -6), (15, 15.6, 22), "plank"),
        *[((-1.5, .4, z), (17.5, 14.6, z + 1.8), "dark") for z in (-4.6, 7, 18.6)], *both(-1.6, 4, 9.6, -1, 11, 16.6, "gap"), *both(-1.9, 3.4, 9, -1.1, 4.4, 17.2, "log"),
        ((3, 9, -10), (13, 28, -1), "plank", neck), ((2.6, 15, -10.4), (13.4, 16.8, -.6), "dark", neck), ((6.6, 12, -1.6), (9.4, 31, 2.4), "rope", neck),
        ((3.8, 21.6, -16), (12.2, 28.6, -4), "plank", face), ((4.4, 20.4, -16), (11.6, 24.6, -13), "dark", face), *both(3.4, 25, -9, 4, 27, -7, "gap", face), *both(4, 28, -6, 6.2, 31.6, -4.4, "log", face),
        ((6, 0, 23.6), (10, 12.4, 27.4), "rope")])
    model("trojan_wheels", t, [((-3, 7.2, 7.2), (19, 8.8, 8.8), "log"), *wheel(-4.4, 5, 2, "dark", "log"), *wheel(18.4, 5, 2, "dark", "log")])
    model("trojan_plank", t, [((6.4, 0, 7.3), (9.6, 13, 8.7), "plank"), ((6.8, 12.8, 7.4), (8.2, 16, 8.6), "plank")])
    ghost = paint("myth_ghostbronze", art.flat(6, .5, .6, (40, 96, 92), (98, 156, 132), (188, 196, 140), (246, 236, 190)), alpha=236)
    plume = paint("myth_ghostplume", art.fur((120, 20, 34), (196, 46, 52), (250, 110, 90)), alpha=236)
    lit = paint("myth_soulfire", art.SOUL)
    model("trojan_soldier", {"bronze": ghost, "red": plume, "lit": lit, "dark": B + "black_concrete"}, [
        *both(4.6, -7.4, 6.8, 7.2, 3, 9.6, "bronze"), *both(4.4, -5.4, 6.4, 7.4, 1, 8, "bronze"), ((4, 1.6, 5.8), (12, 6, 10.4), "red"), ((4.2, 5.8, 5.8), (11.8, 15, 10.4), "bronze"),
        *both(2, 7, 6.4, 4.4, 14.6, 9.6, "bronze"), ((2.2, 7, -1), (4.2, 9.2, 8), "bronze"), ((5, 15, 5), (11, 21, 11), "bronze"), ((5.8, 16.6, 4.6), (10.2, 18.8, 5.6), "dark"), *both(6, 17.4, 4.3, 7.4, 18.4, 5, "lit"),
        ((7.4, 15, 4), (8.6, 18, 5.4), "bronze"), ((7, 20.6, 2), (9, 25.6, 14), "red"), ((7, 14, 11), (9, 22, 14), "red"), ((4, 6, 10.2), (12, 14.6, 11.2), "red"), ((3.4, -4, 10.8), (12.6, 7, 11.8), "red"),
        ((10, 4.4, 1.8), (18, 12.4, 3), "bronze"), ((11.6, 2.8, 1.9), (16.4, 14, 2.9), "bronze"), ((12.6, 7, 1), (15.4, 9.8, 2), "lit"),
        ((2.6, 7.6, -16), (3.8, 8.8, 15), "dark"), ((2, 7.2, -16), (4.4, 9.2, -12.4), "lit")], ("lit",))


def hydra():
    stem = paint("myth_stem", lambda t, u: t.base(7, .44, .5).grain(4, .2, .3, up=True).paint((20, 58, 30), (48, 108, 44), (96, 160, 62), (170, 212, 100)))
    petal = paint("myth_petal", art.flat(8, .56, .7, (150, 24, 84), (226, 62, 126), (255, 136, 170), (255, 214, 214)))
    maw = paint("myth_maw", art.flame((190, 20, 40), (255, 70, 70), (255, 170, 120)))
    t = {"stem": stem, "petal": petal, "maw": maw, "tooth": B + "bone_block_side", "lit": B + "ochre_froglight_side", "leaf": B + "big_dripleaf_top", "root": B + "rooted_dirt"}
    model("hydra_bulb", t, [
        ((3, 0, 3), (13, 9, 13), "stem"), ((1.6, 1.6, 4.4), (14.4, 7.4, 11.6), "stem"), ((4.4, 1.6, 1.6), (11.6, 7.4, 14.4), "stem"), ((4.4, 8.6, 4.4), (11.6, 11.4, 11.6), "petal"),
        *[((5, 1, -7), (11, 1.8, 3), "leaf", turn(a, "y")) for a in (0, 45)], *[((5, 1.2, 13), (11, 2, 23), "leaf", turn(a, "y")) for a in (0, 45)], *[((-7, 1.4, 5), (3, 2.2, 11), "leaf", turn(a, "y")) for a in (0, 45)],
        *[((13, 1.6, 5), (23, 2.4, 11), "leaf", turn(a, "y")) for a in (0, 45)], ((2, -.4, 2), (14, 1, 14), "root")])
    model("hydra_neck", t, [((5.4, 0, 5.4), (10.6, 16.2, 10.6), "stem"), ((4.6, 5, 7.2), (11.4, 6.6, 8.8), "stem"), ((7.2, 11, 4.4), (8.8, 12.6, 11.6), "stem")])
    ring = [((5, 12, 8), (11, 20, 9.4), "petal", turn(a, "z")) for a in (-45, 0, 45)] + [((5, -4, 8), (11, 4, 9.4), "petal", turn(a, "z")) for a in (-45, 0, 45)]
    ring += [((-4, 5, 8.1), (4, 11, 9.5), "petal"), ((12, 5, 8.1), (20, 11, 9.5), "petal")]
    model("hydra_head", t, [
        ((3.6, 8.4, -4), (12.4, 13.4, 9), "stem"), ((4.6, 12.8, -2), (11.4, 14.4, 7), "petal"), ((4.2, 3.4, -3), (11.8, 7, 9), "stem"), ((5, 6.8, -2), (11, 8.6, 8), "maw"), ((4.6, 4.6, 8.6), (11.4, 11.4, 13), "stem"),
        *both(4, 6.6, -4, 5.2, 8.6, -2.8, "tooth"), *both(6.2, 6.8, -4, 7.2, 8.6, -3, "tooth"), *both(4.6, 6.8, -2.8, 5.6, 8.8, -1.8, "tooth"), *both(3.2, 10.6, -1.6, 4, 12.4, .6, "lit"), *ring], ("maw", "lit"))
    model("hydra_glob", {"goo": paint("myth_goo", art.flame((86, 190, 30), (166, 240, 60), (236, 255, 160)))}, [((4, 4, 3), (12, 12, 13), "goo"), ((3, 5, 5), (13, 11, 11), "goo"), ((5, 3, 5), (11, 13, 11), "goo"), ((6, 6, 12), (10, 10, 18), "goo")], ("goo",))


def bifrost():
    colours = [(255, 64, 64), (255, 146, 44), (255, 226, 60), (84, 224, 100), (60, 198, 244), (88, 104, 246), (184, 88, 236)]

    def rainbow(t, u):
        t.base(8, .5, .5, .1)
        i = np.minimum(t.x * 7 // t.w, 6)
        c = np.array(colours, float)[i]
        t.c = c + (255 - c) * (np.clip(t.v, 0, 1) * .45)[..., None]
        t.alpha = np.full((t.h, t.w), 224.0)
        return t

    t = {"rainbow": paint("myth_rainbow", rainbow, 64), "edge": paint("myth_bifrost_edge", art.flame((214, 236, 255), (240, 250, 255), (255, 255, 255)))}
    # Seen from the side it is a rainbow too: the seven colours stacked, red on top, down both flanks.
    stack = ("red", "orange", "yellow", "lime", "light_blue", "blue", "purple")
    t |= {c: B + c + "_concrete" for c in stack}
    flanks = [((x, 7.4 - k - 1, 0), (x + .5, 7.4 - k, 16), c) for x in (0, 15.5) for k, c in enumerate(stack)]
    model("bifrost_band", t, [((0, 7.4, 0), (16, 8.4, 16), "rainbow"), ((-.7, 7.2, 0), (.3, 9, 16), "edge"), ((15.7, 7.2, 0), (16.7, 9, 16), "edge"), *flanks], ("rainbow", "edge", *stack))


def gorgon():
    skin = paint("myth_gorgon", art.flat(6, .5, .5, (54, 84, 60), (98, 136, 86), (152, 184, 118)))
    scale = paint("myth_snake", lambda t, u: t.base(6, .4, .3).scales(5, .5).paint((20, 62, 40), (48, 122, 60), (120, 184, 76), (214, 226, 120)))
    lit = paint("myth_gorgon_eye", art.flame((130, 240, 60), (206, 255, 130), (250, 255, 230)))
    t = {"bronze": paint("myth_bronze", art.bronze), "gold": B + "gold_block", "skin": skin, "snake": scale, "lit": lit, "tooth": B + "bone_block_side", "dark": B + "black_concrete", "red": B + "red_concrete", "strap": B + "brown_wool"}
    model("gorgon_shield", t, [
        ((0, 4.8, 7.8), (16, 11.2, 9), "bronze"), ((4.8, 0, 7.8), (11.2, 16, 9), "bronze"), ((2.2, 2.2, 7.7), (13.8, 13.8, 9.1), "bronze"),
        ((-.6, 5, 7.2), (.8, 11, 9.4), "gold"), ((15.2, 5, 7.2), (16.6, 11, 9.4), "gold"), ((5, -.6, 7.2), (11, .8, 9.4), "gold"), ((5, 15.2, 7.2), (11, 16.6, 9.4), "gold"),
        *[((-.6, 5, 7.2), (.8, 11, 9.4), "gold", turn(a, "z")) for a in (-45, 45)], *[((15.2, 5, 7.2), (16.6, 11, 9.4), "gold", turn(a, "z")) for a in (-45, 45)],
        ((4.6, 3.6, 5.8), (11.4, 12, 8), "skin"), ((3.6, 5.4, 6.4), (12.4, 10.4, 8), "skin"), ((4.2, 9.8, 5), (11.8, 11.2, 6.4), "skin"), ((7.2, 6.6, 4.6), (8.8, 10, 6), "skin"),
        ((5.4, 4.2, 5.4), (10.6, 6, 6), "dark"), *both(5.6, 4.4, 5, 6.4, 6.2, 5.8, "tooth"), ((7, 2.6, 5), (9, 5, 5.8), "red"), *both(5.2, 7.8, 5.4, 7, 9.4, 6, "dark"),
        ((3, 5, 9), (13, 6.2, 9.8), "strap"), ((3, 10, 9), (13, 11.2, 9.8), "strap")])
    model("gorgon_eyes", t, both(5.5, 8, 4.8, 6.8, 9.1, 5.6, "lit"), ("lit",))
    model("gorgon_snake", t, [((6.4, -1, 6.4), (9.6, 4, 9.6), "snake"), ((7.4, 3, 6.4), (10.6, 7.4, 9.6), "snake"), ((6, 6.6, 6.4), (9.2, 11, 9.6), "snake"), ((7, 10, 6), (10.2, 13, 9.4), "snake"),
                              ((5.8, 12.4, 3.6), (11.2, 16, 9.8), "snake"), ((6.8, 12.6, 1.4), (10.2, 14.6, 4), "snake"), *both(5.4, 14, 4.4, 6.2, 15.2, 5.8, "lit"), ((7.6, 13, -.6), (8.4, 13.4, 1.6), "red")], ("lit",))

    def crust(t, u):
        t.base(8, .5, .6, .14).cracks(6, .3, 26).paint((70, 72, 74), (118, 120, 120), (162, 164, 162), (200, 202, 198))
        t.alpha[art.noise(t.rng, t.w, t.h, 6) > .56] = 0
        return t

    model("stone_crust", {"crust": paint("myth_crust", crust)}, [((0, 0, 0), (16, 16, 16), "crust"), ((-.4, 1, 3), (16.4, 9, 13), "crust"), ((3, 4, -.4), (13, 15, 16.4), "crust")])


def horn_and_arrow():
    wicker = paint("myth_wicker", lambda t, u: weave(t.base(5, .5, .4)))
    t = {"wicker": wicker, "gold": B + "gold_block", "apple": B + "red_concrete", "gourd": B + "pumpkin_side", "grape": B + "purple_wool", "leaf": B + "moss_block", "melon": B + "melon_side", "corn": B + "hay_block_side"}
    model("cornucopia", t, [
        ((1, 2, -1), (15, 14, 1.4), "gold"), ((2, 3, .8), (14, 13.4, 6), "wicker"), ((3, 4.4, 5.6), (13, 13, 11), "wicker"), ((4.2, 6, 10.6), (11.8, 13, 15.6), "wicker"), ((5.4, 8, 15), (10.6, 14, 19.4), "wicker"),
        ((6.2, 12, 17.4), (9.8, 18, 21), "wicker"), ((6.9, 17, 17), (9.1, 21, 19.4), "gold"), ((2.6, 7.6, 5.2), (13.4, 8.8, 6.6), "gold"), ((3.8, 9, 10.2), (12.2, 10.2, 11.4), "gold"),
        ((3, 7.8, -4.4), (7.4, 12.2, -.4), "apple"), ((8, 6.4, -5), (13.4, 11.4, -.4), "gourd"), ((4, 3.4, -4), (8.4, 7.6, -.4), "melon"), ((8.6, 3.4, -3.4), (10.6, 5.4, -1), "grape"), ((10.4, 2.8, -3.8), (12.4, 4.8, -1.4), "grape"),
        ((9.6, 4.8, -4.4), (11.4, 6.6, -2), "grape"), ((6.6, 11, -4), (8, 14.4, -1), "corn"), ((2, 5.6, -3), (3.6, 9.4, 0), "leaf"), ((11.8, 10.6, -3), (14.2, 12.4, 0), "leaf")])
    pink = paint("myth_heart", art.flame((226, 32, 92), (255, 92, 146), (255, 186, 206)))
    t = {"gold": B + "gold_block", "heart": pink, "wing": paint("myth_wing", art.plume((206, 206, 224), (238, 238, 248), (255, 255, 255)))}
    model("cupid_arrow", t, [
        ((7.4, 7.4, -6), (8.6, 8.6, 18), "gold"), ((6, 7.2, -9), (10, 8.8, -6), "heart"), ((7, 7.2, -11.6), (9, 8.8, -9), "heart"), *both(4, 7.2, -7.6, 7, 8.8, -4.4, "heart"),
        *both(.6, 7.5, 5, 7.4, 8.5, 9.4, "wing"), *both(-2.6, 7.6, 8, 5, 8.4, 11.6, "wing"), *both(2, 7.6, 11.2, 7.4, 8.4, 13.4, "wing"), ((7.6, 5, 14), (8.4, 11, 19), "heart"), ((5, 7.6, 14), (11, 8.4, 19), "heart")], ("heart",))
    model("cupid_heart", t, [((2, 7.6, 6.6), (14, 11, 9.4), "heart"), *both(2.8, 10.6, 6.6, 7.4, 13.4, 9.4, "heart"), ((3.4, 5.6, 6.6), (12.6, 8, 9.4), "heart"), ((5, 3.6, 6.6), (11, 6, 9.4), "heart"), ((6.6, 1.8, 6.6), (9.4, 4, 9.4), "heart"),
                             *both(3.6, 10.4, 6, 5.6, 12.4, 6.8, "wing")], ("heart", "wing"))


def weave(t):
    t.v += .1 * np.sin(t.y * 1.6 + (t.x // 4 % 2) * np.pi)  # coils of straw, each stitch offset from the next
    t.v -= .12 * (t.x % 4 == 0)
    return t.paint((78, 48, 22), (142, 94, 44), (198, 146, 78), (236, 198, 128))


def main():
    boss_pieces()
    for make in (kraken, chariot, fenrir, pandora, trojan, hydra, bifrost, gorgon, horn_and_arrow):
        make()
    mx.NEW_EGGS = CREATURES
    mx.make_eggs()
    mx.NEW_TOMES = TOMES
    mx.make_tomes()
    print("Wrote the mythology eggs, tomes and models.")


if __name__ == "__main__":
    main()
