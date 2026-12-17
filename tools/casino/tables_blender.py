"""Modélise les tables de blackjack et de dés dans Blender et les exporte en OBJ, dans le style de la table de roulette.

Usage (en arrière-plan, sans fenêtre) :
  blender --background --factory-startup --python tools/casino/tables_blender.py -- <dossier assets/oneforallsurvival> [aperçus]
Textures : la planche de la roulette (`roulette_texture.py`) pour les matières, le feutre de chaque table (`tables.py`).

Repère d'une table : (u, v) comme dans BlackjackWorldRenderer et DiceWorldRenderer (u de 0 à 32 de la gauche à la droite du
joueur, v de 0 à son bord à 16 en face), soit dans le modèle tourné au nord x = 32 - u et z = v. Le feutre reste à 14, la
hauteur de la boîte de collision, là où le rendu pose cartes, dés et jetons ; l'emprise reste de 2 x 1 blocs.
"""
import math
import os
import sys

import bpy

sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
import modele as M  # noqa: E402

ARGS = sys.argv[sys.argv.index("--") + 1:]
ROOT = ARGS[0]
PREVIEW = ARGS[1] if len(ARGS) > 1 else None
BLOCK = os.path.join(ROOT, "textures", "block")


def uv_point(u, v):
    """(x, z) du modèle pour un point (u, v) de la table."""
    return (32.0 - u, v)


def outline(front, back):
    """Le tour de la table : rectangle de 32 x 16, coins coupés de `front` côté joueur et de `back` au fond."""
    return [(front, 0.0), (32.0 - front, 0.0), (32.0, front), (32.0, 8.0), (32.0, 16.0 - back), (32.0 - back, 16.0),
            (back, 16.0), (0.0, 16.0 - back), (0.0, 8.0), (0.0, front)]


def felt(b, points):
    """Le dessus : le feutre peint, projeté d'en haut (la gauche du joueur est +x, son bord -z)."""
    b.plate([(x, 14.0, z) for x, z in points], [((32.0 - x) / 32.0, (16.0 - z) / 16.0) for x, z in points], (0, 1, 0))


def blackjack():
    b = M.Builder()
    tour = outline(2.0, 0.8)
    M.table_body(b, tour)
    felt(b, tour)
    # Le bourrelet est plus bas devant : les places restent lisibles en regardant la table debout.
    M.rail(b, tour, 1.4, lambda z: 14.6 + 0.6 * min(1.0, z / 8.0))

    # Le sabot, au fond à droite du joueur (u 26,8 à 30,4) : les cartes en sortent (SHOE_U, SHOE_V du rendu).
    x0, x1 = 32 - 30.4, 32 - 26.8
    profil = [(x0, 14.0), (x1, 14.0), (x1, 14.9), (x1 - 1.0, 16.6), (x0, 16.6)]   # (x, y), la bouche vers +x
    b.prism([(x, y) for x, y in profil], 2, 10.9, 13.9, "noyer")
    b.prism([(x, y) for x, y in profil], 2, 10.75, 10.9, "laiton")
    b.prism([(x, y) for x, y in profil], 2, 13.9, 14.05, "laiton")
    # Les cartes visibles dans la bouche, en pente.
    b.poly([(x1 + 0.02, 14.95, 11.3), (x1 + 0.02, 14.95, 13.5), (x1 - 0.95, 16.55, 13.5), (x1 - 0.95, 16.55, 11.3)],
           "ivoire", (1, 0.6, 0))
    b.box(x1, 14.0, 11.3, x1 + 0.7, 14.35, 13.5, "laiton", skip=("down",))

    # Le râtelier de la banque, au fond à gauche (u 1,8 à 7,2).
    x0, x1, z0, z1 = 32 - 7.2, 32 - 1.8, 11.2, 14.4
    b.box(x0, 14.0, z0, x1, 14.25, z1, "noir", skip=("down",))
    for a, c, d, e in ((x0, z0, x1, z0 + 0.3), (x0, z1 - 0.3, x1, z1), (x0, z0 + 0.3, x0 + 0.3, z1 - 0.3),
                       (x1 - 0.3, z0 + 0.3, x1, z1 - 0.3)):
        b.box(a, 14.0, c, d, 14.6, e, "laiton", skip=("down",))
    piles = ((("ivoire", 3), ("cuir", 4), ("tapis", 2)), (("cuir", 2), ("noir", 3), ("laiton", 4)))
    for r, rangee in enumerate(piles):
        for i, (matiere, n) in enumerate(rangee):
            M.chip_stack(b, x0 + 1.15 + i * 1.55, z0 + 0.95 + r * 1.35, 14.25, n + 1, matiere, 0.62)
    return b


def dice():
    b = M.Builder()
    tour = outline(1.2, 1.2)
    M.table_body(b, tour)
    felt(b, tour)

    def haut(z):
        # La cuve : basse devant le joueur (on voit les dés), haute au fond, les flancs montent entre les deux.
        return 14.6 + 2.5 * min(1.0, z / 8.0)

    M.rail(b, tour, 1.4, haut)
    # Le mur de rebond du fond : une rangée de picots en pointe de diamant, comme les déflecteurs de la roulette.
    face = 16.0 - 1.4
    for k in range(17):
        x = 3.2 + 1.6 * k
        base = [(x - 0.75, 15.35, face - 0.01), (x, 14.3, face - 0.01), (x + 0.75, 15.35, face - 0.01),
                (x, 16.4, face - 0.01)]
        pointe = (x, 15.35, face - 0.5)
        for i in range(4):
            p, q = base[i], base[(i + 1) % 4]
            b.poly([p, q, pointe], "chrome", ((p[0] + q[0]) / 2 - x, (p[1] + q[1]) / 2 - 15.35, -1))
    # Le gobelet de cuir, au fond à droite du joueur.
    cx, cz = uv_point(29.0, 12.6)
    b.lathe((cx, cz), [(0.95, 14.0), (1.25, 16.3), (1.35, 16.6)], 12, "cuir")
    b.lathe((cx, cz), [(1.35, 16.6), (1.15, 16.6), (1.05, 15.0), (0.0, 15.0)], 12, "noir")
    b.lathe((cx, cz), [(1.02, 14.35), (1.07, 14.75)], 12, "laiton")
    return b


def finish(name, builder, matieres):
    obj = builder.make(name, matieres)
    folder = os.path.join(ROOT, "models", "block", "casino")
    os.makedirs(folder, exist_ok=True)
    mtl = name + ".mtl"
    M.export([obj], os.path.join(folder, name + ".obj"), mtl)
    # L'objet : la même table recentrée sur le bloc.
    M.export([obj], os.path.join(folder, name + "_item.obj"), mtl, offset=(-8.0, 0.0, 0.0))
    os.remove(os.path.join(folder, name + "_item.mtl"))   # l'objet lit la matière de la table
    with open(os.path.join(folder, mtl), "w", encoding="utf-8", newline="\n") as f:
        f.write("newmtl casino\nKd 1 1 1\nmap_Kd #t\nnewmtl %s\nKd 1 1 1\nmap_Kd #f\n" % matieres[1].name)
    textures = {"t": "oneforallsurvival:block/roulette", "f": "oneforallsurvival:block/" + name}
    M.model_json(ROOT, os.path.join("block", name), "casino/" + name + ".obj", textures)
    M.model_json(ROOT, os.path.join("item", name), "casino/" + name + "_item.obj", textures, extra={
        "gui_light": "side", "display": {
            "gui": {"rotation": [30, 225, 0], "translation": [0, 0, 0], "scale": [0.4, 0.4, 0.4]},
            "ground": {"rotation": [0, 0, 0], "translation": [0, 2, 0], "scale": [0.25, 0.25, 0.25]},
            "fixed": {"rotation": [0, 180, 0], "translation": [0, 0, 0], "scale": [0.4, 0.4, 0.4]},
            "thirdperson_righthand": {"rotation": [75, 45, 0], "translation": [0, 2.5, 0], "scale": [0.25, 0.25, 0.25]},
            "firstperson_righthand": {"rotation": [0, 45, 0], "translation": [0, 2, 0], "scale": [0.3, 0.3, 0.3]}}})
    M.report(obj)
    return obj


bpy.ops.wm.read_factory_settings(use_empty=True)
BOIS = M.material("casino", os.path.join(BLOCK, "roulette.png"))
objects = []
for name, build in (("blackjack_table", blackjack), ("dice_table", dice)):
    plate = M.material("feutre_" + name, os.path.join(BLOCK, name + ".png"))
    objects.append(finish(name, build(), [BOIS, plate]))

if PREVIEW:
    for obj in objects:
        for other in objects:
            other.hide_render = other is not obj
        M.preview(PREVIEW, {obj.name + "-avant": ((16.0, 46.0, -42.0), (16.0, 11.0, 8.0)),
                            obj.name + "-dessus": ((16.0, 72.0, 7.99), (16.0, 14.0, 8.0)),
                            obj.name + "-angle": ((-22.0, 34.0, -24.0), (14.0, 11.0, 8.0))})
