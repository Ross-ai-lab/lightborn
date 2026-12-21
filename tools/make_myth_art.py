"""Paint the mythology creatures' skins (2026-12-22): a materials atlas and a full-bright glow atlas for each.

An atlas is four tiles a row, one material a tile, in the order the model's constants name them (MythMobs, MythRoamers,
MythGiants, MythCosmics). A box samples its tile from the top left corner, so every material repeats and none has a
"front". Sizes of planks, bricks and scales are in pixels: 16 to a block on monsters and roaming bosses, 4 on world
bosses, 2 on Cosmic ones. Run: py -3 -I tools/make_myth_art.py [name ...]
"""

import sys
from pathlib import Path

import numpy as np
from PIL import Image

OUT = Path(__file__).resolve().parent.parent / "src/main/resources/assets/lightborn/textures/entity"


def noise(rng, w, h, cell, stretch=1.0):
    """Smooth value noise, 0 to 1; stretch > 1 draws it out sideways."""
    cx, cy = cell * stretch, cell
    gw, gh = int(w / cx) + 3, int(h / cy) + 3
    grid = rng.random((gh, gw))
    x, y = np.arange(w) / cx, np.arange(h) / cy
    x0, y0 = x.astype(int), y.astype(int)
    fx, fy = x - x0, y - y0
    fx, fy = fx * fx * (3 - 2 * fx), (fy * fy * (3 - 2 * fy))[:, None]
    a = grid[y0][:, x0] * (1 - fx) + grid[y0][:, x0 + 1] * fx
    b = grid[y0 + 1][:, x0] * (1 - fx) + grid[y0 + 1][:, x0 + 1] * fx
    return a * (1 - fy) + b * fy


def ramp(stops, v):
    """Colour stops across 0 to 1."""
    v = np.clip(v, 0, 1) * (len(stops) - 1)
    i = np.minimum(v.astype(int), len(stops) - 2)
    f = (v - i)[..., None]
    s = np.array(stops, float)
    return s[i] * (1 - f) + s[i + 1] * f


class Tile:
    """One material being painted: a height map v (0 dark to 1 light), turned to colour at the end."""

    def __init__(self, w, h, seed):
        self.w, self.h = w, h
        self.rng = np.random.default_rng(seed)
        self.y, self.x = np.mgrid[0:h, 0:w]
        self.alpha = np.full((h, w), 255.0)

    def base(self, cell, mid=.45, rough=.5, grain=.08, stretch=1.0):
        r = self.rng
        n = noise(r, self.w, self.h, cell, stretch) * .6 + noise(r, self.w, self.h, max(2, cell / 3), stretch) * .4
        self.v = mid + (n - .5) * rough + (r.random((self.h, self.w)) - .5) * grain
        return self

    def planks(self, high, long, dark=.22, vary=.14):
        """Boards laid along the box: a seam under each, a butt joint here and there."""
        row = self.y // high
        shift = self.rng.integers(0, long, self.h // high + 1)[row]
        col = (self.x + shift) // long
        tone = self.rng.random((self.h // high + 1, (self.w + long) // long + 2))[row, col]
        self.v += (tone - .5) * vary * 2
        self.v[self.y % high == 0] -= dark
        self.v[(self.x + shift) % long == 0] -= dark * .8
        if high > 3:
            self.v[self.y % high == 1] += dark * .4
        return self

    def bricks(self, bw, bh, dark=.24, vary=.12):
        row = self.y // bh
        xs = self.x + (row % 2) * (bw // 2)
        tone = self.rng.random((self.h // bh + 1, self.w // bw + 3))[row, xs // bw]
        self.v += (tone - .5) * vary * 2
        self.v[(self.y % bh == 0) | (xs % bw == 0)] -= dark
        return self

    def scales(self, s, depth=.4):
        """Overlapping round scales, lit at the lower lip."""
        row = self.y // s
        dx = (self.x + (row % 2) * (s / 2)) % s - s / 2 + .5
        dy = self.y % s
        d = np.sqrt(dx * dx + dy * dy) / s
        self.v += np.where(d < .75, d * depth, -depth * .7)
        return self

    def curls(self, s, depth=.42):
        """Rows of tight carved curls, as on an Assyrian beard."""
        dx, dy = self.x % s - s / 2 + .5, self.y % s - s / 2 + .5
        d = np.sqrt(dx * dx + dy * dy) / (s / 2)
        swirl = np.cos(d * 7 - np.arctan2(dy, dx))
        self.v += np.where(d < 1, swirl * depth * .5, -depth)
        return self

    def grain(self, cell, depth, stretch, up=False):
        w, h = (self.h, self.w) if up else (self.w, self.h)
        n = noise(self.rng, w, h, cell, stretch)
        self.v += ((n.T if up else n) - .5) * depth * 2
        return self

    def cracks(self, count, depth=.3, length=60):
        for _ in range(count):
            x, y = self.rng.uniform(0, self.w), self.rng.uniform(0, self.h)
            a = self.rng.uniform(0, 6.283)
            for _ in range(int(length * self.rng.uniform(.4, 1.2))):
                self.v[int(y) % self.h, int(x) % self.w] -= depth
                a += self.rng.normal(0, .35)
                x, y = x + np.cos(a), y + np.sin(a)
        return self

    def spots(self, share, amount):
        self.v[self.rng.random((self.h, self.w)) < share] += amount
        return self

    def holes(self, cell, keep, stretch=.25):
        """Ragged hanging strands: cut away what is not one, more of it lower down each length."""
        n = noise(self.rng, self.w, self.h, cell, stretch)
        self.alpha[n > keep] = 0
        return self

    def paint(self, *stops):
        self.c = ramp(stops, self.v)
        return self

    def mask(self, m, *stops, mix=1.0):
        """Another colour ramp wherever the mask holds."""
        k = (np.asarray(m, float) * mix)[..., None]
        self.c = self.c * (1 - k) + ramp(stops, self.v) * k
        return self

    def moss(self, cell, over, *stops):
        n = noise(self.rng, self.w, self.h, cell) * .7 + noise(self.rng, self.w, self.h, max(2, cell // 3)) * .3
        return self.mask(n > over, *stops)

    def image(self):
        rgb = np.clip(self.c, 0, 255)
        return Image.fromarray(np.dstack([rgb, self.alpha]).astype(np.uint8), "RGBA")


GOLD = ((92, 56, 16), (176, 118, 34), (232, 184, 68), (255, 236, 150))
BRONZE = ((52, 34, 20), (110, 74, 38), (166, 118, 60), (214, 172, 100))
IRON = ((26, 26, 32), (58, 58, 68), (92, 92, 104), (138, 138, 150))
BONE = ((112, 98, 74), (176, 160, 126), (222, 210, 178), (246, 240, 218))
WOOD = ((36, 24, 16), (74, 50, 32), (112, 78, 48), (148, 110, 70))
LEAF = ((18, 44, 20), (42, 86, 34), (78, 132, 48), (136, 184, 74))


def glowing(t, *stops):
    return t.base(6, .6, .5, .1).paint(*stops)


# Every painter takes a fresh Tile and u, the pixels in one block of the creature it belongs to.

def gold(t, u):
    return t.base(max(4, u), .55, .5).planks(max(3, u // 2), max(8, u * 3), .12, .1).spots(.02, .3).paint(*GOLD)


def plain_gold(t, u):
    return t.base(max(4, u // 2), .58, .5).spots(.03, .3).paint(*GOLD)


def bronze(t, u):
    return t.base(max(4, u // 2), .5, .6).spots(.03, .22).paint(*BRONZE).moss(max(4, u // 3), .8, (32, 74, 64), (72, 134, 112), (128, 184, 156))


def iron(t, u):
    s = max(4, u)
    t.base(max(4, u), .46, .5).planks(s, s * 2, .2, .1)
    t.v[(t.x % s == s // 2) & (t.y % s == s // 2)] += .4
    return t.paint(*IRON).moss(max(5, u), .72, (58, 32, 22), (110, 60, 34), (150, 90, 50))


def bone(t, u):
    return t.base(max(4, u // 2), .6, .5).cracks(26, .22, 24).paint(*BONE)


def wood(t, u):
    return t.base(max(4, u // 2), .46, .4, stretch=4).planks(max(3, u // 4), max(10, u * 2)).paint(*WOOD)


def rope(t, u):
    t.base(4, .5, .3)
    t.v += np.where((t.x + t.y) % 4 < 2, .14, -.14)
    return t.paint((62, 48, 32), (120, 98, 66), (178, 152, 108))


def leaf(t, u):
    return t.base(max(3, u // 3), .5, .9, .3).paint(*LEAF)


def leaf_cut(t, u):
    t.base(max(3, u // 3), .5, .9, .3).paint(*LEAF)
    t.alpha[t.rng.random((t.h, t.w)) < .16] = 0
    return t


def hanging(*stops, keep=.62, cell=8):
    def go(t, u):
        t.base(4, .5, .7, .16, .4).paint(*stops)
        return t.holes(cell, keep)

    return go


def flame(*stops):
    return lambda t, u: glowing(t, *stops)


def flat(cell, mid, rough, *stops, grain=.08):
    return lambda t, u: t.base(cell, mid, rough, grain).paint(*stops)


# ---- Jiangshi: ROBE TRIM RED SKIN EYE HAIR PAPER NAIL
def robe(t, u):
    t.base(9, .42, .4)
    d = np.hypot(t.x % 12 - 5.5, t.y % 12 - 5.5)
    t.v[(d > 3.2) & (d < 4.4)] += .16
    return t.paint((14, 20, 42), (28, 40, 78), (46, 64, 112), (84, 104, 152))


def brocade(t, u):
    t.base(6, .5, .4)
    t.v += np.where((t.x // 2 + t.y // 2) % 3 == 0, .24, -.06)
    return t.paint(*GOLD)


def charm(t, u):
    # A yellow paper slip with a red border and brush strokes: bars and a sun, never letters.
    t.base(5, .7, .3).paint((196, 150, 40), (236, 196, 72), (255, 232, 130))
    red = np.zeros((t.h, t.w), bool)
    x, y = t.x % 32, t.y
    for y0 in (2, 5, 6):
        red |= (y == y0)
    red |= (x % 4 == 1) & (y > 1)
    return t.mask(red, (120, 14, 12), (176, 26, 20), (214, 52, 34))


# ---- Minotaur
def hide(*stops):
    return lambda t, u: t.base(9, .46, .5, .12).grain(4, .16, .3).paint(*stops)


def fur(*stops):
    def go(t, u):
        t.base(8, .44, .4, .16).grain(3, .34, .3, up=True)
        return t.paint(*stops)

    return go


# ---- Roamers
def onyx(t, u):
    t.base(26, .3, .35, .05).cracks(5, -.1, 60)
    return t.paint((10, 10, 16), (26, 26, 38), (50, 50, 70), (104, 104, 134))


def inlay(t, u):
    t.base(12, .5, .3)
    s = t.x % 16
    t.paint((14, 34, 92), (28, 66, 156), (58, 112, 206), (128, 176, 238))
    return t.mask((t.y % 8 < 2) | (s < 1), *GOLD)


def linen(t, u):
    t.base(16, .66, .3, .06)
    t.v += np.sin(t.x * .9) * .1
    t.paint((132, 118, 92), (196, 182, 150), (232, 222, 196), (250, 246, 230))
    return t.mask((t.y % 26 > 22), (120, 32, 26), (176, 62, 42), (214, 104, 66))


def wrap(t, u):
    t.base(8, .55, .4).paint((130, 116, 90), (188, 172, 138), (226, 214, 184))
    t.alpha[(t.y % 7 == 0) & (t.rng.random((t.h, t.w)) < .5)] = 0
    t.alpha[t.rng.random((t.h, t.w)) < .06] = 0
    return t


def red_skin(t, u):
    t.base(22, .46, .4).cracks(10, .14, 40)
    return t.paint((84, 14, 14), (150, 32, 26), (200, 58, 40), (236, 116, 80))


def thunderhead(t, u):
    t.base(20, .5, 1.1, .05)
    return t.paint((40, 44, 66), (88, 96, 126), (152, 162, 194), (226, 232, 246))


def tiger(t, u):
    t.base(14, .56, .3, .1).paint((150, 78, 18), (212, 130, 36), (246, 184, 78))
    n = np.sin(t.x * .42 + noise(t.rng, t.w, t.h, 12) * 9 + t.y * .05)
    return t.mask(n > .62, (18, 12, 12), (40, 26, 20), (64, 42, 30))


def drumskin(t, u):
    # The face of each drum: a dark ring and a dark heart on pale skin, rubbed thin where the sticks fall.
    t.base(10, .74, .25).paint((196, 178, 140), (232, 220, 188), (252, 246, 226))
    s = 14
    x, y = (t.x - 11.5) % s - s / 2 + .5, (t.y - 11.5) % s - s / 2 + .5
    r = np.hypot(x, y)
    return t.mask((r < 2.2) | (np.abs(r - 5) < .8), (22, 30, 74), (38, 58, 132), (64, 98, 190))


def logs(t, u):
    s = 8
    t.base(10, .44, .4, stretch=5)
    t.v += np.sin((t.y % s) / s * np.pi) * .3 - .18
    t.v[t.y % s == 0] -= .3
    return t.paint((30, 20, 14), (66, 44, 28), (104, 72, 44), (150, 112, 70)).moss(16, .72, *LEAF[:3])


def thatch(t, u):
    t.base(8, .46, .3, .2).grain(3, .4, .22, up=False)
    t.v += np.where(t.x % 3 == 0, -.14, .05)
    t.v[(t.y % 12) < 2] -= .22
    return t.paint((48, 36, 18), (104, 80, 38), (164, 132, 64), (216, 186, 104))


def birdleg(t, u):
    return t.base(8, .4, .3).scales(6, .5).paint((104, 62, 12), (172, 112, 26), (222, 164, 54), (250, 214, 116))


def fire_window(t, u):
    glowing(t, (232, 96, 20), (255, 168, 48), (255, 226, 130), (255, 248, 206))
    return t


def door(t, u):
    t.base(8, .44, .4, stretch=.3)
    t.v[t.x % 5 == 0] -= .28
    t.paint((34, 14, 12), (84, 32, 24), (128, 54, 36), (168, 88, 56))
    return t.mask((t.y % 12 < 2), *IRON)


def cobble(t, u):
    return t.base(8, .5, .5).bricks(9, 6).paint((36, 36, 40), (76, 76, 82), (118, 118, 122), (166, 166, 168))


# ---- Naglfar: HULL DECK WOOD SAIL SHIELD BONE FIRE ROPE WEED IRON DRAGON GHOST
def nail_hull(t, u):
    # Overlapping dead men's nails, yellowed and split, lapped like shingles.
    t.base(14, .46, .5, .12).scales(5, .5)
    return t.paint((38, 34, 30), (86, 78, 62), (142, 130, 100), (198, 186, 150)).moss(18, .7, (18, 34, 32), (38, 66, 56), (72, 106, 84))


def deck(t, u):
    return t.base(10, .5, .4, stretch=4).planks(3, 24).paint((38, 32, 30), (76, 66, 58), (116, 102, 86), (156, 142, 118))


def sail(t, u):
    t.base(12, .5, .4, .1)
    t.v += np.sin(t.x * .4) * .08
    t.paint((98, 92, 80), (152, 144, 124), (196, 188, 164))
    t.mask(t.x % 14 < 7, (48, 10, 12), (92, 20, 20), (134, 38, 32))
    n = noise(t.rng, t.w, t.h, 7)
    t.alpha[n > .84] = 0
    return t


def round_shield(t, u):
    s = 16
    t.base(6, .5, .4)
    r = np.hypot(t.x % s - 7.5, t.y % s - 7.5)
    t.paint((26, 40, 52), (48, 78, 92), (86, 122, 132))
    t.mask((t.x // 8 + t.y // 8) % 2 == 0, (78, 16, 16), (128, 32, 26), (168, 62, 44))
    return t.mask(r > 7, *BRONZE)


def carved_dragon(t, u):
    return t.base(12, .4, .4).scales(6, .46).paint((26, 18, 20), (66, 40, 38), (112, 72, 58), (166, 122, 90))


def shroud(t, u):
    return t.base(8, .4, .5, .1, .4).paint((14, 26, 34), (34, 58, 68), (64, 98, 106), (112, 150, 152))


# ---- The Great Moai
def tuff(*stops, cr=34):
    return lambda t, u: t.base(22, .48, .7, .16).spots(.05, -.16).cracks(cr, .2, 40).paint(*stops).moss(26, .76, (62, 74, 44), (98, 110, 62), (142, 150, 92))


def grass(t, u):
    return t.base(8, .5, .8, .3).paint((34, 66, 24), (66, 112, 40), (106, 154, 58), (156, 194, 88))


# ---- The Lamassu
def alabaster(t, u):
    return t.base(24, .6, .45, .06).cracks(18, .16, 50).paint((138, 112, 78), (188, 162, 120), (222, 202, 162), (244, 232, 204))


def beard(t, u):
    return t.base(12, .44, .3).curls(6, .5).paint((34, 36, 52), (64, 68, 92), (108, 112, 138), (164, 166, 186))


def plume(*stops):
    def go(t, u):
        t.base(8, .5, .4)
        t.v += np.abs(((t.y + np.abs(t.x % 8 - 4)) % 5) - 2) * .12 - .12
        return t.paint(*stops)

    return go


def glazed(t, u):
    # Glazed brick, blue as the gate of a great city, with a gold rosette course.
    t.base(10, .5, .4).bricks(8, 4, .2, .16).paint((18, 40, 96), (34, 78, 158), (64, 124, 200), (134, 184, 230))
    x, y = t.x % 12 - 5.5, t.y % 24 - 11.5
    r, a = np.hypot(x, y), np.arctan2(y, x)
    return t.mask((r < 4.4) & (np.cos(a * 8) * .8 + 3.5 > r - .2) | (np.abs(t.y % 24 - 1) < 1), *GOLD)


def mudbrick(t, u):
    return t.base(12, .54, .4).bricks(8, 4, .16, .16).paint((120, 82, 48), (174, 130, 84), (210, 170, 118), (234, 204, 156))


def water(t, u):
    t.base(8, .56, .6, .1, .35)
    t.v += np.sin(t.y * .8 + np.sin(t.x * .7) * 2) * .12
    return t.paint((18, 74, 132), (44, 128, 188), (108, 196, 230), (216, 246, 255))


def blooms(t, u):
    t.base(4, .5, .8, .3).paint(*LEAF)
    k = t.rng.random((t.h, t.w))
    t.mask(k > .72, (200, 60, 110), (244, 130, 170), (255, 204, 220))
    return t.mask(k < .16, (226, 150, 30), (255, 206, 80), (255, 240, 180))


# ---- The World Turtle
def tortoiseshell(t, u):
    s = 34
    t.base(16, .4, .5, .08)
    row = t.y // s
    x, y = (t.x + row % 2 * (s // 2)) % s - s / 2, t.y % s - s / 2
    d = np.maximum(np.abs(x) * .9 + np.abs(y) * .5, np.abs(y)) / (s / 2)
    t.v += .24 - d * .42 + np.cos(d * 22) * .07
    t.v[d > .94] -= .3
    return t.paint((28, 22, 16), (74, 56, 28), (132, 104, 44), (186, 158, 78), (224, 206, 128)).moss(26, .72, (20, 52, 42), (44, 94, 66), (92, 142, 92))


def turtle_skin(t, u):
    return t.base(18, .42, .4).scales(8, .34).paint((26, 44, 42), (54, 82, 70), (92, 122, 96), (146, 168, 128))


def elephant_hide(t, u):
    return t.base(12, .5, .4).cracks(80, .12, 26).paint((92, 88, 96), (142, 138, 146), (188, 184, 190), (226, 222, 224))


def caparison(t, u):
    t.base(8, .5, .3).paint((92, 12, 28), (150, 26, 40), (202, 58, 58))
    x, y = t.x % 10 - 4.5, t.y % 10 - 4.5
    return t.mask((np.abs(np.abs(x) + np.abs(y) - 3.4) < .8) | (t.y % 20 < 2), *GOLD)


def strata(t, u):
    t.base(14, .5, .4, .1)
    t.v += np.sin(t.y * .55 + noise(t.rng, t.w, t.h, 24) * 6) * .16
    return t.paint((54, 44, 44), (98, 82, 74), (144, 124, 106), (188, 170, 146))


def ocean(t, u):
    t.base(20, .44, .5, .06, 2)
    t.v += (np.sin(t.x * .35 + np.sin(t.y * .2) * 3) > .93) * .3
    return t.paint((10, 44, 96), (20, 84, 144), (44, 136, 182), (150, 220, 232))


def country(t, u):
    t.base(14, .5, .7, .2).paint((34, 78, 34), (66, 120, 46), (106, 154, 62), (150, 186, 88))
    n = noise(t.rng, t.w, t.h, 18) * .6 + noise(t.rng, t.w, t.h, 7) * .4
    t.mask(np.clip((n - .6) * 8, 0, 1), (128, 128, 58), (164, 158, 80), (196, 188, 112))
    return t.mask(np.clip((.38 - n) * 8, 0, 1), (22, 56, 28), (38, 82, 38), (62, 108, 52))


def snow(t, u):
    return t.base(12, .72, .4, .06).paint((142, 164, 196), (196, 212, 234), (236, 242, 252), (255, 255, 255))


def cascade(t, u):
    t.base(6, .56, .5, .12, .3)
    t.v += np.sin(t.x * 1.6) * .1
    t.paint((60, 140, 190), (124, 196, 224), (202, 236, 246), (250, 255, 255))
    t.alpha[(noise(t.rng, t.w, t.h, 6, .5) > .78) & (t.y > 14)] = 0
    return t


# ---- Anansi
def kente(t, u):
    """Woven strips: blocks of solid gold, green, red and black against blocks of stripes, turn about."""
    strip, block = 8, 12
    col, row = t.x // strip, t.y // block
    t.base(5, .55, .3, .1)
    t.v += np.where((t.x + t.y) % 2 == 0, .05, -.05)
    kind = (row + col) % 4
    inks = [((150, 96, 14), (226, 166, 30), (255, 214, 88)), ((14, 62, 34), (26, 108, 56), (70, 156, 88)),
            ((120, 18, 20), (188, 36, 32), (232, 84, 62)), ((14, 12, 20), (32, 28, 42), (66, 60, 80))]
    t.paint(*inks[0])
    for k in range(4):
        t.mask(kind == k, *inks[k])
    bars = (row + col) % 2 == 1
    t.mask(bars & (t.y % 4 < 2), *inks[0])
    step = (np.abs(t.x % strip - strip / 2 + .5) + (t.y % block) * .7) % 6 < 1.6
    t.mask(~bars & step, *inks[2])
    return t.mask(t.x % strip == 0, *inks[3])


def chitin(t, u):
    return t.base(12, .3, .4, .06).spots(.02, .2).paint((10, 8, 14), (28, 22, 34), (56, 46, 62), (112, 96, 108))


def mask_gold(t, u):
    t.base(10, .56, .3)
    t.v += np.sin((t.x % 14) * .9) * .1
    t.v[(t.y % 9 == 0)] -= .2
    return t.paint(*GOLD)


def beads(t, u):
    s = 4
    t.base(5, .5, .2)
    d = np.hypot(t.x % s - 1.5, t.y % s - 1.5)
    t.v += .3 - d * .2
    t.paint((20, 74, 128), (44, 140, 196), (150, 216, 240))
    return t.mask((t.y // s) % 3 == 1, (150, 30, 24), (222, 70, 44), (255, 160, 120)).mask((t.y // s) % 3 == 2, *BONE)


# ---- Balor's Eye
def megalith(t, u):
    return t.base(22, .46, .7, .14).grain(6, .1, 4).cracks(50, .2, 44).paint((44, 46, 54), (84, 88, 96), (128, 132, 136), (178, 180, 180)).moss(24, .74, (96, 92, 54), (146, 138, 82), (192, 184, 126))


def eyeball(t, u):
    t.base(16, .66, .4, .06).paint((150, 108, 84), (206, 178, 144), (236, 220, 194), (250, 242, 226))
    n = np.abs(noise(t.rng, t.w, t.h, 14) - .5)
    return t.mask(n < .022, (110, 12, 10), (168, 28, 20), (206, 60, 40))


def burning_iris(t, u):
    t.base(6, .5, .4, .1)
    t.v += np.sin(t.x * 1.1 + t.y * .5) * .16
    return t.paint((190, 44, 6), (246, 112, 14), (255, 178, 44), (255, 232, 130))


def spiral_stone(t, u):
    # Triple spirals cut into the stone, fire showing at the bottom of the cut.
    t.base(8, .6, .3)
    s = 12
    x, y = t.x % s - s / 2 + .5, t.y % s - s / 2 + .5
    r, a = np.hypot(x, y), np.arctan2(y, x)
    t.paint((255, 120, 24), (255, 176, 60), (255, 226, 140))
    dark = np.cos(r * 2.1 - a) < .2
    t.c[dark] = 0
    t.alpha[dark] = 0
    return t


SOUL = flame((20, 130, 140), (60, 214, 206), (160, 255, 236), (236, 255, 250))
EMBER = flame((226, 70, 10), (255, 140, 30), (255, 206, 90), (255, 246, 200))
SUNLIGHT = flame((255, 176, 40), (255, 214, 96), (255, 242, 176), (255, 255, 240))

# name: (tile width, tile height, rows, pixels to a block, painters, which glow)
ATLASES = {
    "jiangshi": (128, 64, 2, 16, [
        robe, brocade, flat(6, .5, .5, (74, 8, 10), (140, 20, 20), (196, 46, 34), (232, 96, 60)),
        flat(8, .5, .5, (72, 96, 92), (118, 146, 134), (160, 184, 164), (198, 214, 190)), flame((196, 255, 120), (236, 255, 190), (255, 255, 240)),
        flat(6, .34, .4, (8, 8, 12), (26, 26, 34), (54, 54, 66)), charm, flat(4, .5, .4, (92, 92, 70), (168, 164, 124), (222, 216, 176))], {4}),
    "minotaur": (128, 64, 2, 16, [
        hide((46, 24, 16), (92, 52, 32), (134, 82, 50), (172, 118, 76)), fur((24, 14, 12), (54, 32, 22), (90, 56, 36), (128, 88, 58)),
        bone, bronze, flame((255, 60, 20), (255, 130, 40), (255, 220, 120)), hide((40, 20, 12), (86, 48, 28), (128, 78, 46)),
        flat(5, .4, .4, (16, 14, 16), (42, 38, 40), (80, 74, 74)), wood], {4}),
    "kelpie": (128, 64, 2, 16, [
        flat(10, .34, .4, (8, 12, 18), (22, 30, 40), (44, 58, 70), (86, 106, 118)), flat(8, .5, .6, (10, 22, 30), (26, 52, 62), (64, 104, 112), (136, 182, 182)),
        hanging((14, 42, 26), (36, 82, 42), (82, 132, 58), (142, 178, 84)), flat(5, .4, .4, (12, 12, 14), (38, 40, 44), (76, 80, 84)),
        flame((60, 240, 170), (170, 255, 214), (240, 255, 246)), bone, fur((6, 12, 14), (18, 32, 34), (36, 58, 56), (66, 92, 82)),
        flat(3, .3, .3, (10, 6, 6), (38, 24, 20), (92, 70, 58))], {4}),
    "jackal_judge": (320, 128, 2, 16, [
        onyx, plain_gold, inlay, linen, flame((255, 178, 40), (255, 226, 120), (255, 255, 226)), flame((206, 20, 34), (255, 66, 60), (255, 160, 130)),
        flame((214, 232, 255), (240, 248, 255), (255, 255, 255)), wrap], {4, 5, 6}),
    "thunder_drummer": (320, 128, 2, 16, [
        red_skin, thunderhead, tiger, plain_gold, drumskin, fur((150, 156, 176), (198, 204, 220), (232, 236, 246), (255, 255, 255)), bone,
        flame((255, 210, 60), (255, 244, 150), (255, 255, 236))], {7}),
    "witch_hut": (320, 128, 2, 16, [logs, thatch, birdleg, bone, fire_window, door, cobble, leaf], {4}),
    "naglfar": (512, 256, 3, 4, [nail_hull, deck, wood, sail, round_shield, bone, SOUL, rope, hanging((10, 34, 30), (30, 70, 54), (72, 116, 78), (130, 166, 108)), iron, carved_dragon, shroud], {6}),
    "great_moai": (512, 256, 3, 4, [
        tuff((58, 54, 48), (100, 94, 80), (142, 134, 114), (184, 176, 152)), tuff((72, 68, 58), (118, 110, 94), (162, 152, 130), (204, 196, 172), cr=20),
        tuff((66, 20, 14), (122, 42, 28), (168, 72, 46), (204, 116, 80)), flat(6, .72, .3, (190, 176, 150), (232, 224, 206), (255, 252, 242)),
        flame((20, 190, 190), (110, 244, 230), (224, 255, 250)), leaf_cut, flat(10, .44, .7, (34, 24, 16), (74, 54, 34), (112, 84, 54), (150, 118, 80), grain=.2),
        leaf_cut, wood, flat(8, .2, .3, (12, 12, 14), (30, 28, 28), (58, 54, 50)), grass, flat(5, .55, .8, (118, 112, 60), (176, 160, 84), (218, 206, 140), grain=.3)], {4}),
    "lamassu": (512, 256, 3, 4, [
        alabaster, beard, plume((150, 128, 96), (202, 184, 150), (238, 228, 204), (255, 250, 236)), plain_gold, flame((70, 200, 255), (170, 236, 255), (240, 252, 255)),
        glazed, mudbrick, leaf, blooms, flat(6, .4, .5, (44, 32, 24), (88, 66, 46), (130, 102, 74)), alabaster, water], {4}),
    "world_turtle": (512, 256, 3, 2, [tortoiseshell, turtle_skin, elephant_hide, caparison, plain_gold, strata, ocean, country, snow, cascade, bone, SUNLIGHT], {11}),
    "anansi": (512, 256, 3, 2, [
        kente, chitin, plain_gold, flame((255, 150, 20), (255, 214, 80), (255, 250, 200)), flat(5, .5, .5, (96, 14, 16), (164, 34, 30), (214, 82, 54)), wood, mask_gold,
        flat(5, .8, .3, (196, 196, 206), (232, 232, 240), (255, 255, 255)), flame((255, 206, 110), (255, 238, 176), (255, 255, 240)),
        flat(5, .4, .5, (40, 26, 14), (104, 74, 36), (176, 136, 72)), beads, fur((16, 10, 14), (40, 26, 28), (72, 50, 44), (116, 88, 66))], {3, 8}),
    "balors_eye": (512, 256, 3, 2, [
        megalith, leaf_cut, eyeball, burning_iris, flat(5, .2, .2, (6, 2, 4), (20, 8, 10), (40, 18, 18)), iron, iron, EMBER, spiral_stone, bronze, grass,
        flat(6, .5, .5, (74, 6, 8), (136, 18, 18), (190, 48, 40))], {3, 7, 8}),
}


def main():
    OUT.mkdir(parents=True, exist_ok=True)
    names = sys.argv[1:] or [*ATLASES, "myth_sky"]
    for n, name in enumerate(names):
        if name == "myth_sky":
            t = Tile(64, 64, 7).base(6, .9, .16, .05).paint((210, 210, 210), (255, 255, 255))
            t.image().save(OUT / "myth_sky.png", optimize=True)
            continue
        w, h, rows, u, painters, lit = ATLASES[name]
        atlas = Image.new("RGBA", (w * 4, h * rows))
        glow = Image.new("RGBA", atlas.size)
        for i, painter in enumerate(painters):
            img = painter(Tile(w, h, sum(map(ord, name)) * 100 + i), u).image()
            at = (i % 4 * w, i // 4 * h)
            atlas.paste(img, at)
            if i in lit:
                glow.paste(img, at)
        body = name if rows == 2 and w == 128 else f"{name}_materials"
        atlas.save(OUT / f"{body}.png", optimize=True)
        glow.save(OUT / f"{name}_glow.png", optimize=True)
    print("Painted", ", ".join(names))


if __name__ == "__main__":
    main()
