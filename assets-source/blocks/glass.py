#!/usr/bin/env python3
"""Regenerates the glass texture set (16x16 RGBA under textures/block/glass/) and the Canopy Glass block, slab and stairs JSON
(blockstates, block models on vanilla parents, item models); standard library only.
Run from the repository root: python3 assets-source/blocks/glass.py

Glass renders in the cutout layer, which drops texels below alpha 0.1 and draws the rest opaque, so every texel here is alpha 0 or 255:
the sheen and tints are light opaque texels, never part-alpha ones.
  canopy    clear pane, 1 px brass glazing bar with rivet gussets, violet-white sheen 1 px in, one diagonal glint
  porthole  clear, teal tint ring at the rim, a glint (the pane of the Brass Porthole model)
  lens_white  searchlight lens: warm rim, two reflector rings, bulb, clear gaps between (the drum's reflector shows through)
  lens_clear, lens_red, lens_green   running-light unlit lens: solid dome inside the circle, clear corners
  glow_white, glow_red, glow_green   running-light glow piece: opaque everywhere (it renders solid), hot centre
"""
import json, math, os, struct, zlib

ASSETS = "common/src/main/resources/assets/skydock"
TEXTURES = ASSETS + "/textures/block/glass/{}.png"
ENGINE_BRASS = ASSETS + "/textures/block/engine/brass.png"


def C(h):
    return (int(h[0:2], 16), int(h[2:4], 16), int(h[4:6], 16), 255)


def ramp(*hs):
    return [C(h) for h in hs]


BRASS = ramp("4b2e1b", "6c4929", "8d6638", "ae8547", "be9c66", "cbb289", "d9c8ab")
SHEEN = ramp("b9aed6", "d2c8ec", "e6def7", "f7f3ff")   # violet-white
TEAL = ramp("3f8e88", "5fb3aa", "8fd0c8", "b9e8e1", "e6fbf8")
WARM = ramp("8a7046", "b39660", "d9c08a", "f2dfb4", "fff2d8", "fffcf2")
LCLEAR = ramp("6d675c", "8f887a", "b2aa98", "d2cab6", "e9e2d0", "fffaf0")
LRED = ramp("3a0a08", "6a140e", "9c2216", "cc3a26", "ee6a4e", "ffb4a0")
LGREEN = ramp("082c18", "0f4c28", "18743c", "2ca45a", "5cd18a", "b6f4cf")
GWHITE = ramp("f2d79a", "ffe6b4", "fff0cf", "fff8e6", "fffdf6")
GRED = ramp("d8331e", "f0503a", "ff7a5c", "ffb09a", "ffe4da")
GGREEN = ramp("1fa856", "35c96e", "62e392", "a2f2c0", "e2fff0")
CLEAR = (0, 0, 0, 0)
PIXELS = [(x, y) for y in range(16) for x in range(16)]


def blank():
    return [[CLEAR] * 16 for _ in range(16)]


def put(a, x, y, col):
    if 0 <= x < 16 and 0 <= y < 16:
        a[y][x] = col


def polar(x, y, cx=8, cy=8):
    dx, dy = x + .5 - cx, y + .5 - cy
    return math.hypot(dx, dy), dx, dy


def lit_side(dx, dy):
    """+ toward the top-left light, - toward the bottom-right."""
    return -(dx + dy) / (math.hypot(dx, dy) + 1e-9)


def angle(dx, dy):
    return math.degrees(math.atan2(dy, dx)) % 360


# ------------------------------------------------------------------ png io

def read_png(path):
    """8-bit RGBA, non-interlaced (the repo's tiles); returns rows of (r, g, b, a)."""
    data = open(path, "rb").read()
    pos, idat, w, h = 8, b"", 0, 0
    while pos < len(data):
        n, tag = struct.unpack(">I4s", data[pos:pos + 8])
        body = data[pos + 8:pos + 8 + n]
        if tag == b"IHDR":
            w, h, depth, ctype = struct.unpack(">IIBB", body[:10])
            assert depth == 8 and ctype == 6, path
        elif tag == b"IDAT":
            idat += body
        pos += 12 + n
    raw, stride, rows, prev = zlib.decompress(idat), w * 4, [], bytearray(w * 4)
    for y in range(h):
        f, line = raw[y * (stride + 1)], bytearray(raw[y * (stride + 1) + 1:(y + 1) * (stride + 1)])
        for i in range(stride):
            a, b, c = line[i - 4] if i >= 4 else 0, prev[i], prev[i - 4] if i >= 4 else 0
            if f == 1: line[i] = (line[i] + a) & 255
            elif f == 2: line[i] = (line[i] + b) & 255
            elif f == 3: line[i] = (line[i] + (a + b) // 2) & 255
            elif f == 4:
                p = a + b - c
                pa, pb, pc = abs(p - a), abs(p - b), abs(p - c)
                line[i] = (line[i] + (a if pa <= pb and pa <= pc else b if pb <= pc else c)) & 255
        rows.append([tuple(line[x * 4:x * 4 + 4]) for x in range(w)])
        prev = line
    return rows


def chunk(tag, data):
    body = tag + data
    return struct.pack(">I", len(data)) + body + struct.pack(">I", zlib.crc32(body) & 0xFFFFFFFF)


def png(a):
    raw = b"".join(b"\x00" + b"".join(bytes(px) for px in row) for row in a)
    return (b"\x89PNG\r\n\x1a\n" + chunk(b"IHDR", struct.pack(">IIBBBBB", 16, 16, 8, 6, 0, 0, 0))
            + chunk(b"IDAT", zlib.compress(raw, 9)) + chunk(b"IEND", b""))


def tile_noise(lo, hi, rmp):
    """Luminance of the engine brass tile mapped onto a ramp slice (keeps its grain)."""
    t = read_png(ENGINE_BRASS)[:16]
    lum = [[px[0] * .3 + px[1] * .59 + px[2] * .11 for px in row] for row in t]
    mn, mx = min(map(min, lum)), max(map(max, lum))
    return [[rmp[int(round(lo + (v - mn) / max(1, mx - mn) * (hi - lo)))] for v in row] for row in lum]


# ------------------------------------------------------------------ canopy

def canopy(sheen=SHEEN, bar=BRASS):
    a = blank()
    grain = tile_noise(2, 5, bar)
    for x, y in PIXELS:
        if x in (0, 15) or y in (0, 15):
            a[y][x] = grain[y][x]
    for i in range(16):   # glazing bar: lit on the top/left lip, shaded bottom/right
        a[0][i] = a[i][0] = bar[5] if i % 5 else bar[4]
        a[15][i] = a[i][15] = bar[2] if i % 5 else bar[1]
    for cx, cy, sx, sy in ((1, 1, 1, 1), (14, 1, -1, 1), (1, 14, 1, -1), (14, 14, -1, -1)):   # corner gussets
        put(a, cx, cy, bar[3]); put(a, cx + sx, cy, bar[3]); put(a, cx, cy + sy, bar[3])
    put(a, 1, 1, bar[6]); put(a, 14, 1, bar[5]); put(a, 1, 14, bar[5]); put(a, 14, 14, bar[2])
    for i in range(3, 13):   # sheen one pixel in: bright along the lit edges, broken and dim on the shaded ones
        if i % 4 != 3:
            put(a, i, 1, sheen[3] if i < 9 else sheen[2]); put(a, 1, i, sheen[3] if i < 9 else sheen[2])
        if i % 3 == 0:
            put(a, i, 14, sheen[0]); put(a, 14, i, sheen[0])
    for k in range(5):   # one diagonal glint and a short echo
        put(a, 4 + k, 8 - k, sheen[2] if k in (0, 4) else sheen[3])
    for k in range(2):
        put(a, 6 + k, 9 - k, sheen[1])
    return a


# ---------------------------------------------------------------- porthole

def porthole(tint=TEAL):
    a = blank()
    for x, y in PIXELS:
        r, dx, dy = polar(x, y)
        side, ang = lit_side(dx, dy), angle(dx, dy)
        if 6.4 <= r < 7.3:
            a[y][x] = tint[3] if side > .35 else tint[1] if side < -.35 else tint[2]
        if 5.5 <= r < 6.3 and side > .5:
            a[y][x] = tint[2]
        if 3.6 <= r < 4.6 and 205 < ang < 245:
            a[y][x] = tint[4]
    put(a, 5, 5, tint[4]); put(a, 6, 4, tint[3])
    for x, y in PIXELS:
        r, dx, dy = polar(x, y)
        if 3.8 <= r < 4.6 and 30 < angle(dx, dy) < 50:
            a[y][x] = tint[2]
    return a


# ------------------------------------------------------------- searchlight

def lens_white():
    a = blank()
    bands = ((6.3, 7.3, WARM[4], WARM[3], WARM[1]), (4.4, 5.3, WARM[3], WARM[2], WARM[1]), (2.3, 3.1, WARM[4], WARM[3], WARM[2]))
    for x, y in PIXELS:
        r, dx, dy = polar(x, y)
        side, ang = lit_side(dx, dy), angle(dx, dy)
        for r0, r1, hi, mid, lo in bands:   # rim, outer and inner reflector rings
            if r0 <= r < r1:
                a[y][x] = hi if side > .4 else lo if side < -.4 else mid
        if r < 1.15:
            a[y][x] = WARM[5]   # bulb
        if 5.3 <= r < 6.3 and any(abs(((ang - t) + 180) % 360 - 180) < 6 for t in (45, 135, 225, 315)):
            a[y][x] = WARM[2]   # Fresnel mould ribs across the outer gap
    return a


# --------------------------------------------------------- running lights

def clamp(v, lo, hi):
    return max(lo, min(hi, v))


def dome_lens(rmp):
    """Unlit lens: solid dome inside the circle, clear outside it."""
    a = blank()
    for x, y in PIXELS:
        r, dx, dy = polar(x, y)
        if r >= 7.3:
            continue
        hl = math.hypot(x + .5 - 5.5, y + .5 - 5.5)
        v = 2.6 - (r / 7.3) * 1.6 + clamp(1.6 - hl / 2.2, 0, 1.6)
        v = v - (abs(r - 4.6) < .45) * .7   # one Fresnel ring
        a[y][x] = rmp[int(clamp(round(v), 0, 4))]
        if 5.4 < r < 6.6 and lit_side(dx, dy) < -.6:
            a[y][x] = rmp[3]
        if r >= 6.5:
            a[y][x] = rmp[0]   # dark rim where the dome meets the cup
    put(a, 5, 4, rmp[5]); put(a, 4, 5, rmp[5]); put(a, 5, 5, rmp[5]); put(a, 6, 4, rmp[4])
    return a


def glow(rmp):
    """Lit glow piece: opaque everywhere (it renders solid), hot centre to bright edge."""
    a = blank()
    for x, y in PIXELS:
        r, dx, dy = polar(x, y)
        v = 4.2 - r / 2.1 + (abs(r - 4.6) < .45) * .6   # the lens ring echoes, brighter
        a[y][x] = rmp[int(clamp(round(v), 0, 4))]
    put(a, 5, 5, rmp[4]); put(a, 4, 5, rmp[4]); put(a, 5, 4, rmp[4])
    return a


TILES = {
    "canopy": canopy, "porthole": porthole, "lens_white": lens_white,
    "lens_clear": lambda: dome_lens(LCLEAR), "lens_red": lambda: dome_lens(LRED), "lens_green": lambda: dome_lens(LGREEN),
    "glow_white": lambda: glow(GWHITE), "glow_red": lambda: glow(GRED), "glow_green": lambda: glow(GGREEN),
}

# ------------------------------------------------------------ canopy json

CANOPY = "skydock:block/glass/canopy"
FACING_Y = {"east": 0, "south": 90, "west": 180, "north": 270}   # vanilla stairs face east unrotated


def stair_variant(facing, half, shape):
    """Vanilla's oak_stairs layout: the left-hand corners turn a quarter back on the bottom half, the right-hand ones a quarter on the top."""
    model = "skydock:block/canopy_glass_stairs" + ("_inner" if shape.startswith("inner") else "_outer" if shape.startswith("outer") else "")
    y, x = FACING_Y[facing], 180 if half == "top" else 0
    if half == "bottom" and shape.endswith("_left"):
        y -= 90
    if half == "top" and shape.endswith("_right"):
        y += 90
    v = {"model": model}
    if x or y % 360:
        v["uvlock"] = True
    if x:
        v["x"] = x
    if y % 360:
        v["y"] = y % 360
    return v


def canopy_files():
    sides = {"bottom": CANOPY, "side": CANOPY, "top": CANOPY}
    stairs = {f"facing={f},half={h},shape={s}": stair_variant(f, h, s) for f in ("east", "north", "south", "west") for h in ("bottom", "top")
              for s in ("inner_left", "inner_right", "outer_left", "outer_right", "straight")}
    return {
        "blockstates/canopy_glass": {"variants": {"": {"model": "skydock:block/canopy_glass"}}},
        "blockstates/canopy_glass_slab": {"variants": {"type=bottom": {"model": "skydock:block/canopy_glass_slab"},
                                                       "type=double": {"model": "skydock:block/canopy_glass"},
                                                       "type=top": {"model": "skydock:block/canopy_glass_slab_top"}}},
        "blockstates/canopy_glass_stairs": {"variants": stairs},
        "models/block/canopy_glass": {"parent": "minecraft:block/cube_all", "textures": {"all": CANOPY}},
        "models/block/canopy_glass_slab": {"parent": "minecraft:block/slab", "textures": sides},
        "models/block/canopy_glass_slab_top": {"parent": "minecraft:block/slab_top", "textures": sides},
        "models/block/canopy_glass_stairs": {"parent": "minecraft:block/stairs", "textures": sides},
        "models/block/canopy_glass_stairs_inner": {"parent": "minecraft:block/inner_stairs", "textures": sides},
        "models/block/canopy_glass_stairs_outer": {"parent": "minecraft:block/outer_stairs", "textures": sides},
        "models/item/canopy_glass": {"parent": "skydock:block/canopy_glass"},
        "models/item/canopy_glass_slab": {"parent": "skydock:block/canopy_glass_slab"},
        "models/item/canopy_glass_stairs": {"parent": "skydock:block/canopy_glass_stairs"},
    }


if __name__ == "__main__":
    os.makedirs(os.path.dirname(TEXTURES), exist_ok=True)
    for name, draw in TILES.items():
        a = draw()
        assert len(a) == 16 and all(len(row) == 16 for row in a), name
        assert {px[3] for row in a for px in row} <= {0, 255}, name + ": cutout keeps only alpha 0 or 255"
        if name.startswith("glow_"):
            assert all(px[3] == 255 for row in a for px in row), name + " is opaque"
        open(TEXTURES.format(name), "wb").write(png(a))
    files = canopy_files()
    assert len(files["blockstates/canopy_glass_stairs"]["variants"]) == 40
    for path, value in files.items():
        out = f"{ASSETS}/{path}.json"
        os.makedirs(os.path.dirname(out), exist_ok=True)
        open(out, "w").write(json.dumps(value, indent=2) + "\n")
