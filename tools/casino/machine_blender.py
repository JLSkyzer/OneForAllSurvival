"""Modélise la machine à sous dans Blender et l'exporte en OBJ, dans le style des tables du casino.

Usage (en arrière-plan, sans fenêtre) :
  blender --background --factory-startup --python tools/casino/machine_blender.py -- <dossier assets/oneforallsurvival> [aperçus]
Textures : la planche de la roulette (`roulette_texture.py`) pour les matières, le tableau des gains (`machine.py`).

La face avant est au nord (z petit) ; la machine fait 16 de large et 32 de haut (deux blocs). Ce que SlotWorldRenderer dessine
reste libre : les trois fenêtres (x 2 à 5,6, 6,2 à 9,8 et 10,4 à 14, y 17,4 à 22,8, plan z = 1,8) et le texte du jackpot
(y 26 à 31, plan z = 0,85). Vu de face, la gauche du joueur est du côté des x croissants : le levier est à sa droite (x < 1).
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


def machine():
    b = M.Builder()

    # Le socle : noyer à pans coupés, semelle noire, filet de laiton.
    socle = [(1.6, 1.6), (14.4, 1.6), (15.4, 2.8), (15.4, 14.2), (14.4, 15.2), (1.6, 15.2), (0.6, 14.2), (0.6, 2.8)]
    b.prism(socle, 1, 0.0, 0.6, "noir")
    b.prism(M.offset_outline(socle, 0.3), 1, 0.6, 2.4, "noyer")
    b.prism(M.offset_outline(socle, 0.15), 1, 2.4, 2.9, "laiton")

    # Le caisson : flancs de bois, façade de cuir rouge encadrée, colonnettes tournées de laiton aux angles avant.
    b.box(1.2, 2.9, 3.0, 14.8, 25.6, 14.2, "noyer", skip=("down", "north"))
    b.poly([(1.2, 2.9, 3.0), (14.8, 2.9, 3.0), (14.8, 25.6, 3.0), (1.2, 25.6, 3.0)], "bois_sombre", (0, 0, -1))
    b.box(2.1, 3.4, 2.75, 13.9, 12.8, 3.0, "cuir", skip=("south",))
    colonne = [(0.0, 2.9), (1.0, 2.9), (1.0, 3.5), (0.55, 4.1), (0.55, 7.6), (0.8, 8.2), (0.55, 8.8), (0.55, 11.6),
               (1.0, 12.3), (1.0, 12.9), (0.0, 12.9)]
    for x in (1.55, 14.45):
        b.lathe((x, 2.6), colonne, 8, "laiton")
    # Les flancs : un panneau en creux de chaque côté.
    for x0, x1 in ((1.05, 1.2), (14.8, 14.95)):
        b.box(x0, 5.0, 4.6, x1, 23.0, 12.6, "placage")
        b.box(x0, 4.6, 4.2, x1, 5.0, 13.0, "laiton")
        b.box(x0, 23.0, 4.2, x1, 23.4, 13.0, "laiton")

    # Le bac à jetons : une coupe de laiton qui avance, fond noir.
    b.box(3.4, 3.3, 0.7, 12.6, 3.8, 3.0, "laiton")
    b.box(3.4, 3.8, 0.7, 12.6, 4.7, 1.2, "laiton", skip=("down",))
    for x0, x1 in ((3.4, 3.9), (12.1, 12.6)):
        b.prism([(3.8, 1.2), (4.7, 1.2), (5.6, 2.75), (3.8, 2.75)], 0, x0, x1, "laiton")
    b.box(3.9, 3.8, 1.2, 12.1, 3.95, 2.75, "noir", skip=("down",))
    b.box(3.9, 3.95, 2.6, 12.1, 5.9, 2.75, "noir", skip=("south", "down"))
    b.box(3.6, 5.9, 2.4, 12.4, 6.3, 2.75, "laiton", skip=("south",))
    # Trois jetons oubliés dans le bac.
    for x, z, n, matiere in ((5.2, 1.85, 2, "laiton"), (6.7, 2.05, 1, "cuir"), (10.6, 1.9, 1, "tapis")):
        M.chip_stack(b, x, z, 3.95, n, matiere, 0.6)

    # Le tableau des gains (11 x 6, 16 texels par pixel), dans son cadre de laiton.
    b.plate([(13.5, 6.4, 2.35), (2.5, 6.4, 2.35), (2.5, 12.0, 2.35), (13.5, 12.0, 2.35)],
            [(0.0, 1.0), (1.0, 1.0), (1.0, 0.0), (0.0, 0.0)], (0, 0, -1))
    for x0, y0, x1, y1 in ((2.1, 6.0, 13.9, 6.4), (2.1, 12.0, 13.9, 12.4), (2.1, 6.4, 2.5, 12.0), (13.5, 6.4, 13.9, 12.0)):
        b.box(x0, y0, 2.1, x1, y1, 2.75, "laiton", skip=("south",))

    # La tablette des boutons : en pente vers le joueur.
    profil = [(13.2, 3.0), (13.2, 1.2), (14.2, 1.2), (16.0, 3.0)]  # (y, z)
    b.prism(profil, 0, 1.0, 15.0, "laque")
    b.prism([(13.0, 3.0), (13.0, 1.05), (13.3, 1.05), (13.3, 3.0)], 0, 0.85, 15.15, "laiton")
    pente = math.atan2(1.8, 1.8)
    for x, matiere, r in ((12.2, "ivoire", 0.9), (9.4, "laiton", 0.9), (4.8, "laque", 1.35)):
        # Le bouton suit la pente : posé à mi-tablette, sa base cachée dans le bois.
        yc, zc = 15.1, 2.1
        ny, nz = math.cos(pente), -math.sin(pente)
        for r0, h0, r1, h1, m in ((r + 0.3, -0.3, r + 0.3, 0.15, "chrome"), (r + 0.3, 0.15, r, 0.15, "chrome"),
                                  (r, 0.15, r * 0.9, 0.65, matiere), (r * 0.9, 0.65, 0.0, 0.8, matiere)):
            for i in range(10):
                a0, a1 = 2 * math.pi * i / 10, 2 * math.pi * (i + 1) / 10

                def at(rr, h, a, x=x):
                    s = math.cos(a) * rr
                    return (x + math.sin(a) * rr, yc + ny * h + (-nz) * s, zc + nz * h + ny * s)

                pts = [at(r0, h0, a0), at(r0, h0, a1), at(r1, h1, a1), at(r1, h1, a0)]
                if r1 == 0:
                    pts = pts[:3]
                am = (a0 + a1) / 2
                flat = r0 != r1 and h0 == h1
                hint = (0, ny, nz) if flat or r1 == 0 else (math.sin(am), ny * 0.4 + (-nz) * math.cos(am),
                                                            nz * 0.4 + ny * math.cos(am))
                b.poly(pts, m, hint)

    # La tête des rouleaux : fond noir derrière les fenêtres, cadre de laiton en avant, montants entre les rouleaux.
    b.box(1.4, 16.0, 2.0, 14.6, 25.6, 3.0, "noir", skip=("south",))
    for x0, y0, x1, y1 in ((0.9, 16.0, 15.1, 17.3), (0.9, 22.9, 15.1, 24.0), (0.9, 17.3, 1.9, 22.9),
                           (14.1, 17.3, 15.1, 22.9)):
        b.box(x0, y0, 0.9, x1, y1, 2.0, "laiton", skip=("south",))
    for x in (5.6, 9.8):
        b.box(x + 0.05, 17.3, 1.25, x + 0.55, 22.9, 2.0, "chrome", skip=("south", "up", "down"))
    # La ligne gagnante : une pointe de chaque côté.
    for x, d in ((1.9, 0.55), (14.1, -0.55)):
        b.poly([(x, 20.55, 1.2), (x, 19.65, 1.2), (x + d, 20.1, 1.2)], "laque", (0, 0, -1))
    # Le bandeau à ampoules au-dessus des fenêtres.
    b.box(1.0, 24.0, 1.6, 15.0, 25.6, 3.0, "laque", skip=("south",))
    for k in range(7):
        x = 2.5 + k * (11.0 / 6.0)
        b.lathe((x, 24.8), [(0.5, 1.6), (0.42, 1.25), (0.0, 1.05)], 8, "ivoire" if k % 2 == 0 else "laiton", axis=2)

    # Le fronton : cintré, panneau bleu nuit pour la cagnotte, laiton et ampoules autour.
    def arc(marge):
        return [(0.2 + marge, 25.6 + marge), (15.8 - marge, 25.6 + marge), (15.8 - marge, 29.6 - marge * 0.4),
                (14.0 - marge * 0.6, 31.3 - marge), (11.5, 32.0 - marge), (4.5, 32.0 - marge),
                (2.0 + marge * 0.6, 31.3 - marge), (0.2 + marge, 29.6 - marge * 0.4)]

    b.prism(arc(0.0), 2, 1.5, 13.4, "laque")
    b.prism(arc(0.0), 2, 1.1, 1.5, "laiton", caps=("lo",))
    b.poly([(x, y, 1.0) for x, y in arc(0.75)], "nuit", (0, 0, -1))
    b.box(0.0, 25.4, 0.9, 16.0, 25.95, 13.6, "laiton")
    for x, y in ((0.75, 27.0), (0.75, 28.6), (1.35, 30.4), (3.0, 31.3), (13.0, 31.3), (14.65, 30.4), (15.25, 28.6),
                 (15.25, 27.0)):
        b.lathe((x, y), [(0.36, 1.1), (0.3, 0.92), (0.0, 0.8)], 6, "ivoire", axis=2)

    # Le levier, à droite du joueur : moyeu, tige chromée, boule de laque.
    b.lathe((13.0, 6.0), [(0.0, -0.3), (1.6, -0.3), (1.6, 0.6), (1.1, 1.2)], 12, "laiton", axis=0)
    b.lathe((13.0, 6.0), [(0.7, -0.9), (0.0, -0.9)], 8, "chrome", axis=0)
    b.rod((-0.2, 13.0, 6.0), (-0.6, 21.6, 2.8), 0.45, 8, "chrome")
    boule = [(1.55 * math.sin(math.pi * i / 6), 22.8 - 1.55 * math.cos(math.pi * i / 6)) for i in range(7)]
    boule[0], boule[-1] = (0.0, boule[0][1]), (0.0, boule[-1][1])
    b.lathe((-0.6, 2.7), boule, 12, "laque")

    # Le dos : une porte de service.
    b.box(3.0, 4.0, 14.2, 13.0, 22.0, 14.35, "bois_sombre", skip=("north",))
    b.box(11.4, 12.0, 14.35, 12.2, 14.0, 14.55, "laiton", skip=("north",))
    return b


bpy.ops.wm.read_factory_settings(use_empty=True)
matieres = [M.material("casino", os.path.join(BLOCK, "roulette.png")),
            M.material("gains", os.path.join(BLOCK, "slot_machine.png"))]
obj = machine().make("slot_machine", matieres)
folder = os.path.join(ROOT, "models", "block", "casino")
os.makedirs(folder, exist_ok=True)
M.export([obj], os.path.join(folder, "slot_machine.obj"), "slot_machine.mtl")
with open(os.path.join(folder, "slot_machine.mtl"), "w", encoding="utf-8", newline="\n") as f:
    f.write("newmtl casino\nKd 1 1 1\nmap_Kd #t\nnewmtl gains\nKd 1 1 1\nmap_Kd #f\n")
textures = {"t": "oneforallsurvival:block/roulette", "f": "oneforallsurvival:block/slot_machine"}
M.model_json(ROOT, os.path.join("block", "slot_machine"), "casino/slot_machine.obj", textures)
M.model_json(ROOT, os.path.join("item", "slot_machine"), "casino/slot_machine.obj", textures, extra={
    "gui_light": "side", "display": {
        "gui": {"rotation": [30, 225, 0], "translation": [0, -2.5, 0], "scale": [0.36, 0.36, 0.36]},
        "ground": {"translation": [0, 3, 0], "scale": [0.25, 0.25, 0.25]},
        "fixed": {"rotation": [0, 180, 0], "translation": [0, -2, 0], "scale": [0.36, 0.36, 0.36]},
        "thirdperson_righthand": {"rotation": [75, 45, 0], "translation": [0, 2.5, 0], "scale": [0.2, 0.2, 0.2]},
        "firstperson_righthand": {"rotation": [0, 45, 0], "translation": [0, 1, 0], "scale": [0.3, 0.3, 0.3]}}})
M.report(obj)

if PREVIEW:
    M.preview(PREVIEW, {"machine-avant": ((8.0, 24.0, -74.0), (8.0, 16.0, 8.0)),
                        "machine-angle": ((-42.0, 36.0, -46.0), (8.0, 15.0, 8.0)),
                        "machine-dos": ((40.0, 32.0, 58.0), (8.0, 15.0, 8.0))}, size=(800, 1000))
