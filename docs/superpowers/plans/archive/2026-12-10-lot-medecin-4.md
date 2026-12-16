# Lot M4 : Les blessures durent et demandent un suivi, plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development to implement this plan
> task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**But :** un coup assez fort ne fait plus seulement perdre de la vie : il **fait saigner** une partie du corps (gouttes de
sang, perte de vie à intervalle régulier, jamais jusqu'à la mort), une chute ou un coup violent sur un membre le **fracture**
(le malus de First Aid de la partie reste, même soignée, jusqu'à la consolidation), une plaie laissée sans soin ou soignée
avec des mains sales **s'infecte** (trois stades). Chaque état a ses **gestes** : un premier secours arrête un saignement
léger, le **garrot** arrête un saignement grave de membre au prix d'un malus, l'**attelle** atténue une fracture, le **plâtre
médical** du médecin lance la consolidation, des **pilules** d'Hospitals deviennent des médicaments (antalgiques, opioïdes,
antibiotiques, corticoïdes), le lavabo et le distributeur de gel donnent des **mains propres**. Le citoyen **voit** qui saigne
et qui boite ; le médecin lit tout au stéthoscope et au dossier. Rien de tout cela ne tue, ne met à terre, ne descend sous le
plancher des blessés.

**Architecture :** dans le paquet `dev.oneforallsurvival.medical`, à côté de M1 à M3. Un **état des blessures durables**
(`BodyWounds`, données persistantes du joueur : `Player.PERSISTED_NBT_TAG`, clé `oneforallsurvival_wounds`, comme l'état à
terre) porte, par partie du corps, un saignement, une fracture et une infection ; un seul service (`WoundsService`) le fait
vivre (tic, connexion, mort, dimension). Les règles chiffrées sont **pures** et testées à leurs bornes (`BleedingRules`,
`FractureRules`, `InfectionRules`, `PillRules`) ; les seuils viennent de `oneforallsurvival-medical.toml`, les médicaments et
les objets de soin de **données** rechargeables (`pill_families`, champ `treats` de `medical_items`). Les pertes de vie
passent par des **sources de dégâts normales** à répartition First Aid (feature 35 : saignement sur la partie qui saigne,
infection sur le torse) : le plancher des blessés de M1 les borne sans code de plus (`DamageOrigin` les classe « monde »).
Tout ce qui s'écrit au dossier passe par `MedicalRecords.append` (M3).

**Tech Stack :** Forge 47.4.28, Java 17, First Aid 1.20.1-1.1, Medical Remedies 1.3.0.0, Hospitals 4.0.0, JUnit, GameTests
(sans puis avec le pack), banc à deux vrais clients (`tools/minecraft/deux-clients.ps1`), E2E sur serveur dédié avec le pack.

**Spec :** [le métier de médecin](../../specs/archive/2026-11-08-metier-medecin-design.md) : §2 (échecs : « un citoyen qui regarde
quelqu'un saigner sans rien pouvoir faire », « une blessure, une infection ou un dégât du monde qui tue directement », « un
joueur blessé qui ne peut plus rien faire »), §4 (deux niveaux de soin ; actions réservées), features **36** (hémorragie),
**37** (fractures), **43** (infection des plaies), **34** (pilules utiles), **35** (lignes saignement et infection du tableau),
**38 A** (« les saignements, infections et fractures ne descendent jamais sous le plancher »), **49** (lignes du dossier),
**40** (diagnostic : lignes laissées à M4 par le plan M2), §6 (M4), §8 (GameTests : « un saignement léger s'arrête au
pansement », « une fracture garde son malus jusqu'à la consolidation », « une infection ne tue pas »), §9.

**Base :** les lots M1, M2 et **M3 livrés** ([plan M3](2026-12-10-lot-medecin-3.md) : la paillasse, `MedicalRecords`,
`BenchKind`, `RecordKind`), [vérification M1](../../../verifications/lot-m1.md), [vérification M2](../../../verifications/lot-m2.md),
[revue M1 et M2](../../../verifications/revue-m1-m2.md). **Ce plan ne commence pas avant que la tâche 7 de M3 soit commitée.**

## Ce qui existe déjà (relu dans le code le 10/12/2026, `974d3f6` ; à relire au début de la tâche 0 après M3)

| Pièce | Où | État |
|---|---|---|
| Corps | `medical/FirstAidBody` (`parts`, `part`, `healTo`, `set`, `index`, `adjustDamage(event, DamageRule(before, after, max))`, `healers`) | livré (M1) ; seul contact avec First Aid |
| Plancher | `WoundEvents.onFirstAidDamage` (priorité `LOWEST`, **monde seulement**), `WoundFloor.clamp`, `floorPoints`, `isWounded`, effet « Blessé » ; `DamageOrigin.classify` (monde, joueur, toujours mortel) | livré ; **toute source du mod hors tag `always_lethal` est « monde » : bornée par le plancher** |
| Soin ciblé | `TreatmentService` (`open`, `choose`, `finish`, `giveUp`, interruptions), `CareItems` (`medical_items/*.json` : `heal`, `use_ticks`, `cap`, `own_flow`, `effects`, `clears`, `returns`), `CareItem`, `CareRules`, `CareGate`, `CarePackets` (`Open`, `Choose`, `Progress`, `Takeover`) | livré ; `finish` est le point où un soin se termine |
| Données de soin | `medical_items/hospitals.json` (`hospitals:tourniquet: {}`, sans effet), `marbledsfirstaid.json` (dont `splint`, soin 4 points, Vitesse 1200, retire Lenteur, 2 usages), `oneforallsurvival.json` (bandage de fortune : 2 points, 60 tics, plafond 0,5) | à compléter (champ `treats`) |
| Répartition | `data/oneforallsurvival/firstaid/damage_distributions/electric_fence.json` (`firstaid:static`, algorithme `firstaid:standard`, `partMap`) ; type de dégâts `data/oneforallsurvival/damage_type/electric_fence.json` | modèle des types de M4 |
| À terre, convalescence | `DownedService`, `DownedState`, `ConvalescentEffect`, `MedicalEffects.onEffectRemove` (garde de `MobEffectEvent.Remove`, E5 du M2) | livré ; un joueur à terre ne perd plus rien |
| Diagnostic | `Diagnosis` (parties, blessé, à terre, convalescence, effets), `DiagnosisPacket` 50, `StethoscopeService`, `client/DiagnosisScreen`, `DiagnosisLayout` | livré ; **lignes saignement, fracture, infection laissées à M4** (plan M2, « Hors de ce lot ») |
| Dossier | `medical/record/MedicalRecords.append`, `RecordKind { CARE, FIRST_AID, DOWNED, REVIVED, NOTE }` | livré par M3 (à relire) |
| Paillasse | `BenchKind.DOCTOR`, tag `oneforallsurvival:bench/doctor` (vide), `BenchRouting` : un objet du mod au tag se fabrique à la paillasse ; recettes d'Hospitals, Medical Remedies et First Aid y sont déjà | livré par M3 |
| Réseau | `BenchNetwork.PROTOCOL` (« 19 » au 10/12 ; Policier « 20 », Maire « 21 », Médecin M3 la valeur suivante) | à monter **une fois** (tâche 8) |

## Faits établis à l'écriture du plan (10/12/2026, lecture des jars, rien d'exécuté)

| # | Fait | Source | Conséquence |
|---|---|---|---|
| E1 | First Aid pose ses malus par des **effets de potion vanilla** décrits en données : `blindness_head` et `nausea_*` (`firstaid:on_hit`, durées par seuil de dégâts reçus), `mining_fatigue_arms` (`firstaid:constant`, niveau 3 sous 25 % de la santé de la partie, 2 sous 50 %, 1 sous 75 %), `slowness_legs_and_feet` (3 sous 33 %, 2 sous 60 %, 1 sous 80 %), `weakness_body` (2 sous 25 %, 1 sous 50 %) | Python sur `data/firstaid/firstaid/debuffs/` du jar 5531834 | La fracture ne peut pas « retenir » le malus de First Aid : il suit la santé de la partie. Le mod pose **ses propres** malus de fracture, calqués sur ceux de First Aid (tâche 4, F2) |
| E2 | Medical Remedies 1.3.0.0 a un objet **`splint`** (attelle) : recette de table, 2 usages, soin de 4 points, donne Vitesse 1200 tics et retire Lenteur ; `antibiotic_pills` (retire Poison et Wither) et `vitamin_pills` aussi | `lot-m1.md` (F7), jar 9506080 | Le cahier (écrit sur la 1.2.1.0) prévoit une attelle « du mod » : règle du cahier §2 (« le geste existe-t-il déjà ? ») : question **Q3** |
| E3 | Les 45 pilules d'Hospitals : `pill_1` paracétamol, `pill_2` ibuprofène, `pill_11` amoxicilline, `pill_12` azithromycine, `pill_13` céphalexine, `pill_18` prednisone, `pill_19` hydrocortisone, `pill_22` oxycodone, `pill_23` hydrocodone (les 9 du cahier §5-34) ; les 36 autres (vitamines, antidépresseurs…) sont sans effet. **Aucune pilule n'a de recette** (E1 du plan M3) : leur seule source sera la chaîne de pharmacie (M6) | `assets/hospitals/lang/en_us.json`, recettes du jar | Les 9 id sont fixés ; l'approvisionnement avant M6 est la question **Q1** |
| E4 | `hospitals:scrub_sink` (lavabo chirurgical) et `hospitals:hand_sanitiser_dispenser` (distributeur de gel) existent, **sans aucun geste** (classes de blocs simples : E2 du plan M3) | jar `h2fZRbSr` | La feature 43 leur donne leur geste (tâche 6) |
| E5 | `MobEffectEvent.Applicable` (Forge 47) permet de **refuser** qu'un effet s'applique (`setResult(DENY)`), sans l'annuler après coup | API Forge 1.20.1 (à relire en F3) | « Suspendre les malus de First Aid » (antalgiques) sans toucher à une vraie potion du joueur (tâche 7) |
| E6 | Un dégât du mod passe par `hurt(source)` : `DamageOrigin.classify` le range « monde » s'il n'a pas d'auteur joueur et n'est pas dans `always_lethal` ; `WoundEvents` borne alors toute chute de la tête ou du torse au plancher (1 point) et la somme au plancher des blessés | code (`WoundEvents`, `DamageOrigin`) | Un saignement ou une infection **ne peut pas tuer** sans règle de plus ; le test le prouve (tâche 2) |

## Faits à prouver avant de s'appuyer dessus (tâche 0)

| # | Fait supposé | Tâches | Si faux |
|---|---|---|---|
| F1 | `FirstAidLivingDamageEvent` donne, par partie, les points **retirés par ce coup** (`before` moins `after`) ; un coup de zombie, d'épée, de flèche, de TNT et une chute les répartissent comme attendu (chute : jambes et pieds) | 2, 4 | Seuils lus sur le dégât vanilla et la partie touchée par le tableau de répartition de First Aid |
| F2 | Des types de dégâts du mod (huit, un par partie) avec une répartition `firstaid:static` à une seule partie sont chargés par First Aid depuis `data/oneforallsurvival/firstaid/damage_distributions/` et **touchent bien cette partie seule** ; `#minecraft:bypasses_cooldown` et `bypasses_armor` les laissent passer à chaque intervalle | 2, 6 | Une seule source `bleeding` et une redirection de la partie dans l'écouteur (`FirstAidBody.adjustDamage` avec la partie portée par l'état du tic) |
| F3 | Un modificateur d'attribut à UUID fixe (vitesse de marche, vitesse de minage, vitesse d'attaque) posé et retiré par le serveur se sauve avec le joueur, revient à la connexion (ou est reposé à la connexion) et **ne gêne pas** les effets de First Aid (qui retire seulement ses propres potions) ; `MobEffectEvent.Applicable` refuse bien `slowness`, `mining_fatigue`, `weakness`, `blindness`, `nausea` quand on le demande | 4, 7 | Effets de potion du mod à la place (effets propres, icône comprise) |
| F4 | Une pilule d'Hospitals avalée déclenche `LivingEntityUseItemEvent.Finish` avec son objet (aliment à durée) ; sa famille se lit par son identifiant | 7 | `LivingEntityUseItemEvent.Start` pour la détection, `Finish` pour l'effet |
| F5 | Un clic droit sur `scrub_sink` ou `hand_sanitiser_dispenser` arrive à `PlayerInteractEvent.RightClickBlock` (le bloc ne le consomme pas) | 6 | Dessus : `hand` laissée au bloc ; sinon événement annulé et geste refait |
| F6 | Un joueur qui tombe de 6 à 12 blocs (jambes et pieds) retire à ses jambes/pieds assez pour passer le seuil de fracture choisi ; un coup d'épée de fer, de hache de fer et un creeper sur un bras aussi, et une chute de 4 blocs **non** | 4 | Seuils recalés sur les mesures (écrites dans `lot-m4.md`) |
| F7 | `Level.getGameTime()` du monde principal sert de temps du monde pour la consolidation ; il ne progresse que serveur lancé ; un joueur déconnecté qui revient après N tics retrouve sa consolidation avancée de N | 5 | Un compteur de jours (`getDayTime`) |
| F8 | Le scénario de relance du serveur d'essai conserve l'état entier d'un joueur (saignement, fracture, infection, plâtre) et le recalcule à la connexion | 1 | Sauvegarde dans le monde (`SavedData`) à la place de `PERSISTED_NBT_TAG` |

### Résultats de la tâche 0 (10/12/2026) : ce qui change pour les tâches suivantes

Détail et chiffres : [vérification M4](../../../verifications/lot-m4.md).

- **F2, tâche 2** : First Aid range ses répartitions par **`message_id`**, pas par identifiant du type. Les huit types
  `bleeding_<partie>` (et `infection`) ont chacun leur `message_id` propre, donc leur message de mort dans les deux langues.
  Un dégât plus grand que ce que la partie a encore **déborde** sur d'autres parties : un saignement ne retire jamais plus
  que la vie restante de sa partie (`shouldHurt`).
- **F6 faux pour le creeper** : une explosion répartit ses points sur les huit parties (creeper à 2 blocs : 3,0 chacune ;
  TNT à 2 ou 3 blocs : 3,0 à 4,2). Aucun creeper ne fracture.
- **Tâche 2, à traiter** : avec le seuil léger à 3,0, un creeper à 2 blocs ferait saigner les huit parties à la fois. La
  tâche 2 ne retient d'une explosion qu'**une** partie (la plus touchée).
- **F3** : la vitesse de minage n'a pas d'attribut en 1.20.1 : elle passe par `PlayerEvent.BreakSpeed`, comme « Blessé ».
- **Tâche 7** : les pilules d'Hospitals posent déjà leurs effets (nausée, lenteur, cécité…), à côté de ceux du mod.
- **Tâche 8** : protocole relu à « 24 » (donc 25 si rien ne l'a monté d'ici là), identifiants de paquets libres à partir
  de 58 (à relire).

## Global Constraints

- Textes joueurs en français avec accents (`fr_fr` et `en_us`) ; jamais « SolarTown ». Le serveur fait foi ; tout geste est
  revérifié (objet en main, même pile, patient à portée et en vue, rôle, partie encore blessée).
- **Aucune de ces blessures ne tue, ne met à terre, ne descend sous le plancher des blessés** (cahier 38 A) : un joueur qui
  saigne, boite et fait de la fièvre reste en vie, tête et torse au-dessus de zéro, même mort de faim ou noyé en plus. Le vide
  et `/kill` tuent toujours. Les durées longues se comptent sur le **temps du monde** (consolidation) ; saignement et infection
  ne progressent que **joueur connecté**.
- Toutes les règles chiffrées sont des fonctions pures testées à leurs bornes (aucune lecture d'un `Player` dedans) ; les
  seuils, intervalles, chances et durées sont des **réglages** (`oneforallsurvival-medical.toml`), jamais en dur.
- Toute lecture ou écriture des parties du corps passe par `FirstAidBody` ; toute ligne du dossier par
  `MedicalRecords.append` ; aucune ligne ne nomme un agresseur ni un groupe sanguin.
- Droits : premiers secours (saignement léger, attelle, bandage) ouverts à tous ; soins médicaux, plâtre, consolidation,
  diagnostic complet au médecin ; un `FakePlayer` n'est jamais médecin ; équipe niveau 2 garde la main ; refus clair.
- **Un citoyen doit toujours voir qui saigne et qui boite** : gouttes de sang visibles de tous, et indice sur l'écran de soin
  du soignant ; l'infection et le détail restent au médecin.
- Protocole : **une seule montée pour le lot**, à la première tâche qui change un paquet (tâche 8), valeur lue dans
  `BenchNetwork.PROTOCOL` à ce moment **+ 1** (« 19 » au 10/12 ; Policier P1 « 20 », Maire M1 « 21 », Médecin M3 la suivante :
  relire, jamais deviner) ; identifiants de paquets à partir du dernier utilisé + 1 (relire ; Policier 51-52, Maire 53, M3
  54 et suivants) ; essai « client à l'ancien protocole refusé » ; paquets bornés ; `toString` sans identifiant de joueur.
- GameTests : 8 par lot au plus, `@AfterBatch` qui fait partir les joueurs d'essai, efface les blessures et rend vie, effets,
  rôles, réglages ; espace fermé pour tout essai qui garde un joueur plusieurs secondes ; `doTick()` avant de lire une vie
  vanilla ; réglages de durée raccourcis dans un lot à part ; chaque lot passé **sans puis avec le pack**.
- Visuels finaux faits par Claude, style bricolage et récupération : icônes des effets (« Saignement », « Fracture »,
  « Mains propres », « Infecté », antalgique), objets (plâtre médical, éventuellement attelle), indices de l'écran de soin,
  lignes de la fiche de diagnostic ; chaque état capturé et regardé aux deux tailles (1280 × 720 et 320 × 240).
- Lancements : verrou Minecraft du poste (procédure du `CLAUDE.md` global, à donner à tout sous-agent qui lance), heure de
  fin annoncée et réveil programmé ; compiler `compileJava compileTestJava compileDevcontentJava` avant la prise ; aucune
  compilation pendant un lancement ; clients sur le second écran sans prise de souris.
- Wiki dans le même travail que le changement visible, selon [docs/wiki-instructions.md](../../wiki-instructions.md) lu **en
  entier**. Commits par chemins (`git commit -F <fichier> -- <chemins>`), jamais `-A`, `-N` ni `.`, jamais les fichiers
  étrangers (`art/films/`, `SondeT5Serveur.java`, `ScenesTelephone.java`, entrées « A ») ; sur `main` ; `git pull --rebase
  origin main` avant chaque poussée. **Pas d'export de jar.**

## Review Focus

1. **Une blessure qui tue ou qui met à terre** (échec du cahier §2) : saignement grave sur chaque partie, infection grave,
   plusieurs saignements à la fois, plus chute, faim, noyade : tête et torse au-dessus de zéro, aucun écran de mort ni état à
   terre ; le vide et `/kill` tuent. Tests : `SaignementGameTests` (tâche 2), `InfectionGameTests` (tâche 6),
   `BlessuresPlancherGameTests` (tâche 8).
2. **Un blessé coincé sans issue** : saignement léger sans pansement à portée, fracture sans attelle ni médecin, infection sans
   antibiotique : le malus reste **jouable** (un joueur qui boite marche, mine, se soigne par le bandage de fortune), la
   commande de l'équipe guérit chaque état. Tests : `SansIssueGameTests`.
3. **Un geste qui soigne trop** ou **qui ne soigne rien** : bandage sur saignement grave (refusé), garrot sur la tête ou le
   torse (refusé), plâtre sur une fracture déjà plâtrée, attelle sur une partie intacte, antibiotique hors infection : rien
   consommé ; plafond des premiers secours inchangé (M1). Tests : `SaignementGestesGameTests`, `FractureGestesGameTests`.
4. **Un malus qui disparaît trop tôt ou ne part jamais** : soin de la partie sans consolidation, relance du serveur, mort,
   changement de dimension, lait, `removeAllEffects`, pilule curative de Medical Remedies. Tests : `FractureMalusGameTests`,
   `PersistanceBlessuresGameTests`.
5. **Un citoyen qui voit trop ou pas assez** : il voit les gouttes, l'indice « saigne » et la fracture visible sur l'écran de
   soin ; il ne reçoit **jamais** une fracture cachée, un stade d'infection ni une ligne de dossier (octets lus). Tests :
   `VisibiliteBlessuresGameTests`.
6. **Pilule qui dépasse son rôle** : une pilule d'une famille sans effet qui soigne, une famille qui se cumule, une nausée
   absente, un antibiotique qui compte hors infection, un corticoïde qui accélère un plâtre qui n'existe pas. Tests :
   `PillRulesTest`, `PilulesGameTests`.

---

## Décisions de Killian déjà prises (cahier, §9 et plans M1 à M3)

- **2026-12-03** : le monde ne tue plus ni ne met à terre ; saignements, infections et fractures **ne descendent jamais sous le
  plancher** ; bandage de fortune : « arrête un saignement léger ».
- **2026-11-11** : pas de groupe sanguin ; **09/12/2026** : tout ce que demande le cahier, aucune version réduite ; essais à
  deux vrais clients, E2E, wiki, liste d'essais, revue critique ; pas d'export de jar.

## Questions à Killian

Fichier : `.superpowers/sdd/2026-12-10-lot-medecin-4/questions.md` (cinq questions). **Tant qu'une réponse manque, le plan
applique la recommandation** ; ces réponses font autorité sur tout texte du plan qui les précède.

| Question | Recommandation appliquée | Tâches touchées |
|---|---|---|
| Q1. Aucune pilule d'Hospitals ne se fabrique avant la chaîne de pharmacie (M6) : sans source, antibiotiques et corticoïdes ne servent à rien en M4. | **A : recettes provisoires** des 9 pilules à la paillasse, retirées par M6 | 7 |
| Q2. Hémorragie interne, fracture ouverte, fracture cachée et infection grave ne se guérissent que par l'opération et la radiographie (M5). | **A : tout est actif dès M4**, la commande de l'équipe guérit en attendant M5 | 2, 4, 5, 6, 8 |
| Q3. Le cahier prévoit une attelle « du mod » ; Medical Remedies 1.3.0.0 en a une. | **A : réutiliser `marbledsfirstaid:splint`** | 5 |
| Q4. Durée de la consolidation (« une session RP au départ »). | **A : 60 minutes de monde** | 5 |
| Q5. Film du médecin : à la fin de M4 (todo) ou du métier complet (M6) ? | **A : à la fin de M6**, M4 ne livre que ses captures | 11 |

## Choix de l'auteur (cas limites, l'option la plus simple ; contestables)

Valeurs de départ, **toutes réglables** (`oneforallsurvival-medical.toml`, section `wounds`), à équilibrer avec Killian :

| Réglage | Départ | Sens |
|---|---|---|
| `bleedLightPoints` / `bleedSeverePoints` | 3,0 / 4,0 | points retirés **à une partie** par un seul coup pour la faire saigner (léger, grave) ; un membre à 4 points : 75 % puis tout ; recalé par la tâche 0 (2,0 / 3,0 faisait saigner grave à chaque coup de poing de zombie) |
| `bleedInternalPoints` | 4,0 | points retirés au **torse** (6 points) qui provoquent une hémorragie interne |
| `bleedLightSeconds` / `bleedSevereSeconds` / `bleedInternalSeconds` | 8 / 4 / 6 | intervalle entre deux pertes |
| `bleedLossPoints` | 0,5 | points perdus à chaque intervalle (sur la partie qui saigne ; sur le torse pour l'interne) |
| `internalSlowFactor` | 3 | un premier secours rend l'intervalle d'une hémorragie interne trois fois plus long |
| `fractureFallPoints` / `fractureHitPoints` | 3,0 / 4,0 | points retirés à une jambe ou un pied par une chute, à un membre par un coup violent |
| `fractureOpenPoints` / `fractureOpenChance` | 4,0 / 0,35 | coup « le plus fort » et chance de fracture ouverte |
| `fractureHiddenChance` | 0,30 | part des fractures cachées |
| `splintReduction` | 0,5 | part du malus ôtée par l'attelle |
| `consolidationMinutes` | 60 | temps du monde entre le plâtre et la guérison (Q4) |
| `corticoidBonusMinutes` / `corticoidMaxDoses` | 6 / 3 | minutes ôtées au temps restant par dose, doses comptées |
| `infectionCheckSeconds` / `infectionBaseChance` | 60 / 0,02 | contrôle d'une plaie ouverte, chance de base |
| `infectionDirtyHandsFactor` / `infectionDirtyInstrumentFactor` | 3 / 5 | multiplicateurs (mains sales ; instrument sale : câblé par M5) |
| `infectionLocalMinutes` / `infectionFeverMinutes` | 20 / 20 | temps **connecté** avant le stade suivant sans traitement |
| `antibioticDoses` / `doseGapSeconds` | 3 / 120 | doses d'une famille antibiotique pour guérir une infection locale ou fiévreuse ; écart minimum |
| `cleanHandsMinutes` | 5 | durée des mains propres |
| `painkillerSeconds` / `opioidSeconds` | 90 / 240 | suspension des malus de First Aid (« plus faiblement que la morphine ») |
| `pillRepeatSeconds` | 120 | écart sous lequel la même famille ne fait rien de plus et donne une nausée |

Autres choix :
- **Une source de dégâts par partie** pour le saignement (huit types `bleeding_<partie>` et huit répartitions JSON à une
  partie) : « la partie qui saigne » (cahier 35) sans mécanisme caché ; infection : un type `infection`, répartition sur le torse.
- **Saignement par partie** : la **tête** et le **torse** n'ont pas de garrot (le cahier ne le propose que pour un membre) ; un
  saignement grave de la tête ou du torse ne s'arrête que par un soin du médecin. Les pieds comptent comme des membres.
- **Mains sales par défaut** : le soignant n'a des mains propres que s'il s'est lavé dans les `cleanHandsMinutes` ; le risque
  d'infection ne dépend des mains qu'au **moment d'un soin sur une plaie ouverte**.
- **Antalgiques et malus de fracture** : « suspendent les malus de First Aid » est lu comme **tous** les malus du mod calqués sur
  ceux de First Aid, fracture comprise ; ils ne guérissent rien et ne suspendent ni le saignement ni l'infection.
- **Dossier** : lignes écrites quand un état est **révélé ou soigné**, jamais à l'instant où naît une fracture cachée (sinon la
  radiographie ne servirait à rien) : fracture constatée ou plâtrée, consolidation finie, infection contractée (stade), cure finie.
- **Pilules d'une famille sans effet** (36 sur 45) : aucun effet ; leur tag d'Hospitals est inchangé.
- **Mort et réapparition** : tout l'état des blessures s'efface à la mort (par le vide ou `/kill`), comme l'état à terre.
- **Commande de l'équipe** : `/medical cure <joueur> [saignement|fracture|infection|tout]` (niveau 2), sur le modèle de
  `/medical revive` ; sert aussi aux essais et au dépannage (Q2 A).
- **Pas d'autre son** que ceux de M2 pour le médecin, sauf un son de fin de plâtre et de goutte de sang tous les trois
  intervalles (`MedicalSounds`) ; contestable.

## Conflits possibles avec les lots Policier, Maire et M3 (en parallèle)

- **M3** : `RecordKind`, `MedicalRecords` (une constante et un appel), `BenchKind`/`bench/doctor` (le tag reçoit du contenu :
  lire le fichier **à jour** avant de l'éditer), `lang/*.json`, `wiki/data/medecin.json`. M4 attend la tâche 7 de M3.
- **Policier P1** : `RoleGate`, `table_only.json` (M4 n'y touche pas), `PoliceRegistry`, tag `medical_care` partagé en lecture.
  **Maire M1** : `BenchNetwork` (protocole), `lang`. M4 relit `BenchNetwork` avant sa montée et ne prend jamais une valeur déjà
  prise.
- **Fichiers partagés à relire juste avant chaque édition** et à commiter aussitôt par chemins : `BenchNetwork.java`,
  `OneForAllSurvival.java`, `MedicalRegistry.java`, `MedicalConfig.java`, `Diagnosis.java`, `CareItems.java`,
  `TreatmentService.java`, `lang/fr_fr.json`, `lang/en_us.json`, `tasks/todo.md`, `docs/a-tester-par-killian.md`.
- **Lot M5** (écrit plus tard) : il branche l'instrument sale (`InfectionRules` prend déjà ce paramètre), l'opération et la
  radiographie qui guérissent les états de la question Q2.

### Task 0: Preuves préalables (aucun code de production)

**Files :**
- Create : `docs/verifications/lot-m4.md` (section « Preuves préalables »), sonde jetable `SondeM4GameTests` (devcontent,
  retirée avant le commit)
- Lire : `FirstAidBody`, `WoundEvents`, `DamageOrigin`, `TreatmentService.finish`, `CareItems`, `Diagnosis`, `DownedService`
  (état du dépôt après M3), les jars (`javap`, Python avec `-I`)

- [ ] **Step 1 :** recopier E1 à E6 dans `lot-m4.md` avec leur source, en relançant chaque relevé.
- [ ] **Step 2 :** F1, F2, F6 avec le pack, sous le verrou : un `JoueurDeTest` reçoit coup de zombie, d'épée de fer, de hache,
  flèche, TNT, chutes de 4, 6, 8 et 12 blocs ; parties avant et après au journal ; huit types de dégâts d'essai à
  répartition à une partie et leur effet sur chaque partie ; tableau « coup → points retirés par partie » dans `lot-m4.md`.
  **Les réglages de départ du tableau « Choix de l'auteur » se recalent sur ces mesures** (écrire l'écart).
- [ ] **Step 3 :** F3, F4, F5, F7, F8 : modificateur d'attribut persistant, refus d'un effet par `Applicable`, pilule avalée,
  clic sur le lavabo, temps du monde après déconnexion, relance du serveur d'essai.
- [ ] **Step 4 :** **corriger ce plan** si un fait tombe (en particulier F2 : repli à une source unique) avant la tâche 1 ;
  relire `BenchNetwork.PROTOCOL` et les identifiants libres, noter la valeur de la tâche 8.

**Preuve de sortie :** huit faits « établi » ou « faux, voici la conséquence », le tableau des coups, les réglages recalés.
**Estimation :** 3 à 5 h.

### Task 1: Le socle des blessures durables

**Files :**
- Create : `medical/BodyWounds.java` (état persistant : lecture et écriture NBT dans `PERSISTED_NBT_TAG`, clé
  `oneforallsurvival_wounds`), `medical/Wound.java` (`record` : partie, genre, depuis, données), `medical/WoundKind.java`,
  `medical/WoundsService.java` (tic, connexion, mort, dimension, clone), `medical/WoundRules.java` (pur : un état par partie,
  compatibilités)
- Modify : `medical/MedicalRegistry.java` (écouteurs), `medical/MedicalConfig.java` (section `wounds`, tous les réglages du
  tableau avec leurs bornes), `medical/MedicalCommands.java` (`/medical cure`, niveau 2), `lang/*.json`
- Test : `BodyWoundsTest` (JUnit : NBT, ancienne donnée absente, valeur corrompue ignorée), `WoundRulesTest` ; GameTests
  `BlessuresSocleGameTests` (lot `medecin_blessures`)

**Interfaces :**
- Produces : `enum WoundKind { BLEED_LIGHT, BLEED_SEVERE, BLEED_INTERNAL, FRACTURE, INFECTION }` ; `record Wound(EnumPlayerPart
  part, WoundKind kind, long sinceGameTime, int a, int b)` (champs numériques réservés au genre : documentés par genre) ;
  `BodyWounds.get(Player) : List<Wound>`, `of(Player, EnumPlayerPart)`, `add(Player, Wound)`, `replace`, `remove`,
  `clear(Player)` ; `WoundsService.onServerTick/onLoggedIn/onLivingDeath/onClone/onChangedDimension` ; commande
  `/medical cure <joueur> [saignement|fracture|infection|tout]`.

- [ ] **Step 1 : JUnit rouges** (`BodyWoundsTest`, `WoundRulesTest`) puis GameTests rouges : `unEtatSeSauveEtSeRelit`, `laMortEfface
  Tout`, `laCommandeDeLEquipeGuerit` (niveau 0 refusé), `uneAncienneSauvegardeNEstPasCasse` (clé absente), `lEtatSuitLeJoueurAuClone`.
- [ ] **Step 2 :** implémenter ; aucune règle de genre ici, seulement l'état, sa persistance et un tic vide que chaque genre
  complète ; la relance du serveur d'essai (F8) relit l'état entier.
- [ ] **Step 3 :** mutations vues rouges : état non effacé à la mort ; ancienne donnée qui plante. Commit « feat(m4): l'état des
  blessures durables ».

**Preuve de sortie :** JUnit, GameTests, relance du serveur d'essai. **Estimation :** 4 à 6 h.

### Task 2: Hémorragie : déclenchement, perte de vie, répartition (36, 35)

**Files :**
- Create : `medical/BleedingRules.java` (pur), `medical/BleedingService.java`, huit types de dégâts
  `data/oneforallsurvival/damage_type/bleeding_<partie>.json` et huit répartitions
  `data/oneforallsurvival/firstaid/damage_distributions/bleeding_<partie>.json` (à une partie ; générés par un script jetable,
  relus), `data/oneforallsurvival/tags/damage_type/bleeding_causes.json` (arme, projectile, attaque de mob, explosion),
  `data/minecraft/tags/damage_type/bypasses_cooldown.json` et `bypasses_armor.json` (ajout des huit types : **lire les fichiers
  à jour avant de les éditer**)
- Modify : `medical/WoundsService.java`, `medical/MedicalRegistry.java`, `medical/MedicalConfig.java`, `lang/*.json`
- Test : `BleedingRulesTest` ; GameTests `SaignementGameTests` (lot `medecin_saignement`)

**Interfaces :**
- Produces : `BleedingRules.classify(EnumPlayerPart part, float pointsRemoved, boolean fromListedCause, Thresholds)
  : Optional<WoundKind>` (tête et torse : léger ; torse au-dessus de `bleedInternalPoints` : interne ; membre au-dessus de
  `bleedSeverePoints` : grave) ; `BleedingRules.intervalTicks(WoundKind, boolean slowed, Config)` ;
  `BleedingRules.shouldHurt(float[] current, int[] max, int part, float floorPoints, float limbFloor) : boolean` (faux au
  plancher : **aucun dégât, aucun son de coup**) ; `BleedingService.onFirstAidDamage(FirstAidLivingDamageEvent)` (écouteur qui
  lit les points retirés par partie, **après** le plancher du monde) ; `BleedingService.tick(ServerPlayer)`.
  États internes : un saignement par partie ; un coup plus fort remplace un saignement plus faible, jamais l'inverse.

- [ ] **Step 1 : JUnit rouges** (`BleedingRulesTest` : seuils aux bornes, torse, tête, pieds, cause non listée, intervalles,
  `shouldHurt` au plancher, NaN refusés) puis GameTests rouges : `unCoupFortFaitSaigner` (épée, zombie, flèche, TNT : la partie
  touchée), `unCoupFaibleNeFaitPasSaigner`, `uneChuteNeFaitPasSaigner` (cause non listée), `unSaignementPerdDeLaVie`
  (intervalle, partie qui saigne, répartition à cette seule partie), `unSaignementNeTuePas` (dix minutes accélérées : tête et
  torse à `criticalLimbFloor`, vie au plancher, ni mort ni à terre : **échec du cahier §2**), `unSaignementSArreteAuPlancher`
  (plus de dégât, plus de son), `unJoueurATerreNeSaignePas`, `leVideTueQuandMemeUnSaigneur`, `uneHemorragieInterneSeDeclareAuTorse`
  (Q2 A : active), `lesGouttesSeVoient` (particules reçues par un témoin).
- [ ] **Step 2 :** implémenter ; gouttes de sang : particules de poussière rouge posées par le **serveur** à l'endroit de la
  partie (visibles de tous, sans code client) ; message « Vous saignez au bras gauche » une fois par saignement.
- [ ] **Step 3 :** mutations vues rouges : saignement qui ignore le plancher ; une seule source pour toutes les parties ; le
  saignement continue chez un joueur déconnecté (le tic ne tourne que connecté). Passe complète sans puis avec le pack.
  Commit « feat(m4): l'hémorragie (36) et sa répartition (35) ».

**Estimation :** 6 à 9 h.

### Task 3: Hémorragie : les gestes (premiers secours, garrot, soins)

**Files :**
- Create : `data/oneforallsurvival/effects` n'existe pas : effet `medical/TourniquetEffect.java` (vue du garrot, icône),
  `assets/oneforallsurvival/textures/mob_effect/{bleeding,tourniquet}.png`
- Modify : `medical/CareItems.java` et `CareItem.java` (champ de données `treats` : `bleed_light`, `bleed_severe`,
  `tourniquet`, plus `fracture_splint` et `fracture_cast` pour la tâche 5), `medical/TreatmentService.java` (`finish` : appelle
  `BleedingService.treat(patient, part, care)` avant le soin de la partie), `medical/CareRules.java` (aucun soin de **vie** sur
  une partie qui saigne **grave** tant qu'elle n'est pas arrêtée : refus clair, rien consommé), `medical_items/*.json`
  (`bandage de fortune`, `bandaid`, `bandages`, `firstaid:bandage`, `plaster` : `bleed_light` ; `hospitals:tourniquet` :
  `tourniquet` ; `medkit`, `first_aid_kit`, `medical_bag`, seringues médicales : `bleed_light`, `bleed_severe`),
  `medical/MedicalConfig.java`, `lang/*.json`
- Test : `CareItemsTest` (champ `treats`) ; GameTests `SaignementGestesGameTests` (lot `medecin_saignement_gestes`)

**Interfaces :**
- Produces : `BleedingService.treat(ServerPlayer patient, EnumPlayerPart part, CareItem care, boolean byDoctor) :
  TreatResult` (`enum TreatResult { NOTHING, STOPPED, SLOWED, TOURNIQUET, REFUSED }`) ; effet `oneforallsurvival:tourniquet` (malus
  du membre : vitesse ou minage selon la partie, tableau `fracture_malus` partagé avec la tâche 4) ; retrait du garrot par un
  soin médical **de cette partie**.

- [ ] **Step 1 : GameTests rouges** : `leBandageDeFortuneArreteUnSaignementLeger` (cahier §8), `unPansementArreteUnSaignementLeger`,
  `unPremierSecoursNArretePasUnSaignementGrave` (refusé, rien consommé), `leGarrotArreteUnSaignementGraveDeMembre` (malus du membre
  posé), `leGarrotSurLaTeteOuLeTorseEstRefuse`, `unSoinMedicalArreteToutEtRetireLeGarrot` (« tant qu'un médecin n'a pas soigné »),
  `lHemorragieInterneEstSeulementRalentie` (intervalle × `internalSlowFactor`), `unCitoyenSoigneLeSaignementLegerSurAutrui`,
  `unSoinMedicalResteReserve` (M1 inchangé).
- [ ] **Step 2 :** implémenter ; l'objet n'est consommé qu'à la fin d'un soin réussi (règle de M1) ; un soin qui n'arrête rien
  (partie ne saignant pas) soigne la vie comme avant.
- [ ] **Step 3 :** icônes finales des deux effets, capturées dans l'inventaire et regardées ; mutations vues rouges : bandage qui
  arrête un saignement grave ; garrot sur le torse accepté ; garrot jamais retiré par le médecin. Commit « feat(m4): arrêter un
  saignement ».

**Estimation :** 5 à 8 h.

### Task 4: Fractures : déclenchement, malus durable, états (37)

**Files :**
- Create : `medical/FractureRules.java` (pur), `medical/FractureService.java`, `medical/FractureEffect.java` (icône, vue des
  fractures), `data/oneforallsurvival/fracture_malus/default.json` (tableau partie → malus : jambes et pieds : vitesse de
  marche ; bras : vitesse de minage et d'attaque ; valeurs calquées sur `slowness_legs_and_feet` niveau 2 et
  `mining_fatigue_arms` niveau 2 de First Aid, E1), `medical/FractureMalus.java` (chargeur de données rechargeable, modèle
  `CareItems`), `assets/oneforallsurvival/textures/mob_effect/fracture.png`, `data/oneforallsurvival/tags/damage_type/fracture_causes.json`
- Modify : `medical/WoundsService.java`, `medical/MedicalRegistry.java`, `medical/MedicalConfig.java`, `lang/*.json`,
  `medical/MedicalEffects.java` (la garde de `MobEffectEvent.Remove` couvre la nouvelle vue)
- Test : `FractureRulesTest`, `FractureMalusTest` (JUnit : lecture des données, valeur absente, bornes) ; GameTests
  `FractureGameTests`, `FractureMalusGameTests` (lot `medecin_fracture`)

**Interfaces :**
- Produces : `FractureRules.classify(EnumPlayerPart, float pointsRemoved, DamageKind kind, double roll, double rollHidden,
  Thresholds) : Optional<Fracture>` (`record Fracture(boolean open, boolean hidden)` ; les **membres** seulement ; chute :
  jambes et pieds ; seuil et chance par réglages) ; `FractureRules.malus(Fracture, boolean splinted, double reduction) :
  double` ; `FractureService.onFirstAidDamage` ; `FractureService.isVisible(Wound)` ; `FractureMalus.of(EnumPlayerPart) :
  List<AttributeEffect>` ; modificateurs d'attribut à **UUID fixe par partie**, posés et retirés par le serveur.

- [ ] **Step 1 : JUnit rouges** puis GameTests rouges : `uneChuteDeHauteurFracture` (jambes ou pieds), `unePetiteChuteNeFracturePas`,
  `unCoupVioletSurUnMembreFracture`, `laTeteEtLeTorseNeSeFracturentPas`, `unePartieSoigneeGardeSonMalus` (cahier §8 : vie
  remontée, malus encore là), `unEffetDeLaitNEnleveRien`, `uneFractureSurvitALaRelance` (F8), `uneFractureOuverteExisteSurLesCoupsLesPlusForts`
  (Q2 A : active ; chance par jet injecté), `uneFractureCacheeNeSeVoitPas` (aucun paquet de fracture reçu par un témoin ni par
  un citoyen), `laMortEffaceLesFractures`, `leMalusEstJouable` (un joueur à la jambe fracturée marche et mine plus lentement,
  **ne s'arrête pas**).
- [ ] **Step 2 :** implémenter ; les malus se lisent des données (pas de nombre en dur) ; un joueur peut cumuler une fracture par
  partie ; effet visible « Fracture » (icône) sans durée, posé et retiré par le serveur.
- [ ] **Step 3 :** mutations vues rouges : malus levé quand la partie est soignée ; fracture de la tête ; fracture cachée
  envoyée au client. Passe complète sans puis avec le pack. Commit « feat(m4): fractures et malus durable ».

**Estimation :** 6 à 9 h.

### Task 5: Attelle, plâtre médical, consolidation (37)

**Files :**
- Create : `medical/CastItem.java` (plâtre médical), `medical/ConsolidationRules.java` (pur), `medical/ConsolidationService.java`,
  `data/oneforallsurvival/recipes/medical_cast.json` (table ; part à la paillasse par le tag),
  `assets/oneforallsurvival/textures/item/medical_cast.png`, `models/item/medical_cast.json`
- Modify : `medical/MedicalRegistry.java` (objet, onglet créatif), `data/oneforallsurvival/tags/items/medical_care.json`
  (plâtre : réservé au médecin) et `tags/items/bench/doctor.json` (plâtre : fabriqué à la paillasse ; **relire ces deux
  fichiers à jour avant de les éditer**), `medical_items/marbledsfirstaid.json` (`splint` : `treats: fracture_splint`, Q3 A) et
  `oneforallsurvival.json` (`medical_cast` : `treats: fracture_cast`, réservé au médecin), `medical/TreatmentService.java`,
  `medical/MedicalConfig.java`, `medical/record` (ligne `FRACTURE`), `lang/*.json`
- Test : `ConsolidationRulesTest` ; GameTests `FractureGestesGameTests`, `ConsolidationGameTests` (lot
  `medecin_consolidation`, `consolidationMinutes` raccourci)

**Interfaces :**
- Produces : `ConsolidationRules.remaining(long sinceGameTime, long nowGameTime, int fullMinutes, int corticoidDoses,
  int bonusMinutes) : long` (jamais négatif, jamais au-dessus de la durée pleine) ; `FractureService.splint(patient, part)`,
  `cast(patient, part, healer) : CastResult` (`enum CastResult { OK, NO_FRACTURE, ALREADY_CAST, HIDDEN, OPEN }`) ; ligne de
  dossier `FRACTURE` à la constatation, au plâtre et à la consolidation.

- [ ] **Step 1 : JUnit rouges** (`ConsolidationRulesTest` : bornes, corticoïdes plafonnés, temps du monde, déconnexion), puis
  GameTests rouges : `lAttelleAttenueLeMalus` (50 %, sans guérir), `lAttelleEstOuverteATous`, `lePlatreEstReserveAuMedecin`,
  `lePlatreLanceLaConsolidation`, `laConsolidationFinitEtLeveLeMalus` (cahier §8), `laConsolidationAvanceHorsConnexion` (F7),
  `uneFractureCacheeRefuseLePlatre` (Q2 A : « une radiographie est nécessaire », levée par M5 ; la commande de l'équipe la lève),
  `uneFractureOuverteRefuseLePlatre` (idem : « une opération est nécessaire »), `unPlatreSurUnePartieIntacte` (refusé, rien
  consommé), `leCorticoideRaccourcit` (après la tâche 7 : le test est écrit ici, il tourne rouge jusque-là).
- [ ] **Step 2 :** implémenter ; la consolidation s'évalue à chaque tic de connexion **et** à la connexion (rattrapage) ; ligne de
  dossier à chaque étape ; le plâtre se consomme à la fin du geste.
- [ ] **Step 3 :** texture finale du plâtre médical (plâtre de bricolage, bande de tissu, tampon croix rouge), en main et au sol,
  regardée ; vérifier à la paillasse et au `RecipeManager` du pack que la recette part bien à la paillasse du médecin et que
  `splint` y est déjà ; mutations vues rouges : consolidation comptée sur le temps connecté ; plâtre qui part à l'établi
  d'ingénieur. Commit « feat(m4): attelle, plâtre médical, consolidation ».

**Estimation :** 5 à 8 h.

### Task 6: Infection des plaies et mains propres (43, 35)

**Files :**
- Create : `medical/InfectionRules.java` (pur), `medical/InfectionService.java`, `medical/CleanHandsEffect.java`,
  `medical/HandWashing.java` (écouteur `RightClickBlock` sur les blocs du tag), `data/oneforallsurvival/tags/blocks/hand_washing.json`
  (`hospitals:scrub_sink`, `hospitals:hand_sanitiser_dispenser`, `required: false`), `damage_type/infection.json`, répartition
  `firstaid/damage_distributions/infection.json` (torse), `assets/oneforallsurvival/textures/mob_effect/{clean_hands,infected}.png`
- Modify : `medical/WoundsService.java`, `medical/CareRules.java` (infection locale : « la partie ne guérit plus », soin de vie
  refusé sur la partie infectée, message), `medical/MedicalRegistry.java`, `medical/MedicalConfig.java`, `medical/record` (ligne
  `INFECTION`), `lang/*.json`
- Test : `InfectionRulesTest` ; GameTests `InfectionGameTests`, `MainsPropresGameTests` (lot `medecin_infection`)

**Interfaces :**
- Produces : `InfectionRules.chance(long openWoundTicks, boolean dirtyHands, boolean dirtyInstrument, Config) : double`
  (`dirtyInstrument` est un paramètre **câblé par M5** : faux ici) ; `InfectionRules.next(Stage, long connectedTicksInStage,
  int doses, Config) : Stage` ; `enum Stage { LOCAL, FEVER, SEVERE }` ; `InfectionService.onTreatedOpenWound(healer, patient,
  part)` (risque évalué au moment d'un soin d'une plaie ouverte : saignement non arrêté ou fracture ouverte) ;
  `InfectionService.dose(patient, Family)` (appelée par la tâche 7) ; effet « Mains propres » donné par le lavabo ou le
  distributeur (`cleanHandsMinutes`) ; stade fièvre : faiblesse et faim plus rapide par effets vanilla discrets ; stade grave :
  perte de vie lente au torse par la source `infection`, **bornée par le plancher**.

- [ ] **Step 1 : JUnit rouges** (chance aux bornes, mains sales ×3, instrument sale ×5, progression des stades, plafonds, NaN
  refusés) puis GameTests rouges : `uneInfectionNeTuePas` (cahier §8 : stade grave dix minutes accélérées, tête et torse au
  plancher, ni mort ni à terre), `lInfectionNeProgresseQueConnecte` (déconnexion : stade et temps figés), `leLavageDonneLesMainsPropres`
  (lavabo et gel, F5), `desMainsSalesAugmententLeRisque` (jet injecté), `lInfectionLocaleEmpecheLeSoinDeVie`, `laFievreAffaiblit`,
  `unAntibiotiqueNeGueritPasLeStadeGrave` (Q2 A : « une opération est nécessaire », levée par M5 ; commande de l'équipe),
  `lInfectionSurvitALaRelance`, `lInfectionSeVoitChezLeMedecinSeulement`.
- [ ] **Step 2 :** implémenter ; le soin de la **vie** d'une partie infectée est refusé avec un message qui dit quoi faire
  (antibiotiques) ; l'infection ne descend jamais sous le plancher (source « monde » : E6) ; chaque stade écrit une ligne de
  dossier.
- [ ] **Step 3 :** icônes finales, capturées et regardées ; mutations vues rouges : infection qui tue ; infection qui progresse
  hors connexion ; mains propres sans effet sur la chance. Commit « feat(m4): infection des plaies et mains propres ».

**Estimation :** 6 à 9 h.

### Task 7: Pilules utiles (34)

**Files :**
- Create : `medical/PillRules.java` (pur), `medical/PillService.java`, `medical/PillFamilies.java` (chargeur de données
  rechargeable, `data/<ns>/pill_families/*.json`, modèle `CareItems`), `data/oneforallsurvival/pill_families/{antalgic,opioid,
  antibiotic,corticoid}.json` (E3 : `pill_1`, `pill_2` ; `pill_22`, `pill_23` ; `pill_11`, `pill_12`, `pill_13` ; `pill_18`,
  `pill_19` ; entrées `required: false`), `medical/PainkillerEffect.java` (+ icône), selon Q1 A : `data/oneforallsurvival/
  recipes/interim/pill_<n>.json` (9 recettes sans forme, matériaux vanilla ou du pack, **à retirer par M6**)
- Modify : `medical/MedicalRegistry.java`, `medical/MedicalConfig.java`, `medical/FractureService.java` (corticoïde),
  `medical/InfectionService.java` (antibiotique), `lang/*.json`
- Test : `PillRulesTest`, `PillFamiliesTest` (JUnit : lecture, pilule inconnue, fichier mal formé ignoré, rechargement) ;
  GameTests `PilulesGameTests` (lot `medecin_pilules`, `pillRepeatSeconds` raccourci)

**Interfaces :**
- Produces : `enum Family { ANTALGIC, OPIOID, ANTIBIOTIC, CORTICOID }` ; `PillRules.apply(Family, long lastTakenTicks, long now,
  int repeatSeconds) : Outcome` (`enum Outcome { EFFECT, NOTHING_NAUSEA }`) ; `PillFamilies.familyOf(ResourceLocation) :
  Optional<Family>` ; antalgique et opioïde : effet `oneforallsurvival:painkiller` pendant `painkillerSeconds` /
  `opioidSeconds` (opioïde : nausée courte en plus) qui **refuse** `slowness`, `mining_fatigue`, `weakness`, `blindness`,
  `nausea` de First Aid par `MobEffectEvent.Applicable` (E5) et suspend les malus de fracture ; antibiotique :
  `InfectionService.dose` ; corticoïde : `FractureService.corticoid` ; **toute autre pilule : aucun effet**.

- [ ] **Step 1 : JUnit rouges** puis GameTests rouges : `unAntalgiqueSuspendLesMalus` (jambes malus de First Aid et fracture
  levés, puis rétablis à la fin), `unOpioideSuspendPlusLongtempsEtDonneUneNausee`, `unAntibiotiqueEstUneDose` (trois doses
  guérissent une infection locale), `unCorticoideAccelereLaConsolidation`, `uneVitamineNeFaitRien`, `laMemeFamilleTropVite` (rien
  de plus, nausée), `uneFamilleNeSeCumulePas`, `lesPilulesDeMedicalRemediesNeChangentPas` (M1 : `pain_pills`…),
  `unCitoyenAvaleUnePilule` (cahier : tout le monde avale), `lesDonneesSeRechargent` (`/reload`).
- [ ] **Step 2 :** implémenter ; infobulle de la pilule : « Famille : antibiotique », **pas de posologie** (cahier) : donnée
  client reçue par le paquet de la tâche 8 (une seule montée de protocole).
- [ ] **Step 3 :** recettes provisoires (Q1 A) : vérifier au `RecipeManager` du pack qu'elles vont à la **paillasse** et pas à la
  table ; mutations vues rouges : une pilule sans famille soigne ; la famille se cumule ; antalgique qui guérit. Commit
  « feat(m4): les pilules d'Hospitals soignent ».

**Estimation :** 5 à 8 h.

### Task 8: Les voir et les lire : écran de soin, stéthoscope, dossier (protocole)

**Files :**
- Create : `medical/WoundFlagsPacket.java` (ou champ ajouté à `CarePackets.Open`, choix du constructeur justifié dans le rapport),
  `medical/PillFamiliesPacket.java` (familles envoyées à la connexion et au rechargement)
- Modify : `bench/BenchNetwork.java` (**protocole + 1**, identifiants suivants), `medical/CarePackets.java` et
  `medical/client/CareScreenLayout.java`, `CareScreen.java` (indices sur la silhouette : goutte de sang sur une partie qui saigne,
  os sur une fracture **visible** ; l'infection et les fractures cachées jamais), `medical/Diagnosis.java`, `DiagnosisPacket.java`,
  `client/DiagnosisLayout.java`, `DiagnosisScreen.java` (médecin : saignements (léger, grave, interne, garrot), fractures
  (suspectée, attelée, plâtrée, temps restant de consolidation, ouverte, cachée), infection et son stade, doses prises ; autres :
  « saigne » et « boite » seulement, `forCitizen`), `medical/record/RecordKind.java` et `RecordText.java` (**relire à jour**),
  `medical/client/PillTooltip.java` (famille en infobulle), relevés de protocole du banc et de l'E2E (`TelephoneShots`
  `duo-protocole`, `E2eTelephone`, `E2eTelephoneServeur`), `lang/*.json`
- Test : `DiagnosisTest` (JUnit, lignes nouvelles), `CareScreenLayoutTest` (320 × 240 : rien qui finit par « … ») ; GameTests
  `VisibiliteBlessuresGameTests`, `BlessuresPlancherGameTests` (lot `medecin_visibilite`)

**Interfaces :**
- Produces : `Diagnosis.forDoctor(…, List<Wound>)` et `Diagnosis.forCitizen(boolean downed, boolean bleeding, boolean
  limping) : Component` ; `PillFamiliesPacket(Map<ResourceLocation, Family>)` (borné) ; indices de silhouette portés par le
  paquet d'ouverture du soin.

- [ ] **Step 1 : JUnit puis GameTests rouges** : `leMedecinLitToutesLesBlessures`, `unCitoyenLitSaigneEtBoite`, `unCitoyenNeRecoitAucuneFractureCachee`
  (octets lus), `lEcranDeSoinMontreLaGoutte` (patient qui saigne, soignant citoyen), `lEcranNeMontrePasLInfection`, `lInfobulleDitLaFamille`,
  `unClientAL'AncienProtocoleEstRefuse`, `toutesLesBlessuresEnsembleNeTuentPas` (saignement grave + fracture + infection grave +
  faim : plancher tenu, cahier §2).
- [ ] **Step 2 :** implémenter ; **une seule montée de protocole**, valeur lue dans `BenchNetwork` à cet instant ; captures de la
  fiche et de l'écran de soin (patient qui saigne, fracturé visible, plâtré, infecté ; citoyen et médecin) aux deux tailles,
  regardées une à une.
- [ ] **Step 3 :** mutations vues rouges : fracture cachée envoyée au citoyen ; infection visible sur l'écran de soin.
  Commit « feat(m4): voir et lire les blessures (protocole N) ».

**Estimation :** 6 à 9 h.

### Task 9: Essais réels

**Files :**
- Modify : `src/devcontent/.../SoinShots.java` (mode `-PsoinShotsBlessures`), `TelephoneShots.java` (mode du banc
  `duo-blessures`), `TelephoneBilan.java` (`attendues`), `RelevesBanc.java`, `E2eClient.java` (étape `blessures()`), `E2eBlessures.java`,
  `E2eBlessuresServeur.java`

**Un client** : un `JoueurDeTest` frappe le joueur jusqu'à un saignement (gouttes à l'écran, message), il s'arrête au bandage de
fortune ; chute de haut : fracture, malus de marche et de minage, attelle, le soin de la partie ne lève pas le malus ; infection
(délais raccourcis pour ce mode), lavage au lavabo, antibiotiques de la paillasse (Q1 A) ; voir l'icône de chaque effet et
l'indice sur l'écran de soin.

**Banc à deux clients `duo-blessures`** (A citoyen, B médecin) : un `JoueurDeTest` fait saigner et fracturer B ; A lui arrête le
saignement léger au bandage de fortune, voit l'indice sur l'écran de soin, lit « saigne, boite » au stéthoscope et **rien d'autre**
(relevé des octets reçus par A) ; B se plâtre... non : A (citoyen) tente le plâtre (refusé) puis B (médecin) plâtre A, la
consolidation avance (délai raccourci), la ligne de dossier de A est lue par B et jamais par A ; B se lave, soigne une plaie
ouverte de A, l'infection se déclare (jet fixé), B donne les antibiotiques. Chaque attente par drapeau, jamais par délai
(leçon du 2026-12-03).

**E2E sur serveur dédié avec le pack** : un vrai joueur saigne, se fracture, s'infecte, se déconnecte, revient : état intact ;
relance du serveur : état intact ; plâtre fabriqué à la paillasse, recette réelle ; pilules provisoires fabriquées à la paillasse,
refusées à la table ; vraies pilules d'Hospitals avalées ; rien ne tue le joueur.

- [ ] **Step 1 :** écrire les modes et l'étape ; compiler les trois jeux de sources.
- [ ] **Step 2 :** lancer sous le verrou (client seul, puis `deux-clients.ps1 -Mode duo-blessures`, puis étape seule et relance,
  puis passage complet et relance), heure de fin annoncée et rappel programmé ; lire `guet.log` et la ligne « bilan ».
- [ ] **Step 3 :** résultats copiés tels quels dans `lot-m4.md` ; rejouer `duo` (T4), `duo-soins`, `duo-aterre`, `duo-paillasse`
  pour la non-régression du protocole ; commit.

**Estimation :** 8 à 12 h.

### Task 10: Revue critique du lot (captures et vidéo)

**Files :**
- Modify : ce que la revue trouve ; `docs/verifications/revue-m4.md` (nouveau)

Consigne de Killian (09/12) : regarder le lot en jeu, s'auto-critiquer, trouver les défauts **et ce qui manque**, corriger
**sans demander** (ce qui change une décision de Killian ou une règle du cahier est consigné, pas appliqué en silence).

- [ ] **Step 1 :** enregistrer une **vidéo** et des captures du lot en jeu (un client, puis le banc) : saignement et gouttes,
  garrot, fracture et boiterie, attelle, plâtre, consolidation, infection, lavage, pilules ; regarder chaque image aux deux
  tailles, lire chaque message et infobulle, écouter les sons.
- [ ] **Step 2 :** liste des défauts et des manques ; pistes à vérifier d'abord : un joueur qui ne comprend pas pourquoi il boite
  (icône et message qui disent la cause), un citoyen qui ne sait pas quoi faire d'un saignement grave, le garrot qui reste posé
  sans rappel, la pilule qu'on ne reconnaît pas, la durée de consolidation visible du médecin seulement, un saignement qui
  agace (son, particules) ; chaque défaut : un test rouge, la correction, le test vert.
- [ ] **Step 3 :** rejouer les deux clients après correction ; consigner dans `revue-m4.md` les défauts corrigés (preuves), les
  constats sans défaut, ce qui n'est pas traité et pourquoi. Commit.

**Estimation :** 4 à 6 h.

### Task 11: Vérification, wiki, liste d'essais (sans export)

**Files :**
- Modify : `docs/verifications/lot-m4.md`, `docs/a-tester-par-killian.md` (section « Médecin (lot M4) »), `wiki/data/medecin.json`
  (cartes : saigner et s'arrêter, fracture et plâtre, infection et mains propres, pilules, ce que voit un citoyen),
  `wiki/data/objets.json` et `recettes.json` (plâtre médical, pilules provisoires), `wiki/tools/visuels.json`, scènes de
  l'atelier, `docs/superpowers/specs/2026-11-08-metier-medecin-design.md` (§6 : M4 livré ; §10), `tasks/todo.md` (section
  « Médecin »), `.superpowers/sdd/2026-12-10-lot-medecin-4/questions.md` (réponses reçues)

- [ ] **Step 1 :** JUnit complet avec `--rerun` ; GameTests complets sans puis avec le pack ; banc, E2E et captures de la tâche 9.
- [ ] **Step 2 :** wiki selon `docs/wiki-instructions.md` **en entier** ; chaque durée, seuil et condition relus dans le code
  **et dans le fichier de réglages réel** (pas dans ce plan : les valeurs de départ ont pu être recalées à la tâche 0) ; `check_wiki`,
  `shoot_wiki`, relecture par un autre agent en lecture seule avant de pousser.
- [ ] **Step 3 :** `lot-m4.md` : tests (comptes, lots, mutations vues rouges), banc, E2E, captures, choix et réponses de Killian,
  **« Non prouvé et limites »** (au moins : états qui attendent M5 (Q2), recettes provisoires à retirer par M6 (Q1), équilibrage
  des seuils jamais joué par Killian, pack complet sur le mini PC, Mac, instrument sale non câblé, film (Q5)). `a-tester-par-
  killian.md` : essais pour Killian (se faire saigner et s'arrêter au bandage, chute et fracture, lavage et infection).
  **Pas d'export de jar.** Commit et push.

**Estimation :** 3 à 5 h.

## Estimation totale

| Tâche | Heures d'agent (bas–haut) |
|---|---|
| 0 Preuves préalables | 3–5 |
| 1 Socle des blessures durables | 4–6 |
| 2 Hémorragie : déclenchement, perte de vie | 6–9 |
| 3 Hémorragie : les gestes | 5–8 |
| 4 Fractures : déclenchement, malus durable | 6–9 |
| 5 Attelle, plâtre, consolidation | 5–8 |
| 6 Infection et mains propres | 6–9 |
| 7 Pilules utiles | 5–8 |
| 8 Les voir et les lire (protocole) | 6–9 |
| 9 Essais réels | 8–12 |
| 10 Revue critique | 4–6 |
| 11 Vérification, wiki | 3–5 |
| **Total** | **61–94 h** |

Rythme mesuré le 09/12 : une tâche de code toutes les 50 min environ, attentes du verrou comprises ; ces heures sont les
estimations pessimistes des plans. Sans l'attente du verrou Minecraft ni les tours de revue.

## Ce qui reste hors de ce lot

- Opérations (hémorragie interne, fracture ouverte, infection grave), radiographie (fractures cachées), instrument sale,
  coffret, autoclave, centrifugeuse : **M5** (il remplace la commande de l'équipe de la question Q2 par le vrai remède).
- Lit d'hôpital et repos (44), chaîne de pharmacie (48, qui **remplace** les recettes provisoires de la question Q1), guérison par le
  sommeil baissée, convalescence accélérée au lit : **M6**.
- Constat de police et nature de la blessure : **P5** ; film du médecin : question Q5.
