#!/usr/bin/env python3
"""Texture de l'objet << Defibrillateur >> (lot M2, tache 6), dessinee ici pixel par pixel, reproductible.

    python tools/gen_texture_defibrillator.py [apercu.png]

item/defibrillator.png : 16 x 16, style bricolage et recuperation : un boitier de metal cabosse rafistole de ruban
adhesif, un petit ecran a trace vert, un voyant rouge, et deux palettes de cuivre au bout de cables torsades (deux
couleurs qui s'enroulent). Memes teintes de bois, de toile et de cuivre que le reste du paquet du medecin. Avec un
argument : ecrit aussi un apercu agrandi 16 fois sur fond gris, pour le regarder.
"""
import os
import sys
from PIL import Image

out = os.path.normpath(os.path.join(os.path.dirname(os.path.abspath(__file__)), '..', 'src', 'main', 'resources',
                                    'assets', 'oneforallsurvival', 'textures', 'item', 'defibrillator.png'))
P = {
    'O': (44, 30, 22),      # contour
    'c': (122, 132, 104),   # boitier, vert-de-gris
    'C': (92, 102, 80),     # boitier, ombre
    'L': (156, 166, 134),   # boitier, lumiere
    'k': (28, 40, 34),      # ecran
    'g': (96, 230, 120),    # trace de l'ecran
    'R': (214, 62, 52),     # voyant rouge
    'y': (232, 196, 70),    # ruban adhesif
    'Y': (186, 150, 48),    # ruban, ombre
    'u': (210, 128, 78),    # cuivre
    'U': (156, 86, 48),     # cuivre, ombre
    'h': (70, 66, 62),      # poignee
    'a': (190, 60, 52),     # fil rouge
    'b': (60, 60, 70),      # fil noir
    'e': (255, 250, 150),   # etincelle
}
img = Image.new('RGBA', (16, 16), (0, 0, 0, 0))


def px(x, y, c):
    img.putpixel((x, y), P[c] + (255,))


# palettes de cuivre : gauche x 1..5, droite x 10..14, y 0..3
for x0 in (1, 10):
    for x in range(x0, x0 + 5):
        for y in range(0, 4):
            edge = x in (x0, x0 + 4) or y in (0, 3)
            px(x, y, 'O' if edge else ('u' if y == 1 else 'U'))
    px(x0 + 2, 4, 'O')     # poignee
    px(x0 + 1, 4, 'O')
    px(x0 + 3, 4, 'O')
# etincelle entre les palettes
px(7, 1, 'e'); px(8, 2, 'e'); px(7, 3, 'e')

# cables torsades de chaque palette vers le boitier : deux couleurs alternees
for i, y in enumerate(range(5, 7)):
    px(3, y, 'a' if i % 2 == 0 else 'b')
    px(12, y, 'b' if i % 2 == 0 else 'a')

# boitier : x 0..15, y 7..15
for x in range(0, 16):
    for y in range(7, 16):
        edge = x in (0, 15) or y in (7, 15)
        px(x, y, 'O' if edge else ('L' if y == 8 else ('C' if y >= 14 else 'c')))
# angles abattus
for x, y in ((0, 7), (15, 7), (0, 15), (15, 15)):
    img.putpixel((x, y), (0, 0, 0, 0))
# ecran : x 2..7, y 9..12 ; trace d'un cœur qui reprend
for x in range(2, 8):
    for y in range(9, 13):
        px(x, y, 'O' if x in (2, 7) or y in (9, 12) else 'k')
for x, y in ((3, 11), (4, 10), (5, 11), (6, 10)):
    px(x, y, 'g')
# voyant rouge : x 10..11, y 10..11
for x in (10, 11):
    for y in (10, 11):
        px(x, y, 'R')
px(10, 10, 'e')
# prise : deux points sombres
px(13, 10, 'C'); px(13, 11, 'C')
# ruban adhesif de rafistolage, en travers du coin bas droit, x 9..13 y 13..14
for x in range(9, 14):
    px(x, 13, 'y' if x % 2 else 'Y')
    px(x, 14, 'Y')
img.save(out)
print(out)
if len(sys.argv) > 1:
    big = Image.new('RGBA', (16, 16), (110, 110, 110, 255))
    big.alpha_composite(img)
    big.resize((256, 256), Image.NEAREST).save(sys.argv[1])
