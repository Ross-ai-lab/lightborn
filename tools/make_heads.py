"""Mounted boss heads: each boss's own face, cut from its body's skin (with its glowing eyes), on an oak and ivory plaque.

Writes textures/block/<boss>_head.png (the 32x16 head net at the top of a 32x32 sheet), block and item models,
block states, self-drops and English names. Run: py -3 -I tools/make_heads.py
"""
from pathlib import Path
import json
import sys
from PIL import Image, ImageDraw

sys.path.insert(0, str(Path(__file__).resolve().parent))
import world_boss_glow  # noqa: E402

ROOT = Path(__file__).resolve().parent.parent
A = ROOT / 'src/main/resources/assets/lightborn'
D = ROOT / 'src/main/resources/data/lightborn'
# boss id -> (body skin, display name, head net origin in the skin: zombies/skeletons at 0,0; spiders at 32,4)
BOSSES = {
    'gorath': ('giant_zombie', 'Zomboid', (0, 0)),
    'maelis': ('weaver_spider', 'the Weaver', (32, 4)),
    'brambleback': ('briar_ravager', 'the Briar King', (0, 0)),
    'asterion': ('', 'the Fallen Orrery', (0, 0)),
    'osskara': ('', 'the Walking Mausoleum', (0, 0)),
    'rimeshell': ('', 'Rimeshell', (0, 0)),
    'bloom_stag': ('', 'the Bloom Stag', (0, 0)),
    'tidebell': ('', 'the Tidebell', (0, 0)),
    'stormcrest_roc': ('', 'the Stormcrest Roc', (0, 0)),
    'lamplighter': ('', 'the Lamplighter', (0, 0)),
    'foxfire': ('', 'the Foxfire', (0, 0)),
    'sun_scarab': ('', 'the Sun Scarab', (0, 0)),
    'moth_queen': ('', 'the Moth Queen', (0, 0)),
    'hoarfrost_owl': ('', 'the Hoarfrost Owl', (0, 0)),
    'harvest_wight': ('', 'the Harvest Wight', (0, 0)),
    'lightkeeper': ('', 'the Lightkeeper', (0, 0)),
    'skyray': ('', 'the Skyray', (0, 0)),
    'terracotta_titan': ('', 'the Terracotta Titan', (0, 0)),
    'canopy_serpent': ('', 'the Canopy Serpent', (0, 0)),
    'castle_crab': ('', 'the Castle Crab', (0, 0)),
    'star_whale': ('', 'the Star Whale', (0, 0)),
    'temple_mammoth': ('', 'the Temple Mammoth', (0, 0)),
    'elder_world_tree': ('', 'the Elder World-Tree', (0, 0)),
    'eclipse_leviathan': ('', 'the Eclipse Leviathan', (0, 0)),
    'cinder_mantis': ('', 'the Cinder Mantis', (0, 0)),
    'stained_seraph': ('', 'the Stained Seraph', (0, 0)),
    'forge_colossus': ('', 'the Forge Colossus', (0, 0)),
    'coral_nautilus': ('', 'the Coral Nautilus', (0, 0)),
    'astral_sentinel': ('', 'the Astral Sentinel', (0, 0)),
    'astral_choir': ('', 'the Astral Choir', (0, 0)),
    'jackal_judge': ('', 'the Jackal Judge', (0, 0)),
    'thunder_drummer': ('', 'the Thunder Drummer', (0, 0)),
    'witch_hut': ('', 'the Witch\'s Hut', (0, 0)),
    'naglfar': ('', 'Naglfar', (0, 0)),
    'great_moai': ('', 'the Great Moai', (0, 0)),
    'lamassu': ('', 'the Lamassu', (0, 0)),
    'world_turtle': ('', 'the World Turtle', (0, 0)),
    'anansi': ('', 'Anansi', (0, 0)),
    'balors_eye': ('', 'Balor\'s Eye', (0, 0)),
}
# World and Cosmic bosses' heads shimmer and glow full-bright (world_boss_glow).
WORLD = {
    'castle_crab', 'star_whale', 'temple_mammoth', 'elder_world_tree', 'eclipse_leviathan',
    'forge_colossus', 'coral_nautilus', 'astral_sentinel', 'astral_choir',
    'naglfar', 'great_moai', 'lamassu', 'world_turtle', 'anansi', 'balors_eye',
}
# The mythology bosses' faces (2026-12-22), eight pixels square, each letter a colour of its own palette.
MYTH_FACES = {
    'jackal_judge': ({'K': (24, 24, 36), 'G': (236, 188, 72), 'L': (36, 78, 170), 'E': (255, 240, 150)},
                     ['KGLLLLGK', 'KLKKKKLK', 'GKKKKKKG', 'GEEKKEEG', 'LKKKKKKL', 'GKKKKKKG', 'LKKGGKKL', 'GKKKKKKG']),
    'thunder_drummer': ({'W': (236, 240, 250), 'R': (184, 46, 34), 'H': (222, 210, 178), 'E': (255, 244, 120), 'D': (60, 12, 14), 'T': (250, 246, 226)},
                        ['WHWWWWHW', 'WWRRRRWW', 'WRRRRRRW', 'RDDRRDDR', 'REERREER', 'RRRDDRRR', 'RTDDDDTR', 'RRDDDDRR']),
    'witch_hut': ({'T': (164, 132, 64), 't': (120, 92, 42), 'L': (92, 64, 40), 'l': (66, 44, 28), 'Y': (255, 206, 90), 'D': (40, 18, 14), 'B': (232, 222, 192)},
                  ['tTTtTTtT', 'TTtTTtTT', 'llllllll', 'LYYLLYYL', 'lYYDDYYl', 'LLLDDLLL', 'lBBDDBBl', 'LLLDDLLL']),
    'naglfar': ({'D': (112, 72, 58), 'd': (74, 46, 42), 'B': (236, 226, 196), 'F': (110, 246, 226), 'I': (74, 74, 86)},
                ['BdDIIDdB', 'BDDIIDDB', 'dIIDDIId', 'DFFDDFFD', 'dDDDDDDd', 'DIDDDDID', 'BFBFFBFB', 'dBFBBFBd']),
    'great_moai': ({'S': (158, 66, 42), 's': (124, 46, 32), 'T': (118, 110, 94), 'C': (158, 148, 126), 'K': (52, 48, 44), 'E': (250, 244, 230), 'P': (60, 220, 212)},
                   ['sSSsSSsS', 'TCCCCCCT', 'CCCCCCCC', 'KEPCCPEK', 'TTTCCTTT', 'TTCCCCTT', 'TTKKKKTT', 'TCCCCCCT']),
    'lamassu': ({'G': (240, 196, 82), 'L': (40, 88, 172), 'F': (226, 206, 166), 'B': (66, 70, 96), 'b': (98, 102, 130), 'E': (150, 236, 255)},
                ['GLGGGGLG', 'GLLLLLLG', 'GGGGGGGG', 'BFFFFFFB', 'bEEFFEEb', 'BFFFFFFB', 'bBbBbBbB', 'BGbBbBGb']),
    'world_turtle': ({'S': (84, 114, 92), 's': (58, 86, 74), 'H': (140, 110, 50), 'h': (92, 70, 34), 'I': (228, 216, 184), 'K': (120, 104, 76), 'E': (255, 238, 150)},
                     ['HhHHhHHh', 'sHHhhHHs', 'SSSSSSSS', 'sEESSEEs', 'SEESSEES', 'sSIIIISs', 'SIIIIIIS', 'sSIKKISs']),
    'anansi': ({'G': (238, 190, 70), 'g': (190, 134, 36), 'K': (24, 18, 30), 'E': (255, 250, 196), 'R': (204, 44, 36), 'N': (34, 124, 66), 'B': (236, 226, 196)},
               ['RGNGGNGR', 'GEGggGEG', 'gGEGGEGg', 'GEEggEEG', 'gEEGGEEg', 'GGgKKgGG', 'KGgRRgGK', 'KKBKKBKK']),
    'balors_eye': ({'I': (88, 88, 100), 'i': (62, 62, 74), 'B': (190, 146, 84), 'W': (238, 222, 196), 'O': (255, 150, 32), 'P': (20, 8, 10), 'R': (150, 28, 20)},
                   ['iIiIiIiI', 'IBiIIiBI', 'iIWOOWIi', 'RWOPPOWR', 'RWOPPOWR', 'iIWOOWIi', 'IBiIIiBI', 'iIiIiIiI']),
}
if len(sys.argv) > 1:
    BOSSES = {name: BOSSES[name] for name in sys.argv[1:]}


def write(base, path, data):
    f = base / path
    f.parent.mkdir(parents=True, exist_ok=True)
    f.write_text(json.dumps(data, indent=2) + '\n', encoding='utf-8')


def face(uv, rotation=0):
    out = {'texture': '#head', 'uv': uv}
    if rotation:
        out['rotation'] = rotation
    return out


def plank(a, b, tex):
    dx, dy, dz = [b[i] - a[i] for i in range(3)]
    return {'from': a, 'to': b, 'faces': {s: {'texture': '#' + tex, 'uv': [0, 0, dx if s in ('north', 'south', 'up', 'down') else dz, dz if s in ('up', 'down') else dy]}
                                          for s in ('north', 'south', 'east', 'west', 'up', 'down')}}


# 8x8x8 head facing north (toward the viewer once rotated), set on a plaque against the south side.
# Head net on a 32x32 sheet: 1 model UV unit = 2 px. Front (8,8)-(16,16), top (8,0)-(16,8), bottom (16,0)-(24,8),
# entity-right (0,8)-(8,16) shows on the west face, entity-left (16,8)-(24,16) on the east, back (24,8)-(32,16).
HEAD = {'from': [4, 4, 6], 'to': [12, 12, 14], 'faces': {
    'north': face([4, 4, 8, 8]), 'south': face([12, 4, 16, 8]),
    'west': face([0, 4, 4, 8]), 'east': face([8, 4, 12, 8]),
    'up': face([4, 0, 8, 4]), 'down': face([8, 0, 12, 4])}}
PLAQUE = [plank([2, 2, 14], [14, 14, 16], 'oak'), plank([3, 3, 13.5], [13, 4, 14], 'ivory'),
          plank([3, 12, 13.5], [13, 13, 14], 'ivory'), plank([7, 1, 13], [9, 2, 16], 'teal')]


def myth_face(boss):
    """A face from MYTH_FACES: the front as drawn, its edge colours carried round the sides and back, its top row over the top."""
    palette, rows = MYTH_FACES[boss]
    sheet = Image.new('RGBA', (32, 32))
    for y in range(8):
        for x in range(8):
            sheet.putpixel((8 + x, 8 + y), (*palette[rows[y][x]], 255))
            for slot in (0, 16, 24):  # the sides and back: the two outer columns of the face, turn about
                sheet.putpixel((slot + x, 8 + y), (*palette[rows[y][(x + y) % 2 if x < 7 else 0]], 255))
            sheet.putpixel((8 + x, y), (*palette[rows[y % 2][x]], 255))
            sheet.putpixel((16 + x, y), (*palette[rows[7][x]], 255))
    return sheet


def ancient_crest(boss):
    """The orrery's lenses and the mausoleum's door each make their own eight-pixel crest."""
    warm = boss == 'asterion'
    ice = boss == 'rimeshell'
    bloom = boss == 'bloom_stag'
    tide = boss == 'tidebell'
    roc = boss == 'stormcrest_roc'
    lamp = boss == 'lamplighter'
    fox = boss == 'foxfire'
    scarab = boss == 'sun_scarab'
    queen = boss == 'moth_queen'
    owl = boss == 'hoarfrost_owl'
    wight = boss == 'harvest_wight'
    keeper = boss == 'lightkeeper'
    sky = boss == 'skyray'
    titan = boss == 'terracotta_titan'
    serpent = boss == 'canopy_serpent'
    crab = boss == 'castle_crab'
    whale = boss == 'star_whale'
    mammoth = boss == 'temple_mammoth'
    tree = boss == 'elder_world_tree'
    eclipse = boss == 'eclipse_leviathan'
    mantis = boss == 'cinder_mantis'
    seraph = boss == 'stained_seraph'
    forge = boss == 'forge_colossus'
    nautilus = boss == 'coral_nautilus'
    sentinel = boss == 'astral_sentinel'
    choir = boss == 'astral_choir'
    sheet = Image.new('RGBA', (32, 32))
    bronze = (242, 240, 252, 255) if choir else (188, 196, 218, 255) if sentinel else (238, 224, 196, 255) if nautilus else (62, 58, 66, 255) if forge else (232, 230, 238, 255) if seraph else (38, 28, 34, 255) if mantis else (24, 14, 38, 255) if eclipse else (78, 52, 32, 255) if tree else (146, 102, 62, 255) if mammoth else (52, 68, 126, 255) if whale else (214, 86, 58, 255) if crab else (70, 176, 98, 255) if serpent else (210, 122, 60, 255) if titan else (120, 186, 232, 255) if sky else (246, 242, 232, 255) if keeper else (244, 150, 40, 255) if wight else (236, 240, 248, 255) if owl else (128, 96, 186, 255) if queen else (150, 150, 56, 255) if scarab else (236, 136, 58, 255) if fox else (78, 88, 80, 255) if lamp else (48, 58, 84, 255) if roc else (62, 34, 112, 255) if tide else (131, 92, 38, 255) if warm else (66, 102, 122, 255) if ice else (176, 116, 72, 255) if bloom else (54, 73, 88, 255)
    bright = (146, 248, 255, 255) if choir else (255, 232, 118, 255) if sentinel else (255, 132, 192, 255) if nautilus else (255, 184, 48, 255) if forge else (255, 248, 200, 255) if seraph else (255, 168, 42, 255) if mantis else (255, 206, 72, 255) if eclipse else (255, 232, 112, 255) if tree else (255, 214, 96, 255) if mammoth else (255, 234, 146, 255) if whale else (255, 196, 60, 255) if crab else (160, 255, 110, 255) if serpent else (255, 220, 80, 255) if titan else (255, 255, 255, 255) if sky else (255, 244, 180, 255) if keeper else (255, 236, 150, 255) if wight else (140, 230, 255, 255) if owl else (255, 220, 110, 255) if queen else (255, 230, 120, 255) if scarab else (255, 220, 90, 255) if fox else (180, 250, 255, 255) if lamp else (255, 240, 120, 255) if roc else (150, 255, 240, 255) if tide else (255, 231, 119, 255) if warm else (210, 250, 255, 255) if ice else (255, 190, 222, 255) if bloom else (108, 249, 208, 255)
    shade = (54, 42, 108, 255) if choir else (26, 40, 92, 255) if sentinel else (32, 54, 96, 255) if nautilus else (28, 24, 28, 255) if forge else (36, 36, 52, 255) if seraph else (16, 12, 18, 255) if mantis else (10, 6, 18, 255) if eclipse else (44, 30, 18, 255) if tree else (76, 52, 34, 255) if mammoth else (24, 30, 66, 255) if whale else (126, 38, 28, 255) if crab else (20, 92, 54, 255) if serpent else (120, 50, 36, 255) if titan else (40, 92, 150, 255) if sky else (140, 30, 30, 255) if keeper else (176, 84, 14, 255) if wight else (170, 180, 192, 255) if owl else (44, 32, 92, 255) if queen else (40, 30, 16, 255) if scarab else (168, 70, 26, 255) if fox else (10, 12, 12, 255) if lamp else (30, 32, 48, 255) if roc else (34, 70, 128, 255) if tide else (52, 37, 30, 255) if warm else (22, 38, 52, 255) if ice else (90, 56, 40, 255) if bloom else (25, 33, 42, 255)
    draw = ImageDraw.Draw(sheet)
    for x, y in ((0, 8), (8, 8), (16, 8), (24, 8), (8, 0), (16, 0)):
        draw.rectangle((x, y, x + 7, y + 7), fill=bronze)
        draw.rectangle((x + 1, y + 1, x + 6, y + 6), fill=shade)
    if choir:
        # Pearl choir mask with iridescent rose-amethyst halo and blazing cyan-white eyes.
        draw.ellipse((9, 1, 14, 6), outline=(244, 148, 188, 255), fill=(192, 122, 244, 255))
        draw.rectangle((10, 9, 13, 14), fill=(252, 248, 255, 255))
        draw.rectangle((9, 11, 10, 11), fill=bright)
        draw.rectangle((13, 11, 14, 11), fill=bright)
        draw.point((11, 13), fill=(255, 214, 186, 255))
        draw.point((12, 13), fill=(255, 214, 186, 255))
    elif sentinel:
        # Sapphire-and-marble visor crowned in gold over a glowing cyan star eye-slit.
        draw.rectangle((8, 8, 15, 9), fill=bright)
        draw.rectangle((9, 11, 14, 12), fill=(116, 236, 255, 255))
        draw.rectangle((11, 13, 12, 15), fill=(255, 244, 190, 255))
        draw.ellipse((10, 1, 13, 4), outline=bright)
    elif nautilus:
        # Terracotta-striped spiral shell top, glowing aqua eye and pink coral crown.
        draw.rectangle((9, 1, 14, 5), fill=(208, 96, 62, 255))
        draw.rectangle((10, 2, 13, 4), fill=(246, 238, 222, 255))
        draw.point((11, 3), fill=bright)
        draw.rectangle((9, 10, 10, 11), fill=(96, 244, 238, 255))
        draw.rectangle((13, 10, 14, 11), fill=(96, 244, 238, 255))
        draw.rectangle((10, 13, 13, 14), fill=bright)
    elif forge:
        # Dark iron foundry visor with blazing furnace-grate maw and amber slit eyes.
        draw.rectangle((9, 9, 10, 10), fill=bright)
        draw.rectangle((13, 9, 14, 10), fill=bright)
        draw.rectangle((9, 12, 14, 15), fill=(255, 112, 24, 255))
        draw.line([(10, 12), (10, 15)], fill=(28, 22, 24, 255))
        draw.line([(13, 12), (13, 15)], fill=(28, 22, 24, 255))
        draw.rectangle((9, 1, 10, 4), fill=(196, 132, 54, 255))
        draw.rectangle((13, 1, 14, 4), fill=(196, 132, 54, 255))
    elif seraph:
        # Alabaster hooded face with blinding vertical slit and ruby/sapphire corner jewels.
        draw.rectangle((11, 9, 12, 14), fill=bright)
        draw.point((9, 10), fill=(242, 64, 108, 255))
        draw.point((14, 10), fill=(76, 188, 255, 255))
        draw.point((9, 13), fill=(64, 232, 152, 255))
        draw.point((14, 13), fill=(255, 206, 72, 255))
        draw.rectangle((10, 1, 13, 5), fill=(255, 220, 96, 255))
    elif mantis:
        # Obsidian triangular mantis mask with huge amber compound eyes and fiery mandibles.
        draw.rectangle((8, 9, 10, 11), fill=bright)
        draw.rectangle((13, 9, 15, 11), fill=bright)
        draw.rectangle((10, 13, 11, 15), fill=(255, 96, 22, 255))
        draw.rectangle((12, 13, 13, 15), fill=(255, 96, 22, 255))
        draw.point((9, 1), fill=bright)
        draw.point((14, 1), fill=bright)
    elif eclipse:
        # Shattered black sun ringed in gold-crimson over blazing serpent eyes and ivory fangs.
        draw.ellipse((9, 1, 14, 6), outline=bright, fill=(8, 4, 14, 255))
        draw.point((11, 3), fill=(255, 86, 34, 255))
        draw.rectangle((9, 10, 10, 11), fill=bright)
        draw.rectangle((13, 10, 14, 11), fill=bright)
        draw.rectangle((9, 13, 10, 15), fill=(250, 246, 234, 255))
        draw.rectangle((13, 13, 14, 15), fill=(250, 246, 234, 255))
        draw.rectangle((11, 13, 12, 14), fill=(255, 92, 26, 255))
    elif tree:
        # Emerald leaf crown with golden blossoms above mossy brows and glowing golden heart/eyes.
        draw.rectangle((8, 0, 15, 5), fill=(52, 134, 46, 255))
        draw.point((9, 2), fill=bright)
        draw.point((14, 2), fill=bright)
        draw.point((12, 1), fill=bright)
        draw.rectangle((9, 9, 10, 9), fill=(76, 156, 46, 255))
        draw.rectangle((13, 9, 14, 9), fill=(76, 156, 46, 255))
        draw.rectangle((9, 10, 10, 11), fill=bright)
        draw.rectangle((13, 10, 14, 11), fill=bright)
        draw.rectangle((11, 13, 12, 15), fill=(255, 190, 48, 255))
    elif mammoth:
        # Gold brow diadem, amber eyes, twin curved ivory tusks and a trunk between them.
        draw.rectangle((9, 8, 14, 9), fill=(242, 196, 72, 255))
        draw.point((11, 8), fill=(255, 94, 24, 255))
        draw.point((12, 8), fill=(255, 94, 24, 255))
        draw.point((9, 11), fill=bright)
        draw.point((14, 11), fill=bright)
        draw.rectangle((8, 12, 9, 15), fill=(250, 242, 218, 255))
        draw.rectangle((14, 12, 15, 15), fill=(250, 242, 218, 255))
        draw.rectangle((11, 11, 12, 15), fill=(96, 72, 54, 255))
    elif whale:
        # Starlit indigo brow with glowing cyan-gold eyes, pale pleated jaw and a tiny lit moonstone shrine on top.
        draw.rectangle((8, 13, 15, 15), fill=(192, 206, 230, 255))
        draw.point((10, 14), fill=(120, 136, 168, 255))
        draw.point((13, 14), fill=(120, 136, 168, 255))
        draw.rectangle((9, 10, 10, 11), fill=bright)
        draw.rectangle((13, 10, 14, 11), fill=bright)
        draw.point((9, 10), fill=(128, 228, 255, 255))
        draw.point((14, 10), fill=(128, 228, 255, 255))
        draw.point((11, 9), fill=(128, 228, 255, 255))
        draw.point((12, 9), fill=bright)
        draw.rectangle((10, 2, 13, 6), fill=(214, 220, 234, 255))
        draw.rectangle((10, 1, 13, 1), fill=(72, 126, 206, 255))
        draw.rectangle((11, 3, 12, 5), fill=bright)
    elif crab:
        # Two amber eyes on stalks over a dark maw, a little grey keep with a red flag on its brow.
        draw.rectangle((9, 9, 9, 11), fill=(70, 24, 20, 255))
        draw.rectangle((14, 9, 14, 11), fill=(70, 24, 20, 255))
        draw.rectangle((8, 8, 10, 9), fill=bright)
        draw.rectangle((13, 8, 15, 9), fill=bright)
        draw.rectangle((10, 13, 13, 14), fill=(40, 14, 12, 255))
        draw.rectangle((10, 2, 13, 6), fill=(150, 150, 156, 255))
        draw.point((10, 1), fill=(150, 150, 156, 255))
        draw.point((13, 1), fill=(150, 150, 156, 255))
        draw.point((11, 4), fill=(255, 200, 90, 255))
        draw.rectangle((12, 0, 13, 0), fill=(196, 34, 44, 255))
    elif serpent:
        # Venom-green eye slashes under a scarlet, gold and blue crest.
        draw.rectangle((8, 11, 10, 11), fill=bright)
        draw.rectangle((13, 11, 15, 11), fill=bright)
        draw.rectangle((9, 6, 9, 8), fill=(236, 70, 56, 255))
        draw.rectangle((11, 5, 12, 8), fill=(255, 220, 90, 255))
        draw.rectangle((14, 6, 14, 8), fill=(80, 160, 240, 255))
    elif titan:
        # A blue glazed mask with gold eyes under a yellow crown band.
        draw.rectangle((8, 9, 15, 14), fill=(60, 110, 190, 255))
        draw.rectangle((9, 11, 10, 11), fill=bright)
        draw.rectangle((13, 11, 14, 11), fill=bright)
        draw.rectangle((7, 7, 16, 7), fill=(226, 172, 74, 255))
    elif sky:
        # Rows of cloud-white spots and two gold eyes.
        for x in (8, 11, 14):
            draw.point((x, 9), fill=bright)
        for x in (9, 12, 15):
            draw.point((x, 11), fill=bright)
        draw.point((7, 13), fill=(255, 220, 120, 255))
        draw.point((16, 13), fill=(255, 220, 120, 255))
    elif keeper:
        # A lit lantern room over a red band.
        draw.rectangle((10, 8, 13, 11), fill=bright)
        draw.rectangle((9, 7, 14, 7), fill=(226, 184, 90, 255))
        draw.rectangle((9, 13, 14, 14), fill=(214, 70, 56, 255))
    elif wight:
        # A carved pumpkin face: two lit eyes and a lit grin.
        draw.rectangle((9, 10, 10, 11), fill=bright)
        draw.rectangle((13, 10, 14, 11), fill=bright)
        draw.rectangle((9, 13, 14, 14), fill=bright)
        draw.point((11, 13), fill=(176, 84, 14, 255))
    elif owl:
        # Two great ice-blue eyes over a black beak, icicle tufts above.
        draw.rectangle((9, 10, 10, 11), fill=bright)
        draw.rectangle((13, 10, 14, 11), fill=bright)
        draw.rectangle((11, 12, 12, 14), fill=(20, 20, 26, 255))
        draw.point((9, 8), fill=bright)
        draw.point((14, 8), fill=bright)
    elif queen:
        # Two wing eye-spots either side of a white furred face with violet eyes.
        draw.ellipse((8, 9, 10, 11), fill=bright)
        draw.ellipse((13, 9, 15, 11), fill=bright)
        draw.rectangle((11, 11, 12, 14), fill=(252, 248, 240, 255))
        draw.point((11, 12), fill=(170, 90, 255, 255))
        draw.point((12, 12), fill=(170, 90, 255, 255))
    elif scarab:
        # A sun disc over a toothed rake.
        draw.ellipse((10, 8, 13, 11), fill=bright)
        draw.rectangle((9, 14, 14, 14), fill=(220, 176, 90, 255))
        for x in (9, 11, 13):
            draw.point((x, 15), fill=(220, 176, 90, 255))
        draw.point((9, 12), fill=(255, 60, 30, 255))
        draw.point((14, 12), fill=(255, 60, 30, 255))
    elif fox:
        # Gold eyes over a cream muzzle, a red mark on the brow.
        draw.rectangle((9, 11, 10, 11), fill=bright)
        draw.rectangle((13, 11, 14, 11), fill=bright)
        draw.rectangle((11, 9, 12, 9), fill=(255, 60, 60, 255))
        draw.rectangle((10, 13, 13, 15), fill=(252, 246, 236, 255))
        draw.point((11, 13), fill=(16, 12, 12, 255))
    elif lamp:
        # Two pale eyes in a dark hood, and a small blue lantern below.
        draw.rectangle((10, 10, 10, 10), fill=bright)
        draw.rectangle((13, 10, 13, 10), fill=bright)
        draw.rectangle((11, 13, 12, 15), fill=(90, 220, 255, 255))
    elif roc:
        # A hooked gold beak under a lightning-forked crest.
        draw.line([(13, 8), (11, 10), (13, 11), (11, 13)], fill=bright)
        draw.rectangle((10, 13, 13, 14), fill=(250, 206, 96, 255))
        draw.point((10, 15), fill=(250, 206, 96, 255))
    elif tide:
        # A bell over hanging tentacles, its heart lit.
        draw.rectangle((9, 9, 14, 11), fill=(110, 190, 226, 255))
        draw.rectangle((11, 11, 12, 12), fill=(255, 150, 220, 255))
        for x in (9, 11, 13, 14):
            draw.line([(x, 12), (x, 15)], fill=bright)
    elif bloom:
        # Two blossoms on antler tips over a cream muzzle.
        draw.rectangle((9, 9, 10, 10), fill=bright)
        draw.rectangle((13, 9, 14, 10), fill=bright)
        draw.rectangle((11, 13, 12, 15), fill=(246, 234, 214, 255))
    elif ice:
        # The shrine's crystal over a beak: a diamond above a small triangle.
        draw.polygon([(12, 9), (14, 11), (12, 13), (10, 11)], fill=bright)
        draw.polygon([(10, 14), (14, 14), (12, 15)], fill=(232, 226, 204, 255))
    elif warm:
        draw.polygon([(11, 9), (13, 9), (15, 11), (15, 13),
                      (13, 15), (11, 15), (9, 13), (9, 11)], outline=bright)
        draw.rectangle((11, 11, 12, 13), fill=bright)
    else:
        draw.line([(10, 14), (10, 11), (11, 10), (13, 10), (14, 11), (14, 14)], fill=bright)
        draw.point((12, 13), fill=bright)
    return sheet


def mounted_face(boss, skin, ox, oy):
    if boss in MYTH_FACES:
        return myth_face(boss)
    if not skin:
        return ancient_crest(boss)
    body = Image.open(A / f'textures/entity/{skin}.png').convert('RGBA')
    sheet = Image.new('RGBA', (32, 32), (0, 0, 0, 0))
    sheet.paste(body.crop((ox, oy, ox + 32, oy + 16)), (0, 0))
    eyes = A / f'textures/entity/{skin}_eyes.png'
    if eyes.exists():
        glow = Image.open(eyes).convert('RGBA').crop((ox, oy, ox + 32, oy + 16))
        layer = Image.new('RGBA', (32, 32), (0, 0, 0, 0))
        layer.paste(glow, (0, 0))
        sheet = Image.alpha_composite(sheet, layer)
    if skin == 'briar_ravager':
        # The larger ravager atlas uses 16x20 upright faces. Fit each one to the plaque's cube.
        body = Image.alpha_composite(body, Image.open(eyes).convert('RGBA'))
        sheet = Image.new('RGBA', (32, 32))
        for slot, box in enumerate(((0, 16, 16, 36), (16, 16, 32, 36),
                                    (32, 16, 48, 36), (48, 16, 64, 36))):
            sheet.paste(body.crop(box).resize((8, 8), Image.Resampling.NEAREST), (slot * 8, 8))
        for slot in (1, 2):
            sheet.paste(body.crop((slot * 16, 0, slot * 16 + 16, 16))
                        .resize((8, 8), Image.Resampling.NEAREST), (slot * 8, 0))
    return sheet


for boss, (skin, name, (ox, oy)) in BOSSES.items():
    face_png = A / f'textures/block/{boss}_head.png'
    face_img = mounted_face(boss, skin, ox, oy)
    if boss in WORLD:
        world_boss_glow.shimmer(face_img).save(face_png)
        world_boss_glow.mcmeta(face_png)
    else:
        face_img.save(face_png)
    block = f'{boss}_head'
    model = {'parent': 'minecraft:block/block',
             'textures': {'head': f'lightborn:block/{block}', 'oak': 'minecraft:block/oak_planks',
                          'ivory': 'minecraft:block/quartz_block_side', 'teal': 'minecraft:block/cyan_concrete',
                          'particle': 'minecraft:block/oak_planks'},
             'elements': PLAQUE + [dict(HEAD, light_emission=15) if boss in WORLD else HEAD],
             'display': {'gui': {'rotation': [20, 200, 0], 'translation': [0, 0, 0], 'scale': [.8, .8, .8]},
                         'fixed': {'rotation': [0, 180, 0], 'scale': [.8, .8, .8]}}}
    write(A, f'models/block/{block}.json', model)
    write(A, f'models/item/{block}.json', {'parent': f'lightborn:block/{block}'})
    write(A, f'items/{block}.json', {'model': {'type': 'minecraft:model', 'model': f'lightborn:item/{block}'}})
    write(A, f'blockstates/{block}.json', {'variants': {f'facing={f}': {'model': f'lightborn:block/{block}', 'y': y}
                                                        for f, y in (('north', 0), ('east', 90), ('south', 180), ('west', 270))}})
    write(D, f'loot_table/blocks/{block}.json', {'type': 'minecraft:block', 'pools': [{'rolls': 1, 'entries': [
        {'type': 'minecraft:item', 'name': f'lightborn:{block}'}], 'condition': {'type': 'minecraft:survives_explosion'}}]})

lang = A / 'lang/en_us.json'
j = json.loads(lang.read_text(encoding='utf-8'))
j.update({f'block.lightborn.{boss}_head': f'Mounted Head of {name}' for boss, (_, name, _) in BOSSES.items()})
lang.write_text(json.dumps(j, ensure_ascii=False, indent=2) + '\n', encoding='utf-8')
print(f'Mounted {len(BOSSES)} boss heads: textures, models, block states, drops and names.')
