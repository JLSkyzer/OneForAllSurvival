# Lot M1 : Premiers gestes et blessé, plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development to implement this plan
> task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**But :** le monde ne tue plus. Un dégât de mob, de chute, de feu, de lave, de noyade ou d'asphyxie qui serait mortel
s'arrête au **plancher des blessés** : le joueur reste en vie, **blessé** (lenteur, minage plus lent, pas de sprint,
souffle court), et doit se faire soigner. Tout le monde peut faire les **premiers gestes** (bandage de fortune,
pansements, trousse), sur soi ou sur un autre joueur accroupi, en choisissant la partie du corps ; seul le **médecin**
soigne vraiment (seringues, morphine, adrénaline, antidote…), sur soi comme sur autrui. Le vide et `/kill` tuent encore ;
un autre joueur tue encore, jusqu'au lot de l'état « à terre » (M2).

**Architecture :** un paquet neuf `dev.oneforallsurvival.medical`. First Aid devient une dépendance obligatoire : toute
lecture et écriture des parties du corps passe par un seul adaptateur (`FirstAidBody`), les règles chiffrées sont pures
(`WoundFloor`, `CareRules`, testées en JUnit). Le plancher se pose dans `FirstAidLivingDamageEvent`, sur le modèle vivant
que First Aid juge juste après (fait E1). Les soins des objets de Medical Remedies et du mod passent par **un seul chemin**
du serveur (`TreatmentService`) et **un seul écran** (`CareScreen`), pour soi et pour autrui ; les objets de First Aid
gardent leur propre écran sur soi. Ce que fait chaque objet (niveau, soin, durée, plafond, effets) vit en données
(`data/<ns>/medical_items/*.json` et deux tags d'objets), rechargeable par `/reload`. `RoleGate` est généralisé à tout
rôle, une fois pour toutes (le médecin et l'agriculteur en ont besoin).

**Tech Stack :** Forge 47.4.28, Java 17, First Aid 1.20.1-1.1 (fichier CurseForge 5531834), Medical Remedies **1.3.0.0**
(`marbledsfirstaid`, fichier CurseForge 9506080, version du pack de référence ; le développement jouait la 1.2.1.0
jusqu'à la tâche 1 : [vérification, tâche 0](../../../verifications/lot-m1.md)), Hospitals 4.0.0, JUnit, GameTests (sans puis avec le pack), banc à deux vrais clients
(`tools/minecraft/deux-clients.ps1`), E2E sur serveur dédié avec le pack (`runServer` + `runE2eClient -PwithPack`).

**Spec :** [le métier de médecin](../../specs/archive/2026-11-08-metier-medecin-design.md), version révisée le 2026-12-03 :
§1 (critère de réussite), §2 (échecs à éviter : « une blessure ou un dégât du monde qui tue directement », « un citoyen
qui regarde quelqu'un saigner sans rien pouvoir faire »), §3 (points à vérifier au premier lot), §4 (deux niveaux de
soin, actions réservées, `RoleGate` généralisé), features **33** (pansements ciblés), **35** (nos dégâts répartis),
**38 A** (blessé au lieu de mort), **38 bis** (bandage de fortune), §8 (GameTests et scénario d'acceptation du blessé),
§9 (décisions des 2026-11-11 et 2026-12-03), §10 (« À vérifier au lot M2 », avancé ici).

**Base :** le lot 5 (clôture : tête et torse gardent un point sous First Aid, `FenceRules.damageForLimbs`,
[vérification](../../../verifications/lot-5.md)), l'établi (lot 1 : `BenchCatalog`), les rôles (lot 0 : `RoleBook`,
`RoleTeams`), le Bien-être (lot 6 : modèle d'un effet du mod, `WellBeingEffect`, `WellBeing.onBreakSpeed`), les tables
en données rechargeables (E4 : `MobCoinTables`).

## Découpage du cahier en lots

Le §6 du cahier met en M1 les rôles généralisés, la paillasse, le nettoyage du pack, 33, 35 et 49. C'est trop pour un
lot : la paillasse seule impose de rendre l'établi d'ingénieur multiple (`BenchCatalog` est un singleton,
`BenchNetwork`, `WorkshopSavedData`, `BenchJeiPlugin`, `EngineerBenchScreen` ; ces classes et `BenchTheme`, qui
habille aussi les autres écrans du mod, sont citées dans 69 fichiers au relevé du 05/12), avec un habillage complet. Et les décisions du 2026-12-03 (le monde ne tue plus, bandage pour tous) donnent le
gain le plus visible pour les joueurs. Découpage proposé (**question Q1** à Killian) :

| Lot | Contenu | Ce qu'il prouve |
|---|---|---|
| **M1 (ce plan)** | First Aid obligatoire, `RoleGate` généralisé, deux niveaux de soin ; 33, 38 bis, 38 A, 35 (clôture) | Le monde ne tue plus ; tout le monde a un premier geste ; seul le médecin soigne vraiment |
| M2 | 38 B (à terre par un joueur, relevage seul en 5 minutes, achever), 39, 40, 45 | Un joueur mis à terre est secouru ou se relève |
| M3 | Établi par métier et paillasse (recettes retirées, alambic, `create:mixing`, décor d'Hospitals rendu à la table), groupe sanguin neutralisé, nettoyage du pack (§7) ; 49 | Le médecin fabrique, et chaque soin laisse une trace |
| M4 | 36, 37, 43, 34 | Les blessures durent et demandent un suivi |
| M5 | Coffret électrique ; 42, 41, 47, 46 | L'hôpital dépend du courant de l'ingénieur |
| M6 | 44, 48 | L'hôpital soigne et produit dans la durée |

Conséquences acceptées jusqu'à M3 : les objets de soin restent fabricables sur la table par tous (leur **usage** est
réservé dès M1) ; le dossier médical (49) n'existe pas encore. Jusqu'à M4 : « arrête un saignement léger » (38 bis) est
sans objet, aucun saignement n'existe.

## Ce qui existe déjà (relu dans le code le 05/12/2026)

| Pièce | Où | État |
|---|---|---|
| Rôle Médecin | `RoleBook` (rôle codé en dur `medecin`, « Médecin », rouge) | livré (lot 0) ; aucune constante `DOCTOR_ROLE_ID` |
| Réserve de rôle | `RoleGate` : `isEngineer`, `canDoEngineerWork` (niveau 2 ou ingénieur), `requireEngineer` + clé `message.oneforallsurvival.engineer_only`, `isMayor`, `canDoMayorWork` | **ingénieur et maire seulement** |
| Rôle vu par le client | `RoleTeams` : équipe de scoreboard `ofas_<rôle>` (maire : `ofas.maire`, préfixe double) | livré |
| First Aid | `build.gradle` : `compileOnly` (ligne 700) et `runtimeOnly` dans le bloc du pack (ligne 757) ; absent de `mods.toml` ; une seule classe le nomme, `fence/FirstAidLimbs`, derrière `ModList.isLoaded("firstaid")` | facultatif |
| Medical Remedies, Hospitals | `runtimeOnly` dans le bloc du pack (lignes 755-756) ; jamais nommés dans le code | pack seulement |
| Clôture sous First Aid | `ElectrifierBlockEntity.shock` : `FenceRules.damageForLimbs` garde 1 point à la tête et au torse (`LIMB_MARGIN`), sauf `lethalForPlayers` ; type de dégâts `oneforallsurvival:electric_fence` (seul type du mod), tag `minecraft:bypasses_armor` | livré (lot 5) ; aucune répartition First Aid |
| Effet du mod | `town/WellBeingEffect` (modificateur de vitesse lu en config), `WellBeing.onBreakSpeed` | modèle à copier |
| Table en données | `economy/loot/MobCoinTables` (`SimpleJsonResourceReloadListener`, table précédente gardée si invalide) | modèle à copier |
| Recettes du mod | `BenchCatalog` : `oneforallsurvival` est un mod géré ; une recette de table d'un objet du mod part à l'établi d'ingénieur sauf `ALWAYS_ON_TABLE`, `tableAllowedItems` ou tag `oneforallsurvival:table_only` | livré |
| Canal réseau | `BenchNetwork` (`PROTOCOL = "16"` au 05/12 ; le lot T6, tâche 4, le passe à `"17"`) | à monter d'un cran |
| Joueurs d'essai | `JoueurDeTest` (devcontent) ; objets d'essai du devcontent (`DevBlocks`, `oneforallsurvival:test_*`) | livré |
| Urgences au 15 | téléphone (lot T3) : chaque médecin connecté reçoit l'alerte | livré ; le cahier ne veut **aucune** alerte automatique pour un blessé |

## Global Constraints

- Textes joueurs en français avec accents (`fr_fr` et `en_us`) ; jamais « SolarTown ». Le serveur fait foi : l'écran
  n'affiche que ce que le serveur envoie, et chaque geste est revérifié au serveur (objet encore en main, même pile,
  patient à portée et visible, rôle).
- **Aucune mort par le monde** hors des types du tag `oneforallsurvival:always_lethal` (départ : `minecraft:out_of_world`,
  `minecraft:generic_kill`) et des dégâts causés par un vrai joueur (inchangés jusqu'à M2). Toute règle chiffrée
  (plancher, plafond, durée) est une fonction pure testée à ses bornes ; l'adaptateur First Aid ne décide rien.
- First Aid : toute lecture ou écriture des parties passe par `medical/FirstAidBody` ; après une écriture,
  `scheduleResync()` du modèle. On ne modifie aucun des trois mods (événements Forge, API de First Aid, données).
- Objets et tags : entrées de Medical Remedies et d'Hospitals en `"required": false` (le mod se charge sans eux).
- Droits : une règle refuse un `FakePlayer` en première ligne (leçon du 2026-11-20) ; le contournement de l'équipe est
  `hasPermissions(2)`, comme pour l'ingénieur ; un refus envoie un message clair, une seule fois par geste.
- Un objet de soin n'est consommé **qu'à la fin** d'un soin réussi ; un soin interrompu ne consomme rien et ne soigne
  rien. Une pile change de main ou de case : le soin s'interrompt.
- Paquets bornés à la construction ; `toString` des `record` qui portent un identifiant de joueur masqué ; protocole
  **une seule montée pour le lot**, à la valeur en vigueur + 1 au moment de la tâche 3 (17 si T6 n'a pas encore monté,
  18 sinon), avec un essai « client à l'ancien protocole refusé ».
- Réglages serveur dans `oneforallsurvival-medical.toml` ; un GameTest qui change un réglage a un lot à lui et le rend
  en `@AfterBatch` ; le guetteur de fichiers est neutralisé comme pour l'économie (`ConfigSansRelectureDEssai`, leçon du
  2026-12-04).
- GameTests : 8 par lot au plus ; `@AfterBatch` qui fait partir les joueurs d'essai et rend vie, effets et réglages ;
  espace fermé (pourtour + plafond) pour tout essai qui garde un joueur plusieurs secondes (leçons des 2026-11-09 et
  2026-11-10) ; départ d'un essai qui lit la vie pris quand la vie ne bouge plus (leçon du 2026-11-11) ; chaque lot
  passé **sans puis avec le pack**.
- Visuels finaux faits par Claude dans le style bricolage et récupération : texture du bandage de fortune, icône de
  l'effet « Blessé », écran de soin ; chaque état capturé et regardé.
- Lancements : verrou Minecraft du poste (`C:\Users\killi\.claude\lancement-minecraft.txt`, procédure du `CLAUDE.md`
  global, à donner à tout sous-agent qui lance), heure de fin annoncée et réveil programmé ; compiler
  `compileJava compileTestJava compileDevcontentJava` avant la prise ; aucune compilation pendant un lancement ; clients
  sur le second écran sans prise de souris ; `--args=--username=Robin` pour les captures du wiki.
- Wiki dans le même travail que le changement visible, selon [docs/wiki-instructions.md](../../wiki-instructions.md)
  lu **en entier** (chemin à donner à tout agent qui y touche).
- Commits par chemins (`git commit -F <fichier> -- <chemins>`), jamais `-A`, jamais les fichiers indexés « A » d'une
  autre session ; on travaille sur `main`. **Pas d'export de jar** sans accord de Killian.

## Review Focus

1. **Une mort par le monde qui passe encore** : chute de 60 blocs, zombie, creeper, lave, feu, noyade, asphyxie dans un
   bloc, faim, poison, wither, foudre, clôture avec `lethalForPlayers = true`, enclume, cactus, plusieurs coups dans le
   même tic : le joueur reste vivant, tête et torse au-dessus de zéro, et aucun écran de mort. Le vide et `/kill`
   tuent, un joueur aussi. Test : `BlesseGameTests` (tâche 6), lots `medecin_plancher_*`.
2. **Un plancher qui soigne ou qui dépasse** : un dégât reçu au-dessus du plancher n'est réduit que de son excédent, un
   joueur déjà sous le plancher (coup d'un joueur) ne reçoit rien de plus et ne remonte pas ; les membres non critiques
   (bras, jambes, pieds) gardent leur dégât. Tests : `WoundFloorTest` (JUnit, bornes), `unDegatAuDessusDuPlancherPasseEntier`.
3. **Soin réservé contourné** : citoyen avec une seringue sur lui-même, sur autrui, sur un animal (ouvert à tous :
   Medical Remedies garde la main), par un `FakePlayer` (déployeur), en créatif, par un paquet forgé (autre pile, autre
   patient, patient à 20 blocs ou derrière un mur) : refusé et rien de consommé. Test : `SoinsReservesGameTests` (tâche 2).
4. **Objet consommé sans soin ou soin sans objet** : soin interrompu (bouger, être frappé, changer de case, se
   déconnecter, patient qui part), deux soins lancés en même temps, deux soignants sur un même patient, inventaire
   plein : la pile ne baisse que d'un, à la fin, et la partie ne monte qu'une fois. Test : `SoinsGameTests` (tâche 3).
5. **Plafond des premiers secours** : bandage de fortune ou pansement sur une partie à 49 %, 50 %, 100 % ; pansement de
   First Aid sur soi par son propre écran : jamais au-delà du plafond. Tests : `CareRulesTest`, `PlafondFirstAidGameTests`.
6. **Blessé coincé sans issue** : joueur au plancher dans la lave, sous l'eau, dans un mur (Q4 : il ne meurt pas). Test :
   `unBlesseCoinceNeMeurtPas`.

---

## Décisions de Killian déjà prises (cahier, §9)

- **2026-12-03** : le monde (mobs, chute, feu, lave, explosion, foudre, cactus, poison, **noyade et asphyxie
  comprises**) ne tue plus et ne met plus à terre : il laisse **blessé**, à un plancher de 2 cœurs (réglable) ; effets
  du blessé **légers, comme écrits** (lenteur, fatigue au travail, pas de sprint, souffle court) ; ils partent dès qu'il
  remonte au-dessus du plancher. **À terre seulement par un autre joueur** (lot M2), avec relevage seul au bout de
  **5 minutes**. Un **bandage de fortune** du mod, libre à tous, fabriqué sur la table : **1 cœur**, **plafond 50 %** de
  la partie, utilisable sur soi et sur autrui.
- **2026-12-03** : la protection de 5 minutes contre les mobs après un relevage est **supprimée** (38). Elle reste
  écrite au §9 sous les décisions du 2026-11-11 : la décision la plus récente l'emporte.
- **2026-11-11** : pas de groupe sanguin (sans objet dans ce lot : aucune transfusion avant M3).

## Réponses de Killian aux questions du lot (05/12/2026)

- **Q1** : A, premiers gestes et blessé d'abord. **Q2** : A, le plancher porte sur la barre de vie, tête et torse
  gardent un demi-cœur. **Q3** : A, un joueur tue encore jusqu'au lot M2.
- **Q4** : B, **rien de plus** (pas la recommandation) : un blessé coincé n'est jamais tué par le monde ; il nage,
  creuse, attend un joueur ou l'équipe le dépanne. Aucun réglage `stuckSeconds`.
- **Q5** : A, soins médicaux réservés au médecin, même sur soi. **Q6** : A, classement proposé (collyre et boîte de
  sparadraps pour tous ; trousse, sac et tonique au médecin ; pilules avalables par tous).

## Choix de l'auteur (cas limites, l'option la plus simple ; contestables)

- **Un seul écran pour nos soins.** Le cahier (38 bis) proposait l'écran de First Aid (`ItemHealing`). Or le paquet de
  cet écran soigne **l'expéditeur seulement** et n'accepte que les `ItemHealing` (fait E2) : il ne peut servir ni pour
  autrui ni pour les objets de Medical Remedies. Le mod a donc son écran (`CareScreen`) pour ses objets et ceux de
  Medical Remedies, sur soi et sur autrui, et pour les objets de First Aid **sur autrui**. Sur soi, le pansement et le
  plâtre de First Aid gardent l'écran de First Aid ; le plafond des premiers secours s'y applique quand même (tâche 3).
- **Medical Remedies remplacé pour les joueurs, gardé pour les animaux.** Sur un joueur (soi ou autrui), le mod annule
  l'usage de Medical Remedies et applique les valeurs de `medical_items` (relevées sur Medical Remedies en tâche 0 :
  soin, effets, durée). Sur un animal, rien ne change (cahier : « le soin des animaux reste celui de Medical Remedies »).
- **Bandage de fortune sur la table par le tag `oneforallsurvival:table_only`**, pas par `tableAllowedItems` comme le
  dit le cahier : un serveur qui a déjà son fichier `oneforallsurvival-common.toml` ne recevrait pas la nouvelle valeur
  par défaut, et l'objet partirait à l'établi d'ingénieur (fait E8). Recette : sans forme, 1 laine (tag
  `minecraft:wool`) + 1 ficelle + 1 papier → 2 bandages (aucune recette du pack ne doit déjà la prendre : vérifié en
  tâche 5).
- **Interruption d'un soin** : le soignant s'éloigne de plus de 0,5 bloc de sa position de départ, le patient de plus
  de 0,5 bloc de la sienne, l'un des deux est frappé, l'objet n'est plus la pile de départ, ou le patient sort de 3
  blocs. Durées de départ : bandage de fortune 3 s, autres d'après Medical Remedies.
- **Qui compte comme « joueur » en M1** : `source.getEntity()` est un `ServerPlayer` qui n'est pas un `FakePlayer`
  (flèche : son tireur ; TNT : celui qui l'a allumée, à confirmer F6). Un déployeur de Create, une clôture électrique,
  un piège, un loup apprivoisé, du feu ou de la lave posés par un joueur comptent comme **le monde** en M1 : ils
  laissent blessé. Le lot M2 tranchera « piège posé par un joueur » pour l'état à terre.
- **La clôture ne tue plus** : `lethalForPlayers` reste dans le fichier (aucune config cassée) mais ne fait plus mourir ;
  son commentaire le dit. Sa marge à elle (1 point de tête et de torse) reste : elle est plus stricte que le plancher.
- **Effets du blessé** (valeurs de départ, réglables) : vitesse de marche −20 %, minage −30 %, sprint impossible,
  particules de souffle tous les 2 s ; effet du mod `oneforallsurvival:wounded` sans durée (retiré par le serveur), qui
  ne soigne ni ne blesse. Le serveur recalcule l'état toutes les 20 ticks et à la connexion ; rien de nouveau n'est
  sauvegardé (l'effet l'est avec le joueur, comme le Bien-être).
- **Pilules de Medical Remedies** (`pain_pills`, `curative_pills`, `panacea_pills`) : traitées comme les pilules du
  cahier, avalables par tous (le médecin seul les fabriquera en M3) ; classement à confirmer (**Q6**).

## Faits établis à l'écriture du plan (05/12/2026, lecture des jars par `javap`, rien d'exécuté)

| # | Fait | Source | Conséquence |
|---|---|---|---|
| E1 | `FirstAidLivingDamageEvent` porte `@Cancelable`. `DamageDistribution.handleDamageTaken` le publie **après** la répartition, avec le modèle **vivant** en `getAfterDamage()` et une copie d'avant en `getBeforeDamage()` ; annulé, il recharge tout le modèle d'avant (tout le dégât disparaît) ; sinon `isDead(player)` est lu **ensuite** sur le modèle vivant, puis `CommonUtils.killPlayer` | `javap -c`, offsets 216 à 309 | Le plancher relève tête et torse du modèle vivant dans l'écouteur, sans annuler ; à prouver en jeu (F1) |
| E2 | `MessageApplyHealingItem$Handler` prend le joueur **expéditeur** du paquet et exige un `ItemHealing` ; `HealingItemApiHelperImpl.onItemRightClick` ouvre l'écran côté client (`ClientHooks.showGuiApplyHealth`) | `javap -c` | Soin d'autrui et objets de Medical Remedies : écran et paquet du mod |
| E3 | `EventHandler.onHeal` annule tout `LivingHealEvent` d'un joueur qui a un modèle, puis répartit le soin selon la config (`otherRegenMultiplier`, défaut 0,75) | `javap -c` | Le soin vanilla de Medical Remedies est réduit et réparti au hasard : mesure en F3, sans effet sur ce plan (le mod remplace ce soin) |
| E4 | Medical Remedies 1.2.1.0 : 17 classes d'objets d'usage (`AdrenalineSyringe`, `Antidote`, `Bandages`, `BandaidBox`, `Bandaid`, `CurativePills`, `Elixir`, `EyeDrops`, `FirstAidKit`, `MedicalBag`, `Medkit`, `Morphine`, `MorphineSyringe`, `PainPills`, `PanaceaPills`, `Stimpack`, `Tonic`) ; `cloth` n'a pas de classe (matériau). `BandagesItem.use` : `startUsingInstantly`, cible regardée si accroupi (`EntityUtils.getLookedAtEntity`) ; `finishUsingItem` : `Player.heal`, délai d'objet. « L'alambic » est l'**alambic vanilla** : 6 recettes `BrewingRecipeRegistry.addRecipe` dans `MarbledsFirstAid` ; 10 recettes `create_compat/*_mixing.json` | `javap`, liste du jar | Interception par `RightClickItem` ; alambic et mélangeur : M3 |
| E5 | First Aid, défauts : tête **4 points** (2 cœurs), torse 6, bras, jambes, pieds 4 ; `causeDeathHead` et `causeDeathBody` vrais ; `scaleMaxHealth` vrai. Même valeurs dans `run/saves/lostisland-essai/serverconfig/firstaid-server.toml` | `javap` de `FirstAidConfig$Server`, fichier local | **Un plancher de 2 cœurs par partie vaut la vie pleine de la tête** : Q2 |
| E6 | Répartitions et malus sont des registres de données de First Aid (`FirstAidRegistries$Keys` : `damage_distributions`, `debuffs`) ; format : `{"type": "firstaid:static", "damageTypes": [...], "algorithm": {"type": "firstaid:standard", "partMap": {...}}}` | jar de First Aid | Fichier `data/oneforallsurvival/firstaid/damage_distributions/electric_fence.json` ; chemin à prouver (F4) |
| E7 | `LivingEntity.kill()` = `hurt(damageSources().genericKill(), Float.MAX_VALUE)` ; `LocalPlayer.aiStep` n'arrête le sprint que pour la cécité, l'objet en cours d'usage ou la faim | `javap -c` du jar Forge mappé | `generic_kill` dans `always_lethal` ; « pas de sprint » demande un écouteur client (F10) |
| E8 | `BenchCatalog.stays` : seuls `ALWAYS_ON_TABLE`, `tableAllowedItems` et le tag `table_only` gardent sur la table la recette d'un objet `oneforallsurvival` | code | Bandage par le tag |
| E9 | Le seul type de dégâts du mod est `electric_fence` ; la foudre du lot 4 n'abîme que les machines (`LightningEvents.strike`) ; aucune flamme de machine en panne n'existe | code | La feature 35 se réduit à la clôture ; les autres sources auront leur répartition quand elles existeront |
| E10 | Hospitals : 87 procédures ; celles qui agissent sur un vivant : `EmptySyringeLivingEntityIsHitWithItem`, `EmptySyringeSelfsHitWithItem`, `IVKitRightclicked`, `Selfbloodcomparebagrightclick`, `BloodTypeTester*`, `Pill*ate` (44 pilules, aliments) | liste du jar | Gestes à garder par `RightClickItem` et `AttackEntityEvent` (F8) |

## Faits à prouver avant de s'appuyer dessus (tâche 0)

| # | Fait supposé | Tâches | Si faux |
|---|---|---|---|
| F1 | Relever tête et torse de `getAfterDamage()` dans `FirstAidLivingDamageEvent` évite la mort pour chute, zombie, lave, feu, noyade, `in_wall`, faim ; la vie vanilla suit le modèle ; le client reçoit le bon modèle (pas d'écran de mort, HUD de First Aid juste) | 6 | Écouteur `LivingDeathEvent` annulé + restauration des parties, ou mixin sur `CommonUtils.killPlayer` (à replanifier) |
| F2 | Réglages de First Aid **du pack de référence** (mini PC : parties, `scaleMaxHealth`, `capMaxHealth`) et lien mesuré entre somme des parties et vie vanilla (leçon du 2026-11-11 : « 12/17 de 20 ») | 6 | Conversion des cœurs en points corrigée |
| F3 | Ce que First Aid fait d'un soin vanilla de Medical Remedies (cahier §3, point 2) : montant reçu, partie touchée | 3 | Sans conséquence sur le plan (soin remplacé), consigné pour M3 |
| F4 | Une répartition dans `data/oneforallsurvival/firstaid/damage_distributions/` se charge (aucun « failed to map » au journal) et envoie le choc de clôture aux bras | 7 | Fichier rangé sous l'espace `firstaid` |
| F5 | Mettre `part.activeHealer = null` arrête un pansement de First Aid en cours, sans qu'il revienne, et `scheduleResync()` met le HUD à jour | 3 | Plafond des objets de First Aid sur soi : écran de First Aid remplacé par le nôtre (`RightClickItem` annulé des deux côtés) |
| F6 | `source.getEntity()` pour : flèche d'un joueur (le tireur), TNT allumée par un joueur, feu au briquet (rien), lave versée (rien), déployeur de Create (`FakePlayer`), loup apprivoisé (le loup) | 6 | Table « joueur ou monde » corrigée |
| F7 | Effets de chaque objet de Medical Remedies (`finishUsingItem` : soin, effets et durées, délai, durée d'usage) | 2 | Valeurs par défaut de `medical_items` |
| F8 | Gestes d'Hospitals sur un vivant : quel événement Forge les précède (clic droit d'objet, coup) et l'annulation les arrête ; groupe sanguin (`SelfbloodcomparebagrightclickProcedure`, `blood_type`) : comment le neutraliser (cahier §3, point 3, mis en œuvre en M3) | 2 | Geste réservé par un autre événement |
| F9 | Liste des GameTests et étapes d'E2E qui comptent sur la mort d'un joueur ou sur un dégât du monde mortel (`kill()`, `die(genericKill)`, `lethalForPlayers`, chute ou noyade d'un joueur d'essai) ; la dernière passe avec le pack (T5 : 1443 essais) prouve que First Aid toujours chargé ne casse rien d'autre | 1, 6 | Essais corrigés à la tâche 1 ou 6 |
| F10 | L'effet du mod est connu du client (paquet d'effets) et `setSprinting(false)` à chaque tic client empêche le sprint, touche maintenue et double appui compris | 6 | Mixin sur la condition de sprint de `LocalPlayer` |
| F11 | Un `JoueurDeTest` a le modèle de First Aid et ses dégâts passent par `FirstAidLivingDamageEvent` | 6 | Essais du plancher sur un vrai client seulement (banc) |

**Verdicts de la tâche 0 (08/12/2026, [lot-m1.md](../../../verifications/lot-m1.md)) :** F1, F5 établis côté serveur
(client et HUD : tâche 8) ; F2 : défauts de First Aid (le pack ne livre aucune config), **vie vanilla = somme des
parties × 20 / 34**, le plancher de 2 cœurs vaut 6,8 points de parties, `setHealth` ne donne pas une vie exacte sous
First Aid ; F3, F4, F6, F8, F9, F11 établis ; F10 à prouver (tâche 8) ; **F7 faux sur la version** : le pack joue
Medical Remedies 1.3.0.0 (tâche 1 : `medicalremedies_file=9506080` ; tâche 2 : valeurs de la 1.3.0.0, trois objets
neufs, Q7). Conséquences pour la tâche 6 : un GameTest qui lit la vie vanilla d'un `JoueurDeTest` appelle `doTick()`
(sinon elle reste à 20) ; l'explosion n'a blessé aucun joueur d'essai dans la sonde (cause non établie) : la prouver
par un creeper réel ou au client de la tâche 8 ; F9 : `ClotureGameTests.unJoueurFaibleNeMeurtPas` et
`unJoueurEstBlesse` deviennent toujours sautés avec First Aid obligatoire (à réécrire tâche 1 ou 7).

### Task 0: Preuves préalables (aucun code de production)

**Files :**
- Create : `docs/verifications/lot-m1.md` (section « Preuves préalables »), sondes jetables dans le devcontent
  (`SondeM1GameTests`, retirée avant le commit de la tâche)
- Lire : `DamageDistribution`, `CommonUtils`, `EventHandler`, `PlayerDamageModel`, `PartHealer` de First Aid ; les 17
  objets de Medical Remedies ; les procédures d'E10 ; `ElectrifierBlockEntity`, `FenceConfig` ; `src/devcontent`

- [x] **Step 1 :** recopier E1 à E10 dans `lot-m1.md` avec leur source, en relisant chaque offset cité.
- [x] **Step 2 :** F2 : lire `serverconfig/firstaid-server.toml` du monde du serveur de référence (mini PC, lecture
  seule) ou le demander à Killian ; mesurer dans une sonde la vie vanilla d'un joueur d'essai à parties pleines puis
  après un dégât connu.
- [x] **Step 3 :** F7, F8 : lecture par `javap -c` ; tableau objet par objet (soin, effets, durée, délai, geste
  d'Hospitals et événement qui le précède).
- [x] **Step 4 :** F9 : `grep` de `kill()`, `genericKill`, `lethalForPlayers`, `isDeadOrDying`, `LivingDeathEvent`,
  chutes et noyades de joueurs dans `src/devcontent` ; pour chaque appel, « reste mortel » ou « à corriger ».
- [x] **Step 5 :** F1, F5, F6, F11 : sonde GameTest avec le pack (verrou, `-PwithPack`), un essai par cas, journal des
  parties avant et après ; F3 et F4 dans la même passe. F10 attend le premier client de la tâche 8 : noté « à prouver ».
- [x] **Step 6 :** verdicts dans `lot-m1.md` ; corriger ce plan si un fait tombe, avant la tâche 1 ; sonde retirée.

**Preuve de sortie :** onze faits « établi » ou « faux, voici la conséquence », avec leur source.
**Estimation :** 3 à 5 h.

### Task 1: First Aid obligatoire et `RoleGate` pour tout rôle

**Files :**
- Modify : `build.gradle` (First Aid en `implementation fg.deobf(...)` hors du bloc du pack, retiré du `compileOnly` et
  du `runtimeOnly` du pack), `gradle.properties` (`medicalremedies_file=9506080`, Medical Remedies 1.3.0.0 du pack de
  référence ; SHA-1 du jar reçu à comparer à `06d2857d76fecd0742f77a1fee5def7dd54ba532`, relevé de la tâche 0), `src/main/resources/META-INF/mods.toml` (`firstaid` obligatoire, plage de la version du
  pack), `role/RoleBook.java` (`DOCTOR_ROLE_ID = "medecin"`, utilisé par `addMissingBuiltins` et `BUILTIN_IDS`),
  `role/RoleGate.java`, `lang/fr_fr.json`, `lang/en_us.json` ; les essais relevés en F9
- Test : `RoleGateTest` (JUnit, sur `RoleBook`) ; GameTest `RoleGateGameTests` (lot `medecin_roles`)

**Interfaces :**
- Produces : `RoleGate.hasRole(RoleBook, UUID, String roleId) : boolean` ; `canDoWork(ServerPlayer, String roleId) :
  boolean` (faux pour un `FakePlayer`, vrai au niveau 2 ou au bon rôle) ; `require(ServerPlayer, String roleId, String
  messageKey) : boolean` ; `isDoctor(RoleBook, UUID)`, `canDoDoctorWork(ServerPlayer)`, `requireDoctor(ServerPlayer)` +
  clé `message.oneforallsurvival.doctor_only` (« Seul un médecin sait faire ce soin. ») ; les méthodes de l'ingénieur
  délèguent à `canDoWork(…, ENGINEER_ROLE_ID)` sans changer de sens.

- [x] **Step 1 : tests rouges.** `RoleGateTest` : médecin oui, citoyen non, rôle supprimé → citoyen, rôle inconnu →
  non. GameTests : `unFauxJoueurNEstJamaisMedecin` (`FakePlayer` au nom d'un médecin), `lEquipeContourne` (niveau 2),
  `lIngenieurGardeSesDroits` (témoin : `canDoEngineerWork` inchangé pour ingénieur, citoyen, équipe).
- [x] **Step 2 :** implémenter ; First Aid obligatoire ; `FirstAidLimbs` et ses `isLoaded` restent tels quels (aucune
  régression, retrait possible plus tard).
- [x] **Step 3 :** passe complète des GameTests **sans** le pack (First Aid désormais chargé partout) puis avec le pack ;
  écarts lus un par un et corrigés selon F9 ; durée de la passe comparée à la précédente et notée.
- [x] **Step 4 :** mutation vue rouge : `canDoWork` qui accepte un `FakePlayer`. Commit « feat(m1): First Aid
  obligatoire et réserve de rôle pour tout métier ».

**Estimation :** 2 à 3 h.

### Task 2: Deux niveaux de soin, en données

**Files :**
- Create : `medical/MedicalRegistry.java` (inscriptions du paquet), `medical/MedicalConfig.java` (SERVER,
  `oneforallsurvival-medical.toml`), `medical/CareItems.java` (lecteur `SimpleJsonResourceReloadListener` de
  `medical_items`, calqué sur `MobCoinTables`), `medical/CareGate.java` (écouteurs de refus),
  `data/oneforallsurvival/tags/items/first_aid.json`, `data/oneforallsurvival/tags/items/medical_care.json`,
  `data/oneforallsurvival/medical_items/*.json` (un fichier par mod : `firstaid.json`, `marbledsfirstaid.json`,
  `hospitals.json`, `oneforallsurvival.json`)
- Modify : `OneForAllSurvival.java` (inscriptions), `lang/*.json`
- Test : `CareItemsTest` (JUnit : lecture, valeurs hors bornes refusées, fichier invalide → table précédente gardée) ;
  GameTests `SoinsReservesGameTests` (lot `medecin_reserve`), objets d'essai `oneforallsurvival:test_first_aid` et
  `test_medical` dans `DevBlocks` (devcontent), cas réels dans `PackGameTests` (avec le pack)

**Interfaces :**
- Produces : `enum CareLevel { FIRST_AID, MEDICAL }` ; `record CareItem(ResourceLocation item, CareLevel level, float
  heal, int useTicks, float capFraction, List<EffectGrant> effects, List<ResourceLocation> clears, boolean
  ownFlow)` (`ownFlow` : vrai pour les objets soignés par le chemin du mod, faux pour l'écran de First Aid sur soi) ;
  `CareItems.get(ItemStack) : Optional<CareItem>` ; `CareGate.mayUse(ServerPlayer user, CareItem) : boolean` (FakePlayer
  → non ; `FIRST_AID` → oui ; `MEDICAL` → `RoleGate.canDoDoctorWork`).
- Classement de départ (cahier §4, objets non cités : **Q6**) : `FIRST_AID` = `firstaid:bandage`, `firstaid:plaster`,
  `marbledsfirstaid:bandages`, `bandaid`, `bandaid_box`, `first_aid_kit`, `eye_drops`, `hospitals:tourniquet`,
  `oneforallsurvival:makeshift_bandage`, et (Medical Remedies 1.3.0.0, **Q7**) `splint` ; `MEDICAL` = `firstaid:morphine`, `marbledsfirstaid:morphine`,
  `morphine_syringe`, `adrenaline_syringe`, `stimpack`, `antidote`, `elixir`, `tonic`, `medkit`, `medical_bag`,
  `syringe`, `hospitals:empty_syringe`, `iv_kit`, les poches et seringues de sang, `scalpel`, `forceps`, `retractor`,
  `stethoscope`, et `marbledsfirstaid:empty_syringe` (rendue vide, sans soin). Pilules (Hospitals et Medical Remedies,
  dont `antibiotic_pills` et `vitamin_pills` de la 1.3.0.0, **Q7**) : aucun niveau, avalables par tous.

- [ ] **Step 1 : tests rouges.** `CareItemsTest`. GameTests (objets d'essai) : `unCitoyenNePiquePasSurLuiMeme`,
  `unCitoyenNePiquePasUnAutre` (accroupi + clic droit sur un joueur d'essai), `unCitoyenPoseUnPansementSurUnAutre`,
  `leMedecinPique`, `unDeployeurNePiquePas` (`FakePlayer` au nom du médecin), `soignerUnAnimalResteLibre` (le mod ne
  touche pas un clic sur une vache) ; refus : pile intacte, un seul message.
- [ ] **Step 2 :** implémenter `CareGate` : `PlayerInteractEvent.RightClickItem` (soi), `EntityInteract` (autrui, joueur
  seulement), `AttackEntityEvent` (seringue d'Hospitals qui frappe) ; annulation côté serveur, et côté client quand le
  rôle lu dans l'équipe `ofas_<rôle>` refuse (pour ne pas lancer l'animation) — le serveur reste le seul juge.
- [ ] **Step 3 :** valeurs de `marbledsfirstaid.json` recopiées du relevé F7 **de la 1.3.0.0** (tableau de
  `lot-m1.md`, pas celui de la 1.2.1.0) ; `hospitals.json` selon F8.
- [ ] **Step 4 :** avec le pack : `uneVraieSeringueEstRefuseeAuCitoyen`, `uneVraieMorphineDeFirstAidAussi`, tags chargés
  sans erreur sans Medical Remedies ni Hospitals (passe sans le pack : aucun avertissement de tag).
- [ ] **Step 5 :** mutations vues rouges : refus sur `EntityInteract` retiré ; `FakePlayer` accepté. Commit
  « feat(m1): premiers secours pour tous, soins médicaux au médecin ».

**Estimation :** 4 à 6 h.

### Task 3: Soin ciblé, côté serveur

**Files :**
- Create : `medical/FirstAidBody.java` (seul point de contact avec l'API : lire les 8 parties, soigner une partie,
  `activeHealer`, `scheduleResync`), `medical/CareRules.java` (règles pures), `medical/TreatmentService.java` (soins
  en cours, un par soignant), `medical/CarePackets.java` (ouverture, choix, avancement), inscrits à `BenchNetwork`
- Modify : `bench/BenchNetwork.java` (paquets, `PROTOCOL` + 1), `medical/CareGate.java` (ouvre le soin au lieu de
  laisser l'objet agir), `lang/*.json`, relevé de protocole du banc (`TelephoneShots`, `E2eTelephoneServeur` :
  `duo-protocole`)
- Test : `CareRulesTest` ; GameTests `SoinsGameTests` (lot `medecin_soins`), `PlafondFirstAidGameTests` (avec le pack)

**Interfaces :**
- Consumes : `CareItems.get`, `CareGate.mayUse`, `RoleGate`.
- Produces : `record PartState(EnumPlayerPart part, float current, int max)` ; `CareRules.healed(float current, int max,
  float heal, float capFraction, CareLevel) : float` (premier secours : jamais au-delà de `max × cap`, et jamais de
  baisse si la partie est déjà au-dessus ; soin médical : jusqu'à `max`) ; `CareRules.interrupted(Vec3 start, Vec3 now,
  double tolerance) : boolean` ; `TreatmentService.open(ServerPlayer healer, ServerPlayer patient, InteractionHand)` →
  paquet `CareOpen(patientId, patientName, List<PartState>, itemId, useTicks)` ;
  `choose(ServerPlayer healer, UUID patient, EnumPlayerPart)` → soin en cours ; `tick` (avancement en barre d'action,
  interruption, fin : `FirstAidBody.heal`, effets, `clears`, pile −1) ; `cancel(ServerPlayer)` (déconnexion, coup,
  changement de case). Sur soi avec un objet de First Aid à écran propre : plafond tenu à chaque tic (`activeHealer`
  retiré au plafond, F5).

- [x] **Step 1 : JUnit rouges.** `CareRulesTest` : plafond à 49 %, 50 %, 100 %, partie déjà au-dessus du plafond
  (aucune baisse), soin médical jusqu'au maximum, valeurs négatives ou NaN refusées, tolérance de mouvement aux bornes.
- [x] **Step 2 : GameTests rouges** (`medecin_soins`, espace fermé) : `unPansementSoigneLaPartieChoisie` (bras gauche
  seul monte), `leSoinNeDepassePasLePlafond`, `bougerInterromptSansConsommer`, `etreFrappeInterromptSansConsommer`,
  `changerDeCaseInterrompt`, `unPatientAVingtBlocsEstRefuse`, `unPaquetAvecUneAutrePileEstRefuse`,
  `deuxSoignantsSurUnPatient` (les deux soins finissent, chacun consomme sa pile, aucun dépassement du plafond).
- [x] **Step 3 :** implémenter ; le choix du client n'est qu'une demande : patient à moins de 3 blocs et visible
  (`hasLineOfSight`), même pile en main, rôle revérifié à la fin.
- [x] **Step 4 :** avec le pack : `unPansementDeFirstAidSurSoiSArreteAuPlafond` (F5), `unObjetDeMedicalRemediesSoigneLaPartie`
  (valeur du relevé F7, plus aucun soin vanilla réparti au hasard).
- [x] **Step 5 :** mutations vues rouges : consommation au début ; plafond lu sur la vie totale ; patient non revérifié à
  la fin. Commit « feat(m1): soin ciblé d'une partie, sur soi et sur autrui (serveur) ».

**Estimation :** 5 à 7 h.

### Task 4: Écran de soin

**Files :**
- Create : `medical/client/CareScreen.java` (silhouette des 8 parties, vie de chaque partie du patient, nom du patient,
  objet, durée ; clic sur une partie → choix ; barre d'avancement), `medical/client/CareClient.java` (réception des
  paquets), `assets/oneforallsurvival/textures/gui/care.png`
- Modify : `lang/*.json`
- Test : `CareScreenLayoutTest` (JUnit : zones cliquables des 8 parties disjointes, libellés mesurés à 320 x 240 en
  français, leçon du 2026-12-04)

- [ ] **Step 1 :** test rouge de mise en page.
- [ ] **Step 2 :** implémenter dans le thème du médecin (§4 : blanc, vert d'eau, bleu d'Hospitals, croix rouge) ; une
  partie au plafond des premiers secours est grisée avec « Déjà stabilisée » ; seul le nom du patient finit par « … ».
- [ ] **Step 3 :** captures (soi, autrui, partie grisée, soin en cours) à 1280 x 720 et 320 x 240, regardées en français.
- [ ] **Step 4 :** commit « feat(m1): écran de soin ».

**Estimation :** 4 à 6 h.

### Task 5: Bandage de fortune (38 bis)

**Files :**
- Create : `assets/oneforallsurvival/textures/item/makeshift_bandage.png`, `models/item/makeshift_bandage.json`,
  `data/oneforallsurvival/recipes/makeshift_bandage.json`
- Modify : `medical/MedicalRegistry.java` (objet, pile de 16), `data/oneforallsurvival/tags/items/table_only.json`,
  `tags/items/first_aid.json`, `medical_items/oneforallsurvival.json` (soin 2 points = 1 cœur, plafond 0,5, 60 ticks),
  `lang/*.json` (« Bandage de fortune », infobulle : « Premiers soins : 1 cœur, jamais au-delà de la moitié d'une
  partie. Accroupi + clic droit sur un blessé. »)
- Test : GameTests `BandageGameTests` (lot `medecin_bandage`), `BenchCatalogGameTests` (avec le pack)

- [x] **Step 1 : GameTests rouges.** `leBandageSeFabriqueSurLaTable` (recette présente au `RecipeManager`, absente du
  catalogue de l'établi), `leBandageRendUnCoeur`, `leBandageSArreteALaMoitie`, `unCitoyenBandeUnAutreJoueur`,
  `leBandageFaitSortirDuPlancher` (avec la tâche 6 : effets retirés au tic de recalcul suivant ; **reporté à la
  tâche 6**, step 3, l'effet du blessé n'existant pas encore).
- [x] **Step 2 :** implémenter ; vérifier au `RecipeManager` du pack qu'aucune autre recette sans forme ne prend les
  mêmes ingrédients.
- [x] **Step 3 :** texture finale (style bricolage : tissu déchiré, ficelle), capture en main et au sol, regardée.
- [x] **Step 4 :** commit « feat(m1): bandage de fortune pour tous ».

**Estimation :** 2 à 4 h.

### Task 6: Blessé au lieu de mort (38 A)

**Files :**
- Create : `medical/WoundFloor.java` (règle pure), `medical/WoundEvents.java` (écouteur de
  `FirstAidLivingDamageEvent`, recalcul de l'état, particules), `medical/WoundedEffect.java`,
  `medical/client/WoundedClient.java` (sprint coupé), `data/oneforallsurvival/tags/damage_type/always_lethal.json`,
  `assets/oneforallsurvival/textures/mob_effect/wounded.png`
- Modify : `medical/MedicalConfig.java` (`floorHearts` 2,0, `criticalLimbFloor` 1,0 point, `woundedSpeed` −0,20,
  `woundedMining` −0,30 ; aucun `stuckSeconds`, Q4), `fence/FenceConfig.java` (commentaire de `lethalForPlayers`),
  `lang/*.json` ; essais relevés en F9
- Test : `WoundFloorTest` ; GameTests `BlesseGameTests` (lots `medecin_plancher_monde`, `medecin_plancher_exceptions`,
  `medecin_blesse_effets`, `medecin_plancher_reglages`)

**Interfaces :**
- Produces (option recommandée de **Q2** ; une autre réponse ne change que `WoundFloor` et ses tests) :
  `WoundFloor.clamp(float[] before, float[] after, int[] max, int head, int body, float totalFloorPoints, float
  limbFloor) : float[]` — si la somme d'après tombe sous `totalFloorPoints`, chaque baisse de partie est réduite dans la
  même proportion pour que la somme vaille le plancher (jamais au-dessus de l'avant) ; puis tête et torse relevés à
  `limbFloor` au moins ; un joueur déjà sous le plancher ne perd plus rien et ne gagne rien.
  `WoundFloor.isWounded(float[] current, int head, int body, float totalFloorPoints, float limbFloor) : boolean`.
  `WoundEvents.isWorldDamage(DamageSource) : boolean` (faux si le type est dans `always_lethal`, ou si
  `getEntity()` est un `ServerPlayer` hors `FakePlayer`).
  Conversion des cœurs en points de First Aid : d'après F2.

- [x] **Step 1 : JUnit rouges.** `WoundFloorTest` : dégât au-dessus du plancher intact, dégât mortel ramené à la somme
  du plancher, membres non critiques gardent leur part proportionnelle, tête et torse jamais sous `limbFloor`, joueur
  déjà sous le plancher inchangé, valeurs NaN refusées, `isWounded` aux bornes (égal au plancher = blessé, un dixième
  au-dessus = non).
- [x] **Step 2 : GameTests rouges** (joueur d'essai, espace fermé) : `uneChuteDeSoixanteBlocsLaisseBlesse`,
  `unZombieNeTuePas` (dix coups), `laLaveNeTuePas`, `laNoyadeNeTuePas`, `lAsphyxieNeTuePas`, `laFaimNeTuePas`,
  `laClotureLetaleNeTuePlus` (`lethalForPlayers = true`, lot de réglages), `leVideTue`, `killTue`,
  `uneFlecheDUnJoueurTue` (M1 : inchangé), `unDeployeurNeTuePas`, `unDegatAuDessusDuPlancherPasseEntier`.
- [x] **Step 3 : GameTests rouges** (`medecin_blesse_effets`) : effets posés au plancher, absents au-dessus, retirés
  après un soin au tic de recalcul suivant (dont `leBandageFaitSortirDuPlancher`, reporté de la tâche 5 : le vrai
  bandage de fortune, `BandageGameTests.BANDAGE`), présents après déconnexion et retour au plancher (leçon du 2026-11-24 :
  partir et revenir), minage plus lent mesuré par `BreakSpeed`, vitesse de marche par l'attribut.
- [x] **Step 4 :** implémenter (écouteur en priorité `LOWEST`, pour voir le dégât après les autres mods) ; essai
  `unBlesseCoinceNeMeurtPas` (Q4 : aucune règle de mort) ; les essais de F9 corrigés.
- [x] **Step 5 :** passe complète sans puis avec le pack ; mutations vues rouges : plancher appliqué aux dégâts d'un
  joueur ; `generic_kill` retiré du tag ; plancher lu sur la tête seule ; effet non retiré au-dessus du plancher.
- [x] **Step 6 :** icône de l'effet finale, capture de l'inventaire avec l'effet, regardée. Commit « feat(m1): le monde
  ne tue plus, il laisse blessé ».

**Estimation :** 6 à 9 h.

### Task 7: Clôture répartie et choc aux bras (35)

**Files :**
- Create : `data/oneforallsurvival/firstaid/damage_distributions/electric_fence.json` (`firstaid:static`,
  `damageTypes: ["oneforallsurvival:electric_fence"]`, bras gauche et droit), chemin corrigé selon F4
- Modify : `fence/ElectrifierBlockEntity.java` (après un choc reçu par un joueur : fatigue de minage
  `shockFatigueSeconds`, défaut 5 s, 0 = rien), `fence/FenceConfig.java`, `lang/*.json`
- Test : GameTests `ClotureGameTests` (avec le pack : seuls les bras baissent ; fatigue posée, absente à 0)

- [x] **Step 1 :** tests rouges ; **Step 2 :** implémenter ; **Step 3 :** journal du chargement sans « failed to map » ;
  commit « feat(m1): le choc de la clôture touche les bras ».

**Estimation :** 1 à 2 h.

### Task 8: Essais réels

**Files :**
- Modify : `src/devcontent/.../TelephoneShots.java` ou un automate `SoinsShots` (même socle), `TelephoneBilan.java`
  (`attendues`), `RelevesBanc.java`, `E2eClient.java` (étape `soins()` placée selon la leçon du 2026-11-15 : lister ce
  que les étapes suivantes relisent), `E2eSoins.java`, `E2eSoinsServeur.java`

**Scénario d'un client** (cahier §8, « acceptation du blessé ») : tomber de 40 blocs, puis se faire frapper par un
zombie jusqu'au plancher ; constater l'effet, la lenteur, le sprint impossible (F10 : touche maintenue et double appui) ;
se soigner au bandage de fortune par l'écran (vrais clics) ; l'effet part ; chaque capture regardée.

**Banc à deux clients `duo-soins`** (A citoyen, B médecin) : A au plancher (commande de la console) ; B accroupi + clic
droit avec une seringue d'essai → écran chez B montrant les parties de A, soin de la partie choisie, A relit sa partie ;
A tente la seringue sur B → refus et message ; A pose un bandage de fortune sur B ; A bouge pendant le soin de B →
interrompu, rien de consommé. Chaque attente par drapeau, jamais par délai (leçon du 2026-12-03).

**E2E sur serveur dédié avec le pack** : un vrai joueur sans droits (désopé par la console) tombe et reste blessé, se
déconnecte au plancher, revient blessé ; relance du serveur : toujours blessé ; un objet réel de Medical Remedies refusé
au citoyen, accepté au médecin simulé.

- [ ] **Step 1 :** écrire l'automate, le mode du banc et l'étape ; compiler les trois jeux de sources.
- [ ] **Step 2 :** lancer sous le verrou (client seul, puis `deux-clients.ps1 -Mode duo-soins`, puis étape seule et
  relance, puis passage complet et relance), heure de fin annoncée et rappel programmé ; lire `guet.log` et la ligne
  « bilan », jamais le seul code.
- [ ] **Step 3 :** résultats copiés tels quels dans `lot-m1.md` ; rejouer `duo` (T4) pour la non-régression du protocole ;
  commit.

**Estimation :** 6 à 10 h.

### Task 9: Vérification, wiki, liste d'essais (sans export)

**Files :**
- Modify : `docs/verifications/lot-m1.md`, `docs/a-tester-par-killian.md` (section « Médecin (lot M1) »),
  `wiki/data/medecin.json` (cartes livrées : le métier, premiers secours et soins, soin ciblé, bandage de fortune,
  blessé ; « Lot M… » des cartes prévues renumérotés selon la réponse à Q1 ; diagrammes et intro : « à terre »
  seulement par un joueur, au lot suivant), `wiki/data/objets.json` et `recettes.json` (bandage),
  `wiki/data/electricite.json` (clôture : ne tue plus, touche les bras), `wiki/tools/visuels.json`, scènes de
  l'atelier, `docs/superpowers/specs/2026-11-08-metier-medecin-design.md` (§6 : découpage retenu, après la réponse à Q1),
  `tasks/todo.md` (section « Médecin »), `.superpowers/sdd/2026-12-05-lot-medecin-1/questions.md` (réponses reçues)

- [ ] **Step 1 :** JUnit complet avec `--rerun` (ligne `> Task :test` sans `UP-TO-DATE`) ; GameTests complets sans
  puis avec le pack ; banc et E2E de la tâche 8 cités.
- [ ] **Step 2 :** wiki selon `docs/wiki-instructions.md` **en entier** : captures neuves, chaque affirmation relue dans
  le code (plancher, effets, plafond, durées, qui peut quoi), `check_wiki`, `shoot_wiki`, relecture par un autre agent
  en lecture seule avant de pousser.
- [ ] **Step 3 :** `lot-m1.md` : tests (comptes, lots, mutations vues rouges), banc, E2E, captures, choix et réponses de
  Killian, « Non prouvé et limites » (au moins : pack complet sur le mini PC, PvP encore mortel jusqu'à M2, objets de
  soin fabricables par tous jusqu'à M3, aucun saignement jusqu'à M4, Mac). **Pas d'export de jar.** Commit et push.

**Estimation :** 3 à 5 h.

## Estimation totale

| Tâche | Heures d'agent (bas–haut) |
|---|---|
| 0 Preuves préalables | 3–5 |
| 1 First Aid obligatoire, rôles | 2–3 |
| 2 Deux niveaux de soin | 4–6 |
| 3 Soin ciblé (serveur) | 5–7 |
| 4 Écran de soin | 4–6 |
| 5 Bandage de fortune | 2–4 |
| 6 Blessé au lieu de mort | 6–9 |
| 7 Clôture répartie | 1–2 |
| 8 Essais réels | 6–10 |
| 9 Vérification, wiki | 3–5 |
| **Total** | **36–57 h** |

Sans l'attente du verrou Minecraft ni les tours de revue ; la tâche 8 dépasse sa fourchette dès qu'un essai réel révèle
un défaut de banc (constat des lots T3 à T5). Questions à Killian : `.superpowers/sdd/2026-12-05-lot-medecin-1/questions.md`
(Q1 découpage, Q2 plancher, Q3 joueurs avant M2, Q4 blessé coincé, Q5 soins médicaux sur soi, Q6 classement des
objets). Les tâches 2 à 6 ne commencent qu'après les réponses à Q2 à Q6 ; les tâches 0 et 1 servent quelle que soit la
réponse à Q1.

## Ce qui reste hors de ce lot

- État à terre par un joueur, relevage seul en 5 minutes, achever, défibrillateur, stéthoscope, convalescence : M2.
- Paillasse, retrait des recettes médicales de la table, alambic, `create:mixing`, décor d'Hospitals, villageois
  pharmacien, structure de pharmacie, téléphone d'Hospitals, groupe sanguin, dossier médical : M3.
- Saignement (et « arrête un saignement léger » du bandage), fractures, infections, pilules utiles : M4.
- Répartition First Aid des flammes de machine, de la foudre détournée, du saignement et de l'infection : quand ces
  sources existeront (fait E9).
- Retrait des `isLoaded("firstaid")` devenus toujours vrais : nettoyage à part, sans effet de jeu.
