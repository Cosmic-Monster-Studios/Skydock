"""labPBR maps for the engine tiles: <tile>_n.png (normal XY, AO, height) and <tile>_s.png (smoothness, F0 or metal id,
porosity or SSS, emission). Height comes from each tile's real relief (seams, rivets, slats, lumps), not from its baked
shading, so shader light does not light the pixel art twice.
Run from the repository root: uv run --no-project --with numpy --with pillow python assets-source/textures/engine/make_pbr.py [sheet.png]
Runs make_tiles.py first (same seeds, same tiles), then writes the maps next to the tiles; the review sheet is written only when a path is given."""
import os, runpy, shutil, sys
import numpy as np
from PIL import Image, ImageDraw, ImageFont

HERE = os.path.dirname(os.path.abspath(__file__))
T = runpy.run_path(os.path.join(HERE, "make_tiles.py"))
OUT, N = T["OUT"], 16
SHEET = sys.argv[1] if len(sys.argv) > 1 else None
ys, xs = np.mgrid[0:N, 0:N]

# Materials as (smoothness, F0 or metal id, porosity/SSS, emission), each 0-255 as labPBR stores them.
# 230 is the predefined iron, 255 a metal that takes its colour from the albedo (brass), 10 is F0 4% (paint, wood, stone).
M = {"iron": (100, 230, 0, 0), "gunmetal": (125, 230, 0, 0), "brass": (190, 255, 0, 0), "brass_worn": (140, 255, 0, 0),
     "patina": (60, 10, 40, 0), "enamel": (200, 10, 0, 0), "dial": (215, 10, 0, 0), "wood": (40, 10, 50, 0),
     "coal": (85, 10, 20, 0), "coal_glint": (175, 10, 0, 0), "crystal": (230, 15, 170, 110), "glass": (250, 10, 0, 0),
     "paint": (150, 10, 0, 0), "fire": (20, 10, 0, 0), "glow": (180, 10, 0, 0),
     # Added for the engine parts: a rough porous stone, and crystal flecks that shine like the crystal but do not glow.
     "stone": (70, 10, 30, 0), "crystal_fleck": (230, 15, 170, 0),
     # Added for the ducts and nozzles: porous cloth lagging, and tempered steel smoother than plain iron.
     "lagging": (45, 10, 60, 0), "blued": (150, 230, 0, 0)}
LUM = np.array([0.30, 0.59, 0.11])


def lum(img):
    l = (img[..., :3].astype(float) @ LUM) / 255
    return (l - l.min()) / (l.max() - l.min() + 1e-9)


def base(name, k=0.04, level=0.82):
    """A near-flat surface with a little grain taken from the tile's own colour noise."""
    return level + k * (lum(T["tiles"][name]) - 0.5)


def seams(h, depth=0.18):
    """plate(): every sheet's outer ring bevels down, so two tiles side by side meet in a groove."""
    h = h.copy()
    h[0, :] -= depth; h[-1, :] -= depth; h[:, 0] -= depth; h[:, -1] -= depth
    return h


def rivets(h, spots, top=1.0):
    for x, y in spots:
        h[y:y + 2, x:x + 2] = top
        h[y + 1, x + 1] = top - 0.05
    return h


CORNERS = ((2, 2), (12, 2), (2, 12), (12, 12))
H, MAT = {}, {}


def one(name, h, mat):
    H[name] = h
    MAT[name] = np.full((N, N), mat, object) if isinstance(mat, str) else mat


one("iron", base("iron", 0.08), "iron")
one("iron_plate", seams(base("iron_plate", 0.08)), "iron")
one("iron_rivets", rivets(seams(base("iron_rivets", 0.08)), CORNERS), "iron")
one("gunmetal", base("gunmetal", 0.06), "gunmetal")
one("gunmetal_plate", seams(base("gunmetal_plate", 0.06)), "gunmetal")
h = seams(base("gunmetal_grille", 0.04))
for y in (3, 6, 9, 12):
    h[y, 2:14], h[y + 1, 2:14], h[y + 2, 2:14] = 0.35, 0.5, 0.86
one("gunmetal_grille", h, "gunmetal")

one("brass", base("brass", 0.03), "brass")
m = np.full((N, N), "brass_worn", object)
m[T["spots"]] = "patina"
h = base("brass_worn", 0.06)
h[T["spots"]] += 0.04  # verdigris sits on top of the metal
one("brass_worn", h, m)
one("brass_plate", seams(base("brass_plate", 0.03)), "brass")
h = seams(base("brass_band", 0.04))
h[6, 1:15], h[7:9, 1:15], h[9, 1:15] = 0.95, 1.0, 0.92
one("brass_band", rivets(h, ((3, 7), (11, 7)), 1.08), "brass")

one("teal", base("teal", 0.02), "enamel")
h, m = base("teal_chipped", 0.02), np.full((N, N), "enamel", object)
h[T["chip"]] -= 0.08  # the enamel is gone, bare iron shows below its lip
m[T["chip"]] = "iron"
one("teal_chipped", h, m)
one("teal_plate", seams(base("teal_plate", 0.02)), "enamel")
one("cream", base("cream", 0.02), "enamel")
one("cream_plate", seams(base("cream_plate", 0.02)), "enamel")

# Gauge: raised brass bezel, the dial face set in under glass
d = np.hypot(xs - 7.5, ys - 7.5)
h, m = base("gauge", 0.03), np.full((N, N), "gunmetal", object)
h[d <= 7.4] = 1.0 - 0.06 * np.clip(np.abs(d[d <= 7.4] - 6.5), 0, 1)
h[d <= 5.6] = 0.86
m[d <= 7.4], m[d <= 5.6] = "brass", "dial"
h[7:9, 7:9] = 0.92
m[7:9, 7:9] = "brass"
one("gauge", h, m)


def charmap(name, rows, height, mats):
    """An 8x8 hand-drawn face in the top left: each character gets a height and a material."""
    h, m = base(name, 0.03), np.full((N, N), "gunmetal", object)
    for y, row in enumerate(rows):
        for x, ch in enumerate(row):
            if ch in height:
                h[y, x], m[y, x] = height[ch], mats[ch]
    return h, m


rim = {"B": 1.0, "b": 0.96, "M": 0.93, "C": 0.86, "d": 0.86, "k": 0.88, "r": 0.88}
rim_m = {"B": "brass", "b": "brass", "M": "brass", "C": "dial", "d": "dial", "k": "paint", "r": "paint"}
one("gauge_small", *charmap("gauge_small", T["GAUGE"], rim, rim_m))
one("telegraph_dial", *charmap("telegraph_dial", T["TELEGRAPH"], rim, rim_m))

h, m = base("builder_plate", 0.03), np.full((N, N), "gunmetal", object)
h[0:4, 0:12], m[0:4, 0:12] = 0.98, "brass"
h[0, 0:12] = h[0:4, 0] = 1.0
for x in (2, 3, 5, 7, 8, 9):
    h[1:3, x] = 0.9  # stamped letters sit below the plate face
h[2, 4] = 0.9
one("builder_plate", h, m)

h = base("spruce_planks", 0.08)
for r, jx in enumerate((10, 3, 13, 6)):
    h[4 * r + 3, :] = 0.55
    h[4 * r:4 * r + 3, jx] = 0.66
one("spruce_planks", h, "wood")
one("spruce_beam", seams(base("spruce_beam", 0.1)), "wood")

# Coal: each lump a dome around its seed, gaps between lumps deep
off, edge = T["off"], T["edge"]
r = np.hypot(off[..., 0], off[..., 1])
h = np.clip(1.0 - r / 5.5, 0.45, 1.0)
h[edge] = 0.3
m = np.full((N, N), "coal", object)
m[T["glint"]] = "coal_glint"
one("coal", h, m)

# Violet crystal: flat-topped facets tilted to the top left, with the bright thin edges standing as ridges
f_off = T["f_off"]
h = 0.82 - 0.03 * (f_off[..., 0] + f_off[..., 1])
h[T["f_edge"]] = 0.62
h[T["thin"]] = 0.9
one("violet_crystal", np.clip(h, 0.4, 1.0), "crystal")

h, m = np.full((N, N), 0.8), np.full((N, N), "glass", object)
h[[0, -1], :] = h[:, [0, -1]] = 0.9
m[[0, -1], :] = m[:, [0, -1]] = "iron"
one("glass", h, m)

h = base("iron_tread", 0.05)
for row in range(4):
    for col in range(4):
        bx, by = (col * 4 + (row % 2) * 2) % 16, row * 4 + 1
        for k in range(3):
            x, y = (bx + k) % 16, (by + (1 if row % 2 else 2) - k) % 16
            h[y, x] = 1.0
one("iron_tread", h, "iron")
one("hazard", base("hazard", 0.03), "paint")

# Added for the engine parts. Budding aether: stone grain like the iron stone it is drawn from, crystal flecks standing proud.
h, m = base("budding_aether", 0.08), np.full((N, N), "stone", object)
h[T["bud_fleck"]] += 0.06
m[T["bud_fleck"]] = "crystal_fleck"
one("budding_aether", h, m)
# Amber sight glass: a flat pane, as smooth as the glass tile's pane (opaque, so it carries no frame).
one("sight_amber", np.full((N, N), 0.8), "glass")
# Added for the ducts and nozzles. Lagging: cloth grain, each wrap seam a groove.
h = base("lagging_cream", 0.06)
h[T["lag_seam"]] -= 0.1
one("lagging_cream", h, "lagging")
# Trunk flange: plate seams, the bore sunk into the middle, eight rivet heads standing proud in the ring.
h = seams(base("trunk_flange", 0.06))
h[3:13, 3:13] = 0.7
h[4:12, 4:12] = 0.5
one("trunk_flange", rivets(h, T["TRUNK_RIVETS"]), "gunmetal")
one("blued_lip", base("blued_lip", 0.04), "blued")
# Unlit aether glass: a flat pane over crystal that shines but does not glow (the lit look is a separate glow piece).
one("aether_glass_dim", np.full((N, N), 0.8), "crystal_fleck")


def normal_map(h, strength=2.2):
    """Tangent-space normals from height, wrapping at the edges because the tiles tile. labPBR is DirectX (green
    points down the image). Blue is ambient occlusion: pixels lower than their neighbours darken. Alpha is height."""
    dx = (np.roll(h, -1, 1) - np.roll(h, 1, 1)) / 2
    dy = (np.roll(h, -1, 0) - np.roll(h, 1, 0)) / 2
    n = np.stack([-strength * dx, -strength * dy, np.ones_like(h)], -1)
    n /= np.linalg.norm(n, axis=-1, keepdims=True)
    around = sum(np.roll(np.roll(h, a, 0), b, 1) for a in (-1, 0, 1) for b in (-1, 0, 1)) / 9
    ao = np.clip(1 - 2.0 * np.maximum(0, around - h), 0.35, 1)
    out = np.zeros((*h.shape, 4), np.uint8)
    out[..., 0] = np.rint((n[..., 0] * 0.5 + 0.5) * 255)
    out[..., 1] = np.rint((n[..., 1] * 0.5 + 0.5) * 255)
    out[..., 2] = np.rint(ao * 255)
    out[..., 3] = np.rint(1 + 254 * np.clip(h, 0, 1))
    return out


def spec_map(mat):
    return np.array([[M[c] for c in row] for row in mat], np.uint8)


maps = {}
for name in T["tiles"]:
    maps[name] = (normal_map(H[name]), spec_map(MAT[name]))


# Animated tiles: one map frame per albedo frame. Emission follows the albedo's brightness, so the hottest pixels glow most.
def anim(name, mat, lo, hi):
    ns, ss = [], []
    for fr in T["anims"][name]:
        ns.append(normal_map(np.full((N, N), 0.85) + 0.05 * (lum(fr) - 0.5)))
        s = spec_map(np.full((N, N), mat, object))
        s[..., 3] = np.rint(lo + (hi - lo) * lum(fr))
        ss.append(s)
    return np.concatenate(ns, 0), np.concatenate(ss, 0)


maps["fire"] = anim("fire", "fire", 120, 254)
maps["glow"] = anim("glow", "glow", 170, 254)

for name, (n, s) in maps.items():
    Image.fromarray(n, "RGBA").save(os.path.join(OUT, name + "_n.png"))
    Image.fromarray(s, "RGBA").save(os.path.join(OUT, name + "_s.png"))
    if name in T["anims"]:
        for suf in ("_n", "_s"):
            shutil.copyfile(os.path.join(OUT, name + ".png.mcmeta"), os.path.join(OUT, name + suf + ".png.mcmeta"))


# Review sheet: albedo, normal, height, AO, smoothness, metal mask, emission per tile, each at 6x
def chan(a, gray=True):
    a = a if a.ndim == 3 else np.repeat(a[..., None], 3, -1)
    return Image.fromarray(np.ascontiguousarray(a[:N, :, :3]).astype(np.uint8), "RGB")


Z, PAD, CW = 6, 8, N * 6
cols = ["albedo", "normal", "height", "AO", "smooth", "metal", "emit"]
font = ImageFont.load_default(size=13)
names = [n for n in maps if n not in T["ADDED"]]
per_row = 2
W = PAD + per_row * (len(cols) * (CW + 4) + 150)
Hh = 40 + ((len(names) + 1) // per_row) * (CW + 10)
sheet = Image.new("RGB", (W, Hh), (28, 32, 35))
dr = ImageDraw.Draw(sheet)
dr.text((PAD, 8), "Skydock engine labPBR v1: " + " / ".join(cols) + " (metal: grey F0, white metal)", fill=(216, 203, 169), font=font)
for i, name in enumerate(names):
    n, s = maps[name]
    alb = T["tiles"].get(name, T["anims"].get(name, [None])[0])
    nrm = n.copy(); nrm[..., 2] = 255
    metal = np.where(s[..., 1] >= 230, 255, s[..., 1]).astype(np.uint8)
    imgs = [alb[:N], nrm, n[..., 3], n[..., 2], s[..., 0], metal, s[..., 3]]
    x0 = PAD + (i % per_row) * (len(cols) * (CW + 4) + 150)
    y0 = 36 + (i // per_row) * (CW + 10)
    dr.text((x0, y0 + CW // 2 - 7), name, fill=(216, 203, 169), font=font)
    for k, a in enumerate(imgs):
        sheet.paste(chan(a).resize((CW, CW), Image.NEAREST), (x0 + 140 + k * (CW + 4), y0))
if SHEET:
    os.makedirs(os.path.dirname(os.path.abspath(SHEET)), exist_ok=True)
    sheet.save(SHEET)
print(len(maps), "tiles mapped ->", SHEET or "no sheet")
