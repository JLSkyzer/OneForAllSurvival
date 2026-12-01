# Essai du 30/11 (jar du 28/11) : pavé dans les champs, fluidité du téléphone, devise de l'écran titre

Mesures et essais du 01/12 sur le PC de développement (Windows 11, MCEF 2.1.6, Chromium 116.0.5845.190 lu dans
`libcef.dll`). Clients lancés par `tools/minecraft/lancer.ps1`, fenêtre 1280 x 720, échelle 2, sur le second écran.

## 1. Pavé numérique dans les champs de la page

Mode `clavier` de `TelephoneShots` (`runClient -PwithMcef -PtelephoneShotsMode=clavier`), touches réelles par
`KeyboardHandler.keyPress` avec `glfwGetKeyScancode`, caractère donné comme le rappel de GLFW. Étape ajoutée : feuille
« Nouveau contact », nom tapé « é & ' è ç à », espace, « a », pavé 1 et 2 ; numéro tapé moitié au pavé, moitié à la
rangée du haut sans Maj (caractères AZERTY), un chiffre de trop effacé. Les événements reçus par la page sont relevés.

| Passe | Nom relu | Numéro relu |
|---|---|---|
| Rouge (jar d'avant, 18:53) | « é&'èçà a » (pavé perdu) | « 30'è'çè » (au lieu de 10 chiffres) |
| Verte (19:01, 19:04) | « é&'èçà a12 » | 10 chiffres, identique ; **TOUT PASSE, 57 pas** |

Cause lue dans les événements de la page (passe rouge) : la touche 1 du pavé arrive à Chromium comme `End` (code 35),
2 comme `ArrowDown`, 0 comme `Insert`, 3 comme `PageDown`… (code de balayage sans l'état du verrouillage numérique).
Après `End`, `Home` ou une flèche, aucun `keypress` : le caractère est jeté ; après `Insert` et `PageDown`, il passe.
Correction : `daa1275` (voir le cahier `2026-11-27-telephone-retours-design.md` §1). Les montants de l'appli Antenne
sont un champ dessiné par la page (pas un `input`) : leurs touches suivent la route du pavé du code, déjà vue au pavé
réel (étape « clavier-pave-code ») ; pas rejoués dans l'appli Antenne elle-même.

## 2. Fluidité du téléphone

Mode `fluidite` de `TelephoneShots`, synchro verticale et plafond coupés en mémoire, trois passes. Instruments :
`PaintLog` (chaque `onPaint` de MCEF : instant, durée de l'envoi de la texture sur le fil du rendu, surface),
instants de fin de chaque image du jeu, sonde `requestAnimationFrame` posée dans la page.

Passe A (19:10, sans argument ajouté), extraits ; chiffres de la passe 2 sauf mention :

| Fenêtre | Jeu (ms moyen / 95e c.) | Images peintes | `requestAnimationFrame` |
|---|---|---|---|
| Téléphone fermé, 10 s (passe de 19:05) | 1,74 / 3,10 | 0 | — |
| Accueil au repos, 5 s | ~1,8 à 2,7 | 0 à 1 en 5 s | — |
| Déverrouillage | 1,39 / 2,34 | une toutes les ~31 ms pendant 830 ms (25) | 31,2 par s |
| Ouverture de l'appli | 1,27 / 2,00 | toutes les ~31 ms pendant 510 ms (16) | 31,0 par s |
| Animation CSS continue, 5 s | 1,37 / 2,45 | **30,0 par s** | **30,2 par s** |

- Envoi d'une image peinte : 0,4 à 0,8 ms en moyenne, pire 2,6 ms ; chaque image est la page entière (306 x 662 =
  202 572 px), même quand seul un carré de 40 px bouge : MCEF reçoit tout le cadre comme zone sale.
- Repos : aucune image peinte une fois les animations d'entrée finies (les images vues au début du repos de l'écran
  verrouillé tombent entre 0,87 et 1,4 s après l'ouverture, fin de son animation).
- La page tient la cadence : `requestAnimationFrame` à 30 par s, images peintes toutes les ~31 ms pendant chaque
  animation (quelques écarts de 46 à 78 ms).

**Le plafond est celui de CEF, 30 images par seconde.** Preuves :

- mesure : animation CSS continue à 30,0 images peintes par s, trois passes, jeu entre 260 et 790 images par s ;
- code lu : `mcef-forge-2.1.6` (javap) ne passe à CEF aucun réglage de navigateur (`N_CreateBrowser` sans
  `CefBrowserSettings`, aucune méthode `setWindowlessFrameRate`, aucune classe ni champ `frame_rate` dans le jar) ;
  `jcef.dll` ne contient aucun symbole `WindowlessFrameRate`/`FrameRate` ; `libcef.dll` contient `SetWindowlessFrameRate`
  (API C++ que JCEF n'appelle pas) mais **pas** la chaîne `off-screen-frame-rate` (option de l'exemple cefclient, pas de
  libcef) ; défaut de CEF : `windowless_frame_rate` à 0, ramené à 30 ;
- essai (passe B, 19:15) : `CefArgsEssaiMixin` (développement seulement, `-PessaiCefArgs`) ajoute
  `--off-screen-frame-rate=60 --disable-frame-rate-limit --disable-gpu-vsync` aux arguments que `CefUtil.init` passe à
  `CefApp.startup` et `CefApp.getInstance` (vu au journal) : images peintes **30,0 / 30,8 / 29,0 par s** (inchangé),
  mais `requestAnimationFrame` passe à **1 476 à 1 782 par s** (boucle sans frein, processeur brûlé pour rien). Ces
  options valent pour tout le CEF de MCEF, donc aussi pour WebDisplays et les autres écrans web du pack : à ne pas
  poser.

Rien n'est corrigé dans la page : elle peint déjà une image par image permise. Gain possible sans autre MCEF : aucun
mesurable (le coût sur le fil du rendu est déjà inférieur à 1 ms par image). **Pour 60 images par s**, il faudrait un
MCEF dont JCEF passe `CefBrowserSettings.windowless_frame_rate` à la création du navigateur ou expose
`CefBrowserHost::SetWindowlessFrameRate` (JCEF amont a ajouté ce réglage d'après la mémoire de l'agent : non vérifié
ici, rien n'a été téléchargé). Coût attendu alors : deux fois plus d'envois de texture (estimation, non mesurée :
30 envois de ~0,6 ms de plus par seconde d'animation, soit ~18 ms par s à 1280 x 720, environ quatre fois plus pour une page en 2560 x 1440).

Non mesuré : la fenêtre de 2560 x 1440 de Killian (page plus grande ; le plafond de 30 ne dépend pas de la taille),
une carte graphique autre que celle de ce PC, l'appli Antenne et le partage de numéro.

## 3. Devise de l'écran titre

Cause : les boutons se calaient sur le rectangle du logo ; la devise est tracée dessous par `LogoEffect` (ligne de
18 px agrandie 3 fois, 48 px de l'image de référence sous le bas du logo), non comptée. `TitleLayout.sceneHeader`
couvre logo et devise ; si la colonne doit remonter à hauteur de la tête (rangée du bas sur plusieurs lignes), elle
passe à sa droite. JUnit : `laDeviseNestJamaisSousLesBoutons` (15 tailles, échelles 1 à 6, 0 à 10 boutons étrangers,
panneau Quick-Skin), rouge avant (bouton `y=487` sur la devise `y=466..539` à 2560 x 1440 échelle 1), vert après ;
`laDeviseTientDansLaLargeurDuLogo` (police du jeu, en_us et fr_fr). Commit `5bf3b03`.

Captures (`runTitleFr -PwithQuickSkin -PtitleShotsMode=panneau`, 0 échec) : avant
`run-titre/frames-panneau-apres/panneau-1920x1040-e2.png` (« Solo » sur la devise), après
`run-titre/frames-fluidite-titre/panneau-1920x1040-e2.png`, `panneau-2560x1377-e4.png`, `panneau-854x480-e2.png`.
Captures en français : la devise anglaise est plus longue mais de même hauteur, et sa largeur est gardée par le test de
la police.

## Essais d'ensemble

JUnit `test` et `earlywindowTest` : 1 444 essais, 0 échec. GameTests par le lanceur : sans le pack « All 1288 required
tests passed » (19:26), avec `-PwithPack` « All 1288 required tests passed » (19:30).

## Ce que le wiki doit changer

Rien n'a été écrit dans `wiki/` (consigne du brief). À reporter : dans la fiche du téléphone, le pavé numérique écrit
dans les champs (nom et numéro d'un contact), et la rangée du haut écrit des chiffres sans Maj dans le champ du numéro ;
l'écran titre ne change que de position (boutons sous la devise), images du titre à reprendre si elles montrent l'ancien
chevauchement ; fluidité : rien à dire au joueur (plafond de 30 images par s du navigateur, inchangé).
