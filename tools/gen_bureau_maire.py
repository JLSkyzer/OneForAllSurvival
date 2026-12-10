#!/usr/bin/env python3
"""Textures et modèle du bureau du maire (lot maire M2, tâche 6) : un bureau de récupération (plateau de planches,
caisson à tiroirs, panneau latéral, fond), avec un sous-main, un registre, un tampon et un petit drapeau. Dessinés
ici pixel par pixel, sans ressource téléchargée, reproductibles. L'identifiant reste ``treasury``.

    python tools/gen_bureau_maire.py

Le modèle est écrit face au nord : le nord est le côté des tiroirs, tourné vers qui pose le bloc. La forme du bloc
(``TreasuryShape``) reprend les mêmes boîtes ; ``TreasuryShapeTest`` vérifie qu'elles ne s'écartent pas.
"""
import json
import random
from pathlib import Path

from PIL import Image

RACINE = Path(__file__).resolve().parent.parent / "src/main/resources/assets/oneforallsurvival"
TEXTURES = RACINE / "textures/block"


def rvb(h):
    return tuple(int(h[i:i + 2], 16) for i in (0, 2, 4)) + (255,)


def nuance(couleur, ecart):
    return tuple(max(0, min(255, c + ecart)) for c in couleur[:3]) + (255,)


def planches(horizontales, teintes, graine):
    """Seize pixels de planches de récupération : teintes dépareillées, joints sombres, veines et clous."""
    hasard = random.Random(graine)
    image = Image.new("RGBA", (16, 16))
    pixels = image.load()
    for a in range(16):
        planche = a // 4
        base = rvb(teintes[planche % len(teintes)])
        for b in range(16):
            couleur = nuance(base, hasard.choice((-7, -3, 0, 0, 0, 4)))
            if a % 4 == 3:
                couleur = nuance(base, -34)
            elif a % 4 == 0:
                couleur = nuance(couleur, 12)
            x, y = (b, a) if horizontales else (a, b)
            pixels[x, y] = couleur
        # une veine par planche, et le joint en bout
        veine = planche * 4 + 1 + hasard.randrange(2)
        debut = hasard.randrange(9)
        for b in range(debut, debut + 6):
            x, y = (b, veine) if horizontales else (veine, b)
            pixels[x, y] = nuance(base, -18)
        for b in (1, 14):
            x, y = (b, planche * 4 + 1) if horizontales else (planche * 4 + 1, b)
            pixels[x, y] = rvb("6d6a64")
    return image


def dessus():
    image = planches(True, ("8a5f36", "7c5430", "93673c", "775030"), 11)
    pixels = image.load()
    for x, y in ((12, 3), (13, 3), (11, 4), (14, 4), (11, 5), (14, 5), (12, 6), (13, 6)):
        pixels[x, y] = nuance(pixels[x, y], -26)  # un rond de tasse
    return image


def cotes():
    image = planches(False, ("6f4a2c", "7b5432", "5f6a52", "684528"), 23)
    pixels = image.load()
    for x in range(16):
        pixels[x, 8] = rvb("55514b")  # un feuillard cloué en travers
        pixels[x, 9] = rvb("3d3a35")
    for x in (2, 6, 10, 13):
        pixels[x, 8] = rvb("a19c92")
    return image


def facade():
    """Le caisson vu de face : 5 pixels de large sur 10 de haut (u 0-5, v 0-10), trois tiroirs dépareillés."""
    image = planches(False, ("6f4a2c", "684528", "7b5432", "5f4026"), 31)
    pixels = image.load()
    tiroirs = ((0, 3, "8a5f36"), (3, 6, "7d5634"), (6, 10, "6b7457"))
    for haut, bas, teinte in tiroirs:
        base = rvb(teinte)
        for y in range(haut, bas):
            for x in range(5):
                bord = x in (0, 4) or y in (haut, bas - 1)
                pixels[x, y] = nuance(base, -38 if bord else (8 if y == haut + 1 else 0))
        milieu = (haut + bas) // 2 if bas - haut > 3 else haut + 1
        pixels[2, milieu] = rvb("e9c06e")  # la poignée de laiton
        pixels[1, milieu] = rvb("c8963c")
        pixels[3, milieu] = rvb("7a5519")
    return image


def objets():
    """Planche des objets posés : feutre (0,0), cuir (8,0), pages (8,6), bois du tampon (0,8), gomme (4,8),
    toile du drapeau (0,12), métal du mât (14,0)."""
    image = Image.new("RGBA", (16, 16), (0, 0, 0, 0))
    pixels = image.load()

    def remplir(x0, y0, x1, y1, teinte):
        for y in range(y0, y1):
            for x in range(x0, x1):
                pixels[x, y] = rvb(teinte)

    remplir(0, 0, 8, 7, "2f5a3c")  # sous-main : feutre vert, coins de cuir, une feuille
    for x, y in ((0, 0), (1, 0), (0, 1), (7, 0), (6, 0), (7, 1), (0, 6), (1, 6), (0, 5), (7, 6), (6, 6), (7, 5)):
        pixels[x, y] = rvb("4a2f22")
    remplir(2, 1, 6, 6, "e8e0c8")
    for y in (2, 4):
        for x in range(3, 5):
            pixels[x, y] = rvb("6e6659")
    remplir(8, 0, 14, 6, "8f2f28")  # le registre : cuir rouge, dos sombre, titre de laiton
    remplir(8, 0, 9, 6, "5c1d19")
    for x in range(10, 13):
        pixels[x, 2] = rvb("e9c06e")
    for x, y in ((9, 0), (13, 0), (9, 5), (13, 5)):
        pixels[x, y] = rvb("c8963c")
    remplir(8, 6, 14, 8, "e8e0c8")  # la tranche
    for x in range(8, 14):
        pixels[x, 7] = rvb("c9bfa3")
    remplir(0, 8, 4, 12, "a9733f")  # le tampon
    for x in range(4):
        pixels[x, 8] = rvb("cf9a5c")
        pixels[x, 11] = rvb("7a4f2a")
    remplir(4, 8, 8, 10, "26232a")
    remplir(0, 12, 4, 15, "2e5d8f")  # le drapeau de la ville : bleu, bande claire, un point de laiton
    remplir(0, 13, 4, 14, "e8e0c8")
    pixels[1, 13] = rvb("c8963c")
    remplir(14, 0, 16, 8, "9499a3")
    for y in range(8):
        pixels[14, y] = rvb("d3d6dc")
    return image


def boite(de, a, faces):
    """Un élément : ``faces`` donne (texture, uv) par face, ``None`` pour une face jamais vue."""
    element = {"from": list(de), "to": list(a), "faces": {}}
    for nom, face in faces.items():
        if face is None:
            continue
        texture, uv = face
        decrite = {"texture": "#" + texture, "uv": list(uv)}
        bord = {"down": de[1] == 0, "up": a[1] == 16, "north": de[2] == 0, "south": a[2] == 16,
                "west": de[0] == 0, "east": a[0] == 16}[nom]
        if bord:
            decrite["cullface"] = nom
        element["faces"][nom] = decrite
    return element


def entier(texture, de, a):
    """Les six faces d'une boîte de bois, avec les coordonnées de texture de sa propre taille."""
    x0, y0, z0 = de
    x1, y1, z1 = a
    uv = {"north": (16 - x1, 16 - y1, 16 - x0, 16 - y0), "south": (x0, 16 - y1, x1, 16 - y0),
          "west": (z0, 16 - y1, z1, 16 - y0), "east": (16 - z1, 16 - y1, 16 - z0, 16 - y0),
          "up": (x0, z0, x1, z1), "down": (x0, 16 - z1, x1, 16 - z0)}
    return boite(de, a, {nom: (texture, u) for nom, u in uv.items()})


def uni(de, a, uv, dessus_=None):
    faces = {nom: ("items", uv) for nom in ("north", "south", "west", "east", "down", "up")}
    if dessus_ is not None:
        faces["up"] = ("items", dessus_)
    return boite(de, a, faces)


def modele():
    plateau = entier("side", (0, 10, 0), (16, 12, 16))
    plateau["faces"]["up"]["texture"] = "#top"
    plateau["faces"]["down"]["texture"] = "#top"
    caisson = entier("side", (10, 0, 1), (15, 10, 15))
    caisson["faces"]["north"] = {"texture": "#front", "uv": [0, 0, 5, 10]}
    del caisson["faces"]["up"]
    panneau = entier("side", (1, 0, 1), (3, 10, 15))
    del panneau["faces"]["up"]
    fond = entier("side", (3, 3, 12), (10, 10, 13))
    for face in ("up", "west", "east"):
        del fond["faces"][face]
    sous_main = uni((4, 12, 2), (12, 12.25, 9), (0, 6, 8, 7), dessus_=(0, 0, 8, 7))
    del sous_main["faces"]["down"]
    registre = uni((10, 12, 9), (15, 13.5, 15), (8, 6, 14, 8), dessus_=(8, 0, 14, 6))
    registre["faces"]["west"]["uv"] = [8, 0, 9, 2]
    del registre["faces"]["down"]
    base = uni((2, 12, 10), (5, 13, 13), (4, 8, 7, 9), dessus_=(0, 8, 3, 11))
    del base["faces"]["down"]
    manche = uni((3, 13, 11), (4, 15, 12), (0, 8, 1, 10), dessus_=(1, 8, 2, 9))
    del manche["faces"]["down"]
    mat = uni((7, 12, 13), (7.5, 16, 13.5), (14, 0, 14.5, 4), dessus_=(14, 0, 14.5, 0.5))
    del mat["faces"]["down"]
    toile = uni((3.5, 13.5, 13.1), (7, 16, 13.4), (0, 12, 3.5, 14.5), dessus_=(0, 12, 3.5, 12.3))
    return {
        "parent": "minecraft:block/block",
        "textures": {
            "front": "oneforallsurvival:block/treasury_front",
            "side": "oneforallsurvival:block/treasury_side",
            "top": "oneforallsurvival:block/treasury_top",
            "items": "oneforallsurvival:block/treasury_items",
            "particle": "oneforallsurvival:block/treasury_side",
        },
        "elements": [plateau, caisson, panneau, fond, sous_main, registre, base, manche, mat, toile],
    }


def main():
    TEXTURES.mkdir(parents=True, exist_ok=True)
    for nom, image in (("top", dessus()), ("side", cotes()), ("front", facade()), ("items", objets())):
        image.save(TEXTURES / f"treasury_{nom}.png")
    chemin = RACINE / "models/block/treasury.json"
    chemin.write_text(json.dumps(modele(), indent=1) + "\n", encoding="utf-8", newline="\n")
    print("bureau du maire : 4 textures et le modèle écrits")


if __name__ == "__main__":
    main()
