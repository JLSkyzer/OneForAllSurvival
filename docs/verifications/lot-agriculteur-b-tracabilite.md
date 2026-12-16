# Lot B de l'agriculteur : tableau de traçabilité

Une ligne par exigence du cahier (`2026-11-08-metier-agriculteur-design.md` : §4, §5 28 et 30, §7, « ce qui serait un
échec »). Colonnes : tâche du [plan](../superpowers/plans/archive/2026-12-16-lot-agriculteur-b.md), test qui la prouve, page du wiki
(`wiki/data/agriculteur.json`, article `elevage` ou `fumoir-a-bois`), ligne de `docs/a-tester-par-killian.md` (section « Agriculteur,
lot B »). Statut : rempli à la fin du lot (Prouvé, Partiel avec ce qui manque, ou Hors lot) ; voir `lot-agriculteur-b.md`.

Sigles : **JU** JUnit, **GT** GameTest (`ElevageGameTests`, `MangeoireGameTests`, `FumoirGameTests`), **E2E** étape « éleveur » seule, **BANC** mode
`duo-elevage` à deux vrais clients (Robin citoyen, Maëlle agricultrice).

## Feature 28 : mangeoires et bien-être animal

| # | Exigence du cahier | Tâche | Test | Wiki | À tester | Statut |
|---|---|---|---|---|---|---|
| 28.1 | Chaque animal d'élevage (liste configurable : poule, vache, mouton, cochon, chèvre, lapin) porte un état rassasié / normal / affamé | 1, 2 | JU `AnimalCareRulesTest` (états), GT `lAnimalAffameNeMeurtJamaisEtNePondPlus` | elevage | Animal affamé, jamais mort | Prouvé |
| 28.2 | La faim monte lentement avec le temps | 1, 2 | JU (avance du compteur), GT (compteur avancé par le tick) | elevage | Animal affamé, jamais mort | Prouvé |
| 28.3 | La mangeoire contient de la nourriture ; les animaux dans 8 blocs y mangent seuls quand ils ont faim | 3 | GT `laMangeoireNourritLesAnimauxDeSonRayon`, E2E, BANC | elevage | Mangeoire | Prouvé |
| 28.4 | Ils consomment un objet qu'ils accepteraient à la main pour se reproduire | 3 | GT `nourrirALaMainCompteCommeUnRepas` (blé oui, bœuf non), JU `laMangeoireServtUnAnimalQuiNEstPlusRassasie` ; mangeoire : `laMangeoireNourritLesAnimauxDeSonRayon` | elevage | Mangeoire | Prouvé |
| 28.5 | Elle se remplit à la main | 3 | GT, BANC (citoyen) | elevage | Mangeoire | Prouvé |
| 28.6 | Elle se remplit par trémie | 3 | GT `laTremieEtLEntonnoirRemplissentLaMangeoire` | elevage | Mangeoire (trémie, entonnoir) | Prouvé |
| 28.7 | Elle se remplit par entonnoir de Create (capacité d'objets) | 3 | GT (capacité d'objets toutes faces) ; l'entonnoir réel : non prouvé sans machine Create | elevage | Mangeoire (trémie, entonnoir) | Partiel : capacité prouvée, entonnoir Create réel non essayé |
| 28.8 | Nourrir un animal à la main compte aussi comme un repas | 2 | GT `nourrirALaMainCompteCommeUnRepas`, BANC | elevage | Mangeoire | Prouvé |
| 28.9 | Sans eau à portée (source, chaudron rempli, abreuvoir) un animal ne dépasse pas normal | 1, 2, 3 | JU `sansEauOuALEtroitOnNeDepassePasNormal`, GT `sansEauOuTropSerreOnNeDepassePasNormal` | elevage | Abreuvoir | Prouvé |
| 28.10 | L'abreuvoir se remplit au seau | 3 | GT, BANC | elevage | Abreuvoir | Prouvé |
| 28.11 | L'abreuvoir se remplit par tuyau de Create (capacité de fluide) | 3 | GT (capacité de fluide, eau seule) ; tuyau réel : non prouvé | elevage | Abreuvoir | Partiel : capacité prouvée, tuyau Create réel non essayé |
| 28.12 | Espace : au-delà de 12 animaux dans 8 blocs, aucun ne dépasse normal | 1, 2 | JU `lEspaceSeCompteAuDelaDeLaLimite`, GT (même test, 14 animaux ou plus) | elevage | Abreuvoir | Prouvé |
| 28.13 | Rassasié avec eau et espace : ponte plus fréquente | 2 | GT `unAnimalRassasieDonneUnePonteEtUneViandeDePlus` | elevage | Rassasié (eau et espace) | Prouvé |
| 28.14 | Rassasié : laine qui repousse plus vite | 2 | GT (même test, brebis tondue) | elevage | Rassasié (eau et espace) | Prouvé |
| 28.15 | Rassasié : une chance de viande en plus à l'abattage | 2 | GT (même test, abattage) | elevage | Rassasié (eau et espace) | Prouvé |
| 28.16 | Normal : comportement vanilla | 1, 2 | JU `unAnimalJamaisVuPartNormalPasAffame`, GT (animal neuf : ponte et reproduction comme en vanilla) | elevage | Animal affamé, jamais mort | Prouvé |
| 28.17 | Affamé : plus de reproduction | 2 | GT `unAnimalAffameNeSeReproduitNeSeTraitNiNePondPlus` | elevage | Animal affamé, jamais mort | Prouvé |
| 28.18 | Affamé : plus de ponte | 2 | GT `lAnimalAffameNeMeurtJamaisEtNePondPlus` | elevage | Animal affamé, jamais mort | Prouvé |
| 28.19 | Affamé : plus de repousse de laine | 2 | GT (même test que 28.17) | elevage | Animal affamé, jamais mort | Prouvé |
| 28.20 | Affamé : plus de traite | 2 | GT (même test que 28.17), BANC | elevage | Animal affamé, jamais mort | Prouvé |
| 28.21 | Un animal affamé ne meurt jamais et ne disparaît pas | 2 | GT `lAnimalAffameNeMeurtJamaisEtNePondPlus` (des jours vécus simulés), E2E (relance) | elevage | Animal affamé, jamais mort | Prouvé (GT, E2E, relance) |
| 28.22 | La faim se fige en zone déchargée | 1, 2 | JU `lAvanceNeDependQueDesTicksVecus` (la règle seule) ; la preuve réelle : E2E « éleveur » (zone retirée du chargement 30 s puis rechargée) | elevage | Animal affamé, jamais mort (zone déchargée) | Prouvé (E2E : 600 ticks déchargés, faim figée) |
| 28.23 | Tout le monde voit des signes discrets (particules, posture) | 2 | le code envoie HAPPY_VILLAGER au repas et SMOKE sur un affamé (non testé par GameTest) ; l'image : BANC (capture) ; pas de posture propre (décision de l'agent : fumée seule) | elevage | Animal affamé, jamais mort | Partiel : particules non testées par GameTest, pas de posture (décision de l'agent) |
| 28.24 | Seul l'agriculteur lit l'état exact, en visant l'animal | 2 | GT `seulUnAgriculteurLitLEtatExact`, BANC | elevage | Lecture de l'état exact | Prouvé |
| 28.25 | Le rythme tient plusieurs sessions RP avec une mangeoire pleine | 1, 3 | JU `uneMangeoirePleineTientDesSessionsEtNEstPasUneCorvee`, calcul noté dans `lot-agriculteur-b.md` | elevage | Mangeoire | Prouvé (calcul) |
| 28.26 | Actions réservées : lire l'état détaillé = agriculteur ; remplir une mangeoire, nourrir à la main = tous | 2, 3 | GT, BANC | elevage | Lecture de l'état exact | Prouvé |
| 28.27 | Données : liste des animaux, durées, rayon, plafond, valeurs en config / tags | 2 | JU `desSeuilsIncoherentsSontRefuses` (seuils) ; les valeurs de config et les tags : lus par le code des GameTests (`FarmConfig`, tag `livestock`) | elevage (« Pour le staff ») | — | Prouvé |
| 28.28 | Textes en français, anglais de repli ; visuels finaux | 3, 5 | clés lues dans `fr_fr.json` et `en_us.json` (aucun JUnit générique de clés pour ce lot), captures regardées | elevage | — | Prouvé (clés lues, captures regardées) |
| 28.29 | Établi d'agriculteur fabrique mangeoire et abreuvoir (tag `bench/farmer`) | 3 | GT `lesRecettesDuLotBPassentParLEtabli` | elevage | Mangeoire | Prouvé |

## Feature 30 : fumoir à bois

| # | Exigence du cahier | Tâche | Test | Wiki | À tester | Statut |
|---|---|---|---|---|---|---|
| 30.1 | Bloc non électrique qui brûle du bois (tag `minecraft:logs`, planches, ou liste réglable) | 4 | GT `leFumoirBruleDuBoisEtFumeSansCourantPourTous` (bûche, planches) | fumoir-a-bois | Fumoir à bois | Prouvé |
| 30.2 | Fume viande et poisson déjà cuits ou crus | 4 | GT (cru et cuit, recettes lues par le jeu) | fumoir-a-bois | Fumoir à bois | Prouvé |
| 30.3 | Quatre emplacements | 4 | GT (quatre aliments, quatre progressions) | fumoir-a-bois | Fumoir à bois | Prouvé |
| 30.4 | Lent : plusieurs minutes (réglable) | 4 | GT (durée `FarmConfig.smokeTicks()`, 6 000 par défaut) | fumoir-a-bois | Fumoir à bois | Prouvé |
| 30.5 | Produit des aliments fumés, plus nourrissants que les séchés | 4 | GT (nutrition fumé > séché, lue dans le test) | fumoir-a-bois | Fumoir à bois | Prouvé |
| 30.6 | Péremption lente pour le fumé | 4 | GT `leFumoirBruleDuBoisEtFumeSansCourantPourTous` (appartenance au tag `slow_perishable`) | fumoir-a-bois | Fumoir à bois | Prouvé |
| 30.7 | Avec du sel, le fumé-salé ne périme plus | 4 | GT `leFumeSaleNePerimeJamaisEtUnAlimentAvarieNEntrePas` (tag `non_perishable`, sel consommé) | fumoir-a-bois | Fumoir à bois | Prouvé |
| 30.8 | Ce n'est pas le fumoir vanilla (nom distinct : « Fumoir à bois ») | 4 | clé `block.oneforallsurvival.wood_smoker` distincte de la vanilla (lue dans `fr_fr.json`) | fumoir-a-bois | Fumoir à bois | Prouvé (clé lue) |
| 30.9 | Complète le séchoir : disponible quand le réseau tombe (aucun courant) | 4 | GT (aucune machine électrique, progresse sans réseau), E2E | fumoir-a-bois | Fumoir à bois | Prouvé |
| 30.10 | Dégage une fumée visible de loin comme un feu de camp | 4, 5 | GT (état allumé) ; la fumée vue : BANC (capture) | fumoir-a-bois | Fumoir à bois | Partiel : état allumé prouvé, fumée en jeu non filmée |
| 30.11 | Ouvert à tous (le fumoir est un besoin de survie) | 4 | GT (citoyen), BANC | fumoir-a-bois | Fumoir à bois | Prouvé |
| 30.12 | Recettes en données (JSON), durées, liste de bois en config | 4 | GT (recettes en JSON lues par l'établi et le fumoir) | fumoir (« Pour le staff ») | — | Prouvé |
| 30.13 | Établi d'agriculteur fabrique le fumoir | 4 | GT `lesRecettesDuLotBPassentParLEtabli` | fumoir-a-bois | Fumoir à bois | Prouvé |
| 30.14 | Trémie : le dessus insère, le dessous extrait ; contenu rendu à la casse | 4 | GT `leFumeSaleNePerimeJamaisEtUnAlimentAvarieNEntrePas` (dessus insère, dessous extrait, casse : le contenu tombe au sol) | fumoir-a-bois | — | Prouvé |
| 30.15 | §3 : « les durées se comptent sur le temps du monde… elles avancent tant que le serveur tourne, zones déchargées comprises » | 4 | **ÉCART, non prouvé** : la progression du fumoir compte les tics du bloc (`SmokerBlockEntity.tick`), donc se fige chunk déchargé, comme un four ; seule la péremption (date du monde) suit le temps du monde | fumoir-a-bois | Fumoir à bois | **À trancher** (voir `a-tester-par-killian.md`) |

## Vérification du cahier (§7) et « ce qui serait un échec »

| # | Exigence | Test | À tester | Statut |
|---|---|---|---|---|
| V.1 | GameTest : un animal affamé ne meurt pas et ne pond plus | GT `lAnimalAffameNeMeurtJamaisEtNePondPlus` | Animal affamé, jamais mort | Prouvé |
| V.2 | GameTest : la faim figée en zone déchargée | E2E « éleveur » (voir 28.22) | Animal affamé, jamais mort (zone déchargée) | Prouvé |
| V.3 | Scénario d'acceptation de l'élevage : enclos sans nourriture une session, revenir, tous vivants, affamés, repartent après remplissage | E2E « éleveur » (relance du serveur comprise), BANC | Animal affamé, jamais mort ; Mangeoire | Prouvé |
| V.4 | Compatibilité : mangeoire remplie par entonnoir de Create | GT capacité (réel : non prouvé) | Mangeoire (trémie, entonnoir) | Partiel : capacité prouvée, machine Create réelle non essayée |
| V.5 | Lancement réel obligatoire à chaque lot | E2E seule + BANC | toutes | Prouvé |
| E.1 | Échec : un animal qui meurt, une récolte qui pourrit, un stock qui disparaît pendant l'absence du propriétaire | 28.21, 28.22 (aucun code de mort ; stock de la mangeoire gardé à la relance, E2E) | Animal affamé, jamais mort | Prouvé |
| E.2 | Échec : un citoyen empêché de nourrir ses poules | 28.5, 28.8, 28.26, BANC | Mangeoire | Prouvé |
| E.2b | Échec : un stock qui disparaît à la casse de la mangeoire | GT `casserLaMangeoireRendToutLeStock` | Animal affamé, jamais mort | Prouvé |
| E.3 | Échec : un entretien quotidien qui devient une corvée | JU `uneMangeoirePleineTientDesSessionsEtNEstPasUneCorvee` (un repas par animal et par heure vécue ; mangeoire de 27 cases) | Mangeoire | Prouvé |
| E.4 | Échec : une serre industrielle | hors lot B (lot D) | — | Hors lot (lot D) |
| E.5 | Le fumoir reste disponible sans réseau | 30.9 | Fumoir à bois | Prouvé |
| E.6 | Aucune interdiction de RP codée (règle du projet) | revue : aucun refus hors la lecture exacte (réservée par le cahier) | — | Prouvé (revue) |
