"""Synthesizes the promo's soundtrack from scratch, so there are no samples to license.

Every sound is a soft wooden pluck, breath or bell in D major pentatonic, timed to frames in Promo.jsx.
The two rising notes on "Caught up" return on the logo.
"""
import wave
from pathlib import Path
import numpy as np

SR, FPS, SECONDS = 48000, 30, 25
rng = np.random.default_rng(7)
dry = np.zeros((SR * SECONDS, 2))
D, E, FS, A, B = 293.66, 329.63, 369.99, 440.0, 493.88


def add(sound, frame, gain=1.0, pan=0.0):
    i = int(frame / FPS * SR)
    sound = sound[: len(dry) - i] * gain
    dry[i : i + len(sound), 0] += sound * np.cos((pan + 1) * np.pi / 4)
    dry[i : i + len(sound), 1] += sound * np.sin((pan + 1) * np.pi / 4)


def t(sec):
    return np.arange(int(SR * sec)) / SR


def soften(x, attack=0.004, release=0.02):
    a, r = int(SR * attack), int(SR * release)
    x = x.copy()
    x[:a] *= np.linspace(0, 1, a)
    x[-r:] *= np.linspace(1, 0, r)
    return x


def pluck(f, sec=0.5):  # kalimba-like: fundamental plus a quick, quiet overtone
    x = t(sec)
    return soften(np.sin(2 * np.pi * f * x) * np.exp(-9 * x) + 0.18 * np.sin(2 * np.pi * f * 3.93 * x) * np.exp(-38 * x))


def bell(f, sec=2.2):
    x = t(sec)
    return soften(sum(g * np.sin(2 * np.pi * f * m * x) * np.exp(-d * x) for m, g, d in [(1, 1, 2.4), (2, 0.25, 4), (3.01, 0.08, 7)]), 0.008, 0.2)


def breath(sec, lo, hi, peak=0.6):  # filtered noise whose brightness glides from lo to hi
    n = int(SR * sec)
    out, low, band = np.zeros(n), 0.0, 0.0
    noise, freq = rng.normal(0, 1, n), np.geomspace(lo, hi, n)
    for i in range(n):
        k = 2 * np.sin(np.pi * freq[i] / SR)
        low += k * band
        band += k * (noise[i] - low - 1.1 * band)
        out[i] = band
    p = int(n * peak)
    env = np.concatenate([np.linspace(0, 1, p) ** 2, np.linspace(1, 0, n - p) ** 2])
    return out * env


def glide(f0, f1, sec):
    f = np.geomspace(f0, f1, int(SR * sec))
    return soften(np.sin(2 * np.pi * np.cumsum(f) / SR) * np.linspace(1, 0.3, len(f)), 0.03, 0.08)


# 1. Ten cards land, climbing and wandering left to right
for i, f in enumerate([D, FS, A, E, B, FS, A, D * 2, B, E * 2]):
    add(pluck(f), i * 4 + 3, 0.20 + 0.008 * i, 0.5 * np.sin(i * 1.7))
# 2. The pile is drawn in, then the widget settles
add(breath(0.8, 300, 1700, 0.75), 88, 0.10)
add(bell(D), 110, 0.16, -0.2)
add(bell(A), 110, 0.11, 0.2)
# 3. A long message shrinks into a short one
add(pluck(A), 276, 0.16)
add(glide(D * 2, D, 0.45), 328, 0.07)
add(pluck(D * 2), 344, 0.24)
add(pluck(FS * 2), 348, 0.16)
# 4. Tap, then the signature two notes: caught up
add(pluck(D / 2, 0.12), 480, 0.35, 0.3)
add(bell(A), 485, 0.17, -0.15)
add(bell(D * 2), 491, 0.17, 0.15)
# 5. Logo: soft lift, the signature again, over a warm chord
add(breath(0.6, 400, 1100, 0.7), 562, 0.06)
for f, p in [(D / 2, 0), (A / 2, -0.4), (FS, 0.4)]:
    add(bell(f, 4.5), 580, 0.11, p)
add(bell(A, 3), 590, 0.13, -0.15)
add(bell(D * 2, 3), 597, 0.14, 0.15)

# Small warm room
x = t(1.3)
size = 2 ** int(np.ceil(np.log2(len(dry) + len(x))))
wet = np.zeros_like(dry)
for c in range(2):
    ir = np.convolve(rng.normal(0, 1, len(x)) * np.exp(-5.5 * x), np.ones(14) / 14, "same")
    ir /= np.sqrt(np.sum(ir**2))
    wet[:, c] = np.fft.irfft(np.fft.rfft(dry[:, c], size) * np.fft.rfft(ir, size), size)[: len(dry)]
mix = dry + 0.22 * wet
mix[-SR // 2 :] *= np.linspace(1, 0, SR // 2)[:, None]
mix *= 10 ** (-7 / 20) / np.max(np.abs(mix))

out = Path(__file__).parent / "public" / "sfx.wav"
out.parent.mkdir(exist_ok=True)
with wave.open(str(out), "wb") as w:
    w.setnchannels(2)
    w.setsampwidth(2)
    w.setframerate(SR)
    w.writeframes((mix * 32767).astype("<i2").tobytes())
for name, a, b in [("cards", 0, 60), ("collapse", 88, 150), ("shorten", 270, 370), ("tap", 478, 520), ("logo", 562, 700)]:
    s = mix[int(a / FPS * SR) : int(b / FPS * SR)]
    print(f"{name:9} peak {20*np.log10(np.abs(s).max()):6.1f} dB  rms {20*np.log10(np.sqrt((s**2).mean())):6.1f} dB")
