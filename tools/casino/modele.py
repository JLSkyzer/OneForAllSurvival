"""Outils communs aux modèles 3D du casino faits dans Blender (tables de blackjack et de dés, machine à sous).

Mêmes conventions que `roulette_blender.py` : les points sont donnés en pixels de bloc dans le repère de Minecraft (x est, y haut,
z sud, face avant au nord), 1 unité Blender = 1 bloc. Les matières sont les pastilles de la planche de la roulette
(`textures/block/roulette.png`, emplacements dans `roulette_layout.py`), pour que la salle soit d'un seul style et que l'atlas des
blocs ne grossisse pas. Un modèle peut avoir une seconde matière (`plaque`) : le feutre d'une table ou le tableau des gains.
"""
import json
import math
import os

import bmesh
import bpy
from mathutils import Vector

import roulette_layout as L

WOOD_KEY, PLATE_KEY = 0, 1


def mc(x, y, z):
    """Un point du repère de Minecraft (pixels de bloc) dans celui de Blender (blocs, Z vers le haut)."""
    return Vector((x / 16.0, -z / 16.0, y / 16.0))


def swatch_uv(name, a, b):
    """Un point (a, b) entre 0 et 1 dans la pastille de matière (coordonnées de Blender, origine en bas)."""
    col, row = L.SWATCH[name]
    return ((512 + col * 128 + 4 + a * 120) / L.ATLAS, 1.0 - (row * 128 + 4 + b * 120) / L.ATLAS)


class Builder:
    def __init__(self):
        self.bm = bmesh.new()
        self.layer = self.bm.loops.layers.uv.new("UVMap")

    def face(self, points, uvs, hint, material=WOOD_KEY):
        """Une face (points Minecraft), retournée si sa normale ne va pas du côté de `hint` (Minecraft).

        Le chargeur OBJ de Forge ne lit que quatre sommets par face : un polygone plus grand est découpé en éventail."""
        if len(points) > 4:
            for i in range(1, len(points) - 1, 2):
                coins = [0] + list(range(i, min(i + 3, len(points))))
                self.face([points[c] for c in coins], [uvs[c] for c in coins], hint, material)
            return None
        verts = [self.bm.verts.new(mc(*p)) for p in points]
        f = self.bm.faces.new(verts)
        f.material_index = material
        f.normal_update()
        if f.normal.dot(mc(*hint)) < 0:
            f.normal_flip()
        for loop in f.loops:
            loop[self.layer].uv = uvs[verts.index(loop.vert)]
        return f

    def poly(self, points, material, hint):
        """Un polygone d'une matière : la pastille est projetée selon la face, au même grain d'une pièce à l'autre."""
        axis = max(range(3), key=lambda i: abs(hint[i]))
        a, b = [i for i in range(3) if i != axis]
        # Le fil du bois suit la plus grande longueur de la face.
        span = lambda i: max(p[i] for p in points) - min(p[i] for p in points)
        if span(b) > span(a):
            a, b = b, a
        la, lb = min(p[a] for p in points), min(p[b] for p in points)
        wa, wb = max(span(a), 30.0), max(span(b), 30.0)
        uvs = [swatch_uv(material, (p[a] - la) / wa, (p[b] - lb) / wb) for p in points]
        return self.face(points, uvs, hint)

    def plate(self, points, uv01, hint):
        """Une face de la seconde matière, ses UV donnés entre 0 et 1 (origine en haut à gauche de l'image)."""
        return self.face(points, [(u, 1.0 - v) for u, v in uv01], hint, PLATE_KEY)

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
                self.poly(pts, material, hint)

    def prism(self, outline, axis, lo, hi, material, caps=("lo", "hi")):
        """Un polygone convexe extrudé le long d'un axe (0 : x, 1 : y, 2 : z), de `lo` à `hi`. `outline` : points dans les deux
        autres axes, pris dans l'ordre."""
        others = [i for i in range(3) if i != axis]

        def at(p, h):
            v = [0.0, 0.0, 0.0]
            v[others[0]], v[others[1]], v[axis] = p[0], p[1], h
            return tuple(v)

        cx = sum(p[0] for p in outline) / len(outline)
        cy = sum(p[1] for p in outline) / len(outline)
        for i, p in enumerate(outline):
            q = outline[(i + 1) % len(outline)]
            nx, ny = q[1] - p[1], p[0] - q[0]
            if nx * ((p[0] + q[0]) / 2 - cx) + ny * ((p[1] + q[1]) / 2 - cy) < 0:
                nx, ny = -nx, -ny
            hint = at((nx, ny), 0.0)
            self.poly([at(p, lo), at(q, lo), at(q, hi), at(p, hi)], material, hint)
        for name, h, sign in (("lo", lo, -1.0), ("hi", hi, 1.0)):
            if name in caps:
                hint = [0.0, 0.0, 0.0]
                hint[axis] = sign
                self.poly([at(p, h) for p in outline], material, tuple(hint))

    def lathe(self, centre, profile, segments, material, axis=1):
        """Un solide de révolution autour d'un axe (1 : vertical, 0 : x, 2 : z). `profile` = [(rayon, position sur l'axe)],
        `centre` = les deux autres coordonnées. La matière est à droite du profil parcouru (normale (dh, -dr))."""
        others = [i for i in range(3) if i != axis]
        for (r0, h0), (r1, h1) in zip(profile, profile[1:]):
            dr, dh = r1 - r0, h1 - h0
            for i in range(segments):
                a0 = 2 * math.pi * i / segments
                a1 = 2 * math.pi * (i + 1) / segments
                am = (a0 + a1) / 2

                def at(r, h, a):
                    v = [0.0, 0.0, 0.0]
                    v[others[0]] = centre[0] + r * math.sin(a)
                    v[others[1]] = centre[1] - r * math.cos(a)
                    v[axis] = h
                    return tuple(v)

                pts = [at(r0, h0, a0), at(r0, h0, a1), at(r1, h1, a1), at(r1, h1, a0)]
                u0, u1 = (i % 6) / 6.0, (i % 6 + 1) / 6.0
                t = min(1.0, math.hypot(dr, dh) / 6.0)
                uvs = [swatch_uv(material, u0, 0), swatch_uv(material, u1, 0), swatch_uv(material, u1, t),
                       swatch_uv(material, u0, t)]
                if r1 == 0:
                    pts, uvs = pts[:3], uvs[:3]
                if r0 == 0:
                    pts, uvs = [pts[0], pts[2], pts[3]], uvs[:3]
                hint = [0.0, 0.0, 0.0]
                hint[others[0]] = math.sin(am) * dh
                hint[others[1]] = -math.cos(am) * dh
                hint[axis] = -dr
                self.face(pts, uvs, tuple(hint))

    def rod(self, a, b, radius, sides, material):
        """Une tige droite d'un point à un autre."""
        a, b = Vector(a), Vector(b)
        d = (b - a).normalized()
        u = d.orthogonal().normalized()
        v = d.cross(u)
        ring = [u * math.cos(2 * math.pi * i / sides) * radius + v * math.sin(2 * math.pi * i / sides) * radius
                for i in range(sides)]
        for i in range(sides):
            j = (i + 1) % sides
            n = ring[i] + ring[j]
            self.poly([tuple(a + ring[i]), tuple(a + ring[j]), tuple(b + ring[j]), tuple(b + ring[i])], material, tuple(n))

    def make(self, name, materials):
        mesh = bpy.data.meshes.new(name)
        self.bm.to_mesh(mesh)
        self.bm.free()
        obj = bpy.data.objects.new(name, mesh)
        bpy.context.scene.collection.objects.link(obj)
        for m in materials:
            obj.data.materials.append(m)
        return obj


def material(name, texture):
    mat = bpy.data.materials.new(name)
    mat.use_nodes = True
    tex = mat.node_tree.nodes.new("ShaderNodeTexImage")
    tex.image = bpy.data.images.load(texture)
    tex.interpolation = "Closest"
    bsdf = next(n for n in mat.node_tree.nodes if n.type == "BSDF_PRINCIPLED")
    mat.node_tree.links.new(tex.outputs["Color"], bsdf.inputs["Base Color"])
    return mat


def offset_outline(outline, width):
    """Le polygone convexe rentré de `width` : intersection des côtés déplacés vers l'intérieur. Points (x, z)."""
    n = len(outline)
    cx = sum(p[0] for p in outline) / n
    cz = sum(p[1] for p in outline) / n
    lines = []
    for i in range(n):
        p, q = Vector(outline[i]), Vector(outline[(i + 1) % n])
        d = (q - p).normalized()
        normal = Vector((-d.y, d.x))
        if normal.dot(Vector((cx, cz)) - p) < 0:
            normal = -normal
        lines.append((p + normal * width, d))
    result = []
    for i in range(n):
        (p, d), (q, e) = lines[i - 1], lines[i]
        cross = d.x * e.y - d.y * e.x
        if abs(cross) < 1e-6:
            result.append((q.x, q.y))
            continue
        t = ((q.x - p.x) * e.y - (q.y - p.y) * e.x) / cross
        result.append((p.x + d.x * t, p.y + d.y * t))
    return result


def turned_legs(b, spots, material_name="noyer"):
    """Les pieds tournés de la roulette, sous un plateau à 11."""
    leg = [(0.0, 0.0), (2.0, 0.0), (2.4, 0.8), (1.5, 1.8), (1.3, 3.0), (2.1, 4.6), (2.3, 6.0), (1.6, 7.6), (1.9, 8.6),
           (2.4, 9.2), (2.4, 11.0)]
    for spot in spots:
        b.lathe(spot, leg, 10, material_name)


def table_body(b, outline):
    """Le corps commun aux tables, comme celui de la roulette : pieds tournés, ceinture à filet de laiton, plateau de bois de
    11 à 14 avec sa bande de laiton. Le dessus (le feutre) reste à poser."""
    xs, zs = [p[0] for p in outline], [p[1] for p in outline]
    x0, x1, z0, z1 = min(xs), max(xs), min(zs), max(zs)
    turned_legs(b, [(cx, cz) for cx in (x0 + 3.2, x1 - 3.2) for cz in (z0 + 3.2, z1 - 3.2)])
    b.box(x0 + 2.2, 8.2, z0 + 2.2, x1 - 2.2, 11.0, z1 - 2.2, "bois_sombre", skip=("up",))
    b.box(x0 + 1.9, 9.0, z0 + 1.9, x1 - 1.9, 9.5, z1 - 1.9, "laiton", skip=("up", "down"))
    b.prism(outline, 1, 11.0, 14.0, "bois", caps=("lo",))
    b.prism(offset_outline(outline, -0.02), 1, 12.2, 12.7, "laiton", caps=())


def rail(b, outline, width, top):
    """Le bourrelet de cuir autour du feutre (dessus à 14) : flancs de bois sombre, coussin à pans coupés. `top` : la hauteur
    du dessus du coussin selon z."""
    inner = offset_outline(outline, width)
    out_cap = offset_outline(outline, 0.4)
    in_cap = offset_outline(outline, width - 0.4)
    n = len(outline)
    for i in range(n):
        j = (i + 1) % n
        p, q = outline[i], outline[j]
        nx, nz = q[1] - p[1], p[0] - q[0]
        cx = sum(o[0] for o in outline) / n
        cz = sum(o[1] for o in outline) / n
        if nx * ((p[0] + q[0]) / 2 - cx) + nz * ((p[1] + q[1]) / 2 - cz) < 0:
            nx, nz = -nx, -nz
        length = math.hypot(nx, nz)
        nx, nz = nx / length, nz / length

        def at(point, y):
            return (point[0], y, point[1])

        def low(point):
            return top(point[1]) - 0.5

        for ring, side in ((outline, 1.0), (inner, -1.0)):
            a, c = ring[i], ring[j]
            b.poly([at(a, 14.0), at(c, 14.0), at(c, low(c)), at(a, low(a))], "bois_sombre", (nx * side, 0, nz * side))
        for ring, cap, side in ((outline, out_cap, 1.0), (inner, in_cap, -1.0)):
            a, c, d, e = ring[i], ring[j], cap[j], cap[i]
            b.poly([at(a, low(a)), at(c, low(c)), at(d, top(d[1])), at(e, top(e[1]))], "cuir", (nx * side, 1, nz * side))
        a, c, d, e = out_cap[i], out_cap[j], in_cap[j], in_cap[i]
        b.poly([at(a, top(a[1])), at(c, top(c[1])), at(d, top(d[1])), at(e, top(e[1]))], "cuir", (0, 1, 0))


def chip_stack(b, x, z, y, count, material_name, radius=0.75):
    """Une pile de jetons de décor (le râtelier de la banque)."""
    height = count * 0.3
    b.lathe((x, z), [(radius, y), (radius, y + height), (radius * 0.55, y + height)], 8, material_name)
    b.lathe((x, z), [(radius * 0.55, y + height), (0.0, y + height)], 8, "ivoire")


def export(objects, path, mtl, offset=(0.0, 0.0, 0.0)):
    """Écrit les objets en OBJ dans le repère de Minecraft ; `offset` les déplace (objet en main)."""
    bpy.ops.object.select_all(action="DESELECT")
    for o in objects:
        o.location = mc(*offset)
        o.select_set(True)
    bpy.ops.wm.obj_export(filepath=path, export_selected_objects=True, forward_axis="NEGATIVE_Z", up_axis="Y",
                          export_uv=True, export_normals=True, export_materials=True, export_triangulated_mesh=False,
                          path_mode="STRIP")
    text = open(path, encoding="utf-8").read().splitlines()
    out = [("mtllib " + mtl) if line.startswith("mtllib") else line for line in text if not line.startswith("#")]
    open(path, "w", encoding="utf-8", newline="\n").write("\n".join(out) + "\n")
    for o in objects:
        o.location = (0.0, 0.0, 0.0)


def write_mtl(folder, mtl, names):
    """Le fichier de matières : chacune pointe vers une texture nommée du modèle JSON."""
    for f in os.listdir(folder):
        if f.endswith(".mtl"):
            os.remove(os.path.join(folder, f))
    with open(os.path.join(folder, mtl), "w", encoding="utf-8", newline="\n") as f:
        for material_name, key in names:
            f.write("newmtl %s\nKd 1 1 1\nmap_Kd #%s\n" % (material_name, key))


def model_json(root, name, model, textures, extra=None):
    data = {"loader": "forge:obj", "model": "oneforallsurvival:models/block/" + model, "flip_v": True,
            "automatic_culling": False, "shade_quads": True, "ambientocclusion": False,
            "textures": dict(textures, particle=textures["t"])}
    if extra:
        data.update(extra)
    with open(os.path.join(root, "models", name + ".json"), "w", encoding="utf-8", newline="\n") as f:
        json.dump(data, f, indent=2)
        f.write("\n")


def report(obj):
    co = [v.co for v in obj.data.vertices]
    lo = [min(c[i] for c in co) * 16 for i in range(3)]
    hi = [max(c[i] for c in co) * 16 for i in range(3)]
    print("objet %s : %d faces, x %.2f..%.2f, hauteur %.2f..%.2f, z %.2f..%.2f" % (
        obj.name, len(obj.data.polygons), lo[0], hi[0], lo[2], hi[2], -hi[1], -lo[1]))


def preview(folder, views, size=(1200, 800)):
    """Des rendus d'aperçu : `views` = {nom: (oeil, visée)} en pixels de bloc."""
    os.makedirs(folder, exist_ok=True)
    scene = bpy.context.scene
    scene.render.engine = "BLENDER_WORKBENCH"
    scene.display.shading.light = "STUDIO"
    scene.display.shading.color_type = "TEXTURE"
    scene.render.resolution_x, scene.render.resolution_y = size
    cam = bpy.data.cameras.new("cam")
    cam.lens = 55
    camera = bpy.data.objects.new("cam", cam)
    scene.collection.objects.link(camera)
    scene.camera = camera
    for name, (eye, look) in views.items():
        camera.location = mc(*eye)
        camera.rotation_euler = (mc(*look) - camera.location).to_track_quat("-Z", "Y").to_euler()
        scene.render.filepath = os.path.join(folder, name + ".png")
        bpy.ops.render.render(write_still=True)
