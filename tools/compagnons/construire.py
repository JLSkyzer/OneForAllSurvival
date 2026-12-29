"""Prépare un compagnon : lit le GLB, garde le personnage, simplifie, calcule les poids des os, écrit le .bin et les textures."""
import io, os, struct, sys
import numpy as np
from PIL import Image
from config import PERSOS, SQUELETTES, BUDGET
from normaliser import charger_perso

BONES = ['spine', 'head', 'armP', 'armN', 'legP', 'legN']     # indices 0..5


def dedoublonner(p):
    cen = p['V'][p['F']].mean(1)
    _, idx = np.unique(np.round(cen * 3000).astype(np.int64), axis=0, return_index=True)
    keep = np.zeros(len(p['F']), bool); keep[idx] = True
    p['F'] = p['F'][keep]


def normales(V, F):
    n = np.zeros_like(V)
    fn = np.cross(V[F[:, 1]] - V[F[:, 0]], V[F[:, 2]] - V[F[:, 0]])
    for k in range(3): np.add.at(n, F[:, k], fn)
    l = np.linalg.norm(n, axis=1, keepdims=True); l[l == 0] = 1
    return n / l


def grouper(V, UV, F, cell, uvq, dom):
    uvk = np.floor(UV * uvq).astype(np.int64) if UV is not None else np.zeros((len(V), 2), np.int64)
    key = np.c_[np.floor(V / cell).astype(np.int64), uvk, dom]   # jamais deux os dans le même groupe
    _, inv = np.unique(key, axis=0, return_inverse=True); inv = inv.ravel()
    n = inv.max() + 1
    cnt = np.bincount(inv, minlength=n).astype(float)
    NV = np.zeros((n, 3)); np.add.at(NV, inv, V); NV /= cnt[:, None]
    NUV = None
    if UV is not None:
        NUV = np.zeros((n, 2)); np.add.at(NUV, inv, UV); NUV /= cnt[:, None]
    NF = inv[F]
    ok = (NF[:, 0] != NF[:, 1]) & (NF[:, 1] != NF[:, 2]) & (NF[:, 0] != NF[:, 2])
    NF = NF[ok]
    return NV, NUV, NF


def simplifier(p, cible, sq):
    V, UV, F = p['V'], p['UV'], p['F']
    if len(F) <= cible: return V, UV, F
    dom = poids(V, p['type'], sq)[0][:, 0].astype(np.int64)
    lo, hi = 0.0005, 0.12
    best = grouper(V, UV, F, hi, 32, dom)
    for _ in range(14):
        mid = (lo * hi) ** 0.5
        r = grouper(V, UV, F, mid, 32, dom)
        if len(r[2]) > cible: lo = mid
        else: hi = mid; best = r
    return best


def jambes_auto(P, sq):
    """Axe 3D de chaque jambe, mesuré sur les sommets du corps sous la hanche (2-moyennes en (x, z) par tranche, suivies de bas en haut)."""
    hy = sq['hanche'][1]
    pts = np.vstack([p['V'] for p in P if p['type'] == 'body'])
    pts = pts[(pts[:, 1] < hy - 0.10) & (np.abs(pts[:, 0]) < 0.30)]
    bords = np.linspace(0.03, hy - 0.10, 7)
    suivi = []          # [(y, centreP(x,z), centreN(x,z))]
    prec = None
    for lo, hi in zip(bords[:-1], bords[1:]):
        q = pts[(pts[:, 1] >= lo) & (pts[:, 1] < hi)][:, [0, 2]]
        if len(q) < 20: continue
        if prec is None:
            a_, b_ = q[q[:, 0].argmax()], q[q[:, 0].argmin()]        # P = côté +x en bas
        else:
            a_, b_ = prec
        for _ in range(15):
            m = np.linalg.norm(q - a_, axis=1) < np.linalg.norm(q - b_, axis=1)
            if m.all() or (~m).all(): break
            a_, b_ = q[m].mean(0), q[~m].mean(0)
        prec = (a_, b_)
        suivi.append(((lo + hi) / 2, a_, b_))
    def droite(idx):
        y = np.array([s[0] for s in suivi])
        out = []
        for ax in (0, 1):
            v = np.array([s[idx][ax] for s in suivi])
            k, o = np.polyfit(y, v, 1)
            out.append((float(k * hy + o), float(k * 0.02 + o)))   # valeur en haut (hanche), en bas (pied)
        return out          # [(x_haut, x_bas), (z_haut, z_bas)]
    sq['jambeP'], sq['jambeN'] = droite(1), droite(2)
    return sq['jambeP'], sq['jambeN']


def poids(V, typ, sq):
    cou, (hx, hy), (sx, sy), (mx, my) = sq['cou'], sq['hanche'], sq['epaule'], sq['main']
    haut = sq.get('tete', 0.3) + cou
    segs = {   # os -> (a, b, rayon)
        0: (np.array([0, hy, 0.]), np.array([0, cou, 0.]), 0.16),
        1: (np.array([0, cou, 0.]), np.array([0, cou + sq.get('tete', 0.3), 0.]), 0.13),
        2: (np.array([sx, sy, 0.]), np.array([mx, my, 0.]), 0.045),
        3: (np.array([-sx, sy, 0.]), np.array([-mx, my, 0.]), 0.045),
        4: (np.array([sq['jambeP'][0][0], hy, sq['jambeP'][1][0]]), np.array([sq['jambeP'][0][1], 0.0, sq['jambeP'][1][1]]), 0.03),
        5: (np.array([sq['jambeN'][0][0], hy, sq['jambeN'][1][0]]), np.array([sq['jambeN'][0][1], 0.0, sq['jambeN'][1][1]]), 0.03),
    }
    D = np.zeros((len(V), 6))
    for i, (a, b, r) in segs.items():
        # os du haut du corps : distance en x,y (z ignoré, les bras peuvent partir vers l'avant) ; jambes : en 3D
        sl = slice(0, 3) if i >= 4 else slice(0, 2)
        ab = (b - a)[sl]; ap = V[:, sl] - a[sl]
        t = np.clip((ap @ ab) / (ab @ ab), 0, 1)
        d = np.linalg.norm(ap - t[:, None] * ab, axis=1)
        D[:, i] = np.maximum(d - r, 0)
    W = 1.0 / (D + 0.008) ** 4
    mult = np.ones(6)
    if typ == 'head': mult[:] = 0; mult[1] = 1
    elif typ == 'hair': mult[[2, 3, 4, 5]] = 0
    elif typ == 'cape': mult[[2, 3]] = 0; mult[[4, 5]] = 0.12
    elif typ == 'cloth': mult[[4, 5]] = 0.4
    W = W * mult
    if typ == 'body':      # sous la hanche, le corps n'appartient qu'aux jambes
        bas = V[:, 1] < hy - 0.12
        W[np.ix_(bas, [0, 1, 2, 3])] = 0
    top = np.argsort(-W, axis=1)[:, :2]
    w = np.take_along_axis(W, top, axis=1)
    s = w.sum(1, keepdims=True); s[s == 0] = 1
    w = w / s
    return top.astype(np.uint8), w[:, 0].astype(np.float32)


def ecrire(nom, parts, sq, hauteur, sortie_bin, dossier_tex):
    os.makedirs(dossier_tex, exist_ok=True)
    cou, (hx, hy), (sx, sy), (mx, my) = sq['cou'], sq['hanche'], sq['epaule'], sq['main']
    out = io.BytesIO()
    out.write(b'OFAC'); out.write(struct.pack('>If', 1, hauteur))
    pivots = [(0, hy, 0), (0, cou, 0), (sx, sy, 0), (-sx, sy, 0), (sq['jambeP'][0][0], hy, sq['jambeP'][1][0]), (sq['jambeN'][0][0], hy, sq['jambeN'][1][0])]
    for pv in pivots: out.write(struct.pack('>fff', *pv))
    out.write(struct.pack('>ff', *sq['ampli_bras']))
    out.write(struct.pack('>I', len(parts)))
    vus = {}
    for k, p in enumerate(parts):
        tex = p['tex']
        if tex is None:
            c = tuple(int(255 * x) for x in p['fac'][:3]) + (255,)
            tex = Image.new('RGBA', (4, 4), c)
        cle = id(p['tex']) if p['tex'] is not None else ('c', p['fac'][:3].__repr__())
        if cle not in vus:
            nomtex = f'{nom}_{len(vus)}'
            t = tex.copy()
            if max(t.size) > 1024: t = t.resize((1024, 1024), Image.LANCZOS)
            t.save(os.path.join(dossier_tex, nomtex + '.png'), optimize=True)
            vus[cle] = nomtex
        V, UV, F = p['Vs'], p['UVs'], p['Fs']
        N = normales(V, F)
        b, w0 = poids(V, p['type'], sq)
        nm = p['nom'].encode()
        out.write(struct.pack('>H', len(nm)) + nm)
        tn = vus[cle].encode(); out.write(struct.pack('>H', len(tn)) + tn)
        out.write(struct.pack('>III', len(V), len(F), 0))
        UVx = UV if UV is not None else np.zeros((len(V), 2))
        UVx = np.c_[UVx[:, 0], UVx[:, 1]]
        out.write(np.c_[V, N, UVx].astype('>f4').tobytes())
        out.write(b.astype(np.uint8).tobytes()); out.write(w0.astype('>f4').tobytes())
        out.write(F.astype('>i4').tobytes())
    os.makedirs(os.path.dirname(sortie_bin), exist_ok=True)
    open(sortie_bin, 'wb').write(out.getvalue())
    return len(out.getvalue()), len(vus)


def main(nom, racine):
    cfg, sq = PERSOS[nom], SQUELETTES[nom]
    P = charger_perso(cfg, nom)
    for p in P: dedoublonner(p)
    jp, jn = jambes_auto(P, sq)
    print('jambes (haut, bas) +x', np.round(jp, 3).tolist(), '-x', np.round(jn, 3).tolist())
    tot = sum(len(p['F']) for p in P)
    poidsp = np.array([len(p['F']) ** 0.5 * (2.0 if p['type'] == 'head' else 1.0) for p in P]); poidsp = poidsp / poidsp.sum()
    for p, w in zip(P, poidsp):
        p['Vs'], p['UVs'], p['Fs'] = simplifier(p, max(300, int(BUDGET * w)), sq)
        if p['type'] in ('body', 'cloth'):      # aucun triangle ne relie les deux jambes (il s'étirerait à chaque pas)
            d = poids(p['Vs'], p['type'], sq)[0][:, 0]
            jam = d[p['Fs']]
            croise = ((jam == 4) | (jam == 5)).all(1) & (jam.min(1) != jam.max(1))
            p['Fs'] = p['Fs'][~croise]
    n = sum(len(p['Fs']) for p in P)
    taille, nt = ecrire(nom, P, sq, cfg['hauteur'], f'{racine}/assets/oneforallsurvival/compagnons/{nom}.bin',
                        f'{racine}/assets/oneforallsurvival/textures/entity/compagnon')
    print(nom, 'triangles', tot, '->', n, '| .bin', taille // 1024, 'Ko |', nt, 'textures')
    return P


if __name__ == '__main__':
    main(sys.argv[1], sys.argv[2])
