"""Models for the Dungeon Defenders towers of the Crystal Castle (2026-12-23): 57 defenses, their moving parts, what they
throw, the auras on the floor and the gems of Light. Each hero has their own materials, so a row of towers reads at a
glance: timber and iron, blue arcane stone, hunting leather, temple lacquer, white machines, violet crystal, gift paper,
rooted wood, petals, white marble. Boxes only. Run: py -3 -I tools/make_tower_assets.py
"""

import math
import sys
from pathlib import Path

import numpy as np

sys.path.insert(0, str(Path(__file__).resolve().parent))
import make_castle_assets as ca  # noqa: E402
import make_myth_art as art  # noqa: E402
import make_myth_assets as my  # noqa: E402

B = my.B
both, paint, lift, turn = my.both, my.paint, ca.lift, ca.turn


def within(pieces):
    """A model may not reach past -16 to 32: what sticks out is cut off there."""
    cut = lambda p: tuple(min(32, max(-16, v)) for v in p)
    return [(cut(lo), cut(hi), *rest) for lo, hi, *rest in pieces]


def model(name, textures, pieces, lit=()):
    used = {p[2] for p in pieces}
    my.model(name, {k: v for k, v in textures.items() if k in used}, within(pieces), lit)


def held(name, textures, pieces, lit=(), **gui):
    used = {p[2] for p in pieces}
    ca.held(name, {k: v for k, v in textures.items() if k in used}, within(pieces), lit, **gui)


# Where a barrel turns over the middle of its model, in sixteenths (SiegeTower.neck).
NECK = 6


def lum(name, *stops, alpha=255):
    return paint(name, art.flame(*stops), alpha=alpha)


def mat(name, cell, *stops, mid=.5, rough=.45, alpha=255):
    return paint(name, art.flat(cell, mid, rough, *stops), alpha=alpha)


def stripes(name, a, b, wide=8, lean=True):
    def go(t, u):
        t.base(5, .55, .3, .08)
        t.paint(*a)
        return t.mask(((t.x + (t.y if lean else 0)) // wide) % 2 == 0, *b)
    return paint(name, go)


def dots(name, a, b, step=11, r=3):
    def go(t, u):
        t.base(5, .55, .3, .08)
        t.paint(*a)
        row = t.y // step
        d = np.hypot((t.x + (row % 2) * (step // 2)) % step - step / 2, t.y % step - step / 2)
        return t.mask(d < r, *b)
    return paint(name, go)


class Skin:
    """Every material, painted once."""

    def __init__(self):
        n = "lightborn:block/"
        self.ember, self.heart, self.ice, self.cold = n + "castle_ember", n + "castle_heart", n + "castle_ice", n + "castle_cold"
        self.oak, self.dark, self.spruce, self.iron, self.gold = ca.OAK, ca.DARK, ca.SPRUCE, ca.IRON, ca.GOLD
        self.slate, self.brick, self.black, self.copper = ca.SLATE, ca.BRICK, ca.BLACK, ca.COPPER
        self.steel = mat("tower_steel", 6, (58, 62, 74), (98, 104, 120), (146, 152, 168), (206, 212, 224))
        self.leather = mat("tower_leather", 5, (52, 30, 20), (92, 56, 34), (134, 86, 52), (176, 122, 78))
        self.red = mat("tower_red", 6, (92, 12, 16), (150, 24, 26), (204, 46, 38), (242, 92, 70))
        self.arcane = mat("tower_arcane", 6, (28, 32, 74), (48, 58, 122), (76, 94, 174), (128, 150, 224))
        self.moonstone = mat("tower_moonstone", 5, (118, 128, 172), (164, 176, 214), (206, 216, 240), (244, 248, 255))
        self.violet = lum("tower_violet", (142, 74, 255), (186, 130, 255), (238, 214, 255))
        self.blue = lum("tower_blue", (60, 120, 255), (120, 190, 255), (228, 246, 255))
        self.pink = lum("tower_pink", (255, 70, 190), (255, 140, 224), (255, 230, 250))
        self.green = lum("tower_green", (88, 200, 40), (160, 236, 84), (230, 255, 180))
        self.teal = lum("tower_teal", (30, 214, 200), (120, 246, 232), (232, 255, 252))
        self.sun = lum("tower_sun", (255, 176, 40), (255, 220, 110), (255, 250, 220))
        self.night = mat("tower_night", 5, (10, 6, 20), (26, 16, 46), (46, 28, 78), (78, 50, 122))
        self.oil = mat("tower_oil", 4, (8, 8, 12), (20, 18, 28), (38, 34, 52), (96, 88, 128), rough=.7)
        self.cloth = mat("tower_cloth", 4, (150, 58, 22), (206, 92, 30), (240, 138, 48), (255, 190, 98))
        self.lacquer = mat("tower_lacquer", 7, (70, 12, 14), (122, 22, 22), (170, 40, 34), (214, 80, 60))
        self.jade = mat("tower_jade", 5, (24, 84, 64), (46, 136, 98), (92, 186, 136), (170, 232, 190))
        self.shell = mat("tower_shell", 8, (150, 162, 172), (196, 206, 214), (228, 236, 240), (252, 255, 255), rough=.3)
        self.wire = mat("tower_wire", 6, (24, 34, 44), (42, 60, 74), (66, 92, 110), (104, 138, 158))
        self.gem = mat("tower_gem", 4, (78, 34, 168), (124, 70, 220), (176, 124, 250), (232, 206, 255), alpha=236)
        self.gem2 = mat("tower_gem_deep", 4, (44, 18, 104), (78, 38, 156), (120, 70, 206), (170, 124, 240), alpha=240)
        self.paper = {
            "s": dots("tower_gift_s", ((36, 110, 190), (60, 150, 230), (110, 196, 250)), ((250, 250, 255), (255, 255, 255))),
            "m": stripes("tower_gift_m", ((200, 40, 60), (236, 70, 84), (252, 120, 126)), ((250, 238, 228), (255, 252, 246))),
            "l": dots("tower_gift_l", ((110, 40, 160), (150, 66, 206), (190, 110, 240)), ((250, 206, 70), (255, 232, 130)), 9, 2.4),
            "x": stripes("tower_gift_x", ((214, 150, 26), (246, 196, 60), (255, 230, 130)), ((196, 30, 60), (232, 60, 84)), 6),
        }
        self.ribbon = mat("tower_ribbon", 5, (196, 150, 20), (240, 196, 50), (255, 226, 110), (255, 246, 190))
        self.glove = mat("tower_glove", 6, (140, 10, 24), (200, 24, 38), (240, 60, 66), (255, 140, 130))
        self.bark = mat("tower_bark", 5, (38, 26, 18), (68, 48, 32), (100, 74, 48), (140, 110, 74), rough=.7)
        self.moss = mat("tower_moss", 4, (30, 60, 22), (54, 98, 34), (88, 142, 52), (140, 192, 88), rough=.6)
        self.cap = dots("tower_cap", ((120, 24, 110), (168, 44, 150), (214, 88, 196)), ((250, 226, 250), (255, 246, 255)), 10, 2.6)
        self.stem = mat("tower_stem", 6, (190, 176, 150), (220, 208, 184), (240, 232, 212), (255, 250, 238))
        self.petal = mat("tower_petal", 5, (196, 40, 108), (236, 84, 146), (255, 140, 186), (255, 206, 226))
        self.leaf = mat("tower_leaf", 5, (22, 74, 34), (40, 116, 48), (74, 162, 66), (136, 210, 104))
        self.cloudy = mat("tower_cloudy", 7, (92, 104, 140), (140, 154, 188), (190, 202, 228), (236, 242, 252), alpha=240)
        self.marble = mat("tower_marble", 8, (178, 174, 170), (212, 208, 204), (236, 233, 229), (255, 254, 250), rough=.35)
        self.feather = mat("tower_feather", 4, (112, 84, 58), (158, 124, 88), (204, 172, 132), (240, 220, 188), rough=.6)
        self.web = paint("tower_web", self._web, size=32, alpha=230)
        self.bone = mat("tower_bone", 5, (150, 138, 112), (196, 184, 156), (228, 218, 194), (250, 246, 232))
        self.white, self.wool = B + "white_concrete", B + "white_wool"

    @staticmethod
    def _web(t, u):
        t.base(4, .85, .2, .05).paint((190, 200, 210), (226, 234, 240), (255, 255, 255))
        x, y = t.x - 15.5, t.y - 15.5
        r, a = np.hypot(x, y), np.arctan2(y, x)
        spokes = np.abs(np.sin(a * 4)) * r < 1.0
        rings = np.abs((r * (1 + .06 * np.cos(a * 8))) % 5 - 2.5) < .55
        t.alpha[~(spokes | rings)] = 0
        return t


S = None


def use(*names):
    return {n: (S.paper[n[6:]] if n.startswith("paper_") else getattr(S, n)) for n in names}


def hull(name, base, head, textures, lit=(), aim=True, ghost=None, **gui):
    """A tower with a moving part: the foot, the part, and the whole of it for the hotbar and the plan."""
    model(f"castle_{name}_base", textures, base, lit)
    model(f"castle_{name}_head", textures, head, lit)
    held(f"castle_{name}", textures, base + (lift(head, NECK) if aim else head), lit, **gui)


def plain(name, pieces, textures, lit=(), **gui):
    held(f"castle_{name}", textures, pieces, lit, **gui)


TALL = {"scale": [.5, .5, .5], "translation": [0, -2.2, 0]}
WIDE = {"scale": [.28, .28, .28], "translation": [0, -2, 0]}


def spin(pieces, count, start=0):
    """The same pieces set round the middle so many times."""
    out = []
    for i in range(count):
        a = (start + 360 * i / count + 180) % 360 - 180
        for lo, hi, tex, *rot in pieces:
            assert not rot, "only straight pieces can be set in a round"
            out.append((lo, hi, tex, turn(a, "y")))
    return out


def lathe(rows, tex=None):
    """A round thing: (y0, y1, half width, texture) rows, each two boxes crossed."""
    out = []
    for y0, y1, r, t in rows:
        k = r * .72
        out += [((8 - r, y0, 8 - k), (8 + r, y1, 8 + k), t), ((8 - k, y0 + .02, 8 - r), (8 + k, y1 - .02, 8 + r), t)]
    return out


# ---------------------------------------------------------------- Squire: timber and iron
def timber():
    return [((1, 0, 1), (15, 1.8, 15), "steel"), ((2, 1.8, 2), (14, 4.4, 14), "dark"), *[((x, 1.6, z), (x + 2, 6, z + 2), "iron") for x in (1.6, 12.4) for z in (1.6, 12.4)],
            ((3, 4.4, 3), (13, 5.4, 13), "oak")]


def squire():
    t = use("steel", "dark", "oak", "spruce", "iron", "gold", "red", "black", "leather")
    logs = []
    for i in range(5):
        x = -15 + 9.4 * i
        logs += [((x, 0, 5.4), (x + 8.4, 17 + i % 2 * 2, 11), "oak" if i % 2 else "spruce"), ((x + 1, 17 + i % 2 * 2, 6.4), (x + 7.4, 18.4 + i % 2 * 2, 10), "dark")]
    logs += [((-16, 3.4, 4.6), (32, 5.6, 11.8), "steel"), ((-16, 12.6, 4.6), (32, 14.8, 11.8), "steel")]
    for i in range(6):
        for j, y in enumerate((4, 9.2, 13.6)):
            x = -13 + 8.2 * i + (j % 2) * 3
            logs += [((x, y - 1, 10.6), (x + 2.2, y + 1.2, 14.4), "iron"), ((x + .6, y - .4, 14.2), (x + 1.6, y + .6, 18.4), "steel")]
    logs += [((x, 0, 1), (x + 2.4, 2.2, 6), "dark") for x in (-14, 6.8, 27)]
    plain("spikes", logs, t, **WIDE)

    drum = lathe([(6, 8, 5.6, "iron"), (8, 15, 5, "red"), (15, 17, 5.6, "iron"), (17, 19, 3, "gold")])
    arms = [((13.2, 9, 5.6), (17.6, 14, 10.4), "leather"), ((12.4, 10.4, 6.8), (13.6, 12.6, 9.2), "iron"), ((17.4, 10, 6.6), (18.8, 13, 9.4), "gold")]
    hull("bouncer", timber(), drum + spin(arms, 4), t, aim=False, **TALL)

    head = [((6.8, 6.4, -4), (9.2, 9, 13), "dark"), ((6.2, 5.6, 1), (9.8, 7, 6), "steel"), ((5, 6, 10.6), (11, 10, 13.2), "steel"), ((7.4, 9, -2), (8.6, 9.8, 15), "iron"),
            ((7.7, 9.4, 14), (8.3, 10, 19.6), "steel"), ((6.7, 9, 19), (9.3, 10.4, 21.6), "iron"), ((7.3, 9.2, 21.4), (8.7, 10.2, 23.6), "steel"),
            ((6, 6.6, -6), (10, 10, -3.6), "gold"), *both(3.4, 6.6, 9, 5.2, 9.6, 12.4, "iron"), *both(.6, 7, 6.4, 3.8, 9, 9.4, "oak", turn(0)), *both(-1.4, 7.4, 3, 1, 8.6, 7.4, "steel")]
    hull("harpoon", timber() + [((6, 5.4, 6), (10, 12, 10), "oak"), ((5, 11, 5), (11, 12.6, 11), "iron")], head, t, **TALL)

    tube = [((3.4, 3.6, -3), (12.6, 5.2, 14), "steel"), *both(2.2, 4, -3, 3.8, 9, 14.6, "dark"), ((4.6, 5.2, -4), (11.4, 11.4, -1), "steel"), ((5.4, 5.6, -5.4), (10.6, 10.8, -4), "red"),
            ((4.6, 5.2, 4), (11.4, 11.4, 10.4), "black"), ((5.4, 4.6, 5), (10.6, 12, 9.4), "black"), *both(1.8, 3.4, 13.4, 4, 9.6, 15, "gold")]
    hull("bowling", timber() + [((4.6, 5.4, 4.6), (11.4, 11, 11.4), "dark"), ((3.8, 9, 3.8), (12.2, 10.6, 12.2), "iron")], tube, t, **TALL)

    hub = lathe([(6, 8, 3.4, "steel"), (8, 21, 2.2, "iron"), (21, 23, 3.4, "gold")])
    blades = []
    for k, y in enumerate((8.6, 12.6, 16.6)):
        blades += spin([((9.6, y, 7.2), (15.4, y + 1, 8.8), "steel"), ((13, y + .2, 8.6), (17.4, y + .8, 9.8), "iron")], 4, k * 30)
    hull("slice", timber(), hub + blades, t, aim=False, **TALL)

    barrel = [((3.8, 3.8, -1), (12.2, 12.2, 5), "black"), ((3, 3, 4), (13, 13, 10.6), "steel"), ((2.2, 2.2, 10), (13.8, 13.8, 13), "iron"), ((4.6, 4.6, 12.6), (11.4, 11.4, 13.4), "black"),
              ((3.4, 3.4, 6), (12.6, 12.6, 7.4), "gold"), ((7, 13, 5), (9, 14.6, 7), "red")]
    hull("mortar", timber() + [*both(1.6, 5, 5, 4, 13, 11, "dark"), *both(1.2, 11.4, 5.8, 4.2, 14.4, 10.2, "iron")], barrel, t, **TALL)
    model("castle_shell", t, [((3.6, 3.6, 3.6), (12.4, 12.4, 12.4), "black"), ((3, 6.6, 3), (13, 9.4, 13), "iron"), ((7, 12.4, 7), (9, 14.6, 9), "red")])
    model("castle_harpoon_shot", t, [((7.3, 7.3, -6), (8.7, 8.7, 16), "dark"), ((6.6, 6.6, 15), (9.4, 9.4, 18), "iron"), ((7.2, 7.2, 18), (8.8, 8.8, 22), "steel"), ((5.4, 7.4, 13.6), (10.6, 8.6, 16), "steel"), ((7.4, 5.4, -6), (8.6, 10.6, -2), "red")])
    model("castle_ball", t, [((2.6, 4.4, 4.4), (13.4, 11.6, 11.6), "black"), ((4.4, 2.6, 4.4), (11.6, 13.4, 11.6), "black"), ((4.4, 4.4, 2.6), (11.6, 11.6, 13.4), "black"),
                             ((3.4, 3.4, 3.4), (12.6, 12.6, 12.6), "black"), ((5, 13.2, 6), (6.6, 13.8, 7.6), "red"), ((9, 13.2, 6), (10.6, 13.8, 7.6), "red"), ((7.2, 13.2, 9), (8.8, 13.8, 10.6), "red")])


# ---------------------------------------------------------------- Apprentice: blue stone, floating stones of light
def spire(high, wide=4.4, crown="moonstone"):
    return [((1.4, 0, 1.4), (14.6, 1.6, 14.6), "moonstone"), ((2.4, 1.6, 2.4), (13.6, 4, 13.6), "arcane"), ((2, 4, 2), (14, 4.9, 14), "moonstone"),
            *lathe([(4.9, high * .62, wide, "arcane"), (high * .62, high, wide * .76, "arcane")]),
            *[((x, 4.9, z), (x + 1.6, high * .5, z + 1.6), "moonstone") for x in (3, 11.4) for z in (3, 11.4)], ((8 - wide, high, 8 - wide), (8 + wide, high + 1.2, 8 + wide), crown)]


def apprentice():
    t = {**use("arcane", "violet", "blue", "pink", "ember", "gold", "black"), "moonstone": S.moonstone}
    shard = lathe([(16.4, 18, 1, "violet"), (18, 22, 2, "violet"), (22, 24, 1, "violet")])
    hull("missile", spire(13), shard + spin([((12, 17, 7.4), (13.2, 21, 8.6), "violet")], 3), t, ("violet",), aim=False, **TALL)
    fire = lathe([(14, 16, 2.2, "ember"), (16, 20, 3.4, "ember"), (20, 22, 2, "ember")])
    hull("fireball", spire(10, 5, "gold") + [*[((x, 11, z), (x + 1.6, 16, z + 1.6), "gold") for x in (2.4, 12) for z in (2.4, 12)]], fire + spin([((13, 16, 7.2), (14.6, 18.6, 8.8), "ember")], 4, 45), t, ("ember",), aim=False, **TALL)
    bolt = lathe([(20, 25, 2.2, "blue")]) + spin([((10.6, 21.6, 7.5), (14, 23.2, 8.5), "blue"), ((13.4, 18, 7.4), (14.6, 24, 8.6), "moonstone")], 3)
    hull("lightning", spire(17, 3.8), bolt, t, ("blue",), aim=False, scale=[.44, .44, .44], translation=[0, -2.6, 0])
    eye = lathe([(20, 21.4, 1.4, "pink"), (21.4, 25.6, 2.6, "pink"), (25.6, 27, 1.4, "pink")])
    hull("striker", spire(18, 3.4, "black") + spin([((11.6, 12, 7), (13.4, 25, 9), "black"), ((10.4, 24, 7.2), (13, 27, 8.8), "gold")], 4, 45), eye + spin([((11, 23, 7.6), (12.4, 24, 8.4), "pink")], 4), t, ("pink",), aim=False,
         scale=[.42, .42, .42], translation=[0, -2.8, 0])
    wall = [((-16, 0, 4), (32, 2, 12), "moonstone"), ((-14, 2, 6.6), (30, 15, 9.4), "blue"), *[((x, 0, 4.6), (x + 4, 19, 11.4), "arcane") for x in (-16, 6, 28)],
            *[((x - .6, 18.6, 4), (x + 4.6, 20.4, 12), "moonstone") for x in (-15.4, 6, 27.4)], *[((x + 1, 21, 7), (x + 3, 24.4, 9), "violet") for x in (-16, 6, 28)]]
    t2 = {**t, "blue": mat("tower_ward", 7, (60, 96, 220), (96, 140, 246), (150, 190, 255), (226, 240, 255), alpha=170)}
    plain("magic_wall", wall, t2, ("blue", "violet"), **WIDE)
    model("castle_missile_shot", t, [((6.4, 6.4, 3), (9.6, 9.6, 12), "violet"), ((7, 7, 12), (9, 9, 15), "violet"), ((5.4, 7.4, 1), (10.6, 8.6, 6), "arcane"), ((7.4, 5.4, 1), (8.6, 10.6, 6), "arcane")], ("violet",))
    model("castle_striker_shot", t, [((6.8, 6.8, -8), (9.2, 9.2, 20), "pink"), ((5.8, 5.8, 8), (10.2, 10.2, 16), "pink")], ("pink",))


# ---------------------------------------------------------------- Huntress: hunting iron on the ground
def plate(rim, inner):
    return [((1, 0, 3), (15, 1, 13), rim), ((3, 0, 1), (13, 1, 15), rim), ((2.6, .9, 4), (13.4, 1.6, 12), inner), ((4, .9, 2.6), (12, 1.6, 13.4), inner)]


def huntress():
    t = use("steel", "leather", "iron", "gold", "ember", "green", "night", "blue", "oil", "red", "violet", "black")
    jaws = [*[((x, 1, 1.4), (x + 1.2, 4, 2.4), "iron") for x in (4, 7.4, 10.8)], *[((x, 1, 13.6), (x + 1.2, 4, 14.6), "iron") for x in (4, 7.4, 10.8)]]
    flat = {"scale": [.62, .62, .62], "translation": [0, 2, 0], "rotation": [38, 215, 0]}
    plain("mine", plate("leather", "steel") + jaws + lathe([(1.6, 4.4, 3.2, "red"), (4.4, 5.6, 1.6, "ember")]), t, ("ember",), **flat)
    plain("gas", plate("leather", "steel") + spin([((9.4, 1.6, 6.6), (12.4, 5.4, 9.4), "green"), ((9.8, 5.4, 7), (12, 6.4, 9), "gold")], 4) + lathe([(1.6, 3, 1.6, "iron")]), t, ("green",), **flat)
    plain("inferno", plate("black", "ember") + spin([((8.6, 1.6, 7.2), (13, 2.6, 8.8), "iron"), ((12, 1.6, 7), (13.6, 6.4, 9), "ember")], 6) + lathe([(1.6, 3.6, 2, "ember")]), t, ("ember",), **flat)
    plain("darkness", plate("night", "black") + lathe([(1.6, 3, 4, "night"), (3, 6.6, 2.4, "night"), (6.6, 8, 1.4, "violet")]) + spin([((11, 1.4, 7.4), (13, 4.6, 8.6), "night")], 5), t, ("violet",), **flat)
    plain("spike_trap", plate("steel", "blue") + spin([((9.6, 1.4, 7.2), (11.2, 7, 8.8), "blue")], 5) + [((7.1, 1.4, 7.1), (8.9, 9.4, 8.9), "blue")], t, ("blue",), **flat)
    plain("oil", plate("iron", "oil") + lathe([(1.6, 7, 3.6, "steel"), (2.6, 3.6, 3.9, "gold"), (5.4, 6.2, 3.9, "gold"), (7, 7.8, 1.4, "oil")]) + [((10.4, 2.4, 7.2), (13, 3.8, 8.8), "iron")], t, **flat)
    model("castle_spike", t, [((5.6, 0, 5.6), (10.4, 6, 10.4), "blue"), ((6.4, 6, 6.4), (9.6, 11, 9.6), "blue"), ((7.2, 11, 7.2), (8.8, 16, 8.8), "blue")], ("blue",))


# ---------------------------------------------------------------- Monk: small temple totems, an aura on the floor
def totem(charm, wood, roof, crown):
    """One lantern for all five would only differ in its light: each has its own wood, roof and crown."""
    return [((3, 0, 3), (13, 1.6, 13), wood), ((4.6, 1.6, 4.6), (11.4, 3, 11.4), "gold"), *[((x, 3, z), (x + 1.2, 12, z + 1.2), wood) for x in (4.8, 10) for z in (4.8, 10)],
            ((6, 4, 6), (10, 11, 10), charm), ((3.4, 12, 3.4), (12.6, 13.2, 12.6), roof), ((4.6, 13.2, 4.6), (11.4, 14.4, 11.4), wood),
            *[((x, 10.4, z), (x + 1.6, 12, z + 1.6), "gold") for x in (2.6, 11.8) for z in (2.6, 11.8)], *crown]


def field(name, colour, core, shape):
    """An aura lying on the floor: soft light, no lettering or glyphs, only the thing itself."""
    c, k = np.array(colour) / 255, np.array(core) / 255

    def shade(r, a):
        edge = np.exp(-((r - .95) / .035) ** 2)
        body = shape(r, a)
        v = np.clip(.16 * (1 - r * .5) + .5 * body, 0, 1)
        v = np.where(r > .985, 0, v)
        mix = np.clip(body * 1.2, 0, 1)
        return (*[(c[i] * (1 - mix) + k[i] * mix) for i in range(3)], np.clip(v + edge * .75, 0, .92))
    my.disc(name, shade, size=192)


def monk():
    t = use("lacquer", "gold", "cloth", "jade", "green", "blue", "sun", "violet", "ember", "night", "red", "leaf", "bark", "steel", "arcane", "marble", "petal", "black")
    shown = {"scale": [.52, .52, .52], "translation": [0, -2, 0]}
    vines = [*spin([((11.2, 1, 7.2), (12.6, 11, 8.8), "leaf"), ((12.4, 6, 6.4), (14, 8.4, 9.6), "leaf"), ((12, 2, 7.6), (15.6, 3.4, 9), "leaf")], 4, 45), ((6.4, 14.4, 6.4), (9.6, 16, 9.6), "leaf"), *spin([((9, 15.4, 7.2), (13, 16.4, 8.8), "leaf")], 5)]
    coil = [((7.3, 14.4, 7.3), (8.7, 24, 8.7), "steel"), *[((8 - r, y, 8 - r), (8 + r, y + .9, 8 + r), "blue") for y, r in ((15.6, 3), (18, 2.4), (20.4, 1.8))], ((6.6, 23, 6.6), (9.4, 25.6, 9.4), "blue")]
    lotus = [*spin([((9, 14.6, 6.6), (12.6, 16.6, 9.4), "petal")], 8), *spin([((8.6, 16, 7), (10.6, 19, 9), "petal")], 6, 30), ((6.8, 15, 6.8), (9.2, 20, 9.2), "sun")]
    maw = [((5.4, 14.4, 5.4), (10.6, 19, 10.6), "black"), *both(5.8, 16, 10.4, 7.4, 17.8, 11.1, "violet"), ((6.4, 14.4, 10.2), (9.6, 15.2, 11), "violet"), *both(4, 17.6, 7, 5.6, 22.4, 9, "night"), *spin([((11.8, 5, 7.4), (12.6, 11.4, 8.6), "night")], 4, 45)]
    horns = [((6, 14.4, 6), (10, 17, 10), "red"), *both(2, 15, 7, 6.2, 17, 9, "black"), *both(1, 16, 7.2, 3, 22, 8.8, "black"), ((6.6, 17, 6.6), (9.4, 20, 9.4), "ember"), ((7.2, 20, 7.2), (8.8, 23, 8.8), "ember")]
    for name, charm, wood, roof, crown in (("ensnare", "green", "bark", "leaf", vines), ("electric", "blue", "arcane", "steel", coil), ("healing", "sun", "marble", "petal", lotus),
                                           ("drain", "violet", "night", "black", maw), ("enrage", "ember", "lacquer", "cloth", horns)):
        plain(name, totem(charm, wood, roof, crown), t, (charm,), **shown)
    grain = lambda r, a, n, w: np.clip(1 - np.abs(np.sin(a * n + w)) * r * 9, 0, 1)
    field("castle_ensnare_field", (70, 150, 60), (200, 255, 140), lambda r, a: np.clip(np.sin(r * 26 + 1.6 * np.sin(a * 5)) * .8, 0, 1) * (r > .08) * .8)
    field("castle_electric_field", (50, 90, 220), (200, 235, 255), lambda r, a: np.maximum.reduce([grain(r, a, .5, i * 1.05 + .32 * np.sin(r * 24 + i * 2)) for i in range(6)]))
    field("castle_healing_field", (230, 180, 70), (255, 250, 210), lambda r, a: np.clip((np.abs(np.cos(a * 4)) ** .6 * .8 - r) * 6, 0, 1) * .55 + np.clip((np.abs(np.cos(a * 4 + .8)) ** .6 * .5 - r) * 8, 0, 1) * .45)
    field("castle_drain_field", (74, 30, 130), (200, 140, 255), lambda r, a: np.clip(np.sin(a * 3 + r * 13) * 1.4 - .4, 0, 1) * np.clip(r * 2.4, 0, 1) * .85)
    field("castle_enrage_field", (190, 26, 18), (255, 190, 90), lambda r, a: np.clip((r - .42 - .3 * np.abs(np.sin(a * 9 + 2 * np.sin(r * 9)))) * 5, 0, 1) * .85)


# ---------------------------------------------------------------- Series EV: white machines, beams between two posts
def ev():
    t = use("shell", "wire", "teal", "red", "sun", "blue", "gold", "steel")
    post = [((4, 0, 4), (12, 1.4, 12), "wire"), ((5.4, 1.4, 5.4), (10.6, 3, 10.6), "shell"), ((6.6, 3, 6.6), (9.4, 17, 9.4), "shell"), ((6, 5.4, 6), (10, 7.4, 10), "teal"), ((6, 13, 6), (10, 15, 10), "teal"),
            ((5.6, 17, 5.6), (10.4, 19, 10.4), "wire"), ((6.6, 19, 6.6), (9.4, 21, 9.4), "teal"), *both(4.4, 3, 7, 6, 11, 9, "wire")]
    model("castle_beam_post", t, post, ("teal",))
    rays = {"proton": S.teal, "physical": mat("tower_hardlight", 6, (255, 150, 40), (255, 190, 90), (255, 226, 160), (255, 250, 230), alpha=205),
            "reflect": mat("tower_mirror", 5, (150, 190, 255), (200, 224, 255), (236, 246, 255), (255, 255, 255), alpha=190), "shock": S.sun,
            "buff": lum("tower_boost", (120, 90, 255), (190, 160, 255), (250, 240, 255))}
    shown = {"scale": [.42, .42, .42], "translation": [0, -2, 0], "rotation": [22, 160, 0]}
    for name, tex in rays.items():
        wide = {"proton": 1.2, "physical": 2.6, "reflect": 3.4, "shock": .6, "buff": 1.6}[name]
        model(f"castle_{name}_ray", {"ray": tex}, [((8 - wide / 2, 0, 7.4), (8 + wide / 2, 16, 8.6), "ray")] + ([((7.4, 0, 8 - wide / 2), (8.6, 16, 8 + wide / 2), "ray")] if name in ("proton", "shock", "buff") else []), ("ray",))
        tt = {**t, "ray": tex}
        small = [((x + lo[0] * .5, lo[1], 4 + lo[2] * .5), (x + hi[0] * .5, hi[1], 4 + hi[2] * .5), tex2) for x in (-10, 18) for lo, hi, tex2 in post]
        # In the hotbar each is told apart by its shape as well: two rails, bars, a pane, a spark, a row of arrows.
        inside = {
            "proton": [((-5, y - 1, 7), (21, y + 1, 9), "ray") for y in (6.4, 14)],
            "physical": [((-5, y - 1.3, 7.5), (21, y + 1.3, 8.5), "ray") for y in (3.4, 7.8, 12.2, 16.6)],
            "reflect": [((-5, 3.4, 7.7), (21, 17, 8.3), "ray"), ((-6, 2.6, 7.2), (22, 3.6, 8.8), "shell"), ((-6, 16.8, 7.2), (22, 17.8, 8.8), "shell")],
            "shock": [((-6 + 7 * i, 9.4, 7.4), (3 + 7 * i, 10.8, 8.6), "ray", turn(38 if i % 2 else -38, "z", (-1.5 + 7 * i, 10, 8))) for i in range(4)],
            "buff": [((c - 3 + 2.6 * s, y, 7.4), (c + 3 + 2.6 * s, y + 1.8, 8.6), "ray", turn(-36 * s, "z", (c + 2.6 * s, y + .9, 8))) for c in (1, 15) for s in (-1, 1) for y in (5, 10, 15)],
        }[name]
        plain(name, small + inside, tt, ("teal", "ray"), **shown)
    pod = [((6.4, 5.4, 2), (9.6, 9, 10), "shell"), *both(.6, 4.4, .6, 5.6, 11.6, 12, "shell"), *both(1.2, 5, 11.4, 5, 7.6, 12.8, "red"), *both(1.2, 8.4, 11.4, 5, 11, 12.8, "red"), *both(.2, 7.4, 2, .8, 8.6, 11, "teal"), ((7, 9, 4), (9, 11.6, 6), "teal")]
    hull("sam", [((2, 0, 2), (14, 1.6, 14), "wire"), ((3.4, 1.6, 3.4), (12.6, 4, 12.6), "shell"), *spin([((12, 0, 6.8), (16, 2.4, 9.2), "shell")], 4, 45), *lathe([(4, 11.4, 2.4, "wire"), (7, 8.4, 3, "teal")]), ((5, 11, 5), (11, 13, 11), "shell")],
         pod, t, ("teal",), **TALL)
    model("castle_rocket", t, [((6, 6, 0), (10, 10, 11), "shell"), ((6.6, 6.6, 11), (9.4, 9.4, 14), "red"), ((4, 7.4, 0), (12, 8.6, 4), "red"), ((7.4, 4, 0), (8.6, 12, 4), "red"), ((6.8, 6.8, -2), (9.2, 9.2, 0), "sun")], ("sun",))


# ---------------------------------------------------------------- Summoner: figures grown of violet crystal
def feet(robe=False, tall=6.0):
    legs = [((4, 1.4, 5.4), (12, 1.4 + tall, 10.6), "deep")] if robe else [*both(4.6, 1.4, 6.4, 7.4, 1.4 + tall, 9.6, "deep")]
    return [((2, 0, 2), (14, 1, 14), "deep"), ((3.4, .9, 3.4), (12.6, 1.6, 12.6), "gem"), *legs]


def figure(eye="white", broad=4.0, low=7.4, high=14.0, head=3.0, ears=True):
    return [((8 - broad, low, 5.6), (8 + broad, high, 10.4), "gem"), ((8 - broad * .7, high - 2, 5), (8 + broad * .7, high + .4, 11), "deep"),
            ((8 - head, high + .6, 8 - head), (8 + head, high + .6 + head * 2, 8 + head), "gem"), *both(8 - head * .75, high + head * .9, 8 + head - .4, 8 - head * .2, high + head * 1.25, 8 + head + .3, eye),
            *(both(8 - head - 2.4, high + head, 7.4, 8 - head, high + head + 1.4, 8.6, "deep") if ears else [])]


def spider(big):
    legs = []
    for i, a in enumerate((-55, -20, 20, 55)):
        for s in (1, -1):
            ang = a if s > 0 else 180 - a
            ang = (ang + 180) % 360 - 180
            legs += [((11, 5.6, 7.3), (17, 6.9, 8.7), "deep", turn(ang, "y")), ((16.2, 0, 7.4), (17.4, 6.4, 8.6), "gem", turn(ang, "y"))]
    body = [((5, 4, 6), (11, 8.6, 12), "gem"), ((4, 4, -3), (12, 11, 6), "deep"), ((5, 10.6, -2), (11, 12.4, 5), "gem"), *both(5.4, 6.4, 11.8, 7, 7.8, 12.4, "white"), *both(6, 3, 11.4, 7.2, 5, 13, "white")]
    if big:
        body += [*both(4.6, 8.4, 8, 5.6, 14, 9, "gem"), ((7.3, 8.4, 8), (8.7, 15.6, 9.2), "gem"), *both(4.4, 12, .4, 6, 14.4, 2.6, "pink"), ((7.2, 12.2, -1), (8.8, 15, 1), "pink")]
    return legs, body


def summoner():
    t = {**use("gold", "violet", "pink", "ember", "steel", "green", "sun"), "gem": S.gem, "deep": S.gem2, "white": S.heart}
    lit = ("violet", "pink", "white", "ember", "green")
    arm = lambda x0, y0, z0, x1, y1, z1, tex="deep", *r: ((x0, y0, z0), (x1, y1, z1), tex, *r)
    bow = [arm(11.6, 10, 8, 13.6, 12, 14), arm(2.4, 10, 6, 4.4, 12, 13), arm(12, 4, 13.6, 13.4, 9.6, 15, "violet", turn(20, "x", (12.6, 10, 14))), arm(12, 12.4, 13.6, 13.4, 18, 15, "violet", turn(-20, "x", (12.6, 12, 14))), arm(12.4, 5, 11.6, 12.8, 17, 12, "white")]
    hull("archer", feet(), figure() + bow, t, lit, aim=False, **TALL)
    legs, body = spider(False)
    hull("spider", [((2, 0, 2), (14, .8, 14), "deep")], legs + body, t, lit, aim=False, scale=[.52, .52, .52], translation=[0, 0, 0])
    axe = [arm(12.4, 8, 6.4, 15, 13.4, 9.4), arm(1, 8, 6.4, 3.6, 13.4, 9.4), arm(13, 9, 8, 14.4, 10.4, 20, "gold"), arm(13.2, 6, 17, 14.2, 14, 21, "steel"), arm(13.2, 7.4, 20.6, 14.2, 12.6, 23, "steel")]
    hull("orc", feet(tall=5), figure("ember", 4.6, 6.4, 13.6, 2.9, False) + axe + [*both(5.4, 14.6, 10.6, 6.4, 16.8, 11.6, "white")], t, lit, aim=False, **TALL)
    staff = [arm(12, 9, 8, 14, 11, 13), arm(2, 9, 8, 4, 11, 13), arm(12.5, 1.6, 12.4, 13.5, 19, 13.4, "gold"), *[((11.6, 19, 11.5), (14.4, 22, 14.3), "ember")], ((4.6, 20, 4.6), (11.4, 21.2, 11.4), "deep"), ((5.8, 21.2, 5.8), (10.2, 24, 10.2), "deep"), ((6.8, 24, 6.8), (9.2, 27, 9.2), "deep")]
    hull("mage", feet(True, 7), figure("sun", 3.6) + staff, t, lit + ("sun",), aim=False, scale=[.45, .45, .45], translation=[0, -2.4, 0])
    swords = [arm(12, 9, 7, 14, 13, 9.4), arm(2, 9, 7, 4, 13, 9.4), *both(2.4, 8.4, 9, 3.6, 9.8, 12, "gold"), *both(2.6, 8.4, 11.8, 3.4, 9.8, 23, "violet"), *both(5, 20, 7.4, 6, 24.4, 8.6, "deep")]
    hull("warrior", feet(), figure("pink", 3.8) + swords, t, lit, aim=False, **TALL)
    club = [arm(13, 7, 6, 17, 14, 10.4), arm(-1, 7, 6, 3, 14, 10.4), arm(14, 7.6, 9, 16, 9.6, 15, "gold"), arm(12.8, 6.4, 14, 17.2, 10.8, 23, "deep"), *[arm(12, 7.8, z, 18, 9.4, z + 1.4, "white") for z in (16, 20)], *both(4.6, 12.4, 10.6, 5.8, 14.2, 11.8, "white")]
    hull("ogre", feet(tall=4), figure("green", 6, 5, 13, 2.6, True) + [((3, 5.4, 9.6), (13, 10.4, 12), "gem")] + club, t, lit, aim=False, scale=[.46, .46, .46], translation=[0, -1.4, 0])
    wings = [*both(-7, 10, 4.4, 4, 19, 5.2, "deep", turn(0)), *both(-11, 13, 4.2, -6, 22, 5, "violet"), *both(5, 20, 6.6, 6.4, 25, 8, "gold")]
    hull("harbinger", feet(True, 6), figure("ember", 4.2) + wings + [arm(12, 9, 9, 14, 11, 15), arm(2, 9, 9, 4, 11, 15), *both(1.6, 8.6, 14.6, 4.4, 11.4, 17.4, "ember")], t, lit, aim=False, scale=[.42, .42, .42], translation=[0, -2, 0])
    legs, body = spider(True)
    hull("queen", [((1, 0, 1), (15, .8, 15), "deep")], legs + body, t, lit, aim=False, scale=[.5, .5, .5], translation=[0, -.6, 0])
    model("castle_arrow", t, [((7.4, 7.4, -2), (8.6, 8.6, 13), "gem"), ((6.8, 6.8, 13), (9.2, 9.2, 16), "white"), ((6.2, 7.6, -2), (9.8, 8.4, 2), "violet"), ((7.6, 6.2, -2), (8.4, 9.8, 2), "violet")], lit)


# ---------------------------------------------------------------- Jester: gift paper, a glove on a spring
def gift(paper, w=6.0, h=11.0):
    a, b = 8 - w, 8 + w
    return [((a, 0, a), (b, h - 2.4, b), paper), ((a - .7, h - 2.4, a - .7), (b + .7, h, b + .7), paper), ((7, -.02, a - .3), (9, h - 2.4, b + .3), "ribbon"), ((a - .3, -.02, 7), (b + .3, h - 2.4, 9), "ribbon"),
            ((7, h - 2.4, a - 1), (9, h + .3, b + 1), "ribbon"), ((a - 1, h - 2.4, 7), (b + 1, h + .3, 9), "ribbon")]


def bow(h):
    return [((3.4, h + .2, 7), (7.4, h + 3.4, 9), "ribbon", turn(22, "z", (7.4, h, 8))), ((8.6, h + .2, 7), (12.6, h + 3.4, 9), "ribbon", turn(-22, "z", (8.6, h, 8))), ((7, h + .2, 6.8), (9, h + 2, 9.2), "ribbon")]


def jester():
    t = {**use("ribbon", "glove", "steel", "gold", "red", "blue", "white", "sun"), **{"paper_" + k: v for k, v in S.paper.items()}}
    for name, key, w in (("present", "s", 5.6), ("deluxe", "m", 6.2), ("extravagant", "l", 6.6), ("extra_deluxe", "x", 7)):
        extra = [] if key != "x" else [((6.6, 14.6, 6.6), (9.4, 17.4, 9.4), "sun")]
        plain(name, gift("paper_" + key, w) + bow(11.2) + extra, t, ("sun",), scale=[.62, .62, .62], translation=[0, -1.4, 0])
    box = gift("paper_m", 6.4, 9.6) + [((1.2, 9.2, 0), (14.8, 10.2, 1), "paper_m"), ((1.6, 10, -.6), (14.4, 21, .6), "paper_m")]
    glove = [((6.6, 10.6, 3), (9.4, 13.4, 5), "steel"), ((7.2, 11.2, 5), (8.8, 12.8, 6), "steel"), ((6.6, 10.6, 6), (9.4, 13.4, 7.4), "steel"), ((6, 10, 7.4), (10, 14, 9), "white"), ((4, 8.4, 9), (12, 15.8, 16), "glove"), ((3, 10.4, 10), (4.4, 13.6, 14.4), "glove"), ((5, 9.4, 15.6), (11, 14.8, 17), "glove")]
    hull("jack", box, glove, t, aim=False, **TALL)
    tube = [((4.6, 4.6, -3), (11.4, 11.4, 6), "paper_l"), ((3.8, 3.8, 6), (12.2, 12.2, 12), "paper_m"), ((3, 3, 11.4), (13, 13, 14), "gold"), ((5, 5, 13.4), (11, 11, 14.4), "blue"), ((7.6, 7.6, -7), (8.4, 8.4, -3), "white"), ((7, 7, -8.6), (9, 9, -7), "red")]
    hull("popper", gift("paper_s", 5.6, 8) + [*both(2.6, 8, 6.4, 4.4, 14.6, 9.6, "gold")], tube, t, ("blue",), **TALL)


# ---------------------------------------------------------------- Hermit: roots, webs and mushrooms
def roots(tex="bark"):
    return [((3, 0, 3), (13, 2.4, 13), tex), ((4, 2.2, 4), (12, 3.4, 12), "moss"), *spin([((11, 0, 6.8), (17, 2, 9.2), tex)], 5, 20)]


def hermit():
    t = use("bark", "moss", "leaf", "green", "cap", "stem", "petal", "web", "red", "sun", "bone", "violet")
    mouth = [((3.4, 11, 4), (12.6, 15, 13), "leaf"), ((3.4, 16.8, 4), (12.6, 20.4, 13), "leaf"), ((4.4, 14.8, 5), (11.6, 17, 12), "red"), *[((x, 14.6, 12), (x + 1, 16.4, 13), "bone") for x in (4.2, 6.4, 8.6, 10.8)], *both(4, 20, 8, 6, 22, 10, "green"), ((6.6, 7, 6.6), (9.4, 12, 9.4), "leaf")]
    hull("seed", roots() + [((6.4, 3, 6.4), (9.6, 9, 9.6), "bark"), *spin([((9.4, 5, 7), (15, 5.8, 9), "leaf")], 4, 45)], mouth, t, ("green",), aim=False, **TALL)
    model("castle_web_post", t, roots() + [((6.4, 2, 6.4), (9.6, 12, 9.6), "bark"), ((7, 12, 7), (9, 19, 9), "bark"), ((8, 13, 7.4), (13, 14.4, 8.6), "bark", turn(28, "z", (8, 13, 8))), ((3, 10, 7.4), (8, 11.4, 8.6), "bark", turn(-30, "z", (8, 11, 8))), ((5.6, 18.6, 5.6), (10.4, 20.4, 10.4), "moss")])
    model("castle_web_wall_ray", t, [((0, 0, 7.9), (16, 16, 8.1), "web")])
    small = [((x + 4, 0, 6.4), (x + 7, 19, 9.6), "bark") for x in (-16, 21)] + [((x + 3, 18, 5.6), (x + 8, 20, 10.4), "moss") for x in (-16, 21)]
    plain("web_wall", small + [((-10, 1, 7.9), (8, 18, 8.1), "web"), ((8, 1, 7.9), (26, 18, 8.1), "web")], t, **{"scale": [.36, .36, .36], "translation": [0, -1.4, 0]})
    hull("pylon", roots() + [*lathe([(2, 9, 3, "bark"), (9, 14, 2, "bark")]), *spin([((9.4, 9, 7.2), (13.6, 10.4, 8.8), "bark"), ((12.4, 10, 6.6), (15, 13, 9.4), "moss")], 4)], lathe([(17, 18.6, 1.4, "green"), (18.6, 22, 2.6, "green"), (22, 23.6, 1.4, "green")]) + spin([((12, 18.6, 7), (15.4, 19.4, 9), "leaf")], 5), t, ("green",), aim=False, scale=[.45, .45, .45], translation=[0, -2.4, 0])
    plain("spore", roots() + [*lathe([(2, 13, 2.6, "stem"), (12, 14, 7, "cap"), (14, 16.6, 6, "cap"), (16.6, 18.6, 3.6, "cap")]), ((11, 2, 10), (13, 7, 12), "stem"), ((9.6, 7, 8.6), (14.4, 9.4, 13.4), "cap"), ((3, 2, 3.4), (4.8, 5.4, 5.2), "stem"), ((1.8, 5.4, 2.2), (6, 7.4, 6.4), "cap"), *spin([((9.6, 11.2, 7.4), (11.4, 12.2, 8.6), "violet")], 5)], t, ("violet",), **TALL)
    body = [((3, 6, 4.6), (13, 14.6, 11.4), "bark"), ((2.4, 12.4, 4), (13.6, 15.6, 12), "moss"), ((5.4, 15, 6), (10.6, 19, 11.4), "bark"), *both(6, 16.6, 11.2, 7.2, 17.8, 11.8, "green"), ((5, 18.6, 5.6), (11, 20, 11), "moss"), *both(-1.6, 5, 6, 3, 14.6, 11, "bark"), *both(-2.4, 2.4, 6.4, 2.6, 6.4, 13, "bark"), *both(-1, 13.6, 6, 3, 15.6, 11, "moss"), ((8.6, 19.6, 8), (9.6, 23, 9), "leaf"), ((9, 22, 7.6), (12, 23.4, 9.4), "leaf")]
    hull("golem", [((2, 0, 2), (14, .8, 14), "moss"), *both(3.4, 0, 5.6, 7.2, 6.4, 10.4, "bark")], body, t, ("green",), aim=False, scale=[.5, .5, .5], translation=[0, -1.8, 0])
    model("castle_seed_shot", t, [((5, 5, 3.4), (11, 11, 11.4), "bark"), ((6, 6, 11), (10, 10, 13.4), "leaf"), ((6.4, 6.4, 2), (9.6, 9.6, 3.6), "green")], ("green",))
    model("castle_snot", {"g": S.green, "m": S.moss}, [((4, 4, 4), (12, 12, 12), "g"), ((5.4, 2.8, 5.4), (10.6, 13.2, 10.6), "g"), ((2.8, 5.4, 5.4), (13.2, 10.6, 10.6), "g")], ("g",))
    model("castle_web", t, [((3, 3, 7.9), (13, 13, 8.1), "web"), ((7.9, 3, 3), (8.1, 13, 13), "web"), ((6, 6, 6), (10, 10, 10), "stem")])
    model("castle_rock", {"rock": B + "stone", "moss": S.moss}, [((3.4, 4, 3.4), (12.6, 12, 12.6), "rock"), ((4.6, 2.8, 4.6), (11.4, 13, 11.4), "rock"), ((5, 11.6, 5), (11, 13.4, 11), "moss")])


# ---------------------------------------------------------------- Warden: flowers, a cloud, a den and a pit
def warden():
    t = use("petal", "leaf", "bark", "moss", "sun", "green", "cloudy", "blue", "teal", "cap", "stem", "red", "violet", "night", "bone", "gold")
    face = [*[(lo, hi, tex, turn(a, "z", (8, 14, 9))) for a in (0, 45) for lo, hi, tex in (((2, 11.8, 8), (14, 16.2, 10), "petal"), ((5.8, 8, 8.2), (10.2, 20, 9.8), "petal"))],
            ((5.4, 11.4, 9), (10.6, 16.6, 12), "sun"), *both(6, 14.4, 11.8, 7.4, 15.6, 12.4, "night"), ((6.4, 12.2, 11.8), (9.6, 13.4, 12.6), "red"), ((7.2, 5, 7.2), (8.8, 12, 8.8), "leaf")]
    hull("blossom", roots() + [((7, 2, 7), (9, 6, 9), "leaf"), *spin([((9, 3.4, 6.6), (15, 4.4, 9.4), "leaf")], 5)], face, t, aim=False, **TALL)
    cup = [((4, 4, -2), (12, 12, 6), "moss"), ((3, 3, 6), (13, 13, 9), "leaf"), ((2.2, 2.2, 9), (13.8, 13.8, 11.6), "petal"), ((4.4, 4.4, 11), (11.6, 11.6, 12.2), "green"), ((6, 6, -4), (10, 10, -2), "bark")]
    hull("sludge", roots() + [((5.6, 2, 5.6), (10.4, 11, 10.4), "bark"), *both(2.6, 7, 6.2, 5.8, 13.6, 9.8, "bark")], cup, t, ("green",), **TALL)
    puff = [((2, 17, 4), (14, 22, 12), "cloudy"), ((4, 19, 2), (12, 24.6, 14), "cloudy"), ((0, 18.4, 5.6), (16, 21, 10.4), "cloudy"), ((5, 22, 4.6), (11, 26, 11), "cloudy"), *[((x, 14.6, z), (x + .8, 17.2, z + .8), "blue") for x, z in ((4, 6), (10, 9), (7.4, 4.6))]]
    hull("cloud", roots() + [*lathe([(2, 10, 1.6, "bark")]), *spin([((9, 9, 7.4), (12.4, 12.4, 8.6), "bark")], 3)], puff, t, ("blue",), aim=False, scale=[.45, .45, .45], translation=[0, -2.8, 0])
    hull("wisps", roots() + [*lathe([(2, 13, 4.4, "bark"), (13, 14.4, 5.2, "moss")]), ((5.4, 5, 11), (10.6, 11, 12.7), "night"), ((3.3, 5.6, 5.8), (4.6, 10, 10.2), "night"), ((6.6, 6.4, 12.4), (9.4, 9.4, 13), "teal")], spin([((12.6, 16, 7.2), (14.2, 17.6, 8.8), "teal"), ((9.4, 19, 7.3), (10.8, 20.4, 8.7), "teal")], 3), t, ("teal",), aim=False, **TALL)
    pit = [*spin([((10.6, 0, 5), (14.6, 2.2, 11), "bark")], 6), ((3.6, .1, 3.6), (12.4, .7, 12.4), "night"), *[((x, .5, z), (x + 1.4, 3.6 + (x + z) % 2, z + 1.4), "stem") for x, z in ((2, 4), (12.4, 11), (11.6, 2.4))], *[((x - 1.2, 3.4 + (x + z) % 2, z - 1.2), (x + 2.6, 5.2 + (x + z) % 2, z + 2.6), "cap") for x, z in ((2, 4), (12.4, 11), (11.6, 2.4))]]
    plain("shroom", pit, t, **{"scale": [.62, .62, .62], "translation": [0, 1.4, 0], "rotation": [38, 215, 0]})
    model("castle_shroomboy", t, [((5, 2, 5), (11, 8, 11), "stem"), ((2.6, 7.4, 2.6), (13.4, 11, 13.4), "cap"), ((4.4, 11, 4.4), (11.6, 13.4, 11.6), "cap"), *both(6, 4.8, 10.8, 7.2, 6.4, 11.4, "night"), *both(5, 0, 6.4, 7.4, 2, 9.6, "bark")])
    model("castle_wisp", t, [((5.4, 5.4, 5.4), (10.6, 10.6, 10.6), "teal"), ((6.6, 6.6, 1), (9.4, 9.4, 6), "teal"), ((7.4, 7.4, -3), (8.6, 8.6, 1), "teal")], ("teal",))
    model("castle_spark", t, [((5.6, 5.6, 5.6), (10.4, 10.4, 10.4), "blue"), ((7.4, 3, 7.4), (8.6, 13, 8.6), "blue", turn(40, "z")), ((3, 7.4, 7.4), (13, 8.6, 8.6), "blue", turn(30, "z"))], ("blue",))


# ---------------------------------------------------------------- Guardian: white marble and gold
def temple(high=6.0):
    return [((1, 0, 1), (15, 1.4, 15), "marble"), ((2, 1.4, 2), (14, 2.6, 14), "gold"), ((2.8, 2.6, 2.8), (13.2, high, 13.2), "marble"), ((2, high, 2), (14, high + 1, 14), "gold")]


def guardian():
    t = use("marble", "gold", "sun", "feather", "bone", "night", "bark", "blue", "red")
    gun = [((4.6, 4.6, -2), (11.4, 11.4, 5), "marble"), ((5.4, 5.4, 5), (10.6, 10.6, 13), "marble"), ((4.4, 4.4, 12), (11.6, 11.6, 15), "gold"), ((6.2, 6.2, 14.4), (9.8, 9.8, 15.4), "sun"), ((4.2, 4.2, 3.6), (11.8, 11.8, 5.6), "gold"), *both(.4, 8, -1, 4.8, 12.6, .2, "gold", turn(24, "y", (4.8, 10, 0))), ((7, 11.4, 1), (9, 13.6, 3), "sun")]
    hull("holy", temple() + [((5.6, 7, 5.6), (10.4, 12, 10.4), "marble")], gun, t, ("sun",), **TALL)
    hull("obelisk", temple(5) + [((5, 6, 5), (11, 13, 11), "marble"), ((5.6, 13, 5.6), (10.4, 18, 10.4), "marble"), ((6.2, 18, 6.2), (9.8, 21, 9.8), "marble"), *[((4.8, y, 4.8), (11.2, y + .8, 11.2), "gold") for y in (7, 12.4)]], lathe([(22, 23.4, 1.2, "sun"), (23.4, 26, 2, "sun"), (26, 28, 1, "sun")]) + spin([((11.4, 23.4, 7.4), (13, 25.4, 8.6), "gold")], 4), t, ("sun",), aim=False, scale=[.42, .42, .42], translation=[0, -3, 0])
    owl = [((5.4, 14, 5.6), (10.6, 19, 10.6), "feather"), ((5, 18.6, 5.2), (11, 23, 11), "feather"), *both(5.4, 20, 10.8, 7.6, 22.2, 11.5, "sun"), *both(6.2, 20.8, 11.3, 7, 21.6, 11.8, "night"), ((7.4, 19, 10.8), (8.6, 20.4, 12.2), "gold"), *both(5, 22.6, 7, 6.4, 24.6, 8.4, "feather"), *both(4.4, 14, 6, 5.6, 18.6, 10.4, "bark"), ((6, 14.6, 10.4), (10, 18, 11), "bone")]
    nest = temple(4.6) + [((6.6, 5.6, 6.6), (9.4, 11, 9.4), "marble"), *spin([((9, 11, 5.4), (14, 14, 10.6), "bark")], 6), ((4, 11, 4), (12, 12.4, 12), "bark")]
    hull("owl", nest, owl, t, ("sun",), aim=False, scale=[.46, .46, .46], translation=[0, -2.6, 0])
    wing = 9
    model("castle_owl_flying", t, [((5.6, 6, 1), (10.4, 10.4, 12), "feather"), ((5.2, 6.4, 11), (10.8, 11.4, 15.6), "feather"), *both(5.6, 8.6, 15.4, 7.6, 10.4, 16, "sun"), ((7.4, 7.6, 15.4), (8.6, 8.8, 16.8), "gold"), *both(5.6 - wing, 8.6, 4, 5.8, 9.6, 11, "feather"), *both(5.6 - wing - 3, 8.8, 5, 5.6 - wing, 9.4, 9.4, "bark"), ((6, 7, -3), (10, 8, 1), "bark")], ("sun",))
    hull("shrine", temple(4) + [*[((x, 5, z), (x + 1.8, 15, z + 1.8), "marble") for x in (3, 11.2) for z in (3, 11.2)], ((1.8, 15, 1.8), (14.2, 16.4, 14.2), "gold"), ((3.4, 16.4, 3.4), (12.6, 18.4, 12.6), "marble"), ((5.4, 18.4, 5.4), (10.6, 20, 10.6), "gold")], lathe([(7, 8.4, 1.2, "sun"), (8.4, 12, 2.2, "sun"), (12, 13.4, 1.2, "sun")]), t, ("sun",), aim=False, **TALL)
    shield = [((-16, 0, 4), (32, 2.4, 12), "marble"), *[((x, 2.4, 5), (x + 13, 21, 10), "marble") for x in (-14.6, 1.5, 17.6)], *[((x - .6, 19.4, 4.4), (x + 13.6, 21.6, 10.6), "gold") for x in (-14.6, 1.5, 17.6)], *[((x + 5, 6, 10), (x + 8, 18, 11), "gold") for x in (-14.6, 1.5, 17.6)], *[((x + 2, 11, 10), (x + 11, 14, 11), "gold") for x in (-14.6, 1.5, 17.6)],
              *[((x + 5.2, 11.2, 10.8), (x + 7.8, 13.8, 11.8), "sun") for x in (-14.6, 1.5, 17.6)], ((5, 21.4, 5.4), (11, 26, 9.6), "gold"), ((6.4, 22.4, 9.4), (9.6, 25, 10.2), "sun")]
    plain("bulwark", shield, t, ("sun",), **WIDE)
    model("castle_holy_ball", t, [((5, 5, 5), (11, 11, 11), "sun"), *[((3, 7.2, 7.2), (13, 8.8, 8.8), "sun", turn(a, "z")) for a in (0, 45, 90, -45)]], ("sun",))


def gems():
    for name, tex in (("castle_gem", lum("tower_gemlight", (170, 110, 255), (214, 170, 255), (255, 246, 255))), ("castle_gem_blue", S.blue), ("castle_gem_gold", S.sun)):
        model(name, {"g": tex, "w": S.heart}, [((6, 4, 6), (10, 12, 10), "g"), ((5, 6, 5), (11, 10, 11), "g"), ((6.8, 2.4, 6.8), (9.2, 13.6, 9.2), "w")], ("g", "w"))


def main():
    global S
    S = Skin()
    for make in (squire, apprentice, huntress, monk, ev, summoner, jester, hermit, warden, guardian, gems):
        make()
    print("Wrote the Dungeon Defenders towers.")


if __name__ == "__main__":
    main()
