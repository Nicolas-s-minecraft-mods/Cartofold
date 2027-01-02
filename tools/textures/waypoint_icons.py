#!/usr/bin/env python3
"""Generate the icons of the waypoints of Cartofold.

Output:
- src/main/resources/assets/cartofold/textures/waypoint/<icon>.png

    python3 tools/textures/waypoint_icons.py

An icon is 16 x 16 pixels: a drawing of 12 x 12 grey pixels with a black outline. The map multiplies the pixels by the
color of the waypoint, so the color tints the grey pixels and the outline stays black. The other pixels stay
transparent.

In a drawing, `#` is the body, `x` is a dark detail and `.` is transparent. The script adds the light at the top and at
the left of the body, and the shadow at the bottom and at the right.

Requires Pillow.
"""
import os
import random

from PIL import Image

OUT = os.path.join(os.path.dirname(__file__), "..", "..", "src", "main", "resources", "assets", "cartofold",
                   "textures", "waypoint")

SIZE = 16
DRAWING = 12
MARGIN = (SIZE - DRAWING) // 2
OUTLINE = 20
DETAIL = 56
TOP = 255
LEFT = 240
BODY = 224
GRAIN = 208
RIGHT = 186
BOTTOM = 154

ICONS = {
    "creeper": """
############
############
############
##xxx##xxx##
##xxx##xxx##
##xxx##xxx##
#####xx#####
####xxxx####
###xxxxxx###
###xxxxxx###
###xx##xx###
############
""",
    "skull": """
..########..
.##########.
############
############
#xxx####xxx#
#xxx####xxx#
#xxx####xxx#
#####xx#####
.####xx####.
..########..
..#x#xx#x#..
..#x#xx#x#..
""",
    "house": """
.....##.....
....####....
...######...
..########..
.##########.
############
.##########.
.##xx######.
.##xx##xxx#.
.######xxx#.
.######xxx#.
.######xxx#.
""",
    "bed": """
............
............
##..........
##..........
##xxx.......
##xxx#######
##xxx#######
############
xxxxxxxxxxxx
############
##........##
##........##
""",
    "chest": """
............
.##########.
############
############
############
xxxxx##xxxxx
#####xx#####
#####xx#####
############
############
.##########.
............
""",
    "pickaxe": """
...#####....
..#######...
......####..
.......####.
......######
.....xx.####
....xx...###
...xx....###
..xx.....###
.xx.......#.
xx..........
x...........
""",
    "sword": """
.........###
........####
.......####.
......####..
.....####...
.#..####....
.##x###.....
..xx##......
..xxx#......
.xx.xx#.....
xx..........
x...........
""",
    "axe": """
....##......
...####.....
..######xx..
.#######xx..
.######xx...
..####xx....
...##xx.....
....xx......
...xx.......
..xx........
.xx.........
xx..........
""",
    "wheat": """
.....##.....
....####....
.##.####.##.
.###.##.###.
..##.xx.##..
.##.#xx#.##.
.###.xx.###.
..##.xx.##..
....#xx#....
.....xx.....
.....xx.....
.....xx.....
""",
    "tree": """
....####....
..########..
.####x#####.
.##########.
#######x####
###x########
############
.####xx####.
..##.xx.##..
.....xx.....
.....xx.....
....xxxx....
""",
    "portal": """
.##########.
.##########.
.##xxxxxx##.
.##xx#xxx##.
.##xxx#xx##.
.##x#xxxx##.
.##xx#xxx##.
.##xxxx#x##.
.##xx##xx##.
.##xxxxxx##.
.##########.
.##########.
""",
    "tower": """
##..####..##
##..####..##
############
.##########.
..########..
..###xx###..
..###xx###..
..########..
..########..
..###xx###..
..##xxxx##..
.###xxxx###.
""",
    "anchor": """
....####....
....#xx#....
....####....
.....##.....
..########..
.....##.....
.....##.....
#....##....#
##...##...##
.##..##..##.
..########..
....####....
""",
    "boat": """
.....x......
.....x##....
.....x####..
.....x#####.
.....x####..
.....x##....
.....x......
############
############
.#x##x##x##.
..########..
............
""",
    "mountain": """
............
.....##.....
....#xx#....
....xx#xx...
...##x###...
...######.#.
..########x#
..#########x
.##########.
############
############
............
""",
    "cave": """
............
...######...
..########..
.####xx####.
.###xxxx###.
####xxxx####
###xxxxxx###
###xxxxxx###
###xxxxxx###
###xxxxxx###
###xxxxxx###
............
""",
    "gem": """
............
..########..
.#x##xx##x#.
##x#x##x#x##
############
xxxxxxxxxxxx
.##x####x##.
..##x##x##..
...##xx##...
....####....
.....##.....
............
""",
    "fire": """
.....#......
.....##.....
....###.....
..#.####.#..
..##########
.###########
.####x######
.###xx#x###.
.###xxxx###.
.###xxxx###.
..##xxxx##..
...##xx##...
""",
    "potion": """
....xxxx....
....xxxx....
.....##.....
.....##.....
....#..#....
...#....#...
..#xxxxxx#..
.##########.
.#######x##.
.######xx##.
..########..
...######...
""",
    "book": """
............
.####..####.
######x#####
#xx##x##xx#.
#####x######
#xxx#x#xxx##
#####x######
#xx##x##xx##
#####x######
######x#####
.####xx####.
............
""",
    "star": """
.....##.....
.....##.....
....####....
....####....
############
.##########.
..########..
..########..
..########..
.####..####.
.##......##.
.#........#.
""",
    "heart": """
............
..###..###..
.####xx####.
############
############
############
############
.##########.
..########..
...######...
....####....
.....##.....
""",
    "flag": """
.x..........
.x####......
.x########..
.x##########
.x##########
.x##########
.x....#####.
.x..........
.x..........
.x..........
.x..........
xxx.........
""",
    "crown": """
............
.....##.....
#...####...#
##..####..##
###.####.###
############
############
##x##xx##x##
############
xxxxxxxxxxxx
############
............
""",
    "eye": """
............
............
...######...
.##########.
###.xxxx.###
##.xx##xx.##
##.xx##xx.##
###.xxxx.###
.##########.
...######...
............
............
""",
    "fish": """
............
....####....
...######..#
.########.##
##x#########
###########.
###########.
####x#######
.##x#####.##
...######..#
....###.....
............
""",
    "bell": """
.....##.....
....####....
...######...
..########..
..########..
..########..
..########..
.##########.
############
xxxxxxxxxxxx
.....##.....
.....##.....
""",
    "cross": """
##........##
###......###
.###....###.
..###..###..
...######...
....####....
....####....
...######...
..###..###..
.###....###.
###......###
##........##
""",
    "exclamation": """
....####....
....####....
....####....
....####....
....####....
....####....
.....##.....
............
....####....
....####....
....####....
............
""",
    "question": """
..########..
.##########.
.###....###.
.###....###.
.......####.
......####..
.....###....
.....###....
............
.....###....
.....###....
............
""",
    "anvil": """
............
############
############
.#########..
...#####....
....###.....
....###.....
...#####....
.#########..
.#########..
............
............
""",
    "pig": """
............
############
############
############
#x########x#
#x########x#
###xxxxxx###
###x#xx#x###
###xxxxxx###
############
############
............
""",
}


def shade(pixel, x, y, grain):
    """The grey of a pixel of the body, from its free sides."""
    if pixel(x, y - 1) != "#":
        return TOP
    if pixel(x, y + 1) != "#":
        return BOTTOM
    if pixel(x - 1, y) != "#":
        return LEFT
    if pixel(x + 1, y) != "#":
        return RIGHT
    return GRAIN if grain.random() < 0.18 else BODY


def draw(name, drawing):
    rows = drawing.split()
    if len(rows) != DRAWING or any(len(row) != DRAWING for row in rows):
        raise ValueError(f"The drawing of {name} is not {DRAWING} x {DRAWING}")

    def pixel(x, y):
        return rows[y][x] if 0 <= x < DRAWING and 0 <= y < DRAWING else "."

    # The name is the seed: the script always gives the same image.
    grain = random.Random(name)
    image = Image.new("RGBA", (SIZE, SIZE), (0, 0, 0, 0))
    for y in range(-1, DRAWING + 1):
        for x in range(-1, DRAWING + 1):
            value = pixel(x, y)
            if value == "#":
                grey = shade(pixel, x, y, grain)
            elif value == "x":
                grey = DETAIL
            elif any(pixel(x + dx, y + dy) != "." for dx, dy in ((1, 0), (-1, 0), (0, 1), (0, -1))):
                grey = OUTLINE
            else:
                continue
            image.putpixel((x + MARGIN, y + MARGIN), (grey, grey, grey, 255))
    return image


def main():
    os.makedirs(OUT, exist_ok=True)
    for name, drawing in ICONS.items():
        draw(name, drawing).save(os.path.join(OUT, name + ".png"))
    print("Wrote", len(ICONS), "icons in", os.path.relpath(OUT))


if __name__ == "__main__":
    main()
