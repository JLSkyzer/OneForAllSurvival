#!/usr/bin/env python3
"""Texture du bandage de fortune (lot M1, tache 5), dessinee ici pixel par pixel, reproductible.

    python tools/gen_texture_bandage.py [apercu.png]

item/makeshift_bandage.png : 16 x 16, style bricolage et recuperation : un rouleau de vieux tissu dechire (toile
ecrue, une tache passee, bord effiloche), deroule vers le bas a droite et ficele d'une ficelle de chanvre nouee.
Avec un argument : ecrit aussi un apercu agrandi 16 fois sur fond gris, pour le regarder.
"""
import os
import sys
from PIL import Image

out = os.path.normpath(os.path.join(os.path.dirname(os.path.abspath(__file__)), '..', 'src', 'main', 'resources',
                                    'assets', 'oneforallsurvival', 'textures', 'item', 'makeshift_bandage.png'))
P = {
    '.': None,
    'O': (74, 62, 50),      # contour
    'W': (240, 235, 220),   # toile claire
    'w': (219, 211, 191),   # toile
    's': (186, 175, 152),   # ombre de la toile
    'S': (150, 138, 116),   # spirale du rouleau
    'r': (170, 112, 88),    # tache passee
    't': (176, 136, 84),    # ficelle
    'T': (118, 86, 50),     # ficelle, ombre
    'f': (204, 196, 176),   # fil effiloche
}
M = [
    "................",
    "...OOOOOO.......",
    "..OWWWWWwO......",
    ".OWwsssswsO.....",
    ".OWsSSSSswO.....",
    ".OWSwWWwSwsO....",
    ".OWSWOOSSwsO....",
    ".OwSwSSSwsO.....",
    ".OwsSwwwssO.....",
    "..OsssssTtWO....",
    "...OOOOtTtTwO...",
    ".......TOtWwrwO.",
    "......t..OwWwwsO",
    ".....T....OwWswO",
    "...........OfWfO",
    "............f.f.",
]
assert len(M) == 16 and all(len(r) == 16 for r in M)
img = Image.new('RGBA', (16, 16), (0, 0, 0, 0))
for y, row in enumerate(M):
    for x, c in enumerate(row):
        if P[c] is not None:
            img.putpixel((x, y), P[c] + (255,))
img.save(out)
print(out)
if len(sys.argv) > 1:
    big = Image.new('RGBA', (16, 16), (110, 110, 110, 255))
    big.alpha_composite(img)
    big.resize((256, 256), Image.NEAREST).save(sys.argv[1])
