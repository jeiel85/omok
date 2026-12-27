"""Turns the drawn pictures in art/new/ into the game's pictures in assets/gfx/.

python tools/art.py [--sheet preview.jpg] [--stand-in]
Things are drawn on flat magenta: that is taken away, with its tint in the soft edges. A sheet holds six things in 3 columns and 2 rows; each is cut to itself.
--stand-in: plain shapes take the place of drawings that do not exist yet, to try the game out (never for a release: bundleRelease stops at the mark it leaves, assets/gfx/stand-in.txt).
"""
import sys
from pathlib import Path
import numpy as np
from PIL import Image, ImageDraw, ImageFont
from scipy.ndimage import binary_dilation, label
ROOT = Path(__file__).resolve().parent.parent; ART = ROOT / "art/new"; OUT = ROOT / "assets/gfx"; OUT.mkdir(parents=True, exist_ok=True); made = []; missing = []

def clear(name):
    rgb = np.asarray(Image.open(ART / f"{name}.png").convert("RGB")).astype(np.float32); ground = np.median(rgb[:6].reshape(-1, 3), axis=0)
    # How magenta a place is: red and blue both well over green.
    pink = np.clip((np.minimum(rgb[..., 0], rgb[..., 2]) - rgb[..., 1]) / max(1.0, min(ground[0], ground[2]) - ground[1]), 0, 1); a = 1 - np.clip((pink - .3) / .5, 0, 1)
    out = np.clip((rgb - (1 - a[..., None]) * ground) / np.maximum(a[..., None], .08), 0, 255)
    edge = binary_dilation(a < .98, iterations=2); spill = np.maximum(0, np.minimum(out[..., 0], out[..., 2]) - out[..., 1]) * edge; out[..., 0] -= spill * .8; out[..., 2] -= spill
    a[a < .05] = 0; return np.dstack([out, a * 255]).astype(np.uint8)
def save(im, name): im.save(OUT / f"{name}.png", optimize=True); made.append((name, im.size, (OUT / f"{name}.png").stat().st_size // 1024))
def cells(sheet):
    px = clear(sheet); h, w = px.shape[:2]; solid = px[..., 3] > 40; marks, n = label(solid); sizes = np.bincount(marks.ravel()); ys, xs = np.indices(solid.shape); cut = []
    middle = {k: (xs[marks == k].mean(), ys[marks == k].mean()) for k in range(1, n + 1) if sizes[k] > 60}
    for k in range(6):
        mine = [m for m, (x, y) in middle.items() if int(x * 3 / w) == k % 3 and int(y * 2 / h) == k // 3]; keep = np.isin(marks, mine); q = px.copy(); q[~keep] = 0; yy, xx = np.where(keep)
        cut.append(Image.fromarray(q, "RGBA").crop((int(xx.min()) - 1, int(yy.min()) - 1, int(xx.max()) + 2, int(yy.max()) + 2)))
    return cut
def six(sheet, names, longest, same=False, square=False):
    """The six things of a sheet: all made smaller by one measure (`same`: poses of one figure), or each to its longest side."""
    cut = cells(sheet); one = longest / max(c.height if same else max(c.size) for c in cut)
    for c, name in zip(cut, names):
        if square: q = Image.new("RGBA", (max(c.size),) * 2, (0, 0, 0, 0)); q.paste(c, ((q.width - c.width) // 2, (q.height - c.height) // 2)); c = q      # stones: round, and in the middle
        f = one if same else longest / max(c.size); save(c.resize((max(1, round(c.width * f)), max(1, round(c.height * f))), Image.LANCZOS), name)


INK = [(194, 64, 43), (224, 169, 46), (62, 125, 98), (47, 93, 138), (122, 74, 54), (239, 226, 194)]
def plain(name, w, h, k, word="", face=False, round_=.44, fill=None):
    """A stand-in: a rounded shape with a word or a face on it."""
    im = Image.new("RGBA", (w, h), (0, 0, 0, 0)); d = ImageDraw.Draw(im); fill = fill or INK[k % 6]; d.rounded_rectangle((3, 3, w - 4, h - 4), min(w, h) * round_, fill=fill); dark = (34, 28, 26)
    if face: d.ellipse((w * .24, h * .30, w * .42, h * .46), fill=(250, 241, 218)); d.ellipse((w * .58, h * .30, w * .76, h * .46), fill=(250, 241, 218)); d.ellipse((w * .32, h * .35, w * .39, h * .42), fill=dark); d.ellipse((w * .61, h * .35, w * .68, h * .42), fill=dark); (d.ellipse if word == "h" else d.arc)((w * .38, h * .52, w * .62, h * .72), *(() if word == "h" else (20, 160)), fill=dark, **({} if word == "h" else {"width": max(3, w // 40)}))
    elif word: d.text((w / 2, h / 2), word, (250, 241, 218) if sum(fill) < 480 else dark, ImageFont.truetype(str(ROOT / "assets/fonts/title.ttf"), max(14, w // 2)), anchor="mm")
    save(im, name)
def have(n): e = (ART / f"{n}.png").exists(); (None if e else missing.append(n)); return e

FOE = [f"foe{k}" for k in range(11)] + ["hero"]; HIT = [f"foeh{k}" for k in range(11)] + ["heroh"]
SHEETS = [("foes1", FOE[:6], 620, True, False), ("foes2", FOE[6:], 620, True, False), ("foes1h", HIT[:6], 620, True, False), ("foes2h", HIT[6:], 620, True, False),
          ("stones1", ["stone0", "stoneW", "stone1", "stone2", "stone3", "stone4"], 220, False, True), ("stones2", [f"stone{k}" for k in range(5, 11)], 220, False, True), ("stones3", ["stone11", "leaf", "coin", "tea", "pouch", "spirit"], 220, False, True), ("gear", [f"gear{k}" for k in range(6)], 260, False, False)]
for sheet, names, size, same, square in SHEETS:
    if have(sheet): six(sheet, names, size, same, square)
if have("key-a"): save(Image.open(ART / "key-a.png").convert("RGB"), "title")
if have("board"): save(Image.open(ART / "board.png").convert("RGB").resize((900, 900), Image.LANCZOS), "board")
for n in ("land0", "land1", "land2", "land3"):
    if have(n): save(Image.open(ART / f"{n}.png").convert("RGB").resize((768, 1152), Image.LANCZOS), n)
mark = OUT / "stand-in.txt"; mark.unlink(missing_ok=True)
if missing: print("not drawn yet:", ", ".join(missing))
if missing and "--stand-in" in sys.argv:
    def flat(name, w, h, a, b): g = np.linspace(0, 1, h)[:, None, None]; Image.fromarray(np.broadcast_to(np.array(a) * (1 - g) + np.array(b) * g, (h, w, 3)).astype(np.uint8), "RGB").save(OUT / f"{name}.png")
    for n, w, h, a, b in (("key-a", 1024, 1536, (233, 217, 180), (122, 98, 70)), ("board", 900, 900, (226, 186, 120), (216, 172, 104)), ("land0", 768, 1152, (226, 214, 180), (150, 170, 130)), ("land1", 768, 1152, (206, 210, 180), (90, 130, 104)), ("land2", 768, 1152, (214, 214, 200), (120, 130, 130)), ("land3", 768, 1152, (60, 96, 138), (214, 200, 160))):
        if n in missing: flat("title" if n == "key-a" else n, w, h, a, b)
    for sheet, names, size, same, square in SHEETS:
        if sheet in missing:
            for k, n in enumerate(names):
                if same: plain(n, int(size * (.8 + .05 * (k % 3))), size - 40 * (k % 2), k, "h" if sheet.endswith("h") else "", True)
                else: plain(n, size, size, k, "" if n in ("stone0", "stoneW", "leaf") else {"stone1": "둘", "stone2": "폭", "stone3": "홀", "stone4": "풍", "stone5": "금", "stone6": "불", "stone7": "옥", "stone8": "경", "stone9": "씨", "stone10": "무", "stone11": "영", "coin": "전", "tea": "차", "pouch": "낭", "spirit": "기"}.get(n, n[-1]), round_=.5 if square else .2, fill=(250, 241, 218) if n == "stoneW" else (62, 125, 98) if n == "leaf" else (40, 34, 32) if n.startswith("stone") else None)
    mark.write_text("Some pictures are stand-ins: " + ", ".join(missing) + "\n")
print("\n".join(f"{n} {s} {k} KB" for n, s, k in made if "--stand-in" not in sys.argv))
if "--sheet" in sys.argv:
    W = 1600; board = Image.new("RGB", (W, 2400), (120, 120, 110)); x = y = row = 0
    for n in dict.fromkeys(m[0] for m in made):
        im = Image.open(OUT / f"{n}.png").convert("RGBA"); im.thumbnail((190, 190))
        if x + im.width > W: x = 0; y += row; row = 0
        board.paste(im, (x, y), im); x += im.width + 8; row = max(row, im.height + 8)
    board.crop((0, 0, W, y + row)).save(sys.argv[sys.argv.index("--sheet") + 1], quality=88)
