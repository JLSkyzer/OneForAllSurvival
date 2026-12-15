#!/usr/bin/env python3
"""Génère les visuels du lot B de l'agriculteur : mangeoire, abreuvoir, fumoir à bois et quatre rations fumées.

Tout est dessiné ici, sans ressource téléchargée, et reproductible (graines fixes). Style du serveur : bricolage et
récupération, bois clair raboté, paille, ficelle, bidon noirci pour le fumoir.

    python tools/gen_textures_b1.py       écrit les PNG, les modèles et les états de blocs
"""
import json
import random
from pathlib import Path

from PIL import Image

ASSETS = Path(__file__).resolve().parent.parent / "src/main/resources/assets/oneforallsurvival"
MOD = "oneforallsurvival"


def hexa(t, a=255):
    return tuple(int(t[i:i + 2], 16) for i in (0, 2, 4)) + (a,)


def image(w=16, h=16, c=None):
    return Image.new("RGBA", (w, h), hexa(c) if c else (0, 0, 0, 0))


def pt(img, x, y, c):
    if 0 <= x < img.width and 0 <= y < img.height:
        img.putpixel((x, y), hexa(c) if isinstance(c, str) else c)


def rect(img, x0, y0, x1, y1, c):
    for y in range(y0, y1 + 1):
        for x in range(x0, x1 + 1):
            pt(img, x, y, c)


def grain(img, seed, force):
    h = random.Random(seed)
    for y in range(img.height):
        for x in range(img.width):
            r, g, b, a = img.getpixel((x, y))
            if a:
                d = h.randint(-force, force)
                img.putpixel((x, y), (max(0, min(255, r + d)), max(0, min(255, g + d)), max(0, min(255, b + d)), a))
    return img


def boards(seed, clair="c9a066", moyen="b88d55", sombre="8f6a3a"):
    """Des planches horizontales rabotées, de quatre pixels de haut."""
    img = image()
    h = random.Random(seed)
    for row in range(4):
        base = h.choice([clair, moyen, clair])
        rect(img, 0, row * 4, 15, row * 4 + 2, base)
        rect(img, 0, row * 4 + 3, 15, row * 4 + 3, sombre)
        for _ in range(2):
            pt(img, h.randint(0, 15), row * 4 + h.randint(0, 2), sombre)
    return grain(img, seed + 1, 6)


def hay(seed):
    img = image(c="d9b648")
    h = random.Random(seed)
    for _ in range(40):
        x, y = h.randint(0, 15), h.randint(0, 15)
        c = h.choice(["b8932f", "ecce6a", "c9a23c"])
        for k in range(h.randint(2, 4)):
            pt(img, x + k, y, c)
    return img


def water():
    img = image(c="3f76e4")
    h = random.Random(7)
    for _ in range(26):
        pt(img, h.randint(0, 15), h.randint(0, 15), h.choice(["5a8ff0", "3568cc"]))
    return img


def soot_metal(seed, base="4a4540", clair="615a52", sombre="2e2a27"):
    img = image(c=base)
    h = random.Random(seed)
    for y in range(16):
        for x in range(16):
            if h.random() < 0.18:
                pt(img, x, y, h.choice([clair, sombre]))
    for y in (0, 15):
        rect(img, 0, y, 15, y, sombre)
    for x in (0, 15):
        rect(img, x, 0, x, 15, sombre)
    return img


def smoker_front(lit):
    img = soot_metal(11)
    rect(img, 3, 3, 12, 12, "2a2622")          # porte
    rect(img, 4, 4, 11, 11, "1c1916")          # intérieur
    for y in (5, 7, 9):                          # grille
        rect(img, 4, y, 11, y, "3a342f")
    if lit:
        rect(img, 5, 9, 10, 11, "e8791a")
        rect(img, 6, 8, 9, 10, "ffb52e")
        pt(img, 7, 7, "ffd86a")
    rect(img, 2, 13, 13, 14, "8f6a3a")          # tablette de bois
    pt(img, 12, 7, "c9a066")                     # poignée
    return img


def smoker_top():
    img = soot_metal(12)
    rect(img, 5, 5, 10, 10, "2a2622")
    rect(img, 6, 6, 9, 9, "100e0c")
    return img


def smoker_side():
    img = soot_metal(13)
    rect(img, 0, 12, 15, 15, "8f6a3a")
    for x in range(0, 16, 4):
        pt(img, x, 13, "c9a066")
    return img


def ration(corps, bord, sel=False, poisson=False):
    """Une ration fumée : bande brune, fil, grain de sel pour les salées."""
    img = image()
    if poisson:
        for i in range(10):
            rect(img, 3 + i // 2, 5 + (i % 3), 5 + i, 6 + (i % 3), corps)
        rect(img, 11, 4, 13, 10, corps)
        pt(img, 4, 6, "1c1916")
    else:
        rect(img, 3, 4, 12, 11, corps)
        rect(img, 4, 3, 11, 3, corps)
        rect(img, 4, 12, 11, 12, corps)
    for y in range(3, 13):
        for x in range(3, 13):
            if img.getpixel((x, y))[3] and (x + y) % 5 == 0:
                pt(img, x, y, bord)
    rect(img, 7, 2, 7, 13, "d8c9a0") if not poisson else rect(img, 8, 3, 8, 12, "d8c9a0")  # ficelle
    if sel:
        h = random.Random(5)
        for _ in range(10):
            pt(img, h.randint(4, 11), h.randint(4, 11), "f4f1ea")
    return img


def ecrire(chemin, img):
    chemin.parent.mkdir(parents=True, exist_ok=True)
    img.save(chemin)


def json_ecrire(chemin, obj):
    chemin.parent.mkdir(parents=True, exist_ok=True)
    chemin.write_text(json.dumps(obj, indent=2) + "\n", encoding="utf-8")


def boite(nom, a, b, tex):
    face = {"texture": tex}
    return {"name": nom, "from": a, "to": b, "faces": {d: dict(face) for d in ("north", "south", "east", "west", "up", "down")}}


def bac(remplissage_tex, hauteur):
    """Un bac de bois : fond et quatre bords ; un remplissage (paille ou eau) jusqu'à la hauteur donnée."""
    elements = [boite("fond", [0, 0, 0], [16, 3, 16], "#wood"),
                boite("bord_ouest", [0, 3, 0], [2, 9, 16], "#wood"),
                boite("bord_est", [14, 3, 0], [16, 9, 16], "#wood"),
                boite("bord_nord", [2, 3, 0], [14, 9, 2], "#wood"),
                boite("bord_sud", [2, 3, 14], [14, 9, 16], "#wood")]
    if hauteur:
        elements.append(boite("contenu", [2, 3, 2], [14, hauteur, 14], "#fill"))
    return elements


def main():
    tex = ASSETS / "textures"
    ecrire(tex / "block/feeder_wood.png", boards(21))
    ecrire(tex / "block/feeder_hay.png", hay(22))
    ecrire(tex / "block/trough_wood.png", boards(23, "b9a47a", "a38f66", "7a6a48"))
    ecrire(tex / "block/trough_water.png", water())
    ecrire(tex / "block/wood_smoker_front.png", smoker_front(False))
    ecrire(tex / "block/wood_smoker_front_lit.png", smoker_front(True))
    ecrire(tex / "block/wood_smoker_top.png", smoker_top())
    ecrire(tex / "block/wood_smoker_side.png", smoker_side())
    ecrire(tex / "item/smoked_meat.png", ration("8c4a2b", "6b3419"))
    ecrire(tex / "item/salted_smoked_meat.png", ration("8c4a2b", "6b3419", sel=True))
    ecrire(tex / "item/smoked_fish.png", ration("a8703f", "7d4a24", poisson=True))
    ecrire(tex / "item/salted_smoked_fish.png", ration("a8703f", "7d4a24", sel=True, poisson=True))

    models = ASSETS / "models"
    json_ecrire(models / "block/feeder.json", {
        "parent": "minecraft:block/block",
        "textures": {"particle": f"{MOD}:block/feeder_wood", "wood": f"{MOD}:block/feeder_wood", "fill": f"{MOD}:block/feeder_hay"},
        "elements": bac("#fill", 7)})
    for niveau in range(5):
        json_ecrire(models / f"block/trough_{niveau}.json", {
            "parent": "minecraft:block/block",
            "textures": {"particle": f"{MOD}:block/trough_wood", "wood": f"{MOD}:block/trough_wood", "fill": f"{MOD}:block/trough_water"},
            "elements": bac("#fill", 0 if niveau == 0 else 3 + niveau)})
    for etat, front in (("", "wood_smoker_front"), ("_lit", "wood_smoker_front_lit")):
        json_ecrire(models / f"block/wood_smoker{etat}.json", {
            "parent": "minecraft:block/orientable",
            "textures": {"particle": f"{MOD}:block/wood_smoker_side", "front": f"{MOD}:block/{front}",
                         "side": f"{MOD}:block/wood_smoker_side", "top": f"{MOD}:block/wood_smoker_top"}})
    json_ecrire(models / "item/feeder.json", {"parent": f"{MOD}:block/feeder"})
    json_ecrire(models / "item/trough.json", {"parent": f"{MOD}:block/trough_3"})
    json_ecrire(models / "item/wood_smoker.json", {"parent": f"{MOD}:block/wood_smoker"})
    for nom in ("smoked_meat", "salted_smoked_meat", "smoked_fish", "salted_smoked_fish"):
        json_ecrire(models / f"item/{nom}.json", {"parent": "item/generated", "textures": {"layer0": f"{MOD}:item/{nom}"}})

    states = ASSETS / "blockstates"
    json_ecrire(states / "feeder.json", {"variants": {"": {"model": f"{MOD}:block/feeder"}}})
    json_ecrire(states / "trough.json", {"variants": {f"fill={n}": {"model": f"{MOD}:block/trough_{n}"} for n in range(5)}})
    variantes = {}
    for facing, y in (("north", 0), ("east", 90), ("south", 180), ("west", 270)):
        for lit, suffixe in (("false", ""), ("true", "_lit")):
            v = {"model": f"{MOD}:block/wood_smoker{suffixe}"}
            if y:
                v["y"] = y
            variantes[f"facing={facing},lit={lit}"] = v
    json_ecrire(states / "wood_smoker.json", {"variants": variantes})
    print("lot B : visuels écrits")


if __name__ == "__main__":
    main()
