"""Makes what is painted by rule: the name of the game written with a wide dry brush (assets/gfx/logo.png), and the paper that buttons and panels are torn from (bar.png, slab.png: nearly white, coloured in the game)."""
from pathlib import Path
import numpy as np
from PIL import Image, ImageDraw, ImageFilter
from scipy.ndimage import binary_closing, distance_transform_edt, gaussian_filter
ROOT = Path(__file__).resolve().parent.parent; OUT = ROOT / "assets/gfx"; OUT.mkdir(parents=True, exist_ok=True); rng = np.random.default_rng(12)
def grain(h, w, s): a = gaussian_filter(rng.standard_normal((h, w)), s, mode="wrap"); return (a - a.mean()) / a.std()
def fibres(h, w, n, long=(16, 60)):
    """Mulberry paper: long thin threads in every direction."""
    im = Image.new("L", (w, h), 128); d = ImageDraw.Draw(im)
    for _ in range(n):
        x, y, a = rng.random() * w, rng.random() * h, rng.random() * 6.3; c = int(128 + rng.standard_normal() * 60); l = rng.uniform(*long); pts = [(x, y)]
        for _ in range(6): a += rng.normal(0, .35); x += np.cos(a) * l / 6; y += np.sin(a) * l / 6; pts.append((x, y))
        d.line(pts, fill=max(0, min(255, c)))
    return (np.asarray(im.filter(ImageFilter.GaussianBlur(.7))).astype(float) - 128) / 70

def sheet(name, w, h, inset, line):
    """A piece of paper with torn edges and a line drawn around with a thin brush."""
    m = np.zeros((h, w)); m[7:h - 7, 7:w - 7] = 1; a = np.clip((gaussian_filter(m, 3) - .5 + grain(h, w, 2) * .05 + grain(h, w, 9) * .10) * 3.2 + .5, 0, 1); a[20:-20, 20:-20] = 1; d = distance_transform_edt(a > .5)
    t = .93 + fibres(h, w, w * h // 1100) * .035 + grain(h, w, 40) * .018 + np.clip(1 - d / 5, 0, 1) * .05; wob = grain(h, w, 30) * 1.3; wide = line * (1 + grain(h, w, 22) * .28); s = np.clip((wide - np.abs(d - inset - wob)) * .9 + .3, 0, 1) * np.clip(1.05 - np.maximum(0, grain(h, w, 1.1) - .9) * .8, 0, 1)
    t = np.clip(t * (1 - s * .42), 0, 1); Image.fromarray((np.dstack([t, t, t, a]) * 255).astype(np.uint8), "RGBA").save(OUT / f"{name}.png", optimize=True)
sheet("bar", 640, 150, 13, 2.2); sheet("slab", 640, 800, 16, 2.6)

# ---- The name. Every stroke is a bundle of hairs drawn along a curve: pressed down, dragged, lifted; where it is fast or runs dry, hairs part and the paper shows.
W, H = 1500, 900; ink = np.zeros((H, W)); ys, xs = np.mgrid[0:H, 0:W]
def curve(points, n=900):
    p = np.array(points, float); s = np.linspace(0, len(p) - 1, n); i = np.clip(s.astype(int), 0, len(p) - 2); f = (s - i)[:, None]; q = np.vstack([2 * p[0] - p[1], p, 2 * p[-1] - p[-2]]); a, b, c, d = q[i], q[i + 1], q[i + 2], q[i + 3]
    return .5 * (2 * b + (c - a) * f + (2 * a - 5 * b + 4 * c - d) * f ** 2 + (3 * b - a - 3 * c + d) * f ** 3)
def stroke(points, wide, press=(.8, 1, .95, .7), dry=.4, seed=0):
    r = np.random.default_rng(seed); at = curve(points); step = np.gradient(at, axis=0); step /= np.maximum(1e-6, np.hypot(*step.T))[:, None]; side = np.column_stack([-step[:, 1], step[:, 0]]); u = np.linspace(0, 1, len(at)); w = wide * np.interp(u, np.linspace(0, 1, len(press)), press)
    big = Image.new("L", (W * 2, H * 2), 0); d = ImageDraw.Draw(big); hairs = 120
    for k in range(hairs):
        o = (k + .5) / hairs * 2 - 1; o += r.normal(0, .012); wet = r.random(); ends = u[-1] - max(0, r.normal(0, .018)) - (abs(o) ** 3) * .015; from_ = max(0, r.normal(0, .008)) + (abs(o) ** 3) * .012
        # A hair with little ink skips where the brush has already given most of it away.
        gap = gaussian_filter(r.standard_normal(len(at)), 26); gap /= gap.std(); alive = (u >= from_) & (u <= ends) & ~((gap > 1.9 - 2.6 * dry * u ** 1.4 * (1 if wet < .55 else .2)) & (u > .25)); q = at + side * (o * w / 2)[:, None] + gaussian_filter(r.standard_normal(len(at)), 60)[:, None] * 6
        run = np.flatnonzero(np.diff(np.concatenate([[0], alive.astype(int), [0]])))
        for a, b in zip(run[::2], run[1::2]):
            if b - a > 3: d.line([tuple(v * 2) for v in q[a:b:4]], fill=255, width=max(2, int(wide / hairs * 2 * 1.75)), joint="curve")
    global ink; ink = np.maximum(ink, np.asarray(big.resize((W, H), Image.LANCZOS)).astype(float) / 255)
def ring(cx, cy, rx, ry, start, turn, n=14): return [(cx + rx * np.cos(np.radians(start + turn * k / (n - 1))), cy + ry * np.sin(np.radians(start + turn * k / (n - 1)))) for k in range(n)]
# 오: a round that does not quite close, a short upright, a long flat stroke that rises a little.
stroke(ring(395, 285, 148, 128, -118, 374), 78, (.72, 1.05, 1, .9, .55), .55, 1); stroke([(402, 470), (398, 530), (404, 600)], 80, (1.05, .85, .8), .1, 2); stroke([(130, 628), (270, 612), (450, 606), (660, 588), (712, 600)], 84, (1.1, .82, .78, .9, 1.05), .75, 3)
# 목: a box in three strokes, the upright, the flat stroke, and the last with its knee.
stroke([(908, 118), (902, 220), (918, 330)], 72, (1.1, .9, .85), .2, 4); stroke([(884, 128), (1040, 112), (1186, 104), (1206, 128), (1196, 230), (1180, 338)], 70, (.9, .85, 1.1, 1.05, .9, .8), .45, 5); stroke([(910, 336), (1050, 330), (1196, 322)], 64, (.8, .8, .9), .5, 6)
stroke([(1052, 392), (1048, 430), (1050, 476)], 72, (1.05, .85, .8), .1, 7); stroke([(792, 508), (950, 496), (1130, 488), (1310, 470), (1346, 482)], 76, (1.1, .82, .78, .9, 1.0), .7, 8); stroke([(884, 612), (1040, 602), (1192, 590), (1216, 616), (1196, 700), (1160, 812)], 78, (.95, .85, 1.15, 1.1, .9, .5), .6, 9)
ink = np.clip(gaussian_filter(ink, .8) * 1.25, 0, 1); body = np.clip(gaussian_filter(ink, 5) * 2.2, 0, 1)
# A red sun behind, flat pigment worn at its rim; shell white around the ink so that it stands off any ground.
d = np.hypot(xs - 760, ys - 440) + grain(H, W, 26) * 5 + grain(H, W, 2) * 1.2; sun = np.clip((392 - d) / 3, 0, 1) * np.clip(1.06 - np.maximum(0, grain(H, W, 1.6) - 1.3) * .5 - np.maximum(0, grain(H, W, 5) - 1.6) * .5, 0, 1)
far = distance_transform_edt(body < .5); rim = np.clip((17 + grain(H, W, 5) * 2.2 - far) / 2.2, 0, 1); rim = np.maximum(rim, gaussian_filter(binary_closing(rim > .5, iterations=12).astype(float), 1))
px = np.zeros((H, W, 3)); al = np.zeros((H, W))
def over(col, a):
    global px, al; a = np.clip(a, 0, 1); n = a + al * (1 - a); px = np.where(n[..., None] > 0, (np.asarray(col) * a[..., None] + px * (al * (1 - a))[..., None]) / np.maximum(n, 1e-6)[..., None], 0); al = n
over(np.array([194, 64, 43]) * (1 + grain(H, W, 34)[..., None] * .035), sun); over(np.array([250, 241, 218]) * (1 + fibres(H, W, 900)[..., None] * .02), rim); over(np.array([30, 25, 23]) * (1 + grain(H, W, 12)[..., None] * .18), ink)
im = Image.fromarray(np.dstack([px, al * 255]).clip(0, 255).astype(np.uint8), "RGBA"); im = im.crop(im.getbbox()); im.thumbnail((1200, 800), Image.LANCZOS); im.save(OUT / "logo.png", optimize=True); print({p.stem: (Image.open(p).size, p.stat().st_size // 1024) for p in OUT.glob("*.png") if p.stem in ("bar", "slab", "logo")})
