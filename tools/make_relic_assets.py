"""Item art for the relics of the old places: the Feather of Daedalus, the Golden Goose, Excalibur and the light it throws,
the Lamp of Wonders, the Eye of the Sphinx; and the giant asleep in his bed. Run: py -3 -I tools/make_relic_assets.py
"""

import json
import sys
from pathlib import Path

sys.path.insert(0, str(Path(__file__).resolve().parent))
import make_expansion_models as mx  # noqa: E402
import make_myth_art as art  # noqa: E402
import make_myth_assets as my  # noqa: E402

mt = mx.mt
turn, both, model, paint = my.turn, my.both, my.model, my.paint

GOLD = ((132, 84, 20), (196, 140, 40), (240, 194, 82), (255, 238, 160))


def held(name, gui, ground, first, third):
    """How it lies in a slot, on the ground and in the hand: (rotation, translation, scale) each."""
    path = mt.ASSETS / f"models/item/{name}.json"
    data = json.loads(path.read_text(encoding="utf-8"))

    def pose(rot, move, size):
        return {"rotation": list(rot), "translation": list(move), "scale": [size] * 3}

    data["display"] = {"gui": pose(*gui), "ground": pose(*ground), "fixed": pose((0, 180, 0), (0, 0, 0), .7), "head": pose((0, 0, 0), (0, 8, 0), .8),
                       "firstperson_righthand": pose(*first), "firstperson_lefthand": pose(*first), "thirdperson_righthand": pose(*third), "thirdperson_lefthand": pose(*third)}
    mt.write_json(f"models/item/{name}.json", data)


def feather():
    """One great wing feather: a golden quill, white vanes in steps that lean back, their tips dipped in gold."""
    vane = paint("relic_vane", art.flat(3, .55, .5, (176, 190, 214), (222, 230, 244), (246, 250, 255), (255, 255, 255)))
    tip = paint("relic_tip", art.flat(3, .55, .5, *GOLD))
    t = {"vane": vane, "tip": tip}
    pieces = [((7.55, -7, 7.55), (8.45, 21, 8.45), "tip")]
    # Widths of the vanes from the bottom up; the front edge is the narrow one, as on a bird's wing.
    rows = [(-1.5, 2.4, 1.6), (1, 3.6, 2.2), (3.5, 4.4, 2.6), (6, 5, 2.8), (8.5, 5.2, 2.8), (11, 5, 2.6), (13.5, 4.3, 2.3), (16, 3.3, 1.9), (18.5, 2, 1.3)]
    for i, (y, back, front) in enumerate(rows):
        lean = turn(22.5, "z", (8, y, 8))
        top = "tip" if i >= 7 else "vane"
        pieces += [((8.3, y, 7.8), (8.3 + back, y + 2.7, 8.2), top, lean), ((8.3 + back, y + .4, 7.82), (8.9 + back, y + 2.3, 8.18), "tip", lean),
                   ((7.7 - front, y + .2, 7.8), (7.7, y + 2.6, 8.2), top, turn(-22.5, "z", (8, y, 8)))]
    model("daedalus_feather", t, pieces, ("tip",))
    held("daedalus_feather", ((0, 0, -35), (0, -1.2, 0), .62), ((0, 0, 0), (0, 4, 0), .5), ((0, 80, 20), (1, 2.5, 0), .6), ((0, 90, 10), (0, 5, 1), .8))


def goose():
    """A plump goose, all of gold: a round body, folded wings, a neck like a question mark, an orange bill and feet."""
    gold = paint("relic_gold", art.flat(4, .55, .55, *GOLD))
    deep = paint("relic_gold_deep", art.flat(4, .5, .5, (104, 62, 14), (160, 106, 28), (206, 152, 50), (236, 192, 92)))
    pale = paint("relic_gold_pale", art.flat(4, .6, .5, (206, 156, 58), (246, 210, 110), (255, 240, 176), (255, 252, 222)))
    bill = paint("relic_bill", art.flat(4, .5, .4, (176, 74, 16), (226, 112, 26), (250, 150, 48)))
    eye = paint("relic_eye", art.flat(2, .5, .2, (16, 12, 20), (30, 22, 36)))
    t = {"gold": gold, "deep": deep, "pale": pale, "bill": bill, "eye": eye}
    p = [((4.5, 2.5, 3), (11.5, 8.5, 13), "gold"), ((5.2, 1.8, 4), (10.8, 9.2, 12), "gold"), ((4, 3.4, 4.4), (12, 7.6, 11.6), "gold"), ((5, 2, 2), (11, 6.5, 4), "pale"),
         ((6, 6, 12.6), (10, 9.4, 15), "deep", turn(-22.5, "x", (8, 7, 13))), ((6.6, 7.6, 14.4), (9.4, 9.8, 16.2), "pale", turn(-22.5, "x", (8, 7, 13)))]
    p += both(3.2, 4, 4.6, 4.2, 8.2, 11, "deep") + both(2.9, 5, 6, 3.6, 8.6, 13, "pale", turn(-22.5, "x", (8, 7, 9)))
    p += [((6.4, 7, 2), (9.6, 10, 5), "gold"), ((6.6, 9, 1), (9.4, 13, 3.8), "gold"), ((6.7, 12, 1.2), (9.3, 15, 3.8), "pale"), ((6, 14, .2), (10, 17.6, 4.4), "gold"), ((6.4, 17.4, .8), (9.6, 18.2, 3.8), "pale"),
          ((6.9, 14.6, -2.6), (9.1, 16, .4), "bill"), ((7.1, 14.2, -2), (8.9, 14.8, .4), "bill")]
    p += both(5.7, 15.8, 1.2, 6.2, 16.9, 2.3, "eye")
    p += both(5.4, 0, 6.6, 6.4, 2.4, 7.6, "bill") + both(4.8, -.4, 4.8, 7, .3, 7.8, "bill")
    # A little crown, for she is nobody's dinner.
    p += [((6.6, 18, 1), (9.4, 18.9, 3.6), "pale")] + [((x, 18.8, z), (x + .7, 19.9, z + .7), "pale") for x in (6.6, 8.7) for z in (1, 2.9)]
    model("golden_goose", t, p, ("pale",))
    held("golden_goose", ((20, 145, 0), (0, -.6, 0), .72), ((0, 0, 0), (0, 3, 0), .5), ((0, 160, 0), (0, 3, 0), .5), ((60, 180, 0), (0, 3, 1), .6))


def excalibur():
    """A long bright blade with a fuller of light, wings of gold for a guard, a blue grip and a sun in the pommel."""
    steel = paint("relic_steel", art.flat(4, .55, .45, (150, 170, 200), (200, 216, 238), (232, 242, 255), (255, 255, 255)))
    edge = paint("relic_edge", art.flat(4, .6, .4, (200, 216, 236), (238, 246, 255), (255, 255, 255)))
    light = paint("relic_light", art.flame((255, 214, 120), (255, 240, 190), (255, 255, 255)))
    gold = "lightborn:block/relic_gold"
    blue = paint("relic_grip", art.flat(3, .5, .5, (18, 36, 96), (34, 66, 156), (66, 108, 214)))
    t = {"steel": steel, "edge": edge, "light": light, "gold": gold, "blue": blue}
    p = [((6.7, 3, 7.4), (9.3, 26, 8.6), "steel"), ((6.2, 3, 7.7), (9.8, 25, 8.3), "edge"), ((7.6, 3.4, 7.2), (8.4, 23, 8.8), "light"),
         ((7, 25.6, 7.5), (9, 28, 8.5), "steel"), ((7.4, 27.8, 7.6), (8.6, 30, 8.4), "edge"),
         ((5, .8, 6.8), (11, 3, 9.2), "gold"), ((7.2, -5.6, 7.2), (8.8, .8, 8.8), "blue"), ((6.8, -7.8, 6.8), (9.2, -5.4, 9.2), "gold"), ((7.2, -7.4, 6.4), (8.8, -5.8, 9.6), "light"), ((7.3, 1.2, 6.4), (8.7, 2.6, 9.6), "light")]
    for y in (-4.4, -2.8, -1.2):
        p.append(((7, y, 7), (9, y + .5, 9), "gold"))
    # The guard: two wings that sweep up toward the point.
    for i, (x, y) in enumerate(((3.4, 1.4), (2, 2.2), (.8, 3.4), (0, 5))):
        p += both(x, y, 7.2 + i * .1, x + 2, y + 1.9, 8.8 - i * .1, "gold")
    model("excalibur", t, p, ("light",))
    held("excalibur", ((0, 0, -45), (-1.6, -1.6, 0), .56), ((0, 0, 0), (0, 4, 0), .5), ((0, -90, 25), (1.1, 4.6, .4), .62), ((0, -90, 55), (0, 6.6, .6), .78))


def wave():
    """The crescent, lying flat: thin plates bent into a bow, brightest along the front."""
    core = paint("relic_wave", art.flame((255, 222, 130), (255, 244, 200), (255, 255, 255)), alpha=235)
    trail = paint("relic_wave_trail", art.flame((250, 196, 90), (255, 224, 150), (255, 246, 214)), alpha=120)
    t = {"core": core, "trail": trail}
    p = []
    n = 15
    for i in range(n):
        x = -8 + i * 32 / n
        mid = (x + 16 / n - 8) / 16
        z = 14 - 15 * mid * mid
        w = 1.1 + 2.4 * (1 - mid * mid)
        p += [((x, 7.7, z - w), (x + 32 / n + .05, 8.3, z), "core"), ((x, 7.85, z - w * 2.6), (x + 32 / n + .05, 8.15, z - w), "trail")]
    model("excalibur_wave", t, p, ("core", "trail"))


def blossom():
    """The flower of healing a Nature upgrade leaves where a monster fell: five open petals round a heart of light."""
    petal = paint("relic_petal", art.flat(3, .55, .5, (196, 70, 126), (236, 124, 172), (252, 180, 212), (255, 226, 240)))
    inner = paint("relic_petal_inner", art.flat(3, .6, .4, (236, 150, 190), (255, 208, 228), (255, 240, 248)))
    heart = paint("relic_blossom_light", art.flame((255, 196, 80), (255, 232, 150), (255, 255, 230)))
    green = paint("relic_stem", art.flat(3, .5, .5, (28, 84, 34), (54, 132, 52), (104, 182, 78)))
    t = {"petal": petal, "inner": inner, "heart": heart, "green": green}
    p = [((7.4, -1, 7.4), (8.6, 6, 8.6), "green"), ((3.4, 1.2, 7), (7.4, 1.8, 9), "green", turn(22.5, "z", (7.4, 1.4, 8))), ((8.6, 2.4, 7), (12.6, 3, 9), "green", turn(-22.5, "z", (8.6, 2.6, 8))),
         ((6.2, 6, 6.2), (9.8, 8.4, 9.8), "heart"), ((6.8, 8.2, 6.8), (9.2, 9.4, 9.2), "heart")]
    # Outer petals lie open to the four sides, inner ones stand steeper between them, turned an eighth.
    for lo, hi, ax, sg, at in (((9, 6, 5.6), (15, 6.8, 10.4), "z", 1, (9, 6.4, 8)), ((1, 6, 5.6), (7, 6.8, 10.4), "z", -1, (7, 6.4, 8)),
                               ((5.6, 6, 9), (10.4, 6.8, 15), "x", -1, (8, 6.4, 9)), ((5.6, 6, 1), (10.4, 6.8, 7), "x", 1, (8, 6.4, 7))):
        p.append((lo, hi, "petal", turn(22.5 * sg, ax, at)))
    for lo, hi, ax, sg, at in (((9.4, 6.6, 6.2), (13, 7.3, 9.8), "z", 1, (9.4, 7, 8)), ((3, 6.6, 6.2), (6.6, 7.3, 9.8), "z", -1, (6.6, 7, 8)),
                               ((6.2, 6.6, 9.4), (9.8, 7.3, 13), "x", -1, (8, 7, 9.4)), ((6.2, 6.6, 3), (9.8, 7.3, 6.6), "x", 1, (8, 7, 6.6))):
        p.append((lo, hi, "inner", turn(45 * sg, ax, at)))
    model("blossom_heart", t, p, ("heart",))


def quilt(t, u):
    """Patchwork: squares of four cloths with a pale seam between them."""
    t.base(4, .5, .35, .1).paint((92, 40, 44), (142, 62, 60), (178, 92, 78))
    cell = (t.x // 8 + 2 * (t.y // 8)) % 4
    for i, stops in enumerate((((38, 62, 110), (62, 96, 156), (96, 136, 196)), ((150, 108, 34), (204, 156, 58), (236, 198, 104)), ((44, 88, 56), (72, 130, 80), (112, 170, 112)))):
        t.mask(cell == i + 1, *stops)
    return t.mask((t.x % 8 == 0) | (t.y % 8 == 0), (196, 182, 156), (224, 212, 188), (240, 232, 214))


def sleeping_giant():
    """The giant in his bed, on his back: a nightcap, a nose like a boulder, and a quilt up to his chin."""
    skin = paint("giant_skin", art.flat(4, .5, .45, (104, 112, 112), (140, 148, 146), (170, 178, 174)))
    dark = paint("giant_dark", art.flat(3, .5, .4, (34, 36, 40), (56, 58, 64), (76, 80, 86)))
    cloth = paint("giant_quilt", quilt)
    sheet = paint("giant_sheet", art.flat(5, .6, .35, (198, 200, 206), (226, 228, 232), (246, 247, 250)))
    cap = paint("giant_cap", art.flat(4, .5, .45, (112, 22, 26), (166, 38, 40), (206, 70, 62)))
    t = {"skin": skin, "dark": dark, "cloth": cloth, "sheet": sheet, "cap": cap}
    p = [((4, 2, -13), (12, 10, -3), "skin"), ((6.9, 9, -7.6), (9.1, 13, -4.6), "skin"), ((5.4, 9.9, -9.4), (10.6, 10.7, -8.4), "dark"),
         ((4.9, 9.8, -8), (6.7, 10.3, -7.5), "dark"), ((9.3, 9.8, -8), (11.1, 10.3, -7.5), "dark"), ((6.4, 9.8, -4.4), (9.6, 10.3, -3.8), "dark"),
         ((2.8, 3.6, -9), (4.1, 7.6, -6.6), "skin"), ((11.9, 3.6, -9), (13.2, 7.6, -6.6), "skin"),
         ((3.5, 1.6, -14.4), (12.5, 10.5, -10.6), "cap"), ((4.6, 2.6, -16), (11.4, 9.4, -14), "cap"), ((10.6, 5, -15.8), (15, 8.4, -13), "cap"), ((14.4, 3, -15.6), (17.4, 6.6, -12.8), "cap"), ((16, 1, -15.4), (18.6, 3.6, -12.8), "sheet"),
         ((3.2, 1.4, -11.4), (12.8, 10.8, -10), "sheet"),
         ((-3.4, 0, -2.6), (19.4, 5, 30), "cloth"), ((-1.8, 5, -2.2), (17.8, 7.4, 28), "cloth"), ((1, 7.4, -1.8), (15, 9.4, 19), "cloth"), ((3.4, 9.4, 0), (12.6, 10.6, 13), "cloth"),
         ((2.6, 7, 21), (7, 12.4, 26), "cloth"), ((9, 7, 21), (13.4, 12.4, 26), "cloth"), ((-3.7, .2, -3.4), (19.7, 7.8, 0), "sheet"), ((.6, 7.6, -3.2), (15.4, 10, .2), "sheet"),
         ((-2.8, 7, 2), (2.4, 10.6, 12), "dark", turn(-22.5, "y", (0, 8, 4))), ((13.6, 7, 2), (18.8, 10.6, 12), "dark", turn(22.5, "y", (16, 8, 4))),
         ((2, 9.6, 9.6), (6.6, 12, 14), "skin"), ((9.4, 9.6, 9.6), (14, 12, 14), "skin")]
    model("sleeping_giant", t, p)


def lamp():
    """The lamp: a low round belly of gold, a long spout with a blue flame, a looped handle, a lid with a gem."""
    gold = "lightborn:block/relic_gold"
    deep = "lightborn:block/relic_gold_deep"
    pale = "lightborn:block/relic_gold_pale"
    gem = paint("relic_gem", art.flame((40, 96, 220), (90, 170, 255), (200, 236, 255)))
    t = {"gold": gold, "deep": deep, "pale": pale, "gem": gem}
    p = [((5.4, 0, 5.4), (10.6, 1, 10.6), "deep"), ((6.6, 1, 6.6), (9.4, 2.4, 9.4), "gold"), ((4, 2.4, 4.6), (12, 6.6, 11.4), "gold"), ((4.8, 2.4, 3.8), (11.2, 6.6, 12.2), "gold"), ((3.2, 3.3, 5.2), (12.8, 5.7, 10.8), "pale"),
         ((5.4, 6.6, 5.6), (10.6, 7.6, 10.4), "deep"), ((6.4, 7.6, 6.4), (9.6, 8.6, 9.6), "gold"), ((7.3, 8.6, 7.3), (8.7, 10.2, 8.7), "gem"),
         # The spout reaches out and up to the left.
         ((0, 4, 6.8), (4.4, 6.2, 9.2), "gold", turn(-22.5, "z", (4, 5, 8))), ((-3.6, 6.2, 7), (.8, 8, 9), "gold", turn(-22.5, "z", (0, 7, 8))), ((-5, 8, 6.7), (-2.4, 9.4, 9.3), "pale"), ((-4.4, 9.4, 7.3), (-3, 12.2, 8.7), "gem"),
         # The handle, a loop on the right.
         ((12.2, 5.4, 7.3), (15.6, 6.6, 8.7), "deep"), ((15, 6, 7.3), (16.2, 10, 8.7), "deep"), ((12, 9.4, 7.3), (15.8, 10.6, 8.7), "deep"), ((11.4, 7.4, 7.3), (12.6, 10.2, 8.7), "deep")]
    for i, (x, z) in enumerate(((5.2, 3.6), (8, 3.6), (10.8, 3.6))):
        p += [((x - .6, 3.9, z), (x + .6, 5.1, 12.4), "gem")]
    model("wonder_lamp", t, p, ("gem",))
    held("wonder_lamp", ((18, 25, 0), (0, .6, 0), .74), ((0, 0, 0), (0, 2.5, 0), .5), ((0, 100, 0), (0, 3, 0), .5), ((60, 90, 0), (0, 3, 1), .55))


def eye():
    """The Eye: a painted eye cut from gold and lapis, its iris alight, with the long mark below it."""
    gold = "lightborn:block/relic_gold"
    blue = paint("relic_lapis", art.flat(3, .5, .45, (16, 40, 120), (32, 72, 178), (70, 124, 230)))
    white = "lightborn:block/relic_edge"
    iris = paint("relic_iris", art.flame((240, 140, 30), (255, 206, 90), (255, 246, 200)))
    dark = "lightborn:block/relic_eye"
    t = {"gold": gold, "blue": blue, "white": white, "iris": iris, "dark": dark}
    p = [((1, 7, 7), (15, 12, 9), "gold"), ((2.6, 5.8, 7), (13.4, 13.2, 9), "gold"), ((-.6, 8.4, 7.1), (1, 10.6, 8.9), "gold"), ((15, 8.4, 7.1), (17.4, 10, 8.9), "gold"),
         ((2.4, 7.6, 6.7), (13.6, 11.4, 9.3), "white"), ((4, 6.8, 6.7), (12, 12.2, 9.3), "white"), ((5.4, 7, 6.4), (10.6, 12, 9.6), "iris"), ((6, 6.6, 6.45), (10, 12.4, 9.55), "iris"), ((7, 8, 6.1), (9, 11, 9.9), "dark"),
         ((1.4, 14, 7), (14.6, 15.6, 9), "blue"), ((0, 13, 7), (2.4, 14.6, 9), "blue"), ((13.6, 13.4, 7), (17, 14.8, 9), "blue"),
         ((4.6, 1.4, 7), (6.4, 6, 9), "blue"), ((3.4, .4, 7), (5.6, 2, 9), "blue"), ((9.4, 4, 7), (11.2, 6.2, 9), "blue"), ((10.8, 2.4, 7), (12.8, 4.6, 9), "blue"), ((12.4, 1, 7), (15.4, 2.8, 9), "blue"), ((14.6, 2.4, 7), (16.2, 4.6, 9), "blue")]
    model("sphinx_eye", t, p, ("iris",))
    held("sphinx_eye", ((0, 0, 0), (0, 0, 0), .86), ((0, 0, 0), (0, 3, 0), .5), ((0, -90, 10), (0, 3, 0), .5), ((60, 0, 0), (0, 3, 1), .55))


def main():
    for make in (feather, goose, excalibur, wave, blossom, sleeping_giant, lamp, eye):
        make()


if __name__ == "__main__":
    main()
