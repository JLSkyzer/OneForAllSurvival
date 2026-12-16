# Lot D de l'agriculteur : tableau de traçabilité

Chaque ligne vient du cahier ([métier d'agriculteur](../superpowers/specs/archive/2026-11-08-metier-agriculteur-design.md)). Colonnes : tâche du
[plan](../superpowers/plans/archive/2026-12-16-lot-agriculteur-d.md), preuve (J = JUnit, G = GameTest de `SerreGameTests`, E = étape E2E « serre »,
B = banc `duo-serre`), page du wiki (article `serre` du chapitre `agriculteur`), ligne de `docs/a-tester-par-killian.md` (section « Agriculteur (lot D) »).
Une case vide à la fin = lot non terminé. **État au 16/12 : rempli, noms des tests exacts ; les preuves et leurs chiffres sont dans [lot-agriculteur-d.md](lot-agriculteur-d.md).**

## Section 5, feature 31

| # | Exigence du cahier | Tâche | Preuve | Wiki | À tester |
|---|---|---|---|---|---|
| 1 | Le contrôleur de serre est une machine électrique du socle commun : réserve de FE | 2 | G `uneSerreSeFermeEtSeLit` ; J (capacité) | serre-bricolee : chapeau | AT-1 |
| 2 | … quatre états (arrêt, marche, sans courant, panne) | 2, 4 | G `ouverteSansCourantOuEnPanneRienNeChange` ; E ; captures de trois états (marche, à l'arrêt, sans courant ; l'état « en panne » n'a pas de capture) | serre-bricolee : « Une vitre cassée » et états | AT-1 |
| 3 | … usure et pannes réparées par l'ingénieur | 2, 6 | G `ouverteSansCourantOuEnPanneRienNeChange` (panne posée par `breakDown`, état FAULT, rien ne bouge) ; **la réparation au fer à souder n'est pas rejouée par le banc** : elle est celle du socle commun (essais du lot machine) | serre-bricolee : « Si ça bloque » | AT-2 |
| 4 | Volume clos dont parois et toit sont du tag `oneforallsurvival:greenhouse_glass` (verre et vitres au départ ; vitres de l'épave ajoutables) | 1, 2 | J `GreenhouseScanTest` ; G `uneSerreSeFermeEtSeLit` ; tag en données. **Écart assumé** (décision 2 de `lot-agriculteur-d.md`) : le toit exige le tag ; les parois acceptent tout bloc plein opaque, la porte, la trappe ou le portillon fermés | serre-bricolee : « Fermer un volume de verre » | AT-3 |
| 5 | Volume maximal réglable, environ 16 × 16 × 8 | 1, 2 | J (trop large, trop haut, trop de cases) ; config `greenhouseMaxWidth/MaxHeight` | serre-bricolee : chiffres | AT-3 |
| 6 | L'écran affiche si la serre est complète | 4 | G `uneVitreCasseeSeLitSurLEcran` ; E ; B | serre-bricolee : « Lire l'écran » | AT-4 |
| 7 | … sinon où se trouve l'ouverture | 1, 4 | J (goulot, ciel, dernier recours) ; G ; E ; B (vraie vitre cassée par b, lue par a) | serre-bricolee : « Lire l'écran » | AT-4 |
| 8 | Alimentée et close : double la vitesse de croissance (réglable) | 2 | G `alimenteeEtCloseLaCroissanceEstDoublee` ; J `GreenhouseGrowthTest` ; config `greenhouseGrowthMultiplier` | serre-bricolee : chiffres | AT-5 |
| 9 | Alimentée en eau potable par tuyau de Create : terres labourées humides sans source d'eau | 2 | G `leauDuTuyauGardeLaTerreHumide` (fluide sur les six faces, eau ordinaire refusée) ; J `GreenhouseWaterTest` | serre-bricolee : chiffres | AT-6 |
| 10 | Troisième débouché du dessalinisateur | 2 | G `leauDuTuyauGardeLaTerreHumide` (même fluide `POTABLE_WATER` que la sortie du dessalinisateur, accepté sur les six faces) | serre-bricolee : chiffres | AT-6 |
| 11 | Sans courant ou en panne : vitesse normale | 2 | G `ouverteSansCourantOuEnPanneRienNeChange` (compteur de croissances en plus à 0) | serre-bricolee : « Une vitre cassée » et états | AT-5 |
| 12 | Rien ne meurt, rien ne se dessèche d'un coup | 2 | G `laCoupureNeTuePersonne` ; E (cultures comptées avant et après la coupure) ; B | serre-bricolee : « Une vitre cassée » et états | AT-5 |
| 13 | Tag `greenhouse_only`, vide au départ : réserve des cultures à la serre | 3 | J (règle) ; G `ouvertATousEtReserveALaSerre` (bloc de développement) ; tag vide en données | serre-bricolee : « Si ça bloque » | AT-7 |
| 14 | Performance : liste des cultures du volume en cache | 2 | G `lePlafondParTickEtLeCache` (nombre de parcours) | — (staff) | — |
| 15 | … nombre de croissances en plus par tick plafonné | 1, 2 | J `GreenhouseGrowthTest` ; G `lePlafondParTickEtLeCache` | serre-bricolee : chiffres | AT-5 |

## Autres sections du cahier qui touchent le lot

| # | Exigence | Tâche | Preuve | Wiki | À tester |
|---|---|---|---|---|---|
| 16 | §3 : textes en français, fichier anglais de repli | 2, 4 | J `GreenhouseLangTest` (parité fr/en des clés `greenhouse`, ajouté à la passe intégrée) ; captures en français | — | AT-8 |
| 17 | §3 : recettes, listes et réglages en données (tags, config) | 2 | tags, recette JSON, config | serre-bricolee : chiffres | — |
| 18 | §3 : la serre passe par l'établi d'ingénieur comme toutes les machines | 2, 6 | G `ouvertATousEtReserveALaSerre` (aucune recette de table ; avec Create, la recette est au catalogue de l'établi d'ingénieur, 7 ingrédients, résultat 1) ; E (catalogue reçu par le réseau : 1 167 recettes) | serre-bricolee : fiche (Fabrique) | AT-9 |
| 19 | §4 : « planter sous une serre » est ouvert à tous (aucun rôle exigé) | 2 | G `ouvertATousEtReserveALaSerre` (citoyen ouvre l'écran) ; B (a, citoyen sans droits, ouvre l'écran d'un vrai clic droit) | serre-bricolee : fiche (Pose, Utilise) | AT-1 |
| 20 | §3 : les durées se comptent sur le temps du monde, la machine ne travaille que chargée | 2 | rappel : comme toute machine du socle ; relance E (état relu) | — | — |
| 21 | §7 : lancement réel obligatoire | 8 | E « serre » sur serveur dédié avec le pack et relance (18 + 3 PASS) ; B `duo-serre` à deux vrais clients (22 et 13 pas) | — | — |
| 22 | §7 : GameTest « la serre fermée double la croissance, ouverte ne fait rien, sans courant revient au normal » | 5 | G (lignes 8 et 11) | — | — |
| 23 | §7 : scénario « ouvrir une vitre et lire sa position sur l'écran » | 6 | B (b casse, a lit) | serre-bricolee : « Lire l'écran » | AT-4 |
| 24 | §7 : scénario « couper le courant pendant la croissance : aucune culture perdue » | 6 | B ; E | serre-bricolee : « Une vitre cassée » et états | AT-5 |

## « Ce qui serait un échec » (§2)

| # | Échec du cahier | Garde | Preuve |
|---|---|---|---|
| 25 | Une récolte qui pourrit sur pied, un stock qui disparaît pendant l'absence du propriétaire | la serre n'abîme rien : sans courant, ouverte ou en panne, elle ne fait que cesser d'aider | G `laCoupureNeTuePersonne`, E, B |
| 26 | Un citoyen empêché de faire pousser son blé | aucun rôle exigé ; une culture ordinaire pousse partout ; seul `greenhouse_only` (vide) réserve | G `ouvertATousEtReserveALaSerre` ; tag vide |
| 27 | Une mécanique d'entretien qui devient une corvée | réservoir de 4 000 mB, aucune action périodique, la serre travaille seule | chiffres de consommation en vérification, wiki |
| 28 | Une serre qui ressemble à une ferme verticale industrielle plutôt qu'à un abri de verre bricolé | plafond 16 × 16 × 8, toit de verre exigé, croissance x2 seulement, plafond de croissances par tick, FE modeste, pas d'étages empilés (hauteur 8) | J (toit de pierre refusé, trop haut refusé) ; G |

## Règle de conception et vérification générale

| # | Exigence | Preuve |
|---|---|---|
| 29 | Règle de conception : besoin de survie ou de communauté, fabricable avec ce qu'on trouve (bricolage, pas d'industrie moderne) | recette de table avec verre, plaques de fer, bobine, fusible, fils (comme la couveuse) ; verre et vitres du tag ; vérification d'une source en survie (G : la recette existe dans le catalogue) |
| 30 | Visuels finaux faits par Claude, dans le style bricolage | tâche 4, captures regardées aux deux tailles |
| 31 | Wiki mis à jour dans le même travail | tâche 7, `check_wiki.py` au vert |

Lignes de `docs/a-tester-par-killian.md` : AT-1 contrôleur et états ; AT-2 réparation ; AT-3 construire (verre, taille) ; AT-4 écran et ouverture ;
AT-5 croissance et coupure ; AT-6 eau par tuyau Create ; AT-7 tag `greenhouse_only` ; AT-8 textes ; AT-9 fabrication à l'établi.
