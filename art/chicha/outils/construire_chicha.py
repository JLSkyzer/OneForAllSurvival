"""Construit les trois chichas (1 tuyau, 2 tuyaux, grande à 4 tuyaux) dans Blender.

Lancement, sans interface :
    blender --background --factory-startup --python art/chicha/outils/construire_chicha.py

Écrit la texture, les OBJ/MTL, les modèles JSON et les blockstates dans `src/main/resources`, les scènes dans
`art/chicha/blender` et les aperçus dans `art/chicha/apercus`.

Repère : 1 unité Blender = 1 bloc. Le bloc occupe x dans [0, 1], y dans [-1, 0] : à l'export (haut = Y, avant = -Z), cela donne
x, y, z dans [0, 1] dans l'OBJ. L'avant du bloc (nord, -Z dans Minecraft) est +Y dans Blender.

Teintes (colorants du jeu) : le verre du vase (index 0), le cuir des tuyaux (index 1) et la braise (index 2) sont des matières à
part, en niveaux de gris pour le verre et le cuir. Le chargeur `forge:obj` ne lit que quatre sommets par face : les polygones plus
grands sont découpés avant l'export.
"""
import json
import math
import random
from pathlib import Path

import bmesh
import bpy
from mathutils import Matrix, Vector

ICI = Path(__file__).resolve().parent
RACINE = ICI.parent
ASSETS = RACINE.parent.parent / "src/main/resources/assets/oneforallsurvival"
SORTIE_MODELE = ASSETS / "models/block/hookah"
SORTIE_OBJET = ASSETS / "models/item"
SORTIE_ETATS = ASSETS / "blockstates"
SORTIE_TEXTURE = ASSETS / "textures/block"
SORTIE_APERCUS = RACINE / "apercus"
SORTIE_BLEND = RACINE / "blender"
for d in (SORTIE_MODELE, SORTIE_OBJET, SORTIE_ETATS, SORTIE_TEXTURE, SORTIE_APERCUS, SORTIE_BLEND):
    d.mkdir(parents=True, exist_ok=True)

MOD = "oneforallsurvival"
CENTRE = Vector((0.5, -0.5, 0.0))
CX, CY = CENTRE.x, CENTRE.y

# --- Texture : une grille de 4 x 4 cases de 8 pixels, une couleur par matière, bruitée ----------------
CASE, GRILLE = 8, 4
TAILLE = CASE * GRILLE
MATIERES = {
    # nom: (case x, case y, couleur RVBA 0-255, bruit). Verre et cuir en gris : le jeu les teint.
    "verre": (0, 0, (232, 232, 232, 160), 18),
    "verre_clair": (1, 0, (255, 255, 255, 150), 0),
    "cuivre": (2, 0, (196, 112, 64, 255), 18),
    "cuivre_sombre": (3, 0, (128, 66, 40, 255), 14),
    "terre": (0, 1, (170, 86, 52, 255), 16),
    "charbon": (1, 1, (38, 34, 34, 255), 10),
    "braise": (2, 1, (240, 120, 40, 255), 30),
    "cuir": (3, 1, (225, 225, 225, 255), 28),
    "alu": (0, 2, (196, 198, 202, 255), 12),
}
# Couleurs par défaut des teintes, les mêmes que `HookahColors` en Java (aperçus seulement).
TEINTES = {"verre": (46, 140, 92), "tuyau": (110, 70, 46), "braise": (255, 255, 255)}


def creer_texture():
    random.seed(7)
    img = bpy.data.images.new("hookah", TAILLE, TAILLE, alpha=True)
    px = [0.0] * (TAILLE * TAILLE * 4)
    for nom, (cx, cy, (r, g, b, a), bruit) in MATIERES.items():
        for y in range(CASE):
            for x in range(CASE):
                n = random.randint(-bruit, bruit)
                if nom == "braise" and random.random() < 0.25:
                    n += 40  # quelques points plus vifs
                gx, gy = cx * CASE + x, cy * CASE + y
                i = (gy * TAILLE + gx) * 4
                px[i:i + 4] = [max(0, min(255, c + n)) / 255 for c in (r, g, b)] + [a / 255]
    img.pixels = px
    img.filepath_raw = str(SORTIE_TEXTURE / "hookah.png")
    img.file_format = "PNG"
    img.save()
    return img


def materiau(img, nom):
    mat = bpy.data.materials.new(nom)
    mat.use_nodes = True
    nt = mat.node_tree
    bsdf = next(n for n in nt.nodes if n.type == "BSDF_PRINCIPLED")
    tex = nt.nodes.new("ShaderNodeTexImage")
    tex.image = img
    tex.interpolation = "Closest"
    couleur = tex.outputs["Color"]
    if nom in TEINTES:
        mix = nt.nodes.new("ShaderNodeMix")
        mix.data_type = "RGBA"
        mix.blend_type = "MULTIPLY"
        mix.inputs[0].default_value = 1.0
        nt.links.new(couleur, mix.inputs[6])
        mix.inputs[7].default_value = [(c / 255) ** 2.2 for c in TEINTES[nom]] + [1.0]
        couleur = mix.outputs[2]
    nt.links.new(couleur, bsdf.inputs["Base Color"])
    nt.links.new(tex.outputs["Alpha"], bsdf.inputs["Alpha"])
    bsdf.inputs["Roughness"].default_value = 0.6
    try:
        mat.surface_render_method = "BLENDED"
    except (AttributeError, TypeError):
        pass
    return mat


# --- Géométrie --------------------------------------------------------------------------------------
def objet(nom, me):
    ob = bpy.data.objects.new(nom, me)
    bpy.context.collection.objects.link(ob)
    return ob


def tour(nom, profil, segments=12, ferme_bas=True, ferme_haut=True):
    """Surface de révolution autour de l'axe du bloc. profil = [(rayon, z), ...] de bas en haut."""
    bm = bmesh.new()
    anneaux = []
    for r, z in profil:
        anneaux.append([bm.verts.new((CX + r * math.cos(2 * math.pi * k / segments),
                                      CY + r * math.sin(2 * math.pi * k / segments), z))
                        for k in range(segments)])
    for a, b in zip(anneaux, anneaux[1:]):
        for k in range(segments):
            bm.faces.new((a[k], a[(k + 1) % segments], b[(k + 1) % segments], b[k]))
    if ferme_bas:
        bm.faces.new(list(reversed(anneaux[0])))
    if ferme_haut:
        bm.faces.new(anneaux[-1])
    me = bpy.data.meshes.new(nom)
    bm.normal_update()
    bm.to_mesh(me)
    bm.free()
    return objet(nom, me)


def boite(nom, centre, taille):
    bpy.ops.mesh.primitive_cube_add(size=1, location=centre)
    ob = bpy.context.active_object
    ob.name = nom
    ob.scale = taille
    bpy.ops.object.transform_apply(location=False, rotation=False, scale=True)
    return ob


def tube_horizontal(nom, depart, direction, longueur, rayon, segments=8):
    d = Vector(direction).normalized()
    bpy.ops.mesh.primitive_cylinder_add(vertices=segments, radius=rayon, depth=longueur,
                                        location=Vector(depart) + d * (longueur / 2))
    ob = bpy.context.active_object
    ob.name = nom
    ob.rotation_euler = d.to_track_quat("Z", "Y").to_euler()
    bpy.ops.object.transform_apply(location=False, rotation=True, scale=False)
    return ob


def tuyau(nom, points, epaisseur=0.022):
    """Tuyau en cuir qui suit une courbe."""
    cu = bpy.data.curves.new(nom, "CURVE")
    cu.dimensions = "3D"
    cu.bevel_depth = epaisseur
    cu.bevel_resolution = 1
    cu.resolution_u = 4
    cu.use_fill_caps = True
    sp = cu.splines.new("BEZIER")
    sp.bezier_points.add(len(points) - 1)
    for bp, p in zip(sp.bezier_points, points):
        bp.co = p
        bp.handle_left_type = bp.handle_right_type = "AUTO"
    ob = objet(nom, cu)
    bpy.ops.object.select_all(action="DESELECT")
    bpy.context.view_layer.objects.active = ob
    ob.select_set(True)
    bpy.ops.object.convert(target="MESH")
    return bpy.context.active_object


def polaire(rayon, angle, z):
    """Angle en degrés depuis le nord (+Y), dans le sens des aiguilles d'une montre vu de dessus."""
    a = math.radians(angle)
    return (CX + rayon * math.sin(a), CY + rayon * math.cos(a), z)


def tourner(ob, quarts):
    """Tourne l'objet de `quarts` quarts de tour (sens horaire vu de dessus) autour de l'axe du bloc."""
    m = Matrix.Translation(CENTRE) @ Matrix.Rotation(-math.pi / 2 * quarts, 4, "Z") @ Matrix.Translation(-CENTRE)
    bpy.context.view_layer.update()
    ob.data.transform(m @ ob.matrix_world)
    ob.matrix_world = Matrix.Identity(4)


def petit_corps():
    """Le corps commun des chichas à un et deux tuyaux : {nom: (objet, matière de texture, matière OBJ)}."""
    p = {}

    def ajouter(ob, matiere, groupe="corps"):
        p[ob.name] = (ob, matiere, groupe)

    ajouter(tour("vase", [(0.13, 0.02), (0.19, 0.04), (0.25, 0.13), (0.24, 0.22), (0.16, 0.31), (0.08, 0.37), (0.07, 0.40)],
                 ferme_bas=False, ferme_haut=False), "verre", "verre")
    ajouter(tour("socle", [(0.15, 0.0), (0.15, 0.022)]), "cuivre_sombre")
    ajouter(tour("collier", [(0.10, 0.37), (0.10, 0.43), (0.06, 0.45)]), "cuivre")
    ajouter(tour("tige", [(0.035, 0.44), (0.035, 0.80)], segments=8), "cuivre")
    ajouter(tour("bague_basse", [(0.05, 0.50), (0.06, 0.53), (0.05, 0.56)], segments=8), "cuivre_sombre")
    ajouter(tour("bague_haute", [(0.045, 0.72), (0.055, 0.745), (0.045, 0.77)], segments=8), "cuivre_sombre")
    ajouter(tour("plateau", [(0.17, 0.655), (0.17, 0.67)]), "cuivre")
    ajouter(tour("foyer", [(0.045, 0.80), (0.085, 0.86), (0.09, 0.885)], segments=10), "terre")
    ajouter(tour("alu", [(0.092, 0.885), (0.092, 0.89)], segments=10), "alu")
    ajouter(boite("charbon", (CX - 0.025, CY + 0.01, 0.91), (0.05, 0.05, 0.04)), "charbon")
    ajouter(boite("charbon_2", (CX + 0.03, CY - 0.02, 0.905), (0.045, 0.045, 0.03)), "charbon")
    ajouter(boite("braise", (CX - 0.025, CY + 0.01, 0.932), (0.052, 0.052, 0.006)), "braise", "braise")
    ajouter(boite("braise_2", (CX + 0.03, CY - 0.02, 0.922), (0.047, 0.047, 0.006)), "braise", "braise")
    return p


def prise(p, nom, quarts, depart_y, z, longueur, rayon):
    ob = tube_horizontal(nom, (CX, CY + depart_y, z), (0, 1, 0), longueur, rayon)
    tourner(ob, quarts)
    p[nom] = (ob, "cuivre", "corps")


def embout(p, nom, ob_tuyau_fin):
    """L'embout en cuivre posé au bout d'un tuyau au repos."""
    ob = boite(nom, ob_tuyau_fin, (0.05, 0.05, 0.05))
    p[nom] = (ob, "cuivre", "corps")


def chicha_1():
    p = petit_corps()
    prise(p, "prise_0", 0, 0.03, 0.52, 0.14, 0.02)
    points = [(CX, CY + 0.17, 0.52), (CX + 0.10, CY + 0.30, 0.42), (CX + 0.32, CY + 0.12, 0.22),
              (CX + 0.30, CY - 0.18, 0.10), (CX + 0.02, CY - 0.33, 0.05), (CX - 0.28, CY - 0.20, 0.04),
              (CX - 0.33, CY + 0.12, 0.04)]
    p["tuyau_0"] = (tuyau("tuyau_0", points), "cuir", "tuyau")
    embout(p, "embout_0", points[-1])
    return p


def chicha_2():
    p = petit_corps()
    points = [polaire(0.17, 0, 0.52), polaire(0.31, 18, 0.42), polaire(0.37, 60, 0.20), polaire(0.36, 100, 0.07),
              polaire(0.34, 135, 0.045), polaire(0.31, 158, 0.04)]
    for i, quarts in enumerate((0, 2)):
        prise(p, f"prise_{i}", quarts, 0.03, 0.52, 0.14, 0.02)
        ob = tuyau(f"tuyau_{i}", points)
        tourner(ob, quarts)
        p[f"tuyau_{i}"] = (ob, "cuir", "tuyau")
        e = boite(f"embout_{i}", points[-1], (0.05, 0.05, 0.05))
        tourner(e, quarts)
        p[f"embout_{i}"] = (e, "cuivre", "corps")
    return p


def grande_chicha():
    p = {}

    def ajouter(ob, matiere, groupe="corps"):
        p[ob.name] = (ob, matiere, groupe)

    ajouter(tour("vase", [(0.19, 0.03), (0.29, 0.07), (0.36, 0.21), (0.34, 0.36), (0.22, 0.50), (0.11, 0.60), (0.09, 0.66)],
                 segments=16, ferme_bas=False, ferme_haut=False), "verre", "verre")
    ajouter(tour("socle", [(0.22, 0.0), (0.22, 0.033)], segments=16), "cuivre_sombre")
    ajouter(tour("collier", [(0.13, 0.60), (0.13, 0.68), (0.08, 0.71)]), "cuivre")
    ajouter(tour("tige", [(0.045, 0.70), (0.045, 1.33)], segments=8), "cuivre")
    ajouter(tour("moyeu", [(0.065, 0.75), (0.08, 0.80), (0.065, 0.85)]), "cuivre_sombre")
    ajouter(tour("bague_basse", [(0.06, 0.96), (0.075, 1.00), (0.06, 1.04)], segments=8), "cuivre_sombre")
    ajouter(tour("bague_haute", [(0.055, 1.22), (0.068, 1.25), (0.055, 1.28)], segments=8), "cuivre_sombre")
    ajouter(tour("plateau", [(0.24, 1.135), (0.24, 1.155)], segments=16), "cuivre")
    ajouter(tour("foyer", [(0.06, 1.33), (0.12, 1.40), (0.128, 1.43)], segments=12), "terre")
    ajouter(tour("alu", [(0.132, 1.43), (0.132, 1.437)], segments=12), "alu")
    for i, (dx, dy, c) in enumerate(((-0.045, 0.02, 0.062), (0.045, 0.025, 0.055), (0.0, -0.05, 0.058))):
        ajouter(boite(f"charbon_{i}", (CX + dx, CY + dy, 1.462), (c, c, 0.05)), "charbon")
        ajouter(boite(f"braise_{i}", (CX + dx, CY + dy, 1.490), (c, c, 0.007)), "braise", "braise")
    points = [polaire(0.17, 0, 0.80), polaire(0.30, 5, 0.75), polaire(0.41, 14, 0.52), polaire(0.43, 25, 0.24),
              polaire(0.43, 40, 0.06), polaire(0.41, 60, 0.04)]
    for i in range(4):
        prise(p, f"prise_{i}", i, 0.05, 0.80, 0.12, 0.022)
        ob = tuyau(f"tuyau_{i}", points)
        tourner(ob, i)
        p[f"tuyau_{i}"] = (ob, "cuir", "tuyau")
        e = boite(f"embout_{i}", points[-1], (0.05, 0.05, 0.05))
        tourner(e, i)
        p[f"embout_{i}"] = (e, "cuivre", "corps")
    return p


def uv_dans_case(ob, matiere):
    """Projette les UV de l'objet puis les ramène dans la case de sa matière (marge d'un pixel)."""
    bpy.ops.object.select_all(action="DESELECT")
    ob.select_set(True)
    bpy.context.view_layer.objects.active = ob
    bpy.ops.object.mode_set(mode="EDIT")
    bpy.ops.mesh.select_all(action="SELECT")
    bpy.ops.uv.smart_project(angle_limit=math.radians(66), island_margin=0.0)
    bpy.ops.object.mode_set(mode="OBJECT")
    cx, cy = MATIERES[matiere][0], MATIERES[matiere][1]
    marge = 1 / TAILLE
    x0, y0 = cx / GRILLE + marge, cy / GRILLE + marge
    cote = 1 / GRILLE - 2 * marge
    for l in ob.data.uv_layers.active.data:
        u, v = l.uv
        l.uv = (x0 + min(max(u, 0.0), 1.0) * cote, y0 + min(max(v, 0.0), 1.0) * cote)


def quatre_sommets(ob):
    """Découpe les polygones de plus de quatre sommets : `forge:obj` tronquerait le reste."""
    bm = bmesh.new()
    bm.from_mesh(ob.data)
    grands = [f for f in bm.faces if len(f.verts) > 4]
    if grands:
        bmesh.ops.triangulate(bm, faces=grands)
    bm.to_mesh(ob.data)
    bm.free()


# --- Export -----------------------------------------------------------------------------------------
def mtl(nom):
    lignes = []
    for matiere, teinte, lumiere in (("corps", -1, False), ("verre", 0, False), ("tuyau", 1, False), ("braise", 2, True)):
        lignes += [f"newmtl {matiere}", "Kd 1.0 1.0 1.0", "d 1.0", "map_Kd #t"]
        if lumiere:
            lignes.append("Ka 1.0 1.0 1.0")
        # Sans indice, forge:obj teinte avec 0 (le verre) : le cuivre dit -1.
        lignes.append(f"forge_TintIndex {teinte}")
    (SORTIE_MODELE / f"{nom}.mtl").write_text("\n".join(lignes) + "\n", encoding="utf-8")


def ecrire_json(chemin, contenu):
    chemin.write_text(json.dumps(contenu, indent=2) + "\n", encoding="utf-8")


def modeles_json(nom, noms_objets, prises):
    def modele(visibles, extra=None):
        m = {"parent": "minecraft:block/block", "loader": "forge:obj", "model": f"{MOD}:models/block/hookah/{nom}.obj",
             "flip_v": True, "automatic_culling": False, "shade_quads": True, "ambientocclusion": False,
             "render_type": "minecraft:translucent",
             "textures": {"t": f"{MOD}:block/hookah", "particle": f"{MOD}:block/hookah"},
             "visibility": {o: False for o in noms_objets if not visibles(o)}}
        if extra:
            m.update(extra)
        return m

    def est_tuyau(o, i=None):
        return o.startswith(("tuyau_", "embout_")) and (i is None or o.endswith(f"_{i}"))

    def est_braise(o):
        return o.startswith("braise")

    ecrire_json(SORTIE_MODELE / f"{nom}_body.json", modele(lambda o: not est_tuyau(o) and not est_braise(o)))
    ecrire_json(SORTIE_MODELE / f"{nom}_coals.json", modele(est_braise))
    for i in range(prises):
        ecrire_json(SORTIE_MODELE / f"{nom}_hose_{i}.json", modele(lambda o, i=i: est_tuyau(o, i)))
    haute = nom == "grand_hookah"
    echelle = 0.48 if haute else 0.72
    affichage = {"display": {
        "gui": {"rotation": [30, 225, 0], "translation": [0, -2.0 if haute else 0.0, 0], "scale": [echelle] * 3},
        "firstperson_righthand": {"rotation": [0, 45, 0], "translation": [0, 0, 0], "scale": [0.32 if haute else 0.42] * 3},
        "thirdperson_righthand": {"rotation": [75, 45, 0], "translation": [0, 2.5, 0], "scale": [0.28 if haute else 0.375] * 3}}}
    ecrire_json(SORTIE_MODELE / f"{nom}_item.json", modele(lambda o: not est_braise(o), affichage))
    ecrire_json(SORTIE_OBJET / f"{nom}.json", {"parent": f"{MOD}:block/hookah/{nom}_item"})

    parties = []
    for facing, y in (("north", 0), ("east", 90), ("south", 180), ("west", 270)):
        def appliquer(modele_, quand):
            a = {"model": f"{MOD}:block/hookah/{modele_}"}
            if y:
                a["y"] = y
            parties.append({"when": quand, "apply": a})

        appliquer(f"{nom}_body", {"facing": facing})
        appliquer(f"{nom}_coals", {"facing": facing, "lit": "true"})
        for i in range(prises):
            appliquer(f"{nom}_hose_{i}", {"facing": facing, f"taken_{i}": "false"})
    ecrire_json(SORTIE_ETATS / f"{nom}.json", {"multipart": parties})


def construire(nom, fabrique, prises, hauteur):
    bpy.ops.wm.read_factory_settings(use_empty=True)
    img = creer_texture()
    mats = {m: materiau(img, m) for m in ("corps", "verre", "tuyau", "braise")}
    parties = fabrique()
    for nom_objet, (ob, matiere, groupe) in parties.items():
        ob.name = nom_objet
        ob.data.name = nom_objet
        bpy.context.view_layer.update()
        ob.data.transform(ob.matrix_world)
        ob.matrix_world = Matrix.Identity(4)
        uv_dans_case(ob, matiere)
        ob.data.materials.clear()
        ob.data.materials.append(mats[groupe])
        quatre_sommets(ob)
        lisse = not nom_objet.startswith(("charbon", "braise", "embout"))
        for poly in ob.data.polygons:
            poly.use_smooth = lisse

    sommets = [v.co for ob, _, _ in parties.values() for v in ob.data.vertices]
    mins = [min(v[i] for v in sommets) for i in range(3)]
    maxs = [max(v[i] for v in sommets) for i in range(3)]
    faces = sum(len(ob.data.polygons) for ob, _, _ in parties.values())
    print("BORNES", nom, [round(m, 3) for m in mins], [round(m, 3) for m in maxs], "FACES", faces)
    eps = 1e-4
    assert mins[0] >= -eps and maxs[0] <= 1 + eps and mins[1] >= -1 - eps and maxs[1] <= eps
    assert mins[2] >= -eps and maxs[2] <= hauteur + eps

    bpy.ops.object.select_all(action="DESELECT")
    for ob, _, _ in parties.values():
        ob.select_set(True)
    bpy.ops.wm.obj_export(filepath=str(SORTIE_MODELE / f"{nom}.obj"), export_selected_objects=True,
                          forward_axis="NEGATIVE_Z", up_axis="Y", export_materials=True, export_normals=True,
                          export_uv=True, export_triangulated_mesh=False, path_mode="STRIP")
    mtl(nom)
    modeles_json(nom, list(parties), prises)
    bpy.ops.wm.save_as_mainfile(filepath=str(SORTIE_BLEND / f"{nom}.blend"))
    rendre(nom, parties, hauteur)


def rendre(nom, parties, hauteur):
    sc = bpy.context.scene
    sc.render.engine = "CYCLES"
    sc.cycles.samples = 32
    sc.cycles.device = "CPU"
    sc.render.resolution_x = sc.render.resolution_y = 640
    world = bpy.data.worlds.new("fond")
    world.use_nodes = True
    bg = next(n for n in world.node_tree.nodes if n.type == "BACKGROUND")
    bg.inputs["Color"].default_value = (0.55, 0.62, 0.70, 1)
    bg.inputs["Strength"].default_value = 0.8
    sc.world = world
    for n, centre, taille, coul in (("sol", (0.5, -0.5, -0.05), (3, 3, 0.1), (0.42, 0.40, 0.38, 1)),
                                    ("mur", (0.5, -1.05, 0.9), (3, 0.1, 1.9), (0.52, 0.48, 0.44, 1))):
        ob = boite(n, centre, taille)
        m = bpy.data.materials.new(n)
        m.use_nodes = True
        next(x for x in m.node_tree.nodes if x.type == "BSDF_PRINCIPLED").inputs["Base Color"].default_value = coul
        ob.data.materials.append(m)
    soleil = bpy.data.lights.new("soleil", "SUN")
    soleil.energy = 3.0
    ob = bpy.data.objects.new("soleil", soleil)
    ob.rotation_euler = (math.radians(50), math.radians(15), math.radians(35))
    sc.collection.objects.link(ob)
    cam = bpy.data.cameras.new("cam")
    cam.lens = 50
    camo = bpy.data.objects.new("cam", cam)
    sc.collection.objects.link(camo)
    sc.camera = camo

    def vue(suffixe, pos):
        cible = Vector((0.5, -0.5, hauteur * 0.45))
        camo.location = pos
        camo.rotation_euler = (cible - Vector(pos)).to_track_quat("-Z", "Y").to_euler()
        sc.render.filepath = str(SORTIE_APERCUS / f"{nom}-{suffixe}.png")
        bpy.ops.render.render(write_still=True)

    loin = 1.0 if hauteur <= 1 else 1.5
    vue("trois-quarts", (0.5 + 1.6 * loin, -0.5 + 2.0 * loin, 1.5 * loin))
    for n, (ob, _, _) in parties.items():
        if n.startswith(("tuyau_", "embout_")):
            ob.hide_render = True
    vue("tuyaux-pris", (0.5 + 1.6 * loin, -0.5 + 2.0 * loin, 1.5 * loin))


construire("hookah", chicha_1, 1, 1.0)
construire("double_hookah", chicha_2, 2, 1.0)
construire("grand_hookah", grande_chicha, 4, 1.5)
