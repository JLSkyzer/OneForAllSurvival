"""Lecteur glTF/GLB minimal : une liste de pièces (sommets en monde, normales, UV, faces, matériau avec texture)."""
import io, json, struct
import numpy as np
from PIL import Image

_NB = {'SCALAR': 1, 'VEC2': 2, 'VEC3': 3, 'VEC4': 4, 'MAT4': 16}
_DT = {5120: np.int8, 5121: np.uint8, 5122: np.int16, 5123: np.uint16, 5125: np.uint32, 5126: np.float32}


def _quat(q):
    x, y, z, w = q
    return np.array([[1-2*(y*y+z*z), 2*(x*y-z*w), 2*(x*z+y*w), 0],
                     [2*(x*y+z*w), 1-2*(x*x+z*z), 2*(y*z-x*w), 0],
                     [2*(x*z-y*w), 2*(y*z+x*w), 1-2*(x*x+y*y), 0], [0, 0, 0, 1]])


def charger(chemin):
    d = open(chemin, 'rb').read()
    lj = struct.unpack('<I', d[12:16])[0]
    j = json.loads(d[20:20+lj])
    off = 20 + lj
    lb = struct.unpack('<I', d[off:off+4])[0]
    binb = d[off+8:off+8+lb]

    def vue(i):
        bv = j['bufferViews'][i]
        return binb[bv.get('byteOffset', 0): bv.get('byteOffset', 0) + bv['byteLength']], bv.get('byteStride')

    def acces(i):
        a = j['accessors'][i]
        data, stride = vue(a['bufferView'])
        n = _NB[a['type']]
        dt = np.dtype(_DT[a['componentType']])
        stride = stride or n * dt.itemsize
        off = a.get('byteOffset', 0)
        arr = np.ndarray((a['count'], n), dtype=dt, buffer=data, offset=off, strides=(stride, dt.itemsize))
        arr = np.array(arr)
        if a.get('normalized'):
            arr = arr.astype(np.float32) / np.iinfo(dt).max
        return arr

    images = {}

    def image(i):
        if i not in images:
            im = j['images'][i]
            raw = vue(im['bufferView'])[0]
            images[i] = Image.open(io.BytesIO(raw)).convert('RGBA')
        return images[i]

    def monde(ni, parent, out):
        n = j['nodes'][ni]
        if 'matrix' in n:
            M = np.array(n['matrix']).reshape(4, 4).T
        else:
            M = np.eye(4)
            if 'scale' in n: M = np.diag([*n['scale'], 1.0])
            if 'rotation' in n: M = _quat(n['rotation']) @ M
            if 'translation' in n: M[:3, 3] += n['translation']
        W = parent @ M
        out.append((ni, W))
        for c in n.get('children', []): monde(c, W, out)

    noeuds = []
    for r in j['scenes'][j.get('scene', 0)]['nodes']: monde(r, np.eye(4), noeuds)
    pieces = []
    for ni, W in noeuds:
        n = j['nodes'][ni]
        if 'mesh' not in n: continue
        for p in j['meshes'][n['mesh']]['primitives']:
            if p.get('mode', 4) != 4: continue
            V = acces(p['attributes']['POSITION']).astype(float)
            V = (np.c_[V, np.ones(len(V))] @ W.T)[:, :3]
            N = acces(p['attributes']['NORMAL']).astype(float) if 'NORMAL' in p['attributes'] else None
            if N is not None: N = N @ np.linalg.inv(W[:3, :3])
            UV = acces(p['attributes']['TEXCOORD_0']).astype(float) if 'TEXCOORD_0' in p['attributes'] else None
            F = acces(p['indices']).reshape(-1, 3).astype(np.int64)
            mat = j['materials'][p['material']] if 'material' in p else {}
            pbr = mat.get('pbrMetallicRoughness', {})
            tex = None
            if 'baseColorTexture' in pbr:
                tex = image(j['textures'][pbr['baseColorTexture']['index']]['source'])
            elif 'emissiveTexture' in mat:
                tex = image(j['textures'][mat['emissiveTexture']['index']]['source'])
            elif 'KHR_materials_pbrSpecularGlossiness' in mat.get('extensions', {}):
                dt = mat['extensions']['KHR_materials_pbrSpecularGlossiness'].get('diffuseTexture')
                if dt: tex = image(j['textures'][dt['index']]['source'])
            if tex is not None and mat.get('alphaMode', 'OPAQUE') == 'OPAQUE':
                tex = tex.copy(); tex.putalpha(255)       # un matériau opaque ignore le canal alpha de sa texture
            fac = pbr.get('baseColorFactor', [1, 1, 1, 1])
            pieces.append(dict(noeud=n.get('name', ''), chemin=ni, mat=mat.get('name', ''), V=V, N=N, UV=UV, F=F, tex=tex,
                               fac=fac, alpha=mat.get('alphaMode', 'OPAQUE'), double=mat.get('doubleSided', False)))
    return pieces
