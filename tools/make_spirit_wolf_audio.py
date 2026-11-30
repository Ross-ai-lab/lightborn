"""Build the Spirit Wolves' positional sounds from recorded dogs and soft movement Foley."""

from pathlib import Path
import subprocess

import numpy as np
from scipy.signal import butter, sosfilt


RATE = 32000
ROOT = Path(__file__).resolve().parent.parent
SOURCE = ROOT / ".preview/spirit-wolf-recordings"
OUT = ROOT / "src/main/resources/assets/lightborn/sounds/spirit_wolf"
RANDOM = np.random.default_rng(9412)


def envelope(length, attack, release):
    time = np.arange(length) / RATE
    return np.minimum(time / attack, 1) * np.minimum((time[-1] - time) / release, 1)


def filter_audio(audio, low, high):
    return sosfilt(butter(2, (low, high), btype="bandpass", fs=RATE, output="sos"), audio)


def recording(name, start=0, end=None):
    pcm = subprocess.check_output(
        ["ffmpeg", "-v", "error", "-i", str(SOURCE / name), "-f", "f32le", "-ar", str(RATE), "-ac", "1", "pipe:1"]
    )
    audio = np.frombuffer(pcm, dtype="<f4")[round(start * RATE):None if end is None else round(end * RATE)]
    if len(audio) < RATE // 20:
        raise ValueError(f"Recording is too short: {name}")
    return filter_audio(audio, 105, 6900) * envelope(len(audio), .011, .055)


def echo(dry, wet):
    result = np.pad(dry, (0, round(.24 * RATE)))
    reflected = filter_audio(dry, 170, 4200)
    for delay, weight in ((.043, .39), (.079, .28), (.128, .22), (.196, .11)):
        lag = round(delay * RATE)
        result[lag:lag + len(dry)] += reflected * wet * weight
    return result


def foley(duration, low, high, decay):
    size = round(duration * RATE)
    time = np.arange(size) / RATE
    noise = filter_audio(RANDOM.standard_normal(size), low, high)
    return noise * np.exp(-decay * time) * envelope(size, .011, .08)


def sequence(*clips):
    gap = np.zeros(round(.13 * RATE))
    pieces = []
    for clip in clips:
        if pieces:
            pieces.append(gap)
        pieces.append(clip)
    return np.concatenate(pieces)


def write(name, dry, peak, wet=.14):
    audio = echo(dry, wet)
    audio *= peak / np.max(np.abs(audio))
    subprocess.run(
        ["ffmpeg", "-v", "error", "-nostdin", "-y", "-f", "f32le", "-ar", str(RATE), "-ac", "1",
         "-i", "pipe:0", "-c:a", "libvorbis", "-q:a", "5", str(OUT / (name + ".ogg"))],
        input=np.ascontiguousarray(audio, dtype="<f4").tobytes(),
        check=True,
    )


def main():
    OUT.mkdir(parents=True, exist_ok=True)
    # Short close barks from the Dog sounds pack, a recorded growl, and two phrases of a dog howl.
    bark_a = recording("Dog/Dog Bark 2.wav")
    bark_b = recording("Dog/Dog Bark 3.wav")
    growl = recording("dog-growl.ogg")
    howl = recording("dogs-bark-and-howl.mp3", .20, 2.65)
    distant_howl = recording("dogs-bark-and-howl.mp3", 3.43, 4.38)
    short_growl = growl[:round(.42 * RATE)]
    short_growl = short_growl * envelope(len(short_growl), .011, .055)

    write("summon", sequence(bark_b, distant_howl * .55), .71, .23)
    write("howl", howl, .75, .23)
    write("ambient_1", bark_a, .37)
    write("ambient_2", bark_b, .37)
    write("growl_1", growl, .54, .17)
    write("growl_2", sequence(short_growl * .75, bark_b * .45), .53, .16)
    write("bite_1", filter_audio(bark_a, 300, 4200), .56, .10)
    write("bite_2", filter_audio(bark_b, 320, 4700), .53, .10)
    for index, cut in enumerate((950, 1210, 1080), 1):
        write(f"step_{index}", foley(.17, 125, cut, 22), .35, .07)
    write("shake", foley(.48, 500, 3600, 7), .42, .11)
    write("wake", foley(.38, 210, 2700, 6), .37, .10)
    write("attune", filter_audio(bark_b, 200, 2100), .33, .18)
    write("fade", foley(.67, 190, 1900, 4), .32, .24)


if __name__ == "__main__":
    main()
