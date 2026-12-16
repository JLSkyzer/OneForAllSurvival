# Lot P5 : tableau de traçabilité (cahier du policier, features 64, 65, 66)

Une ligne par exigence du cahier (`docs/superpowers/specs/archive/2026-11-08-metier-policier-design.md`) : chaque phrase de « ce que
ça fait », chaque cas de la section 7, chaque « échec » de la section 2, plus les points de §3, §4 et §8 qui touchent ce lot.
**Une case vide à la fin = lot non terminé.** Abréviations : JU = JUnit ; GT = GameTest ; E2E = étape E2E « police » seule ;
BANC = banc à deux vrais clients `duo-cambriolage` ; W = article du wiki ; T = ligne de `docs/a-tester-par-killian.md`
(section « Police (lot P5) »).

Les noms ci-dessous sont les **noms réels** (16/12). « NON JOUÉ » : écrit et compilé, jamais exécuté (session du mini PC verrouillée) ; « NON ESSAYÉ » : aucun essai ne le prouve.

## 64. Appel à l'aide

| # | Exigence du cahier | Tâche | Test qui la prouve | W | T |
|---|---|---|---|---|---|
| 64.1 | Le sifflet est fabriqué à l'établi de policier | 2 | GT `AlerteVilleGameTests.leSiffletSeFabriqueALEtabliDuPolicier` (le sifflet est dans le tag `bench/police`) ; recette `whistle.json` | `appel-a-l-aide` | P5-1 |
| 64.2 | « distribué ou vendu aux habitants » : un habitant sans rôle peut souffler | 2 | GT `AlerteVilleGameTests.leSiffletPreventLesPoliciersSeulement` (un citoyen souffle) ; E2E `lotP5` (Dev souffle) | `appel-a-l-aide` | P5-1 |
| 64.3 | Déclenche une alerte avec repère pour les policiers connectés | 1, 2 | GT `AlerteVilleGameTests.leSiffletPreventLesPoliciersSeulement` (paquet de repères `WHISTLE` chez le policier, rien chez l'habitant) ; E2E ; BANC `cb11`, `cb12` (NON JOUÉ) | `appel-a-l-aide` | P5-1 |
| 64.4 | Nom de l'appelant et distance | 1, 2 | JU `AlertRulesTest`, `AlertMarkersPacketTest.laChaineNeMontrePasLeNom` ; GT `AlerteVilleGameTests.leSiffletPreventLesPoliciersSeulement` ; BANC `cb12` (NON JOUÉ) | `appel-a-l-aide` | P5-1 |
| 64.5 | Un délai entre deux appels évite les abus | 2 | JU `AlertRulesTest.ledelaiEstRespecteEtSeCompteEnSecondes`, `uneHorlogeQuiReculeNeBloquePas` ; GT `AlerteVilleGameTests.leDelaiSepareDeuxCoupsEtSansPolicierOnSiffleQuandMeme` | `appel-a-l-aide` | P5-1 |
| 64.6 | Chaque appel s'inscrit au journal | 2 | GT `AlerteVilleGameTests.leSiffletPreventLesPoliciersSeulement` (une ligne `WHISTLE`) ; E2E (`p5Journal("WHISTLE", 1)`) | `appel-a-l-aide` | P5-1 |
| 64.7 | Le policier qui répond clôt l'alerte pour les autres | 1 | GT `AlerteVilleGameTests.unPolicierQuiRepondClotLAlertePourTous` (ligne `ALERT_RESPOND`), `arriverSurPlaceClotLAlerte` ; BANC `cb-b-repond` (NON JOUÉ) | `appel-a-l-aide` | P5-2 |
| 64.8 | Ne pas dire au joueur masqué son nom (§ « inconnu masqué », règle du mod) | 1 | GT `AlerteVilleGameTests.unAppelantMasqueResteInconnuPourLePolicier` | `appel-a-l-aide` | P5-3 |
| 64.9 | §3 : « Notification avec repère (médecin, 38), à mettre en commun » : écrite une fois, servie aux deux métiers | 1, 3 | le paquet du médecin et `DoctorAlerts` n'ont pas été modifiés (revue du diff) ; les GameTests du lot M2 (`ATerre*`) n'ont PAS été relancés ici : NON PROUVÉ par un essai | `appel-a-l-aide` | P5-4 |
| 64.10 | §4 : alerte « visible d'eux seuls jusqu'à ce que l'alerte soit close ou expire » | 1 | JU `AlertRulesTest.uneAlerteExpireApresSaDuree`, `arriveSeJugeAuRayon` ; l'expiration en jeu et le nettoyage du client : NON ESSAYÉS (pas de GameTest d'expiration) | `appel-a-l-aide` | P5-14 |
| 64.11 | §4 (plan P1) : branchée sur les urgences 17 et 15 du téléphone | 3 | GT `UrgenceGameTests.deuxSecoursLePremierPrend` (une alerte `EMERGENCY` ouverte, fermée par « Pris en charge ») | `appel-a-l-aide` | P5-4 |

## 65. Alarmes reliées

| # | Exigence du cahier | Tâche | Test qui la prouve | W | T |
|---|---|---|---|---|---|
| 65.1 | Le transmetteur est un bloc électrique qui reçoit un signal de redstone | 4 | GT `AlarmeGameTests.sousCourantIlAlerteLesPoliciersUneFoisParDelai` (bloc de redstone voisin) ; JU `AlarmRulesTest.seulLeFrontMontantDeclenche` | `alarmes-reliees` | P5-5 |
| 65.2 | Sans usure, comme le compteur : une alarme ne tombe pas en panne par hasard | 4 | GT `AlarmeGameTests.sousCourantIlAlerteLesPoliciersUneFoisParDelai` (`condition() >= 100` sous courant) ; `wears()` faux dans le bloc ; « des milliers de tics » : NON ESSAYÉ | `alarmes-reliees` | P5-5 |
| 65.3 | Il envoie une alerte avec repère aux policiers | 4 | GT `AlarmeGameTests.sousCourantIlAlerteLesPoliciersUneFoisParDelai` ; E2E ; BANC `cb08` (NON JOUÉ) | `alarmes-reliees` | P5-5 |
| 65.4 | Sous le nom que son propriétaire lui a donné (« Boutique de… », « Grenier ») | 4 | JU `AlarmRulesTest.leNomEstLEtiquetteSinonLeProprietaire` ; GT `AlarmeGameTests.laCoupureLeRendMuet` (sans étiquette : nom du propriétaire), `sousCourant…` (« Bijouterie ») ; renommer à l'étiquette en jeu : NON ESSAYÉ | `alarmes-reliees` | P5-5 |
| 65.5 | Marche avec n'importe quelle source : plaque de pression, détecteur, alarme d'Advanced Electricity, enregistreur de passage | 4, 5 | GT `AlarmeGameTests.sansCourantIlResteMuet`, `sousCourant…` (bloc de redstone), `uneSerrureCrocheteeDeclencheLAlarme`, `EnregistreurGameTests.uneEntreeDeclencheLeTransmetteurRelie` ; plaque de pression : BANC `cb07` (NON JOUÉ) ; détecteur et alarme d'Advanced Electricity : NON ESSAYÉS (redstone ordinaire) | `alarmes-reliees` | P5-5 |
| 65.6 | **Sans courant, il est muet** | 4 | GT `AlarmeGameTests.sansCourantIlResteMuet` ; JU `AlarmRulesTest.sansCourantIlEstMuet` ; E2E ; BANC | `alarmes-reliees` | P5-6 |
| 65.7 | Couper le courant d'un bâtiment est un geste de cambrioleur ; la coupure apparaît au relevé du compteur | 4 | GT `AlarmeGameTests.laCoupureLeRendMuet` (réserve vidée, signal muet) ; la coupure par disjoncteur et le relevé du compteur : NON ESSAYÉS ici (coupure simulée), couverts par les essais du lot électricité | `alarmes-reliees` | P5-6 |
| 65.8 | Un crochetage réussi peut déclencher un signal de redstone pour une alarme (feature 67, branché ici) | 4 | GT `AlarmeGameTests.uneSerrureCrocheteeDeclencheLAlarme` ; BANC `cb03` (NON JOUÉ) | `alarmes-reliees`, `crochetage` | P5-7 |
| 65.9 | §7 : « un transmetteur sans courant reste muet » | 4 | idem 65.6 | `alarmes-reliees` | P5-6 |
| 65.10 | §3 : dépend de la machine électrique du socle | 4 | GT : réserve alimentée par `MachineEnergyStorage.setStored` ; câble réel : NON ESSAYÉ | `alarmes-reliees` | P5-5 |
| 65.11 | §4 : chaque action réservée est notée au journal ; l'alarme déclenchée y figure | 4 | GT `AlarmeGameTests.sousCourantIlAlerteLesPoliciersUneFoisParDelai` (une ligne `ALARM`) ; E2E | `alarmes-reliees` | P5-7 |
| 65.12 | §3 : transmetteur et enregistreur sont des machines électriques du socle, fabriquées à l'établi d'ingénieur | 4, 5 | GT `AlarmeGameTests.lesMachinesDeLAlarmeSeFabriquentALEtabliDIngenieur` (recettes présentes, objets dans aucun établi de métier) | `alarmes-reliees`, `enregistreur-de-passage` | P5-5, P5-8 |

## 66. Enregistreur de passage

| # | Exigence du cahier | Tâche | Test qui la prouve | W | T |
|---|---|---|---|---|---|
| 66.1 | Machine électrique du socle (FE, usure, pannes) | 5 | GT `EnregistreurGameTests.laCoupureLaisseUnTrouEtPersonneDedans` (état sans courant) ; l'usure et la panne propres à l'enregistreur : socle `ElectricMachineBlockEntity` (non modifié pour lui) ; une panne en jeu : NON ESSAYÉE | `enregistreur-de-passage` | P5-13 |
| 66.2 | Surveille une zone réglable (8 × 4 × 8 au maximum au départ) | 5, 6 | JU `RecorderRulesTest.laZoneEstBorneEtNeSeVidePas`, `laBoiteEstCentreeSurLeBloc` ; GT `EnregistreurGameTests` (`setZone`) ; écran de réglage : BANC (NON JOUÉ) | `enregistreur-de-passage` | P5-8 |
| 66.3 | Note chaque joueur qui y entre, avec l'heure | 5 | GT `EnregistreurGameTests.ilNoteQuiEntreEtGardeLesMasquesAnonymes` ; JU `uneEntreeEstNoteeUneSeuleFois` ; E2E ; BANC | `enregistreur-de-passage` | P5-8 |
| 66.4 | Tête couverte par un objet listé (masque chirurgical d'Hospitals, citrouille sculptée, cagoule…) : « **inconnu masqué** » | 5 | GT `EnregistreurGameTests.ilNoteQuiEntreEtGardeLesMasquesAnonymes` (cagoule, citrouille) ; JU `unMasqueNeLaissePasSonNom` ; masque d'Hospitals : NON ESSAYÉ | `enregistreur-de-passage` | P5-8 |
| 66.5 | §7 : « un enregistreur note inconnu masqué » | 5 | idem 66.4 | `enregistreur-de-passage` | P5-8 |
| 66.6 | Une coupure ou une panne laisse un **trou visible** (« aucun relevé de… à… ») | 5, 6 | GT `EnregistreurGameTests.laCoupureLaisseUnTrouEtPersonneDedans` ; JU `uneCoupureLongueLaisseUnTrouEtNeNotePasLesPresents`, `uneCoupureCourteNeFaitPasDeTrou` ; E2E ; BANC `cb05` (NON JOUÉ) | `enregistreur-de-passage` | P5-9 |
| 66.7 | Le trou est aussi un indice | 5, 6 | BANC `cb-b-bilan`, `cb05` (NON JOUÉ) | `enregistreur-de-passage` | P5-9 |
| 66.8 | Le propriétaire et les policiers le lisent | 6 | GT `EnregistreurGameTests.seulsLeProprietaireEtLesPoliciersLisent` ; JU `RecorderRulesTest.lesDroits` | `enregistreur-de-passage` | P5-8 |
| 66.9 | Il émet un signal de redstone au passage | 5 | GT `EnregistreurGameTests.uneEntreeDeclencheLeTransmetteurRelie` (impulsion) ; « muette sans courant » : NON ESSAYÉE seule | `enregistreur-de-passage` | P5-10 |
| 66.10 | Peut être relié à un transmetteur d'alarme | 4, 5 | GT `EnregistreurGameTests.uneEntreeDeclencheLeTransmetteurRelie` | `enregistreur-de-passage`, `alarmes-reliees` | P5-10 |
| 66.11 | §4 : « lire un enregistreur de passage qui n'est pas le sien » est une action réservée du policier, notée au journal | 6 | GT `EnregistreurGameTests.seulsLeProprietaireEtLesPoliciersLisent` (ligne `RECORDER_READ` pour un policier, aucune pour le propriétaire) ; E2E | `enregistreur-de-passage` | P5-11 |
| 66.12 | §3 : registre plafonné en nombre de lignes, comme le grenier | 5 | JU `RecorderRulesTest.auPlafondLaPlusAncienneLignePart` ; GT : NON ESSAYÉ | `enregistreur-de-passage` | P5-15 |
| 66.13 | §3 : les validités se comptent sur le temps du monde | 5 | le registre lit `gameTime`/horloge du serveur (code) ; essai propre : NON FAIT | `enregistreur-de-passage` | P5-9 |
| 66.14 | §8 : « l'enregistreur nomme les joueurs à visage découvert » | 5 | GT `EnregistreurGameTests.ilNoteQuiEntreEtGardeLesMasquesAnonymes` (nom du Tab) | `enregistreur-de-passage` | P5-8 |
| 66.15 | §8 : « le transmetteur est sans usure, l'enregistreur s'use » | 4, 5 | 65.2 et 66.1 | les deux articles | P5-13 |

## Scénario d'acceptation du cambriolage (cahier §7) et « échecs » (§2)

| # | Exigence du cahier | Tâche | Test qui la prouve | W | T |
|---|---|---|---|---|---|
| S.1 | « Une coupure de courant » | 7 | BANC `cb02` (courant coupé, SIMULÉ par l'alimentateur d'essai) ; E2E (coupure simulée) — NON JOUÉS | `crochetage` | P5-6 |
| S.2 | « un crochetage » | 7 | BANC `cb03` (maintien du clic) — NON JOUÉ | `crochetage` | P5-7 |
| S.3 | « l'enregistreur qui montre le trou » | 7 | BANC `cb05` ; E2E — NON JOUÉS | `enregistreur-de-passage` | P5-9 |
| S.4 | « la serrure forcée constatée » | 7 | BANC `cb06` ; GT `uneSerrureCrocheteeDeclencheLAlarme` (serrure forcée) | `crochetage` | P5-7 |
| S.5 | Un transmetteur sans courant reste muet, puis sous courant il sonne (dans le même scénario) | 7 | GT `AlarmeGameTests.sansCourantIlResteMuet` puis `sousCourant…` ; E2E ; BANC `cb-a-muet`, `cb08` | `alarmes-reliees` | P5-6 |
| S.6 | « Lancement réel obligatoire à chaque lot » | 7 | BANC + E2E sur serveur dédié avec le pack (passe intégrée, voir `lot-p5.md`) | `crochetage` | P5-10 |
| F.1 | Échec : un mécanisme qui **désigne le coupable** | 5 | GT `EnregistreurGameTests.ilNoteQuiEntreEtGardeLesMasquesAnonymes` + revue : aucun nom pour un masqué | `enregistreur-de-passage` | P5-3 |
| F.2 | Échec : un joueur enfermé ou poursuivi qui ne peut plus jouer | 1 | alerte et repère ne contraignent personne ; le sifflet n'a pas d'effet sur l'appelant (GT) | `appel-a-l-aide` | P5-16 |
| F.3 | Échec : un policier qui agit sans que cela se voie | 1, 6 | journal : sifflet, alarme, lecture d'un enregistreur d'autrui (64.6, 65.11, 66.11) | P5-11 |
| F.4 | Échec : des serrures si sûres que le vol devient impossible | 4 | le courant et le crochet restent possibles ; rien ne change à P3 (GT P3 relus) | `alarmes-reliees` | P5-7 |
| F.5 | Règle de conception : la feature produit une preuve ou une contrainte, pas un verdict | 5 | le registre est une preuve (heures, trous) ; aucune sanction automatique (revue) | `enregistreur-de-passage` | P5-9 |

## Visuels et livrables

| # | Exigence | Tâche | Preuve |
|---|---|---|---|
| V.1 | Visuels finaux faits par Claude (sifflet, transmetteur, enregistreur, repères) | 1, 2, 4, 5 | `tools/gen_textures_p5.py`, captures du BANC regardées |
| V.2 | Français et anglais à parité | toutes | JUnit `PoliceP5LangTest` (parité fr/en des 37 clés) |
| V.3 | Réglages en config | toutes | `PoliceConfig` (délais, durées, tailles) |
| V.4 | Wiki mis à jour dans le même travail | 8 | `check_wiki.py`, `policier.json` |
| V.5 | `docs/a-tester-par-killian.md`, `docs/verifications/lot-p5.md`, `tasks/todo.md` | 8 | fichiers |
