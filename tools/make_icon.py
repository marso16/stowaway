#!/usr/bin/env python3
"""Generates the Stowaway pixel-art icon (a chest with an arrow stowing into it), no dependencies.

Usage: python3 tools/make_icon.py [output.png] [scale]
Default: src/main/resources/assets/stowaway/icon.png at 32x32 pixels scaled x4 (128x128).
"""
import struct
import sys
import zlib

SIZE = 32

CLEAR = (0, 0, 0, 0)
SHADOW = (0, 0, 0, 80)
OUTLINE = (44, 28, 14, 255)
WOOD_HI = (196, 140, 76, 255)
WOOD = (160, 106, 52, 255)
WOOD_LO = (118, 76, 34, 255)
PLANK = (98, 62, 28, 255)
GOLD_HI = (255, 232, 120, 255)
GOLD = (222, 178, 52, 255)
GOLD_LO = (150, 108, 24, 255)
ARROW_HI = (150, 255, 190, 255)
ARROW = (60, 210, 120, 255)
ARROW_LO = (24, 130, 70, 255)
ARROW_EDGE = (10, 60, 34, 255)


def make():
    px = [[CLEAR] * SIZE for _ in range(SIZE)]

    def rect(x0, y0, x1, y1, c):
        for y in range(y0, y1 + 1):
            for x in range(x0, x1 + 1):
                if 0 <= x < SIZE and 0 <= y < SIZE:
                    px[y][x] = c

    # Chest occupies x 4..27, y 14..29 (lid 14..19, body 20..29)
    rect(5, 15, 28, 30, SHADOW)               # drop shadow
    rect(4, 14, 27, 29, OUTLINE)              # outline
    rect(5, 15, 26, 19, WOOD_HI)              # lid (lit)
    rect(5, 18, 26, 19, WOOD)                 # lid lower edge
    rect(5, 20, 26, 20, OUTLINE)              # lid/body seam
    rect(5, 21, 26, 28, WOOD)                 # body
    rect(5, 26, 26, 28, WOOD_LO)              # body shade
    for y in (23, 26):                        # plank lines
        rect(5, y, 26, y, PLANK)
    rect(5, 15, 5, 28, WOOD_HI)               # left highlight edge
    rect(26, 15, 26, 28, WOOD_LO)             # right shade edge
    # Latch
    rect(14, 18, 17, 23, OUTLINE)
    rect(15, 19, 16, 22, GOLD)
    rect(15, 19, 15, 20, GOLD_HI)
    rect(16, 22, 16, 22, GOLD_LO)

    # Arrow pointing down into the lid: shaft x 13..18, y 1..8; head y 7..13
    rect(12, 0, 19, 8, ARROW_EDGE)
    rect(13, 1, 18, 8, ARROW)
    rect(13, 1, 14, 8, ARROW_HI)
    rect(18, 1, 18, 8, ARROW_LO)
    for i, y in enumerate(range(7, 14)):      # triangular head
        half = 7 - i
        rect(15 - half - 1, y, 16 + half + 1, y, ARROW_EDGE)
        if half > 0:
            rect(15 - half, y, 16 + half, y, ARROW)
            rect(15 - half, y, 15 - half + 1, y, ARROW_HI)
    rect(15, 13, 16, 13, ARROW_EDGE)
    return px


def write_png(path, px, scale):
    raw = bytearray()
    for row in px:
        line = bytearray([0])
        for c in row:
            line += bytes(c) * scale
        raw += bytes(line) * scale
    w = h = SIZE * scale

    def chunk(tag, data):
        return struct.pack(">I", len(data)) + tag + data + struct.pack(">I", zlib.crc32(tag + data) & 0xFFFFFFFF)

    png = b"\x89PNG\r\n\x1a\n" + chunk(b"IHDR", struct.pack(">IIBBBBB", w, h, 8, 6, 0, 0, 0))
    png += chunk(b"IDAT", zlib.compress(bytes(raw), 9)) + chunk(b"IEND", b"")
    with open(path, "wb") as f:
        f.write(png)


if __name__ == "__main__":
    out = sys.argv[1] if len(sys.argv) > 1 else "src/main/resources/assets/stowaway/icon.png"
    scale = int(sys.argv[2]) if len(sys.argv) > 2 else 4
    write_png(out, make(), scale)
    print(f"wrote {out} ({SIZE * scale}x{SIZE * scale})")
