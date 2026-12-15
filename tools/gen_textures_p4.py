#!/usr/bin/env python3
"""Textures du lot P4 du policier : lampe UV, écouvillon, échantillon de sang, constat d'agression. Dessinées ici pixel
par pixel (16 x 16).

    python tools/gen_textures_p4.py
"""
from pathlib import Path

from PIL import Image

ASSETS = Path(__file__).resolve().parent.parent / "src/main/resources/assets/oneforallsurvival/textures/item"

COULEURS = {
    ".": None,
    "k": (20, 18, 20),      # contour
    "F": (168, 172, 178),   # fer
    "f": (110, 114, 122),   # fer à l'ombre
    "L": (222, 226, 232),   # reflet
    "B": (44, 54, 96),      # bleu nuit du boîtier
    "b": (28, 34, 66),
    "V": (150, 96, 255),    # violet UV
    "v": (104, 60, 214),
    "W": (214, 190, 255),   # cœur de la lumière
    "Y": (236, 196, 40),    # jaune de scène de crime
    "P": (226, 214, 184),   # papier
    "p": (188, 174, 142),   # papier à l'ombre
    "T": (70, 60, 52),      # encre
    "R": (164, 24, 28),     # sang
    "r": (112, 14, 18),
    "G": (200, 210, 214),   # verre
    "g": (150, 162, 168),
    "C": (206, 170, 110),   # coton
    "M": (146, 104, 62),    # bois du manche
}

OBJETS = {
    # lampe torche à tube violet, boîtier bleu nuit, bague jaune
    "uv_lamp": [
        "................",
        "......kkkk......",
        ".....kWWWVk.....",
        "....kWVVVVVk....",
        "....kVVVVVvk....",
        ".....kkkkkk.....",
        ".....kYYYYk.....",
        ".....kBBBBk.....",
        ".....kBLBBk.....",
        ".....kBLBbk.....",
        ".....kBBBbk.....",
        ".....kBFFbk.....",
        ".....kBBBbk.....",
        ".....kBBBbk.....",
        ".....kkkkkk.....",
        "................",
    ],
    # bâtonnet à bout de coton
    "swab": [
        "................",
        "............kk..",
        "...........kCCk.",
        "..........kCCCCk",
        "..........kCCCCk",
        ".........kkCCCk.",
        "........kMkkkk..",
        ".......kMMk.....",
        "......kMMk......",
        ".....kMMk.......",
        "....kMMk........",
        "...kMMk.........",
        "..kMMk..........",
        "..kkk...........",
        "................",
        "................",
    ],
    # tube de verre étiqueté, un doigt de sang
    "blood_sample": [
        "................",
        ".....kkkkkk.....",
        ".....kYYYYk.....",
        ".....kkkkkk.....",
        "......kGGk......",
        "......kGLk......",
        "......kPPk......",
        "......kPTk......",
        "......kRRk......",
        "......kRRk......",
        "......kRrk......",
        "......kRrk......",
        ".......kk.......",
        "................",
        "................",
        "................",
    ],
    # feuille à en-tête jaune et tampon rouge : le constat
    "assault_report": [
        "................",
        "..kkkkkkkkkkk...",
        "..kYYYYYYYYYk...",
        "..kPPPPPPPPpk...",
        "..kPTTTTTTPpk...",
        "..kPPPPPPPPpk...",
        "..kPTTTTTPPpk...",
        "..kPPPPPPPPpk...",
        "..kPTTTTTTPpk...",
        "..kPPPPRRRPpk...",
        "..kPTTTRrrRpk...",
        "..kPPPPRRRPpk...",
        "..kPPPPPPPPpk...",
        "..kkkkkkkkkkk...",
        "................",
        "................",
    ],
}


def dessine(lignes):
    img = Image.new("RGBA", (16, 16), (0, 0, 0, 0))
    for y, ligne in enumerate(lignes):
        for x, lettre in enumerate(ligne[:16]):
            couleur = COULEURS[lettre]
            if couleur is not None:
                img.putpixel((x, y), couleur + (255,))
    return img


if __name__ == "__main__":
    ASSETS.mkdir(parents=True, exist_ok=True)
    for nom, lignes in OBJETS.items():
        assert len(lignes) == 16 and all(len(l) == 16 for l in lignes), nom
        dessine(lignes).save(ASSETS / f"{nom}.png")
        print("écrit", nom)
