# Lot P5 : tableau de traçabilité (cahier du policier, features 64, 65, 66)

Une ligne par exigence du cahier (`docs/superpowers/specs/2026-11-08-metier-policier-design.md`) : chaque phrase de « ce que
ça fait », chaque cas de la section 7, chaque « échec » de la section 2, plus les points de §3, §4 et §8 qui touchent ce lot.
**Une case vide à la fin = lot non terminé.** Abréviations : JU = JUnit ; GT = GameTest ; E2E = étape E2E « police » seule ;
BANC = banc à deux vrais clients `duo-cambriolage` ; W = article du wiki ; T = ligne de `docs/a-tester-par-killian.md`
(section « Police (lot P5) »).

Les cases se remplissent avec les **noms réels** à la fin de chaque tâche ; une case marquée « à faire » est encore ouverte.

## 64. Appel à l'aide

| # | Exigence du cahier | Tâche | Test qui la prouve | W | T |
|---|---|---|---|---|---|
| 64.1 | Le sifflet est fabriqué à l'établi de policier | 2 | GT `AlerteVilleGameTests.leSifflet…` (recette dans le catalogue de l'établi de policier, tag `bench/police`) | `appel-a-l-aide` | P5-1 |
| 64.2 | « distribué ou vendu aux habitants » : un habitant sans rôle peut souffler | 2 | GT `AlerteVilleGameTests` (citoyen) | `appel-a-l-aide` | P5-1 |
| 64.3 | Déclenche une alerte avec repère pour les policiers connectés | 1, 2 | GT `AlerteVilleGameTests` ; BANC (repère vu à l'écran du policier) ; E2E | `appel-a-l-aide` | P5-1 |
| 64.4 | Nom de l'appelant et distance | 1, 2 | JU `AlertRulesTest` (texte, direction) ; GT (ligne de chat) ; BANC | `appel-a-l-aide` | P5-1 |
| 64.5 | Un délai entre deux appels évite les abus | 2 | JU `AlertRulesTest.delai…` ; GT `AlerteVilleGameTests.leDelai…` | `appel-a-l-aide` | P5-2 |
| 64.6 | Chaque appel s'inscrit au journal | 2 | GT `AlerteVilleGameTests` (ligne `WHISTLE`) ; E2E (journal) | `appel-a-l-aide` | P5-3 |
| 64.7 | Le policier qui répond clôt l'alerte pour les autres | 1 | GT `AlerteVilleGameTests.repondreClotPourTous` ; BANC | `appel-a-l-aide` | P5-4 |
| 64.8 | Ne pas dire au joueur masqué son nom (§ « inconnu masqué », règle du mod) | 1 | GT `AlerteVilleGameTests.unAppelantMasque…` | `appel-a-l-aide` | P5-1 |
| 64.9 | §3 : « Notification avec repère (médecin, 38), à mettre en commun » : écrite une fois, servie aux deux métiers | 1, 3 | GT `AlerteVilleGameTests.lePaquetDuMedecinNeBouge…` + `DoctorAlerts` inchangé (GT du lot M2 relancés : `ATerre*`) ; GT appel au 15 | `appel-a-l-aide` | P5-5 |
| 64.10 | §4 : alerte « visible d'eux seuls jusqu'à ce que l'alerte soit close ou expire » | 1 | JU `AlertRulesTest.expire…` ; GT (expiration, nettoyage client) ; BANC (colonne et icône) | `appel-a-l-aide` | P5-4 |
| 64.11 | §4 (plan P1) : branchée sur les urgences 17 et 15 du téléphone | 3 | GT `AlerteVilleGameTests.unAppelAu17…` | `appel-a-l-aide` | P5-5 |

## 65. Alarmes reliées

| # | Exigence du cahier | Tâche | Test qui la prouve | W | T |
|---|---|---|---|---|---|
| 65.1 | Le transmetteur est un bloc électrique qui reçoit un signal de redstone | 4 | GT `AlarmeGameTests.unSignalDeRedstone…` | `alarmes-reliees` | P5-6 |
| 65.2 | Sans usure, comme le compteur : une alarme ne tombe pas en panne par hasard | 4 | GT `AlarmeGameTests.sansUsure` (des milliers de tics sous courant : état et panne inchangés) ; JU `AlarmRulesTest` | `alarmes-reliees` | P5-6 |
| 65.3 | Il envoie une alerte avec repère aux policiers | 4 | GT `AlarmeGameTests` ; BANC | `alarmes-reliees` | P5-6 |
| 65.4 | Sous le nom que son propriétaire lui a donné (« Boutique de… », « Grenier ») | 4 | JU `AlarmRulesTest.nom…` ; GT (objet renommé, étiquette) ; BANC | `alarmes-reliees` | P5-7 |
| 65.5 | Marche avec n'importe quelle source : plaque de pression, détecteur, alarme d'Advanced Electricity, enregistreur de passage | 4, 5 | GT (plaque de pression, bloc de redstone, enregistreur → transmetteur) ; alarme d'Advanced Electricity : non essayée avec le mod, c'est de la redstone vanilla (dit dans la vérification) | `alarmes-reliees` | P5-8 |
| 65.6 | **Sans courant, il est muet** | 4 | GT `AlarmeGameTests.sansCourantIlEstMuet` ; BANC ; E2E | `alarmes-reliees` | P5-9 |
| 65.7 | Couper le courant d'un bâtiment est un geste de cambrioleur ; la coupure apparaît au relevé du compteur | 4 | GT `AlarmeGameTests.laCoupureLeRendMuet` (courant coupé puis signal) ; relevé du compteur : `CompteurGameTests` existants (REMOVED, SEAL_BROKEN) relus et BANC | `alarmes-reliees` | P5-9 |
| 65.8 | Un crochetage réussi peut déclencher un signal de redstone pour une alarme (feature 67, branché ici) | 4 | GT `AlarmeGameTests.unCrochetageSonneLAlarme` | `alarmes-reliees`, `crochetage` | P5-10 |
| 65.9 | §7 : « un transmetteur sans courant reste muet » | 4 | idem 65.6 | `alarmes-reliees` | P5-9 |
| 65.10 | §3 : dépend de la machine électrique du socle | 4 | GT (le transmetteur lit son courant par la capacité `ENERGY`, rempli par un câble réel dans l'E2E) | `alarmes-reliees` | P5-6 |
| 65.11 | §4 : chaque action réservée est notée au journal ; l'alarme déclenchée y figure | 4 | GT `AlarmeGameTests` (ligne `ALARM`) | `alarmes-reliees` | P5-3 |

## 66. Enregistreur de passage

| # | Exigence du cahier | Tâche | Test qui la prouve | W | T |
|---|---|---|---|---|---|
| 66.1 | Machine électrique du socle (FE, usure, pannes) | 5 | GT `EnregistreurGameTests.s'use…` (condition qui baisse, panne à zéro) | `enregistreur-de-passage` | P5-11 |
| 66.2 | Surveille une zone réglable (8 × 4 × 8 au maximum au départ) | 5, 6 | JU `RecorderRulesTest.zone…` (bornes, centrage) ; GT (réglage refusé au-delà) ; BANC (écran de réglage) | `enregistreur-de-passage` | P5-12 |
| 66.3 | Note chaque joueur qui y entre, avec l'heure | 5 | GT `EnregistreurGameTests.noteLesEntrees` (une fois par entrée) ; BANC | `enregistreur-de-passage` | P5-11 |
| 66.4 | Tête couverte par un objet listé (masque chirurgical d'Hospitals, citrouille sculptée, cagoule…) : « **inconnu masqué** » | 5 | GT `EnregistreurGameTests.inconnuMasque` (cagoule, citrouille, masque d'Hospitals avec le pack) ; BANC | `enregistreur-de-passage` | P5-13 |
| 66.5 | §7 : « un enregistreur note inconnu masqué » | 5 | idem 66.4 | `enregistreur-de-passage` | P5-13 |
| 66.6 | Une coupure ou une panne laisse un **trou visible** (« aucun relevé de… à… ») | 5, 6 | GT `EnregistreurGameTests.unTrouApresCoupure`, `…ApresPanne` ; JU `RecorderRulesTest.trou…` ; BANC (ligne rouge à l'écran) | `enregistreur-de-passage` | P5-14 |
| 66.7 | Le trou est aussi un indice | 5, 6 | BANC (le policier lit le trou à l'heure du crochetage) | `enregistreur-de-passage` | P5-14 |
| 66.8 | Le propriétaire et les policiers le lisent | 6 | GT `EnregistreurGameTests.quiPeutLire` (civil refusé) ; BANC | `enregistreur-de-passage` | P5-12 |
| 66.9 | Il émet un signal de redstone au passage | 5 | GT `EnregistreurGameTests.impulsionDeRedstone` (et muette sans courant) | `enregistreur-de-passage` | P5-8 |
| 66.10 | Peut être relié à un transmetteur d'alarme | 4, 5 | GT `EnregistreurGameTests.relieAUnTransmetteur` | `enregistreur-de-passage`, `alarmes-reliees` | P5-8 |
| 66.11 | §4 : « lire un enregistreur de passage qui n'est pas le sien » est une action réservée du policier, notée au journal | 6 | GT (ligne `RECORDER_READ` pour un policier ; aucune pour le propriétaire) | `enregistreur-de-passage` | P5-3 |
| 66.12 | §3 : registre plafonné en nombre de lignes, comme le grenier | 5 | JU `RecorderRulesTest.plafond…` ; GT | `enregistreur-de-passage` | P5-11 |
| 66.13 | §3 : les validités se comptent sur le temps du monde | 5 | GT (heures lues sur `gameTime`) | `enregistreur-de-passage` | P5-14 |
| 66.14 | §8 : « l'enregistreur nomme les joueurs à visage découvert » | 5 | GT `noteLesEntrees` (nom du Tab) | `enregistreur-de-passage` | P5-11 |
| 66.15 | §8 : « le transmetteur est sans usure, l'enregistreur s'use » | 4, 5 | 65.2 et 66.1 | les deux articles | P5-6 |

## Scénario d'acceptation du cambriolage (cahier §7) et « échecs » (§2)

| # | Exigence du cahier | Tâche | Test qui la prouve | W | T |
|---|---|---|---|---|---|
| S.1 | « Une coupure de courant » | 7 | BANC `duo-cambriolage` (disjoncteur ouvert, sceau rompu) ; E2E | `crochetage` | P5-15 |
| S.2 | « un crochetage » | 7 | BANC (vrai maintien du clic avec le crochet) | `crochetage` | P5-15 |
| S.3 | « l'enregistreur qui montre le trou » | 7 | BANC (capture de l'écran de lecture) ; E2E | `enregistreur-de-passage` | P5-15 |
| S.4 | « la serrure forcée constatée » | 7 | BANC (cadenas forcé vu du policier) ; E2E (`forcee`) | `crochetage` | P5-15 |
| S.5 | Un transmetteur sans courant reste muet, puis sous courant il sonne (dans le même scénario) | 7 | BANC (policier : aucun repère, puis un repère) | `alarmes-reliees` | P5-9 |
| S.6 | « Lancement réel obligatoire à chaque lot » | 7 | BANC + E2E sur serveur dédié avec le pack | | |
| F.1 | Échec : un mécanisme qui **désigne le coupable** | 5 | GT `inconnuMasque` + revue : l'enregistreur note des gens présents, jamais « le voleur » ; aucun nom pour un masqué, pas même au propriétaire | `enregistreur-de-passage` | P5-13 |
| F.2 | Échec : un joueur enfermé ou poursuivi qui ne peut plus jouer | 1 | alerte et repère ne contraignent personne ; le sifflet n'a pas d'effet sur l'appelant (GT) | | |
| F.3 | Échec : un policier qui agit sans que cela se voie | 1, 6 | journal : sifflet, alarme, lecture d'un enregistreur d'autrui (64.6, 65.11, 66.11) | | P5-3 |
| F.4 | Échec : des serrures si sûres que le vol devient impossible | 4 | le courant et le crochet restent possibles ; rien ne change à P3 (GT P3 relus) | | |
| F.5 | Règle de conception : la feature produit une preuve ou une contrainte, pas un verdict | 5 | le registre est une preuve (heures, trous) ; aucune sanction automatique (revue) | | |

## Visuels et livrables

| # | Exigence | Tâche | Preuve |
|---|---|---|---|
| V.1 | Visuels finaux faits par Claude (sifflet, transmetteur, enregistreur, repères) | 1, 2, 4, 5 | `tools/gen_textures_p5.py`, captures du BANC regardées |
| V.2 | Français et anglais à parité | toutes | essai de parité des langues (JUnit existant) |
| V.3 | Réglages en config | toutes | `PoliceConfig` (délais, durées, tailles) |
| V.4 | Wiki mis à jour dans le même travail | 8 | `check_wiki.py`, `policier.json` |
| V.5 | `docs/a-tester-par-killian.md`, `docs/verifications/lot-p5.md`, `tasks/todo.md` | 8 | fichiers |
