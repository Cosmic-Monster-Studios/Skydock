#!/usr/bin/env python3
"""Regenerates the sky-harbour tiles (16x16 RGBA under textures/block/harbour/); standard library only.
Run from the repository root: python3 assets-source/blocks/harbour.py

Ramp-indexed like the engine, gun and race tiles, light from the top-left, grain borrowed from engine/gunmetal's luminance.
  enamel         white enamel plate: cool white, bevelled rim, a brass pin in each corner (the harbour's body colour)
  enamel_trim    white enamel band with a teal pinstripe near each edge and brass lips (skirts, collars, girdles)
  enamel_sign    the harbour roundel: a teal disc with a white anchor on white enamel, brass rim (master sides, pump crown)
  bunting        teal pennant cloth: a cream stitched hem along the top, a fold shadow down the middle (the stepped pennants)
  violet_lamp    the beacon lens: violet Fresnel glass in horizontal prism bands, a bright core band, a dark mullion
  balloon_quilt  harbour balloon skin: cream-white puffs quilted on an 8 px diamond with brass seams and buttons (tiles seamlessly)
  chart_board    the harbour master's board: dark teal slate ruled in a faint grid, amber routes and a violet harbour mark
  hose           black rubber fuel hose: ribbed rows, a lit left flank
  girder         teal-painted iron lattice atlas at model scale: a 4 px ladder truss upright (legs) and lying (beam), an X panel
Every texel opaque: the bunting is built from stepped boxes, not cut-out texels, so no ShipRenderLayers row is needed.
"""
import math, os, random, struct, zlib

ASSETS = "common/src/main/resources/assets/skydock"
ENGINE = ASSETS + "/textures/block/engine/{}.png"
TEXTURES = ASSETS + "/textures/block/harbour/{}.png"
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


def C(h):
    return (int(h[0:2], 16), int(h[2:4], 16), int(h[4:6], 16), 255)


def ramp(*hs):
    return [C(h) for h in hs]


ENAMEL = ramp("7f8b91", "a3aeb2", "c3cbcc", "dbe1df", "ecefea", "f8f9f4")
BRASS = ramp("4b2e1b", "8d6638", "ae8547", "be9c66", "cbb289", "d9c8ab")          # engine/brass_plate
TEAL = ramp("0e2224", "15403f", "1d5d58", "2a7a72", "3d958a", "62b5a7")           # engine/teal_plate, widened
CREAM = ramp("a8987a", "bfae86", "cbbb8f", "d9cdaf", "e7e0cd")                    # engine/cream
VIOLET = ramp("26103f", "43207a", "6630b0", "8a4cdc", "ab78f0", "cfb0ff", "f1e6ff")
QUILT = ramp("8d826c", "aa9f87", "c4baa2", "d9d1bc", "e9e3d3", "f6f2e8")
SLATE = ramp("0e2426", "16363a", "1f4a4c", "2b5d5d", "3a7470")
AMBER = ramp("8a4f12", "c27a1e", "e8a83a", "f7d27a")
RUBBER = ramp("0b0b0d", "151619", "202227", "2e3136", "40444a", "565b62")
GM = ramp("0b0d0f", "101315", "202529", "31393d", "414d51", "526265")            # engine/gunmetal_plate + one darker
LATTICE = ramp("091112", "112b2a", "1b5450", "277269", "388d82", "5aaf9f")         # teal-painted iron


def grain():
    """engine/gunmetal's luminance, standardised (mean 0, deviation 1)."""
    g = [[p[0] * .3 + p[1] * .59 + p[2] * .11 for p in row] for row in read_png(ENGINE.format("gunmetal"))[:16]]
    flat = [v for row in g for v in row]
    m = sum(flat) / 256
    sd = math.sqrt(sum((v - m) ** 2 for v in flat) / 256)
    return [[(v - m) / max(1, sd) for v in row] for row in g]


def clamp(v, n):
    return max(0, min(n - 1, v))


def bevel(lvl, hi, mid_hi, mid_lo, lo):
    """Outer rim: top and left rows hi, the row inside them mid_hi; bottom and right rows lo, inside them mid_lo."""
    for i in R16:
        lvl[0][i] = hi; lvl[i][0] = hi; lvl[15][i] = lo; lvl[i][15] = lo
    for i in range(1, 15):
        lvl[1][i] = max(lvl[1][i], mid_hi); lvl[i][1] = max(lvl[i][1], mid_hi); lvl[14][i] = min(lvl[14][i], mid_lo); lvl[i][14] = min(lvl[i][14], mid_lo)


def pin(out, x, y):
    """A 2x2 brass pin head, lit top-left."""
    out[y][x], out[y][x + 1], out[y + 1][x], out[y + 1][x + 1] = BRASS[5], BRASS[3], BRASS[3], BRASS[1]


def enamel():
    n = grain()
    lvl = [[3 + (1 if n[y][x] > 1.5 else -1 if n[y][x] < -1.7 else 0) for x in R16] for y in R16]
    for y in R16:
        for x in R16:
            if 3 <= x <= 12 and 3 <= y <= 12 and (x + y) % 11 == 0: lvl[y][x] = 4    # a faint gloss streak
    bevel(lvl, 5, 4, 2, 1)
    out = [[ENAMEL[clamp(v, 6)] for v in row] for row in lvl]
    for x, y in [(2, 2), (12, 2), (2, 12), (12, 12)]:
        pin(out, x, y)
    out[9][6] = GM[3]; out[9][7] = ENAMEL[1]                                          # one small chip
    return out


def enamel_trim():
    n = grain()
    out = []
    for y in R16:
        row = []
        for x in R16:
            if y in (0, 15):
                row.append(BRASS[4 if y == 0 else 1] if x % 4 else BRASS[2])
            elif y in (3, 12):
                row.append(TEAL[3 if y == 3 else 2])
            elif y in (4, 13):
                row.append(TEAL[1])
            else:
                lvl = 3 + (1 if y == 1 else 0) + (-1 if y in (11, 14) else 0) + (1 if n[y][x] > 1.6 else -1 if n[y][x] < -1.8 else 0)
                row.append(ENAMEL[clamp(lvl, 6)])
        out.append(row)
    return out


ANCHOR = [
    "................",
    "................",
    "................",
    ".......##.......",
    "......#..#......",
    ".......##.......",
    ".....######.....",
    ".......##.......",
    ".......##.......",
    ".......##.......",
    "....#..##..#....",
    "....##.##.##....",
    ".....######.....",
    "......####......",
    "................",
    "................",
]


def enamel_sign():
    n = grain()
    out = []
    for y in R16:
        row = []
        for x in R16:
            d = math.hypot(x - 7.5, y - 7.5)
            if x in (0, 15) or y in (0, 15):
                row.append(BRASS[4] if x == 0 or y == 0 else BRASS[1])
            elif d <= 6.2:
                lvl = 3 if (x + y) < 15 else 2
                if d > 5.4: lvl = 1                                                        # the disc's dark rim
                if ANCHOR[y][x] == "#": row.append(ENAMEL[5 if (x + y) < 16 else 4])
                else: row.append(TEAL[lvl + (1 if n[y][x] > 1.6 else 0)])
            else:
                lvl = 3 + (1 if x == 1 or y == 1 else 0) + (-1 if x == 14 or y == 14 else 0) + (1 if n[y][x] > 1.6 else 0)
                row.append(ENAMEL[clamp(lvl, 6)])
        out.append(row)
    return out


def bunting():
    n = grain()
    out = []
    for y in R16:
        row = []
        for x in R16:
            if y == 0: row.append(CREAM[4] if x % 2 == 0 else CREAM[2])                    # the stitched hem
            elif y == 1: row.append(TEAL[1])
            else:
                lvl = 3 + (1 if x < 3 else 0) - (1 if 7 <= x <= 8 else 0) - (1 if x >= 14 else 0)
                lvl += 1 if (x + 2 * y) % 9 == 0 and x < 7 else 0                            # weave glints
                lvl += 1 if n[y][x] > 1.6 else -1 if n[y][x] < -1.6 else 0
                row.append(TEAL[clamp(lvl, 6)])
        out.append(row)
    return out


def violet_lamp():
    rnd = random.Random(15)
    out = []
    for y in R16:
        row = []
        for x in R16:
            band = y % 4                                                                    # four prism bands
            lvl = 2 + (1 if band == 1 else 2 if band == 2 else 0) - (1 if band == 0 else 0)
            lvl += 1 if 5 <= y <= 10 else -1 if y in (0, 15) else 0                          # the bright core
            if x in (0, 15): lvl -= 2                                                       # brass-shadowed mullions
            elif x in (1, 14): lvl -= 1
            elif 6 <= x <= 9 and band == 2: lvl += 1
            lvl += round(rnd.gauss(0, .25))
            row.append(VIOLET[clamp(lvl, 7)])
        out.append(row)
    for x, y in [(4, 6), (11, 9), (7, 2)]:
        out[y][x] = VIOLET[6]
    return out


def balloon_quilt():
    n = grain()
    out = [[None] * 16 for _ in R16]
    for y in R16:
        for x in R16:
            a, b = (x + y) % 8, (x - y) % 8
            if a == 0 and b == 0:
                out[y][x] = BRASS[5]                                                         # a button
            elif a == 0 or b == 0:
                out[y][x] = BRASS[3] if (x + y) % 16 < 8 else BRASS[2]                       # seams
            else:
                da, db = min(a, 8 - a), min(b, 8 - b)                                        # 1..4 from each seam
                puff = min(da, db)
                lvl = 1 + puff + (1 if a < 4 and b > 4 else 0) - (1 if a > 4 and b < 4 else 0)  # lit towards top-left
                lvl += 1 if n[y][x] > 1.8 else 0
                out[y][x] = QUILT[clamp(lvl, 6)]
    for y in R16:                                                                            # buttons get a dark underside
        for x in R16:
            if (x + y) % 8 == 0 and (x - y) % 8 == 0:
                out[(y + 1) % 16][x] = BRASS[1]
    return out


def chart_board():
    n = grain()
    lvl = [[1 + (1 if n[y][x] > 1.5 else 0) for x in R16] for y in R16]
    for i in R16:
        for k in (4, 8, 12):
            lvl[k][i] = max(lvl[k][i], 2); lvl[i][k] = max(lvl[i][k], 2)
    for i in R16:
        lvl[0][i] = 4; lvl[i][0] = 3; lvl[15][i] = 0; lvl[i][15] = 0
    out = [[SLATE[clamp(v, 5)] for v in row] for row in lvl]
    for x, y in [(3, 11), (5, 10), (7, 9), (9, 7), (11, 6)]:                               # a dashed route
        out[y][x] = AMBER[1]
    for x, y in [(4, 4), (6, 5), (12, 11)]:
        out[y][x] = AMBER[2]
    out[11][2] = AMBER[3]
    for dx, dy in [(0, -1), (-1, 0), (1, 0), (0, 1)]:                                         # the violet harbour mark
        out[5 + dy][12 + dx] = VIOLET[4]
    out[5][12] = VIOLET[6]
    return out


def hose():
    n = grain()
    out = []
    for y in R16:
        row = []
        for x in R16:
            lvl = (3 if y % 3 == 0 else 2 if y % 3 == 1 else 1) + (2 if x < 3 else 1 if x < 6 else 0) - (1 if x > 12 else 0)
            lvl += 1 if n[y][x] > 1.7 else 0
            row.append(RUBBER[clamp(lvl, 6)])
        out.append(row)
    return out


def girder():
    """An atlas of one riveted iron lattice at the model's own scale (one texel per model pixel):
    cols 0-3 x rows 0-11 a vertical strip (the gantry legs, 4 px wide), rows 12-15 a horizontal strip (the beam, 4 px tall),
    cols 4-15 x rows 0-11 an X-braced panel. Rails lit top-left, struts every 3 texels over deep shadow."""
    n = grain()
    lvl = [[0] * 16 for _ in R16]

    def lattice(i, j, along):
        """i across the strip (0..3), j along it: two rails, a strut every 3 texels, open shadow between (a riveted ladder truss)."""
        if i == 0: return 5
        if i == 3: return 3
        if j % 3 == 0: return 4 if i == 1 else 3
        return 1 if (i == 1 and j % 3 == 1) else 0
    for y in R16:
        for x in R16:
            if y >= 12: v = lattice(y - 12, x, True)
            elif x < 4: v = lattice(x, y, False)
            else:
                px, py = x - 4, y                                 # 12 x 12 panel
                frame = px < 1 or px > 10 or py < 1 or py > 10
                brace = abs(px - py) <= 0 or abs(px + py - 11) <= 0
                v = (4 if px < 1 or py < 1 else 2) if frame else 3 if brace else 2 if abs(px - py) == 1 or abs(px + py - 11) == 1 else 0
            if v and y < 12 and x >= 4: v += 1 if n[y][x] > 1.6 else -1 if n[y][x] < -1.6 else 0
            lvl[y][x] = v
    out = [[LATTICE[clamp(v, 6)] for v in row] for row in lvl]
    for y in (0, 3, 6, 9):                                        # rivets where the struts meet the rails
        out[y][0] = ENAMEL[2]
    for x in (0, 3, 6, 9, 12, 15):
        out[12][x] = ENAMEL[2]
    for x, y in [(5, 1), (14, 1), (5, 10), (14, 10), (9, 5)]:
        out[y][x] = ENAMEL[2]
    return out


TILES = {"enamel": enamel, "enamel_trim": enamel_trim, "enamel_sign": enamel_sign, "bunting": bunting, "violet_lamp": violet_lamp,
         "balloon_quilt": balloon_quilt, "chart_board": chart_board, "hose": hose, "girder": girder}

if __name__ == "__main__":
    os.makedirs(os.path.dirname(TEXTURES), exist_ok=True)
    for name, draw in TILES.items():
        a = draw()
        assert len(a) == 16 and all(len(row) == 16 for row in a), name
        assert all(px[3] == 255 for row in a for px in row), name + " is opaque"
        open(TEXTURES.format(name), "wb").write(png(a))
