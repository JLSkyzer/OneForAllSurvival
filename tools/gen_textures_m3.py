#!/usr/bin/env python3
"""Génère les textures, les modèles et l'état de la paillasse du médecin (lot M3).

Tout est dessiné ici, sans aucune ressource téléchargée, et reproductible : chaque texture a sa graine fixe.
Style : un coin de soins bricolé avec ce qu'on a récupéré d'une clinique : carrelage blanc, inox rayé,
placard vert d'eau rapiécé, croix rouge, balance à plateaux, flacons et lampe d'appoint.

    python tools/gen_textures_m3.py                écrit les PNG, les modèles et l'état du bloc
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


# ---------------------------------------------------------------------------------------------------
# Écran : sept textures, mêmes tailles que bench_*.png
# ---------------------------------------------------------------------------------------------------
def gui_carrelage():
    """Le panneau : carreaux blancs de 8, joint gris-vert."""
    img = image(couleur="E6EDEB")
    for x0, y0 in ((0, 0), (8, 0), (0, 8), (8, 8)):
        rect(img, x0, y0, x0 + 7, y0, "F2F7F5")
        rect(img, x0, y0, x0, y0 + 7, "F2F7F5")
        rect(img, x0, y0 + 7, x0 + 7, y0 + 7, "CBD8D5")
        rect(img, x0 + 7, y0, x0 + 7, y0 + 7, "CBD8D5")
    return bruit(img, 901, 1)


def gui_papier():
    """Le fond des listes : papier d'ordonnance, fibres à peine visibles."""
    img = image(couleur="F6F4EA")
    h = random.Random(902)
    for _ in range(14):
        point(img, h.randrange(16), h.randrange(16), "ECE9DB")
    for _ in range(6):
        point(img, h.randrange(16), h.randrange(16), "FDFCF6")
    return img


def gui_vert_deau():
    """Le remplissage des barres et des poignées : un liquide vert d'eau, quelques bulles."""
    img = image(couleur="86D3C4")
    for y in range(16):
        if y % 4 == 0:
            rect(img, 0, y, 15, y, "92D9CB")
    for x, y in ((3, 5), (11, 2), (7, 10), (14, 13), (1, 14)):
        point(img, x, y, "BCEBE2")
    return bruit(img, 903, 2)


def gui_cadre():
    """Le cadre d'inox : coins de 5, arêtes de 6 répétées, centre vide."""
    img = image()
    anneaux = ("4E5E62", "9AABAD", "D7E2E2", "AEBDBE", "78898C")
    for i, couleur in enumerate(anneaux):
        for x in range(i, 16 - i):
            point(img, x, i, couleur)
            point(img, x, 15 - i, couleur)
        for y in range(i, 16 - i):
            point(img, i, y, couleur)
            point(img, 15 - i, y, couleur)
    for x, y in ((0, 0), (15, 0), (0, 15), (15, 15)):
        point(img, x, y, (0, 0, 0, 0))
    return img


def gui_croix():
    """La tête de vis des coins : une petite croix rouge de 4 pixels."""
    img = image(4, 4)
    rect(img, 1, 0, 2, 3, "C22A22")
    rect(img, 0, 1, 3, 2, "C22A22")
    point(img, 1, 1, "E05248")
    return img


def gui_case():
    """Une case d'objet : un bac d'inox."""
    img = image(18, 18, "DCE5E4")
    rect(img, 0, 0, 17, 0, "6E8083")
    rect(img, 0, 0, 0, 17, "6E8083")
    rect(img, 1, 1, 16, 1, "A9B9BA")
    rect(img, 1, 1, 1, 16, "A9B9BA")
    rect(img, 0, 17, 17, 17, "FFFFFF")
    rect(img, 17, 0, 17, 17, "FFFFFF")
    return img


def gui_boutons():
    """Cinq états de 12 x 12 : grisé, normal, survolé, principal, principal survolé."""
    img = image(12, 60)
    etats = [
        ("D9E0DF", "E9EEED", "B4C0BF", "93A2A2"),
        ("F4F8F7", "FFFFFF", "C3D1CF", "5F7477"),
        ("D3F0EA", "EAFBF7", "9FD3C9", "2F8C80"),
        ("86D3C4", "B9EBE1", "52A99A", "1F6E64"),
        ("9FE0D3", "CFF5EE", "64BCAD", "17594F"),
    ]
    for i, (fond, haut, bas, bord) in enumerate(etats):
        v = i * 12
        rect(img, 0, v, 11, v + 11, bord)
        rect(img, 1, v + 1, 10, v + 10, fond)
        rect(img, 1, v + 1, 10, v + 1, haut)
        rect(img, 1, v + 1, 1, v + 10, haut)
        rect(img, 1, v + 10, 10, v + 10, bas)
        rect(img, 10, v + 2, 10, v + 10, bas)
    return img


GUI = {
    "doctor_bench_metal": gui_carrelage(),
    "doctor_bench_well": gui_papier(),
    "doctor_bench_brass": gui_vert_deau(),
    "doctor_bench_frame": gui_cadre(),
    "doctor_bench_rivet": gui_croix(),
    "doctor_bench_slot": gui_case(),
    "doctor_bench_button": gui_boutons(),
}


# ---------------------------------------------------------------------------------------------------
# Bloc : textures de 16 x 16
# ---------------------------------------------------------------------------------------------------
def bloc_carrelage():
    """Le plan de travail et le dosseret : petits carreaux blancs, un carreau fêlé, un remplacé en bleu."""
    img = image(couleur="E9EFEE")
    for y in range(0, 16, 4):
        rect(img, 0, y + 3, 15, y + 3, "B9C6C5")
    for x in range(0, 16, 4):
        rect(img, x + 3, 0, x + 3, 15, "B9C6C5")
    rect(img, 8, 4, 10, 6, "B9D8E6")
    for x, y in ((1, 9), (2, 10), (2, 11)):
        point(img, x, y, "8E9C9C")
    return bruit(img, 911, 2)


def bloc_inox():
    """L'inox brossé : traits horizontaux, quelques rayures."""
    img = image(couleur="AEBABD")
    h = random.Random(912)
    for y in range(16):
        teinte = h.choice(("A3B0B3", "AEBABD", "BAC6C8"))
        rect(img, 0, y, 15, y, teinte)
    for x, y, long in ((2, 3, 5), (9, 11, 4), (5, 13, 3)):
        rect(img, x, y, x + long, y, "D8E2E3")
    return bruit(img, 913, 3)


def bloc_placard():
    """La porte du placard : vert d'eau, poignée d'inox, une rustine de bois cloutée."""
    img = image(couleur="6FB8A8")
    rect(img, 0, 0, 15, 0, "9AD6C8")
    rect(img, 0, 0, 0, 15, "9AD6C8")
    rect(img, 0, 15, 15, 15, "3F7F73")
    rect(img, 15, 0, 15, 15, "3F7F73")
    rect(img, 2, 5, 13, 5, "579B8D")
    rect(img, 2, 14, 13, 14, "579B8D")
    rect(img, 4, 6, 5, 11, "D5DFE0")
    rect(img, 6, 6, 6, 11, "4D8A7E")
    rect(img, 9, 9, 13, 13, "8E6A43")
    for x, y in ((9, 9), (13, 9), (9, 13), (13, 13)):
        point(img, x, y, "33291F")
    return bruit(img, 914, 4)


def bloc_croix():
    """Une plaque blanche à croix rouge, cerclée."""
    img = image(couleur="F4F7F6")
    rect(img, 0, 0, 15, 0, "8FA0A2")
    rect(img, 0, 15, 15, 15, "8FA0A2")
    rect(img, 0, 0, 0, 15, "8FA0A2")
    rect(img, 15, 0, 15, 15, "8FA0A2")
    rect(img, 6, 3, 9, 12, "C22A22")
    rect(img, 3, 6, 12, 9, "C22A22")
    rect(img, 6, 3, 9, 3, "E05248")
    return bruit(img, 915, 2)


def bloc_verre(fond, clair, sombre, graine):
    """Un flacon : un liquide, un reflet vertical."""
    img = image(couleur=fond)
    rect(img, 3, 1, 3, 14, clair)
    rect(img, 4, 2, 4, 6, clair)
    rect(img, 13, 1, 14, 15, sombre)
    rect(img, 0, 14, 15, 15, sombre)
    return bruit(img, graine, 3)


def bloc_etiquette():
    """Une boîte blanche et son étiquette écrite à la main."""
    img = image(couleur="EDE8DA")
    rect(img, 0, 0, 15, 2, "5F7477")
    for y, long in ((6, 11), (9, 8), (12, 10)):
        rect(img, 2, y, 2 + long, y, "6B6558")
    return bruit(img, 919, 2)


BLOC = {
    "doctor_bench_tile": bloc_carrelage(),
    "doctor_bench_steel": bloc_inox(),
    "doctor_bench_cabinet": bloc_placard(),
    "doctor_bench_cross": bloc_croix(),
    "doctor_bench_amber": bloc_verre("B4731F", "F2C36B", "6E4310", 916),
    "doctor_bench_blue": bloc_verre("3E7FB8", "A9D5F2", "24527C", 917),
    "doctor_bench_label": bloc_etiquette(),
}

# La lampe de chaque état et son éclairage propre : les mêmes que l'établi.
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
# JobBenchBlock.DOCTOR_BOXES reprend ces boîtes : les deux doivent rester d'accord.
ELEMENTS = [
    ("pied_no", (1, 0, 1), (3, 10, 3), "#steel"),
    ("pied_ne", (13, 0, 1), (15, 10, 3), "#steel"),
    ("pied_so", (1, 0, 13), (3, 10, 15), "#steel"),
    ("pied_se", (13, 0, 13), (15, 10, 15), "#steel"),
    ("etagere", (1, 3, 1), (15, 4, 15), "#steel"),
    ("placard", (8, 4, 2), (15, 10, 14), {"north": "#cabinet", "*": "#steel", "east": "#cabinet", "west": "#cabinet"}),
    ("trousse", (2, 4, 4), (7, 8, 11), {"north": "#cross", "up": "#cross", "*": "#label"}),
    ("bonbonne", (3, 4, 12), (5, 8, 14), "#blue"),
    ("plan", (0, 10, 0), (16, 12, 16), {"up": "#tile", "*": "#steel"}),
    ("dosseret", (0, 12, 15), (16, 16, 16), "#tile"),
    ("croix", (6, 12, 14.5), (10, 16, 15), {"north": "#cross", "*": "#steel"}),
    ("balance_socle", (1, 12, 6), (6, 12.75, 10), "#steel"),
    ("balance_mat", (3, 12.75, 8), (4, 15, 9), "#steel"),
    ("balance_fleau", (1, 15, 8.25), (6, 15.5, 8.75), "#steel"),
    ("balance_fil_g", (1.5, 13.5, 8.25), (1.75, 15, 8.75), "#steel"),
    ("balance_fil_d", (5.25, 13.5, 8.25), (5.5, 15, 8.75), "#steel"),
    ("plateau_g", (1, 13, 7.5), (2.5, 13.5, 9.5), "#steel"),
    ("plateau_d", (4.5, 13, 7.5), (6, 13.5, 9.5), "#steel"),
    # Les flacons à gauche, derrière la balance : à droite ils cachaient la lampe, donc l'état de la machine.
    ("flacon_ambre", (2, 12, 11), (4, 14.75, 13), "#amber"),
    ("bouchon_ambre", (2.5, 14.75, 11.5), (3.5, 15.5, 12.5), "#label"),
    ("flacon_bleu", (4.5, 12, 11.5), (6.5, 13.75, 13.5), "#blue"),
    ("bouchon_bleu", (5, 13.75, 12), (6, 14.5, 13), "#label"),
    ("plateau", (8, 12, 2), (14, 12.5, 7), "#steel"),
    ("pilulier", (9, 12.5, 3), (10.5, 14, 4.5), "#label"),
    ("seringue", (11, 12.5, 3.5), (13.5, 13.25, 4.5), "#blue"),
    ("lampe_bras", (14, 12, 12.5), (15, 16, 13.5), "#steel"),
    ("lampe_col", (12.5, 15, 12.5), (14, 16, 13.5), "#steel"),
    ("lampe_ampoule", (10.5, 13.5, 12), (12.5, 15, 14), "#lamp"),
    ("lampe_abat", (10.5, 15, 12), (12.5, 16, 14), "#steel"),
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
            elif t == "#cross" and nom in ("croix", "trousse"):
                faces[face]["uv"] = [0, 0, 16, 16]
        element = {"name": nom, "from": list(de), "to": list(a), "faces": faces}
        if texture == "#lamp" and regles["forge"]:
            element["forge_data"] = regles["forge"]
        elements.append(element)
    return {
        "parent": "minecraft:block/block",
        "textures": {
            "particle": f"{MOD}:block/doctor_bench_tile",
            "tile": f"{MOD}:block/doctor_bench_tile",
            "steel": f"{MOD}:block/doctor_bench_steel",
            "cabinet": f"{MOD}:block/doctor_bench_cabinet",
            "cross": f"{MOD}:block/doctor_bench_cross",
            "amber": f"{MOD}:block/doctor_bench_amber",
            "blue": f"{MOD}:block/doctor_bench_blue",
            "label": f"{MOD}:block/doctor_bench_label",
            "lamp": f"{MOD}:block/{regles['lamp']}",
        },
        "elements": elements,
    }


def ecrire_png(img, chemin):
    chemin.parent.mkdir(parents=True, exist_ok=True)
    img.save(chemin, optimize=True)


def ecrire_json(valeur, chemin):
    chemin.parent.mkdir(parents=True, exist_ok=True)
    chemin.write_text(json.dumps(valeur, indent=2, ensure_ascii=False) + "\n", encoding="utf-8", newline="\n")


def ecrire_tout():
    for nom, img in GUI.items():
        ecrire_png(img, ASSETS / f"textures/gui/{nom}.png")
    for nom, img in BLOC.items():
        ecrire_png(img, ASSETS / f"textures/block/{nom}.png")
    for etat in ETATS:
        ecrire_json(modele(etat), ASSETS / f"models/block/doctor_bench_{etat}.json")
    variantes = {}
    for facing, quart in (("north", 0), ("east", 90), ("south", 180), ("west", 270)):
        for etat in ETATS:
            variante = {"model": f"{MOD}:block/doctor_bench_{etat}"}
            if quart:
                variante["y"] = quart
            variantes[f"facing={facing},state={etat}"] = variante
    ecrire_json({"variants": variantes}, ASSETS / "blockstates/doctor_bench.json")
    ecrire_json({"parent": f"{MOD}:block/doctor_bench_stopped"}, ASSETS / "models/item/doctor_bench.json")


if __name__ == "__main__":
    ecrire_tout()
