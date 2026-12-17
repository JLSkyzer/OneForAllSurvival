"""Cotes partagées par la texture et le modèle 3D de la roulette (lot C3), en pixels de bloc (1/16).

Repère : x vers l'est, y vers le haut, z vers le sud (l'avant de la table, face au joueur qui pose, est -z). Les angles se
comptent dans le sens des aiguilles d'une montre vu d'en haut, 0 vers l'avant. Ces cotes sont celles de
`casino/roulette/RouletteWheel.java` (axe, rayons et hauteurs de la bille) : les changer ensemble.
"""
ORDER = [0, 32, 15, 19, 4, 21, 2, 25, 17, 34, 6, 27, 13, 36, 11, 30, 8, 23, 10, 5, 24, 16, 33, 1, 20, 14, 31, 9, 22, 18,
         29, 7, 28, 12, 35, 3, 26]
RED = {1, 3, 5, 7, 9, 12, 14, 16, 18, 19, 21, 23, 25, 27, 30, 32, 34, 36}

CENTER_X = 19.2   # axe de la roue, depuis le coin du bloc principal
CENTER_Z = 16.0
ROTOR_R = 8.0     # rayon de la partie qui tourne
NUMBERS_OUT = 7.75
NUMBERS_IN = 6.3
POCKETS_IN = 4.3

ATLAS = 1024
DISC = (0, 0, 512, 512)          # le dessus de la roue, vu de dessus
MAT = (0, 512, 768, 512)         # le tapis (x, y, largeur, hauteur) : toute la table, 16 texels par pixel de bloc
# Pastilles de matière (colonne, ligne) de 128 x 128 à partir de (512, 0)
SWATCH = {"bois": (0, 0), "bois_sombre": (1, 0), "laiton": (2, 0), "chrome": (3, 0), "ivoire": (0, 1),
          "tapis": (1, 1), "cuir": (2, 1), "noir": (3, 1), "noyer": (0, 2), "placage": (1, 2),
          # La machine à sous : laque rouge et fond bleu nuit du fronton.
          "laque": (2, 2), "nuit": (3, 2)}
# Le tableau de mise, en pixels de bloc. La cuve de la roue monte au-dessus du tapis et va jusqu'à x = CENTER_X - BOWL_R :
# vu de biais, son rebord cache ce qui la touche. Le 0 commence donc à distance d'elle, et la dernière colonne s'arrête
# avant la bande de cuir (x = -14,2).
BOWL_R = 11.0
LAYOUT_X = 4.5    # bord du 0 du côté de la roue
ZERO_W = 32       # largeur de la case du 0, en texels
CELL_W = 20       # largeur d'un numéro, en texels
FAR_Z = 27.0      # bord du fond du tableau
CELL_D = 3.5      # profondeur d'un numéro
DOZEN_D = 4.0     # profondeur d'une douzaine
SIMPLE_D = 5.0    # profondeur d'une mise simple
# Ces cotes du tableau sont aussi celles de casino/roulette/RouletteCloth.java (là où les jetons se posent) : un test compare.
SCALE = 2         # la planche est dessinée à SCALE fois ATLAS : 32 texels par pixel de bloc
TABLE_X = (-16.0, 32.0)
TABLE_Z = (0.0, 32.0)
