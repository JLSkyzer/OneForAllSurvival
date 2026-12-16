# Lot M2 (à terre par un joueur) : vérification

Plan : [lot M2](../superpowers/plans/archive/2026-12-09-lot-medecin-2.md). Ce document se complète à chaque tâche.

## Tâche 0 : preuves préalables (09/12/2026)

Sources : `javap -c -p` des jars du cache Gradle (Forge `1.20.1-47.4.28_mapped_official_1.20.1`, Hospitals
`h2fZRbSr`), le code du dépôt à `0f5ab78`, et une sonde GameTest jetable (`SondeM2GameTests`, avec le pack, retirée
avant le commit), lancée deux fois (la seconde pour la relance du serveur, fait F4).

### E1 à E8 relus (offsets relus un par un)

| # | Verdict | Relecture |
|---|---|---|
| E1 | **Établi** | `StethoscopeItem extends Item` : constructeur et `appendHoverText` seuls (`javap -p`), aucun `use` ni `interactLivingEntity`. |
| E2 | **Établi** | `HospitalBedBlock extends Block` : `FACING`, `propagatesSkylightDown`, `getLightBlock`, `getVisualShape`, `createBlockStateDefinition`, `getStateForPlacement`, `rotate`, `mirror` ; ni `use`, ni sommeil, ni siège. |
| E3 | **Établi** | `unzip -l` du jar Hospitals : aucune entrée contenant `defib` (0). |
| E4 | **Établi** | `Player.forcedPose` (champ privé), `updatePlayerPose()`, `setForcedPose(Pose)`, `getForcedPose()` (`javap -p`, Forge mappé 47.4.28). |
| E5 | **Établi, avec une précision** | `MobEffectEvent$Remove` porte `@Cancelable` ; `LivingEntity.removeAllEffects` : événement posté pour chaque effet en 48 à 60, `ifeq 71` (non annulé → `onEffectRemoved` en 73, `Iterator.remove` en 76), annulé → saut en 82 (offsets 51 à 68 du plan : 48 à 68 réels). **Précision** : `removeEffect(MobEffect)` poste le même événement (constructeur à `MobEffect`, `ifeq` en 17) : la garde annulera aussi **notre propre** retrait ; le code du lot doit ouvrir une porte (drapeau) pour ses retraits à lui. |
| E6 | **Établi** | `LivingChangeTargetEvent` `@Cancelable` ; `Mob.setTarget` : `ForgeHooks.onLivingChangeTarget` (5), `isCanceled` (10), `putfield target` seulement s'il n'est pas annulé (13 à 21). |
| E7 | **Établi** | `ServerPlayer.restoreFrom` : `getPersistentData` (297), `contains("PlayerPersisted")` (305), `ifeq 329` ; sinon `put("PlayerPersisted", …)` (311 à 325), **sans condition sur `keepEverything`** (lue plus loin, 331 à 340, pour l'événement `Clone` seulement). |
| E8 | **Établi** | `TreatmentService.onLivingAttack` : `event.isCanceled()` → rien (ligne 364) ; `FirstAidLivingDamageEvent` annulé recharge le modèle d'avant (E1 du M1, `lot-m1.md`). |

### F8 : tout ce qui compte sur la mort d'un joueur (relevé par `grep`)

Le relevé porte sur `src/devcontent` et `src/test` (aucun appel dans `src/test`). Le tag `always_lethal`
(`data/oneforallsurvival/tags/damage_type/always_lethal.json`) contient `minecraft:out_of_world` et
`minecraft:generic_kill`.

| Où | Appel | Verdict |
|---|---|---|
| `BlesseGameTests.uneFlecheDUnJoueurTue` (l. 387) | flèche d'un `JoueurDeTest` : « tue » | **à réécrire en tâche 1** : devient « met à terre, ne tue pas » |
| `BlesseGameTests.leVideTue`, `killTue` | `fellOutOfWorld`, `kill()`, `genericKill` x 1 000 | **reste mortel** (types du tag) |
| `BlesseGameTests.unDeployeurNeTuePas` (l. 320) | `playerAttack(FakePlayer)` | reste « monde » (blessé) : `FakePlayer` |
| `AppelGameTests` 492, `CagouleGameTests` 342, `FaceTimeGameTests` 298, `LampeGameTests` 445, `TelephoneGameTests` 1074 | `joueur().kill()` | reste mortel (`generic_kill`) |
| `CommerceSocleGameTests` 460, `EchangeGameTests` 600, `RegistreGameTests` 305 | `die(genericKill())`, `die(generic())` | reste mortel : `die` direct, sans passer par `hurt` |
| `AppelGameTests` 1021, `AppliAntenneGameTests` 323, `BenchOrdersGameTests` 611 | `setHealth(0f)` | reste mortel : aucun événement de dégât |
| `ConfidentialiteTelephoneGameTests` 402, 424 | `playerAttack(k).getLocalizedDeathMessage(v)` | texte seul, aucun dégât : sans objet |
| `SoinsGameTests` 284 | `fellOutOfWorld` | reste mortel |
| `E2eSoinsServeur` 125, `SoinShots` 386 | `fall()` x 1 000 | monde : blessé, inchangé |
| `TelephoneShots` 9099 | `rcon("kill " + moi)` | reste mortel (`generic_kill`) |
| autres `E2e*` / `Film*` / `ScenesEconomie` | `kill @e[type=!player…]`, `mc.gameMode.attack` sur des mobs | sans objet (jamais un joueur) |
| `ButinGameTests`, `QuestProgressGameTests`, `OrigineMobGameTests` | `playerAttack(joueur)` ou `kill()` sur des **mobs** | sans objet |

Conclusion F8 : **un seul essai à réécrire** (`uneFlecheDUnJoueurTue`), aucune étape E2E ni automate ne compte sur la
mort d'un joueur tué par un autre.

### F1 à F10 : verdicts

Sonde `SondeM2GameTests` (copie hors dépôt : scratchpad de la session, retirée du dépôt), serveur de GameTest avec le pack
(`runGameTestServer -PwithPack`, `build/lancements-minecraft/09-095047` : 1 553 essais, tous réussis, sonde comprise).
Le premier passage (`09-085033`) est tombé sur une erreur de la sonde elle-même (`Brain.getMemory` sur une mémoire non
enregistrée d'un zombie) : corrigée, rejouée. La sonde pose elle-même, à `LOWEST`, la garde que la tâche 1 écrira
(partie critique relevée dans `getAfterDamage()` sans annuler) et, pour F2, l'annulation de `FirstAidLivingDamageEvent`.
Chaque cas a son **témoin** (sans garde : le joueur meurt) puis le cas gardé (vivant).

| # | Verdict | Preuve |
|---|---|---|
| F1 | **Établi**, avec la limite prévue | Témoin sans garde : mort pour un coup `playerAttack` de 1 000, pour 1 coup réel `Player.attack` (épée de fer, parties à 1), pour 6 flèches d'un joueur (propriétaire = tireur), pour une TNT de joueur (`explosion.player`, direct = `tnt`, auteur = l'allumeur : mort). Avec garde : vivant, tête 1,0 et torse 1,0, somme 2,0 (`criticalLimbFloor`), aussi après 5 coups de plus dans le même tic, 12 coups réels d'épée, 6 flèches, une TNT, et sur un joueur déjà au plancher du monde (6,8 puis 6 coups : tête et torse à 1). Un coup de `Float.MAX_VALUE` d'un joueur **tue malgré la garde** (limite de First Aid, notée). Le dégât vanilla suit au tic suivant (vie 1,18 après deux `doTick`). |
| F2 | **Établi** | `FirstAidLivingDamageEvent` annulé sur un joueur marqué : quatre coups (joueur x 7, joueur x 1 000, chute x 20, `mob` d'un joueur x 9), parties 34,0 avant et après, vie vanilla 20,0 avant et après, vivant. `hurt` rend vrai et `invulnerableTime` passe à 20 (les cinq images d'invulnérabilité courent malgré l'annulation). Ordre des événements relevé : `LivingAttackEvent` (non annulé), `LivingHurtEvent`, `LivingDamageEvent` (First Aid le rejoue partie par partie : plusieurs lignes aux montants décroissants), `FirstAidLivingDamageEvent`. Donc `LivingAttackEvent` est déjà passé : un soin en cours s'interrompt (E8). |
| F3 | **À prouver (tâche 3)** | Premier client. |
| F4 | **Établi** | Effet `LUCK` de 6 000 tics : 5 960 après 40 `doTick` en ligne ; départ, 100 tics de monde sans le joueur, retour : 5 960 (gelé hors ligne) et paquet `ClientboundUpdateMobEffectPacket` de connexion à 5 960 ; 20 `doTick` de plus : 5 940. **Relance du serveur** : le `.dat` du joueur sauvé par le lancement 1 a été replacé dans le monde du lancement 2 (autre JVM) : relu 5 960, paquet 5 960, puis 5 940. Limite : relance d'un serveur d'essai, non d'un serveur dédié ; l'E2E de la tâche 8 la rejoue. |
| F5 | **Établi sauf l'araignée** | Témoin sans garde (cible gardée jusqu'au bout, coups reçus) : zombie 9 coups, squelette 3, creeper (explose), piglin brute 9, piglin irrité (`ANGRY_AT`) 3, loup irrité 8. Garde par `LivingChangeTargetEvent` annulé (cibles remises à zéro à la marque) : **aucun ne reprend la cible ni ne touche** (zombie 18 tentatives annulées, loup 80, piglin brute et piglin irrité 159 chacun, creeper 15, squelette 14) : l'événement est bien posté pour les piglins à cerveau (leur `StartAttacking` passe par `setTarget`). Garde de repli par `LivingAttackEvent` annulé : tous les coups annulés (zombie 7, squelette 3, brute 7, loup 8, creeper 1), parties inchangées. **Araignée non observée** : son témoin n'attaque pas (`SpiderTargetGoal.canUse` rend faux si la luminosité dépasse 0,5 : `javap` lu) ; elle étend `NearestAttackableTargetGoal` comme le zombie, même chemin `setTarget` (lu, non joué). |
| F6 | **Établi** | Mort par le vide (`fellOutOfWorld`) d'un joueur porteur d'une clé dans `PlayerPersisted`, puis `PlayerList.respawn(keepAll=false)` : la clé (42) est dans le nouveau joueur. L'état à terre doit donc s'effacer sur `LivingDeathEvent`. |
| F7 | **Établi** | Un `JoueurDeTest` est un `ServerPlayer` hors `FakePlayer`, `isWorldDamage(playerAttack)` est faux, son coup porte une fois `pvp` levé (protection d'entrée retirée). **À noter** : le coup d'une TNT de joueur ne porte que si `pvp` est levé pendant l'explosion (propriétaire joueur) ; le TNT « sans dégât » de la tâche 0 du M1 s'explique peut-être ainsi (hypothèse, non rejouée). |
| F8 | **Établi** | Un seul essai à réécrire (voir ci-dessus). |
| F9 | **À prouver (tâche 3)** | Premier client. |
| F10 | **À prouver (tâche 4)** | Premier client. |

### Précisions pour les tâches suivantes

- E5 : la garde de `MobEffectEvent.Remove` annule aussi `removeEffect` du lot lui-même ; prévoir un drapeau « retrait légitime ».
- Tâche 1 : un essai de mort par flèche/TNT/épée doit lever `pvp` le temps du coup ; la TNT demande un lot à elle (explosion dans la boîte voisine).
- Le piglin irrité garde `ANGRY_AT` (colère) : l'effacer à la mise à terre est du ressort du lot (la garde par événement suffit à l'empêcher de frapper).

## Tâche 1 : à terre par un joueur, côté serveur (09/12/2026)

Code : `medical/DamageOrigin` (origine d'un dégât, seule lecture de l'auteur), `DownedRules` (pur), `DownedState`
(`PERSISTED_NBT_TAG`, clé `oneforallsurvival_downed`), `DownedService`, `DownedEffect`, `MedicalEffects` (garde de
`MobEffectEvent.Remove` avec drapeau de retrait légitime, E5), réglages `downedSeconds` 300, `downedSpeed` -0,50,
`defibBonusHearts` 1 (lu à la tâche 6). `WoundEvents.isWorldDamage` est remplacé par `DamageOrigin.classify`.

| Preuve | Résultat |
|---|---|
| JUnit `DownedRulesTest` (13), `DamageOriginTest` (10) | verts (`gradlew test`) |
| GameTests sans pack (`runGameTestServer`, `09-101143`) | tous réussis |
| GameTests avec pack (`runGameTestServer -PwithPack`, `09-101625`) | « All 1542 required tests passed » |
| Mutation `PLAYER` traité comme `WORLD` (`09-102035`) | 19 essais rouges (tous les essais d'état à terre) |
| Mutations temps compté hors connexion, état non effacé à la mort, `Remove` laissé passer (`09-102448`) | 4 rouges : `partirLongtempsNeFaitPasPasserLeTemps` (40 → 1), `leVideTueUnJoueurATerre` et `uneMortParLeVideEffaceLEtat`, `lesPilulesNEnlevantRien` |

Essais : `ATerreGameTests` (lot `medecin_aterre`, 8 ; TNT seule dans `medecin_aterre_tnt`), `ATerreGestesGameTests`
(`medecin_aterre_gestes`, 8), `GardeFouGameTests` (`medecin_aterre_temps`, 5, `downedSeconds` 3). `BlesseGameTests.uneFlecheDUnJoueurTue`
est réécrit en `uneFlecheDUnJoueurMetATerre`.

Constats : un coup d'épée réel (`Player.attack`) demande que l'agresseur soit « chargé » (`doTick` x 25 : le serveur d'essai ne
tique pas ses joueurs) ; la vie vanilla d'un joueur à terre (1,18) n'est recalculée par First Aid qu'au tic suivant ;
la partie critique relevée vaut `min(criticalLimbFloor, avant)` (un demi-point si elle en avait un demi) ; la TNT réelle
(propriétaire joueur, mèche d'un tic) met bien à terre pvp levé.

Limites et écarts : un coup de `Float.MAX_VALUE` d'un joueur tue (First Aid, F1) ; le saut à terre ne se coupe pas côté
serveur (mouvement piloté par le client : tâche 3) ; l'icône `downed.png` est dessinée et regardée agrandie, mais pas
encore vue dans l'inventaire (premier client, tâche 3) ; `DamageOriginTest` teste une table de décision sur des faits
déjà lus (auteur, mode de livraison), la lecture des vraies entités étant dans les GameTests ; pas de commande
`/medical revive` (tâche 5).

## Tâche 2 : achever, et la trace (09/12/2026)

Code : `medical/AssaultTraces` (`SavedData` plafonné, `assaultTraceMax` 500), `medical/MedicalCommands` (`/medical traces
[joueur]` et `/medical revive <joueur>`, niveau 2), `DownedService` (mise à terre : ligne `DOWNED` ; coup d'un vrai joueur
sur un joueur à terre : dégât annulé dans `FirstAidLivingDamageEvent`, ligne `FINISHED` ou compte incrémenté), clés de langue
fr et en. `LivingAttackEvent` n'est pas annulé : le soin en cours s'interrompt (E8).

| Preuve | Résultat |
|---|---|
| JUnit `AssaultTracesTest` (8 : plafond, ordre, une ligne par agresseur et par mise à terre, relecture NBT, ligne illisible, `toString` masqué) | verts |
| GameTests sans pack (`09-104119`) | « All 1550 required tests passed » |
| GameTests avec pack (`09-104616`) | « All 1550 required tests passed » |
| Mutation JUnit : `finish` n'agrège plus | 3 rouges sur 8 |
| Mutation A : trace à chaque coup + temps remis à neuf (`09-110256`) | 2 rouges : `frapperEnBoucleNeFaitQuUneLigne` (11 lignes), `acheverNeRallongePas` (5990 → 6000) |
| Mutation B : coup d'un joueur annulé dans `LivingAttackEvent` (`09-111853`) | 6 rouges, tous sur « le coup doit porter » (le coup n'arrive plus au dégât) ; `acheverInterromptLeSoinEnCours` rouge aussi, mais pour cette raison et non pour le soin non interrompu |

Essais : `AcheverGameTests` (lot `medecin_achever`, 8) : `acheverNeTuePas`, `acheverNeRallongePas`, `uneMiseATerreLaisseUneTrace`,
`acheverLaisseUneTrace`, `frapperEnBoucleNeFaitQuUneLigne`, `acheverInterromptLeSoinEnCours`, `seulLEquipeLitLesTraces`,
`lEquipeReleveParCommande`. Premier passage : un échec de l'essai (`medical traces <nom>` : un nom de joueur d'essai n'est pas
dans le cache de profils) ; corrigé en passant par le sélecteur `@a[name=…]`.

Écarts avec le plan : `Trace` porte `ResourceLocation dimension` + `BlockPos pos` au lieu de `GlobalPos` (`ResourceKey` exige
l'amorçage du jeu, impossible en JUnit) et un champ `episode` (instant de la mise à terre, clé de l'unicité par agresseur et
par mise à terre) ; `record`/`finish` ont une variante à plafond explicite pour le JUnit ; les essais ont été écrits après le
code (pas de rouge sur le code absent), la preuve de pertinence passe par les mutations ci-dessus.
Limite : la mutation B ne prouve pas seule que le soin est interrompu par un coup ; l'interruption elle-même est vérifiée
par `acheverInterromptLeSoinEnCours` au vert (soin en cours avant le coup, arrêté après, rien consommé ni soigné).

## Tâche 3 : à terre, côté client (09/12/2026)

Code : `medical/client/DownedClient` (pose couchée forcée d'après l'effet, saut et accroupi coupés par
`MovementInputUpdateEvent`, clics refusés par `InputEvent.InteractionKeyMappingTriggered` sauf le téléphone en main,
coup maintenu sur un bloc refusé), `DownedOverlay` (voile rouge sur les bords, bandeau « À terre / Relevé seul dans m:ss /
Un médecin peut vous relever plus tôt. », croix rouge), `DownedOverlayLayout` (pur), `WoundedClient` (sprint coupé aussi à
terre), clés `overlay.oneforallsurvival.downed.*` fr et en. Mode d'essai `-PsoinShotsATerre` de `SoinShots` (devcontent).
Aucun mixin de plus : la pose forcée posée côté client suffit (F3).

| Preuve | Résultat |
|---|---|
| JUnit `DownedOverlayLayoutTest` (4) ; suite `gradlew test` | verts ; 2 255 essais, 0 échec |
| Mutation JUnit : temps arrondi vers le bas | rouge (`leTempsVaDeCinqMinutesAZero`) |
| GameTests sans pack (`09-114029`) / avec pack (`09-114221`) | « All 1550 required tests passed » les deux |
| Client réel `runClient -PsansPack -PsoinShots=frames-aterre -PsoinShotsATerre` (3e passage, `run/frames-aterre/`) | « TOUT PASSE, 14 image(s) », 0 échec, aux deux tailles (1280x720, GUI 320x240) |
| Mutation client : clics et saut laissés passer (`frames-aterre-mut`) | 4 échecs : saut de 1,25 bloc à terre, main qui balance à terre (x 2 tailles) |

Faits relevés au client (F3, F9) :
- **F3 établi** : pose forcée `SWIMMING` posée des deux côtés : couché (hauteur 0,6), vu de derrière rampant ; saut maintenu 1,2 s :
  0,000 bloc (témoin debout : 1,25) ; accroupi maintenu : non (témoin : oui) ; avancer + sprint 2 s : 0,69 bloc, sans sprint.
  Relevé dans un couloir d'un bloc de haut (par `revive` STAFF) : effet et pose forcée partis, pose reste couchée (le jeu ne
  redresse pas sous un plafond), hauteur 0,6, aucun dégât, il sort du couloir en rampant (z 8,9 en 13 s) puis se tient debout
  (1,8) dehors.
- **F9 : un défaut trouvé et corrigé** : un coffre ouvert est bien fermé à la chute, mais l'écran d'inventaire du client
  (sans menu serveur) restait ouvert (échec vu au 1er passage). `DownedService.knockDown` appelle maintenant
  `closeContainer()` toujours (paquet de fermeture du menu 0) ; vu au vert au 2e passage. Effet de bord : tout écran ouvert à
  la chute (le téléphone aussi) se ferme ; il se rouvre ensuite par le clic droit.
- Gestes : clic gauche à terre : la main ne balance pas (témoin : elle balance) ; téléphone en main, clic droit : la main
  balance (permis, Q4).
- Images regardées : à terre dehors, vu de derrière (couché), temps 9 s, inventaire (icône « À terre » 04:45 lisible),
  sous plafond, relevé ; bandeau lisible à 320x240. Le bandeau est un peu recouvert par les lignes de chat récentes (10 s).
- Icône de l'effet vue dans l'inventaire (reporté de la tâche 1) : lisible aux deux tailles.

Écarts et limites : la barre d'objets reste visible à terre (Q4 : le téléphone s'y choisit), contrairement au plan
d'origine ; la convalescence n'existe pas encore (sprint coupé « aussi en convalescence » à la tâche 5) ; le clic droit sur
la pomme n'a pu servir de témoin (la pomme n'est pas mangée rassasié, puis ne balance pas la main) : le refus du clic droit
passe par la même annulation que le clic gauche, prouvée par la mutation ; la capture « au relevage » est sombre (cécité de
First Aid après le coup d'essai, sans lien avec l'écran).

## Tâche 4 : alerte et repère des médecins (09/12/2026)

Code : `medical/DoctorAlerts` (ligne rouge « ⚠ nom est à terre à N blocs (direction). » à chaque médecin connecté, médecin qui se
connecte prévenu des blessés déjà à terre, liste par médecin envoyée au tic serveur : tout de suite sur drapeau, sinon chaque
seconde, seulement si elle change), `DownedMarkersPacket` (id 49, protocole 19), `MarkerRules` (distance arrondie, 8 secteurs
de 45°), côté client `DownedMarkersClient` (colonne rouge de 96 blocs, cachée par les blocs, derrière le monde translucide),
`DownedMarkersOverlay` (icône croix, flèche au bord, nom, distance et temps), `MarkerProjection` (pur). Seuls les médecins
(rôle, pas l'équipe) reçoivent ligne et paquet ; sous cagoule le nom est « Inconnu masqué », sauf pour un médecin de l'équipe.
Les autres joueurs ne reçoivent aucun paquet. Un médecin qui perd son rôle ne reçoit plus rien ; son client efface la liste après
3 s sans envoi (`STALE_TICKS`). Mode d'essai `-PsoinShotsRepere` de `SoinShots` (devcontent).

| Preuve | Résultat |
|---|---|
| JUnit `MarkerRulesTest` 8, `MarkerProjectionTest` 8, `DownedMarkersPacketTest` 9 ; suite `gradlew test` | verts ; 2 280 essais, 0 échec |
| GameTests `AlerteGameTests` (13 : prévenus, citoyen, équipe sans rôle, suivi, relevage, connexion, perte de rôle, cagoule, déconnexion, relevage équipe, mort, changement de monde, médecin à terre) | 1er passage : 10 rouges (essais trop stricts : les essais d'un lot tournent ensemble et se parlent) ; corrigés ; puis verts |
| GameTests sans pack (`09-120634`) / avec pack (`09-121329`) | « All 1563 required tests passed » les deux |
| Mutation : tout joueur compte comme médecin (`09-120846`) | 4 rouges : l'agresseur lit l'alerte, le citoyen reçoit un paquet, l'équipe sans rôle reçoit un repère, l'ancien médecin en reçoit encore |
| Mutation : le blessé relevé reste dans la liste (`09-121110`) | 2 rouges : `leRepereDisparaitAuRelevage`, `...ParLeStaff` |
| Client réel `runClient -PsansPack -PsoinShots=frames-repere -PsoinShotsRepere` (`09-122051`, `run/frames-repere/`) | « TOUT PASSE, 15 image(s) », 0 échec, 1280x720 et GUI 320x240 |

Faits relevés au client (F10) :
- Dans le champ à 6 blocs : colonne rouge, icône sur le blessé, nom et « 6 m · 5:00 », ligne d'alerte au chat (le « ⚠ » s'affiche).
  À droite : icône au bord droit avec flèche (13 m, 4:58) ; derrière : bord bas ; à 110 blocs : colonne fine visible de loin.
  Derrière un mur plein : la colonne ne se voit pas, l'icône reste ; mur retiré : la colonne revient.
- Relevé par l'équipe : liste vide 0,45 s après (témoin avant : un repère) ; déconnexion du blessé : vide 0,45 s après ;
  le blessé revient connecté, toujours à terre : le repère revient.
- 20 repères : 1 023 images/s sans, 320 avec (moyenne de trois passes, fenêtre 1280x720, synchro coupée, `-PsansPack`),
  soit +2,15 ms par image, mesuré ; l'image à 20 repères est lisible (les bords s'empilent à l'écran au-delà de quelques repères).

Défauts trouvés et corrigés : (1) au démarrage le client levait « Overlay already registered » : deux classes `ModBus` du même
paquet entrent en collision dans le gestionnaire ASM de Forge ; renommée `MarkersModBus` (leçon notée) ; (2) la colonne était rose :
le mélange additif de `lightning()` saturait vers le blanc ; remplacée par `debugQuads()` (mélange normal), rouge vu.
Écarts : le changement de rôle est détecté côté client par péremption (3 s) ; le repère au changement de monde est couvert par
`leRepereDisparaitAuChangementDeMonde` au vert. Limites : le dossier `docs/verifications/lot-m1.md` cite encore `accepte18`
(historique laissé) ; la mutation « oubli du déclencheur au relevage » n'est pas visible aux GameTests (drapeau global levé par les
essais voisins), elle l'est au client réel (repère parti à 0,45 s).

## Tâche 5 : relevage par le médecin, garde-fou, convalescence (09/12/2026)

Code : `TreatmentService.startRevive` (geste de la réponse Q1, qui prime sur le texte du plan : accroupi, les deux mains vides,
clic droit sur un joueur à terre ; `doctorReviveSeconds` 10 s, mêmes interruptions qu'un soin : bouger de plus de 0,5 bloc, coup,
distance, vue, rôle perdu, patient plus à terre ; à la fin `DownedService.revive(…, DOCTOR)`), branché dans
`CareGate.onEntityInteract` (un citoyen reçoit « seul un médecin », un faux joueur rien ; le second paquet d'un même clic est
reconnu). Un soin médical ou un premier secours sur un joueur à terre soigne la partie sans relever (inchangé, maintenant
gardé par des essais). `ConvalescenceRules.durationAfter` (le plus grand, jamais la somme), `ConvalescentEffect`
(`convalescentSpeed` -0,10, minage -0,15 dans `WoundEvents.onBreakSpeed`, sprint coupé par `WoundedClient`), donnée par
`DownedService.revive` à **tout** relevage (médecin, garde-fou, `/medical revive`, et le défibrillateur de la tâche 6) ; gardée
par `MedicalEffects` (lait, `removeAllEffects`, `/effect clear`). Réglages : `doctorReviveSeconds`, `convalescenceSeconds`,
`convalescentSpeed`, `convalescentMining`. Icône `convalescent.png` (béquille de bois, coussin de toile ; générateur
`tools/gen_texture_convalescent.py`). Mode d'essai `-PsoinShotsConvalescence` de `SoinShots`. Pas de bonus de lit d'hôpital (Q5, M6).

| Preuve | Résultat |
|---|---|
| JUnit `ConvalescenceRulesTest` (6) ; suite `gradlew test` | verts ; 2 286 essais, 0 échec |
| GameTests `ReleveGameTests` (8, lot `medecin_releve`) et `ConvalescenceGameTests` (6, lot `medecin_convalescence`) | 1er passage : 1 rouge (`ellePrendFinToutSeule` : les joueurs d'essai n'ont pas de `doTick`, l'effet n'expirait pas ; essai réécrit avec `doTick` joué à la main) |
| GameTests sans pack (`09-123432`) / avec pack (`09-123638`) | « All 1577 required tests passed » les deux |
| Mutations (`09-124035` env.) : premier secours qui relève ; durée de relevage ignorée (20 tics) ; convalescence additionnée | 4 rouges : `laConvalescenceNeSeCumulePas` (12000), `leRelevageDureDixSecondes`, `unSoinMedicalNeRelevePas`, `unPremierSecoursNeRelevePas` ; code remis, essais reverts verts |
| Client réel `runClient -PsansPack -PsoinShots=frames-convalescence -PsoinShotsConvalescence` (`09-124232`) | « 0 échec, 2 image(s) » : témoin debout 10,89 blocs en 2 s, sprint vrai ; relevé par l'équipe : convalescent connu du client, 5,41 blocs, sprint faux |

Images regardées (`run/frames-convalescence/`, 1280x720 et GUI 320x240) : l'inventaire montre « Convalescence 04:54 » avec la
béquille, lisible aux deux tailles. Les autres effets visibles (Blessé, Faiblesse, Lenteur III…) viennent de First Aid après le
coup d'essai.

Écarts : le plan écrivait « Open indique relevage » et un relevage par soin médical ; remplacés par la réponse Q1 (geste main
vide, aucun paquet d'écran : barre d'action seulement). « Main vide » = les deux mains vides. Le relevage n'envoie pas de
`CarePackets.Progress`. Limites : le garde-fou et le défibrillateur passent par le même `revive` (garde-fou prouvé ici,
défibrillateur en tâche 6) ; la convalescence se décompte connectée (F4, prouvé à la tâche 1 pour l'effet « À terre »).

## Tâche 6 : défibrillateur (09/12/2026)

Code : `DefibrillatorItem` (batterie `ItemBattery`, 3 000 FE, barre rouge, infobulle ; recharge accroupi sur une source comme le
poste à souder, `onItemUseFirst`), `DefibrillatorRules.canShock` (règle pure : patient à terre d'abord, puis charge, puis
délai), `TreatmentService.startDefibrillation` (même suivi qu'un soin : bouger de plus de 0,5 bloc, coup, distance, vue, rôle
perdu, pile changée, patient plus à terre ; le même clic en deux paquets est reconnu), branché dans `CareGate.onEntityInteract`
(médecin ou équipe, ni à terre ni faux joueur ; les autres tombent sur la porte des soins médicaux : « seul un médecin »,
puisque l'objet est dans le tag `medical_care`). Geste de `defibUseTicks` (20 tics) ; **à la fin seulement**, règles relues :
charge dépensée (`defibCost` 1 000 FE, rien en créatif), délai `defibCooldownSeconds` (10 s) par `ItemCooldowns`, puis
`DownedService.revive(…, DEFIBRILLATOR)` : plancher + `defibBonusHearts` (1 cœur). Un refus (vide, délai, patient debout) ne
dépense rien et ne lance aucun délai. Réglages : `defibCapacity`, `defibCost`, `defibUseTicks`, `defibCooldownSeconds`.
Recette sans forme à condition `create` (cellule de batterie, 2 plaques de cuivre, fil, redstone, laine), donc à l'établi
d'ingénieur. Texture `item/defibrillator.png` (boîtier récupéré rafistolé de ruban, écran à trace verte, voyant rouge, deux
palettes de cuivre sur câbles torsadés ; générateur `tools/gen_texture_defibrillator.py`). Mode d'essai `-PsoinShotsDefib`
de `SoinShots`.

**Convalescence du défibrillateur (à confirmer, demandé par le brief) :** confirmée telle que le plan la donne : le relevage
au défibrillateur passe par `DownedService.revive` comme tout autre et laisse la convalescence **pleine** (300 s, non
cumulée), au même titre que le médecin à mains nues et le garde-fou. Ce qui le distingue : 1 s au lieu de 10 s, un cœur de
plus, une charge et un délai. Prouvé (`leDefibrillateurReleveAvecPlusDeVie` : convalescence entre 5 900 et 6 000 tics).

| Preuve | Résultat |
|---|---|
| JUnit `DefibrillatorRulesTest` (5) ; `gradlew test` complet | verts ; 2 291 essais, 0 échec |
| GameTests `DefibrillateurGameTests` (8, lot `medecin_defibrillateur`) | 1er passage sans pack (`09-125033`) : 1 rouge, `seRechargeCommeLePosteASouder` : la scène referme l'espace (`fermer`) et avait effacé la source posée avant elle ; corrigé (scène d'abord) |
| GameTests sans pack (`09-125307`) / avec pack (`09-125509`) | « All 1586 required tests passed » les deux |
| `BenchCatalogGameTests.avecLePack_leDefibrillateurEstALEtabliPasALaTable` | avec pack : recette au catalogue, absente du `RecipeManager`, **48 grilles** (chaque plaque de cuivre du pack x chaque laine, trois dispositions) ne rencontrent aucune recette de table ; sans pack : écarté (la recette exige `create`) |
| Mutations regroupées (`09-125838`) : charge dépensée sur un refus ; délai ignoré ; charge jamais dépensée au choc ; relevage sans bonus (`DOCTOR`) | 4 rouges : `surUnJoueurDeboutRienNeSeDepense` (2000), `unDelaiSuitLeChoc`, `unChocCouteUneCharge` (3000 au lieu de 2000), `leDefibrillateurReleveAvecPlusDeVie` (somme 6,8 au lieu de 10,2) ; code remis (copie comparée, 0 « MUTATION ») ; passage vert complet ensuite |
| Client réel `runClient -PsansPack -PsoinShots=frames-defib -PsoinShotsDefib` (`09-130143`, `run/frames-defib/`) | « TOUT PASSE, 6 image(s) », 1280x720 et GUI 320x240 |

Vie au relevage mesurée : somme des huit parties 10,2 (plancher 6,8 + 3,4 pour un cœur), contre 6,8 pour le médecin à mains nues.

Images regardées : en main (palettes et boîtier lisibles, le nom « Défibrillateur » s'affiche sur la barre d'action), au sol
(lisible aux deux tailles, ombre propre), infobulle d'inventaire (« Batterie : 2000 / 3000 FE », usage). La barre de charge
rouge n'a pas été vue sur une image (l'infobulle la recouvre) et aucun essai ne la garde : elle vient de `ItemBattery.barWidth`, déjà utilisée par le poste à souder et le détecteur.

Écarts : le texte du plan donne « 6,8 + 3,4 points de partie » (confirmé) ; `Refusal` est évalué dans l'ordre patient, charge,
délai (l'ordre de déclaration de l'énumération du plan est conservé, la précédence est dans `canShock`) ; le geste ne
demande pas d'être accroupi (le relevage à mains nues, lui, le demande) ; la recette n'est pas gardée par un GameTest sans
le pack (elle n'existe qu'avec `create`, comme le poste à souder). Limites : `ItemCooldowns` des joueurs d'essai n'avance pas
seul (pas de `doTick`) : le délai se rejoue à la main par `tick()` ; l'animation du bras du client lors du clic sur un joueur
n'est pas retouchée (comme pour le relevage à mains nues).

## Tâche 7 : le stéthoscope donne un diagnostic

Un stéthoscope (tag `oneforallsurvival:stethoscopes`, l'objet de Hospitals y est inscrit) utilisé sur un joueur à moins de 3
blocs, en vue directe (ou sur soi), donne un diagnostic. Le médecin (`RoleGate.canDoDoctorWork`) reçoit `DiagnosisPacket`
(id 50, mêmes bornes que le paquet de soin) : fiche en lecture seule sur `CareScreenLayout` (huit parties en cœurs x/y,
état blessé / à terre avec le temps restant, convalescence, effets non issus du mod, 24 au plus). Un citoyen n'a que la
barre d'action : « respire » ou « respire faiblement, à terre, a besoin d'un médecin » (Q6). Le client annule l'interaction
d'entité (CONSUME) pour éviter le second paquet d'usage ; le serveur écarte en plus un doublon sous 6 tics. Le
stéthoscope de Hospitals sortait de `medical_care` (sinon il était refusé aux citoyens) : retiré du tag et de
`medical_items/hospitals.json`.

| Preuve | Résultat |
|---|---|
| JUnit `DiagnosisTest`, `DiagnosisPacketTest`, `DiagnosisLayoutTest` (17) ; `gradlew test` complet | rouge d'abord (`secondsOf(Integer.MAX_VALUE)` débordait, corrigé) puis verts ; 2 308 essais, 0 échec |
| GameTests `StethoscopeGameTests` (7, lot `medecin_stethoscope`) | 1er passage (`09-131653`) : 1 rouge, `unCitoyenNeLitQueRespire` (le nom est un `Component`, comparé en `String`) ; corrigé |
| GameTests sans pack (`09-132016`) | « All 1594 required tests passed » |
| GameTests avec pack (`m2t7-pack`, `unVraiStethoscope` avec Hospitals 4.0.0) | « All 1594 required tests passed » |
| Mutations regroupées (`09-142614`) : fiche complète envoyée au citoyen ; stéthoscope remis dans `medical_care` | 3 rouges : `unCitoyenNeLitQueRespire`, `sursoimeme`, `unCitoyenNEstPlusRefuse` (« pris ») ; code remis (copies comparées, 0 « MUTATION ») |
| Client réel `runClient -PsansPack -PsoinShots=frames-diagnostic -PsoinShotsDiagnostic` (`09-142944`, `run/frames-diagnostic/`) | « TOUT PASSE, 8 image(s) », 1280x720 et GUI 320x240 |

Images regardées : blessé (état ambre, cœurs partiels, effets sur une ligne), à terre (état rouge « se relève seul dans
4:59 »), convalescent (« Convalescence : 5:00 », 9 effets sur deux lignes avec « +5 » de débordement), citoyen (seule la
ligne « respire faiblement… » sur la barre d'action). Tout tient aux deux tailles. L'infobulle de survol recouvre une ligne
de la fiche (comportement voulu d'une infobulle).

Écarts : les deux mutations ont été passées ensemble (la 2e seule n'est pas isolée, mais `unCitoyenNEstPlusRefuse` dit « pris »,
signature du tag) ; la session voisine a lancé des clients pendant ma passe avec pack, qui est restée verte.

## Tâche 8 : essais réels (09/12/2026)

Trois essais sur de vrais clients, sans exiger de relire les fichiers du jeu : le mode un client `-PsoinShotsReel`
(`SoinShots`), le banc à deux clients `duo-aterre` (`TelephoneShots` + `TelephoneBilan.attendues`), l'étape E2E `E2eATerre`
(`E2eClient`, phase `ATERRE`, `E2E_ATERRE_SEULE` ; `E2eATerreServeur` : commandes `e2eaterre` de la console).

| Preuve | Résultat |
|---|---|
| Client réel `runClient -PsansPack -PsoinShots=frames-reel -PsoinShotsReel` (6e passage, `run/frames-reel/`) | « TOUT PASSE, 6 image(s) », 0 échec, 1280x720 et GUI 320x240. Témoins debout : coup sur le patient 34,00 -> 33,00, bloc cassé, pierre posée 16 -> 15, 8,37 blocs en 2 s. À terre : coup, casse et pierre refusés (16 -> 16), pomme sans usage, 0,69 bloc en 2 s sans sprint. Garde-fou à 20,0 s (temps réglé à 20 s) : relevé blessé et convalescent, hauteur 1,8, sprint coupé |
| Banc `deux-clients.ps1 -Mode duo-aterre` (`09-157750`) | a : « TOUT PASSE, 2 image(s), 15 pas réussis » ; b : « TOUT PASSE, 3 image(s), 16 pas réussis ». Coup mortel du joueur d'essai : a à terre (SWIMMING), pomme refusée, balise reçue par b (« Robin ... 299 s ») ; b, médecin, défibrillateur en main : a relevé et convalescent, charge 3000 -> 2000, balise disparue du client de b (relevage réel) |
| E2E étape seule `m2e2e-seule-09-164236`/`seule4` (`e2e-m2t8-seule4`) | premier passage « 27 PASS, 0 FAIL » (défibrillateur fabriqué à l'établi d'ingénieur et rechargé accroupi sur une source ; Dev désopé mis à terre par un joueur ; 0,71 bloc à terre contre 8,81 debout ; déconnecté douze secondes : 5923 -> 5884 tics) ; relance du serveur : « 4 PASS, 0 FAIL » (toujours à terre, 5884 -> 5722 tics ; garde-fou ; relevé) |
| E2E passage complet `m2e2e-complet-09-165645` (`e2e-m2t8-complet`) | « 618 PASS, 0 FAIL, bilan TOUT PASSE » puis relance « 183 PASS, 0 FAIL, bilan TOUT PASSE », 0 alerte. Dans l'étape : vrai stéthoscope d'Hospitals (« breathing. » debout, « breathing faintly, down, needs a doctor. » à terre), défibrillateur sur un figurant (3000 -> 2000), `Float.MAX_VALUE` : le joueur meurt (limite connue F1), araignée (F5) : cible prise sur le figurant debout (24 tics), plus de cible ni de perte à terre pendant 25 s |
| Non-régression `duo-soins` (M1, `09-172803`) | a « TOUT PASSE, 6 image(s), 28 pas » ; b « TOUT PASSE, 2 image(s), 19 pas » ; 0 alerte |
| Non-régression `duo` (T4, `09-173104`) | a « TOUT PASSE, 42 image(s), 228 pas » ; b « TOUT PASSE, 21 image(s), 133 pas » ; 0 alerte |
| GameTests sans pack (`09-174221`) | « All 1594 required tests passed » |
| GameTests avec pack (`09-174517`) | « All 1594 required tests passed » |

Images regardées : à terre (bandeau « Relevé seul dans 4:59 »), relevé après le garde-fou (« Vous vous relevez, affaibli. »),
balise rouge de Robin vue par b (colonne, cœur, « ⚠ Robin est à terre à 2 blocs (ouest). »), choc (« Choc délivré : Robin est
relevé. »), a relevé (ciel, effets). Les grandes surfaces blanches de l'image « relevé » à 1280x720 (mode un client) et de
`da03-a-releve` (a, couché, regarde en l'air un joueur d'essai ou b tout près : modèle à la peau par défaut, sans texture) ne
viennent pas du mod : un joueur du monde d'essai, vu de très près, sans skin chargée. La capture 320x240 du même relevé est
propre. Le bandeau « temps 19 s » du mode un client montre encore 4:45 : le délai raccourci à la console ne rafraîchit pas
l'effet vu du client ; le garde-fou, lui, joue bien à 20,0 s.

Trouvailles de l'essai (test, pas de défaut du jeu) : `/effect clear` ne retire pas « Blessé », « À terre » ni
« Convalescence » (garde E5 du lot, `MedicalEffects`) : l'essai passe par `e2eaterre apaiser`. Un joueur d'essai resté près de la
victime recevait le clic de b (`e2eaterre ranger` l'écarte). Un défibrillateur relève sans « Blessé » (parties à 10,20, un
cœur de plus que le plancher).

Écarts au plan et points non prouvés :
- Le garde-fou au **délai réel de 5 minutes** (« second essai sans médecin ») n'est pas joué : le mode un client le règle à 20 s,
  l'E2E à 5 s ; le délai de 5 minutes reste prouvé par `GardeFouGameTests` seulement.
- **Alerte perdue quand le rôle est retiré** (3 s côté client) : non rejouée en client réel (le banc retire la balise au
  relevage, pas au retrait de rôle).
- **Clic droit à terre** : le témoin « pomme » ne se voit pas du client debout dans le monde d'essai (usage jamais vrai, même
  avec une pomme dorée) ; le témoin propre est la pierre posée (16 -> 15 debout, 16 -> 16 à terre) ; la pomme est gardée en
  journal. Le **garde-fou au délai réel** et **la persistance après relance sur serveur dédié** : la relance est prouvée
  (E2E), pas le garde-fou à 5 minutes.
- Le banc n'a pas de 2e relevé « B met A à terre, garde-fou réel » ; remplacé par le mode un client (20 s).

## Tâche 10 : revue critique des lots M1 et M2 (09/12/2026)

Détail, défauts trouvés et corrections : [revue-m1-m2.md](revue-m1-m2.md).

| Preuve | Résultat |
|---|---|
| JUnit `gradlew test --rerun` | 2 315 essais, 0 échec ; 3 classes neuves ou étendues (`MarkerSpacingTest`, `MarkerProjectionTest`, `DownedOverlayLayoutTest`), 6 rouges vus sous mutation |
| Client `runClient -PsansPack -PsoinShots=frames-revue-reel -PsoinShotsReel` (`09-180254`) | « TOUT PASSE, 8 image(s) » ; chat plein sous le bandeau ; surfaces blanches non reproduites |
| Client `-PsoinShots=frames-revue-repere -PsoinShotsRepere` | 14 images + `fps-20-reperes.png` : plus de chevauchement |
| GameTests sans pack (`09-181518`) | « All 1599 required tests passed » (1594 + 5 neufs) |
| Mutation sons et avis de blessure (`09-182310`) | « 5 required tests failed » (les 5 neufs) |
| GameTests avec pack (`09-182853`) | « All 1599 required tests passed » |

## Tâche 9 : vérification, wiki, liste d'essais (09/12/2026)

Aucun changement du mod (`src/main`) : seulement les scènes de l'atelier (`ScenesMedecin`, devcontent), le wiki, les docs.

| Preuve | Résultat |
|---|---|
| JUnit `gradlew test --rerun` (ligne `> Task :test` sans `UP-TO-DATE`) | 2 315 essais, 0 échec, 0 ignoré (XML de `build/test-results/test`) |
| GameTests sans pack (`runGameTestServer -PsansPack`, `09-191915`) | « All 1599 required tests passed » |
| GameTests avec pack (`runGameTestServer -PwithPack`, `09-192333`) | « All 1599 required tests passed » |
| Banc `duo-aterre`, E2E `ATERRE` (étape seule, relance, passage complet 618 puis 183) | cités de la tâche 8, non rejoués (aucun code de production changé depuis) |
| Atelier du wiki `runWikiStudio -PwithMcef -PwikiSeul=medecin --args=--username=Robin` (deux passages) | « terminé : 21 images, sans erreur », 8 scènes dont 5 neuves (`aterre`, `repere`, `releve`, `defibrillateur`, `stethoscope`) |
| Export `-PwikiSeul=_export` | recette du défibrillateur (établi d'ingénieur) et son icône exportées |
| `check_wiki.py`, `check_wiki.py --versions`, `shoot_wiki.py` (chapitre, `medecin/*`) | 0 erreur, 0 avertissement, 0 défaut |

Wiki : chapitre Médecin passé de 4 à 10 articles : « À terre » (couvre la fiche 38), « Les médecins sont prévenus » (alerte
et repère), « Relever un joueur à terre », « Le défibrillateur » (couvre 39, recette de l'établi), « Le stéthoscope » (couvre 40),
« La convalescence » (couvre 45) ; « Blessé » ne dit plus qu'un joueur tue (il met à terre), « Le métier » sort le stéthoscope de
la réserve. Les fiches prévues 38, 39, 40 et 45 sortent de `planned` ; « Repos à l'hôpital » (M6) garde le raccourcissement de la
convalescence, avec la note du report (Q5). 17 captures neuves, toutes vues : bandeau et silhouette rouge à terre, vue de derrière
(il rampe), inventaire (« À terre 04:52 », « Convalescence 04:57 »), colonne et icône du repère avec la ligne d'alerte au chat
(« Maelle est à terre à 9 blocs (sud-est). »), icône au bord (derrière soi), relevage à mains nues (geste, « Relevage en cours
(55 %) », « Maelle est relevé. »), défibrillateur (en main, « Choc délivré : Maelle est relevé. », charge 3 000 -> 2 000 FE
constatée), fiche du stéthoscope.

Défauts trouvés dans les prises et corrigés avant publication : (1) la joueuse simulée gardait sa **convalescence** d'une scène à
l'autre (ses données persistent par pseudo) : la fiche du stéthoscope l'affichait ; `remettre` la rend neuve à chaque scène ;
(2) sa pose ne se recalculait pas sans `doTick` : `tiquer` la fait tiquer ; (3) le chat restait vide : le serveur n'envoie rien à
un client en chat « caché », il faut `broadcastOptions()` ; (4) Robin à terre gardait toutes ses parties au maximum : tête et torse
sont mis à un point avant la chute ; (5) repères numérotés posés sur du texte (barre d'action, fiche) : déplacés à côté.
Une image (`aterre-releve`) n'est pas publiée : un cercle beige de particules parasite la vue.

Relecture par un autre agent : **non faite**, le brief de la tâche interdit tout sous-agent. À la place, chaque affirmation du
texte a été relue dans `DownedService`, `TreatmentService`, `CareGate`, `StethoscopeService`, `DefibrillatorItem`, `MedicalConfig`
et `fr_fr.json`, et chaque image regardée face à sa légende (aperçus de `shoot_wiki` à 1280 et 390 px).

### Non prouvé et limites

- **Garde-fou au délai réel de 5 minutes** en client réel : jamais joué (20 s au mode un client, 5 s à l'E2E) ; prouvé par `GardeFouGameTests` seulement.
- **Alerte perdue au retrait du rôle** (3 s côté client) : prouvé par GameTest (`AlerteGameTests`), pas rejoué en client réel.
- **Élytres, dormeur dans un lit** : jamais essayés.
- **Coup de `Float.MAX_VALUE` d'un joueur** : tue encore (limite de First Aid, F1, prouvée à l'E2E).
- **Pack complet** (Embeddium, Oculus) et **mini PC**, **Mac** : jamais lancés avec ce lot.
- **Aucun saignement avant M4** : aucune condition de saignement au relevage (ni sur le défibrillateur, ni à mains nues).
- **Lit d'hôpital** : pas de convalescence raccourcie avant M6 (réponse Q5). **Constat de police** et nature de la blessure : lot P5 (les traces existent déjà).
- La **barre de charge rouge** du défibrillateur n'a jamais été vue sur une image (l'infobulle la couvre) ; la charge est constatée par le chiffre.
- La distance du repère (« 10 m ») et celle de l'alerte (« 9 blocs ») diffèrent d'un bloc : l'une est mesurée aux yeux, l'autre à l'horizontale, toutes deux arrondies ; non corrigé (cosmétique).
- **Pas d'export de jar** (accord de Killian attendu) ; protocole 19 à l'export.

