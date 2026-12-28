import numpy as np
from gltf import charger
from scipy.sparse import coo_matrix
from scipy.sparse.csgraph import connected_components

def composantes(V, F):
    key = np.round(V, 4); _, inv = np.unique(key, axis=0, return_inverse=True); inv = inv.ravel()
    e = np.r_[F[:, [0, 1]], F[:, [1, 2]]]
    n = inv.max() + 1
    g = coo_matrix((np.ones(len(e)), (inv[e[:, 0]], inv[e[:, 1]])), shape=(n, n))
    k, lab = connected_components(g, directed=False)
    return k, lab[inv[F[:, 0]]]

def sous_maillage(p, masque_faces):
    F = p['F'][masque_faces]
    used = np.unique(F)
    remap = -np.ones(len(p['V']), int); remap[used] = np.arange(len(used))
    q = dict(p); q['V'] = p['V'][used]; q['N'] = None if p['N'] is None else p['N'][used]
    q['UV'] = None if p['UV'] is None else p['UV'][used]; q['F'] = remap[F]
    return q

def charger_perso(cfg, nom):
    out = []
    for p in charger(cfg['fichier']):
        if p['noeud'] not in cfg['pieces']: continue
        p = dict(p); p['type'] = cfg['pieces'][p['noeud']]
        if nom == 'rudeus' and p['noeud'] == 'Object_38':      # cheveux seulement : on retire le bâton et la planète
            k, fl = composantes(p['V'], p['F'])
            keep = np.zeros(len(p['F']), bool)
            for c in range(k):
                ff = p['F'][fl == c]
                if p['V'][ff.ravel(), 0].min() < 1.5 and p['V'][ff.ravel(), 1].min() > 13.0: keep |= (fl == c)
            p = sous_maillage(p, keep) | {'type': 'hair'} if False else {**sous_maillage(p, keep), 'type': 'hair'}
        p['nom'] = p['noeud']
        out.append(p)
    allv = np.vstack([p['V'] for p in out])
    ymin, ymax = allv[:, 1].min(), allv[:, 1].max()
    s = cfg['hauteur'] / (ymax - ymin)
    # centre horizontal : moyenne des sommets bas (pieds) pour poser le personnage
    pieds = allv[allv[:, 1] < ymin + 0.08 * (ymax - ymin)]
    cx, cz = (pieds[:, 0].min() + pieds[:, 0].max()) / 2, (pieds[:, 2].min() + pieds[:, 2].max()) / 2
    for p in out:
        p['V'] = (p['V'] - np.array([cx, ymin, cz])) * s
    return out
