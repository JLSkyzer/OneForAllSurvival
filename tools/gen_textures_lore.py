#!/usr/bin/env python3
"""Bibliotheque de textures des documents de lore (poses et en main) : police pixel, atlas par document, boites a
faces peintes. Le script qui s'en sert est `tools/gen_models_lore.py` (lancer l'un ou l'autre : les deux font tout).

Chaque document a SA texture (`textures/block/lore_<id>.png`), partagee par son bloc et son objet. Les faces de tous
les elements du modele y sont rangees par un empaqueteur simple ; les UV du modele sont ecrites d'apres ce rangement.
Densite : D texels par pixel de bloc (3 : une ligne `MAT-007` de police 3 x 5 tient dans 9 pixels de bloc).

Repere de conception (celui du lecteur qui se tient devant le document, face au bloc pose) :
  u vers la droite, v vers le fond (s'eloigne du lecteur), y vers le haut ; origine au centre du bloc (8, 8).
  monde : x = 8 - u, z = 8 + v  (le lecteur est au nord, il regarde vers le sud).
Les images des faces sont peintes comme le lecteur les voit : dessus = haut de l'image vers le fond, colonnes vers
la droite du lecteur ; face avant, arriere, droite, gauche = vues de face depuis l'exterieur, haut vers le haut.

    python tools/gen_textures_lore.py
"""
import random
import zlib
from pathlib import Path

from PIL import Image

D = 3  # texels par pixel de bloc
PAD = 2  # marge entre deux faces dans l'atlas

# --- Police pixel 3 x 5 -------------------------------------------------------------------------------------------
_GLYPHES = {
    "A": ".#.|#.#|###|#.#|#.#", "B": "##.|#.#|##.|#.#|##.", "C": ".##|#..|#..|#..|.##", "D": "##.|#.#|#.#|#.#|##.",
    "E": "###|#..|##.|#..|###", "F": "###|#..|##.|#..|#..", "G": ".##|#..|#.#|#.#|.##", "H": "#.#|#.#|###|#.#|#.#",
    "I": "###|.#.|.#.|.#.|###", "J": "..#|..#|..#|#.#|.#.", "K": "#.#|#.#|##.|#.#|#.#", "L": "#..|#..|#..|#..|###",
    "M": "#.#|###|###|#.#|#.#", "N": "###|#.#|#.#|#.#|#.#", "O": ".#.|#.#|#.#|#.#|.#.", "P": "##.|#.#|##.|#..|#..",
    "Q": ".#.|#.#|#.#|###|.##", "R": "##.|#.#|##.|#.#|#.#", "S": ".##|#..|.#.|..#|##.", "T": "###|.#.|.#.|.#.|.#.",
    "U": "#.#|#.#|#.#|#.#|###", "V": "#.#|#.#|#.#|#.#|.#.", "W": "#.#|#.#|###|###|#.#", "X": "#.#|#.#|.#.|#.#|#.#",
    "Y": "#.#|#.#|.#.|.#.|.#.", "Z": "###|..#|.#.|#..|###",
    "0": "###|#.#|#.#|#.#|###", "1": ".#.|##.|.#.|.#.|###", "2": "##.|..#|.#.|#..|###", "3": "##.|..#|.#.|..#|##.",
    "4": "#.#|#.#|###|..#|..#", "5": "###|#..|##.|..#|##.", "6": ".##|#..|###|#.#|###", "7": "###|..#|.#.|.#.|.#.",
    "8": "###|#.#|###|#.#|###", "9": "###|#.#|###|..#|##.", "-": "...|...|###|...|...", " ": "...|...|...|...|...",
}
FONT = {c: g.split("|") for c, g in _GLYPHES.items()}


def text_width(texte):
    return max(0, len(texte) * 4 - 1)


def draw_text(img, texte, x, y, couleur):
    """Ecrit `texte` (police 3 x 5, un texel par point) avec son coin haut gauche en (x, y)."""
    px = img.load()
    for ch in texte.upper():
        glyphe = FONT.get(ch, FONT[" "])
        for r, ligne in enumerate(glyphe):
            for c, v in enumerate(ligne):
                if v == "#" and 0 <= x + c < img.width and 0 <= y + r < img.height:
                    px[x + c, y + r] = couleur
        x += 4


def id_en_deux_lignes(doc_id):
    """`MAT-007` -> (`MAT`, `007`) ; un identifiant sans tiret reste sur une ligne."""
    if "-" in doc_id:
        a, b = doc_id.split("-", 1)
        return a, b
    return doc_id, ""


# --- Couleurs -----------------------------------------------------------------------------------------------------
def mix(c, f):
    return tuple(max(0, min(255, int(round(v * f)))) for v in c[:3]) + ((255,) if len(c) < 4 else (c[3],))


def semence(texte):
    return zlib.crc32(texte.encode("utf-8"))


# --- Boites et atlas ----------------------------------------------------------------------------------------------
FACES = ("top", "front", "back", "left", "right")
# face de conception -> face du modele Minecraft
FACE_MC = {"top": "up", "front": "north", "back": "south", "left": "east", "right": "west"}


class Box:
    """Un element du modele, en repere de conception. `deco(face, img, box)` peint en plus du fond bruite."""

    def __init__(self, nom, u0, u1, v0, v1, y0, y1, base, jitter=5, edge=None, deco=None, faces=FACES, rot45=False):
        self.nom, self.u0, self.u1, self.v0, self.v1, self.y0, self.y1 = nom, u0, u1, v0, v1, y0, y1
        self.base, self.jitter, self.edge, self.deco, self.faces, self.rot45 = base, jitter, edge, deco, faces, rot45

    def taille_face(self, face):
        if face == "top":
            w, h = self.u1 - self.u0, self.v1 - self.v0
        elif face in ("front", "back"):
            w, h = self.u1 - self.u0, self.y1 - self.y0
        else:
            w, h = self.v1 - self.v0, self.y1 - self.y0
        return max(1, round(w * D)), max(1, round(h * D))

    def peindre(self, face, rnd):
        w, h = self.taille_face(face)
        img = Image.new("RGBA", (w, h))
        p = img.load()
        for y in range(h):
            for x in range(w):
                j = rnd.randint(-self.jitter, self.jitter)
                p[x, y] = tuple(max(0, min(255, v + j)) for v in self.base[:3]) + (255,)
        if self.edge is not None:
            e = self.edge + (255,) if len(self.edge) == 3 else self.edge
            if face == "top":
                for x in range(w):
                    p[x, 0] = e
                    p[x, h - 1] = e
                for y in range(h):
                    p[0, y] = e
                    p[w - 1, y] = e
            else:
                for x in range(w):
                    p[x, h - 1] = e
        if self.deco is not None:
            self.deco(face, img, self)
        return img

    # Conversions repere de conception -> pixels d'une image de face.
    def haut_x(self, u):
        return int(round((u - self.u0) * D))

    def haut_y(self, v):
        return int(round((self.v1 - v) * D))


def rect_dessus(b, img, u0, u1, v0, v1, couleur):
    """Rectangle plein sur la face du dessus de la boite `b`, borne en coordonnees de conception."""
    x0, x1 = b.haut_x(u0), b.haut_x(u1)
    y0, y1 = b.haut_y(v1), b.haut_y(v0)
    p = img.load()
    c = couleur if len(couleur) == 4 else couleur + (255,)
    for y in range(max(0, y0), min(img.height, max(y1, y0 + 1))):
        for x in range(max(0, x0), min(img.width, max(x1, x0 + 1))):
            p[x, y] = c


def texte_dessus(b, img, texte, uc, vc, couleur, centre=True):
    """Ecrit `texte` sur le dessus, centre sur (uc, vc) (coordonnees de conception), droit pour le lecteur."""
    w = text_width(texte)
    x = b.haut_x(uc) - (w // 2 if centre else 0)
    y = b.haut_y(vc) - 2
    draw_text(img, texte, x, y, couleur if len(couleur) == 4 else couleur + (255,))


class Atlas:
    """Range des rectangles (w, h) en etageres dans une image carree 64, 128 ou 256."""

    def __init__(self, tailles):
        self.tailles = tailles
        for s in (64, 128, 256):
            place = self._essayer(s)
            if place is not None:
                self.s, self.places = s, place
                return
        raise ValueError("atlas de plus de 256 texels : trop de faces")

    def _essayer(self, s):
        ordre = sorted(range(len(self.tailles)), key=lambda i: (-self.tailles[i][1], -self.tailles[i][0]))
        x = y = ligne = 0
        places = [None] * len(self.tailles)
        for i in ordre:
            w, h = self.tailles[i]
            if x + w + PAD > s:
                x, y, ligne = 0, y + ligne + PAD, 0
            if y + h + PAD > s or w + PAD > s:
                return None
            places[i] = (x, y)
            x += w + PAD
            ligne = max(ligne, h)
        return places


def construire(doc_id, boites):
    """Peint les faces de `boites` dans un atlas ; rend (image, {(indice boite, face): (x, y, w, h)})."""
    rnd = random.Random(semence(doc_id))
    faces = []
    for i, b in enumerate(boites):
        for f in b.faces:
            faces.append((i, f, b.peindre(f, rnd)))
    atlas = Atlas([im.size for _, _, im in faces])
    sortie = Image.new("RGBA", (atlas.s, atlas.s), (0, 0, 0, 0))
    rects = {}
    for (i, f, im), (x, y) in zip(faces, atlas.places):
        sortie.paste(im, (x, y))
        rects[(i, f)] = (x, y, im.width, im.height)
    return sortie, rects


def main():
    """Les textures ne se rangent qu'avec le modele qui en fixe les faces : tout est dans gen_models_lore.py."""
    import gen_models_lore

    gen_models_lore.main()


if __name__ == "__main__":
    import sys

    sys.path.insert(0, str(Path(__file__).resolve().parent))
    main()
