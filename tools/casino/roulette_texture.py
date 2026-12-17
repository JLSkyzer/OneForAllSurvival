"""Écrit l'unique texture des modèles de la roulette (lot C3, feature 116) : textures/block/roulette.png.

Usage : python tools/casino/roulette_texture.py <dossier assets/oneforallsurvival>
La disposition est celle de `roulette_layout.py`, que le script Blender lit aussi.
"""
import math
import os
import random
import sys

from PIL import Image, ImageDraw, ImageFont

sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
import roulette_layout as L  # noqa: E402

RED = (176, 28, 36)
BLACK = (22, 22, 26)
GREEN = (20, 120, 62)
FELT = (20, 96, 56)
GOLD = (214, 172, 66)
IVORY = (240, 236, 220)


def font(size):
    for name in ("arialbd.ttf", "DejaVuSans-Bold.ttf"):
        try:
            return ImageFont.truetype(name, size)
        except OSError:
            continue
    return ImageFont.load_default()


def color_of(n):
    return GREEN if n == 0 else RED if n in L.RED else BLACK


def wood(size, base, seed, dark=26):
    rnd = random.Random(seed)
    img = Image.new("RGB", size, base)
    px = img.load()
    waves = [(rnd.uniform(0.02, 0.09), rnd.uniform(0, 6.28), rnd.uniform(0.3, 1.0)) for _ in range(4)]
    for y in range(size[1]):
        for x in range(size[0]):
            v = sum(math.sin(y * f * 3 + p + math.sin(x * 0.03 + p) * 2.0) * a for f, p, a in waves) / 4.0
            n = rnd.uniform(-5, 5)
            px[x, y] = tuple(max(0, min(255, int(c + v * dark + n))) for c in base)
    return img


def metal(size, base, seed):
    rnd = random.Random(seed)
    img = Image.new("RGB", size, base)
    px = img.load()
    for x in range(size[0]):
        shine = math.sin(x / size[0] * math.pi * 3) * 28
        for y in range(size[1]):
            n = rnd.uniform(-6, 6)
            px[x, y] = tuple(max(0, min(255, int(c + shine + n))) for c in base)
    return img


def lacquer(size, base):
    """Une laque unie au reflet en biais."""
    img = Image.new("RGB", size, base)
    px = img.load()
    for x in range(size[0]):
        for y in range(size[1]):
            shine = max(0.0, 1.0 - abs(x + y - size[0] * 0.8) / (size[0] * 0.3)) * 18
            px[x, y] = tuple(min(255, int(c + shine)) for c in base)
    return img


def disc():
    """Le dessus de la roue : couronne des numéros, cases de la même couleur, cône de bois au centre."""
    s = 2 * L.SCALE
    size = L.DISC[2] * s
    img = Image.new("RGB", (size, size), (64, 36, 18))
    d = ImageDraw.Draw(img)
    scale = size / 2.0 / L.ROTOR_R
    mid = size / 2.0

    def box(r):
        return [mid - r * scale, mid - r * scale, mid + r * scale, mid + r * scale]

    d.ellipse(box(L.ROTOR_R), fill=GOLD)
    step = 360.0 / 37.0
    for i, n in enumerate(L.ORDER):
        # PIL compte les angles depuis l'est, dans le sens des aiguilles d'une montre.
        start = -90.0 + i * step - step / 2.0
        d.pieslice(box(L.NUMBERS_OUT), start, start + step, fill=color_of(n), outline=GOLD, width=3 * L.SCALE)
    d.ellipse(box(L.NUMBERS_IN + 0.12), fill=GOLD)
    for i, n in enumerate(L.ORDER):
        start = -90.0 + i * step - step / 2.0
        c = color_of(n)
        d.pieslice(box(L.NUMBERS_IN - 0.05), start, start + step, fill=tuple(int(v * 0.72) for v in c))
    d.ellipse(box(L.POCKETS_IN + 0.1), fill=GOLD)
    grain = wood((size, size), (112, 62, 28), 5, 30)
    mask = Image.new("L", (size, size), 0)
    ImageDraw.Draw(mask).ellipse(box(L.POCKETS_IN - 0.1), fill=255)
    img.paste(grain, (0, 0), mask)
    d = ImageDraw.Draw(img)
    for k in range(8):
        a = math.radians(k * 45.0)
        d.line([mid + math.sin(a) * 1.4 * scale, mid - math.cos(a) * 1.4 * scale,
                mid + math.sin(a) * 4.0 * scale, mid - math.cos(a) * 4.0 * scale], fill=GOLD, width=6 * L.SCALE)
    f = font(int(0.72 * scale))
    mean = (L.NUMBERS_OUT + L.NUMBERS_IN) / 2.0
    for i, n in enumerate(L.ORDER):
        angle = i * step
        glyph = Image.new("RGBA", (int(2.2 * scale), int(1.4 * scale)), (0, 0, 0, 0))
        g = ImageDraw.Draw(glyph)
        g.text((glyph.width / 2.0, glyph.height / 2.0), str(n), font=f, fill=IVORY, anchor="mm")
        # Le pied du chiffre vers le centre : lisible depuis l'extérieur.
        glyph = glyph.rotate(-angle, resample=Image.BICUBIC, expand=True)
        a = math.radians(angle)
        x = mid + math.sin(a) * mean * scale
        y = mid - math.cos(a) * mean * scale
        img.paste(glyph, (int(x - glyph.width / 2.0), int(y - glyph.height / 2.0)), glyph)
    return img.resize((L.DISC[2] * L.SCALE, L.DISC[3] * L.SCALE), Image.LANCZOS)


def mat():
    """Le tapis : le tableau de mise à droite du joueur (côté -x), la roue à sa gauche."""
    k = L.SCALE
    w, h = L.MAT[2] * k, L.MAT[3] * k
    t = 16 * k                              # texels par pixel de bloc
    img = Image.new("RGB", (w, h), FELT)
    rnd = random.Random(3)
    px = img.load()
    for x in range(w):
        for y in range(h):
            n = rnd.uniform(-5, 5)
            px[x, y] = tuple(max(0, min(255, int(c + n))) for c in FELT)
    d = ImageDraw.Draw(img)
    d.rectangle([10 * k, 10 * k, w - 10 * k - 1, h - 10 * k - 1], outline=GOLD, width=3 * k)
    left = (L.TABLE_X[1] - L.LAYOUT_X) * t
    top = (L.TABLE_Z[1] - L.FAR_Z) * t
    zero, cell, row = L.ZERO_W * k, L.CELL_W * k, L.CELL_D * t
    number = font(14 * k)
    small = font(13 * k)
    big = font(24 * k)
    # Le 0 loin du rebord de la cuve (sinon il disparaît vu de biais), la dernière colonne avant la bande de cuir.
    assert L.CENTER_X - L.BOWL_R - L.LAYOUT_X >= 3.5, "le tapis touche la cuve"
    assert L.LAYOUT_X - (L.ZERO_W + 13 * L.CELL_W) / 16.0 >= L.TABLE_X[0] + 2.0, "le tapis passe sous la bande de cuir"

    def case(x0, y0, x1, y1, fill, text, fnt):
        d.rectangle([x0, y0, x1, y1], fill=fill, outline=IVORY, width=2 * k)
        d.text(((x0 + x1) / 2.0, (y0 + y1) / 2.0), text, font=fnt, fill=IVORY, anchor="mm")

    case(left, top, left + zero, top + 3 * row, GREEN, "0", big)
    for col in range(12):
        for r in range(3):
            n = col * 3 + (3 - r)
            x = left + zero + col * cell
            case(x, top + r * row, x + cell, top + (r + 1) * row, color_of(n), str(n), number)
    end = left + zero + 12 * cell
    for r in range(3):
        case(end, top + r * row, end + cell, top + (r + 1) * row, FELT, "2:1", small)
    y = top + 3 * row
    for i, label in enumerate(("1re 12", "2e 12", "3e 12")):
        x = left + zero + i * 4 * cell
        case(x, y, x + 4 * cell, y + L.DOZEN_D * t, FELT, label, font(20 * k))
    y += L.DOZEN_D * t
    for i, (label, fill) in enumerate((("1-18", FELT), ("PAIR", FELT), ("ROUGE", RED), ("NOIR", BLACK),
                                       ("IMPAIR", FELT), ("19-36", FELT))):
        x = left + zero + i * 2 * cell
        case(x, y, x + 2 * cell, y + L.SIMPLE_D * t, fill, label, font(11 * k))
    return img


def main(root):
    k = L.SCALE
    atlas = Image.new("RGB", (L.ATLAS * k, L.ATLAS * k), (64, 36, 18))
    atlas.paste(wood((256 * k, 512 * k), (104, 62, 30), 11), (L.MAT[2] * k, L.MAT[1] * k))
    atlas.paste(disc(), (L.DISC[0] * k, L.DISC[1] * k))
    tapis = mat()
    atlas.paste(tapis, (L.MAT[0] * k, L.MAT[1] * k))
    size = (128 * k, 128 * k)
    swatches = {
        "bois": wood(size, (118, 70, 32), 1),
        "bois_sombre": wood(size, (66, 38, 20), 2, 18),
        "laiton": metal(size, (204, 164, 66), 3),
        "chrome": metal(size, (190, 196, 204), 4),
        "ivoire": Image.new("RGB", size, (246, 244, 236)),
        "tapis": Image.new("RGB", size, FELT),
        "cuir": wood(size, (112, 26, 30), 7, 8),
        "noir": Image.new("RGB", size, (18, 16, 16)),
        "noyer": wood(size, (86, 48, 24), 8, 24),
        "placage": wood(size, (142, 88, 40), 9, 30),
        "laque": lacquer(size, (168, 28, 38)),
        "nuit": lacquer(size, (20, 26, 58)),
    }
    for name, (col, row) in L.SWATCH.items():
        atlas.paste(swatches[name], ((512 + col * 128) * k, row * 128 * k))
    out = os.path.join(root, "textures", "block", "roulette.png")
    os.makedirs(os.path.dirname(out), exist_ok=True)
    # La planche du bloc reste à 1024 : plus grande, elle faisait doubler l'atlas des blocs (mods du pack compris). Le tapis,
    # ce que le joueur lit, est redessiné en entier résolution par-dessus, par le renderer, depuis sa propre texture.
    atlas.resize((L.ATLAS, L.ATLAS), Image.LANCZOS).save(out, optimize=True)
    print("texture ecrite :", out)
    fin = os.path.join(root, "textures", "gui", "roulette_mat.png")
    tapis.save(fin, optimize=True)
    print("tapis ecrit :", fin)


if __name__ == "__main__":
    main(sys.argv[1])
