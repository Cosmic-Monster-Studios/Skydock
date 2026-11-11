#!/usr/bin/env python3
"""Regenerates the race-gate tiles (16x16 RGBA under textures/block/race/); standard library only.
Run from the repository root: python3 assets-source/blocks/race.py

Ramp-indexed like the engine and gun tiles, light from the top-left, grain borrowed from engine/gunmetal's luminance.
  chequer        the start plinth: 2 px checks, cream and dark gunmetal, each check bevelled (lit top-left texel, dark bottom-right)
  ring_lamp      the hoop's lit glass, GREYSCALE (light greys to white): the faces using it carry tintindex 0 and the renderer
                 multiplies them by the channel colour; three lens cells with a bright core band
  scoreboard     the scoreboard's text face: near-black slate, a faint bevel and grain, kept quiet so the BER's text reads
  copper_coil    copper winding: alternating lit ridges and dark grooves, a few verdigris specks
  copper_plate   plain copper with a bevelled rim and two rivets (end caps, kick plates)
Every texel opaque.
"""
import math, os, random, struct, zlib

ASSETS = "common/src/main/resources/assets/skydock"
ENGINE = ASSETS + "/textures/block/engine/{}.png"
TEXTURES = ASSETS + "/textures/block/race/{}.png"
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


GM = [C(h) for h in ("0b0d0f", "101315", "202529", "31393d", "414d51", "526265")]           # engine/gunmetal_plate + one darker
CREAM = [C(h) for h in ("a8987a", "bfae86", "cbbb8f", "d9cdaf", "e7e0cd")]                   # engine/cream, widened
GREY = [C(h) for h in ("8c8c8c", "a6a6a6", "bdbdbd", "d2d2d2", "e6e6e6", "f4f4f4", "ffffff")]  # tinted by the channel colour
SLATE = [C(h) for h in ("07090b", "0d1114", "141a1e", "1c2429", "263036")]
COPPER = [C(h) for h in ("4a2112", "6e3219", "8f4723", "ad5f35", "c47a4c", "d99a6c", "e8b994")]
VERDI = [C(h) for h in ("2f6b5c", "4f9a82")]


def grain():
    """engine/gunmetal's luminance, standardised (mean 0, deviation 1)."""
    g = [[p[0] * .3 + p[1] * .59 + p[2] * .11 for p in row] for row in read_png(ENGINE.format("gunmetal"))[:16]]
    flat = [v for row in g for v in row]
    m = sum(flat) / 256
    sd = math.sqrt(sum((v - m) ** 2 for v in flat) / 256)
    return [[(v - m) / max(1, sd) for v in row] for row in g]


def chequer():
    n = grain()
    out = []
    for y in R16:
        row = []
        for x in R16:
            light = ((x // 2) + (y // 2)) % 2 == 0
            ramp, base = (CREAM, 2) if light else (GM, 2)
            lx, ly = x % 2, y % 2
            lvl = base + (1 if (lx, ly) == (0, 0) else -1 if (lx, ly) == (1, 1) else 0)
            if n[y][x] > 1.3: lvl += 1
            elif n[y][x] < -1.3: lvl -= 1
            row.append(ramp[max(0, min(len(ramp) - 1, lvl))])
        out.append(row)
    return out


def ring_lamp():
    rnd = random.Random(13)
    out = []
    for y in R16:
        row = []
        for x in R16:
            core = 6 - abs(y - 7.5) * .55            # bright core band across the middle rows
            cx = x % 6 if x < 12 else x - 12           # three lens cells: 0-5, 6-11, 12-15
            if cx == 0: core -= 1.6                     # the dark divider texel of each lens
            if cx == 1 and y < 8: core += .6            # lit left edge of each lens
            core += rnd.gauss(0, .3)
            row.append(GREY[int(max(0, min(6, round(core))))])
        out.append(row)
    for x, y in [(3, 6), (9, 7), (14, 8)]:
        out[y][x] = GREY[6]
    return out


def scoreboard():
    n = grain()
    lvl = [[2 + (1 if n[y][x] > 1.6 else -1 if n[y][x] < -1.6 else 0) for x in R16] for y in R16]
    for i in R16:
        lvl[0][i] = 4; lvl[15][i] = 0; lvl[i][0] = 3; lvl[i][15] = 0
    return [[SLATE[max(0, min(4, v))] for v in row] for row in lvl]


def copper_coil():
    n = grain()
    rnd = random.Random(7)
    out = []
    for y in R16:
        row = []
        for x in R16:
            ridge = y % 2 == 0
            lvl = (4 if ridge else 2) + (1 if ridge and (x + y // 2) % 5 == 0 else 0) + (1 if n[y][x] > 1.4 else -1 if n[y][x] < -1.4 else 0)
            if x == 15 or (not ridge and x % 7 == 3): lvl -= 1
            row.append(COPPER[max(0, min(6, lvl))])
        out.append(row)
    for _ in range(5):
        x, y = rnd.randrange(16), rnd.randrange(1, 16, 2)
        out[y][x] = VERDI[rnd.randrange(2)]
    return out


def copper_plate():
    n = grain()
    lvl = [[3 + (1 if n[y][x] > 1.2 else -1 if n[y][x] < -1.2 else 0) for x in R16] for y in R16]
    for i in range(1, 15):
        lvl[1][i] = 5; lvl[i][1] = 5; lvl[14][i] = 2; lvl[i][14] = 2
    for i in R16:
        lvl[0][i] = 2; lvl[i][0] = 2; lvl[15][i] = 0; lvl[i][15] = 0
    for bx, by in [(3, 7), (11, 7)]:
        lvl[by][bx], lvl[by][bx + 1], lvl[by + 1][bx], lvl[by + 1][bx + 1] = 6, 4, 4, 1
    out = [[COPPER[max(0, min(6, v))] for v in row] for row in lvl]
    out[12][5] = VERDI[0]; out[3][12] = VERDI[1]
    return out


TILES = {"chequer": chequer, "ring_lamp": ring_lamp, "scoreboard": scoreboard, "copper_coil": copper_coil, "copper_plate": copper_plate}

if __name__ == "__main__":
    os.makedirs(os.path.dirname(TEXTURES), exist_ok=True)
    for name, draw in TILES.items():
        a = draw()
        assert len(a) == 16 and all(len(row) == 16 for row in a), name
        assert all(px[3] == 255 for row in a for px in row), name + " is opaque"
        if name == "ring_lamp":
            assert all(px[0] == px[1] == px[2] for row in a for px in row), "ring_lamp is greyscale (it is tinted)"
        open(TEXTURES.format(name), "wb").write(png(a))
