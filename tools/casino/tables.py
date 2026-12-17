#!/usr/bin/env python3
"""Génère le feutre des tables de blackjack et de dés (512 x 256, 16 texels par pixel de bloc).

Usage : python tools/casino/tables.py   (depuis la racine du dépôt). Pas de dépendance autre que Pillow.

L'image est le dessus de la table tel que le joueur le voit (u de 0 à 32 de sa gauche à sa droite, v de 0 (son bord) à 16 (le
côté opposé), le repère de casino/client/BlackjackWorldRenderer). Le reste de la table est fait de matières de la planche de la
roulette par tables_blender.py. Les cercles de mise sont aux places où le rendu pose les jetons.
"""
import random
from pathlib import Path

from PIL import Image, ImageDraw, ImageFont

ASSETS = Path(__file__).resolve().parents[2] / "src/main/resources/assets/oneforallsurvival"
S = 32                      # texels par pixel de bloc
TOP_W, TOP_H = 32 * S, 16 * S
# Dessiné à 32 texels par pixel puis réduit de moitié : au-delà, l'atlas des blocs (mods du pack compris) doublait.
SORTIE_W, SORTIE_H = 512, 256
IVOIRE = (240, 236, 220)
OR = (222, 180, 74)
VERT = (21, 100, 58)
ROUGE = (138, 18, 34)


def font(size):
    for name in ("arialbd.ttf", "DejaVuSans-Bold.ttf"):
        try:
            return ImageFont.truetype(name, size)
        except OSError:
            continue
    raise SystemExit("police grasse introuvable")


def grain(size, base, seed, force=6):
    """Un aplat au grain fin : lisse de près, sans les gros carrés de l'ancienne planche de 16 x 16."""
    rnd = random.Random(seed)
    img = Image.new("RGB", size, base)
    px = img.load()
    for x in range(size[0]):
        for y in range(size[1]):
            n = rnd.uniform(-force, force)
            px[x, y] = tuple(max(0, min(255, int(c + n))) for c in base)
    return img


def at(u, v):
    """Le point de l'image pour (u, v) en pixels de bloc."""
    return (u * S, (16 - v) * S)


def text(d, u, v, s, size, fill=IVOIRE):
    d.text(at(u, v), s, font=font(size), fill=fill, anchor="mm", stroke_width=2, stroke_fill=(10, 30, 20))


def circle(d, u, v, r, width=5, fill=OR):
    x, y = at(u, v)
    d.ellipse([x - r * S, y - r * S, x + r * S, y + r * S], outline=fill, width=width)


def top(felt, seed):
    """Le dessus : le feutre et son filet d'or. Le bourrelet du modèle (tables_blender.py) couvre les 1,4 pixels du bord."""
    img = grain((TOP_W, TOP_H), felt, seed)
    d = ImageDraw.Draw(img)
    m = int(1.75 * S)
    d.rounded_rectangle([m, m, TOP_W - m - 1, TOP_H - m - 1], radius=S, outline=OR, width=3)
    return img


def blackjack():
    img = top(VERT, 21)
    d = ImageDraw.Draw(img)
    for i in range(5):
        u = 4.4 + 5.8 * i
        circle(d, u, 3.2, 1.3)
        circle(d, u, 3.2, 1.05, 2, IVOIRE)
        text(d, u, 3.2, str(i + 1), 30)
    text(d, 16, 9.0, "BLACKJACK PAIE 3 CONTRE 2", 46, OR)
    text(d, 16, 7.3, "LA BANQUE TIRE JUSQU'\u00c0 17", 30)
    text(d, 16, 12.4, "BANQUE", 34)
    return img


def dice():
    img = top(ROUGE, 33)
    d = ImageDraw.Draw(img)
    for u, name in ((8.25, "PLACE 1"), (22.25, "PLACE 2")):
        x0, y0 = at(u - 4.0, 10.2)
        x1, y1 = at(u + 4.0, 5.6)
        d.rounded_rectangle([x0, y0, x1, y1], radius=26, outline=IVOIRE, width=4)
        text(d, u, 4.5, name, 36)
    for u in (14.0, 18.0):
        circle(d, u, 11.2, 1.6)
        circle(d, u, 11.2, 1.35, 2, IVOIRE)
    text(d, 8.5, 11.2, "MISES", 32)
    text(d, 23.5, 11.2, "MISES", 32)
    text(d, 16, 13.6, "DUEL DE D\u00c9S", 26, OR)
    text(d, 16, 3.1, "LE PLUS GRAND TOTAL GAGNE", 28, OR)
    return img


def main():
    for name, dessus in (("blackjack_table", blackjack()), ("dice_table", dice())):
        dessus.resize((SORTIE_W, SORTIE_H), Image.LANCZOS).save(ASSETS / "textures/block" / (name + ".png"), optimize=True)
        print("feutre ecrit :", name)


if __name__ == "__main__":
    main()
