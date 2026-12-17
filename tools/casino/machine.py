"""Écrit le gabarit de la machine à sous (lot C6 du casino) : la palette de couleurs, le modèle de deux blocs de haut, son objet.

Gabarit provisoire (cubes simples, une planche de 256 x 256 : matières et table des gains) : le vrai modèle Blender d'un lot ultérieur le remplacera sans
rien changer au code. La face avant est la face nord ; les fenêtres des rouleaux et l'enseigne du jackpot sont dessinées par
le rendu (SlotWorldRenderer) à z = 1,8 et sont donc à garder libres : plaque des fenêtres de x = 2 à 14, de y = 17 à 24.
Usage : python tools/casino/machine.py <dossier assets/oneforallsurvival>
"""
import json
import os
import sys
from PIL import Image, ImageDraw, ImageFont

PALETTE = [
    (40, 40, 48),     # 0 métal sombre
    (170, 30, 40),    # 1 rouge
    (232, 176, 40),   # 2 or
    (20, 20, 24),     # 3 noir
    (235, 235, 235),  # 4 blanc
    (18, 24, 52),     # 5 bleu nuit (fond des fenêtres)
    (170, 175, 185),  # 6 chrome
    (110, 20, 28),    # 7 rouge sombre
]


# La planche : 8 matières de 128 x 128 (4 par ligne) en haut, la table des gains (352 x 192) en dessous.
# Un uv vaut 32 texels.
PLATE = (0, 256, 352, 192)
# Symboles : rang dans gui/casino_slots.png (SlotSymbol), 32 x 32 chacun.
CHERRY, LEMON, BELL, BAR, SEVEN, DIAMOND, ANY = 0, 1, 2, 3, 4, 5, None
# La table des gains de casino/slots/SlotPaytable.java, en deux colonnes.
PAYS = [((DIAMOND,) * 3, "JACKPOT"), ((SEVEN,) * 3, "x200"), ((BAR,) * 3, "x80"), ((BELL,) * 3, "x40"),
        ((LEMON,) * 3, "x20"), ((CHERRY,) * 3, "x10"), ((CHERRY, CHERRY, ANY), "x3"), ((CHERRY, ANY, ANY), "x1")]


def face(color):
    col, row = color % 4, color // 4
    return {"uv": [col * 4 + 0.25, row * 4 + 0.25, col * 4 + 3.75, row * 4 + 3.75], "texture": "#0"}


def font(size):
    for name in ("arialbd.ttf", "DejaVuSans-Bold.ttf"):
        try:
            return ImageFont.truetype(name, size)
        except OSError:
            continue
    raise SystemExit("police grasse introuvable")


def swatch(color):
    """Une matière laquée : reflet en biais, bord éclairé en haut et ombré en bas."""
    img = Image.new("RGBA", (128, 128), color + (255,))
    px = img.load()
    for x in range(128):
        for y in range(128):
            shine = max(0.0, 1.0 - abs(x + y - 96) / 40.0) * 26 + (64 - y) * 0.22
            px[x, y] = tuple(max(0, min(255, int(c + shine))) for c in color) + (255,)
    return img


def plate(symbols):
    w, h = PLATE[2], PLATE[3]
    img = Image.new("RGBA", (w, h), (18, 24, 52, 255))
    d = ImageDraw.Draw(img)
    d.rectangle([0, 0, w - 1, h - 1], outline=PALETTE[2] + (255,), width=5)
    for i, (line, gain) in enumerate(PAYS):
        x, y = 8 + (i // 4) * 172, 8 + (i % 4) * 45
        for k, symbol in enumerate(line):
            if symbol is None:
                d.text((x + k * 32 + 16, y + 20), "-", font=font(24), fill=(150, 160, 190, 255), anchor="mm")
            else:
                icon = symbols.crop((0, symbol * 32, 32, symbol * 32 + 32))
                img.paste(icon, (x + k * 32, y + 4), icon)
        d.text((x + 99, y + 20), gain, font=font(13 if gain == "JACKPOT" else 24), fill=PALETTE[2] + (255,), anchor="lm")
    return img


def cube(x0, y0, z0, x1, y1, z1, color, front=None):
    faces = {name: face(color) for name in ("north", "south", "east", "west", "up", "down")}
    if front is not None:
        faces["north"] = face(front)
    return {"from": [x0, y0, z0], "to": [x1, y1, z1], "faces": faces}


ELEMENTS = [
    cube(1, 0, 2, 15, 3, 15, 0),                 # socle
    cube(1, 3, 3, 15, 16, 14, 1),                # caisse rouge
    cube(3, 5, 1.5, 13, 9, 3, 6),                # bac à jetons (chrome)
    cube(4, 5.5, 1.4, 12, 8.5, 3, 3),            # fente noire du bac
    cube(1, 16, 2, 15, 26, 14, 3),               # bloc des rouleaux, noir
    cube(1.6, 16.6, 1.9, 14.4, 25.2, 2.0, 5),    # plaque bleu nuit derrière les fenêtres
    cube(0, 26, 1, 16, 31, 14, 7),               # enseigne rouge sombre (jackpot)
    cube(0, 31, 1, 16, 32, 14, 2),               # liseré or
    cube(0, 25.5, 1, 16, 26, 14, 2),             # liseré or du bas de l'enseigne
    cube(15, 10, 7, 16.4, 22, 9, 6),             # bras du levier
    cube(14.6, 22, 6.4, 17.2, 24.6, 9.6, 1),     # boule rouge du levier
    # La plaque des gains, entre le bac et les rouleaux (11 x 6 pixels : 32 texels par pixel).
    {"from": [2.5, 9.7, 2.8], "to": [13.5, 15.7, 3.0], "faces": {
        "north": {"uv": [0, 8, 11, 14], "texture": "#0"},
        **{name: face(2) for name in ("south", "east", "west", "up", "down")}}},
]


def main(root):
    os.makedirs(os.path.join(root, "textures", "block"), exist_ok=True)
    img = Image.new("RGBA", (512, 512), (0, 0, 0, 255))
    for i, color in enumerate(PALETTE):
        img.paste(swatch(color), ((i % 4) * 128, (i // 4) * 128))
    symbols = Image.open(os.path.join(root, "textures", "gui", "casino_slots.png")).convert("RGBA")
    img.paste(plate(symbols), (PLATE[0], PLATE[1]))
    img.resize((256, 256), Image.LANCZOS).save(os.path.join(root, "textures", "block", "slot_machine.png"), optimize=True)  # 16 texels par uv
    block = {
        "textures": {"0": "oneforallsurvival:block/slot_machine", "particle": "oneforallsurvival:block/slot_machine"},
        "elements": ELEMENTS,
    }
    with open(os.path.join(root, "models", "block", "slot_machine.json"), "w", encoding="utf-8") as f:
        json.dump(block, f, indent=2)
    with open(os.path.join(root, "models", "block", "slot_machine_part.json"), "w", encoding="utf-8") as f:
        json.dump({"textures": {"particle": "oneforallsurvival:block/slot_machine"}}, f, indent=2)
    item = {
        "parent": "oneforallsurvival:block/slot_machine",
        "display": {
            "gui": {"rotation": [30, 225, 0], "translation": [0, -2.5, 0], "scale": [0.36, 0.36, 0.36]},
            "ground": {"translation": [0, 3, 0], "scale": [0.25, 0.25, 0.25]},
            "fixed": {"rotation": [0, 180, 0], "scale": [0.36, 0.36, 0.36], "translation": [0, -2, 0]},
            "thirdperson_righthand": {"rotation": [75, 45, 0], "translation": [0, 2.5, 0], "scale": [0.2, 0.2, 0.2]},
            "firstperson_righthand": {"rotation": [0, 45, 0], "translation": [0, 1, 0], "scale": [0.3, 0.3, 0.3]},
        },
    }
    with open(os.path.join(root, "models", "item", "slot_machine.json"), "w", encoding="utf-8") as f:
        json.dump(item, f, indent=2)
    states = {"variants": {}}
    for facing, y in (("north", 0), ("east", 90), ("south", 180), ("west", 270)):
        variant = {"model": "oneforallsurvival:block/slot_machine"}
        if y:
            variant["y"] = y
        states["variants"]["facing=" + facing] = variant
    os.makedirs(os.path.join(root, "blockstates"), exist_ok=True)
    with open(os.path.join(root, "blockstates", "slot_machine.json"), "w", encoding="utf-8") as f:
        json.dump(states, f, indent=2)
    part = {"variants": {"facing=" + f: {"model": "oneforallsurvival:block/slot_machine_part"}
                         for f in ("north", "east", "south", "west")}}
    with open(os.path.join(root, "blockstates", "slot_machine_part.json"), "w", encoding="utf-8") as f:
        json.dump(part, f, indent=2)


if __name__ == "__main__":
    main(sys.argv[1])
