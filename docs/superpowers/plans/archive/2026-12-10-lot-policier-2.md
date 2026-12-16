# Métier de policier, lot P2 : établi, taser, contraventions et cellule, plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or
> superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**But :** donner à la police des moyens non létaux et des sanctions qui ne bloquent pas un joueur : son **établi**, le
**taser bricolé** (54), le **carnet de contraventions** (60) dont l'amende est prélevée à distance au profit du trésor,
et la **cellule** (61) où une peine se compte en temps connecté, sous un plafond.

**Architecture :** l'établi est une valeur de plus de `BenchKind` (l'établi par métier existe depuis le médecin M3). Le
taser reprend la batterie `ItemBattery` et l'effet `stunned` de P1. Une amende est une **facture publique** de genre
`fine` : le prélèvement, les relances de minuit, l'objet facture et les avis existent déjà. La cellule est une porte à
verrou, une détection de volume clos pure et réutilisable, et une détention écrite au playerdata comme les menottes.

**Tech Stack :** Forge 47.4.28, Java 17, First Aid (pack), JUnit, GameTests (`JoueurDeTest`), banc à deux vrais clients
(`tools/minecraft/deux-clients.ps1`), E2E sur serveur dédié avec le pack, atelier du wiki.

**Spec :** [le métier de policier](../../specs/archive/2026-11-08-metier-policier-design.md) : §3 (temps connecté, registres
plafonnés), §4 (établi, état étourdi, journal), features **54, 60, 61**, §7 (« un taser déchargé ne fait rien », « la
peine se fige à la déconnexion », « un détenu ne casse pas sa cellule », scénario d'interpellation). Barème :
[maire](../../specs/archive/2026-11-08-metier-maire-design.md), feature 105. Plan et preuves de P1 :
[plan](2026-12-05-lot-policier-1.md), [vérification](../../../verifications/lot-p1.md).

## Découpage

Le cahier (§6) met en P2 : **53, 54, 60, 61**. La matraque (53) est livrée avec P1. L'**établi de policier**, que le
cahier plaçait en P1 et qui attendait l'établi par métier, vient ici. (Le plan P1 avait recoupé en « P2 établi, P3
taser, amendes, cellule » : ces deux lots sont réunis, rien n'est retiré.) La réponse de Killian du 09/12 reste : **la
police n'a aucun geste sur un joueur à terre** (`PoliceRestraints.mayAct`).

**Base :** à démarrer quand les tâches 11 et 12 de P1 sont sur `origin/main` et après la tâche 2 de
[Maire M2](2026-12-10-lot-maire-2.md) (`TownFines`).

## Ce qui existe déjà (relu sur `origin/main` le 10/12, `b960d38`)

| Pièce | Où | État |
|---|---|---|
| Établi par métier | `BenchKind` (`ENGINEER`, `DOCTOR`), `JobBenchBlock` (formes), `BenchStyle.of`, `BenchConfig.modsByKind`, `BenchRegistry`, tag `bench/<métier>`, `ALWAYS_ON_TABLE` | ajouter `POLICE` ; `JobBenchBlock` choisit la forme par un « docteur sinon ingénieur » à remplacer |
| Objets de police | `PoliceRegistry` ; menottes, clé, matraque, sac sur la table (`table_only.json`) | à envoyer à l'établi |
| Étourdi, gardes, joueur à terre | `StunEffect.apply`, `PoliceRestraints` (`level`, `may`, `mayAct`) | à réutiliser |
| Menottes | `RestraintService.release(cible, Reason, par)`, délai dans `sample` | raison « incarcéré » et délai suspendu en cellule |
| Journal, casier, masqué | `PoliceAction` (ajouts à la fin), `PoliceLog.gesture`, `CriminalRecords.noteAbout` (rien pour un masqué) | à réutiliser |
| Batterie d'objet | `ItemBattery` (recharge accroupi sur une source), modèles : `WelderItem`, `DefibrillatorItem` | à réutiliser |
| Facture publique | `InvoiceRegistry.issuePublic(...)`, `DebitPayee` / `DebitPayees.register`, `DirectDebit.present`, `InvoiceItem.of`, `/invoice copy` | genre `fine` à inscrire |
| Barème | `TownFines.motifs()`, `amount(id)` (Maire M2, tâche 2) | à consommer |
| Réseau | `PROTOCOL = "23"` au 10/12 ; Maire M2 et Médecin M4 à M6 le montent | **valeur et identifiants libres relus à la tâche 7** |
| Volume clos | aucun (la serre de l'agriculteur n'existe pas) | à écrire, réutilisable par elle |

## Global Constraints

- **Aucune loi codée** : refus seulement pour un rôle réservé, une contrainte posée, un état technique (déchargé,
  cellule ouverte, visage caché). Le mod **ne désigne jamais un coupable**.
- Réservés au rôle Policier (équipe niveau 2 admise, `FakePlayer` refusé en première ligne) : tirer au taser, dresser
  et solder une contravention, verrouiller la porte de cellule, incarcérer, libérer.
- Établi : « exactement le même fonctionnement que l'établi d'ingénieur », habillage propre : **métal riveté, papier
  kraft de dossier, liège** ; **bleu nuit, gris acier, jaune** de bande de scène de crime ; onglets en chemises
  cartonnées, coût sur un formulaire tamponné, file en fiches punaisées ; bloc : bureau de poste récupéré avec lampe,
  tampon et classeur. Il se fabrique sur la table avec des matériaux vanilla. Ses recettes quittent la table pour tous.
- Taser : **8 blocs** au plus ; chaque tir consomme une charge, délai entre deux tirs ; sans charge il ne fait rien ;
  fabriqué à l'**établi d'ingénieur** ; dégât minime au torse ; joueur ou mob **étourdi**.
- Contravention : motif de la liste (montant du **barème**, non modifiable par le policier) ou motif libre (montant
  écrit) ; avis (objet) remis ; casier « impayée » ; prélevée à distance et **marquée payée automatiquement** ; marque
  manuelle possible. L'argent va au trésor, au cuivre près.
- Cellule : peine **en temps connecté**, plafond **30 minutes** (`cellMaxMinutes`) ; les menottes tombent à l'entrée ;
  le détenu ne casse aucune paroi (protection pour lui seul) ; à la fin la porte se déverrouille et il est prévenu ;
  une relance ne perd rien ; l'équipe libère à tout moment.
- Config `oneforallsurvival-police.toml` : `taserCapacity` 6000, `taserShotCost` 1000, `taserRange` 8,
  `taserCooldownSeconds` 5, `taserStunSeconds` 5, `taserDamage` 1.0, `freeFineMaxAmount` 1000, `fineCooldownSeconds` 10,
  `cellMaxMinutes` 30, `cellMaxVolume` 96, `cellEscapeGraceSeconds` 5.
- Textes en français avec accents (`fr_fr`, `en_us`), et **mesurés** dans les écrans (leçon P1 tâche 10) ; jamais
  « SolarTown ». Paquets bornés ; `toString` sans UUID ; une seule montée de protocole pour le lot.
- GameTests : 8 par lot au plus ; `@AfterBatch` qui fait partir les joueurs d'essai et vide contraintes et détentions ;
  vie lue : aussi `-PwithPack` ; espace fermé pour un joueur gardé plusieurs secondes.
- Lancements : verrou Minecraft (procédure du `CLAUDE.md` global, à donner à tout sous-agent), compiler les trois jeux
  de sources avant, heure de fin annoncée et rappel, second écran sans prise de souris. Wiki dans le même travail
  ([instructions](../../wiki-instructions.md) lues en entier). Commits par chemins, jamais `-A`. **Pas d'export de jar.**

## Review Focus

1. **Détenu bloqué** : relance, déconnexions répétées, policier parti ou sans rôle, porte détruite, paroi retirée par
   l'équipe, mort, mise à terre, chunk non chargé au démarrage. Attendu : la peine finit toujours (au plus 30 minutes
   connectées) ou la détention tombe. Test : `CelluleTempsGameTests.aucuneSituationNeLaisseUnDetenuSansFin` (tâche 6).
2. **Amende payée deux fois ou argent créé** : refusée puis payée avec l'avis, puis minuit ; soldée à la main puis
   présentée ; débiteur absent. Attendu : un seul débit, trésor crédité une fois du montant. Test :
   `ContraventionGameTests.uneAmendeNeSePaieQuUneFois` (tâche 4).
3. **Taser abusé** : à travers un mur ou des barreaux, rafale, deux tasers, seconde main, recharge, cible à terre,
   combat entre joueurs coupé. Attendu : jamais au travers d'un bloc plein, délai par joueur, aucune charge créée. Test :
   `TaserGameTests.niAuTraversNiEnRafale` (tâche 3).
4. **Identité masquée révélée** : amende ou incarcération d'un cagoulé. Attendu : amende refusée (question 1) ; peine
   possible, sans ligne au casier ni nom aux messages. Tests : `ContraventionGameTests.unMasqueNEstPasVerbalise`
   (tâche 4), `CelluleGameTests.unMasqueNEstPasNomme` (tâche 6).
5. **Évasion et piège** : perle, fruit de chorus, TNT du détenu, seau, seconde porte, bateau, complice qui perce ; et
   un citoyen non détenu enfermé derrière une porte verrouillée. Attendu : le détenu ne sort pas seul par ses gestes,
   un complice le peut (évasion notée) ; le citoyen peut casser une paroi. Test :
   `CelluleGameTests.leDetenuNeSortPasSeul` (tâche 6).

## Questions pour Killian (la recommandation s'applique sans réponse)

1. **Amende à un joueur masqué ?** La prélever à son compte dirait qui il est. Recommandé : **refusée** (« Visage
   caché ») ; retirer la cagoule à la fouille d'abord. Autre choix : acceptée, sans casier.
2. **Un complice perce la cellule : que devient la peine ?** Recommandé : **elle s'arrête, « Évasion » au casier, les
   policiers connectés sont avertis** (le crime fait partie du RP). Autre choix : le détenu est ramené en cellule.
3. **Montant maximal d'un motif libre ?** Recommandé : **1 000 cuivres** (réglable). Au-delà, le maire ajoute un motif.
4. **Réglages du taser ?** Recommandé : **6 tirs par charge, 5 s d'étourdissement, 5 s entre deux tirs**.
5. **La porte de cellule déverrouillée sert-elle à tous ?** Recommandé : **oui**, comme une porte ; verrouillée, elle ne
   s'ouvre et ne se casse que par la police et l'équipe.

## Choix de l'auteur (contestables)

- Tout tir part, même manqué ; un citoyen qui tire reçoit le refus et ne perd rien. Mob touché : étourdi (lenteur).
- Dégât du taser : jamais sous le plancher de la matraque (`batonSafeHealth`) : il ne met pas à terre.
- L'avis de contravention est l'**objet facture** de la facture publique, nommé « Avis de contravention » : il permet de
  payer plus tard ; aucun objet neuf.
- La cellule est le volume clos autour du **détenu** dont la porte fait partie des parois ; elle est refusée si une
  autre porte, trappe ou portillon la borde. Les blocs pleins ou partiels sont des parois.
- Les menottes rendues à l'entrée vont à l'inventaire du policier.
- Sortir porte déverrouillée par la police est une libération ; porte verrouillée, une évasion. La mort met fin à la
  peine (comme les menottes) ; la mise à terre non.
- Plusieurs détenus peuvent partager une cellule ; la porte se déverrouille quand le dernier a fini.

## Faits à prouver avant de s'appuyer dessus (tâche 0)

| # | Fait supposé | Tâches | Si faux |
|---|---|---|---|
| F1 | Un `BenchKind` de plus ne demande que bloc, tag, mods, rôle, style, forme et textes ; menu, paquets, JEI, files et stocks suivent | 1 | liste des endroits complétée |
| F2 | Payer l'objet facture d'une facture publique, ou son prélèvement de minuit, passe par `DebitPayee.receive` une seule fois ; `cancel` empêche les deux | 4 | garde dans le genre `fine` |
| F3 | Une répartition First Aid au torse seul se charge pour `police_taser` | 3 | répartition par défaut, limite écrite |
| F4 | Un `DoorBlock` en `BlockSetType.IRON` ne s'ouvre pas à la main ; la redstone s'ignore par `neighborChanged` (tâche 0 : **et** `getStateForPlacement`) | 5 | bloc de porte écrit à part |
| F5 | Perle et chorus passent par `EntityTeleportEvent` annulable ; une explosion donne son auteur indirect à `ExplosionEvent.Detonate` | 6 | refus à l'usage de l'objet |
| F6 | Les états `stunned` et menotté coupent déjà l'usage du taser par la garde `USE_ITEM` | 3 | contrôle dans le taser |

**Verdicts (10/12, tâche 0)** : les six faits tiennent, avec trois écarts reportés aux tâches 4, 5 et 6. Détail :
[docs/verifications/lot-p2.md](../../../verifications/lot-p2.md).

---

### Task 0: Preuves préalables (aucun code de production)

**Files :** Create : `docs/verifications/lot-p2.md`.

- [ ] **Step 1 :** F1, F2, F6 : lecture et `grep`, lignes citées.
- [ ] **Step 2 :** F3, F4, F5 : sources Forge et First Aid, sonde GameTest jetable avec le pack, retirée.
- [ ] **Step 3 :** verdicts dans `lot-p2.md`, plan corrigé si un fait tombe.

**Preuve de sortie :** six faits établis ou corrigés. **Estimation :** 2 à 3 h.

### Task 1: Établi de policier (serveur et recettes)

**Files :**
- Modify : `bench/BenchKind.java`, `bench/BenchConfig.java` (`policeMods`, vide), `bench/BenchRegistry.java`,
  `bench/JobBenchBlock.java` (forme par `switch`), `lang/*.json`,
  `data/oneforallsurvival/tags/items/table_only.json`, essai P1 `lesObjetsDuMetierRestentSurLaTable` (inversé)
- Create : `data/oneforallsurvival/tags/items/bench/police.json`, `recipes/police_bench.json` (fer, planches, lanterne,
  papier), `loot_tables/blocks/police_bench.json`, blockstate, modèles et textures provisoires
- Test : `BenchKindTest` ; GameTests `EtabliPolicierGameTests` (lot `police_etabli`)

**Interfaces :**
- Produces : `BenchKind.POLICE("police", RoleBook.POLICE_ROLE_ID, RoleGate.POLICE_ONLY_KEY, "police_bench",
  "bench/police")`, **à la fin** de l'énumération.

- [ ] **Step 1 : tests rouges.** `byId("police")` et `byBlock` ; `lesRecettesDePoliceSontALEtabli` (menottes, clé,
  matraque, sac : au catalogue `POLICE`, absentes du `RecipeManager` de la table) ; `seulUnPolicierLOuvre` (citoyen,
  ingénieur, faux joueur refusés ; équipe admise) ; `unOrdrePrendEtRend` (commande, annulation : tout rendu) ;
  `lEtabliSeFabriqueSurLaTable` ; `lesAutresEtablisInchanges` (comptes d'ingénieur et de médecin relevés avant).
- [ ] **Step 2 :** implémenter ; passe de GameTests sans puis avec le pack (le catalogue est global).
- [ ] **Step 3 :** commit « feat(police): établi de policier, les recettes de police quittent la table ».

**Estimation :** 3 à 5 h.

### Task 2: Habillage de l'établi et modèle du bloc

**Files :**
- Create : `textures/gui/police_bench_{metal,well,brass,frame,rivet,slot,button}.png`, modèles et textures finales du
  bloc, générateur dans `tools/` sur le modèle de `gen_textures_p1.py`
- Modify : `bench/client/BenchStyle.java` (`POLICE`, onglets en chemises, formulaire tamponné, fiches punaisées),
  `JobBenchBlock` (boîtes exactes), démo de l'établi (`devcontent`)
- Test : `JobBenchShapeTest` (quatre orientations, boîtes en clair) ; contraste des textes (essai des deux autres
  styles, étendu)

- [ ] **Step 1 :** essais rouges ; dessiner ; la disposition ne change pas (§4 du cahier).
- [ ] **Step 2 :** captures en client réel : bloc collé à un mur sur les quatre côtés, écran de commande et de stock,
  vide et plein, 320 x 240 et échelle 4 ; regardées, corrigées.
- [ ] **Step 3 :** commit « art(police): le bureau de poste qui sert d'établi ».

**Estimation :** 4 à 6 h.

### Task 3: Taser bricolé

**Files :**
- Create : `police/TaserItem.java`, `police/TaserRules.java`, `damage_type/police_taser.json`, répartition First Aid,
  `recipes/taser.json` (électronique et fer : part seule à l'établi d'ingénieur), son
- Modify : `PoliceRegistry`, `PoliceConfig`, `PoliceAction` (`TASE` à la fin), `lang/*.json`
- Test : `TaserRulesTest` ; GameTests `TaserGameTests` (lot `police_taser`)

**Interfaces :**
- Produces : `TaserItem.fire(ServerPlayer shooter, ItemStack stack) : Shot` (`HIT, MISS, EMPTY, COOLING,
  NOT_ALLOWED`) ; `TaserRules.canFire(int stored, int cost) : boolean` ; batterie par `ItemBattery`.

- [ ] **Step 1 : tests rouges.** `unTaserDechargeNeFaitRien` (§7) ; `unTirEtourditEtConsommeUneCharge` (7 blocs
  oui, 9 non ; 6 000 donne 6 tirs) ; `niAuTraversNiEnRafale` ; `ilNeMetPasATerre` (avec le pack : torse seul, tête et
  torse gardent 1) ; `unCitoyenNeTirePas` ; `uneCibleATerreEstEpargnee` ; `sEstRechargeAccroupiSurUneSource` ;
  `leTirEstNoteAuJournal` ; `laRecetteEstALEtabliDIngenieur`.
- [ ] **Step 2 :** implémenter : rayon serveur depuis les yeux, arrêté au premier bloc à collision ; délai par
  `getCooldowns` ; trait de particules et claquement.
- [ ] **Step 3 :** verts sans et avec le pack ; mutations vues rouges : portée sans le test de bloc ; charge non
  dépensée.
- [ ] **Step 4 :** commit « feat(police): taser bricolé à batterie ».

**Estimation :** 3 à 5 h.

### Task 4: Contraventions (serveur)

**Files :**
- Create : `police/FineBookItem.java`, `police/FineService.java`, `police/FinePayee.java`, `police/FineRules.java`,
  `recipes/fine_book.json`
- Modify : `PoliceRegistry`, `PoliceConfig`, `PoliceAction` (`FINE, FINE_PAID, FINE_SETTLED`), `PoliceCommands`
  (`/police fine list <joueur>`, `/police fine paid <n°>`), `economy/town/TreasuryLedger.Kind` (`FINE` à la fin),
  `bench/police.json`, `OneForAllSurvival` (`DebitPayees.register("fine", …)`), `lang/*.json`
- Test : `FineRulesTest` ; GameTests `ContraventionGameTests` (lot `police_amende`, trésor : à lui)

**Interfaces :**
- Consumes : `TownFines.motifs()` / `amount(id)`, `InvoiceRegistry.issuePublic("fine", …)`, `DirectDebit.present`.
- Produces : `FineService.issue(ServerPlayer officer, ServerPlayer target, String motifId, String freeLabel,
  long freeAmount) : Outcome` (`motifId` vide : motif libre ; `DONE, NOT_ALLOWED, TOO_FAR, MASKED, BAD_MOTIF,
  BAD_AMOUNT, TOO_SOON`) ; `FineService.settleByHand(ServerPlayer officer, String shortId) : boolean`.
- **Écart de la tâche 0 (F2)** : `InvoiceRegistry.settleByHand` refuse une facture publique ; passer par
  `InvoiceRegistry.cancel` (et écrire « payée à la main »), ou une méthode réservée au créancier public.

- [ ] **Step 1 : tests rouges.** `leMontantDUnMotifVientDuBareme` (`freeAmount` ignoré ; barème changé : l'ancien
  montant vaut jusqu'à minuit) ; `leMotifLibreEstBorne` (0 et 1 001 refusés, « § » nettoyé) ;
  `lAmendeEstPreleveeAussitotAuProfitDuTresor` (poches puis coffre, casier « impayée » puis « payée ») ;
  `sansArgentElleResteDueEtRepasseAMinuit` ; `uneAmendeNeSePaieQuUneFois` ; `unePayeeALaMainNEstPlusPrelevee` ;
  `lAvisEstRemisAuContrevenant` (inventaire plein : en attente) ; `unMasqueNEstPasVerbalise` ;
  `seuleLaPoliceVerbalise`.
- [ ] **Step 2 :** implémenter : motif enregistré « Contravention : <libellé> », créancier « Trésor de la ville » ;
  `FinePayee.receive` crédite le trésor (ligne `FINE`) et écrit « payée » au casier.
- [ ] **Step 3 :** verts ; mutations vues rouges : trésor non crédité ; montant du client accepté pour un motif du
  barème.
- [ ] **Step 4 :** commit « feat(police): contraventions prélevées au profit du trésor ».

**Estimation :** 5 à 7 h.

### Task 5: Porte de cellule et volume clos

**Files :**
- Create : `volume/EnclosedVolume.java` (pur), `police/cell/CellDoorBlock.java`, `police/cell/CellRules.java`,
  `recipes/cell_door.json`, blockstate, modèles, butin
- Modify : `PoliceRegistry`, `bench/police.json`, `lang/*.json`
- Test : `EnclosedVolumeTest` ; GameTests `PorteCelluleGameTests` (lot `police_porte`)

**Interfaces :**
- Produces : `EnclosedVolume.scan(BlockPos start, int max, Predicate<BlockPos> passable) :
  Optional<Set<BlockPos>>` (6 voisins ; vide si plus de `max` cases) ; `CellDoorBlock.LOCKED` (propriété) ;
  `CellRules.scan(ServerLevel, BlockPos feet, BlockPos door) : Cell` avec `record Cell(Result result,
  Set<BlockPos> inside)` et `Result { OK, OPEN, TOO_BIG, DOOR_OPEN, OTHER_OPENING, DOOR_NOT_IN_WALL }`.
- **Écart de la tâche 0 (F4)** : surcharger `neighborChanged` et `getStateForPlacement` (les deux lisent la
  redstone dans `DoorBlock`).

- [ ] **Step 1 : tests rouges.** JUnit : salle 3 x 3 x 3 close (27), trou dans le plafond (vide), 97 cases (vide),
  voisinage en diagonale non traversé. GameTests : `barreauxEtVitresFontParoi` ; `uneAutrePorteInvalide` ;
  `laPorteVerrouilleeNeSOuvrePasSansLaPolice` (main, redstone, piston, explosion) ; `lePolicierVerrouille`
  (accroupi, main vide) ; `deverrouilleeToutLeMondeLOuvre`.
- [ ] **Step 2 :** implémenter ; case traversable = forme de collision vide.
- [ ] **Step 3 :** verts ; mutation vue rouge : porte qui suit la redstone.
- [ ] **Step 4 :** commit « feat(police): porte de cellule et détection du volume clos ».

**Estimation :** 4 à 5 h.

### Task 6: Incarcération, peine, parois, évasion

**Files :**
- Create : `police/cell/Detention.java`, `police/cell/CellService.java`, `police/cell/CellProtection.java`
- Modify : `police/RestraintService.java` (`Reason.JAILED`, délai suspendu en cellule), `PoliceAction` (`JAIL,
  JAIL_END, JAIL_ESCAPE`), `PoliceCommands` (`/police release` couvre la cellule), `lang/*.json`
- Test : `DetentionTest` ; GameTests `CelluleGameTests` (lot `police_cellule`), `CelluleTempsGameTests`
  (`police_cellule_temps`)

**Interfaces :**
- Consumes : `CellRules.scan`, `Restraint`, `PoliceLog.gesture`.
- Produces : `record Detention(UUID by, String byName, long durationMillis, long servedMillis,
  ResourceKey<Level> dimension, BlockPos door, List<BlockPos> inside, long since)` (`read` / `write` sous
  `PERSISTED_NBT_TAG`) ; `CellService.jail(ServerPlayer officer, ServerPlayer target, BlockPos door,
  int minutes) : Outcome` (`DONE, NOT_ALLOWED, NOT_CUFFED, TOO_FAR, BAD_DURATION` ou le refus de `CellRules`) ;
  `release(ServerPlayer target, CellRelease why, @Nullable ServerPlayer by)` avec `CellRelease { SERVED, POLICE,
  STAFF, DEATH, ESCAPED, CELL_GONE }` ; `isJailed(Player)`.
- **Écart de la tâche 0 (F5)** : une TNT allumée à la redstone n'a pas d'auteur
  (`getIndirectSourceEntity` rend `null`) ; protéger aussi les parois d'une explosion sans auteur née dans la
  cellule.

- [ ] **Step 1 : tests rouges.** `lIncarcerationFaitTomberLesMenottesEtVerrouille` (menottes au policier ; 31 minutes
  refusées) ; `onNIncarcerePasUnJoueurLibre` ; `unDetenuNeCasseRienDeSaCellule` (parois, sol, plafond, porte ; un
  complice casse, un autre détenu d'ailleurs aussi) ; `leDetenuNeSortPasSeul` (perle, chorus, sa TNT) ;
  `unComplicePerceEtLaPeineSArrete` (5 s dehors : `ESCAPED`, policiers avertis, casier) ; `unMasqueNEstPasNomme` ;
  `laPorteSeDeverrouilleQuandLeDernierSort`. Temps : `laPeineSeFigeALaDeconnexion` (§7) ;
  `elleSurvitALaRelecture` (playerdata sur le disque) ; `aucuneSituationNeLaisseUnDetenuSansFin` (mort, porte
  détruite, rôle retiré, policier parti) ; `lesMenottesDUnDetenuNeSOuvrentPasAuDelai`.
- [ ] **Step 2 :** implémenter : compte toutes les 20 tics, écart plafonné à 60 s (comme `RestraintService.sample`) ;
  messages d'entrée (durée, porte), de fin et de libération.
- [ ] **Step 3 :** verts ; mutations vues rouges : peine qui court hors ligne ; protection appliquée à tous.
- [ ] **Step 4 :** commit « feat(police): incarcération en temps connecté, parois protégées ».

**Estimation :** 6 à 8 h.

### Task 7: Écrans du carnet et de la cellule (protocole)

**Files :**
- Create : `police/FineOpenPacket.java`, `police/FineIssuePacket.java`, `police/cell/CellOpenPacket.java`,
  `police/cell/CellActionPacket.java`, `police/client/FineScreen.java`, `police/client/CellScreen.java`,
  `police/client/PoliceLayout.java`
- Modify : `bench/BenchNetwork.java` (protocole + 1, quatre identifiants libres), relevés des bancs et de l'E2E,
  `FineBookItem`, `CellDoorBlock`, `lang/*.json`
- Test : `PolicePacketsTest`, `PoliceLayoutTest` ; GameTests `PoliceReseauGameTests` (ancien protocole refusé ;
  paquet forgé sans carnet en main ou loin de la porte : rien)

- [ ] **Step 1 : tests rouges.** Allers-retours et bornes ; à 320 x 240, aucun texte coupé (largeurs avec la table de
  la police, fr et en).
- [ ] **Step 2 :** implémenter. Carnet (clic droit sur un joueur proche) : motifs avec montant, « Autre motif »,
  confirmation. Porte (clic droit sur la porte verrouillée, un menotté dans la cellule) : détenu, 5, 10, 15, 20,
  30 minutes ; détenus présents et « Libérer ». Le serveur revalide tout à la réception.
- [ ] **Step 3 :** verts ; captures des deux écrans (échelle 4 comprise), regardées.
- [ ] **Step 4 :** commit « feat(police): écrans du carnet et de la cellule (protocole N) ».

**Estimation :** 5 à 7 h.

### Task 8: Visuels finaux des objets

**Files :** textures et modèles du taser (tenu, chargé et vide), du carnet, de la porte de cellule (barreaux de
récupération, ouverte et fermée, verrou visible), effet visuel du tir ; générateur dans `tools/`.

- [ ] **Step 1 :** dessiner (bricolage et récupération) ; chaque objet capturé en main, à l'inventaire, au sol, sur un
  cadre ; la porte sur les quatre orientations, verrouillée ou non.
- [ ] **Step 2 :** captures regardées, défauts corrigés ; commit « art(police): taser, carnet et porte de cellule ».

**Estimation :** 3 à 4 h.

### Task 9: Deux vrais clients et bout en bout avec le pack

**Files :** `src/devcontent/.../TelephoneShots.java` (mode `duo-police2`), `TelephoneBilan`, `E2ePolice.java`,
`E2ePoliceServeur.java` (relevés d'amende et de détention).

**Banc** (a = Robin, policier ; b = Maelle, citoyenne, client `en_us` ; vrais clics ; attentes par drapeau), le
scénario d'interpellation du §7 sans le sifflet (lot P5) :
1. a fabrique menottes et carnet à son établi ; b essaie de l'ouvrir : refus.
2. a tire au taser : b étourdie. a la menotte, l'escorte jusqu'à la cellule, la fouille et confisque une pile.
3. a ferme la porte et incarcère 5 minutes par l'écran ; b ne casse aucune paroi.
4. b se déconnecte puis revient : temps restant inchangé. Fin de peine (horloge avancée) : porte ouverte, avis.
5. a verbalise b (motif du barème) : b reçoit l'avis, ses pièces partent, a voit « payée » au casier.
6. Casier et journal relus : une ligne par étape.

**Bout en bout** (serveur dédié, `-PwithPack`) : étape seule + relance (détention et amende impayée relues, temps figé),
puis passage complet + relance ; taser relu sous First Aid. Étape placée avant celles qui doivent finir juste avant
l'arrêt ; références du trésor réécrites (une amende le crédite).

- [ ] **Step 1 :** écrire, compiler les trois jeux de sources.
- [ ] **Step 2 :** banc sous le verrou ; bilan, `guet.log`, images regardées.
- [ ] **Step 3 :** E2E ; passes complètes des GameTests sans et avec le pack ; résultats dans `lot-p2.md` ; commit.

**Estimation :** 6 à 9 h.

### Task 10: Revue critique, wiki, liste d'essais, vérification

**Files :** `docs/verifications/lot-p2.md`, `docs/a-tester-par-killian.md` (« Police (lot P2) »),
`wiki/data/policier.json` (établi, taser, contraventions, cellule passent de « prévu » à « en jeu »),
`wiki/data/maire.json` (barème appliqué), `wiki/data/economie.json` (amende, facture publique), `wiki/data/recettes.json`
(recettes déplacées), `wiki/tools/visuels.json`, scènes de l'atelier, `tasks/todo.md`.

- [ ] **Step 1 : revue critique.** Captures et vidéo courte du parcours, auto-critique écrite (lisibilité, gestes
  trop longs, façons de rester bloqué, manques face au cahier), corrections sans demander, captures reprises.
- [ ] **Step 2 :** wiki selon les instructions **en entier** ; chiffres relus dans `PoliceConfig` ; `check_wiki`,
  `shoot_wiki`, relecture par un autre agent en lecture seule.
- [ ] **Step 3 :** `lot-p2.md` : comptes d'essais, mutations vues rouges, banc, E2E, captures, réponses, « Non prouvé et
  limites » (au moins : peine de 30 minutes jamais vécue en entier, équilibrage du taser, évasions non imaginées, Mac,
  jar de production). **Pas d'export de jar.** Commit et push.

**Estimation :** 4 à 6 h.

## Estimation totale

45 à 65 h d'agent (tâches 0 à 10), sans l'attente du verrou ni les tours de revue.

## Dépendances

- **Police P1** : tâches 11 (deux clients, E2E) et 12 (wiki) sur `origin/main` ; ce lot étend leur étape d'E2E et leur
  chapitre. Les gestes à terre restent interdits.
- **Maire M2**, tâche 2 (`TownFines`) ; l'impôt et le barème partagent `TreasuryLedger.Kind` : relire avant d'ajouter.
- **Médecin M3** : l'établi par métier (présent) ; M3 à M6 touchent `BenchKind`, `BenchNetwork` et le protocole.

## Ce qui reste hors de ce lot

Serrures, crochetage, mandat, bande, avis de recherche (P3, avec l'onglet Mandats du bureau) ; traces de sang et
constat (P4) ; sifflet, alerte avec repère, alarmes, enregistreur (P5) ; menottes et fouille sur un joueur à terre
(écartées par Killian le 09/12).
