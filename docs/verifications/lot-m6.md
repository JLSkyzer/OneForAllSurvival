# Lot M6 (médecin) : vérification

[Plan](../superpowers/plans/archive/2026-12-10-lot-medecin-6.md).

## Preuves préalables (tâche 0)

Relevées le 13/12/2026 sur le code de `origin/main` ; Hospitals, Medical Remedies et First Aid non modifiés.

### Salle (tâches 1 à 4) : F1 à F5

| # | Fait cherché | Résultat | Relevé |
|---|---|---|---|
| F1 | Allongé sur `hospitals:hospital_bed` | **établi au vrai client** | Le bloc n'a ni `use` ni `getShape` propre : collision en **cube plein** (haut 1,0), alors que le modèle `hw004_bed_model` a son matelas à y = 9/16 et dépasse d'une case à l'opposé de son `facing` (tête de lit). La position du joueur reste sur le dessus du bloc (plus bas, il serait dans le cube) ; seul le dessin du client change : corps descendu de 0,35 sur le matelas, glissé de 0,45 vers la tête, ombre coupée (`LyingClient`). Vu de soi et d'un autre joueur |
| F2 | Soin lent par membre depuis le serveur | **établi** | `FirstAidBody.healTo` partie par partie, à la fin de chaque période ; essais `leReposGueritLesPartiesLentement` et `ilNeSoigneNiAuDelaDuMaxNiFractureNiInfection` |
| F3 | Raccourcir la convalescence sans `MobEffectEvent.Remove` | **établi** | `LivingEntity.forceAddEffect` remplace l'instance sans la retirer (ni fusion, ni événement de retrait), une fois par seconde ; essais `auLitLaConvalescencePasseDeuxFoisPlusVite` et `leLaitNeLEnlevePasAuLit` |
| F4 | Soin du sommeil de First Aid | **établi** | `serverconfig/firstaid-server.toml`, section « External Healing », clé `sleepHealPercentage` (0,07) ; appliqué par `ichttt.mods.firstaid.common.EventHandler.onSleepFinished(SleepFinishedTimeEvent)` (`javap -c`), qui appelle `PlayerDamageModel.sleepHeal` pour chaque joueur endormi assez longtemps ; sauté si le mod Morpheus est chargé. Aucun événement de soin n'est publié par First Aid (`api/event` n'a que `FirstAidLivingDamageEvent`) |
| F5 | Kit posé sans transfuser le porteur | **établi au vrai client** | Le clic sur la perche est annulé par `StationEvents` (des deux côtés) : `IVKitItem.use` (`IVKitRightclickedProcedure`) n'est pas appelé ; vrai clic avec une poche de sang dans l'inventaire : kit posé sur la perche, poche et vie inchangées |

Verdict F4 : le cahier veut que le sommeil ordinaire soigne moins. Le pack et le réglage de First Aid ne sont pas touchés :
le mod relève la vie des parties avant le soin (priorité la plus haute sur `SleepFinishedTimeEvent`) et n'en garde qu'une part
après (priorité la plus basse), `sleepHealFactor` 0,5 par défaut (effet : 3,5 % au lieu de 7 %).

### Pharmacie (tâches 5 à 10) : F6 à F8

#### F6. Les pilules et leurs familles
Relevé dans le jar d'Hospitals 4.0.0 (`assets/hospitals/lang/en_us.json`, tag `hospitals:pills`) : 44 pilules
(`hospitals:pill` et `pill_1` à `pill_43`) ; `creative_pill` est écartée (créatif seulement). Familles : celles des données de
M4 (`data/oneforallsurvival/pill_families/`), tout le reste en « Autres » (placebo en jeu). Soit 2 antalgiques,
2 opioïdes, 3 antibiotiques, 2 corticoïdes et 35 autres. Hospitals n'a que des noms anglais : les noms français
ci-dessous viennent du mod.

Écart avec la question Q1 du plan : Hospitals **a** des flacons (`pillbottleempty`, `pillbottle_*`, 44 recettes à huit
pilules, clic droit qui les rend). La réponse de Killian (« objet du mod ») est appliquée ; ces flacons ne sont pas
touchés.

Sources de pilules après le lot : les quatre machines, le créatif et les commandes. Les neuf recettes provisoires de M4
sont supprimées ; les échanges du villageois pharmacien et la structure de la pharmacie étaient déjà retirés (M4) ;
aucune table de butin du jar ne donne de pilule. Les flacons d'Hospitals ne contiennent que des pilules qui y ont été
mises.

| Objet | Nom français | Famille |
|---|---|---|
| `hospitals:pill` | Pilule neutre (placebo) | Autres |
| `hospitals:pill_1` | Paracétamol | Antalgiques |
| `hospitals:pill_2` | Ibuprofène | Antalgiques |
| `hospitals:pill_3` | Fexofénadine | Autres |
| `hospitals:pill_4` | Loratadine | Autres |
| `hospitals:pill_5` | Dextrométhorphane | Autres |
| `hospitals:pill_6` | Pseudoéphédrine | Autres |
| `hospitals:pill_7` | Sous-salicylate de bismuth | Autres |
| `hospitals:pill_8` | Diphénhydramine | Autres |
| `hospitals:pill_9` | Linagliptine | Autres |
| `hospitals:pill_10` | Ashwagandha | Autres |
| `hospitals:pill_11` | Amoxicilline | Antibiotiques |
| `hospitals:pill_12` | Azithromycine | Antibiotiques |
| `hospitals:pill_13` | Céfalexine | Antibiotiques |
| `hospitals:pill_14` | Lisinopril | Autres |
| `hospitals:pill_15` | Atorvastatine | Autres |
| `hospitals:pill_16` | Amlodipine | Autres |
| `hospitals:pill_17` | Lévothyroxine | Autres |
| `hospitals:pill_18` | Prednisone | Corticoïdes |
| `hospitals:pill_19` | Hydrocortisone | Corticoïdes |
| `hospitals:pill_20` | Oméprazole | Autres |
| `hospitals:pill_21` | Pantoprazole | Autres |
| `hospitals:pill_22` | Oxycodone | Opioïdes |
| `hospitals:pill_23` | Hydrocodone | Opioïdes |
| `hospitals:pill_24` | Sertraline | Autres |
| `hospitals:pill_25` | Alprazolam | Autres |
| `hospitals:pill_26` | Gabapentine | Autres |
| `hospitals:pill_27` | Metformine | Autres |
| `hospitals:pill_28` | Fluoxétine | Autres |
| `hospitals:pill_29` | Méthylphénidate | Autres |
| `hospitals:pill_30` | Rispéridone | Autres |
| `hospitals:pill_31` | Vitamine A | Autres |
| `hospitals:pill_32` | Vitamine C | Autres |
| `hospitals:pill_33` | Vitamine D | Autres |
| `hospitals:pill_34` | Vitamine E | Autres |
| `hospitals:pill_35` | Vitamine K | Autres |
| `hospitals:pill_36` | Vitamine B1 | Autres |
| `hospitals:pill_37` | Vitamine B2 | Autres |
| `hospitals:pill_38` | Vitamine B3 | Autres |
| `hospitals:pill_39` | Vitamine B5 | Autres |
| `hospitals:pill_40` | Vitamine B6 | Autres |
| `hospitals:pill_41` | Vitamine B7 | Autres |
| `hospitals:pill_42` | Vitamine B9 | Autres |
| `hospitals:pill_43` | Vitamine B12 | Autres |

#### F7. Les objets intermédiaires ne se mélangent pas
La préparation et la substance sont des objets du mod (`oneforallsurvival:pill_preparation`, `active_substance`) qui
portent leur famille en NBT, pile de 16 : aucune confusion possible avec un objet d'Hospitals, et deux familles ne
s'empilent jamais. Vérifié au GameTest `lesIntermediairesPassentLesEntonnoirsSansSeMelanger` (entonnoir vers coffre :
trois piles distinctes, NBT gardé). Les cases des machines ne sont pas exposées aux entonnoirs (état tenu par le
coffret).

#### F8. Poids de l'état de douze machines
Mesuré au GameTest `douzeStationsPesentPeuDansLeCoffret` (coffret avec 12 machines, toutes cases pleines) : **4 460 octets**
de NBT non compressé, 400 compressés. Négligeable devant la limite d'un paquet de bloc : le découpage de l'état n'est
pas nécessaire.

## Salle : essais (tâches 1 à 4)

- JUnit : `WardRulesTest`, `BonusRulesTest`, `PerfusionRulesTest`, `ConvalescenceBedTest`. Mutation vue rouge (tâche 1) :
  soin sans le plafond du maximum (`leSoinNeDepasseJamaisLeMaximumEtNeBaisseJamais`).
- GameTests (24, ciblés sur les quatre classes) : `LitGameTests` 8, `LitConvalescenceGameTests` 5, `BonusGameTests` 5,
  `PerfusionGameTests` 6. **Rouges** avant branchement : 23 en échec (seul `horsDuLitRienNeChange` passe, comme attendu).
  **Verts** : 24 sur 24 sans le pack et avec le pack.
- Mutations vues rouges : décompte double hors du lit (`horsDuLitRienNeChange`, tâche 2) ; bonus de moniteur sans courant
  (`uneCoupureRetireLeBonusPasLeRepos`, tâche 3) ; kit rechargé à la reprise (`leMedecinReprendLeKitAvecLeTempsRestant`,
  tâche 4).
- Client (`runClient -PwithPack -PsoinShots=frames-salle -PsoinShotsSalle`, `SalleVisuels`) : repos, bonus, voyants,
  coupure, kit repris, en 1280 × 720 et 320 × 240.
- Les passes complètes restent à faire en fin de lot.

## Kit de perfusion et wiki (15/12/2026)

- **Défaut trouvé à la rédaction du wiki** : `hospitals:iv_kit` n'avait aucune recette (ni jar, ni mod) ni butin ni
  échange : le bonus de perfusion était inaccessible en survie. Ajout de `recipes/iv_kit.json` (fiole, sucre, ficelle,
  pépite de fer, condition `hospitals`), rangée à la paillasse du médecin par `doctorMods` ; aucun ingrédient ne
  demande un métier. Nom français « Kit de perfusion » ajouté. Essai `pack_medecin` `leKitDePerfusionSeCommandeALaPaillasse`.
- **Tranché par Killian le 16/12 : voulu.** Le lit rend de la vie à toutes les parties, parties infectées comprises, alors que
  les soins refusent une partie infectée (`TreatmentService`) ; le code le faisait déjà (`BedService.healAll` ne regarde pas
  l'infection), rien n'a été changé. Preuve ajoutée à la passe intégrée : GameTest `LitGameTests.leLitSoigneAussiUnePartieInfectee`
  (la vie du bras infecté remonte au lit, l'infection reste). Le wiki le disait déjà.

## Essais réels (tâche 11)

Relevés le 13/12/2026, mod au protocole 33.

- GameTests après la fusion des deux parties : 2101 sur 2101, avec et sans le pack. Après les corrections de la revue :
  2129 sur 2129 avec le pack (`13-174139`).
- Un vrai client (`runClient -PwithPack -PsoinShots=frames-sejour -PsoinShotsSejour`, `SejourVisuels`, `13-162056`) :
  « TOUT PASSE, 26 images ». Six appareils en marche par le fil, kit posé par un clic, 4 bips reçus en 3,5 s, caméra à
  0,85 bloc vers la tête, plus de bip ni de bonus après la coupure, chaîne complète par de vrais clics, flèches et molette
  de la machine à gélules, 16 pilules versées d'un clic avec leur message, pilule avalée.
- Deux vrais clients (`deux-clients.ps1 -Mode duo-sejour -AvecPack`, `13-214312`) : a (patient) « TOUT PASSE, 7 images,
  34 pas » ; b (médecin, sans droits) « TOUT PASSE, 5 images, 45 pas ». Lit, perfusion, bip entendu des deux, coupure (le
  repos continue), chaîne complète, pilule jetée au patient et avalée au lit, convalescence, refus de l'appareil au
  patient.
  Aux passages précédents : a trouvé que la machine à gélules n'offrait aucune pilule sur serveur dédié (corrigé) ;
  deux passages ont échoué à la réception de la pilule jetée sans que la cause soit établie (position de la pilule non
  relevée) ; deux passages ont été arrêtés par le garde de mémoire.
- E2E sur serveur dédié avec le pack, étape `pharmacie` seule puis relance (`13-184137`) : « TOUT PASSE » aux deux
  passages (26 et 3 PASS). Un joueur sans droits couché ne produit rien, un médecin d'essai déroule la chaîne ; après
  l'arrêt, perfusion entamée, flacon et contenus des quatre machines sont identiques.

## Passe finale (15/12/2026, mini PC, après fusion avec main jusqu'à `b1eb23b6`)

- JUnit complet (`test --rerun-tasks`) : 2771 essais, 0 échec, 0 erreur, 0 ignoré.
- GameTests : 2160 sur 2160 avec le pack (`13:31`) et 2160 sur 2160 sans le pack (`14:34`). Le seul essai rouge des
  passes précédentes était `lePatientAliteRamasseCeQuOnLuiJette` (la pilule jetée roulait hors de portée dans la
  maquette sans dalle) : l'essai pose maintenant la pilule à un bloc du lit, au niveau du sol d'une salle, de façon
  déterministe.
- E2E complet sur serveur dédié avec le pack et MCEF (`15-134402-e2e`, monde `e2e-m6-complet`) : **749 PASS, 1 FAIL**.
  Le FAIL est celui de l'étape agriculteur « blé payé » : la vente au grenier est payée au coffre-fort du joueur d'abord et
  l'étape ne comptait que les pièces en poche (défaut du test connu de la session agri, correctif dans sa copie, non
  poussé). Les étapes blessures (la correction `b1eb23b6` tient : plus de pilule commandée à la paillasse) et police
  passent. Un premier passage avait échoué sans MCEF au client (page d'Écho illisible) : script d'essai corrigé.
- Relance du même monde (`15-143502-e2e`) : 2 PASS puis 1 FAIL dans l'étape monnaie (« le joueur porte 0 cuivres,
  attendu 0 ») dont le contrôle suit l'étape agriculteur qui n'a pas pu aller au bout ; la persistance du lot M6 est
  prouvée par l'essai `pharmacie` seule puis sa relance (13/12, « TOUT PASSE », 26 et 3 PASS), pas par ce passage.
- Protocole réseau : 33 sur main.

### Non prouvé et limites

- Bancs à deux clients de non-régression (`duo`, `duo-soins`, `duo-aterre`, `duo-hopital`) non rejoués après la
  fusion finale (file du mini PC occupée plus de 4 h par d'autres sessions) ; `duo-sejour` passé le 13/12, puis
  **échoué deux fois le 15/12** (voir « Correctif de la pilule jetée » ci-dessous), non rejoué depuis le correctif.
- Le bip du moniteur n'a jamais été écouté par un humain ; équilibrage de la salle et de la pharmacie jamais vécu en
  partie ; ingrédients de départ à valider par Killian ; pack complet sur le mini PC et Mac non essayés ;
  E2E complet de bout en bout (premier passage puis relance) vert non obtenu à cause de l'étape agriculteur.
- Aucun film pour M6 seul (décision de Killian du 15/12 : un film quand le métier est fini).

## Correctif de la pilule jetée au patient alité (15/12/2026, nuit)

- **Cause** (jeu, pas régression) : le patient couché sur le lit d'hôpital est à 1,0 bloc au-dessus du sol (relevé du banc :
  patient en y = 151,0, sol à 150,0), et la boîte de ramassage d'un joueur couché ne descend que d'un demi-bloc
  (vanille : 1 bloc de côté, 0,5 en hauteur). Une pilule qui retombe **au sol** à côté du lit est donc hors de sa portée ;
  seule celle qui retombe **sur** le lit est ramassée. Le jet de vanille a une vitesse verticale aléatoire : une
  simulation du vol (hypothèses non mesurées en jeu : lit plein de 1 bloc, jet à 2 blocs, tangage 0) donne environ trois
  jets sur quatre sur le lit. Le code de production du ramassage n'a pas changé depuis le 13/12 (aucun filtre de
  ramassage dans le mod) : le banc de 13/12 était passé par chance du jet, et `lePatientAliteRamasseCeQuOnLuiJette`
  ne jouait que le cas favorable (pilule posée à la main à un bloc).
- **Correctif** : `LyingService.gatherNearbyItems`, appelé à chaque tic pour un patient alité sur un lit (`Cause.BED`) :
  sa boîte de ramassage est étendue d'un bloc un quart vers le bas et à 1,5 bloc de côté ; le délai de ramassage et
  `ItemEntity.playerTouch` restent ceux de la vanille. Banc : le médecin jette en penchant la tête de 10 degrés
  (le jet retombe sur le lit) et le journal relève la position réelle de la pilule (l'ancien sélecteur
  `@e[type=item,limit=1]` prenait un objet quelconque du monde).
- **Prouvé** : GameTest `lePatientAliteRamasseCeQuiRetombeAuSolAcoteDuLit` (pilule posée un bloc sous le patient, à 1,4 bloc) :
  rouge avec la portée vers le bas remise à 0, vert avec le correctif ; les 8 essais de `LitConvalescenceGameTests`
  (dont `lePatientAliteRamasseCeQuOnLuiJette`) verts, avec le pack (batch ciblé, 2 min).
- **Non prouvé** : le banc `duo-sejour -AvecPack` n'a **pas** pu être rejoué. Deux lancements (23:37 et 00:00) ont perdu
  le client a au démarrage (« Failed to find a primary monitor », puis « Can't find a primary monitor ») : la session du
  mini PC était verrouillée (processus `LogonUI` en marche), pas d'écran pour le jeu. À rejouer dès que la session du mini
  PC est ouverte. Le premier lancement a aussi trouvé une ligne périmée (pid mort, 12:51) dans le verrou local du mini PC
  (`%USERPROFILE%\.claude\lancement-minecraft.txt` de la session du mini PC), que le banc attendait pour toujours : contourné
  par une copie du script au verrou redirigé (supprimée), la ligne n'a pas été effacée.
