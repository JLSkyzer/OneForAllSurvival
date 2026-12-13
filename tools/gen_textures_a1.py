#!/usr/bin/env python3
"""Génère les visuels du lot A de l'agriculteur : établi, faucille, faux, grenier et relevé.

Tout est dessiné ici, sans aucune ressource téléchargée, et reproductible : chaque texture a sa graine fixe.
Style : une grange bricolée : bois clair raboté, toile de jute, ficelle ; vert feuille, paille, brun terre ;
étiquettes de sacs de graines, boutons en planchettes, épis et outils de jardin.

    python tools/gen_textures_a1.py                écrit les PNG, les modèles et les états de blocs
"""
import json
import random
from pathlib import Path

from PIL import Image

ASSETS = Path(__file__).resolve().parent.parent / "src/main/resources/assets/oneforallsurvival"
MOD = "oneforallsurvival"


def hexa(texte, alpha=255):
    return tuple(int(texte[i:i + 2], 16) for i in (0, 2, 4)) + (alpha,)


def image(largeur=16, hauteur=16, couleur=None):
    return Image.new("RGBA", (largeur, hauteur), hexa(couleur) if couleur else (0, 0, 0, 0))


def point(img, x, y, couleur):
    if 0 <= x < img.width and 0 <= y < img.height:
        img.putpixel((x, y), hexa(couleur) if isinstance(couleur, str) else couleur)


def rect(img, x0, y0, x1, y1, couleur):
    """Rectangle plein, bornes comprises."""
    for y in range(y0, y1 + 1):
        for x in range(x0, x1 + 1):
            point(img, x, y, couleur)


def bruit(img, graine, force):
    """Un grain léger et reproductible sur les pixels opaques."""
    h = random.Random(graine)
    for y in range(img.height):
        for x in range(img.width):
            r, g, b, a = img.getpixel((x, y))
            if a:
                d = h.randint(-force, force)
                img.putpixel((x, y), (max(0, min(255, r + d)), max(0, min(255, g + d)), max(0, min(255, b + d)), a))
    return img


def semis(img, graine, couleurs, combien):
    h = random.Random(graine)
    for couleur in couleurs:
        for _ in range(combien):
            point(img, h.randrange(img.width), h.randrange(img.height), couleur)
    return img


def dessin(lignes, couleurs):
    img = image()
    for y, ligne in enumerate(lignes):
        for x, c in enumerate(ligne):
            if c != ".":
                point(img, x, y, couleurs[c])
    return img


def planches(fond, joint, clair, graine, pas=4):
    """Des planches horizontales : un joint sombre tous les {pas} pixels, un fil clair dessous."""
    img = image(couleur=fond)
    for y in range(0, 16, pas):
        rect(img, 0, y, 15, y, joint)
        rect(img, 0, y + 1, 15, y + 1, clair)
    h = random.Random(graine)
    for _ in range(10):
        x, y = h.randrange(15), h.randrange(16)
        if y % pas > 1:
            rect(img, x, y, min(15, x + h.randint(1, 3)), y, joint)
    return bruit(img, graine + 1, 3)


def toile(fond, trame, chaine, graine):
    """La toile de jute : une armure serrée d'un fil sur deux."""
    img = image(couleur=fond)
    for y in range(16):
        for x in range(16):
            if y % 2 == 0 and x % 2 == 0:
                point(img, x, y, trame)
            elif y % 2 == 1 and x % 2 == 1:
                point(img, x, y, chaine)
    return bruit(img, graine, 3)


# ---------------------------------------------------------------------------------------------------
# Écran : les sept textures de bench_*.png, plus la toile de la file
# ---------------------------------------------------------------------------------------------------
def gui_bois():
    """Le panneau : bois clair raboté, l'encre brune s'y lit."""
    img = image(couleur="E0C79A")
    h = random.Random(3101)
    for y in range(16):
        rect(img, 0, y, 15, y, h.choice(("DCC294", "E0C79A", "E4CCA1")))
    for x0, y0 in ((2, 4), (9, 11)):
        rect(img, x0, y0, x0 + 4, y0, "D2B584")
    return bruit(img, 3102, 2)


def gui_toile():
    """Le fond des listes : toile de jute claire, à peine tissée pour ne pas gêner la lecture."""
    return toile("E8D9B5", "DFCDA3", "EDE0BF", 3103)


def gui_paille():
    """Le remplissage des barres et des poignées : de la paille en brins."""
    img = image(couleur="D9B64A")
    h = random.Random(3104)
    for x in range(16):
        rect(img, x, 0, x, 15, h.choice(("D2AE40", "D9B64A", "E2C25C")))
    return bruit(img, 3105, 3)


def gui_cadre():
    """Le cadre : montant de bois brun terre, ficelle claire ; coins de 5, arêtes de 6 répétées."""
    img = image()
    anneaux = ("2B1B0E", "8A5F34", "6B4526", "C9A85C", "3B2614")
    for i, couleur in enumerate(anneaux):
        for x in range(i, 16 - i):
            point(img, x, i, couleur)
            point(img, x, 15 - i, couleur)
        for y in range(i, 16 - i):
            point(img, i, y, couleur)
            point(img, 15 - i, y, couleur)
    # La ficelle torsadée : un point sombre un sur deux sur son anneau.
    for p in range(3, 13, 2):
        for x, y in ((p, 3), (p, 12), (3, p), (12, p)):
            point(img, x, y, "8F7336")
    for x, y in ((0, 0), (15, 0), (0, 15), (15, 15)):
        point(img, x, y, (0, 0, 0, 0))
    return img


def gui_cheville():
    """Une cheville de bois de 4 pixels."""
    img = image(4, 4)
    rect(img, 1, 0, 2, 3, "8A5F34")
    rect(img, 0, 1, 3, 2, "8A5F34")
    point(img, 1, 1, "D7B27A")
    point(img, 2, 2, "3B2614")
    return img


def gui_case():
    """Une case d'objet : un casier de toile dans un cadre de bois."""
    img = image(18, 18, "EBDDBC")
    rect(img, 0, 0, 17, 0, "5A3D1F")
    rect(img, 0, 0, 0, 17, "5A3D1F")
    rect(img, 1, 1, 16, 1, "BFA470")
    rect(img, 1, 1, 1, 16, "BFA470")
    rect(img, 0, 17, 17, 17, "F7EED6")
    rect(img, 17, 0, 17, 17, "F7EED6")
    return img


def gui_boutons():
    """Cinq états de 12 x 12 en planchettes : grisé, normal, survolé, principal, principal survolé."""
    img = image(12, 60)
    etats = [
        ("D3CBB8", "E2DBCB", "B5AC97", "8E8570"),
        ("E6CC9A", "F6E5BE", "B8975F", "5A3D1F"),
        ("F1DBA8", "FFF0CB", "C8A86C", "3B2614"),
        ("8FBF55", "B7DC7E", "62883A", "26380F"),
        ("A6D26A", "CDEB98", "759F47", "1B2A08"),
    ]
    for i, (fond, haut, bas, bord) in enumerate(etats):
        v = i * 12
        rect(img, 0, v, 11, v + 11, bord)
        rect(img, 1, v + 1, 10, v + 10, fond)
        rect(img, 1, v + 1, 10, v + 1, haut)
        rect(img, 1, v + 1, 1, v + 10, haut)
        rect(img, 1, v + 10, 10, v + 10, bas)
        rect(img, 10, v + 2, 10, v + 10, bas)
        point(img, 1, v + 1, bord)
        point(img, 10, v + 10, bord)
    return img


GUI = {
    "farmer_bench_metal": gui_bois(),
    "farmer_bench_well": gui_toile(),
    "farmer_bench_brass": gui_paille(),
    "farmer_bench_frame": gui_cadre(),
    "farmer_bench_rivet": gui_cheville(),
    "farmer_bench_slot": gui_case(),
    "farmer_bench_button": gui_boutons(),
    "farmer_bench_sack": toile("C3A46C", "A8884F", "D2B882", 3110),
}


# ---------------------------------------------------------------------------------------------------
# Bloc de l'établi : textures de 16 x 16
# ---------------------------------------------------------------------------------------------------
def bloc_outils():
    """Le dosseret : une faucille et une serpette pendues à des clous. La face nord lit les lignes 0 à 3."""
    img = planches("A47440", "6E4A24", "BC8C54", 3201)
    # Faucille : lame en arc, manche.
    for x, y in ((2, 0), (3, 0), (4, 0), (5, 1), (5, 2)):
        point(img, x, y, "D5DBE2")
    for x, y in ((2, 1), (2, 2), (2, 3)):
        point(img, x, y, "4A2F18")
    # Serpette : lame courbe courte.
    for x, y in ((10, 0), (11, 0), (11, 1)):
        point(img, x, y, "C3CAD3")
    rect(img, 10, 1, 10, 3, "4A2F18")
    # Un sachet de graines pendu à sa ficelle.
    rect(img, 13, 1, 14, 3, "EFE3C0")
    point(img, 13, 0, "C9A85C")
    point(img, 14, 2, "4F7D2A")
    return img


def bloc_bocal(grains, graine):
    """Un bocal de graines : verre pâle, contenu, reflet. Lu sur 3 x 4 pixels, en haut à gauche et partout."""
    img = image(couleur="CFE4E2")
    h = random.Random(graine)
    for y in range(5, 16):
        for x in range(16):
            point(img, x, y, h.choice(grains))
    rect(img, 0, 0, 15, 0, "A9C6C4")
    for y in range(1, 16, 3):
        point(img, 1, y, "F4FFFE")
        point(img, 9, y, "F4FFFE")
    return img


def bloc_papier():
    """Un sachet de graines : papier crème, bandeau vert, un épi."""
    img = image(couleur="F1E5C3")
    rect(img, 0, 0, 15, 4, "5C8C32")
    for x, y in ((3, 8), (4, 7), (4, 9), (5, 8), (3, 10), (5, 10)):
        point(img, x, y, "C89B2C")
    rect(img, 4, 9, 4, 14, "8A6A2A")
    return bruit(img, 3204, 2)


def bloc_acier():
    img = image(couleur="B9C0C9")
    rect(img, 0, 0, 15, 0, "E6EAF0")
    rect(img, 0, 15, 15, 15, "6F7782")
    return bruit(img, 3206, 5)


def bloc_ficelle():
    img = image(couleur="C9A85C")
    for y in range(0, 16, 2):
        rect(img, 0, y, 15, y, "A8873F")
    return bruit(img, 3207, 4)


BLOC = {
    "farmer_bench_wood": planches("C99C63", "8F6A3C", "DDB57E", 3208),
    "farmer_bench_leg": planches("8A6035", "5C3F20", "A57A49", 3209, 8),
    "farmer_bench_top": planches("D5AC70", "96703F", "E8C692", 3210),
    "farmer_bench_burlap": toile("B99A63", "9C7E4A", "CBB07C", 3211),
    "farmer_bench_tools": bloc_outils(),
    "farmer_bench_jar_corn": bloc_bocal(("E8B930", "F2CC4E", "CF9F22"), 3212),
    "farmer_bench_jar_bean": bloc_bocal(("8E2F25", "A63B2D", "6E241C"), 3213),
    "farmer_bench_jar_seed": bloc_bocal(("6E9B3A", "85B24A", "557C2A"), 3214),
    "farmer_bench_cork": planches("B98A55", "8A6035", "CDA06A", 3215, 3),
    "farmer_bench_paper": bloc_papier(),
    "farmer_bench_steel": bloc_acier(),
    "farmer_bench_twine": bloc_ficelle(),
}

# La lampe de chaque état et son éclairage propre : les mêmes que l'établi d'ingénieur.
ETATS = {
    "stopped": {"lamp": "engineer_bench_lamp_off", "forge": None},
    "running": {"lamp": "engineer_bench_lamp_on",
                "forge": {"block_light": 15, "sky_light": 15, "ambient_occlusion": False}},
    "no_power": {"lamp": "engineer_bench_lamp_dim",
                 "forge": {"block_light": 7, "sky_light": 0, "ambient_occlusion": False}},
    "fault": {"lamp": "engineer_bench_lamp_fault",
              "forge": {"block_light": 5, "sky_light": 0, "ambient_occlusion": False}},
}

# Le modèle, devant vers le nord : (nom, de, à, texture ou textures par face).
# JobBenchBoxes.FARMER_BOXES reprend ces boîtes : les deux doivent rester d'accord.
ELEMENTS = [
    ("pied_avant_gauche", (1, 0, 1), (3, 10, 3), "#leg"),
    ("pied_avant_droit", (13, 0, 1), (15, 10, 3), "#leg"),
    ("pied_arriere_gauche", (1, 0, 13), (3, 10, 15), "#leg"),
    ("pied_arriere_droit", (13, 0, 13), (15, 10, 15), "#leg"),
    ("etagere", (1, 3, 1), (15, 4, 15), "#wood"),
    ("sac_grand", (2, 4, 3), (7.5, 9, 9), "#burlap"),
    ("sac_noeud", (3.5, 9, 4.5), (6, 10, 7.5), "#twine"),
    ("sac_petit", (8.5, 4, 7), (13.5, 8, 13), "#burlap"),
    ("sac_petit_noeud", (10, 8, 8.5), (12, 9, 11.5), "#twine"),
    ("plateau", (0, 10, 0), (16, 12, 16), {"up": "#top", "*": "#wood"}),
    ("dosseret", (0, 12, 15), (16, 16, 16), {"north": "#tools", "*": "#leg"}),
    ("bocal_mais", (1.5, 12, 9), (4.5, 15, 12), "#corn"),
    ("bocal_mais_bouchon", (2, 15, 9.5), (4, 15.75, 11.5), "#cork"),
    ("bocal_graines", (5.5, 12, 10.5), (8.5, 14.5, 13.5), "#seed"),
    ("bocal_graines_bouchon", (6, 14.5, 11), (8, 15.25, 13), "#cork"),
    ("bocal_haricots", (9.5, 12, 9), (12.5, 15.5, 12), "#bean"),
    ("bocal_haricots_bouchon", (10, 15.5, 9.5), (12, 16, 11.5), "#cork"),
    ("sachet_un", (2, 12, 2), (5.5, 12.25, 6.5), {"up": "#paper", "*": "#paper"}),
    ("sachet_deux", (4.5, 12.25, 3.5), (8, 12.5, 7), "#paper"),
    ("serpette_manche", (8.5, 12, 3), (12, 12.75, 4), "#leg"),
    ("serpette_lame", (12, 12, 2), (13, 12.75, 6), "#steel"),
    ("serpette_pointe", (10.5, 12, 6), (13, 12.75, 7), "#steel"),
    ("pelote", (13.5, 12, 7.5), (15.5, 14, 9.5), "#twine"),
    ("lampe_tige", (13.5, 12, 12), (14.5, 15, 13), "#steel"),
    ("lampe_tete", (11.5, 14, 10), (14.5, 16, 13), {"north": "#lamp", "down": "#lamp", "*": "#leg"}),
]


def modele(etat):
    regles = ETATS[etat]
    elements = []
    for nom, de, a, texture in ELEMENTS:
        faces = {}
        for face in ("north", "south", "east", "west", "up", "down"):
            t = texture if isinstance(texture, str) else texture.get(face, texture.get("*"))
            faces[face] = {"texture": t}
            if t == "#lamp":
                faces[face]["uv"] = [0, 0, 2, 2]
            elif nom == "dosseret" and face == "north":
                faces[face]["uv"] = [0, 0, 16, 4]
        element = {"name": nom, "from": list(de), "to": list(a), "faces": faces}
        if regles["forge"] and nom == "lampe_tete":
            element["forge_data"] = regles["forge"]
        elements.append(element)
    textures = {"particle": f"{MOD}:block/farmer_bench_wood"}
    for cle, nom in (("wood", "wood"), ("leg", "leg"), ("top", "top"), ("burlap", "burlap"), ("tools", "tools"),
                     ("corn", "jar_corn"), ("bean", "jar_bean"), ("seed", "jar_seed"), ("cork", "cork"),
                     ("paper", "paper"), ("steel", "steel"), ("twine", "twine")):
        textures[cle] = f"{MOD}:block/farmer_bench_{nom}"
    textures["lamp"] = f"{MOD}:block/{regles['lamp']}"
    return {"parent": "minecraft:block/block", "textures": textures, "elements": elements}


def etat_bloc(prefixe):
    variantes = {}
    for facing, tour in (("north", 0), ("east", 90), ("south", 180), ("west", 270)):
        for etat in ETATS:
            v = {"model": f"{MOD}:block/{prefixe}_{etat}"}
            if tour:
                v["y"] = tour
            variantes[f"facing={facing},state={etat}"] = v
    return {"variants": variantes}


# ---------------------------------------------------------------------------------------------------
# La faucille et la faux : objets tenus en main
# ---------------------------------------------------------------------------------------------------
FAUCILLE = (
    "................",
    "......KKKKK.....",
    "....KKSSSSSKK...",
    "...KSSsssssSSK..",
    "..KSsKKKKKKsSK..",
    "..KKK......KsSK.",
    "............KSK.",
    "...........KsSK.",
    "..........KssK..",
    ".........KTTK...",
    "........KWTK....",
    ".......KWwK.....",
    "......KWwK......",
    ".....KWwK.......",
    "....KTTK........",
    "....KKK.........",
)
FAUX = (
    "................",
    ".KKKKKKKKKK.....",
    "KsSSSSSSSSSKK...",
    ".KKsssssssSSSK..",
    "...KKKKKKKKsSK..",
    "..........KTTK..",
    ".........KWwK...",
    "........KWwK....",
    ".......KWwK.....",
    "......KWwKhK....",
    ".....KWwKhhK....",
    "....KWwK.KK.....",
    "...KWwK.........",
    "..KWwK..........",
    ".KTTK...........",
    ".KKK............",
)
OUTIL_COULEURS = {"K": "24160A", "S": "E3E8EF", "s": "8E98A6", "W": "B98A55", "w": "7C5A32", "T": "C9A85C",
                  "h": "8A6035"}

# Le relevé du grenier : une feuille à en-tête d'épi, lignes d'écriture et ficelle.
RELEVE = (
    "................",
    "...KKKKKKKKKK...",
    "...KPPPPPPPPK...",
    "...KPPPEPPPPK...",
    "...KPPEPEPPPK...",
    "...KPPPEPPPPK...",
    "...KPPPTPPPPK...",
    "...KPLLLLLLPK...",
    "...KPPPPPPPPK...",
    "...KPLLLLLPPK...",
    "...KPPPPPPPPK...",
    "...KPLLLLLLPK...",
    "...KPPPPPPPPK...",
    "...KPLLLPPRRK...",
    "...KPPPPPPRRK...",
    "...KKKKKKKKKK...",
)
RELEVE_COULEURS = {"K": "4A3620", "P": "F2E8CC", "E": "C89B2C", "T": "8A6A2A", "L": "6B5A40", "R": "5C8C32"}

OBJETS = {
    "sickle": dessin(FAUCILLE, OUTIL_COULEURS),
    "scythe": dessin(FAUX, OUTIL_COULEURS),
    "granary_statement": dessin(RELEVE, RELEVE_COULEURS),
}


# ---------------------------------------------------------------------------------------------------
# Le grenier posé : un coffre de grange sur cales, toit de paille
# ---------------------------------------------------------------------------------------------------
def grenier_facade():
    """La trappe et l'épi peint. La face nord lit les colonnes 1 à 14 et les lignes 4 à 14."""
    img = planches("B98A55", "7C5A32", "CDA06A", 3301)
    rect(img, 4, 6, 11, 13, "4A2F18")
    rect(img, 5, 7, 10, 12, "8A5F34")
    for x, y in ((7, 8), (8, 8), (6, 9), (9, 9), (7, 10), (8, 10), (6, 11), (9, 11)):
        point(img, x, y, "E8C54A")
    rect(img, 7, 9, 8, 12, "C89B2C")
    for y in (6, 13):
        point(img, 4, y, "C9D0DC")
        point(img, 11, y, "C9D0DC")
    return img


def grenier_flanc():
    img = planches("A8794A", "6E4A24", "BF9060", 3302)
    for x in (2, 13):
        rect(img, x, 0, x, 15, "5A5F68")
        for y in (2, 7, 12):
            point(img, x, y, "C9D0DC")
    return img


def grenier_paille():
    img = image(couleur="D2AE40")
    h = random.Random(3303)
    for x in range(16):
        for y in range(16):
            point(img, x, y, h.choice(("D2AE40", "DDBB4F", "C49F33", "E6C862")))
    for y in (5, 11):
        rect(img, 0, y, 15, y, "8A6A2A")
    return img


GRENIER = {
    "granary_front": grenier_facade(),
    "granary_side": grenier_flanc(),
    "granary_thatch": grenier_paille(),
}

GRENIER_ELEMENTS = [
    ("cale_gauche", (1, 0, 1), (4, 2, 15), "#leg"),
    ("cale_droite", (12, 0, 1), (15, 2, 15), "#leg"),
    ("caisse", (1, 2, 1), (15, 12, 15), {"north": "#front", "*": "#side"}),
    ("toit_bas", (0, 12, 0), (16, 14, 16), "#thatch"),
    ("toit_haut", (2, 14, 2), (14, 16, 14), "#thatch"),
]


def modele_grenier():
    elements = []
    for nom, de, a, texture in GRENIER_ELEMENTS:
        faces = {}
        for face in ("north", "south", "east", "west", "up", "down"):
            t = texture if isinstance(texture, str) else texture.get(face, texture.get("*"))
            faces[face] = {"texture": t}
        elements.append({"name": nom, "from": list(de), "to": list(a), "faces": faces})
    return {"parent": "minecraft:block/block",
            "textures": {"particle": f"{MOD}:block/granary_side", "front": f"{MOD}:block/granary_front",
                         "side": f"{MOD}:block/granary_side", "thatch": f"{MOD}:block/granary_thatch",
                         "leg": f"{MOD}:block/farmer_bench_leg"},
            "elements": elements}


def ecrire_png(img, chemin):
    chemin.parent.mkdir(parents=True, exist_ok=True)
    img.save(chemin, optimize=True)


def ecrire_json(valeur, chemin):
    chemin.parent.mkdir(parents=True, exist_ok=True)
    chemin.write_text(json.dumps(valeur, indent=2, ensure_ascii=False) + "\n", encoding="utf-8", newline="\n")


def ecrire_tout():
    for nom, img in GUI.items():
        ecrire_png(img, ASSETS / f"textures/gui/{nom}.png")
    for nom, img in {**BLOC, **GRENIER}.items():
        ecrire_png(img, ASSETS / f"textures/block/{nom}.png")
    for etat in ETATS:
        ecrire_json(modele(etat), ASSETS / f"models/block/farmer_bench_{etat}.json")
    ecrire_json(etat_bloc("farmer_bench"), ASSETS / "blockstates/farmer_bench.json")
    ecrire_json({"parent": f"{MOD}:block/farmer_bench_stopped"}, ASSETS / "models/item/farmer_bench.json")
    for nom, img in OBJETS.items():
        ecrire_png(img, ASSETS / f"textures/item/{nom}.png")
        parent = "minecraft:item/generated" if nom == "granary_statement" else "minecraft:item/handheld"
        ecrire_json({"parent": parent, "textures": {"layer0": f"{MOD}:item/{nom}"}},
                    ASSETS / f"models/item/{nom}.json")
    ecrire_json(modele_grenier(), ASSETS / "models/block/granary.json")
    variantes = {}
    for facing, tour in (("north", 0), ("east", 90), ("south", 180), ("west", 270)):
        v = {"model": f"{MOD}:block/granary"}
        if tour:
            v["y"] = tour
        variantes[f"facing={facing}"] = v
    ecrire_json({"variants": variantes}, ASSETS / "blockstates/granary.json")
    ecrire_json({"parent": f"{MOD}:block/granary"}, ASSETS / "models/item/granary.json")


if __name__ == "__main__":
    ecrire_tout()
