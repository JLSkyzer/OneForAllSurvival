#!/usr/bin/env python3
"""Génère les textures du duel de dés (lot C5) : la planche des six faces (gui + dé du monde) et le tapis rouge de la table.

Usage : python tools/casino/des.py   (depuis la racine du dépôt). Pas de dépendance autre que Pillow.
Planche : 6 faces de 16 x 16 pixels côte à côte (96 x 16), la face k à la colonne k - 1.
Le tapis est le tapis vert de la table de blackjack, teinte tournée vers le rouge (même disposition de pixels : haut, flancs, dessous).
"""
from pathlib import Path
from PIL import Image

RACINE = Path(__file__).resolve().parents[2]
ASSETS = RACINE / "src/main/resources/assets/oneforallsurvival/textures"

IVOIRE = (238, 232, 214, 255)
OMBRE = (196, 188, 168, 255)
BORD = (120, 108, 88, 255)
POINT = (30, 26, 24, 255)
POINT_AS = (176, 28, 36, 255)

# Positions (colonne, ligne) des points sur une grille 3 x 3, chaque case de 4 pixels dans le cadre de 12 pixels.
POSITIONS = {
    1: [(1, 1)],
    2: [(0, 0), (2, 2)],
    3: [(0, 0), (1, 1), (2, 2)],
    4: [(0, 0), (2, 0), (0, 2), (2, 2)],
    5: [(0, 0), (2, 0), (1, 1), (0, 2), (2, 2)],
    6: [(0, 0), (2, 0), (0, 1), (2, 1), (0, 2), (2, 2)],
}


def face(valeur: int) -> Image.Image:
    im = Image.new("RGBA", (16, 16), IVOIRE)
    px = im.load()
    for i in range(16):
        for (x, y) in ((i, 0), (i, 15), (0, i), (15, i)):
            px[x, y] = BORD
    for i in range(1, 15):
        px[i, 14] = OMBRE
        px[14, i] = OMBRE
    # coins arrondis
    for (x, y) in ((0, 0), (15, 0), (0, 15), (15, 15)):
        px[x, y] = (0, 0, 0, 0)
    couleur = POINT_AS if valeur == 1 else POINT
    for (cx, cy) in POSITIONS[valeur]:
        x0 = 2 + cx * 4 + (1 if valeur == 1 else 0)
        y0 = 2 + cy * 4 + (1 if valeur == 1 else 0)
        taille = 3 if valeur == 1 else 2
        for dx in range(taille):
            for dy in range(taille):
                px[x0 + dx, y0 + dy] = couleur
    return im


def planche() -> Image.Image:
    im = Image.new("RGBA", (96, 16), (0, 0, 0, 0))
    for k in range(1, 7):
        im.paste(face(k), ((k - 1) * 16, 0))
    return im


def tapis_rouge() -> Image.Image:
    source = Image.open(ASSETS / "block/blackjack_table.png").convert("RGBA")
    px = source.load()
    for y in range(source.height):
        for x in range(source.width):
            r, g, b, a = px[x, y]
            if g > r and g > b and g > 60:
                # vert du tapis : on échange vert et rouge, le rouge un peu plus sombre
                px[x, y] = (min(255, int(g * 1.45)), int(r * 0.45), int(b * 0.55), a)
    return source


if __name__ == "__main__":
    planche().save(ASSETS / "gui/casino_dice.png")
    tapis_rouge().save(ASSETS / "block/dice_table.png")
    print("ok")
