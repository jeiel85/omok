"""Makes every sound and the music of the game (assets/sound/*.ogg). Nothing is recorded or taken from elsewhere: stone on wood, a zither (gayageum), a bamboo flute (daegeum), an hourglass drum (janggu) and a gong (jing) are worked out here.

python tools/sound.py [name ...]     (needs numpy, scipy and ffmpeg)
"""
import subprocess, sys
from pathlib import Path
import numpy as np
from scipy.signal import butter, sosfilt, fftconvolve
R = 44100; OUT = Path(__file__).resolve().parent.parent / "assets/sound"; rng = np.random.default_rng(3)

def t(s): return np.arange(int(R * s)) / R
def noise(s): return rng.standard_normal(int(R * s))
def band(x, lo, hi, order=2):
    lo = max(lo, 20); hi = min(hi, R / 2 - 200); return sosfilt(butter(order, [lo, hi], "band", fs=R, output="sos"), x)
def low(x, f, order=2): return sosfilt(butter(order, f, "low", fs=R, output="sos"), x)
def high(x, f, order=2): return sosfilt(butter(order, f, "high", fs=R, output="sos"), x)
def decay(s, k, attack=.001): x = t(s); return np.exp(-k * x) * np.minimum(1, x / attack)
def mix(*parts):
    """(when, sound, how loud) laid over one another."""
    n = max(int(R * a) + len(x) for a, x, _ in parts); out = np.zeros(n)
    for a, x, g in parts: i = int(R * a); out[i:i + len(x)] += x * g
    return out
def room(x, s=.5, wet=.25, tone=3500):
    ir = low(noise(s) * np.exp(-6.5 / s * t(s)), tone); ir /= np.sqrt((ir ** 2).sum()); return mix((0, x, 1), (.012, fftconvolve(x, ir), wet))
def grains(s, count, lo, hi, k, shape=lambda u: 1):
    """Many tiny clicks: thick at first, then thinning out."""
    out = np.zeros(int(R * s))
    for _ in range(count):
        u = rng.random() ** 1.8; at = int(u * s * R * .9); f = rng.uniform(lo, hi); d = rng.uniform(.01, .05); g = np.sin(2 * np.pi * f * t(d) + rng.random() * 6) * decay(d, k / d, .0004) * rng.uniform(.3, 1) * shape(u); end = min(len(out), at + len(g)); out[at:end] += g[:end - at]
    return out
def boom(f0, f1, s, k): x = t(s); f = f1 + (f0 - f1) * np.exp(-x * 14); return np.sin(2 * np.pi * np.cumsum(f) / R) * decay(s, k, .003)
def pluck(f, s, bright=.5, damp=.996):
    """A string, plucked (Karplus and Strong)."""
    n = int(R / f); buf = low(rng.uniform(-1, 1, n), 800 + bright * 7000); out = np.empty(int(R * s)); prev = 0.0
    whole = len(out) // n + 1; line = buf.copy(); parts = []
    for _ in range(whole): parts.append(line); line = damp * .5 * (line + np.roll(line, 1))
    return np.concatenate(parts)[:len(out)] * np.minimum(1, t(s)[:len(out)] / .001)
def bar(f, s, k=7): x = t(s); return (np.sin(2 * np.pi * f * x) * np.exp(-k * x) + .35 * np.sin(2 * np.pi * f * 3.93 * x) * np.exp(-k * 3 * x) + .1 * np.sin(2 * np.pi * f * 9.2 * x) * np.exp(-k * 7 * x)) * np.minimum(1, x / .0015)
def hz(n): return 440 * 2 ** ((n - 69) / 12)

def save(name, x, peak=.85, loop=False, quality=4):
    x = np.asarray(x, float); x = x / max(1e-9, np.abs(x).max()) * peak
    if not loop: n = min(len(x), 900); x[-n:] *= np.linspace(1, 0, n)
    raw = (np.clip(np.tanh(x * 1.05), -1, 1) * 32000).astype("<i2").tobytes(); path = OUT / f"{name}.ogg"
    subprocess.run(["ffmpeg", "-loglevel", "error", "-y", "-f", "s16le", "-ar", str(R), "-ac", "1", "-i", "-", "-c:a", "libvorbis", "-q:a", str(quality), "-map_metadata", "-1", str(path)], input=raw, check=True)
    print(f"{name:10} {len(x) / R:5.2f} s {path.stat().st_size // 1024:4} KB")

def bend(x, cents):
    """The same sound with its pitch drawn up and down: `cents` for every moment."""
    n = len(x); c = np.interp(np.arange(n), np.linspace(0, n, len(cents)), cents); at = np.cumsum(2 ** (c / 1200)); return np.interp(at, np.arange(n), x, right=0)
def zither(n, s=1.4, hard=.5, sway=0.0, slide=0.0):
    """A string of a gayageum: silk, plucked with the bare finger, the left hand pressing behind the bridge. `sway`: how wide it is made to waver (cents), `slide`: from how far below it comes (cents)."""
    f = hz(n); m = int(R * s); x = t(s)[:m]; y = pluck(f, s, hard, .9945 if f < 200 else .991)[:m]; k = np.minimum(1, np.maximum(0, x - .16) / .3)
    y = mix((0, y, 1), (0, low(noise(.03), 900) * decay(.03, 90), .5), (0, band(y, f * 1.7, f * 4.6), .35))[:m]; return bend(y, sway * k * np.sin(2 * np.pi * 5.2 * x) * np.exp(-.6 * x) - slide * np.exp(-x * 26)) * np.minimum(1, (s - x) / .05)
def flute(n, s, loud=.6, scoop=60):
    """A daegeum: breath first, then the tone, which begins a little low, sways wider the longer it lasts, and buzzes when it is blown hard."""
    x = t(s); f = hz(n) * 2 ** ((-scoop * np.exp(-x * 18) + 34 * np.minimum(1, np.maximum(0, x - .28) / .5) * np.sin(2 * np.pi * 4.7 * x)) / 1200); p = 2 * np.pi * np.cumsum(f) / R; env = np.minimum(1, x / .06) * np.minimum(1, (s - x) / .08).clip(0, 1)
    tone = np.sin(p) + .38 * np.sin(2 * p + .4) + .20 * np.sin(3 * p) + .08 * np.sin(4 * p); buzz = band(np.tanh(3 * np.sin(p)) * np.abs(np.sin(p * .5)), 2400, 6500); air = band(noise(s), hz(n) * .9, hz(n) * 3.2); return (tone * (.9 + .1 * np.sin(2 * np.pi * 4.7 * x)) + buzz * loud * .55 + air * (.10 + .5 * np.exp(-x * 30))) * env
def slap(s=.12, f=780): return mix((0, band(noise(s), 700, 5200) * decay(s, 44, .0006), 1), (0, bar(f, s, 40), .6))      # the thin side, struck with a bamboo stick (deok)
def palm(s=.34, f=96): return mix((0, boom(f * 1.9, f, s, 13), 1), (0, low(noise(.05), 700) * decay(.05, 50), .6))         # the thick side, struck with the hand (kung)
def gong(f, s, k=2.2):
    x = t(s); y = sum(a * np.sin(2 * np.pi * f * m * x * (1 + .004 * np.exp(-3 * x)) + m) * np.exp(-k * q * x) for m, a, q in ((1, 1, 1), (1.47, .5, 1.3), (2.09, .45, 1.6), (2.56, .35, 2.1), (3.42, .25, 2.8), (4.9, .14, 4))); return y * (1 + .25 * np.sin(2 * np.pi * 3.3 * x)) * np.minimum(1, x / .004)
def stone(f=1450, body=310, s=.16):
    """A stone put down on an old wooden board: the click of the stone, then the hollow answer of the wood."""
    return mix((0, bar(f, .07, 60), .7), (0, high(noise(.012), 2500) * decay(.012, 330, .0003), .8), (.001, bar(body, s, 30), 1), (.001, bar(body * 1.62, s, 44), .5), (.001, boom(190, 120, .1, 40), .6))
def swish(s=.22, up=1.0): x = t(s); return band(noise(s), 1500, 6200) * np.sin(np.pi * np.minimum(1, x / s) ** up) ** 1.5

S = {}
S["place"] = lambda: (stone(), .8)
S["note"] = lambda: (mix((0, zither(86, .8, .8), 1), (0, bar(hz(98), .3, 16), .25), (0, stone(1900, 520, .05), .25)), .7)
S["fly"] = lambda: (mix((0, swish(.34, .7), 1), (.03, swish(.26, .6), .6), *[(.03 + k * .035, stone(1700 + 120 * k, 420, .05), .22) for k in range(5)]), .6)
S["hit"] = lambda: (room(mix(*[(k * .021 + rng.random() * .006, stone(1300 + 170 * k, 280 + 30 * k, .14), .55) for k in range(5)], (.05, palm(.5, 74), 1.3), (.05, slap(.14), .7), (.06, gong(172, .9, 5), .25)), .45, .2), .95)
S["hurt"] = lambda: (room(mix((0, palm(.45, 60), 1.4), (0, stone(900, 210), .6), (.04, stone(1050, 230), .6), (.09, stone(820, 190), .5), (0, zither(45, .8, .3, 0, 180), .6)), .4, .2), .9)
S["trick"] = lambda: (room(mix((0, slap(), .7), (.07, slap(.1, 860), .5), (.14, flute(81, .26, 1, 400), .3), (.36, flute(76, .34, .9, -160), .28), (.14, palm(.3), .6)), .4, .2), .7)
S["spirit"] = lambda: (room(mix((0, bar(hz(86), .9, 5), .7), (.05, bar(hz(93), .8, 6), .5), (0, zither(74, .7, .5), .4)), .5, .3), .6)
S["more"] = lambda: (room(mix(*[(k * .055, zither(n, 1.2, .8), .6) for k, n in enumerate((62, 64, 67, 69, 71, 74, 76, 79))], (.42, gong(233, 1.2, 4), .35), (.42, palm(), .7)), .6, .25), .85)
S["burst"] = lambda: (mix((0, boom(210, 60, .3, 12), 1), (0, band(noise(.22), 500, 7000) * decay(.22, 22, .0005), 1), (.05, grains(.3, 26, 1800, 6000, 7), .35)), .85)
S["turn"] = lambda: (mix((0, swish(.12), .5), (.07, stone(1250, 340, .1), .8)), .55)
S["button"] = lambda: (stone(1100, 420, .08), .5)
S["win"] = lambda: (room(mix(*[(a, zither(n, 1.6, .7, 20), .5) for a, n in ((0, 67), (.13, 71), (.26, 74), (.40, 79), (.40, 74), (.40, 62))], (.40, gong(147, 2.0, 2.6), .7), (0, slap(), .5), (.13, slap(), .5), (.26, slap(), .6), (.40, palm(.5, 80), 1.2), (.42, flute(86, .9, .9), .22)), .8, .28), .95)
S["lost"] = lambda: (room(mix((0, zither(69, 1.0, .5, 30), .6), (.3, zither(64, 1.0, .5, 30), .6), (.6, zither(62, 1.0, .4, 40), .6), (.95, zither(45, 2.0, .4, 50, 120), .9), (.95, gong(98, 2.4, 2.0), .8), (.95, palm(.6, 58), 1)), .9, .3), .9)
S["over"] = lambda: (room(mix(*[(a, zither(n, 2.0, .5, 24), .55) for a, n in ((0, 74), (.22, 71), (.44, 69), (.66, 67), (.66, 62), (.66, 55))], (.66, gong(131, 2.0, 2.4), .35)), .9, .3), .8)

def players(calm):
    """The climb: a fast walk in twelve (jajinmori), zither and flute by turns over the drum. The rest: slow, a zither almost alone. Both in the scale of the chimes (D E G A B). The end runs into the beginning."""
    global rng; rng = np.random.default_rng(5 if calm else 8); e = 60 / 92 if calm else 60 / 108 / 3; bars = 8 if calm else 32; total = int(R * e * 12 * bars); out = np.zeros(total + R * 5)
    def at(b, x, g): i = max(0, int(b * e * R + rng.normal(0, .004) * R)); out[i:i + len(x)] += x[:len(out) - i] * g
    if calm:
        for b, line in enumerate([((0, 62, 3), (3, 67, 2), (5, 69, 1), (6, 71, 4), (10, 69, 2)), ((0, 67, 4), (4, 64, 2), (6, 62, 6)), ((0, 64, 2), (2, 67, 1), (3, 69, 3), (6, 74, 3), (9, 71, 1), (10, 69, 2)), ((0, 71, 2), (2, 69, 1), (3, 67, 3), (6, 69, 6)), ((0, 74, 3), (3, 76, 3), (6, 79, 3), (9, 76, 1), (10, 74, 2)), ((0, 71, 3), (3, 74, 1), (4, 71, 2), (6, 69, 6)), ((0, 64, 2), (2, 67, 1), (3, 69, 2), (5, 71, 1), (6, 69, 2), (8, 67, 1), (9, 64, 3)), ((0, 67, 6), (6, 62, 4))]):
            for k, n, d in line: at(b * 12 + k, zither(n, min(3.2, d * e + 1.2), .35, 34 if d > 2 else 0, 90 if k == 0 else 0), .5)
            at(b * 12, zither((43, 50, 45, 50, 43, 45, 45, 43)[b], 3.4, .25, 14), .55); at(b * 12 + 6, zither((50, 43, 50, 45, 47, 50, 50, 50)[b], 3, .25), .38); at(b * 12, palm(.5, 74), .28); at(b * 12 + 8, slap(.09), .06); at(b * 12 + 9, palm(.4, 82), .14)
            if b in (4, 5): [at(b * 12 + k, flute(n, d * e, .25), .07) for k, n, d in (((0, 74, 6), (6, 79, 5)) if b == 4 else ((0, 71, 5), (6, 69, 5)))]
    else:
        A = [((0, 67, 2), (2, 69, 1), (3, 71, 3), (6, 69, 2), (8, 67, 1), (9, 64, 3)), ((0, 67, 2), (2, 69, 1), (3, 67, 2), (5, 64, 1), (6, 62, 6)), ((0, 64, 2), (2, 67, 1), (3, 69, 3), (6, 71, 2), (8, 69, 1), (9, 74, 3)), ((0, 71, 2), (2, 69, 1), (3, 67, 2), (5, 69, 1), (6, 69, 6)), ((0, 74, 3), (3, 76, 2), (5, 74, 1), (6, 71, 2), (8, 74, 1), (9, 71, 2), (11, 69, 1)), ((0, 71, 2), (2, 69, 1), (3, 67, 2), (5, 69, 1), (6, 64, 6)), ((0, 62, 1), (1, 64, 1), (2, 67, 1), (3, 69, 2), (5, 71, 1), (6, 69, 2), (8, 67, 1), (9, 64, 2), (11, 62, 1)), ((0, 67, 6), (6, 67, 3), (9, 62, 1), (10, 64, 1), (11, 62, 1))]
        B = [((0, 79, 6), (6, 76, 3), (9, 74, 3)), ((0, 76, 3), (3, 74, 2), (5, 71, 1), (6, 74, 6)), ((0, 74, 2), (2, 76, 1), (3, 79, 3), (6, 81, 3), (9, 79, 2), (11, 76, 1)), ((0, 76, 2), (2, 74, 1), (3, 71, 3), (6, 69, 6)), ((0, 71, 3), (3, 74, 3), (6, 76, 2), (8, 74, 1), (9, 71, 3)), ((0, 69, 2), (2, 71, 1), (3, 69, 2), (5, 67, 1), (6, 64, 6)), ((0, 62, 2), (2, 64, 1), (3, 67, 2), (5, 69, 1), (6, 71, 2), (8, 74, 1), (9, 71, 2), (11, 69, 1)), ((0, 67, 9), (9, 69, 1), (10, 71, 1), (11, 74, 1))]
        ground = [43, 43, 45, 50, 47, 45, 50, 43]
        for b in range(bars):
            line = (B if b // 8 == 2 else A)[b % 8]; g = ground[b % 8]; lead = b // 8
            for k, n, d in line:
                if lead != 2: at(b * 12 + k, zither(n, min(1.6, d * e + .7), .7, 26 if d > 3 else 0, 70 if k == 0 else 0), .52)
                if lead: at(b * 12 + k, flute(n if lead == 2 else n + 12 if n < 70 else n, d * e * .96, .55, 80 if d > 1 else 20), .15 if lead == 2 else .06)
            if lead == 2: [at(b * 12 + k, zither(n, .8, .6), .26) for k, n in ((0, 62), (2, 67), (3, 69), (5, 67), (6, 62), (8, 67), (9, 71), (11, 69))]
            at(b * 12, zither(g, 1.4, .4), .5); at(b * 12 + 6, zither(g + (7 if g < 48 else -7), 1.2, .4), .36)
            hits = {0: "ks", 3: "k", 5: "s", 6: "k", 8: "s", 9: "k"} if b % 4 != 3 else {0: "ks", 2: "s", 3: "k", 4: "s", 6: "k", 8: "s", 9: "s", 10: "s", 11: "s"}
            for k, h in hits.items():
                if "k" in h: at(b * 12 + k, palm(.3, 92 if k else 84), .5 if k == 0 else .34)
                if "s" in h: at(b * 12 + k, slap(.09), .26 if k in (0, 8) else .16)
            if b % 8 == 0: at(b * 12, gong(147, 2.2, 2.4), .13)
    ir = low(noise(.8) * np.exp(-6.5 * t(.8)), 3200); ir /= np.sqrt((ir ** 2).sum()); out = out + fftconvolve(out, ir)[:len(out)] * (.24 if calm else .13); loop = out[:total].copy(); tail = out[total:]; m = min(len(tail), len(loop)); loop[:m] += tail[:m]; return loop
S["rest"] = lambda: (players(True), .6, True, 3)
S["climb"] = lambda: (players(False), .6, True, 3)

if __name__ == "__main__":
    OUT.mkdir(parents=True, exist_ok=True)
    for name in sys.argv[1:] or S: x, peak, *more = S[name](); save(name, x, peak, *more)
