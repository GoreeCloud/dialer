"""Prints the colors of a screenshot on a coarse grid, for a log without pictures.

With --photo it also fails unless the upper half holds a picture, not one flat color.
Standard library only. Reads the 8-bit RGB and RGBA PNG files that Android's screencap writes.
"""
import struct
import sys
import zlib


def read(path):
    data = open(path, "rb").read()
    if data[:8] != b"\x89PNG\r\n\x1a\n":
        raise SystemExit("Not a PNG: " + path)
    at, packed, head = 8, b"", None
    while at < len(data):
        size, kind = struct.unpack(">I4s", data[at:at + 8])
        body = data[at + 8:at + 8 + size]
        if kind == b"IHDR":
            head = struct.unpack(">IIBBBBB", body)
        elif kind == b"IDAT":
            packed += body
        at += size + 12
    width, height, depth, color, _, _, interlace = head
    if depth != 8 or color not in (2, 6) or interlace:
        raise SystemExit("Unsupported PNG")
    step = 3 if color == 2 else 4
    raw, stride, before, rows = zlib.decompress(packed), width * step, bytearray(width * step), []
    for y in range(height):
        start = y * (stride + 1)
        mode, line = raw[start], bytearray(raw[start + 1:start + 1 + stride])
        for i in range(stride):
            left = line[i - step] if i >= step else 0
            up = before[i]
            corner = before[i - step] if i >= step else 0
            if mode == 1:
                line[i] = line[i] + left & 255
            elif mode == 2:
                line[i] = line[i] + up & 255
            elif mode == 3:
                line[i] = line[i] + (left + up >> 1) & 255
            elif mode == 4:
                p = left + up - corner
                a, b, c = abs(p - left), abs(p - up), abs(p - corner)
                line[i] = line[i] + (left if a <= b and a <= c else up if b <= c else corner) & 255
        before = line
        rows.append(line)
    return width, height, step, rows


def grid(path, columns=9, lines=16):
    width, height, step, rows = read(path)
    result = []
    for r in range(lines):
        line = rows[int((r + .5) * height / lines)]
        result.append([tuple(line[int((c + .5) * width / columns) * step:][:3]) for c in range(columns)])
    return result


def main():
    path = sys.argv[1]
    found = grid(path)
    print(path.rsplit("/", 1)[-1])
    for line in found:
        print("  " + " ".join("%02x%02x%02x" % color for color in line))
    if "--photo" in sys.argv[2:]:
        upper = [color for line in found[2:8] for color in line]
        spread = max(max(c[i] for c in upper) - min(c[i] for c in upper) for i in range(3))
        if spread < 90 or len(set(upper)) < 20:
            raise SystemExit("No photo in the upper half of the screen: spread %d, colors %d" % (spread, len(set(upper))))


if __name__ == "__main__":
    main()
