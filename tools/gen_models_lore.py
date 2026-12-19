#!/usr/bin/env python3
"""Genere, pour CHAQUE document du catalogue de lore (html/lore/documents.json), son bloc pose et son objet :
modele 3D propre (blockstate, modele de bloc, modele d'objet a transformations d'affichage), texture propre (avec
l'identifiant `MAT-007` ecrit en police pixel), et les entrees de langue. Relancable : ajouter un document au catalogue
cree son bloc, son objet et son modele (le registre Java les enregistre en boucle depuis le meme catalogue).

    python tools/gen_models_lore.py

Familles de formes (choisies d'apres le catalogue, puis variees par identifiant : epaisseur, taille, couleurs, elastique,
signet, onglet, feuillets qui depassent, sceau...) :
  carnet           carnet personnel relie (MAT, forme NOTEBOOK)
  chemise          rapport : chemise cartonnee a feuillets qui depassent et onglet (MAT, forme FOLDER)
  classeur         compte rendu / note conjointe : classeur a dos et pince (MAT, forme FOLDER)
  cassette         enregistrement audio (AUD)
  dossier_cachete  communication privee : dossier sombre au ruban et au sceau (COM)
  feuille          secours : une feuille seule (formes SHEET et USB du catalogue)
Palette : papier creme et encre brune pour MAT, sombre pour AUD, gris-bleu pour COM.
Sorties (src/main/resources/assets/oneforallsurvival/) : blockstates/, models/block/, models/item/, textures/block/,
lore/models.json (famille, hauteur, emprise de chaque document : lu par le bloc Java), lignes `lore_*` des deux langues.
"""
import json
import math
import random
import re
import sys
from pathlib import Path

sys.path.insert(0, str(Path(__file__).resolve().parent))
import gen_textures_lore as T  # noqa: E402
from gen_textures_lore import Box, D, FACE_MC, mix, rect_dessus, semence, texte_dessus  # noqa: E402

RACINE = Path(__file__).resolve().parent.parent
ASSETS = RACINE / "src/main/resources/assets/oneforallsurvival"
CATALOGUE = ASSETS / "html/lore/documents.json"
MODID = "oneforallsurvival"

CREME = (236, 228, 204)
CREME_FONCE = (214, 204, 176)
ENCRE = (74, 52, 36)
ROUGE = (150, 40, 36)

# --- Palettes par collection --------------------------------------------------------------------------------------
COUVERTURES_MAT = [(92, 62, 40), (46, 62, 50), (38, 48, 74), (92, 38, 38), (44, 40, 38), (112, 88, 54), (72, 72, 62)]
MANILLES = [(206, 172, 112), (196, 164, 106), (214, 184, 128), (178, 160, 124), (188, 168, 132), (204, 178, 120)]
CLASSEURS = [(40, 56, 88), (54, 82, 66), (96, 44, 46), (64, 66, 74)]
COQUES_AUD = [(26, 26, 30), (36, 34, 40), (30, 38, 46), (44, 36, 32), (22, 30, 28), (40, 40, 44)]
ACCENTS_AUD = [(170, 44, 38), (206, 150, 48), (44, 130, 140), (210, 210, 200), (120, 70, 150)]
ARDOISES_COM = [(52, 64, 80), (42, 52, 68), (64, 76, 92), (36, 44, 58), (58, 70, 74)]
RUBANS_COM = [(150, 168, 188), (176, 186, 198), (128, 148, 170)]
SCEAUX_COM = [(120, 28, 32), (150, 40, 36), (64, 84, 116), (96, 30, 60)]


def numero(doc_id):
    m = re.search(r"(\d+)$", doc_id)
    return int(m.group(1)) if m else 0


def famille(d):
    forme, titre, doc_id = d["shape"], d["title"].lower(), d["id"]
    if forme == "NOTEBOOK":
        return "carnet"
    if forme == "FOLDER":
        return "classeur" if ("compte rendu" in titre or "note conjointe" in titre) else "chemise"
    if forme == "CASSETTE":
        return "dossier_cachete" if doc_id.startswith("COM-") else "cassette"
    return "feuille"


# --- Decors partages ----------------------------------------------------------------------------------------------
def etiquette_deco(doc_id, deux_lignes, papier=CREME, encre=ENCRE):
    """Decor d'une etiquette : cadre fin et identifiant ecrit (sur le dessus seulement)."""

    def deco(face, img, b):
        if face != "top":
            return
        p = img.load()
        for x in range(img.width):
            p[x, 0] = mix(papier, 0.8)
            p[x, img.height - 1] = mix(papier, 0.8)
        for y in range(img.height):
            p[0, y] = mix(papier, 0.8)
            p[img.width - 1, y] = mix(papier, 0.8)
        a, n = T.id_en_deux_lignes(doc_id)
        uc, vc = (b.u0 + b.u1) / 2, (b.v0 + b.v1) / 2
        if deux_lignes and n:
            x = img.width // 2 - T.text_width(a) // 2
            y = max(1, (img.height - 11) // 2)
            T.draw_text(img, a, x, y, encre + (255,))
            T.draw_text(img, n, img.width // 2 - T.text_width(n) // 2, y + 6, encre + (255,))
        else:
            texte_dessus(b, img, doc_id, uc, vc, encre)

    return deco


def pages_cotes(face, img, b):
    """Tranche de feuilles : une rangee sur deux plus foncee."""
    if face == "top":
        return
    p = img.load()
    for y in range(img.height):
        if y % 2 == 1:
            for x in range(img.width):
                p[x, y] = mix(p[x, y], 0.88)


def lignes_de_texte(face, img, b):
    """Feuillets vus de dessus : lignes d'ecriture brune."""
    if face != "top":
        pages_cotes(face, img, b)
        return
    rnd = random.Random(semence(b.nom))
    p = img.load()
    for y in range(3, img.height - 2, 3):
        for x in range(3, img.width - 3):
            if rnd.random() < 0.82:
                p[x, y] = ENCRE + (255,)


def bande(couleur, ligne):
    """Decor : une bande horizontale d'une rangee de texels a la hauteur `ligne` du dessus."""

    def deco(face, img, b):
        if face == "top" and 0 <= ligne < img.height:
            p = img.load()
            for x in range(img.width):
                p[x, ligne] = couleur + (255,)

    return deco


# --- Les familles --------------------------------------------------------------------------------------------------
def carnet(d, rang, rnd):
    W, L, T_ = rnd.choice([9, 10, 10.5, 11]), rnd.choice([12, 13, 13.5, 14]), rnd.choice([2.5, 3, 3.5])
    hw, hl, sw = W / 2, L / 2, 1.0
    couv = COUVERTURES_MAT[rang % len(COUVERTURES_MAT)]
    contour = mix(couv, 0.7)
    lw = 4.8
    lu0 = -hw + sw + 0.6
    cadre_or = rnd.random() < 0.5

    def deco_couverture(face, img, b):
        if face != "top":
            return
        p = img.load()
        if cadre_or:
            for x in range(2, img.width - 2):
                p[x, 2] = (150, 120, 60, 255)
                p[x, img.height - 3] = (150, 120, 60, 255)
            for y in range(2, img.height - 2):
                p[2, y] = (150, 120, 60, 255)
                p[img.width - 3, y] = (150, 120, 60, 255)
        for cx, cy in ((0, 0), (img.width - 1, 0), (0, img.height - 1), (img.width - 1, img.height - 1)):
            for dx in range(3):
                for dy in range(3):
                    x = cx + dx if cx == 0 else cx - dx
                    y = cy + dy if cy == 0 else cy - dy
                    if dx + dy < 3:
                        p[x, y] = mix(couv, 0.75)

    boites = [
        Box("dos", -hw + sw, hw, -hl, hl, 0, 0.6, couv, edge=contour),
        Box("tranche", -hw, -hw + sw, -hl, hl, 0, T_, mix(couv, 0.8), edge=contour),
        Box("pages", -hw + sw, hw - 0.5, -hl + 0.5, hl - 0.5, 0.6, T_ - 0.6, CREME, 4, deco=pages_cotes),
        Box("couverture", -hw + sw, hw, -hl, hl, T_ - 0.6, T_, couv, edge=contour, deco=deco_couverture),
    ]
    if rang % 2 == 0:  # elastique noir
        eu = hw - 2.6
        boites.append(Box("elastique", eu, eu + 0.8, -hl - 0.15, hl + 0.15, 0, T_ + 0.15, (22, 22, 26), 2))
    if rang % 3 == 0:  # signet rouge qui depasse
        boites.append(Box("signet", 0.4, 1.0, hl - 0.3, hl + 0.9, 0.6, 0.95, ROUGE, 3))
    boites.append(Box("etiquette", lu0, lu0 + lw, hl - 4.8, hl - 0.6, T_, T_ + 0.08, CREME, 3,
                      deco=etiquette_deco(d["id"], True)))
    return boites


def chemise(d, rang, rnd):
    W, L, T_ = rnd.choice([10, 10.5, 11]), rnd.choice([12, 12.5, 13]), rnd.choice([1.6, 2.2, 2.8])
    hw, hl = W / 2, L / 2
    carton = MANILLES[rang % len(MANILLES)]
    depasse = rnd.choice([0.8, 1.2, 1.5])
    onglet_u = rnd.choice([-hw + 0.6, -hw + 3.8, hw - 3.8 - 0.6 + 0.0])

    def deco_face(face, img, b):
        if face != "top":
            return
        p = img.load()
        # tampon rouge en bandeau en haut de la face avant (cote du fond)
        for y in range(2, 6):
            for x in range(img.width // 4, img.width - img.width // 4):
                p[x, y] = ROUGE + (255,) if (x + y) % 5 else mix(ROUGE, 1.2)

    boites = [
        Box("dos", -hw, hw, -hl, hl, 0, 0.4, mix(carton, 0.92), edge=mix(carton, 0.7)),
        Box("feuillets", -hw + 0.5, hw - 0.5, -hl + 0.8, hl + depasse, 0.4, T_ - 0.4, CREME, 4, deco=lignes_de_texte),
        Box("pli", -hw, -hw + 0.45, -hl, hl, 0.4, T_ - 0.4, mix(carton, 0.82)),
        Box("face", -hw + 0.45, hw, -hl, hl, T_ - 0.4, T_, carton, 6, edge=mix(carton, 0.7), deco=deco_face),
        Box("onglet", onglet_u, onglet_u + 3.2, hl, hl + 1.0, T_ - 0.4, T_, mix(carton, 1.05), 4,
            deco=bande(ROUGE if rang % 2 else (40, 70, 110), 1)),
        Box("etiquette", -2.6, 2.6, -hl + 1.0, -hl + 5.2, T_, T_ + 0.08, CREME, 3, deco=etiquette_deco(d["id"], True)),
    ]
    if rang % 2 == 1:  # elastique de fermeture
        eu = hw - 2.0
        boites.append(Box("elastique", eu, eu + 0.6, -hl - 0.12, hl + 0.12, 0, T_ + 0.12, (60, 56, 52), 2))
    return boites


def classeur(d, rang, rnd):
    W, L, T_ = rnd.choice([10.5, 11]), rnd.choice([13.5, 14]), rnd.choice([3.2, 3.6])
    hw, hl, ds = W / 2, L / 2, 1.4
    couv = CLASSEURS[rang % len(CLASSEURS)]

    def deco_dos(face, img, b):
        p = img.load()
        if face == "left":  # tranche du dos : identifiant sur etiquette blanche
            for y in range(2, img.height - 2):
                for x in range(2, img.width - 2):
                    p[x, y] = (232, 232, 226, 255)
            texte = d["id"]
            x = img.width // 2 - T.text_width(texte) // 2
            T.draw_text(img, texte, x, img.height // 2 - 2, (30, 30, 34, 255))
        elif face == "top":
            for y in range(img.height):
                p[img.width // 2, y] = mix(p[img.width // 2, y], 0.7)

    boites = [
        Box("dos", -hw + ds, hw, -hl, hl, 0, 0.7, couv, edge=mix(couv, 0.7)),
        Box("tranche", -hw, -hw + ds, -hl, hl, 0, T_, mix(couv, 0.85), edge=mix(couv, 0.65), deco=deco_dos),
        Box("pages", -hw + ds, hw - 0.4, -hl + 0.4, hl - 0.4, 0.7, T_ - 0.7, CREME, 4, deco=pages_cotes),
        Box("couverture", -hw + ds, hw, -hl, hl, T_ - 0.7, T_, couv, 4, edge=mix(couv, 0.7)),
        Box("pince", -hw + ds, -hw + ds + 1.2, -hl + 1.0, hl - 1.0, T_, T_ + 0.3, (176, 178, 184), 6, edge=(110, 112, 120)),
        Box("etiquette", -hw + ds + 1.4, -hw + ds + 6.2, hl - 5.6, hl - 1.2, T_, T_ + 0.08, CREME, 3,
            deco=etiquette_deco(d["id"], True)),
    ]
    return boites


def cassette(d, rang, rnd):
    W, L, T_ = rnd.choice([11, 11.5]), rnd.choice([7, 7.5]), rnd.choice([1.6, 2.0, 2.4])
    hw, hl = W / 2, L / 2
    coque = COQUES_AUD[rang % len(COQUES_AUD)]
    accent = ACCENTS_AUD[rang % len(ACCENTS_AUD)]
    papier = rnd.choice([CREME, (214, 218, 210), (226, 214, 180)])

    def deco_coque(face, img, b):
        if face != "top":
            return
        # etiquette du haut (cote du fond), fenetre et bobines au milieu, tete de lecture en bas
        rect_dessus(b, img, -hw + 0.6, hw - 0.6, 0.6, hl - 0.35, papier)
        rect_dessus(b, img, -hw + 0.6, hw - 0.6, hl - 0.8, hl - 0.35, accent)
        texte_dessus(b, img, d["id"], 0, (0.6 + hl - 0.8) / 2, ENCRE)
        rect_dessus(b, img, -3.4, 3.4, -1.3, 0.3, (12, 12, 14))
        for ru in (-1.8, 1.8):
            cx, cy = b.haut_x(ru), b.haut_y(-0.5)
            p = img.load()
            for dx in range(-3, 4):
                for dy in range(-3, 4):
                    if dx * dx + dy * dy <= 9 and 0 <= cx + dx < img.width and 0 <= cy + dy < img.height:
                        p[cx + dx, cy + dy] = (196, 196, 200, 255) if dx * dx + dy * dy > 2 else (70, 70, 78, 255)
        rect_dessus(b, img, -3.6, 3.6, -hl + 0.2, -hl + 1.4, mix(coque, 1.5))

    boites = [Box("coque", -hw, hw, -hl, hl, 0, T_, coque, 4, edge=mix(coque, 1.6), deco=deco_coque),
              Box("tete", -1.8, 1.8, -hl - 0.6, -hl, 0.4, T_ - 0.5, (150, 150, 156), 8)]
    if rang % 2 == 0:  # languette d'accent sur le dessus
        boites.append(Box("languette", hw - 1.4, hw - 0.6, hl - 0.6, hl, T_, T_ + 0.12, accent, 3))
    else:  # autocollant de tranche, sur le petit cote droit
        boites.append(Box("autocollant", hw, hw + 0.08, -2.0, 2.0, 0.3, T_ - 0.3, papier, 3))
    return boites


def dossier_cachete(d, rang, rnd):
    W, L, T_ = rnd.choice([10, 10.5]), rnd.choice([13, 13.5]), rnd.choice([1.4, 1.8, 2.2])
    hw, hl = W / 2, L / 2
    ardoise = ARDOISES_COM[rang % len(ARDOISES_COM)]
    ruban = RUBANS_COM[rang % len(RUBANS_COM)]
    cire = SCEAUX_COM[rang % len(SCEAUX_COM)]
    sceau_u = rnd.choice([-1.5, 0.0, 1.5])

    def deco_corps(face, img, b):
        if face != "top":
            return
        p = img.load()
        # rabat de l'enveloppe : deux obliques qui se rejoignent au milieu, cote du fond
        for y in range(img.height // 2 - 1):
            f = y / (img.height / 2 - 1)
            for x in range(img.width):
                if abs(x - img.width / 2) <= (1 - f) * img.width / 2 and abs(x - img.width / 2) >= (1 - f) * img.width / 2 - 1.2:
                    p[x, y] = mix(ardoise, 0.6)
        for x in range(2, img.width - 2):
            p[x, img.height - 4] = mix(ardoise, 1.25)

    def deco_ruban(face, img, b):
        if face != "top":
            return
        texte_dessus(b, img, d["id"], 0.0, (b.v0 + b.v1) / 2, (24, 30, 42))

    boites = [
        Box("corps", -hw, hw, -hl, hl, 0, T_, ardoise, 4, edge=mix(ardoise, 0.7), deco=deco_corps),
        Box("ruban", -hw - 0.1, hw + 0.1, -2.6, -0.6, 0, T_ + 0.07, ruban, 3, deco=deco_ruban),
        Box("sceau", sceau_u - 1.2, sceau_u + 1.2, hl - 4.4, hl - 2.0, T_, T_ + 0.41, cire, 6, edge=mix(cire, 0.7)),
        Box("sceau_pans", sceau_u - 1.2, sceau_u + 1.2, hl - 4.4, hl - 2.0, T_, T_ + 0.45, mix(cire, 0.9), 6, rot45=True),
    ]
    if rang % 2 == 1:  # coins renforces
        for cu in (-hw, hw - 1.0):
            boites.append(Box("coin", cu, cu + 1.0, -hl, -hl + 1.0, 0, T_ + 0.1, mix(ardoise, 0.55), 3))
    return boites


def feuille(d, rang, rnd):
    W, L = rnd.choice([10, 11]), rnd.choice([13, 14])
    hw, hl = W / 2, L / 2
    return [
        Box("feuille", -hw, hw, -hl, hl, 0, 0.7, CREME, 5, edge=CREME_FONCE, deco=lignes_de_texte),
        Box("etiquette", -2.6, 2.6, -hl + 1.0, -hl + 5.2, 0.7, 0.78, CREME, 3, deco=etiquette_deco(d["id"], True)),
    ]


FAMILLES = {"carnet": carnet, "chemise": chemise, "classeur": classeur, "cassette": cassette,
            "dossier_cachete": dossier_cachete, "feuille": feuille}

# --- Affichage : mains, inventaire, sol, cadre (reglees d'apres les captures du jeu) -------------------------------
AFFICHAGE = {
    "gui": {"rotation": [70, 180, 0], "translation": [0, 0, 0], "scale": [1.25, 1.25, 1.25]},
    "ground": {"rotation": [0, 0, 0], "translation": [0, 2, 0], "scale": [0.5, 0.5, 0.5]},
    "fixed": {"rotation": [-90, 0, 0], "translation": [0, 0, 0], "scale": [0.9, 0.9, 0.9]},
    "thirdperson_righthand": {"rotation": [-90, 0, 0], "translation": [0, 3, 1], "scale": [0.5, 0.5, 0.5]},
    "thirdperson_lefthand": {"rotation": [-90, 0, 0], "translation": [0, 3, 1], "scale": [0.5, 0.5, 0.5]},
    "firstperson_righthand": {"rotation": [60, 180, 0], "translation": [-1, 3, -1], "scale": [0.45, 0.45, 0.45]},
    "firstperson_lefthand": {"rotation": [60, 180, 0], "translation": [1, 3, -1], "scale": [0.45, 0.45, 0.45]},
    "head": {"rotation": [0, 0, 0], "translation": [0, 13, 0], "scale": [0.9, 0.9, 0.9]},
}


def arrondi(v):
    return round(v, 4)


def elements(boites, rects, decalage_y):
    out = []
    for i, b in enumerate(boites):
        x0, x1 = 8 - b.u1, 8 - b.u0
        z0, z1 = 8 + b.v0, 8 + b.v1
        el = {"name": b.nom, "from": [arrondi(x0), arrondi(b.y0 + decalage_y), arrondi(z0)],
              "to": [arrondi(x1), arrondi(b.y1 + decalage_y), arrondi(z1)], "faces": {}}
        if b.rot45:
            el["rotation"] = {"origin": [arrondi((x0 + x1) / 2), arrondi(b.y0 + decalage_y), arrondi((z0 + z1) / 2)],
                              "axis": "y", "angle": 45}
        for f in b.faces:
            x, y, w, h = rects[(i, f)]
            k = 16.0 / TAILLE[0]
            u0, v0, u1, v1 = x * k, y * k, (x + w) * k, (y + h) * k
            uv = [arrondi(u1), arrondi(v1), arrondi(u0), arrondi(v0)] if f == "top" else [arrondi(u0), arrondi(v0), arrondi(u1), arrondi(v1)]
            el["faces"][FACE_MC[f]] = {"uv": uv, "texture": "#t"}
        out.append(el)
    return out


TAILLE = [64]


def emprise(boites):
    x0 = z0 = 99.0
    x1 = z1 = -99.0
    for b in boites:
        ax0, ax1, az0, az1 = 8 - b.u1, 8 - b.u0, 8 + b.v0, 8 + b.v1
        if b.rot45:
            cx, cz, r = (ax0 + ax1) / 2, (az0 + az1) / 2, math.hypot(ax1 - ax0, az1 - az0) / 2
            ax0, ax1, az0, az1 = cx - r, cx + r, cz - r, cz + r
        x0, x1, z0, z1 = min(x0, ax0), max(x1, ax1), min(z0, az0), max(z1, az1)
    return [math.floor(x0 * 2) / 2, math.floor(z0 * 2) / 2, math.ceil(x1 * 2) / 2, math.ceil(z1 * 2) / 2]


def ecrire_json(chemin, objet):
    chemin.parent.mkdir(parents=True, exist_ok=True)
    chemin.write_text(json.dumps(objet, indent=2, ensure_ascii=False) + "\n", encoding="utf-8", newline="\n")


def nom_registre(doc_id):
    return "lore_" + doc_id.lower().replace("-", "_")


def generer(d, rang):
    fam = famille(d)
    rnd = random.Random(semence(d["id"]))
    boites = FAMILLES[fam](d, rang, rnd)
    image, rects = T.construire(d["id"], boites)
    TAILLE[0] = image.width
    nom = nom_registre(d["id"])
    hauteur_max = max(b.y1 for b in boites)
    hauteur = max(1, math.ceil(hauteur_max - 1e-6))
    (ASSETS / "textures/block").mkdir(parents=True, exist_ok=True)
    image.save(ASSETS / f"textures/block/{nom}.png")
    textures = {"t": f"{MODID}:block/{nom}", "particle": f"{MODID}:block/{nom}"}
    ecrire_json(ASSETS / f"models/block/{nom}.json",
                {"ambientocclusion": False, "textures": textures, "elements": elements(boites, rects, 0)})
    decalage = 8 - hauteur_max / 2  # l'objet est centre dans sa case : il tourne autour de son milieu
    ecrire_json(ASSETS / f"models/item/{nom}.json",
                {"ambientocclusion": False, "textures": textures, "elements": elements(boites, rects, decalage),
                 "display": AFFICHAGE})
    variantes = {}
    for facing, y in (("north", 0), ("east", 90), ("south", 180), ("west", 270)):
        v = {"model": f"{MODID}:block/{nom}"}
        if y:
            v["y"] = y
        variantes[f"facing={facing}"] = v
    ecrire_json(ASSETS / f"blockstates/{nom}.json", {"variants": variantes})
    return {"family": fam, "height": hauteur, "box": emprise(boites)}


# --- Langues : seules les lignes `lore_*` sont gerees ici ---------------------------------------------------------
CLES_GEREES = re.compile(r'^\s*"(block\.oneforallsurvival\.lore_|tooltip\.oneforallsurvival\.lore\.)')
TOOLTIPS = {
    "fr_fr": {"tooltip.oneforallsurvival.lore.read": "Clic droit : lire",
              "tooltip.oneforallsurvival.lore.place": "Accroupi + clic droit sur une surface : poser"},
    "en_us": {"tooltip.oneforallsurvival.lore.read": "Right click: read",
              "tooltip.oneforallsurvival.lore.place": "Sneak + right click on a surface: place"},
}


def maj_langue(code, docs):
    chemin = ASSETS / f"lang/{code}.json"
    brut = chemin.read_bytes().decode("utf-8")
    nl = "\r\n" if "\r\n" in brut else "\n"
    lignes = brut.split(nl)
    # retire les anciennes lignes gerees et la fin « } »
    while lignes and lignes[-1] == "":
        lignes.pop()
    assert lignes[-1].strip() == "}", "fin de fichier de langue inattendue : " + lignes[-1]
    corps = [ln for ln in lignes[:-1] if not CLES_GEREES.match(ln)]
    # la derniere ligne restante doit finir par une virgule (on ajoute apres)
    while corps and not corps[-1].strip():
        corps.pop()
    if not corps[-1].rstrip().endswith(",") and not corps[-1].rstrip().endswith("{"):
        corps[-1] = corps[-1].rstrip() + ","
    nouvelles = {}
    for d in docs:
        nouvelles[f"block.{MODID}.{nom_registre(d['id'])}"] = d["title"]
    nouvelles.update(TOOLTIPS[code])
    items = list(nouvelles.items())
    for i, (cle, val) in enumerate(items):
        corps.append("  " + json.dumps(cle) + ": " + json.dumps(val, ensure_ascii=False) + ("," if i < len(items) - 1 else ""))
    chemin.write_bytes((nl.join(corps + ["}"]) + nl).encode("utf-8"))
    json.loads(chemin.read_text(encoding="utf-8"))  # doit rester du JSON valide


def nettoyer(docs):
    """Retire l'ancien bloc unique `lore_document` et ses cinq formes, et les fichiers de documents disparus."""
    anciens = ["blockstates/lore_document.json", "models/item/lore_document.json", "textures/item/lore_document.png"]
    anciens += [f"models/block/lore_document_{f}.json" for f in ("sheet", "folder", "notebook", "cassette", "usb")]
    anciens += [f"textures/block/lore_{f}.png" for f in ("sheet", "folder", "notebook", "cassette", "usb")]
    for a in anciens:
        (ASSETS / a).unlink(missing_ok=True)
    vivants = {nom_registre(d["id"]) for d in docs}
    motif = re.compile(r"^lore_[a-z]+_\d+$")
    for sous, ext in (("blockstates", ".json"), ("models/block", ".json"), ("models/item", ".json"),
                      ("textures/block", ".png")):
        for f in (ASSETS / sous).glob("lore_*" + ext):
            if motif.match(f.stem) and f.stem not in vivants:
                f.unlink()


def main():
    docs = json.loads(CATALOGUE.read_text(encoding="utf-8"))
    nettoyer(docs)
    vus = {}
    meta = {}
    for d in docs:
        fam = famille(d)
        rang = vus.get(fam, 0)
        vus[fam] = rang + 1
        meta[d["id"]] = generer(d, rang)
    ecrire_json(ASSETS / "lore/models.json", meta)
    for code in ("fr_fr", "en_us"):
        maj_langue(code, docs)
    print(len(docs), "documents :", {f: n for f, n in sorted(vus.items())})


if __name__ == "__main__":
    main()
