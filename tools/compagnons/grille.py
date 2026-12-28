import sys, numpy as np
from PIL import Image, ImageDraw
from config import PERSOS
from normaliser import charger_perso
from apercu import rendre
nom, sortie = sys.argv[1], sys.argv[2]
cfg = PERSOS[nom]
P = charger_perso(cfg, nom)
parts = [(p['V'], p['F'], p['UV'], p['tex'], np.array(p['fac'][:3])) for p in P]
H = cfg['hauteur']
ims = []
for vue in ('face', 'cote'):
    im = rendre(parts, vue, 600, echelle=600*0.9/H)   # même échelle partout
    d = ImageDraw.Draw(im)
    for k in range(0, int(H*10)+2):                    # une ligne tous les 10 cm, étiquette tous les 20
        y = 600 - 20 - k*0.1*600*0.9/H
        d.line([(0, y), (600, y)], fill=(70, 70, 140), width=1)
        if k % 2 == 0: d.text((2, y-10), f"{k*0.1:.1f}", fill=(255, 255, 0))
    for k in range(-8, 9):
        x = 300 + k*0.1*600*0.9/H
        d.line([(x, 0), (x, 600)], fill=(70, 140, 70) if k else (200, 60, 60), width=1)
        if k % 2 == 0: d.text((x+2, 2), f"{k*0.1:.1f}", fill=(0, 255, 255))
    ims.append(im)
W = Image.new('RGB', (1200, 600)); W.paste(ims[0], (0, 0)); W.paste(ims[1], (600, 0)); W.save(sortie)
print('ok', nom)
