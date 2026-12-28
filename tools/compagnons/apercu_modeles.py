import sys, trimesh, numpy as np
from apercu import rendre, couleur_et_uv
from PIL import Image
f, sortie = sys.argv[1], sys.argv[2]
exclure = sys.argv[3].split(',') if len(sys.argv) > 3 else []
s = trimesh.load(f, force='scene')
parts = []
for node in s.graph.nodes_geometry:
    if any(e and e in node for e in exclure): continue
    T, gname = s.graph[node]
    g = s.geometry[gname].copy(); g.apply_transform(T)
    if getattr(g.visual.material, 'name', '') in ('outline','NSFW'): continue
    tex, fac = couleur_et_uv(g)
    uv = getattr(g.visual, 'uv', None)
    parts.append((np.array(g.vertices), np.array(g.faces), None if uv is None else np.array(uv), tex, fac))
ims = [rendre(parts, v, 420) for v in ('face','cote','dos')]
W = Image.new('RGB', (420*3, 420)); [W.paste(im, (i*420, 0)) for i, im in enumerate(ims)]
W.save(sortie)
