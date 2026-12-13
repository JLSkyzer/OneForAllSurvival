#!/usr/bin/env python3
"""Textures du lot P3 du policier : serrure, clé, crochet, mandat, bande, avis de recherche, et le cadenas dessiné sur
les blocs verrouillés (entier ou forcé). Dessinées ici pixel par pixel.

    python tools/gen_textures_p3.py
"""
from pathlib import Path

from PIL import Image

ASSETS = Path(__file__).resolve().parent.parent / "src/main/resources/assets/oneforallsurvival/textures"

COULEURS = {
    ".": None,
    "k": (20, 18, 20),      # contour
    "F": (168, 172, 178),   # fer
    "f": (110, 114, 122),   # fer à l'ombre
    "L": (222, 226, 232),   # reflet
    "C": (196, 140, 72),    # laiton
    "c": (132, 88, 44),     # laiton à l'ombre
    "Y": (236, 196, 120),   # laiton éclairé
    "P": (226, 214, 184),   # papier
    "p": (188, 174, 142),   # papier à l'ombre
    "T": (70, 60, 52),      # encre
    "R": (164, 44, 36),     # sceau
    "r": (112, 28, 24),
    "J": (232, 190, 40),    # jaune de la bande
    "N": (34, 32, 30),      # noir de la bande
    "M": (116, 84, 52),     # bois
}

OBJETS = {
    "lock": [
        "................",
        ".....kkkkkk.....",
        "....kLFFFFfk....",
        "....kFkkkkfk....",
        "....kFk..kfk....",
        "....kFk..kfk....",
        "...kkkkkkkkkk...",
        "...kYYCCCCCck...",
        "...kYCCCCCCck...",
        "...kCCCkkCCck...",
        "...kCCCkkCCck...",
        "...kCCCCkCCck...",
        "...kCCCCkCCck...",
        "...kccccccccck..",
        "...kkkkkkkkkk...",
        "................",
    ],
    "key": [
        "................",
        "................",
        "..kkkk..........",
        ".kYYCCk.........",
        "kYk..kCk........",
        "kYk..kCk........",
        "kCCkkCCkkkkkkkk.",
        ".kCCCCCCCCCCCCck",
        "..kkkkkkkkCkCkk.",
        "..........kcck..",
        "..........kk....",
        "................",
        "................",
        "................",
        "................",
        "................",
    ],
    "lockpick": [
        "................",
        "............kk..",
        "...........kLk..",
        "..........kFk...",
        ".........kFk....",
        "........kFk.....",
        ".......kFk......",
        "......kFk.......",
        ".....kfk........",
        "....kMk...kk....",
        "...kMMk..kFk....",
        "..kMMk..kFk.....",
        ".kMMk..kFk......",
        ".kkk..kFfk......",
        "......kkk.......",
        "................",
    ],
    "warrant": [
        "................",
        "..kkkkkkkkkkk...",
        "..kPPPPPPPPPpk..",
        "..kPTTTTTTTPpk..",
        "..kPPPPPPPPPpk..",
        "..kPTTTTTPPPpk..",
        "..kPPPPPPPPPpk..",
        "..kPTTTTTTTPpk..",
        "..kPPPPPPPPPpk..",
        "..kPTTTPPPPPpk..",
        "..kPPPPPPRRPpk..",
        "..kPPPPPRRRrpk..",
        "..kPPPPPPRrPpk..",
        "..kppppppppppk..",
        "..kkkkkkkkkkkk..",
        "................",
    ],
    "crime_tape": [
        "................",
        "................",
        "....kkkkkk......",
        "..kkJJNNJJkk....",
        ".kJNNJJNNJJNk...",
        ".kNJJkkkkJNNk...",
        ".kJJk....kNJk...",
        ".kJNk....kJJk...",
        ".kNNJkkkkJJNk...",
        ".kNJJNNJJNNJk...",
        "..kkJJNNJJkkkkkk",
        "....kkkkkkJJNNJk",
        "..........kkkkkk",
        "................",
        "................",
        "................",
    ],
    "wanted_poster": [
        "................",
        "..kkkkkkkkkkkk..",
        "..kPPPPPPPPPPk..",
        "..kPTTTTTTTTPk..",
        "..kPPPPPPPPPPk..",
        "..kPPPkkkkPPPk..",
        "..kPPPkppkPPPk..",
        "..kPPPkppkPPPk..",
        "..kPPkkkkkkPPk..",
        "..kPPPPPPPPPPk..",
        "..kPTTTTTTTTPk..",
        "..kPPPPPPPPPPk..",
        "..kPPRTTTTRPPk..",
        "..kppppppppppk..",
        "..kkkkkkkkkkkk..",
        "................",
    ],
}

# Le cadenas posé sur un bloc : 8 x 10, dessiné dans le coin haut gauche d'une image 16 x 16.
CADENAS = [
    "..kkkk..",
    ".kLFFfk.",
    ".kFkkfk.",
    "kkkkkkkk",
    "kYYCCCck",
    "kYCkkCck",
    "kCCkkCck",
    "kCCCkCck",
    "kcccccck",
    "kkkkkkkk",
]
# Forcé : l'anse arrachée, le corps fendu.
FORCE = [
    ".....kkk",
    "....kFfk",
    "....kk.k",
    "kkkk.kkk",
    "kYYk.Cck",
    "kYCCk.ck",
    "kCCk.kck",
    "kCk.kCck",
    "kck.cck.",
    "kkk.kkk.",
]


def dessine(lignes, taille=(16, 16)):
    img = Image.new("RGBA", taille)
    pixels = img.load()
    for y, ligne in enumerate(lignes):
        for x, lettre in enumerate(ligne[:taille[0]]):
            couleur = COULEURS[lettre]
            if couleur:
                pixels[x, y] = couleur + (255,)
    return img


def bande():
    """La bande tendue : 16 x 8, rayures obliques."""
    img = Image.new("RGBA", (16, 16))
    pixels = img.load()
    for y in range(8):
        for x in range(16):
            couleur = COULEURS["J"] if ((x + y) // 4) % 2 == 0 else COULEURS["N"]
            if y in (0, 7):
                couleur = tuple(int(v * 0.7) for v in couleur)
            pixels[x, y] = couleur + (255,)
    return img


def affiche(close):
    """La face de l'affiche posée : papier, filet, place du texte (dessiné par le client)."""
    img = Image.new("RGBA", (16, 16))
    pixels = img.load()
    for y in range(16):
        for x in range(16):
            bord = x in (0, 15) or y in (0, 15)
            couleur = COULEURS["p"] if bord or (x * 7 + y * 13) % 17 == 0 else COULEURS["P"]
            pixels[x, y] = couleur + (255,)
    for x in (1, 14):
        for y in (1, 14):
            pixels[x, y] = COULEURS["T"] + (255,)
    if close:
        for i in range(2, 14):
            pixels[i, i] = pixels[i, 15 - i] = COULEURS["R"] + (255,)
    return img


def main():
    (ASSETS / "item").mkdir(parents=True, exist_ok=True)
    (ASSETS / "block").mkdir(parents=True, exist_ok=True)
    (ASSETS / "misc").mkdir(parents=True, exist_ok=True)
    for nom, lignes in OBJETS.items():
        dessine(lignes).save(ASSETS / "item" / f"{nom}.png")
    dessine(CADENAS).save(ASSETS / "misc" / "padlock.png")
    dessine(FORCE).save(ASSETS / "misc" / "padlock_forced.png")
    bande().save(ASSETS / "misc" / "crime_tape_band.png")
    affiche(False).save(ASSETS / "block" / "wanted_poster.png")
    affiche(True).save(ASSETS / "block" / "wanted_poster_closed.png")


if __name__ == "__main__":
    main()
