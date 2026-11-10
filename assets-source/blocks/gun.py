#!/usr/bin/env python3
"""Regenerates the deck-gun tiles (16x16 RGBA under textures/block/gun/); standard library only.
Run from the repository root: python3 assets-source/blocks/gun.py

Ramp-indexed like the engine and deck tiles, light from the top-left, grain borrowed from engine/gunmetal's luminance.
  armour_plate_dent0..3   dark gunmetal plate: bevelled rim, four 3x3 corner bolts and four 2x2 edge bolts; each dent step
                          presses one more medium-relief crater at a fixed spot (lit lower-right lip, shadowed upper-left bowl);
                          the third also cracks the plate and shears the east edge bolt. Every texel opaque (the plate occludes).
  aether_barrel_glow      the loaded barrel glass, drawn full-bright: horizontal violet energy bands, a bright core line, sparks
  aether_barrel_glass_off the same bands pulled down to the four darkest violets: the empty glass, world-lit
"""
import math, os, random, struct, zlib

ASSETS = "common/src/main/resources/assets/skydock"
ENGINE = ASSETS + "/textures/block/engine/{}.png"
TEXTURES = ASSETS + "/textures/block/gun/{}.png"
R16 = range(16)


def read_png(path):
    """8-bit RGB or RGBA, non-interlaced; returns rows of (r, g, b)."""
    data = open(path, "rb").read()
    pos, idat, w, h, bpp = 8, b"", 0, 0, 4
    while pos < len(data):
        n, tag = struct.unpack(">I4s", data[pos:pos + 8])
        body = data[pos + 8:pos + 8 + n]
        if tag == b"IHDR":
            w, h, depth, ctype = struct.unpack(">IIBB", body[:10])
            assert depth == 8 and ctype in (2, 6), path
            bpp = 4 if ctype == 6 else 3
        elif tag == b"IDAT":
            idat += body
        pos += 12 + n
    raw, stride, rows, prev = zlib.decompress(idat), w * bpp, [], bytearray(w * bpp)
    for y in range(h):
        f, line = raw[y * (stride + 1)], bytearray(raw[y * (stride + 1) + 1:(y + 1) * (stride + 1)])
        for i in range(stride):
            a, b, c = line[i - bpp] if i >= bpp else 0, prev[i], prev[i - bpp] if i >= bpp else 0
            if f == 1: line[i] = (line[i] + a) & 255
            elif f == 2: line[i] = (line[i] + b) & 255
            elif f == 3: line[i] = (line[i] + (a + b) // 2) & 255
            elif f == 4:
                p = a + b - c
                pa, pb, pc = abs(p - a), abs(p - b), abs(p - c)
                line[i] = (line[i] + (a if pa <= pb and pa <= pc else b if pb <= pc else c)) & 255
        rows.append([tuple(line[x * bpp:x * bpp + 3]) for x in range(w)])
        prev = line
    return rows


def chunk(tag, data):
    body = tag + data
    return struct.pack(">I", len(data)) + body + struct.pack(">I", zlib.crc32(body) & 0xFFFFFFFF)


def png(a):
    raw = b"".join(b"\x00" + b"".join(bytes(px) for px in row) for row in a)
    return (b"\x89PNG\r\n\x1a\n" + chunk(b"IHDR", struct.pack(">IIBBBBB", 16, 16, 8, 6, 0, 0, 0))
            + chunk(b"IDAT", zlib.compress(raw, 9)) + chunk(b"IEND", b""))


def C(h):
    return (int(h[0:2], 16), int(h[2:4], 16), int(h[4:6], 16), 255)


# dark gunmetal: engine/gunmetal_plate's five steps plus iron_rivets' two lights for bolt glints
ARM = [C(h) for h in ("0b0d0f", "101315", "202529", "31393d", "414d51", "526265", "687576", "829191")]
VIO = [C(h) for h in ("300b54", "4b1381", "661cad", "8026d7", "a554de", "c482e5", "ddafed", "f2e2fa")]

BOLTS_HEAVY = [(1, 1), (12, 1), (1, 12), (12, 12)]   # 3x3 heads, top-left corner
BOLTS_MID = [(7, 2), (7, 12), (2, 7), (12, 7)]       # 2x2 heads
HEAD3 = [[4, 6, 4], [6, 5, 2], [4, 2, 1]]
HEAD2 = [[6, 4], [4, 1]]
DENTS = [(9.5, 6.0, 2.7), (5.0, 9.5, 2.4), (10.0, 11.0, 2.1)]   # centre x, y and radius; one more per step
CRACKS = [(12, 12), (13, 13), (14, 13), (8, 12), (7, 13), (12, 9), (13, 8), (3, 10), (2, 11)]


def grain():
    """engine/gunmetal's luminance, standardised (mean 0, deviation 1)."""
    g = [[p[0] * .3 + p[1] * .59 + p[2] * .11 for p in row] for row in read_png(ENGINE.format("gunmetal"))[:16]]
    flat = [v for row in g for v in row]
    m = sum(flat) / 256
    sd = math.sqrt(sum((v - m) ** 2 for v in flat) / 256)
    return [[(v - m) / max(1, sd) for v in row] for row in g]


def gradient(h):
    """Central differences inside, one-sided at the edges; returns (d/dy, d/dx)."""
    def d(get, i):
        if i == 0: return get(1) - get(0)
        if i == 15: return get(15) - get(14)
        return (get(i + 1) - get(i - 1)) / 2
    gy = [[d(lambda k: h[k][x], y) for x in R16] for y in R16]
    gx = [[d(lambda k: h[y][k], x) for x in R16] for y in R16]
    return gy, gx


def plate(dents):
    n = grain()
    lvl = [[4 if n[y][x] > 1.25 else 2 if n[y][x] < -1.25 else 3 for x in R16] for y in R16]
    # bevel: lit top and left rows, shadowed bottom and right (later rows win at the corners)
    for i in range(1, 15): lvl[1][i] = 4
    for i in range(1, 15): lvl[i][1] = 4
    for i in range(1, 15): lvl[14][i] = 2
    for i in range(1, 15): lvl[i][14] = 2
    for i in R16: lvl[0][i] = 1
    for i in R16: lvl[15][i] = 0
    for i in R16: lvl[i][0] = 1
    for i in R16: lvl[i][15] = 0
    hgt = [[0.0] * 16 for _ in R16]
    for cx, cy, r in DENTS[:dents]:
        for y in R16:
            for x in R16:
                d = math.hypot(x + .5 - cx, y + .5 - cy)
                if d < r:
                    hgt[y][x] += -2.2 * (1 - (d / r) ** 2)
                hgt[y][x] += .9 * math.exp(-((d - r - .3) / .8) ** 2)
    gy, gx = gradient(hgt)
    for y in R16:
        for x in R16:
            if abs(hgt[y][x]) > .12:
                sh = -(gx[y][x] + gy[y][x]) * 1.25
                lvl[y][x] = int(min(6, max(0, round(3 + sh - (1 if hgt[y][x] < -1.2 else 0)))))
    for bx, by in BOLTS_HEAVY:
        for j in range(3):
            for i in range(3):
                lvl[by + j][bx + i] = HEAD3[j][i]
    for k, (bx, by) in enumerate(BOLTS_MID):
        head = [[0, 1], [1, 3]] if dents >= 3 and k == 3 else HEAD2   # the third dent shears the east bolt: an empty hole
        for j in range(2):
            for i in range(2):
                lvl[by + j][bx + i] = head[j][i]
    if dents >= 3:
        for x, y in CRACKS:
            lvl[y][x] = 0
    return [[ARM[lvl[y][x]] for x in R16] for y in R16]


def glow_levels():
    rnd = random.Random(12)
    lvl = []
    for y in R16:
        row = []
        for x in R16:
            core = 3.4 + 1.6 * math.cos((y - 7.5) / 7.5 * math.pi) + .6 * math.sin(x * 1.3 + y * .4) + rnd.gauss(0, .35)
            row.append(int(min(6, max(1, round(core)))))
        lvl.append(row)
    for x, y in [(3, 7), (11, 8), (7, 6), (14, 9)]:
        lvl[y][x] = 7
    return lvl


def barrel_glow():
    return [[VIO[v] for v in row] for row in glow_levels()]


def barrel_glass_off():
    """The glow's bands mapped onto the four darkest violets by luminance."""
    g = barrel_glow()
    l = [[p[0] * .3 + p[1] * .59 + p[2] * .11 for p in row] for row in g]
    mn, mx = min(map(min, l)), max(map(max, l))
    return [[VIO[int(min(3, max(0, round((v - mn) / (mx - mn) * 3))))] for v in row] for row in l]


TILES = {**{f"armour_plate_dent{i}": (lambda i=i: plate(i)) for i in range(4)},
         "aether_barrel_glow": barrel_glow, "aether_barrel_glass_off": barrel_glass_off}

if __name__ == "__main__":
    os.makedirs(os.path.dirname(TEXTURES), exist_ok=True)
    for name, draw in TILES.items():
        a = draw()
        assert len(a) == 16 and all(len(row) == 16 for row in a), name
        assert all(px[3] == 255 for row in a for px in row), name + " is opaque"
        open(TEXTURES.format(name), "wb").write(png(a))
