import sys, numpy as np
from gltf import charger
from apercu import rendre
from PIL import Image
f, sortie = sys.argv[1], sys.argv[2]
garder = [x for x in sys.argv[3].split(',') if x] if len(sys.argv) > 3 else None
P = charger(f)
parts = []
for p in P:
    if p['mat'] in ('outline', 'NSFW'): continue
    if garder is not None and not any(g in p['noeud'] for g in garder): continue
    print(f"{p['noeud']:28} {p['mat']:20} v={len(p['V']):6} f={len(p['F']):6} tex={None if p['tex'] is None else p['tex'].size} y=[{p['V'][:,1].min():.2f},{p['V'][:,1].max():.2f}]")
    tex = None if p['tex'] is None else p['tex']
    parts.append((p['V'], p['F'], p['UV'], tex, np.array(p['fac'][:3])))
ims = [rendre(parts, v, 420) for v in ('face', 'cote', 'dos')]
W = Image.new('RGB', (420*3, 420)); [W.paste(im, (i*420, 0)) for i, im in enumerate(ims)]
W.save(sortie)
