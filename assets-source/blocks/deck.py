#!/usr/bin/env python3
"""Regenerates the deck-fittings tiles (16x16 RGBA under textures/block/deck/); standard library only.
Run from the repository root: python3 assets-source/blocks/deck.py

Ramp-indexed like the engine tiles: light from the top-left, grain borrowed from the engine tiles' luminance. Every tile is opaque.
  nameplate       the plate's recessed field, brushed horizontally, with a shadow row under the top rim and a lit row above the bottom
                  rim (the field box is x 1.75-14.25, y 4.75-11.25, so rows 5 and 10 sit just inside the rim); the name is drawn on it
  nameplate_edge  the rim and backing plate, finer brushing
The plate's bevel and corner screws are model geometry, not paint.
"""
import os, struct, zlib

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


def lum(name):
    """An engine tile's luminance, normalised to 0..1."""
    t = read_png(ENGINE.format(name))[:16]
    l = [[p[0] * .3 + p[1] * .59 + p[2] * .11 for p in row] for row in t]
    mn, mx = min(map(min, l)), max(map(max, l))
    return [[(v - mn) / max(1, mx - mn) for v in row] for row in l]


def base(name, centre, spread):
    """Ramp indices centred on {@code centre}, varied by the engine tile's grain."""
    g = lum(name)
    return [[centre + round((g[y][x] - .5) * spread) for x in R16] for y in R16]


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


TILES = {"nameplate": nameplate, "nameplate_edge": nameplate_edge}

if __name__ == "__main__":
    os.makedirs(os.path.dirname(TEXTURES), exist_ok=True)
    for name, draw in TILES.items():
        a = draw()
        assert len(a) == 16 and all(len(row) == 16 for row in a), name
        assert all(px[3] == 255 for row in a for px in row), name + " is opaque"
        open(TEXTURES.format(name), "wb").write(png(a))
