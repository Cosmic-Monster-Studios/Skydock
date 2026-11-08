"""Draw the engine particle sprites in vanilla's style: 8x8 frames, hard pixel edges, fading by breaking up rather than by alpha.
Run from the repository root: uv run --no-project --with numpy --with pillow python assets-source/textures/engine/make_particles.py [sheet.png]
Writes textures/particle/<name>_<frame>.png; the review sheet is written only when a path is given."""
import math, os, sys
import numpy as np
from PIL import Image, ImageDraw, ImageFont

HERE = os.path.dirname(os.path.abspath(__file__))
OUT = os.path.join(HERE, "../../../common/src/main/resources/assets/skydock/textures/particle")
SHEET = sys.argv[1] if len(sys.argv) > 1 else None
os.makedirs(OUT, exist_ok=True)
S = 8
ys, xs = np.mgrid[0:S, 0:S]
rng = np.random.default_rng(23)
hexrgb = lambda h: tuple(int(h[i:i + 2], 16) for i in (1, 3, 5))

STEAM = [hexrgb(h) for h in ("#9aa3a8", "#c3c9cb", "#e4e6e2", "#fbfbf6")]
SOOT = [hexrgb(h) for h in ("#1b1a1c", "#2c2a2c", "#433f3e", "#5d5753")]
SPARK = [hexrgb(h) for h in ("#5a2a9e", "#a666e4", "#6de5df", "#effffd")]


def puff(frame, n, ramp):
    """A billow of three lobes that shrinks to a dot over its life, as vanilla smoke does (frame 0 is the largest)."""
    k = 1 - frame / n
    lobes = [(3.6, 4.4, 2.9), (5.0, 3.0, 2.0), (2.4, 2.8, 1.9)]
    inside = np.zeros((S, S), bool)
    for lx, ly, lr in lobes:
        cx, cy = 3.5 + (lx - 3.5) * k, 3.5 + (ly - 3.5) * k
        inside |= np.hypot(xs - cx, ys - cy) <= max(0.5, lr * k)
    if not inside.any():
        inside[3, 3] = True
    # Lit from the top left: an outline of the darkest shade on the bottom and right edges, highlights up top.
    below = np.roll(inside, -1, 0) & (ys < S - 1)
    right = np.roll(inside, -1, 1) & (xs < S - 1)
    above = np.roll(inside, 1, 0) & (ys > 0)
    left = np.roll(inside, 1, 1) & (xs > 0)
    idx = np.full((S, S), 2)
    idx[inside & (~above | ~left)] = 3
    idx[inside & (~below | ~right)] = 1
    idx[inside & ~below & ~right] = 0
    img = np.zeros((S, S, 4), np.uint8)
    img[inside, :3] = np.array(ramp)[idx[inside]]
    img[inside, 3] = 255
    return img


def spark(frame, n):
    """A four-point star that shrinks to a dot: white core, cyan inner arms, violet tips."""
    arm = max(0, 3 - frame * 3 // (n - 1))
    img = np.zeros((S, S, 4), np.uint8)
    put = lambda x, y, c: img.__setitem__((y, x), (*c, 255))
    c0 = 3 if frame % 2 == 0 else 4  # a one-pixel jitter makes the twinkle
    if arm == 0:
        put(c0, c0, SPARK[1])
        return img
    for k in range(1, arm + 1):
        col = SPARK[2] if k == 1 else SPARK[1] if k == 2 else SPARK[0]
        for dx, dy in ((k, 0), (-k, 0), (0, k), (0, -k)):
            put(c0 + dx, c0 + dy, col)
    if arm >= 2:
        for dx, dy in ((1, 1), (-1, -1), (1, -1), (-1, 1)):
            put(c0 + dx, c0 + dy, SPARK[0])
    put(c0, c0, SPARK[3])
    return img


sets = {"steam_puff": [puff(f, 8, STEAM) for f in range(8)], "soot_puff": [puff(f, 8, SOOT) for f in range(8)],
        "aether_spark": [spark(f, 8) for f in range(8)]}
for name, frames in sets.items():
    for f, img in enumerate(frames):
        Image.fromarray(img, "RGBA").save(os.path.join(OUT, f"{name}_{f}.png"))

# Review sheet: every frame at 12x on a mid backdrop and on the night sky
Z, PAD = 12, 18
font = ImageFont.load_default(size=15)
W = PAD + 8 * (S * Z + 8) + PAD
H = 40 + len(sets) * 2 * (S * Z + 30)
sheet = Image.new("RGB", (W, H), (28, 32, 35))
dr = ImageDraw.Draw(sheet)
dr.text((PAD, 10), "Skydock engine particles v1: 8x8 frames at 12x, on day and night backdrops", fill=(216, 203, 169), font=font)
y = 40
for name, frames in sets.items():
    for bg, label in (((132, 168, 214), "day"), ((14, 16, 30), "night")):
        dr.text((PAD, y), f"{name} ({label})", fill=(216, 203, 169), font=font)
        for f, img in enumerate(frames):
            x = PAD + f * (S * Z + 8)
            tile = Image.new("RGB", (S * Z, S * Z), bg)
            spr = Image.fromarray(img, "RGBA").resize((S * Z, S * Z), Image.NEAREST)
            tile.paste(spr, (0, 0), spr)
            sheet.paste(tile, (x, y + 20))
        y += S * Z + 30
if SHEET:
    os.makedirs(os.path.dirname(os.path.abspath(SHEET)), exist_ok=True)
    sheet.save(SHEET)
print({k: len(v) for k, v in sets.items()}, SHEET or "no sheet")
