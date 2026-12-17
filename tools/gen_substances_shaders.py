"""Chaînes de post-production des substances. Depuis la racine du dépôt."""
from gen_substances_s1 import RES, out

A = f"{RES}/assets/oneforallsurvival/shaders"


def chain(name, passes):
    """Chaque passe lit l'écran et écrit dans swap, puis swap revient à l'écran."""
    listed = []
    for program, uniforms in passes:
        one = {"name": program, "intarget": "minecraft:main", "outtarget": "swap"}
        if uniforms:
            one["uniforms"] = [{"name": k, "values": v} for k, v in uniforms.items()]
        listed += [one, {"name": "blit", "intarget": "swap", "outtarget": "minecraft:main"}]
    out(f"{A}/post/{name}.json", {"targets": ["swap"], "passes": listed})


EDGES = "oneforallsurvival:drunk_edges"
WOBBLE = ("wobble", None)
COLORS = ("color_convolve", {"Saturation": [1.7]})

chain("drunk", [(EDGES, {"Radius": [5.0]})])
chain("drunk_heavy", [(EDGES, {"Radius": [11.0]})])
chain("dream", [WOBBLE, COLORS])
chain("dream_drunk", [WOBBLE, COLORS, (EDGES, {"Radius": [7.0]})])
out(f"{A}/program/drunk_edges.json", {
    "blend": {"func": "add", "srcrgb": "one", "dstrgb": "zero"},
    "vertex": "sobel", "fragment": "oneforallsurvival:drunk_edges", "attributes": ["Position"],
    "samplers": [{"name": "DiffuseSampler"}],
    "uniforms": [
        {"name": "ProjMat", "type": "matrix4x4", "count": 16,
         "values": [1.0, 0.0, 0.0, 0.0, 0.0, 1.0, 0.0, 0.0, 0.0, 0.0, 1.0, 0.0, 0.0, 0.0, 0.0, 1.0]},
        {"name": "InSize", "type": "float", "count": 2, "values": [1.0, 1.0]},
        {"name": "OutSize", "type": "float", "count": 2, "values": [1.0, 1.0]},
        {"name": "BlurDir", "type": "float", "count": 2, "values": [1.0, 1.0]},
        {"name": "Radius", "type": "float", "count": 1, "values": [5.0]}]})
