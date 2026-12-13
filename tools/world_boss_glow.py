"""The shimmer a world boss's mounted head and spawn egg wear (owner, 2026-12-13: they "should glow and have visual
animations" like the staffs and the Spellstone). Turns one sprite into an animated strip: a band of gold-white light
sweeps across it corner to corner, then rests, while its brightest pixels (eyes, lit windows) breathe brighter and
dimmer. Used by make_heads.py and make_textures.py; writes the .mcmeta beside the strip.
"""
import json
import math
from pathlib import Path

from PIL import Image

FRAMES, FRAMETIME = 32, 2  # 32 frames, 2 ticks each, interpolated: one sweep every 3.2 seconds
LIGHT = (255, 238, 176)


def shimmer(img):
    img = img.convert("RGBA")
    w, h = img.size
    strip = Image.new("RGBA", (w, h * FRAMES))
    for f in range(FRAMES):
        t = f / FRAMES
        centre = t * 1.7 - .35  # the band crosses in the first two thirds, then the sprite rests
        breath = .5 + .5 * math.sin(2 * math.pi * t)
        frame = img.copy()
        px = frame.load()
        for y in range(h):
            for x in range(w):
                r, g, b, a = px[x, y]
                if a == 0:
                    continue
                along = (x + y) / (w + h - 2)
                band = max(0.0, 1 - abs(along - centre) / .13)
                lum = (r + g + b) / 765
                glow = min(1.0, band * .8 + (breath * .35 if lum > .62 else breath * .08))
                px[x, y] = (round(r + (LIGHT[0] - r) * glow), round(g + (LIGHT[1] - g) * glow),
                            round(b + (LIGHT[2] - b) * glow), a)
        strip.paste(frame, (0, f * h))
    return strip


def mcmeta(png: Path):
    Path(str(png) + ".mcmeta").write_text(
        json.dumps({"animation": {"frametime": FRAMETIME, "interpolate": True}}, indent=2) + "\n", encoding="utf-8")
