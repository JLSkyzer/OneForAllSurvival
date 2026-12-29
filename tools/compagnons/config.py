"""Les quatre compagnons : quelles pièces garder, de quel type, à quelle taille."""
DL = 'C:/Users/killi/Downloads/'

# type de pièce : body (tous les os), cloth (tous, jambes amorties), cape (colonne + tête), hair (tête + colonne), head (tête seule)
PERSOS = {
    'anya': dict(
        fichier=DL + 'anya_forger_spy_x_family.glb', hauteur=1.05,
        pieces={'hand_2_hand_0': 'body', 'body_2_body_0': 'cloth', 'headobject_2_headobject_0': 'head',
                'Leg_2_Leg_0': 'body', 'hair_2_hair_0': 'hair', 'face_2_face_0': 'head', 'eye_eye_0': 'head'}),
    'roxy': dict(
        fichier=DL + 'mushoku_tensei-roxy.glb', hauteur=1.62,
        pieces={'ACC_ACC_0': 'hair', 'Body_Body_0': 'body', 'Cloth_Cloth_0': 'cloth', 'Eye_Eye_0': 'head',
                'Hair_Hair_0': 'hair', 'Hat_Hat_0': 'head', 'Head_Head_0': 'head', 'Pants_Black_0': 'cloth',
                'Shoes_Shoes_0': 'body', 'Suit_Suit_0': 'cloth'}),
    'sylphiette': dict(
        fichier=DL + 'mushoku_tensei-sylphiette_greyrat.glb', hauteur=1.55,
        pieces={'Object_4': 'head', 'Object_6': 'cloth', 'Object_8': 'hair', 'Object_10': 'head', 'Object_12': 'body',
                'Object_14': 'cloth', 'Object_16': 'cape', 'Object_18': 'body', 'Object_21': 'body', 'Object_23': 'body'}),
    'rudeus': dict(
        fichier=DL + 'rudeus_greyrat_-_mushoku_tensei.glb', hauteur=1.55,
        pieces={'Object_41': 'body', 'Object_44': 'cloth', 'Object_51': 'cloth', 'Object_54': 'cloth', 'Object_48': 'head',
                'Object_38': 'hair'}),
}

# Os : pivots (x, y) en mètres après mise à l'échelle, personnage de face vers +z.
#  cou : base de la tête ; hanche : haut des jambes (x = écart de chaque jambe) ; épaule/main : de l'épaule au poignet (côté +x).
SQUELETTES = {
    'anya':       dict(cou=0.69, hanche=(0.07, 0.31), epaule=(0.13, 0.65), main=(0.17, 0.40), ampli_bras=(0.5, 0.5), tete=0.30),
    'roxy':       dict(cou=1.14, hanche=(0.07, 0.74), epaule=(0.17, 1.08), main=(0.29, 0.76), ampli_bras=(1.0, 1.0), tete=0.50),
    'sylphiette': dict(cou=1.27, hanche=(0.06, 0.62), epaule=(0.11, 1.21), main=(0.26, 0.85), ampli_bras=(0.25, 1.0), tete=0.28),
    'rudeus':     dict(cou=1.23, hanche=(0.06, 0.62), epaule=(0.14, 1.10), main=(0.30, 0.78), ampli_bras=(1.0, 0.5), tete=0.32),
}
# nombre total de triangles visé par personnage
BUDGET = 20000
