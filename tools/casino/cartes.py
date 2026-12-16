"""Dessine la planche des cartes du blackjack (lot C4 du casino) : 13 rangs x 4 couleurs et le dos.

Chaque case fait 24 x 34 pixels ; rangée 0 = pique, 1 = coeur, 2 = carreau, 3 = trèfle ; rangée 4, case 0 = le dos.
Les formes des couleurs sont calculées (équations), les rangs sont des glyphes de 3 x 5 pixels dessinés ici :
aucune police de système n'est utilisée.
Usage : python tools/casino/cartes.py <fichier.png>
"""
import sys
from PIL import Image

CW, CH = 24, 34
RANKS = ["A", "2", "3", "4", "5", "6", "7", "8", "9", "10", "J", "Q", "K"]
GLYPHS = {
    "0": ["111", "101", "101", "101", "111"],
    "1": ["010", "110", "010", "010", "111"],
    "2": ["111", "001", "111", "100", "111"],
    "3": ["111", "001", "111", "001", "111"],
    "4": ["101", "101", "111", "001", "001"],
    "5": ["111", "100", "111", "001", "111"],
    "6": ["111", "100", "111", "101", "111"],
    "7": ["111", "001", "010", "010", "010"],
    "8": ["111", "101", "111", "101", "111"],
    "9": ["111", "101", "111", "001", "111"],
    "A": ["010", "101", "111", "101", "101"],
    "J": ["001", "001", "001", "101", "111"],
    "Q": ["111", "101", "101", "111", "011"],
    "K": ["101", "101", "110", "101", "101"],
}
BLACK = (24, 24, 30, 255)
RED = (196, 28, 40, 255)
PAPER = (246, 242, 230, 255)
EDGE = (40, 40, 48, 255)


def heart(x, y):
    return (x * x + y * y - 1) ** 3 - x * x * y ** 3 <= 0


def inside(suit, x, y):
    """Vrai si le point (x, y) (y vers le haut) est dans la forme de la couleur (repère libre : la forme est ensuite recadrée)."""
    if suit == 1:  # coeur
        return heart(x, y)
    if suit == 2:  # carreau
        return abs(x) * 1.15 + abs(y) <= 1.0
    if suit == 0:  # pique : coeur retourné et sa tige
        if heart(x, -(y - 0.1)):
            return True
        return -1.25 <= y <= -0.55 and abs(x) <= 0.1 + (-0.55 - y) * 0.55
    # trèfle : trois ronds et une tige
    for cx, cy, r in ((0.0, 0.5, 0.46), (-0.5, -0.1, 0.46), (0.5, -0.1, 0.46)):
        if (x - cx) ** 2 + (y - cy) ** 2 <= r * r:
            return True
    return -1.15 <= y <= -0.1 and abs(x) <= 0.1 + (-0.1 - y) * 0.45


def suit_pixels(suit, size):
    """La forme de la couleur recadrée pour remplir un carré de size x size pixels."""
    n = 128
    span = 1.7
    mask = Image.new("L", (n, n), 0)
    box = [n, n, 0, 0]
    for py in range(n):
        for px in range(n):
            x = ((px + 0.5) / n * 2 - 1) * span
            y = (1 - (py + 0.5) / n * 2) * span
            if inside(suit, x, y):
                mask.putpixel((px, py), 255)
                box = [min(box[0], px), min(box[1], py), max(box[2], px), max(box[3], py)]
    crop = mask.crop((box[0], box[1], box[2] + 1, box[3] + 1)).resize((size, size), Image.BOX)
    return [(px, py) for py in range(size) for px in range(size) if crop.getpixel((px, py)) >= 110]


def draw_glyphs(img, text, ox, oy, color):
    x = ox
    for ch in text:
        for gy, row in enumerate(GLYPHS[ch]):
            for gx, bit in enumerate(row):
                if bit == "1":
                    img.putpixel((x + gx, oy + gy), color)
        x += 4
    return x - 1 - ox


def corner(rank, suit, color):
    """Le rang et la petite couleur d'un coin, sur une image transparente de 10 x 12."""
    img = Image.new("RGBA", (10, 12), (0, 0, 0, 0))
    w = draw_glyphs(img, rank, 0, 0, color)
    for px, py in suit_pixels(suit, 5):
        img.putpixel((min(px + max(0, (w - 5) // 2), 9), 7 + py), color)
    return img


def face(rank_index, suit):
    img = Image.new("RGBA", (CW, CH), (0, 0, 0, 0))
    for y in range(CH):
        for x in range(CW):
            img.putpixel((x, y), PAPER)
    for y in range(CH):
        for x in range(CW):
            if x in (0, CW - 1) or y in (0, CH - 1):
                img.putpixel((x, y), EDGE)
    for x, y in ((0, 0), (CW - 1, 0), (0, CH - 1), (CW - 1, CH - 1)):
        img.putpixel((x, y), (0, 0, 0, 0))
    color = RED if suit in (1, 2) else BLACK
    c = corner(RANKS[rank_index], suit, color)
    img.alpha_composite(c, (2, 2))
    img.alpha_composite(c.rotate(180), (CW - 2 - 10, CH - 2 - 12))
    size = 11 if rank_index >= 10 or rank_index == 0 else 9
    ox = (CW - size) // 2
    oy = (CH - size) // 2
    for px, py in suit_pixels(suit, size):
        img.putpixel((ox + px, oy + py), color)
    return img


def back():
    img = Image.new("RGBA", (CW, CH), (0, 0, 0, 0))
    for y in range(CH):
        for x in range(CW):
            img.putpixel((x, y), PAPER)
    for y in range(1, CH - 1):
        for x in range(1, CW - 1):
            edge = x in (1, CW - 2) or y in (1, CH - 2)
            if edge:
                img.putpixel((x, y), (200, 168, 80, 255))
            elif 3 <= x <= CW - 4 and 3 <= y <= CH - 4:
                dia = ((x + y) % 4 == 0) or ((x - y) % 4 == 0)
                img.putpixel((x, y), (48, 74, 150, 255) if dia else (28, 44, 104, 255))
            else:
                img.putpixel((x, y), (28, 44, 104, 255))
    for y in range(CH):
        for x in range(CW):
            if x in (0, CW - 1) or y in (0, CH - 1):
                img.putpixel((x, y), EDGE)
    for x, y in ((0, 0), (CW - 1, 0), (0, CH - 1), (CW - 1, CH - 1)):
        img.putpixel((x, y), (0, 0, 0, 0))
    return img


def main(path):
    atlas = Image.new("RGBA", (CW * 13, CH * 5), (0, 0, 0, 0))
    for suit in range(4):
        for rank in range(13):
            atlas.paste(face(rank, suit), (rank * CW, suit * CH))
    atlas.paste(back(), (0, 4 * CH))
    atlas.save(path)
    print(path, atlas.size)


if __name__ == "__main__":
    main(sys.argv[1])
