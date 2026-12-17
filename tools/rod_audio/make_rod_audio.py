"""Synthesises the four fishing-rod sounds (original, procedural) and encodes them as .ogg with ffmpeg.

Run from the repo root:  python3 tools/rod_audio/make_rod_audio.py
Writes src/main/resources/assets/wemmbu_dweller/sounds/entity/dweller/rod_{cast,hook,reel,snap}.ogg and prints their lengths.
"""
import subprocess
import tempfile
import os
import numpy as np
from scipy.io import wavfile
from scipy.signal import butter, sosfilt

SR = 44100
OUT = "src/main/resources/assets/wemmbu_dweller/sounds/entity/dweller/"
rng = np.random.default_rng(404)


def t_axis(d):
    return np.arange(int(SR * d)) / SR


def noise(n):
    return rng.standard_normal(n)


def band(x, lo, hi):
    sos = butter(2, [lo, hi], btype="band", fs=SR, output="sos")
    return sosfilt(sos, x)


def low(x, f):
    return sosfilt(butter(2, f, btype="low", fs=SR, output="sos"), x)


def env(t, a, d):
    """attack a, exponential decay constant d"""
    return np.minimum(t / max(a, 1e-4), 1.0) * np.exp(-np.maximum(t - a, 0) / d)


def place(buf, sig, at):
    i = int(at * SR)
    n = min(len(sig), len(buf) - i)
    if n > 0:
        buf[i:i + n] += sig[:n]


def norm(x, peak=0.85):
    x = x - np.mean(x)
    m = np.max(np.abs(x)) + 1e-9
    x = x / m * peak
    fade = int(0.01 * SR)
    x[-fade:] *= np.linspace(1, 0, fade)
    return x


def creak(d, f0, f1, amt=1.0):
    t = t_axis(d)
    f = f0 + (f1 - f0) * t / d + 6 * np.sin(2 * np.pi * 23 * t)
    ph = 2 * np.pi * np.cumsum(f) / SR
    s = np.sign(np.sin(ph)) * 0.3 + np.sin(ph) * 0.5 + np.sin(2.3 * ph) * 0.2
    s *= (1 + 0.5 * band(noise(len(t)), 80, 400))
    return s * np.sin(np.pi * t / d) ** 0.6 * amt


def zing(d, f0, f1, vib=18):
    t = t_axis(d)
    f = f0 + (f1 - f0) * (t / d) + 40 * np.sin(2 * np.pi * vib * t) * np.exp(-t / (d * 0.5))
    ph = 2 * np.pi * np.cumsum(f) / SR
    return (np.sin(ph) + 0.35 * np.sin(2 * ph)) * np.exp(-t / (d * 0.35))


def make_cast():
    b = np.zeros(int(SR * 1.3))
    place(b, creak(0.42, 90, 150, 0.55), 0.0)                      # the rod bending back
    t = t_axis(0.5)
    sweep = band(noise(len(t)), 500, 5000) * np.sin(np.pi * np.clip(t / 0.5, 0, 1)) ** 2      # the whip
    place(b, sweep * 1.0, 0.42)
    place(b, zing(0.8, 3400, 1500) * 0.28, 0.5)                    # the line singing out
    place(b, low(noise(int(SR * 0.3)), 300) * env(t_axis(0.3), 0.01, 0.08) * 0.5, 0.42)
    return norm(b)


def make_hook():
    b = np.zeros(int(SR * 1.0))
    t = t_axis(0.5)
    place(b, low(noise(len(t)), 1800) * env(t, 0.002, 0.05) * 1.0, 0.0)           # the thwack
    place(b, np.sin(2 * np.pi * 70 * t * (1 - 0.3 * t)) * env(t, 0.003, 0.12) * 1.2, 0.0)   # the thud
    tm = t_axis(0.9)
    metal = sum(a * np.sin(2 * np.pi * f * tm + k) * np.exp(-tm / dec) for k, (f, a, dec) in
                enumerate(((1210, 0.5, 0.25), (1890, 0.35, 0.18), (3110, 0.25, 0.12), (4570, 0.12, 0.08))))
    place(b, metal * 0.45, 0.01)                                                    # metallic snag
    for k, at in enumerate((0.05, 0.11, 0.2)):                                      # flesh / cloth crunch
        n = int(SR * 0.05)
        place(b, band(noise(n), 300, 2500) * env(t_axis(0.05), 0.002, 0.015) * (0.8 - 0.2 * k), at)
    place(b, creak(0.5, 140, 80, 0.4), 0.15)                                        # the line taking the strain
    return norm(b)


def make_reel():
    b = np.zeros(int(SR * 0.9))
    at, gap = 0.02, 0.085
    for k in range(9):
        n = int(SR * 0.03)
        tt = t_axis(0.03)
        click = band(noise(n), 1500, 6000) * env(tt, 0.0005, 0.006) + np.sin(2 * np.pi * 2100 * tt) * env(tt, 0.0005, 0.005) * 0.5
        place(b, click * (0.7 + 0.3 * rng.random()), at)
        at += gap * (1 - 0.025 * k)
    place(b, creak(0.8, 70, 110, 0.5), 0.0)                                         # the rod groaning under load
    place(b, band(noise(int(SR * 0.8)), 200, 900) * 0.12, 0.0)
    return norm(b)


def make_snap():
    b = np.zeros(int(SR * 0.7))
    t = t_axis(0.2)
    place(b, band(noise(len(t)), 2000, 9000) * env(t, 0.0005, 0.02) * 1.0, 0.0)     # the crack
    place(b, zing(0.5, 3800, 900, 30) * 0.45, 0.005)
    place(b, np.sin(2 * np.pi * 120 * t) * env(t, 0.002, 0.05) * 0.5, 0.0)
    return norm(b)


def encode(name, x):
    with tempfile.TemporaryDirectory() as d:
        wav = os.path.join(d, name + ".wav")
        wavfile.write(wav, SR, (x * 32767).astype(np.int16))
        subprocess.run(["ffmpeg", "-y", "-loglevel", "error", "-i", wav, "-c:a", "libvorbis", "-q:a", "5", OUT + name + ".ogg"], check=True)
    print(name, round(len(x) / SR, 3))


if __name__ == "__main__":
    encode("rod_cast", make_cast())
    encode("rod_hook", make_hook())
    encode("rod_reel", make_reel())
    encode("rod_snap", make_snap())
