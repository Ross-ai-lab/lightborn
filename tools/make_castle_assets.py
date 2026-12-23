"""Models for the Crystal Castle (2026-12-22): the crystal, the six buildings, their shots and the tools in the hotbar.
Boxes only, dressed in the game's own blocks and a few painted swatches. Run: py -3 -I tools/make_castle_assets.py
"""

import json
import sys
from pathlib import Path

import numpy as np

sys.path.insert(0, str(Path(__file__).resolve().parent))
import make_myth_art as art  # noqa: E402
import make_myth_assets as my  # noqa: E402
import make_textures as mt  # noqa: E402

B = my.B
both, model, paint = my.both, my.model, my.paint
OAK, DARK, SPRUCE = B + "stripped_dark_oak_log", B + "dark_oak_planks", B + "stripped_spruce_log"
BRICK, SLATE, IRON, GOLD = B + "deepslate_bricks", B + "polished_deepslate", B + "iron_block", B + "gold_block"
BLACK, COPPER, STONE = B + "polished_blackstone", B + "cut_copper", B + "chiseled_stone_bricks"
# How a building looks as the thing in your hand: small, turned, and whole.
SHOWN = {
    "gui": {"rotation": [28, 215, 0], "translation": [0, -1.6, 0], "scale": [.56, .56, .56]},
    "ground": {"translation": [0, 2, 0], "scale": [.35, .35, .35]},
    "fixed": {"scale": [.6, .6, .6]},
    "firstperson_righthand": {"rotation": [0, 215, 0], "translation": [1, 1.5, 0], "scale": [.36, .36, .36]},
    "thirdperson_righthand": {"rotation": [60, 215, 0], "translation": [0, 2.5, 1], "scale": [.34, .34, .34]},
}


def turn(angle, axis="x", at=(8, 8, 8)):
    """Any angle: this version of the game no longer keeps to steps of 22.5."""
    return {"origin": list(at), "axis": axis, "angle": angle}


def held(name, textures, pieces, lit=(), **gui):
    """A model that is also an item in the hotbar."""
    model(name, textures, pieces, lit)
    path = mt.ASSETS / f"models/item/{name}.json"
    data = json.loads(path.read_text(encoding="utf-8"))
    shown = json.loads(json.dumps(SHOWN))
    shown["gui"].update(gui)
    data["display"] = shown
    mt.write_json(f"models/item/{name}.json", data)


def ring(x0, z0, x1, z1, y0, y1, thick, tex):
    """Four walls round a square."""
    return [((x0, y0, z0), (x1, y1, z0 + thick), tex), ((x0, y0, z1 - thick), (x1, y1, z1), tex),
            ((x0, y0, z0 + thick), (x0 + thick, y1, z1 - thick), tex), ((x1 - thick, y0, z0 + thick), (x1, y1, z1 - thick), tex)]


# How high over its own middle a turning head sits on its foot, in sixteenths (SiegeTower.neck: (8 + this) / 16).
BALLISTA_NECK, CANNON_NECK = 6, 3.4


def lift(pieces, by):
    """The same pieces higher, their hinges with them."""
    return [((x0, y0 + by, z0), (x1, y1 + by, z1), tex, *({**r, "origin": [r["origin"][0], r["origin"][1] + by, r["origin"][2]]} for r in rot))
            for (x0, y0, z0), (x1, y1, z1), tex, *rot in pieces]


def crystal():
    """The heart of it: a great amethyst, hexagonal, a white core burning inside pale and deep shells."""
    deep = paint("castle_deep", art.flat(5, .5, .5, (92, 40, 190), (150, 78, 246), (198, 132, 255), (240, 196, 255)), alpha=228)
    pale = paint("castle_pale", art.flat(4, .55, .5, (178, 116, 255), (212, 160, 255), (238, 206, 255), (255, 246, 255)), alpha=228)
    heart = paint("castle_heart", art.flame((236, 176, 255), (252, 226, 255), (255, 255, 255)))
    t = {"deep": deep, "pale": pale, "heart": heart}
    body = [((7.6, -4, 7.6), (8.4, 20.4, 8.4), "heart")]
    # Each band is one box turned three ways: six faces, like a grown crystal.
    # A long spire above, a short point below.
    for half, lo, hi, tex in ((3.7, 3.4, 8.6, "deep"), (3.2, 2.2, 11, "pale"), (2.6, 1, 13.2, "deep"), (2, -.2, 15.2, "pale"), (1.4, -1.6, 17, "deep"), (.8, -2.8, 18.8, "pale")):
        thin = half * .577
        for i, angle in enumerate((0, 60, -60)):
            grow = i * .03
            rot = (turn(angle, "y"),) if angle else ()
            body.append(((8 - thin - grow, lo - grow, 8 - half - grow), (8 + thin + grow, hi + grow, 8 + half + grow), tex, *rot))
    model("castle_crystal", t, body, ("heart",))
    shards = []
    for i in range(6):
        a = turn(i * 60 - 150, "y")
        y = 3 + i * 47 % 9
        shards += [((14.2, y, 7.3), (15.6, y + 3.4 + i % 2, 8.7), "pale", a), ((14.6, y - 1, 7.7), (15.2, y + 4.6 + i % 2, 8.3), "heart", a)]
    model("castle_crystal_shards", t, shards, ("heart",))

    def shine(r, a):
        rays = .5 + .5 * np.cos(a * 6) * np.cos(a * 10 + 1)
        k = np.clip(1 - r, 0, 1) ** 2 * (.55 + .45 * rays * np.clip(r * 2.5, 0, 1))
        # Laid over the picture, never added to it: full colour and little of it, or it is a dark plate, not a light.
        return .78, .52, 1, k * .62
    # Whoever stands at the crystal stands in its light: it fades from nine blocks and is gone at four and a half.
    my.disc("castle_glow", shine, glow=(.004, -1.6), fade=9, cut=.01)


def plinth():
    """The masonry foot every tower on the ramparts stands on."""
    return [((1, 0, 1), (15, 1.6, 15), "slate"), ((2.2, 1.6, 2.2), (13.8, 4, 13.8), "brick"), ((1.7, 4, 1.7), (14.3, 5, 14.3), "slate")]


def ballista():
    t = {"slate": SLATE, "brick": BRICK, "oak": OAK, "dark": DARK, "iron": IRON, "gold": GOLD, "string": B + "white_wool"}
    base = plinth() + [((6.6, 5, 6.6), (9.4, 12.6, 9.4), "oak"), ((5.8, 11.4, 5.8), (10.2, 12.4, 10.2), "iron"),
                       *[((x, 5, z), (x + 1.4, 8.4, z + 1.4), "dark") for x in (4.6, 10) for z in (4.6, 10)]]
    # Front is +z. Each arm swings back from the bow's middle; the string runs from its tip to the nock.
    def arm(sign):
        def box(z, x0, x1, y0, y1, d0, d1, tex, angle):
            lo, hi = (8 + x0, 8 + x1) if sign > 0 else (8 - x1, 8 - x0)
            return ((lo, y0, z + d0), (hi, y1, z + d1), tex, turn(angle * sign, "y", (8, 8, z)))
        return [box(12, 1, 8, 6.9, 9.1, -1, 1, "oak", 24), box(12, 7, 13, 7.3, 8.7, -.7, .7, "dark", 24), box(12, 12.2, 14, 6.9, 9.1, -1.1, 1.1, "iron", 24),
                box(12, 3, 4.4, 6.6, 9.4, -1.3, 1.3, "iron", 24), box(1.6, 0, 13.2, 7.8, 8.2, -.2, .2, "string", -21)]
    head = [((6.9, 6.6, -3), (9.1, 8.4, 15), "oak"), ((7.4, 8.4, -2), (8.6, 8.9, 15.4), "dark"), ((6.2, 5.6, 5), (9.8, 7, 9.4), "iron"),
            ((6, 6, 11), (10, 9.4, 13.4), "iron"), ((7.7, 8.8, 1.6), (8.3, 9.4, 17.6), "gold"), ((7.2, 8.5, 16.6), (8.8, 9.7, 18.8), "iron"),
            ((6.6, 8.2, .8), (9.4, 9.6, 2), "iron"), ((6.4, 6, -3.8), (9.6, 9, -2.4), "gold"), *arm(1), *arm(-1)]
    model("castle_ballista_base", t, base)
    model("castle_ballista_head", t, head)
    whole = base + lift(head, BALLISTA_NECK)
    held("castle_ballista", t, whole, scale=[.5, .5, .5], translation=[0, -2.2, 0])
    model("castle_bolt", t, [((7.4, 7.4, -2), (8.6, 8.6, 15), "oak"), ((7, 7, 14.6), (9, 9, 18), "iron"), ((7.8, 6.2, -2.4), (8.2, 9.8, 2), "string"), ((6.2, 7.8, -2.4), (9.8, 8.2, 2), "string")])


def cannon():
    lava = paint("castle_ember", art.flame((210, 60, 10), (255, 140, 30), (255, 236, 150)))
    t = {"slate": SLATE, "brick": BRICK, "black": BLACK, "copper": COPPER, "ember": lava, "iron": IRON}
    base = plinth() + [((4, 5, 4), (12, 7, 12), "black"), *both(3.4, 7, 6, 5, 12.8, 10, "black"), *both(3.2, 10.6, 6.8, 5.2, 12.2, 9.2, "copper"),
                       ((5.6, 6.9, 3.8), (10.4, 7.4, 5), "ember"), ((5.6, 6.9, 11), (10.4, 7.4, 12.2), "ember")]
    head = [((5, 5, .4), (11, 11, 9), "black"), ((5.7, 5.7, 9), (10.3, 10.3, 15), "black"), ((4.9, 4.9, 13.6), (11.1, 11.1, 16.2), "copper"),
            ((6.4, 6.4, 15.6), (9.6, 9.6, 16.5), "ember"), ((4.6, 4.6, 6), (11.4, 11.4, 7.4), "copper"), ((6, 6, -1), (10, 10, .6), "copper"),
            ((7.2, 10.9, 2), (8.8, 11.6, 3.6), "ember"), *both(4.8, 7.4, 2, 5.2, 8.6, 5, "ember")]
    model("castle_cannon_base", t, base, ("ember",))
    model("castle_cannon_head", t, head, ("ember",))
    whole = base + lift(head, CANNON_NECK)
    held("castle_cannon", t, whole, ("ember",))
    model("castle_bomb", {"ember": lava, "black": BLACK}, [((4, 4, 4), (12, 12, 12), "ember"), ((3.4, 5.4, 5.4), (12.6, 10.6, 10.6), "black"), ((5.4, 3.4, 5.4), (10.6, 12.6, 10.6), "black"), ((5.4, 5.4, 3.4), (10.6, 10.6, 12.6), "black")], ("ember",))


def frost():
    ice = paint("castle_ice", art.flat(5, .5, .5, (70, 150, 220), (120, 200, 246), (184, 234, 255), (244, 254, 255)), alpha=230)
    cold = paint("castle_cold", art.flame((150, 226, 255), (216, 246, 255), (255, 255, 255)))
    t = {"slate": SLATE, "brick": BRICK, "ice": ice, "cold": cold, "snow": B + "snow", "blue": B + "blue_ice"}
    spire = [((7.2, 5, 7.2), (8.8, 24, 8.8), "cold"), ((5.4, 5, 5.4), (10.6, 11, 10.6), "ice"), ((6, 10.6, 6), (10, 16.6, 10), "ice"), ((6.7, 16.2, 6.7), (9.3, 21.4, 9.3), "ice"),
             ((5.6, 5, 5.6), (10.4, 13.4, 10.4), "blue", turn(45, "y")), ((6.4, 13, 6.4), (9.6, 19, 9.6), "ice", turn(45, "y")),
             *[((x, 5, z), (x + 1.8, 9 + (x + z) % 3, z + 1.8), "ice") for x in (3, 11.2) for z in (3, 11.2)], ((2.6, 4.9, 2.6), (13.4, 5.5, 13.4), "snow")]
    model("castle_frost_base", t, plinth() + spire, ("cold",))
    circle = []
    for i in range(6):
        a = turn(i * 60 - 150, "y")
        circle += [((13.2, 6, 7.2), (14.8, 11, 8.8), "ice", a), ((13.7, 4.8, 7.7), (14.3, 12.2, 8.3), "cold", a)]
    model("castle_frost_head", t, circle, ("cold",))
    held("castle_frost", t, plinth() + spire, ("cold",), scale=[.5, .5, .5], translation=[0, -2.4, 0])


def storm():
    t = {"slate": SLATE, "brick": BRICK, "copper": COPPER, "rod": B + "copper_block", "coil": "lightborn:block/rod_coil"}
    mast = [((6.6, 5, 6.6), (9.4, 18, 9.4), "rod"), ((5.2, 5, 5.2), (10.8, 6.6, 10.8), "copper"),
            *[((4.8, y, 4.8), (11.2, y + .9, 11.2), "coil") for y in (8, 11, 14)], *[((5.6, y, 5.6), (10.4, y + .6, 10.4), "slate") for y in (9.6, 12.6, 15.6)],
            ((5, 17.4, 5), (11, 18.6, 11), "copper"), *[((x, 18.4, z), (x + 1.2, 22.4, z + 1.2), "rod") for x in (4.6, 10.2) for z in (4.6, 10.2)],
            *[((x + .2, 22.2, z + .2), (x + 1, 23, z + 1), "coil") for x in (4.6, 10.2) for z in (4.6, 10.2)]]
    model("castle_storm_base", t, plinth() + mast, ("coil",))
    held("castle_storm", t, plinth() + mast, ("coil",), scale=[.5, .5, .5], translation=[0, -2.4, 0])


def lane_pieces():
    t = {"black": BLACK, "iron": IRON, "ember": "lightborn:block/castle_ember", "chain": B + "iron_bars"}
    # A burning trench three blocks long, laid flat: coals under an iron grate.
    grate = [((-16, 0, .5), (32, .8, 15.5), "black"), ((-15.4, .8, 2), (31.4, 1.6, 14), "ember"), ((-16, .8, .5), (32, 2.6, 2), "iron"), ((-16, .8, 14), (32, 2.6, 15.5), "iron"),
             *[((x, 1.6, 2), (x + 1, 2.4, 14), "black") for x in range(-15, 32, 4)]]
    held("castle_fire", t, grate, ("ember",), scale=[.28, .28, .28], translation=[0, 0, 0])
    w = {"oak": OAK, "dark": DARK, "spruce": SPRUCE, "iron": IRON, "rope": B + "hay_block_side"}
    # Three blocks of sharpened stakes, higher and lower, tied to two beams and braced behind.
    stakes = []
    for i in range(9):
        x = -15.5 + 5.25 * i
        top = 25 + i * 7 % 5
        tex = "oak" if i % 2 else "spruce"
        stakes += [((x, 0, 6), (x + 4, top, 10), tex), ((x + .7, top, 6.7), (x + 3.3, top + 1.6, 9.3), tex), ((x + 1.4, top + 1.4, 7.4), (x + 2.6, min(32, top + 3.4), 8.6), "iron")]
    stakes += [((-16, 6, 4.6), (32, 9, 6.2), "dark"), ((-16, 17, 4.6), (32, 20, 6.2), "dark"), ((-16, 6, 9.8), (32, 9, 11.4), "dark"), ((-16, 17, 9.8), (32, 20, 11.4), "dark")]
    for x in (-13, 5.6, 26):
        stakes += [((x, 5.4, 4), (x + 1.6, 9.6, 12), "rope"), ((x, 16.4, 4), (x + 1.6, 20.6, 12), "rope")]
        stakes += [((x, 7, 1), (x + 2, 9, 12), "spruce", turn(-45, "x", (x + 1, 8, 12)))]
    held("castle_wall", w, stakes, scale=[.28, .28, .28], translation=[0, -2, 0])


def tools():
    t = {"oak": OAK, "iron": IRON, "gold": GOLD, "gem": "lightborn:block/castle_heart"}
    path = "castle_hammer"
    model(path, t, [((7.2, -2, 7.2), (8.8, 12, 8.8), "oak"), ((6.9, -3, 6.9), (9.1, -1, 9.1), "gold"), ((3, 11, 5.6), (13, 16, 10.4), "iron"), ((2, 11.6, 6.2), (3.2, 15.4, 9.8), "gold"),
                    ((12.8, 11.6, 6.2), (14, 15.4, 9.8), "gold"), ((6.6, 12, 5.2), (9.4, 15, 10.8), "gem")], ("gem",))
    data = json.loads((mt.ASSETS / f"models/item/{path}.json").read_text(encoding="utf-8"))
    data["display"] = {"gui": {"rotation": [20, 35, -40], "translation": [0, -.6, 0], "scale": [.78, .78, .78]}, "ground": {"translation": [0, 3, 0], "scale": [.5, .5, .5]},
                       "firstperson_righthand": {"rotation": [0, 90, -20], "translation": [1.2, 3.4, 1], "scale": [.7, .7, .7]},
                       "thirdperson_righthand": {"rotation": [0, 90, 0], "translation": [0, 4, 1], "scale": [.85, .85, .85]}}
    mt.write_json(f"models/item/{path}.json", data)
    # The horn is the game's own goat horn, and the Light's token is Crystal Orbit's gem lying still.
    mt.write_json("items/castle_horn.json", {"model": {"type": "minecraft:model", "model": "minecraft:item/goat_horn"}})


def stalactite():
    """What breaks loose from the Crystal Cave's roof: point down, a violet heart in the stone."""
    t = {"stone": B + "dripstone_block", "gem": B + "amethyst_block"}
    rows = [(-8, -5, .8), (-5, -1, 1.4), (-1, 4, 2.2), (4, 10, 3.1), (10, 16, 4), (16, 21, 4.9)]
    pieces = [((8 - w, y0, 8 - w), (8 + w, y1, 8 + w), "stone") for y0, y1, w in rows]
    pieces += [((8 - w * .72, y0 + .6, 8 - w - .3), (8 + w * .72, y1 - .6, 8 + w + .3), "gem") for y0, y1, w in rows[2:5]]
    model("castle_stalactite", t, pieces, ("gem",))


def main():
    for make in (crystal, ballista, cannon, frost, storm, lane_pieces, tools, stalactite):
        make()
    print("Wrote the Crystal Castle's models.")


if __name__ == "__main__":
    main()
