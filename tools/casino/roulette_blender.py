"""Modélise la roulette dans Blender et exporte ses trois objets en OBJ (lot C3, feature 116) : la table fixe (bois, tapis,
cuve et déflecteurs), la roue (cylindre et 37 cases, origine sur l'axe, case 0 vers l'avant) et la bille (petite sphère).

Usage (en arrière-plan, sans fenêtre) :
  blender --background --factory-startup --python tools/casino/roulette_blender.py -- <dossier assets/oneforallsurvival> [dossier d'aperçus]
La texture unique est écrite par `roulette_texture.py`, avec les mêmes cotes (`roulette_layout.py`).
1 unité Blender = 1 bloc. Les OBJ sortent dans le repère de Minecraft (x est, y haut, z sud).
"""
import json
import math
import os
import sys

import bmesh
import bpy
from mathutils import Vector

sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
import roulette_layout as L  # noqa: E402

ARGS = sys.argv[sys.argv.index("--") + 1:]
ROOT = ARGS[0]
PREVIEW = ARGS[1] if len(ARGS) > 1 else None
TEXTURE = os.path.join(ROOT, "textures", "block", "roulette.png")


def mc(x, y, z):
    """Un point du repère de Minecraft (pixels de bloc) dans celui de Blender (blocs, Z vers le haut)."""
    return Vector((x / 16.0, -z / 16.0, y / 16.0))


def uv(u, v):
    """Un texel de l'atlas en coordonnées de Blender (origine en bas)."""
    return (u / L.ATLAS, 1.0 - v / L.ATLAS)


def swatch_uv(name, a, b):
    """Un point (a, b) entre 0 et 1 dans la pastille de matière."""
    col, row = L.SWATCH[name]
    return uv(512 + col * 128 + 4 + a * 120, row * 128 + 4 + b * 120)


class Builder:
    def __init__(self):
        self.bm = bmesh.new()
        self.layer = self.bm.loops.layers.uv.new("UVMap")

    def face(self, points, uvs, hint):
        """Une face (points Minecraft), retournée si sa normale ne va pas du côté de `hint` (Minecraft)."""
        verts = [self.bm.verts.new(mc(*p)) for p in points]
        f = self.bm.faces.new(verts)
        f.normal_update()
        want = mc(*hint)
        if f.normal.dot(want) < 0:
            f.normal_flip()
        for loop in f.loops:
            loop[self.layer].uv = uvs[verts.index(loop.vert)]
        return f

    def quad(self, points, material, hint, scale=None):
        """Un quadrilatère d'une matière : le grain garde à peu près la même taille d'une face à l'autre."""
        p = [Vector(v) for v in points]
        w = min(1.0, max((p[1] - p[0]).length, 0.5) / 30.0)
        h = min(1.0, max((p[2] - p[1]).length, 0.5) / 30.0)
        if scale:
            w, h = scale
        uvs = [swatch_uv(material, 0, 0), swatch_uv(material, w, 0), swatch_uv(material, w, h), swatch_uv(material, 0, h)]
        return self.face(points, uvs[:len(points)], hint)

    def box(self, x0, y0, z0, x1, y1, z1, material, skip=()):
        faces = {
            "up": ([(x0, y1, z0), (x1, y1, z0), (x1, y1, z1), (x0, y1, z1)], (0, 1, 0)),
            "down": ([(x0, y0, z0), (x1, y0, z0), (x1, y0, z1), (x0, y0, z1)], (0, -1, 0)),
            "north": ([(x0, y0, z0), (x1, y0, z0), (x1, y1, z0), (x0, y1, z0)], (0, 0, -1)),
            "south": ([(x0, y0, z1), (x1, y0, z1), (x1, y1, z1), (x0, y1, z1)], (0, 0, 1)),
            "west": ([(x0, y0, z0), (x0, y0, z1), (x0, y1, z1), (x0, y1, z0)], (-1, 0, 0)),
            "east": ([(x1, y0, z0), (x1, y0, z1), (x1, y1, z1), (x1, y1, z0)], (1, 0, 0)),
        }
        for name, (pts, hint) in faces.items():
            if name not in skip:
                self.quad(pts, material, hint)

    def lathe(self, cx, cz, profile, segments, material, disc=False):
        """Un solide de révolution : `profile` = [(rayon, hauteur)] parcouru avec la matière à droite (normale (dy, -dr))."""
        for (r0, y0), (r1, y1) in zip(profile, profile[1:]):
            dr, dy = r1 - r0, y1 - y0
            for i in range(segments):
                a0 = 2 * math.pi * i / segments
                a1 = 2 * math.pi * (i + 1) / segments
                am = (a0 + a1) / 2

                def at(r, y, a):
                    return (cx + r * math.sin(a), y, cz - r * math.cos(a))

                pts = [at(r0, y0, a0), at(r0, y0, a1), at(r1, y1, a1), at(r1, y1, a0)]
                if r1 == 0:
                    pts = pts[:3]
                if r0 == 0:
                    pts = [pts[0], pts[2], pts[3]]
                hint = (math.sin(am) * dy, -dr, -math.cos(am) * dy)
                if disc:
                    uvs = [uv(256 + (p[0] - cx) * 256 / L.ROTOR_R, 256 + (p[2] - cz) * 256 / L.ROTOR_R) for p in pts]
                    self.face(pts, uvs, hint)
                else:
                    u0, u1 = (i % 6) / 6.0, (i % 6 + 1) / 6.0
                    h = min(1.0, math.hypot(dr, dy) / 6.0)
                    uvs = [swatch_uv(material, u0, 0), swatch_uv(material, u1, 0), swatch_uv(material, u1, h),
                           swatch_uv(material, u0, h)]
                    if len(pts) == 3:
                        uvs = [uvs[0], uvs[1], uvs[2]]
                    self.face(pts, uvs, hint)

    def make(self, name):
        mesh = bpy.data.meshes.new(name)
        self.bm.to_mesh(mesh)
        self.bm.free()
        obj = bpy.data.objects.new(name, mesh)
        bpy.context.scene.collection.objects.link(obj)
        obj.data.materials.append(MATERIAL)
        return obj


def table():
    b = Builder()
    x0, x1 = L.TABLE_X
    z0, z1 = L.TABLE_Z
    # Pieds tournés.
    leg = [(0.0, 0.0), (2.0, 0.0), (2.4, 0.8), (1.5, 1.8), (1.3, 3.0), (2.1, 4.6), (2.3, 6.0), (1.6, 7.6), (1.9, 8.6),
           (2.4, 9.2), (2.4, 11.0)]
    for cx in (x0 + 3.2, x1 - 3.2):
        for cz in (z0 + 3.2, z1 - 3.2):
            b.lathe(cx, cz, leg, 10, "noyer")
    # Ceinture sous le plateau, puis le plateau.
    b.box(x0 + 2.2, 8.2, z0 + 2.2, x1 - 2.2, 11.0, z1 - 2.2, "bois_sombre", skip=("up",))
    b.box(x0 + 1.9, 9.0, z0 + 1.9, x1 - 1.9, 9.5, z1 - 1.9, "laiton", skip=("up", "down"))
    b.box(x0, 11.0, z0, x1, 14.0, z1, "bois", skip=("up",))
    b.box(x0 - 0.02, 12.2, z0 - 0.02, x1 + 0.02, 12.7, z1 + 0.02, "laiton", skip=("up", "down"))
    # Le tapis, un quadrillage de texture projeté d'en haut : la gauche du joueur est +x.
    pts = [(x0, 14.0, z0), (x1, 14.0, z0), (x1, 14.0, z1), (x0, 14.0, z1)]
    uvs = [uv(L.MAT[0] + (x1 - p[0]) * 16, L.MAT[1] + (z1 - p[2]) * 16) for p in pts]
    b.face(pts, uvs, (0, 1, 0))
    # Le bourrelet : cuir sur le dessus, bois sur les flancs, pans coupés.
    w, top = 1.8, 15.6
    for (ax, az, bx, bz) in ((x0, z0, x1, z0 + w), (x0, z1 - w, x1, z1), (x0, z0 + w, x0 + w, z1 - w),
                             (x1 - w, z0 + w, x1, z1 - w)):
        b.box(ax, 14.0, az, bx, top - 0.5, bz, "bois_sombre", skip=("up", "down"))
        i = 0.45
        ring = [(ax, top - 0.5, az), (bx, top - 0.5, az), (bx, top - 0.5, bz), (ax, top - 0.5, bz)]
        cap = [(ax + i, top, az + i), (bx - i, top, az + i), (bx - i, top, bz - i), (ax + i, top, bz - i)]
        b.quad(cap, "cuir", (0, 1, 0))
        hints = [(0, 1, -1), (1, 1, 0), (0, 1, 1), (-1, 1, 0)]
        for k in range(4):
            b.quad([ring[k], ring[(k + 1) % 4], cap[(k + 1) % 4], cap[k]], "cuir", hints[k])
    # La cuve de la roue : paroi, lèvre de laiton, piste de la bille, pente des déflecteurs.
    cx, cz = L.CENTER_X, L.CENTER_Z
    b.lathe(cx, cz, [(10.9, 14.0), (11.0, 16.9)], 48, "noyer")
    b.lathe(cx, cz, [(11.0, 16.9), (10.8, 17.7), (10.35, 17.7), (10.2, 17.3)], 48, "laiton")
    b.lathe(cx, cz, [(10.2, 17.3), (10.2, 16.75), (9.0, 16.6)], 48, "placage")
    b.lathe(cx, cz, [(9.0, 16.6), (8.1, 15.2)], 48, "bois_sombre")
    b.lathe(cx, cz, [(8.1, 15.2), (8.05, 14.0)], 48, "noir")
    # Huit déflecteurs en losange, alternés en long et en travers.
    for k in range(8):
        a = math.radians(k * 45.0)
        radial = Vector((math.sin(a), 0.0, -math.cos(a)))
        side = Vector((math.cos(a), 0.0, math.sin(a)))
        c = Vector((cx, 16.45, cz)) + radial * 8.9
        lr, ls = (0.75, 0.32) if k % 2 == 0 else (0.36, 0.72)
        base = [c + radial * lr, c + side * ls, c - radial * lr, c - side * ls]
        # Le pied suit la pente de la cuve (15,2 à 8,1 de l'axe, 16,6 à 9,0).
        base = [Vector((p.x, 15.2 + (math.hypot(p.x - cx, p.z - cz) - 8.1) * 1.4 / 0.9, p.z)) for p in base]
        apex = c + Vector((0.0, 0.62, 0.0))
        for i in range(4):
            p0, p1 = base[i], base[(i + 1) % 4]
            mid = (p0 + p1) / 2 - c
            b.quad([tuple(p0), tuple(p1), tuple(apex)], "chrome", (mid.x, 1.0, mid.z), scale=(0.2, 0.2))
    return b.make("table")


def wheel(name, cx=0.0, cz=0.0):
    """La roue, autour de (cx, cz) : à (0, 0) pour le jeu, origine sur l'axe de rotation."""
    b = Builder()
    n = 74  # deux facettes par case
    b.lathe(cx, cz, [(8.0, 14.05), (8.0, 15.15), (L.NUMBERS_OUT, 15.15)], n, "laiton")
    b.lathe(cx, cz, [(L.NUMBERS_OUT, 15.15), (L.NUMBERS_IN, 15.0)], n, None, disc=True)
    b.lathe(cx, cz, [(L.NUMBERS_IN, 15.0), (L.NUMBERS_IN, 14.4)], n, "laiton")
    b.lathe(cx, cz, [(L.NUMBERS_IN, 14.4), (L.POCKETS_IN, 14.4)], n, None, disc=True)
    b.lathe(cx, cz, [(L.POCKETS_IN, 14.4), (L.POCKETS_IN, 15.1), (4.0, 15.25)], n, "laiton")
    b.lathe(cx, cz, [(4.0, 15.25), (1.5, 16.2), (1.0, 16.35)], n, None, disc=True)
    # Le moyeu et la manette à quatre branches.
    b.lathe(cx, cz, [(1.0, 16.35), (0.55, 16.7), (0.55, 17.5), (0.9, 17.7), (0.95, 18.2), (0.55, 18.65), (0.0, 18.8)],
            12, "laiton")
    for k in range(4):
        a = math.radians(k * 90.0 + 45.0)
        radial = Vector((math.sin(a), 0.0, -math.cos(a)))
        side = Vector((math.cos(a), 0.0, math.sin(a))) * 0.18
        inner = Vector((cx, 0.0, cz)) + radial * 0.5
        outer = Vector((cx, 0.0, cz)) + radial * 2.9
        for (y0, y1) in ((17.15, 17.45),):
            corners = [inner - side, inner + side, outer + side, outer - side]
            top = [(p.x, y1, p.z) for p in corners]
            bottom = [(p.x, y0, p.z) for p in corners]
            b.quad(top, "chrome", (0, 1, 0))
            b.quad(bottom, "chrome", (0, -1, 0))
            for i, hint in enumerate((-radial, side, radial, -side)):
                j = (i + 1) % 4
                b.quad([bottom[i], bottom[j], top[j], top[i]], "chrome", (hint.x, 0, hint.z))
        knob = outer
        b.lathe(knob.x, knob.z, [(0.0, 17.0), (0.42, 17.3), (0.0, 17.65)], 8, "laiton")
    # 37 cloisons entre les cases.
    for i in range(37):
        a = 2 * math.pi * (i + 0.5) / 37.0
        radial = Vector((math.sin(a), 0.0, -math.cos(a)))
        side = Vector((math.cos(a), 0.0, math.sin(a))) * 0.065
        inner = Vector((cx, 0.0, cz)) + radial * L.POCKETS_IN
        outer = Vector((cx, 0.0, cz)) + radial * L.NUMBERS_IN
        corners = [inner - side, inner + side, outer + side, outer - side]
        top = [(p.x, 14.85, p.z) for p in corners]
        bottom = [(p.x, 14.4, p.z) for p in corners]
        b.quad(top, "chrome", (0, 1, 0), scale=(0.1, 0.1))
        for k, hint in ((1, side), (3, -side)):
            j = (k + 1) % 4
            b.quad([bottom[k], bottom[j], top[j], top[k]], "chrome", (hint.x, 0, hint.z), scale=(0.1, 0.1))
    return b.make(name)


def ball():
    b = Builder()
    ico = bmesh.new()
    bmesh.ops.create_icosphere(ico, subdivisions=2, radius=0.6)
    for f in ico.faces:
        pts = [(v.co.x, v.co.z, -v.co.y) for v in f.verts]
        centre = f.calc_center_median()
        b.face(pts, [swatch_uv("ivoire", 0.2, 0.2), swatch_uv("ivoire", 0.6, 0.2), swatch_uv("ivoire", 0.4, 0.6)],
               (centre.x, centre.z, -centre.y))
    ico.free()
    return b.make("bille")


def export(objects, path):
    bpy.ops.object.select_all(action="DESELECT")
    for o in objects:
        o.select_set(True)
    bpy.ops.wm.obj_export(filepath=path, export_selected_objects=True, forward_axis="NEGATIVE_Z", up_axis="Y",
                          export_uv=True, export_normals=True, export_materials=True, export_triangulated_mesh=False,
                          path_mode="STRIP")
    # La matière pointe vers la texture du modèle JSON, et le fichier .mtl est partagé.
    text = open(path, encoding="utf-8").read().splitlines()
    out = []
    for line in text:
        if line.startswith("#"):
            continue
        out.append("mtllib roulette.mtl" if line.startswith("mtllib") else line)
    open(path, "w", encoding="utf-8", newline="\n").write("\n".join(out) + "\n")


def model_json(name, obj, particle="oneforallsurvival:block/roulette", extra=None):
    data = {"loader": "forge:obj", "model": "oneforallsurvival:models/block/roulette/" + obj + ".obj", "flip_v": True,
            "automatic_culling": False, "shade_quads": True, "ambientocclusion": False,
            "textures": {"t": "oneforallsurvival:block/roulette", "particle": particle}}
    if extra:
        data.update(extra)
    with open(os.path.join(ROOT, "models", name + ".json"), "w", encoding="utf-8", newline="\n") as f:
        json.dump(data, f, indent=2)
        f.write("\n")


bpy.ops.wm.read_factory_settings(use_empty=True)
MATERIAL = bpy.data.materials.new("roulette")
MATERIAL.use_nodes = True
tex = MATERIAL.node_tree.nodes.new("ShaderNodeTexImage")
tex.image = bpy.data.images.load(TEXTURE)
tex.interpolation = "Closest"
bsdf = next(n for n in MATERIAL.node_tree.nodes if n.type == "BSDF_PRINCIPLED")
MATERIAL.node_tree.links.new(tex.outputs["Color"], bsdf.inputs["Base Color"])

t = table()
w = wheel("roue")
s = ball()
# La roue posée dans la cuve, pour l'objet en main et l'aperçu.
posed = wheel("roue_posee", L.CENTER_X, L.CENTER_Z)

out = os.path.join(ROOT, "models", "block", "roulette")
os.makedirs(out, exist_ok=True)
export([t], os.path.join(out, "table.obj"))
export([w], os.path.join(out, "wheel.obj"))
export([s], os.path.join(out, "ball.obj"))
export([t, posed], os.path.join(out, "item.obj"))
for f in os.listdir(out):
    if f.endswith(".mtl"):
        os.remove(os.path.join(out, f))
with open(os.path.join(out, "roulette.mtl"), "w", encoding="utf-8", newline="\n") as f:
    f.write("newmtl roulette\nKd 1 1 1\nmap_Kd #t\n")

model_json(os.path.join("block", "roulette_table"), "table")
model_json(os.path.join("block", "roulette_wheel"), "wheel")
model_json(os.path.join("block", "roulette_ball"), "ball")
model_json(os.path.join("item", "roulette_table"), "item", extra={"gui_light": "side", "display": {
    "gui": {"rotation": [32, 215, 0], "translation": [2.2, -0.8, 0], "scale": [0.3, 0.3, 0.3]},
    "ground": {"translation": [0, 3, 0], "scale": [0.2, 0.2, 0.2]},
    "fixed": {"rotation": [0, 180, 0], "translation": [2.5, -2, 0], "scale": [0.3, 0.3, 0.3]},
    "thirdperson_righthand": {"rotation": [75, 45, 0], "translation": [0, 2.5, 0], "scale": [0.15, 0.15, 0.15]},
    "firstperson_righthand": {"rotation": [0, 45, 0], "translation": [0, 1, 0], "scale": [0.22, 0.22, 0.22]},
}})

for o in (t, w, s):
    co = [v.co for v in o.data.vertices]
    lo = [min(c[i] for c in co) * 16 for i in range(3)]
    hi = [max(c[i] for c in co) * 16 for i in range(3)]
    print("objet %s : %d faces, x %.2f..%.2f, hauteur %.2f..%.2f, z %.2f..%.2f" % (
        o.name, len(o.data.polygons), lo[0], hi[0], lo[2], hi[2], -hi[1], -lo[1]))

if PREVIEW:
    os.makedirs(PREVIEW, exist_ok=True)
    w.hide_render = True
    s.hide_render = True
    scene = bpy.context.scene
    scene.render.engine = "BLENDER_WORKBENCH"
    scene.display.shading.light = "STUDIO"
    scene.display.shading.color_type = "TEXTURE"
    scene.render.resolution_x, scene.render.resolution_y = 1200, 800
    scene.render.film_transparent = False
    cam = bpy.data.cameras.new("cam")
    cam.lens = 55
    camera = bpy.data.objects.new("cam", cam)
    scene.collection.objects.link(camera)
    scene.camera = camera
    views = {"avant": ((8.0, 46.0, -46.0), (8.0, 12.0, 16.0)), "dessus": ((8.0, 92.0, 15.99), (8.0, 12.0, 16.0)),
             "roue": ((L.CENTER_X, 40.0, -6.0), (L.CENTER_X, 14.0, L.CENTER_Z))}
    for name, (eye, look) in views.items():
        camera.location = mc(*eye)
        camera.rotation_euler = (mc(*look) - camera.location).to_track_quat("-Z", "Y").to_euler()
        scene.render.filepath = os.path.join(PREVIEW, name + ".png")
        bpy.ops.render.render(write_still=True)
