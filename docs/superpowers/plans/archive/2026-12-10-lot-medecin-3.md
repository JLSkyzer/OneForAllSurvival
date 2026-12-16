# Lot M3 : La paillasse du médecin et le dossier médical, plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development to implement this plan
> task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**But :** le médecin a **son établi**, la **paillasse**, qui marche exactement comme l'établi d'ingénieur (catégories, liste,
recherche, coût, temps, file qui avance seule, stock sans limite, annulation qui rend tout, lent à la main et rapide sous
courant) mais avec **son propre habillage** (carrelage blanc, inox, papier d'ordonnance, vert d'eau, croix rouge). Toute
recette de table, de tailleur ou de forgeron dont le résultat vient d'**Hospitals**, de **Medical Remedies**, de **First Aid**
ou porte le tag du médecin quitte la table **pour tout le monde** et passe à la paillasse ; les environ 150 blocs de décor
d'Hospitals sont **rendus à la table**. Le pack est nettoyé (recettes de téléphone, tablette, ordinateur et puce, œufs du
docteur et de l'infirmière, villageois pharmacien, structure de pharmacie, alambic). Le **groupe sanguin** disparaît :
toute poche convient à tout patient et aucun écran ne montre de groupe. Enfin chaque joueur a un **dossier médical**, tenu
par le serveur, que seul un médecin ouvre (sur le patient, avec le porte-bloc ou le dossier d'Hospitals), qui se remplit
tout seul à chaque soin et à chaque passage à terre, où le médecin peut écrire une note et dont il peut remettre une copie.

**Architecture :** l'établi cesse d'être un singleton. Un **métier d'établi** (`BenchKind`, énumération : ingénieur,
médecin ; policier et agriculteur y ajouteront une ligne) porte son rôle, son tag d'objets, ses mods, son bloc, son menu
et son habillage. Une fonction pure (`BenchRouting`) dit à quel établi va une recette (tag du métier sur le résultat,
puis liste de mods du métier, puis ingénieur par défaut), `BenchCatalog` garde un catalogue **par métier**,
`WorkshopSavedData` une file et un stock **par joueur et par métier** (une sauvegarde sans métier se relit comme
« ingénieur »). Le menu, l'écran et les paquets existants deviennent génériques (`BenchMenu(kind)`, `BenchScreen(kind)`,
`RecipeListPacket`/`QueuePacket` qui portent le métier) : **aucune classe n'est recopiée**. L'habillage est un objet
`BenchStyle` (textures `gui/` et couleurs) choisi par métier ; `BenchTheme` garde son API statique pour les autres écrans du
mod (coffre-fort, bourse) et délègue au style de l'ingénieur. Le dossier est un `SavedData` plafonné (`MedicalRecords`),
alimenté par les services qui existent déjà (`TreatmentService`, `DownedService`) par **une seule porte**
(`MedicalRecords.append`) que M4 et M5 réutiliseront ; ses règles (plafond, texte, accès) sont pures et testées en JUnit.

**Tech Stack :** Forge 47.4.28, Java 17, First Aid 1.20.1-1.1 (obligatoire), Medical Remedies **1.3.0.0** (fichier
CurseForge 9506080, celui du pack), Hospitals 4.0.0, Create (recettes du pack), JUnit, GameTests (sans puis avec le pack),
banc à deux vrais clients (`tools/minecraft/deux-clients.ps1`), E2E sur serveur dédié avec le pack (`runServer` +
`runE2eClient -PwithPack`).

**Spec :** [le métier de médecin](../../specs/archive/2026-11-08-metier-medecin-design.md) : §3 (« À vérifier au premier lot » :
neutraliser le groupe sanguin), §4 (« Paillasse de médecin » en entier, « Actions réservées » : consulter et compléter le
dossier), §5 **49** (dossier médical), §6 (M3), §7 (« Hors du mod, à faire côté pack » : tout sauf la guérison par le
sommeil, reportée à M6, voir « Écarts »), §8 (« aucune recette d'Hospitals, de Medical Remedies ou de First Aid ne reste sur la
table pour un citoyen, sauf `tableAllowedItems` »), §9 (« Pas de groupe sanguin, nulle part » ; décoration rendue à la
table). Établi d'ingénieur : [cahier de l'électricité, « Établi d'ingénieur »](../../specs/archive/2026-11-06-features-lost-island-design.md)
(« un objet sans tag revient à l'ingénieur », conflit de mods tranché par le tag).

**Base :** les lots M1 et M2 **livrés** ([plan M1](2026-12-05-lot-medecin-1.md), [plan M2](2026-12-09-lot-medecin-2.md),
[vérification M1](../../../verifications/lot-m1.md), [vérification M2](../../../verifications/lot-m2.md), [revue](../../../verifications/revue-m1-m2.md)) ;
le lot 1 (établi : `BenchCatalog`, `WorkshopSavedData`, `BenchOrders`) ; le lot Policier P1 et le lot Maire M1 **commités
avant la tâche 2** (ils touchent `BenchNetwork`, `OneForAllSurvival`, `lang/*.json` : voir « Conflits possibles »).

## Ce qui existe déjà (relu dans le code le 10/12/2026, `974d3f6`)

| Pièce | Où | État |
|---|---|---|
| Catalogue | `bench/BenchCatalog` : **singleton** (`current()`, `generation()`, `install`), `extract(manager, access, mods, tableAllowed, excluded, overrides, params)` vide le `RecipeManager` des recettes « gérées » (`isManaged` : table, tailleur, forgeron, classe standard, résultat dans un mod de `managedMods` et pas `stays`), `stays` = `ALWAYS_ON_TABLE`, `tableAllowedItems` ou tag `table_only` | à rendre multiple (tâche 1) |
| Config | `bench/BenchConfig` (COMMON, `oneforallsurvival-common.toml`) : `managedMods` (défaut : create, createaddition, create_new_age, light_bulb…, `oneforallsurvival`), `excludedItems`, `tableAllowedItems`, durées, `manualSpeed` 1,0, `poweredSpeed` 4,0, `maxQueue` 64 | nouvelle liste `doctorMods` (tâche 1) |
| Surcharges | `bench/BenchOverrides` : `data/<ns>/bench_overrides/<nom>.json`, un fichier par résultat (`hidden`, `seconds`, `ingredients`) | sert à retirer des recettes sans code (tâche 4) |
| Ateliers | `WorkshopSavedData` (clé `oneforallsurvival_workshops`, `of(UUID)`, `heads` par `BenchSite`), `PlayerWorkshop` (file, stock, `advance`), `WorkshopEntry` (porte déjà `benchLevel`/`benchPos`), `WorkshopTicker.speedOf` (lit un `EngineerBenchBlockEntity`) | à rendre multiple (tâche 1) |
| Commandes | `BenchOrders.order/cancel` : refus `NOT_ENGINEER` si `!RoleGate.canDoEngineerWork`, distance 8 blocs, **catalogue unique** | rôle et catalogue par métier (tâche 1) |
| Bloc et menu | `EngineerBenchBlock` (machine électrique, `FACING`, 13 boîtes de collision, `use` : `RoleGate.requireEngineer`), `EngineerBenchBlockEntity`, `EngineerBenchMenu` (`usable` : bloc `ENGINEER_BENCH`, rôle ingénieur), `BenchStockMenu`, `BenchRegistry` (bloc, objet, entité, deux menus, onglet créatif `TAB`) | à généraliser (tâche 2) |
| Réseau | `BenchNetwork` : `PROTOCOL = "19"` (au 10/12), `ID_ORDER` 0 … `ID_DIAGNOSIS` 50 ; `sendCatalogIfNeeded` (`CATALOG_SENT` par joueur et génération), `sendQueue`, `openMenu` ne reconnaît que `EngineerBenchMenu` ; `RecipeListPacket(generation, part, parts, recipes)`, `QueuePacket` | métier dans les paquets, **une seule montée** (tâche 2) |
| Client | `bench/client/EngineerBenchScreen` (527 lignes), `CategoryPane`, `RecipeListPane`, `DetailPane`, `QueuePane`, `BenchStockScreen`, `BenchClientState` (catalogue, file, stock : **un seul**), `BenchTheme` (33 fichiers le citent : textures `gui/bench_*.png`, couleurs en constantes) ; JEI : `bench/compat/BenchJeiPlugin` | styles et état par métier (tâches 2, 3) |
| Rôles | `RoleBook.DOCTOR_ROLE_ID`, `RoleGate.canDoWork(player, roleId)`, `require`, `canDoDoctorWork`, `requireDoctor` (jamais un `FakePlayer`, équipe niveau 2 passe) | livré |
| Soins | `TreatmentService.finish` (soin d'une partie, relevage, choc), `CareItems` (données `medical_items/*.json`), `CareGate`, `DownedService.knockDown/revive(…, Revival)` | points d'accroche du dossier (tâche 6) |
| Registre caché | `AssaultTraces` (`SavedData` plafonné, relu NBT) | modèle du dossier |
| Objets d'Hospitals | `medical_items/hospitals.json` et tag `medical_care` : poches de sang, seringues de sang, `blood_type_tester`, `iv_kit`, instruments déjà **réservés au médecin** (usage) | le dossier et le porte-bloc n'y sont pas |

## Faits établis à l'écriture du plan (10/12/2026, lecture des jars du cache Gradle, rien d'exécuté)

| # | Fait | Source | Conséquence |
|---|---|---|---|
| E1 | Hospitals 4.0.0 : **237 recettes** (227 à motif, 9 sans forme, 1 cuisson : `stainless_steel`). Les **pilules n'ont aucune recette** (45 objets dans `hospitals:pills`, dont `creative_pill` ; seuls les **flacons** `pill_bottle_N` et `pillbottle_N` se fabriquent) | Python sur le jar `h2fZRbSr` | Rien à retirer pour les pilules : la chaîne de pharmacie (M6) sera leur seule source ; **jusqu'à M6, aucune pilule ne se fabrique** (question M4-Q1) |
| E2 | Hospitals : 161 classes de blocs, dont **8 seulement** ont un `use` ou une entité (`CentrifugeBlock`, `IDCardScannerBlock`, `PurifierBlock`, `RoomFlagsBlock`, `RoomFlags2` à `5`) | `javap -p` des classes `block/` | Table d'opération, machine d'anesthésie, radiographie, lit : **décoratifs jusqu'à M5 et M6** ; « sans fonction » ne se décide donc pas par le code mais par une **liste** (tâche 4) |
| E3 | Medical Remedies **1.3.0.0** (fichier 9506080, celui du pack) : **17 recettes de table** (`splint`, `antibiotic_pills` et `vitamin_pills` neufs ; `cloth_to_wool` donne `minecraft:white_wool`) et **aucune recette `create:mixing`** (le jar n'a ni `create_compat` ni `create/`) ; 10 recettes d'alambic dans le code. First Aid 1.1 : 3 recettes (`bandage`, `plaster`, `morphine`) | Python sur les deux jars ; `lot-m1.md` (tâche 0) | Le retrait des recettes de mélangeur du cahier (§4, §7) est **sans objet** sur la 1.3.0.0 : un test de garde remplace le code (tâche 4) |
| E4 | Surfaces d'Hospitals qui lisent la variable du joueur `blood_type` (capacité `HospitalsModVariables.PLAYER_VARIABLES_CAPABILITY`) : `RandomBloodTypeOnFirstJoinProcedure` (tire un groupe parmi 8 à la première connexion), `BloodTypeTesterRightclickedProcedure` et `…PunchedProcedure` (écrivent « <groupe> » au joueur), `IVKitRightclickedProcedure` (cherche dans l'inventaire la poche `bloodbag<groupe>`), `EmptySyringeSelfsHitWithItemProcedure` et `…LivingEntityIsHitWithItemProcedure` (prélèvement), `BgettypeProcedure`, `BtypesetProcedure`, `SelfbloodcomparebagrightclickProcedure`, `BloodCommand` ; **noms par groupe** en `en_us` seulement (`Blood Bag O+`…, `Blood Filled Syringe (O+)`…) ; GUI d'une banque de sang (`blood_bank_gui` : cases A, B, O, AB, +, −) | `javap -c`, `grep` des classes, `assets/hospitals/lang/en_us.json` | Surface complète à neutraliser (tâche 5) ; la banque de sang est à situer au F3 |
| E5 | `ClipboardItem` (porte-bloc) et `FolderItem` (dossier) d'Hospitals étendent `Item` sans aucun geste ; leurs recettes existent ; `StethoscopeItem` pareil (M2) | `javap -p` | On leur donne un usage sans rien annuler (tâche 7) |
| E6 | Aucun `bench_overrides` ni tag de décor n'existe pour Hospitals ; `BenchOverrides` cache une recette (`hidden`) **et** la retire de la table | code | Les recettes à retirer (téléphone, tablette, ordinateur, puce, œufs, testeur de groupe) passent par des fichiers de données (tâche 4) |
| E7 | La config COMMON existante d'un serveur **ne reçoit pas** les nouvelles valeurs par défaut de `tableAllowedItems` (leçon M1, E8) | `lot-m1.md` | Le décor rendu à la table passe par un **tag** de données, pas par la config (tâche 4) |

## Faits à prouver avant de s'appuyer dessus (tâche 0)

**Prouvés le 10/12, voir [lot-m3.md](../../../verifications/lot-m3.md)** : F2, F4 à F8 établis ; **F3 faux** (aucun bloc de banque
de sang) ; **F1 vrai pour les données, faux pour les ressources du client** : les noms neutres de la tâche 5 passent par
un paquet de ressources intégré au mod, placé au-dessus (`AddPackFindersEvent`, `Pack.Position.TOP`), et non par
`assets/hospitals/lang` dans le mod. Corrections reportées plus bas : 237 recettes pour 228 résultats ; l'alambic annulé recommence sans fin (tâche 4) ;
le livre `textbookblood_101` montre une image qui explique les groupes (tâche 5) ; question Q3 (16 recettes de décor).

| # | Fait supposé | Tâches | Si faux |
|---|---|---|---|
| F1 | Avec `[[dependencies]] ordering="AFTER"` sur `hospitals`, `marbledsfirstaid` (facultatifs), **nos fichiers de langue et de données remplacent** ceux de ces mods au même chemin (`assets/hospitals/lang/en_us.json` : clés de noms de poches ; `data/hospitals/worldgen/...`) dans le pack complet | 4, 5 | Les noms neutres passent par un **paquet de ressources** ajouté au pack (côté pack, signalé) ou par `getName` interposé ; la structure par une `StructureSet` vidée via événement |
| F2 | Écrire la variable `blood_type` d'un joueur par l'API publique de l'adaptateur (`PLAYER_VARIABLES_CAPABILITY`, `markSyncDirty`) fait que `IVKitRightclickedProcedure` cherche la poche **de ce groupe** et que toute poche remplacée par celle-là est acceptée ; Hospitals en `compileOnly` se compile sans casser le pack | 5 | Les gestes d'Hospitals sur poche, seringue et kit sont **annulés** (`RightClickItem`, `AttackEntityEvent`) et refaits par le mod (soin fixe, consommation d'une poche) : à écrire alors comme tâche 5 bis |
| F3 | Le bloc « banque de sang » (écran `blood_bank_gui`) n'a **aucune recette** et n'est obtenu que par structure ou créatif ; son écran montre des groupes | 5 | Écran fermé à l'ouverture avec message, pour tous, créatif compris : jamais d'écran de groupe |
| F4 | `PotionBrewEvent.Pre` (annulable) est publié par le support de potions **sans joueur** ; le support peut être relié au dernier joueur qui l'a ouvert (`PlayerContainerEvent.Open` sur `BrewingStandMenu`) | 4 | Mixin sur `BrewingStandBlockEntity` (même condition) |
| F5 | Les échanges du villageois d'Hospitals (métier `hospitals:pharmacist` ou équivalent, relevé au journal du jeu) se vident par `VillagerTradesEvent` | 4 | Config du mod d'Hospitals ; à défaut, métier retiré du pack (signalé) |
| F6 | Une recette de table dont le **résultat** est `minecraft:white_wool` (`cloth_to_wool`) reste sur la table (`isManaged` juge le résultat) : un citoyen peut défaire un tissu en laine | 4 | Retirée par une surcharge `hidden` |
| F7 | Un `JoueurDeTest` de rôle `medecin` ouvre la paillasse sans erreur de menu (la classe de menu générique accepte deux `MenuType`) | 2 | Un menu par métier (sous-classes minces) |
| F8 | La répartition exacte « bloc avec fonction / décor » : liste des 228 résultats (237 recettes) classés par un script et relue bloc par bloc (voir tâche 4) | 4 | — |

## Global Constraints

- Textes joueurs en français avec accents (`fr_fr` et `en_us`) ; jamais « SolarTown ». Le serveur fait foi : chaque geste de
  la paillasse et du dossier est revérifié au serveur (rôle, bloc présent, distance de 8 blocs, menu ouvert, patient en vue à
  3 blocs, objet encore en main).
- **L'établi d'ingénieur ne change ni de comportement, ni d'identifiant** : `oneforallsurvival:engineer_bench` (bloc, objet,
  entité, menu), file et stock existants (sauvegarde sans métier = ingénieur), recettes d'ingénieur et leurs durées
  inchangées (essai « avant/après » sur le catalogue, tâche 1). Un serveur déjà en jeu ne perd rien.
- Une seule fonction dit à quel établi va une recette (`BenchRouting.kindOf`) ; une recette n'est **jamais** dans deux
  catalogues ; deux métiers qui revendiquent un même objet : le tag du résultat tranche, puis l'ordre de l'énumération, et le
  conflit est écrit au journal (cahier, « Établi d'ingénieur »).
- Rôle : un établi n'est utilisable que par son métier (ou l'équipe, niveau 2, jamais un `FakePlayer`) ; **file et stock sont
  par joueur et par métier**, jamais perdus au changement de rôle (question M3-Q2).
- Aucune règle de dossier hors de `medical/record` ; une ligne ne contient **jamais** le nom d'un agresseur (feature 57 de
  la police) ni de groupe sanguin ; le patient ne voit pas son dossier ; le plafond de lignes est dur.
- Protocole : **une seule montée pour le lot**, à la tâche 2, à la valeur lue dans `BenchNetwork.PROTOCOL` à ce moment **+ 1**
  (« 19 » aujourd'hui ; Policier P1 prend « 20 » et les paquets 51 et 52, Maire M1 « 21 » et 53 : si les deux sont commités, ce
  lot prend « **22** » et les identifiants **à partir de 54** ; relire `BenchNetwork` avant d'écrire), avec l'essai « client à
  l'ancien protocole refusé ». Paquets bornés à la construction ; `toString` sans identifiant de joueur.
- Réglages : `oneforallsurvival-common.toml` (établi : `doctorMods`) et `oneforallsurvival-medical.toml` (dossier :
  `recordMaxLines`, `recordNoteMax`, `recordCopyLines`) ; un GameTest qui change un réglage a son lot, le rend en
  `@AfterBatch`, guetteur de fichiers neutralisé (`ConfigSansRelectureDEssai`).
- GameTests : 8 par lot au plus, `@AfterBatch` qui fait partir les joueurs d'essai et rend rôles, réglages, files et
  stocks ; espace fermé pour tout essai qui garde un joueur plusieurs secondes ; chaque lot passé **sans puis avec le pack**.
- Visuels finaux faits par Claude, style bricolage et récupération : bloc de la paillasse (4 états comme l'établi), habillage
  de l'écran (7 textures `gui/`), icône de l'objet, copie du dossier, écran du dossier ; chaque état capturé et regardé aux
  deux tailles (1280 × 720 et interface 320 × 240) **avant** de compter la tâche faite.
- Lancements : verrou Minecraft (`C:\Users\killi\.claude\lancement-minecraft.txt`, procédure du `CLAUDE.md` global, à donner
  à tout sous-agent qui lance), heure de fin annoncée et réveil programmé ; compiler `compileJava compileTestJava
  compileDevcontentJava` avant la prise ; aucune compilation pendant un lancement ; clients sur le second écran sans prise de
  souris ; `--args=--username=Robin` pour les captures du wiki.
- Wiki dans le même travail que le changement visible, selon [docs/wiki-instructions.md](../../wiki-instructions.md) lu **en
  entier** (chemin à donner à tout agent qui y touche).
- Commits par chemins (`git commit -F <fichier> -- <chemins>`), jamais `-A`, `-N` ni `.` ; **jamais** les fichiers
  étrangers : `art/films/`, `SondeT5Serveur.java`, `ScenesTelephone.java`, les entrées indexées « A » d'une autre session ;
  on travaille sur `main` ; `git pull --rebase origin main` avant chaque poussée. **Pas d'export de jar.**

## Review Focus

1. **Un objet du médecin encore sur la table** (échec du cahier §8) : `RecipeManager` du pack complet, pour chaque recette de
   table, de tailleur ou de forgeron d'Hospitals, de Medical Remedies et de First Aid : soit au catalogue de la paillasse,
   soit dans `table_decor`/`table_only`, **jamais** sur la table sans l'un des deux ; et aucun objet du décor qui y manque
   (un bloc de sol qu'on ne peut plus fabriquer est un échec). Test : `PackGameTests.aucuneRecetteDuMedecinNeResteSurLaTable`.
2. **L'ingénieur régressé** : même catalogue, mêmes durées, même file après une relance, mêmes refus. Tests :
   `BenchRoutingTest`, `BenchCatalogGameTests` (avant/après), `WorkshopGameTests` existants.
3. **Un métier qui utilise l'établi d'un autre** : citoyen, médecin à l'établi d'ingénieur, ingénieur à la paillasse,
   `FakePlayer`, paquet forgé citant un autre métier ou une recette de l'autre catalogue : refusé, rien prélevé. Test :
   `PaillasseDroitsGameTests` (tâche 2).
4. **File ou stock perdu** : changement de rôle, bloc cassé, déconnexion, relance du serveur, sauvegarde ancienne sans métier.
   Tests : `WorkshopMetiersTest` (JUnit NBT), `PaillasseFileGameTests`.
5. **Un groupe sanguin visible ou bloquant** : nom d'objet, infobulle, testeur, kit de perfusion refusant une poche, prélèvement
   à la seringue, banque de sang. Test : `SangNeutreGameTests` (tâche 5), client réel (tâche 8).
6. **Dossier lu par un non-médecin, ou qui s'écrit mal** : citoyen, policier, patient lui-même, `FakePlayer`, paquet forgé
   d'une note trop longue ou d'un autre patient ; ligne qui nomme un agresseur ; plafond dépassé ; ligne perdue au
   changement de dimension. Tests : `DossierGameTests` (tâches 6 et 7), octets reçus.

---

## Décisions de Killian déjà prises (cahier, §4 et §9)

- **2026-11-08** : paillasse = **exactement le fonctionnement de l'établi d'ingénieur**, code généralisé, habillage propre,
  visuels finaux par Claude ; recettes retirées pour tout le monde, assembleurs de Create compris ; les fours et les machines de
  Create restent hors de la règle.
- **2026-11-11** : les blocs sans fonction d'Hospitals (~150) sont **rendus à la table** ; **pas de groupe sanguin, nulle part**
  (transfusion universelle, dossier et traces sans groupe) ; le cliché s'affiche au négatoscope (M5).
- **09/12/2026** : tout ce que demande le cahier, **aucune version réduite** ; chaque lot finit par essais réels à deux vrais
  clients, E2E avec le pack, wiki, liste d'essais, revue critique ; pas d'export de jar.

## Questions à Killian

Fichier : `.superpowers/sdd/2026-12-10-lot-medecin-3/questions.md` (deux questions). **Tant qu'une réponse manque, le plan
applique la recommandation** ; ces réponses font autorité sur tout texte du plan qui les précède.

| Question | Recommandation appliquée | Tâches touchées |
|---|---|---|
| Q1. Les premiers secours d'un citoyen (bandage de fortune, pansement) entrent-ils au dossier ? | **A : oui**, avec le nom du soignant et la mention « premier secours » | 6 |
| Q2. Que deviennent la file et le stock d'un métier quand le joueur change de rôle ? | **A : ils restent à lui**, utilisables dès qu'il retrouve le rôle ; rien ne se perd | 1, 2 |

## Choix de l'auteur (cas limites, l'option la plus simple ; contestables)

- **Établi d'ingénieur = métier par défaut.** Un objet qui ne porte ni tag de métier ni mod de médecin reste à l'ingénieur
  (cahier). Le défibrillateur n'a **aucun** tag de métier : il reste chez l'ingénieur, comme le veut le cahier (§9).
- **Un seul tag de routage par métier** : `oneforallsurvival:bench/doctor` (données, vide au départ, rempli par M4 et M5 :
  plâtre médical, clichés, sacs). Il est **distinct** de `medical_care` (tag de **réserve d'usage** : on peut utiliser un objet
  du médecin sans qu'il se fabrique à la paillasse, et inversement).
- **Mods du médecin par défaut** : `hospitals`, `marbledsfirstaid`, `firstaid` (réglage `doctorMods` de `BenchConfig`, COMMON).
  `oneforallsurvival` reste à l'ingénieur.
- **Le décor passe par un tag** `oneforallsurvival:table_decor` (E7), lu par `BenchCatalog.stays` comme `table_only`, **sans
  toucher `table_only.json`** (le lot Policier y écrit). Liste dressée en tâche 4 ; **règle** : un bloc ou un objet d'Hospitals
  est « décor » s'il ne sert à aucune fonction du cahier du médecin (sols, murs, plafonds, carrelages, rideaux, mobilier de
  bureau et de rangement, panneaux, poubelles, signalétique, vaisselle) ; reste à la paillasse **tout ce qui soigne,
  s'utilise sur un patient ou sert une machine** des lots M4 à M6 : instruments, trousses, seringues, poches, lits d'hôpital,
  moniteurs, perches, tables et lampes d'opération, anesthésie, radiographie et négatoscopes, centrifugeuses, balance,
  isolateur, machines de remplissage, lavabo et distributeur de gel, flacons de pilules, livres, porte-bloc, dossier, bracelets.
- **Objets non-blocs d'Hospitals sans fonction** (tenues de bloc, stylo, tasse, notes) : restent à la paillasse (ce sont des
  objets du métier, pas de la décoration de bâtiment).
- **Recettes retirées pour tout le monde** (données `bench_overrides` `hidden`) : `phone`, `tablet`, `computer`,
  `computer_chip` d'Hospitals (§7), `doctor_spawn_egg`, `nurse_spawn_egg` (créatif seulement), `blood_type_tester` (le
  testeur de groupe n'a plus de sens). Les écrans d'ordinateur de radiographie et de scanner restent au décor.
- **Alambic : résultat bloqué.** Pour un non-médecin, une distillation dont le résultat porte le tag de réserve ne se produit
  pas (la sortie reste vide, message au dernier joueur qui a ouvert le support) **et ne recommence pas** (F4 : annulée telle
  quelle, elle repart sans fin et brûle le carburant) ; le médecin l'obtient. Le dernier joueur qui
  a ouvert le support est relu au tic de fin de distillation (F4).
- **Guérison par le sommeil de First Aid** (§7) : **reportée à M6** avec la feature 44. La baisser avant que le lit d'hôpital
  soigne retirerait aux blessés une des rares voies de guérison (échec du cahier §2).
- **Canonical blood** : tout joueur reçoit le groupe `O-` (variable d'Hospitals), toute poche utilisée est ramenée à `O-` par le
  mod avant le geste d'Hospitals ; les noms deviennent « Poche de sang », « Seringue de sang » (F1, F2).
- **Dossier** : 200 lignes au plus par patient (`recordMaxLines`, les plus anciennes partent, sauf les notes du médecin
  qu'on garde en dernier), note de 200 caractères (`recordNoteMax`), copie des 30 dernières lignes (`recordCopyLines`) ; lignes
  datées du **jour du monde** (`Level.getDayTime`) **et** de la date réelle ; le médecin consulte aussi **son propre** dossier
  (geste dans le vide) ; un patient **déconnecté** ne se consulte que par la commande de l'équipe ; la copie est gratuite,
  une par patient et par 30 secondes ; passer à terre s'écrit « mis à terre » **sans** auteur.
- **File par métier qui avance toute seule** : un joueur qui a une file d'ingénieur et une file de médecin les fait avancer
  **toutes les deux** (le cahier dit « un craft à la fois par ingénieur » : une file par métier, une tête par file).

## Écarts avec le cahier (à signaler à Killian dans la vérification)

- §4 et §7, **recettes `create:mixing` de Medical Remedies** : inexistantes sur la 1.3.0.0 (E3) ; un test de garde, pas de code.
- §7, **sommeil de First Aid** : reporté à M6 (choix ci-dessus).
- §4, **« attelle »** parmi les objets du mod au tag du médecin : Medical Remedies 1.3.0.0 a un `splint` ; c'est le sujet de la
  question M4-Q3, pas de ce lot.

## Conflits possibles avec les lots Policier et Maire (en cours en parallèle)

- Fichiers partagés, **à relire juste avant chaque édition** et à commiter aussitôt par chemins : `bench/BenchNetwork.java`
  (valeur de `PROTOCOL`, identifiants, bloc `register`), `OneForAllSurvival.java` (inscriptions), `lang/fr_fr.json` et
  `en_us.json` (ajouter en fin de bloc, jamais réordonner), `bench/BenchRegistry.java` (onglet créatif), `tasks/todo.md`,
  `docs/a-tester-par-killian.md`, `wiki/data/*.json`.
- Le lot **P2** (établi de policier) viendra **après** celui-ci : `BenchKind` est fait pour qu'une constante `POLICE` et un tag
  suffisent ; M3 **ne touche pas** `table_only.json` et laisse les objets de police où ils sont.
- Si Policier ou Maire n'ont pas commité leur montée de protocole quand la tâche 2 commence : **ne pas la prendre à leur place** ;
  attendre leur commit ou, si l'attente dépasse une heure, écrire le conflit dans le rapport de la tâche et prendre la valeur
  suivante, en prévenant la session concernée.

### Task 0: Preuves préalables (aucun code de production)

**Files :**
- Create : `docs/verifications/lot-m3.md` (section « Preuves préalables »), sonde jetable `SondeM3GameTests` (devcontent,
  retirée avant le commit), script de classement `tools/analyse-hospitals.py` **non commité** (scratchpad)
- Lire : `BenchCatalog`, `BenchNetwork`, `WorkshopSavedData`, `EngineerBenchMenu`, `mods.toml`, `lot-m2.md`, les jars
  d'Hospitals, de Medical Remedies 1.3.0.0 et de First Aid (copie hors dépôt, `python -I`)

- [ ] **Step 1 :** recopier E1 à E7 dans `lot-m3.md` avec leur source, en relançant chaque relevé (les nombres 237, 227, 9,
  1, 161, 8, 17, 0 doivent ressortir).
- [ ] **Step 2 :** F8 : classer les 228 résultats d'Hospitals en **fonction** ou **décor** par le script (nom d'objet, présence
  d'un `BlockItem`, regroupement par familles : sols `vinyl_floor_*`, murs `plastered_wall_*`, carrelages `labtiles_*`, etc.),
  produire deux listes (`medecin.txt`, `decor.txt`), les relire une à une selon la règle des « Choix de l'auteur » et les
  copier dans `lot-m3.md`. Cette liste fait foi pour la tâche 4.
- [ ] **Step 3 :** F1, F4, F5, F7 sur le pack complet, sous le verrou (`-PwithPack`) : sonde GameTest ou client : une clé de
  langue d'Hospitals remplacée par la nôtre avec et sans `ordering="AFTER"` ; la distillation d'un support de potions et le
  dernier joueur qui l'a ouvert ; les échanges du villageois ; un menu à deux types.
- [ ] **Step 4 :** F2 et F3 : lire par `javap -c` `IVKitRightclickedProcedure`, `EmptySyringe*Procedure`,
  `SelfbloodcomparebagrightclickProcedure`, `BloodBagItemToSyringeItemProcedure`, `SyringeItemToBloodBagItemProcedure`,
  `BgettypeProcedure`, `BtypesetProcedure`, `BloodCommand` ; essayer en jeu l'écriture de `blood_type` et le kit de
  perfusion ; chercher le bloc de la banque de sang (`HospitalsModBlocks`) et sa recette.
- [ ] **Step 5 :** F6 par le `RecipeManager` du pack (recettes de table dont le résultat est vanilla et la recette d'un mod
  du médecin) ; **corriger ce plan** si un fait tombe, avant la tâche 1.

**Preuve de sortie :** huit faits « établi » ou « faux, voici la conséquence », deux listes de classement, le verdict de la
méthode de neutralisation du sang (F2) écrit en une phrase. **Estimation :** 3 à 4 h.

### Task 1: Un établi par métier : noyau serveur

**Files :**
- Create : `bench/BenchKind.java`, `bench/BenchRouting.java` (pur), `data/oneforallsurvival/tags/items/bench/doctor.json`
- Modify : `bench/BenchCatalog.java` (catalogue par métier), `bench/BenchConfig.java` (`doctorMods`),
  `bench/WorkshopSavedData.java`, `bench/PlayerWorkshop.java`, `bench/WorkshopEntry.java` (métier), `bench/WorkshopTicker.java`
  (lit le bloc du métier), `bench/BenchOrders.java` (rôle et catalogue du métier), `bench/OrderResult.java`
  (`NOT_ENGINEER` devient `WRONG_ROLE`), `lang/*.json` (clé du refus, message par métier)
- Test : `BenchRoutingTest`, `WorkshopMetiersTest` (JUnit : NBT ancien sans métier, deux métiers, relecture, compte des têtes
  de file par établi), `BenchCatalogTest` existant adapté ; GameTests `BenchMetiersGameTests` (lot `bench_metiers`)

**Interfaces :**
- Produces : `enum BenchKind { ENGINEER, DOCTOR }` avec `id() : String` (« engineer », « doctor »), `roleId() : String`
  (`RoleBook.ENGINEER_ROLE_ID`, `DOCTOR_ROLE_ID`), `blockId() : ResourceLocation` (`oneforallsurvival:engineer_bench`,
  `oneforallsurvival:doctor_bench`), `jobTag() : @Nullable TagKey<Item>` (`null` pour l'ingénieur),
  `static BenchKind byId(String)` (inconnu : `ENGINEER`) ;
  `BenchRouting.kindOf(ResourceLocation result, Map<BenchKind,Set<ResourceLocation>> tagged, Map<BenchKind,Set<String>> mods)
  : Optional<BenchKind>` (vide si aucun métier ne revendique ; tag d'abord, puis mod, puis ordre de l'énumération ; conflit
  rapporté par `BenchRouting.conflicts(...)`) ;
  `BenchCatalog.recipes(BenchKind) : List<BenchRecipe>`, `kindOf(ResourceLocation recipeId) : Optional<BenchKind>`,
  `extract(...)` avec `Map<BenchKind,Set<String>> modsByKind` ; `recipes()` et `byId` gardent leur sens (tous métiers) ;
  `WorkshopSavedData.of(UUID, BenchKind) : PlayerWorkshop` (l'ancien `of(UUID)` disparaît : le compilateur liste les appels) ;
  `BenchOrders.order(player, recipeId, count, benchPos)` déduit le métier du **bloc posé en `benchPos`**.

- [ ] **Step 1 : JUnit rouges.** `BenchRoutingTest` : résultat d'Hospitals → médecin ; résultat `oneforallsurvival` sans tag →
  ingénieur ; avec tag `bench/doctor` → médecin ; mod revendiqué par deux métiers → tag puis ordre, conflit rapporté ;
  `table_only`, `table_decor`, `tableAllowedItems` → aucun métier ; liste de mods vide → tout à l'ingénieur.
  `WorkshopMetiersTest` : une sauvegarde de `WorkshopSavedData.save` **d'avant ce lot** (fixture NBT sans clé `kind`) se relit
  dans la file de l'ingénieur ; deux files du même joueur ne se mélangent pas ; une entrée corrompue reste ignorée.
- [ ] **Step 2 : GameTests rouges** (`bench_metiers`, catalogue installé à la main depuis des recettes d'essai) :
  `uneRecetteVaAuBonCatalogue`, `lIngenieurGardeSonCatalogueAvantApres` (mêmes id, mêmes durées qu'avec l'ancien code, relevé
  en tâche 0), `unMedecinCommandeSurLaPaillasse`, `unIngenieurNePeutPasCommanderSurLaPaillasse` (rien prélevé),
  `unePaquetCiteUneRecetteDeLAutreMetier` (refusé), `lesDeuxFilesAvancent`, `unAncienStockSeRetrouve` (sauvegarde sans métier),
  `changerDeRoleGardeLaFile` (Q2 A).
- [ ] **Step 3 :** implémenter ; `WorkshopTicker.speedOf` lit l'entité du **bloc de la tête de file** quel que soit son métier ;
  conflit de revendication écrit au journal une fois par rechargement.
- [ ] **Step 4 :** JUnit et GameTests de l'établi existants verts **sans les modifier sauf les appels de signature** ; mutations
  vues rouges : tout au catalogue de l'ingénieur ; rôle non vérifié ; file partagée entre métiers. Commit « feat(m3): un
  établi par métier, noyau serveur ».

**Preuve de sortie :** comptes JUnit et GameTests, ligne « Établi : N recettes visibles au catalogue » **identique avant et
après** pour l'ingénieur, mutations vues rouges. **Estimation :** 6 à 9 h.

### Task 2: Menu, écran, paquets et JEI génériques (protocole)

**Files :**
- Create : `bench/BenchMenu.java` (remplace `EngineerBenchMenu`, champ `kind`), `bench/JobBenchBlock.java` (remplace
  `EngineerBenchBlock` ; `kind` en champ, mêmes boîtes de collision et `FACING`), `bench/JobBenchBlockEntity.java` (remplace
  `EngineerBenchBlockEntity`), `bench/client/BenchScreen.java` (remplace `EngineerBenchScreen`)
- Modify : `bench/BenchRegistry.java` (un bloc, un objet, un type d'entité et un menu **par métier**, tous construits par
  `BenchKind` ; l'ingénieur garde ses identifiants), `bench/BenchNetwork.java` (**protocole + 1**, `openMenu` reconnaît
  `BenchMenu`, `sendCatalogIfNeeded` envoie un catalogue **par métier**, `sendQueue(player, kind)`), `bench/RecipeListPacket.java`
  et `bench/QueuePacket.java` (champ `kind`), `bench/OrderPacket.java` (inchangé : le métier vient du bloc), `bench/BenchStockMenu.java`
  (métier), `bench/client/BenchClientState.java` (catalogues, files et stocks **par métier**), `bench/client/BenchClientEvents.java`,
  `bench/compat/BenchJeiPlugin.java` (une catégorie par métier, la paillasse comme catalyseur), `OneForAllSurvival.java`,
  relevés de protocole du banc et de l'E2E (`TelephoneShots` `duo-protocole`, `E2eTelephone`, `E2eTelephoneServeur`),
  `lang/*.json`, `data/oneforallsurvival/loot_tables/blocks/` (la paillasse se récupère)
- Test : `BenchClientStateTest` adapté (deux métiers, une file ne remplace pas l'autre), `RecipeListPacketTest` (kind aux
  fragments) ; GameTests `PaillasseDroitsGameTests` (lot `paillasse_droits`)

**Interfaces :**
- Produces : `BenchMenu(int id, Inventory, BlockPos, BenchKind)` ; `BenchMenu.usable(Player, BlockPos)` (bloc du métier présent
  **et** rôle du métier) ; `JobBenchBlock.open(ServerPlayer, BlockPos)` ; `BenchClientState.catalog(BenchKind)`,
  `queue(BenchKind)`, `stockItems(BenchKind)`, `current()` (le métier de l'écran ouvert) ;
  `RecipeListPacket(int generation, BenchKind kind, int part, int parts, List<BenchRecipe>)`.

- [ ] **Step 1 : JUnit rouges** (`BenchClientStateTest`, `RecipeListPacketTest`), puis GameTests rouges (`paillasse_droits`) :
  `leMedecinOuvreLaPaillasse`, `unCitoyenNeLOuvrePas` (message `doctor_only`), `unIngenieurNeLOuvrePas`, `lEquipeLOuvre`,
  `unFakePlayerNeLOuvrePas`, `lOrdreEstRefuseSiLeRoleSePerdMenuOuvert` (menu fermé), `unStockSeRetireEtRevient`.
- [ ] **Step 2 :** implémenter. **Une seule montée de protocole** pour tout le lot, valeur lue et écrite dans le commentaire du
  canal ; l'essai « client à l'ancien protocole refusé » mis à jour ; relevés du banc et de l'E2E mis à jour.
- [ ] **Step 3 :** `grep` des 28 fichiers qui citent l'ancien nom (`EngineerBench…`) : essais, démos et films du devcontent
  (`DemoEtabli`, `FilmEtabli`, `BenchVisualGameTests`…) réécrits sans changer ce qu'ils prouvent ; le film de l'établi reste
  rejouable. Passe complète sans le pack.
- [ ] **Step 4 :** mutations vues rouges : rôle non revérifié dans `stillValid` ; catalogue de l'ingénieur envoyé pour la
  paillasse ; file d'un métier écrasée par l'autre côté client. Commit « feat(m3): menu, écran et paquets par métier
  (protocole N) ».

**Preuve de sortie :** passe complète des GameTests de l'établi et de l'ingénieur, octets des fragments décodés (métier lu),
protocole écrit avec la valeur effective. **Estimation :** 7 à 10 h.

### Task 3: La paillasse : bloc, habillage et écran

**Files :**
- Create : `bench/client/BenchStyle.java` (textures `gui/` et couleurs d'un métier ; deux instances, `ENGINEER` reprenant
  exactement les constantes de `BenchTheme`, `DOCTOR` neuve), `assets/oneforallsurvival/textures/gui/doctor_bench_{metal,well,
  brass,frame,rivet,slot,button}.png` (7 fichiers, mêmes tailles que `bench_*.png`), `blockstates/doctor_bench.json`,
  `models/block/doctor_bench_{stopped,running,no_power,fault}.json`, `models/item/doctor_bench.json`,
  `textures/block/doctor_bench_*.png`, `data/oneforallsurvival/recipes/doctor_bench.json` (table, matériaux vanilla),
  `data/oneforallsurvival/loot_tables/blocks/doctor_bench.json`
- Modify : `bench/client/BenchTheme.java` (méthodes d'instance sur `BenchStyle`, les méthodes statiques déléguent au style de
  l'ingénieur : **aucun des 33 fichiers qui le citent ne change**), `CategoryPane`, `RecipeListPane`, `DetailPane`, `QueuePane`,
  `BenchStockScreen`, `BenchScreen` (reçoivent le style), `bench/BenchRegistry.java` (onglet créatif), `lang/*.json`
  (« Paillasse de médecin », titres, infobulles : « Fabrique le matériel médical. Médecin seulement. »)
- Test : `BenchStyleTest` (JUnit : la palette de l'ingénieur est **octet pour octet** celle d'avant ; contraste du texte du
  médecin ≥ 4,5:1 sur ses fonds) ; GameTests `PaillasseVisuelGameTests` (bloc posé, quatre états, collision, lumière, récupération)

**Interfaces :**
- Produces : `BenchStyle.of(BenchKind)`, `plate/well/slot/rivets/button/rule/item…` (mêmes signatures que `BenchTheme`, en
  instance) ; état du bloc par `ElectricMachineBlock.STATE` comme l'ingénieur.

- [ ] **Step 1 :** maquette d'abord : une image de l'écran dans les deux styles côte à côte (devcontent `DemoEtabli`), regardée ;
  proposition de départ du cahier : matières (carrelage blanc, inox, papier d'ordonnance), couleurs (blanc, vert d'eau, bleu des
  blocs d'Hospitals, croix rouge en accent), onglets en fiches cartonnées, liste en tiroirs à médicaments, file en flacons
  étiquetés. La **disposition ne bouge pas** d'un pixel (le joueur qui change de rôle s'y retrouve).
- [ ] **Step 2 :** JUnit et GameTests rouges ; implémenter ; recette de la paillasse : vanilla seulement (départ : quartz,
  barres de fer, verre, papier, un seau d'eau, sur le modèle de l'établi qui n'utilise que des matériaux de base) ; elle reste
  sur la table (`ALWAYS_ON_TABLE` étendu aux établis de métier par `BenchKind.blockId`).
- [ ] **Step 3 :** bloc : paillasse de laboratoire bricolée, lampe, balance, flacons ; quatre modèles (arrêté, en marche, sans
  courant, en panne) ; boîtes de collision relevées sur les éléments ; lumière 10 en marche.
- [ ] **Step 4 :** captures de l'écran (liste vide, liste pleine, recherche, détail avec manque, file en cours, stock) et du
  bloc (quatre états, de jour et de nuit) aux deux tailles, regardées une à une ; `BenchStyleTest` rouge vu sous mutation (une
  couleur de l'ingénieur changée). Commit « feat(m3): la paillasse du médecin et son habillage ».

**Preuve de sortie :** images regardées (liste dans `lot-m3.md`), JUnit de la palette, GameTests. **Estimation :** 7 à 10 h.

### Task 4: Nettoyage du pack et recettes du médecin

**Files :**
- Create : `data/oneforallsurvival/tags/items/table_decor.json` (liste de la tâche 0, entrées `"required": false`),
  `data/oneforallsurvival/bench_overrides/hospitals_<objet>.json` (un fichier par objet retiré : `phone`, `tablet`, `computer`,
  `computer_chip`, `doctor_spawn_egg`, `nurse_spawn_egg`, `blood_type_tester`, plus `cloth_to_wool` si F6 le demande),
  `data/hospitals/recipes/*.json` (les 16 recettes de décor de la question Q3 : vitre à la place de `computer`, poudre de
  redstone à la place de `computer_chip`),
  `medical/BrewingGate.java` (alambic), `medical/PharmacyCleanup.java` (échanges du villageois et structure, selon F5)
- Modify : `bench/BenchCatalog.java` (`stays` lit `table_decor`), `src/main/resources/META-INF/mods.toml` (dépendances
  facultatives `hospitals` et `marbledsfirstaid` en `ordering="AFTER"` si F1 le confirme), `medical/MedicalRegistry.java`
  (écouteurs), `lang/*.json`, `data/oneforallsurvival/tags/items/bench/doctor.json`
- Test : JUnit `BrewingRulesTest` (qui obtient le résultat) ; GameTests `PaillasseCatalogueGameTests` (sans pack : objets
  d'essai), `PackGameTests` (avec le pack : tout le reste)

**Interfaces :**
- Produces : tag `oneforallsurvival:table_decor` ; `BrewingGate.mayBrew(@Nullable UUID lastOpener, boolean resultReserved,
  Predicate<UUID> isDoctor) : boolean` (pur) ; `PharmacyCleanup.onVillagerTrades(VillagerTradesEvent)`.

- [ ] **Step 1 : GameTests rouges** : sans pack (objets d'essai de `doctorMods`, `table_decor`, `bench/doctor`) : `uneRecetteDHospitalsQuitteLaTable`,
  `leDecorResteSurLaTable`, `leTagDuMedecinTranche`, `lesRecettesRetireesNeSontNiAuCatalogueNiAFTable`,
  `unAssembleurMecaniqueNeVoitPlusLaRecette`, `lIngenieurNeVoitPasLesRecettesDuMedecin`. **Avec le pack** (`PackGameTests`) :
  `aucuneRecetteDuMedecinNeResteSurLaTable` (236 de table d'Hospitals + 17 de Medical Remedies + 3 de First Aid : chacune au catalogue
  de la paillasse, au décor, ou retirée ; effectifs écrits dans le message), `laPaillasseListeLesPremiersSecours` (`firstaid:bandage`,
  `marbledsfirstaid:bandages`, `marbledsfirstaid:splint`, `hospitals:tourniquet`), `aucuneRecetteDeMelangeurNeFabriqueUnSoin`
  (aucune `create:mixing` dont un résultat est de `marbledsfirstaid` : garde pour E3), `leBandageDeFortuneResteSurLaTable`.
- [ ] **Step 2 :** dresser `table_decor.json` et les surcharges depuis les listes de la tâche 0 ; implémenter `stays` ; vérifier
  que **chaque** entrée de la liste existe dans le jar (script) et qu'aucune n'est un objet de `medical_care`.
- [ ] **Step 3 :** alambic (F4) : un non-médecin ne tire pas de la distillation un objet de `medical_care` ou de `bench/doctor` ;
  GameTests `unCitoyenNObtientPasLaMorphine`, `unMedecinLObtient`, `unePotionVanillaResteLibre`, `lePremierJoueurNEstPasLeDernier`.
- [ ] **Step 4 :** villageois et structure (F5) ; GameTest `lePharmacienNeVendPlusRien` (échanges vides), vérification que la
  structure ne figure plus dans les ensembles (lecture du registre des structures du serveur d'essai).
- [ ] **Step 5 :** passe complète sans puis avec le pack ; mutations vues rouges : décor retiré de `table_decor` (la recette
  disparaît de la table et du catalogue : le test « décor » la voit) ; alambic ouvert à tous. Commit « feat(m3): recettes du
  médecin à la paillasse, décor rendu à la table, pack nettoyé ».

**Preuve de sortie :** effectifs relevés (catalogue de la paillasse, décor, retirés) cohérents avec la tâche 0 ; GameTests avec
le pack. **Estimation :** 6 à 9 h.

### Task 5: Groupe sanguin neutralisé

**Files :**
- Create : `medical/BloodNeutral.java` (règles et écouteurs), `medical/HospitalsBlood.java` (**seul** fichier qui nomme
  Hospitals, derrière `ModList.isLoaded("hospitals")`), un paquet de ressources intégré au mod (`AddPackFindersEvent`,
  `Pack.Position.TOP`) portant `assets/hospitals/lang/en_us.json` et `fr_fr.json` (F1 : dans `assets/` du mod ils sont ignorés) (clés de noms et d'infobulles des poches, seringues et du testeur)
- Modify : `build.gradle` (Hospitals en `compileOnly` si F2 le demande, avec la même coordonnée que le `runtimeOnly`),
  `medical/MedicalRegistry.java`, `data/oneforallsurvival/medical_items/hospitals.json` (poches et seringues de sang : même
  niveau de soin, sans groupe), `lang/*.json`
- Test : `BloodNeutralRulesTest` (JUnit : choix de la poche) ; GameTests `SangNeutreGameTests` (lot `sang_neutre`) ; avec le
  pack : `PackGameTests.laTransfusionEstUniverselle`

**Interfaces :**
- Produces : `BloodNeutral.CANONICAL = "O-"` (réglage `canonicalBloodType`) ; `BloodNeutral.pickBag(List<ItemStack>) :
  OptionalInt` (n'importe quelle poche pleine, la plus remplie d'abord) ; `HospitalsBlood.setType(ServerPlayer, String)`.

- [ ] **Step 1 : GameTests rouges** (avec Hospitals) : `chaqueJoueurALeMemeGroupe` (connexion, clone, réapparition),
  `leKitDePerfusionAcceptTouteLaPoche` (poche d'un autre groupe : le kit marche, la poche est consommée, rien d'autre),
  `uneSeringueDePrelevementNePorteAucunGroupe`, `leTesteurNAffichePasDeGroupe` (retiré : refusé sans message de groupe),
  `leLivreDuSangNeDitAucunGroupe` (F3 faux : pas de banque ; image `bm_medium.png` du livre remplacée ou recette retirée), `aucunNomNiInfobulleNeDitUnGroupe` (liste des 8 poches, 8 seringues : texte rendu sans
  `+`, `-`, `A`, `B`, `AB`, `O` isolés), `unNonMedecinResteRefuse` (M1 inchangé).
- [ ] **Step 2 :** implémenter selon le verdict de F2 (variable écrite + poche ramenée au groupe canonique **avant** le geste
  d'Hospitals ; sinon geste annulé et refait par le mod, tâche 5 bis écrite dans le rapport) ; noms neutres selon F1.
- [ ] **Step 3 :** avec le pack, sous le verrou : prélever une seringue sur soi et sur un autre joueur, transfuser avec le kit,
  lire les noms et infobulles à l'écran (captures aux deux tailles, regardées) ; mutations vues rouges : un groupe laissé dans
  un nom ; le groupe aléatoire de la première connexion non remplacé. Commit « feat(m3): le groupe sanguin n'existe plus ».

**Preuve de sortie :** huit noms et huit infobulles relus à l'écran, GameTests avec Hospitals, verdict de F2 appliqué.
**Estimation :** 5 à 8 h.

### Task 6: Dossier médical : registre et alimentation (49)

**Files :**
- Create : `medical/record/MedicalRecords.java` (`SavedData` plafonné, `append`, `lines(UUID)`, `addNote`, relecture NBT),
  `medical/record/RecordLine.java`, `medical/record/RecordKind.java`, `medical/record/RecordRules.java` (pur),
  `medical/record/RecordText.java` (textes des lignes, aucune chaîne en dur)
- Modify : `medical/TreatmentService.java` (fin d'un soin : ligne `CARE` ou `FIRST_AID`, fin d'un relevage, choc),
  `medical/DownedService.java` (`knockDown` : ligne `DOWNED` **sans auteur** ; `revive` : ligne `REVIVED` avec le moyen),
  `medical/MedicalCommands.java` (`/medical record <joueur>` niveau 2), `medical/MedicalConfig.java` (`recordMaxLines` 200,
  `recordNoteMax` 200, `recordCopyLines` 30), `lang/*.json`
- Test : `RecordRulesTest`, `MedicalRecordsTest` (JUnit : plafond, ordre, notes gardées, NBT, ligne corrompue ignorée,
  jamais de nom d'agresseur dans le texte) ; GameTests `DossierRegistreGameTests` (lot `dossier_registre`)

**Interfaces :**
- Produces : `record RecordLine(long gameTime, long dayTime, long epochMillis, RecordKind kind, UUID author, String
  authorName, String textKey, List<String> args)` (`toString` sans identifiant) ; `enum RecordKind { CARE, FIRST_AID, DOWNED,
  REVIVED, NOTE }` (M4 y ajoutera `FRACTURE`, `BLEEDING`, `INFECTION`, `PILL`, M5 `OPERATION`, `XRAY`) ;
  `MedicalRecords.get(MinecraftServer)`, `append(UUID patient, RecordLine)`, `lines(UUID) : List<RecordLine>`,
  `addNote(UUID patient, ServerPlayer doctor, String text)` ; `RecordRules.trim(List<RecordLine>, int max)` (les plus
  anciennes partent, les notes en dernier), `RecordRules.mayRead(Role)`, `RecordRules.clean(String note, int max)` (retire
  les codes de format et les retours à la ligne, borne la longueur).

- [ ] **Step 1 : JUnit rouges** (`RecordRulesTest`, `MedicalRecordsTest`).
- [ ] **Step 2 : GameTests rouges** : `unSoinMedicalLaisseUneLigne` (patient, soignant, objet, partie, jour), `unPremierSecoursLaisse
  UneLigne` (Q1 A : mention « premier secours »), `uneMiseATerreLaisseUneLigneSansAuteur`, `unRelevageLaisseUneLigne`
  (garde-fou, médecin, défibrillateur, équipe), `lePlafondEstDur` (201 lignes : 200), `unDossierSurvitALaRelance`,
  `laCommandeDeLEquipeLitUnDossierHorsLigne` (niveau 0 refusé).
- [ ] **Step 3 :** implémenter ; écriture par **une** méthode (`append`) appelée au serveur seulement, jamais depuis un paquet ;
  si la réponse à Q1 est B, `FIRST_AID` n'est pas écrit (un test le prouve).
- [ ] **Step 4 :** mutations vues rouges : agresseur écrit dans la ligne `DOWNED` ; plafond ignoré ; ligne de premier secours
  écrite alors que la réponse est B. Commit « feat(m3): le dossier médical se remplit tout seul ».

**Preuve de sortie :** JUnit et GameTests, une relance du serveur d'essai qui relit un dossier. **Estimation :** 5 à 7 h.

### Task 7: Dossier médical : l'ouvrir, y écrire, en remettre une copie

**Files :**
- Create : `medical/record/RecordService.java` (écouteurs : porte-bloc ou dossier d'Hospitals sur un joueur, ou dans le vide),
  `medical/record/RecordPackets.java` (`Open` serveur vers client, `AddNote` et `GiveCopy` client vers serveur, une page à
  la fois si le dossier est long), `medical/record/MedicalCopyItem.java` (copie lisible, NBT : patient, médecin, dates, lignes),
  `medical/record/client/RecordScreen.java`, `medical/record/client/RecordLayout.java` (pur), `medical/record/client/RecordClient.java`,
  `data/oneforallsurvival/tags/items/record_tools.json` (`hospitals:clipboard`, `hospitals:folder`, `required: false`),
  `assets/oneforallsurvival/textures/item/medical_copy.png`, `models/item/medical_copy.json`
- Modify : `bench/BenchNetwork.java` (**mêmes protocole et identifiants que la tâche 2** : relire, prendre les deux ou trois
  suivants), `medical/MedicalRegistry.java` (objet, écouteurs, onglet créatif), `lang/*.json`
- Test : `RecordLayoutTest` (JUnit : lignes mesurées en français à 320 × 240, rien qui finit par « … », notes longues
  coupées proprement) ; GameTests `DossierUsageGameTests` (lot `dossier_usage`)

**Interfaces :**
- Produces : `RecordPackets.Open(UUID patient, String name, boolean self, List<RecordLine> page, int pageIndex, int pages)`
  (au **médecin seulement**), `AddNote(UUID patient, String text)`, `GiveCopy(UUID patient)` ; `MedicalCopyItem.write(ItemStack,
  RecordSnapshot)`, `read(ItemStack)` ; ouverture accessible aussi à l'équipe sans rôle (niveau 2).

- [ ] **Step 1 : JUnit puis GameTests rouges** : `leMedecinOuvreLeDossierDUnPatient` (clic droit, porte-bloc, 3 blocs en vue),
  `leMedecinOuvreLeSien` (dans le vide), `unCitoyenEstRefuse` (message, aucun paquet `Open` reçu : octets lus),
  `lePatientNeVoitRien` (le patient n'a reçu aucun paquet), `unPatientHorsDePorteeOuDerriereUnMur`, `uneNoteSAjoute` (200
  caractères, bornée ; codes de format retirés), `uneNoteForgeeTropLongue` (refusée), `unAutreMedecinPeutEcrire`,
  `laCopieSeRemetAuPatient` (une par 30 s, dans l'inventaire, lisible par n'importe qui, ne nomme aucun agresseur),
  `unFakePlayerNeLitRien`, `lEquipeLitSansRole`.
- [ ] **Step 2 :** implémenter ; écran dans le style du médecin (`BenchStyle.DOCTOR`) : en-tête (nom du patient, nombre de
  lignes), liste défilante datée (jour du monde, date réelle, auteur, texte), champ de note, boutons « Ajouter la note » et
  « Remettre une copie » ; copie lisible en lecture seule avec le même écran.
- [ ] **Step 3 :** captures (dossier vide, plein, note longue, copie lue) aux deux tailles, regardées ; mutations vues rouges :
  `Open` envoyé à un citoyen ; note non bornée ; patient qui reçoit le paquet. Commit « feat(m3): ouvrir le dossier, y écrire,
  en remettre une copie ».

**Preuve de sortie :** octets reçus par un citoyen (zéro paquet), images regardées. **Estimation :** 6 à 9 h.

### Task 8: Essais réels

**Files :**
- Modify : `src/devcontent/.../SoinShots.java` (mode `-PsoinShotsPaillasse`), `TelephoneShots.java` (mode du banc `duo-paillasse`),
  `TelephoneBilan.java` (`attendues`), `RelevesBanc.java`, `E2eClient.java` (étape `paillasse()` placée selon la leçon du
  2026-11-15), `E2ePaillasse.java`, `E2ePaillasseServeur.java`

**Un client** : poser la paillasse, l'ouvrir (médecin), commander un pansement de First Aid et une trousse de Medical Remedies,
voir la file avancer à la main puis sous courant, annuler, récupérer au stock ; ouvrir l'établi d'ingénieur (refusé) ; lire
un nom de poche de sang (aucun groupe) ; ouvrir le dossier d'un patient d'essai, ajouter une note, lire la copie ; constater
qu'une recette de bloc de sol d'Hospitals est de nouveau à la **table de craft** (vrai clic sur la grille).

**Banc à deux clients `duo-paillasse`** (A citoyen, B médecin) : B fabrique un pansement à la paillasse et le **vend** à A (échange ou
étal du mod) ; A l'utilise sur B ; B ouvre son dossier : la ligne « premier secours » de A y est (Q1) ; A tente d'ouvrir la
paillasse, le dossier de B et une poche de sang (refus, aucun paquet de dossier reçu par A, relevé des octets) ; A mis à terre
par un joueur d'essai puis relevé : B lit les lignes « mis à terre » (sans agresseur) et « relevé par B » ; B remet une copie
à A, A la lit. Chaque attente par drapeau, jamais par délai (leçon du 2026-12-03).

**E2E sur serveur dédié avec le pack** : un vrai joueur médecin fabrique à la paillasse depuis une recette réelle de Medical
Remedies, se déconnecte, la file avance, il revient ; relance du serveur : file, stock et dossier toujours là ; ancienne
sauvegarde d'ingénieur relue ; aucune recette du médecin sur la table du vrai `RecipeManager` ; groupe sanguin absent des noms
du vrai jeu ; décor d'Hospitals fabriquable à la table.

- [ ] **Step 1 :** écrire les modes et l'étape ; compiler les trois jeux de sources.
- [ ] **Step 2 :** lancer sous le verrou (client seul, puis `deux-clients.ps1 -Mode duo-paillasse`, puis étape seule et relance,
  puis passage complet et relance), heure de fin annoncée et rappel programmé ; lire `guet.log` et la ligne « bilan », jamais le
  seul code.
- [ ] **Step 3 :** résultats copiés tels quels dans `lot-m3.md` ; rejouer `duo` (T4), `duo-soins` (M1) et `duo-aterre` (M2)
  pour la non-régression du protocole ; commit.

**Estimation :** 7 à 11 h.

### Task 9: Revue critique du lot (captures et vidéo)

**Files :**
- Modify : ce que la revue trouve ; `docs/verifications/revue-m3.md` (nouveau)

Consigne de Killian (09/12) : regarder le lot en jeu, s'auto-critiquer, trouver les défauts **et ce qui manque**, corriger
**sans demander** (ce qui change une décision de Killian ou une règle du cahier est consigné, pas appliqué en silence).

- [ ] **Step 1 :** enregistrer une **vidéo** et des captures du lot en jeu (un client, puis le banc) : paillasse neuve,
  commande et file, annulation, stock, refus d'un citoyen, dossier ouvert sur un patient, note, copie, poche de sang. Regarder
  chaque image aux deux tailles, lire les messages et les infobulles, écouter les sons (aucun son n'existe pour la fin d'un
  craft à la paillasse : à décider).
- [ ] **Step 2 :** liste des défauts et des manques (écrire d'abord ce que **devrait** montrer un joueur qui découvre la
  paillasse sans lire le wiki : un indice du rôle requis, l'état de la file hors de l'écran, un son de fin de craft, le nom du
  médecin dans la ligne du dossier, la lisibilité de l'écran quand le catalogue compte plus de 200 recettes) ; chaque défaut :
  un test rouge, la correction, le test vert.
- [ ] **Step 3 :** rejouer les deux clients réels après correction ; consigner dans `revue-m3.md` : défauts corrigés (avec
  preuve), constats sans défaut, **non traité** et pourquoi. Commit.

**Estimation :** 4 à 6 h.

### Task 10: Vérification, wiki, liste d'essais (sans export)

**Files :**
- Modify : `docs/verifications/lot-m3.md`, `docs/a-tester-par-killian.md` (section « Médecin (lot M3) »), `wiki/data/medecin.json`
  (cartes : paillasse, ce qui s'y fabrique, premiers secours à acheter, dossier médical, sang sans groupe), `wiki/data/objets.json`
  et `recettes.json` (paillasse et copie du dossier ; les recettes d'Hospitals passent de la table à la paillasse),
  `wiki/tools/visuels.json`, scènes de l'atelier, `docs/superpowers/specs/2026-11-08-metier-medecin-design.md` (§6 : M3 livré ;
  §4 : écarts E3 et sommeil), `tasks/todo.md` (section « Médecin »), `.superpowers/sdd/2026-12-10-lot-medecin-3/questions.md`
  (réponses reçues)

- [ ] **Step 1 :** JUnit complet avec `--rerun` (ligne `> Task :test` sans `UP-TO-DATE`) ; GameTests complets sans puis avec le
  pack ; banc, E2E et captures de la tâche 8 cités.
- [ ] **Step 2 :** wiki selon `docs/wiki-instructions.md` **en entier** : captures neuves (paillasse, écran, dossier), chaque
  affirmation relue dans le code (rôle, durées, plafond, qui voit quoi), `check_wiki`, `shoot_wiki`, relecture par un autre agent
  en lecture seule avant de pousser.
- [ ] **Step 3 :** `lot-m3.md` : tests (comptes, lots, mutations vues rouges), banc, E2E, captures, choix et réponses de Killian,
  **« Non prouvé et limites »** (au moins : pack complet sur le mini PC, Mac, structure de pharmacie sur une carte déjà générée,
  conflit éventuel avec P2, pas d'export). `docs/a-tester-par-killian.md` : essais pour Killian (acheter un pansement à un médecin,
  voir qu'un bloc de sol se fabrique à la table, ouvrir un dossier). **Pas d'export de jar.** Commit et push.

**Estimation :** 3 à 5 h.

## Estimation totale

| Tâche | Heures d'agent (bas–haut) |
|---|---|
| 0 Preuves préalables | 3–4 |
| 1 Un établi par métier, noyau | 6–9 |
| 2 Menu, écran, paquets, JEI (protocole) | 7–10 |
| 3 La paillasse, bloc et habillage | 7–10 |
| 4 Nettoyage du pack et recettes | 6–9 |
| 5 Groupe sanguin neutralisé | 5–8 |
| 6 Dossier : registre | 5–7 |
| 7 Dossier : usage, note, copie | 6–9 |
| 8 Essais réels | 7–11 |
| 9 Revue critique | 4–6 |
| 10 Vérification, wiki | 3–5 |
| **Total** | **59–88 h** |

Rythme mesuré le 09/12 : une tâche de code toutes les 50 min en moyenne (verrou compris) ; les heures ci-dessus sont les
estimations pessimistes des plans. Sans l'attente du verrou Minecraft ni les tours de revue.

## Ce qui reste hors de ce lot

- Fractures, saignements, infection, pilules utiles : **M4** (le dossier y reçoit ses lignes `FRACTURE`, `BLEEDING`,
  `INFECTION`, `PILL`).
- Coffret électrique, radiographie, opérations, autoclave, centrifugeuse : **M5** (lignes `OPERATION`, `XRAY`) ; lit
  d'hôpital, repos, chaîne de pharmacie, sommeil de First Aid baissé : **M6**.
- Établi de policier et d'agriculteur (une constante de `BenchKind`, un tag, un habillage) : lots **P2** et agriculteur.
- Constat de police et nature de la blessure : **P5**.
- Film du médecin : voir la question M4-Q4.
