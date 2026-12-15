#!/usr/bin/env python3
"""Génère les textures, les modèles et l'état de bloc du lot D de l'agriculteur : le contrôleur de serre.

Même palette et même style que les lots 2 à 5 : du matériel de survie monté avec ce qu'on a récupéré, bois raboté, toile de
jute, ficelle, laiton terni. Le contrôleur est une caisse de bois cerclée de fer, une petite cloche de verre dessus pour
voir la plante à l'intérieur, et un voyant. Aucune ressource téléchargée : tout est dessiné ici, pixel par pixel.

    python tools/gen_textures_d1.py                  écrit les PNG, les modèles et l'état de bloc
    python tools/gen_textures_d1.py --planche X.png  écrit aussi une planche de contrôle agrandie
"""
import gen_textures_lot5 as lot5

base = lot5.base
lot2 = lot5.lot2
MOD, ASSETS = lot5.MOD, lot5.ASSETS
toile, rect, px, image = lot5.toile, lot5.rect, lot5.px, lot5.image
VOYANTS, ETATS, ROTATIONS = lot5.VOYANTS, lot5.ETATS, lot5.ROTATIONS
png, modele, objet = lot5.png, lot5.modele, lot5.objet

lot2.PALETTE.update({
    "J": (38, 92, 50),  # feuille sombre
    "j": (66, 138, 66),  # feuille
    "m": (88, 60, 38),  # terre
    "k": (216, 192, 112),  # paille
    "O": (252, 244, 196),  # lueur
})


def cadre(t):
    """Le liseré noir, puis un cadre de bois raboté (clair en haut à gauche) cerclé de fer aux quatre coins."""
    rect(t, 0, 0, 15, 15, "K")
    rect(t, 1, 1, 14, 14, "N")
    rect(t, 1, 1, 14, 1, "M")
    rect(t, 1, 1, 1, 14, "M")
    rect(t, 14, 2, 14, 14, "n")
    rect(t, 2, 14, 14, 14, "n")
    for x, y in ((1, 1), (14, 1), (1, 14), (14, 14), (2, 2), (13, 2), (2, 13), (13, 13)):
        px(t, x, y, "d")


def plant(t, x, y, bonne):
    """Un plant : tige et deux feuilles, sur de la terre. Fané si la machine est en panne."""
    rect(t, x - 3, y + 3, x + 3, y + 3, "m")
    px(t, x, y + 2, "J")
    px(t, x, y + 1, "J")
    if bonne:
        for dx, dy in ((-1, 0), (-2, -1), (1, 0), (2, -1), (0, -1), (0, -2)):
            px(t, x + dx, y + dy, "j")
        px(t, x - 2, y - 1, "G")
        px(t, x + 2, y - 1, "G")
    else:
        for dx, dy in ((-1, 1), (-2, 2), (1, 1), (2, 2)):
            px(t, x + dx, y + dy, "T")


def face(voyant, etat):
    t = toile("N")
    cadre(t)
    # La vitre sur l'intérieur : liseré noir, fond sombre, lueur quand ça marche.
    rect(t, 3, 3, 12, 9, "K")
    fond = {"running": "u", "stopped": "T", "no_power": "t", "fault": "x"}[etat]
    rect(t, 4, 4, 11, 8, fond)
    if etat == "running":
        rect(t, 4, 4, 11, 4, "O")
    plant(t, 7, 5, etat != "fault")
    if etat == "fault":
        for x, y in ((5, 4), (6, 5), (7, 6), (9, 5), (10, 7)):
            px(t, x, y, "l")
    else:
        for x, y in ((4, 4), (5, 4), (4, 5)):
            px(t, x, y, "a")
    # Les fentes d'aération et le voyant, comme sur les autres machines.
    rect(t, 3, 11, 8, 11, "K")
    rect(t, 3, 12, 8, 12, "n")
    lot5.lampe(t, 10, 11, voyant)
    return t


def cote():
    t = toile("N")
    cadre(t)
    # Des planches posées en travers, une étiquette de sac de graines clouée, une ficelle nouée.
    rect(t, 2, 6, 13, 6, "n")
    rect(t, 2, 11, 13, 11, "n")
    rect(t, 4, 3, 9, 5, "k")
    rect(t, 4, 3, 9, 3, "u")
    for x, y in ((5, 4), (7, 4), (8, 5)):
        px(t, x, y, "J")
    px(t, 4, 3, "K")
    rect(t, 10, 7, 10, 10, "T")
    px(t, 10, 11, "u")
    return t


def dessus():
    t = toile("M")
    rect(t, 0, 0, 15, 15, "K")
    rect(t, 1, 1, 14, 14, "M")
    rect(t, 14, 2, 14, 14, "n")
    rect(t, 2, 14, 14, 14, "n")
    for y in (4, 7, 10):
        rect(t, 2, y, 13, y, "n")
    # Le socle de la cloche : cadre de fer, au centre.
    rect(t, 3, 3, 12, 12, "d")
    rect(t, 4, 4, 11, 11, "N")
    rect(t, 5, 5, 10, 10, "a")
    rect(t, 6, 6, 9, 9, "A")
    px(t, 6, 6, "w")
    return t


def dessous():
    t = toile("n")
    rect(t, 0, 0, 15, 15, "K")
    rect(t, 1, 1, 14, 14, "n")
    for y in (4, 8, 12):
        rect(t, 2, y, 13, y, "K")
    return t


def verre():
    """La cloche : presque transparente, des montants et un reflet."""
    t = toile(".")
    rect(t, 0, 0, 15, 0, "d")
    rect(t, 0, 15, 15, 15, "d")
    rect(t, 0, 0, 0, 15, "d")
    rect(t, 15, 0, 15, 15, "d")
    for x, y in ((2, 2), (3, 2), (2, 3), (2, 4), (3, 3)):
        px(t, x, y, "a")
    px(t, 12, 12, "A")
    px(t, 11, 13, "A")
    return t


def cloche_dessus():
    t = toile("a")
    rect(t, 0, 0, 15, 15, "d")
    rect(t, 1, 1, 14, 14, "a")
    rect(t, 7, 1, 8, 14, "A")
    rect(t, 1, 7, 14, 8, "A")
    return t


def modele_bloc(etat):
    return {
        "render_type": "minecraft:cutout",
        "textures": {
            "particle": f"{MOD}:block/greenhouse_controller_side",
            "front": f"{MOD}:block/greenhouse_controller_front_{etat}",
            "side": f"{MOD}:block/greenhouse_controller_side",
            "top": f"{MOD}:block/greenhouse_controller_top",
            "bottom": f"{MOD}:block/greenhouse_controller_bottom",
            "glass": f"{MOD}:block/greenhouse_controller_glass",
            "glass_top": f"{MOD}:block/greenhouse_controller_glass_top",
        },
        "elements": [
            {"from": [0, 0, 0], "to": [16, 12, 16], "faces": {
                "north": {"uv": [0, 4, 16, 16], "texture": "#front", "cullface": "north"},
                "south": {"uv": [0, 4, 16, 16], "texture": "#side", "cullface": "south"},
                "east": {"uv": [0, 4, 16, 16], "texture": "#side", "cullface": "east"},
                "west": {"uv": [0, 4, 16, 16], "texture": "#side", "cullface": "west"},
                "up": {"uv": [0, 0, 16, 16], "texture": "#top"},
                "down": {"uv": [0, 0, 16, 16], "texture": "#bottom", "cullface": "down"}}},
            {"from": [3, 12, 3], "to": [13, 16, 13], "faces": {
                "north": {"uv": [3, 0, 13, 4], "texture": "#glass"},
                "south": {"uv": [3, 0, 13, 4], "texture": "#glass"},
                "east": {"uv": [3, 0, 13, 4], "texture": "#glass"},
                "west": {"uv": [3, 0, 13, 4], "texture": "#glass"},
                "up": {"uv": [3, 3, 13, 13], "texture": "#glass_top"}}},
        ],
    }


def ecrire_tout():
    nom = "greenhouse_controller"
    for etat, voyant in VOYANTS.items():
        png(f"{nom}_front_{etat}", face(voyant, etat))
        modele(f"{nom}_{etat}", modele_bloc(etat))
    png(f"{nom}_side", cote())
    png(f"{nom}_top", dessus())
    png(f"{nom}_bottom", dessous())
    png(f"{nom}_glass", verre())
    png(f"{nom}_glass_top", cloche_dessus())
    objet(nom, f"{MOD}:block/{nom}_running")
    variantes = {}
    for direction, rotation in ROTATIONS:
        for etat in ETATS:
            m = {"model": f"{MOD}:block/{nom}_{etat}"}
            if rotation:
                m["y"] = rotation
            variantes[f"facing={direction},state={etat}"] = m
    lot2.ecrire_json({"variants": variantes}, ASSETS / f"blockstates/{nom}.json")


def planche(chemin):
    from PIL import Image

    ech = 8
    pas = 16 * ech + 8
    toiles = [face(v, e) for e, v in VOYANTS.items()] + [cote(), dessus(), dessous(), verre(), cloche_dessus()]
    img = Image.new("RGBA", (pas * len(toiles) + 8, pas + 8), (139, 139, 139, 255))
    for i, t in enumerate(toiles):
        img.alpha_composite(image(t).resize((16 * ech, 16 * ech), Image.NEAREST), (6 + i * pas, 6))
    chemin.parent.mkdir(parents=True, exist_ok=True)
    img.save(chemin)


if __name__ == "__main__":
    import argparse
    from pathlib import Path

    arguments = argparse.ArgumentParser(description=__doc__)
    arguments.add_argument("--planche", type=Path, help="écrit aussi une planche de contrôle agrandie")
    options = arguments.parse_args()
    ecrire_tout()
    if options.planche:
        planche(options.planche)
