"""Item art for the spells reworked on 2026-12-22: Runic Orbit's rune stones, Fright's ghost face, the Storm Pylons and
their fence, and the tomes of the two that changed their name and shape. Run: py -3 -I tools/make_rework_assets.py
"""

import sys
from pathlib import Path

sys.path.insert(0, str(Path(__file__).resolve().parent))
import make_expansion_models as mx  # noqa: E402
import make_myth_art as art  # noqa: E402
import make_myth_assets as my  # noqa: E402

B = my.B
turn, both, model, paint = my.turn, my.both, my.model, my.paint
TOMES = ("enfeeble", "orb_of_storms")


def runes():
    """Six slabs of dark amethyst, each with its own letter burning through both faces."""
    slab = paint("rune_slab", art.flat(6, .5, .6, (30, 18, 58), (58, 36, 104), (92, 62, 150), (134, 100, 196)))
    rim = paint("rune_rim", art.flame((112, 62, 220), (160, 112, 255), (206, 176, 255)))
    lit = paint("rune_glyph", art.flame((206, 170, 255), (236, 220, 255), (255, 255, 255)))
    t = {"slab": slab, "rim": rim, "lit": lit}
    body = [((3, .6, 7), (13, 15.4, 9), "slab"), ((.6, 3, 7), (15.4, 13, 9), "slab"), ((1.8, 1.8, 6.9), (14.2, 14.2, 9.1), "slab"),
            ((3, -.2, 7.3), (13, .8, 8.7), "rim"), ((3, 15.2, 7.3), (13, 16.2, 8.7), "rim"), ((-.2, 3, 7.3), (.8, 13, 8.7), "rim"), ((15.2, 3, 7.3), (16.2, 13, 8.7), "rim")]

    def stem(x):
        return (x - .7, 2.8, 6.3), (x + .7, 13.2, 9.7), "lit"

    def twig(x, y, angle, half=2.6):
        return (x - half, y - .6, 6.3), (x + half, y + .6, 9.7), "lit", turn(angle, "z", (x, y, 8))

    letters = (
        [stem(8), twig(9.8, 11, -45), twig(9.8, 7.6, -45)],
        [stem(5.4), stem(10.6), twig(8, 8, 45, 3.2)],
        [stem(8), twig(6.2, 11, 45), twig(9.8, 11, -45), twig(6.2, 5, -45), twig(9.8, 5, 45)],
        [twig(8, 10.6, 45, 3.4), twig(8, 10.6, -45, 3.4), twig(8, 5.6, 45, 3.4), twig(8, 5.6, -45, 3.4)],
        [stem(8), twig(8, 8, 45, 3.8), twig(8, 8, -45, 3.8)],
        [stem(5.4), twig(7.6, 11, -45, 3), twig(7.6, 7, 45, 3), twig(9.4, 4.4, -45, 2)],
    )
    for i, letter in enumerate(letters):
        model(f"rune_stone_{i}", t, body + letter, ("lit", "rim"))


def ghost():
    """A long howling face, the same before and behind, so whoever looks at it is looked back at."""
    pale = paint("ghost_pale", art.flat(5, .5, .5, (104, 150, 168), (158, 206, 214), (208, 240, 240), (246, 255, 255)), alpha=214)
    dark = paint("ghost_hollow", art.flat(6, .4, .4, (4, 8, 16), (10, 18, 32), (18, 32, 48)))
    lit = paint("ghost_light", art.flame((60, 210, 220), (150, 255, 246), (240, 255, 255)))
    t = {"pale": pale, "dark": dark, "lit": lit}

    def faces(x0, y0, x1, y1, tex, deep, *rot):
        """A box standing out by {@code deep} from the face and from its back."""
        return [((x0, y0, 5 - deep), (x1, y1, 5.4), tex, *rot), ((x0, y0, 10.6), (x1, y1, 11 + deep), tex, *rot)]

    head = [((3, 5, 5), (13, 15, 11), "pale"), ((4.4, 14.6, 5.4), (11.6, 17.4, 10.6), "pale"), ((2, 7, 5.6), (14, 13.4, 10.4), "pale"), ((4, 3.4, 5.2), (12, 5.4, 10.8), "pale")]
    for x in (0, 1):
        def m(a, b):
            return (a, b) if x == 0 else (16 - b, 16 - a)  # noqa: B023 (m is only called inside this turn of the loop)
        a, b = m(3.6, 7)
        head += faces(a, 8.2, b, 12.4, "dark", .3)
        a, b = m(4.4, 6.2)
        head += faces(a, 7, b, 8.4, "dark", .3)
        a, b = m(4.7, 5.9)
        head += faces(a, 9.6, b, 10.9, "lit", .7)
        a, b = m(2.8, 7.2)
        head += faces(a, 12.3, b, 13.5, "pale", 1.1, turn(-22.5 if x == 0 else 22.5, "z", ((a + b) / 2, 12.9, 8)))
        a, b = m(2.6, 4)
        head += faces(a, 5.4, b, 8, "pale", .8)
    head += faces(7.2, 6.6, 8.8, 8.2, "dark", .3)
    head += faces(4.8, 3.2, 11.2, 5.2, "dark", .25)
    for x in (5.2, 7.4, 9.6):
        head += faces(x, 3.6, x + 1.2, 5.3, "pale", .6)
    model("ghost_face", t, head, ("lit",))
    jaw = [((4.2, 4, 5.4), (11.8, 7, 10.6), "pale"), ((5, 2.6, 5.8), (11, 4.4, 10.2), "pale"), ((4.4, 6.8, 6), (5.4, 12, 10), "pale"), ((10.6, 6.8, 6), (11.6, 12, 10), "pale"), ((5.4, 6.4, 6.6), (10.6, 12, 9.4), "dark")]
    for x in (5.4, 7.4, 9.4):
        jaw += faces(x, 6.8, x + 1.2, 8.4, "pale", .2)
    model("ghost_jaw", t, jaw)
    model("ghost_wisp", t, [((4, 9, 6), (12, 16, 10), "pale"), ((5, 4, 6.6), (11.4, 9.4, 9.4), "pale"), ((6.4, 0, 7), (10.4, 4.4, 9), "pale"), ((7.4, -4, 7.4), (9.4, .4, 8.6), "pale")])


def pylons():
    copper, dark = B + "cut_copper", B + "polished_deepslate"
    t = {"copper": copper, "dark": dark, "rod": B + "copper_block", "coil": paint("pylon_coil", art.flame((92, 120, 255), (150, 190, 255), (232, 244, 255)))}
    model("storm_pylon", t, [
        ((2, 0, 2), (14, 1.4, 14), "dark"), ((3.4, 1.4, 3.4), (12.6, 2.8, 12.6), "copper"), ((5.6, 2.8, 5.6), (10.4, 5, 10.4), "dark"),
        ((6.8, 4, 6.8), (9.2, 13.4, 9.2), "rod"), *[((5.4, y, 5.4), (10.6, y + .7, 10.6), "coil") for y in (5.8, 8, 10.2)],
        *[((5.9, y, 5.9), (10.1, y + .5, 10.1), "dark") for y in (7, 9.2, 11.4)], ((5.4, 12.6, 5.4), (10.6, 13.4, 10.6), "copper"),
        *[((x, 13.2, z), (x + 1, 16, z + 1), "rod") for x in (4.9, 10.1) for z in (4.9, 10.1)]], ("coil",))
    model("storm_strand", {"core": "lightborn:item/bolt_white", "glow": "lightborn:item/bolt_blue"}, [
        ((7.2, 0, 7.2), (8.8, 16, 8.8), "core"), ((6, 0, 7.8), (10, 16, 8.2), "glow"), ((7.8, 0, 6), (8.2, 16, 10), "glow")], ("core", "glow"))


def main():
    runes()
    ghost()
    pylons()
    mx.NEW_TOMES = TOMES
    mx.make_tomes()
    print("Wrote the reworked spells' models and tomes.")


if __name__ == "__main__":
    main()
