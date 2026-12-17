"""Écrit le tableau des gains de la machine à sous (176 x 96, 16 texels par pixel de bloc) : textures/block/slot_machine.png.

Le modèle 3D est fait par machine_blender.py, qui pose ce tableau sur la façade.
Usage : python tools/casino/machine.py <dossier assets/oneforallsurvival>
"""
import os
import sys
from PIL import Image, ImageDraw, ImageFont

OR = (232, 176, 40)
SIZE = (352, 192)
# Symboles : rang dans gui/casino_slots.png (SlotSymbol), 32 x 32 chacun.
CHERRY, LEMON, BELL, BAR, SEVEN, DIAMOND, ANY = 0, 1, 2, 3, 4, 5, None
# La table des gains de casino/slots/SlotPaytable.java, en deux colonnes.
PAYS = [((DIAMOND,) * 3, "JACKPOT"), ((SEVEN,) * 3, "x200"), ((BAR,) * 3, "x80"), ((BELL,) * 3, "x40"),
        ((LEMON,) * 3, "x20"), ((CHERRY,) * 3, "x10"), ((CHERRY, CHERRY, ANY), "x3"), ((CHERRY, ANY, ANY), "x1")]


def font(size):
    for name in ("arialbd.ttf", "DejaVuSans-Bold.ttf"):
        try:
            return ImageFont.truetype(name, size)
        except OSError:
            continue
    raise SystemExit("police grasse introuvable")


def plate(symbols):
    w, h = SIZE
    img = Image.new("RGBA", (w, h), (18, 24, 52, 255))
    d = ImageDraw.Draw(img)
    d.rectangle([0, 0, w - 1, h - 1], outline=OR + (255,), width=5)
    for i, (line, gain) in enumerate(PAYS):
        x, y = 8 + (i // 4) * 172, 8 + (i % 4) * 45
        for k, symbol in enumerate(line):
            if symbol is None:
                d.text((x + k * 32 + 16, y + 20), "-", font=font(24), fill=(150, 160, 190, 255), anchor="mm")
            else:
                icon = symbols.crop((0, symbol * 32, 32, symbol * 32 + 32))
                img.paste(icon, (x + k * 32, y + 4), icon)
        d.text((x + 99, y + 20), gain, font=font(13 if gain == "JACKPOT" else 24), fill=OR + (255,), anchor="lm")
    return img


def main(root):
    symbols = Image.open(os.path.join(root, "textures", "gui", "casino_slots.png")).convert("RGBA")
    out = os.path.join(root, "textures", "block", "slot_machine.png")
    # Dessiné à 32 texels par pixel puis réduit de moitié.
    plate(symbols).resize((SIZE[0] // 2, SIZE[1] // 2), Image.LANCZOS).save(out, optimize=True)
    print("tableau des gains ecrit :", out)


if __name__ == "__main__":
    main(sys.argv[1])
