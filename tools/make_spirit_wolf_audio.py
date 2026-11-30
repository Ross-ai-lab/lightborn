"""Synthesize the Spirit Wolves' original mono sound effects and encode them with FFmpeg."""

from pathlib import Path
import subprocess

import numpy as np
from scipy.signal import butter, sosfilt


RATE = 32000
OUT = Path(__file__).resolve().parent.parent / "src/main/resources/assets/lightborn/sounds/spirit_wolf"
RANDOM = np.random.default_rng(9412)


def time(seconds):
    return np.arange(round(seconds * RATE)) / RATE


def window(t, attack, tail):
    return np.sin(np.pi / 2 * np.clip(t / attack, 0, 1)) ** 2 * np.clip((t[-1] - t) / tail, 0, 1) ** 2


def phase(freq):
    return np.cumsum(freq) * (2 * np.pi / RATE)


def air(t, low, high):
    filt = butter(2, (low, high), btype="bandpass", fs=RATE, output="sos")
    return sosfilt(filt, RANDOM.standard_normal(len(t)))


def voice(t, pitch, color):
    vibrato = 1 + .024 * np.sin(t * 2 * np.pi * 5.3) + .008 * np.sin(t * 13)
    pitch = pitch * vibrato
    angle = phase(pitch)
    formants = np.interp(t / t[-1], (0, .5, 1), color)
    return sum(
        np.sin(angle * n + .085 * n) * (
            .28 / n + .75 * np.exp(-((n * pitch - formants) / 195) ** 2) / n**.55
            + .25 * np.exp(-((n * pitch - 1220) / 350) ** 2) / n**.65
        )
        for n in range(1, 16)
    )


def echo(wave, reflection=.21):
    result = np.pad(wave, (0, round(.31 * RATE)))
    for gap, level in ((.051, .62), (.087, .44), (.137, .38), (.211, .18), (.287, .11)):
        lag = round(gap * RATE)
        result[lag:lag + len(wave)] += wave * level * reflection
    return result


def howl():
    t = time(2.55)
    pitch = np.interp(t, (0, .27, .75, 1.32, 1.86, 2.55), (140, 195, 280, 264, 188, 128))
    soprano = voice(t, pitch, (540, 760, 410))
    low = voice(t, pitch * .5, (400, 490, 290))
    air_layer = air(t, 350, 3400) * .24
    return echo((.76 * soprano + .38 * low + air_layer) * window(t, .23, 1.04), .56)


def call(shift=1, angry=False):
    t = time(1.02 if angry else 1.3)
    pitch = np.interp(t / t[-1], (0, .22, .65, 1), (98, 129, 116, 73)) * shift
    if angry:
        rough = 1 + .33 * np.sin(phase(pitch * .49)) + .19 * np.sin(t * 188)
        wave = (.6 * voice(t, pitch, (280, 420, 285)) + .39 * air(t, 85, 850)) * rough
    else:
        wave = .49 * voice(t, pitch, (410, 460, 320)) + .26 * air(t, 290, 2100)
    return echo(wave * window(t, .11, .61), .31)


def chime(frequencies, spacing, length, wave_swell):
    t = time(length)
    wave = np.zeros_like(t)
    for index, note in enumerate(frequencies):
        age = t - spacing * index
        front = np.maximum(age, 0)
        bell = sum(np.sin(2 * np.pi * note * harmonic * front) * amp * np.exp(-front * decay)
                   for harmonic, amp, decay in ((1, 1, 3.8), (2.005, .24, 6), (3.012, .15, 8), (4.61, .07, 12)))
        wave += bell * (1 - np.exp(-front * 160)) * .45
    wave += wave_swell * air(t, 180, 2100) * np.sin(np.pi * t / t[-1]) ** 2
    return wave * window(t, .026, .3)


def summon():
    t = time(1.8)
    pitch = np.interp(t, (0, .36, .85, 1.8), (62, 75, 110, 95))
    swell = .48 * voice(t, pitch, (320, 470, 420)) * window(t, .34, .78)
    return echo(swell + .73 * chime((196, 293.66, 392, 523.25), .14, 1.8, .23), .52)


def fade():
    return echo(chime((660, 440, 293.66), .13, 1.45, .28) * .8, .48)


def step(shift):
    t = time(.19)
    body = np.sin(phase(shift * (83 + 124 * np.exp(-t * 26)))) * np.exp(-t * 30)
    sift = air(t, 230, 2500) * np.exp(-t * 27)
    return (.65 * body + .6 * sift) * window(t, .016, .07)


def bite(shift):
    t = time(.38)
    edge = (np.sin(phase(shift * (590 * np.exp(-t * 9) + 95))) * .32 + air(t, 690, 4100) * .41)
    body = np.sin(phase(shift * (103 + 245 * np.exp(-t * 33)))) * np.exp(-t * 20)
    return echo((edge + .7 * body) * np.exp(-t * 12) * window(t, .012, .14))


def shake():
    t = time(.61)
    flecks = air(t, 440, 4500) * (.65 + .35 * np.sin(t * 65) ** 2)
    return echo(flecks * window(t, .11, .37) * .45 + .26 * chime((490, 730), .085, .61, .0))


def wake():
    t = time(.43)
    splash = air(t, 180, 2600) * (.65 + .35 * np.sin(t * 38))
    trail = np.sin(phase(156 + 210 * np.exp(-t * 8))) * .23
    return echo((splash + trail) * window(t, .055, .24) * .48, .17)


def write(name, wave, level):
    wave = wave / max(np.max(np.abs(wave)), 1e-8) * level
    pcm = np.ascontiguousarray(wave, dtype="<f4").tobytes()
    subprocess.run(
        ["ffmpeg", "-hide_banner", "-loglevel", "error", "-nostdin", "-y", "-f", "f32le", "-ar", str(RATE),
         "-ac", "1", "-i", "pipe:0", "-c:a", "libvorbis", "-q:a", "5", str(OUT / (name + ".ogg"))],
        input=pcm, check=True,
    )


def main():
    OUT.mkdir(parents=True, exist_ok=True)
    write("summon", summon(), .82)
    write("howl", howl(), .79)
    write("fade", fade(), .60)
    write("shake", shake(), .49)
    write("wake", wake(), .43)
    write("attune", echo(chime((523.25, 783.99), .067, .53, .09)), .51)
    for i, shift in enumerate((.93, 1.08), 1):
        write(f"ambient_{i}", call(shift), .47)
        write(f"growl_{i}", call(shift, angry=True), .54)
        write(f"bite_{i}", bite(shift), .65)
    for i, shift in enumerate((.91, 1, 1.11), 1):
        write(f"step_{i}", step(shift), .49)


if __name__ == "__main__":
    main()
