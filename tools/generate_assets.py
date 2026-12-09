#!/usr/bin/env python3
"""Synthesizes the original Wemmbu Dweller sound files (audio only; textures: tools/generate_skin.py).

Usage:  python3 tools/generate_assets.py [--force]
Existing .ogg files are NEVER overwritten unless --force is given, so the shipped audio is preserved.
Needs:  numpy, ffmpeg (with libvorbis) on PATH.
"""
import os, sys, subprocess, tempfile, wave
import numpy as np

ROOT = os.path.join(os.path.dirname(os.path.abspath(__file__)), "..")
ASSETS = os.path.join(ROOT, "src/main/resources/assets/wemmbu_dweller")
SND_DIR = os.path.join(ASSETS, "sounds/entity/dweller")
os.makedirs(SND_DIR, exist_ok=True)
rng = np.random.default_rng(1337)

# ------------------------------------------------------------------- audio
SR = 44100

def t_axis(d): return np.arange(int(SR * d)) / SR
def norm(x, peak=0.85): return x / (np.max(np.abs(x)) + 1e-9) * peak
def env_ad(n, a=0.01, d=0.3):
    t = np.arange(n) / SR
    return np.minimum(t / max(a, 1e-4), 1) * np.exp(-t / d)

def fft_filter(x, lo, hi):
    X = np.fft.rfft(x); f = np.fft.rfftfreq(len(x), 1 / SR)
    X[(f < lo) | (f > hi)] = 0
    return np.fft.irfft(X, len(x))

def bitcrush(x, bits=6, hold=3):
    q = 2 ** (bits - 1)
    y = np.round(x * q) / q
    return np.repeat(y[::hold], hold)[: len(x)]

def stutter(x, n=5, slice_ms=(30, 90)):
    x = x.copy()
    for _ in range(n):
        L = int(SR * rng.uniform(*[s / 1000 for s in slice_ms])); s = int(rng.integers(0, max(1, len(x) - L * 4)))
        seg = x[s:s + L]
        reps = int(rng.integers(2, 4))
        x[s:s + L * reps] = np.tile(seg, reps)[: len(x[s:s + L * reps])]
    return x

def resample(x, factor):  # factor<1 lowers pitch
    idx = np.arange(0, len(x) - 1, factor)
    return np.interp(idx, np.arange(len(x)), x)

def reverb(x, decay=0.5, taps=14):
    out = x.copy()
    for _ in range(taps):
        d = int(SR * rng.uniform(0.02, 0.35)); g = rng.uniform(0.1, decay) * (1 - d / (0.4 * SR))
        out[d:] += x[:-d] * g
    return out

FORMANTS = {"a": (700, 1200, 2600), "o": (450, 800, 2500), "u": (330, 700, 2400), "i": (300, 2200, 3000), "e": (500, 1800, 2500)}

def voice(dur, f0_curve, vowels, vib=5.5, breath=0.12):
    t = t_axis(dur); n = len(t)
    f0 = np.interp(t, np.linspace(0, dur, len(f0_curve)), f0_curve) * (1 + 0.02 * np.sin(2 * np.pi * vib * t))
    phase = np.cumsum(f0) / SR
    # vowel formant tracks
    keys = np.linspace(0, dur, len(vowels))
    F = [np.interp(t, keys, [FORMANTS[v][i] for v in vowels]) for i in range(3)]
    out = np.zeros(n)
    for k in range(1, 46):
        hf = f0 * k
        amp = sum(np.exp(-0.5 * ((hf - F[i]) / (120 + 60 * i)) ** 2) * (1.0 / (i + 1)) for i in range(3))
        out += np.sin(2 * np.pi * phase * k) * amp / (k ** 0.5) * (hf < 6000)
    noise = fft_filter(rng.normal(size=n), 800, 5000) * breath
    return out + noise * np.abs(out).mean() * 3

def whisper(dur, syll=6):
    n = int(SR * dur); t = np.arange(n) / SR
    base = rng.normal(size=n)
    out = np.zeros(n)
    for s in range(syll):
        c = rng.uniform(0.1, dur - 0.1); w = rng.uniform(0.07, 0.18)
        band = fft_filter(base, rng.uniform(500, 1500), rng.uniform(2500, 6500))
        out += band * np.exp(-0.5 * ((t - c) / w) ** 2)
    return out * (1 + 0.5 * np.sin(2 * np.pi * rng.uniform(4, 9) * t))

def metal_hit(n, freqs, decays, amps):
    t = np.arange(n) / SR
    return sum(a * np.sin(2 * np.pi * f * t + rng.uniform(0, 6)) * np.exp(-t / d) for f, d, a in zip(freqs, decays, amps))

def rattle(dur, density=22, power=1.0):
    n = int(SR * dur); out = np.zeros(n)
    for _ in range(int(density * dur)):
        s = int(rng.uniform(0, 0.9) * n)
        L = min(n - s, int(SR * 0.25))
        freqs = rng.uniform(900, 6500, size=5); dec = rng.uniform(0.01, 0.08, size=5); amp = rng.uniform(0.2, 1, size=5)
        out[s:s + L] += metal_hit(L, freqs, dec, amp) * rng.uniform(0.2, 1.0) * power
    return out

def fade(x, f=0.01):
    k = int(SR * f); x = x.copy(); x[:k] *= np.linspace(0, 1, k); x[-k:] *= np.linspace(1, 0, k); return x

def save(name, x, peak=0.85):
    out = os.path.join(SND_DIR, name + ".ogg")
    if os.path.exists(out) and "--force" not in sys.argv:
        print("keep existing", name); return
    x = fade(norm(np.asarray(x, dtype=np.float64), peak))
    pcm = (x * 32767).astype("<i2")
    with tempfile.NamedTemporaryFile(suffix=".wav", delete=False) as tmp:
        with wave.open(tmp.name, "wb") as w:
            w.setnchannels(1); w.setsampwidth(2); w.setframerate(SR); w.writeframes(pcm.tobytes())
    out = os.path.join(SND_DIR, name + ".ogg")
    subprocess.run(["ffmpeg", "-y", "-loglevel", "error", "-i", tmp.name, "-c:a", "libvorbis", "-q:a", "4", "-ac", "1", out], check=True)
    os.unlink(tmp.name)
    print("sound", name, round(len(x) / SR, 2), "s")

# whispers (ambient)
for i, d in enumerate((2.6, 3.1), 1):
    w = whisper(d, 7 + i)
    w = reverb(bitcrush(w, 7, 2), 0.5)
    save(f"whisper_{i}", w * (0.6 + 0.4 * np.sin(np.linspace(0, 3, len(w)))), 0.7)

# SMP echoes: corrupted voice-like calls (no words)
echo_specs = [(1.8, [180, 210, 150, 110], "aou"), (2.2, [130, 170, 260, 140], "oai"), (1.6, [240, 200, 170, 90], "eua")]
for i, (d, f0, vw) in enumerate(echo_specs, 1):
    v = voice(d, f0, list(vw))
    v = v * env_ad(len(v), 0.08, d * 0.7)
    v = stutter(bitcrush(v, 6, 2), 6)
    v = reverb(v, 0.6)
    v = v + 0.3 * resample(v, 0.5)[: len(v)] if len(v) > 2 else v
    save(f"echo_{i}", v, 0.75)

# flail
r1 = rattle(1.4, 26, 1.0); r2 = rattle(1.0, 18, 0.9)
save("rattle_1", r1 * env_ad(len(r1), 0.02, 1.0), 0.8)
save("rattle_2", r2 * env_ad(len(r2), 0.02, 0.7), 0.8)
n = int(SR * 0.7); t = np.arange(n) / SR
sw = fft_filter(rng.normal(size=n), 300, 3500) * np.sin(np.pi * t / 0.7) ** 2
sw += 0.5 * rattle(0.7, 18, 0.7)
save("swing", sw, 0.85)
n = int(SR * 1.6); t = np.arange(n) / SR
thump = np.sin(2 * np.pi * (70 * np.exp(-t * 6) + 28) * t) * np.exp(-t / 0.25)
crash = fft_filter(rng.normal(size=n), 200, 8000) * np.exp(-t / 0.08)
ring = metal_hit(n, [310, 733, 1290, 2140, 3300], [0.5, 0.35, 0.25, 0.15, 0.1], [1, .7, .5, .4, .3])
tail = rattle(1.6, 14, .5) * np.exp(-t / 0.6)
save("slam", thump * 1.4 + crash + ring * 0.3 + tail * 0.4, 0.95)

# teleport: reverse swell + digital arpeggio + sub drop
n = int(SR * 1.3); t = np.arange(n) / SR
swell = fft_filter(rng.normal(size=n), 150, 5000) * (t / 1.3) ** 2
arp = np.zeros(n)
for k in range(10):
    s = int(rng.uniform(0, 1.0) * n); L = int(SR * 0.05)
    f = rng.choice([220, 330, 466, 622, 932]) * rng.choice([1, 2])
    arp[s:s + L] += np.sign(np.sin(2 * np.pi * f * np.arange(L) / SR))[: n - s] * 0.5
drop = np.sin(2 * np.pi * (120 * np.exp(-t * 3) + 30) * t) * np.exp(-t / 0.5) * (t > 0.9)
save("teleport", bitcrush(swell + arp * 0.4 + drop * 2, 5, 2), 0.85)

# hunt start: drone + rising dissonant scream + reverse swell
n = int(SR * 3.2); t = np.arange(n) / SR
drone = np.sign(np.sin(2 * np.pi * 43 * t)) * 0.2 + np.sin(2 * np.pi * 46.5 * t) * 0.3
drone = fft_filter(drone, 20, 400)
scream = voice(3.2, [300, 420, 700, 560], list("aeia")) * np.minimum(t / 0.6, 1) * np.exp(-np.maximum(t - 1.5, 0) / 0.8)
scream = np.tanh(bitcrush(scream / (np.abs(scream).max() + 1e-9) * 3, 7, 2))
rev = fft_filter(rng.normal(size=n), 100, 6000) * (t / 3.2) ** 3 * 0.5
save("hunt_start", reverb(drone * 1.2 + scream * 0.8 + rev, 0.4), 0.95)

# vanish: reversed whisper + soft thud
w = whisper(1.2, 4)[::-1] * 1.0
n = len(w); t = np.arange(n) / SR
w = w + np.sin(2 * np.pi * 55 * t) * np.exp(-np.maximum(1.0 - t, 0) * 0) * (t > 1.0) * np.exp(-(t - 1.0) / 0.1) * 3
save("vanish", reverb(w, 0.4), 0.7)

# steps: heavy drag + creak
for i in (1, 2):
    n = int(SR * 0.55); t = np.arange(n) / SR
    th = np.sin(2 * np.pi * (rng.uniform(60, 80) * np.exp(-t * 14) + 38) * t) * np.exp(-t / 0.08)
    creak = np.sin(2 * np.pi * np.cumsum(rng.uniform(260, 380) + 80 * np.sin(2 * np.pi * 14 * t)) / SR) * np.exp(-t / 0.15) * 0.15
    drag = fft_filter(rng.normal(size=n), 300, 2500) * np.exp(-t / 0.2) * 0.18
    tick = metal_hit(n, [2800, 4100], [0.02, 0.015], [1, .6]) * 0.08
    save(f"step_{i}", th + creak + drag + tick, 0.8)

# hurt / death
v = voice(0.9, [260, 200, 120], list("aoe")); v = v * env_ad(len(v), 0.02, 0.45)
save("hurt", reverb(bitcrush(v, 6, 2), 0.4), 0.85)
v = voice(3.0, [220, 180, 120, 55], list("aouo")) * np.exp(-t_axis(3.0) / 1.4)
v = reverb(stutter(bitcrush(v, 5, 3), 4), 0.6)
v = v + rattle(3.0, 6, 0.4) * np.exp(-t_axis(3.0) / 1.0)
save("death", v, 0.9)
print("done")
