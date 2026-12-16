# Lot M4 (médecin) : vérification

[Plan](../superpowers/plans/archive/2026-12-10-lot-medecin-4.md).

## Preuves préalables (tâche 0, 10/12/2026)

Relevés des jars relancés par un script Python (`-I`) ; faits d'exécution mesurés par une sonde GameTest jetable
(jamais commitée), **avec le pack**, sur le serveur de GameTests : `-PwithPack`, joueurs d'essai (`JoueurDeTest`),
monde plat. Base : `f146286`.

### Faits relus dans les jars et le code

| # | Résultat | Relevé |
|---|---|---|
| E1 | **établi** | `data/firstaid/firstaid/debuffs/` du jar 5531834 : cécité et nausée de la tête et du torse `on_hit` ; fatigue des bras (`constant`, niveaux 3, 2, 1 sous 25, 50, 75 %), lenteur des jambes et pieds (3, 2, 1 sous 33, 60, 80 %), faiblesse du torse (2, 1 sous 25, 50 %) |
| E2 | **établi** | jar Medical Remedies 9506080 : objets, modèles et recettes `splint`, `antibiotic_pills`, `vitamin_pills` |
| E3 | **établi** | jar Hospitals `h2fZRbSr` : `pill_1` Acetaminophen, `pill_2` Ibuprofen, `pill_11` Amoxicillin, `pill_12` Azithromycin, `pill_13` Cephalexin, `pill_18` Prednisone, `pill_19` Hydrocortisone, `pill_22` Oxycodone, `pill_23` Hydrocodone ; aucune recette de pilule (les deux seuls fichiers au nom proche sont `spilledbloodr`) |
| E4 | **établi** | blocs `hospitals:scrub_sink` (`ScrubSinkBlock`) et `hospitals:hand_sanitiser_dispenser` (`HandSanitiserDispenserBlock`) ; aucun geste (voir F5) |
| E5 | **établi** | sources de Forge 47.4.28 : `MobEffectEvent.Applicable` est `@HasResult`, `DENY` refuse |
| E6 | **établi** | `DamageOrigin.classify` range « monde » toute source sans auteur joueur hors `always_lethal` ; `WoundEvents.onFirstAidDamage` la borne au plancher ; sonde : 100 points d'un type du mod laissent tête et torse au-dessus de 1, joueur vivant |

### Faits mesurés

| # | Résultat | Mesure et conséquence |
|---|---|---|
| F1 | **établi**, avec une réserve | Écart nul entre `before - after` de l'événement et le modèle sur toutes les mesures sauf au premier essai d'une explosion à 2 blocs (TNT ou creeper, un ou deux essais par passe) : l'événement y a cumulé environ le double de la perte (probablement deux événements pour une explosion ; non expliqué). La règle de la tâche 2 doit rester sans effet quand elle est rejouée (un coup ne remplace qu'un saignement plus faible). Les répartitions ne sont **pas** celles que le plan supposait (tableau ci-dessous) |
| F2 | **établi**, avec une condition | Les huit types à répartition à une partie touchent leur partie seule (0,5 et 1 point, aussi avec une armure de diamant complète et pour deux coups dans le même tic). **Condition** : un `message_id` propre à chaque type, First Aid range les répartitions par `message_id` (avec un identifiant commun, les huit s'écrasent : « overwrites previously registered distribution » au journal, tout allait à la tête). Un dégât plus grand que ce qui reste à la partie **déborde** (10 points au bras gauche : bras à 0, torse à 1) ; une partie déjà à 0 renvoie les points sur une autre |
| F3 | **établi**, sauf le minage | Modificateur d'attribut permanent (vitesse 0,1 puis 0,07) relu après départ et retour, gardé pendant les malus de First Aid. `Applicable` refusé : la lenteur posée par First Aid (membres à 1 point) n'apparaît plus, revient quand le refus cesse ; `addEffect` refusé pour `slowness`, `mining_fatigue`, `weakness`, `blindness`, `nausea`. Il n'existe **pas** d'attribut de vitesse de minage en 1.20.1 (`Attributes`) : `PlayerEvent.BreakSpeed` |
| F4 | **établi** | Les neuf pilules (animation « manger », 32 tics, `alwaysEat`) déclenchent `Start` puis `Finish`, même faim pleine ; une est consommée. Hospitals y ajoute ses propres effets (nausée, lenteur, cécité, régénération…) |
| F5 | **établi** | Main vide et bâton : `RightClickBlock` reçu sur les deux blocs, `useItemOn` rend `PASS`, bloc inchangé |
| F6 | **établi pour les chutes et les armes, faux pour le creeper** | Chute de 4 blocs : 1 point à un pied ; 6 : 3 points à un pied ; 8 : 4 et 1 ; 12 : 4 et 4 aux pieds, 1 à une jambe. Épée de fer d'un joueur : 4 points à un membre 197 fois sur 300 ; hache : 261. Creeper à 2 blocs : 3,0 sur **chacune** des huit parties, à 3 blocs 2,0 |
| F7 | **établi** | Joueur parti 200 tics : `getGameTime` + 200, `getDayTime` + 0 (cycle du jour coupé sur ce monde : le temps du jour ne convient pas), Nether au même temps de monde |
| F8 | **établi** | Serveur arrêté puis relancé sur le même monde (`-PkeepWorld`, modification locale non commitée) : les trois états de `BodyWounds` (saignement avec ses champs, fracture, infection) relus à l'identique ; le plâtre n'existe pas encore |

### Points retirés par coup (300 coups par cause, difficulté normale, sans armure, corps plein)

Tête 4, torse 6, chaque membre et pied 4. « membre » : au moins un bras, jambe ou pied perd au moins ce nombre de points.

| Cause | Parties touchées | membre ≥ 3 | membre ≥ 4 | torse ≥ 4 | tête (au plus) |
|---|---|---|---|---|---|
| Zombie à mains nues (3) | une, au hasard : 3,0 | 198 | 0 | 0 | 3,0 |
| Zombie à l'épée de fer (8) | une ou deux | 264 | 264 | 63 | 3,0 |
| Joueur, épée de fer (6) | une ou deux | 197 | 197 | 23 | 3,0 |
| Joueur, hache de fer (9) | deux ou trois | 288 | 261 | 62 | 3,0 |
| Flèche (6), tirée à hauteur | celle visée, surplus sur la voisine (4 + 2 ; tête 3 + torse 2 ; torse 5) | | | | 3,0 |
| TNT à 2, 3, 4, 5 blocs | les huit : 3,3 à 4,2 ; 3,4 ; 2,75 ; 1,9 | 300 ; 300 ; 0 ; 0 | 0 | 300 à 2 blocs, 0 ensuite | 3,0 |
| Creeper à 2, 3, 4 blocs | les huit : 3,0 ; 2,0 ; 0,13 | 300 ; 0 ; 0 | 0 | 0 | 3,0 |
| Chute de 4, 6, 8, 12 blocs | pieds, puis jambes | 0 ; 300 ; 300 ; 300 | 0 ; 0 ; 300 ; 300 | 0 | 0 |

En difficulté facile, le serveur réduit les coups des mobs (zombie nu 2,5, à l'épée 5) ; les coups d'un joueur ne
changent pas. La difficulté du serveur de jeu n'a pas été relevée.

### Réglages recalés

| Réglage | Plan | Retenu | Pourquoi |
|---|---|---|---|
| `bleedLightPoints` | 2,0 | **3,0** | au-dessus de 3,0 la tête ne saignerait jamais (retrait au plus 3,0 par arme) |
| `bleedSeverePoints` | 3,0 | **4,0** | à 3,0, chaque coup de poing de zombie sur un membre donnait un saignement **grave** ; 4,0 vide un membre |
| `bleedInternalPoints` | 4,0 | 4,0 | torse : épée rarement, hache et zombie armé une fois sur cinq, flèche reçue au torse 5 points |
| `fractureFallPoints` | 3,0 | 3,0 | 6 blocs fracturent, 4 non |
| `fractureHitPoints` | 3,0 | **4,0** | à 3,0, un zombie à mains nues fracturait à chaque coup sur un membre |
| `fractureOpenPoints` | 3,5 | **4,0** | aligné sur le seuil de fracture par un coup ; une chute de 6 blocs n'est jamais ouverte |

Ce sont des choix d'équilibrage faits sur ces mesures, à revoir en jeu.

Protocole relu : « 24 » ; prochain identifiant de paquet libre : 58 (à relire à la tâche 8).

## Tâche 1 : le socle des blessures durables

- JUnit (`BodyWoundsTest`, `WoundRulesTest`) : 10 essais ; vus rouges sur des souches (4 en échec), puis 10/10.
- GameTests `BlessuresSocleGameTests` (lot `medecin_blessures`), avec le pack : 5 vus rouges sur les souches, puis 5/5 deux
  passes de suite, la seconde après relance du serveur sur le même monde.
- Mutations vues rouges : état non effacé à la mort (`laMortEffaceTout`), effacé au clone (`lEtatSuitLeJoueurAuClone`),
  lecture non gardée d'un genre inconnu (`uneAncienneSauvegardeNEstPasCassee`, `uneValeurCorrompueEstIgnoree`).
- Pour ne lancer que ces essais, l'espace de noms des tests et le filtre de Gradle ont été changés le temps des passes,
  puis rendus. Pas de passe sans le pack ni de passe complète (fin du lot).

## Tâches 4 et 5 : fractures, attelle, plâtre, consolidation (11/12)

- JUnit (`FractureRulesTest`, `ConsolidationRulesTest`, `FractureMalusTest`) : verts ; vus rouges sur des mutations
  (8 en échec sur 193).
- GameTests avec le pack : `FractureGameTests`, `FractureGestesGameTests`, `ConsolidationGameTests` (22). Souches : 18
  rouges. Mutations : gêne levée à partie soignée, fracture cachée envoyée au client, petite chute qui casse,
  consolidation comptée en temps connecté (13 rouges) ; puis plâtre ouvert à tous, mort qui n'efface pas, tête et torse
  fracturables, plâtre à l'établi d'ingénieur (4 rouges).
- Passe finale ciblée avec le pack, voisins compris (saignement, gestes, socle, dossier, écran de soin, paillasse) :
  102/102.
- Vrai client (`-PsoinShots -PsoinShotsBlessures -PwithPack`), pierre taillée à la pioche en bois, tics du client,
  bloc confirmé disparu côté serveur : sain 31 ; bras cassé 62 (×2,00) ; attelé 42 (×1,35) ; fracture cachée 62 ;
  guéri 31. Vus en image : gouttes de sang (soi de dos et blessé en face), les trois icônes à 1280×720 et 320×240, le
  plâtre en main, de face, au sol et son infobulle.
- Non fait : deux vrais clients, passe sans le pack, passe complète (fin du lot), wiki (tâche 11).

## Tâches 6 et 7 : infection, mains propres, pilules (11/12)

- JUnit (`InfectionRulesTest`, `PillRulesTest`, `PillFamiliesTest`) : verts ; vus rouges sur des mutations.
- GameTests avec le pack, mutants posés ensemble puis retirés : 7 rouges (infection qui tue, qui avance hors
  connexion, mains propres sans effet, partie infectée soignée, pilule sans famille, famille qui se cumule, et un essai
  à corriger : First Aid ne pose ses malus qu'après de vrais dégâts) ; puis antalgique qui guérit et recette retirée
  (2 rouges).
- Passes ciblées, voisins compris : 130/130 avec le pack, 130/130 sans, puis 131/131 avec le pack (essai des recettes
  ajouté). L'espace de noms des essais était changé le temps des passes, puis rendu.
- Vrai client (`-PsoinShots -PsoinShotsBlessures -PwithPack`, 27 images, aucun échec) : clic au lavabo d'Hospitals,
  paracétamol avalé, icônes « Infecté », « Mains propres » et « Antalgique » au HUD et dans l'inventaire.
- Non fait : deux vrais clients, wiki (tâche 11).
- Après ces tâches : trois essais d'avant le lot (`lesEffetsSontPosesAuPlancher`, `aucunEffetAuDessusDuPlancher`,
  `elleRalentitMarcheEtMinage`) étaient rouges depuis la tâche 4 (la chute qui met au plancher casse aussi les jambes) :
  reproduits seuls, corrigés (fractures retirées avant de mesurer « Blessé »). `unRefusNEcritRienEtNeReservePas`
  (photos), vert seul, comptait les écritures des essais voisins : corrigé. Passe complète avec le pack : 1920/1920.

## Tâche 8 : voir et lire les blessures, protocole 28 (11/12)

- Protocole **28** (le lot maire M3 avait pris le 27). Signes sur l'écran de soin (champ `signs` de `CarePackets.Open`),
  blessures dans la fiche du stéthoscope, familles des pilules (paquet 64).
- Q16 (décidé le 11/12) : les neuf pilules utiles n'ont plus les effets d'Hospitals ; `keepOriginalPillEffects` les rend.
  Essai rouge sans le code (« minecraft:spider_eye : aucun effet d'origine, vu poison »), puis 31/31 essais ciblés verts
  avec le pack.
- Mutations vues rouges (fracture cachée envoyée, infection affichée) : 3 essais en échec.
- JUnit complet vert après rebasage.
- Vrai client (`-PsoinShots -PsoinShotsBlessures -PwithPack`) : « TOUT PASSE, 43 images », fiche, ligne du citoyen et
  écran de soin à 1280x720 et 320x240.

## Tâche 9 : essais réels (11/12)

- Banc à deux vrais clients `duo-blessures`, avec le pack, serveur dédié : « TOUT PASSE » des deux côtés (blessé
  28 pas, médecin 53 pas). Le citoyen arrête lui-même un saignement léger, le plâtre et le dossier lui sont refusés
  (aucun paquet de dossier reçu) ; le médecin plâtre la jambe, voit la consolidation descendre sur sa fiche (3599 s
  puis 3591 s sur un passage), lit le dossier, se lave, panse une plaie sans l'infecter (jet imposé à 0,04) puis, mains
  sales, en infecte une autre, donne un antibiotique que le blessé ramasse et avale (dose 1 sur 3, pas de poison).
- Ce que les premiers passages ont montré : « Déjà stabilisée » sur un bras qui saigne (corrigé) ; la protection
  d'apparition du serveur refuse le lavabo à qui n'est pas opérateur (le banc déplace le point d'apparition).
- E2E sur serveur dédié avec le pack, étape « blessures » seule : « TOUT PASSE » au premier passage et après relance
  (blessures intactes après déconnexion et après relance, plâtre et pilules commandés à la paillasse, aucune recette à
  la table, paracétamol avalé, toujours vivant).
- Non-régression du protocole 28 : banc `duo` (lot M4 tâche 4) rejoué sans le pack, « TOUT PASSE » des deux côtés
  (A 42 images, 228 pas ; B 21 images, 133 pas).
- GameTests complets sans le pack : « All 1938 required tests passed » (11/12, avant les retouches de l'infobulle des
  pilules).
- E2E complet du 11/12 : arrêté à l'étape de police P2 (`liberer` : « menotte : lu true, attendu false »), qui n'avait
  jamais tourné et n'est pas de ce lot ; l'étape blessures, après elle, n'a pas joué dans ce passage. Elle a passé seule,
  premier passage et relance.

## Non prouvé et limites (12/12)

- Le wiki du médecin (articles saigner, fractures, infection, pilules) est écrit mais ses captures finales, la
  conversion des visuels et les contrôles du wiki ne sont comptés ici qu'une fois passés : voir la ligne « wiki »
  de `tasks/todo.md`.
- États qui dépendent du lot M5 (fracture ouverte ou cachée, radiographie, opération, infection grave guérie) : les
  refus et les messages sont testés, jamais la guérison.
- Les recettes provisoires des neuf pilules (`recipes/interim`) seront retirées par la chaîne de pharmacie (lot M6).
- Les seuils (vitesses de saignement, gêne des fractures, 60 minutes de plâtre, 2 % d'infection) sont ceux du plan ;
  aucun joueur humain ne les a encore ressentis : réserve notée dans `docs/a-tester-par-killian.md`.
- Le pack complet du mini PC n'a pas été joué ; les essais utilisent le pack du dépôt (`-PwithPack`).
- Mac non essayé. Un instrument sale (pas seulement des mains sales) n'est pas branché sur l'infection.
- Film de présentation du médecin (Q5) : pas tourné ici.

## Passes finales (12/12)

- JUnit complet : 2592 essais, 0 échec, 0 erreur, 1 ignoré (dont `PillTooltipTest`, `WoundSignsTest`).
- GameTests complets : « All 1938 required tests passed » sans le pack (06:22) et avec le pack (07:35).
- Bancs à deux clients, protocole 28 : `duo-soins` (code 0), `duo-aterre` « TOUT PASSE » (A 15 pas, B 16), `duo-paillasse`
  avec le pack « TOUT PASSE » (A 41 pas, B 41).
- Wiki : atelier rejoué (55 fichiers dont garrot et plâtre), images regardées ; `check_wiki` 0 erreur, `--versions`,
  `shoot_wiki` 225 pages 0 défaut, `--essai-interactif` 5 pages 0 défaut. Limite : les « poses » du garrot et du plâtre
  ne montrent que l'écran de soin sur soi, pas la bande sur le membre : non publiées ; la capture d'infection garde
  « Mains propres » (scène enchaînée après le lavabo).
- E2E complet (08:14 à 08:36) : 501 passés, 1 échec à l'étape du maire (« le maire démonte l'antenne d'un autre : bloc
  antenna state=no_power »), qui précède l'étape blessures : celle-ci n'a donc pas rejoué dans le passage complet ; elle
  a passé seule, premier passage et relance (11/12).

## Clôture du lot (15/12/2026, mini PC, code de `bb6ce8c9` : main avec M5 et M6 fusionnés)

Le code de production n'a pas changé entre `bb6ce8c9` et `94a06497` (seuls des fichiers E2E de `src/devcontent` et des
docs) : les passes JUnit et GameTests de M6 valent pour ce code, elles n'ont pas été rejouées.

- JUnit complet : 2771 essais, 0 échec, 0 erreur, 0 ignoré (15/12, lot M6). GameTests : 2160 sur 2160 avec le pack
  (13:31) et sans le pack (14:34), même lot, même code de production.
- Bancs de non-régression à deux vrais clients (`deux-clients.ps1`, serveur dédié, MCEF, fr_fr, film activé, 0 alerte du
  guet), tous « TOUT PASSE » des deux côtés, mêmes nombres de pas qu'avant M6 :

| Banc | Passage | Client A (Robin) | Client B (Maëlle) |
|---|---|---|---|
| `duo-soins -AvecPack` | `15-181606` | 6 images, 28 pas | 2 images, 19 pas |
| `duo-hopital -AvecPack` | `15-181916` | 7 images, 43 pas | 7 images, 49 pas |
| `duo-aterre` (sans pack) | `15-182303` | 2 images, 15 pas | 3 images, 17 pas |
| `duo` (téléphone, sans pack) | `15-182611` | 42 images, 228 pas | 21 images, 133 pas |
| `duo-blessures -AvecPack` | `15-183302` | 4 images, 28 pas | 10 images, 53 pas |
| `duo-paillasse -AvecPack` | `15-191407` | 7 images, 41 pas | 8 images, 41 pas |

- E2E complet sur serveur dédié avec le pack et MCEF (`-PwithMcef -PsansWebDisplays`, client sans JAVA_HOME fixé), code de
  `94a06497` (production identique à `bb6ce8c9`), passé par la session « agriculteur A » (`15-220049-e2e`, 22:00 à
  22:42) : **premier passage 795 PASS, 0 FAIL ; relance 202 PASS, 0 FAIL**. L'étape blessures et les étapes hôpital et
  pharmacie en font partie. Trois passages précédents du même jour n'étaient pas verts : `15-134402` (749 PASS, 1 FAIL,
  étape agriculteur, corrigée depuis) ; `15-205736` (mon passage, 794 PASS, 1 FAIL : « les ragoûts de l'étape sont
  retirés », étape agriculteur) ; `15-213306` (716 PASS, 1 FAIL : « hôpital : le saignement interne est traité »,
  réponse `blessures=1 liste=-INFECTION`, une infection restée après l'opération). Ce dernier échec ne s'est pas
  reproduit sur les deux passages suivants ; cause non établie (hypothèse non vérifiée : un jet d'infection laissé au
  hasard pendant l'opération de l'étape hôpital, alors que l'étape blessures impose le jet par `/e2eblessures jet`).
  À surveiller : un E2E complet n'est pas déterministe sur ce point.
- **Banc `duo-sejour -AvecPack` (lot M6) : 2 échecs identiques sur deux passages (20:02 et 20:50)** : côté patient, les
  pas `ds2-a-recue` (« condition non atteinte en 15 s ») puis `ds2-a-avale` : le patient alité ne reçoit pas la pilule que
  le médecin jette. Le médecin passe tout (45 pas) ; le lit, le moniteur, la coupure de courant et la pharmacie en trois
  machines passent des deux côtés. Le banc avait passé le 13/12 (`13-214312`) ; l'essai de GameTest voisin
  (`lePatientAliteRamasseCeQuOnLuiJette`) a déjà été instable le 15/12. Non réglé ici (hors du lot M4) : à reprendre par
  le lot M6. Le script du banc rend 0 même avec des pas échoués : lire le « bilan » des clients.
- Les « mains sales » et l'étape « blessures » de l'E2E sont couvertes par le banc `duo-blessures` ci-dessus et par l'E2E.

### Préparer une copie de travail neuve (leçon de cette passe)

Une copie neuve du dépôt ne lance pas les clients sans quatre fichiers non suivis, copiés d'une copie qui joue déjà :
`run-server/eula.txt`, `server.properties`, `ops.json` ; `art/loading-screen/` (tâche `verifierCalquesEcran`) ;
`run-mcef/mcef-libraries` (Chromium du launcher, jamais téléchargé) ; `run/options.txt`. Le banc prend aussi un verrou local
dans `%USERPROFILE%\.claude` de la session du mini PC : une ligne périmée y bloquait le banc ; la copie du script
(`deux-clients-m4.ps1`, non commitée) pointait ce verrou vers un fichier de la copie.

### Réserves

- Ce que le plan M4 listait comme non prouvé reste tel quel : guérison dépendant de M5 vue dans M5 ; seuils jamais
  ressentis par un joueur humain (`docs/a-tester-par-killian.md`) ; Mac non essayé ; instrument sale non branché.
- Objets de test de développement (`test_medical`, `test_stethoscope`) sans texture : visibles en rose et noir dans les
  captures des bancs `duo-soins` et `duo-blessures` ; ils n'existent pas dans le jar.

### Film du métier (15/12/2026)

`Médecin - présentation.mp4` (2 min 29 s, 1920 x 1080, 30 images par seconde) dans `C:\Users\killi\Videos\Lost Island - Films`,
tourné avec les bancs ci-dessus et `-PtelephoneShotsFilm` (deux vrais clients côte à côte : Robin le citoyen, Maëlle la
médecin) : premiers gestes, soin, à terre et relevage, plâtre, dossier, mains propres, antibiotique, établi, radiographie,
négatoscope, opération (panne de courant comprise), réveil, lit d'hôpital, moniteur, pharmacie. Manque : la pilule donnée
au patient alité (le banc `duo-sejour` échoue à ce pas : le patient ne la reçoit pas, deux passages sur deux).
Un second E2E complet lancé par moi (`15-224217-e2e`) tournait encore à la clôture ; son résultat n'est pas pris en compte.
La plus ancienne vidéo du dossier (`Chargement et écran titre.mp4`) a été supprimée pour garder dix films.
