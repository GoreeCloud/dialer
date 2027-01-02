"""Finds the buttons of a running call in a picture of the open notifications.

The time in that notification moves every second, and Android's own screen reader for tests waits for a screen that
stands still. So the picture is read instead: End is the only red pill, and Mute and Speaker stand before it in the same row.

Prints "x y state" for the middle of Mute. state is "on" when Mute is white. Fails when the three are not there.
"""
import importlib.util
import os
import sys

spec = importlib.util.spec_from_file_location("colors", os.path.join(os.path.dirname(os.path.abspath(__file__)), "picture-colors.py"))
colors = importlib.util.module_from_spec(spec)
spec.loader.exec_module(colors)
RED = (0xC6, 0x2D, 0x24)


def near(a, b, by=10):
    return all(abs(x - y) <= by for x, y in zip(a, b))


def find(width, height, pixel):
    """The longest red run in the upper two thirds is the widest part of End. [pixel] gives the color at x, y."""
    best = (0, 0, 0)
    for y in range(0, height * 2 // 3, 4):
        x = 0
        while x < width:
            if near(pixel(x, y), RED):
                start = x
                while x < width and near(pixel(x, y), RED):
                    x += 1
                best = max(best, (x - start, start, y))
            x += 1
    long, left, y = best
    if long < width * .12:
        raise SystemExit("No End button in the picture")
    column = left + long // 8
    top = bottom = y
    while top > 0 and near(pixel(column, top - 1), RED):
        top -= 1
    while bottom < height - 1 and near(pixel(column, bottom + 1), RED):
        bottom += 1
    # The full width of the pill, across its words.
    edge = top + 3
    middle = (top + bottom) // 2
    right = left
    while right < width - 1 and (near(pixel(right + 1, edge), RED) or right < left + long):
        right += 1
    start = left
    while start > 0 and near(pixel(start - 1, middle), RED):
        start -= 1
    end = width - 1
    while end > start and not near(pixel(end, middle), RED):
        end -= 1
    wide = end - start + 1
    gap = round(6 * (bottom - top + 1) / 44)
    return start + wide // 2 - 2 * (wide + gap), middle, wide, bottom - top + 1


def main(path):
    width, height, step, rows = colors.read(path)

    def pixel(x, y):
        return tuple(rows[y][x * step:x * step + 3])

    x, y, wide, high = find(width, height, pixel)
    if x - wide // 2 < 0 or wide > width * .4:
        raise SystemExit("Mute and Speaker are not beside End")
    # Near the left end of the pill there are no words.
    back = pixel(x - wide * 3 // 8, y)
    around = pixel(x - wide // 2 - 6, y)
    if near(back, around, 6):
        raise SystemExit("No Mute button beside End")
    print(x, y, "on" if min(back) > 225 else "off")


if __name__ == "__main__":
    main(sys.argv[1])
