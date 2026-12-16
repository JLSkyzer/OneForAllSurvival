# Lot P1 du policier : interpellation, plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development to implement this plan
> task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**But :** donner au policier de quoi interpeller sans désigner de coupable : une **matraque** qui étourdit, des
**menottes** posées sur un joueur étourdi ou qui se rend, l'**escorte**, la **fouille** en lecture seule avec
**confiscation** dans un **sac de preuves** scellé qui garde sa chaîne de garde, et un **casier** qui se remplit seul
de chaque geste. Chaque geste réservé est noté au **journal** que lit l'équipe du serveur. Rien ne bloque un joueur
toute une session : les menottes s'ouvrent seules après 30 minutes de temps connecté, on peut s'en débattre, une clé
les ouvre.

**Architecture :** un paquet `police` neuf, sur le modèle des autres métiers : règles pures testées en JUnit
(`*Rules`), services sur le fil du serveur, deux registres plafonnés (`PoliceJournal`, `CriminalRecords`, données du
monde), l'état de contrainte d'un joueur dans ses données persistantes (`Player.PERSISTED_NBT_TAG`, comme
`TradeEscrow`), écrit par le jeu avec son playerdata. `RoleGate` gagne la réserve générique par rôle, dont la police est
le premier client. Une seule règle de blocage (`PoliceRestraints`) sert l'étourdi et le menotté. La fouille passe par un
menu qui montre une **copie** de l'inventaire de la cible et confisque par `clickMenuButton` (aucune case réelle de la
cible dans le menu). Deux paquets neufs ; protocole **`"20"`** (le « 19 » est pris par le lot M2).

**Tech Stack :** Forge 47.4.28, Java 17, First Aid (fichier 5531834, pack), JUnit, GameTests (`JoueurDeTest`), banc
à deux vrais clients (`tools/minecraft/deux-clients.ps1`), E2E sur serveur dédié avec le pack (`runServer` +
`runE2eClient -PwithPack`).

**Spec :** [le métier de policier](../../specs/archive/2026-11-08-metier-policier-design.md) : §3 (temps connecté, registres
plafonnés, dégâts First Aid), §4 (actions réservées, état étourdi, journal ; l'établi et l'alerte avec repère sont
renvoyés à d'autres lots, voir « Découpage »), features **50, 51, 52, 53, 56, 59**, §7 (GameTests « on ne peut pas
menotter un joueur debout qui ne s'est pas rendu », « les menottes s'ouvrent après le délai », « la matraque ne met pas à
terre », « un sac descellé le reste »). Règle de Killian (11/11) : **le mod ne code aucune loi** ; il fournit des outils
de constat et de contrainte, le RP décide de ce qui est permis.

## Mise à jour du 09/12/2026 (tâche 0, après les lots M1 et M2)

Ce plan a été écrit le 05/12, avant le médecin. Relu dans le code le 09/12 (derniers commits `e5e5162`, `8081537`) :

- **L'état « à terre » existe** (`DownedService`, `DownedState` dans `PlayerPersisted`, effet `downed`, garde `MedicalEffects`
  contre `MobEffectEvent.Remove`, convalescence, `AssaultTraces`, `/medical`). La phrase « ni l'état à terre … n'existent »
  du découpage ci-dessous est périmée ; le découpage en lots P1 à P6 reste, mais **P1 doit dire ce qu'il fait d'un joueur
  à terre** : voir `docs/verifications/lot-p1.md`, section « Tâche 0 », décisions sur l'état à terre.
- **Protocole** : `BenchNetwork.PROTOCOL = "19"` (médecin, paquets 45 à 50). P1 monte à **`"20"`** et prend les paquets
  **51** et **52** (le plan disait « 18 », 45 et 46).
- **Réserve par rôle** : `RoleGate.canDoWork(ServerPlayer, roleId)` et `RoleGate.require(player, roleId, messageKey)`
  existent (équipe niveau 2 admise, `FakePlayer` refusé). Les noms `canDoJob` et `requireJob` du plan ne sont **pas créés** :
  la police ajoute `RoleBook.POLICE_ROLE_ID = "policier"` (aujourd'hui la chaîne est en dur dans `RoleBook` et
  `Emergency.Service.POLICE`), `RoleGate.canDoPoliceWork`, `RoleGate.requirePolice` et `POLICE_ONLY_KEY`
  (`message.oneforallsurvival.police_only`), sur le modèle de `canDoDoctorWork` / `DOCTOR_ONLY_KEY`.
- **Recettes sur la table** : le lot M1 a réglé le même cas sans code, en mettant `makeshift_bandage` dans le tag
  `oneforallsurvival:table_only` (lu par `BenchCatalog.isTableOnly`). La police fait pareil : ses objets entrent dans
  `table_only.json`, **sans tag `job/policier` ni `BenchCatalog.isJobItem`** ; le lot de l'établi de policier (P2) les en
  retirera. Le défibrillateur, lui, n'y est pas (il va à l'établi d'ingénieur) : choix du médecin, non repris ici.
- **Effets protégés** : le lait ne retire pas un effet dont `getCurativeItems()` rend une liste vide (`DownedEffect` le
  fait déjà) ; `/effect clear` et les autres mods passent par `MobEffectEvent.Remove`, que `MedicalEffects.onEffectRemove`
  annule pour nos trois effets (et `MedicalEffects.remove` ouvre la porte pour nos propres retraits). L'effet `stunned` suit
  le même schéma : sa liste curative est vide, il est ajouté à la garde, et son retrait par le mod passe par une porte.
- **Sprint** : déjà coupé côté client par `mixin.client.LocalPlayerMixin` → `WoundedClient.beforeMove` (prouvé au client
  réel par le lot M2). La tâche 5 y ajoute le menotté et l'étourdi ; pas de nouveau mixin.

## Découpage du cahier en lots (section 6 revue)

Le cahier place les menottes et la fouille après l'état « à terre » du médecin (lots M2, M3) et l'établi de policier
dans P1. Relu dans le code le 05/12 (périmé : l'état à terre existe depuis le 09/12, voir la mise à jour ci-dessus) : **ni l'état à terre, ni l'hémorragie, ni l'établi par métier n'existent**
(`grep` de `downed|bleed|knocked|à terre` dans `src/` : rien ; l'établi ne connaît que l'ingénieur). Pour livrer de la
police jouable sans attendre le médecin, le cahier est recoupé ainsi (question 1 pour Killian) :

| Lot | Contenu | Ce qu'il prouve | Dépend de |
|---|---|---|---|
| **P1 (ce plan)** | Réserve par rôle, journal, casier, état étourdi ; 53 (matraque, avancée de P2), 50 (sans « à terre »), 51, 52 (sur un menotté), 56, 59 | On peut interpeller, fouiller, saisir, et tout se retrouve au casier et au journal | rien |
| P2 | Établi par métier, établi de policier et ses visuels ; les recettes de police quittent `table_only` pour y entrer | Le métier fabrique son matériel | à faire une fois, avec M1 du médecin |
| P3 | 54 (taser, établi d'ingénieur), 60 (contraventions, facture publique), 61 (cellule) | Moyens non létaux et sanctions qui ne bloquent pas un joueur | P1 |
| P4 | 67, 62, 58, 63 | Le vol devient possible et la loi aussi | P1 ; bureau du maire (102) pour les mandats, l'équipe en attendant |
| P5 | Menottes et fouille sur un joueur à terre, matraque relue contre l'état à terre ; 55, 57 | Une agression laisse des preuves sans livrer le coupable | M2, M3 du médecin |
| P6 | Alerte avec repère (commune avec le médecin et branchée sur les urgences 17 et 15 du téléphone), 64, 65, 66 | La ville appelle la police | P1 ; machine électrique du socle |

## Ce qui existe déjà (relu dans le code le 05/12/2026)

| Pièce | Où | État |
|---|---|---|
| Rôle Policier | `RoleBook` (`BUILTIN_IDS` contient `"policier"`, libellé « Policier », bleu) ; `RoleBook.roleOf(UUID)` | livré (lot 0) ; aucun geste ne s'en sert sauf les urgences et la paie |
| Réserves de rôle | `RoleGate.hasRole`, **`canDoWork(player, roleId)`** et **`require(player, roleId, messageKey)`** (rôle ou niveau 2, jamais un `FakePlayer`) ; `canDoEngineerWork` et `canDoDoctorWork` y délèguent | **la réserve générique existe** (lot M1) ; la police n'y ajoute que `RoleBook.POLICE_ROLE_ID`, `canDoPoliceWork`, `requirePolice` et sa clé de message |
| Urgences 17 | `Emergency.Service.POLICE("17", "policier", "police")` ; `EmergencyService.hasRole` compare la chaîne en dur ; alerte au chat avec position | livré (T3) ; le repère sur la carte attend P6 |
| Établi | `BenchConfig.DEFAULT_MODS` contient `oneforallsurvival` ; `BenchCatalog.stays` garde sur la table l'établi, `tableAllowedItems` et le tag `table_only` | **tout objet neuf du mod part à l'établi d'ingénieur** s'il n'est pas exempté (voir tâche 1) |
| Cagoule | `NameVisibility.hidesName(Player)`, `maskedName()`, tag `hides_identity` ; `MaskedNames` pour Tab et chat | livré (03/12) |
| Plancher de vie sous First Aid | `FenceRules.damageFor`, `damageForLimbs`, `FirstAidLimbs.weakestCriticalLimb` (derrière `ModList.isLoaded("firstaid")`), `LIMB_MARGIN` | livré (lot 5) : modèle de la matraque |
| Type de dégâts en données | `data/oneforallsurvival/damage_type/electric_fence.json`, `FenceRegistry.DAMAGE_TYPE` | livré : modèle |
| Données persistantes du joueur | `TradeEscrow` (`Player.PERSISTED_NBT_TAG`) | livré (E2) : modèle de `Restraint` |
| Temps connecté | `RoleTimeTracker` (échantillon toutes les 20 tics, écart plafonné à 60 s, rien hors ligne) | livré (E3) : modèle du compte des menottes |
| Demande à accepter | `TradeService` (« [Accepter] » cliquable, `/trade accept <nom>`) | livré : modèle de la reddition |
| Menu sans case réelle | `BenchStockMenu.clickMenuButton`, `StallCashMenu.clickMenuButton` ; `CoinAccountMenu` (36 cases du joueur) | livré : modèle de la fouille |
| Nom d'un absent | `EconomyCommands` : `server.getProfileCache().get(uuid)` | livré |
| Réseau | `BenchNetwork` : `PROTOCOL = "19"` (relevé le 09/12) ; derniers identifiants : `ID_CARE_OPEN` 45 à `ID_DIAGNOSIS` 50 (médecin) | P1 prend **`"20"`** et les paquets **51** (`RestraintStatePacket`) et **52** (`StrugglePacket`) |

## Global Constraints

- **Aucune loi codée** : le mod ne refuse un geste que parce qu'il est réservé à un rôle ou parce qu'une contrainte est
  posée (étourdi, menotté). Aucun objet « interdit », aucun motif imposé. Le mod **ne désigne jamais un coupable** et
  ne révèle pas l'identité d'un joueur masqué (question 4).
- Gestes réservés au rôle `policier` (constante `RoleBook.POLICE_ROLE_ID`) : menotter, escorter, fouiller, confisquer,
  étourdir à la matraque, sceller un sac, lire le casier, y écrire, en remettre un extrait. L'équipe (niveau 2) garde un
  contournement. Un `FakePlayer` est refusé en première ligne de chaque règle. Refus annoncé par un message clair.
- Durées de contrainte en **temps connecté** du joueur contraint (cahier §3) : une déconnexion fige le compte ; rien ne
  compte hors ligne. Délai des menottes : 30 minutes au départ.
- Chaque geste réservé ajoute une ligne au **journal** (auteur, cible, heure `EconomyClock.now()`, dimension et
  position) ; les gestes sur une personne ajoutent une ligne à **son casier**. Les deux registres sont plafonnés
  (`journalMaxLines` 5 000, `recordMaxLinesPerPlayer` 200 ; la ligne la plus ancienne part), comme le journal de
  l'économie : un essai ne compte jamais par `entryCount() + 1` (leçon du 2026-12-05), il cherche sa ligne.
- Objets : **aucun objet créé ni détruit** par la fouille, la confiscation, le sac ou les menottes. Un objet rendu à un
  inventaire plein tombe aux pieds de son propriétaire, jamais ailleurs. L'**argent** n'entre jamais dans un sac de
  preuves (règle E1 « pas d'argent hors inventaire », question 5).
- Dégâts de la matraque : type de dégâts `oneforallsurvival:police_baton` (en données), réparti par First Aid sur la
  tête et les bras (répartition en données), plancher : ne tue jamais, et sous First Aid tête et torse gardent un point
  (même règle que la clôture).
- Valeurs de départ en config serveur `oneforallsurvival-police.toml` (`PoliceConfig`), à équilibrer : voir tâche 1.
- Textes joueurs en français avec accents (`fr_fr` et `en_us`) ; jamais « SolarTown ». Commandes sous `/police`
  (identifiants anglais comme `/eco`, `/operator`).
- Réseau : paquets bornés à la construction, `toString` des `record` sans UUID ; protocole **`"20"`**, une seule montée
  pour le lot, avec un essai « client en 19 refusé ».
- GameTests : 8 par lot au plus ; `@AfterBatch` qui fait partir les joueurs d'essai et vide l'état de contrainte ; un
  essai qui lit la vie d'un joueur se lance aussi avec `-PwithPack` (leçon du 2026-11-11) ; un essai qui garde un joueur
  plusieurs secondes ferme son espace (leçons des 2026-11-09 et 2026-11-10) ; aucune exception autre qu'une assertion
  dans une `GameTestSequence` (leçon du 2026-11-20).
- Visuels finaux de chaque objet livré (menottes, clé, matraque, sac vide, scellé, descellé) faits par Claude, style
  bricolage et récupération ; chaque visuel capturé et regardé.
- Lancements : verrou Minecraft du poste (`C:\Users\killi\.claude\lancement-minecraft.txt`, procédure du `CLAUDE.md`
  global, à donner à tout sous-agent qui lance) ; compiler `compileJava compileTestJava compileDevcontentJava` avant la
  prise ; aucune compilation pendant un lancement ; clients sur le second écran sans prise de souris.
- Wiki dans le même travail que le changement visible, selon [docs/wiki-instructions.md](../../wiki-instructions.md)
  lu **en entier**. Commits par chemins (`git commit -F <fichier> -- <chemins>`), jamais `-A` ; on travaille sur `main`.
  **Pas d'export de jar** sans accord de Killian.

## Review Focus

1. **Objet dupliqué ou perdu à la fouille** : la cible bouge, jette ou mange l'objet pendant que l'écran est ouvert, se
   déconnecte, change de dimension ; l'inventaire du policier est plein ; deux policiers fouillent la même personne ;
   un policier en créatif. Attendu : la confiscation relit la case et refuse si l'objet a changé ; le total des objets
   (cible + policier + sac + sol) est conservé à l'unité. Test : `FouilleGameTests.confisquerUnObjetQuiABougeNeDupliquePas`
   (tâche 8).
2. **Joueur bloqué toute une session** : relance du serveur pendant qu'il est menotté, déconnexions répétées, policier
   parti, mort, changement de dimension, menottes posées puis rôle du policier retiré. Attendu : le compte de temps
   connecté continue là où il était, les menottes tombent à 30 minutes connectées, la mort libère, l'équipe libère
   (`/police release`). Test : `MenottesTempsGameTests.leDelaiSeCompteEnTempsConnecteEtSurvitALaRelecture` (tâche 4).
3. **Contrainte contournée** : un menotté jette un objet (Q, glisser hors de l'écran), échange ses mains (F), mange,
   ouvre son téléphone, sa bourse, un coffre, un `/trade`, monte dans un bateau, lance une perle. Attendu : rien ne
   part de ses mains, aucun écran autre que son inventaire ne reste ouvert, l'objet refusé reste dans sa case. Test :
   `MenottesGameTests.unMenotteNeSeSertDeRien` (tâche 4).
4. **Policier invisible** : un geste qui ne laisse aucune ligne, un `FakePlayer` (déployeur de Create) qui menotte,
   des menottes dans les mains d'un citoyen. Attendu : refus pour tout autre que le policier et l'équipe, une ligne au
   journal pour chaque geste réussi, avec l'auteur. Test : `PoliceSocleGameTests.chaqueGesteLaisseUneLigneAuJournal`
   (tâche 9, sur les gestes des tâches 3 à 8).
5. **Identité masquée révélée par le mod** : un joueur à cagoule étourdi, menotté, fouillé. Attendu (réponse
   recommandée de la question 4) : les messages au policier disent « Inconnu masqué », aucune ligne n'entre au casier
   réel tant qu'il est masqué, le journal de l'équipe garde le vrai joueur ; une fois la cagoule confisquée, les gestes
   suivants s'inscrivent normalement. Test : `CasierGameTests.unMasqueNEntrePasAuCasier` (tâche 9).

---

## Réponses de Killian aux questions du lot (05/12/2026)

Les huit recommandations sont retenues : police sans l'état « à terre » ; matériel fabriqué sur la table par tous ;
matraque dans P1 ; rien au casier tant que le joueur est masqué ; argent refusé dans le sac ; gestes réservés au rôle
Policier (la clé marche dans toutes les mains) ; 30 minutes de temps connecté ; la mort libère.

**Réponse de Killian du 09/12/2026 (soir), joueur à terre :** « Aucun geste » est validé : la police n'a aucun geste sur un joueur à terre (ni menottes, ni escorte, ni fouille ; matraque sans effet) ; un menotté mis à terre est libéré pour que le médecin le soigne.

## Choix de l'auteur (non validés, l'option la plus simple ; contestables)

- **Reddition** : le policier tient les menottes et vise un joueur debout non étourdi : la cible reçoit au chat
  « [Se rendre] » cliquable (`/police surrender <code>`), valable 30 s ; accepter le menotte aussitôt s'il est encore à
  4 blocs au plus. Rien d'autre ne compte comme reddition.
- **Menottes** : l'objet quitte la main du policier et vit dans l'état de contrainte (pile gardée telle quelle). Une
  **clé** ouvre toutes les menottes, et **n'importe qui** peut s'en servir (libérer n'est pas un geste réservé du
  cahier : une évasion aidée reste possible en RP). Ouvertes à la clé : les menottes vont à celui qui tient la clé.
  Ouvertes en se débattant, au délai, par l'équipe ou à la mort : elles tombent aux pieds du joueur.
- **Se débattre** : touche maintenue (par défaut `X`, réglable) ; chaque seconde maintenue, chance de
  0,5 % + 0,5 % par minute connectée sous menottes, plafonnée à 10 %. Relâcher ne remet rien à zéro.
- **Mort d'un menotté** : il est libéré (réapparaître menotté au lit serait une prison sans cellule). À revoir en P5
  quand le médecin remplace la mort par l'état à terre.
- **Escorte** : clic droit main vide sur un menotté ; un seul escorté par policier ; tirée au-delà de 3 blocs,
  replacé près du policier s'il reste à plus de 10 blocs pendant 2 s, ou si le policier change de dimension ; fin si le
  policier se déconnecte, meurt, perd le rôle, ou relâche par un second clic.
- **Fouille** : clic droit accroupi main vide sur un menotté, à 4 blocs au plus. Lecture seule de sac, armure, mains (41
  cases). Une ligne au casier par ouverture, une par objet confisqué.
- **Sac de preuves** : numéro d'affaire **automatique** (`AAAA-NNNN`, compteur du serveur, année de
  `EconomyClock.now()`) ; la description est « N × nom de l'objet » ; un sac scellé ne s'empile pas ; chaîne de garde
  bornée à 32 entrées (le scelleur toujours gardé) ; un sac descellé reste un objet vide, marqué, inutilisable.
  Sceller à la main : sac vide en main principale, objet en seconde main, clic droit.
- **Extrait de casier** : un **livre écrit** vanilla (titre « Extrait de casier : <nom> », auteur « Police », date en
  page 1) : tout le monde le lit, sa copie au craft porte la mention « Copie » de Minecraft.
- **Matraque** : 2 points de dégâts (1 cœur) dans les mains d'un policier, chance d'étourdir 25 % puis +25 % par coup
  reçu de la même matraque dans les 10 s, au plus 90 % ; étourdi 4 s ; sur un mob : lenteur seule. Ailleurs : un bâton
  à 1 point, sans étourdir.
- **Étourdi** : un effet du mod (`stunned`) que le lait ne retire pas ; lenteur de 80 %, pas de sprint, ni attaque ni
  usage d'objet. **Menotté** : lenteur de 60 %, pas de sprint, ni attaque ni usage d'objet, ni pose ni casse, aucun écran
  sauf son inventaire, rien ne quitte ses mains (jet, échange de mains) ; il parle librement (chat, voix).
- **Recettes** : tant que l'établi de policier n'existe pas (lot P2), les objets de police (tag `oneforallsurvival:table_only`)
  restent sur la table de craft, pour tous (question 2). Les gestes restent réservés, quelle que soit la main qui a
  fabriqué l'objet.

## Faits à prouver avant de s'appuyer dessus (tâche 0)

### Déjà établis en écrivant ce plan (05/12)

| # | Fait | Source |
|---|---|---|
| E1 | Annuler `ItemTossEvent` **perd l'objet** : `ForgeHooks.onPlayerTossEvent` reçoit une pile déjà retirée de l'inventaire et rend `null` sans ajouter l'entité ; le refus doit rendre la pile au joueur | sources `forge-1.20.1-47.4.28-sources.jar`, `ForgeHooks.java` l. 383-399 |
| E2 | `PlayerContainerEvent.Open` **n'est pas annulable** ; `EntityInteract`, `EntityInteractSpecific`, `RightClickBlock`, `RightClickItem`, `LeftClickBlock` et `LivingSwapItemsEvent.Hands` le sont ; `EntityInteract` part des deux côtés, et `Item#interactLivingEntity` n'est appelé que s'il n'est pas annulé | mêmes sources (`PlayerContainerEvent.java`, `PlayerInteractEvent.java` l. 100-125, `LivingSwapItemsEvent.java`) |
| E3 | First Aid (fichier 5531834) lit des **répartitions en données** par type de dégâts : `firstaid/damage_distributions/*.json`, `"type": "firstaid:static"`, `damageTypes`, `algorithm.partMap` (emplacement → parties, ex. `"head": ["head"]`, `"chest": ["left_arm","right_arm"]`) | jar `first-aid-276837-5531834`, `lightning.json`, `fall_and_floor.json` |
| E4 | `oneforallsurvival` est un **mod géré** de l'établi : un objet neuf du mod va à l'établi d'ingénieur, sauf le tag `table_only` et `tableAllowedItems` ; une valeur par défaut nouvelle de `tableAllowedItems` ne change pas un fichier de config existant (comportement de `ForgeConfigSpec`), d'où une règle codée à la tâche 1 | `BenchConfig` l. 15-17, `BenchCatalog.stays` l. 221-224 |
| E5 | Les urgences 17 comparent le rôle `"policier"` en dur (`Emergency.Service.POLICE`, `EmergencyService.hasRole`) | `phone/call/Emergency.java`, `EmergencyService.java` l. 204-207 |

### À prouver à la tâche 0

| # | Fait supposé | Tâches | Si faux |
|---|---|---|---|
| F1 | Un fichier `data/oneforallsurvival/firstaid/damage_distributions/police_baton.json` (notre espace de noms) est chargé par First Aid ; un coup de ce type ne touche que la tête et les bras | 3 | répartition laissée à First Aid (aléatoire) et limite écrite ; ou fichier sous l'espace `firstaid` |
| F2 | Annuler `AttackEntityEvent` sur le serveur empêche le coup vanilla sans recharger la barre d'attaque ; un `hurt` avec notre source juste après n'est pas mangé par l'invulnérabilité | 3 | la matraque garde le coup vanilla (dégâts par attribut) et étourdit dans `hurtEnemy` ; type de dégâts alors `player_attack`, répartition First Aid par défaut |
| F3 | Côté serveur, `setDeltaMovement` + `hurtMarked = true` sur un `ServerPlayer` déplace bien **son propre client** (paquet de mouvement envoyé à lui-même) | 6 | escorte par `teleportTo` par petits pas (tous les 5 tics) |
| F4 | Un `MobEffect` du mod dont `getCurativeItems` rend une liste vide n'est pas retiré par le lait ; l'effet est connu du client du joueur (paquet d'effet) | 2 | état étourdi tenu comme les menottes (données + paquet) |
| F5 | Le sprint ne se coupe que du côté client (le serveur suit `ServerboundPlayerCommandPacket`) : il faut couper le sprint au client (`ClientTickEvent` / `MovementInputUpdateEvent`) quand l'état est connu | 2, 5 | modificateur d'attribut qui annule le bonus de sprint |
| F6 | Glisser un objet hors de l'écran d'inventaire (`THROW` d'un clic de menu) passe aussi par `onPlayerTossEvent` | 4 | garde à part sur le clic de menu du menotté |
| F7 | `Item#inventoryTick` est appelé au serveur pour **toutes** les cases du joueur (sac, armure, seconde main), jamais pour un conteneur | 7 | chaîne de garde relevée au ramassage et à la fermeture d'écran |
| F8 | Annuler `BlockEvent.EntityPlaceEvent` rend le bloc et l'objet (Forge restaure l'instantané) ; le client ne garde pas de bloc fantôme | 4 | refus en amont, par `RightClickBlock` avec un `BlockItem` |
| F9 | `clickMenuButton` reçoit tout entier de 0 à 255 depuis le client (`ServerboundContainerButtonClickPacket`) : 41 cases tiennent | 8 | paquet `ConfiscatePacket` (47) |

### Task 0: Preuves préalables (aucun code de production)

**Files :**
- Create : `docs/verifications/lot-p1.md` (section « Preuves préalables »)
- Create (jetable, jamais commité) : un GameTest de preuve dans `src/devcontent` par fait, retiré à la fin

- [ ] **Step 1 :** F1 et F2 : GameTest avec le pack (`-PwithPack`), un joueur d'essai frappe un autre par la voie du
  serveur (`ServerPlayer.attack`) ; relevé de la vie de chaque partie First Aid avant et après.
- [ ] **Step 2 :** F3 à F8 : lecture des classes vanilla remappées (`ServerEntity.sendChanges`, `Player.drop`,
  `AbstractContainerMenu.doClick`, `Inventory.tick`, `MobEffectInstance`, `ForgeHooks.onPlaceItemIntoWorld`) ; F3 et F5
  se confirment au banc à deux clients de la tâche 11 si la lecture ne suffit pas (le dire).
- [ ] **Step 3 :** F9 : lecture de `ServerGamePacketListenerImpl.handleContainerButtonClick`.
- [ ] **Step 4 :** verdict de chaque fait dans `lot-p1.md` ; corriger ce plan si un fait tombe, avant la tâche 1.

**Preuve de sortie :** neuf faits « établi » ou « faux, voici la conséquence », avec leur source.
**Estimation :** 2 à 3 h.

### Task 1: Socle : réserve par rôle, configuration, journal, casier (stockage), recettes

**Files :**
- Modify : `role/RoleBook.java` (`POLICE_ROLE_ID = "policier"`), `role/RoleGate.java`, `phone/call/Emergency.java`
  (`Service.POLICE` lit `RoleBook.POLICE_ROLE_ID`), `OneForAllSurvival.java` (inscriptions), `lang/fr_fr.json`, `lang/en_us.json`
- Create : `police/PoliceConfig.java`, `police/PoliceRegistry.java` (objets, effet, menu ; onglet créatif),
  `police/PoliceAction.java`, `police/PoliceJournal.java`, `police/CriminalRecords.java`, `police/PoliceCommands.java`
  (`/police journal`, `/police release`), `data/oneforallsurvival/tags/items/table_only.json` (ajout)
- Test : `RoleGateTest`, `PoliceJournalTest`, `CriminalRecordsTest` ; GameTests `PoliceSocleGameTests` (lot `police_socle`)

**Interfaces :**
- Produces :
  - **Déjà là (lot M1)** : `RoleGate.hasRole(RoleBook, UUID, String roleId)`, `canDoWork(ServerPlayer, String roleId)` (faux
    pour un `FakePlayer`, vrai au niveau 2), `require(ServerPlayer, String roleId, String messageKey)`. **À écrire** :
    `RoleBook.POLICE_ROLE_ID`, `RoleGate.canDoPoliceWork(ServerPlayer)`, `requirePolice(ServerPlayer)` et
    `POLICE_ONLY_KEY` (« Réservé au métier de policier. »).
  - `enum PoliceAction { STUN, CUFF, SURRENDER_ASKED, SURRENDERED, UNCUFF_KEY, UNCUFF_STRUGGLE, UNCUFF_TIMEOUT,
    UNCUFF_DEATH, UNCUFF_STAFF, ESCORT_START, ESCORT_END, SEARCH, CONFISCATE, SEAL, UNSEAL, RECORD_READ, RECORD_NOTE,
    RECORD_EXTRACT, RECORD_ERASE }` (ajouts **à la fin** seulement, l'ordinal n'est jamais sauvegardé : le nom l'est).
  - `record PoliceJournal.Entry(long seq, long time, PoliceAction action, UUID author, String authorName, @Nullable
    UUID target, String targetName, String dimension, int x, int y, int z, String detail)` ; `PoliceJournal.get(server)`,
    `add(...) : Entry`, `latest(int page, @Nullable UUID about) : List<Entry>`, `load`/`save`, plafond
    `PoliceConfig.journalMaxLines()`.
  - `record CriminalRecords.Line(long seq, long time, PoliceAction action, UUID author, String authorName, String
    text)` ; `CriminalRecords.get(server)`, `add(UUID person, Line)`, `lines(UUID person) : List<Line>`,
    `erase(UUID person, long seq) : boolean`, `nextCaseNumber(int year) : String` (`"2026-0001"`), plafond par personne.
  - `PoliceConfig` (SERVER) : `journalMaxLines` 5000, `recordMaxLinesPerPlayer` 200, `handcuffTimeoutMinutes` 30,
    `surrenderSeconds` 30, `actionReach` 4.0, `struggleBasePercent` 0.5, `strugglePercentPerMinute` 0.5,
    `struggleMaxPercent` 10, `batonDamage` 2.0, `batonStunPercent` 25, `batonStunStepPercent` 25, `batonStunMaxPercent`
    90, `batonComboSeconds` 10, `stunSeconds` 4, `batonSafeHealth` 2.0, `escortPullDistance` 3, `escortSnapDistance` 10,
    `custodyMaxEntries` 32.
  - Menottes, clé, matraque et sac de preuves dans `data/oneforallsurvival/tags/items/table_only.json` (précédent : le
    bandage du lot M1) ; aucun code de catalogue.

- [ ] **Step 1 : tests rouges.** JUnit `RoleGateTest.hasRoleLitLeRoleDonne` (policier vrai pour « policier », faux
  pour « ingenieur », citoyen par défaut faux) ; `PoliceJournalTest.plafondRetireLaPlusAncienne` (6 lignes pour un
  plafond de 5 : la première part, les `seq` ne reviennent jamais), `aRelireDuDisque` (action inconnue au chargement
  ignorée avec un avertissement, sans casser le reste) ; `CriminalRecordsTest.casierParPersonne`, `effacerUneLigne`,
  `numeroDAffaireMonteEtChangeDAnnee` (`2026-0001`, `2026-0002`, puis `2027-0001`). GameTests `police_socle` :
  `seulsLePolicierEtLEquipePassentLaReserve` (citoyen, ingénieur, `FakePlayer` au nom d'un policier : faux ; policier
  et niveau 2 : vrai) ; `lesObjetsDuMetierRestentSurLaTable` (recette des menottes présente dans le `RecipeManager`,
  absente de `BenchCatalog.current()`) ; `releaseParLEquipeSeulement`.
- [ ] **Step 2 :** implémenter ; `/police journal [joueur] [page]` et `/police release <joueur>` au niveau 2 ; journal
  écrit en `Locale.ROOT`.
- [ ] **Step 3 :** verts ; mutation vue rouge : `canDoPoliceWork` qui accepte un `FakePlayer`.
- [ ] **Step 4 :** commit « feat(police): réserve par rôle, journal et casier de la police ».

**Estimation :** 3 à 4 h.

### Task 2: État étourdi et règle commune des contraintes

**Files :**
- Create : `police/StunEffect.java`, `police/PoliceRestraints.java` (écouteurs du bus de Forge), `police/RestraintRules.java`
  (règles pures)
- Modify : `police/PoliceRegistry.java` (effet `stunned`), `OneForAllSurvival.java`, `lang/*.json`, texture d'icône de
  l'effet
- Test : `RestraintRulesTest` ; GameTests `EtourdiGameTests` (lot `police_etourdi`)

**Interfaces :**
- Consumes : `RoleGate.canDoPoliceWork`.
- Produces : `enum RestraintRules.Level { FREE, STUNNED, CUFFED }` ; `static boolean RestraintRules.may(Level, Gesture)`
  avec `enum Gesture { USE_ITEM, ATTACK, PLACE, BREAK, OPEN_SCREEN, DROP, SWAP_HANDS, SPRINT }` (étourdi : refuse
  `USE_ITEM`, `ATTACK`, `SPRINT` ; menotté : refuse tout) ; `PoliceRestraints.level(Player) : Level` (menotté avant
  étourdi) ; `StunEffect.apply(LivingEntity, int ticks)` ; `StunEffect.isStunned(LivingEntity)`.

- [ ] **Step 1 : tests rouges.** JUnit : table complète de `may` (3 niveaux × 8 gestes, attendus écrits en clair).
  GameTests : `unEtourdiNAttaquePasEtNUtiliseRien` (épée sur un zombie : aucun dégât ; pomme : non mangée ; seau de
  lait : l'effet reste), `lEtourdiFinitApresSaDuree`, `unJetRefuseRendLObjet` (E1 : la pile revient dans sa case, aucune
  entité au sol).
- [ ] **Step 2 :** implémenter les gardes sur le serveur : `AttackEntityEvent`, `RightClickItem`, `RightClickBlock`,
  `EntityInteract`, `EntityInteractSpecific`, `LeftClickBlock`, `BreakEvent`, `EntityPlaceEvent`, `ItemTossEvent` (pile
  rendue, E1), `LivingSwapItemsEvent.Hands`, et un écran ouvert autre que l'inventaire refermé au tic
  (`closeContainer`, E2) ; lenteur par modificateur d'attribut à UUID fixe ; le sprint côté client en tâche 5.
- [ ] **Step 3 :** verts ; mutation vue rouge : `ItemTossEvent` annulé sans rendre la pile.
- [ ] **Step 4 :** commit « feat(police): état étourdi et règle commune des contraintes ».

**Estimation :** 3 à 4 h.

### Task 3: Matraque

**Files :**
- Create : `police/BatonItem.java`, `police/BatonRules.java`, `data/oneforallsurvival/damage_type/police_baton.json`,
  `data/oneforallsurvival/firstaid/damage_distributions/police_baton.json` (selon F1), `police/BatonFirstAid.java`
  (seule classe qui touche First Aid, derrière `isLoaded("firstaid")`), recette `police_baton.json` (table : bâtons,
  cuir, fer)
- Modify : `police/PoliceRegistry.java`, `data/minecraft/tags/damage_type/*` si un tag est requis (lu en tâche 0),
  `lang/*.json`
- Test : `BatonRulesTest` ; GameTests `MatraqueGameTests` (lot `police_matraque`, passe sans et avec le pack)

**Interfaces :**
- Produces : `BatonRules.stunPercent(int recentHits) : int` (25, 50, 75, 90, 90…) ; `BatonRules.damageFor(float health,
  float amount, float safeHealth) : float` et `damageForLimbs(float health, float weakestLimb, float amount, float
  safeHealth, float limbMargin) : float` (mêmes contrats que `FenceRules`, jamais négatif) ; `BatonItem.hit(ServerPlayer
  attacker, LivingEntity target) : boolean` (appelé depuis `AttackEntityEvent`, selon F2).

- [ ] **Step 1 : tests rouges.** JUnit : `stunPercent` (0 coup récent → 25, 3 → 90, 10 → 90) ; `damageFor` jamais sous
  `safeHealth`, zéro quand on y est déjà. GameTests : `laMatraqueNeTuePas` (cible à 3 points, 10 coups : vie ≥ 2,0 ;
  avec le pack : tête et torse ≥ 1 point) ; `laMatraqueDUnCitoyenNEtourditPas` (100 coups simulés, aucun effet
  `stunned`) ; `laChanceMonteAvecLesCoupsRecents` (aléa injecté : tirage 0,4 → pas étourdi au premier coup, étourdi au
  second) ; `avecLePackSeulesLaTeteEtLesBrasSontTouchees` (F1 ; sauté sans First Aid) ; `unCoupEstNoteAuJournal`
  (ligne `STUN` quand il étourdit).
- [ ] **Step 2 :** implémenter (aléa injectable `RandomSource` pour les essais).
- [ ] **Step 3 :** verts sans puis avec le pack ; mutation vue rouge : plancher retiré.
- [ ] **Step 4 :** commit « feat(police): matraque qui étourdit sans mettre hors de combat ».

**Estimation :** 3 à 4 h.

### Task 4: Menottes, clé, reddition, délai et se débattre (serveur)

**Files :**
- Create : `police/Restraint.java` (état persistant), `police/RestraintService.java`, `police/HandcuffsItem.java`,
  `police/HandcuffKeyItem.java`, `police/SurrenderRequests.java`, recettes (menottes : lingots et pépites de fer, chaîne ;
  clé : pépites de fer)
- Modify : `police/RestraintRules.java` (chance de se débattre, délai), `police/PoliceRestraints.java` (niveau
  `CUFFED`), `police/PoliceCommands.java` (`/police surrender <code>`), `OneForAllSurvival.java`, `lang/*.json`
- Test : `RestraintTest`, `RestraintRulesTest` ; GameTests `MenottesGameTests` (`police_menottes`),
  `MenottesTempsGameTests` (`police_menottes_temps`)

**Interfaces :**
- Produces :
  - `record Restraint(UUID by, String byName, long connectedMillis, ItemStack cuffs, long since)` ;
    `Restraint.read(Player) : Optional<Restraint>`, `write(Player, @Nullable Restraint)` (sous
    `PERSISTED_NBT_TAG`, clé `oneforallsurvival_restraint`).
  - `RestraintService.cuff(ServerPlayer police, ServerPlayer target, InteractionHand hand) : Outcome` avec `enum Outcome
    { DONE, NOT_ALLOWED, TOO_FAR, ALREADY, STANDING, ASKED }` (`STANDING` : ni étourdi ni rendu ; `ASKED` : demande de
    reddition envoyée) ; `release(ServerPlayer target, Reason reason, @Nullable ServerPlayer by) : boolean` avec
    `enum Reason { KEY, STRUGGLE, TIMEOUT, DEATH, STAFF }` ; `tick(MinecraftServer)` (toutes les 20 tics, écart plafonné
    à 60 s comme `RoleTimeTracker`) ; `struggle(ServerPlayer, boolean holding)` ; `onLoggedIn`, `onLoggedOut`, `onDeath`.
  - `RestraintRules.strugglePercent(long connectedMillis) : double` ; `RestraintRules.timedOut(long connectedMillis,
    int timeoutMinutes) : boolean`.
  - `SurrenderRequests.ask(ServerPlayer police, ServerPlayer target, long tick) : String code` ;
    `accept(ServerPlayer target, String code, long tick) : Optional<UUID policeId>`.

- [ ] **Step 1 : tests rouges.** JUnit : `strugglePercent` (0 min → 0,5 ; 10 min → 5,5 ; 60 min → 10) ; `timedOut` à
  29:59 faux, 30:00 vrai ; aller-retour NBT de `Restraint` (pile renommée gardée). GameTests `police_menottes` :
  - `onNeMenottePasUnJoueurDeboutQuiNeSEstPasRendu` (§7 du cahier : `STANDING` → `ASKED`, rien posé, les menottes restent
    en main).
  - `unEtourdiSeMenotte` et `unJoueurQuiSeRendSeMenotte` (code accepté à 30 s moins un tic ; refusé après, ou par un
    autre joueur que la cible).
  - `unMenotteNeSeSertDeRien` (Review Focus 3 : jet, échange de mains, pomme, bourse, `/trade`, coffre, téléphone, pose,
    casse ; chaque objet dans sa case à la fin).
  - `laCleRendLesMenottesAQuiLaTient` et `nimporteQuiPeutSeServirDeLaCle`.
  - `seDebattreFinitParLibererAvecUnAleaInjecte`.
  - `laMortLibereEtLesMenottesTombent`.
  - `lesMenottesDUnCitoyenNeFontRien`.
  GameTests `police_menottes_temps` (horloge des échantillons injectée) :
  - `leDelaiSeCompteEnTempsConnecteEtSurvitALaRelecture` (Review Focus 2 : 20 min, départ, 2 h hors ligne, retour :
    toujours menotté à 20 min ; 10 min de plus : libéré, menottes au sol à ses pieds ; écrit et relu par
    `SauvegardeDEssai`).
  - `seDeconnecterMenotteNeLiberePas`.
  - `chaqueLiberationLaisseSaLigne` (casier et journal : `UNCUFF_*` selon la cause).
- [ ] **Step 2 :** implémenter ; message à la cible « Vous êtes menotté par %s. Maintenez [%s] pour vous débattre. »,
  au policier « %s est menotté. » (nom visible, question 4) ; avis de libération aux deux s'ils sont connectés.
- [ ] **Step 3 :** verts ; mutations vues rouges : compte qui avance hors ligne ; reddition acceptée par un autre
  joueur ; jet refusé sans rendre.
- [ ] **Step 4 :** commit « feat(police): menottes, reddition, clé et délai en temps connecté ».

**Estimation :** 5 à 7 h.

### Task 5: Client : état, sprint, touche « se débattre », protocole 20

**Files :**
- Create : `police/RestraintStatePacket.java` (51, serveur → client : menotté, compte connecté, escorté par),
  `police/StrugglePacket.java` (52, client → serveur : maintenue ou relâchée), `police/client/RestraintClient.java`
  (bandeau, sprint coupé, touche), `police/client/PoliceKeys.java`
- Modify : `bench/BenchNetwork.java` (`PROTOCOL = "20"`, `ID_RESTRAINT_STATE = 51`, `ID_STRUGGLE = 52`, javadoc de
  l'historique), `lang/*.json` (`key.oneforallsurvival.struggle`, catégorie des touches)
- Test : `RestraintStatePacketTest`, `StrugglePacketTest` ; GameTest `PoliceReseauGameTests.unClientEn19EstRefuse`

- [ ] **Step 1 : tests rouges.** JUnit : aller-retour des deux paquets, bornes à la construction, `toString` sans UUID.
- [ ] **Step 2 :** implémenter ; le client ne décide rien : il affiche et envoie l'état de la touche (le serveur ignore
  une touche « maintenue » d'un joueur non menotté et la relâche s'il ne reçoit rien pendant 2 s). Bandeau en haut :
  « Menotté — maintenez [X] pour vous débattre » ; lisible à 1280 × 720 et à l'échelle d'interface 4 (leçon du
  2026-11-20 sur l'échelle réelle).
- [ ] **Step 3 :** verts ; captures du bandeau regardées dans un vrai client (lancement sous le verrou, une seule JVM).
- [ ] **Step 4 :** commit « feat(police): état de contrainte chez le client et touche pour se débattre (protocole 20) ».

**Estimation :** 2 à 3 h.

### Task 6: Escorte

**Files :**
- Create : `police/EscortService.java`, `police/EscortRules.java`
- Modify : `police/RestraintService.java` (fin d'escorte à la libération), `police/PoliceRestraints.java` (clic droit
  main vide d'un policier sur un menotté), `lang/*.json`
- Test : `EscortRulesTest` ; GameTests `EscorteGameTests` (lot `police_escorte`, espace fermé)

**Interfaces :**
- Produces : `EscortService.toggle(ServerPlayer police, ServerPlayer cuffed) : Outcome` (`STARTED`, `STOPPED`,
  `NOT_ALLOWED`, `NOT_CUFFED`, `BUSY` si le policier escorte déjà quelqu'un ou si le menotté l'est déjà) ;
  `tick(MinecraftServer)` ; `escortOf(UUID police) : Optional<UUID>` ; `EscortRules.step(double distance, int
  ticksBlocked) : Move` avec `enum Move { NONE, PULL, SNAP }`.

- [ ] **Step 1 : tests rouges.** JUnit : `step` (2,9 → `NONE`, 3,1 → `PULL`, 10,5 et 40 tics bloqué → `SNAP`).
  GameTests : `unSeulEscorteParPolicier` ; `lEscorteSuitEtSeReplace` (policier téléporté à 20 blocs : le menotté est
  replacé à moins de 3 blocs en 3 s) ; `lEscorteSArreteSiLePolicierPartMeurtOuPerdLeRole` ; `changerDeDimensionReplace` ;
  `escorteNoteeAuCasierEtAuJournal`.
- [ ] **Step 2 :** implémenter selon F3 ; replacement sur une case sûre (sol plein, deux blocs d'air) près du policier,
  jamais dans un mur.
- [ ] **Step 3 :** verts ; mutation vue rouge : escorte qui survit à la déconnexion du policier.
- [ ] **Step 4 :** commit « feat(police): escorte d'un menotté ».

**Estimation :** 3 à 4 h.

### Task 7: Sac de preuves et chaîne de garde

**Files :**
- Create : `police/EvidenceBagItem.java`, `police/EvidenceBag.java` (lecture et écriture du NBT, règles pures), recette
  du sac vide (papier, ficelle)
- Modify : `police/PoliceRegistry.java`, `lang/*.json`, modèles (`evidence_bag`, état scellé et descellé par
  `ItemProperties`)
- Test : `EvidenceBagTest` ; GameTests `SacGameTests` (lot `police_sac`)

**Interfaces :**
- Produces : `record EvidenceBag.Custody(UUID holder, String name, long time)` ; `EvidenceBag.seal(ItemStack bag,
  ItemStack content, ServerPlayer police, String caseNumber, long now) : ItemStack` ; `EvidenceBag.unseal(ItemStack bag,
  ServerPlayer by, long now) : ItemStack content` ; `EvidenceBag.noteHolder(ItemStack bag, Player holder, long now) :
  boolean` (vrai si la chaîne a changé) ; `isSealed`, `isUnsealed`, `unsealedByOutsider(ItemStack) : boolean` ;
  `custody(ItemStack) : List<Custody>`.

- [ ] **Step 1 : tests rouges.** JUnit : chaîne bornée à 32 (le scelleur gardé, les plus anciennes ensuite retirées) ;
  le même porteur deux fois de suite ne fait qu'une entrée ; un sac descellé ne se rescelle pas. GameTests :
  `unSacDescelleLeReste` (§7 du cahier : desceller, remettre en main, tenter de sceller : refusé) ;
  `descelleParUnCitoyenSeVoitEnRouge` ; `laChaineNoteChaquePorteur` (policier → coffre → citoyen : deux entrées, le
  coffre n'en fait pas, F7) ; `scellerALaMainEstReserve` ; `pasDArgentNiDeSacDansUnSac` ; `descellerRendLObjetOuLeLaisseAuxPieds`.
- [ ] **Step 2 :** implémenter ; infobulle : numéro, contenu, scellé par, les 5 derniers porteurs, « Descellé par %s le
  %s » (rouge si ce n'est pas un policier au moment du geste).
- [ ] **Step 3 :** verts ; mutation vue rouge : `noteHolder` qui ajoute à chaque tic.
- [ ] **Step 4 :** commit « feat(police): sac de preuves scellé et chaîne de garde ».

**Estimation :** 3 à 4 h.

### Task 8: Fouille et confiscation

**Files :**
- Create : `police/SearchMenu.java` (copie de 41 cases, `clickMenuButton(player, slot)`), `police/SearchService.java`,
  `police/client/SearchScreen.java`
- Modify : `police/PoliceRegistry.java` (type de menu), `police/PoliceRestraints.java` (clic droit accroupi main vide),
  `lang/*.json`
- Test : GameTests `FouilleGameTests` (lot `police_fouille`)

**Interfaces :**
- Consumes : `PoliceRegistry.EVIDENCE_BAG`, `EvidenceBag.seal` (tâche 7), `CriminalRecords.nextCaseNumber` (tâche 1).
- Produces : `SearchService.open(ServerPlayer police, ServerPlayer target) : Outcome` (`OPENED`, `NOT_ALLOWED`,
  `TOO_FAR`, `NOT_CUFFED`) ; `SearchService.confiscate(ServerPlayer police, UUID target, int slot, ItemStack seen) :
  Outcome` (`DONE`, `CHANGED`, `GONE`, `FULL`, `MONEY`) ; la copie se rafraîchit chaque seconde et à chaque confiscation.

- [ ] **Step 1 : GameTests rouges.**
  - `laFouilleNeDonneRienATenir` (tout clic de la copie, y compris `QUICK_MOVE`, `SWAP`, `CLONE`, `THROW`, glisser, en
    survie et en créatif : rien ne bouge chez la cible ni chez le policier).
  - `confisquerMetLObjetDansUnSacScelle` (la pile quitte la case, un sac scellé avec elle arrive chez le policier,
    numéro d'affaire, casier : « Fouille » et « Confiscation : 3 × Lingot de fer — sac 2026-0001 »).
  - `confisquerUnObjetQuiABougeNeDupliquePas` (Review Focus 1 : la cible a jeté, mangé ou déplacé l'objet → `CHANGED`,
    rien de créé ; total des objets compté avant et après).
  - `policierPleinRienNeBouge` (`FULL`).
  - `largentNeVaPasAuSac` (pièce, bourse : `MONEY`, question 5).
  - `laCibleQuiPartFermeLaFouille` (`GONE`, écran fermé).
  - `deuxPoliciersSurLaMemeCible` (une seule confiscation réussit pour le même objet).
- [ ] **Step 2 :** implémenter ; titre de l'écran : nom visible de la cible (« Inconnu masqué » si masquée) ; distance
  relue à chaque geste.
- [ ] **Step 3 :** verts ; mutation vue rouge : confiscation sans comparer la case à la copie.
- [ ] **Step 4 :** commit « feat(police): fouille en lecture seule et confiscation sous scellé ».

**Estimation :** 4 à 5 h.

### Task 9: Casier : lecture, notes, extrait, effacement

**Files :**
- Modify : `police/PoliceCommands.java` (`/police record <joueur> [page]`, `/police note <joueur> <texte>`,
  `/police extract <joueur>` au rôle ; `/police erase <joueur> <n°>` au niveau 2), `police/CriminalRecords.java`
  (règle du masqué), `lang/*.json`
- Test : GameTests `CasierGameTests` (lot `police_casier`), `PoliceSocleGameTests.chaqueGesteLaisseUneLigneAuJournal`

**Interfaces :**
- Produces : `CriminalRecords.noteAbout(ServerPlayer target, PoliceAction, ServerPlayer author, String text) :
  boolean` (faux, sans rien écrire, si la cible est masquée au moment du geste ; question 4) ; `PoliceCommands.extract(…)
  : ItemStack` (livre écrit : pages de 14 lignes au plus, plus récentes d'abord, borné à 50 pages).

- [ ] **Step 1 : GameTests rouges.** `seulsLesPoliciersLisentLeCasier` (citoyen refusé, lecture notée au journal) ;
  `uneNoteEntreAvecSonAuteur` ; `lExtraitEstUnLivreLisible` (titre, auteur « Police », lignes attendues) ;
  `seuleLEquipeEfface` ; `unMasqueNEntrePasAuCasier` (Review Focus 5) ; `lesNomsDesAbsentsSeLisent` (profil hors
  ligne) ; `chaqueGesteLaisseUneLigneAuJournal` (Review Focus 4 : pour chaque `PoliceAction` réussie des tâches 3 à 9,
  une ligne cherchée par son contenu, jamais par le compte).
- [ ] **Step 2 :** implémenter ; texte libre nettoyé comme les messages du téléphone (`MessageRules.clean`, 200
  caractères).
- [ ] **Step 3 :** verts ; mutation vue rouge : ligne écrite au casier d'un masqué.
- [ ] **Step 4 :** commit « feat(police): casier lu par la police, notes, extrait et effacement par l'équipe ».

**Estimation :** 2 à 3 h.

### Task 10: Visuels finaux

**Files :**
- Create : textures et modèles de `handcuffs`, `handcuff_key`, `police_baton` (en main : modèle tenu), `evidence_bag`
  (vide, scellé, descellé), icône de l'effet `stunned` ; fond de l'écran de fouille (`SearchScreen`) dans les couleurs
  du métier (bleu nuit, gris acier, accent jaune), sans toucher à la disposition commune
- Modify : `police/client/SearchScreen.java`, `lang/*.json` (noms et infobulles relus)

- [ ] **Step 1 :** dessiner (style bricolage et récupération : menottes de chaîne et de fer martelé, matraque de bois
  cerclé, sac kraft à bande jaune) ; chaque objet capturé en main, dans l'inventaire, au sol et sur un cadre.
- [ ] **Step 2 :** captures regardées à 1280 × 720 et à l'échelle 4 ; écran de fouille avec un inventaire plein et
  vide, cible masquée.
- [ ] **Step 3 :** commit « art(police): visuels des menottes, de la clé, de la matraque et du sac de preuves ».

**Estimation :** 3 à 4 h.

### Task 11: Essais réels : banc à deux clients et bout en bout avec le pack

**Files :**
- Modify : `src/devcontent/.../TelephoneShots.java` (mode `duo-police`), `TelephoneBilan.java` (`attendues`, drapeaux
  `[A-Za-z0-9_]` seulement, leçon du 2026-12-03), `RelevesBanc.java`, une commande de relevé `e2epolice` (état de
  contrainte, casier, journal, sacs) ; `E2eClient.java` + `E2ePolice.java` + `E2ePoliceServeur.java` (étape placée
  avant celles qui doivent finir juste avant l'arrêt, leçon du 2026-11-11)

**Scénario du banc** (A = Robin, policier ; B = Maelle, citoyenne ; chaque attente de l'autre par drapeau, jamais par
un délai ; chaque relevé lu au serveur) :
1. A frappe B à la matraque (vrais clics) jusqu'à l'étourdir ; B ne peut ni frapper ni manger (relevé).
2. A menotte B (vrai clic) ; bandeau vu chez B ; B tente Q, F, un coffre : rien ne part (relevé de l'inventaire).
3. A escorte B sur 30 blocs, B reste à moins de 3 blocs (relevé des positions) ; A relâche.
4. A fouille B, confisque une pile (vrai clic) ; sac scellé chez A ; casier de B : « Fouille », « Confiscation ».
5. B se déconnecte puis revient : toujours menotté, compte connecté inchangé (relevé avant et après).
6. B maintient la touche jusqu'à se libérer (aléa forcé par la commande d'essai) ; menottes au sol.
7. A remenotte (B se rend par le lien du chat), puis libère à la clé ; casier et journal relus : une ligne par étape.

- [ ] **Step 1 :** écrire le mode, la commande de relevé et l'étape d'E2E ; compiler les trois jeux de sources.
- [ ] **Step 2 :** lancer le banc sous le verrou (`deux-clients.ps1 -Mode duo-police -MaxMinutes` au plus près de la
  durée annoncée), heure de fin annoncée et rappel programmé ; lire `guet.log` et la ligne « bilan », jamais le seul
  code de sortie ; F3 et F5 confirmés ici si la tâche 0 les a laissés à l'essai réel.
- [ ] **Step 3 :** E2E sur serveur dédié avec le pack : étape seule (monde neuf) + relance (menotté relu après l'arrêt,
  compte figé), puis passage complet + relance ; matraque relue sous First Aid. Résultats copiés tels quels dans
  `lot-p1.md` ; commit.

**Estimation :** 5 à 8 h.

### Task 12: Vérification, wiki, liste d'essais (sans export)

**Files :**
- Modify : `docs/verifications/lot-p1.md`, `docs/a-tester-par-killian.md` (section « Police (lot P1) »), `wiki/`
  (chapitre de la police : interpeller, menottes et se débattre, escorte, fouille, sac de preuves, casier ; commandes de
  l'équipe ; ce qui manque encore : établi, taser, amendes, cellule), `tasks/todo.md`,
  `.superpowers/sdd/2026-12-05-lot-policier-1/questions.md` (réponses reçues)

- [ ] **Step 1 :** JUnit complet avec `--rerun` ; GameTests complets sans puis avec le pack ; banc et E2E de la tâche 11
  cités.
- [ ] **Step 2 :** wiki selon `docs/wiki-instructions.md` **en entier** : captures neuves, chaque chiffre relu dans
  `PoliceConfig` (30 min, 0,5 %, 10 %, 4 s, 2 points…), relecture par un autre agent en lecture seule avant de pousser.
- [ ] **Step 3 :** `lot-p1.md` : tests (comptes, lots, mutations vues rouges), banc, E2E, captures, choix et réponses
  de Killian, « Non prouvé et limites » (au moins : état à terre absent jusqu'à P5, établi absent jusqu'à P2, équilibrage
  non vécu, Mac, jar de production). **Pas d'export de jar.** Commit et push.

**Estimation :** 3 à 5 h.

## Estimation totale

| Tâche | Heures d'agent (bas–haut) |
|---|---|
| 0 Preuves préalables | 2–3 |
| 1 Socle, journal, casier, recettes | 3–4 |
| 2 Étourdi et contraintes | 3–4 |
| 3 Matraque | 3–4 |
| 4 Menottes (serveur) | 5–7 |
| 5 Client et protocole 20 | 2–3 |
| 6 Escorte | 3–4 |
| 7 Sac de preuves | 3–4 |
| 8 Fouille et confiscation | 4–5 |
| 9 Casier | 2–3 |
| 10 Visuels | 3–4 |
| 11 Banc et E2E | 5–8 |
| 12 Vérification, wiki | 3–5 |
| **Total** | **41–58 h** |

Sans l'attente du verrou Minecraft ni les tours de revue ; la tâche 11 dépasse sa fourchette haute dès qu'un essai
réel révèle un défaut de banc (constat des lots T3 à T6). **Ordre** : après la tâche 4 de T6 (protocole 17 posé) ; si
T6 n'est pas fini, la tâche 5 attend ou prend le numéro suivant celui que T6 aura laissé.

## Ce qui reste hors de ce lot

- Établi de policier et établi par métier (P2) ; taser, contraventions, cellule (P3) ; serrures, crochetage, mandat,
  bande, avis de recherche (P4) ; tout ce qui touche l'état à terre, le sang et le constat (P5) ; alerte avec repère,
  sifflet, alarmes, enregistreur (P6).
- Le garde-fou « sauf si le joueur est en cellule » des menottes : avec la cellule (P3).
- Un écran de casier dans le téléphone ou un bureau de police : non demandé par le cahier ; les commandes suffisent.
