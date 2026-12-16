# Lot P1 (menottes, escorte, fouille) : vérification

Plan : [lot P1](../superpowers/plans/archive/2026-12-05-lot-policier-1.md). Ce document se complète à chaque tâche.

## Tâche 0 : preuves préalables (09/12/2026)

Sources : `javap -c -p` du jar Forge mappé (`forge-1.20.1-47.4.28_mapped_official_1.20.1`) et du jar First Aid
(`5531834`), les sources Forge (`-sources.jar`), le code du dépôt après les lots M1 et M2 (derniers commits `e5e5162`,
`8081537`), et une sonde GameTest jetable (`SondeP1GameTests`, lot `sonde_p1`, avec le pack) lancée six fois, retirée
avant le commit. Le plan datait du 05/12, avant le médecin : les écarts relevés sont corrigés dans le plan (voir plus bas).

### F1 à F9

| # | Verdict | Preuve |
|---|---|---|
| F1 | **Établi, avec trois précisions** | Fichier `firstaid/damage_distributions/police_baton.json` (espace `oneforallsurvival`) chargé : 80 coups de 2 points par cas, avec et sans auteur. `police_baton` : `{HEAD 41, LEFT_ARM 17, RIGHT_ARM 22}` (sans auteur : 41/16/23), **jamais** une autre partie. Un second type à jambes et pieds : `{LEFT_LEG 18, LEFT_FOOT 20, RIGHT_LEG 25, RIGHT_FOOT 17}`. Témoin sans fichier (type distinct) : les huit parties, corps compris. **Précisions** : (1) First Aid indexe ses règles par la **valeur** du `DamageType` (record) : deux types aux champs identiques (même `message_id`, `exhaustion`, `scaling`) se confondent et le journal avertit « overwrites previously registered distribution » ; chaque type de dégâts du mod doit avoir un `message_id` propre. (2) `standard` n'a pas de `ignoreOrder` : les champs sont `partMap`, `shuffle`, `doNeighbours` ; sans `shuffle: true` tout va sur la première partie (tête). (3) Une partie n'est valide que sous son emplacement (bras sous `chest`, tête sous `head`, jambes sous `legs`) : un fichier invalide fait **planter le chargement du serveur**. Sans fichier, le défaut est `RandomDamageDistributionAlgorithm.getDefault()` (type « nearest », dépend de la position de l'attaquant). Les listes sont construites au `TagsUpdatedEvent` (`FirstAidRegistryLookups.init`). Une première passe avait conclu trop vite : le témoin était à son tour écrasé par la règle (point 1). |
| F2 | **Établi (moitié)** | Témoin sans annulation : charge de la barre `1.0 -> 0.0`. `AttackEntityEvent` annulé puis `hurt` avec le type `police_baton` : charge `1.0 -> 1.0` (la barre **n'est pas rechargée** par l'annulation), `hurt = true`, une partie perdue, `LivingAttackEvent` reçu avec notre source. La première frappe n'est donc pas mangée. **Non mesuré** : l'enchaînement de plusieurs coups (la cadence) : `doTick()` d'un `ServerPlayer` ne décrémente pas `invulnerableTime` (c'est `tick()` par le monde), donc le relevé en GameTest n'aurait rien montré. À voir au banc à deux clients (tâche 11). |
| F3 | **Établi** | `ServerEntity.sendChanges` : `hurtMarked` fait envoyer à un `ServerPlayer` son propre `ClientboundSetEntityMotionPacket` (`broadcastAndSend`). GameTest : `setDeltaMovement(0.4, 0.1, 0)` + `hurtMarked = true` ; le canal du joueur d'essai reçoit 6 paquets de mouvement dont un **à son propre identifiant**, `xa > 0` ; `hurtMarked` retombe à `false`. Reste à voir au client réel (banc de la tâche 11) que le mouvement s'applique. |
| F4 | **Établi** | Effet du mod à `getCurativeItems()` vide : `curePotionEffects` rend `false`, **aucun** `MobEffectEvent.Remove` posté, l'effet reste (3 sur 3). Témoin `LUCK` curatif : retiré, 1 événement. Le paquet d'effet part par `onEffectAdded` (comme `downed`, prouvé au client réel au lot M2). `/effect clear` et les autres retraits passent par l'événement : à protéger comme `MedicalEffects` le fait. |
| F5 | **Établi, avec une précision** | Le sprint est coupé côté client : `mixin.client.LocalPlayerMixin` → `WoundedClient.beforeMove` (lot M1/M2, prouvé au client réel). La tâche 5 y ajoute menotté et étourdi ; **aucun nouveau mixin**. |
| F6 | **Établi** | Une annulation d'`ItemTossEvent` **perd l'objet** (E1 confirmé en vrai) : menu `THROW` (un objet), `THROW` (pile), touche Q, Ctrl+Q, clic hors écran avec la pile au curseur passent tous par l'événement (1 événement chacun). Annulé sans rendre : total 4/0/4/0/0 ; annulé **en rendant** par `inventory.add` : total 5 à chaque fois. **Précision** : la pile entière revient à la première case libre, pas à la case d'origine (la case change). |
| F7 | **Établi** | `Inventory.tick` est le seul chemin vers `Item.inventoryTick` (bytecode) ; relevé : un marqueur posé dans le sac, l'armure, la seconde main est modifié après un tick ; dans un coffre et sur un objet au sol, **non**. |
| F8 | **Établi par lecture, témoin non élucidé** | Lecture : `ForgeHooks.onPlaceItemIntoWorld` restaure instantané et pile quand `EntityPlaceEvent` est annulé. Relevé : annulé, `useItemOn` rend `FAIL`, **pile 5**, aucun bloc ; non annulé : `CONSUME`, pile 4, mais le bloc n'a pas été retrouvé à l'endroit visé ni nulle part ailleurs dans la salle (cause inconnue, probablement la manière dont la sonde vise ; non creusée). Le contraste pile 5 contre pile 4 est la seule preuve runtime ; à confirmer au client réel (aucun bloc fantôme) à la tâche 4. |
| F9 | **Établi** | L'identifiant est écrit en octet : `0 -> 0, 40 -> 40, 41 -> 41, 127 -> 127, 128 -> -128, 200 -> -56, 255 -> -1`. Plage sûre 0 à 127 : les 41 cases tiennent. Pas besoin de paquet dédié `ConfiscatePacket` ; le plan disait « de 0 à 255 », c'est faux (signé). |

### E1 à E5 relus

| # | Verdict | Relecture |
|---|---|---|
| E1 | **Établi** | Voir F6. |
| E2 | **Établi** | `PlayerContainerEvent.Open` non annulable ; `EntityInteract`, `EntityInteractSpecific`, `RightClickBlock`, `RightClickItem`, `LeftClickBlock`, `LivingSwapItemsEvent.Hands` annulables (sources Forge). |
| E3 | **Corrigé** | Voir F1 : `shuffle`, emplacement/partie, `message_id` distinct. |
| E4 | **Périmé** | `BenchCatalog.stays` (l. 223) lit `isTableOnly`, tag `oneforallsurvival:table_only` (aujourd'hui : pièces, coffre-fort, étal, bourse, livre de factures, téléphone, prise, cagoule, `makeshift_bandage`). Le lot M1 a réglé le même cas par le tag : la police fait pareil, sans tag `job/policier`. |
| E5 | **Établi** | `"policier"` est en dur dans `RoleBook` (l. 32, 53), `Emergency.Service.POLICE` (l. 25), `TabRules`. `RoleBook.POLICE_ROLE_ID` n'existe pas : à créer à la tâche 1. |

### Ce que M1 et M2 changent pour P1

- **Protocole** : `BenchNetwork.PROTOCOL = "19"`, dernier identifiant `ID_DIAGNOSIS = 50`. P1 : `"20"`, paquets 51 et 52.
- **Réserve de rôle** : `RoleGate.canDoWork(player, roleId)` et `require(player, roleId, messageKey)` existent : la police
  n'ajoute que `POLICE_ROLE_ID`, `canDoPoliceWork`, `requirePolice`, `POLICE_ONLY_KEY`.
- **Effets protégés** : `MedicalEffects` garde `downed` et les effets de convalescence contre `MobEffectEvent.Remove`, avec
  une porte (`legitimate`) pour ses propres retraits ; `stunned` suit le même schéma.
- **Rien dans `DamageOrigin`, `AssaultTraces` ni `MedicalCommands` n'est à changer** : mais une matraque qui met à terre un
  joueur crée une trace de coup (voir ci-dessous).

### Question à trancher : un joueur à terre peut-il être menotté, escorté, fouillé ?

L'état « à terre » existe désormais (`DownedService`, effet `downed`, `DownedState`). Le plan de P1 n'en dit rien.

**Proposition prudente (à valider par Killian, non tranchée)** : un joueur à terre ne peut ni être menotté, ni escorté, ni
fouillé : la police n'a aucun geste sur lui, seul le médecin en a (soin, relevage). Conséquences à coder :
- la matraque n'a **aucun effet** sur un joueur à terre (sinon un coup du policier crée une trace `FINISHED` contre lui, voir
  `AssaultTraces`) ;
- `CUFF`, `ESCORT_START`, `SEARCH` refusent un joueur à terre (message de refus, rien d'écrit au journal) ;
- un joueur **menotté qui est mis à terre** (chute, monstre) : proposition de **libération automatique** des menottes à la
  mise à terre (le médecin doit pouvoir le soigner), journalisée `UNCUFF_DEATH`-like (nouvelle action `UNCUFF_DOWNED`, ajout
  à la fin de l'énumération) ; à trancher contre « les menottes restent et le médecin soigne un menotté ».

Les huit réponses de Killian du 05/12 restent en vigueur.

### GameTests complets

Sans pack : `All 1599 required tests passed` (journal `build/lancements-minecraft/09-201921`). Avec pack : `All 1599 required tests passed` (`09-202157`). Les deux lancements ont eu lieu **après** le retrait de la sonde et de ses données.

### Hors lancement
- Aucun fichier de la sonde n'est commité ; les trois types de dégâts et les deux fichiers de répartition d'essai sont retirés.

## Tâche 1 : socle (réserve par rôle, configuration, journal, casier, recettes) (09/12/2026)

Fait sur `main`. Code : `police/` (`PoliceAction`, `PoliceConfig`, `PoliceJournal`, `CriminalRecords`, `PoliceRegistry`,
`PoliceCommands`), `RoleBook.POLICE_ROLE_ID`, `RoleGate.isPolice` / `canDoPoliceWork` / `requirePolice` / `POLICE_ONLY_KEY`,
`Emergency.Service.POLICE` lit la constante, tag `table_only` (quatre objets), quatre recettes, langues fr et en.

| Preuve | Résultat |
|---|---|
| JUnit `PoliceJournalTest` (5), `CriminalRecordsTest` (6), `RoleGateTest` (+1 : policier) | verts ; suite complète : 2 327 essais, 0 échec |
| GameTests `PoliceSocleGameTests` (lot `police_socle`, 4) | `seulsLePolicierEtLEquipePassentLaReserve`, `lesObjetsDuMetierRestentSurLaTable`, `releaseParLEquipeSeulement`, `leJournalSeLitParLEquipeSeulement` |
| Rouge par mutation : `canDoPoliceWork` accepte un `FakePlayer` | `09-203436` : « seulslepolicieretlequipepassentlareserve failed! faux joueur au nom d'un policier de l'équipe : refusé » |
| Même passe : un essai faux de ma part | `leJournalSeLitParLEquipeSeulement` rouge à deux reprises, corrigé dans l'essai (voir ci-dessous), jamais dans le code |
| GameTests complets sans pack, mutation retirée | `All 1603 required tests passed` (`09-204125`) |
| GameTests complets avec pack | `All 1603 required tests passed` (`09-204413`) |

Constats :
- `GameProfileArgument` ne résout pas un joueur d'essai par son nom (il n'est pas au cache de profils du serveur) : l'essai
  de `/police journal` désigne le joueur par un sélecteur `@a[name=...]`, comme `/medical traces`. En jeu, un vrai joueur,
  même hors ligne, est au cache.
- Le refus de permission d'une commande envoie quand même au joueur un message d'erreur de Brigadier : un essai de refus
  cherche l'absence des lignes du journal, pas un fil de messages vide.
- Les quatre objets sont de simples `Item` avec des **textures provisoires** (dessinées pour que le jeu n'affiche pas de
  carré noir) ; les visuels finaux sont à la tâche 10. Leurs recettes (fer, chaîne, bâton, cuir, papier, ficelle) sont un
  choix de l'auteur de la tâche, à équilibrer.
- `/police release` répond « n'est pas menotté » tant que les menottes n'existent pas : la tâche 4 le branche sur l'état
  de contrainte.
- `PoliceAction.UNCUFF_DOWNED` ajouté **à la fin** (menotté mis à terre : libéré, règle du joueur à terre en attente de
  Killian).


## Tâche 2 : état étourdi et règle commune des contraintes (09/12/2026)

Fait sur `main`. Code : `police/RestraintRules` (règles pures : niveaux `FREE`/`STUNNED`/`CUFFED`, table des huit gestes, lenteurs
80 % et 60 %, règle du joueur à terre), `police/StunEffect` (effet `stunned`, curatifs vides, `apply`/`isStunned`/`remove`),
`police/PoliceRestraints` (écouteurs du serveur, garde de retrait, libération du menotté à terre), effet inscrit dans
`PoliceRegistry`, icône `textures/mob_effect/stunned.png`, langues fr et en.

Règles câblées : étourdi = ni coup ni usage d'objet (clic droit, usage commencé ou en cours) ni sprint, marche à 20 % ; menotté =
aucun des huit gestes (coup, objet, pose, casse, écran autre que l'inventaire refermé au tic, jet, échange de mains, sprint), marche
à 60 % (le modificateur de vitesse du menotté viendra avec ses menottes, tâche 4). Un jet refusé **rend la pile** (E1/F6), jamais
au sol sauf inventaire plein.

**Joueur à terre (décision prudente, à confirmer par Killian)** : `RestraintRules.policeMayAct` / `PoliceRestraints.mayAct(policier,
cible)` refusent tout geste de police sur un joueur à terre (message au policier, rien au journal) ; les tâches 3 (matraque), 4
(menottes), 6 (escorte) et 8 (fouille) doivent toutes passer par `mayAct`. Un menotté mis à terre est libéré au tic suivant :
`PoliceRestraints.Cuffs.release`, ligne `UNCUFF_DOWNED` au journal (auteur et cible : lui-même), message au joueur.

Les menottes n'existent pas encore : `PoliceRestraints.useCuffs(Cuffs)` est le point d'accroche que la tâche 4 branche (qui est
menotté, comment ouvrir sans clé ni policier) ; sans source, personne n'est menotté. Les essais du menotté et de la libération à terre
passent par une source simulée.

| Preuve | Résultat |
|---|---|
| JUnit `RestraintRulesTest` (7) : table 3 niveaux × 8 gestes en clair, menotté avant étourdi, lenteurs, joueur à terre, libération | verts ; suite complète : 2 334 essais, 0 échec |
| GameTests `EtourdiGameTests` (lot `police_etourdi`, 8) | `unEtourdiNAttaquePasEtNUtiliseRien`, `lEtourdiFinitApresSaDuree`, `lEtourdiNeSeRetirePasParLeLaitNiParEffectClear`, `unMenotteNeFaitRienDeSesMains`, `unJetRefuseRendLObjet`, `unMenotteMisATerreEstLibere`, `laPoliceNAgitPasSurUnJoueurATerre`, `unEtourdiNeCourtPasEtLacheCeQuIlUtilise` |
| Rouge par mutation (quatre mutations en un lancement) : jet annulé sans rendre la pile ; libération à terre retirée ; garde du retrait d'effet retirée ; garde du coup retirée | `09-205810` : exactement 5 échecs, tous attendus : `unjetrefuserendlobjet` (« Q : un objet revient dans sa case : 4 diamond »), `letourdineseretirepasparlelaitnipareffectclear`, `unetourdinattaquepasetnutiliserien`, `unmenottenefaitriendesesmains` (coup), `unmenottemisaterreestlibere` ; le reste de la suite passe |
| GameTests complets sans pack, mutations retirées | `All 1611 required tests passed` (`09-210231`) |
| GameTests complets avec pack | `All 1611 required tests passed` (`09-210526`) |

Constats :
- Un joueur d'essai n'est pas tiqué par le serveur (leçon du 09/11) : les essais de durée jouent `doTick()` à la main ; l'effet expire
  bien tout seul (l'expiration ne passe pas par la garde de retrait), à 80 tics + marge.
- `Player.drop(false)` (touche Q), `drop(true)` (Ctrl+Q) et le clic `THROW` du menu passent tous par la même garde ; la pile revient
  par `Inventory.add` (fusion dans la pile restante, sinon première case libre : F6).
- Non couverts, dits tels quels : le sprint **côté client** (tâche 5, `WoundedClient.beforeMove`) ; l'icône n'a pas été vue en jeu
  (dessinée et regardée en image agrandie seulement) ; l'étourdi n'est jamais posé en jeu avant la tâche 3 (matraque).

## Tâche 3 : matraque (09/12/2026)

Code : `police/BatonItem` (coup par `AttackEntityEvent`, priorité basse : un étourdi ou un menotté dont le coup est annulé ne frappe pas),
`police/BatonRules` (règles pures), `police/BatonFirstAid` (seule classe qui touche First Aid, derrière `isLoaded("firstaid")`),
type de dégâts `oneforallsurvival:police_baton` (`message_id` propre, fait F1) et sa répartition First Aid (tête et bras, `shuffle`),
messages de mort fr et en. Le casier n'est pas écrit ici (règle du masqué : tâche 9) ; le journal reçoit une ligne `STUN`.

Règles : policier ou équipe seulement (`canDoPoliceWork`, jamais un `FakePlayer`) ; ailleurs, coup vanilla (bâton à 1 point, rien
d'autre). Coup : 2 points, jamais sous 2 points de vie (sous First Aid : tête et torse gardent 1 point) ; chance d'étourdir 25 %
+ 25 % par coup reçu de la même matraque (même cible) dans les 10 s, au plus 90 % ; étourdi 4 s ; mob : lenteur seule. Joueur à terre :
`mayAct` refuse, aucun effet, aucune ligne. Combat entre joueurs refusé par le serveur : coup vanilla (rien ne porte).

| Preuve | Résultat |
|---|---|
| JUnit `BatonRulesTest` (6) | verts |
| GameTests `MatraqueGameTests` (lot `police_matraque`, 8) | verts sans pack (`09-224547`) et avec pack (`09-231048`) |
| Rouge par mutation, six mutations en un lancement (plancher et plancher de membres retirés ; combo non compté ; réserve du rôle retirée ; `mayAct` retiré ; ligne STUN retirée ; jambes ajoutées à la répartition), `09-234605` | sept essais rouges, exactement ceux attendus : `lamatraquenetuepas`, `lamatraquenetuepasunjoueur`, `lamatraqueduncitoyennetourditpas`, `lachancemonteaveclescoupsrecents`, `aveclepackseuleslateteetlesbrassonttouchees`, `uncoupestnoteaujournal`, `lamatraqueestsanseffetsurunjoueuraterre` ; mutations retirées ensuite |

Constats :
- Un zombie a de l'armure : le coup de 2 points lui en retire environ 1,9 ; les essais le disent (bornes, pas d'égalité exacte).
- Un coup n'est compté au combo que s'il a vraiment blessé (l'invulnérabilité de 10 tics fixe la cadence naturelle).
- Seul essai rouge hors périmètre, sans et avec pack, avant comme sous mutation : `UsureGameTests.azerolamachinetombeenpanne`
  (« FAULT attendu, vu RUNNING »), déjà relevé par le lot Maire et par le lot T2 ; aucun lien avec la matraque.
- Non vus, dits tels quels : la cadence de plusieurs coups à deux clients et l'effet sur un vrai client (tâche 11) ; l'icône de
  l'effet posé par une vraie matraque en jeu (tâche 10).

## Tâche 4 : menottes, clé, reddition, délai et se débattre, serveur (10/12/2026)

Code : `police/Restraint` (état au playerdata, `PlayerPersisted/oneforallsurvival_restraint`), `police/RestraintService` (pose,
reddition, ouverture, lutte, temps connecté, lenteur de 60 %), `police/HandcuffsItem` et `police/HandcuffKeyItem` (clic droit
sur un joueur), `police/SurrenderRequests`, `police/PoliceLog` (journal toujours ; casier sauf joueur sous cagoule),
`/police surrender <code>` (ouverte à tous), `/police release` branchée, refus de `/trade` pour un menotté. `PoliceRestraints`
lit désormais la vraie source des menottes (`useCuffs(null)` la rend après un essai). Paquets client et touche : tâche 5.

| Preuve | Résultat |
|---|---|
| JUnit `RestraintRulesTest` (+3 : chance de lutte, tirage, délai) et paquet `police` | verts |
| Premier lancement GameTests sans pack (`10-034022`) | 3 rouges : l'usure connue, et deux essais faux de ma part (comptage d'objets après les avoir écrasés en main ; `/police release @a[...]` refusé par `EntityArgument.player`), corrigés dans les essais, pas dans le code |
| GameTests sans pack (`10-035203`), 1637 essais | 1636 verts ; seul rouge `UsureGameTests.azerolamachinetombeenpanne`, connu et hors périmètre |
| `MenottesGameTests` (lot `police_menottes`, 8) | `onNeMenottePasUnJoueurDeboutQuiNeSEstPasRendu`, `unEtourdiSeMenotte`, `unJoueurQuiSeRendSeMenotte`, `unMenotteNeSeSertDeRien`, `laCleRendLesMenottesAQuiLaTient` (inclut un citoyen sans rôle), `seDebattreFinitParLibererAvecUnAleaInjecte`, `laMortLibereEtLesMenottesTombent`, `lesMenottesDUnCitoyenNeFontRien` |
| `MenottesTempsGameTests` (lot `police_menottes_temps`, 3) | `leDelaiSeCompteEnTempsConnecteEtSurvitALaRelecture` (playerdata lu sur le disque, vraie reconnexion), `seDeconnecterMenotteNeLiberePas`, `chaqueLiberationLaisseSaLigne` |
| Rouge par mutation (trois en un lancement) | `10-041206`, mutations : compte qui avance hors ligne, reddition acceptée par un autre joueur, jet refusé sans rendre la pile. Rouges attendus et seuls (hors usure connue) : `unjetrefuserendlobjet`, `unmenottenesesertderien`, `unjoueurquiserendsemenotte` (« un autre joueur ne peut pas accepter »), `sedeconnectermenotteneliberepas` (8 min au lieu de 5), `ledelaisecompteentempsconnecteetsurvitalarelecture` (21 min au lieu de 20 min 1 s) ; mutations retirées ensuite |
| GameTests avec pack | `All 1650 required tests passed` (`10-042919`), sur main rebasé (`979adc5` du maire et `d3b9bdf` qui corrige l'essai d'usure) |

Écarts avec le plan :
- Pas de JUnit « aller-retour NBT » de `Restraint` : une pile d'objet demande les registres du jeu, absents en JUnit ;
  l'aller-retour avec pile renommée est prouvé en GameTest (fichier playerdata relu).
- Les deux essais de la clé sont réunis (limite de 8 par lot) ; la mort est appelée par `onDeath` avec un événement
  fabriqué (le vrai coup mortel met à terre, règle déjà prouvée à la tâche 2).
- La phrase au menotté nomme la touche par `Component.keybind("key.oneforallsurvival.struggle")` : tant que la tâche 5 n'a
  pas inscrit la touche, elle afficherait la clé brute.
- La ligne de casier est écrite dès cette tâche, avec la règle du masqué (la tâche 9 la lira et la complétera).
- Menottes ouvertes à la clé par un joueur à l'inventaire plein : elles tombent à ses pieds.

Non couverts, dits tels quels : le client (état menotté, touche de lutte, sprint, écrans ouverts par le client comme le
téléphone MCEF : tâche 5) ; le clic droit réel par un vrai client sur un autre joueur (tâche 11) ; aucun bloc fantôme
à confirmer au client réel (fait F8).

## Tâche 5 : client (état, sprint, touche « se débattre », protocole 20) (10/12/2026)

Code : `police/RestraintStatePacket` (51, serveur vers client : menotté, temps connecté, escorté par), `police/StrugglePacket`
(52, client vers serveur : tenue ou relâchée), `police/client/RestraintClient` (bandeau, sprint coupé, écrans refermés, envoi de
la touche), `PoliceKeys` (touche X, réglable), `StrugglePulse` et `RestraintBannerLayout` (purs). `RestraintService` envoie
l'état à la pose, à l'ouverture et à la connexion d'un menotté, et relâche la touche après 2 s sans nouvelle. Protocole « 20 ».
Le client ne décide rien : le serveur ignore la touche d'un joueur libre.

| Preuve | Résultat |
|---|---|
| JUnit paquet `police` (dont `RestraintStatePacketTest` 4, `StrugglePacketTest` 1, `StrugglePulseTest` 2, `RestraintBannerLayoutTest` 3) | 37 verts |
| Rouge JUnit par mutation (répétition de la touche retirée, bornes du paquet retirées, seuil du bandeau) | les 3 essais attendus, seuls ; mutations retirées |
| GameTests sans pack (`10-044819`) | `All 1654 required tests passed` (avant la fermeture du viseur et le rebasage) |
| GameTests avec pack (`10-045625`) | `All 1659 required tests passed`, sur le commit rebasé, `PoliceReseauGameTests` compris (`unClientEn19EstRefuse` et trois autres) |
| Rouge GameTests par mutation (`10-050614` : protocole « 19 », état non envoyé à l'ouverture, touche sans expiration, touche d'un joueur libre acceptée) | 6 rouges attendus, seuls ; mutations retirées |
| Client réel, solo, `-PsoinShotsMenotte` (`10-052826`) | `TOUT PASSE`, 9 images : 1280×720, 320×240 (échelle 2) et échelle 4, bandeau, inventaire permis, libération |

Constaté au client réel : sprint avant les menottes, plus de sprint après (touches tenues 1,5 s) ; le téléphone ouvert se
referme à la pose ; la vraie touche X (par `KeyboardHandler.keyPress`) est reçue au-delà de 3,5 s, tombe au relâchement, reste
inerte sous le chat ; J (quêtes) n'ouvre rien ; l'inventaire reste permis ; la lutte libère et le bandeau disparaît. Images
regardées : bandeau entier et lisible aux trois tailles (deux lignes à 320 de large), au-dessus du chat plein et des effets.

Écarts avec le plan :
- Ajouté : les écrans interdits (téléphone, quêtes, contenants) et le viseur de l'appareil photo sont refermés au client.
- Le paquet d'état part à la pose, à l'ouverture et à la connexion, pas chaque seconde ; « escorté par » reste vide
  (tâche 6).
- Les chaînes de protocole des bancs E2E et de `TelephoneShots` sont à jour et compilent ; ces bancs n'ont pas été rejoués.

Non couverts : le client sans MCEF n'a montré que le téléphone de repli (la page web est un autre `Screen` du même paquet) ;
la fermeture du viseur n'est pas jouée ; les clics d'interaction ne sont pas annulés au client (le serveur les refuse ; blocs
fantômes F8 à vérifier) ; la lutte à deux vrais clients (tâche 11). Wiki : tâche 9.

## Tâche 6 : escorte (10/12/2026)

Code : `police/EscortRules` (pur : à portée, tiré, replacé ; vitesse de traction), `police/EscortService` (début et fin, tic,
replacement), clic droit main vide dans `PoliceRestraints`, « escorté par » rempli dans `RestraintStatePacket` (paquet 51
inchangé, aucune montée de protocole de ce fait), messages fr et en. Début et fin : lignes `ESCORT_START` et `ESCORT_END` au
journal et au casier (sauf masqué).

Règles : policier ou équipe, ni étourdi, ni menotté, ni à terre ; la cible menottée, pas à terre, à 4 blocs au plus ; un
escorté par policier et un policier par escorté. Au-delà de 3 blocs l'escorté est tiré (mouvement envoyé à son client, fait
F3, seulement s'il a un appui : sol, eau, échelle) ; plus de 10 blocs pendant 2 s, ou autre dimension : replacé sur un sol
plein, deux cases libres, en vue du policier (jamais derrière un mur), dans son dos de préférence, à défaut à sa place même
s'il a un appui, sinon on réessaie au tic suivant. Fin : second clic, menottes ouvertes (toute cause), départ de l'un des
deux, policier mort, à terre, menotté ou sans le rôle.

| Preuve | Résultat |
|---|---|
| JUnit `EscortRulesTest` (4), rouge d'abord (classe absente) ; paquet `police` | 41 essais, 0 échec (après rebasage sur `ada6657`) |
| GameTests `EscorteGameTests` (lot `police_escorte`, 8) | `unSeulEscorteParPolicier`, `lEscorteSuitEtSeReplace`, `sansPlaceSureOnAttend`, `changerDeDimensionReplace`, `lEscorteSArreteSiLePolicierPartMeurtOuPerdLeRole`, `lEscorteFinitAvecLesMenottesOuLeDepartDeLEscorte`, `escorteNoteeAuCasierEtAuJournal`, `leClicMainVideEscorte` (vrai paquet `ServerboundInteractPacket`) |
| Rouge par mutation (trois en un lancement sans pack, `10-054452`) : l'escorte survit au départ du policier ; plus de contrôle de vue au replacement ; le clic répété bascule | exactement 3 rouges attendus : `lescortesarretesilepolicierpartmeurtouperdlerole` (« le policier part : fin aussitôt »), `lescortesuitetsereplace` (« jamais de l'autre côté du mur : 300.5 / 301 »), `leclicmainvideescorte` ; mutations retirées |
| GameTests complets sans pack, mutations retirées, main rebasé (`10-055234`) | `All 1694 required tests passed` |
| GameTests complets avec pack (`10-060119`) | `All 1694 required tests passed` |

Écarts avec le plan :
- Ajouté : l'escorte demande d'être debout (le clic accroupi est réservé à la fouille, tâche 8) ; une clé dans l'autre main
  garde son geste ; un clic gardé enfoncé (répété tous les 4 tics) ne compte qu'une fois (écart de 6 tics).
- Ajouté : fin aussi quand l'escorté se déconnecte, et quand le policier est mis à terre ou menotté. Un policier étourdi
  garde son escorté.
- La distance de commencement est `actionReach` (4 blocs).

Non couverts, dits tels quels : le mouvement vu par un vrai client (traction, marche d'un bloc, replacement, passage d'un
portail) : banc à deux clients de la tâche 11 ; les vitesses de traction sont des valeurs de départ, non essayées en jeu.
Wiki : tâche 9.

## Tâche 7 : sac de preuves et chaîne de garde (10/12/2026)

Code : `police/EvidenceBag` (NBT de la pile sous `evidence`, règles pures, `seal`, `unseal`, `noteHolder`),
`police/EvidenceBagItem` (gestes, chaîne de garde par `inventoryTick`, infobulle), `police/client/EvidenceBagClient`
(propriété de modèle `bag_state`), modèles et textures provisoires des états scellé et descellé (visuels finaux :
tâche 10), messages fr et en. La recette du sac vide (papier, ficelle) date de la tâche 1. Aucun paquet ni protocole.

Règles : sac vide en main principale, objet (la pile entière) en seconde main, clic droit : policier ou équipe seulement,
numéro `AAAA-NNNN` pris après les refus. Ni argent ni sac, même au fond d'un contenant. Clic droit **accroupi** sur un
sac scellé : n'importe qui descelle (pas un faux joueur), définitivement ; ligne rouge si ce n'était pas un policier.
L'objet revient dans l'inventaire, sinon aux pieds. Chaîne de garde : chaque joueur qui a le sac sur lui, jamais deux
fois de suite le même, 32 entrées au plus, le scelleur gardé ; un porteur masqué est noté sans nom ni identifiant (le NBT
part chez les clients). Journal : lignes `SEAL` et `UNSEAL`, rien au casier (aucune personne visée).

| Preuve | Résultat |
|---|---|
| JUnit `EvidenceBagTest` (5) et paquet `police` | verts |
| GameTests `SacGameTests` (lot `police_sac`, 6) | `unSacDescelleLeReste`, `descelleParUnCitoyenSeVoitEnRouge`, `laChaineNoteChaquePorteur`, `scellerALaMainEstReserve`, `pasDArgentNiDeSacDansUnSac`, `descellerRendLObjetOuLeLaisseAuxPieds` |
| Rouge par mutation (trois en un lancement sans pack, `10-062309`) : `noteHolder` ajoute à chaque tic ; un citoyen qui descelle n'est pas marqué ; garde du créatif retirée au rendu de l'objet | exactement 3 rouges attendus : `lachainenotechaqueporteur`, `descelleparuncitoyensevoitenrouge`, `descellerrendlobjetoulelaisseauxpieds` (« CREATIVE : l'épée aux pieds, une fois : 0 ») ; mutations retirées |
| GameTests complets sans pack, mutations retirées (`10-063005`) | `All 1702 required tests passed` |
| GameTests complets avec pack | `All 1702 required tests passed` |

Écarts avec le plan :
- Desceller demande d'être accroupi (le plan ne disait pas le geste) : un descellement est définitif.
- Le geste passe par l'événement de clic et non par `Item.use` : en créatif le jeu rétablit le nombre de la pile rendue par
  `use`, ce qui aurait recopié un sac scellé et son contenu.
- Ajouté : pas d'argent ni de sac **au fond d'un contenant** (boîte de shulker), porteur masqué noté anonyme.

Non couverts, dits tels quels : l'état dessiné du sac (`bag_state`, modèles, textures provisoires) et l'infobulle ne sont
pas vus sur un vrai client (tâche 10 pour les visuels capturés, tâche 11 pour les essais réels). Wiki : tâche 9.

## Tâche 8 : fouille et confiscation (10/12/2026)

Code : `police/SearchService` (ouverture, refus, confiscation), `police/SearchMenu` (copie des 41 cases de la cible,
en lecture seule), `police/client/SearchScreen` (écran provisoire, visuel final : tâche 10), menu `police_search` dans
`PoliceRegistry`, 13 messages fr et en. Aucun paquet ni protocole : la confiscation passe par `clickMenuButton`.

Règles : policier ou équipe, **accroupi, main principale vide**, clic droit sur un joueur menotté et conscient. La
cible est prévenue, une ligne `SEARCH` est écrite. Aucun clic du menu ne déplace d'objet ; les cases du policier sont
affichées, pas actives. Pendant la fouille, la cible ne garde rien au curseur ni dans sa grille d'artisanat (son
inventaire se ferme). Clic sur une case : le serveur compare la case réelle à la copie vue par le policier (`CHANGED`
sinon), refuse l'argent et les sacs de preuves, demande un sac vide et une place, écrit au casier **avant** de retirer
l'objet (une cagoule confisquée ne fait donc pas apparaître de nom), puis remet le sac scellé. La fouille se ferme si la
cible part, meurt, tombe à terre, s'éloigne ou n'est plus menottée.

| Preuve | Résultat |
|---|---|
| GameTests `FouilleGameTests` (lot `police_fouille`, 8) | `laFouilleSOuvreAccroupiMainVide`, `laFouilleNeDonneRienATenir`, `confisquerMetLObjetDansUnSacScelle`, `confisquerUnObjetQuiABougeNeDupliquePas`, `policierPleinRienNeBouge`, `largentNeVaPasAuSac`, `laCibleQuiPartFermeLaFouille`, `deuxPoliciersSurLaMemeCible` |
| Rouge 1, trois mutations en un lancement sans pack (`10-070933`) : confiscation sans comparer la case à la copie ; casier écrit après le retrait ; `SearchMenu.clicked` rendu à la classe de base | 3 rouges : `confisquerunobjetquiabougenedupliquepas` (« autre objet »), `confisquermetlobjetdansunsacscelle` (« ni sa confiscation »), `lafouillenedonnerienatenir` (arrêté par un clic qu'aucun client n'envoie : essai corrigé) |
| Rouge 2, `clicked` seul rendu à la classe de base, essai corrigé (`10-073520`) | `lafouillenedonnerienatenir` rouge sur son assertion (« CREATIVE : rien au sol ») ; `confisquermetlobjetdansunsacscelle` rouge aussi (« les deux sacs d'une pile ont servi ») : il comptait à tout sac scellé le contenu fait par le faux client précédent, essai resserré au sac de fer |
| GameTests complets sans pack, mutations retirées (`10-080010`) | `All 1710 required tests passed` |

Écarts avec le plan :
- Le geste est écouté dans `SearchService` (priorité haute) et non dans `PoliceRestraints` : accroupi, main vide, le clic
  proposait sinon un échange (`/trade`).
- Résultats en plus : `NOT_ALLOWED`, `TOO_FAR`, `NOT_CUFFED`, `BAG`, `NO_BAG`. Chaque confiscation consomme un sac vide
  du policier.
- Le casier note l'identifiant d'objet (`minecraft:iron_ingot`) : le serveur n'a pas la traduction française.
- Ajoutés : curseur et grille de la cible rendus à son inventaire ; une case qui vient de changer est refusée 10 tics.

Non couverts, dits tels quels : `SearchScreen` n'est pas vu sur un vrai client (tâches 10 et 11) ; GameTests avec le pack
non relancés (tâche intermédiaire, prévus aux tâches 11 et 12) ; seules les 41 cases du jeu sont fouillées (ni Curios ni
sac à dos) ; un sac de preuves déjà scellé, porté par la cible, ne se saisit pas (`BAG`). Wiki : tâche 9.

## Tâche 9 : casier, notes, extrait, effacement (10/12/2026)

Commandes : `/police record <joueur> [page]`, `/police note <joueur> <texte>`, `/police extract <joueur>` au métier
(ou à l'équipe) ; `/police erase <joueur> <n°>` au niveau 2. Un joueur se désigne par son pseudo, présent ou absent
(connecté, cache des profils, sinon nom retenu par le casier), jamais par un sélecteur : `@p` désignerait un masqué.
`CriminalRecords.noteAbout` porte la règle du masqué ; `RecordExtract` et `ExtractLayout` font le livre (14 lignes par
page au plus, 50 pages, plus récentes d'abord) ; `PoliceText` affiche le nom traduit des objets à la place de
l'identifiant (casier, journal, livre). La fouille saisit tel quel un sac de preuves déjà scellé (ajout du
coordinateur), sans sac vide consommé, avec la chaîne de garde complétée.

Choix et écarts :
- Lecture, extrait et effacement vont au journal seulement : au casier, ils pousseraient dehors les vraies lignes (200 au
  plus). La note, elle, est une ligne du casier.
- Une note au pseudo entre même si la personne est masquée : la refuser dirait qu'elle porte une cagoule.
- Un auteur masqué n'est pas nommé au casier (le journal de l'équipe garde son nom).
- Le titre enregistré du livre est « Casier : <nom> » : Minecraft rejette un titre de plus de 32 caractères. « Extrait de
  casier : <nom> » est le nom de la pile et la tête de la page 1.
- Le texte du livre est en français, comme les lignes gardées au casier ; seuls les noms d'objets sont traduits.
- Effet au passage : les gestes de menottes et d'escorte passent aussi par `noteAbout`.

| Preuve | Résultat |
|---|---|
| JUnit `police` (dont `ExtractLayoutTest`, 3, et un essai de plus au casier) | verts |
| GameTests neufs : `CasierGameTests` (lot `police_casier`, 6), `unSacScelleSeSaisitTelQuel` (lot `police_fouille_sac`), `chaqueGesteLaisseUneLigneAuJournal` (lot `police_socle`) | les noms des actions manquantes sont donnés si l'une n'a pas de ligne au journal |
| Rouge, sans pack (`10-091100`) : fouille sans la saisie du sac scellé (état d'avant la correction) ; `noteAbout` sans la règle du masqué | 3 rouges attendus : `unsacscellesesaisittelquel` (« plein : rien ne bouge »), `unmasquenentrepasaucasier` (« refusé »), `confisquermetlobjetdansunsacscelle` (« masqué : la fouille n'entre pas au casier ») ; un 4e venait de l'essai neuf (`chaquegeste…` : protection d'entrée et combat entre joueurs coupé), corrigé |
| Vert partiel (`10-095645`) | 1 rouge, essai : il prenait le lien `/tell` du nom au lieu de « Se rendre » ; corrigé |
| GameTests complets sans pack, mutations retirées (`10-101151`) | `All 1718 required tests passed` |
| GameTests complets avec le pack (`10-103412`) | `All 1718 required tests passed` |

Non couverts : le livre et les messages ne sont pas vus sur un vrai client (largeur réelle des lignes comprise : la mise
en page compte au plus large, sans la table de caractères du jeu) ; wiki (tâche 12 du plan).

## Tâche 10 : visuels finaux (10/12/2026)

Textures dessinées par `tools/gen_textures_p1.py` : menottes (fer martelé, deux anneaux et chaîne), clé (fer, ruban
jaune), matraque (bois à deux cercles de fer, poignée de cuir), sac de preuves en kraft à bande jaune (neuf ouvert,
scellé au cachet rouge, descellé déchiré et barré), icône « Étourdi ». Les modèles ne changent pas (`item/generated`,
matraque en `item/handheld`). `SearchScreen` passe aux couleurs du métier (bleu nuit, acier, ruban jaune, écusson), cases
aux mêmes places.

Captures : `runClient -PsoinShots=frames-police -PsoinShotsPolice` (`PoliceVisuels`), à 1280 x 720 (échelle 2) et à
1920 x 1040 (échelle 4), sans le pack, fenêtre sur le second écran, curseur laissé en place. Chaque objet en main, tenu
vu de face, à l'inventaire avec infobulle, au sol et sur un cadre ; étourdi (HUD et inventaire) ; fouille pleine, après
une saisie, refus de l'argent, infobulle d'un sac, vide, personne masquée ; extrait de casier ouvert.

| Passage | Résultat |
|---|---|
| `10-104741` | 66 images, 4 FAIL : « L'argent ne va pas dans un sac. » et « Un sac n'entre pas dans un sac. » font 164 px pour 160, donc coupés à l'écran |
| `10-110848`, textes raccourcis | 70 images, 2 FAIL : en anglais « You need an empty evidence bag. » fait 166 px pour 160 |
| Texte anglais raccourci ensuite | « Need an empty evidence bag. » : 144 px **calculés**, non rejoués en jeu |
| JUnit `police` | 57 essais, 0 échec |

Corrigé au passage :
- le titre « Fouille : <métier> <pseudo> » débordait presque avec « [Citoyen] » et un pseudo de 14 lettres : il rétrécit
  pour tenir (vu avec « [Agriculteur] » et seize « W ») ;
- extrait de casier : aucune page ne dépasse les 14 lignes du livre (comptées avec la police du jeu, au plus 13).

Non couverts : GameTests non relancés (aucun code serveur touché ; passes complètes aux tâches 11 et 12) ; captures sans
le pack ; joueur d'essai en face, pas un second client (banc à la tâche 11) ; wiki (tâche 12).

## Tâche 11 : essais réels, banc à deux clients et bout en bout (10/12/2026)

### Banc `duo-police` (deux vrais clients, serveur dédié sans le pack, First Aid chargé)

A = Robin (policier, client en `fr_fr`), B = Maelle (citoyenne). Relevés au serveur par `/e2epolice`.
`tools/minecraft/deux-clients.ps1 -Mode duo-police` ; passage final `10-131240` : a « TOUT PASSE, 13 image(s), 75 pas
réussis », b « TOUT PASSE, 12 image(s), 96 pas réussis ».

| Passage | Résultat |
|---|---|
| `10-115656` | les deux clients plantent au chargement (`run-mcef/` absent d'une copie de travail neuve) ; le script sort 0 |
| `10-120953`, `10-122611` | défauts du scénario (commande du téléphone, recul de la matraque) |
| `10-124416` | défaut du mod : plus aucun étourdissement une fois la tête au plancher |
| `10-125929` | défaut du mod : objets fantômes chez la menottée (seau, casque, perle, boule de neige) |
| `10-130637` | plus aucun fantôme ; une attente fausse du scénario (compte des menottes) |
| `10-131240` | tout passe |

Relevés du passage final, tels quels :

- « étourdie : a vie 20.00 (avant 20.0), b {... etourdi=true ... vie=17.65 ...}, mange au client false, pains 8 »
- « menottée : viseur actif false, écran null » (le viseur de l'appareil photo, ouvert avant, est fermé)
- « escorte de 30 blocs : écart maximal 5.32 en marche, 2.48 à l'arrêt » ; « policier déplacé loin : b à 2.35 blocs »
- « message anglais affiché : Need an empty evidence bag. »
- « sacs de a après la saisie du sac : {n=2, sacs=[2026-0002/5*Iron_Ingot/Robin>Maelle>Robin;2026-0001/3*Diamond/Robin]} »
- « compte avant 90832 ms, après 91832 ms : +1000 ms ; reconnexion en 3061 ms, 25 s passées hors ligne »
- casier de b : `CUFF;ESCORT_START;ESCORT_END;SEARCH;CONFISCATE;SEARCH;CONFISCATE;RECORD_NOTE;UNCUFF_STRUGGLE;SURRENDER_ASKED;SURRENDERED;CUFF;UNCUFF_KEY`
- libérée en se débattant : les menottes tombent aux pieds de b, a (à 2 blocs) les ramasse : un seul exemplaire au total

Images regardées : message « Vous êtes étourdi » ; viseur puis viseur fermé et bandeau « maintenez [X] pour vous
débattre » ; escorte ; écran de fouille avec les objets de b ; message anglais ; sacs scellés et chaîne de garde ;
casier ; extrait (« Page 1 sur 4 ») ; lutte et « Vous vous êtes libéré de vos menottes. » ; lien [Se rendre] ;
libération à la clé. La barre d'action recouvre un peu le chat (comportement vanilla, laissé).

### Défauts trouvés et corrigés

1. **Objets fantômes chez le menotté.** Le client ignorait les menottes et jouait d'avance les gestes que le serveur
   refusait. `PoliceRestraints.useLocalCuffs`, branché par `RestraintClient`. Preuve : `10-125929` rouge, `10-130637`
   et `10-131240` sans fantôme sur Q, F, coffre, porte, levier, pose, seau, casque, perle, boule de neige, nourriture,
   casse, glisser hors de l'écran.
2. **Plus d'étourdissement au plancher.** Sous First Aid, une tête à 1 rendait des dégâts nuls et sautait le tirage.
   Le coup au plancher porte désormais (`BatonItem.lands`) : il ne blesse pas, mais peut étourdir. GameTest
   `auPlancherLaMatraqueEtourditEncore` rouge (`10-125556`, seul essai en échec) puis vert.
3. **Casier trompeur** (vu sur la capture du casier) : la pose des menottes s'écrivait « étourdi », la fin d'une
   escorte « relâché par le policier ». Désormais « menotté (étourdi) », « fin d'escorte (...) », « menottes ouvertes
   ... ». Assertions ajoutées à `MenottesGameTests` et `EscorteGameTests`, vertes dans les passes complètes ; elles
   n'ont pas été jouées en rouge à part, et les nouveaux textes n'ont pas été revus en capture.

### GameTests complets (après fusion avec main)

| Passage | Résultat |
|---|---|
| Sans le pack, `10-132240` | « All 1751 required tests passed » |
| Avec le pack, `10-133146` | « All 1759 required tests passed » |

### E2E sur serveur dédié avec le pack

Étape `E2ePolice` (client), commandes `/e2epolice` et `e2eaterre` (figurant) ; serveur `-PwithPack`, client
`-PwithPack -PwithMcef -PsansWebDisplays`.

| Passage | Résultat |
|---|---|
| Étape seule `10-133837`, monde `e2e-p1-seule` | rouge, 10 PASS, 1 FAIL : défaut de l'essai (la lecture par la console et le clic partageaient le même compteur, aucun clic ne partait) |
| Étape seule `10-134640`, monde `e2e-p1-seule2` | premier passage 23 PASS, 0 FAIL ; relance 9 PASS, 0 FAIL ; « TOUT PASSE » ; 0 alerte |
| Passage complet `10-135415`, monde `e2e-p1-complet` | rouge, 611 PASS, 1 FAIL : barre d'objets pleine, la fouille demande une main vide ; l'étape met désormais les poches de côté puis les rend |
| Passage complet `10-142519`, monde `e2e-p1-complet2` | premier passage 659 PASS, 0 FAIL ; relance 78 PASS, 1 FAIL : Dev, policier le temps de l'étape, accumulait un salaire que la relecture du trésor ne prévoit pas ; le taux de la police est désormais à zéro le temps de l'étape |
| Passage complet `10-150904`, monde `e2e-p1-complet3` | premier passage 659 PASS, 0 FAIL ; relance 188 PASS, 0 FAIL ; « TOUT PASSE » aux deux ; 0 alerte |

Relevés de l'étape seule `10-134640`, tels quels :

- « sous First Aid le figurant vit, tete 1.00 et torse 6.00 ; somme 34.0 -> 30.00 » (30 vrais coups)
- « diamants confisques dans un sac scelle : [2026-0001/3*Diamond/Dev] »
- « apres la relance du serveur le figurant est toujours menotte : 8671 ms avant l'arret, 10709 ms au retour »
- « menotte, 10709 -> 13565 ms apres douze secondes hors ligne »
- « casier relu : [CUFF;ESCORT_START;ESCORT_END;SEARCH;CONFISCATE] ; journal 6 lignes, comme avant l'arret »

### Écarts et points non prouvés

- Escorte : le plan dit « à moins de 3 blocs ». La règle ne tire qu'au-delà de 3 blocs : l'écart observé en marche est
  d'environ 3 à 3,3 blocs, 5,3 au franchissement d'une marche, 2,5 à l'arrêt.
- F5 (sprint coupé) : non rejoué pour un menotté dans ce banc (prouvé au client réel aux lots M1 et M2 par le même mixin).
- Eau, échelle, portail pendant une escorte : non joués à deux clients.
- Changements visibles à reporter au wiki (tâche 12) : étourdissement possible au plancher, textes du casier.

## Tâche 12 : vérification, wiki, liste d'essais (10/12/2026)

### Escorte : écart avec le plan corrigé en partie

La traction part désormais à 2,5 blocs (`escortPullDistance`, au lieu de 3) : en marche, la personne suit 0,3 bloc plus
loin que le seuil. Banc `duo-police` `10-161617` (deux vrais clients, 13 images et 75 pas côté policier, 12 et 96 côté
citoyenne, « TOUT PASSE » aux deux) :

| Relevé | Avant (`10-131240`) | Après |
|---|---|---|
| Sol plat, en marche | 3 à 3,3 blocs | 2,6 à 2,8 blocs |
| Franchissement d'une marche (maximum) | 5,32 | 4,97 (sous 3 blocs en 2 s environ) |
| À l'arrêt | 2,48 | 2,02 |

La marche reste un écart : l'escorté n'est tiré que lorsqu'il a un appui (un mouvement envoyé en l'air le ferait
planer). Écrit dans les essais de Killian.

### Casier : assertions jouées en rouge, textes revus en capture

Mutations (retirées avant tout commit) : détail du casier ramené à `étourdi`, `ouvertes à la clé` et sans « fin
d'escorte ». GameTests sans le pack `10-155230` : **3 échecs, les trois attendus** : `unetourdisemenotte` (« le casier
dit la pose des menottes : étourdi »), `escortenoteeaucasieretaujournal` (« lâché par le policier »),
`lescortefinitaveclesmenottesouledepartdelescorte` (« ouvertes à la clé », assertion ajoutée à cette tâche).
Capture `p14-a-casier` regardée : « menotté (étourdi) », « escorte commencée », « fin d'escorte (lâché par le
policier) » ; `p15-a-extrait` : première page du livre. Les libellés d'ouverture des menottes ne sont pas à l'image
(posés après la prise), seulement prouvés par le GameTest.

### Revue critique des captures

- Après assez de coups, la cible reçoit « Vous êtes blessé » (tête au plancher, règle du lot Médecin M1) et First Aid
  assombrit son écran. Conforme au code ; écrit au wiki et soumis à Killian, non changé.
- La première prise du banc de cette tâche a échoué (`10-160745`) : `art/loading-screen/assets`, hors dépôt, manquait
  dans la copie de travail (recopié le temps des essais, retiré ensuite).

### Comptes finaux, arbre rebasé sur `3113919` (Médecin M4 tâche 1 comprise)

| Passage | Résultat |
|---|---|
| JUnit, `test --rerun` | 2492 essais (253 classes), 0 échec, 0 ignoré |
| GameTests avec le pack, `10-170922` | « All 1804 required tests passed » |
| GameTests sans le pack, `10-172252` | « All 1804 required tests passed » |

Le banc à deux clients de cette tâche (`10-161617`) et le bout en bout de la tâche 11 (`10-150904`) datent d'avant ce
rebasage ; le bout en bout n'a pas été rejoué après le passage du seuil d'escorte à 2,5.

### Wiki

Chapitre Policier réécrit au format 2 : sept pages (métier, matraque, menottes, escorte, fouille, sac de preuves,
casier), 17 captures du banc `10-161617`, 13 cartes « Prévu » (lots P2 à P6), une action à l'accueil. Chiffres relus
dans `PoliceConfig`. `check_wiki.py` et `--versions` : 0 erreur, 0 avertissement ; `shoot_wiki.py` : 201 pages,
0 défaut ; `--essai-interactif` : 0 défaut, après avoir déplacé deux essais de `shoot_wiki.py` qui visaient une
ancienne fiche du chapitre Policier (désormais sur Agriculteur) et ses cartes « Prévu » (désormais sur la page
Policier). Défauts de la relecture corrigés : accents graves visibles dans trois titres d'étape, cadre vide à l'étape
« Se débattre ».

**Relecture indépendante non faite** : le plan et `docs/wiki-instructions.md` la demandent, la consigne de la tâche
interdisait tout sous-agent. Relecture faite par l'auteur seul (gestes contre le code, images contre légendes).

### Choix et réponses de Killian

- 09/12 : aucun geste de police sur un joueur à terre ; un menotté mis à terre est libéré.
- Questions 9 et 10 : sans réponse, la recommandation reste appliquée.

### Non prouvé et limites

- L'établi de police manque jusqu'au lot P2 : tout se fabrique à la table, par tous.
- L'état à terre vu par la police reste limité au refus des gestes jusqu'au lot P5.
- Équilibre (chances d'étourdissement, lutte, délai) : non vécu par des joueurs.
- Mac : non essayé. Jar de production : aucun export dans ce lot.
- Libellés d'ouverture des menottes au casier : prouvés par GameTest, pas en capture.

## Relecture du chapitre « Policier » du wiki (10/12) : défauts du code vus

Lus dans le code. Les deux premiers (la reddition) sont **corrigés** le 10/12 : reproduits par `RedditionGameTests`
(rouges avant, verts après), puis `RestraintService.outOfReach` compare les mondes avant la distance et
`PoliceRestraints.mayAct` refuse aussi un policier à terre (menottes et matraque). Le troisième est dit dans le wiki.

- `RestraintService.surrender` compare `police.distanceTo(target)` sans comparer la dimension : un policier parti au
  Nether aux mêmes coordonnées menotte encore la cible qui clique [Se rendre].
- Même méthode : un policier tombé à terre après sa demande menotte quand même (seule la cible à terre est refusée).
- `actionReach` (4) ne règle pas la portée d'un clic droit sur un joueur : le jeu la limite à `forge.entity_reach` (3).
  Seuls le lien [Se rendre] et la fouille ouverte vont jusqu'à 4 blocs.
