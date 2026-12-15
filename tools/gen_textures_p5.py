#!/usr/bin/env python3
"""Textures du lot P5 du policier : sifflet, transmetteur d'alarme et enregistreur de passage (faces des blocs selon
l'état de la machine), et le repère de la zone. Dessinées ici, au pixel près, dans le style bricolage et récupération du
serveur : tôle rivetée, bandes jaune et noir de la scène de crime, voyants de couleur.

    python tools/gen_textures_p5.py
"""
from pathlib import Path

from PIL import Image, ImageDraw

ASSETS = Path(__file__).resolve().parent.parent / "src/main/resources/assets/oneforallsurvival/textures"

K = (20, 18, 20)          # contour
TOLE = (92, 104, 118)     # tôle bleu nuit
TOLE_CLAIRE = (128, 142, 158)
TOLE_SOMBRE = (58, 66, 78)
ACIER = (168, 172, 178)
JAUNE = (232, 190, 40)
NOIR = (34, 32, 30)
ROUGE = (200, 52, 44)
ROUGE_SOMBRE = (96, 28, 26)
VERT = (88, 214, 112)
VERT_SOMBRE = (30, 70, 40)
BLEU = (96, 190, 255)
BLEU_SOMBRE = (26, 54, 84)
BLANC = (246, 244, 226)
OR = (236, 196, 120)
LAITON = (196, 140, 72)
LAITON_SOMBRE = (132, 88, 44)


def toile():
    img = Image.new("RGBA", (16, 16), (0, 0, 0, 0))
    return img, ImageDraw.Draw(img)


def tole(d, base=TOLE):
    """Le fond commun des blocs : tôle, arêtes claires en haut et à gauche, sombres en bas et à droite, rivets."""
    d.rectangle((0, 0, 15, 15), fill=base)
    d.line((0, 0, 15, 0), fill=TOLE_CLAIRE)
    d.line((0, 0, 0, 15), fill=TOLE_CLAIRE)
    d.line((0, 15, 15, 15), fill=TOLE_SOMBRE)
    d.line((15, 0, 15, 15), fill=TOLE_SOMBRE)
    for x, y in ((2, 2), (13, 2), (2, 13), (13, 13)):
        d.point((x, y), fill=ACIER)
        d.point((x + 1, y + 1) if x < 8 and y < 8 else (x - 1, y - 1), fill=TOLE_SOMBRE)


def bande_danger(d, y0, y1):
    """Une bande jaune et noire, en diagonale, entre deux lignes."""
    for y in range(y0, y1 + 1):
        for x in range(1, 15):
            d.point((x, y), fill=JAUNE if ((x + y) // 2) % 2 == 0 else NOIR)


def disque(d, cx, cy, r, fill, contour=K):
    d.ellipse((cx - r, cy - r, cx + r, cy + r), fill=fill, outline=contour)


def voyant(d, x, y, couleur):
    d.rectangle((x, y, x + 1, y + 1), fill=couleur, outline=K)


# --- Sifflet (objet) ---------------------------------------------------------------------------------------------

def sifflet():
    img, d = toile()
    # le corps : un tube d'acier avec la fenêtre, l'embouchure en haut à gauche, la boule à l'intérieur
    d.rectangle((3, 6, 12, 11), fill=ACIER, outline=K)
    d.rectangle((1, 7, 3, 9), fill=ACIER, outline=K)          # l'embouchure
    d.rectangle((4, 7, 11, 7), fill=(222, 226, 232))           # reflet
    d.rectangle((6, 4, 9, 6), fill=TOLE_SOMBRE, outline=K)     # la fenêtre
    d.rectangle((7, 5, 8, 5), fill=K)
    d.rectangle((4, 10, 11, 10), fill=(110, 114, 122))         # ombre
    # l'anneau et le cordon
    d.ellipse((11, 9, 14, 13), outline=K)
    d.point((12, 10), fill=ROUGE)
    d.line((13, 12, 14, 14), fill=ROUGE)
    img.save(ASSETS / "item/whistle.png")


# --- Transmetteur d'alarme -----------------------------------------------------------------------------------------

def transmetteur_cote():
    img, d = toile()
    tole(d)
    bande_danger(d, 12, 13)
    d.rectangle((4, 5, 11, 8), fill=TOLE_SOMBRE, outline=K)
    for x in (5, 7, 9):
        d.line((x, 6, x, 7), fill=ACIER)
    img.save(ASSETS / "block/alarm_transmitter_side.png")


def transmetteur_haut():
    img, d = toile()
    tole(d)
    d.line((8, 3, 8, 11), fill=ACIER)               # une antenne couchée
    d.line((5, 5, 11, 5), fill=ACIER)
    d.line((6, 7, 10, 7), fill=ACIER)
    d.point((8, 2), fill=ROUGE)
    img.save(ASSETS / "block/alarm_transmitter_top.png")


def transmetteur_face(nom, sirene, led, halo=None):
    img, d = toile()
    tole(d)
    d.rectangle((3, 2, 12, 3), fill=NOIR)
    disque(d, 7, 8, 4, sirene)
    voyant(d, 13, 6, led)
    d.arc((4, 5, 10, 11), 200, 290, fill=BLANC if halo else (150, 150, 150))
    if halo:
        for x, y in ((7, 2), (2, 8), (12, 8)):
            d.point((x, y), fill=halo)
    bande_danger(d, 13, 14)
    img.save(ASSETS / f"block/alarm_transmitter_front_{nom}.png")


# --- Enregistreur de passage ------------------------------------------------------------------------------------------

def enregistreur_cote():
    img, d = toile()
    tole(d, base=(78, 90, 104))
    d.rectangle((3, 4, 12, 11), fill=(236, 230, 206), outline=K)       # l'étiquette de dossier
    for y in (6, 8, 10):
        d.line((4, y, 11, y), fill=(120, 112, 96))
    d.rectangle((3, 4, 12, 5), fill=JAUNE, outline=K)
    img.save(ASSETS / "block/passage_recorder_side.png")


def enregistreur_haut():
    img, d = toile()
    tole(d, base=(78, 90, 104))
    d.rectangle((5, 5, 10, 10), fill=TOLE_SOMBRE, outline=K)
    d.line((6, 7, 9, 7), fill=ACIER)
    d.line((6, 9, 9, 9), fill=ACIER)
    img.save(ASSETS / "block/passage_recorder_top.png")


def enregistreur_face(nom, iris, led, lueur=None, fissure=False):
    img, d = toile()
    tole(d, base=(78, 90, 104))
    voyant(d, 2, 2, led)
    disque(d, 8, 8, 5, (30, 34, 40))
    disque(d, 8, 8, 3, iris, contour=K)
    d.point((7, 7), fill=BLANC if lueur is None else (255, 255, 255))
    if lueur:
        d.arc((2, 2, 14, 14), 0, 360, fill=lueur)
    if fissure:
        d.line((4, 4, 8, 8), fill=K)
        d.line((8, 8, 12, 11), fill=K)
        d.line((8, 8, 6, 12), fill=K)
    bande_danger(d, 14, 14)
    img.save(ASSETS / f"block/passage_recorder_front_{nom}.png")


if __name__ == "__main__":
    (ASSETS / "item").mkdir(parents=True, exist_ok=True)
    (ASSETS / "block").mkdir(parents=True, exist_ok=True)
    sifflet()
    transmetteur_cote()
    transmetteur_haut()
    transmetteur_face("running", sirene=(220, 70, 52), led=VERT)
    transmetteur_face("no_power", sirene=ROUGE_SOMBRE, led=(40, 30, 30))
    transmetteur_face("alarm", sirene=(255, 120, 80), led=VERT, halo=(255, 200, 120))
    enregistreur_cote()
    enregistreur_haut()
    enregistreur_face("running", iris=BLEU, led=VERT)
    enregistreur_face("no_power", iris=(40, 56, 74), led=(40, 30, 30))
    enregistreur_face("fault", iris=(60, 40, 40), led=ROUGE, fissure=True)
    enregistreur_face("pulse", iris=(230, 250, 255), led=VERT, lueur=(255, 240, 150))
    print("textures du lot P5 écrites")
