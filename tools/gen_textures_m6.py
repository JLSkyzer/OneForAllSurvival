#!/usr/bin/env python3
"""Génère les icônes de la salle d'hôpital (lot M6) : « Sous surveillance » et « Sous perfusion » (18 x 18).

Tout est dessiné ici, sans ressource téléchargée. Style du lot : du matériel récupéré, contour sombre, couleurs du
coffret médical (vert d'eau, blanc cassé, voyant vert).

    python tools/gen_textures_m6.py
"""
from pathlib import Path

from PIL import Image

ASSETS = Path(__file__).resolve().parent.parent / "src/main/resources/assets/oneforallsurvival"

PALETTE = {
    ".": (0, 0, 0, 0),
    "k": (38, 34, 32, 255),     # contour
    "w": (230, 236, 234, 255),  # boîtier
    "m": (142, 159, 155, 255),  # métal
    "v": (111, 181, 168, 255),  # vert d'eau
    "g": (59, 224, 110, 255),   # tracé
    "n": (27, 46, 40, 255),     # écran
    "b": (90, 160, 220, 255),   # liquide
    "B": (158, 205, 245, 255),  # reflet
    "r": (200, 40, 30, 255),    # croix
}

MONITEUR = [
    "..................",
    "..kkkkkkkkkkkkkk..",
    ".kwwwwwwwwwwwwwwk.",
    ".kwnnnnnnnnnnnnwk.",
    ".kwnnnnnnnnnnnnwk.",
    ".kwnnnngnnnnnnnwk.",
    ".kwnnnngnnnnnnnwk.",
    ".kwnnngngnnnnnnwk.",
    ".kwgggnngnnggggwk.",
    ".kwnnnnngnngnnnwk.",
    ".kwnnnnnngngnnnwk.",
    ".kwnnnnnnngnnnnwk.",
    ".kwnnnnnnnnnnnnwk.",
    ".kwwwwwwwwwwwrwwk.",
    "..kkkkkkmmkkkkkk..",
    ".......kmmk.......",
    ".....kkmmmmkk.....",
    ".....kkkkkkkk.....",
]

PERFUSION = [
    ".......kkkk.......",
    "......kmmmmk......",
    "....kkkkkkkkkk....",
    "....kwBwwwwwwk....",
    "....kwBwwwwwwk....",
    "....kwBwwrwwwk....",
    "....kwBwrrrwwk....",
    "....kwbbbrbbbk....",
    "....kbBbbbbbbk....",
    "....kbBbbbbbbk....",
    "....kbbbbbbbbk....",
    ".....kkkbbkkk.....",
    "........bk........",
    "........bk........",
    "........kkbk......",
    "..........kbk.....",
    "...........kbk....",
    "............kk....",
]


def icone(nom, grille):
    assert len(grille) == 18 and all(len(l) == 18 for l in grille), nom
    image = Image.new("RGBA", (18, 18))
    for y, ligne in enumerate(grille):
        for x, c in enumerate(ligne):
            image.putpixel((x, y), PALETTE[c])
    image.save(ASSETS / "textures/mob_effect" / f"{nom}.png")


if __name__ == "__main__":
    icone("monitored", MONITEUR)
    icone("perfused", PERFUSION)
