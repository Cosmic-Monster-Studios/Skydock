#!/usr/bin/env python3
"""Regenerates aether_charge.png (16x16): a copper cartridge with a brass base rim and band and an amethyst point,
laid on the diagonal (base bottom-left, point top-right); standard library only.
Run from the repository root: python3 assets-source/items/aether_charge.py"""
import struct, zlib

OUT = "common/src/main/resources/assets/skydock/textures/item/aether_charge.png"
C = {
    "o": (44, 52, 56, 255),      # dark outline
    "k": (110, 58, 40, 255),     # copper shade
    "i": (150, 82, 52, 255),     # copper
    "h": (204, 124, 82, 255),    # copper light
    "e": (232, 170, 120, 255),   # copper highlight
    "l": (141, 102, 56, 255),    # brass shade
    "j": (174, 133, 71, 255),    # brass
    "f": (203, 178, 137, 255),   # brass light
    "g": (236, 220, 180, 255),   # brass highlight
    "c": (75, 19, 129, 255),     # amethyst shade
    "d": (128, 38, 215, 255),    # amethyst
    "b": (165, 84, 222, 255),    # amethyst light
    "a": (221, 175, 237, 255),   # amethyst glint
}
ART = [
    "................",
    "................",
    "............o...",
    "..........ooao..",
    "........ooaao...",
    ".......oabaco...",
    ".....ooabado....",
    "....oeefddco....",
    "...ogehijco.....",
    ".ooeefiiio......",
    "oggehijiko......",
    "ogffiiilo.......",
    ".ofjjiko........",
    "..ojjlo.........",
    "...ollo.........",
    "....oo..........",
]

def chunk(tag, data):
    body = tag + data
    return struct.pack(">I", len(data)) + body + struct.pack(">I", zlib.crc32(body) & 0xFFFFFFFF)

def filtered(row, prev):
    """Each row takes the PNG filter whose bytes sum smallest as signed values, tried in Pillow's order (none, up, sub, Paeth;
    no average), so the file matches the approved draft byte for byte."""
    best = None
    for kind in (0, 2, 1, 4):
        out = bytearray([kind])
        for x, value in enumerate(row):
            a = row[x - 4] if x >= 4 else 0
            b = prev[x]
            c = prev[x - 4] if x >= 4 else 0
            if kind == 1: value -= a
            elif kind == 2: value -= b
            elif kind == 4:
                p = a + b - c
                pa, pb, pc = abs(p - a), abs(p - b), abs(p - c)
                value -= a if pa <= pb and pa <= pc else b if pb <= pc else c
            out.append(value & 0xFF)
        score = sum(v if v < 128 else 256 - v for v in out[1:])
        if best is None or score < best[0]:
            best = (score, out)
    return bytes(best[1])

def png(rows):
    pixels = [b"".join(bytes(C[c]) if c in C else b"\x00\x00\x00\x00" for c in row) for row in rows]
    raw, prev = b"", bytes(len(pixels[0]))
    for row in pixels:
        raw += filtered(row, prev)
        prev = row
    deflate = zlib.compressobj(6, zlib.DEFLATED, 15, 9, zlib.Z_FILTERED)
    return (b"\x89PNG\r\n\x1a\n" + chunk(b"IHDR", struct.pack(">IIBBBBB", 16, 16, 8, 6, 0, 0, 0))
            + chunk(b"IDAT", deflate.compress(raw) + deflate.flush()) + chunk(b"IEND", b""))

if __name__ == "__main__":
    assert len(ART) == 16 and all(len(r) == 16 for r in ART)
    import os
    os.makedirs(os.path.dirname(OUT), exist_ok=True)
    open(OUT, "wb").write(png(ART))
