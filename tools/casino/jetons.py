#!/usr/bin/env python3
"""Génère la planche des jetons posés sur les tables (gui/casino_chip.png) : dessus à gauche, tranche à droite, en gris.

Le rendu (casino/client/ChipRenderer.java) teinte la planche avec la couleur du joueur.
Usage : python tools/casino/jetons.py   (depuis la racine du dépôt).
"""
from pathlib import Path

from PIL import Image, ImageDraw

SORTIE = Path(__file__).resolve().parents[2] / "src/main/resources/assets/oneforallsurvival/textures/gui/casino_chip.png"


def main():
    s = 64
    grand = Image.new("RGBA", (s * 4, s * 4), (0, 0, 0, 0))
    d = ImageDraw.Draw(grand)
    boite = [2, 2, s * 4 - 3, s * 4 - 3]
    d.ellipse(boite, fill=(225, 225, 225, 255))
    for k in range(6):
        d.pieslice(boite, k * 60 - 11, k * 60 + 11, fill=(255, 255, 255, 255))
    d.ellipse(boite, outline=(30, 30, 30, 255), width=12)
    d.ellipse([56, 56, s * 4 - 57, s * 4 - 57], outline=(90, 90, 90, 255), width=8)
    d.ellipse([76, 76, s * 4 - 77, s * 4 - 77], fill=(245, 245, 245, 255))
    dessus = grand.resize((s, s), Image.LANCZOS)
    tranche = Image.new("RGBA", (s, s), (190, 190, 190, 255))
    t = ImageDraw.Draw(tranche)
    for k in range(4):
        t.rectangle([k * 16 + 2, 0, k * 16 + 7, s - 1], fill=(255, 255, 255, 255))
    t.rectangle([0, 0, s - 1, 9], fill=(55, 55, 55, 255))
    t.rectangle([0, s - 10, s - 1, s - 1], fill=(55, 55, 55, 255))
    planche = Image.new("RGBA", (s * 2, s), (0, 0, 0, 0))
    planche.paste(dessus, (0, 0))
    planche.paste(tranche, (s, 0))
    planche.save(SORTIE)
    print("planche ecrite :", SORTIE)


if __name__ == "__main__":
    main()
