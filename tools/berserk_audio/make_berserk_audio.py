#!/usr/bin/env python3
"""Builds the three Berserker Fury sounds from the scream in the supplied video.

usage: make_berserk_audio.py <video.mp4> <out_dir> [java_table_out]

  berserk_scream_intro.ogg  the whole scream of the clip (about 6.3 s), played once at the start:
                            the quieter growling lead-in (0-0.7 s) and the step up to the full scream
                            (0.7-1.4 s) are kept untouched; 10 ms fade-in against a click, 90 ms fade-out so the
                            file never ends on a cut (the chase loop fades in over the same ticks)
  berserk_scream_loop.ogg   3.0 s seamless loop of the sustained part of the clip (equal-power crossfade of the
                            seam inside the file), a little quieter than the intro
  berserk_roar.ogg          the short extra roar: another part of the clip, pitched down, with a short echo

Also prints the loudness envelope of the intro (20 ms steps, 0..1) as a Java array: the animation, the face and the
screen distortion follow the real audio with it.
"""
import subprocess, sys, os, wave, struct
import numpy as np

SR = 44100

def run(*a):
    subprocess.run(a, check=True, stdout=subprocess.DEVNULL, stderr=subprocess.DEVNULL)

def read_wav(p):
    w = wave.open(p)
    x = np.frombuffer(w.readframes(w.getnframes()), dtype=np.int16).astype(np.float64) / 32768.0
    ch = w.getnchannels()
    return x.reshape(-1, ch).mean(axis=1) if ch > 1 else x

def write_wav(p, x):
    x = np.clip(x, -1.0, 1.0)
    w = wave.open(p, "wb"); w.setnchannels(1); w.setsampwidth(2); w.setframerate(SR)
    w.writeframes((x * 32767.0).astype("<i2").tobytes()); w.close()

def ogg(wav, out):
    run("ffmpeg", "-y", "-i", wav, "-ac", "1", "-ar", str(SR), "-c:a", "libvorbis", "-q:a", "6", out)

def main():
    video, outdir = sys.argv[1], sys.argv[2]
    tmp = os.path.join(outdir, "_tmp"); os.makedirs(tmp, exist_ok=True)
    full = os.path.join(tmp, "full.wav")
    run("ffmpeg", "-y", "-i", video, "-vn", "-ac", "2", "-ar", str(SR), full)
    m = read_wav(full)
    # stereo -> mono happens in read_wav (Minecraft only attenuates mono sounds with distance)

    # ---- intro: the WHOLE scream of the video (about 6.3 s), played once; the animation (1.5 s) and the screen warp follow its first 1.5 s
    intro = m.copy()
    intro -= intro.mean()
    fi, fo = int(0.010 * SR), int(0.120 * SR)
    intro[:fi] *= np.sin(np.linspace(0, np.pi / 2, fi)) ** 2
    intro[-fo:] *= np.cos(np.linspace(0, np.pi / 2, fo)) ** 2
    intro *= 0.90
    write_wav(os.path.join(tmp, "intro.wav"), intro)
    ogg(os.path.join(tmp, "intro.wav"), os.path.join(outdir, "berserk_scream_intro.ogg"))

    # ---- loop: 3.0 s with the seam crossfaded inside the file
    N, R, s0 = int(3.0 * SR), int(0.30 * SR), int(1.7 * SR)
    S = m[s0:s0 + N + R].copy()
    t = np.linspace(0, np.pi / 2, R)
    loop = S[:N].copy()
    loop[:R] = S[:R] * np.sin(t) + S[N:N + R] * np.cos(t)
    loop -= loop.mean()
    loop *= 0.80
    write_wav(os.path.join(tmp, "loop.wav"), loop)
    ogg(os.path.join(tmp, "loop.wav"), os.path.join(outdir, "berserk_scream_loop.ogg"))

    # ---- roar: another slice, pitched down, a little echo
    sl = os.path.join(tmp, "roar_src.wav")
    write_wav(sl, m[int(4.30 * SR):int(5.35 * SR)])
    roar = os.path.join(tmp, "roar.wav")
    run("ffmpeg", "-y", "-i", sl, "-af",
        "asetrate=%d*0.78,aresample=%d,lowpass=f=7500,aecho=0.8:0.55:70|130:0.30|0.18,afade=t=in:d=0.04,afade=t=out:st=1.0:d=0.34,volume=0.85" % (SR, SR),
        "-ac", "1", roar)
    ogg(roar, os.path.join(outdir, "berserk_roar.ogg"))

    # ---- envelope table of the intro (20 ms steps)
    hop = int(0.02 * SR)
    n = int(round(1.5 * SR))   # the first 1.5 s only: that is the length of the animation
    env = np.array([np.sqrt(np.mean(intro[i:i + hop] ** 2)) for i in range(0, n - hop + 1, hop)])
    env = np.convolve(np.pad(env, 1, mode="edge"), [0.25, 0.5, 0.25], mode="valid")
    env /= env.max()
    for f in ("intro", "loop"):
        pass
    print("// %d values, 20 ms apart, 1.0 = loudest moment of the intro" % len(env))
    print("{" + ", ".join("%.3ff" % v for v in env) + "}")

if __name__ == "__main__":
    main()
