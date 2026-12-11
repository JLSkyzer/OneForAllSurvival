#!/usr/bin/env python3
"""Génère l'habillage et le bloc de l'établi de police (lot P2).

Tout est dessiné ici, sans aucune ressource téléchargée, et reproductible : chaque texture a sa graine fixe.
Style : un bureau de poste récupéré : métal riveté bleu nuit et gris acier, papier kraft de dossier, liège,
jaune de bande de scène de crime ; lampe, tampon, classeurs.

    python tools/gen_textures_p2.py                écrit les PNG, les modèles et l'état du bloc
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


# ---------------------------------------------------------------------------------------------------
# Écran : les sept textures de bench_*.png, plus le liège de la file
# ---------------------------------------------------------------------------------------------------
def gui_acier():
    """Le panneau : acier gris brossé, clair pour que l'encre s'y lise."""
    img = image(couleur="BAC1C9")
    h = random.Random(1201)
    for y in range(16):
        rect(img, 0, y, 15, y, h.choice(("B6BDC5", "BAC1C9", "BEC5CD")))
    return bruit(img, 1202, 2)


def gui_kraft():
    """Le fond des listes : papier kraft de dossier, quelques fibres."""
    img = image(couleur="D7B987")
    semis(img, 1203, ("CDAE7B", "E0C596"), 14)
    return bruit(img, 1204, 1)


def gui_bande():
    """Le remplissage des barres et des poignées : la bande jaune, rayée en biais sans écraser le texte."""
    img = image(couleur="F4C934")
    for y in range(16):
        for x in range(16):
            if (x + y) % 8 >= 4:
                point(img, x, y, "E9B928")
    return bruit(img, 1205, 2)


def gui_cadre():
    """Le cadre : tôle bleu nuit, filet jaune ; coins de 5, arêtes de 6 répétées, centre vide."""
    img = image()
    anneaux = ("0C1424", "3C557F", "1E3050", "E8C22E", "101A2E")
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


def gui_rivet():
    """Un rivet d'acier de 4 pixels."""
    img = image(4, 4)
    rect(img, 1, 0, 2, 3, "8A95A6")
    rect(img, 0, 1, 3, 2, "8A95A6")
    point(img, 1, 1, "F2F5F8")
    point(img, 2, 2, "3A4454")
    return img


def gui_case():
    """Une case d'objet : un casier à pièces à conviction, tôle claire."""
    img = image(18, 18, "D3D8DF")
    rect(img, 0, 0, 17, 0, "34435F")
    rect(img, 0, 0, 0, 17, "34435F")
    rect(img, 1, 1, 16, 1, "9AA3B3")
    rect(img, 1, 1, 1, 16, "9AA3B3")
    rect(img, 0, 17, 17, 17, "F6F8FA")
    rect(img, 17, 0, 17, 17, "F6F8FA")
    return img


def gui_boutons():
    """Cinq états de 12 x 12 : grisé, normal, survolé, principal, principal survolé."""
    img = image(12, 60)
    etats = [
        ("CDD0D5", "DFE1E5", "AEB2B9", "8C929C"),
        ("E4E8ED", "FFFFFF", "AEB6C2", "34435F"),
        ("F8EBC0", "FFF7DD", "D9C47E", "1B2A44"),
        ("F2C73A", "FFE58A", "BE9519", "1B2A44"),
        ("FFD95A", "FFF0AE", "D3A81F", "0E1626"),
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


def liege(graine):
    """Du liège : fond brun, grains sombres et clairs."""
    img = image(couleur="B98A55")
    semis(img, graine, ("9C6F3F", "CDA06A", "8A6035"), 22)
    return bruit(img, graine + 1, 3)


GUI = {
    "police_bench_metal": gui_acier(),
    "police_bench_well": gui_kraft(),
    "police_bench_brass": gui_bande(),
    "police_bench_frame": gui_cadre(),
    "police_bench_rivet": gui_rivet(),
    "police_bench_slot": gui_case(),
    "police_bench_button": gui_boutons(),
    "police_bench_cork": liege(1210),
}


# ---------------------------------------------------------------------------------------------------
# Bloc : textures de 16 x 16
# ---------------------------------------------------------------------------------------------------
def bloc_tole():
    """La tôle peinte bleu nuit du bureau : brossée, quelques éclats qui montrent l'acier."""
    img = image(couleur="2E3F61")
    h = random.Random(1221)
    for y in range(16):
        rect(img, 0, y, 15, y, h.choice(("2B3B5C", "2E3F61", "324467")))
    for x, y in ((2, 3), (3, 3), (11, 9), (6, 14), (13, 1)):
        point(img, x, y, "8E98AC")
    return bruit(img, 1222, 3)


def bloc_tiroirs():
    """La façade du caisson : deux tiroirs, poignées d'acier, porte-étiquettes. Lue sur 5 x 10 pixels."""
    img = bloc_tole()
    # La face nord d'une boîte de 5 x 10 lit les colonnes 11 à 15 et les lignes 6 à 15.
    for y0 in (6, 11):
        rect(img, 11, y0, 15, y0, "55698F")
        rect(img, 11, y0 + 4, 15, y0 + 4, "131D31")
        rect(img, 12, y0 + 1, 14, y0 + 1, "EDE3C8")
        rect(img, 12, y0 + 3, 14, y0 + 3, "C9D0DC")
    return img


def bloc_plateau():
    """Le dessus : acier gris autour, sous-main kraft à coins de cuir."""
    img = image(couleur="8D97A8")
    rect(img, 0, 0, 15, 0, "B9C2D1")
    rect(img, 0, 15, 15, 15, "5A6477")
    rect(img, 2, 2, 13, 13, "C9A874")
    semis_zone = random.Random(1223)
    for _ in range(14):
        point(img, 2 + semis_zone.randrange(12), 2 + semis_zone.randrange(12), "BC9B68")
    for dx, dy in ((0, 0), (1, 0), (0, 1)):
        point(img, 2 + dx, 2 + dy, "3B2A1C")
        point(img, 13 - dx, 2 + dy, "3B2A1C")
        point(img, 2 + dx, 13 - dy, "3B2A1C")
        point(img, 13 - dx, 13 - dy, "3B2A1C")
    return bruit(img, 1224, 2)


def bloc_ruban():
    """La bande de scène de crime : jaune et noir en biais."""
    img = image(couleur="F2C318")
    for y in range(16):
        for x in range(16):
            if (x + y) % 4 >= 2:
                point(img, x, y, "17181C")
    return img


def bloc_liege():
    """Le panneau de liège et ses papiers punaisés. La face nord lit 11 x 4 pixels, en haut à gauche."""
    img = liege(1225)
    for x0, large, teinte in ((1, 3, "F4EFDF"), (5, 2, "F2D65C"), (8, 3, "E9EEF4")):
        rect(img, x0, 1, x0 + large - 1, 3, teinte)
        rect(img, x0, 2, x0 + large - 1, 2, "8A8F98")
        point(img, x0 + large // 2, 0, "C22A22")
    return img


def bloc_bois():
    """Le bois verni du tampon et du cadre de liège."""
    img = image(couleur="7C4A26")
    for y in (2, 5, 9, 12):
        rect(img, 0, y, 15, y, "69391C")
    rect(img, 0, 0, 15, 0, "A8713F")
    return bruit(img, 1226, 4)


def bloc_classeur(fond, clair, graine):
    """Le dos d'un classeur : sa couleur, un liseré et une petite étiquette.

    Les faces nord des trois classeurs lisent les colonnes 9 à 14 et les lignes 0 à 4 : l'étiquette est une
    colonne sur deux, une par classeur."""
    img = image(couleur=fond)
    rect(img, 0, 0, 15, 0, clair)
    rect(img, 0, 3, 15, 3, clair)
    rect(img, 0, 12, 15, 12, clair)
    img = bruit(img, graine, 3)
    for x in (2, 10, 12, 14):
        rect(img, x, 1, x, 2, "F4EFDF")
    return img


def bloc_encreur():
    """Le tampon encreur : boîte d'acier, feutre rouge."""
    img = image(couleur="9AA3B3")
    rect(img, 8, 2, 13, 7, "B01E1E")
    rect(img, 9, 3, 11, 4, "D23A30")
    return bruit(img, 1228, 3)


def bloc_formulaire():
    """Un procès-verbal : lignes d'écriture et un cachet rouge."""
    img = image(couleur="F6F2E4")
    for y in (3, 5):
        rect(img, 4, y, 7, y, "5C6270")
    rect(img, 4, 2, 5, 2, "1B2A44")
    rect(img, 6, 6, 7, 6, "B01E1E")
    return img


BLOC = {
    "police_bench_paint": bloc_tole(),
    "police_bench_drawer": bloc_tiroirs(),
    "police_bench_top": bloc_plateau(),
    "police_bench_tape": bloc_ruban(),
    "police_bench_cork": bloc_liege(),
    "police_bench_wood": bloc_bois(),
    "police_bench_binder_navy": bloc_classeur("24375C", "55698F", 1227),
    "police_bench_binder_kraft": bloc_classeur("B98F55", "DDBB82", 1229),
    "police_bench_binder_yellow": bloc_classeur("E3B41F", "F7D767", 1230),
    "police_bench_pad": bloc_encreur(),
    "police_bench_paper": bloc_formulaire(),
}

# ---------------------------------------------------------------------------------------------------
# Objets : le taser bricolé, le carnet et la porte de cellule (lot P2, tâche 8)
#
# Chacun a deux dessins : une image plate de 16 x 16 pour l'inventaire, le sol et les cadres, et un modèle
# en volume pour la main (« forge:separate_transforms »). Un objet plat tenu à la troisième personne se
# réduit à un trait vu de face : le volume se voit sous tous les angles.
# ---------------------------------------------------------------------------------------------------
# Un boîtier jaune de récupération en pistolet, crosse noire, fil de cuivre enroulé, deux électrodes et l'arc.
TASER = (
    "................",
    "................",
    "...........KK...",
    "..KKKKKKKKKYEEs.",
    "..KYYCYCYCYKKKs.",
    "..KYYCYCYCYK..ss",
    "..KyyCyCyCYKKKs.",
    "..KKKKYYyyyYEEs.",
    "...KGgKKKKKKK...",
    "...KGGK.E.K.....",
    "..KGgGKKKKK.....",
    "..KGGgK.........",
    ".KGgGGK.........",
    ".KGGgK..........",
    ".KKKKK..........",
    "................",
)
TASER_COULEURS = {"K": "17181C", "Y": "F2C318", "y": "C99A0E", "C": "C8743A", "G": "3A3F4A", "g": "596070",
                  "E": "C9D0DC", "s": "7FD8F5"}

# Couverture bleu nuit, tranche de papier, étiquette kraft et élastique rouge.
CARNET = (
    "................",
    "...KKKKKKKKKK...",
    "..KNNNNNNNRNNK..",
    "..KNNNNNNNRNNKP.",
    "..KNTTTTTTRNNKP.",
    "..KNTLLLLTRNNKP.",
    "..KNTTTTTTRNNKP.",
    "..KNNNNNNNRNNKP.",
    "..KNNNNNNNRNNKP.",
    "..KNNNNNNNRNNKP.",
    "..KNNNNNNNRNNKP.",
    "..KNNNNNNNRNNKP.",
    "..KNNNNNNNRNNKP.",
    "...KKKKKKKKKKKP.",
    "....PPPPPPPPPP..",
    "................",
)
CARNET_COULEURS = {"K": "101828", "N": "24375C", "T": "B98F55", "L": "5C4526", "R": "B01E1E", "P": "E9E2CE"}

# Une grille de récupération : cadre d'acier, quatre barreaux, traverse et serrure à voyant.
PORTE_PLATE = (
    "....KKKKKKKK....",
    "....KFFFFFFK....",
    "....KFB.B.BFK...",
    "....KFB.B.BFK...",
    "....KFB.B.BFK...",
    "....KFB.B.BFK...",
    "....KFFFFFFFK...",
    "....KFB.BYYYK...",
    "....KFB.BYRYK...",
    "....KFB.BYYYK...",
    "....KFB.B.BFK...",
    "....KFB.B.BFK...",
    "....KFB.B.BFK...",
    "....KFFFFFFFK...",
    "....KFFFFFFFK...",
    "....KKKKKKKKK...",
)
PORTE_COULEURS = {"K": "17181C", "F": "3A4A6B", "B": "AEB6C2", "Y": "F2C318", "R": "D23A30"}


def dessin(lignes, couleurs):
    img = image()
    for y, ligne in enumerate(lignes):
        for x, c in enumerate(ligne):
            if c != ".":
                point(img, x, y, couleurs[c])
    return img


def objet_taser(charge):
    """L'image plate ; déchargé, plus d'arc et un point rouge sur le boîtier."""
    img = dessin(TASER, TASER_COULEURS)
    if not charge:
        for y, ligne in enumerate(TASER):
            for x, c in enumerate(ligne):
                if c == "s":
                    point(img, x, y, (0, 0, 0, 0))
        point(img, 11, 2, "D23A30")
        point(img, 12, 2, "D23A30")
    else:
        point(img, 11, 2, "5EE06A")
        point(img, 12, 2, "5EE06A")
    return img


# La planche des matières des modèles en volume : seize carrés de 4 x 4, nommés. Un élément en volume lit
# le carré de sa matière, quelle que soit sa taille.
MATIERES = ("jaune", "jaune_ombre", "cuivre", "acier",
            "noir", "caoutchouc", "arc", "vert",
            "rouge", "bleu_nuit", "papier", "kraft",
            "acier_sombre", "bande", "laiton", "bois")
TEINTES = {"jaune": "F2C318", "jaune_ombre": "C99A0E", "cuivre": "C8743A", "acier": "C9D0DC", "noir": "17181C",
           "caoutchouc": "3A3F4A", "arc": "BFF1FF", "vert": "5EE06A", "rouge": "D23A30", "bleu_nuit": "24375C",
           "papier": "F1ECDC", "kraft": "B98F55", "acier_sombre": "5A6477", "bande": "F2C318", "laiton": "D9A93A",
           "bois": "A8713F"}


def planche():
    img = image()
    for i, nom in enumerate(MATIERES):
        x0, y0 = (i % 4) * 4, (i // 4) * 4
        rect(img, x0, y0, x0 + 3, y0 + 3, TEINTES[nom])
    img = bruit(img, 1240, 4)
    for i, nom in enumerate(MATIERES):
        x0, y0 = (i % 4) * 4, (i // 4) * 4
        if nom == "cuivre":  # les spires
            for x in (1, 3):
                rect(img, x0 + x, y0, x0 + x, y0 + 3, "8A4A1F")
        if nom == "caoutchouc":  # le grip
            for y in (1, 3):
                rect(img, x0, y0 + y, x0 + 3, y0 + y, "262A33")
        if nom == "papier":  # la tranche des pages
            rect(img, x0, y0 + 1, x0 + 3, y0 + 1, "C9C0A6")
        if nom == "bande":
            for x in range(4):
                for y in range(4):
                    if (x + y) % 4 >= 2:
                        point(img, x0 + x, y0 + y, "17181C")
        if nom == "acier":
            rect(img, x0, y0, x0 + 3, y0, "EEF1F5")
    return img


def uv_de(matiere):
    i = MATIERES.index(matiere)
    x0, y0 = (i % 4) * 4, (i // 4) * 4
    # La planche fait 16 x 16 : les coordonnées de texture sont ses pixels, rentrées d'un quart pour ne
    # jamais baver sur le carré voisin.
    return [x0 + 0.25, y0 + 0.25, x0 + 3.75, y0 + 3.75]


def elements(boites):
    """(nom, de, à, matière) vers des éléments de modèle."""
    sortie = []
    for nom, de, a, matiere in boites:
        faces = {face: {"uv": uv_de(matiere), "texture": "#m"}
                 for face in ("north", "south", "east", "west", "up", "down")}
        element = {"name": nom, "from": list(de), "to": list(a), "faces": faces}
        if matiere in ("arc", "vert", "rouge"):
            element["forge_data"] = {"block_light": 15, "sky_light": 15, "ambient_occlusion": False}
        sortie.append(element)
    return sortie


# Le taser : le canon vers le nord (-Z), la crosse vers le bas.
TASER_BOITES = (
    ("boitier", (6.5, 8, 4), (9.5, 11.5, 12), "jaune"),
    ("bobine", (6.2, 7.7, 5.5), (9.8, 11.8, 8.5), "cuivre"),
    ("culasse", (6.8, 8.3, 12), (9.2, 11.2, 13), "noir"),
    ("crosse", (6.9, 2.5, 9.2), (9.1, 8, 11.8), "caoutchouc"),
    ("semelle", (6.7, 2, 9), (9.3, 2.5, 12), "noir"),
    ("pontet", (7.5, 5.8, 6.8), (8.5, 6.3, 9.2), "noir"),
    ("pontet_avant", (7.5, 6.3, 6.8), (8.5, 7.7, 7.3), "noir"),
    ("detente", (7.6, 6.5, 8.2), (8.4, 8, 8.8), "acier"),
    ("pile", (6.9, 6.4, 4.3), (9.1, 8, 6.8), "jaune_ombre"),
    ("museau", (6.7, 8.3, 3.3), (9.3, 11.2, 4), "noir"),
    ("electrode_gauche", (6.8, 9.2, 1.8), (7.5, 9.9, 3.3), "acier"),
    ("electrode_droite", (8.5, 9.2, 1.8), (9.2, 9.9, 3.3), "acier"),
    ("mire", (7.6, 11.5, 4.6), (8.4, 12.2, 5.4), "noir"),
)
TASER_CHARGE = (("voyant", (7.2, 11.5, 9.8), (8.8, 12, 11.4), "vert"),
                ("arc", (7.5, 9.35, 1.9), (8.5, 9.75, 2.2), "arc"))
TASER_VIDE = (("voyant", (7.2, 11.5, 9.8), (8.8, 12, 11.4), "rouge"),)

# Le carnet : debout, la couverture vers le sud (+Z), un crayon sur le côté.
CARNET_BOITES = (
    ("dos", (4, 3, 6.5), (12, 13, 7), "bleu_nuit"),
    ("pages", (4.2, 3.3, 7), (11.7, 12.7, 8.5), "papier"),
    ("couverture", (4, 3, 8.5), (12, 13, 9), "bleu_nuit"),
    ("reliure", (3.5, 3, 6.5), (4.2, 13, 9), "noir"),
    ("etiquette", (5.2, 8.5, 9), (9.2, 11.2, 9.15), "kraft"),
    ("ecriture", (5.8, 9.5, 9.15), (8.6, 10.1, 9.22), "caoutchouc"),
    ("elastique_devant", (9.9, 2.9, 9), (10.9, 13.1, 9.3), "rouge"),
    ("elastique_dos", (9.9, 2.9, 6.2), (10.9, 13.1, 6.5), "rouge"),
    ("crayon", (12.2, 4, 7.4), (13.4, 11.5, 8.6), "jaune"),
    ("crayon_gomme", (12.2, 11.5, 7.4), (13.4, 12.6, 8.6), "rouge"),
    ("crayon_bois", (12.4, 3, 7.6), (13.2, 4, 8.4), "bois"),
    ("crayon_mine", (12.65, 2.4, 7.85), (12.95, 3, 8.15), "noir"),
)

# La porte tenue : une petite grille avec son cadre, ses barreaux et sa serrure.
PORTE_BOITES = (
    ("montant_gauche", (3, 0, 7), (4.5, 16, 9), "acier_sombre"),
    ("montant_droit", (11.5, 0, 7), (13, 16, 9), "acier_sombre"),
    ("traverse_haute", (4.5, 14.5, 7.2), (11.5, 16, 8.8), "bleu_nuit"),
    ("traverse_milieu", (4.5, 7, 7.2), (11.5, 8.2, 8.8), "bleu_nuit"),
    ("traverse_basse", (4.5, 0, 7.2), (11.5, 1.5, 8.8), "bleu_nuit"),
    ("barreau_1", (5.5, 1.5, 7.5), (6.4, 14.5, 8.5), "acier"),
    ("barreau_2", (7.55, 1.5, 7.5), (8.45, 14.5, 8.5), "acier"),
    ("barreau_3", (9.6, 1.5, 7.5), (10.5, 14.5, 8.5), "acier"),
    ("serrure", (9, 7.8, 6.6), (12.4, 11, 9.4), "jaune"),
    ("voyant", (10.2, 8.8, 6.4), (11.2, 9.8, 9.6), "rouge"),
)

# La main : le canon des objets (-Z du modèle) part vers l'avant, le haut reste en haut.
MAIN_TASER = {
    "thirdperson_righthand": {"rotation": [90, 0, 0], "translation": [0, 1.5, 1], "scale": [0.7, 0.7, 0.7]},
    "thirdperson_lefthand": {"rotation": [90, 0, 0], "translation": [0, 1.5, 1], "scale": [0.7, 0.7, 0.7]},
    "firstperson_righthand": {"rotation": [0, 8, 0], "translation": [0, 2.5, -1], "scale": [0.8, 0.8, 0.8]},
    "firstperson_lefthand": {"rotation": [0, -8, 0], "translation": [0, 2.5, -1], "scale": [0.8, 0.8, 0.8]},
    "head": {"translation": [0, 14, 0]},
}
MAIN_CARNET = {
    "thirdperson_righthand": {"rotation": [70, 0, 0], "translation": [0, 2.5, 1], "scale": [0.6, 0.6, 0.6]},
    "thirdperson_lefthand": {"rotation": [70, 0, 0], "translation": [0, 2.5, 1], "scale": [0.6, 0.6, 0.6]},
    "firstperson_righthand": {"rotation": [-10, -20, 0], "translation": [0, 2.5, 0], "scale": [0.6, 0.6, 0.6]},
    "firstperson_lefthand": {"rotation": [-10, 20, 0], "translation": [0, 2.5, 0], "scale": [0.6, 0.6, 0.6]},
    "head": {"translation": [0, 14, 0]},
}
MAIN_PORTE = {
    "thirdperson_righthand": {"rotation": [90, 0, 0], "translation": [0, 3, 1], "scale": [0.55, 0.55, 0.55]},
    "thirdperson_lefthand": {"rotation": [90, 0, 0], "translation": [0, 3, 1], "scale": [0.55, 0.55, 0.55]},
    "firstperson_righthand": {"rotation": [0, -25, 0], "translation": [1, 2, 0], "scale": [0.55, 0.55, 0.55]},
    "firstperson_lefthand": {"rotation": [0, 25, 0], "translation": [1, 2, 0], "scale": [0.55, 0.55, 0.55]},
    "head": {"translation": [0, 14, 0]},
}


def modele_objet(sprite, boites, main):
    """Le volume en main ; l'image plate à l'inventaire, au sol et sur un cadre."""
    plat = {"parent": "minecraft:item/generated", "loader": "forge:item_layers",
            "textures": {"layer0": f"{MOD}:item/{sprite}"}}
    return {
        "parent": "minecraft:block/block",
        "loader": "forge:separate_transforms",
        "gui_light": "front",
        "textures": {"particle": f"{MOD}:item/{sprite}"},
        "base": {"textures": {"m": f"{MOD}:item/police_materials", "particle": f"{MOD}:item/{sprite}"},
                 "elements": elements(boites), "display": main},
        "perspectives": {"gui": plat, "ground": plat, "fixed": plat},
    }


# ---------------------------------------------------------------------------------------------------
# La porte de cellule posée : un cadre, des barreaux ronds, une serrure qui se voit
#
# La géométrie d'une porte vanilla : une tranche de 3 pixels (x de 0 à 3). La serrure est du côté opposé
# aux gonds ; ce côté est en z haut (porte à gauche fermée, à droite ouverte) ou en z bas (les deux
# autres cas). Verrouillée : un verrou jaune et noir barre la porte des deux côtés, cadenas pendu et
# voyant rouge. Déverrouillée : le pêne est rentré et le voyant vert.
# ---------------------------------------------------------------------------------------------------
def miroir(boites):
    """Le même dessin, serrure de l'autre côté."""
    return [(nom, (de[0], de[1], 16 - a[2]), (a[0], a[1], 16 - de[2]), m) for nom, de, a, m in boites]


def barreaux(bas, haut):
    return [(f"barreau_{i}", (0.75, bas, z), (2.25, haut, z + 1.25), "acier")
            for i, z in enumerate((3.4, 6.2, 9.0, 11.8))]


def montants():
    return [("montant_gonds", (0, 0, 0), (3, 16, 2), "acier_sombre"),
            ("montant_serrure", (0, 0, 14), (3, 16, 16), "acier_sombre")]


def porte_bas(verrou):
    boites = montants() + barreaux(2, 16) + [
        ("traverse_basse", (0.25, 0, 2), (2.75, 2, 14), "bleu_nuit"),
        ("traverse", (0.4, 6.5, 2), (2.6, 7.7, 14), "bleu_nuit"),
        ("gond_bas", (-0.3, 2.5, 0), (3.3, 5, 1.2), "noir"),
        ("boite_serrure", (-0.4, 9.5, 10.5), (3.4, 15.5, 15), "bleu_nuit"),
        ("entree_cle", (-0.55, 11, 12.4), (3.55, 12.6, 13.2), "noir"),
    ]
    if verrou:
        boites += [
            ("verrou_dehors", (-1, 13, 1), (-0.4, 15, 15), "bande"),
            ("verrou_dedans", (3.4, 13, 1), (4, 15, 15), "bande"),
            ("cadenas_anse_dehors", (-1.2, 12.2, 11), (-0.6, 13, 11.8), "acier"),
            ("cadenas_dehors", (-1.4, 9, 10.4), (-0.5, 12.2, 12.4), "laiton"),
            ("cadenas_anse_dedans", (3.6, 12.2, 11), (4.2, 13, 11.8), "acier"),
            ("cadenas_dedans", (3.5, 9, 10.4), (4.4, 12.2, 12.4), "laiton"),
            ("voyant_dehors", (-0.7, 9.8, 13.2), (-0.4, 11.4, 14.6), "rouge"),
            ("voyant_dedans", (3.4, 9.8, 13.2), (3.7, 11.4, 14.6), "rouge"),
        ]
    else:
        boites += [
            ("pene_dehors", (-0.8, 13, 11.5), (-0.4, 15, 14.5), "acier"),
            ("pene_dedans", (3.4, 13, 11.5), (3.8, 15, 14.5), "acier"),
            ("voyant_dehors", (-0.7, 9.8, 13.2), (-0.4, 11.4, 14.6), "vert"),
            ("voyant_dedans", (3.4, 9.8, 13.2), (3.7, 11.4, 14.6), "vert"),
        ]
    return boites


def porte_haut():
    return montants() + barreaux(0, 14) + [
        ("traverse_haute", (0.25, 14, 2), (2.75, 16, 14), "bleu_nuit"),
        ("traverse", (0.4, 6, 2), (2.6, 7.2, 14), "bleu_nuit"),
        ("gond_haut", (-0.3, 10, 0), (3.3, 12.5, 1.2), "noir"),
    ]


def modele_porte(boites):
    return {"parent": "minecraft:block/block",
            "textures": {"m": f"{MOD}:item/police_materials", "particle": f"{MOD}:block/police_bench_paint"},
            "elements": elements(boites)}


def modeles_porte():
    sortie = {}
    for cote in ("haut_z", "bas_z"):
        tourne = (lambda b: b) if cote == "haut_z" else miroir
        sortie[f"cell_door_top_{cote}"] = modele_porte(tourne(porte_haut()))
        for verrou in (False, True):
            nom = "locked" if verrou else "unlocked"
            sortie[f"cell_door_bottom_{cote}_{nom}"] = modele_porte(tourne(porte_bas(verrou)))
    return sortie


def etat_porte():
    variantes = {}
    for facing, base in (("east", 0), ("south", 90), ("west", 180), ("north", 270)):
        for half in ("lower", "upper"):
            for hinge in ("left", "right"):
                for ouverte in (False, True):
                    tour = base if not ouverte else (base + (90 if hinge == "left" else 270)) % 360
                    cote = "haut_z" if (hinge == "left") != ouverte else "bas_z"
                    for verrou in (False, True):
                        nom = (f"cell_door_top_{cote}" if half == "upper" else
                               f"cell_door_bottom_{cote}_{'locked' if verrou else 'unlocked'}")
                        v = {"model": f"{MOD}:block/{nom}"}
                        if tour:
                            v["y"] = tour
                        cle = (f"facing={facing},half={half},hinge={hinge},"
                               f"locked={str(verrou).lower()},open={str(ouverte).lower()}")
                        variantes[cle] = v
    return {"variants": variantes}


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
# JobBenchBoxes.POLICE_BOXES reprend ces boîtes : les deux doivent rester d'accord.
ELEMENTS = [
    ("caisson", (0, 0, 2), (5, 10, 15), {"north": "#drawer", "*": "#paint"}),
    ("pied_avant", (13, 0, 2), (15, 10, 4), "#paint"),
    ("pied_arriere", (13, 0, 13), (15, 10, 15), "#paint"),
    ("voile_de_fond", (5, 3, 14), (13, 10, 15), "#paint"),
    ("plateau", (0, 10, 0), (16, 12, 16), {"up": "#top", "north": "#tape", "*": "#paint"}),
    ("liege", (0, 12, 15), (11, 16, 16), {"north": "#cork", "*": "#wood"}),
    ("classeur_bleu", (1, 12, 9), (3, 15.5, 14), "#navy"),
    ("classeur_kraft", (3, 12, 9), (5, 15, 14), "#kraft"),
    ("classeur_jaune", (5, 12, 9), (6.5, 14, 14), "#yellow"),
    ("encreur", (9, 12, 3), (13, 12.75, 6.5), {"up": "#pad", "*": "#paint"}),
    ("tampon_semelle", (10, 12.75, 3.75), (12, 13.5, 5.75), "#wood"),
    ("tampon_col", (10.5, 13.5, 4.25), (11.5, 15, 5.25), "#wood"),
    ("tampon_pommeau", (10, 15, 3.75), (12, 16, 5.75), "#wood"),
    ("formulaire", (3.5, 12, 2), (8.5, 12.25, 7), "#paper"),
    ("lampe_socle", (12, 12, 10), (15, 12.75, 13), "#paint"),
    ("lampe_bras", (13, 12.75, 11.5), (14, 15, 12.5), "#top"),
    ("lampe_abat", (11.5, 15, 8.5), (14.5, 16, 12.5), "#paint"),
    ("lampe_ampoule", (12, 14, 9), (14, 15, 11), "#lamp"),
]

# Les faces qui lisent un autre morceau de leur texture que celui que donnerait leur position.
UV = {
    ("plateau", "north"): [0, 0, 16, 2],
    ("liege", "north"): [0, 0, 11, 4],
    ("encreur", "up"): [8, 2, 14, 8],
    ("formulaire", "up"): [3, 1, 8, 7],
}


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
            elif (nom, face) in UV:
                faces[face]["uv"] = UV[(nom, face)]
        element = {"name": nom, "from": list(de), "to": list(a), "faces": faces}
        if texture == "#lamp" and regles["forge"]:
            element["forge_data"] = regles["forge"]
        elements.append(element)
    textures = {"particle": f"{MOD}:block/police_bench_paint"}
    for cle, nom in (("paint", "paint"), ("drawer", "drawer"), ("top", "top"), ("tape", "tape"), ("cork", "cork"),
                     ("wood", "wood"), ("navy", "binder_navy"), ("kraft", "binder_kraft"),
                     ("yellow", "binder_yellow"), ("pad", "pad"), ("paper", "paper")):
        textures[cle] = f"{MOD}:block/police_bench_{nom}"
    textures["lamp"] = f"{MOD}:block/{regles['lamp']}"
    return {"parent": "minecraft:block/block", "textures": textures, "elements": elements}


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
        ecrire_json(modele(etat), ASSETS / f"models/block/police_bench_{etat}.json")
    ecrire_png(planche(), ASSETS / "textures/item/police_materials.png")
    ecrire_png(objet_taser(True), ASSETS / "textures/item/taser.png")
    ecrire_png(objet_taser(False), ASSETS / "textures/item/taser_empty.png")
    taser = modele_objet("taser", TASER_BOITES + TASER_CHARGE, MAIN_TASER)
    taser["overrides"] = [{"predicate": {f"{MOD}:empty": 1}, "model": f"{MOD}:item/taser_empty"}]
    ecrire_json(taser, ASSETS / "models/item/taser.json")
    ecrire_json(modele_objet("taser_empty", TASER_BOITES + TASER_VIDE, MAIN_TASER),
                ASSETS / "models/item/taser_empty.json")
    ecrire_png(dessin(CARNET, CARNET_COULEURS), ASSETS / "textures/item/fine_book.png")
    ecrire_json(modele_objet("fine_book", CARNET_BOITES, MAIN_CARNET), ASSETS / "models/item/fine_book.json")
    ecrire_png(dessin(PORTE_PLATE, PORTE_COULEURS), ASSETS / "textures/item/cell_door.png")
    ecrire_json(modele_objet("cell_door", PORTE_BOITES, MAIN_PORTE), ASSETS / "models/item/cell_door.json")
    for nom, m in modeles_porte().items():
        ecrire_json(m, ASSETS / f"models/block/{nom}.json")
    ecrire_json(etat_porte(), ASSETS / "blockstates/cell_door.json")


if __name__ == "__main__":
    ecrire_tout()
