"""Images du paquet « sang neutre » (lot M3, tâche 5), dessinées pour le mod.

Elles remplacent, sur le client, des images d'Hospitals qui montrent un groupe sanguin : les huit poches de sang (le
groupe est écrit sur l'étiquette) et la page « Blood Mechanics » du manuel d'hématologie. Aucun pixel d'Hospitals
n'est repris.

Usage : python tools/gen_textures_sang.py   (Pillow ; polices Arial de Windows)
"""
import os

from PIL import Image, ImageDraw, ImageFont

ROOT = os.path.join(os.path.dirname(__file__), '..', 'src', 'main', 'resources', 'resourcepacks', 'sang_neutre',
                    'assets', 'hospitals', 'textures')

OUTLINE = (58, 40, 42, 255)
PLASTIC = (206, 210, 214, 255)
PLASTIC_DARK = (158, 163, 170, 255)
BLOOD = (150, 20, 28, 255)
BLOOD_DARK = (108, 12, 20, 255)
BLOOD_LIGHT = (196, 44, 48, 255)
PAPER = (240, 234, 214, 255)
PAPER_SHADE = (205, 196, 170, 255)
CROSS = (190, 36, 40, 255)
TAPE = (196, 170, 112, 255)


def bag():
    """La poche, en 32 x 32 puis doublée : plastique, sang, étiquette à croix rouge rapiécée, tubulure."""
    im = Image.new('RGBA', (32, 32), (0, 0, 0, 0))
    d = ImageDraw.Draw(im)
    # anneau de suspension
    d.rectangle((14, 0, 18, 2), fill=PLASTIC_DARK)
    d.point((16, 1), fill=(0, 0, 0, 0))
    # corps
    d.rectangle((9, 2, 23, 20), fill=OUTLINE)
    d.rectangle((10, 3, 22, 19), fill=PLASTIC)
    d.rectangle((11, 5, 21, 18), fill=BLOOD)
    d.rectangle((11, 17, 21, 18), fill=BLOOD_DARK)
    d.rectangle((11, 5, 12, 16), fill=BLOOD_LIGHT)
    # étiquette
    d.rectangle((13, 7, 20, 15), fill=PAPER)
    d.line((13, 15, 20, 15), fill=PAPER_SHADE)
    d.rectangle((16, 8, 17, 13), fill=CROSS)
    d.rectangle((14, 10, 19, 11), fill=CROSS)
    d.rectangle((19, 6, 21, 7), fill=TAPE)
    # embouts et tubulure
    d.rectangle((12, 21, 13, 22), fill=PLASTIC_DARK)
    d.rectangle((19, 21, 20, 22), fill=PLASTIC_DARK)
    tube = [(13, 22), (13, 26), (24, 26), (26, 28), (24, 30), (15, 30), (15, 28), (19, 28), (17, 27), (6, 27),
            (4, 25), (4, 22)]
    d.line(tube, fill=BLOOD, width=1)
    d.rectangle((3, 19, 5, 21), fill=PLASTIC)
    d.point((4, 18), fill=PLASTIC_DARK)
    return im.resize((64, 64), Image.NEAREST)


def font(size, bold=False):
    return ImageFont.truetype('C:/Windows/Fonts/%s' % ('arialbd.ttf' if bold else 'arial.ttf'), size)


def wrap(d, text, f, width):
    lines, line = [], ''
    for word in text.split():
        essai = (line + ' ' + word).strip()
        if line and d.textlength(essai, font=f) > width:
            lines.append(line)
            line = word
        else:
            line = essai
    return lines + [line]


def syringe_icon(d, x, y):
    d.rectangle((x + 20, y, x + 36, y + 6), fill=(250, 250, 250), outline=OUTLINE)
    d.rectangle((x + 25, y + 6, x + 31, y + 18), fill=(250, 250, 250), outline=OUTLINE)
    d.rectangle((x + 12, y + 18, x + 44, y + 23), fill=(250, 250, 250), outline=OUTLINE)
    d.rectangle((x + 18, y + 23, x + 38, y + 56), fill=(250, 250, 250), outline=OUTLINE)
    d.rectangle((x + 20, y + 34, x + 36, y + 54), fill=BLOOD_LIGHT)
    d.rectangle((x + 27, y + 56, x + 29, y + 66), fill=PLASTIC_DARK)


def page():
    """La page du manuel d'hématologie, en français : 640 x 360, affichée à moitié taille par Hospitals."""
    im = Image.new('RGB', (640, 360), (197, 197, 197))
    d = ImageDraw.Draw(im)
    title = font(34, True)
    d.text((320, 24), 'Le sang', font=title, fill=(20, 20, 20), anchor='mm')
    poche = bag()
    kit = Image.new('RGBA', (64, 64), (0, 0, 0, 0))
    k = ImageDraw.Draw(kit)
    k.rectangle((6, 18, 58, 54), fill=(236, 232, 222), outline=OUTLINE, width=2)
    k.rectangle((24, 8, 40, 18), outline=OUTLINE, width=3)
    k.rectangle((28, 24, 36, 48), fill=CROSS)
    k.rectangle((20, 32, 44, 40), fill=CROSS)
    blocs = [
        ('seringue', "La seringue vide prélève le sang : le vôtre (clic droit dans le vide) ou celui d'un autre (un "
                     "coup). Celui d'un animal donne un sang mélangé."),
        ('poche', "Toute poche de sang convient à tout patient. La centrifugeuse remplit des seringues depuis une "
                  "poche, et une poche depuis des seringues."),
        ('kit', "Blessé, utilisez le kit de perfusion : il prend une poche de votre inventaire, vous soigne et rend "
                "la poche usagée."),
    ]
    corps = font(21)
    y = 52
    for icone, texte in blocs:
        d.line((14, y, 626, y), fill=(40, 40, 40), width=3)
        if icone == 'seringue':
            syringe_icon(d, 20, y + 18)
        else:
            source = poche if icone == 'poche' else kit
            grand = source.resize((72, 72), Image.NEAREST)
            im.paste(grand, (14, y + 16), grand)
        lignes = wrap(d, texte, corps, 510)
        top = y + 52 - len(lignes) * 12
        for i, ligne in enumerate(lignes):
            d.text((104, top + i * 25), ligne, font=corps, fill=(140, 22, 30))
        y += 101
    return im


def main():
    items = os.path.join(ROOT, 'item')
    screens = os.path.join(ROOT, 'screens')
    os.makedirs(items, exist_ok=True)
    os.makedirs(screens, exist_ok=True)
    poche = bag()
    for i in range(8):
        poche.save(os.path.join(items, 'bloodbagtype%d.png' % i), optimize=True)
    page().save(os.path.join(screens, 'bm_medium.png'), optimize=True)


if __name__ == '__main__':
    main()
