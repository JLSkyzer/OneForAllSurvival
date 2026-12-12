#!/usr/bin/env python3
"""Génère les textures, les modèles et l'état de bloc du coffret électrique médical (lot M5, tâche 1).

Tout est dessiné ici, sans aucune ressource téléchargée, et reproductible. Style du lot : du matériel d'hôpital récupéré
et bricolé par l'ingénieur : boîtier métallique blanc cassé, bande vert d'eau, croix rouge, voyants.

    python tools/gen_textures_m5.py        écrit les PNG, les modèles et l'état du bloc
"""
import json
from pathlib import Path

from PIL import Image

ASSETS = Path(__file__).resolve().parent.parent / "src/main/resources/assets/oneforallsurvival"
MOD = "oneforallsurvival"

ETATS = ("stopped", "running", "no_power", "fault")
ROTATIONS = (("north", 0), ("east", 90), ("south", 180), ("west", 270))

BLANC = "E6ECEA"
BLANC_CLAIR = "F4F8F6"
BLANC_OMBRE = "C7D1CE"
METAL = "8E9F9B"
METAL_SOMBRE = "5E6E6A"
VERT_EAU = "6FB5A8"
VERT_EAU_SOMBRE = "4F8E82"
BLEU = "3F7FB5"
ROUGE = "C8281E"
ROUGE_SOMBRE = "8E1A12"
SUIE = "2A2624"
VOYANT = {
    "stopped": ("9AA6A2", "6F7B77"),
    "running": ("3BE06E", "BFFFD0"),
    "no_power": ("E0382B", "FF9C8F"),
    "fault": ("E0382B", "FF9C8F"),
}


def hexa(texte, alpha=255):
    return tuple(int(texte[i:i + 2], 16) for i in (0, 2, 4)) + (alpha,)


def toile(couleur=None):
    return Image.new("RGBA", (16, 16), hexa(couleur) if couleur else (0, 0, 0, 0))


def point(img, x, y, couleur):
    if 0 <= x < 16 and 0 <= y < 16:
        img.putpixel((x, y), hexa(couleur))


def rect(img, x0, y0, x1, y1, couleur):
    for y in range(y0, y1 + 1):
        for x in range(x0, x1 + 1):
            point(img, x, y, couleur)


def cadre(img):
    """Le boîtier : liseré métal sombre, arête claire en haut et à gauche, rivets aux angles."""
    rect(img, 0, 0, 15, 15, METAL_SOMBRE)
    rect(img, 1, 1, 14, 14, BLANC)
    rect(img, 1, 1, 14, 1, BLANC_CLAIR)
    rect(img, 1, 1, 1, 14, BLANC_CLAIR)
    rect(img, 14, 2, 14, 14, BLANC_OMBRE)
    rect(img, 2, 14, 14, 14, BLANC_OMBRE)
    for x, y in ((2, 2), (13, 2), (2, 13), (13, 13)):
        point(img, x, y, METAL)


def croix(img, cx, cy, grande=True):
    """Croix rouge, bras de deux pixels, avec son ombre."""
    demi = 3 if grande else 2
    rect(img, cx - 1, cy - demi, cx, cy + demi - 1, ROUGE)
    rect(img, cx - demi, cy - 1, cx + demi - 1, cy, ROUGE)
    # Un côté plus sombre, en bas et à droite, pour donner du relief.
    rect(img, cx, cy - demi, cx, cy + demi - 1, ROUGE_SOMBRE)
    rect(img, cx - demi, cy, cx + demi - 1, cy, ROUGE_SOMBRE)


def face(etat):
    img = toile()
    cadre(img)
    croix(img, 8, 5)
    # La bande vert d'eau, comme sur le matériel de la clinique.
    rect(img, 2, 9, 13, 10, VERT_EAU)
    rect(img, 2, 10, 13, 10, VERT_EAU_SOMBRE)
    # Trois voyants : le premier dit l'état, les autres restent éteints (réserve, charge).
    principal, reflet = VOYANT[etat]
    rect(img, 3, 12, 4, 13, principal)
    if etat != "stopped":
        point(img, 3, 12, reflet)
    for x in (6, 8):
        rect(img, x, 12, x + 1, 13, METAL)
    # Un petit afficheur bleu à droite : éteint à l'arrêt, plein en marche.
    rect(img, 11, 12, 12, 13, BLEU if etat == "running" else METAL_SOMBRE)
    if etat == "no_power":
        # Rien n'arrive : l'afficheur est noir, la bande se ternit.
        rect(img, 2, 9, 13, 9, VERT_EAU_SOMBRE)
    if etat == "fault":
        # Une panne : trace de suie au coin, fissure sur la croix.
        for x, y in ((12, 2), (13, 2), (13, 3), (12, 3), (13, 4), (11, 2), (12, 4)):
            point(img, x, y, SUIE)
        for x, y in ((7, 3), (8, 4), (8, 5), (7, 6)):
            point(img, x, y, SUIE)
        rect(img, 2, 9, 13, 10, METAL)
    return img


def flanc():
    img = toile()
    cadre(img)
    rect(img, 2, 9, 13, 10, VERT_EAU)
    rect(img, 2, 10, 13, 10, VERT_EAU_SOMBRE)
    # Des fentes d'aération.
    for y in (3, 5, 7):
        rect(img, 4, y, 11, y, METAL)
    return img


def dessus():
    img = toile()
    cadre(img)
    # Plaque vissée et grille d'aération.
    rect(img, 3, 3, 12, 12, BLANC_CLAIR)
    rect(img, 3, 12, 12, 12, BLANC_OMBRE)
    for x in range(4, 12, 2):
        rect(img, x, 4, x, 11, METAL)
    croix(img, 8, 8, grande=False)
    return img


FILM = "1B2B3A"
FILM_CLAIR = "2C4358"
OS = "DCE8EE"
OS_OMBRE = "9FB4C0"


def cliche():
    """Le cliché : une plaque de film sombre à coin coupé, un squelette en négatif, une marque rouge sur un os."""
    img = toile()
    rect(img, 2, 1, 13, 14, METAL_SOMBRE)
    rect(img, 3, 2, 12, 13, FILM)
    rect(img, 3, 2, 12, 2, FILM_CLAIR)
    rect(img, 3, 2, 3, 13, FILM_CLAIR)
    # Le coin coupé, en haut à droite, comme sur un vrai film.
    for x, y in ((13, 1), (12, 1), (13, 2)):
        img.putpixel((x, y), (0, 0, 0, 0))
    for x, y in ((11, 1), (12, 2), (13, 3)):
        point(img, x, y, METAL_SOMBRE)
    # Colonne, côtes, bassin : un squelette de deux couleurs.
    rect(img, 7, 3, 8, 12, OS)
    rect(img, 8, 3, 8, 12, OS_OMBRE)
    for y in (4, 6, 8):
        rect(img, 5, y, 10, y, OS)
        point(img, 10, y, OS_OMBRE)
    rect(img, 5, 11, 10, 11, OS)
    rect(img, 4, 12, 11, 12, OS_OMBRE)
    # La marque d'une fracture : un petit trait rouge en travers d'un os.
    rect(img, 9, 7, 11, 7, ROUGE)
    point(img, 10, 6, ROUGE)
    point(img, 10, 8, ROUGE_SOMBRE)
    return img


def ecrire_png(chemin, img):
    chemin.parent.mkdir(parents=True, exist_ok=True)
    img.save(chemin)


def ecrire_json(chemin, contenu):
    chemin.parent.mkdir(parents=True, exist_ok=True)
    chemin.write_text(json.dumps(contenu, indent=2) + "\n", encoding="utf-8")


def main():
    textures = ASSETS / "textures/block"
    ecrire_png(textures / "medical_cabinet_side.png", flanc())
    ecrire_png(textures / "medical_cabinet_top.png", dessus())
    for etat in ETATS:
        ecrire_png(textures / f"medical_cabinet_front_{etat}.png", face(etat))
        ecrire_json(ASSETS / f"models/block/medical_cabinet_{etat}.json", {
            "parent": "minecraft:block/orientable",
            "textures": {
                "particle": f"{MOD}:block/medical_cabinet_side",
                "front": f"{MOD}:block/medical_cabinet_front_{etat}",
                "side": f"{MOD}:block/medical_cabinet_side",
                "top": f"{MOD}:block/medical_cabinet_top",
            },
        })
    variantes = {}
    for etat in ETATS:
        for nom, angle in ROTATIONS:
            valeur = {"model": f"{MOD}:block/medical_cabinet_{etat}"}
            if angle:
                valeur["y"] = angle
            variantes[f"facing={nom},state={etat}"] = valeur
    ecrire_json(ASSETS / "blockstates/medical_cabinet.json", {"variants": variantes})
    ecrire_json(ASSETS / "models/item/medical_cabinet.json", {"parent": f"{MOD}:block/medical_cabinet_stopped"})
    # Le cliché de radiographie (tâche 4).
    ecrire_png(ASSETS / "textures/item/cliche.png", cliche())
    ecrire_json(ASSETS / "models/item/cliche.json", {
        "parent": "minecraft:item/generated",
        "textures": {"layer0": f"{MOD}:item/cliche"},
    })


if __name__ == "__main__":
    main()
