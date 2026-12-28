"""Rendu logiciel minimal (z-buffer, texture, ombrage plat) pour contrôler les modèles sans Blender."""
import numpy as np
from PIL import Image

def couleur_et_uv(g):
    m = g.visual.material
    tex = getattr(m, 'baseColorTexture', None)
    if tex is None: tex = getattr(m, 'image', None)
    fac = getattr(m, 'baseColorFactor', None)
    if fac is None: fac = getattr(m, 'main_color', None)
    fac = np.array(fac if fac is not None else [200,200,200,255], float)[:3] / 255.0
    return tex, fac

def rendre(parts, vue, taille=512, echelle=None):
    """parts : liste de (vertices, faces, uv, tex, fac). vue : 'face','dos','cote'"""
    R = {'face': np.eye(3),
         'dos': np.array([[-1,0,0],[0,1,0],[0,0,-1]]),
         'cote': np.array([[0,0,-1],[0,1,0],[1,0,0]])}[vue]
    allv = np.vstack([p[0] for p in parts]) @ R.T
    lo, hi = allv.min(0), allv.max(0)
    s = echelle or (taille*0.9/ max(hi[1]-lo[1], hi[0]-lo[0]))
    cx = (lo[0]+hi[0])/2; cy = lo[1]
    img = np.full((taille, taille, 3), 30, np.uint8)
    zb = np.full((taille, taille), -1e9)
    for V, F, UV, tex, fac in parts:
        P = V @ R.T
        X = (P[:,0]-cx)*s + taille/2
        Y = taille - 20 - (P[:,1]-cy)*s
        Z = P[:,2]
        texa = None if tex is None else np.asarray(tex.convert('RGBA'))
        for f in F:
            a,b,c = f
            x0,x1,x2 = X[a],X[b],X[c]; y0,y1,y2 = Y[a],Y[b],Y[c]
            minx=int(max(0,min(x0,x1,x2))); maxx=int(min(taille-1,max(x0,x1,x2)))
            miny=int(max(0,min(y0,y1,y2))); maxy=int(min(taille-1,max(y0,y1,y2)))
            if maxx<minx or maxy<miny: continue
            den=(y1-y2)*(x0-x2)+(x2-x1)*(y0-y2)
            if abs(den)<1e-9: continue
            xs,ys=np.meshgrid(np.arange(minx,maxx+1)+0.5,np.arange(miny,maxy+1)+0.5)
            w0=((y1-y2)*(xs-x2)+(x2-x1)*(ys-y2))/den
            w1=((y2-y0)*(xs-x2)+(x0-x2)*(ys-y2))/den
            w2=1-w0-w1
            m=(w0>=0)&(w1>=0)&(w2>=0)
            if not m.any(): continue
            z=w0*Z[a]+w1*Z[b]+w2*Z[c]
            sub=zb[miny:maxy+1,minx:maxx+1]
            m&=z>sub
            if not m.any(): continue
            if texa is not None and UV is not None:
                u=(w0*UV[a][0]+w1*UV[b][0]+w2*UV[c][0]); v=(w0*UV[a][1]+w1*UV[b][1]+w2*UV[c][1])
                h,w=texa.shape[:2]
                px=np.clip((u%1.0)*w,0,w-1).astype(int); py=np.clip((v%1.0)*h,0,h-1).astype(int)
                tx=texa[py,px]; col=tx[...,:3]; m&=tx[...,3]>127
            else:
                col=np.broadcast_to((fac*255), (*m.shape,3))
            n=np.cross(P[b]-P[a],P[c]-P[a]); nn=np.linalg.norm(n)
            sh=0.55+0.45*abs(n[2]/nn) if nn>0 else 1
            if not m.any(): continue
            sub[m]=z[m]
            img[miny:maxy+1,minx:maxx+1][m]=np.clip(col[m]*sh,0,255).astype(np.uint8)
    return Image.fromarray(img)
