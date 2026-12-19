#!/usr/bin/env python3
"""Textures des documents de lore poses : feuille, dossier, carnet, cassette, cle USB (vues de dessus, 16 x 16, a
l'emplacement exact de l'objet dans le bloc : les modeles laissent Minecraft calculer les UV, donc le haut du
modele montre la zone de la texture qui correspond a ses coordonnees) et l'icone de l'objet.

    python tools/gen_textures_lore.py
"""
import random
from pathlib import Path

from PIL import Image

ASSETS = Path(__file__).resolve().parent.parent / "src/main/resources/assets/oneforallsurvival/textures"


def nouvelle(fond):
    img = Image.new("RGBA", (16, 16), (0, 0, 0, 0))
    p = img.load()
    for y in range(16):
        for x in range(16):
            p[x, y] = fond(x, y)
    return img, p


def rect(p, x0, y0, x1, y1, couleur):
    """Rectangle plein, bornes comprises."""
    for y in range(y0, y1 + 1):
        for x in range(x0, x1 + 1):
            p[x, y] = couleur


def cadre(p, x0, y0, x1, y1, couleur):
    for x in range(x0, x1 + 1):
        p[x, y0] = couleur
        p[x, y1] = couleur
    for y in range(y0, y1 + 1):
        p[x0, y] = couleur
        p[x1, y] = couleur


def feuille():
    """Une feuille A4 de 10 x 12 (x 3 a 12, z 2 a 13), lignes de texte et un coin plie."""
    rnd = random.Random(11)
    img, p = nouvelle(lambda x, y: (0, 0, 0, 0))
    for y in range(16):
        for x in range(16):
            p[x, y] = rnd.choice([(232, 226, 208), (238, 232, 214), (226, 219, 200)]) + (255,)
    cadre(p, 3, 2, 12, 13, (176, 168, 148, 255))
    for y in (4, 6, 8, 10):
        for x in range(4, 12 if y != 10 else 9):
            if rnd.random() < 0.85:
                p[x, y] = (70, 64, 60, 255)
    rect(p, 4, 3, 7, 3, (150, 40, 36, 255))  # en-tete tamponne
    p[12, 13] = (200, 194, 176, 255)
    p[11, 13] = (200, 194, 176, 255)
    p[12, 12] = (200, 194, 176, 255)
    return img


def dossier():
    """Un dossier cartonne beige de 10 x 14 (x 3 a 12, z 1 a 14), onglet en haut et sangle."""
    rnd = random.Random(12)
    img, p = nouvelle(lambda x, y: (0, 0, 0, 0))
    for y in range(16):
        for x in range(16):
            p[x, y] = rnd.choice([(206, 170, 108), (212, 176, 112), (200, 164, 102)]) + (255,)
    cadre(p, 3, 1, 12, 14, (120, 90, 52, 255))
    rect(p, 3, 1, 7, 2, (186, 150, 90, 255))  # onglet
    cadre(p, 3, 1, 7, 2, (120, 90, 52, 255))
    rect(p, 5, 7, 10, 8, (150, 42, 38, 255))  # etiquette rouge (classification)
    rect(p, 6, 7, 9, 7, (236, 226, 206, 255))
    return img


def carnet():
    """Un carnet a couverture sombre de 10 x 12 (x 3 a 12, z 2 a 13), dos a gauche, elastique et etiquette."""
    rnd = random.Random(13)
    img, p = nouvelle(lambda x, y: (0, 0, 0, 0))
    for y in range(16):
        for x in range(16):
            p[x, y] = rnd.choice([(58, 52, 44), (64, 58, 48), (52, 46, 40)]) + (255,)
    rect(p, 3, 2, 4, 13, (36, 30, 26, 255))  # dos
    cadre(p, 3, 2, 12, 13, (30, 26, 22, 255))
    rect(p, 10, 2, 10, 13, (24, 24, 28, 255))  # elastique
    rect(p, 6, 4, 9, 6, (214, 204, 180, 255))  # etiquette
    rect(p, 6, 5, 9, 5, (110, 96, 80, 255))
    return img


def cassette():
    """Une cassette de 10 x 6 (x 3 a 12, z 5 a 10) : etiquette, deux bobines, fenetre."""
    img, p = nouvelle(lambda x, y: (0, 0, 0, 0))
    rect(p, 3, 5, 12, 10, (28, 28, 32, 255))
    cadre(p, 3, 5, 12, 10, (12, 12, 14, 255))
    rect(p, 4, 6, 11, 7, (222, 214, 190, 255))  # etiquette
    rect(p, 5, 6, 8, 6, (150, 40, 36, 255))
    for bx in (5, 10):  # bobines
        rect(p, bx, 8, bx + 1, 9, (190, 190, 196, 255))
        p[bx, 8] = (60, 60, 66, 255)
    rect(p, 7, 9, 8, 9, (70, 70, 78, 255))
    return img


def usb():
    """Une cle USB : corps de 4 x 7 (x 6 a 9, z 6 a 12) et fiche metallique (x 7 a 8, z 3 a 5)."""
    img, p = nouvelle(lambda x, y: (0, 0, 0, 0))
    rect(p, 6, 6, 9, 12, (34, 70, 130, 255))
    cadre(p, 6, 6, 9, 12, (20, 40, 80, 255))
    rect(p, 7, 8, 8, 9, (200, 200, 210, 255))  # logo
    rect(p, 7, 3, 8, 5, (190, 192, 198, 255))
    p[7, 4] = (60, 60, 66, 255)
    p[8, 4] = (60, 60, 66, 255)
    return img


def icone():
    """L'icone de l'objet : un dossier beige a etiquette rouge, une feuille qui depasse."""
    img, p = nouvelle(lambda x, y: (0, 0, 0, 0))
    rect(p, 3, 2, 11, 5, (232, 226, 208, 255))  # feuille qui depasse
    for x in range(4, 10, 2):
        p[x, 3] = (70, 64, 60, 255)
    rect(p, 2, 5, 13, 13, (206, 170, 108, 255))
    cadre(p, 2, 5, 13, 13, (120, 90, 52, 255))
    rect(p, 2, 4, 6, 5, (186, 150, 90, 255))
    rect(p, 5, 8, 10, 10, (150, 42, 38, 255))
    rect(p, 6, 8, 9, 8, (236, 226, 206, 255))
    return img


def main():
    blocs = {"lore_sheet": feuille, "lore_folder": dossier, "lore_notebook": carnet, "lore_cassette": cassette,
             "lore_usb": usb}
    (ASSETS / "block").mkdir(parents=True, exist_ok=True)
    (ASSETS / "item").mkdir(parents=True, exist_ok=True)
    for nom, f in blocs.items():
        f().save(ASSETS / "block" / f"{nom}.png")
    icone().save(ASSETS / "item" / "lore_document.png")
    print(len(blocs) + 1, "textures")


if __name__ == "__main__":
    main()
