#!/usr/bin/env python3
"""Textures du lot P1 du policier (tâche 10) : menottes, clé, matraque, sac de preuves (neuf, scellé, descellé) et
icône « Étourdi ». Dessinées ici pixel par pixel, sans ressource téléchargée, reproductibles.

Style bricolage et récupération : fer martelé et chaîne piquée de rouille, matraque de bois cerclé à poignée de cuir,
sac de papier kraft à bande jaune.

    python tools/gen_textures_p1.py
"""
from pathlib import Path

from PIL import Image

ASSETS = Path(__file__).resolve().parent.parent / "src/main/resources/assets/oneforallsurvival/textures"

COULEURS = {
    "K": "1c1a1e",  # contour
    # fer martelé
    "L": "d3d6dc", "I": "9499a3", "D": "5d616c", "R": "9a5a31",
    # bois, cuir
    "W": "a9733f", "w": "cf9a5c", "m": "7a4f2a", "B": "4a2f22", "b": "7a5138",
    # kraft, jaune, cire, étiquette
    "P": "c39a63", "p": "dab67e", "q": "9d7647", "o": "5e4528",
    "Y": "f2c53d", "y": "ffe27a", "j": "b98f1e",
    "S": "b8312a", "s": "e0665a", "t": "f3eee0", "e": "6d6659",
}

OBJETS = {
    "handcuffs": [
        "................",
        ".........KKKK...",
        "........KLLLIK..",
        ".......KLIKKIIK.",
        ".......KLK..KIK.",
        ".......KIK..KDK.",
        ".......KIIKKIDK.",
        "......KLKIRDDK..",
        ".....KIDKKKKK...",
        "..KKKKLKK.......",
        ".KLLLIDK........",
        "KLIKKIIK........",
        "KLK..KRK........",
        "KIK..KDK........",
        "KIIKKIDK........",
        ".KIDDDK.........",
    ],
    "evidence_bag": [
        "................",
        "...KKKKKKKKKK...",
        "..KppppppppppK..",
        "..KpooooooooPK..",
        "..KqooooooooqK..",
        "..KpqpqpqpqpqK..",
        "..KppppppppPPK..",
        "..KyyyyyyyyyyK..",
        "..KYYYYYYYYYjK..",
        "..KpttttttttPK..",
        "..KpttttttttPK..",
        "..KpttttttttPK..",
        "..KpppppppPPPK..",
        "..KPPPPPPPPPqK..",
        "..KqPqPqPqPqqK..",
        "...KKKKKKKKKK...",
    ],
    "evidence_bag_sealed": [
        "................",
        "................",
        "...KKKKKKKKKK...",
        "..KppppppppppK..",
        "..KpPPPPPPPPPK..",
        "..KyyyySSyyyyK..",
        "..KYYYSsSSYYjK..",
        "..KqqqSSSSqqqK..",
        "..KppppSSppPPK..",
        "..KpttttttttPK..",
        "..KpteeeteetPK..",
        "..KpttttttttPK..",
        "..KpteeeettPPK..",
        "..KPPPPPPPPPqK..",
        "..KqPqPqPqPqqK..",
        "...KKKKKKKKKK...",
    ],
    "evidence_bag_unsealed": [
        "................",
        "...KK....K......",
        "..KppK..KpK..K..",
        "..KpppKKpooKKpK.",
        "..KpooooooooPK..",
        "..KqoooooooopK..",
        "..KppqppqpqPPK..",
        "..KyyyyK.KyyyK..",
        "..KYYjK.qKYYjK..",
        "..KptSttttStPK..",
        "..KpttSttSttPK..",
        "..KptttSStttPK..",
        "..KpttSttSttPK..",
        "..KPtSttttStqK..",
        "..KqPqPqPqPqqK..",
        "...KKKKKKKKKK...",
    ],
}


def rgba(hexa):
    return tuple(int(hexa[i:i + 2], 16) for i in (0, 2, 4)) + (255,)


def dessin(lignes):
    assert len(lignes) == len(lignes[0]) and all(len(l) == len(lignes) for l in lignes), "grille non carrée"
    img = Image.new("RGBA", (len(lignes), len(lignes)), (0, 0, 0, 0))
    for y, ligne in enumerate(lignes):
        for x, c in enumerate(ligne):
            if c != ".":
                img.putpixel((x, y), rgba(COULEURS[c]))
    return img


def contourer(corps):
    """Les pixels donnés, entourés du contour sombre."""
    img = Image.new("RGBA", (16, 16), (0, 0, 0, 0))
    for y in range(16):
        for x in range(16):
            if (x, y) in corps:
                img.putpixel((x, y), rgba(COULEURS[corps[(x, y)]]))
            elif any(v in corps for v in ((x - 1, y), (x + 1, y), (x, y - 1), (x, y + 1))):
                img.putpixel((x, y), rgba(COULEURS["K"]))
    return img


def cle():
    """Une clé de fer forgé : anneau en haut à gauche, tige en diagonale, deux dents, un bout de ruban jaune."""
    corps = {}
    for x, y, c in ((2, 1, "L"), (3, 1, "L"), (4, 1, "L"), (1, 2, "L"), (5, 2, "I"), (1, 3, "L"), (5, 3, "D"),
                    (1, 4, "I"), (5, 4, "D"), (2, 5, "I"), (3, 5, "D"), (4, 5, "R")):
        corps[(x, y)] = c
    for i in range(5, 14):                  # la tige
        corps[(i, i)] = "L" if i % 4 else "I"
        if i < 13:
            corps[(i + 1, i)] = "I" if i % 3 else "D"
    for base in (13, 10):                   # les dents, perpendiculaires à la tige
        for k in range(1, 4 if base == 13 else 3):
            corps[(base - k, base + k)] = "I"
            corps[(base - k + 1, base + k)] = "D"
    for x, y, c in ((7, 5, "y"), (7, 6, "Y"), (8, 5, "Y"), (8, 6, "j"), (6, 7, "Y"), (5, 8, "j")):  # le ruban
        corps[(x, y)] = c
    return contourer({k: v for k, v in corps.items() if k[0] < 15 and k[1] < 15})


def matraque():
    """Le gourdin en diagonale (poignée en bas à gauche, comme tout objet tenu) : l'axe suit x + y = 15."""
    n = 16
    corps = {}
    for y in range(n):
        for x in range(n):
            le_long = x - y              # -13 (pommeau) à 11 (bout)
            travers = x + y - 15         # 0 sur l'axe
            if not -12 <= le_long <= 11:
                continue
            if le_long <= -4:            # poignée : fine, cuir enroulé
                if abs(travers) > 1:
                    continue
                c = "B" if (le_long // 2) % 2 else "b"
                if le_long <= -11:
                    c = "D"              # pommeau de fer
            else:                        # tête : plus épaisse, bois
                cercle = le_long in (2, 3, 8, 9)   # deux cercles de fer, qui dépassent du bois
                large = 1 if le_long <= 0 or le_long >= 11 else 2
                if abs(travers) > large + (1 if cercle else 0):
                    continue
                c = "w" if travers < 0 else ("W" if travers == 0 else "m")
                if cercle:
                    c = "L" if travers < 0 else ("I" if travers <= 1 else "D")
                    if le_long in (3, 9):
                        c = "I" if travers < 0 else "D"
                    if (le_long, travers) == (8, 1):
                        c = "R"                     # une tache de rouille
            corps[(x, y)] = c
    return contourer(corps)


ETOURDI = [
    "..................",
    "........KK........",
    ".......KyyK.......",
    "..KK..KKYYKK..KK..",
    ".KyyK.KyYYyK.KyyK.",
    ".KYYK..KKKK..KYYK.",
    "..KK..........KK..",
    "....KKKKKKKKKK....",
    "...KbbbbbbbbbbK...",
    "...KbhhhhhhhhbK...",
    "...KhKhKhhKhKhK...",
    "...KhhKhhhhKhhK...",
    "...KhKhKhhKhKhK...",
    "...KhhhhhhhhhhK...",
    "...KhhhKKKKhhhK...",
    "...KhhKhhhhKhhK...",
    "....KKKKKKKKKK....",
    "..................",
]


def main():
    sorties = {f"item/{nom}": dessin(lignes) for nom, lignes in OBJETS.items()}
    sorties["item/handcuffs_key"] = cle()
    sorties["item/police_baton"] = matraque()
    COULEURS["h"] = "e8b98c"
    sorties["mob_effect/stunned"] = dessin(ETOURDI)
    for chemin, img in sorties.items():
        img.save(ASSETS / f"{chemin}.png")
        print(ASSETS / f"{chemin}.png", img.size)


if __name__ == "__main__":
    main()
