import sys, numpy as np
from PIL import Image
from config import PERSOS, SQUELETTES
from construire import main, poids
from apercu import rendre

def rot_x(piv, th):
    c, s = np.cos(th), np.sin(th)
    R = np.array([[1, 0, 0], [0, c, -s], [0, s, c]])
    return R, np.array(piv) - R @ np.array(piv)

def pose(V, b, w0, sq, a, tete=0.0):
    cou, (hx, hy), (sx, sy), (mx, my) = sq['cou'], sq['hanche'], sq['epaule'], sq['main']
    ap, an = sq['ampli_bras']
    piv = {2: (sx, sy, 0), 3: (-sx, sy, 0), 4: (sq['jambeP'][0][0], hy, sq['jambeP'][1][0]), 5: (sq['jambeN'][0][0], hy, sq['jambeN'][1][0])}
    ang = {2: -a * 0.8 * ap, 3: a * 0.8 * an, 4: a, 5: -a}
    M = {0: (np.eye(3), np.zeros(3))}
    for i in (2, 3, 4, 5): M[i] = rot_x(piv[i], ang[i])
    M[1] = rot_x((0, cou, 0), tete)
    def app(idx):
        out = np.zeros_like(V)
        for i in range(6):
            m = idx == i
            if m.any(): out[m] = V[m] @ M[i][0].T + M[i][1]
        return out
    return w0[:, None] * app(b[:, 0]) + (1 - w0)[:, None] * app(b[:, 1])

if __name__ == '__main__':
    nom, sortie = sys.argv[1], sys.argv[2]
    P = main(nom, 'C:/Users/killi/AppData/Local/Temp/claude/9509ad0cac247e05/a54dc472-a67f-4b97-9c4b-0266c8c36327/scratchpad/sortie_comp')
    sq = SQUELETTES[nom]
    ims = []
    for a in (0.0, 0.5, -0.5):
        parts = []
        for p in P:
            b, w0 = poids(p['Vs'], p['type'], sq)
            parts.append((pose(p['Vs'], b.astype(int), w0, sq, a), p['Fs'], p['UVs'], p['tex'], np.array(p['fac'][:3])))
        ims.append(rendre(parts, 'cote', 420, echelle=420*0.9/PERSOS[nom]['hauteur']))
        ims.append(rendre(parts, 'face', 420, echelle=420*0.9/PERSOS[nom]['hauteur']))
    W = Image.new('RGB', (420*6, 420))
    for i, im in enumerate(ims): W.paste(im, (i*420, 0))
    W.save(sortie)
