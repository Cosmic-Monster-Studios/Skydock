"""Draw the engine tile set: 16x16 pixel-art tiles from house-palette ramps, plus a review sheet.
Run from the repository root: uv run --no-project --with numpy --with pillow python assets-source/textures/engine/make_tiles.py [sheet.png]
Writes textures/block/engine/<name>.png (animated ones as vertical strips with .mcmeta); the review sheet is written only when a path is given."""
import colorsys, json, math, os, sys
import numpy as np
from PIL import Image, ImageDraw, ImageFont

HERE = os.path.dirname(os.path.abspath(__file__))
ROOT = os.path.join(HERE, "../../../common/src/main/resources/assets/skydock/textures")
OUT = os.path.join(ROOT, "block/engine")
SHEET = sys.argv[1] if len(sys.argv) > 1 else None
N = 16
os.makedirs(OUT, exist_ok=True)


# ---------- Ramps: hue-shifted shades, shadows toward blue, highlights toward yellow ----------
def hexrgb(h):
    h = h.lstrip("#")
    return tuple(int(h[i:i + 2], 16) / 255 for i in (0, 2, 4))


def hue_lerp(h, target, a):
    d = (target - h + 0.5) % 1 - 0.5
    return (h + d * a) % 1


def ramp(base, n=6, lo=-0.30, hi=0.22, shift=0.10):
    h, l, s = colorsys.rgb_to_hls(*hexrgb(base))
    out = []
    for i in range(n):
        t = i / (n - 1)
        side = t - 0.5
        # Shadows lean toward purple (through red for warm colours, never through green).
        hh = hue_lerp(h, 0.75 if side < 0 else 0.14, shift * abs(side) * 2)
        ll = min(0.96, max(0.04, l + lo + (hi - lo) * t))
        ss = min(1.0, s * (1 + 0.2 * -side))
        out.append(tuple(round(c * 255) for c in colorsys.hls_to_rgb(hh, ll, ss)))
    return out


def stops(*hexes):
    return [tuple(round(c * 255) for c in hexrgb(h)) for h in hexes]


R = {
    "iron": ramp("#657173"),
    "gunmetal": ramp("#30383c", lo=-0.14, hi=0.22),
    "brass": ramp("#b58b4a", 7, lo=-0.30, hi=0.26),
    "teal": ramp("#245552", lo=-0.14, hi=0.20),
    "cream": ramp("#d8cba9", lo=-0.34, hi=0.10),
    "spruce": ramp("#775436", lo=-0.22, hi=0.18),
    "coal": ramp("#34343c", lo=-0.16, hi=0.30, shift=0.0),
    "violet": ramp("#a666e4", 7, lo=-0.46, hi=0.16),
    "patina": ramp("#5fa58c", 4, lo=-0.12, hi=0.12),
    "fire": stops("#2a0a06", "#5e1509", "#9c2c0c", "#d4610f", "#e8a63a", "#f6d46b", "#fff4c8"),
    "glow": stops("#123c3e", "#1d6467", "#2f9a9a", "#4fc7c3", "#6de5df", "#b4f6f0", "#effffd"),
}


# ---------- Tileable noise ----------
rng = np.random.default_rng(16)


def vnoise(cx, cy=None):
    """Smooth value noise that wraps at 16 px, with cx by cy lattice cells."""
    cy = cy or cx
    g = rng.random((cy, cx))
    ys, xs = np.mgrid[0:N, 0:N]
    fx, fy = xs * cx / N, ys * cy / N
    ix, iy = fx.astype(int), fy.astype(int)
    tx, ty = fx - ix, fy - iy
    tx, ty = tx * tx * (3 - 2 * tx), ty * ty * (3 - 2 * ty)
    a = g[iy % cy, ix % cx] * (1 - tx) + g[iy % cy, (ix + 1) % cx] * tx
    b = g[(iy + 1) % cy, ix % cx] * (1 - tx) + g[(iy + 1) % cy, (ix + 1) % cx] * tx
    return a * (1 - ty) + b * ty


def fbm(fine=0.12):
    return 0.6 * vnoise(4) + 0.3 * vnoise(8) + fine * rng.random((N, N))


def field(mean, spread, f=None):
    f = fbm() if f is None else f
    f = (f - f.min()) / (f.max() - f.min() + 1e-9)
    return np.rint(mean + spread * (f - 0.5) * 2).astype(int)


def paint(idx, rmp):
    idx = np.clip(idx, 0, len(rmp) - 1)
    img = np.zeros((N, N, 4), np.uint8)
    img[..., :3] = np.array(rmp)[idx]
    img[..., 3] = 255
    return img


# ---------- Shared details, drawn on an index map ----------
def plate(idx, top):
    """Panel seam: lit top and left edge, dark bottom and right edge, so tiled plates read as separate sheets."""
    idx[0, :-1] = top
    idx[:-1, 0] = top
    idx[-1, :] = 0
    idx[:, -1] = 0
    return idx


def rivet(idx, x, y, top, mid):
    idx[y, x], idx[y, x + 1] = top, mid + 1
    idx[y + 1, x], idx[y + 1, x + 1] = mid, 0
    idx[y + 2, x + 1] = max(0, mid - 2)
    idx[y + 1, x + 2] = max(0, mid - 2)


def corner_rivets(idx, top, mid):
    for x, y in ((2, 2), (12, 2), (2, 12), (12, 12)):
        rivet(idx, x, y, top, mid)
    return idx


tiles, anims = {}, {}

# Riveted iron
iron = lambda: field(2.6, 1.0)
tiles["iron"] = paint(iron(), R["iron"])
tiles["iron_plate"] = paint(plate(iron(), 4), R["iron"])
tiles["iron_rivets"] = paint(corner_rivets(plate(iron(), 4), 5, 3), R["iron"])

# Dark gunmetal
gun = lambda: field(2.3, 0.9)
tiles["gunmetal"] = paint(gun(), R["gunmetal"])
tiles["gunmetal_plate"] = paint(plate(gun(), 4), R["gunmetal"])
g = plate(gun(), 4)
for y in (3, 6, 9, 12):
    g[y, 2:14], g[y + 1, 2:14], g[y + 2, 2:14] = 0, 1, 4
tiles["gunmetal_grille"] = paint(g, R["gunmetal"])

# Brass: polished sheen bands run diagonally (period 16, so it tiles), worn has dark patches and verdigris
ys, xs = np.mgrid[0:N, 0:N]
sheen = np.sin(2 * np.pi * (xs + ys) / 16)
smooth = lambda: 0.75 * vnoise(2) + 0.25 * vnoise(4)
tiles["brass"] = paint(field(3.6, 0.5, smooth()) + np.rint(0.7 * sheen).astype(int), R["brass"])
worn_f = fbm()
w = field(2.8, 1.2, worn_f) + np.rint(0.8 * sheen).astype(int)
w[worn_f < np.percentile(worn_f, 22)] -= 1
img = paint(w, R["brass"])
pat = worn_f + 0.35 * rng.random((N, N))
spots = pat < np.percentile(pat, 8)
img[spots, :3] = np.array(R["patina"])[np.clip(field(1.5, 1.2)[spots], 0, 3)]
tiles["brass_worn"] = img
tiles["brass_plate"] = paint(plate(field(3.6, 0.5, smooth()) + np.rint(0.6 * sheen).astype(int), 6), R["brass"])
b = plate(field(3.2, 0.7), 6)
b[6, 1:15], b[9, 1:15] = 5, 1
b[7:9, 1:15] = 4
for x in (3, 11):
    rivet(b, x, 7, 6, 4)
tiles["brass_band"] = paint(b, R["brass"])

# Teal enamel: smooth, with chips showing iron and a pale rim
teal = lambda: field(2.6, 0.5, fbm(0.04))
tiles["teal"] = paint(teal(), R["teal"])
img = paint(teal(), R["teal"])
chip_f = vnoise(4) + 0.3 * vnoise(8)
chip = chip_f > np.percentile(chip_f, 95)
img[chip, :3] = R["iron"][3]
# The enamel lip shades the top and left of each chip.
img[chip & (~np.roll(chip, 1, 0) | ~np.roll(chip, 1, 1)), :3] = R["iron"][1]
tiles["teal_chipped"] = img
tiles["teal_plate"] = paint(plate(teal(), 5), R["teal"])

# Cream enamel and the gauge dial
cream = lambda: field(3.7, 0.4, fbm(0.04))
tiles["cream"] = paint(cream(), R["cream"])
tiles["cream_plate"] = paint(plate(cream(), 5), R["cream"])
img = paint(field(2.0, 0.6), R["gunmetal"])
d = np.hypot(xs - 7.5, ys - 7.5)
face, bezel = d <= 5.6, (d > 5.6) & (d <= 7.4)
lit = (xs + ys) < 15
img[bezel, :3] = np.where(lit[bezel, None], R["brass"][5], R["brass"][2])
img[face, :3] = R["cream"][5]
img[(d > 4.6) & (d <= 5.6), :3] = R["cream"][4]
for k in range(8):
    a = math.radians(225 - k * 270 / 7)
    x, y = round(7.5 + 4.6 * math.cos(a)), round(7.5 - 4.6 * math.sin(a))
    img[y, x, :3] = R["fire"][3] if k >= 6 else R["gunmetal"][0]
for r in np.linspace(0, 4.2, 12):
    a = math.radians(50)
    img[round(7.5 - r * math.sin(a)), round(7.5 + r * math.cos(a)), :3] = R["gunmetal"][0]
img[7:9, 7:9, :3] = R["brass"][1]
img[7, 7, :3] = R["brass"][4]
tiles["gauge"] = img

# Spruce planks, like vanilla: four boards, dark seams, offset end joints, grain along the board
grain = vnoise(2, 16) * 0.7 + 0.3 * rng.random((N, N))
p = field(2.6, 1.0, grain)
for r, jx in enumerate((10, 3, 13, 6)):
    p[4 * r + 3, :] = 0
    p[4 * r:4 * r + 3, jx] = 1
    p[4 * r, :] = np.maximum(p[4 * r, :], 3)
tiles["spruce_planks"] = paint(p, R["spruce"])
grain_v = vnoise(16, 2) * 0.7 + 0.3 * rng.random((N, N))
tiles["spruce_beam"] = paint(plate(field(2.4, 1.0, grain_v), 4), R["spruce"])


# Coal lumps and the glowing fire bed share one lump layout (wrapping Voronoi, lit from the top left)
def lumps(count, seed):
    r2 = np.random.default_rng(seed)
    pts = r2.random((count, 2)) * N
    best = np.full((N, N), 1e9)
    second = np.full((N, N), 1e9)
    owner = np.zeros((N, N), int)
    off = np.zeros((N, N, 2))
    for i, (px, py) in enumerate(pts):
        dx = ((xs + 0.5 - px + 8) % 16) - 8
        dy = ((ys + 0.5 - py + 8) % 16) - 8
        dd = np.hypot(dx, dy)
        closer = dd < best
        second = np.where(closer, best, np.minimum(second, dd))
        owner = np.where(closer, i, owner)
        off[closer] = np.stack([dx, dy], -1)[closer]
        best = np.where(closer, dd, best)
    return owner, off, second - best < 1.1


owner, off, edge = lumps(11, 5)
shade = -(off[..., 0] + off[..., 1]) / 3
c = np.rint(2.8 + shade + 0.6 * (rng.random((N, N)) - 0.5)).astype(int)
c[edge] = 0
glint = (~edge) & (off[..., 0] < -1.2) & (off[..., 1] < -1.2) & (rng.random((N, N)) < 0.45)
c[glint] = 5
tiles["coal"] = paint(c, R["coal"])

# Violet crystal: amethyst-like facets, bright facet edges, a few sparkles
f_owner, f_off, f_edge = lumps(7, 9)
tone = np.random.default_rng(3).integers(1, 4, 7)[f_owner]
v = tone + np.rint(-(f_off[..., 0] + f_off[..., 1]) / 6).astype(int)
thin = (f_edge & (f_off[..., 0] + f_off[..., 1] > 0))
v[thin] = 5
spark = (rng.random((N, N)) < 0.012) & ~f_edge
v[spark] = 6
tiles["violet_crystal"] = paint(v, R["violet"])

# Glass: light frame, faint tint, two glints
img = np.zeros((N, N, 4), np.uint8)
img[...] = (200, 236, 238, 46)
img[[0, -1], :] = (214, 226, 228, 255)
img[:, [0, -1]] = (214, 226, 228, 255)
img[-1, :, :3] = img[:, -1, :3] = (150, 166, 170)
for k in range(4):
    img[3 + k, 6 - k] = (255, 255, 255, 170)
    img[8 + k, 12 - k] = (255, 255, 255, 120)
img[4 + 0, 9 - 0] = (255, 255, 255, 150)
tiles["glass"] = img

# Iron tread plate: raised diagonal bosses in a staggered grid, lit from the top left
t = field(2.4, 0.6)
for row in range(4):
    for col in range(4):
        bx, by = (col * 4 + (row % 2) * 2) % 16, row * 4 + 1
        for k in range(3):
            x, y = (bx + k) % 16, (by + (1 if row % 2 else 2) - k) % 16
            t[y, x] = 4 if k < 2 else 3
            t[(y + 1) % 16, x] = 1
tiles["iron_tread"] = paint(t, R["iron"])

# Small gauge: an 8x8 dial drawn by hand in the top left (used on 8 px gauge faces at one texel per pixel)
GAUGE = ["..BBBB..",
         ".BCCCCb.",
         "BCCCCkCb",
         "BCCCkCrb",
         "BCCkCCCb",
         "BCCCCCCb",
         ".bCCCCb.",
         "..bbbb.."]
img = paint(field(2.0, 0.5), R["gunmetal"])
key = {"B": R["brass"][5], "b": R["brass"][2], "C": R["cream"][5], "k": R["gunmetal"][0], "r": R["fire"][3]}
for y, row in enumerate(GAUGE):
    for x, ch in enumerate(row):
        if ch in key:
            img[y, x, :3] = key[ch]
tiles["gauge_small"] = img

# Builder's plate: a 12x4 brass plate with a raised rim and stamped lettering in the top rows
img = paint(field(2.0, 0.5), R["gunmetal"])
img[0:4, 0:12, :3] = R["brass"][4]
img[0, 0:12, :3] = R["brass"][6]
img[0:4, 0, :3] = R["brass"][5]
img[3, 0:12, :3] = R["brass"][1]
img[0:4, 11, :3] = R["brass"][1]
for x in (2, 3, 5, 7, 8, 9):
    img[1:3, x, :3] = R["brass"][2]
img[2, 4, :3] = R["brass"][2]
tiles["builder_plate"] = img

# Hazard stripe: red and black diagonal bands, 4 px wide, as on an oil line or a warning plate
red = stops("#5e1509", "#9c2c0c", "#c2410f")
hz = np.zeros((N, N, 4), np.uint8)
band = ((xs + ys) // 4) % 2 == 0
shade = np.clip(field(1.0, 0.6), 0, 2)
hz[..., :3] = np.where(band[..., None], np.array(red)[shade], np.array(R["gunmetal"])[np.clip(shade - 0, 0, 2)])
hz[..., 3] = 255
tiles["hazard"] = hz

# Telegraph dial: an 8x8 face in the top left with a brass rim, brass corners to sit on the drum, cream upper half with the pointer, tan lower half
TELEGRAPH = ["MMBBBBMM",
             "MBCCCCbM",
             "BCCCkCCb",
             "BCCCkCCb",
             "BbbbbbbB",
             "BddddddB",
             "MbddddbM",
             "MMbbbbMM"]
img = paint(field(2.0, 0.5), R["gunmetal"])
key = {"B": R["brass"][5], "b": R["brass"][2], "C": R["cream"][5], "k": R["gunmetal"][0], "r": R["fire"][3],
       "g": R["teal"][5], "d": R["cream"][2], "M": R["brass"][3]}
for y, row in enumerate(TELEGRAPH):
    for x, ch in enumerate(row):
        if ch in key:
            img[y, x, :3] = key[ch]
tiles["telegraph_dial"] = img

# Animated: fire bed (heat field scrolls up two pixels a frame, eight frames loop) and the glow pulse
heat = 0.65 * vnoise(4) + 0.35 * vnoise(8)
frames = []
for k in range(8):
    h = np.roll(heat, -2 * k, axis=0)
    i = np.rint(1.5 + 4.5 * (h - h.min()) / (h.max() - h.min()) + shade * 0.6).astype(int)
    i[edge] = np.minimum(i[edge], 1)
    frames.append(paint(i, R["fire"]))
anims["fire"] = frames
base = field(3.0, 0.9, 0.7 * vnoise(2) + 0.3 * vnoise(4))
frames = []
for k in range(8):
    pulse = round(0.9 * math.sin(2 * np.pi * k / 8))
    i = base + pulse
    sx, sy = (2 * k + 3) % 16, (5 * k + 4) % 16
    i[sy, sx] = 6
    frames.append(paint(i, R["glow"]))
anims["glow"] = frames

# ---------- Added for the engine parts (after every v1 draw, so the v1 tiles keep their bytes; kept off the v1 sheet) ----------
ADDED = {"budding_aether", "sight_amber"}
# Pale violet stone: the iron stone's pattern recoloured to a lilac ramp, pale glints, violet crystal flecks breaking through
LILAC = stops("#5a4a6e", "#7d6a93", "#a28fb8", "#c3b2d6", "#ddd0ea")
stone = np.array([[R["iron"].index(tuple(int(v) for v in px[:3])) for px in row] for row in tiles["iron"]]) - 1
img = paint(stone, LILAC)
for x, y in ((3, 2), (12, 6), (6, 12), (13, 13), (9, 3)):
    img[y, x, :3] = LILAC[4]
bud_fleck = np.zeros((N, N), bool)
for x, y in ((4, 4), (11, 10), (2, 11)):
    img[y, x, :3], img[y, x + 1, :3] = R["violet"][5], R["violet"][3]
    img[y + 1, x, :3], img[y + 1, x + 1, :3] = R["violet"][2], R["violet"][1]
    bud_fleck[y:y + 2, x:x + 2] = True
for x, y in ((9, 7), (14, 2)):
    img[y, x, :3] = R["violet"][4]
    bud_fleck[y, x] = True
tiles["budding_aether"] = img
# Amber sight glass, opaque: dark empty glass above the oil, a bright meniscus line at row 7, lit oil below.
# A glint every 4 px across, so any 2-3 px window cut from it at default UVs shows one.
amber = np.full((N, N), 2)
amber[8:, :] = 4
amber[:7, ::4], amber[8:, ::4] = 3, 5
amber[7, :] = 6
tiles["sight_amber"] = paint(amber, R["fire"])

# ---------- Added for the ducts and nozzles (after every earlier draw, so the earlier tiles keep their bytes) ----------
ADDED |= {"lagging_cream", "trunk_flange", "blued_lip", "aether_glass_dim"}
# Cream lagging on the steam pipe: the cream enamel's grain with a diagonal wrap seam every 4 px, each seam lit on its far side.
lag_seam = (xs + ys) % 4 == 0
lag = field(3.6, 0.5, fbm(0.06))
lag[lag_seam] = 2
lag[(xs + ys) % 4 == 1] = np.minimum(5, lag[(xs + ys) % 4 == 1] + 1)
tiles["lagging_cream"] = paint(lag, R["cream"])
# Exhaust trunk flange: gunmetal plate, a dark bore in the middle and eight rivets in the 2 px ring (1-3 and 13-15) that a
# 14 px flange shows round a 10 px trunk.
TRUNK_RIVETS = ((1, 1), (13, 1), (1, 13), (13, 13), (7, 1), (1, 7), (13, 7), (7, 13))
fl = plate(gun(), 4)
fl[3:13, 3:13] = 1
fl[4:12, 4:12] = 0
for x, y in TRUNK_RIVETS:
    rivet(fl, x, y, 5, 3)
tiles["trunk_flange"] = paint(fl, R["gunmetal"])
# Heat-blued lip: steel tempered in patches, mostly blue and purple with straw and bronze where it ran hottest.
TEMPER = stops("#2a3550", "#34508a", "#4a6fb0", "#6a4e8e", "#9a6a4a", "#c99a52")
blued_f = 0.7 * vnoise(2) + 0.3 * vnoise(4) + 0.15 * rng.random((N, N))
tiles["blued_lip"] = paint(field(2.3, 2.4, blued_f), TEMPER)
# Unlit aether glass: the violet crystal's facets sunk to the dark end of its ramp behind two pale glass glints, placed so a
# 6 px window cut from the middle of the tile shows them.
crystal_idx = np.array([[R["violet"].index(tuple(int(q) for q in px[:3])) for px in row] for row in tiles["violet_crystal"]])
img = paint(np.clip(crystal_idx - 2, 0, 3), R["violet"])
for x, y in ((6, 9), (7, 8), (8, 7), (9, 10), (10, 9)):
    img[y, x, :3] = R["violet"][5]
img[8, 7, :3] = R["violet"][6]
tiles["aether_glass_dim"] = img

# ---------- Write tiles ----------
for name, img in tiles.items():
    Image.fromarray(img, "RGBA").save(os.path.join(OUT, name + ".png"))
for name, frames in anims.items():
    Image.fromarray(np.concatenate(frames, 0), "RGBA").save(os.path.join(OUT, name + ".png"))
    with open(os.path.join(OUT, name + ".png.mcmeta"), "w") as fh:
        json.dump({"animation": {"frametime": 3, "interpolate": False}}, fh)

# ---------- Review sheet: each tile repeated 2x2 at 6x, palette ramps on top ----------
S, CELL, PAD, COLS = 6, 192, 26, 6
font = ImageFont.load_default(size=15)
small = ImageFont.load_default(size=13)
entries = [(n, [t]) for n, t in tiles.items() if n not in ADDED] + [(n + " (animated)", f) for n, f in anims.items()]
rows = math.ceil(len(entries) / COLS)
ramp_h = 30 * math.ceil(len(R) / 2) + 40
W = PAD + COLS * (CELL + PAD)
H = ramp_h + rows * (CELL + 3 * PAD + 40) + PAD
sheet = Image.new("RGB", (W, H), (28, 32, 35))
dr = ImageDraw.Draw(sheet)
dr.text((PAD, 12), "Skydock engine tiles v1: 16x16, shown tiled 2x2 at 6x", fill=(216, 203, 169), font=font)
for k, (name, rmp) in enumerate(R.items()):
    x0, y0 = PAD + (k % 2) * (W // 2), 40 + (k // 2) * 30
    dr.text((x0, y0 + 4), name, fill=(200, 200, 200), font=small)
    for j, col in enumerate(rmp):
        dr.rectangle([x0 + 80 + j * 30, y0, x0 + 106 + j * 30, y0 + 22], fill=col)
backdrop = Image.fromarray(tiles["iron"], "RGBA").resize((N * S, N * S), Image.NEAREST)
for k, (name, frames) in enumerate(entries):
    x0 = PAD + (k % COLS) * (CELL + PAD)
    y0 = ramp_h + (k // COLS) * (CELL + 3 * PAD + 40)
    dr.text((x0, y0), name, fill=(216, 203, 169), font=font)
    t = Image.fromarray(frames[0], "RGBA").resize((N * S, N * S), Image.NEAREST)
    for i in range(2):
        for j in range(2):
            pos = (x0 + i * N * S, y0 + 20 + j * N * S)
            if name == "glass":
                sheet.paste(backdrop, pos)
            sheet.paste(t, pos, t)
    if len(frames) > 1:
        for j, fr in enumerate(frames[::2]):
            sheet.paste(Image.fromarray(fr, "RGBA").resize((48, 48), Image.NEAREST), (x0 + j * 48, y0 + 24 + CELL))
if SHEET:
    os.makedirs(os.path.dirname(os.path.abspath(SHEET)), exist_ok=True)
    sheet.save(SHEET)
print(len(tiles), "tiles,", len(anims), "animated;", SHEET or "no sheet")
