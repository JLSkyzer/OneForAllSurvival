"""Dessine la planche des symboles de la machine à sous (lot C6 du casino) : sept cases carrées de 32 pixels, l'une sous l'autre.

Ordre des cases = ordre de `SlotSymbol` : cerise, citron, cloche, BAR, sept, diamant, prune (le symbole vide).
Tout est dessiné par le code (formes calculées, trois lettres de 3 x 5 pixels pour BAR) : aucune police de système.
Usage : python tools/casino/symboles.py <fichier.png>
"""
import sys
from PIL import Image, ImageDraw

CELL = 32
SS = 8  # sur-échantillonnage pour des bords doux
PAPER = (250, 244, 226, 255)
EDGE = (92, 64, 30, 255)
RED = (205, 32, 44, 255)
DARK_RED = (120, 14, 24, 255)
GREEN = (52, 140, 60, 255)
YELLOW = (244, 214, 52, 255)
GOLD = (232, 176, 40, 255)
GOLD_DARK = (150, 100, 14, 255)
CYAN = (70, 200, 235, 255)
CYAN_DARK = (24, 110, 160, 255)
PURPLE = (112, 52, 150, 255)
PURPLE_DARK = (66, 24, 92, 255)
BLACK = (24, 24, 30, 255)
WHITE = (246, 246, 246, 255)

GLYPHS = {
    "B": ["110", "101", "110", "101", "110"],
    "A": ["010", "101", "111", "101", "101"],
    "R": ["110", "101", "110", "101", "101"],
}


def new_cell():
    n = CELL * SS
    img = Image.new("RGBA", (n, n), PAPER)
    d = ImageDraw.Draw(img)
    d.rectangle([0, 0, n - 1, n - 1], outline=EDGE, width=SS)
    return img, d


def p(x, y):
    return (x * CELL * SS, y * CELL * SS)


def box(x0, y0, x1, y1):
    return [p(x0, y0), p(x1, y1)]


def cherry():
    img, d = new_cell()
    d.line([p(0.36, 0.66), p(0.56, 0.2)], fill=GREEN, width=2 * SS)
    d.line([p(0.66, 0.68), p(0.56, 0.2)], fill=GREEN, width=2 * SS)
    d.ellipse(box(0.62, 0.2, 0.9, 0.34), fill=GREEN)
    for cx, cy in ((0.34, 0.7), (0.68, 0.72)):
        d.ellipse(box(cx - 0.18, cy - 0.18, cx + 0.18, cy + 0.18), fill=RED, outline=DARK_RED, width=SS)
        d.ellipse(box(cx - 0.1, cy - 0.12, cx - 0.03, cy - 0.05), fill=WHITE)
    return img


def lemon():
    img, d = new_cell()
    d.polygon([p(0.08, 0.5), p(0.24, 0.4), p(0.24, 0.6)], fill=YELLOW, outline=GOLD_DARK)
    d.polygon([p(0.92, 0.5), p(0.76, 0.4), p(0.76, 0.6)], fill=YELLOW, outline=GOLD_DARK)
    d.ellipse(box(0.16, 0.26, 0.84, 0.74), fill=YELLOW, outline=GOLD_DARK, width=SS)
    d.ellipse(box(0.3, 0.34, 0.5, 0.44), fill=(255, 245, 160, 255))
    return img


def bell():
    img, d = new_cell()
    d.pieslice(box(0.24, 0.16, 0.76, 0.68), 180, 360, fill=GOLD, outline=GOLD_DARK, width=SS)
    d.polygon([p(0.24, 0.42), p(0.76, 0.42), p(0.86, 0.72), p(0.14, 0.72)], fill=GOLD, outline=GOLD_DARK)
    d.rectangle(box(0.14, 0.7, 0.86, 0.76), fill=GOLD_DARK)
    d.ellipse(box(0.42, 0.74, 0.58, 0.9), fill=GOLD_DARK)
    d.ellipse(box(0.46, 0.08, 0.54, 0.18), fill=GOLD_DARK)
    d.line([p(0.34, 0.32), p(0.34, 0.56)], fill=(255, 238, 170, 255), width=SS)
    return img


def bar():
    img, d = new_cell()
    d.rectangle(box(0.08, 0.3, 0.92, 0.7), fill=BLACK, outline=GOLD, width=2 * SS)
    # trois lettres de 3 x 5 pixels (cases de 1/32 de la case, soit 3 pixels de lettre de large pour 1 de la case)
    unit = 0.032
    letter_w = 3 * unit
    gap = unit * 1.5
    total = 3 * letter_w + 2 * gap
    x = 0.5 - total / 2
    for ch in "BAR":
        for row, line in enumerate(GLYPHS[ch]):
            for col, bit in enumerate(line):
                if bit == "1":
                    d.rectangle(box(x + col * unit, 0.4 + row * unit * 1.2, x + (col + 1) * unit, 0.4 + (row + 1) * unit * 1.2),
                                fill=WHITE)
        x += letter_w + gap
    return img


def seven():
    img, d = new_cell()
    pts = [p(0.22, 0.18), p(0.78, 0.18), p(0.78, 0.32), p(0.48, 0.86), p(0.3, 0.86), p(0.58, 0.34), p(0.22, 0.34)]
    d.polygon(pts, fill=RED, outline=DARK_RED, width=SS)
    d.line([p(0.26, 0.22), p(0.74, 0.22)], fill=(255, 150, 150, 255), width=SS)
    return img


def diamond():
    img, d = new_cell()
    top, left, right, bottom = p(0.5, 0.12), p(0.14, 0.42), p(0.86, 0.42), p(0.5, 0.9)
    d.polygon([top, right, bottom, left], fill=CYAN, outline=CYAN_DARK, width=SS)
    d.line([left, right], fill=CYAN_DARK, width=SS)
    d.line([p(0.5, 0.42), top], fill=CYAN_DARK, width=SS)
    d.line([p(0.5, 0.42), bottom], fill=CYAN_DARK, width=SS)
    d.polygon([p(0.3, 0.42), p(0.42, 0.42), p(0.5, 0.18)], fill=(190, 240, 255, 255))
    return img


def plum():
    img, d = new_cell()
    d.ellipse(box(0.22, 0.28, 0.78, 0.84), fill=PURPLE, outline=PURPLE_DARK, width=SS)
    d.line([p(0.5, 0.3), p(0.5, 0.14)], fill=GREEN, width=2 * SS)
    d.ellipse(box(0.5, 0.1, 0.74, 0.22), fill=GREEN)
    d.ellipse(box(0.32, 0.4, 0.42, 0.5), fill=(190, 150, 220, 255))
    return img


def main(path):
    cells = [cherry(), lemon(), bell(), bar(), seven(), diamond(), plum()]
    atlas = Image.new("RGBA", (CELL, CELL * len(cells)), (0, 0, 0, 0))
    for i, cell in enumerate(cells):
        atlas.paste(cell.resize((CELL, CELL), Image.LANCZOS), (0, i * CELL))
    atlas.save(path)


if __name__ == "__main__":
    main(sys.argv[1])
