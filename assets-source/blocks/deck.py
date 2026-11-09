#!/usr/bin/env python3
"""Regenerates the deck-fittings tiles (16x16 RGBA under textures/block/deck/); standard library only.
Run from the repository root: python3 assets-source/blocks/deck.py

Ramp-indexed like the engine tiles: light from the top-left, grain borrowed from the engine tiles' luminance. Every tile is opaque
except rope_net, which is drawn in the cutout layer and so has only clear (alpha 0) and opaque (alpha 255) texels.
  nameplate       the plate's recessed field, brushed horizontally, with a shadow row under the top rim and a lit row above the bottom
                  rim (the field box is x 1.75-14.25, y 4.75-11.25, so rows 5 and 10 sit just inside the rim); the name is drawn on it
  nameplate_edge  the rim and backing plate, finer brushing
  bell_brass      the polished bell: a hot vertical highlight left of centre, the crown shoulder and sound-bow rings (the model
                  fits each side face to the whole tile, top to bottom, so the highlight runs down every face)
  wrought_iron    hammered black iron for the bell's bracket: seeded dimples, lit top and left edges
  lanyard         the braided canvas bell rope with a teal tracer
  cable           braided brass-wire cable: the rope ladder's sides and seizings and the net's thimbles
  rung            a spruce ladder rung, long grain, lit top edge and shadowed bottom edge
  rope_net        cutout: a brass-wire diamond mesh (8 px diagonals) with lit knots where the cords cross and a quarter thimble ring
                  at each corner, so four nets that meet close a full ring
  fig_brass       the automaton's riveted-bust brass: diagonal sheen bands over the brass grain, lit top and left lip
  fig_polish      smooth polished brass for the eagle and dragon: faint grain, one broad soft diagonal highlight, lit and shadow lip
  fig_rivet       the automaton's riveted plate: bevel, a seam across the middle, four rivets
  fig_teal        the enamel inlay: teal plate framed in brass
  fig_amber       the automaton's eyes: a glowing amber radial
  plating_<colour>  riveted plating in brass and seven muted enamels: bevel, one diagonal seam, a rim of eight round rivets
The plate's bevel and corner screws are model geometry, not paint.
"""
import math, os, random, struct, zlib

ASSETS = "common/src/main/resources/assets/skydock"
TEXTURES = ASSETS + "/textures/block/deck/{}.png"
ENGINE = ASSETS + "/textures/block/engine/{}.png"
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


def ramp(*hs):
    return [C(h) for h in hs]


BRASS = ramp("4b2e1b", "6c4929", "8d6638", "ae8547", "be9c66", "cbb289", "d9c8ab")
IRON = ramp("1d2022", "363c3e", "4f585a", "687576", "829191", "9fa9a8", "b9c1bf")
TEAL = ramp("0e2224", "163837", "1d4a47", "245552", "2e6a64", "3e8378", "5fb3aa")
SPRUCE = ramp("2b1912", "3f2a1c", "533824", "63452d", "7a5636", "986f48", "b08657")
CLEAR = (0, 0, 0, 0)
CORD = ramp("4a3e2c", "6b5b42", "8e7c5c", "b0a07c", "c9bb98", "d8cba9", "ece2c8")
PLATING = {
    "brass": BRASS,
    "white": ramp("5e5a50", "857f71", "a8a191", "c9c1ae", "d8d1bf", "e5dfcf", "f2eee3"),
    "black": ramp("0d0f11", "16191c", "1f2427", "2a3034", "384045", "4b555a", "657073"),
    "red": ramp("2b0e0c", "461712", "612219", "7c2e21", "93402c", "aa5a40", "c27b5f"),
    "blue": ramp("0f1828", "182740", "223656", "2d466c", "3c5a83", "557399", "7891ae"),
    "green": ramp("111e13", "1b301d", "26442a", "325836", "416d44", "5a8658", "7c9f73"),
    "yellow": ramp("3a2a0c", "5a4214", "7c5d1d", "9c7828", "b49234", "c8ab55", "dcc583"),
    "teal": ramp("0e2224", "163837", "1d4a47", "245552", "2e6a64", "3e8378", "5a9e8f"),
}
AMBER = ramp("6a3a08", "9a5a10", "c87d1a", "e8a63a", "f4c260", "ffdc8e", "fff4d6")


def lum(name):
    """An engine tile's luminance, normalised to 0..1."""
    t = read_png(ENGINE.format(name))[:16]
    l = [[p[0] * .3 + p[1] * .59 + p[2] * .11 for p in row] for row in t]
    mn, mx = min(map(min, l)), max(map(max, l))
    return [[(v - mn) / max(1, mx - mn) for v in row] for row in l]


def base(name, centre, spread, lo=None, hi=None):
    """Ramp indices centred on {@code centre}, varied by the engine tile's grain (clamped to lo..hi when given)."""
    g = lum(name)
    idx = [[centre + round((g[y][x] - .5) * spread) for x in R16] for y in R16]
    if lo is not None:
        idx = [[max(lo, min(hi, v)) for v in row] for row in idx]
    return idx


def bevel(idx, lo=1, hi=5):
    for i in R16:
        idx[0][i] = hi; idx[i][0] = hi; idx[15][i] = lo; idx[i][15] = lo
    idx[0][15] = idx[15][0] = 3
    return idx


def rivet(idx, x, y):
    idx[y][x], idx[y][x + 1], idx[y + 1][x], idx[y + 1][x + 1] = 6, 5, 4, 1
    if x + 2 < 15 and y + 2 < 15:
        idx[y + 2][x + 2] = min(idx[y + 2][x + 2], 2)


def paint(idx, rmp):
    n = len(rmp) - 1
    return [[rmp[min(n, max(0, int(round(idx[y][x]))))] for x in R16] for y in R16]


def nameplate():
    idx = base("brass", 3.5, .6)
    for y in R16:
        for x in R16:
            idx[y][x] += .45 if y % 2 else -.05
            if y == 5: idx[y][x] = 2
            if y == 10: idx[y][x] = 5
    return paint(idx, BRASS)


def nameplate_edge():
    idx = base("brass", 3, 1.0)
    for y in R16:
        for x in R16:
            if y % 2 == 0: idx[y][x] += .4
    return paint(idx, BRASS)


def bell_brass():
    prof = [2, 3, 4, 5, 6, 6, 5, 4, 4, 3, 3, 3, 2, 2, 1, 1]
    g = lum("brass")
    idx = [[prof[x] + round((g[y][x] - .5) * .8) for x in R16] for y in R16]
    for x in R16:
        idx[2][x] -= 1.4; idx[3][x] += .8
        idx[11][x] -= 1.6; idx[12][x] += 1
        idx[14][x] = prof[x] - .5; idx[15][x] = 1
    return paint(idx, BRASS)


def wrought_iron():
    rng = random.Random(8)
    idx = base("iron", 2, 1.4)
    dimple = [[rng.random() < .12 for _ in R16] for _ in R16]
    for y in R16:
        for x in R16:
            if dimple[y][x]: idx[y][x] -= 1
            if dimple[(y - 1) % 16][(x - 1) % 16]: idx[y][x] += 1
    for i in R16:
        idx[0][i] = 4; idx[i][0] = 3; idx[15][i] = 0; idx[i][15] = 1
    return paint(idx, IRON)


def lanyard():
    idx = [[3 + ((x + y) % 4 < 2) * 2 - ((x + y) % 4 == 3) * 2 - ((x - y) % 8 == 0) for x in R16] for y in R16]
    out = paint(idx, CORD)
    for y in R16:
        for x in R16:
            if x % 8 == 3 and (y + x) % 4 < 2: out[y][x] = TEAL[4]
    return out


def cable():
    g = lum("brass")
    idx = [[3 + (2 if (x + 2 * y) % 5 < 2 else 0) - (2 if (x + 2 * y) % 5 == 4 else 0) + round(g[y][x] - .5) for x in R16] for y in R16]
    return paint(idx, BRASS)


def rung():
    g = lum("spruce_planks")
    idx = [[4 + round((g[y][x] - .5) * 1.4) for x in R16] for y in R16]
    for x in R16:
        idx[0][x] += 1; idx[15][x] -= 1
        if x % 5 == 2: idx[7][x] -= 1
    return paint(idx, SPRUCE)


def rope_net():
    a = [[CLEAR] * 16 for _ in R16]
    for y in R16:
        for x in R16:
            if (x + y) % 8 == 0 or (x - y) % 8 == 0: a[y][x] = BRASS[5] if y % 2 == 0 else BRASS[2]
    for y in R16:
        for x in R16:
            if (x + y) % 8 == 0 and (x - y) % 8 == 0:
                a[y][x] = BRASS[6]
                for dx, dy in ((1, 0), (0, 1)):
                    if x + dx < 16 and y + dy < 16: a[y + dy][x + dx] = BRASS[1]
    for cx, cy in ((0, 0), (16, 0), (0, 16), (16, 16)):
        for y in R16:
            for x in R16:
                r = math.hypot(x + .5 - cx, y + .5 - cy)
                if 1.0 <= r < 2.6:
                    a[y][x] = BRASS[6] if (x + y) % 3 == 0 else (BRASS[5] if r < 1.8 else BRASS[3])
                elif r < 1.0:
                    a[y][x] = BRASS[1]
    return a


def fig_brass():
    idx = base("brass", 3, 1.4)
    for y in R16:
        for x in R16:
            idx[y][x] += (2 if (x + y) % 9 < 2 else 0) + (1 if (x + y) % 9 == 2 else 0)
    for i in R16:
        idx[0][i] += 1; idx[i][0] += 1; idx[15][i] -= 1; idx[i][15] -= 1
    return paint(idx, BRASS)


def fig_polish():
    idx = base("brass", 3, .5)
    for y in R16:
        for x in R16:
            d = x + y
            idx[y][x] += 2 if 9 <= d <= 12 else 1 if d in (7, 8, 13, 14) else 0
    for i in R16:
        idx[0][i] += 1; idx[i][0] += 1; idx[15][i] -= 1; idx[i][15] -= 1
    return paint(idx, BRASS)


def fig_rivet():
    idx = base("brass_plate", 3, 1.2)
    bevel(idx, 1, 5)
    for x in range(1, 15):
        idx[7][x] = 1; idx[8][x] = 5
    for x, y in ((2, 2), (12, 2), (2, 11), (12, 11)):
        rivet(idx, x, y)
    return paint(idx, BRASS)


def fig_teal():
    out = paint(base("teal_plate", 3, 1.2), TEAL)
    for y in R16:
        for x in R16:
            if 1 <= x <= 14 and 1 <= y <= 14 and (x in (1, 14) or y in (1, 14)): out[y][x] = BRASS[5]
            if x == 0 or y == 0: out[y][x] = BRASS[4]
            if x == 15 or y == 15: out[y][x] = BRASS[2]
    return out


def fig_amber():
    return paint([[min(6, max(2, 6.4 - math.hypot(x - 6.5, y - 6.5) * .55)) for x in R16] for y in R16], AMBER)


def plating(colour):
    idx = base("iron_plate", 3, 1.1, 2, 4)
    bevel(idx)
    for x in range(4, 12):
        y = 15 - x
        idx[y][x] = 1
        if y + 1 < 15: idx[y + 1][x] = 5
        if y - 1 > 0: idx[y - 1][x] = min(idx[y - 1][x], 2.5)
    for v in (2, 7, 12):
        rivet(idx, v, 2); rivet(idx, v, 12)
    rivet(idx, 2, 7); rivet(idx, 12, 7)
    return paint([[round(v) for v in row] for row in idx], PLATING[colour])


TILES = {"nameplate": nameplate, "nameplate_edge": nameplate_edge, "bell_brass": bell_brass, "wrought_iron": wrought_iron, "lanyard": lanyard,
         "cable": cable, "rung": rung, "rope_net": rope_net,
         "fig_brass": fig_brass, "fig_polish": fig_polish, "fig_rivet": fig_rivet, "fig_teal": fig_teal, "fig_amber": fig_amber,
         **{"plating_" + c: (lambda c=c: plating(c)) for c in PLATING}}

CUTOUT = {"rope_net"}

if __name__ == "__main__":
    os.makedirs(os.path.dirname(TEXTURES), exist_ok=True)
    for name, draw in TILES.items():
        a = draw()
        assert len(a) == 16 and all(len(row) == 16 for row in a), name
        alphas = {px[3] for row in a for px in row}
        assert alphas <= ({0, 255} if name in CUTOUT else {255}), (name, alphas)
        open(TEXTURES.format(name), "wb").write(png(a))
