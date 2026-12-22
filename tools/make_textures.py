"""Generates every texture and model/item JSON the mod needs.

Tier gear = Minecraft's own netherite sprites gradient-mapped to a tier palette (keeps vanilla shading).
Staffs are drawn procedurally. Re-run after changing a palette:
    py -3.14 -I tools/make_textures.py <minecraft-merged-deobf jar (it reads vanilla data too)> <project root>
"""
import colorsys
import io
import json
import math
import runpy
import sys
import zipfile
from pathlib import Path

from PIL import Image, ImageDraw

JAR, ROOT = Path(sys.argv[1]), Path(sys.argv[2])
ASSETS = ROOT / "src/main/resources/assets/lightborn"



def read(zf, path):
    return Image.open(io.BytesIO(zf.read(path))).convert("RGBA")


def lum(p):
    return 0.299 * p[0] + 0.587 * p[1] + 0.114 * p[2]


def sat(p):
    mx, mn = max(p[:3]), min(p[:3])
    return 0 if mx == 0 else (mx - mn) / mx


def ramp_at(ramp, t):
    t = max(0.0, min(1.0, t)) * (len(ramp) - 1)
    i = min(int(t), len(ramp) - 2)
    f = t - i
    a, b = ramp[i], ramp[i + 1]
    return tuple(round(a[k] + (b[k] - a[k]) * f) for k in range(3))


def gradient_map(img, ramp, handle=None, keep_handle=False):
    px = [p for p in img.get_flattened_data() if p[3] > 0]
    metal = [lum(p) for p in px if not (keep_handle and sat(p) > 0.3)]
    lo, hi = min(metal), max(metal)
    out = Image.new("RGBA", img.size)
    for y in range(img.height):
        for x in range(img.width):
            p = img.getpixel((x, y))
            if p[3] == 0:
                continue
            if keep_handle and sat(p) > 0.3:
                t = (lum(p) - 15) / 80
                c = tuple(round(handle[0][k] + (handle[1][k] - handle[0][k]) * max(0, min(1, t))) for k in range(3))
            else:
                c = ramp_at(ramp, (lum(p) - lo) / max(1, hi - lo))
            out.putpixel((x, y), c + (p[3],))
    return out


def bleed(img):
    """Gives every fully clear pixel the colour of its nearest visible neighbours, keeping it clear. Mipmaps blend a
    texture with its clear pixels at a distance, and clear black turned thin gold feathers olive and white slashes
    grey from a few blocks away."""
    w, h = img.size
    px = list(img.getdata())
    if all(p[3] for p in px) or not any(p[3] for p in px):
        return img
    known = [p[3] > 0 for p in px]
    rgb = [p[:3] for p in px]
    for _ in range(max(w, h)):
        changed = []
        for i in range(w * h):
            if known[i]:
                continue
            x, y = i % w, i // w
            near = [rgb[j] for j in (i - 1 if x else -1, i + 1 if x < w - 1 else -1, i - w if y else -1,
                                     i + w if y < h - 1 else -1) if j >= 0 and known[j]]
            if near:
                changed.append((i, tuple(sum(c[k] for c in near) // len(near) for k in range(3))))
        if not changed:
            break
        for i, c in changed:
            rgb[i] = c
            known[i] = True
    out = Image.new("RGBA", (w, h))
    out.putdata([rgb[i] + (px[i][3],) for i in range(w * h)])
    return out


def save(img, rel):
    path = ASSETS / rel
    path.parent.mkdir(parents=True, exist_ok=True)
    if rel.startswith("textures/item/") and img.mode == "RGBA":
        img = bleed(img)
    img.save(path)


def write_json(rel, data):
    path = ASSETS / rel
    path.parent.mkdir(parents=True, exist_ok=True)
    path.write_text(json.dumps(data, indent=2) + "\n", encoding="utf-8")


def item_model(name, parent):
    write_json(f"models/item/{name}.json", {"parent": parent, "textures": {"layer0": f"lightborn:item/{name}"}})
    write_json(f"items/{name}.json", {"model": {"type": "minecraft:model", "model": f"lightborn:item/{name}"}})


# Hand-drawn staff sprites. Letters: k outline, 1/2/3 shaft dark/mid/light, a/b/c metal dark/mid/light,
# g/h/i/w gem dark/mid/light/highlight, * soft glow (alpha), x/y/z extra (per staff), '.' empty.
STAFF_ART = {
    "arcane_staff": [
        "........b....c..",
        ".......bbi..icb.",
        "......bwwwiwiibb",
        "......awihbhiwba",
        "......awihbhiwba",
        ".......bbhbgbba.",
        "........bcccaa..",
        ".........aba....",
        ".......32a......",
        "......31a.......",
        ".....32a........",
        "....31a.........",
        "...32a..........",
        "..31a...........",
        ".cba............",
        "ab..............",
    ],
    "earth_staff": [
        ".........aabb...",
        "........abbcba..",
        ".......abccbbba.",
        "......abccbbba..",
        "......abbbbaaa..",
        ".......abbaa....",
        "........acba....",
        ".........ba.....",
        ".......32a......",
        "......31a.......",
        ".....32a........",
        "....31a.........",
        "...32a..........",
        "..31a...........",
        ".cba............",
        "ab..............",
    ],
    "nature_staff": [
        "..........iw....",
        ".........wiigh..",
        ".......iiwihg...",
        "......iwihwig...",
        "........gigigh..",
        ".......g.hihig..",
        ".......ghgiig...",
        ".........baa....",
        ".......32a......",
        "......31a.......",
        ".....32a........",
        "....31a.........",
        "...32a..........",
        "..31a...........",
        ".cba............",
        "ab..............",
    ],
    "radiant_staff": [
        "...........w....",
        "........c..i..c.",
        ".........ciwic..",
        ".........hwwwi..",
        ".......ciwwwwic.",
        ".........hwwwi..",
        ".........ciwic..",
        ".........cbc....",
        ".......32a......",
        "......31a.......",
        ".....32a........",
        "....31a.........",
        "...32a..........",
        "..31a...........",
        ".cba............",
        "ab..............",
    ],
    "hex_staff": [
        "........cbbbc...",
        ".........giw....",
        ".........hii....",
        "..........w.....",
        "..........h.....",
        ".........hgh....",
        "........cbbbc...",
        ".........aba....",
        ".......32a......",
        "......31a.......",
        ".....32a........",
        "....31a.........",
        "...32a..........",
        "..31a...........",
        ".cba............",
        "ab..............",
    ],
    "travel_staff": [
        "............i...",
        "...........wi...",
        ".......b...wh...",
        "........b.wih.c.",
        ".........cwigb..",
        "........cwiig...",
        ".........giba...",
        "..........ba....",
        ".......32a......",
        "......31a.......",
        ".....32a........",
        "....31a.........",
        "...32a..........",
        "..31a...........",
        ".cba............",
        "ab..............",
    ],
    "form_staff": [
        "..........i.i...",
        "........i.w.w.i.",
        "........w.h.h.w.",
        "........h.h.h.h.",
        ".........gigig..",
        ".........bbaba..",
        ".........cbc....",
        ".........baa....",
        ".......32a......",
        "......31a.......",
        ".....32a........",
        "....31a.........",
        "...32a..........",
        "..31a...........",
        ".cba............",
        "ab..............",
    ],
    "summon_staff": [
        "..........xxxx..",
        ".........xxxxxx.",
        ".........xhxxhx.",
        ".........xgxxgy.",
        "..........xxxy..",
        "..........yxyx..",
        ".......xyy......",
        ".......xy.......",
        "......xy........",
        ".....yx.........",
        "....xyy.........",
        "...xy...........",
        "..xy............",
        ".xy.............",
        "yyy.............",
        "yy..............",
    ],
    "creative_staff": [
        ".........c....c.",
        "........cb....bc",
        "........b..w...b",
        "........b.wih..b",
        "........bkihgk.a",
        ".........bkggkb.",
        "........cbbaab..",
        ".......3ab......",
        "......31........",
        ".....31.........",
        "....31..........",
        "...31...........",
        "..31............",
        ".31.............",
        "b1..............",
        "aa..............",
    ],
    "work_staff": [
        "........ccc.....",
        ".......cbccc....",
        ".........bab....",
        ".........b.ccbb.",
        ".........cbabba.",
        ".........abba...",
        ".........cba....",
        ".........ba.....",
        ".......32a......",
        "......31a.......",
        ".....32a........",
        "....31a.........",
        "...32a..........",
        "..31a...........",
        ".cba............",
        "ab..............",
    ],
    # Storm Staff: a copper loop suspended around a jagged lightning bolt.
    "diamond_storm_staff": [
        "..........cb....",
        "........cb..bc..",
        ".......b...w.bc.",
        ".......a..wi..b.",
        ".......a...w..c.",
        "........a.ih.cb.",
        ".........abbc...",
        "........cba.....",
        ".......32a......",
        "......31a.......",
        ".....32a........",
        "....31a.........",
        "...32a..........",
        "..31a...........",
        ".cba............",
        "ab..............",
    ],
    # Ice Staff: frosted metal with two interlocking jagged crystal prongs.
    "ice_staff": [
        "............iw..",
        "...........hwi..",
        "...........gwih.",
        ".......i...hwh..",
        ".......ghi.iwg..",
        "........hwiwi...",
        ".........hwg....",
        "........chba....",
        ".......3ba......",
        "......32a.......",
        ".....32a........",
        "....32a.........",
        "...32a..........",
        "..32a...........",
        ".cba............",
        "ab..............",
    ],
    # Bone: knuckled bone shaft, a small skull with glowing eyes.
}

wood = [(58, 38, 20), (112, 76, 42), (150, 108, 62)]
dark_wood = [(30, 18, 14), (70, 40, 30), (98, 62, 44)]
iron = [(90, 90, 96), (170, 170, 178), (230, 230, 236)]
gold = [(120, 70, 10), (220, 170, 40), (255, 236, 120)]
steel = [(60, 66, 80), (130, 140, 158), (210, 218, 232)]
silver = [(110, 116, 130), (190, 196, 210), (245, 248, 255)]

# name: shaft(3), metal(3), gem(4), glow, extras {x,y,z}
STAFF_PAL = {
    "arcane_staff": ([(38, 26, 68), (80, 51, 123), (149, 107, 192)], [(46, 40, 78), (97, 80, 149), (180, 157, 230)], [(62, 33, 130), (123, 83, 217), (205, 161, 255), (246, 231, 255)], (205, 161, 255), {}),
    "earth_staff": ([(45, 29, 19), (87, 57, 36), (149, 104, 65)], [(53, 63, 50), (102, 110, 88), (173, 175, 137)], [(51, 56, 38), (82, 102, 57), (149, 169, 88), (231, 231, 151)], (149, 169, 88), {}),
    "nature_staff": ([(44, 32, 22), (101, 69, 42), (168, 128, 70)], [(54, 49, 26), (120, 99, 42), (199, 175, 88)], [(43, 91, 55), (82, 145, 72), (136, 212, 109), (246, 229, 138)], (136, 212, 109), {}),
    "radiant_staff": ([(60, 36, 20), (123, 80, 42), (205, 154, 74)], [(108, 64, 30), (189, 127, 47), (244, 189, 91)], [(169, 93, 40), (236, 163, 57), (255, 220, 124), (255, 249, 222)], (255, 220, 124), {}),
    "hex_staff": ([(37, 17, 37), (76, 31, 63), (138, 67, 113)], [(54, 30, 54), (110, 65, 106), (188, 117, 167)], [(106, 20, 59), (172, 38, 97), (242, 101, 148), (255, 220, 222)], (242, 101, 148), {}),
    "travel_staff": ([(24, 41, 55), (44, 83, 114), (87, 139, 173)], [(49, 55, 72), (106, 133, 156), (186, 212, 216)], [(44, 101, 137), (80, 172, 195), (161, 228, 232), (233, 255, 251)], (161, 228, 232), {}),
    "form_staff": ([(64, 36, 20), (136, 82, 41), (205, 138, 76)], [(79, 50, 34), (142, 99, 62), (208, 158, 112)], [(109, 51, 34), (173, 85, 43), (239, 161, 86), (255, 229, 166)], (239, 161, 86), {}),
    "summon_staff": (wood, iron, [(120, 0, 0), (255, 60, 40), (255, 160, 120), (255, 255, 255)], (255, 80, 60),
                   {"x": (232, 226, 200), "y": (176, 168, 138)}),
    "creative_staff": (dark_wood, gold, [(110, 10, 20), (210, 40, 50), (255, 140, 130), (255, 230, 220)], (255, 90, 80), {}),
    "work_staff": ([(60, 34, 23), (104, 62, 35), (157, 102, 58)], [(63, 60, 58), (146, 139, 117), (220, 210, 169)], [(93, 63, 30), (166, 110, 49), (228, 172, 80), (253, 230, 171)], (228, 172, 80), {}),
    "diamond_storm_staff": ([(35, 28, 51), (67, 53, 96), (114, 95, 150)],
                            [(75, 38, 33), (164, 93, 58), (245, 177, 104)],
                            [(73, 53, 160), (107, 138, 225), (157, 217, 255), (248, 250, 255)],
                            (167, 190, 255), {}),
    "ice_staff": ([(30, 50, 79), (58, 98, 140), (132, 188, 215)], steel,
                  [(28, 108, 160), (57, 178, 218), (149, 236, 251), (233, 255, 255)], (154, 233, 255), {}),
}


def staff(name):
    """One staff from its hand-placed grid and palette (owner: every staff must look like a different object)."""
    shaft, metal, gem, glow, extra = STAFF_PAL[name]
    colors = {"k": (24, 16, 30), "1": shaft[0], "2": shaft[1], "3": shaft[2], "a": metal[0], "b": metal[1], "c": metal[2],
              "g": gem[0], "h": gem[1], "i": gem[2], "w": gem[3], **extra}
    img = Image.new("RGBA", (16, 16), (0, 0, 0, 0))
    for y, row in enumerate(STAFF_ART[name]):
        for x, ch in enumerate(row):
            if ch == "*":
                img.putpixel((x, y), tuple(glow) + (150,))
            elif ch in colors:
                img.putpixel((x, y), tuple(colors[ch]) + (255,))
    return img


def dark_shard():
    rows = [
        "................",
        "..........k.....",
        ".........kck....",
        "........kcgbk...",
        ".......kcgbdk...",
        "......kcwgbdk...",
        ".....kcwgbddk...",
        "....kcggbddk....",
        "...kcggdddk.....",
        "..kcgdddk.......",
        "..kgbddk........",
        ".kgbddk.........",
        ".kdddk..........",
        "..kkk...........",
        "................",
        "................",
    ]
    colors = {
        "k": (24, 13, 37), "d": (55, 29, 79), "b": (91, 49, 126),
        "g": (144, 79, 187), "c": (192, 125, 226), "w": (239, 194, 251),
    }
    img = Image.new("RGBA", (16, 16))
    for y, row in enumerate(rows):
        for x, pixel in enumerate(row):
            if pixel in colors:
                img.putpixel((x, y), colors[pixel] + (255,))
    return img


# Every spell's tome art: cover, glow, core colours and a 5x5 emblem.
TOMES = {
    "radiant_pulse": ((92, 70, 25), (255, 213, 100), (255, 251, 222), [".###.", "#...#", "#.o.#", "#...#", ".###."]),
    "arcane_bolt": ((92, 52, 156), (204, 166, 255), (255, 244, 255), ["..#..", ".#o#.", "#ooo#", ".#o#.", "..#.."]),
    "fireball": ((132, 32, 22), (255, 142, 34), (255, 238, 150), ["..#..", ".#o#.", ".#o##", "#ooo#", ".###."]),
    "frost_nova": ((40, 82, 152), (164, 230, 255), (255, 255, 255), ["#.#.#", ".###.", "##o##", ".###.", "#.#.#"]),
    "chain_lightning": ((52, 60, 92), (255, 236, 110), (255, 255, 235), ["..##.", ".##..", "#####", "..##.", ".##.."]),
    "meteor": ((64, 30, 26), (255, 96, 30), (255, 206, 90), [".###.", "#ooo#", "#ooo#", "#ooo#", ".###."]),
    "blink": ((22, 92, 82), (120, 255, 204), (240, 255, 250), [".###.", "#...#", "#.o.#", "#..##", ".##.."]),
    # Defence, farming, mining: a shield, a cross of light, a sprout, a sickle, a pick, an eye.
    "stoneskin": ((84, 88, 96), (214, 218, 226), (255, 255, 255), ["#####", "#ooo#", "#ooo#", ".#o#.", "..#.."]),
    "mending_light": ((150, 120, 40), (255, 236, 140), (255, 255, 230), ["..#..", "..o..", "#ooo#", "..o..", "..#.."]),
    "verdant_surge": ((40, 92, 34), (130, 230, 90), (230, 255, 190), [".#.#.", "#o#o#", ".#o#.", "..o..", "..#.."]),
    "reap": ((110, 82, 34), (240, 204, 90), (255, 248, 200), [".###.", "#..o#", "...o#", "..##.", ".#..."]),
    "excavate": ((92, 58, 34), (196, 160, 120), (240, 228, 210), ["####.", "..o##", ".#o.#", "#...#", "#...."]),
    "ore_sight": ((30, 40, 72), (90, 236, 220), (255, 255, 255), [".###.", "#ooo#", "#o#o#", "#ooo#", ".###."]),
    # Felling an axe, Herd Call a heart, Forge Fire an anvil, Gathering a magnet, Homeward a house, Skies a rain cloud.
    "felling": ((96, 64, 30), (214, 168, 96), (255, 236, 196), ["##...", "##o..", "#.o..", "...o.", "....o"]),
    "herd_call": ((140, 54, 74), (255, 140, 170), (255, 230, 236), [".#.#.", "#o#o#", "#ooo#", ".#o#.", "..#.."]),
    "forge_fire": ((110, 40, 20), (255, 120, 40), (255, 220, 120), ["####.", ".ooo#", "..#..", ".###.", "#####"]),
    "gathering": ((70, 70, 96), (230, 70, 70), (230, 236, 255), ["#...#", "#...#", "#...#", "o#.#o", ".###."]),
    "homeward": ((60, 46, 110), (255, 214, 120), (255, 250, 220), ["..#..", ".#o#.", "#ooo#", ".o#o.", ".o#o."]),
    "skies": ((46, 74, 120), (220, 236, 255), (120, 190, 255), [".##..", "#####", "#####", ".o.o.", "o.o.."]),
    # The second shelf: a black star, a breaking wave, spears from the ground, a drop of blood, plague
    # spots, a paw, a crown, a mirror, a rising gust.
    "gravity_well": ((30, 14, 44), (176, 96, 255), (24, 4, 36), [".###.", "##o##", "#ooo#", "##o##", ".###."]),
    "water_splash": ((22, 52, 112), (84, 168, 255), (225, 246, 255), ["..##.", ".#..#", "#.o..", "#oo..", "ooooo"]),
    "earthshatter": ((86, 60, 38), (214, 164, 96), (255, 226, 170), ["..#..", "..#.#", "#.#.#", "#o#o#", "ooooo"]),
    "siphon": ((70, 10, 20), (224, 48, 58), (255, 170, 170), ["..#..", ".###.", "#ooo#", "#ooo#", ".###."]),
    "contagion": ((38, 58, 20), (122, 204, 51), (220, 255, 150), ["#...#", ".o.o.", "..#..", ".o.o.", "#...#"]),
    "spirit_wolves": ((18, 38, 70), (90, 200, 255), (230, 250, 255), ["#.#.#", ".....", ".###.", "#ooo#", ".###."]),
    "mirror_ward": ((88, 98, 118), (230, 245, 255), (255, 255, 255), [".###.", "#o..#", "#.o.#", "#..o#", ".###."]),
    "updraft": ((64, 104, 124), (220, 250, 255), (255, 255, 255), ["..#..", ".###.", "#.#.#", "..#..", ".o#o."]),
    "souls": ((30, 54, 66), (92, 224, 218), (236, 255, 238), [".###.", "#o.o#", "#ooo#", ".#o#.", "..#.."]),
    # Treasure Thread: a thread of light running down into a little chest (owner, 2026-11-16).
    "treasure_thread": ((78, 56, 20), (255, 204, 84), (255, 248, 210), ["o....", ".o...", "..###", "..#o#", "..###"]),
    # Flight: a staff riding the wind, gusts trailing behind (owner, 2026-11-18).
    "flight": ((52, 40, 96), (186, 160, 255), (250, 244, 255), ["....#", "o..#.", "..#..", ".#.o.", "#.o.."]),
    # Cage: iron bars with a monster's two red eyes behind them (owner, 2026-11-18).
    "cage": ((62, 66, 76), (206, 212, 224), (255, 96, 70), ["#####", "#.#.#", "#o#o#", "#.#.#", "#####"]),
    # Taunt: a totem of light with its arms spread, glowing at the heart (owner, 2026-11-18).
    "taunt": ((120, 92, 30), (255, 226, 120), (255, 255, 230), [".###.", "##o##", ".#o#.", ".#o#.", ".###."]),
    # The third shelf (owner, 2026-11-21; drawn by make_third_shelf.py): a rayed sun, three motes, a spinning halo,
    # falling stars, a brick wall, a dome, a stair of light, an owl's eyes, a sprout over furrows, a horse's head.
    "sunbeam": ((91, 34, 21), (250, 130, 63), (255, 244, 176), ["....#", "...#o", ".#oo#", "#oo#.", "##..."]),
    "wisps": ((30, 60, 90), (170, 230, 255), (255, 255, 255), ["o...#", "..#..", "#...o", "..o..", ".#..."]),
    "halo_disc": ((110, 80, 20), (255, 210, 90), (255, 250, 210), [".#o#.", "o...#", "#...#", "#...o", ".#o#."]),
    "starfall": ((20, 24, 60), (170, 190, 255), (255, 255, 255), ["#..#.", ".o..o", "..#..", "#..o.", ".o..#"]),
    "stone_wall": ((80, 80, 84), (200, 200, 205), (255, 236, 170), ["#####", "#o#o#", "#####", "o#o#o", "#####"]),
    "sanctuary": ((130, 100, 40), (255, 230, 150), (255, 252, 235), ["..#..", ".#o#.", "#ooo#", "#ooo#", "#####"]),
    "light_bridge": ((100, 80, 30), (255, 225, 120), (255, 255, 230), ["....#", "...#o", "..#o.", ".#o..", "#o..."]),
    "owl_sight": ((60, 46, 30), (255, 200, 80), (255, 255, 200), ["#...#", "##.##", "#o#o#", "#####", ".#.#."]),
    "spirit_steed": ((30, 60, 100), (160, 220, 255), (255, 255, 255), ["..##.", ".###o", "####.", "..##.", "..##."]),
    # The fourth shelf (owner, 2026-11-21; drawn by make_fourth_shelf.py): a hook on its line, a hanging mote, thorns,
    # a burning sword, a crackling orb, three circling blades, an anvil, a fish, an hourglass, twin sparks.
    "tether": ((70, 60, 40), (255, 220, 140), (255, 255, 230), ["o....", ".o...", "..o..", "...##", "..#.#"]),
    "wayglow": ((40, 40, 70), (255, 220, 120), (255, 255, 230), ["..#..", ".#o#.", "#ooo#", ".#o#.", "..#.."]),
    "thornfield": ((40, 70, 30), (140, 220, 90), (255, 236, 150), ["o.#.o", ".###.", "#.#.#", ".#.#.", "#####"]),
    "lightbrand": ((110, 70, 20), (255, 200, 90), (255, 250, 220), ["....o", "...o.", "#.o..", ".#...", "#.#.."]),
    "ball_lightning": ((30, 50, 90), (140, 200, 255), (255, 255, 255), ["#...#", ".###.", ".#o#.", ".###.", "#...#"]),
    "blade_ring": ((70, 74, 86), (220, 225, 240), (255, 240, 180), ["o.#..", "....#", "#.o.#", "#....", "..#.o"]),
    "rewind": ((60, 40, 80), (200, 160, 255), (255, 240, 255), ["#####", ".#o#.", "..o..", ".#o#.", "#####"]),
    "twincast": ((70, 30, 90), (220, 140, 255), (255, 230, 255), [".#.#.", "#o#o#", ".#.#.", ".....", "#.#.#"]),
    # The fifth and last shelf (owner, 2026-11-22).
    "cyclone": ((60, 80, 100), (210, 235, 255), (255, 255, 255), ["#####", ".###.", "..##.", "..#..", "..o.."]),
    "rune_snare": ((70, 40, 70), (240, 190, 255), (255, 240, 160), [".###.", "#...#", "#.o.#", "#...#", ".###."]),
    "dawnbreak": ((130, 58, 40), (255, 160, 90), (255, 244, 214), ["..#..", "#...#", ".ooo.", "ooooo", "#####"]),
    "emberwalk": ((90, 30, 20), (255, 120, 40), (255, 220, 120), ["..o..", ".#o#.", "#ooo#", "#####", "#.#.#"]),
    "crystal_shell": ((40, 70, 100), (150, 220, 255), (240, 255, 255), ["..#..", ".#o#.", "#.o.#", ".#o#.", "..#.."]),
    "transpose": ((50, 60, 80), (180, 220, 255), (255, 240, 200), ["o#...", "##...", "..#..", "...##", "...#o"]),
    "moongate": ((40, 30, 70), (200, 180, 255), (240, 230, 255), [".###.", "#...#", "#.o.#", "#.o.#", "#...#"]),
    "quickening": ((60, 90, 40), (180, 240, 120), (255, 250, 200), ["#.o.#", ".#o#.", "..o..", "..o..", "#####"]),
    "light_bore": ((70, 60, 50), (255, 220, 120), (255, 255, 240), ["#####", "#....", "ooooo", "#....", "#####"]),
    # The sixth shelf (owner, 2026-11-22; drawn by make_sixth_shelf.py), as reworked the same day: an ice crystal, a
    # snow cloud, a feather, a pillar from the sky, a chain, a clock face, a storm cloud's bolt, a golem, a towering
    # figure, a golden apple, an ore gem, a dragon's head breathing fire.
    "sentinel": ((30, 60, 100), (150, 220, 255), (240, 250, 255), ["..o..", ".#o#.", ".#o#.", "#.#.#", "#####"]),
    "blizzard": ((50, 80, 120), (220, 240, 255), (255, 255, 255), [".###.", "#####", ".....", "o.o.o", ".o.o."]),
    "wellspring": ((40, 90, 110), (190, 240, 255), (255, 255, 255), ["...o#", "..o#.", ".o#..", "o#...", "#...."]),
    "banish": ((110, 90, 20), (255, 230, 120), (255, 255, 240), ["..o..", "..o..", "..o..", ".#o#.", "#####"]),
    "soul_link": ((30, 50, 60), (120, 230, 220), (240, 255, 250), ["##...", "#o#..", ".#o#.", "..#o#", "...##"]),
    "time_stop": ((60, 50, 30), (255, 215, 130), (255, 255, 230), [".###.", "#.o.#", "#.oo#", "#...#", ".###."]),
    "tempest": ((30, 30, 60), (170, 190, 255), (255, 250, 160), [".###.", "#####", "..o..", ".o...", "..o.."]),
    "colossus": ((90, 80, 70), (230, 220, 200), (255, 230, 140), [".###.", ".#o#.", "#####", "#.#.#", ".#.#."]),
    "ascension": ((110, 90, 30), (255, 230, 120), (255, 255, 255), ["..o..", ".###.", "#.#.#", ".#.#.", ".#.#."]),
    "renewal": ((120, 90, 20), (255, 220, 90), (255, 250, 200), ["..#..", ".ooo.", "ooooo", "ooooo", ".ooo."]),
    "transmute": ((60, 60, 70), (100, 240, 200), (255, 215, 90), ["#.#.#", ".o#o.", "#o#o#", ".o#o.", "#.#.#"]),
    # The seventh shelf (owner, 2026-11-22; drawn by make_sixth_shelf.py): a wolf's head, a paw, a spider, a blaze's
    # core, a ghost; then the Basic eleven.
    "wolf_form": ((70, 70, 80), (220, 220, 230), (255, 220, 120), ["#...#", "##.##", "#o#o#", ".###.", "..#.."]),
    "bear_form": ((90, 60, 40), (240, 230, 210), (255, 255, 255), ["#.#.#", ".....", ".###.", "#####", ".###."]),
    "spider_form": ((50, 20, 30), (200, 60, 60), (255, 90, 90), ["#...#", ".#o#.", "##o##", ".#o#.", "#...#"]),
    "blaze_form": ((120, 60, 10), (255, 200, 60), (255, 240, 150), ["#.#.#", ".ooo.", "#ooo#", ".ooo.", "#.#.#"]),
    "spirit_walk": ((40, 60, 80), (150, 230, 255), (255, 255, 255), [".###.", "#o#o#", "#####", "#####", "#.#.#"]),
    "shrinking": ((100, 30, 30), (255, 120, 120), (255, 255, 255), ["#...#", ".#.#.", "..o..", ".#.#.", "#...#"]),
    "gills": ((20, 70, 90), (90, 210, 230), (255, 255, 255), ["..#..", ".###.", "#o###", ".###.", "..#.#"]),
    "purify": ((70, 80, 110), (230, 240, 255), (255, 255, 255), ["..#..", ".#o#.", "#ooo#", "#ooo#", ".###."]),
    "ender_pocket": ((20, 40, 40), (60, 200, 170), (200, 255, 240), [".....", "#####", "#.o.#", "#####", "#####"]),
    "workbench": ((90, 60, 30), (220, 170, 100), (255, 230, 180), ["#####", "#o#o#", "#####", "#o#o#", "#####"]),
    "enfeeble": ((120, 44, 38), (255, 250, 240), (255, 186, 52), ["##...", "o#..#", ".####", ".###.", "..o.."]),  # Chicken Hex
    "boulder": ((70, 70, 70), (180, 180, 180), (240, 240, 240), [".###.", "##o##", "#o###", "#####", ".###."]),
    "frostwalk": ((40, 80, 110), (190, 230, 255), (255, 255, 255), ["#.#.#", ".###.", "##o##", ".###.", "#.#.#"]),
    "fright": ((40, 30, 50), (170, 120, 200), (255, 230, 255), [".###.", "#o#o#", "#####", ".#.#.", "....."]),
    # Warden Form (2026-11-23): the warden's head, its glowing horns and soul.
    "warden_form": ((10, 40, 50), (40, 200, 190), (180, 255, 250), ["#.#.#", "##o##", "#o#o#", "#####", ".#.#."]),
    # The eighth shelf (owner, 2026-11-23; Bounty and Exile deleted the same day).
    "comet_dash": ((20, 30, 70), (255, 150, 50), (255, 240, 190), ["....#", "..o##", ".o##.", "o#...", "o...."]),
    "doom": ((40, 10, 50), (140, 40, 180), (220, 160, 255), [".###.", "#o#o#", "#####", ".#.#.", ".o.o."]),
    "eye_of_winter": ((21, 43, 82), (101, 208, 255), (226, 252, 255), ["..#..", ".#o#.", "#ooo#", ".#o#.", "..#.."]),
    "orb_of_storms": ((39, 37, 82), (155, 137, 254), (238, 245, 255), ["o...o", "#ooo#", "#...#", "#ooo#", "#...#"]),  # Storm Pylons
    "bonestorm": ((60, 48, 44), (216, 185, 152), (255, 249, 213), ["#.#.#", "#.#.#", ".ooo.", ".###.", "..#.."]),
    "frost_bomb": ((19, 65, 80), (90, 219, 235), (225, 255, 252), ["..#..", ".#o#.", "#ooo#", ".###.", "#.#.#"]),
    "frostbolt": ((26, 48, 71), (130, 214, 240), (236, 253, 255), ["....#", "...##", "..oo.", ".##..", "##..."]),
    "winters_breath": ((26, 48, 71), (150, 222, 245), (240, 252, 255), ['#....', '.##..', 'o.###', '.##..', '#....']),
    "thunderpeal": ((38, 36, 70), (140, 170, 255), (250, 248, 200), ['.#.#.', '#...#', '..o..', '#...#', '.#.#.']),
    "stormcloud": ((40, 44, 60), (170, 180, 210), (255, 250, 190), ['.###.', '#####', '..#..', '.#...', '#....']),
    "tidal_wave": ((18, 40, 80), (70, 140, 220), (210, 240, 255), ['..##.', '.#..#', '#..#.', '#....', '#####']),
    "sinkhole": ((48, 34, 22), (130, 96, 60), (214, 180, 120), ['#####', '#...#', '#.o.#', '#...#', '#####']),
    "worldroot": ((34, 46, 26), (110, 150, 70), (220, 240, 160), ['..#..', '.###.', '..#..', '.#.#.', '#...#']),
    "cinderseed": ((70, 24, 20), (240, 110, 40), (255, 225, 140), ['..#..', '.#o#.', '#ooo#', '.#o#.', '..#..']),
    "runic_orbit": ((40, 22, 72), (170, 120, 255), (245, 235, 255), ['.o#o.', 'o...o', '#.#.#', 'o...o', '.o#o.']),
    "rimewyrm": ((20, 44, 70), (120, 205, 240), (240, 252, 255), ['.##..', '#..#.', '...#.', '..#..', '.#..#']),
    "astral_sigil": ((40, 20, 70), (190, 130, 255), (250, 235, 255), ['.###.', '#.#.#', '##o##', '#.#.#', '.###.']),
    "phoenix_dive": ((80, 22, 10), (250, 120, 30), (255, 230, 120), ['#...#', '##o##', '.###.', '..#..', '.#.#.']),
    "petal_tempest": ((70, 22, 50), (240, 130, 190), (255, 225, 240), ['.#.#.', '#o#o#', '.#o#.', '#o#o#', '.#.#.']),
    "ember_fusillade": ((82, 28, 35), (246, 110, 53), (255, 226, 141), ["..o..", ".#.#.", "o...o", ".#.#.", "....."]),
    "spark": ((35, 38, 85), (121, 154, 246), (220, 236, 255), [".#..#", "..#..", "#.o##", "...#.", ".#..#"]),
    "flame_wall": ((75, 32, 22), (255, 142, 61), (255, 223, 117), [".#.#.", "#####", "#o#o#", "#####", ".###."]),
    "poor_mans_rose": ((65, 22, 39), (238, 61, 84), (255, 192, 122), [".###.", "#o#o#", "#ooo#", ".###.", "..#.."]),
    "guanyin": ((90, 56, 23), (247, 183, 54), (255, 244, 183), ["#.#.#", "#o#o#", "o###o", ".###.", "..o.."]),
    "lifebloom": ((40, 70, 30), (240, 130, 200), (255, 220, 240), [".#.#.", "#o#o#", ".#o#.", "..#..", ".###."]),
    "event_horizon": ((18, 8, 28), (186, 62, 214), (255, 214, 128), ["..#..", ".#.#.", "o###o", ".#.#.", "..#.."]),
    "sky_anvil": ((24, 38, 66), (92, 198, 255), (244, 250, 255), ["#####", "#o#o#", "..#..", "..#..", ".###."]),
    # The mythology spells (2026-12-22).
    "kraken_grasp": ((10, 44, 52), (54, 170, 172), (190, 255, 236), [".##..", "#..#.", "...#.", "#.##.", ".##.."]),
    "sun_chariot": ((120, 52, 12), (255, 176, 42), (255, 246, 186), ["#.#.#", ".#o#.", "#ooo#", ".#o#.", "#.#.#"]),
    "fenrir_bite": ((26, 52, 82), (150, 214, 244), (240, 252, 255), ["#...#", "#o.o#", "##.##", ".#.#.", "..#.."]),
    "pandora_box": ((58, 30, 74), (226, 184, 82), (196, 140, 255), ["..o..", ".o.o.", "#####", "#.o.#", "#####"]),
    "trojan_horse": ((74, 46, 26), (206, 156, 92), (255, 226, 160), [".##..", "####.", ".####", ".#..#", ".o..o"]),
    "hydra_bloom": ((28, 60, 30), (132, 206, 78), (255, 130, 170), ["o.o.o", "#.#.#", "#.#.#", ".###.", "..#.."]),
    "bifrost": ((44, 40, 92), (255, 150, 90), (120, 220, 255), [".###.", "#ooo#", "o...o", "o...o", "#...#"]),
    "gorgon_aegis": ((62, 60, 48), (206, 156, 80), (178, 255, 110), ["#.#.#", ".###.", "#o#o#", "#####", ".###."]),
    "cornucopia": ((96, 58, 24), (238, 180, 66), (232, 74, 58), ["##...", "#.##.", ".#.oo", "..#oo", "...##"]),
    "cupid_arrow": ((110, 28, 62), (255, 138, 184), (255, 236, 200), [".#.#.", "#o#o#", "#ooo#", ".#o#.", "..#.."]),
}


def shade(c, f):
    return tuple(max(0, min(255, int(v * f))) for v in c)


def tome(cover, glow, core, emblem):
    img = Image.new("RGBA", (16, 16), (0, 0, 0, 0))
    k = (24, 16, 30, 255)
    for y in range(0, 16):
        for x in range(1, 15):
            img.putpixel((x, y), k)
    gold, gold_dark = (232, 190, 80, 255), (150, 104, 30, 255)
    for y in range(1, 15):
        img.putpixel((2, y), shade(cover, 0.55) + (255,))
        img.putpixel((3, y), shade(cover, 0.75) + (255,))
        for x in range(4, 13):
            c = cover
            if y == 1 or x == 4:
                c = shade(cover, 1.3)
            if y == 14 or x == 12:
                c = shade(cover, 0.8)
            img.putpixel((x, y), c + (255,))
    for y in (3, 12):  # spine bands
        img.putpixel((2, y), gold_dark)
        img.putpixel((3, y), gold)
    for y in range(2, 15):  # page edge
        img.putpixel((13, y), (238, 228, 200, 255) if y % 2 else (206, 192, 160, 255))
    for (x, y) in ((12, 1), (12, 14), (11, 1), (12, 2), (11, 14), (12, 13)):  # gold corners
        img.putpixel((x, y), gold)
    for ey, row in enumerate(emblem):
        for ex, ch in enumerate(row):
            px, py = 6 + ex, 5 + ey
            if ch == "#":
                img.putpixel((px, py), glow + (255,))
            elif ch == "o":
                img.putpixel((px, py), core + (255,))
    return img


def open_tome(cover, glow, core, emblem):
    """The tome as held: open flat, pages up, cover lip below, the spell's emblem glowing on the right page."""
    img = Image.new("RGBA", (16, 16), (0, 0, 0, 0))
    cov = cover + (255,)
    for x in range(0, 16):  # cover lip under the pages, darker toward the outer corners
        img.putpixel((x, 12), cov if 2 <= x <= 13 else shade(cover, 0.75) + (255,))
        img.putpixel((x, 13), shade(cover, 0.7) + (255,))
    for y in range(4, 12):
        img.putpixel((0, y), shade(cover, 0.85) + (255,))
        img.putpixel((15, y), shade(cover, 0.85) + (255,))
    for x in range(1, 15):  # pages, dipping toward the spine
        top = 4 if 6 <= x <= 9 else 3
        bottom = 12 if x in (7, 8) else 11
        for y in range(top, bottom + 1):
            if x in (7, 8):
                c = (150, 128, 96)
            elif x in (6, 9):
                c = (206, 192, 160)
            elif x in (1, 14) or y == bottom:
                c = (222, 210, 180)
            else:
                c = (240, 232, 206)
            img.putpixel((x, y), c + (255,))
    ink = shade(glow, 0.55) + (255,)
    for y, (a, b) in ((5, (2, 5)), (7, (2, 4)), (9, (2, 5))):  # lines of script on the left page
        for x in range(a, b + 1):
            img.putpixel((x, y), ink)
    for ey, row in enumerate(emblem):  # the emblem on the right page, in cover colour so pale glows still read on paper
        for ex, ch in enumerate(row):
            if ch == "#":
                img.putpixel((10 + ex, 5 + ey), shade(cover, 1.5) + (255,))
            elif ch == "o":
                img.putpixel((10 + ex, 5 + ey), glow + (255,))
    k = (24, 16, 30, 255)
    filled = {(x, y) for x in range(16) for y in range(16) if img.getpixel((x, y))[3]}
    for x in range(16):
        for y in range(16):
            if (x, y) not in filled and any((x + dx, y + dy) in filled for dx, dy in ((1, 0), (-1, 0), (0, 1), (0, -1))):
                img.putpixel((x, y), k)
    for (x, y) in ((11, 1), (13, 0), (14, 2)):  # sparks rising off the emblem
        img.putpixel((x, y), glow + (255,))
    return img


# Held tomes: the open sprite, drawn at about half vanilla's hand size so it covers less of the screen.
OPEN_TOME_DISPLAY = {
    "thirdperson_righthand": {"rotation": [0, 0, 0], "translation": [0, 3, 1], "scale": [0.3, 0.3, 0.3]},
    "thirdperson_lefthand": {"rotation": [0, 0, 0], "translation": [0, 3, 1], "scale": [0.3, 0.3, 0.3]},
    "firstperson_righthand": {"rotation": [0, -90, 25], "translation": [1.13, 4.6, 1.13], "scale": [0.26, 0.26, 0.26]},
    "firstperson_lefthand": {"rotation": [0, -90, 25], "translation": [1.13, 4.6, 1.13], "scale": [0.26, 0.26, 0.26]},
}
HAND_CONTEXTS = ["firstperson_lefthand", "firstperson_righthand", "thirdperson_lefthand", "thirdperson_righthand"]


def tome_models(name):
    """Closed tome in the inventory, on the ground and in frames; the open one in hand."""
    write_json(f"models/item/{name}.json", {"parent": "minecraft:item/generated", "textures": {"layer0": f"lightborn:item/{name}"}})
    write_json(f"models/item/{name}_open.json", {"parent": "minecraft:item/generated",
                                                 "textures": {"layer0": f"lightborn:item/{name}_open"}, "display": OPEN_TOME_DISPLAY})
    intact = {
        "type": "minecraft:select", "property": "minecraft:display_context",
        "cases": [{"when": HAND_CONTEXTS, "model": {"type": "minecraft:model", "model": f"lightborn:item/{name}_open"}}],
        "fallback": {"type": "minecraft:model", "model": f"lightborn:item/{name}"}}
    write_json(f"items/{name}.json", {"model": intact})  # tomes never wear (owner, 2026-11-16)


def guanyin_models():
    """A seated figure with a stepped halo, articulated bracers and individually modeled fingers."""
    materials = {
        "gold": "minecraft:block/gold_block",
        "light": "minecraft:block/yellow_concrete",
        "ivory": "minecraft:block/quartz_block_side",
        "amber": "minecraft:block/honeycomb_block",
        "shade": "minecraft:block/brown_terracotta",
    }
    segments = {
        "body": [
            ((3, 0, 5), (13, 1, 12), "amber"), ((2, 1, 4), (14, 2, 12), "gold"),
            ((3, 2, 5), (13, 3.4, 12), "amber"), ((4, 3.4, 5), (12, 5.2, 11), "gold"),
            ((5, 5.2, 5.5), (11, 10.5, 10.7), "gold"), ((4.2, 8.1, 5.8), (11.8, 9.9, 10.1), "gold"),
            ((5, 6, 10.7), (6.2, 9.2, 11.35), "amber"), ((9.8, 6, 10.7), (11, 9.2, 11.35), "amber"),
            ((6.3, 9, 10.65), (9.7, 9.75, 11.05), "ivory"), ((7.35, 7.25, 10.7), (8.65, 9.1, 11.3), "light"),
            ((6.9, 10.45, 7), (9.1, 11.2, 9.6), "amber"), ((6.35, 11, 6.8), (9.65, 13.65, 10.15), "gold"),
            ((6.65, 11.15, 10.05), (9.35, 13.2, 10.55), "light"),
            ((6.95, 12.24, 10.53), (7.65, 12.45, 10.64), "shade"),
            ((8.35, 12.24, 10.53), (9.05, 12.45, 10.64), "shade"),
            ((7.35, 11.45, 10.54), (8.65, 11.61, 10.61), "amber"),
            ((5.95, 11.55, 7.5), (6.45, 12.85, 9.25), "amber"), ((9.55, 11.55, 7.5), (10.05, 12.85, 9.25), "amber"),
            ((6.05, 13.2, 6.35), (9.95, 13.78, 10.25), "gold"),
            ((7, 13.7, 7.2), (9, 14.65, 9.35), "ivory"), ((7.55, 14.55, 7.65), (8.45, 15.3, 8.85), "light"),
            ((6.75, 12.9, 10.25), (7.05, 14, 10.6), "ivory"), ((8.95, 12.9, 10.25), (9.25, 14, 10.6), "ivory"),
            ((6.5, 7.3, 11), (7.75, 9.5, 11.85), "gold"), ((8.25, 7.3, 11), (9.5, 9.5, 11.85), "gold"),
            ((7.35, 9.25, 11.1), (8.65, 10.4, 11.8), "ivory"),
        ],
        "arm": [
            ((1.5, 0, 2), (14.5, 16, 14), "gold"), ((.5, 1.7, 1), (15.5, 4.3, 15), "amber"),
            ((.8, 11, 1.3), (15.2, 14, 14.7), "gold"), ((4.6, 5, 14), (11.4, 10.8, 15.05), "light"),
        ],
        "palm": [
            ((2.4, 2, 5), (13.6, 4.5, 11.5), "amber"), ((2.8, 4, 5.35), (12.8, 11.3, 11), "gold"),
            ((4.2, 5.6, 11), (11.4, 10.7, 11.6), "light"), ((5.9, 6.8, 11.6), (9.45, 9.8, 12), "ivory"),
            ((.6, 6.1, 6.15), (3.6, 10, 10.4), "gold"),
            ((3, 10.7, 5.85), (5, 14.4, 10.55), "gold"), ((5.55, 11, 5.85), (7.75, 16, 10.6), "gold"),
            ((8.3, 11, 5.85), (10.45, 15.4, 10.6), "gold"), ((11, 10.7, 5.85), (13, 14, 10.55), "gold"),
        ],
    }
    for low, high in (
        ((5.2, 17, 7.0), (10.8, 17.7, 7.65)), ((3.25, 15.5, 7.0), (5.45, 17.02, 7.65)),
        ((10.55, 15.5, 7.0), (12.75, 17.02, 7.65)), ((2.2, 11.45, 7.0), (3.25, 15.5, 7.65)),
        ((12.75, 11.45, 7.0), (13.8, 15.5, 7.65)), ((3.25, 10.55, 7.0), (4.7, 11.45, 7.65)),
        ((11.3, 10.55, 7.0), (12.75, 11.45, 7.65)),
    ):
        segments["body"].append((low, high, "light"))
    for part, pieces in segments.items():
        name = f"guanyin_{part}"
        elements = [
            {"from": low, "to": high, "faces": {
                side: {"texture": f"#{material}"} for side in ("north", "east", "south", "west", "up", "down")
            }}
            for low, high, material in pieces
        ]
        write_json(f"models/item/{name}.json", {"textures": materials, "elements": elements})
        write_json(f"items/{name}.json", {"model": {"type": "minecraft:model", "model": f"lightborn:item/{name}"}})


def spell_effects():
    """Original sprites and stepped models for Lightborn's spell displays."""
    eye = Image.new("RGBA", (48, 48))
    orb = Image.new("RGBA", (48, 48))
    for y in range(48):
        for x in range(48):
            dx, dy = (x - 23.5) / 23, (y - 23.5) / 23
            a, r = math.atan2(dy, dx), math.hypot(dx, dy)
            lens = abs(dx) ** 1.5 + abs(dy * 1.75) ** 1.35
            if lens < 1:
                crest = (1 + math.sin(dx * 15 - dy * 9)) / 2
                white = min(1, 1.3 - abs(dy) * 3 + crest * .3)
                edge = 1 - lens
                eye.putpixel((x, y), (int(132 + 123 * white), int(199 + 56 * white), 255,
                                      int(min(1, edge * 4) * (94 + 153 * crest))))
            if r < 1:
                swirl = (1 + math.sin(a * 4 - r * 21 + math.sin(a * 3))) / 2
                flare = max(0, 1 - r * 2.2)
                alpha = int((1 - r) * (65 + 185 * max(swirl * .65, flare)))
                orb.putpixel((x, y), (int(103 + 151 * flare), int(122 + 132 * flare), 255, alpha))
    for name, sprite in (("winter_eye", eye), ("storm_orb", orb)):
        save(sprite, f"textures/item/{name}.png")
        item_model(name, "minecraft:item/generated")

    for storm, name in ((True, "storm_aura"), (False, "frost_ripple")):
        disc = Image.new("RGBA", (128, 128))
        for y in range(128):
            for x in range(128):
                dx, dy = (x - 63.5) / 62, (y - 63.5) / 62
                a, r = math.atan2(dy, dx), math.hypot(dx, dy)
                if r > 1:
                    continue
                wobble = .013 * math.sin(a * 23) + .007 * math.sin(a * 43)
                edge = max(0, 1 - abs(r - .965 - wobble) * (32 if storm else 21))
                inner = max(0, 1 - abs(r - (.86 if storm else .75)) * 25)
                forks = max(0, math.cos(a * (17 if storm else 11) + r * 19)) ** 10
                alpha = min(244, int((12 if storm else 0) * (1 - r) + edge * 208
                                     + inner * (36 if storm else 91) + forks * r ** 4 * 48))
                color = (117 + int(112 * edge), 138 + int(96 * edge), 255) if storm else (168, 228, 255)
                disc.putpixel((x, y), (*color, alpha))
        save(disc, f"textures/item/{name}.png")
        item_model(name, "minecraft:item/generated")

    faces = {side: {"texture": "#material"} for side in ("north", "east", "south", "west", "up", "down")}
    shapes = {
        "bonestorm_spike": ("minecraft:block/bone_block_side", [
            ([5.5, 5.5, 0], [10.5, 10.5, 3]),
            ([6.2, 6.2, 3], [9.8, 9.8, 8]),
            ([6.8, 6.8, 8], [9.2, 9.2, 12.7]),
            ([7.5, 7.5, 12.7], [8.6, 8.6, 16]),
            ([5.3, 7.1, 3], [7.3, 9.3, 6]),
        ]),
        "frost_bomb_crystal": ("minecraft:block/blue_ice", [
            ([4.5, 0, 4.5], [11.5, 5, 11.5]),
            ([5, 5, 5], [11, 10, 11]),
            ([6, 10, 6], [10, 13.5, 10]),
            ([7, 13.5, 7], [9, 16, 9]),
            ([2.2, 1, 6], [6, 7.6, 9.8]),
            ([10, 1, 7], [13.6, 9.5, 10.6]),
        ]),
    }
    for name, (texture, pieces) in shapes.items():
        write_json(f"models/item/{name}.json", {"textures": {"material": texture, "particle": "#material"},
                   "elements": [{"from": low, "to": high, "faces": faces} for low, high in pieces]})
        write_json(f"items/{name}.json", {"model": {"type": "minecraft:model", "model": f"lightborn:item/{name}"}})


def frost_and_ember_projectiles():
    """White rime loops and a hot angular ember core, both facing the camera in game."""
    for warm, name in ((False, "frostbolt_core"), (True, "fusillade_ember")):
        sprite = Image.new("RGBA", (48, 48))
        for y in range(48):
            for x in range(48):
                u, v = (x - 23.5) / 23.5, (y - 23.5) / 23.5
                r, angle = math.hypot(u, v), math.atan2(v, u)
                if r >= 1:
                    continue
                if warm:
                    edge = .55 + .065 * math.sin(5 * angle + .4) + .05 * math.sin(3 * angle)
                    white = max(0, 1 - math.hypot(u + .07, v + .12) / .51)
                    rim = max(0, 1 - abs(r - edge) * 10)
                    alpha = int(min(1, max(0, (edge - r) * 17) + .62 * rim + .23 * (1 - r)) * 255)
                    color = (255, int(119 + 141 * white + 40 * rim), int(28 + 232 * white + 15 * rim))
                else:
                    halo = max(0, 1 - r)
                    white = max(0, 1 - (r / .49) ** 1.45)
                    curl = max(0, 1 - abs(r - .65 - .1 * math.sin(3 * angle + 3 * r)) * 17)
                    glints = max(0, math.cos(angle * 5 - r * 11)) ** 7 * halo
                    alpha = int(min(1, halo * .37 + white * .83 + curl * .67 + glints * .25) * 255)
                    color = (int(140 + 115 * white + 47 * curl), int(198 + 57 * white + 26 * curl), 255)
                sprite.putpixel((x, y), (*(min(255, k) for k in color), alpha))
        save(sprite, f"textures/item/{name}.png")
        item_model(name, "minecraft:item/generated")


# A small sun with four rays and four glints, for the chest's sides (owner, 2026-11-18: never draw runes).
SMALL_SUN = ["#.#.#", ".ooo.", "#ooo#", ".ooo.", "#.#.#"]
SUN = ["..#..#..", "...##...", ".#oooo#.", "##oooo##", "##oooo##", ".#oooo#.", "...##...", "..#..#.."]


# Chest of Light, made of flowing light (owner, 2026-11-16). Every face is an animated strip (CHEST_FRAMES frames,
# interpolated), drawn full-bright by the block model (light_emission 15): currents of white light stream up an amber
# body, a bright pulse runs round the gilt rim, the small suns and the big one breathe. Over it a translucent shell of rising
# wisps (sides) and a turning spiral (top); 26.x picks the translucent layer from the sprite's alpha, so no code is
# needed. Faces sit where the 14x14 chest samples them: sides rows 2-15, top/bottom 1-14, columns 1-14.
CHEST_FRAMES = 32
CHEST_DEEP, CHEST_BODY, CHEST_CREST = (238, 164, 58), (255, 216, 128), (255, 253, 240)
CHEST_GOLD, CHEST_GOLD_HI, CHEST_GOLD_LO = (232, 180, 64), (255, 236, 160), (176, 112, 30)


def _mix(a, b, t):
    t = max(0.0, min(1.0, t))
    return tuple(round(a[k] + (b[k] - a[k]) * t) for k in range(3))


def _flow(x, y, t, up=True):
    """0..1 brightness of the body's light currents: wavering ribbons whose crests travel up the face."""
    tau = 2 * math.pi
    sway = 0.18 * math.sin(tau * (y / 16 + t)) + 0.08 * math.sin(tau * (2 * y / 16 - t))
    ribbon = 0.5 + 0.5 * math.sin(tau * (2 * x / 16 + sway))
    rise = 0.5 + 0.5 * math.sin(tau * ((y / 16) + (t if up else -t)) * 1 + 2.1 * ribbon)
    return 0.55 * ribbon * rise + 0.45 * rise ** 3


def _rim_pulse(x, y, x0, y0, x1, y1, t):
    """Brightness of a pulse running clockwise round the rim, 0..1."""
    w, h = x1 - x0, y1 - y0
    if y == y0:
        d = x - x0
    elif x == x1:
        d = w + (y - y0)
    elif y == y1:
        d = w + h + (x1 - x)
    else:
        d = 2 * w + h + (y1 - y)
    per = 2 * (w + h)
    best = 0.0
    for head in (t, t + 0.5):  # two pulses, opposite each other
        gap = (d / per - head) % 1.0
        best = max(best, math.exp(-((min(gap, 1 - gap) * per) / 2.2) ** 2))
    return best


def _strip(draw):
    img = Image.new("RGBA", (16, 16 * CHEST_FRAMES), (0, 0, 0, 0))
    for f in range(CHEST_FRAMES):
        t = f / CHEST_FRAMES
        for y in range(16):
            for x in range(16):
                img.putpixel((x, f * 16 + y), draw(x, y, t))
    return img


def _anim(rel, frametime=2):
    path = ASSETS / (rel + ".mcmeta")
    path.write_text(json.dumps({"animation": {"frametime": frametime, "interpolate": True}}) + "\n", encoding="utf-8")


def chest_face(x0, y0, x1, y1, seam=None, glyph=None, radial=False):
    marks = {}
    if glyph:
        gx, gy, rows = glyph
        for j, row in enumerate(rows):
            for i, ch in enumerate(row):
                if ch != ".":
                    marks[(gx + i, gy + j)] = ch
    cx, cy = (x0 + x1) / 2, (y0 + y1) / 2

    def draw(x, y, t):
        if radial:  # rings of light washing outward from the sun
            r = math.hypot(x - cx, y - cy)
            ang = math.atan2(y - cy, x - cx)
            v = 0.5 + 0.5 * math.sin(2 * math.pi * (r / 5 - t) + 0.6 * math.sin(3 * ang + 2 * math.pi * t))
            v = 0.6 * v + 0.4 * v ** 4
        else:
            v = _flow(x, y, t)
        col = _mix(CHEST_DEEP, CHEST_BODY, v * 1.6) if v < 0.62 else _mix(CHEST_BODY, CHEST_CREST, (v - 0.62) / 0.38)
        breathe = 0.5 + 0.5 * math.sin(2 * math.pi * t)
        on_rim = (y in (y0, y1) and x0 <= x <= x1) or (x in (x0, x1) and y0 <= y <= y1)
        if on_rim:
            base = CHEST_GOLD_HI if y == y0 else CHEST_GOLD_LO if y == y1 else CHEST_GOLD
            col = _mix(base, CHEST_CREST, _rim_pulse(x, y, x0, y0, x1, y1, t))
        elif seam is not None and y in (seam, seam + 1) and x0 <= x <= x1:
            p = _rim_pulse(x, y0, x0, y0, x1, y1, t)  # the lid seam carries the top pulse along
            col = _mix(CHEST_GOLD_LO if y == seam else CHEST_GOLD_HI, CHEST_CREST, p)
        elif (x, y) in marks:
            col = _mix(CHEST_GOLD, CHEST_CREST, breathe) if marks[(x, y)] == "#" else _mix(CHEST_CREST, (255, 255, 255), breathe)
        return col + (255,)

    return draw


def _wisps(x, y, t):
    """The translucent shell over the sides: soft wisps of light rising, mostly clear."""
    tau = 2 * math.pi
    lane = 0.5 + 0.5 * math.sin(tau * (3 * x / 16 + 0.25 * math.sin(tau * (y / 16 + 2 * t))))
    climb = 0.5 + 0.5 * math.sin(tau * (y / 16 + 2 * t) + 1.3 * math.sin(tau * x / 16))
    a = lane ** 2 * climb ** 3
    # Crisp, near-opaque streaks: a translucent sprite only tints what is behind it and cannot add light, so soft
    # wisps read as grey smudges against dark walls; bright pixels with a thin soft edge read as light.
    if a < 0.30:
        return (0, 0, 0, 0)
    alpha = 150 if a < 0.38 else 240
    return _mix(CHEST_BODY, CHEST_CREST, 0.4 + a) + (alpha,)


def _spiral(x, y, t):
    """The translucent shell over the lid: three arms of light turning slowly round the sun."""
    r = math.hypot(x - 7.5, y - 7.5)
    ang = math.atan2(y - 7.5, x - 7.5)
    arm = 0.5 + 0.5 * math.sin(3 * ang + r * 0.9 - 2 * math.pi * t)
    a = arm ** 3 * min(1.0, r / 5)
    if a < 0.32:
        return (0, 0, 0, 0)
    alpha = 150 if a < 0.42 else 240
    return _mix(CHEST_BODY, CHEST_CREST, 0.4 + a) + (alpha,)


def light_chest():
    faces = {
        "light_chest_side": chest_face(1, 2, 14, 15, seam=6, glyph=(6, 9, SMALL_SUN)),
        "light_chest_front": chest_face(1, 2, 14, 15, seam=6),
        "light_chest_top": chest_face(1, 1, 14, 14, glyph=(4, 4, SUN), radial=True),
        "light_chest_shell": _wisps,
        "light_chest_shell_top": _spiral,
    }
    for name, draw in faces.items():
        save(_strip(draw), f"textures/block/{name}.png")
        _anim(f"textures/block/{name}.png")
    bottom = Image.new("RGBA", (16, 16), CHEST_GOLD_LO + (255,))
    save(bottom, "textures/block/light_chest_bottom.png")
    latch = Image.new("RGBA", (16, 16), CHEST_GOLD + (255,))
    for y in range(4):
        latch.putpixel((0, y), CHEST_GOLD_HI + (255,))
    latch.putpixel((1, 3), CHEST_GOLD_LO + (255,))
    save(latch, "textures/block/light_chest_latch.png")
    side = {"texture": "#side"}
    shell = {"texture": "#shell"}
    write_json("models/block/light_chest.json", {
        "parent": "minecraft:block/block",
        "ambientocclusion": False,
        "textures": {
            "particle": "lightborn:block/light_chest_side",
            "top": "lightborn:block/light_chest_top",
            "side": "lightborn:block/light_chest_side",
            "front": "lightborn:block/light_chest_front",
            "bottom": "lightborn:block/light_chest_bottom",
            "latch": "lightborn:block/light_chest_latch",
            "shell": "lightborn:block/light_chest_shell",
            "shell_top": "lightborn:block/light_chest_shell_top",
        },
        "elements": [
            {"from": [1, 0, 1], "to": [15, 14, 15], "light_emission": 15, "shade": False,
             "faces": {"north": {"texture": "#front"}, "south": side, "east": side, "west": side,
                       "up": {"texture": "#top"}, "down": {"texture": "#bottom", "cullface": "down"}}},
            {"from": [7, 7, 0], "to": [9, 11, 1], "light_emission": 15, "shade": False,
             "faces": {"north": {"uv": [0, 0, 2, 4], "texture": "#latch"},
                       "east": {"uv": [0, 0, 1, 4], "texture": "#latch"},
                       "west": {"uv": [0, 0, 1, 4], "texture": "#latch"},
                       "up": {"uv": [0, 0, 2, 1], "texture": "#latch"},
                       "down": {"uv": [0, 0, 2, 1], "texture": "#latch"}}},
            {"from": [0.5, 0, 0.5], "to": [15.5, 15, 15.5], "light_emission": 15, "shade": False,
             "faces": {"north": shell, "south": shell, "east": shell, "west": shell,
                       "up": {"texture": "#shell_top"}}},
        ],
    })


# Skill-tree backdrop: figured walnut planks (512 px, shown at 2 texels per GUI unit so it is 1:1 at GUI scale 2) and a
# carved, gilded rosette for the frame corners. Everything is periodic, so the planks tile with no visible seam.
def _periodic_noise(rng, n, scale, octaves=4, stretch=1.0):
    """Tileable fractal noise; stretch > 1 draws features out along x, like wood fibres."""
    import numpy as np
    out = np.zeros((n, n))
    amp, total = 1.0, 0.0
    fy, fx = np.meshgrid(np.fft.fftfreq(n), np.fft.fftfreq(n), indexing="ij")
    for o in range(octaves):
        cutoff = (2 ** o) / scale
        f = np.exp(-((fx * stretch) ** 2 + fy ** 2) / (2 * cutoff ** 2))
        layer = np.real(np.fft.ifft2(np.fft.fft2(rng.standard_normal((n, n))) * f))
        layer /= np.abs(layer).max() + 1e-9
        out += layer * amp
        total += amp
        amp *= 0.5
    return out / total


def tree_wood():
    # Owner, 2026-11-10: the figured planks (arches, knots, joints) had so many lines the tree looked blurry. Now one
    # calm dark-walnut surface: long, faint fibres and a slow drift in tone, nothing that draws a line.
    import numpy as np
    n = 512
    rng = np.random.default_rng(1913)
    drift = _periodic_noise(rng, n, 96, 2, stretch=3)
    fibre = _periodic_noise(rng, n, 6, 2, stretch=10)
    fine = _periodic_noise(rng, n, 2, 1, stretch=12)
    light = 0.5 + 0.10 * drift + 0.06 * fibre + 0.025 * fine
    light = np.clip(light, 0, 1)
    # Owner, same day: brighter. Mid-tone walnut, about twice the old light; the dark branch lines read better on it.
    ramp = np.array([(82, 55, 33), (98, 67, 41), (114, 79, 49), (130, 91, 57)], dtype=float)
    pos = light * (len(ramp) - 1)
    i0 = np.clip(np.floor(pos).astype(int), 0, len(ramp) - 2)
    f = (pos - i0)[..., None]
    rgb = ramp[i0] * (1 - f) + ramp[i0 + 1] * f
    img = np.dstack([np.clip(rgb, 0, 255).astype(np.uint8), np.full((n, n), 255, np.uint8)])
    save(Image.fromarray(img, "RGBA"), "textures/gui/tree_wood.png")


def tree_rosette():
    import numpy as np
    n = 64
    y, x = (np.mgrid[0:n, 0:n] + 0.5 - n / 2) / (n / 2)
    r, a = np.hypot(x, y), np.arctan2(y, x)
    petal_r = 0.62 + 0.18 * np.cos(8 * a)
    inner_r = 0.34 + 0.07 * np.cos(8 * a + np.pi / 8)
    h = np.zeros((n, n))
    h += np.clip((0.97 - r) * 30, 0, 1) * 0.35
    h -= np.clip(1 - np.abs(r - 0.86) * 28, 0, 1) * 0.25
    h += np.clip((petal_r - r) * 12, 0, 1) * (0.45 + 0.25 * np.cos(np.clip(r / petal_r, 0, 1) * np.pi))
    h -= np.clip(1 - np.abs(np.sin(8 * a)) * 6, 0, 1) * (r < petal_r) * (r > inner_r) * 0.18
    h += np.clip((inner_r - r) * 14, 0, 1) * 0.3
    gy, gx = np.gradient(h)
    shade = np.clip(0.6 + (-gx - gy) * 6, 0, 1)
    wood = np.array([(40, 22, 10), (110, 70, 38), (188, 138, 86)], dtype=float)
    pos = shade * 2
    i0 = np.clip(np.floor(pos).astype(int), 0, 1)
    f = (pos - i0)[..., None]
    rgb = wood[i0] * (1 - f) + wood[i0 + 1] * f
    gold = np.array([(150, 96, 20), (232, 180, 64), (255, 230, 140)], dtype=float)
    gp = np.clip(shade * 2.2 - 0.2, 0, 1.999)
    gi = np.floor(gp).astype(int)
    gf = (gp - gi)[..., None]
    grgb = gold[gi] * (1 - gf) + gold[gi + 1] * gf
    inlay = (np.abs(r - 0.86) < 0.035) | (r < 0.13) | ((np.abs(r - inner_r) < 0.03) & (r < 0.5))
    rgb = np.where(inlay[..., None], grgb, rgb)
    alpha = np.clip((1.0 - r) * n / 2, 0, 1) * 255
    img = np.dstack([np.clip(rgb, 0, 255), alpha]).astype(np.uint8)
    save(Image.fromarray(img, "RGBA"), "textures/gui/tree_rosette.png")


# Darkness zombie: vanilla's zombie skins shaded ash-black to dusk violet by brightness, eyes lit violet, plus an
# eyes-only layer the renderer draws full-bright (the way spiders' eyes glow). Vanilla eyes are exactly #1a1a1a.
DARK_RAMP = [(6, 4, 12), (20, 15, 34), (38, 30, 60), (62, 50, 92), (92, 78, 128)]
DARK_EYE, DARK_EYE_GLOW = (150, 110, 230), (226, 200, 255)


def darkness_zombie(zf):
    for src_name, out in (("zombie", "darkness_zombie"), ("zombie_baby", "darkness_zombie_baby")):
        src = read(zf, f"assets/minecraft/textures/entity/zombie/{src_name}.png")
        skin = gradient_map(src, DARK_RAMP)
        eyes = Image.new("RGBA", src.size, (0, 0, 0, 0))
        for y in range(src.height):
            for x in range(src.width):
                p = src.getpixel((x, y))
                if p[3] and p[:3] == (0x1a, 0x1a, 0x1a):
                    skin.putpixel((x, y), DARK_EYE + (255,))
                    eyes.putpixel((x, y), DARK_EYE_GLOW + (255,))
        save(skin, f"textures/entity/{out}.png")
        save(eyes, f"textures/entity/{out}_eyes.png")



# The other zombie kinds recolour skin, shirt and trousers separately, told apart by hue on vanilla's zombie skin
# (green skin, teal shirt, blue trousers; greys other than the eyes go with the trousers).
ZOMBIE_KINDS = {
    "vampire_zombie": {
        "skin": [(70, 64, 80), (118, 112, 128), (166, 160, 174), (204, 198, 210), (232, 228, 238)],
        "shirt": [(28, 4, 8), (66, 10, 18), (106, 18, 28), (146, 30, 40), (182, 50, 58)],
        "pants": [(10, 8, 12), (24, 20, 28), (40, 34, 44), (58, 50, 62), (78, 70, 82)],
        "eye": (200, 24, 32), "glow": (255, 80, 80),
    },
    "giant_zombie": {
        "skin": [(34, 38, 26), (58, 64, 42), (84, 92, 60), (110, 118, 80), (138, 144, 100)],
        "shirt": [(30, 18, 10), (58, 36, 20), (88, 56, 30), (118, 78, 44), (146, 102, 60)],
        "pants": [(22, 20, 18), (40, 36, 32), (60, 54, 48), (80, 72, 64), (100, 92, 82)],
        "eye": (232, 150, 40), "glow": None,
    },
}


def zombie_part(p):
    r, g, b = (c / 255 for c in p[:3])
    h, s, _ = colorsys.rgb_to_hsv(r, g, b)
    if s < 0.12:
        return "pants"
    h *= 360
    if 60 <= h < 160:
        return "skin"
    if 160 <= h < 210:
        return "shirt"
    return "pants"


def zombie_kind(zf, name, spec):
    for src_name, out in (("zombie", name), ("zombie_baby", f"{name}_baby")):
        src = read(zf, f"assets/minecraft/textures/entity/zombie/{src_name}.png")
        parts = {}
        for y in range(src.height):
            for x in range(src.width):
                p = src.getpixel((x, y))
                if p[3] and p[:3] != (0x1a, 0x1a, 0x1a):
                    parts.setdefault(zombie_part(p), []).append(lum(p))
        span = {k: (min(v), max(v)) for k, v in parts.items()}
        skin = Image.new("RGBA", src.size, (0, 0, 0, 0))
        eyes = Image.new("RGBA", src.size, (0, 0, 0, 0))
        for y in range(src.height):
            for x in range(src.width):
                p = src.getpixel((x, y))
                if not p[3]:
                    continue
                if p[:3] == (0x1a, 0x1a, 0x1a):
                    skin.putpixel((x, y), spec["eye"] + (255,))
                    if spec["glow"]:
                        eyes.putpixel((x, y), spec["glow"] + (255,))
                    continue
                part = zombie_part(p)
                lo, hi = span[part]
                skin.putpixel((x, y), ramp_at(spec[part], (lum(p) - lo) / max(1, hi - lo)) + (p[3],))
        save(skin, f"textures/entity/{out}.png")
        if spec["glow"]:
            save(eyes, f"textures/entity/{out}_eyes.png")



# Skeleton and spider kinds: vanilla's skin gradient-mapped, plus a full-bright eyes layer. Skeleton eye sockets are
# these four pixels on the head's front face; a skeleton kind with "cracks" also lights its brightest bone pixels.
SKELETON_EYES = [(9, 12), (10, 12), (13, 12), (14, 12)]
MONSTER_KINDS = {
    "ember_skeleton": ("skeleton/skeleton", [(12, 8, 6), (30, 20, 16), (52, 36, 28), (80, 56, 42), (110, 78, 56)],
                       (255, 150, 40), True),
    "deadeye_skeleton": ("skeleton/skeleton", [(36, 42, 54), (78, 88, 104), (132, 142, 158), (188, 196, 208), (232, 236, 244)],
                         (150, 236, 255), False),
    "weaver_spider": ("spider/spider", [(64, 60, 70), (122, 116, 128), (178, 172, 184), (216, 212, 222), (244, 242, 250)],
                      (200, 160, 255), False),
    "hunter_spider": ("spider/spider", [(28, 18, 8), (66, 42, 20), (112, 76, 36), (160, 114, 54), (206, 164, 92)],
                      (255, 196, 60), False),
}


def monster_kind(zf, name, src_path, ramp, glow, cracks):
    src = read(zf, f"assets/minecraft/textures/entity/{src_path}.png")
    skin = gradient_map(src, ramp)
    eyes = Image.new("RGBA", src.size, (0, 0, 0, 0))
    if src_path.startswith("skeleton"):
        lit = list(SKELETON_EYES)
        if cracks:
            top = max(lum(q) for q in src.get_flattened_data() if q[3])
            lit += [(x, y) for y in range(src.height) for x in range(src.width)
                    if src.getpixel((x, y))[3] and lum(src.getpixel((x, y))) >= top - 1]
        for x, y in lit:
            skin.putpixel((x, y), tuple(round(c * 0.8) for c in glow) + (255,))
            eyes.putpixel((x, y), glow + (255,))
    else:
        vanilla = read(zf, "assets/minecraft/textures/entity/spider/spider_eyes.png")
        for y in range(vanilla.height):
            for x in range(vanilla.width):
                q = vanilla.getpixel((x, y))
                if q[3]:
                    k = q[0] / 255
                    eyes.putpixel((x, y), tuple(round(c * (0.45 + 0.55 * k)) for c in glow) + (255,))
    save(skin, f"textures/entity/{name}.png")
    save(eyes, f"textures/entity/{name}_eyes.png")


# Spirit wolf: the tame wolf in pale spectral blue, and a glow layer drawn full-bright over it so it shines at night.
SPIRIT_RAMP = [(18, 44, 84), (44, 110, 170), (104, 186, 236), (184, 236, 255), (240, 252, 255)]


def spirit_wolf(zf):
    src = read(zf, "assets/minecraft/textures/entity/wolf/wolf_tame.png")
    skin = gradient_map(src, SPIRIT_RAMP)
    glow = Image.new("RGBA", src.size, (0, 0, 0, 0))
    for y in range(src.height):
        for x in range(src.width):
            p = skin.getpixel((x, y))
            if p[3]:
                glow.putpixel((x, y), tuple(round(c * 0.55) for c in p[:3]) + (255,))
    # Eyes: the wolf's two dark eye pixels on the face front ((5, 6) and (8, 6) on wolf_tame) light up white.
    for y in range(5, 8):
        for x in range(4, 10):
            if lum(src.getpixel((x, y))) < 40 and src.getpixel((x, y))[3]:
                skin.putpixel((x, y), (235, 255, 255, 255))
                glow.putpixel((x, y), (200, 250, 255, 255))
    save(skin, "textures/entity/spirit_wolf.png")
    save(glow, "textures/entity/spirit_wolf_glow.png")


# Spawn eggs (the Bestiary shows them as each kind's portrait): vanilla's egg for the base monster, recoloured.
EGGS = {
    "frostbitten_zombie": ("zombie", [(20, 42, 62), (55, 102, 135), (102, 165, 194), (184, 224, 239), (249, 254, 255)]),
    "mire_zombie": ("zombie", [(27, 30, 9), (64, 76, 25), (111, 133, 42), (176, 180, 69), (241, 224, 130)]),
    "dune_skeleton": ("skeleton", [(58, 38, 21), (114, 77, 39), (175, 131, 72), (226, 191, 132), (255, 237, 190)]),
    "canopy_spider": ("spider", [(20, 39, 21), (42, 84, 35), (91, 137, 45), (176, 198, 71), (246, 226, 108)]),
    "deep_stalker_spider": ("spider", [(12, 13, 26), (35, 32, 57), (72, 55, 88), (82, 149, 160), (171, 230, 222)]),
    "drowned_captain": ("zombie", [(10, 30, 39), (27, 66, 78), (57, 116, 127), (164, 159, 82), (246, 219, 124)]),
    "darkness_zombie": ("zombie", [(10, 6, 18), (30, 22, 48), (58, 46, 86), (98, 84, 132), (150, 136, 186)]),
    "vampire_zombie": ("zombie", [(40, 4, 10), (104, 16, 26), (158, 44, 54), (210, 170, 176), (244, 232, 236)]),
    "giant_zombie": ("zombie", [(22, 26, 16), (46, 54, 32), (76, 88, 54), (112, 122, 80), (156, 162, 112)]),
    "ember_skeleton": ("skeleton", [(16, 8, 4), (52, 26, 14), (120, 54, 18), (226, 120, 34), (255, 200, 90)]),
    "deadeye_skeleton": ("skeleton", [(30, 36, 50), (70, 82, 100), (126, 140, 160), (150, 236, 255), (236, 250, 255)]),
    "weaver_spider": ("spider", [(54, 50, 62), (110, 104, 120), (168, 162, 178), (200, 160, 255), (244, 240, 252)]),
    "hunter_spider": ("spider", [(26, 16, 6), (66, 42, 18), (122, 82, 36), (200, 150, 60), (255, 206, 90)]),
    "bat_zombie": ("bat", [(18, 26, 18), (44, 60, 40), (82, 104, 70), (140, 40, 40), (180, 200, 150)]),
    "shade_stalker": ("enderman", [(4, 2, 8), (20, 14, 32), (46, 36, 64), (104, 80, 150), (230, 220, 255)]),
    "lantern_moth": ("bat", [(40, 30, 26), (96, 76, 60), (150, 126, 98), (255, 160, 40), (255, 236, 150)]),
    "gorath": ("zombie", [(34, 19, 27), (80, 48, 61), (136, 90, 101), (203, 153, 140), (249, 218, 180)]),
    "maelis": ("spider", [(33, 14, 29), (86, 36, 72), (151, 64, 123), (216, 131, 185), (250, 214, 238)]),
    "brambleback": ("ravager", [(26, 32, 18), (57, 77, 32), (114, 148, 54), (189, 206, 107), (246, 234, 184)]),
    "asterion": ("blaze", [(62, 22, 17), (129, 55, 24), (206, 121, 43), (255, 186, 73), (255, 248, 171)]),
    "osskara": ("shulker", [(20, 29, 38), (50, 74, 80), (96, 109, 117), (87, 201, 185), (195, 255, 223)]),
    "rimeshell": ("turtle", [(18, 32, 46), (52, 92, 114), (120, 170, 190), (196, 236, 250), (250, 255, 255)]),
    "canopy_serpent": ("parrot", [(10, 40, 24), (20, 92, 54), (70, 176, 98), (236, 70, 56), (255, 220, 90)]),
    "castle_crab": ("turtle", [(46, 16, 14), (126, 38, 28), (214, 86, 58), (170, 172, 176), (236, 230, 214)]),
    "star_whale": ("glow_squid", [(16, 18, 44), (36, 48, 104), (82, 110, 180), (132, 226, 255), (255, 236, 152)]),
    "temple_mammoth": ("ravager", [(54, 34, 22), (126, 88, 52), (210, 170, 102), (248, 228, 162), (255, 150, 40)]),
    "elder_world_tree": ("sniffer", [(28, 22, 14), (44, 96, 36), (92, 168, 56), (226, 186, 56), (255, 246, 172)]),
    "eclipse_leviathan": ("ender_dragon", [(10, 6, 18), (44, 18, 56), (168, 42, 24), (248, 176, 42), (255, 248, 192)]),
    "cinder_mantis": ("blaze", [(18, 12, 20), (62, 42, 46), (186, 76, 26), (255, 164, 42), (255, 244, 178)]),
    "stained_seraph": ("allay", [(30, 32, 48), (112, 118, 148), (226, 62, 108), (96, 204, 255), (255, 244, 190)]),
    "forge_colossus": ("iron_golem", [(26, 24, 30), (88, 38, 26), (196, 132, 54), (255, 138, 28), (255, 248, 192)]),
    "coral_nautilus": ("nautilus", [(24, 28, 62), (48, 128, 136), (224, 126, 78), (255, 118, 178), (184, 252, 248)]),
    "astral_sentinel": ("warden", [(14, 20, 48), (58, 86, 164), (168, 174, 194), (96, 232, 255), (255, 238, 148)]),
    "astral_choir": ("allay", [(30, 26, 68), (156, 78, 232), (244, 148, 188), (132, 242, 255), (255, 250, 224)]),
    "terracotta_titan": ("iron_golem", [(70, 44, 30), (120, 50, 36), (210, 122, 60), (226, 172, 74), (255, 220, 80)]),
    "skyray": ("phantom", [(14, 30, 60), (40, 92, 150), (120, 186, 232), (220, 244, 255), (255, 255, 255)]),
    "lightkeeper": ("iron_golem", [(40, 20, 20), (140, 30, 30), (214, 70, 56), (246, 242, 232), (255, 250, 220)]),
    "harvest_wight": ("zombie", [(40, 24, 10), (120, 70, 20), (244, 150, 40), (246, 214, 120), (255, 246, 170)]),
    "hoarfrost_owl": ("parrot", [(60, 66, 78), (150, 160, 172), (236, 240, 248), (120, 220, 255), (255, 255, 255)]),
    "moth_queen": ("bat", [(20, 14, 44), (44, 32, 92), (128, 96, 186), (255, 200, 70), (252, 248, 240)]),
    "sun_scarab": ("silverfish", [(30, 24, 10), (60, 96, 40), (232, 196, 70), (255, 140, 30), (255, 250, 200)]),
    "foxfire": ("fox", [(60, 24, 10), (168, 70, 26), (236, 136, 58), (120, 220, 255), (252, 246, 236)]),
    "lamplighter": ("witch", [(10, 12, 12), (34, 38, 40), (78, 88, 80), (90, 220, 255), (236, 255, 255)]),
    "stormcrest_roc": ("parrot", [(20, 22, 34), (48, 58, 84), (118, 132, 164), (255, 220, 90), (255, 250, 220)]),
    "tidebell": ("glow_squid", [(20, 26, 70), (52, 60, 140), (110, 120, 220), (120, 240, 232), (236, 255, 255)]),
    "bloom_stag": ("goat", [(70, 40, 30), (150, 96, 58), (214, 162, 112), (255, 160, 200), (255, 236, 246)]),
    "last_scribe": ("witch", [(25, 17, 44), (59, 37, 82), (110, 68, 147), (169, 115, 207), (233, 206, 252)]),
    "bound_dragon": ("ender_dragon", [(46, 37, 32), (95, 83, 68), (166, 149, 111), (226, 198, 125), (255, 248, 217)]),
    # The mythology creatures (2026-12-22).
    "jiangshi": ("zombie", [(14, 20, 42), (40, 56, 100), (118, 146, 134), (196, 46, 34), (255, 232, 130)]),
    "minotaur": ("ravager", [(30, 16, 12), (80, 46, 28), (134, 82, 50), (176, 128, 64), (255, 150, 60)]),
    "kelpie": ("skeleton_horse", [(8, 12, 18), (26, 40, 50), (36, 82, 42), (92, 142, 66), (170, 255, 214)]),
    "jackal_judge": ("wither_skeleton", [(10, 10, 16), (36, 36, 52), (28, 66, 156), (222, 172, 60), (255, 236, 150)]),
    "thunder_drummer": ("blaze", [(60, 10, 12), (150, 32, 26), (200, 58, 40), (212, 216, 232), (255, 244, 150)]),
    "witch_hut": ("witch", [(30, 20, 14), (84, 58, 34), (150, 120, 58), (222, 164, 54), (255, 226, 130)]),
    "naglfar": ("drowned", [(24, 20, 24), (72, 64, 54), (142, 130, 100), (110, 28, 26), (160, 255, 236)]),
    "great_moai": ("iron_golem", [(44, 40, 36), (100, 94, 80), (156, 146, 124), (168, 72, 46), (150, 248, 236)]),
    "lamassu": ("camel", [(34, 36, 60), (34, 78, 158), (196, 168, 122), (240, 226, 196), (255, 224, 120)]),
    "world_turtle": ("turtle", [(26, 24, 18), (74, 56, 28), (74, 130, 60), (44, 136, 182), (255, 242, 176)]),
    "anansi": ("spider", [(14, 10, 18), (120, 18, 20), (26, 108, 56), (226, 166, 30), (255, 238, 170)]),
    "balors_eye": ("elder_guardian", [(28, 28, 34), (84, 88, 96), (150, 40, 14), (246, 130, 24), (255, 240, 190)]),
}


# World and Cosmic bosses' eggs shimmer like their mounted heads (world_boss_glow).
WORLD_EGGS = {
    "castle_crab",
    "star_whale",
    "temple_mammoth",
    "elder_world_tree",
    "eclipse_leviathan",
    "forge_colossus",
    "coral_nautilus",
    "astral_sentinel",
    "astral_choir",
    "naglfar",
    "great_moai",
    "lamassu",
    "world_turtle",
    "anansi",
    "balors_eye",
}


def spawn_eggs(zf):
    for name, (base, ramp) in EGGS.items():
        src = read(zf, f"assets/minecraft/textures/item/{base}_spawn_egg.png")
        egg = gradient_map(src, ramp)
        if name in WORLD_EGGS:
            sys.path.insert(0, str(Path(__file__).resolve().parent))
            import world_boss_glow

            save(world_boss_glow.shimmer(egg), f"textures/item/{name}_spawn_egg.png")
            world_boss_glow.mcmeta(ASSETS / f"textures/item/{name}_spawn_egg.png")
        else:
            save(egg, f"textures/item/{name}_spawn_egg.png")
        item_model(f"{name}_spawn_egg", "minecraft:item/generated")


def fire_staff():
    """A white-hot ember suspended between two sweeping flames above an obsidian grip."""
    sprite = Image.new("RGBA", (32, 32))
    d = ImageDraw.Draw(sprite)
    d.polygon([(1, 29), (2, 26), (15, 13), (20, 12), (21, 15), (5, 31), (2, 31)], fill=(35, 17, 29, 255))
    d.polygon([(3, 29), (14, 16), (19, 13), (19, 16), (5, 30)], fill=(91, 40, 41, 255))
    d.line([(3, 28), (11, 19), (17, 14)], fill=(165, 58, 46, 255), width=1)
    for band in ([(3, 25), (7, 29)], [(8, 20), (12, 24)], [(13, 15), (17, 19)]):
        d.line(band, fill=(219, 109, 45, 255), width=2)
        d.point(band[0], fill=(255, 202, 99, 255))

    left = [(16, 17), (11, 14), (7, 8), (8, 3), (11, 7), (12, 1),
            (15, 7), (14, 10), (18, 12), (20, 15)]
    right = [(18, 17), (22, 16), (28, 14), (31, 9), (31, 4), (28, 7),
             (28, 1), (25, 6), (23, 7), (24, 10), (20, 12)]
    for flame in (left, right):
        d.polygon(flame, fill=(153, 36, 40, 255), outline=(79, 22, 36, 255))
    d.polygon([(16, 15), (12, 13), (9, 8), (10, 6), (12, 9), (13, 4),
               (14, 8), (13, 11), (17, 12)], fill=(249, 86, 34, 255))
    d.polygon([(19, 16), (23, 12), (26, 10), (26, 6), (28, 4), (27, 9),
               (30, 7), (29, 11), (26, 14)], fill=(250, 103, 32, 255))
    d.line([(11, 10), (13, 12), (16, 13)], fill=(255, 179, 63, 255))
    d.line([(24, 12), (27, 10), (28, 8)], fill=(255, 186, 69, 255))

    d.polygon([(20, 2), (23, 7), (22, 11), (19, 14), (16, 10), (17, 6)],
              fill=(255, 149, 42, 255), outline=(177, 53, 34, 255))
    d.polygon([(20, 3), (21, 6), (22, 8), (20, 12), (18, 11), (17, 9)],
              fill=(255, 222, 100, 255))
    d.polygon([(20, 5), (21, 8), (20, 10), (18, 9)], fill=(255, 252, 212, 255))
    for pos, color in { (8, 0): (255, 168, 63, 220), (16, 2): (255, 215, 97, 255),
                        (24, 2): (255, 213, 100, 210), (6, 5): (254, 109, 48, 185),
                        (30, 15): (255, 226, 111, 220), (12, 16): (255, 173, 72, 255) }.items():
        sprite.putpixel(pos, color)
    return sprite


def school_staff_head(name):
    """School silhouettes at 32 px, built around the diagonal shared by held staffs."""
    sprite = Image.new("RGBA", (32, 32))
    d = ImageDraw.Draw(sprite)
    shaft, metal, gem, _, _ = STAFF_PAL[name]

    def shape(points, color, edge=None):
        d.polygon(points, fill=color + (255,), outline=None if edge is None else edge + (255,))

    def line(points, color, width=1):
        d.line(points, fill=color + (255,), width=width)

    shape([(1, 29), (2, 26), (15, 13), (19, 12), (21, 15), (5, 31), (2, 31)], shaft[0], (28, 22, 33))
    shape([(3, 29), (17, 14), (19, 14), (19, 16), (5, 30)], shaft[1])
    line([(3, 28), (17, 14)], shaft[2])
    for x, y in [(5, 26), (10, 21), (15, 16)]:
        line([(x - 1, y - 1), (x + 1, y + 1)], metal[1], 2)
        d.point((x - 1, y - 1), fill=metal[2] + (255,))

    if name == "ice_staff":
        # Three distinct, faceted crystals with an unmistakable frozen crown.
        for points in (
            [(15, 17), (12, 14), (8, 7), (14, 9), (17, 13)],
            [(16, 16), (16, 9), (22, 1), (23, 8), (20, 14), (18, 18)],
            [(18, 18), (22, 11), (30, 7), (28, 13), (23, 17)],
        ):
            shape(points, gem[1], gem[0])
        shape([(18, 13), (22, 2), (22, 8), (19, 15)], gem[2])
        shape([(22, 13), (29, 8), (26, 13), (21, 16)], gem[2])
        line([(10, 8), (14, 11), (16, 15)], gem[2])
        line([(22, 3), (20, 10), (18, 14)], gem[3])
    elif name == "earth_staff":
        # Massive basalt strata suspended across a deep fault, with a warm seam far inside.
        edge, deep, basalt, slate = (29, 25, 32), (56, 49, 59), (106, 97, 102), (151, 140, 131)
        shape([(10, 13), (10, 7), (13, 4), (18, 4), (20, 2), (26, 2), (30, 5), (31, 10),
               (27, 14), (23, 14), (21, 17), (14, 17)], deep, edge)
        shape([(11, 8), (14, 5), (18, 5), (21, 3), (26, 3), (29, 5), (27, 7), (22, 7),
               (19, 9), (15, 9), (13, 11)], slate)
        shape([(12, 12), (16, 11), (20, 11), (23, 9), (28, 9), (29, 8), (30, 9),
               (26, 13), (22, 13), (20, 16), (14, 16)], basalt, edge)
        line([(12, 11), (15, 10), (19, 10), (23, 8), (28, 8)], (226, 152, 72))
        line([(17, 10), (20, 10), (22, 9)], (255, 213, 131))
        line([(13, 13), (17, 13), (20, 12)], (79, 73, 80))
        line([(19, 5), (23, 4), (27, 4)], (198, 177, 151))
        shape([(14, 17), (18, 15), (21, 16), (18, 20), (15, 21), (13, 19)], (125, 91, 60), edge)
        shape([(8, 4), (9, 2), (12, 2), (13, 4), (11, 6), (9, 6)], basalt, edge)
    elif name == "nature_staff":
        # A living fork of dark wood, broad serrated leaves, and an open five-petal blossom.
        bark, moss, fern, lime = (58, 34, 25), (31, 86, 42), (62, 155, 69), (157, 217, 100)
        shape([(7, 25), (8, 21), (13, 17), (16, 16), (18, 11), (21, 9), (20, 14), (19, 18),
               (14, 20), (12, 23)], bark, (45, 31, 28))
        line([(9, 23), (12, 19), (16, 18), (18, 14), (21, 10)], (144, 94, 54), 2)
        shape([(17, 15), (12, 14), (10, 12), (9, 8), (7, 7), (11, 6), (13, 8),
               (15, 8), (18, 12)], fern, moss)
        shape([(20, 16), (23, 12), (27, 11), (30, 12), (31, 11), (30, 15), (27, 17), (22, 17)], fern, moss)
        shape([(20, 10), (16, 8), (15, 5), (15, 2), (18, 3), (21, 6), (22, 10)], fern, moss)
        line([(10, 8), (14, 11), (17, 13)], lime)
        line([(22, 16), (25, 14), (28, 13)], lime)
        line([(17, 4), (19, 7), (21, 9)], lime)
        petal, pale, blush = (255, 226, 197), (255, 247, 216), (208, 114, 101)
        for points in (
            [(21, 9), (19, 6), (20, 4), (22, 4), (23, 7)],
            [(22, 8), (22, 4), (24, 2), (26, 3), (27, 5), (25, 8)],
            [(23, 8), (28, 6), (31, 7), (31, 9), (28, 11), (24, 10)],
            [(23, 9), (27, 10), (28, 13), (26, 14), (23, 13), (21, 11)],
            [(22, 9), (21, 13), (18, 13), (16, 11), (17, 9), (20, 8)],
        ):
            shape(points, petal, blush)
        shape([(21, 8), (24, 7), (26, 9), (24, 11), (21, 10)], pale)
        d.point((23, 9), fill=(229, 161, 65, 255))
    elif name == "form_staff":
        # Two animal profiles joined along a bright seam: a wolf snout and a falcon beak.
        ink, bone, shade = (39, 26, 40), (247, 222, 168), (189, 146, 103)
        bronze, jade, crest = (171, 85, 55), (34, 108, 113), (103, 211, 188)
        shape([(11, 15), (12, 9), (14, 2), (17, 5), (20, 5), (23, 2), (25, 1), (24, 5),
               (28, 5), (30, 7), (31, 11), (28, 10), (27, 13), (24, 14), (20, 18), (16, 19),
               (12, 19), (10, 17)], ink)
        shape([(11, 15), (14, 10), (14, 4), (17, 7), (20, 6), (22, 9), (20, 13),
               (17, 15), (15, 17), (12, 17)], shade, ink)
        shape([(14, 13), (16, 9), (15, 6), (17, 8), (20, 7), (19, 11), (17, 13), (12, 16)], bone)
        line([(13, 17), (16, 17), (18, 14), (19, 12)], bronze, 2)
        d.point((17, 10), fill=(250, 148, 65, 255))
        shape([(20, 15), (20, 10), (22, 6), (24, 4), (24, 7), (28, 6), (30, 9),
               (27, 9), (26, 12), (23, 13), (21, 16)], jade)
        line([(20, 14), (22, 9), (25, 7), (28, 7)], crest, 2)
        d.point((25, 9), fill=(226, 255, 196, 255))
        shape([(14, 19), (16, 17), (17, 20), (15, 22)], bronze, ink)
    elif name == "diamond_storm_staff":
        # Unequal twin copper electrodes frame a bright, angular lightning bolt.
        shape([(16, 17), (13, 12), (13, 8), (16, 7), (16, 11), (20, 15)], metal[1], metal[0])
        shape([(19, 17), (25, 14), (27, 9), (30, 8), (30, 13), (25, 17), (22, 18)], metal[1], metal[0])
        line([(14, 10), (15, 13), (17, 15)], metal[2])
        line([(28, 10), (27, 13), (24, 16)], metal[2])
        shape([(22, 1), (29, 1), (24, 6), (28, 6), (18, 17), (21, 10), (17, 10)], gem[1], gem[0])
        shape([(23, 2), (27, 2), (22, 8), (25, 8), (20, 14), (22, 9), (19, 9)], gem[2])
        line([(23, 3), (21, 7), (23, 7), (21, 10)], gem[3])
    elif name == "arcane_staff":
        # An astrolabe with separate gold registration marks and a floating violet focus.
        d.ellipse((13, 2, 30, 18), outline=metal[0] + (255,), width=3)
        d.ellipse((14, 3, 29, 17), outline=metal[2] + (255,), width=1)
        d.arc((12, 1, 31, 18), 28, 133, fill=gem[2] + (255,), width=2)
        d.arc((12, 1, 31, 18), 209, 320, fill=gem[1] + (255,), width=2)
        shape([(21, 5), (25, 9), (23, 13), (19, 13), (17, 9)], gem[1], gem[0])
        shape([(21, 6), (24, 9), (21, 12), (19, 9)], gem[2])
        d.point((21, 8), fill=gem[3] + (255,))
        for x, y in [(15, 5), (26, 4), (29, 11), (17, 15)]:
            d.rectangle((x, y, x + 1, y + 1), fill=(253, 206, 121, 255))
    elif name == "hex_staff":
        # Black prongs clutch a crimson curse eye and a trail of hanging runes.
        shape([(14, 17), (12, 12), (13, 7), (17, 3), (21, 1), (18, 7), (16, 10),
               (16, 14), (19, 15), (22, 13), (24, 6), (27, 4), (31, 5), (27, 8),
               (27, 13), (24, 17), (19, 19)], metal[0], (26, 15, 28))
        line([(15, 11), (15, 8), (19, 4)], metal[2])
        line([(21, 16), (24, 13), (25, 8), (28, 6)], metal[1], 2)
        shape([(17, 10), (20, 7), (23, 7), (25, 9), (23, 12), (20, 13)], gem[1], gem[0])
        line([(18, 10), (21, 8), (24, 9)], gem[2])
        line([(22, 8), (21, 11)], gem[3])
        line([(24, 16), (24, 19), (22, 21)], gem[1])
    else:  # Travel
        # A mint portal with an open center, directional needle and swept wings.
        d.ellipse((14, 2, 30, 16), outline=metal[0] + (255,), width=3)
        d.arc((14, 2, 30, 16), 37, 183, fill=gem[2] + (255,), width=2)
        d.arc((14, 2, 30, 16), 212, 350, fill=gem[1] + (255,), width=2)
        shape([(19, 13), (22, 6), (27, 5), (25, 10)], gem[2], gem[0])
        line([(20, 12), (24, 8), (26, 6)], gem[3])
        shape([(17, 14), (13, 11), (8, 10), (11, 15), (16, 17), (19, 17)], metal[1], metal[0])
        shape([(23, 14), (26, 12), (31, 11), (29, 15), (25, 17)], metal[1], metal[0])
        line([(10, 12), (13, 13), (17, 16)], gem[2])
        line([(25, 15), (29, 13)], gem[2])
    return sprite


def school_staff_effects():
    """Animate the actual item atlas sprites so the effects work in-hand and in menus."""
    revised = {"arcane_staff", "earth_staff", "nature_staff", "form_staff", "hex_staff", "travel_staff",
               "diamond_storm_staff", "ice_staff"}
    bases = {name: school_staff_head(name) if name in revised else staff(name) for name in STAFF_ART}
    bases["ashbringer"] = fire_staff()
    bases["simple_staff"] = simple_staff()
    bases["light_staff"] = runpy.run_path(str(Path(__file__).with_name("make_light_gear.py")))["staff"]()
    frames, supersample = 64, 8
    for name, base in bases.items():
        color = STAFF_PAL[name][3] if name in STAFF_PAL else (255, 183, 82)
        base = base.resize((32, 32), Image.Resampling.NEAREST)
        strip = Image.new("RGBA", (32, 32 * frames))
        for frame in range(frames):
            sprite = base.copy()
            fx = Image.new("RGBA", (32 * supersample, 32 * supersample))
            d = ImageDraw.Draw(fx)
            count = 2 if name == "simple_staff" else 4
            for i in range(count):
                # Every mote completes a closed orbit at constant opacity. Supersampling keeps its
                # coverage continuous as it crosses the edges of a texture pixel.
                angle = (frame / frames + i / count) * math.tau
                x = 20.5 + 8.25 * math.cos(angle)
                y = 8.5 + 4.6 * math.sin(angle) + 1.9 * math.cos(angle)

                def points(offsets):
                    return [(round((x + dx) * supersample), round((y + dy) * supersample)) for dx, dy in offsets]  # noqa: B023 - used within this pass of the loop

                def stroke(offsets, ink=color, width=.7):
                    d.line(points(offsets), fill=ink + (190,), width=round(width * supersample))  # noqa: B023 - used within this pass of the loop

                def dot(offset=(0, 0), ink=color, radius=.6):
                    dx, dy = offset
                    d.ellipse(points([(dx - radius, dy - radius), (dx + radius, dy + radius)]), fill=ink + (190,))  # noqa: B023 - used within this pass of the loop

                if name == "ashbringer":
                    stroke([(-.5, 1), (0, 0), (.55, -.9)], (255, 152, 52))
                    dot((.05, -.25), (255, 219, 130), .47)
                elif name == "ice_staff":
                    stroke([(-1, 0), (1, 0)])
                    stroke([(0, -1), (0, 1)])
                    dot(ink=(234, 255, 255), radius=.4)
                elif name == "diamond_storm_staff":
                    stroke([(.75, -1.1), (-.65, 0), (.45, 0), (-.55, 1.2)], (192, 225, 255))
                elif name == "earth_staff":
                    d.polygon(points([(-1, -.15), (-.2, -1), (1.15, -.3), (.55, .95)]), fill=(204, 144, 88, 190))
                    dot(ink=(245, 192, 121), radius=.35)
                elif name in ("arcane_staff", "work_staff"):
                    stroke([(-1, .5), (-.2, -.6), (.8, .3)])
                    dot((.8, -.5), (255, 238, 218), .42)
                elif name == "travel_staff":
                    stroke([(-1.45, .4), (-.65, -.25), (.45, -.4), (1.25, -.05)])
                    dot((.6, -.33), (235, 255, 250), .38)
                elif name in ("hex_staff", "summon_staff"):
                    stroke([(0, -1.0), (0, .9)])
                    dot((-.38, .03), (252, 216, 242), .47)
                elif name in ("nature_staff", "form_staff"):
                    hue = (153, 222, 114) if name == "nature_staff" else ((237, 154, 95) if i % 2 == 0 else (113, 217, 191))
                    d.polygon(points([(-1.05, .62), (-.45, -.57), (1.05, -.65), (.5, .53)]), fill=hue + (190,))
                else:
                    dot(radius=.52)
                    if name != "simple_staff":
                        stroke([(-.85, 0), (.85, 0)], width=.46)
                        stroke([(0, -.85), (0, .85)], width=.46)
                        dot(ink=(255, 242, 207), radius=.45)
            sprite.alpha_composite(fx.resize((32, 32), Image.Resampling.LANCZOS))
            strip.paste(sprite, (0, frame * 32))
        save(strip, f"textures/item/{name}.png")
        write_json(f"textures/item/{name}.png.mcmeta", {"animation": {"frametime": 1, "interpolate": True}})


def eclipse_tome():
    eclipse = ((40, 26, 71), (160, 111, 217), (239, 217, 255), [".##..", "#o...", "#o...", "#o...", ".##.."])
    save(tome(*eclipse), "textures/item/tome_eclipse.png")
    save(open_tome(*eclipse), "textures/item/tome_eclipse_open.png")
    tome_models("tome_eclipse")


def simple_staff():
    """The starting staff, 32 px like the Light staff: a long gnarled walking staff of dark ash wood, its head bent
    into a crook that cradles a small pale stone, a leather grip bound at hand height, knots along the shaft and an
    iron-shod foot. Drawn pixel by pixel with a lit upper edge and a shaded lower edge, like vanilla's tools."""
    import math
    img = Image.new("RGBA", (32, 32))
    px = img.load()
    OUT, DARK, MID, LIGHT, SHINE = (30, 19, 12), (74, 48, 29), (112, 76, 45), (150, 108, 66), (186, 146, 96)

    def put(x, y, c):
        if 0 <= x < 32 and 0 <= y < 32:
            px[x, y] = c + (255,) if len(c) == 3 else c

    # Shaft: from the foot (bottom left) up to the crook's neck, a slight wander so it reads as grown wood.
    shaft = []
    for i in range(0, 23):
        t = i / 22
        x = 3 + i
        y = 28 - i + round(math.sin(t * 5.5) * 0.6)
        shaft.append((x, y))
    for x, y in shaft:  # outline, then body, then light
        for dx, dy in ((-1, 0), (1, 0), (0, -1), (0, 1), (-1, -1), (1, 1), (1, -1), (-1, 1)):
            put(x + dx, y + dy, OUT)
    for x, y in shaft:
        put(x, y, MID)
        put(x + 1, y, DARK)
        put(x, y + 1, DARK)
        put(x - 1, y, LIGHT)
        put(x, y - 1, LIGHT)
    for x, y in shaft[2:-3:3]:
        put(x - 1, y, SHINE)
    # Knots: darker rings with a lit lip.
    for k in (6, 15):
        x, y = shaft[k]
        put(x, y, DARK)
        put(x + 1, y - 1, OUT)
        put(x - 1, y + 1, OUT)
        put(x - 1, y - 1, SHINE)
    # Leather grip bound at hand height: alternating wraps.
    for k in range(9, 13):
        x, y = shaft[k]
        c1, c2 = ((96, 58, 36), (140, 92, 58)) if k % 2 else ((70, 40, 24), (118, 76, 46))
        put(x, y, c1)
        put(x - 1, y, c2)
        put(x, y - 1, c2)
        put(x + 1, y, (52, 30, 18))
        put(x, y + 1, (52, 30, 18))
    # Iron-shod foot.
    for k in range(0, 2):
        x, y = shaft[k]
        put(x, y, (120, 124, 130))
        put(x - 1, y, (178, 182, 188))
        put(x, y - 1, (178, 182, 188))
        put(x + 1, y, (70, 72, 78))
        put(x, y + 1, (70, 72, 78))
    put(2, 30, (44, 44, 50))
    # The crook: the wood curls back over in a hook (an arc around a centre above and left of the neck).
    cx, cy, r = 24.5, 6.5, 4.2
    arc = []
    for a in range(-40, 230, 6):
        rad = math.radians(a)
        arc.append((round(cx + math.cos(rad) * r), round(cy - math.sin(rad) * r)))
    arc = list(dict.fromkeys(arc))
    for x, y in arc:
        for dx, dy in ((-1, 0), (1, 0), (0, -1), (0, 1), (-1, -1), (1, 1), (1, -1), (-1, 1)):
            if px[min(31, max(0, x + dx)), min(31, max(0, y + dy))][3] == 0:
                put(x + dx, y + dy, OUT)
    for x, y in arc:
        put(x, y, MID)
    for x, y in arc:
        # light on the outer, upper side of the curl; shade inside
        if y <= cy:
            put(x, y - 1 if px[x, max(0, y - 1)][:3] != OUT else y, LIGHT)
    for x, y in arc[::4]:
        put(x, y, SHINE if y < cy else DARK)
    # A curled tip ending in a small bud.
    tx, ty = arc[-1]
    put(tx, ty + 1, DARK)
    put(tx + 1, ty + 1, MID)
    # The stone the crook cradles: pale quartz with a warm glint.
    for (x, y), c in {
        (24, 6): (226, 220, 204), (25, 6): (204, 196, 178), (24, 7): (196, 186, 166), (25, 7): (168, 156, 136),
        (23, 7): (232, 226, 212), (24, 5): (246, 240, 226),
    }.items():
        put(x, y, c)
    for x, y in ((23, 6), (26, 6), (24, 8), (25, 8), (26, 7), (23, 8), (25, 5), (23, 5)):
        if px[x, y][3] == 0:
            put(x, y, OUT)
    put(24, 5, (255, 248, 230))
    return img


def phase6_assets(zf):
    from PIL import ImageDraw

    save(simple_staff(), "textures/item/simple_staff.png"); item_model("simple_staff", "minecraft:item/handheld")

    data_root = ROOT / "src/main/resources/data/lightborn"
    # The Book of Souls has no recipe: every player is given it once.
    # Every variant keeps its vanilla body's ingredient drops, in addition to Lightborn's rolled rewards.
    bodies = {"darkness_zombie": "zombie", "vampire_zombie": "zombie", "giant_zombie": "zombie",
              "ember_skeleton": "skeleton", "deadeye_skeleton": "skeleton", "weaver_spider": "spider", "hunter_spider": "spider",
              "frostbitten_zombie": "zombie", "mire_zombie": "zombie", "dune_skeleton": "skeleton",
              "canopy_spider": "spider", "deep_stalker_spider": "spider", "drowned_captain": "drowned"}
    for variant, body in bodies.items():
        target = data_root / f"loot_table/entities/{variant}.json"
        target.parent.mkdir(parents=True, exist_ok=True)
        target.write_bytes(zf.read(f"data/minecraft/loot_table/entities/{body}.json"))

    language = ASSETS / "lang/en_us.json"
    entries = json.loads(language.read_text(encoding="utf-8"))
    names = {"frostbitten_zombie": "Frostbitten Zombie", "mire_zombie": "Mire Zombie", "dune_skeleton": "Dune Skeleton",
             "canopy_spider": "Canopy Spider", "deep_stalker_spider": "Deep Stalker Spider", "drowned_captain": "Drowned Captain"}
    for kind, name in names.items():
        entries[f"entity.lightborn.{kind}"] = name
        entries[f"item.lightborn.{kind}_spawn_egg"] = f"{name} Spawn Egg"
    entries["item.lightborn.tome_souls"] = "Book of Souls"
    entries["item.lightborn.simple_staff"] = "Simple Staff"
    language.write_text(json.dumps(entries, ensure_ascii=False, indent=2) + "\n", encoding="utf-8")


    for name, ramp in (("frostbitten_zombie", [(24, 42, 64), (55, 101, 131), (111, 172, 194), (214, 238, 245), (255, 255, 255)]),
                       ("mire_zombie", [(23, 29, 11), (55, 71, 24), (99, 118, 40), (163, 166, 68), (218, 211, 124)])):
        for source, suffix in (("zombie", ""), ("zombie_baby", "_baby")):
            img = gradient_map(read(zf, f"assets/minecraft/textures/entity/zombie/{source}.png"), ramp)
            d = ImageDraw.Draw(img)
            if name == "frostbitten_zombie":
                d.line([(8, 9), (12, 10), (10, 13), (14, 15)], fill=(205, 250, 255), width=1)
                d.line([(20, 21), (27, 21), (25, 23), (22, 23)], fill=(235, 251, 255), width=1)
                for x in (21, 24, 27): d.line([(x, 25), (x + 1, 28), (x, 31)], fill=(162, 220, 239))
                eyes_color = (225, 255, 255)
            else:
                d.line([(8, 8), (9, 11), (8, 14)], fill=(29, 49, 17), width=2)
                for x in (20, 23, 26): d.line([(x, 20), (x + 1, 25), (x, 30)], fill=(77, 124, 32))
                for x, y in ((11, 9), (14, 13), (22, 24), (25, 29)): d.rectangle((x, y, x + 1, y + 1), fill=(218, 169, 56))
                eyes_color = (244, 219, 89)
            eyes = Image.new("RGBA", img.size)
            for x in (9, 13):
                if img.height > 12:
                    img.putpixel((x, 12), eyes_color + (255,)); eyes.putpixel((x, 12), eyes_color + (255,))
            save(img, f"textures/entity/{name}{suffix}.png")
            save(eyes, f"textures/entity/{name}{suffix}_eyes.png")

    sand = [(62, 40, 23), (116, 80, 42), (173, 129, 77), (223, 189, 138), (255, 239, 199)]
    img = gradient_map(read(zf, "assets/minecraft/textures/entity/skeleton/skeleton.png"), sand)
    d = ImageDraw.Draw(img)
    d.rectangle((8, 8, 15, 10), fill=(232, 205, 160)); d.line((8, 9, 15, 9), fill=(149, 105, 61))
    for y in (20, 24, 28): d.line((20, y, 27, y + 2), fill=(238, 213, 168))
    d.rectangle((12, 13, 15, 14), fill=(110, 72, 40))
    eyes = Image.new("RGBA", img.size)
    for x in (9, 10, 13, 14): eyes.putpixel((x, 12), (255, 211, 105, 255))
    save(img, "textures/entity/dune_skeleton.png"); save(eyes, "textures/entity/dune_skeleton_eyes.png")

    for name, ramp in (("canopy_spider", [(17, 35, 16), (39, 74, 28), (76, 120, 39), (134, 167, 52), (213, 207, 96)]),
                       ("deep_stalker_spider", [(10, 11, 23), (25, 24, 43), (47, 38, 64), (76, 62, 99), (125, 97, 145)])):
        img = gradient_map(read(zf, "assets/minecraft/textures/entity/spider/spider.png"), ramp)
        d = ImageDraw.Draw(img)
        if name == "canopy_spider":
            for x in (4, 12, 20, 28):
                d.line([(x, 18), (x + 4, 22), (x, 26)], fill=(191, 187, 70), width=1)
                d.polygon([(x, 18), (x + 5, 18), (x + 3, 21)], fill=(49, 102, 32))
            eye_color = (242, 216, 101)
        else:
            for x in (4, 12, 20, 28): d.line([(x, 18), (x + 3, 20), (x + 1, 23)], fill=(64, 155, 162))
            eye_color = (118, 224, 220)
        eyes = read(zf, "assets/minecraft/textures/entity/spider/spider_eyes.png")
        for y in range(eyes.height):
            for x in range(eyes.width):
                if eyes.getpixel((x, y))[3] > 0:
                    eyes.putpixel((x, y), eye_color + (255,)); img.putpixel((x, y), eye_color + (255,))
        save(img, f"textures/entity/{name}.png"); save(eyes, f"textures/entity/{name}_eyes.png")

    img = gradient_map(read(zf, "assets/minecraft/textures/entity/zombie/drowned.png"),
                       [(11, 30, 39), (24, 57, 73), (44, 99, 111), (96, 162, 164), (179, 217, 200)])
    d = ImageDraw.Draw(img)
    d.rectangle((8, 8, 15, 9), fill=(42, 48, 60)); d.line((8, 10, 15, 10), fill=(220, 181, 79))
    d.rectangle((20, 20, 27, 31), fill=(32, 47, 66)); d.line((23, 20, 23, 30), fill=(208, 168, 72))
    d.rectangle((16, 29, 39, 30), fill=(161, 124, 55))
    for x, y in ((9, 14), (14, 15), (21, 23), (26, 27)): d.rectangle((x, y, x + 1, y + 1), fill=(194, 214, 179))
    save(img, "textures/entity/drowned_captain.png")



# Merged monsters (owner, 2026-11-15). Rotting zombie flesh for both; red eyes that glow.
ROT = [(18, 30, 18), (38, 62, 34), (66, 98, 54), (96, 132, 76), (138, 170, 106)]
RAGS = [(14, 40, 52), (24, 74, 92), (40, 112, 130), (64, 150, 166), (110, 190, 196)]
EYE_RED = (255, 62, 44)


def merged_monsters(zf):
    """The bat zombie: skin, glowing eyes, egg, name and drops (the spider zombie was deleted, owner 2026-11-18)."""
    import random
    rnd = random.Random(1511)
    # Bat zombie: rot-green fur, wing membranes gone grey-green and torn through, burning red eyes.
    bat = read(zf, "assets/minecraft/textures/entity/bat/bat.png")
    skin = gradient_map(bat, ROT)
    eyes = Image.new("RGBA", bat.size, (0, 0, 0, 0))
    for y in range(bat.height):
        for x in range(bat.width):
            q = bat.getpixel((x, y))
            if not q[3]:
                continue
            if q[2] > q[1] + 12 and q[0] > 60:  # vanilla's violet eye and ear-lining pixels
                if y < 16 and x < 12:
                    skin.putpixel((x, y), (200, 40, 30, 255))
                    eyes.putpixel((x, y), EYE_RED + (255,))
            elif x >= 12 and rnd.random() < .07:  # tears in the wings
                skin.putpixel((x, y), (0, 0, 0, 0))
    save(skin, "textures/entity/bat_zombie.png")
    save(eyes, "textures/entity/bat_zombie_eyes.png")

    for kind in ("bat_zombie",):
        base, ramp = EGGS[kind]
        save(gradient_map(read(zf, f"assets/minecraft/textures/item/{base}_spawn_egg.png"), ramp),
             f"textures/item/{kind}_spawn_egg.png")
        item_model(f"{kind}_spawn_egg", "minecraft:item/generated")
    language = ASSETS / "lang/en_us.json"
    entries = json.loads(language.read_text(encoding="utf-8"))
    for kind, name in (("bat_zombie", "Bat Zombie"),):
        entries[f"entity.lightborn.{kind}"] = name
        entries[f"item.lightborn.{kind}_spawn_egg"] = f"{name} Spawn Egg"
    language.write_text(json.dumps(entries, ensure_ascii=False, indent=2) + "\n", encoding="utf-8")
    # Drops: a bat zombie only rotten flesh.
    data_root = ROOT / "src/main/resources/data/lightborn/loot_table/entities"
    data_root.mkdir(parents=True, exist_ok=True)

    def pool(item, lo, hi, looting=True, chance=None):
        entry = {"type": "minecraft:item", "name": item, "functions": [
            {"function": "minecraft:set_count", "count": {"type": "minecraft:uniform", "min": lo, "max": hi}}]}
        if looting:
            entry["functions"].append({"function": "minecraft:enchanted_count_increase", "enchantment": "minecraft:looting",
                                       "count": {"type": "minecraft:uniform", "min": 0, "max": 1}})
        p = {"rolls": 1, "entries": [entry]}
        if chance:
            p["conditions"] = [{"condition": "minecraft:killed_by_player"},
                               {"condition": "minecraft:random_chance", "chance": chance}]
        return p

    for kind, pools in (
            ("bat_zombie", [pool("minecraft:rotten_flesh", 0, 1)]),):
        (data_root / f"{kind}.json").write_text(json.dumps({"type": "minecraft:entity", "pools": pools,
                                                            "random_sequence": f"lightborn:entities/{kind}"}, indent=2) + "\n",
                                                encoding="utf-8")


def refill_models():
    """Rimewyrm (Frost) and Astral Sigil (Arcane), 2026-12-11: each look its own.

    Rimewyrm: an ice serpent, a horned head and diamond body segments, all facing +Z (forward), +Y up.
    Astral Sigil: two runic circles drawn as textures, and a pillar of violet light."""
    sides = ("north", "east", "south", "west", "up", "down")

    def model(name, textures, pieces):
        elements = []
        for piece in pieces:
            lo, hi, tex = piece[:3]
            el = {"from": lo, "to": hi, "faces": {s: {"texture": "#" + tex} for s in sides}}
            if len(piece) > 3:
                el["rotation"] = piece[3]
            if tex in ("eye", "core", "sheath"):
                el["shade"] = False
            elements.append(el)
        first = next(iter(textures))
        write_json(f"models/item/{name}.json", {"textures": {**textures, "particle": "#" + first}, "elements": elements})
        write_json(f"items/{name}.json", {"model": {"type": "minecraft:model", "model": f"lightborn:item/{name}"}})

    ice = {"ice": "minecraft:block/packed_ice", "deep": "minecraft:block/blue_ice", "snow": "minecraft:block/snow",
           "eye": "minecraft:block/light_blue_concrete"}  # one atlas per model: block textures only

    def tilt(x, y, z, angle, axis="x"):
        return {"origin": [x, y, z], "axis": axis, "angle": angle}

    model("rimewyrm_head", ice, [
        ([4, 5, 1], [12, 11, 10], "ice"),                       # skull
        ([5, 5.5, 10], [11, 9.5, 16], "ice"),                   # snout
        ([5.3, 3, 8], [10.7, 5, 15.5], "deep", tilt(8, 5, 8, -22.5)),   # lower jaw, hanging open
        ([5.6, 4.2, 14], [6.6, 5.6, 15.4], "snow"), ([9.4, 4.2, 14], [10.4, 5.6, 15.4], "snow"),  # fangs
        ([3.7, 8.4, 9], [4.4, 9.6, 10.6], "eye"), ([11.6, 8.4, 9], [12.3, 9.6, 10.6], "eye"),
        ([4.4, 10, -3], [6, 11.6, 4], "deep", tilt(5.2, 10.8, 4, 22.5)),     # horns swept back
        ([10, 10, -3], [11.6, 11.6, 4], "deep", tilt(10.8, 10.8, 4, 22.5)),
        ([7.4, 11, 2], [8.6, 14, 6], "snow", tilt(8, 11, 4, -22.5)),         # crest
        ([2.5, 6, 3], [4, 8, 8], "deep"), ([12, 6, 3], [13.5, 8, 8], "deep"),  # cheek frills
    ])
    model("rimewyrm_body", ice, [
        ([4.5, 4.5, 2], [11.5, 11.5, 14], "ice"),
        ([5.5, 3.5, 3], [10.5, 4.5, 13], "snow"),                             # pale belly
        ([7.3, 11, 4], [8.7, 15, 10], "deep", tilt(8, 11, 7, -22.5)),         # dorsal fin
        ([1.5, 7, 5], [4.5, 8, 11], "deep", tilt(4.5, 7.5, 8, 22.5, "z")),   # side fins
        ([11.5, 7, 5], [14.5, 8, 11], "deep", tilt(11.5, 7.5, 8, -22.5, "z")),
    ])
    model("rimewyrm_tail", ice, [
        ([6, 6, 4], [10, 10, 14], "ice"), ([7, 7, -2], [9, 9, 4], "deep"),
        ([7.5, 9, 0], [8.5, 14, 6], "snow", tilt(8, 9, 3, 22.5)),             # tail fan
        ([7.5, 2, 0], [8.5, 7, 6], "snow", tilt(8, 7, 3, -22.5)),
    ])

    # The sigils: runes round a double ring, a hexagram inside (ground); a triangle in a ring of stars (sky).
    def sigil(name, inner):
        size = 256
        img = Image.new("RGBA", (size, size))
        px = img.load()
        c = (size - 1) / 2
        for y in range(size):
            for x in range(size):
                dx, dy = (x - c) / c, (y - c) / c
                r, a = math.hypot(dx, dy), math.atan2(dy, dx)
                glow = max(0, 1 - abs(r - .97) * 70) + max(0, 1 - abs(r - .80) * 70) + .7 * max(0, 1 - abs(r - .42) * 80)
                if .82 < r < .95:                                   # the rune band
                    cell = (a + math.pi) / (2 * math.pi) * 24
                    u, v = cell % 1, (r - .82) / .13
                    k = int(cell) * 7919
                    strokes = [(k >> s) & 1 for s in range(6)]
                    if strokes[0] and abs(u - .5) < .06 and .15 < v < .85: glow += 1
                    if strokes[1] and abs(v - .5) < .07 and .2 < u < .8: glow += 1
                    if strokes[2] and abs(v - .2) < .07 and .25 < u < .75: glow += 1
                    if strokes[3] and abs(u - v) < .08 and .15 < v < .85: glow += 1
                    if strokes[4] and abs(u + v - 1) < .08 and .15 < v < .85: glow += 1
                    if strokes[5] and math.hypot(u - .5, v - .75) < .11: glow += 1
                if r < .8:
                    glow += inner(dx, dy, r, a)
                if glow < .05:
                    continue
                g = min(1.0, glow)
                px[x, y] = (int(180 + 75 * g), int(120 + 110 * g), 255, int(255 * g))
        save(img, f"textures/item/{name}.png")
        item_model(name, "minecraft:item/generated")

    def line_glow(dx, dy, ax, ay, bx, by, width=.018):
        vx, vy = bx - ax, by - ay
        t = max(0, min(1, ((dx - ax) * vx + (dy - ay) * vy) / (vx * vx + vy * vy)))
        d = math.hypot(dx - ax - t * vx, dy - ay - t * vy)
        return max(0, 1 - d / width)

    def triangle(points):
        return lambda dx, dy: max(line_glow(dx, dy, *points[i], *points[(i + 1) % 3]) for i in range(3))

    star_a = triangle([(.78 * math.cos(t), .78 * math.sin(t)) for t in (-math.pi / 2, math.pi / 6, 5 * math.pi / 6)])
    star_b = triangle([(.78 * math.cos(t), .78 * math.sin(t)) for t in (math.pi / 2, -math.pi / 6, 7 * math.pi / 6)])
    sigil("astral_sigil_ground", lambda dx, dy, r, a: max(star_a(dx, dy), star_b(dx, dy))
          + (max(0, 1 - abs(r - .2) * 60) if r < .3 else 0))
    sigil("astral_sigil_sky", lambda dx, dy, r, a: star_a(dx, dy)
          + sum(max(0, 1 - math.hypot(dx - .6 * math.cos(t), dy - .6 * math.sin(t)) * 40) for t in
                [i * math.pi / 4 for i in range(8)]))

    # Banish: a colossal blade of light, pommel at the bottom of the model (y 0) and point at the top (y 16), so a
    # span from hilt to point stands it point-down. Item textures only: one atlas per model.
    for name, (r0, g0, b0) in (("light_blade", (255, 253, 238)), ("light_gold", (255, 205, 80))):
        img = Image.new("RGBA", (16, 16))
        for y in range(16):
            for x in range(16):
                k = 10 * math.sin(x * .9 + y * .4)
                img.putpixel((x, y), (min(255, int(r0 + k)), min(255, int(g0 + k)), max(0, min(255, int(b0 + k))), 255))
        save(img, f"textures/item/{name}.png")
    model("banish_blade", {"core": "lightborn:item/light_blade", "eye": "lightborn:item/light_gold"}, [
        ([7.5, 0, 7.5], [8.5, 1, 8.5], "eye"),                 # pommel
        ([7.7, 1, 7.7], [8.3, 3, 8.3], "eye"),                 # grip
        ([4, 3, 7.2], [12, 3.8, 8.8], "eye"),                   # crossguard
        ([6.2, 3.8, 7.4], [9.8, 13, 8.6], "core"),             # blade
        ([6.9, 13, 7.6], [9.1, 14.8, 8.4], "core"),            # narrowing
        ([7.6, 14.8, 7.8], [8.4, 16, 8.2], "core"),            # point
    ])
    ring = Image.new("RGBA", (128, 128))
    for y in range(128):
        for x in range(128):
            r = math.hypot(x - 63.5, y - 63.5) / 62
            g = max(0, 1 - abs(r - .95) * 30) + .4 * max(0, 1 - abs(r - .8) * 40)
            if g > .05:
                ring.putpixel((x, y), (255, 225, 120, min(255, int(255 * g))))
    save(ring, "textures/item/banish_ring.png")
    item_model("banish_ring", "minecraft:item/generated")

    # Contagion's plague locust: black body banded lime, sickly eyes, raised wings. Block textures only.
    model("plague_locust", {"body": "minecraft:block/black_concrete", "band": "minecraft:block/lime_concrete",
                             "wing": "minecraft:block/green_stained_glass", "eye": "minecraft:block/lime_concrete"}, [
        ([6.5, 6, 3], [9.5, 8.8, 12.5], "body"),
        ([6.4, 6.3, 6], [9.6, 8.5, 7], "band"), ([6.4, 6.3, 8.5], [9.6, 8.5, 9.5], "band"),
        ([6.8, 6.4, 12.5], [9.2, 8.8, 15], "body"),
        ([6.5, 7.8, 13.8], [7.1, 8.5, 14.8], "eye"), ([8.9, 7.8, 13.8], [9.5, 8.5, 14.8], "eye"),
        ([1.5, 8.6, 4.5], [6.5, 9, 11.5], "wing", {"origin": [6.5, 8.8, 8], "axis": "z", "angle": -22.5}),
        ([9.5, 8.6, 4.5], [14.5, 9, 11.5], "wing", {"origin": [9.5, 8.8, 8], "axis": "z", "angle": 22.5}),
        ([6.2, 4.5, 7], [6.8, 6, 7.6], "body"), ([9.2, 4.5, 7], [9.8, 6, 7.6], "body"),  # legs
    ])

    # Starfall: a six-spiked star of pale blue light, its comet tail, and the eight-pointed ring where it lands.
    pale = Image.new("RGBA", (16, 16))
    for y in range(16):
        for x in range(16):
            k = 8 * math.sin(x * 1.1 + y * .7)
            pale.putpixel((x, y), (int(200 + k), int(225 + k), 255, 255))
    save(pale, "textures/item/star_pale.png")
    trail = Image.new("RGBA", (16, 16))
    for y in range(16):
        for x in range(16):
            trail.putpixel((x, y), (215, 232, 255, int(120 + 135 * (y / 15))))
    save(trail, "textures/item/star_trail.png")
    model("starfall_star", {"core": "lightborn:item/bolt_white", "sheath": "lightborn:item/star_pale"}, [
        ([6, 6, 6], [10, 10, 10], "core"),
        ([7.2, 0, 7.2], [8.8, 16, 8.8], "sheath"), ([0, 7.2, 7.2], [16, 8.8, 8.8], "sheath"),
        ([7.2, 7.2, 0], [8.8, 8.8, 16], "sheath"),
        ([7.4, 2, 7.4], [8.6, 14, 8.6], "sheath", {"origin": [8, 8, 8], "axis": "z", "angle": 45}),
        ([7.4, 2, 7.4], [8.6, 14, 8.6], "sheath", {"origin": [8, 8, 8], "axis": "z", "angle": -45}),
    ])
    model("starfall_tail", {"sheath": "lightborn:item/star_trail"}, [
        ([5, 0, 5], [11, 4, 11], "sheath"), ([6, 4, 6], [10, 9, 10], "sheath"), ([7, 9, 7], [9, 16, 9], "sheath")])
    star = Image.new("RGBA", (128, 128))
    for y in range(128):
        for x in range(128):
            dx, dy = (x - 63.5) / 62, (y - 63.5) / 62
            r, a = math.hypot(dx, dy), math.atan2(dy, dx)
            edge = .62 + .36 * abs(math.cos(a * 4)) ** 6
            g = max(0, 1 - abs(r - edge) * 28) + .5 * max(0, 1 - abs(r - .45) * 40)
            if g > .05:
                star.putpixel((x, y), (205, 228, 255, min(255, int(255 * g))))
    save(star, "textures/item/starfall_ring.png")
    item_model("starfall_ring", "minecraft:item/generated")

    # Blizzard: a jagged ice shard (block textures only) and the frost spiral turning beneath the storm.
    model("blizzard_shard", {"ice": "minecraft:block/packed_ice", "deep": "minecraft:block/blue_ice",
                              "snow": "minecraft:block/snow"}, [
        ([6.5, 1, 6.5], [9.5, 12, 9.5], "ice"), ([7.2, 12, 7.2], [8.8, 15.5, 8.8], "deep"),
        ([7, 0, 7], [9, 1, 9], "deep"),
        ([8.5, 4, 7], [11.5, 9, 9], "deep", {"origin": [9.5, 6, 8], "axis": "z", "angle": -22.5}),
        ([4.5, 6, 7.3], [7, 10, 8.7], "snow", {"origin": [6.5, 8, 8], "axis": "z", "angle": 22.5}),
    ])
    swirl = Image.new("RGBA", (128, 128))
    for y in range(128):
        for x in range(128):
            dx, dy = (x - 63.5) / 62, (y - 63.5) / 62
            r, a = math.hypot(dx, dy), math.atan2(dy, dx)
            if r > 1 or r < .08:
                continue
            arm = max(0, math.cos(3 * a - r * 9)) ** 8
            g = arm * (1 - r * .55) + max(0, 1 - abs(r - .97) * 35) * .8
            if g > .06:
                swirl.putpixel((x, y), (225, 242, 255, min(235, int(255 * g))))
    save(swirl, "textures/item/blizzard_swirl.png")
    item_model("blizzard_swirl", "minecraft:item/generated")

    # Halo Disc: a golden saw-ring, a bright band with sixteen teeth round its rim and an open middle.
    halo = Image.new("RGBA", (128, 128))
    for y in range(128):
        for x in range(128):
            dx, dy = (x - 63.5) / 62, (y - 63.5) / 62
            r, a = math.hypot(dx, dy), math.atan2(dy, dx)
            tooth = .86 + .12 * ((a / (2 * math.pi) * 16) % 1)
            if r > tooth or r < .5:
                continue
            band = 1 - abs(r - .7) * 3
            halo.putpixel((x, y), (255, int(200 + 50 * band), int(90 + 120 * band), 255 if r > .55 else 160))
    save(halo, "textures/item/halo_blade.png")
    item_model("halo_blade", "minecraft:item/generated")

    # Dawnbreak: a golden sunburst with long rays, and a shaft of sunlight (translucent gold over a white core).
    sun = Image.new("RGBA", (128, 128))
    for y in range(128):
        for x in range(128):
            dx, dy = (x - 63.5) / 62, (y - 63.5) / 62
            r, a = math.hypot(dx, dy), math.atan2(dy, dx)
            if r > 1:
                continue
            rays = max(0, math.cos(a * 12)) ** 12 * (1 - r) * 1.4 + max(0, math.cos(a * 12 + math.pi)) ** 30 * (1 - r)
            g = (1 if r < .22 else 0) + max(0, 1 - abs(r - .3) * 25) + rays + .5 * max(0, 1 - abs(r - .96) * 40)
            if g > .05:
                sun.putpixel((x, y), (255, int(205 + 40 * min(1, g)), int(90 + 100 * min(1, g)), min(255, int(255 * g))))
    save(sun, "textures/item/dawn_sigil.png")
    item_model("dawn_sigil", "minecraft:item/generated")
    shaft = Image.new("RGBA", (16, 16))
    for y in range(16):
        for x in range(16):
            shaft.putpixel((x, y), (255, 236, 160, int(185 + 70 * (y / 15))))
    save(shaft, "textures/item/dawn_shaft.png")
    model("dawn_ray", {"sheath": "lightborn:item/dawn_shaft", "core": "lightborn:item/bolt_white"}, [
        ([6.3, 0, 6.3], [9.7, 16, 9.7], "core"), ([4.5, 0, 4.5], [11.5, 16, 11.5], "sheath")])

    # Siphon: a spiralling rope of blood (two helices, crimson and dark) and the orbs that flow along it.
    rope = []
    for i in range(16):
        for phase, tex in ((0, "blood"), (math.pi, "dark")):
            a = i * .8 + phase
            cx, cz = 8 + math.cos(a) * 1.6, 8 + math.sin(a) * 1.6
            rope.append(([cx - .8, i, cz - .8], [cx + .8, i + 1.4, cz + .8], tex))
    model("siphon_rope", {"blood": "minecraft:block/redstone_block", "dark": "minecraft:block/nether_wart_block"}, rope)
    model("siphon_orb", {"blood": "minecraft:block/redstone_block", "dark": "minecraft:block/crimson_nylium"}, [
        ([5, 5, 5], [11, 11, 11], "blood"), ([4, 6, 6], [12, 10, 10], "blood"), ([6, 4, 6], [10, 12, 10], "dark"),
        ([6, 6, 4], [10, 10, 12], "blood")])

    # Lightbrand: a crescent slash of light, white-hot along its edge, gold behind, tapering to points.
    slash = Image.new("RGBA", (96, 96))
    for y in range(96):
        for x in range(96):
            dx, dy = (x - 47.5) / 46, (47.5 - y) / 46 + .35
            r, a = math.hypot(dx, dy), math.degrees(math.atan2(dx, dy))
            if abs(a) > 75:
                continue
            taper = 1 - (abs(a) / 75) ** 2
            inner = .72 + .2 * (1 - taper)
            if not inner < r < .98:
                continue
            k = (r - inner) / (.98 - inner)
            alpha = int(255 * min(1, taper * 2.2) * (.8 + .2 * k))
            hot = k > .7
            slash.putpixel((x, y), (255, 255 if hot else int(200 + 50 * k), 235 if hot else int(90 + 100 * k), alpha))
    save(slash, "textures/item/brand_slash.png")
    item_model("brand_slash", "minecraft:item/generated")

    # Runic Orbit (Legendary; owner, 2026-12-13: epic in how it looks and moves, not in size): a faceted rune crystal
    # (a white-hot core in two violet shells turned on different axes), a rune halo that spins round each crystal, the
    # rune sigil that snaps open under the caster, and a shard for the shatter when a crystal strikes.
    shell = Image.new("RGBA", (16, 16))
    for y in range(16):
        for x in range(16):
            # Facets: light falls from the top right, with a bright bevel on the edges and one glint.
            v = (x + (15 - y)) / 30
            edge = x in (0, 15) or y in (0, 15)
            glint = (x, y) in ((12, 3), (11, 3), (12, 4))
            col = (int(105 + 115 * v), int(55 + 120 * v), 255, 215)
            shell.putpixel((x, y), (250, 240, 255, 255) if glint else (225, 190, 255, 255) if edge else col)
    save(shell, "textures/item/runic_shell.png")
    core = Image.new("RGBA", (16, 16))
    for y in range(16):
        for x in range(16):
            d = math.hypot(x - 7.5, y - 7.5) / 10.6
            core.putpixel((x, y), (255, int(245 - 40 * d), 255, 255))
    save(core, "textures/item/runic_core.png")
    # A tall diamond-sectioned crystal with a wider belt and needle points, so it reads as a gem, not a cube.
    model("runic_orb", {"core": "lightborn:item/runic_core", "sheath": "lightborn:item/runic_shell"}, [
        ([7, 4, 7], [9, 12, 9], "core"),
        ([6, 2, 6], [10, 14, 10], "sheath", tilt(8, 8, 8, 45, "y")),
        ([5, 5.5, 5], [11, 10.5, 11], "sheath", tilt(8, 8, 8, 45, "y")),
        ([7.25, 0, 7.25], [8.75, 16, 8.75], "sheath", tilt(8, 8, 8, 45, "y"))])
    model("runic_shard", {"core": "lightborn:item/runic_core", "sheath": "lightborn:item/runic_shell"}, [
        ([7, 2, 7], [9, 14, 9], "sheath", tilt(8, 8, 8, 45, "y")),
        ([7.5, 5, 7.5], [8.5, 11, 8.5], "core")])

    # Runes drawn as strokes in a unit box (x right, y up), angular like carved futhark staves.
    RUNES = [
        [((.5, 0), (.5, 1)), ((.5, .55), (.15, .95)), ((.5, .55), (.85, .95))],
        [((.3, 0), (.3, 1)), ((.3, 1), (.75, .75)), ((.75, .75), (.3, .5))],
        [((.5, 0), (.5, 1)), ((.15, .7), (.5, 1)), ((.85, .7), (.5, 1))],
        [((.15, 0), (.85, 1)), ((.85, 0), (.15, 1))],
        [((.3, 0), (.3, 1)), ((.3, .75), (.8, 1)), ((.3, .45), (.8, .7))],
        [((.7, 1), (.3, .6)), ((.3, .6), (.7, .4)), ((.7, .4), (.3, 0))],
        [((.5, 0), (.15, .5)), ((.15, .5), (.5, 1)), ((.5, 1), (.85, .5)), ((.85, .5), (.5, 0))],
        [((.35, 0), (.35, 1)), ((.35, .8), (.75, .5)), ((.75, .5), (.35, .2))],
    ]
    GLOW, LINE, HOT = (150, 80, 255, 120), (196, 140, 255, 255), (246, 236, 255, 255)

    def rune_disc(n, draw_fn):
        """A drawn rune disc n pixels wide, drawn 4x large then shrunk, with faint pixels cleared so it stays crisp."""
        big = n * 4
        img = Image.new("RGBA", (big, big))
        d = ImageDraw.Draw(img)
        c = big / 2

        def ring(r, w, col):
            rr = r * (big / 2 - 2)
            d.ellipse([c - rr, c - rr, c + rr, c + rr], outline=col, width=max(1, int(w * big)))

        def stroke(a, b, w, col):
            d.line([a, b], fill=col, width=max(1, int(w * big)))

        def at(r, ang):
            rr = r * (big / 2 - 2)
            return c + math.cos(ang) * rr, c + math.sin(ang) * rr

        def rune(k, ang, r0, r1, w):
            """Rune k standing on the ring at angle ang, its foot at radius r0 and head at r1, upright outward."""
            half = (r1 - r0) * .38
            for (x0, y0), (x1, y1) in RUNES[k % len(RUNES)]:
                pts = []
                for x, y in ((x0, y0), (x1, y1)):
                    r = r0 + y * (r1 - r0)
                    side = (x - .5) * 2 * half
                    px, py = at(r, ang)
                    pts.append((px - math.sin(ang) * side * (big / 2), py + math.cos(ang) * side * (big / 2)))
                for col, ww in ((GLOW, w * 2.2), (LINE, w), (HOT, w * .4)):
                    stroke(pts[0], pts[1], ww, col)

        draw_fn(ring, stroke, at, rune)
        img = img.resize((n, n), Image.LANCZOS)
        px = img.load()
        for y in range(n):
            for x in range(n):
                r, g, b, a = px[x, y]
                px[x, y] = (r, g, b, 0) if a < 50 else (r, g, b, min(255, int(a * 1.25)))
        return img

    def sigil(ring, stroke, at, rune):
        for col, w in ((GLOW, .03), (LINE, .016), (HOT, .006)):
            ring(.96, w, col)
            ring(.6, w * .8, col)
        ring(.88, .006, LINE)
        for k in range(8):
            rune(k, k * math.pi / 4 - math.pi / 2, .64, .84, .011)
        tri = [[at(.56, -math.pi / 2 + j * 2 * math.pi / 3 + s * math.pi / 3) for j in range(3)] for s in (0, 1)]
        for pts in tri:
            for j in range(3):
                for col, w in ((GLOW, .02), (LINE, .009), (HOT, .004)):
                    stroke(pts[j], pts[(j + 1) % 3], w, col)
        for col, w in ((GLOW, .025), (LINE, .012), (HOT, .005)):
            ring(.2, w, col)
        ring(.05, .05, HOT)

    def halo(ring, stroke, at, rune):
        for col, w in ((GLOW, .07), (LINE, .04), (HOT, .015)):
            ring(.93, w, col)
        ring(.7, .025, LINE)
        for k in range(4):
            rune(k * 2 + 1, k * math.pi / 2 + math.pi / 4, .72, .9, .03)

    def flash(ring, stroke, at, rune):
        for k in range(12):
            ang = k * math.pi / 6
            for col, w in ((GLOW, .03), (LINE, .014), (HOT, .006)):
                stroke(at(.12, ang), at(.98 if k % 2 == 0 else .5, ang), w, col)
        for col, w in ((GLOW, .035), (LINE, .02), (HOT, .008)):
            ring(.62, w, col)
        for k in range(6):
            rune(k + 2, k * math.pi / 3 + math.pi / 6, .66, .88, .016)
        ring(.1, .1, HOT)

    save(rune_disc(128, sigil), "textures/item/runic_sigil.png")
    item_model("runic_sigil", "minecraft:item/generated")
    save(rune_disc(48, halo), "textures/item/runic_halo.png")
    item_model("runic_halo", "minecraft:item/generated")
    save(rune_disc(96, flash), "textures/item/runic_flash.png")
    item_model("runic_flash", "minecraft:item/generated")

    # Spark: a ball of electric yellow, a spiky star of light round a white-hot core.
    volt = Image.new("RGBA", (16, 16))
    for y in range(16):
        for x in range(16):
            k = ((x * 7 + y * 3) % 6) * 6
            volt.putpixel((x, y), (255, int(225 + k), int(70 + k * 2), 200))
    save(volt, "textures/item/spark_volt.png")
    spikes = [([6, 6, 6], [10, 10, 10], "core")]
    for axis in ("x", "z"):
        for angle in (45, -45):
            spikes.append(([7.2, 1, 7.2], [8.8, 15, 8.8], "sheath", tilt(8, 8, 8, angle, axis)))
    spikes += [([7.2, 1, 7.2], [8.8, 15, 8.8], "sheath"), ([1, 7.2, 7.2], [15, 8.8, 8.8], "sheath"),
               ([7.2, 7.2, 1], [8.8, 8.8, 15], "sheath")]
    model("spark_orb", {"core": "lightborn:item/bolt_white", "sheath": "lightborn:item/spark_volt"}, spikes)

    # Frost Bomb: a cluster of ice spires round a tall blue one, glowing tips; and the needles it bursts into.
    frost = {"ice": "minecraft:block/packed_ice", "deep": "minecraft:block/blue_ice",
             "eye": "minecraft:block/light_blue_concrete"}
    model("frost_bomb_spire", frost, [
        ([6.5, 0, 6.5], [9.5, 14, 9.5], "deep"), ([7.2, 14, 7.2], [8.8, 16, 8.8], "eye"),
        ([3, 0, 6.5], [5.5, 9, 9], "ice", tilt(4.25, 0, 7.75, 22.5, "z")),
        ([10.5, 0, 7], [13, 8, 9.5], "ice", tilt(11.75, 0, 8.25, -22.5, "z")),
        ([7, 0, 2.5], [9.5, 10, 5], "deep", tilt(8.25, 0, 3.75, -22.5, "x")),
        ([6.5, 0, 11], [9, 7, 13.5], "ice", tilt(7.75, 0, 12.25, 22.5, "x")),
        ([3.6, 9, 7.2], [4.9, 10.5, 8.5], "eye", tilt(4.25, 0, 7.75, 22.5, "z")),
        ([11.1, 8, 7.6], [12.4, 9.5, 8.9], "eye", tilt(11.75, 0, 8.25, -22.5, "z")),
        ([7.6, 10, 3.1], [8.9, 11.5, 4.4], "eye", tilt(8.25, 0, 3.75, -22.5, "x"))])
    model("frost_bomb_needle", frost, [
        ([7, 0, 7], [9, 12, 9], "deep"), ([7.4, 12, 7.4], [8.6, 16, 8.6], "eye"),
        ([6.5, 2, 6.5], [9.5, 6, 9.5], "ice", tilt(8, 4, 8, 45, "y"))])

    # Boulder: a craggy rock of stone, cobble and mossy cobble lumps.
    rock = {"stone": "minecraft:block/stone", "cobble": "minecraft:block/cobblestone",
            "moss": "minecraft:block/mossy_cobblestone", "dark": "minecraft:block/andesite"}
    model("boulder_rock", rock, [
        ([3, 3, 3], [13, 13, 13], "stone"), ([2, 5, 4], [6, 11, 12], "cobble"), ([10, 4, 5], [14, 12, 11], "dark"),
        ([5, 11, 4], [12, 15, 11], "moss"), ([4, 1, 5], [11, 4, 12], "cobble"), ([6, 5, 1], [11, 11, 4], "dark"),
        ([5, 4, 12], [10, 10, 15], "moss"), ([4, 8, 4], [9, 12, 9], "stone", tilt(6.5, 10, 6.5, 22.5, "y"))])

    # Cinderseed: a burning bud (magma husk, glowing shroomlight heart, closed flame sepals) and a fire petal.
    cinder = {"husk": "minecraft:block/magma", "eye": "minecraft:block/shroomlight",
              "flame": "minecraft:block/orange_concrete", "tip": "minecraft:block/yellow_concrete"}
    model("cinder_bud", cinder, [
        ([5, 3, 5], [11, 10, 11], "husk"), ([6, 10, 6], [10, 13, 10], "eye"),
        ([4, 6, 7], [6, 14, 9], "flame", tilt(5, 6, 8, 22.5, "z")), ([10, 6, 7], [12, 14, 9], "flame", tilt(11, 6, 8, -22.5, "z")),
        ([7, 6, 4], [9, 14, 6], "flame", tilt(8, 6, 5, -22.5, "x")), ([7, 6, 10], [9, 14, 12], "flame", tilt(8, 6, 11, 22.5, "x")),
        ([7, 13, 7], [9, 16, 9], "tip"), ([7, 0, 7], [9, 3, 9], "husk")])
    model("cinder_petal", {"flame": "minecraft:block/orange_concrete", "eye": "minecraft:block/shroomlight",
                            "tip": "minecraft:block/yellow_concrete"}, [
        ([5, 0, 7.5], [11, 9, 8.5], "flame"), ([6, 9, 7.5], [10, 13, 8.5], "tip"), ([7, 13, 7.5], [9, 16, 8.5], "tip"),
        ([6.5, 1, 7], [9.5, 8, 9], "eye")])

    # Phoenix Dive: a flame wing (root at the bottom, feathered tip at the top, gold to orange to red), a tail of
    # flame streamers, a fire-feather burst ring, and the body (shroomlight heart in orange plumage, gold beak).
    wing = Image.new("RGBA", (64, 64))
    for y in range(64):
        for x in range(64):
            v = 1 - y / 63  # 0 at the root (bottom), 1 at the tip (top)
            half = 30 * (1 - v) ** .6 * (.35 + .65 * math.sin(math.pi * min(1, v * 1.15 + .05)))
            lead = 32 - half * .35
            if not lead - half * .65 < x < lead + half:
                continue
            feather = math.sin((x - lead) * .45 + v * 9)
            if v > .62 and feather < -.6:
                continue
            stops = [(0, (255, 252, 215)), (.3, (255, 215, 70)), (.6, (255, 140, 25)), (1, (235, 55, 20))]
            for (v0, c0), (v1, c1) in zip(stops, stops[1:]):
                if v0 <= v <= v1:
                    f = (v - v0) / (v1 - v0)
                    col = tuple(int(c0[i] + (c1[i] - c0[i]) * f) for i in range(3))
            edge = abs(x - lead) / max(1, half)
            if edge > .85:
                col = tuple(min(255, int(c * 1.08)) for c in col)
            wing.putpixel((x, y), col + (255 if v < .85 else 215,))
    save(wing, "textures/item/phoenix_wing.png")
    # A thin unshaded plate, not item/generated: a generated model is shaded by face direction, so a wing seen from
    # below drew at half brightness, olive instead of gold.
    model("phoenix_wing", {"core": "lightborn:item/phoenix_wing"}, [([0, 0, 7.9], [16, 16, 8.1], "core")])
    tailimg = Image.new("RGBA", (32, 64))
    for y in range(64):
        for x in range(32):
            v = 1 - y / 63
            for k, off in enumerate((-8, 0, 8)):
                cx = 16 + off * (1 + v) + math.sin(v * 6 + k) * 3
                if abs(x - cx) < 3.2 * (1 - v * .7):
                    tailimg.putpixel((x, y), (255, int(235 - 170 * v), int(120 - 100 * v), int(255 * (1 - .3 * v))))
    save(tailimg, "textures/item/phoenix_tail.png")
    model("phoenix_tail", {"core": "lightborn:item/phoenix_tail"}, [([0, 0, 7.9], [16, 16, 8.1], "core")])
    burst = Image.new("RGBA", (96, 96))
    for y in range(96):
        for x in range(96):
            dx, dy = (x - 47.5) / 46, (y - 47.5) / 46
            r, a = math.hypot(dx, dy), math.atan2(dy, dx)
            plume = max(0, math.cos(a * 9)) ** 3
            edge = .55 + .4 * plume
            if r > edge or r < .3 - .1 * plume:
                continue
            k = (r - .3) / .7
            burst.putpixel((x, y), (255, int(240 - 130 * k), int(130 - 110 * k), 255))
    save(burst, "textures/item/phoenix_burst.png")
    item_model("phoenix_burst", "minecraft:item/generated")
    plumage = {"sheath": "minecraft:block/orange_concrete", "core": "minecraft:block/shroomlight",
               "eye": "minecraft:block/gold_block", "tip": "minecraft:block/red_concrete"}
    model("phoenix_body", plumage, [
        ([6, 6, 3], [10, 10, 11], "sheath"), ([5.5, 7, 4.5], [10.5, 9.5, 9.5], "core"),
        ([6.5, 8, 11], [9.5, 11, 14], "sheath"), ([7.3, 8.6, 14], [8.7, 9.6, 16], "eye"),
        ([7.5, 11, 11.5], [8.5, 14, 12.5], "tip", tilt(8, 11, 12, -22.5, "x")),
        ([7, 5, 1], [9, 8, 3], "tip")])

    # Petal Tempest: a blade petal (a pink teardrop, white edge, deep rose vein; a thin unshaded plate so it stays
    # bright from every side it turns to) and a pink wind swirl for the ground.
    petal = Image.new("RGBA", (32, 32))
    for y in range(32):
        for x in range(32):
            v = y / 31
            half = 13 * math.sin(math.pi * v) ** .8 * (1 - .45 * v)
            if abs(x - 15.5) > half:
                continue
            edge = abs(x - 15.5) / max(.5, half)
            col = (255, 245, 250) if edge > .82 else (165, 40, 95) if edge < .12 and .15 < v < .85 else (
                250, int(150 + 60 * edge), int(195 + 30 * edge))
            petal.putpixel((x, y), col + (255,))
    save(petal, "textures/item/petal_blade.png")
    model("petal_blade", {"core": "lightborn:item/petal_blade"}, [([2, 0, 7.9], [14, 16, 8.1], "core")])
    swirl = Image.new("RGBA", (96, 96))
    for y in range(96):
        for x in range(96):
            dx, dy = (x - 47.5) / 46, (y - 47.5) / 46
            r, a = math.hypot(dx, dy), math.atan2(dy, dx)
            if r > 1 or r < .12:
                continue
            arm = (a * 3 / (2 * math.pi) + r * 1.6) % 1
            g = max(0, 1 - abs(arm - .5) * 5) * (1 - r * .6)
            if g > .08:
                swirl.putpixel((x, y), (250, int(170 + 60 * g), int(210 + 30 * g), int(230 * g)))
    save(swirl, "textures/item/petal_swirl.png")
    item_model("petal_swirl", "minecraft:item/generated")

    # Rimeshell's icicle: a long tapering spike of packed and blue ice with a glowing frost core.
    model("rimeshell_icicle", {"a": "minecraft:block/packed_ice", "b": "minecraft:block/blue_ice",
                                 "core": "minecraft:block/light_blue_concrete"}, [
        ([5, 8, 5], [11, 16, 11], "a"), ([6, 3, 6], [10, 8, 10], "b"), ([7, -1, 7], [9, 3, 9], "a"),
        ([7.5, -4, 7.5], [8.5, -1, 8.5], "b"), ([7, 4, 7], [9, 14, 9], "core")])

    # The Bloom Stag's root: a fan of tilted mangrove-root spikes with a cherry-leaf crown, bursting from the ground.
    model("bloom_root", {"root": "minecraft:block/mangrove_roots_side", "bark": "minecraft:block/cherry_log",
                           "leaf": "minecraft:block/cherry_leaves"}, [
        ([6, 0, 6], [10, 16, 10], "bark"),
        ([3, 0, 7], [5, 12, 9], "root", tilt(4, 0, 8, -22.5, "z")),
        ([11, 0, 7], [13, 12, 9], "root", tilt(12, 0, 8, 22.5, "z")),
        ([7, 0, 3], [9, 11, 5], "root", tilt(8, 0, 4, 22.5, "x")),
        ([7, 0, 11], [9, 11, 13], "root", tilt(8, 0, 12, -22.5, "x")),
        ([4, 12, 4], [12, 16, 12], "leaf")])

    # The Terracotta Titan's glazed shard: a jagged chunk of blue glazed terracotta.
    model("glazed_shard", {"glaze": "minecraft:block/blue_glazed_terracotta",
                           "clay": "minecraft:block/orange_terracotta"}, [
        ([3, 3, 3], [13, 13, 13], "glaze"),
        ([1, 6, 5], [4, 10, 11], "clay"),
        ([12, 5, 4], [15, 9, 9], "glaze"),
        ([5, 12, 6], [11, 15, 10], "clay")])

    # The Harvest Wight's straw effigy: a hay body on a stick with a carved pumpkin head.
    model("straw_effigy", {"hay": "minecraft:block/hay_block_side", "head": "minecraft:block/jack_o_lantern",
                           "pole": "minecraft:block/stripped_spruce_log"}, [
        ([7, 0, 7], [9, 6, 9], "pole"),
        ([5, 5, 6], [11, 11, 10], "hay"),
        ([1, 9, 7], [15, 10.5, 9], "hay"),
        ([5, 11, 5], [11, 16, 11], "head")])

    # The Sun Scarab's rolled sun fragment, and the small golden scarabs that burst from the sand.
    model("sun_fragment", {"core": "minecraft:block/ochre_froglight_side", "ray": "minecraft:block/shroomlight"}, [
        ([3, 3, 3], [13, 13, 13], "core"),
        ([6, 0, 6], [10, 16, 10], "ray"), ([0, 6, 6], [16, 10, 10], "ray"), ([6, 6, 0], [10, 10, 16], "ray")])
    model("sand_scarab", {"shell": "minecraft:block/gold_block", "dark": "minecraft:block/black_concrete"}, [
        ([5, 1, 4], [11, 4, 12], "shell"), ([7.5, 4, 4], [8.5, 4.5, 12], "dark"),
        ([6, 0, 2], [10, 3, 4], "dark"),
        ([3, 0, 5], [5, 1, 6], "dark"), ([11, 0, 5], [13, 1, 6], "dark"),
        ([3, 0, 8], [5, 1, 9], "dark"), ([11, 0, 8], [13, 1, 9], "dark"),
        ([3, 0, 11], [5, 1, 12], "dark"), ([11, 0, 11], [13, 1, 12], "dark")])

    # The Lamplighter's wisp: a small black-iron lantern round a pale blue flame.
    model("wisp_lantern", {"iron": "minecraft:block/polished_blackstone", "flame": "minecraft:block/sea_lantern"}, [
        ([5, 3, 5], [11, 11, 11], "flame"),
        ([4, 11, 4], [12, 13, 12], "iron"), ([4, 2, 4], [12, 3, 12], "iron"),
        ([4, 3, 4], [5, 11, 5], "iron"), ([11, 3, 4], [12, 11, 5], "iron"),
        ([4, 3, 11], [5, 11, 12], "iron"), ([11, 3, 11], [12, 11, 12], "iron"),
        ([7, 13, 7], [9, 16, 9], "iron")])

    # The Stormcrest Roc's storm feather: a bone quill with a slate vane and a lit lightning streak.
    model("storm_feather", {"shaft": "minecraft:block/bone_block_side", "vane": "minecraft:block/gray_concrete",
                            "bolt": "minecraft:block/yellow_concrete", "tip": "minecraft:block/white_concrete"}, [
        ([7.5, 0, 7.5], [8.5, 16, 8.5], "shaft"),
        ([5, 4, 7.7], [11, 14, 8.3], "vane"),
        ([6, 14, 7.7], [10, 16, 8.3], "vane"),
        ([7.6, 6, 7.5], [8.4, 15, 8.5], "bolt"),
        ([7.25, 0, 7.25], [8.75, 2, 8.75], "tip")])

    # The Tidebell's stinging orb: a sea-lantern heart in a prismarine cage with four fins.
    model("tide_orb", {"core": "minecraft:block/sea_lantern", "cage": "minecraft:block/prismarine_bricks",
                       "fin": "minecraft:block/purpur_block"}, [
        ([4, 4, 4], [12, 12, 12], "core"),
        ([3, 3, 3], [5, 13, 5], "cage"), ([11, 3, 3], [13, 13, 5], "cage"),
        ([3, 3, 11], [5, 13, 13], "cage"), ([11, 3, 11], [13, 13, 13], "cage"),
        ([5, 12, 5], [11, 13, 11], "cage"), ([5, 3, 5], [11, 4, 11], "cage"),
        ([7, 13, 7], [9, 16, 9], "fin"), ([7, 0, 7], [9, 3, 9], "fin"),
        ([0, 7, 7], [3, 9, 9], "fin"), ([13, 7, 7], [16, 9, 9], "fin")])

    # The Fallen Star's core: a white-gold heart with eight burning spikes, unshaded so it glows at night.
    star_tex = {"core": "minecraft:block/pearlescent_froglight_side", "eye": "minecraft:block/ochre_froglight_side"}
    model("star_core", star_tex, [
        ([4.5, 4.5, 4.5], [11.5, 11.5, 11.5], "core"),
        ([7, -3, 7], [9, 19, 9], "eye"), ([-3, 7, 7], [19, 9, 9], "eye"), ([7, 7, -3], [9, 9, 19], "eye"),
        ([7, -1, 7], [9, 17, 9], "eye", tilt(8, 8, 8, 45, "z")),
        ([7, -1, 7], [9, 17, 9], "eye", tilt(8, 8, 8, -45, "z")),
        ([7, -1, 7], [9, 17, 9], "eye", tilt(8, 8, 8, 45, "x")),
        ([7, -1, 7], [9, 17, 9], "eye", tilt(8, 8, 8, -45, "x"))])

    beam = Image.new("RGBA", (16, 16))
    for y in range(16):
        for x in range(16):
            edge = abs(x - 7.5) / 7.5
            beam.putpixel((x, y), (200, 150, 255, int(150 - 90 * edge + 20 * math.sin(y * 1.3))))
    save(beam, "textures/item/astral_beam.png")
    model("astral_pillar", {"sheath": "lightborn:item/astral_beam", "core": "lightborn:item/bolt_white"}, [
        ([6.2, 0, 6.2], [9.8, 16, 9.8], "core"), ([3, 0, 3], [13, 16, 13], "sheath")])


def spectacle_models():
    """The rebuilt spells' own shapes (owner, 2026-12-11: visuals first, every look its own).

    Thunderpeal: a jagged arc and a ring of sound waves. Stormcloud: a heavy dark cloud and its forked bolt.
    Sinkhole: the round pit. Worldroot: a twisting giant root."""
    sides = ("north", "east", "south", "west", "up", "down")

    def shape(name, textures, pieces):
        first = next(iter(textures))
        elements = []
        for piece in pieces:
            lo, hi, tex = piece[:3]
            el = {"from": lo, "to": hi, "faces": {s: {"texture": "#" + tex} for s in sides}}
            if len(piece) > 3:
                # A tilted piece is lightning: unshaded, so every face glows the same.
                el["rotation"] = piece[3]
                el["shade"] = False
            elements.append(el)
        write_json(f"models/item/{name}.json", {"textures": {**textures, "particle": "#" + first}, "elements": elements})
        write_json(f"items/{name}.json", {"model": {"type": "minecraft:model", "model": f"lightborn:item/{name}"}})

    def zigzag(angles, thick, tex, x0=8.0, y0=0.0, height=16.0):
        """A jagged line of thin boxes, each tilted about z at its foot (model boxes tilt only by 22.5 or 45 degrees),
        foot to tip, so the strokes join into one crooked bolt. Returns the pieces and every joint."""
        length = height / sum(math.cos(math.radians(a)) for a in angles)
        pieces, joints, x, y = [], [], x0, y0
        for a in angles:
            pieces.append(([x - thick / 2, y, 8 - thick / 2], [x + thick / 2, y + length, 8 + thick / 2], tex,
                           {"origin": [x, y, 8], "axis": "z", "angle": a}))
            x, y = x - length * math.sin(math.radians(a)), y + length * math.cos(math.radians(a))
            joints.append((x, y))
        return pieces, joints

    # Lightning glows: textures of their own, near pure light (vanilla white concrete reads grey).
    for name, (r0, g0, b0) in (("bolt_white", (250, 250, 255)), ("bolt_violet", (214, 160, 255)),
                               ("bolt_blue", (130, 215, 255))):
        img = Image.new("RGBA", (16, 16))
        for y in range(16):
            for x in range(16):
                k = ((x * 7 + y * 13) % 5) * 1.5
                img.putpixel((x, y), (min(255, int(r0 + k)), min(255, int(g0 + k)), min(255, int(b0 + k)), 255))
        save(img, f"textures/item/{name}.png")

    # Chain Lightning: two jagged strands twisted round each other, cyan and white, offset front and back.
    cyan = Image.new("RGBA", (16, 16))
    for y in range(16):
        for x in range(16):
            k = ((x * 5 + y * 11) % 7) * 1.5
            cyan.putpixel((x, y), (int(90 + k), 255, int(235 + k), 255))
    save(cyan, "textures/item/bolt_cyan.png")
    strand_a, _ = zigzag([45, -22.5, -45, 45, -45, 22.5, 45, -45], .9, "cyan", 8.0)
    strand_b, _ = zigzag([-45, 45, 22.5, -45, 45, -45, -22.5, 45], .7, "core", 8.0)
    for piece in strand_a:
        piece[0][2] -= .8; piece[1][2] -= .8; piece[3]["origin"][2] -= .8
    for piece in strand_b:
        piece[0][2] += .8; piece[1][2] += .8; piece[3]["origin"][2] += .8
    shape("chain_arc", {"core": "lightborn:item/bolt_white", "cyan": "lightborn:item/bolt_cyan"}, strand_a + strand_b)

    # Thunderpeal's arc: a violet-white crackle that leaps sideways, with violet forks off two joints.
    core, joints = zigzag([45, -45, 45, -45, 45, -45, 45], 1.1, "core")
    arc = core
    for (jx, jy), a in ((joints[1], 45), (joints[4], -45)):
        fork, _ = zigzag([a, -a / 2], 1.0, "fork", jx, jy, 3.5)
        arc += fork
    shape("thunderpeal_arc", {"core": "lightborn:item/bolt_white", "fork": "lightborn:item/bolt_violet"}, arc)

    # Stormcloud: a heavy, lumpy storm head of wool, black beneath, grey through, a few lit grey bumps on top.
    head = [([0, 3, 1], [16, 6, 15], "black"), ([2, 1.5, 3], [14, 3, 13], "black"), ([-2, 4, 4], [3, 7, 11], "black"),
            ([13, 4, 3], [18, 7, 12], "black"),
            ([1, 6, 2], [9, 10, 10], "grey"), ([7, 6, 4], [15, 11, 13], "grey"), ([3, 6, 9], [11, 10.5, 16], "grey"),
            ([-1, 5.5, 0], [5, 9, 6], "grey"), ([11, 5.5, -1], [16, 9.5, 5], "grey"),
            ([4, 10, 4], [11, 13.5, 11], "grey"), ([8, 10.5, 7], [13, 14, 12], "lit"), ([2, 9.5, 2], [6, 12, 6], "lit"),
            ([5.5, 13, 5.5], [9.5, 15.5, 9.5], "lit")]
    shape("stormcloud_head", {"black": "minecraft:block/black_wool", "grey": "minecraft:block/gray_wool",
                              "lit": "minecraft:block/light_gray_wool"}, head)
    # Its bolt: a white-hot jagged spine with electric-blue branches.
    spine, joints = zigzag([-22.5, 45, -45, 45, -45, 22.5, -45, 45], 1.2, "core")
    bolt = spine
    for (jx, jy), a in ((joints[2], -45), (joints[5], 45), (joints[6], -22.5)):
        branch, _ = zigzag([a, -a, a], .9, "glow", jx, jy, 3.0)
        bolt += branch
    shape("stormcloud_bolt", {"core": "lightborn:item/bolt_white", "glow": "lightborn:item/bolt_blue"},
          bolt)

    # Worldroot: a twisting trunk that tapers to a point, with spurs at its foot.
    shape("worldroot_root", {"bark": "minecraft:block/mangrove_log", "earth": "minecraft:block/rooted_dirt"}, [
        ([3.5, 0, 3.5], [12.5, 2, 12.5], "earth"), ([4, 0, 4], [12, 4, 12], "bark"), ([4.6, 4, 5], [11.6, 7, 11.8], "bark"),
        ([5.8, 7, 5.2], [11, 10, 10.8], "bark"), ([6.4, 10, 6.6], [10.4, 12.6, 10.2], "bark"),
        ([7, 12.6, 7.2], [9.6, 14.6, 9.6], "bark"), ([7.7, 14.6, 7.6], [8.9, 16, 8.8], "bark"),
        ([0.5, 0, 6], [4, 2.6, 9.5], "bark"), ([12, 0.5, 5], [15.5, 3, 8.5], "bark"), ([6, 0, 12], [9.5, 2.2, 15.5], "bark"),
        ([2, 1.5, 2], [5, 4.5, 5], "bark"), ([10.5, 2, 10.5], [13, 5, 13], "bark")])

    # Sinkhole: a round black pit with a broken earth rim and cracks running out of it.
    pit = Image.new("RGBA", (128, 128))
    for y in range(128):
        for x in range(128):
            dx, dy = (x - 63.5) / 62, (y - 63.5) / 62
            a, r = math.atan2(dy, dx), math.hypot(dx, dy)
            edge = .93 + .05 * math.sin(a * 7 + 1.3) + .03 * math.sin(a * 19)
            if r > edge:
                crack = max(0, math.cos(a * 9 + .7)) ** 40
                if r < 1 and crack > .5:
                    pit.putpixel((x, y), (40, 26, 16, int(200 * crack * (1 - (r - edge) * 8))))
                continue
            grain = (math.sin(x * 1.7 + y * .9) + math.sin(x * .6 - y * 1.9)) * 6
            if r < .52:
                shade = int(6 + 10 * r + grain * .3)
                pit.putpixel((x, y), (shade, max(0, shade - 3), max(0, shade - 5), 255))
            else:
                k = (r - .52) / (edge - .52)
                lip = max(0, 1 - abs(k - .82) * 6)
                col = (int(34 + 60 * k + 40 * lip + grain), int(22 + 38 * k + 26 * lip + grain * .7),
                       int(12 + 20 * k + 12 * lip + grain * .4))
                pit.putpixel((x, y), (*[max(0, min(255, c)) for c in col], 255))
    save(pit, "textures/item/sinkhole_pit.png")
    item_model("sinkhole_pit", "minecraft:item/generated")

    # Thunderpeal: rings of sound made visible, thin bright bands with crackling ticks, open in the middle.
    wave = Image.new("RGBA", (128, 128))
    for y in range(128):
        for x in range(128):
            dx, dy = (x - 63.5) / 62, (y - 63.5) / 62
            a, r = math.atan2(dy, dx), math.hypot(dx, dy)
            if r > 1 or r < .55:
                continue
            band = max(0, 1 - abs(r - .97) * 40) + .55 * max(0, 1 - abs(r - .86) * 45) + .3 * max(0, 1 - abs(r - .74) * 50)
            ticks = max(0, math.cos(a * 48)) ** 30 * max(0, 1 - abs(r - .93) * 14)
            alpha = min(250, int((band + ticks) * 255))
            if alpha < 8:
                continue
            wave.putpixel((x, y), (min(255, 200 + int(55 * band)), min(255, 190 + int(40 * band)), 255, alpha))
    save(wave, "textures/item/thunderpeal_wave.png")
    item_model("thunderpeal_wave", "minecraft:item/generated")


def main():
    with zipfile.ZipFile(JAR) as zf:
        phase6_assets(zf)
        save(fire_staff(), "textures/item/ashbringer.png")
        item_model("ashbringer", "minecraft:item/handheld")
        eclipse_tome()
        spirit_wolf(zf)
        spawn_eggs(zf)
        merged_monsters(zf)
        darkness_zombie(zf)
        for name, spec in ZOMBIE_KINDS.items():
            zombie_kind(zf, name, spec)
        for name, spec in MONSTER_KINDS.items():
            monster_kind(zf, name, *spec)

    for name in STAFF_ART:
        save(staff(name), f"textures/item/{name}.png")
        item_model(name, "minecraft:item/handheld")
    school_staff_effects()
    for spell, (cover, glow, core, emblem) in TOMES.items():
        save(tome(cover, glow, core, emblem), f"textures/item/tome_{spell}.png")
        save(open_tome(cover, glow, core, emblem), f"textures/item/tome_{spell}_open.png")
        tome_models(f"tome_{spell}")
    spell_effects()
    guanyin_models()
    spectacle_models()
    refill_models()
    frost_and_ember_projectiles()
    light_chest()
    tree_wood()
    tree_rosette()
    save(dark_shard(), "textures/item/dark_shard.png")
    item_model("dark_shard", "minecraft:item/generated")
    print("textures written to", ASSETS)


if __name__ == "__main__":
    main()
