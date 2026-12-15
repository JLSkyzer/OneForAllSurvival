# Lot B de l'agriculteur : tableau de traçabilité

Une ligne par exigence du cahier (`2026-11-08-metier-agriculteur-design.md` : §4, §5 28 et 30, §7, « ce qui serait un
échec »). Colonnes : tâche du [plan](../superpowers/plans/2026-12-16-lot-agriculteur-b.md), test qui la prouve, page du wiki
(`wiki/data/agriculteur.json`, article `elevage` ou `fumoir`), ligne de `docs/a-tester-par-killian.md` (section « Agriculteur,
lot B »). Statut : à remplir à la fin du lot (jamais par politesse).

Sigles : **JU** JUnit, **GT** GameTest (`ElevageGameTests`, `FumoirGameTests`), **E2E** étape « éleveur » seule, **BANC** mode
`duo-elevage` à deux vrais clients (Robin citoyen, Maëlle agricultrice).

## Feature 28 : mangeoires et bien-être animal

| # | Exigence du cahier | Tâche | Test | Wiki | À tester |
|---|---|---|---|---|---|
| 28.1 | Chaque animal d'élevage (liste configurable : poule, vache, mouton, cochon, chèvre, lapin) porte un état rassasié / normal / affamé | 1, 2 | JU `AnimalCareRulesTest` (états), GT `lAnimalAffameNeMeurtJamaisEtNePondPlus` | elevage | élevage 1 |
| 28.2 | La faim monte lentement avec le temps | 1, 2 | JU (avance du compteur), GT (compteur avancé par le tick) | elevage | élevage 1 |
| 28.3 | La mangeoire contient de la nourriture ; les animaux dans 8 blocs y mangent seuls quand ils ont faim | 3 | GT `laMangeoireNourritLesAnimauxDeSonRayon`, E2E, BANC | elevage | élevage 2 |
| 28.4 | Ils consomment un objet qu'ils accepteraient à la main pour se reproduire | 3 | GT (blé pour la vache, pas la viande), JU | elevage | élevage 2 |
| 28.5 | Elle se remplit à la main | 3 | GT, BANC (citoyen) | elevage | élevage 2 |
| 28.6 | Elle se remplit par trémie | 3 | GT `laTremieEtLEntonnoirRemplissentLaMangeoire` | elevage | élevage 3 |
| 28.7 | Elle se remplit par entonnoir de Create (capacité d'objets) | 3 | GT (capacité d'objets toutes faces) ; l'entonnoir réel : non prouvé sans machine Create | elevage | élevage 3 |
| 28.8 | Nourrir un animal à la main compte aussi comme un repas | 2 | GT `nourrirALaMainCompteCommeUnRepas`, BANC | elevage | élevage 2 |
| 28.9 | Sans eau à portée (source, chaudron rempli, abreuvoir) un animal ne dépasse pas normal | 1, 2, 3 | JU, GT `sansEauOuTropSerreOnNeDepassePasNormal` | elevage | élevage 4 |
| 28.10 | L'abreuvoir se remplit au seau | 3 | GT, BANC | elevage | élevage 4 |
| 28.11 | L'abreuvoir se remplit par tuyau de Create (capacité de fluide) | 3 | GT (capacité de fluide, eau seule) ; tuyau réel : non prouvé | elevage | élevage 4 |
| 28.12 | Espace : au-delà de 12 animaux dans 8 blocs, aucun ne dépasse normal | 1, 2 | JU, GT (même test eau et espace) | elevage | élevage 4 |
| 28.13 | Rassasié avec eau et espace : ponte plus fréquente | 2 | GT `unAnimalRassasieDonneUnePonteEtUneViandeDePlus` | elevage | élevage 5 |
| 28.14 | Rassasié : laine qui repousse plus vite | 2 | GT (même test, brebis tondue) | elevage | élevage 5 |
| 28.15 | Rassasié : une chance de viande en plus à l'abattage | 2 | GT (même test, abattage) | elevage | élevage 5 |
| 28.16 | Normal : comportement vanilla | 1, 2 | JU (aucun bonus ni malus), GT (animal neuf ponte et se reproduit) | elevage | élevage 1 |
| 28.17 | Affamé : plus de reproduction | 2 | GT `unAnimalAffameNeSeReproduitNeSeTraitNiNePondPlus` | elevage | élevage 1 |
| 28.18 | Affamé : plus de ponte | 2 | GT `lAnimalAffameNeMeurtJamaisEtNePondPlus` | elevage | élevage 1 |
| 28.19 | Affamé : plus de repousse de laine | 2 | GT (même test que 28.17) | elevage | élevage 1 |
| 28.20 | Affamé : plus de traite | 2 | GT (même test que 28.17), BANC | elevage | élevage 1 |
| 28.21 | Un animal affamé ne meurt jamais et ne disparaît pas | 2 | GT `lAnimalAffameNeMeurtJamaisEtNePondPlus` (des jours vécus simulés), E2E (relance) | elevage | élevage 1 |
| 28.22 | La faim se fige en zone déchargée | 1, 2 | JU `lAvanceNeDependQueDesTicksVecus`, E2E (zone retirée du chargement puis rechargée) | elevage | élevage 6 |
| 28.23 | Tout le monde voit des signes discrets (particules, posture) | 2 | GT (les particules sont envoyées) ; l'image : BANC (capture) | elevage | élevage 1 |
| 28.24 | Seul l'agriculteur lit l'état exact, en visant l'animal | 2 | GT `seulUnAgriculteurLitLEtatExact`, BANC | elevage | élevage 7 |
| 28.25 | Le rythme tient plusieurs sessions RP avec une mangeoire pleine | 1, 3 | JU (une mangeoire pleine, 12 animaux : heures tenues), calcul noté dans la vérification | elevage | élevage 2 |
| 28.26 | Actions réservées : lire l'état détaillé = agriculteur ; remplir une mangeoire, nourrir à la main = tous | 2, 3 | GT, BANC | elevage | élevage 7 |
| 28.27 | Données : liste des animaux, durées, rayon, plafond, valeurs en config / tags | 2 | JU (lecture des valeurs), GT (tag) | elevage (« Pour le staff ») | — |
| 28.28 | Textes en français, anglais de repli ; visuels finaux | 3, 5 | contrôle des langues (JUnit existant des clés), captures regardées | elevage | — |
| 28.29 | Établi d'agriculteur fabrique mangeoire et abreuvoir (tag `bench/farmer`) | 3 | GT `lesRecettesDuLotBPassentParLEtabli` | elevage | élevage 2 |

## Feature 30 : fumoir à bois

| # | Exigence du cahier | Tâche | Test | Wiki | À tester |
|---|---|---|---|---|---|
| 30.1 | Bloc non électrique qui brûle du bois (tag `minecraft:logs`, planches, ou liste réglable) | 4 | GT `leFumoirBruleDuBoisEtFumeSansCourant`, JU (liste) | fumoir | fumoir 1 |
| 30.2 | Fume viande et poisson déjà cuits ou crus | 4 | GT (cru et cuit), JU (lecture des recettes) | fumoir | fumoir 1 |
| 30.3 | Quatre emplacements | 4 | GT (quatre aliments, quatre progressions) | fumoir | fumoir 1 |
| 30.4 | Lent : plusieurs minutes (réglable) | 4 | JU (durée par défaut 6 000 ticks), GT | fumoir | fumoir 1 |
| 30.5 | Produit des aliments fumés, plus nourrissants que les séchés | 4 | JU (nutrition fumé > séché), GT | fumoir | fumoir 1 |
| 30.6 | Péremption lente pour le fumé | 4 | GT (tag `slow_perishable`, tampon daté) | fumoir | fumoir 2 |
| 30.7 | Avec du sel, le fumé-salé ne périme plus | 4 | GT `leFumeSaleNePerimeJamais` (tag `non_perishable`, sel consommé) | fumoir | fumoir 2 |
| 30.8 | Ce n'est pas le fumoir vanilla (nom distinct : « Fumoir à bois ») | 4 | JU (clé de langue distincte de `block.minecraft.smoker`) | fumoir | fumoir 1 |
| 30.9 | Complète le séchoir : disponible quand le réseau tombe (aucun courant) | 4 | GT (aucune machine électrique, progresse sans réseau), E2E | fumoir | fumoir 3 |
| 30.10 | Dégage une fumée visible de loin comme un feu de camp | 4, 5 | GT (état allumé) ; la fumée vue : BANC (capture) | fumoir | fumoir 1 |
| 30.11 | Ouvert à tous (le fumoir est un besoin de survie) | 4 | GT (citoyen), BANC | fumoir | fumoir 1 |
| 30.12 | Recettes en données (JSON), durées, liste de bois en config | 4 | JU, GT | fumoir (« Pour le staff ») | — |
| 30.13 | Établi d'agriculteur fabrique le fumoir | 4 | GT `lesRecettesDuLotBPassentParLEtabli` | fumoir | fumoir 1 |
| 30.14 | Trémie : le dessus insère, le dessous extrait ; contenu rendu à la casse | 4 | GT | fumoir | — |

## Vérification du cahier (§7) et « ce qui serait un échec »

| # | Exigence | Test | À tester |
|---|---|---|---|
| V.1 | GameTest : un animal affamé ne meurt pas et ne pond plus | GT `lAnimalAffameNeMeurtJamaisEtNePondPlus` | élevage 1 |
| V.2 | GameTest : la faim figée en zone déchargée | JU + E2E (voir 28.22) | élevage 6 |
| V.3 | Scénario d'acceptation de l'élevage : enclos sans nourriture une session, revenir, tous vivants, affamés, repartent après remplissage | E2E « éleveur » (relance du serveur comprise), BANC | élevage 1 et 2 |
| V.4 | Compatibilité : mangeoire remplie par entonnoir de Create | GT capacité (réel : non prouvé) | élevage 3 |
| V.5 | Lancement réel obligatoire à chaque lot | E2E seule + BANC | toutes |
| E.1 | Échec : un animal qui meurt, une récolte qui pourrit, un stock qui disparaît pendant l'absence du propriétaire | 28.21, 28.22 (aucun code de mort ; stock de la mangeoire gardé à la relance, E2E) | élevage 1 |
| E.2 | Échec : un citoyen empêché de nourrir ses poules | 28.5, 28.8, 28.26, BANC | élevage 2 |
| E.3 | Échec : un entretien quotidien qui devient une corvée | JU 28.25 (un repas par animal et par heure vécue ; mangeoire de 27 cases) | élevage 2 |
| E.4 | Échec : une serre industrielle | hors lot B (lot D) | — |
| E.5 | Le fumoir reste disponible sans réseau | 30.9 | fumoir 3 |
| E.6 | Aucune interdiction de RP codée (règle du projet) | revue : aucun refus hors la lecture exacte (réservée par le cahier) | — |
