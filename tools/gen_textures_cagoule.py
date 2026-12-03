#!/usr/bin/env python3
"""Textures de la cagoule : l'objet (16 x 16) et la couche portee de l'armure (64 x 32, zone du casque seulement),
laine noire tricotee a la main, deux trous pour les yeux. Dessinees ici pixel par pixel.

    python tools/gen_textures_cagoule.py
"""
import random
from pathlib import Path

from PIL import Image

ASSETS = Path(__file__).resolve().parent.parent / "src/main/resources/assets/oneforallsurvival/textures"

LAINE = [(34, 33, 36), (40, 39, 42), (29, 28, 31), (46, 44, 47)]
COTE = (22, 21, 24)       # cotes du tricot (rangs plus sombres)
REPRISE = (58, 54, 50)    # une reprise de laine grise, le bricolage
CONTOUR = (14, 13, 15)
PEAU = (196, 150, 118)    # ce qu'on voit par les trous, sur l'objet
OMBRE_PEAU = (150, 106, 82)


def tricot(p, x0, y0, w, h, rnd, rangs=True):
    """Remplit un rectangle de laine : bruit doux et une cote sombre un rang sur trois."""
    for y in range(y0, y0 + h):
        for x in range(x0, x0 + w):
            c = rnd.choice(LAINE)
            if rangs and (y - y0) % 3 == 2 and (x + y) % 2 == 0:
                c = COTE
            p[x, y] = c + (255,)


def objet():
    """Une cagoule posee a plat : tete arrondie, col evase, deux trous des yeux, une reprise grise."""
    rnd = random.Random(41)
    img = Image.new("RGBA", (16, 16))
    p = img.load()
    largeurs = {2: (5, 10), 3: (4, 11), 4: (3, 12), 5: (3, 12), 6: (3, 12), 7: (3, 12), 8: (3, 12),
                9: (3, 12), 10: (4, 11), 11: (4, 11), 12: (3, 12), 13: (2, 13), 14: (2, 13)}
    for y, (a, b) in largeurs.items():
        for x in range(a, b + 1):
            c = rnd.choice(LAINE)
            if y % 3 == 2 and (x + y) % 2 == 0:
                c = COTE
            p[x, y] = c + (255,)
    for y, (a, b) in largeurs.items():  # contour
        p[a, y] = p[b, y] = CONTOUR + (255,)
    for x in range(5, 11):
        p[x, 1] = CONTOUR + (255,)
    for x in range(2, 14):
        p[x, 15] = CONTOUR + (255,)
    for x in range(3, 13):  # bord-cote du col
        p[x, 14] = (COTE if x % 2 else (52, 50, 54)) + (255,)
    for (x0, x1) in ((5, 6), (9, 10)):  # trous des yeux, ourles de sombre
        for x in range(x0, x1 + 1):
            p[x, 7] = PEAU + (255,)
            p[x, 8] = OMBRE_PEAU + (255,)
        p[x0 - 1, 7] = p[x1 + 1, 7] = CONTOUR + (255,)
    for (x, y) in ((10, 11), (11, 11), (10, 12)):  # reprise grise
        p[x, y] = REPRISE + (255,)
    return img


def portee():
    """Couche 1 de l'armure (64 x 32). Faces de la tete : dessus (8..15, 0..7), dessous (16..23, 0..7), cote droit
    (0..7, 8..15), face (8..15, 8..15), cote gauche (16..23, 8..15), dos (24..31, 8..15). Le chapeau (32..63) reste
    vide. Les trous des yeux sont transparents : on y voit les yeux du joueur."""
    rnd = random.Random(43)
    img = Image.new("RGBA", (64, 32))
    p = img.load()
    tricot(p, 8, 0, 8, 8, rnd, rangs=False)   # dessus
    tricot(p, 16, 0, 8, 8, rnd, rangs=False)  # dessous (col)
    tricot(p, 0, 8, 32, 8, rnd)               # les quatre faces du tour de tete
    for x in range(0, 32):                    # bord-cote du col, en bas de chaque face
        p[x, 15] = (COTE if x % 2 else (52, 50, 54)) + (255,)
    for (x0, x1) in ((9, 10), (13, 14)):      # trous des yeux sur la face (rang 4 de la tete = y 12)
        for x in range(x0, x1 + 1):
            p[x, 12] = (0, 0, 0, 0)
        p[x0 - 1, 12] = CONTOUR + (255,)
        p[x1 + 1, 12] = CONTOUR + (255,)
        for x in range(x0, x1 + 1):
            p[x, 11] = CONTOUR + (255,)
    for (x, y) in ((26, 9), (27, 9), (26, 10)):  # reprise grise, derriere la tete
        p[x, y] = REPRISE + (255,)
    return img


if __name__ == "__main__":
    (ASSETS / "item").mkdir(parents=True, exist_ok=True)
    objet().save(ASSETS / "item" / "cagoule.png")
    print("ecrit", ASSETS / "item" / "cagoule.png")
    (ASSETS / "models" / "armor").mkdir(parents=True, exist_ok=True)
    portee().save(ASSETS / "models" / "armor" / "cagoule_layer_1.png")
    print("ecrit", ASSETS / "models" / "armor" / "cagoule_layer_1.png")
