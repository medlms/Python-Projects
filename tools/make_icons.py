"""Generate the app icons, in pure Python.

The mark is the Sun glyph the app already uses in its header - a gold ring
with a dot at the centre - because that is what a reader will be looking for
on a home screen full of other icons. Written with zlib and struct so the
project keeps its no-dependencies promise.
"""

import math
import os
import struct
import zlib

OUT = os.path.join(os.path.dirname(os.path.dirname(os.path.abspath(__file__))),
                   "symbolism", "static")

GROUND = (0x12, 0x10, 0x0E)
GOLD = (0xC9, 0xA2, 0x27)
SAMPLES = 3  # supersampling per axis, for smooth edges


def write_png(path, width, height, rows):
    raw = b"".join(b"\x00" + bytes(v for px in row for v in px) for row in rows)

    def chunk(kind, data):
        head = struct.pack(">I", len(data)) + kind
        return head + data + struct.pack(">I", zlib.crc32(kind + data) & 0xFFFFFFFF)

    png = (b"\x89PNG\r\n\x1a\n"
           + chunk(b"IHDR", struct.pack(">IIBBBBB", width, height, 8, 6, 0, 0, 0))
           + chunk(b"IDAT", zlib.compress(raw, 9))
           + chunk(b"IEND", b""))
    with open(path, "wb") as handle:
        handle.write(png)
    return len(png)


def coverage(size, x, y, inside):
    """Fraction of one pixel covered, by supersampling."""
    hits = 0
    for sy in range(SAMPLES):
        for sx in range(SAMPLES):
            px = x + (sx + 0.5) / SAMPLES
            py = y + (sy + 0.5) / SAMPLES
            if inside(px, py):
                hits += 1
    return hits / float(SAMPLES * SAMPLES)


def build(size, maskable=False):
    """The Sun glyph. `maskable` shrinks the mark into the safe zone Android
    crops to, so the ring is not clipped when the launcher rounds the icon."""
    centre = size / 2.0
    scale = 0.62 if maskable else 0.80
    outer = size * 0.5 * scale
    inner = outer * 0.80
    dot = outer * 0.24
    corner = size * 0.22

    def in_square(px, py):
        # Rounded square, so the icon looks right where the OS does not mask it.
        dx = max(abs(px - centre) - (centre - corner), 0)
        dy = max(abs(py - centre) - (centre - corner), 0)
        return math.hypot(dx, dy) <= corner

    def in_ring(px, py):
        d = math.hypot(px - centre, py - centre)
        return inner <= d <= outer

    def in_dot(px, py):
        return math.hypot(px - centre, py - centre) <= dot

    rows = []
    for y in range(size):
        row = []
        for x in range(size):
            bg = coverage(size, x, y, in_square)
            mark = max(coverage(size, x, y, in_ring), coverage(size, x, y, in_dot))
            alpha = int(round(255 * bg))
            if mark <= 0:
                row.append((GROUND[0], GROUND[1], GROUND[2], alpha))
            else:
                blended = tuple(int(round(GROUND[i] + (GOLD[i] - GROUND[i]) * mark))
                                for i in range(3))
                row.append(blended + (alpha,))
        rows.append(row)
    return rows


def main():
    targets = [
        ("icon-192.png", 192, False),
        ("icon-512.png", 512, False),
        ("icon-maskable-512.png", 512, True),
        ("apple-touch-icon.png", 180, False),
    ]
    for name, size, maskable in targets:
        path = os.path.join(OUT, name)
        written = write_png(path, size, size, build(size, maskable))
        print("  %-24s %4dx%-4d %6.1f kB" % (name, size, size, written / 1024.0))


if __name__ == "__main__":
    main()
