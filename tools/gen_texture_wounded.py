#!/usr/bin/env python3
"""Icone de l'effet << Blesse >> (lot M1, tache 6), dessinee ici pixel par pixel, reproductible.

    python tools/gen_texture_wounded.py [apercu.png]

mob_effect/wounded.png : 18 x 18, style bricolage et recuperation : un coeur rouge sombre fendu, rafistole par une
bande de vieux tissu ecru posee en travers et tenue par deux points de ficelle de chanvre (memes teintes que le
bandage de fortune). Avec un argument : ecrit aussi un apercu agrandi 16 fois sur fond gris, pour le regarder.
"""
import os
import sys
from PIL import Image

out = os.path.normpath(os.path.join(os.path.dirname(os.path.abspath(__file__)), '..', 'src', 'main', 'resources',
                                    'assets', 'oneforallsurvival', 'textures', 'mob_effect', 'wounded.png'))
P = {
    '.': None,
    'O': (58, 20, 18),      # contour
    'R': (166, 42, 34),     # coeur
    'r': (205, 78, 62),     # reflet
    'D': (118, 28, 24),     # ombre du coeur
    'K': (44, 12, 10),      # fente
    'W': (240, 235, 220),   # toile claire
    'w': (214, 205, 184),   # toile
    's': (160, 148, 124),   # bord de la toile
    't': (176, 136, 84),    # ficelle
    'T': (118, 86, 50),     # ficelle, ombre
}
M = [
    "..................",
    "..OOOO....OOOO....",
    ".ORRRRO..ORRRRO...",
    "ORrrRRROORRRRRRO..",
    "ORrRRRRRRKRRRsswO.",
    "ORrRRRRRRKRRswWWsO",
    "ORRRRRRRKRRswtWwsO",
    "ORRRRRRRKRswWTWsO.",
    ".ORRRRRRRKswWWwsO.",
    ".ORRRRRRswWWwsDO..",
    "..ORRRswWtWwsDDO..",
    "..ORRswWTWwsDDO...",
    "...OswWWwsKDDO....",
    "...swWWwsRDDO.....",
    "..swwwsODDDO......",
    "..sssO..ODO.......",
    "........OO........",
    "..................",
]
assert len(M) == 18 and all(len(r) == 18 for r in M), [len(r) for r in M]
img = Image.new('RGBA', (18, 18), (0, 0, 0, 0))
for y, row in enumerate(M):
    for x, c in enumerate(row):
        if P[c] is not None:
            img.putpixel((x, y), P[c] + (255,))
img.save(out)
print(out)
if len(sys.argv) > 1:
    big = Image.new('RGBA', (18, 18), (110, 110, 110, 255))
    big.alpha_composite(img)
    big.resize((288, 288), Image.NEAREST).save(sys.argv[1])
