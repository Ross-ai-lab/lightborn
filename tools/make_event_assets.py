"""Item art for the world events: pirates (hat, bandana, anchor, chain, cannonball, chest, the red X), the circus (top hat,
balloons, hoop, cannon) and what they leave behind (the compass, the whistle). Run: py -3 -I tools/make_event_assets.py
"""

import sys
from pathlib import Path

sys.path.insert(0, str(Path(__file__).resolve().parent))
import make_myth_art as art  # noqa: E402
import make_relic_assets as rel  # noqa: E402

model, paint, both, turn, held = rel.model, rel.paint, rel.both, rel.turn, rel.held
GOLD, PALE, DEEP = "lightborn:block/relic_gold", "lightborn:block/relic_gold_pale", "lightborn:block/relic_gold_deep"


def on_head(name, up=0.0, size=1.0):
    """A model worn as a head item sits where a block would: raised and sized to a skull eight wide."""
    import json
    path = rel.mt.ASSETS / f"models/item/{name}.json"
    data = json.loads(path.read_text(encoding="utf-8"))
    data["display"] = {"head": {"rotation": [0, 0, 0], "translation": [0, up, 0], "scale": [size] * 3}, "gui": {"rotation": [25, 145, 0], "translation": [0, 0, 0], "scale": [.7] * 3},
                       "ground": {"rotation": [0, 0, 0], "translation": [0, 3, 0], "scale": [.5] * 3}}
    rel.mt.write_json(f"models/item/{name}.json", data)


def pirates():
    black = paint("event_black", art.flat(4, .45, .5, (18, 16, 26), (34, 30, 46), (56, 50, 72)))
    red = paint("event_red", art.flat(4, .55, .5, (120, 16, 24), (178, 28, 36), (222, 56, 56)))
    bone = paint("event_bone", art.flat(4, .55, .45, (196, 186, 164), (228, 220, 200), (250, 246, 234)))
    iron = paint("event_iron", art.flat(4, .5, .5, (44, 46, 58), (72, 76, 92), (110, 116, 136)))
    wood = paint("event_wood", art.flat(4, .55, .55, (74, 40, 22), (112, 64, 34), (150, 92, 50)))
    plume = "lightborn:block/pegasus_plume"
    t = {"black": black, "red": red, "bone": bone, "iron": iron, "wood": wood, "gold": GOLD, "pale": PALE, "plume": plume}
    # The Captain's tricorne: a crown, a wide brim turned up on three sides, gold braid, a skull and a feather.
    p = [((3.6, 7, 3.6), (12.4, 11.6, 12.4), "black"), ((.4, 6.4, .8), (15.6, 7.4, 15.2), "black"), ((.2, 7, .4), (15.8, 11.4, 1.6), "black", turn(22.5, "x", (8, 7, 1))), ((.4, 11, .2), (15.6, 11.8, 1.4), "pale", turn(22.5, "x", (8, 7, 1)))]
    p += both(0, 7, 1.4, 1.2, 10.6, 15, "black", turn(22.5, "z", (.6, 7, 8))) if False else [((.1, 7, 1.6), (1.3, 10.6, 15), "black"), ((14.7, 7, 1.6), (15.9, 10.6, 15), "black"), ((0, 10.4, 1.8), (1.4, 11.2, 15), "pale"), ((14.6, 10.4, 1.8), (16, 11.2, 15), "pale")]
    p += [((3.4, 7.4, 3.4), (12.6, 8.6, 12.6), "red"), ((6.4, 7.8, .2), (9.6, 10.6, 1.2), "bone", turn(22.5, "x", (8, 7, 1))), ((7, 7.2, .3), (9, 8.2, 1.1), "bone", turn(22.5, "x", (8, 7, 1)))]
    p += [((13, 9, 7), (14, 16, 9.4), "red", turn(-22.5, "z", (13, 9, 8))), ((13.2, 14, 7.4), (14, 20, 11), "red", turn(-45, "x", (13.5, 15, 8)))]
    model("pirate_hat", t, p, ("pale",))
    on_head("pirate_hat", 6.6, .98)
    # A red cloth round the brow with its knot behind.
    q = [((3.7, 9.4, 3.7), (12.3, 12.3, 12.3), "red"), ((3.5, 9, 3.5), (12.5, 10.4, 12.5), "red"), ((7, 9, 12.2), (9, 10.6, 13.6), "red"), ((6, 5.6, 12.6), (7.6, 9.4, 13.4), "red", turn(-22.5, "z", (7, 9, 13))), ((8.4, 5, 12.6), (10, 9.4, 13.4), "red", turn(22.5, "z", (9, 9, 13)))]
    q += [((x, 9.9, 3.4), (x + 1, 10.9, 12.6), "bone") for x in (4.4, 7.5, 10.6)]
    model("pirate_bandana", t, q)
    on_head("pirate_bandana", 0, 1.56)  # A skull is 12.8 of these units wide.
    model("cannonball", t, [((4, 4, 4), (12, 12, 12), "iron"), ((5, 3.2, 5), (11, 12.8, 11), "iron"), ((3.2, 5, 5), (12.8, 11, 11), "iron"), ((5, 5, 3.2), (11, 11, 12.8), "iron")])
    a = [((7, 1, 7), (9, 14, 9), "iron"), ((3.4, 11, 7.2), (12.6, 12.6, 8.8), "wood"), ((6, 14, 7.2), (10, 15.2, 8.8), "iron"), ((6, 14.8, 7.2), (7.2, 17.4, 8.8), "iron"), ((8.8, 14.8, 7.2), (10, 17.4, 8.8), "iron"), ((6, 17, 7.2), (10, 18.2, 8.8), "iron")]
    a += [((4, -.4, 7.1), (12, 1.6, 8.9), "iron"), ((.4, .8, 7.1), (4.6, 2.8, 8.9), "iron", turn(-22.5, "z", (4, 1, 8))), ((11.4, .8, 7.1), (15.6, 2.8, 8.9), "iron", turn(22.5, "z", (12, 1, 8)))]
    a += [((-.8, 2.6, 6.6), (2, 6, 9.4), "iron"), ((14, 2.6, 6.6), (16.8, 6, 9.4), "iron"), ((-.4, 5.6, 7.2), (1, 7.6, 8.8), "iron"), ((15, 5.6, 7.2), (16.4, 7.6, 8.8), "iron")]
    model("pirate_anchor", t, a)
    links = []
    for i in range(6):
        y = i * 16 / 6
        flat = i % 2 == 0
        w = ((6.9, 7.6), (9.1, 8.4)) if flat else ((7.6, 6.9), (8.4, 9.1))
        links.append(((w[0][0], y - .2, w[0][1]), (w[1][0], y + 2.9, w[1][1]), "iron"))
    model("pirate_chain", t, links)
    # A sea chest: iron bands, a round lid a little open, gold looking out.
    c = [((1, 0, 3), (15, 7, 13), "wood"), ((.8, 0, 2.8), (2.6, 7.2, 13.2), "iron"), ((13.4, 0, 2.8), (15.2, 7.2, 13.2), "iron"), ((2, 6, 4), (14, 8, 12), "pale"), ((4, 7.4, 5), (7, 8.8, 8), "gold"), ((8.6, 7.2, 6), (11.6, 9.2, 9), "pale"), ((6, 7.6, 8.6), (8.6, 9, 11), "gold")]
    lid = turn(22.5, "x", (8, 7, 13))
    c += [((1, 7.4, 3), (15, 10.4, 13), "wood", lid), ((2, 10.2, 4), (14, 11.6, 12), "wood", lid), ((.8, 7.3, 2.8), (2.6, 11, 13.2), "iron", lid), ((13.4, 7.3, 2.8), (15.2, 11, 13.2), "iron", lid), ((7, 6.4, 2.4), (9, 9.4, 3.2), "gold", lid)]
    model("pirate_chest", t, c, ("pale",))
    model("treasure_x", t, [((-1, 7.6, 6.4), (17, 8.4, 9.6), "red", turn(45, "y")), ((-1, 7.62, 6.4), (17, 8.42, 9.6), "red", turn(-45, "y"))])


def circus():
    black, red = "lightborn:block/event_black", "lightborn:block/event_red"
    hat = {"black": black, "red": red, "gold": GOLD}
    model("top_hat", hat, [((2, 8, 2), (14, 9, 14), "black"), ((4, 9, 4), (12, 17, 12), "black"), ((3.8, 9, 3.8), (12.2, 11, 12.2), "red"), ((3.6, 16.6, 3.6), (12.4, 17.6, 12.4), "black"), ((7, 9.2, 3.5), (9, 10.8, 3.9), "gold")])
    on_head("top_hat", 6, 1)
    # His tailcoat, worn over a villager: the body from the hem up, and the sleeves on his folded arms.
    fold = turn(45, "x", (8, 17, 7))
    coat = [((3.1, 6.6, 4.1), (12.9, 20.3, 11.9), "red"), ((3.1, -.6, 10), (7.4, 8, 12.1), "red"), ((8.6, -.6, 10), (12.9, 8, 12.1), "red"), ((3, 5.6, 4), (13, 7, 12), "gold"),
            ((6.2, 7, 3.7), (9.8, 20.2, 4.5), "white"), ((5.2, 8, 3.5), (6.4, 20.3, 4.5), "black"), ((9.6, 8, 3.5), (10.8, 20.3, 4.5), "black"), ((6.4, 18.2, 3.2), (9.6, 19.8, 4.1), "gold"), ((7.4, 18.4, 2.9), (8.6, 19.6, 3.9), "black"),
            ((2.9, 19.6, 4.3), (13.1, 20.6, 11.7), "black")] + [((7.6, y, 3.4), (8.4, y + .8, 3.9), "gold") for y in (8, 10)]
    coat += [((-.5, 10.8, 4.5), (4.4, 19.5, 9.5), "red", fold), ((11.6, 10.8, 4.5), (16.5, 19.5, 9.5), "red", fold), ((3.9, 10.8, 4.5), (12.1, 15.5, 9.5), "red", fold), ((-.8, 10.4, 4.2), (4.6, 11.8, 9.8), "gold", fold), ((11.4, 10.4, 4.2), (16.8, 11.8, 9.8), "gold", fold)]
    model("ringmaster_coat", {**hat, "white": "lightborn:block/event_bone"}, coat)
    colours = {"red": ((190, 24, 40), (232, 52, 62), (255, 120, 120)), "blue": ((28, 84, 200), (54, 132, 240), (140, 200, 255)), "gold": ((214, 150, 20), (250, 200, 50), (255, 236, 140)), "green": ((30, 140, 60), (60, 190, 90), (150, 240, 160))}
    for i, (name, tones) in enumerate(colours.items()):
        skin = paint(f"balloon_{name}", art.flat(5, .6, .4, *tones))
        t = {"skin": skin, "string": "lightborn:block/event_bone", "shine": "lightborn:block/relic_edge"}
        model(f"balloon_{i}", t, [((3.4, 6, 3.4), (12.6, 17, 12.6), "skin"), ((4.6, 4.8, 4.6), (11.4, 18.2, 11.4), "skin"), ((2.6, 7.6, 5), (13.4, 15.4, 11), "skin"), ((5, 7.6, 2.6), (11, 15.4, 13.4), "skin"), ((6.4, 3.4, 6.4), (9.6, 5, 9.6), "skin"), ((7, 2.4, 7), (9, 3.6, 9), "skin"),
                                  ((7.75, -8, 7.75), (8.25, 2.6, 8.25), "string"), ((4, 13, 2.5), (6, 15, 3.3), "shine")])
    fire = paint("event_fire", art.flame((255, 90, 20), (255, 170, 50), (255, 240, 170)))
    t = {"red": red, "gold": GOLD, "fire": fire, "white": "lightborn:block/event_bone"}
    ring = []
    for i, a in enumerate((0, 45, -45)):
        spin = (turn(a, "z"),) if a else ()
        ring += [((4.8, 15.2, 7.1), (11.2, 16.8, 8.9), "red" if i else "white", *spin), ((4.8, -.8, 7.1), (11.2, .8, 8.9), "red" if i else "white", *spin)]
    ring += [((15.2, 4.8, 7.1), (16.8, 11.2, 8.9), "white"), ((-.8, 4.8, 7.1), (.8, 11.2, 8.9), "white")]
    for a in (0, 45, -45):
        spin = (turn(a, "z"),) if a else ()
        ring += [((6.4, 16.6, 7.5), (9.6, 18.4, 8.5), "fire", *spin), ((6.4, -2.4, 7.5), (9.6, -.6, 8.5), "fire", *spin)]
    ring += [((16.6, 6.4, 7.5), (18.4, 9.6, 8.5), "fire"), ((-2.4, 6.4, 7.5), (-.6, 9.6, 8.5), "fire")]
    model("circus_hoop", t, ring, ("fire",))
    # A fat red barrel with golden bands, a star on it and wheels.
    c = [((4.6, 4.6, -4), (11.4, 11.4, 15), "red"), ((5.4, 3.9, -4), (10.6, 12.1, 15), "red"), ((3.9, 5.4, -4), (12.1, 10.6, 15), "red"), ((3.7, 3.7, -5.4), (12.3, 12.3, -3.4), "gold"), ((3.8, 3.8, 5), (12.2, 12.2, 6.6), "gold"), ((3.8, 3.8, 13.6), (12.2, 12.2, 15.4), "gold"), ((6.4, 6.4, 15), (9.6, 9.6, 17.4), "gold"), ((5.2, 5.2, -5.6), (10.8, 10.8, -5.2), "black")]
    c += both(1.6, 1.6, 6, 3.4, 10.4, 14.8, "white") + both(1.4, 4.2, 8.6, 3.6, 7.8, 12.2, "gold")
    model("circus_cannon", {**t, "black": black}, c)


def prizes():
    deep = "lightborn:block/pegasus_cloth"
    t = {"gold": GOLD, "pale": PALE, "deep": DEEP, "blue": deep, "red": "lightborn:block/event_red", "bone": "lightborn:block/event_bone"}
    p = [((2.4, 2.4, 7), (13.6, 13.6, 9), "gold"), ((1.4, 4.4, 7), (14.6, 11.6, 9), "gold"), ((4.4, 1.4, 7), (11.6, 14.6, 9), "gold"), ((3.4, 3.4, 6.6), (12.6, 12.6, 9.4), "blue"), ((2.6, 5, 6.6), (13.4, 11, 9.4), "blue"), ((5, 2.6, 6.6), (11, 13.4, 9.4), "blue"),
         ((7.2, 8, 6.2), (8.8, 13, 6.8), "red", turn(-45, "z")), ((7.2, 3, 6.2), (8.8, 8, 6.8), "bone", turn(-45, "z")), ((7.2, 7.2, 5.9), (8.8, 8.8, 6.7), "pale"), ((6.8, 14.4, 7.2), (9.2, 16, 8.8), "deep"), ((6.2, 15.6, 7.4), (9.8, 17.6, 8.6), "gold")]
    p += [((7.6, 11.6, 6.45), (8.4, 13, 6.65), "pale"), ((7.6, 3, 6.45), (8.4, 4.4, 6.65), "pale"), ((3, 7.6, 6.45), (4.4, 8.4, 6.65), "pale"), ((11.6, 7.6, 6.45), (13, 8.4, 6.65), "pale")]
    model("grimtide_compass", t, p, ("pale",))
    held("grimtide_compass", ((0, 180, 0), (0, -.4, 0), .86), ((0, 0, 0), (0, 3, 0), .5), ((20, 180, 0), (0, 3, 0), .5), ((60, 0, 0), (0, 3, 1), .5))
    w = [((3, 6, 6.4), (10, 10.6, 9.6), "gold"), ((2, 5, 6), (6.6, 11, 10), "gold"), ((2.6, 4.4, 6.4), (6, 11.6, 9.6), "gold"), ((9.6, 7.4, 6.8), (15, 10.2, 9.2), "pale"), ((7, 10.2, 7), (8.8, 11, 9), "deep"), ((.6, 7, 7.4), (2.2, 9, 8.6), "deep"), ((-1.2, 5.6, 7.6), (.8, 10.4, 8.4), "red"), ((-2.4, 1, 7.6), (-.6, 6, 8.4), "red", turn(-22.5, "z", (-1, 6, 8)))]
    model("ringmaster_whistle", t, w, ("pale",))
    held("ringmaster_whistle", ((0, 0, 25), (.6, 0, 0), .84), ((0, 0, 0), (0, 3, 0), .5), ((0, -90, 10), (0, 3, 0), .45), ((60, 0, 0), (0, 3, 1), .5))


TOMES = ("broadside", "jolly_roger", "balloon_bouquet", "ring_of_fire", "jugglers_knives", "vanishing_act")


def spells():
    ghost = paint("event_ghost", art.flat(5, .55, .5, (42, 104, 108), (86, 178, 172), (170, 240, 226)))
    pale = paint("event_ghost_pale", art.flat(4, .6, .4, (120, 214, 202), (182, 246, 234), (232, 255, 250)))
    dark = paint("event_ghost_dark", art.flat(4, .4, .5, (18, 44, 54), (30, 70, 80), (48, 104, 112)))
    t = {"ghost": ghost, "pale": pale, "dark": dark, "black": "lightborn:block/event_black"}
    # A ship's gun on its little carriage, mouth to the north.
    c = [((5.2, 6, -8), (10.8, 11.6, 12), "ghost"), ((5.8, 5.4, -8), (10.2, 12.2, 12), "ghost"), ((4.6, 6.6, -8), (11.4, 11, 12), "ghost"), ((4.4, 5.2, -9.6), (11.6, 12.4, -7.4), "pale"), ((6, 6.8, -10), (10, 10.8, -9.4), "black"), ((4.4, 5.2, 0), (11.6, 12.4, 1.6), "pale"), ((4.4, 5.2, 9), (11.6, 12.4, 11), "pale"), ((7, 7.8, 12), (9, 9.8, 14.6), "pale"),
         ((3, 2.4, -1), (4.6, 7, 12), "dark"), ((11.4, 2.4, -1), (13, 7, 12), "dark"), ((3, 2.4, 2), (13, 4, 9), "dark")]
    c += both(1.8, .4, 0, 3.2, 4.4, 4, "dark") + both(1.8, .4, 7.6, 3.2, 4.4, 11.6, "dark")
    model("ghost_cannon", t, c, ("pale",))
    skull = [((3.6, 5.4, 3), (12.4, 13.4, 12), "pale"), ((4.4, 4, 3.4), (11.6, 14, 11), "pale"), ((5, 1.6, 3.4), (11, 4.4, 8), "ghost"), ((4.6, 7.4, 2.6), (7, 10, 3.4), "black"), ((9, 7.4, 2.6), (11.4, 10, 3.4), "black"), ((7.4, 5.6, 2.6), (8.6, 7, 3.4), "black"),
             ((5.4, 7, 12), (10.6, 12, 18), "ghost"), ((6.4, 8, 18), (9.6, 11, 24), "ghost")] + [((x, 3.6, 2.9), (x + .9, 5, 3.6), "black") for x in (5.6, 7.55, 9.5)]
    model("ghost_skull", t, skull, ("pale", "ghost"))
    black, bone, red, wood = (f"lightborn:block/event_{n}" for n in ("black", "bone", "red", "wood"))
    t = {"wood": wood, "gold": GOLD, "black": black, "bone": bone, "red": red}
    model("roger_pole", t, [((7.4, -8, 7.4), (8.6, 24, 8.6), "wood"), ((7, 24, 7), (9, 26, 9), "gold"), ((7, 20.6, 7), (9, 21.4, 9), "gold"), ((7, 9.6, 7), (9, 10.4, 9), "gold")])
    # The cloth in two lengths, each swinging on its near end (its south); the skull lies on the first, both sides.
    near = [((7.5, 2, 0), (8.5, 14.6, 16), "black"), ((7.4, 14, 0), (8.6, 15, 16), "red"), ((7.4, 1.6, 0), (8.6, 2.6, 16), "red")]
    for x0, x1 in ((7.1, 7.5), (8.5, 8.9)):
        near += [((x0, 6.6, 3.4), (x1, 12.4, 10.6), "bone"), ((x0, 4.8, 4.8), (x1, 6.8, 9.2), "bone")]
        near += [((x0 - .15 if x0 < 8 else x0, a, b), (x1 if x0 < 8 else x1 + .15, a + 1.9, b + 1.8), "black") for a, b in ((8.2, 4.4), (8.2, 7.8))]
        near += [((x0, 3, 1.4), (x1, 4, 12.6), "bone", turn(22.5, "x", (8, 3.5, 7))), ((x0, 3, 1.4), (x1, 4, 12.6), "bone", turn(-22.5, "x", (8, 3.5, 7)))]
    model("roger_cloth", t, near)
    model("roger_tail", t, [((7.5, 2.6, 4), (8.5, 14, 16), "black"), ((7.5, 8.6, -2), (8.5, 14, 4), "black"), ((7.5, 2.6, -1), (8.5, 6.4, 4), "black"), ((7.4, 13.4, -2), (8.6, 14.4, 16), "red"), ((7.4, 2.2, -1), (8.6, 3.2, 16), "red")])
    # A lion of flame in mid leap, its head to the north.
    hide = paint("lion_hide", art.flame((236, 110, 20), (255, 166, 48), (255, 214, 110)))
    mane = paint("lion_mane", art.flame((180, 30, 12), (240, 76, 20), (255, 150, 40)))
    t = {"hide": hide, "mane": mane, "hot": "lightborn:block/event_fire", "black": black}
    lion = [((5, 6, 2), (11, 11.4, 16), "hide"), ((4.6, 6.4, 2), (11.4, 11.8, 7), "hide"), ((5.4, 8, -6), (10.6, 13, -1), "hide"), ((6.2, 8, -8.6), (9.8, 10.6, -5.8), "hot"), ((7.2, 10, -8.9), (8.8, 10.9, -8), "black"), ((6, 11, -6.3), (7, 12, -5.9), "black"), ((9, 11, -6.3), (10, 12, -5.9), "black"),
            ((6.6, 6.8, -7.8), (9.4, 7.8, -4), "hide"), ((3, 5.4, -3.4), (13, 15.4, 0), "mane"), ((3.6, 4.6, -1), (12.4, 16.2, 3), "mane"), ((2.2, 6.6, -2.4), (13.8, 13.8, 1.4), "mane"), ((5, 14.6, -2), (11, 17, 1), "hot"), ((4.6, 12.6, -4), (6, 14.4, -2.6), "hide"), ((10, 12.6, -4), (11.4, 14.4, -2.6), "hide"), ((6.6, 11.4, 3), (9.4, 13, 14), "mane")]
    fore, hind = turn(-45, "x", (8, 7, 3)), turn(45, "x", (8, 8, 15))
    lion += [((4.8, -1, 1.4), (7, 7.4, 4), "hide", fore), ((9, -1, 1.4), (11.2, 7.4, 4), "hide", fore), ((4.6, -2.4, 1), (7.2, -.4, 4), "hot", fore), ((8.8, -2.4, 1), (11.4, -.4, 4), "hot", fore)]
    lion += [((4.8, -.4, 13.4), (7, 9, 16.4), "hide", hind), ((9, -.4, 13.4), (11.2, 9, 16.4), "hide", hind), ((4.6, -2, 13), (7.2, 0, 16.4), "hot", hind), ((8.8, -2, 13), (11.4, 0, 16.4), "hot", hind)]
    lion += [((7.3, 9.6, 15), (8.7, 11, 24), "hide", turn(-22.5, "x", (8, 10, 15))), ((6.6, 8.8, 23), (9.4, 11.8, 27), "mane", turn(-22.5, "x", (8, 10, 15)))]
    model("fire_lion", t, lion, ("hide", "mane", "hot"))
    steel = paint("knife_steel", art.flat(4, .6, .4, (150, 160, 180), (204, 212, 226), (250, 252, 255)))
    t = {"steel": steel, "gold": GOLD, "red": red}
    model("juggler_knife", t, [((7.3, 6.4, -8), (8.7, 9.6, 5), "steel"), ((7.4, 7, -10.4), (8.6, 9, -8), "steel"), ((7.5, 7.5, -12), (8.5, 8.5, -10.4), "steel"), ((6.6, 5, 5), (9.4, 11, 6.6), "gold"), ((7.1, 7, 6.6), (8.9, 9, 12.4), "red"), ((6.8, 6.7, 12.4), (9.2, 9.3, 14.4), "gold")])
    velvet = paint("stage_velvet", art.flat(3, .5, .7, (92, 8, 20), (158, 18, 34), (214, 44, 56)))
    t = {"velvet": velvet, "gold": GOLD, "deep": red}
    folds = [((i * 2, 0, 7.2 if i % 2 else 7.8), (i * 2 + 2, 16, 8.6 if i % 2 else 9.2), "velvet") for i in range(8)]
    model("stage_curtain", t, folds + [((0, 0, 6.9), (16, .7, 9.4), "gold"), ((0, 15.3, 6.9), (16, 16, 9.4), "gold")])
    # A flat painted magician on a stick, as tall as a man at 1.9.
    card = paint("card_board", art.flat(6, .5, .4, (150, 108, 66), (190, 144, 94), (214, 172, 122)))
    t = {"card": card, "black": black, "red": red, "bone": bone, "gold": GOLD}
    m = [((4, 0, 7.6), (12, 10, 8.4), "card"), ((4.6, .4, 7.3), (7.6, 4.6, 7.7), "black"), ((8.4, .4, 7.3), (11.4, 4.6, 7.7), "black"), ((4.4, 4.6, 7.2), (11.6, 9.8, 7.7), "red"), ((7.2, 4.8, 7.1), (8.8, 9.8, 7.5), "bone"), ((5.4, 10, 7.6), (10.6, 14, 8.4), "card"), ((5.6, 10, 7.2), (10.4, 13, 7.7), "bone"),
         ((6.2, 11.4, 7.1), (7, 12.2, 7.4), "black"), ((9, 11.4, 7.1), (9.8, 12.2, 7.4), "black"), ((6.4, 10.4, 7.1), (9.6, 10.9, 7.4), "black"), ((4.4, 12.8, 7.1), (11.6, 13.6, 8.5), "black"), ((5.6, 13.6, 7.1), (10.4, 17, 8.5), "black"), ((5.5, 13.6, 7), (10.5, 14.4, 7.4), "gold"),
         ((1.4, 7, 7.6), (4.4, 9, 8.4), "red"), ((11.6, 7, 7.6), (14.6, 9, 8.4), "red"), ((.4, 7, 7.4), (1.6, 9, 8.4), "bone"), ((14.4, 7, 7.4), (15.6, 9, 8.4), "bone"), ((14.6, 9, 7.6), (15.4, 14, 8.2), "black"), ((14.6, 13.4, 7.5), (15.4, 14.6, 8.3), "bone"), ((3, -.4, 6), (13, .4, 10), "card")]
    model("card_magician", t, m)
    rel.mx.NEW_TOMES = TOMES
    rel.mx.make_tomes()


if __name__ == "__main__":
    pirates()
    circus()
    prizes()
    spells()
