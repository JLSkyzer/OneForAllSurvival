import sys, trimesh, numpy as np
for f in sys.argv[1:]:
    s = trimesh.load(f, force='scene')
    print('==', f.split('/')[-1], 'bounds', np.round(s.bounds,3).tolist())
    for node in s.graph.nodes_geometry:
        T, gname = s.graph[node]
        g = s.geometry[gname].copy(); g.apply_transform(T)
        m = g.visual.material
        tex = getattr(m,'baseColorTexture',None)
        print(f'{node[:30]:30} v={len(g.vertices):6} f={len(g.faces):6} y=[{g.bounds[0][1]:.2f},{g.bounds[1][1]:.2f}] x=[{g.bounds[0][0]:.2f},{g.bounds[1][0]:.2f}] mat={getattr(m,"name",None)} tex={None if tex is None else tex.size} alpha={getattr(m,"alphaMode",None)} cull={not getattr(m,"doubleSided",False)}')
