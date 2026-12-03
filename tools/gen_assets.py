#!/usr/bin/env python3
"""
Regenerates every binary asset of The Herobrine (textures + sounds) from scratch.
Nothing here is copied from Mojang's files; run it again to tweak the look/sound.

needs: pip install pillow numpy scipy   (+ ffmpeg with libvorbis in PATH for the .ogg files)
"""
import subprocess, tempfile
from pathlib import Path

import numpy as np
from PIL import Image, ImageFilter
from scipy import signal
from scipy.io import wavfile

ROOT = Path(__file__).resolve().parent.parent
RES = ROOT / "src/main/resources"
OWN = RES / "assets/the_herobrine"
MC = RES / "assets/minecraft"
CLASSIC_STEVE = MC / "textures/entity/steve.png"      # from the Classic Edition pack, if installed
CLASSIC_BEDROCK = MC / "textures/block/bedrock.png"
SR = 44100

# ───────────────────────────── palette (own colours, "Steve-like") ─────────────────────────────
HAIR, BROW = (62, 40, 26), (78, 52, 34)
SKIN, SKIN_D = (176, 128, 100), (150, 106, 82)
MOUTH, BEARD = (112, 70, 54), (70, 46, 30)
SHIRT, SHIRT_D = (6, 148, 150), (4, 122, 124)
PANTS, PANTS_D = (54, 54, 140), (42, 42, 112)
SHOE = (84, 84, 88)
WHITE = (255, 255, 255)


def clamp(a):
    return np.clip(a, 0, 255).astype(np.uint8)


# ───────────────────────────── menu panorama ─────────────────────────────
def flat_bedrock_tile(seed, n=16):
    """16x16 tile, 5 flat greys, horizontal streaks (own pattern, not a copy of any Mojang file)."""
    r = np.random.default_rng(seed)
    v = r.random((n, n))
    for _ in range(2):                                   # streaks: copy the left neighbour sometimes
        v = np.where(r.random((n, n)) < .55, np.roll(v, 1, 1), v)
        v = np.where(r.random((n, n)) < .25, np.roll(v, 1, 0), v)
    rank = v.flatten().argsort().argsort() / (n * n)       # 0..1 by rank
    levels = np.array([27, 40, 69, 78, 119])
    cuts = np.array([.30, .55, .75, .90])
    g = levels[np.searchsorted(cuts, rank)].reshape(n, n)
    return Image.fromarray(np.stack([g, g, g], -1).astype(np.uint8), "RGB")


def make_panorama():
    """Uses the Classic Edition pack's bedrock.png when present (else a generated tile).
    Every cube face = the same flat bedrock grid, 8x8 tiles, no tint/vignette/grain. The grid lines up across
    faces, so the rotating menu looks like one big wall of bedrock."""
    base = Image.open(CLASSIC_BEDROCK).convert("RGB") if CLASSIC_BEDROCK.exists() else flat_bedrock_tile(2026)
    tile = base.resize((128, 128), Image.NEAREST)
    face = Image.new("RGB", (1024, 1024))
    for ty in range(8):
        for tx in range(8):
            face.paste(tile, (tx * 128, ty * 128))
    out = MC / "textures/gui/title/background"
    out.mkdir(parents=True, exist_ok=True)
    for i in range(6):
        face.save(out / f"panorama_{i}.png", optimize=True)


# ───────────────────────────── herobrine skin ─────────────────────────────
def head_front(i, j):
    if j <= 1: return HAIR
    if j == 2: return HAIR if i in (0, 7) else SKIN
    if j == 3: return BROW if i in (1, 2, 5, 6) else SKIN
    if j == 4: return WHITE if i in (1, 2, 5, 6) else SKIN      # the white eyes
    if j == 5: return SKIN_D if i in (3, 4) else SKIN
    if j == 6: return MOUTH if i in (3, 4) else SKIN
    return BEARD if i in (2, 3, 4, 5) else SKIN


def faces(u, v, w, h, d):
    return {
        "top": (u + d, v, w, d), "bottom": (u + d + w, v, w, d),
        "right": (u, v + d, d, h), "front": (u + d, v + d, w, h),
        "left": (u + d + w, v + d, d, h), "back": (u + 2 * d + w, v + d, w, h),
    }


def skin_from_classic_steve():
    """Herobrine is Steve with white eyes: take the pack's classic Steve and whiten the irises."""
    img = Image.open(CLASSIC_STEVE).convert("RGBA")
    for x in (9, 10, 13, 14):
        img.putpixel((x, 12), (255, 255, 255, 255))
    img.save(OWN / "textures/entity/herobrine.png")


def make_skin():
    if CLASSIC_STEVE.exists():
        skin_from_classic_steve()
        return
    r = np.random.default_rng(7)
    img = np.zeros((64, 64, 4), np.uint8)

    def paint(rect, fn):
        x, y, w, h = rect
        for j in range(h):
            for i in range(w):
                c = np.array(fn(i, j), dtype=int)
                if tuple(c) != WHITE:
                    c = c + int(r.integers(-5, 6))
                img[y + j, x + i] = [*clamp(c), 255]

    # head
    f = faces(0, 0, 8, 8, 8)
    paint(f["top"], lambda i, j: HAIR)
    paint(f["bottom"], lambda i, j: HAIR)
    paint(f["front"], head_front)
    for k in ("right", "left"):
        paint(f[k], lambda i, j: HAIR if j < 3 else SKIN)
    paint(f["back"], lambda i, j: HAIR if j < 7 else SKIN)
    # torso
    f = faces(16, 16, 8, 12, 4)
    for k, rect in f.items():
        paint(rect, lambda i, j, k=k: SHIRT_D if k in ("bottom", "left", "right") else SHIRT)
    # arms
    for u, v in ((40, 16), (32, 48)):
        f = faces(u, v, 4, 12, 4)
        paint(f["top"], lambda i, j: SHIRT)
        paint(f["bottom"], lambda i, j: SKIN_D)
        for k in ("right", "front", "left", "back"):
            paint(f[k], lambda i, j: SHIRT if j < 4 else SKIN)
    # legs
    for u, v in ((0, 16), (16, 48)):
        f = faces(u, v, 4, 12, 4)
        paint(f["top"], lambda i, j: PANTS)
        paint(f["bottom"], lambda i, j: SHOE)
        for k in ("right", "front", "left", "back"):
            paint(f[k], lambda i, j, k=k: (SHOE if j >= 10 else (PANTS_D if k in ("left", "right") else PANTS)))
    Image.fromarray(img, "RGBA").save(OWN / "textures/entity/herobrine.png")


# ───────────────────────────── jumpscare face + icon ─────────────────────────────
def make_jumpscare():
    r = np.random.default_rng(99)
    cells = np.zeros((8, 8, 3), float)
    if CLASSIC_STEVE.exists():
        cells[:] = np.asarray(Image.open(CLASSIC_STEVE).convert("RGB"))[8:16, 8:16]
        for i in (1, 2, 5, 6):
            cells[4, i] = WHITE                  # all-white eyes
    else:
        for j in range(8):
            for i in range(8):
                cells[j, i] = head_front(i, j)
    for i in (1, 2, 5, 6):                       # sunken eye sockets
        cells[3, i] *= 0.40
        cells[5, i] *= 0.50
    for i in (0, 3, 4, 7):
        cells[4, i] *= 0.60
    for i in (2, 3, 4, 5):
        cells[6, i] = (14, 4, 4)                 # open maw
    for i in (3, 4):
        cells[7, i] = (6, 2, 2)
    base = Image.fromarray(clamp(cells), "RGB").resize((256, 256), Image.NEAREST)
    a = np.asarray(base, dtype=float)

    eye = (a.min(-1) > 250).astype(float)         # bloom around the eyes
    bloom = np.asarray(Image.fromarray(clamp(eye * 255)).filter(ImageFilter.GaussianBlur(11)), dtype=float) / 255
    a = a + bloom[..., None] * 230

    for _ in range(9):                            # glitch slices
        y = int(r.integers(0, 240))
        h = int(r.integers(3, 14))
        dx = int(r.integers(-18, 19))
        a[y:y + h] = np.roll(a[y:y + h], dx, axis=1)
    a[..., 0] = np.roll(a[..., 0], -4, axis=1)    # chromatic aberration
    a[..., 2] = np.roll(a[..., 2], 4, axis=1)

    yy, xx = np.mgrid[0:256, 0:256]
    dist = np.hypot(xx - 128, yy - 118) / 150
    a *= np.clip(1.15 - dist ** 2, 0, 1)[..., None]   # fade to black at the edges
    a[..., 0] *= 1.12
    a *= (0.93 + 0.07 * np.sin(yy * 2.4))[..., None]  # scanlines
    a += r.normal(0, 9, a.shape)                      # grain
    Image.fromarray(clamp(a), "RGB").save(OWN / "textures/gui/jumpscare.png", optimize=True)

    Image.fromarray(clamp(cells), "RGB").resize((128, 128), Image.NEAREST).save(OWN / "icon.png")


# ───────────────────────────── sounds ─────────────────────────────
def T(d): return np.arange(int(SR * d)) / SR


def bp(x, lo, hi):
    b, a = signal.butter(3, [lo / (SR / 2), hi / (SR / 2)], "band")
    return signal.lfilter(b, a, x)


def lp(x, fc):
    b, a = signal.butter(4, fc / (SR / 2))
    return signal.lfilter(b, a, x)


def norm(x, peak=0.89): return x / np.max(np.abs(x)) * peak


def fade(x, a=0.0, b=0.0):
    n = len(x)
    e = np.ones(n)
    if a:
        k = int(SR * a)
        e[:k] = np.linspace(0, 1, k)
    if b:
        k = int(SR * b)
        e[-k:] = np.linspace(1, 0, k)
    return x * e


def save_ogg(name, x):
    out = OWN / "sounds" / f"{name}.ogg"
    with tempfile.TemporaryDirectory() as td:
        wav = Path(td) / "x.wav"
        wavfile.write(wav, SR, (np.clip(x, -1, 1) * 32767).astype(np.int16))
        subprocess.run(["ffmpeg", "-y", "-loglevel", "error", "-i", str(wav), "-ac", "1",
                        "-c:a", "libvorbis", "-q:a", "4", str(out)], check=True)


def jumpscare():
    t = T(1.7)
    n = len(t)
    r = np.random.default_rng(1)
    f = 520 + 900 * (1 - np.exp(-t * 6)) + 40 * np.sin(2 * np.pi * 13 * t)
    ph = 2 * np.pi * np.cumsum(f) / SR
    scream = sum(a * signal.sawtooth(ph * k) for k, a in
                 ((1.0, 1.0), (1.4983, .7), (2.0, .5), (2.9966, .3), (1.0595, .6)))
    scream = bp(np.tanh(3 * scream), 400, 5200)
    noise = bp(r.normal(size=n), 800, 9000)
    env = np.minimum(1, t / 0.012) * np.where(t < 1.15, 1, np.exp(-(t - 1.15) * 5.5))
    boom = np.sin(2 * np.pi * np.cumsum(35 + 80 * np.exp(-t * 9)) / SR) * np.exp(-t * 9)
    x = 0.9 * scream * env + 0.45 * noise * env + 1.4 * boom
    return norm(np.tanh(1.4 * x))


def static():
    t = T(0.7)
    r = np.random.default_rng(2)
    gate = (np.sin(2 * np.pi * 37 * t) > .1) | (np.sin(2 * np.pi * 91 * t) > .6)
    x = np.round(r.normal(size=len(t)) * 6) / 6 * gate * np.exp(-t * 3.2)
    return norm(bp(x, 300, 8000), .8)


def drone():
    t = T(7.0)
    r = np.random.default_rng(3)
    base = (np.sin(2 * np.pi * 49 * t) + .8 * np.sin(2 * np.pi * 49.7 * t)
            + .5 * np.sin(2 * np.pi * 98.9 * t) + .3 * np.sin(2 * np.pi * 73.5 * t + 1))
    base *= 1 + .3 * np.sin(2 * np.pi * .35 * t)
    wind = lp(r.normal(size=len(t)), 600) * (.4 + .3 * np.sin(2 * np.pi * .21 * t))
    shimmer = np.sin(2 * np.pi * 1318 * t) * .02 * (np.sin(2 * np.pi * .2 * t) > 0)
    return fade(norm(base * .5 + wind * 3 + shimmer, .8), 1.2, 1.6)


def heartbeat():
    t = T(3.6)
    x = np.zeros(len(t))

    def thump(t0, f, a):
        return np.where(t >= t0, np.sin(2 * np.pi * f * (t - t0)) * np.exp(-(t - t0) * 28) * a, 0)

    for k in range(4):
        b = 0.1 + k * 0.92
        x += thump(b, 58, 1.0) + thump(b + .27, 48, .7)
    return norm(lp(x, 220), .85)


def knock():
    t = T(1.3); r = np.random.default_rng(4); x = np.zeros(len(t))
    noise = bp(r.normal(size=len(t)), 600, 3500)
    for t0 in (0.05, 0.42, 0.78):
        m = t >= t0
        tt = np.where(m, t - t0, 0)
        body = np.sin(2 * np.pi * (150 + 60 * np.exp(-tt * 40)) * tt) * np.exp(-tt * 35)
        x += np.where(m, body + .35 * noise * np.exp(-tt * 120), 0)
    return norm(lp(x, 2500), .9)


def breath():
    t = T(4.2); r = np.random.default_rng(5)
    env = (0.5 * (1 + np.sin(2 * np.pi * 0.42 * t - np.pi / 2))) ** 2       # slow in / out
    body = bp(r.normal(size=len(t)), 300, 2200) * env
    rasp = bp(r.normal(size=len(t)), 1800, 5000) * env * .35
    return fade(norm(body + rasp, .7), .3, .5)


def whisper():
    t = T(4.0); r = np.random.default_rng(6); x = np.zeros(len(t))
    for v in range(2):
        n = r.normal(size=len(t))
        voice = bp(n, 500 + v * 80, 900 + v * 80) + .6 * bp(n, 1800, 2600 + v * 150) + .35 * bp(n, 3500, 6000)
        gate = np.clip(np.sin(2 * np.pi * (5.5 + v * 1.7) * t + v * 2) + .4 * np.sin(2 * np.pi * 2.3 * t), 0, 1) ** 1.5
        x += voice * gate
    return fade(norm(x, .7), .5, .8)


def bell():
    t = T(7.0); x = np.zeros(len(t))
    for k, a, d in ((1, 1.0, .7), (2.76, .6, 1.0), (5.4, .35, 1.5), (8.93, .2, 2.2), (0.5, .5, .5)):
        x += a * np.sin(2 * np.pi * 196 * k * t) * np.exp(-t * d)
    x *= np.minimum(1, t / 0.003)
    return norm(lp(x, 4000), .85)


def glitch():
    t = T(0.9); r = np.random.default_rng(7); x = np.zeros(len(t)); i = 0
    while i < len(t):
        seg = int(SR * r.uniform(.012, .06))
        end = min(len(t), i + seg)
        if r.random() < .55:
            x[i:end] = (np.round(r.normal(size=seg) * 4) / 4 * r.uniform(.2, 1))[:end - i]
        i += seg
    return norm(bp(x * np.exp(-t * 1.8), 200, 9000), .8)


def scream_far():
    base = lp(jumpscare(), 1800)
    out = np.zeros(int(SR * 2.8))
    for delay, gain in ((0, .6), (0.23, .32), (0.5, .18)):
        k = int(SR * delay)
        out[k:k + len(base)] += base * gain
    return norm(out, .6)


def jumpscare2():
    t = T(1.5); n = len(t); r = np.random.default_rng(8)
    ph = 2 * np.pi * np.cumsum(3200 * np.exp(-t * 1.9) + 280) / SR
    s = np.tanh(4 * (signal.sawtooth(ph) + .7 * signal.square(ph * 1.5) + .5 * signal.sawtooth(ph * 1.01)))
    swell = bp(r.normal(size=n), 500, 8000) * np.minimum(1, t / .4) * np.exp(-np.clip(t - 0.6, 0, None) * 4)
    boom = np.sin(2 * np.pi * np.cumsum(30 + 90 * np.exp(-t * 10)) / SR) * np.exp(-t * 8)
    env = np.minimum(1, t / .01) * np.exp(-np.clip(t - .9, 0, None) * 5)
    x = .8 * bp(s, 300, 6000) * env + .5 * swell + 1.5 * boom
    return norm(np.tanh(1.3 * x))


def main():
    for p in ("textures/entity", "textures/gui", "sounds"):
        (OWN / p).mkdir(parents=True, exist_ok=True)
    make_panorama()
    make_skin()
    make_jumpscare()
    for name, fn in (("jumpscare", jumpscare), ("jumpscare2", jumpscare2), ("static", static), ("drone", drone),
                     ("heartbeat", heartbeat), ("knock", knock), ("breath", breath), ("whisper", whisper),
                     ("scream_far", scream_far), ("bell", bell), ("glitch", glitch)):
        save_ogg(name, fn())
    print("assets generated")


if __name__ == "__main__":
    main()
