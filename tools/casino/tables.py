#!/usr/bin/env python3
"""Génère les textures des tables de blackjack et de dés (512 x 512, 16 texels par pixel de bloc) et les UV de leurs modèles.

Usage : python tools/casino/tables.py   (depuis la racine du dépôt). Pas de dépendance autre que Pillow.

Planche : la moitié haute est le dessus de la table tel que le joueur le voit (u de 0 à 32 de sa gauche à sa droite, v de 0
(son bord) à 16 (le côté opposé), le repère de casino/client/BlackjackWorldRenderer) ; en bas, le bois des flancs, le bois
sombre du dessous et le laiton. La géométrie des modèles ne change pas : seuls les UV sont réécrits.
Les cercles de mise sont aux places où le rendu pose les jetons (BlackjackWorldRenderer, DiceWorldRenderer).
"""
import json
import random
from pathlib import Path

from PIL import Image, ImageDraw, ImageFont

ASSETS = Path(__file__).resolve().parents[2] / "src/main/resources/assets/oneforallsurvival"
S = 32                      # texels par pixel de bloc
TOP_W, TOP_H = 32 * S, 16 * S
# Dessinée à 32 texels par pixel puis réduite de moitié : à 1024, l'atlas des blocs (mods du pack compris) passait de
# 8192 x 8192 à 16384 x 8192, trop pour certaines cartes graphiques.
SORTIE = 512
IVOIRE = (240, 236, 220)
OR = (222, 180, 74)
BOIS = (96, 58, 30)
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


def bois(size, base, seed):
    rnd = random.Random(seed)
    img = grain(size, base, seed, 4)
    d = ImageDraw.Draw(img)
    for _ in range(size[1] // 3):
        y = rnd.randrange(size[1])
        teinte = rnd.randrange(-18, 14)
        points = [(x, y + rnd.randrange(-2, 3)) for x in range(0, size[0] + 64, 64)]
        d.line(points, fill=tuple(max(0, min(255, c + teinte)) for c in base), width=rnd.choice((1, 2, 3)))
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
    """Le dessus : la lisse de bois d'un pixel tout autour, le tapis et son filet d'or."""
    img = bois((TOP_W, TOP_H), BOIS, seed + 1)
    img.paste(grain((TOP_W - 2 * S, TOP_H - 2 * S), felt, seed), (S, S))
    d = ImageDraw.Draw(img)
    d.rectangle([S, S, TOP_W - S - 1, TOP_H - S - 1], outline=OR, width=4)
    d.rectangle([S + 10, S + 10, TOP_W - S - 11, TOP_H - S - 11], outline=OR, width=1)
    d.rectangle([2, 2, TOP_W - 3, TOP_H - 3], outline=(52, 30, 14), width=4)
    return img


def blackjack():
    img = top(VERT, 21)
    d = ImageDraw.Draw(img)
    for i in range(5):
        u = 3.2 + 6.4 * i
        circle(d, u, 2.6, 1.3)
        circle(d, u, 2.6, 1.05, 2, IVOIRE)
        text(d, u, 2.6, str(i + 1), 30)
    text(d, 16, 8.6, "BLACKJACK PAIE 3 CONTRE 2", 46, OR)
    text(d, 16, 6.9, "LA BANQUE TIRE JUSQU'À 17", 30)
    text(d, 16, 13.4, "BANQUE", 34)
    x0, y0 = at(26.6, 14.8)
    x1, y1 = at(30.4, 10.8)
    d.rounded_rectangle([x0, y0, x1, y1], radius=14, outline=IVOIRE, width=3)
    return img


def dice():
    img = top(ROUGE, 33)
    d = ImageDraw.Draw(img)
    for u, name in ((8.25, "PLACE 1"), (22.25, "PLACE 2")):
        x0, y0 = at(u - 4.0, 10.2)
        x1, y1 = at(u + 4.0, 5.0)
        d.rounded_rectangle([x0, y0, x1, y1], radius=26, outline=IVOIRE, width=4)
        text(d, u, 3.6, name, 38)
    for u in (14.0, 18.0):
        circle(d, u, 12.0, 1.6)
        circle(d, u, 12.0, 1.35, 2, IVOIRE)
    text(d, 8.5, 12.2, "MISES", 32)
    text(d, 23.5, 12.2, "MISES", 32)
    text(d, 16, 14.4, "DUEL DE DÉS", 34, OR)
    text(d, 16, 1.9, "LE PLUS GRAND TOTAL GAGNE", 30, OR)
    return img


def atlas(dessus):
    img = Image.new("RGB", (1024, 1024), BOIS)
    img.paste(dessus, (0, 0))
    img.paste(grain((512, 512), (46, 29, 18), 5), (0, 512))       # uv 0,8 - 8,16 : dessous et ceinture
    img.paste(bois((512, 256), BOIS, 7), (512, 512))              # uv 8,8 - 16,12 : flancs de la lisse et pieds
    img.paste(bois((512, 256), (204, 156, 64), 9), (512, 768))    # uv 8,12 - 16,16 : la plaque de laiton
    return img


def faces(element, decalage):
    """Les UV d'un élément d'après sa place : le dessus de la table lit l'image vue par le joueur (retournée en u et v)."""
    x0, y0, z0 = element["from"]
    x1, y1, z1 = element["to"]
    uv = {}
    for name in element["faces"]:
        if (y0, y1) == (12, 14):
            if name == "up":
                uv[name] = [(32 - x0 - decalage) / 2, (16 - z0) / 2, (32 - x1 - decalage) / 2, (16 - z1) / 2]
            else:
                uv[name] = [0, 8, 8, 16] if name == "down" else [8, 8, 16, 12]
        elif (y0, y1) == (0, 8):
            uv[name] = [0, 8, 8, 16] if name in ("up", "down") else [8, 8, 16, 12]
        elif (y0, y1) == (10, 11):
            uv[name] = [0, 8, 8, 16] if name == "down" else [8, 12, 16, 16]
        else:
            uv[name] = [0, 8, 8, 16]
    return uv


def model(path, decalage):
    data = json.loads(path.read_text(encoding="utf-8"))
    for element in data["elements"]:
        for name, uv in faces(element, decalage).items():
            element["faces"][name]["uv"] = [int(n) if n == int(n) else n for n in uv]
    path.write_text(json.dumps(data, indent=2) + "\n", encoding="utf-8", newline="\n")


def main():
    for name, dessus in (("blackjack_table", blackjack()), ("dice_table", dice())):
        atlas(dessus).resize((SORTIE, SORTIE), Image.LANCZOS).save(ASSETS / "textures/block" / (name + ".png"), optimize=True)
        model(ASSETS / "models/block" / (name + ".json"), 0)
        model(ASSETS / "models/item" / (name + ".json"), 8)   # l'objet est la table recentrée (x - 8)
        print("table ecrite :", name)


if __name__ == "__main__":
    main()
