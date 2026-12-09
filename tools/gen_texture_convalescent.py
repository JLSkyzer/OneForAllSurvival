#!/usr/bin/env python3
"""Icone de l'effet << Convalescence >> (lot M2, tache 5), dessinee ici pixel par pixel, reproductible.

    python tools/gen_texture_convalescent.py [apercu.png]

mob_effect/convalescent.png : 18 x 18, style bricolage et recuperation : une bequille de bois (planche et baton) dont
l'appui est un coussin de vieux tissu ecru, rafistolee d'une bande de toile et d'une poignee, pied en caoutchouc
sombre (memes teintes que le bandage de fortune et l'icone << Blesse >>). Avec un argument : ecrit aussi un apercu
agrandi 16 fois sur fond gris, pour le regarder.
"""
import os
import sys
from PIL import Image

out = os.path.normpath(os.path.join(os.path.dirname(os.path.abspath(__file__)), '..', 'src', 'main', 'resources',
                                    'assets', 'oneforallsurvival', 'textures', 'mob_effect', 'convalescent.png'))
P = {
    'O': (58, 36, 20),      # contour
    'W': (240, 235, 220),   # toile claire
    'w': (214, 205, 184),   # toile
    's': (160, 148, 124),   # toile, ombre
    't': (176, 136, 84),    # bois
    'T': (118, 86, 50),     # bois, ombre
    'k': (70, 66, 62),      # caoutchouc
    'K': (40, 38, 36),      # caoutchouc, ombre
    'r': (205, 78, 62),     # point de fil rouge
}
img = Image.new('RGBA', (18, 18), (0, 0, 0, 0))


def px(x, y, c):
    img.putpixel((x, y), P[c] + (255,))


# coussin d'appui : x 3..14, y 2..5
for x in range(3, 15):
    for y in range(2, 6):
        edge = x in (3, 14) or y in (2, 5)
        px(x, y, 'O' if edge else ('W' if y == 3 else 'w'))
for x in range(4, 14):
    px(x, 4, 's' if x % 3 else 'r')
# baton : x 8..9, y 6..15 (contour x 7 et 10)
for y in range(6, 16):
    px(7, y, 'O')
    px(8, y, 't')
    px(9, y, 'T')
    px(10, y, 'O')
# bande de toile enroulee, y 8..9
for y in (8, 9):
    for x in range(7, 11):
        px(x, y, 'O' if x in (7, 10) else ('w' if y == 8 else 's'))
# poignee : x 5..12, y 11..12
for x in range(5, 13):
    px(x, 10, 'O')
    px(x, 11, 'O' if x in (5, 12) else 't')
    px(x, 12, 'O' if x in (5, 12) else 'T')
    px(x, 13, 'O')
px(8, 10, 'O'); px(9, 10, 'O')
# pied en caoutchouc
for x in range(7, 11):
    px(x, 15, 'K' if x in (7, 10) else 'k')
    px(x, 16, 'O')
img.save(out)
print(out)
if len(sys.argv) > 1:
    big = Image.new('RGBA', (18, 18), (110, 110, 110, 255))
    big.alpha_composite(img)
    big.resize((288, 288), Image.NEAREST).save(sys.argv[1])
