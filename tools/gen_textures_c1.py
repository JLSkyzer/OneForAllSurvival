#!/usr/bin/env python3
"""Génère les visuels du lot C de l'agriculteur : tonneau de fermentation, presse à fromage, meule et portions, produits.

Tout est dessiné ici, sans aucune ressource téléchargée, et reproductible (graines fixes). Style : une cave de ferme
bricolée : douelles de bois clair, cerclages de fer, toile et paille ; fromage jaune pâle, ambre, orange cuit.

    python tools/gen_textures_c1.py            écrit les PNG, les modèles et les états de blocs
"""
import json
import random
import sys
from pathlib import Path

sys.path.insert(0, str(Path(__file__).resolve().parent))
from gen_textures_a1 import ASSETS, MOD, bruit, dessin, ecrire_json, ecrire_png, image, point, rect  # noqa: E402

DOUELLE, DOUELLE_OMBRE, DOUELLE_CLAIR = "C9A66B", "9C7B45", "DCBC82"
FER, FER_CLAIR, FER_OMBRE = "6E6A64", "8B8780", "45423D"


# ---------------------------------------------------------------------------------------------------
# Tonneau
# ---------------------------------------------------------------------------------------------------
def tonneau_flanc():
    img = image(couleur=DOUELLE)
    h = random.Random(5101)
    for x in range(16):
        c = h.choice((DOUELLE, DOUELLE_CLAIR, "C2A065"))
        rect(img, x, 0, x, 15, c)
        if x % 4 == 0:
            rect(img, x, 0, x, 15, DOUELLE_OMBRE)
    for y in (2, 3, 12, 13):
        rect(img, 0, y, 15, y, FER if y in (2, 12) else FER_CLAIR)
    rect(img, 0, 2, 15, 2, FER_OMBRE)
    rect(img, 0, 13, 15, 13, FER_OMBRE)
    return bruit(img, 5102, 2)


def tonneau_dessus(etat):
    img = image(couleur=DOUELLE_OMBRE)
    rect(img, 1, 1, 14, 14, DOUELLE)
    rect(img, 0, 0, 15, 0, FER)
    rect(img, 0, 15, 15, 15, FER)
    rect(img, 0, 0, 0, 15, FER)
    rect(img, 15, 0, 15, 15, FER)
    if etat == "idle":
        # Ouvert : l'intérieur sombre, le fond du tonneau.
        rect(img, 2, 2, 13, 13, "3A2A18")
        rect(img, 3, 3, 12, 12, "2A1D10")
    else:
        # Couvercle : planches et une pierre-poids.
        h = random.Random(5103)
        for y in range(2, 14):
            rect(img, 2, y, 13, y, h.choice((DOUELLE, DOUELLE_CLAIR, "C2A065")))
        for y in (5, 9):
            rect(img, 2, y, 13, y, DOUELLE_OMBRE)
        rect(img, 6, 6, 9, 9, "8D8A84")
        rect(img, 6, 6, 9, 6, "A9A69F")
        if etat == "ready":
            # Prêt : une brindille de paille glissée sous la ficelle, et un liseré vert feuille.
            rect(img, 2, 2, 13, 2, "6FA03F")
            rect(img, 2, 13, 13, 13, "6FA03F")
    return bruit(img, 5104, 2)


def tonneau_fond():
    img = image(couleur=DOUELLE_OMBRE)
    rect(img, 1, 1, 14, 14, DOUELLE)
    rect(img, 0, 0, 15, 0, FER)
    rect(img, 0, 15, 15, 15, FER)
    return bruit(img, 5105, 2)


# ---------------------------------------------------------------------------------------------------
# Presse
# ---------------------------------------------------------------------------------------------------
def presse_bois():
    img = image(couleur="B88F54")
    h = random.Random(5201)
    for y in range(0, 16, 4):
        rect(img, 0, y, 15, y, "8A6A3C")
        rect(img, 0, y + 1, 15, y + 1, "C9A66B")
    for _ in range(8):
        x, y = h.randrange(14), h.randrange(16)
        if y % 4 > 1:
            rect(img, x, y, x + h.randint(1, 3), y, "8A6A3C")
    return bruit(img, 5202, 3)


def presse_fer():
    img = image(couleur=FER)
    for y in range(0, 16, 3):
        rect(img, 0, y, 15, y, FER_CLAIR)
        rect(img, 0, y + 1, 15, y + 1, FER_OMBRE)
    return bruit(img, 5203, 2)


def presse_plateau():
    img = image(couleur="D2B584")
    rect(img, 0, 0, 15, 0, "8A6A3C")
    rect(img, 0, 15, 15, 15, "8A6A3C")
    rect(img, 0, 0, 0, 15, "8A6A3C")
    rect(img, 15, 0, 15, 15, "8A6A3C")
    for x in range(3, 14, 3):
        rect(img, x, 1, x, 14, "C2A065")
    return bruit(img, 5204, 2)


# ---------------------------------------------------------------------------------------------------
# Meule
# ---------------------------------------------------------------------------------------------------
ETAGES = {
    "young": {"pate": "F2E3A2", "pate2": "E8D58A", "croute": "D9C474", "trous": "CDB868"},
    "aged": {"pate": "E8C45E", "pate2": "DDB347", "croute": "B9893A", "trous": "C79A38"},
    "old": {"pate": "D98F2E", "pate2": "C77B22", "croute": "8E5418", "trous": "A8641B"},
}


def meule_dessus(e):
    c = ETAGES[e]
    img = image(couleur=c["croute"])
    rect(img, 1, 1, 14, 14, c["pate"])
    h = random.Random(5301)
    for _ in range(9):
        x, y = h.randrange(2, 13), h.randrange(2, 13)
        point(img, x, y, c["pate2"])
        point(img, x + 1, y, c["pate2"])
    return bruit(img, 5302, 2)


def meule_flanc(e):
    c = ETAGES[e]
    img = image(couleur=c["croute"])
    rect(img, 0, 3, 15, 12, c["croute"])
    h = random.Random(5303)
    for x in range(16):
        rect(img, x, 4, x, 11, h.choice((c["croute"], c["pate2"], c["croute"])))
    rect(img, 0, 0, 15, 2, c["pate"])
    return bruit(img, 5304, 2)


def meule_coupe(e):
    c = ETAGES[e]
    img = image(couleur=c["pate"])
    rect(img, 0, 0, 15, 15, c["pate"])
    h = random.Random(5305)
    for _ in range(7):
        x, y = h.randrange(1, 14), h.randrange(1, 14)
        rect(img, x, y, x + 1, y + 1, c["trous"])
    rect(img, 0, 0, 15, 0, c["croute"])
    rect(img, 0, 15, 15, 15, c["croute"])
    return bruit(img, 5306, 2)


# ---------------------------------------------------------------------------------------------------
# Objets (16 × 16)
# ---------------------------------------------------------------------------------------------------
def bouteille(liquide, ombre, bouchon="9A6A3A", verre="BFD8D2"):
    return dessin([
        "................",
        "......bbbb......",
        "......bbbb......",
        ".......gg.......",
        ".......gg.......",
        "......gggg......",
        ".....gllllg.....",
        ".....gllllg.....",
        ".....gllllg.....",
        ".....glssLg.....",
        ".....gllllg.....",
        ".....gllllg.....",
        ".....gllllg.....",
        ".....gssssg.....",
        "......gggg......",
        "................",
    ], {"b": bouchon, "g": verre, "l": liquide, "s": ombre, "L": liquide})


def bocal(contenu, ombre, clair):
    return dessin([
        "................",
        "....cccccccc....",
        "....cccccccc....",
        "....gggggggg....",
        "...gaaaaaaaag...",
        "...gaoccoaooa...",
        "...gaococoaoa...",
        "...gacoocaoca...",
        "...gaooaococa...",
        "...gaocooaoca...",
        "...gaaaaaaaag...",
        "...gssssssssg...",
        "....gggggggg....",
        "................",
        "................",
        "................",
    ], {"c": "9A6A3A", "g": "BFD8D2", "a": ombre, "o": contenu, "s": ombre})


def caille():
    return dessin([
        "................",
        "................",
        "......wwww......",
        "....wwWWWWww....",
        "...wWWWWWWWWw...",
        "...wWWwWWWWWw...",
        "..wWWWWWWwWWWw..",
        "..wWWWWWWWWWWw..",
        "..wWwWWWWWWWWw..",
        "..wWWWWWWWwWWw..",
        "...wWWWWWWWWw...",
        "....wwWWWWww....",
        "......wwww......",
        "..........f.....",
        "................",
        "................",
    ], {"w": "CFC8B4", "W": "F5F1E6", "f": "A89F82"})


def portion(e):
    c = ETAGES[e]
    return dessin([
        "................",
        "................",
        "................",
        ".............rr.",
        "..........rrppr.",
        "......rrrrppppr.",
        "...rrrppppppppr.",
        "..rpppppppppppr.",
        "..rppoppppppppr.",
        "..rpppppppopppr.",
        "..rrrrrrrrrrrrr.",
        "................",
        "................",
        "................",
        "................",
        "................",
    ], {"r": c["croute"], "p": c["pate"], "o": c["trous"]})


OBJETS = {
    "berry_wine": lambda: bouteille("8A1F44", "5C122B"),
    "vinegar": lambda: bouteille("C98A2E", "8A5A16", bouchon="6E4A22", verre="CFE0DA"),
    "sauerkraut": lambda: bocal("E6EBC2", "B8C08A", "F1F4DA"),
    "brined_vegetables": lambda: bocal("D98A3A", "8E8A3A", "E9B26E"),
    "curd": caille,
    "young_cheese": lambda: portion("young"),
    "aged_cheese": lambda: portion("aged"),
    "old_cheese": lambda: portion("old"),
}


# ---------------------------------------------------------------------------------------------------
# Modèles
# ---------------------------------------------------------------------------------------------------
def cube(nom, de, a, faces):
    return {"name": nom, "from": list(de), "to": list(a),
            "faces": {f: {"texture": t, **({"cullface": "down"} if f == "down" and de[1] == 0 else {})}
                      for f, t in faces.items()}}


def faces6(haut, flanc, bas):
    return {"north": flanc, "south": flanc, "east": flanc, "west": flanc, "up": haut, "down": bas}


def modele_tonneau(etat):
    return {"parent": "minecraft:block/block",
            "textures": {"particle": f"{MOD}:block/fermenting_barrel_side",
                         "side": f"{MOD}:block/fermenting_barrel_side",
                         "top": f"{MOD}:block/fermenting_barrel_top_{etat}",
                         "bottom": f"{MOD}:block/fermenting_barrel_bottom"},
            "elements": [cube("tonneau", (1, 0, 1), (15, 16, 15), faces6("#top", "#side", "#bottom"))]}


def modele_presse(etat):
    plateau_y = {"idle": 9, "working": 5, "ready": 9}[etat]
    elements = [
        cube("socle", (0, 0, 0), (16, 3, 16), faces6("#wood", "#wood", "#wood")),
        cube("montant_g", (1, 3, 6), (3, 15, 10), faces6("#wood", "#wood", "#wood")),
        cube("montant_d", (13, 3, 6), (15, 15, 10), faces6("#wood", "#wood", "#wood")),
        cube("traverse", (0, 15, 5), (16, 16, 11), faces6("#wood", "#wood", "#wood")),
        cube("vis", (7, plateau_y + 2, 7), (9, 15, 9), faces6("#iron", "#iron", "#iron")),
        cube("plateau", (3, plateau_y, 3), (13, plateau_y + 2, 13), faces6("#plate", "#plate", "#plate")),
    ]
    if etat == "ready":
        elements.append(cube("meule", (4, 3, 4), (12, 7, 12),
                             faces6("#cheese_top", "#cheese_side", "#cheese_side")))
    elif etat == "working":
        elements.append(cube("caille", (4, 3, 4), (12, 5, 12), faces6("#curd", "#curd", "#curd")))
    return {"parent": "minecraft:block/block",
            "textures": {"particle": f"{MOD}:block/cheese_press_wood", "wood": f"{MOD}:block/cheese_press_wood",
                         "iron": f"{MOD}:block/cheese_press_iron", "plate": f"{MOD}:block/cheese_press_plate",
                         "cheese_top": f"{MOD}:block/cheese_wheel_young_top",
                         "cheese_side": f"{MOD}:block/cheese_wheel_young_side",
                         "curd": f"{MOD}:block/cheese_wheel_young_cut"},
            "elements": elements}


# Les quatre quarts de la meule : retirés dans cet ordre à chaque portion coupée.
QUARTS = [((8, 0, 8), (15, 8, 15)), ((1, 0, 8), (8, 8, 15)), ((1, 0, 1), (8, 8, 8)), ((8, 0, 1), (15, 8, 8))]


def modele_meule(etage, coupes):
    elements = []
    for i, (de, a) in enumerate(QUARTS):
        if i < coupes:
            continue
        faces = faces6("#top", "#side", "#side")
        # Les faces tournées vers un quart déjà coupé montrent la pâte.
        for j in range(coupes):
            # le quart j a disparu : la face de i qui le touche est une face de coupe
            for (face, cible) in _contacts(i):
                if cible == j:
                    faces[face] = "#cut"
        elements.append(cube(f"quart{i}", de, a, faces))
    return {"parent": "minecraft:block/block",
            "textures": {"particle": f"{MOD}:block/cheese_wheel_{etage}_side",
                         "top": f"{MOD}:block/cheese_wheel_{etage}_top",
                         "side": f"{MOD}:block/cheese_wheel_{etage}_side",
                         "cut": f"{MOD}:block/cheese_wheel_{etage}_cut"},
            "elements": elements}


def _contacts(i):
    """Pour le quart i, quelle face touche quel autre quart (0 : sud-est, 1 : sud-ouest, 2 : nord-ouest, 3 : nord-est)."""
    table = {
        0: [("west", 1), ("north", 3)],
        1: [("east", 0), ("north", 2)],
        2: [("south", 1), ("east", 3)],
        3: [("south", 0), ("west", 2)],
    }
    return table[i]


def etat_tonneau(nom):
    variantes = {}
    for facing, tour in (("north", 0), ("east", 90), ("south", 180), ("west", 270)):
        for etat in ("idle", "working", "ready"):
            v = {"model": f"{MOD}:block/{nom}_{etat}"}
            if nom == "cheese_press" and tour:
                v["y"] = tour
            variantes[f"facing={facing},state={etat}"] = v
    return {"variants": variantes}


def etat_meule():
    variantes = {}
    for etage in ETAGES:
        for coupes in range(4):
            variantes[f"cut={coupes},stage={etage}"] = {"model": f"{MOD}:block/cheese_wheel_{etage}_{coupes}"}
    return {"variants": variantes}


def ecrire_tout():
    textures_bloc = {"fermenting_barrel_side": tonneau_flanc(), "fermenting_barrel_bottom": tonneau_fond(),
                     "cheese_press_wood": presse_bois(), "cheese_press_iron": presse_fer(),
                     "cheese_press_plate": presse_plateau()}
    for etat in ("idle", "working", "ready"):
        textures_bloc[f"fermenting_barrel_top_{etat}"] = tonneau_dessus(etat)
    for e in ETAGES:
        textures_bloc[f"cheese_wheel_{e}_top"] = meule_dessus(e)
        textures_bloc[f"cheese_wheel_{e}_side"] = meule_flanc(e)
        textures_bloc[f"cheese_wheel_{e}_cut"] = meule_coupe(e)
    for nom, img in textures_bloc.items():
        ecrire_png(img, ASSETS / f"textures/block/{nom}.png")
    for nom, fabrique in OBJETS.items():
        ecrire_png(fabrique(), ASSETS / f"textures/item/{nom}.png")
        ecrire_json({"parent": "minecraft:item/generated", "textures": {"layer0": f"{MOD}:item/{nom}"}},
                    ASSETS / f"models/item/{nom}.json")
    for etat in ("idle", "working", "ready"):
        ecrire_json(modele_tonneau(etat), ASSETS / f"models/block/fermenting_barrel_{etat}.json")
        ecrire_json(modele_presse(etat), ASSETS / f"models/block/cheese_press_{etat}.json")
    ecrire_json(etat_tonneau("fermenting_barrel"), ASSETS / "blockstates/fermenting_barrel.json")
    ecrire_json(etat_tonneau("cheese_press"), ASSETS / "blockstates/cheese_press.json")
    ecrire_json({"parent": f"{MOD}:block/fermenting_barrel_idle"}, ASSETS / "models/item/fermenting_barrel.json")
    ecrire_json({"parent": f"{MOD}:block/cheese_press_idle"}, ASSETS / "models/item/cheese_press.json")
    for e in ETAGES:
        for coupes in range(4):
            ecrire_json(modele_meule(e, coupes), ASSETS / f"models/block/cheese_wheel_{e}_{coupes}.json")
    ecrire_json(etat_meule(), ASSETS / "blockstates/cheese_wheel.json")
    ecrire_json({"parent": f"{MOD}:block/cheese_wheel_young_0"}, ASSETS / "models/item/cheese_wheel.json")


if __name__ == "__main__":
    ecrire_tout()
