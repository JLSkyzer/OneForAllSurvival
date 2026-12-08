#!/usr/bin/env python3
"""Texture de l'ecran de soin du lot M1 (tache 4), dessinee ici pixel par pixel, reproductible.

    python tools/gen_textures_m1.py

gui/care.png : 64 x 32, theme du medecin (toile de pansement blanche, ruban vert d'eau cousu, croix rouge de ruban
adhesif, bleu d'Hospitals), style bricolage et recuperation :
  - x 0..15, y 0..15 : le cadre du panneau (coins de 5 pixels arrondis, bord de ruban vert d'eau a points de couture
    blancs, interieur de toile) ;
  - x 16..31, y 0..15 : la toile seule, tuile qui se repete sans couture ;
  - x 32..41, y 0..9 : la croix rouge en deux bandes de ruban, un coin decolle ;
  - x 0..15, y 16..21 : la bande de la barre d'avancement, bleu d'Hospitals raye en biais.
"""
import os
import random
from PIL import Image

out = os.path.join(os.path.dirname(os.path.abspath(__file__)), '..', 'src', 'main', 'resources', 'assets',
                   'oneforallsurvival', 'textures', 'gui', 'care.png')
out = os.path.normpath(out)
random.seed(7)
img = Image.new('RGBA', (64, 32), (0, 0, 0, 0))
px = img.load()
PAPER = (238, 234, 224); WEAVE_L = (244, 241, 233); WEAVE_D = (228, 223, 211)
AQ = (95, 168, 154); AQ_D = (58, 118, 108); AQ_L = (150, 205, 193); STITCH = (250, 250, 244)
RED = (196, 48, 43); RED_D = (140, 30, 28); RED_L = (226, 98, 90)
BLUE = (47, 109, 181); BLUE_D = (30, 72, 128); BLUE_L = (98, 152, 214)

def paper(x, y):
    # toile de pansement : trame croisée discrète, une fibre plus sombre au hasard
    c = PAPER
    if (x + y) % 4 == 0: c = WEAVE_L
    if (x - y) % 6 == 0: c = WEAVE_D
    if random.random() < 0.04: c = WEAVE_D
    return c + (255,)

# 1) Tuile de toile 16 x 16 en (16, 0), qui se répète sans couture (motifs de période 4 et 6... 12 : on garde 4).
for y in range(16):
    for x in range(16):
        c = PAPER
        if (x + y) % 4 == 0: c = WEAVE_L
        if (x * 3 + y) % 8 == 0: c = WEAVE_D
        px[16 + x, y] = c + (255,)

# 2) Cadre 16 x 16 en (0, 0) : coins de 5, bord de ruban vert d'eau cousu, intérieur de toile.
for y in range(16):
    for x in range(16):
        px[x, y] = px[16 + x, y]
for y in range(16):
    for x in range(16):
        edge = min(x, y, 15 - x, 15 - y)
        if edge == 0:
            px[x, y] = AQ_D + (255,)
        elif edge == 1:
            px[x, y] = (AQ_L if (x < 2 or y < 2) else AQ) + (255,)
        elif edge == 2:
            # point de couture : tirets blancs sur le ruban
            along = x if y in (2, 13) else y
            px[x, y] = (STITCH if along % 3 != 0 else AQ) + (255,)
        elif edge == 3:
            px[x, y] = AQ_D + (255,)
# coins arrondis (transparents)
for (x, y) in [(0, 0), (15, 0), (0, 15), (15, 15)]:
    px[x, y] = (0, 0, 0, 0)

# 3) Croix rouge de ruban adhésif 10 x 10 en (32, 0) : deux bandes, bords plus sombres, un coin replié.
for y in range(10):
    for x in range(10):
        inv = (3 <= x <= 6) or (3 <= y <= 6)
        if not inv:
            continue
        c = RED
        if x in (3, 6) and not (3 <= y <= 6): c = RED_D
        if y in (3, 6) and not (3 <= x <= 6): c = RED_D
        if (x, y) in ((4, 0), (0, 4), (4, 4)): c = RED_L
        px[32 + x, y] = c + (255,)
px[32 + 6, 9] = (0, 0, 0, 0)  # coin de ruban décollé
px[32 + 5, 9] = RED_L + (255,)

# 4) Bande de la barre d'avancement 16 x 6 en (0, 16) : bleu d'Hospitals rayé en biais.
for y in range(6):
    for x in range(16):
        c = BLUE_L if (x + y) % 6 < 2 else BLUE
        if y == 0: c = BLUE_L
        if y == 5: c = BLUE_D
        px[x, 16 + y] = c + (255,)

img.save(out)
print(out)
