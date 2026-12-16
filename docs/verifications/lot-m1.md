# Lot M1 (premiers gestes et blessé) : vérification

Plan : [lot M1](../superpowers/plans/archive/2026-12-05-lot-medecin-1.md). Ce document se complète à chaque tâche.

## Preuves préalables (tâche 0, 08/12/2026)

Sources : `javap -c -p` des jars déobfusqués du cache Gradle (First Aid fichier 5531834, Medical Remedies fichier
8023446, Hospitals `h2fZRbSr`, Forge `1.20.1-47.4.28_mapped_official`), le jar de Medical Remedies **du pack de
référence** (mini PC, `C:\srv\lostisland-site\pack\contenu\mods`, copié en lecture seule par `scp` puis lu par `javap`),
le code du dépôt à `128af79`, et une sonde GameTest jetable (`SondeM1GameTests`, avec le pack), retirée avant le commit.

### Fait nouveau, le plus lourd : le pack de référence n'a pas la même version de Medical Remedies

Empreintes SHA-1 relevées sur le mini PC (`Get-FileHash`) et dans le cache Gradle (`sha1sum`) :

| Mod | Pack de référence (mini PC) | Développement (`gradle.properties`) |
|---|---|---|
| First Aid | `firstaid-1.20.1-1.1.jar`, `afebe377…` | fichier 5531834, `afebe377…` : **identique** |
| Hospitals | `hospitals-4.0.0-forge-1.20.1.jar`, `46c9b9eb…` | `h2fZRbSr`, `46c9b9eb…` : **identique** |
| Medical Remedies | `marbledsfirstaid-1.20.1forge-1.3.0.0.jar`, `06d2857d…` | fichier **8023446 = 1.2.1.0**, `24316778…` : **différent** |

La 1.3.0.0 est une réécriture : paquet `com.marbledhubb.medical_remedies` (au lieu de `net.marblednull.marbledsfirstaid`),
une seule classe d'objet de soin `FirstAidItem` (réglée par un constructeur en chaîne) et `DrinkableMedicineItem` pour
les fioles, un effet `Immunité` (`ImmunityMobEffect`, liste d'effets bloqués dans `ServerConfig`), trois mixins sur les
potions, 10 recettes d'alambic (6 en 1.2.1.0), plus de recettes `create_compat` de mélangeur, et **trois objets de soin
neufs** : `splint` (attelle), `antibiotic_pills`, `vitamin_pills` (et `empty_syringe`, rendu par les seringues). Même
identifiant de mod (`marbledsfirstaid`), mêmes identifiants pour les 17 objets d'avant. Fichier CurseForge de la 1.3.0.0 :
**9506080** (`api.cfwidget.com/1185929`, source externe ; le nom de fichier et la date du 08/11/2026 concordent, la
somme du jar téléchargé par Gradle reste à comparer à `06d2857d…` à la tâche 1).

Conséquence : le tableau F7 ci-dessous est fait **sur la 1.3.0.0** (celle des joueurs) ; celui de la 1.2.1.0 est gardé
pour mémoire. Le plan est corrigé (tâche 1 : passer `medicalremedies_file` à 9506080 ; tâche 2 : trois objets de plus à
classer, question Q7 à Killian).

### E1 à E10 relus

| # | Verdict | Relecture |
|---|---|---|
| E1 | **Établi** | `DamageDistribution.handleDamageTaken` : copie NBT d'avant en 58, répartition 115 à 214, `new PlayerDamageModel` + `deserializeNBT` (copie d'avant) en 216-229, `new FirstAidLivingDamageEvent(player, modèle vivant, copie, source, reste)` en 235-247 ; constructeur : 2e argument → `afterDamageDone`, 3e → `beforeDamageDone`. `post` en 250 ; annulé (255) : `deserializeNBT` de l'avant sur le modèle vivant (259-261), retour 0 ; sinon `isDead(player)` en 299 puis `CommonUtils.killPlayer` en 309. Classe annotée `@Cancelable` (`javap -v`). |
| E2 | **Établi** | `MessageApplyHealingItem$Handler.onMessage` : `CommonUtils.checkServer(ctx)` (l'expéditeur) ; la lambda exige `instanceof ItemHealing` (offset 30) puis `createNewHealer`. `HealingItemApiHelperImpl.onItemRightClick` → `ClientHooks.showGuiApplyHealth`. |
| E3 | **Établi** | `EventHandler.onHeal` : `hasDamageModel` → `setCanceled(true)`, puis `allowOtherHealingItems` et répartition ; `otherRegenMultiplier` défaut **0,75** (`FirstAidConfig$Server`, offset 532), `naturalRegenMultiplier` 0,5. Mesure : F3. |
| E4 | **Établi pour la 1.2.1.0, dépassé** | 17 classes d'objets dans `init/firstaiditems` (`ls`, 17) ; `cloth` sans classe ; usage : `isShiftKeyDown` + `EntityUtils.getLookedAtEntity`. Le pack joue la 1.3.0.0 (ci-dessus) : 19 objets de soin. |
| E5 | **Établi** | `FirstAidConfig$Server` : Head 4, Left/Right Arm 4, Left/Right Leg 4, Left/Right Foot 4, Body 6 ; `causeDeathHead`, `causeDeathBody` vrais ; `scaleMaxHealth` vrai, `capMaxHealth` vrai. `run/saves/lostisland-essai/serverconfig/firstaid-server.toml` : mêmes valeurs. |
| E6 | **Établi** | `FirstAidRegistries$Keys` : `damage_distribution_algorithms`, `damage_distribution_targets`, `damage_distributions`, `debuff_builders`, `debuffs` (espace `firstaid`) ; exemple `data/firstaid/firstaid/damage_distributions/fall_and_floor.json` (`firstaid:standard`, `partMap` par emplacement d'armure : `"feet": ["left_foot","right_foot"]`) ; `lightning.json` met les bras sous `"chest"`. Chemin du mod : F4. |
| E7 | **Établi** | `LivingEntity.kill()` = `hurt(damageSources().genericKill(), 3.4028235E38f)` ; `LocalPlayer.aiStep` ne coupe le sprint (`setSprinting(false)`) que sur objet en usage, cécité ou faim (`hasEnoughFoodToStartSprinting`). |
| E8 | **Établi** | `BenchCatalog.stays` (ligne 222) : `ALWAYS_ON_TABLE`, `tableAllowed`, `isTableOnly`. |
| E9 | **Établi** | `src/main/resources/data/oneforallsurvival/damage_type/` : `electric_fence.json` seul. |
| E10 | **Établi** | Hospitals : 87 classes `procedures` ; gestes sur un vivant détaillés en F8. |

### Verdicts F1 à F11

| # | Verdict | Résumé |
|---|---|---|
| F1 | **Établi côté serveur** ; client à prouver (tâche 8) | Tête et torse relevés à 1 point dans l'écouteur : chute, zombie, lave, feu, noyade, `in_wall`, faim, cinq coups dans le tic : vivant, aucune `LivingDeathEvent` ; témoin sans relevage mort (rouge) ; vie vanilla 1,18 après un tic |
| F2 | **Établi** : défauts de First Aid ; vie vanilla = somme des parties × 20 / 34 | Le pack de référence ne livre aucune config (mini PC : jar seul, aucun `.toml`) ; mesures ci-dessous |
| F3 | **Établi** | `heal(4)` → 3 points (× 0,75) répartis à 1 point sur trois parties blessées ; vanilla suit au tic |
| F4 | **Établi** | `data/oneforallsurvival/firstaid/damage_distributions/*.json` se charge (aucun « failed to map ») : six chocs de 1 point tous aux bras |
| F5 | **Établi côté serveur** ; HUD à prouver (tâche 8) | `activeHealer = null` : bras gardé à 1 point 1 200 tics, guérisseur resté nul ; témoin : 1 → 4 |
| F6 | **Établi** (sonde pour le loup, `javap` pour le reste) | Flèche : le tireur ; TNT : celui qui l'a allumée ; briquet, lave : rien ; déployeur : `DeployerFakePlayer` (un `FakePlayer`) ; loup : le loup |
| F7 | **Faux sur la version** ; établi sur la 1.3.0.0 (tableau ci-dessous) | Les valeurs du plan viendraient de la 1.2.1.0 |
| F8 | **Établi** (`javap`) | Clic droit d'objet → `RightClickItem` ; coup → `AttackEntityEvent` ; groupe sanguin : capacité de joueur tirée à la connexion |
| F9 | **Établi** (`grep`, lecture) | Rien à corriger pour la mort ; deux essais de clôture deviennent morts avec First Aid obligatoire |
| F10 | **À prouver** (premier client de la tâche 8) | `LocalPlayer.aiStep` relu (E7) ; rien joué |
| F11 | **Établi** | Un `JoueurDeTest` a le modèle (34 points) et chaque dégât passe par `FirstAidLivingDamageEvent` ; il faut appeler `doTick()` pour que la vie vanilla suive |

### Sonde GameTest (F1 à F6, F11)

`SondeM1GameTests` (devcontent, jetable) et un fichier de répartition d'essai
`src/devcontent/resources/data/oneforallsurvival/firstaid/damage_distributions/sonde_m1_cloture.json`
(`oneforallsurvival:electric_fence` → `"chest": ["left_arm", "right_arm"]`), lancés par `tools/minecraft/lancer.ps1`
avec `runGameTestServer -PwithPack`, deux passes (`build/lancements-minecraft/08-200741` puis `08-201505`). Le
devcontent ne compile pas contre First Aid : tout passe par réflexion. Écouteur sur `FirstAidLivingDamageEvent` : il
journalise source, parties avant et après, et pour les joueurs « au plancher » relève tête et torse à 1 point dans
`getAfterDamage()` sans annuler. Les deux fichiers sont retirés ; rien n'est commité.

Deuxième passe : 1 479 essais lancés, **1 échec, celui de la sonde TNT** (ci-dessous) ; tous les autres GameTests du
dépôt passent avec le pack. Première passe : 3 échecs, tous de la sonde (réflexion d'une classe anonyme de First Aid,
TNT, flèche), corrigés ou remplacés par `javap`.

**F1.** Coups de 1 000 points (`lava`, `inFire`, `onFire`, `drown`, `inWall`, `starve`, `generic` ×5) ou par le vrai
chemin du jeu (`causeFallDamage(60)` : 57 points ; zombie à 1 000 d'attaque, `doHurtTarget`) : First Aid vide les huit
parties dans `getAfterDamage()` (« apres {…somme=0.0} »), la sonde relève tête et torse à 1, le joueur reste vivant,
`isDeadOrDying` faux, aucune `LivingDeathEvent`. Les dégâts suivants partent bien du modèle relevé (« avant
{HEAD=1.0 BODY=1.0 …} »). Témoin rouge : même chute sans relevage → `LivingDeathEvent` (`fall`), vie 0. Vie vanilla : 20
dans le tic du coup, **1,1764706 après trois `doTick()`** (= 2 × 20 / 34) : elle suit le modèle au tic du joueur. Le
client (pas d'écran de mort, HUD de First Aid) n'est pas joué ici : tâche 8.
Explosion : `level.explode` à 1 bloc d'un joueur d'essai, puis une TNT allumée posée dans le monde (première passe) :
**aucun dégât reçu**, cause non établie (aucun `ExplosionEvent` dans le code du mod ; un autre mod du pack, ou le joueur
d'essai, possible). Le chemin de l'explosion reste à prouver à la tâche 6 (creeper réel) ou au client de la tâche 8.

**F2.** Mesures (vie vanilla après deux `doTick()`) : parties pleines 34 points → 20 ; 32 → 18,82353 ; 28 → 16,470589 ;
23 → 13,529411 : **vie = somme × 20 / 34** (`scaleMaxHealth`, max 20). `setHealth(10)` depuis 13,53 : First Aid retire
3,53 points **de parties** (dégât `magic`), la vie tombe à 11,453287, pas à 10 : `setHealth` ne vise pas une vie
vanilla exacte sous First Aid (même effet que la leçon du 2026-11-11). Le plancher de 2 cœurs (4 points de vie
vanilla) vaut donc 6,8 points de parties.

**F3.** Joueur à 23 points de parties ; `heal(4)` → 26 : +3 (= 4 × 0,75, `otherRegenMultiplier`), 1 point à chacune de
trois parties blessées (torse, bras gauche, bras droit), dans le même tic ; rien de plus deux tics après.

**F4.** Six chocs `electric_fence` de 1 point : bras gauche 4 → 2, bras droit 4 → 0, aucune autre partie. Aucun
« failed to map » au journal. Le chemin `data/<mod>/firstaid/damage_distributions/` est le bon.

**F5.** Pansement de First Aid (`createNewHealer`) posé sur le bras gauche à 1 point, `tick` du modèle 10 fois, puis
`activeHealer = null` et `scheduleResync()`, puis 1 200 `tick` : bras à 1,0, guérisseur nul. Témoin, pansement laissé :
bras 1 → 4 (quatre soins de 1 point, 18 s chacun).

**F6.** Loup apprivoisé qui mord (`doHurtTarget`) : `mob`, entité = le loup (sonde). Par `javap` (Forge mappé et Create
6.0.8) : flèche, `AbstractArrow.onHitEntity` → `damageSources().arrow(this, getOwner())` (le tireur) ; TNT,
`DamageSources.explosion(Explosion)` → `explosion(getDirectSourceEntity, getIndirectSourceEntity)`, et
`getIndirectSourceEntity` rend `PrimedTnt.getOwner()` (celui qui l'a allumée) ; lave et feu : `lava`, `inFire`,
`onFire` sans entité (sonde : « entite=rien ») ; déployeur : `DeployerHandler` appelle `DeployerFakePlayer.attack`,
classe qui étend `FakePlayer`. La sonde « flèche réelle » n'a jamais touché (même silence que la TNT) : remplacée par la
lecture.

**F11.** Le joueur d'essai entre avec le modèle (34 points), un `generic` de 2 fait un `FirstAidLivingDamageEvent`.
Un essai qui lit la vie vanilla d'un `JoueurDeTest` sous First Aid appelle `doTick()` (sinon elle reste à 20).

### F7 : objets de Medical Remedies 1.3.0.0 (pack de référence)

Lu dans `ModItems.<clinit>` et ses lambdas, `FirstAidItem`, `DrinkableMedicineItem`, `ModFoods` (noms SRG des effets
rapprochés de `MobEffects` par l'ordre des champs entre le jar SRG et le jar mappé de Forge). Valeurs par défaut de
`FirstAidItem` : portée 5 blocs, soin 0, délai **100 tics**, durée d'usage **20 tics**, volume 1. Les effets sont au
niveau I (constructeur `MobEffectInstance(effet, durée)`). Soin = `LivingEntity.heal(n)` en points de vie vanilla (sous
First Aid : voir F3). Un usage : `use` (`m_7203_`) retient la cible regardée à 5 blocs si le joueur est **accroupi**
(`isShiftKeyDown`), puis `startUsingInstantly` ; à la fin (`m_5922_`) la cible encore regardée reçoit le soin, sinon le
joueur lui-même. Usure : objets à durabilité `hurtAndBreak(1)`, autres `shrink(1)` ; les seringues rendent un objet
(`returnItem`).

| Objet | Soin (points) | Effets donnés (tics) | Effets retirés | Délai (tics) | Usage (tics) | Pile / usages |
|---|---|---|---|---|---|---|
| `bandaid` | 4 | — | — | 40 | 10 | pile de 8 |
| `bandaid_box` | 4 | — | — | 30 | 10 | 9 usages |
| `bandages` | 12 | — | — | 100 | 30 | pile de 8 |
| `splint` (neuf) | 4 | Vitesse 1200 | Lenteur | 270 | 30 | 2 usages |
| `first_aid_kit` | 16 | — | — | 400 | 100 | 2 usages |
| `medkit` | 20 | Régénération 900 | — | 400 | 100 | 4 usages |
| `medical_bag` | 8 | Régénération 2400 | — | 240 | 270 | 32 usages |
| `pain_pills` | — | Régénération 1200, Absorption 1200 | — | 100 | 20 | 5 usages |
| `curative_pills` | — | — | **tous** | 100 | 20 | 5 usages |
| `panacea_pills` | 10 | Régénération 1200 | — | 100 | 20 | 5 usages |
| `antibiotic_pills` (neuf) | — | — | Poison, Wither | 100 | 20 | 5 usages |
| `vitamin_pills` (neuf) | — | Résistance 1200, Bonus de vie 1200 | — | 100 | 20 | 5 usages |
| `eye_drops` | — | Vision nocturne 1200 | Cécité, Obscurité | 40 | 20 | pile de 1 |
| `stimpack` | 8 | Résistance 1200 | — | 150 | 20 | pile de 1, rend une seringue |
| `adrenaline_syringe` | — | Vitesse 2400, Résistance 2400, Force 2400 | — | 150 | 20 | idem |
| `morphine_syringe` | — | Régénération 2400, Vitesse 2400 | — | 150 | 20 | idem |
| `morphine` (fiole) | — | Régénération 600, Vitesse 600 (nourriture, probabilité 1) | — | — | 40 (boire) | soi seulement |
| `tonic` (fiole) | — | — | Nausée, Lenteur de minage | — | 40 | soi seulement |
| `antidote` (fiole) | — | — | Poison, Wither, Faim | — | 40 | soi seulement |
| `elixir` (fiole) | — | — | Faiblesse, Lenteur, Lenteur de minage | — | 40 | soi seulement |

La source de l'effet `Immunité` (potion d'alambic ou objet) n'a pas été relevée : sans objet pour M1.

Pour mémoire, la 1.2.1.0 du développement (classes `init/firstaiditems`, champs du constructeur) : `bandaid` 4 pts /
40 / 10 ; `bandaid_box` 3 / 30 / 10 ; `bandages` 12 / 100 / 30 ; `first_aid_kit` 16 / 400 / 100 ; `medkit` 20 / 400 /
100 ; `medical_bag` 8 + Régénération 1200 / 240 / 270 ; `stimpack` 8 + Résistance 250 / 150 / 20 ; `adrenaline_syringe`
Vitesse, Force, Vision nocturne 1200 / 150 / 20 (l'infobulle annonce Résistance) ; `morphine_syringe` Régénération,
Vitesse 600 ; `pain_pills` Régénération 300, Absorption 600 ; `panacea_pills` 10 + Régénération 300 + retire tout ;
`curative_pills` retire tout ; `eye_drops` retire Cécité, Obscurité ; fioles comme en 1.3.0.0 (morphine : Régénération
et Vitesse 600). Les deux versions diffèrent sur presque chaque durée.

### F8 : gestes d'Hospitals et événement qui les précède

Relevé par `javap` des classes d'objets d'Hospitals 4.0.0 qui appellent chaque procédure, et du jar Forge mappé :
`ServerPlayerGameMode.useItem` appelle `ForgeHooks.onItemRightClick` (publie `PlayerInteractEvent.RightClickItem`) à
l'offset 35, avant `ItemStack.use` (65) ; `Player.attack` appelle `ForgeHooks.onPlayerAttackTarget` (publie
`AttackEntityEvent`) à l'offset 2 et sort si annulé, avant `hurtEnemy`.

| Procédure | Appelée par | Événement Forge qui la précède |
|---|---|---|
| `EmptySyringeSelfsHitWithItem` (prélève son propre sang) | `EmptySyringeItem.use` | `RightClickItem` |
| `EmptySyringeLivingEntityIsHitWithItem` (prélève sur un vivant, le blesse par `hurt`) | `EmptySyringeItem.hurtEnemy` | `AttackEntityEvent` |
| `IVKitRightclicked` (perfusion, lit le groupe sanguin) | `IVKitItem.use` | `RightClickItem` |
| `Selfbloodcomparebagrightclick` | `use` des 8 poches de sang | `RightClickItem` ; **corps vide** (`execute` ne fait rien) |
| `BloodTypeTesterRightclicked` / `Punched` | `BloodTypeTesterItem.use` / `hurtEnemy` | `RightClickItem` / `AttackEntityEvent` |
| `Pill1ate` … `Pill43ate`, `CreativePillAte` | `PillNItem.finishUsingItem` (objets nourriture, `alwaysEat`) | `RightClickItem` (début d'usage), puis `LivingEntityUseItemEvent` |

Annuler l'événement arrête le geste (Forge sort avant l'appel de l'objet ; relu dans le bytecode, non joué).
Groupe sanguin : chaîne dans la capacité `HospitalsModVariables$PlayerVariables`, tirée au hasard parmi 8 à la première
connexion (`RandomBloodTypeOnFirstJoin`, appelée par `UlsProcedure` sur `PlayerLoggedInEvent`) ; lue par
`IVKitRightclicked` et `EmptySyringeLivingEntityIsHitWithItem` (`StringtoitembloodProcedure`). Neutralisation (M3) :
garder `IVKitItem.use` par `RightClickItem` et fixer la chaîne à une valeur unique (piste, non essayée).

### F9 : essais qui comptent sur la mort d'un joueur

`grep` de `kill()`, `genericKill`, `lethalForPlayers`, `isDeadOrDying`, `LivingDeathEvent`, `die(`, `setHealth(0`,
`hurt(` et des chutes ou noyades dans `src/devcontent` (et `lethal` dans `src/test`).

| Endroit | Geste | Verdict |
|---|---|---|
| `AppelGameTests:492`, `CagouleGameTests:342`, `FaceTimeGameTests:298`, `LampeGameTests:445`, `TelephoneGameTests:1074` | `joueur().kill()` = `generic_kill` | reste mortel (`always_lethal`) |
| `TelephoneShots:8801` | `/kill` par RCON (`generic_kill`) | reste mortel |
| `AppelGameTests:1020-1031`, `AppliAntenneGameTests:322`, `BenchOrdersGameTests:610` | `setHealth(0)` | reste mortel : aucun dégât, aucun `FirstAidLivingDamageEvent` |
| `CommerceSocleGameTests:459`, `EchangeGameTests:599`, `RegistreGameTests:305` | `setHealth(0)` puis `die(...)` direct | reste mortel (pas de `hurt`) |
| `ClotureGameTests.unJoueurFaibleNeMeurtPas`, `unJoueurEstBlesse` | sautés si `firstaid` est chargé (`ignoreSousFirstAid`) | **à corriger tâche 1 ou 7** : First Aid obligatoire les rend toujours sautés, donc morts |
| `E2eProtection` (clôture sur Dev, `PLANCHER = 4.0`) | joueur choqué qui doit survivre | compatible ; à relire à la tâche 7 (la clôture ne tue plus) |
| `E2e*.java` (`isDeadOrDying()` en garde de pas) | garde « joueur mort = échec » | compatible |
| `ButinGameTests`, `QuestProgressGameTests`, `PackGameTests:852` | mobs tués (lave, chute, joueur) | sans objet (pas un joueur) |
| `lethalForPlayers` | aucun essai ne le règle | rien |

Aucun essai ne fait tomber, noyer ou brûler un joueur d'essai jusqu'à la mort. Dernière passe avec le pack : T6,
« 1 466 réussis, 0 échec » (`docs/verifications/lot-t6.md`, `06-101343`) : First Aid chargé ne casse aucun autre essai.

## Tâche 1 : First Aid obligatoire et `RoleGate` pour tout rôle (08/12/2026)

Changements : First Aid passe en `implementation` (hors du bloc du pack) et devient obligatoire dans `mods.toml`
(`[1.20.1-1.1,1.20.1-1.2)`) ; `medicalremedies_file=9506080` ; `RoleBook.DOCTOR_ROLE_ID` ; `RoleGate.hasRole`,
`canDoWork` (refuse un `FakePlayer` en première ligne, puis niveau 2 ou rôle), `require`, `isDoctor`,
`canDoDoctorWork`, `requireDoctor` + clé `message.oneforallsurvival.doctor_only` ; les méthodes de l'ingénieur
délèguent à `canDoWork(…, "ingenieur")`.

| Preuve | Résultat |
|---|---|
| Jar de Medical Remedies reçu par Gradle (`sha1sum` du cache, fichier 9506080) | `06d2857d76fecd0742f77a1fee5def7dd54ba532`, identique au jar du mini PC (tâche 0) ; chargé en `{marbledsfirstaid} 1.3.0.0` (journal `08-203621`) |
| `RoleGateTest` avant le code | rouge : ne compile pas (`DOCTOR_ROLE_ID`, `hasRole`, `isDoctor` absents) |
| `RoleGateTest` après | 5 réussis, 0 échec (`RoleBookTest` toujours vert) |
| Mutation : `canDoWork` accepte un `FakePlayer` (passe sans pack `08-202558`) | rouge, un seul échec : `unfauxjoueurnestjamaismedecin` « faux joueur : refusé » (le faux joueur porte l'identifiant d'un médecin de l'équipe) |
| GameTests sans le pack, First Aid désormais chargé (`08-203110`) | « All 1469 required tests passed » (1 466 + 3 de `medecin_roles`), 2 min 53 s contre 2 min 14 s à la dernière passe sans pack (T6, `06-101113`) : +39 s, chargement de First Aid |
| GameTests avec le pack (`08-203621`) | « All 1469 required tests passed », 3 min 49 s contre 3 min 24 s (`06-101343`) ; exceptions du journal : celles des essais qui les provoquent exprès |

Écarts lus selon F9 : aucun essai nouveau en échec. `ClotureGameTests.unJoueurFaibleNeMeurtPas` et `unJoueurEstBlesse`
sont désormais sautés dans les deux passes (`[SKIP] … firstaid chargé`, vu au journal `08-203110`) : laissés à la
tâche 7, qui réécrit la clôture sous First Aid (les réécrire ici serait refait là-bas).

Changement de sens assumé : un `FakePlayer` portant l'identifiant d'un ingénieur ou d'un membre de l'équipe passait
`canDoEngineerWork` ; il est maintenant refusé (règle du lot, leçon du 2026-11-20). Aucun appelant de production ne
reçoit de faux joueur volontairement (établi, menus, disjoncteur, compteur, réparation) ; les passes le confirment.

## Tâche 2 : deux niveaux de soin, en données (08/12/2026)

Changements : paquet `dev.oneforallsurvival.medical` (`CareLevel`, `CareItem`, `CareItems`, `CareGate`,
`MedicalConfig`, `MedicalRegistry`) ; tags `oneforallsurvival:first_aid` et `oneforallsurvival:medical_care` (objets de
Medical Remedies et d'Hospitals en `"required": false`) ; `data/oneforallsurvival/medical_items/` (`firstaid.json`,
`marbledsfirstaid.json`, `hospitals.json`, `oneforallsurvival.json` vide jusqu'au bandage de la tâche 5) ; réglage
`firstAidCap` (0,75) dans `oneforallsurvival-medical.toml`. Le **niveau** vient des tags (connus du client), ce que fait
l'objet des fichiers (serveur). Valeurs de `marbledsfirstaid.json` : tableau F7 de la 1.3.0.0 ; `splint` en premiers
secours, `antibiotic_pills` et `vitamin_pills` sans niveau (Q7) ; First Aid : `bandage` 4 points / 50 tics, `plaster`
2 / 60 (défauts de `FirstAidConfig$Server`, `javap`).

Réserve (`CareGate`) : un objet `medical_care` est refusé à qui n'est ni médecin ni de l'équipe, et toujours à un
`FakePlayer`, par `RightClickItem` (sur soi), `EntityInteract` (sur un joueur) et `AttackEntityEvent` (coup sur un
joueur). Soigner un animal reste libre : clic sur l'animal, ou, pour un objet `own_flow` (ceux de Medical Remedies),
accroupi en le regardant à 5 blocs, même calcul que `EntityUtils.getLookedAtEntity` de la 1.3.0.0 (relu par `javap` ;
à la fin du geste, Medical Remedies ne soigne que la cible retenue, et seulement si elle est encore regardée). Un seul
message pour les paquets d'un même clic (10 tics). Le client annule aussi quand son équipe `ofas_<rôle>` est celle
d'un autre rôle (rien pour l'équipe du maire ni l'équipe du serveur).

| Preuve | Résultat |
|---|---|
| `CareItemsTest` avant le code | rouge : ne compile pas |
| `CareItemsTest` après | 8 réussis (lecture, défauts, bornes, hors bornes, fichier mal fait, objet en double, table précédente gardée, fichiers livrés) ; suite JUnit complète : 2 195, 0 échec |
| Mutation regroupée (passe sans pack `08-211305`) : refus sur `EntityInteract` retiré, `mayUse` accepte un `FakePlayer` | rouge, deux échecs, les deux visés : `uncitoyennepiquepasunautre` « clic refusé : CONSUME, FAIL », `undeployeurnepiquepas` « déployeur sur soi : refusé » |
| GameTests sans le pack (`08-211824`) | « All 1478 required tests passed » (1 469 + 7 de `medecin_reserve` + 2 de `pack_medecin`), 2 min 31 s ; aucun avertissement de tag ni de `Soins` |
| GameTests avec le pack (`08-212104`, `marbledsfirstaid`, `hospitals`, `create` chargés) | « All 1478 required tests passed », 2 min 39 s ; « Soins : 50 objets lus dans 5 fichiers medical_items », aucun avertissement |

`pack_medecin` avec le pack : vraies `morphine_syringe`, `medkit` (Medical Remedies) et `iv_kit` (Hospitals) refusées
au citoyen (rien ne commence, pile et usure intactes), le médecin commence la piqûre ; morphine de First Aid refusée au
citoyen, prise par le médecin. Rien n'a été essayé sur un vrai client (le plan ne le demande pas à cette tâche) :
l'annulation côté client n'est pas encore jouée.

## Tâche 3 : soin ciblé, côté serveur (08/12/2026)

Changements : `medical/FirstAidBody` (seul contact avec l'API de First Aid : huit parties, soin d'une partie,
pansements en cours, `scheduleResync`), `PartState`, `CareRules` (règles pures), `TreatmentService` (ouverture, choix,
tic, interruptions, fin ; plafond des pansements de First Aid posés sur soi), `CarePackets` (`Open`, `Choose`,
`Progress`, bornés, identifiant du patient masqué dans `toString`), `CareClientState` (dépôt client lu par l'écran de
la tâche 4) ; `CareGate` ouvre le soin au lieu de laisser l'objet agir ; canal du mod au protocole **« 18 »** (paquets
45 à 47 ; « 17 » refusé), relevés de protocole du banc et de l'E2E mis à jour (`TelephoneShots` `duo-protocole`,
`E2eTelephone`, `E2eTelephoneServeur`, clé `accepte18`) ; textes `message.oneforallsurvival.care.*` et
`oneforallsurvival.care.part.*` (français et anglais).

Règles : le mod prend le soin d'un **joueur** (sur soi : objets `own_flow` ; sur autrui, accroupi : aussi les objets de
First Aid qui soignent), jamais celui d'un animal (Medical Remedies garde la main). Le client ne fait que demander :
au choix, le serveur exige une ouverture vers ce patient, avec cette main, de moins de 60 s, la même pile (identité de
l'`ItemStack`) du même objet, le rôle, le patient à 3 blocs au plus et en vue (`hasLineOfSight`), et un soin qui
apporte quelque chose. À chaque tic, dernier compris : soignant et patient immobiles à 0,5 bloc près, connectés, à
portée et en vue, pile inchangée, rôle ; un coup reçu (`LivingAttackEvent`, priorité la plus basse) ou une
déconnexion interrompt. Fin : partie montée par `CareRules.healed`, effets donnés et retirés, puis un exemplaire (ou
un usage) consommé ; rien en créatif. Un soin par soignant.

**Conversion des soins de Medical Remedies** (relevé F7, en points de vie vanilla) : `heal` des données est en points
de partie ; les valeurs de Medical Remedies y sont écrites converties par `CareRules.fromVanilla` = vie × 4 / 20,
la même part d'une partie ordinaire de 4 points que de la vie vanilla. Le lien du corps entier (somme des parties ×
20 / 34, F2) donnerait 20,4 points de partie pour un bandage de 12 : il remplirait n'importe quelle partie à lui seul.
Valeurs : `bandaid` et `bandaid_box` 0,8, `bandages` 2,4, `splint` 0,8, `first_aid_kit` 3,2, `medkit` 4,
`medical_bag` 1,6, `stimpack` 1,6 (vérifié par `CareItemsTest`).

Plafond des pansements de First Aid sur soi (écran de First Aid) : à chaque tic du serveur, un pansement de premiers
secours sur une partie au plafond est retiré (F5) ; si son dernier soin a fait passer la partie au-dessus, elle est
ramenée au plafond, jamais sous la vie qu'elle avait quand le pansement a été vu.

| Preuve | Résultat |
|---|---|
| `CareRulesTest` avant le code | rouge : ne compile pas (`CareRules` absent) |
| `CareRulesTest` après | 5 réussis (plafond à 49 %, 50 %, 100 %, au-dessus sans baisse, médical jusqu'au maximum, valeurs invalides, tolérance 0,5 / 0,501, conversion) ; `CareItemsTest` 8 ; suite JUnit complète : 2 200, 0 échec |
| Mutation regroupée 1 + 2 (passe sans pack `08-214108`) : consommation au choix, plafond lu sur la vie totale | rouge, 7 échecs, tous de `medecin_soins` : « rien de consommé au début », « rien de consommé : 2 » (bouger, frappé, case, 20 blocs), « bras gauche arrêté au plafond de 3 : 2.5 », « bras au plafond, pas au-delà : 0.0 » |
| Mutation 3 (passe `08-214409`) : pas de revérification au dernier tic | rouge, un échec : `unpatientavingtblocsestrefuse` « parti au dernier tic : rien de soigné (2.5) » (le patient part au tic où le soin finirait) |
| GameTests sans le pack (`08-214857`) | « All 1488 required tests passed » (1 478 + 8 de `medecin_soins` + 2 de `medecin_plafond`), 2 min 19 s ; « Soins : 50 objets lus » |
| GameTests avec le pack (`08-215326`, Medical Remedies, Hospitals chargés) | « All 1488 required tests passed », 3 min 24 s |

`medecin_plafond` : un pansement de First Aid (`createNewHealer`) posé sur un bras à 1, modèle tiqué 1 640 fois avec la
garde du plafond à chaque tic : bras arrêté à 3 (75 %), jamais au-dessus ; un bras à 3,5 ne baisse pas ; pansements
retirés. Avec le pack, un vrai `marbledsfirstaid:bandages` sur soi : Medical Remedies ne commence pas son usage, le
soin s'ouvre (30 tics), la jambe gauche passe de 0 à 2,4, aucune autre partie ne bouge (plus de soin vanilla réparti
au hasard), un bandage consommé. Essais de la tâche 2 adaptés : sur un joueur, les objets d'essai `own_flow` ouvrent
désormais le soin (rien de consommé au clic) ; le médecin avec la vraie `morphine_syringe` ouvre le soin au lieu de
commencer l'usage de Medical Remedies.

Non fait ici : aucun écran (tâche 4 : le client reçoit `Open` et `Progress` dans `CareClientState`, la barre d'action
dit l'avancement) ; rien joué sur un vrai client ; le client ne connaît pas `own_flow` et peut encore lancer
l'animation d'usage d'un objet de Medical Remedies que le serveur remplace (à traiter avec l'écran).

## Tâche 4 : écran de soin (08/12/2026)

Changements : `medical/client/CareScreen` (panneau blanc à bord vert d'eau, croix rouge, bande bleue d'avancement ;
silhouette des huit parties vue de dos, colorée selon la vie, et liste des parties avec barre et état ; nom du
patient, objet, durée ; une partie au plafond est grisée et hachurée, « Déjà stabilisée » ou « Intacte » ; clic sur la
silhouette ou la ligne → `Choose` ; Échap → renoncement), `CareScreenLayout` (mise en page pure, testée),
`CareScreenState` (choix, attente, en cours, fini), `CareClient` (ouvre l'écran à `Open`, le fait avancer à
`Progress`), texture `textures/gui/care.png` (générée par `tools/gen_textures_m1.py`), 14 textes
`screen.oneforallsurvival.care.*` et `message.oneforallsurvival.care.{done,progress}_whole` (français et anglais).

Décisions du contrôleur appliquées :
- **Objet sans soin chiffré** (collyre, adrénaline, `heal` 0) : `Open.choosePart` faux, le serveur lance aussitôt le
  soin sur tout le corps (partie de référence : torse) ; l'écran ne fait rien choisir (« Ce soin agit sur tout le
  corps. ») et suit l'avancement.
- **Le client sait quels objets le mod reprend** : paquet `Takeover` (identifiant 48, protocole « 18 » inchangé :
  un seul relèvement par lot), envoyé à l'entrée en jeu et à chaque `/reload` (`OnDatapackSyncEvent`) ; `CareGate`
  annule côté client l'usage de ces objets sur un joueur (`CONSUME`) : plus d'animation d'usage de Medical Remedies.
- **Objet rendu** : champ facultatif `"returns"` des fichiers `medical_items` ; seringues de Medical Remedies →
  `marbledsfirstaid:syringe`, collyre → `marbledsfirstaid:medicine_bottle` (relevé `returnItem` de la 1.3.0.0) ; rendu
  après consommation (hors créatif), au sol si le sac est plein.

Parties grisées = parties que le serveur refuserait : une seule règle, `CareRules.brings` (la partie monte, ou l'objet
donne ou retire un effet), lue par `TreatmentService.blocked` (masque de `Open`) et par le refus au choix. Un choix
refusé, ou un soin sans choix qui ne part pas, envoie `Progress` `REFUSED` : l'écran se ferme au lieu d'attendre.

| Preuve | Résultat |
|---|---|
| `CareScreenLayoutTest` (9), `CareRulesTest` (+1), `CareItemsTest` (+1) | verts ; suite JUnit complète `--rerun` : 2 211, 0 échec |
| Mutation regroupée, JUnit (`brings` sans effets, `NAME_WIDTH` 30, pas de « … », torse élargi d'une unité, `closeSendsGiveUp` toujours vrai) | rouge, 6 échecs : `unSoinApporteQuelqueChoseOuNon`, zones disjointes, silhouette, libellés à 320x240, points de suspension, fin sans renoncement |
| Même mutation + `returns` ignoré, pas de lancement seul, pas de `REFUSED`, pas de `Takeover` : GameTests sans pack (`08-221719`) | rouge, 5 échecs de `medecin_ecran` : liste à l'entrée « 0 », « Vitesse donnée », « Vitesse au patient », « partie grisée : refusé », « la bouteille tombe aux pieds » |
| GameTests sans le pack (`08-222233`) | « All 1496 required tests passed » (1 488 + 8 de `medecin_ecran`) |
| GameTests avec le pack (`08-222534`) | « All 1496 required tests passed » ; « Soins : 51 objets lus » ; vraie seringue (rend `syringe`) et vrai collyre (sans choix, rend son flacon) |
| Client réel, objets d'essai (`08-222835`, `run/frames-soin/`) | `SoinShots` : « TOUT PASSE, 10 image(s) » |
| Client réel avec le pack (`08-223104`, `run/frames-soin-pack/`) | « TOUT PASSE, 10 image(s) » ; `bandages` et `eye_drops` : écran ouvert par le vrai clic droit (`startUseItem`), `isUsingItem` faux, masque grisé 189 (tête, pied gauche stabilisés ; torse, bras droit, jambe gauche, pied droit intacts), soin du bras gauche lancé par un clic sur la silhouette, collyre sans choix puis `medicine_bottle` rendu (1, puis 2) |

Images regardées (français, 1280x720 et interface 320x240) : sur soi, tête grisée survolée (« Tête : 1,5 cœur(s) sur
2 »), soin en cours (barre bleue, « Soin en cours, ne bougez pas. »), sur autrui accroupi (« Patient : Infirmiere_Lea »),
collyre (« Ce soin agit sur tout le corps. »). Tout tient à 320x240. Le nom « Eye Drops » vient de Medical Remedies,
qui n'a pas de traduction française. Les objets d'essai n'ont ni nom traduit ni texture (clé brute à l'écran).

Non fait ici : wiki (tâche 9) ; le cas d'un nom de patient coupé n'est prouvé que par `CareScreenLayoutTest` (un pseudo
fait 16 caractères au plus et tient en entier à 320x240) ; à 320x240 l'infobulle d'une partie de droite touche le bord
de l'écran (placement de l'infobulle vanilla).

## Tâche 5 : bandage de fortune (08/12/2026)

Changements : objet `oneforallsurvival:makeshift_bandage` (`medical/MakeshiftBandageItem`, inscrit par
`MedicalRegistry`, piles de 16, onglet créatif du mod, infobulle de deux lignes) ; recette sans forme sur la table
(laine du tag `minecraft:wool` + ficelle + papier → 2), gardée sur la table par le tag `oneforallsurvival:table_only` ;
tag `oneforallsurvival:first_aid` ; `medical_items/oneforallsurvival.json` : `heal` 2 (points de partie de First Aid,
soit 1 cœur affiché sur la partie), `use_ticks` 60, `cap` 0,5, `own_flow` vrai (soin ciblé du mod, sur soi au clic droit
et sur autrui accroupi). Texture 16 x 16 (`tools/gen_texture_bandage.py`, reproductible) : rouleau de toile écrue
déchirée, tache passée, bout effiloché, ficelle de chanvre nouée. Textes `fr_fr`/`en_us` (3 clés chacun).

Unité du soin : les `heal` de `medical_items` sont déjà en points de partie (tâche 3). 2 points = 1 cœur sur la partie
soignée (affichage de First Aid), soit environ 1,18 point de vie vanilla (× 20 / 34, F2). Plafond 0,5 : un bandage ne
remplit jamais une partie (bras de 4 : 2 au plus ; torse de 6 : 3 au plus).

| Preuve | Résultat |
|---|---|
| `BandageGameTests` (lot `medecin_bandage`, 4) : `leBandageSeFabriqueSurLaTable`, `leBandageRendUnCoeur` (torse 0,5 → 2,5 par le vrai paquet `Choose`), `leBandageSArreteALaMoitie` (49 % → 2 ; 50 %, 75 %, 100 % refusés sans consommer), `unCitoyenBandeUnAutreJoueur` (accroupi + clic sur le joueur, bras 0 → 2) | verts |
| `BenchCatalogGameTests.avecLePack_aucuneRecetteNePrendLesIngredientsDuBandage` : 16 laines × 4 dispositions (ligne, colonne, épars) | seule la recette du bandage répond, sans le pack et avec le pack (« 64 grilles … pack présent ») |
| Mutation regroupée (`heal` 4 sans `cap`, bandage retiré de `table_only`), GameTests sans pack (`08-223917`) | rouge, « 5 required tests failed » : exactement les 5 essais neufs (« la recette doit rester sur la table », « torse 0,5 → 2,5 : 4.5 », « bras à 50 % : refusé », « bras du patient 0 → 2 : 3.0 », recettes qui répondent `[]`) |
| GameTests sans le pack (`08-224211`) | « All 1501 required tests passed » (1 496 + 5) ; « Soins : 52 objets lus » |
| GameTests avec le pack (`08-224406`) | « All 1501 required tests passed » |
| JUnit (`test`, relancé : main modifié, résultats datés 22:47) | 2 211, 0 échec |
| Client réel sans pack, `runClient -PsoinShots=frames-bandage -PsoinShotsBandage` (`08-224732`, `run/frames-bandage/`) | `SoinShots`, mode bandage : « TOUT PASSE, 10 image(s) » ; vrai clic droit sur soi → écran (« Durée : 3 s »), clic sur le bras gauche, « bras gauche après le bandage : 2.0, bandages en main : 7 », aux deux tailles ; guet : 0 alerte, fenêtre sur l'écran de droite |

Images regardées (1280x720 et interface 320x240) : bandage en main (rouleau et ficelle lisibles), au sol (objet
debout, reconnaissable), infobulle en français (« Bandage de fortune », « Premiers soins : 1 cœur, jamais au-delà de
la moitié d'une partie. », « Clic droit sur soi, ou accroupi + clic droit sur un blessé. » ; tient à 320x240 sur
quatre lignes), écran de soin du bandage (tête et pied gauche « Déjà stabilisée » à 75 % et 87,5 %, bras gauche et
jambe droite à choisir), soin en cours.

Écarts : `leBandageFaitSortirDuPlancher` reporté à la tâche 6 (l'effet du blessé n'existe pas encore ; noté au step 3
de la tâche 6). Infobulle : deuxième ligne « Clic droit sur soi, ou accroupi + clic droit sur un blessé. » au lieu de
« Accroupi + clic droit sur un blessé. » (le bandage sert aussi sur soi). L'essai de recette du pack tourne aussi sans
le pack (contre vanilla seul). Non fait ici : wiki (tâche 9).

## Tâche 6 : blessé au lieu de mort (08-09/12/2026)

Changements (commit `13c47c6`) : `medical/WoundFloor` (règle pure), `medical/WoundEvents` (écouteur de
`FirstAidLivingDamageEvent` en priorité `LOWEST`, recalcul de l'état toutes les 20 tics et à la connexion, souffle
court en particules toutes les 40 tics, minage ralenti par `BreakSpeed` des deux côtés), `medical/WoundedEffect`
(`oneforallsurvival:wounded`, nuisible, sans durée, vitesse de marche par modificateur d'attribut lu en config, aucun
objet curatif : le lait ne l'enlève pas), `medical/client/WoundedClient` + `mixin/client/LocalPlayerMixin` (sprint
coupé), `FirstAidBody.adjustDamage` et `index` (seul contact avec les modèles d'avant et d'après du dégât), tag
`oneforallsurvival:always_lethal` (`out_of_world`, `generic_kill`), réglages `floorHearts` 2, `criticalLimbFloor` 1,
`woundedSpeed` -0,20, `woundedMining` -0,30 (aucun `stuckSeconds`, Q4), commentaire de `lethalForPlayers`, textes
« Blessé » / « Wounded », icône 18 x 18 (`tools/gen_texture_wounded.py` : cœur fendu rafistolé d'une bande de toile
et de ficelle).

Règle (Q2 A) : plancher = `floorHearts` × 2 × somme des maximums des parties / vie maximale vanilla (F2 : 6,8 points
sur 34). Un dégât du monde qui ferait passer la somme sous le plancher voit chaque baisse de partie réduite dans la
même proportion ; tête et torse sont ensuite relevés à 1 point (jamais au-dessus de leur valeur d'avant), et ce
relevage est repris sur les autres parties touchées : la somme finit exactement au plancher, et le coup suivant ne
prend plus rien. Un joueur déjà au plancher ou dessous ne perd ni ne gagne rien. Blessé = somme au plancher ou
dessous, ou tête ou torse à 1 point ou dessous (un dégât les y a ramenés au lieu de tuer). « Le monde » : tout sauf le
tag et un auteur `ServerPlayer` qui n'est pas un `FakePlayer`.

Sprint : `LocalPlayer.aiStep` décide du sprint puis appelle `super.aiStep()`, qui déplace le joueur ; un écouteur de
tic, avant ou après, laisse le sprint agir pendant tout le tic (lecture du code mappé, `javap`). Le mixin coupe le
sprint juste avant cet appel. C'est la branche « si faux » de F10, prise d'emblée.

| Preuve | Résultat |
|---|---|
| `WoundFloorTest` avant le code | rouge : ne compile pas (`WoundFloor` absent) |
| `WoundFloorTest` après (9 : plancher en points, dégât au-dessus intact, dégât mortel ramené au plancher, membres en proportion, tête et torse, déjà sous le plancher, partie qui monte, NaN et tailles refusés, `isWounded` aux bornes 6,8 / 6,9 et tête 1 / 1,1) | verts ; suite JUnit complète `--rerun` : 2 220, 0 échec |
| GameTests rouges, plancher coupé (4 écouteurs non inscrits), sans pack (`08-231118`) | « 15 required tests failed » : les 18 essais neufs sauf `leVideTue`, `killTue` (mortels de toute façon) et `uneFlecheDUnJoueurTue` ; joueurs morts (« vivant : … somme=0.0 », coincés lave et eau morts), effet jamais posé. Premier passage `08-230452` jeté : les coups ne portaient pas (protection d'entrée de 60 tics, que le serveur d'essai ne décompte pas) |
| Deux passages de mise au point (`08-231839`, `08-232401`) | essais corrigés (combat entre joueurs refusé par le serveur de GameTest ; dernier dégât oublié après 40 tics) ; la règle corrigée : avec le seul relevage de la tête, chaque coup suivant reprenait un peu (somme 7,0 puis 6,83…), d'où la reprise du relevage sur les autres parties |
| GameTests sans le pack (`08-232857`) | « All 1519 required tests passed » (1 501 + 18) |
| GameTests avec le pack (`08-233849`, Medical Remedies 1.3.0.0) | « All 1519 required tests passed » |
| Mutations du plan regroupées, sans pack (`08-234724`) : plancher appliqué aux dégâts d'un joueur, `generic_kill` retiré du tag, blessé lu sur la tête seule, effet jamais retiré | rouge, 5 échecs : `uneFlecheDUnJoueurTue` « un joueur n'est pas le monde », `aucunEffetAuDessusDuPlancher` « effet retiré au-dessus du plancher », `leBandageFaitSortirDuPlancher` « effet posé au plancher », `lePlancherSeRegle` et `laClotureLetaleNeTuePlus` « effet Blessé » (tête à 1,2). **`killTue` restait vert** |
| Pourquoi : `javap` de First Aid `EventHandler.onLivingHurt` | un dégât de `Float.MAX_VALUE` (ou NaN, infini) est tué directement par `CommonUtils.killPlayer`, sans répartition ni `FirstAidLivingDamageEvent` : `/kill` ne passe jamais par le plancher. `killTue` frappe aussi un second joueur de 1 000 en `generic_kill` |
| Mutation `generic_kill` seule (`08-235336`) | rouge, 1 échec : `killTue` « generic_kill de 1 000 tue aussi : … somme=6.799999 » |
| GameTests sans le pack, code final (`08-235759`) | « All 1519 required tests passed » |

`BlesseGameTests` (18, quatre lots) : `medecin_plancher_monde` (chute de 60 blocs par `causeFallDamage`, vie vanilla
4 après trois tics ; zombie à 1 000 d'attaque, dix coups dans le tic ; lave, noyade, asphyxie, faim à 1 000 puis cinq
coups de plus sans rien perdre au-delà du plancher ; déployeur = `FakePlayer` ; 3 points de chute passent entiers,
pas blessé) ; `medecin_plancher_exceptions` (vide, `/kill`, flèche d'un joueur : morts ; `unBlesseCoinceNeMeurtPas` :
trois joueurs 10 s dans la lave, sous l'eau sans air, la tête dans la pierre, tiqués à chaque tic : vivants, au
plancher, derniers dégâts `lava`/`onFire`, `drown`, `inWall`) ; `medecin_blesse_effets` (marche à 80 % par
l'attribut, minage à 70 % par `getDestroySpeed` contre un joueur sain ; effet retiré au recalcul au-dessus du
plancher, jamais posé à 6,9 ; `leBandageFaitSortirDuPlancher` : au plancher, le vrai bandage de fortune sur le bras
0,7 → 2, effet retiré ; partir et revenir : parties et effet sans durée gardés) ; `medecin_plancher_reglages`
(`@BeforeBatch`/`@AfterBatch` : clôture létale à 50 points → au plancher de 3 cœurs, 10,2 ; plancher réglé à 3 cœurs).

Constats : le serveur de GameTest refuse le combat entre joueurs (`MinecraftServer.pvp` jamais posé par
`GameTestServer`) et un joueur d'essai garde 60 tics d'invulnérabilité d'entrée (décomptés par `doTick`, que le
serveur n'appelle pas pour lui, fait F11) : les essais les lèvent le temps du coup.

Essais de F9 : rien à corriger ici. `ClotureGameTests.unJoueurFaibleNeMeurtPas` et `unJoueurEstBlesse` (sautés sous
First Aid) restent à la tâche 7, comme décidé à la tâche 1 ; la clôture létale est couverte par
`laClotureLetaleNeTuePlus`.

Client réel, mode `-PsoinShotsBlesse` de `SoinShots` (deux tailles : fenêtre 1280×720 et 640×480 en GUI 320×240) :

| Passage | Résultat |
|---|---|
| `09-010714` | jeté : le coup de chute frappe la tête, First Aid pose une cécité (écran noir) et la cécité empêche aussi le sprint : le témoin de la seconde taille échouait et « sprint coupé » ne prouvait rien. `SoinShots` retire désormais tous les effets avant le témoin, et tous sauf Blessé après la chute, et échoue si la cécité est vue |
| `09-011023` | fermé par le coupe-circuit (fenêtre passée au premier plan), rien à lire |
| `09-011820` | « TOUT PASSE, 4 image(s) » ; dans les deux tailles : témoin `sprint true` ; après une chute de 1 000, vie 4,0, aucun écran de mort ; touches avant + sprint maintenues 1 s : `sprint false`, 1,88 et 1,79 bloc parcourus ; effets vus du client : `wounded`, `mining_fatigue`, `slowness`, `weakness` (ces trois derniers de First Aid), aucune cécité |

Images regardées (`run/frames-blesse/`) : HUD, icône de l'effet en haut à droite, silhouette First Aid rouge ;
inventaire, info-bulle « Blessé ∞ » au survol de l'effet, lisible aux deux tailles.

## Tâche 7 : clôture répartie et choc aux bras (09/12/2026)

Changements : `data/oneforallsurvival/firstaid/damage_distributions/electric_fence.json` (`firstaid:static`,
`oneforallsurvival:electric_fence`, `firstaid:standard`, emplacement `chest` → bras gauche et droit ; chemin de F4) ;
`FenceConfig.shockFatigueSeconds` (défaut 5, 0 à 600, 0 = aucune fatigue) ; `ElectrifierBlockEntity.shock` pose après
chaque choc d'un joueur vivant une fatigue de minage (`MobEffects.DIG_SLOWDOWN`, niveau I) de cette durée. La marge
de la clôture (tête et torse gardent 1 point, `FenceRules.damageForLimbs`) reste inchangée.

Débordement (lecture `javap -c` de `DamageDistribution.handleDamageTaken`, First Aid 5531834) : ce que les bras ne
peuvent plus prendre est réparti au hasard (`RandomDamageDistributionAlgorithm.getDefault()`, puis `NEAREST_KILL`).
Bras vides, le choc va donc ailleurs, mais son montant reste borné par la marge de la tête et du torse ; le choc létal
de 50 points de `laClotureLetaleNeTuePlus` continue de finir au plancher.

`ClotureGameTests` : l'ancien saut `ignoreSousFirstAid` (F9 ; First Aid obligatoire le rendait permanent) est
supprimé ; les essais joueur passent par de vrais `JoueurDeTest` avec le modèle de First Aid, lot `cloture_joueur`
(4) et lot `cloture_sans_fatigue` (1, réglage à 0 posé en `@BeforeBatch`, rendu en `@AfterBatch`) :
`leChocToucheLesBrasSeulement` (trois chocs : les bras perdent 3 points, aucune autre partie ne bouge),
`unJoueurEstBlesse` (1 point de moins sur la somme, dernier dégât `electric_fence`, repoussé loin du fil),
`unJoueurFaibleNeMeurtPas` (bras à 0, tête et torse à 1,5, cinq chocs : vivant, tête et torse à 1 au moins),
`laFatigueSuitLeChoc` (fatigue de minage de 100 tics), `sansFatigueAZero` (le choc blesse, aucune fatigue).

| Preuve | Résultat |
|---|---|
| GameTests rouges, sans pack (`09-012713`) : essais écrits, ni répartition ni fatigue | « 2 required tests failed » : `leChocToucheLesBrasSeulement` (« les bras devaient perdre 3 points », jambe droite à 1,0, bras à 4) et `laFatigueSuitLeChoc` (« fatigue de minage attendue ») |
| Mutation : fatigue posée même à 0 (`Math.max(1, …)`), sans pack (`09-013155`) | rouge, « 1 required tests failed » : `sansFatigueAZero` « aucune fatigue à 0 s » |
| GameTests sans le pack, code final (`09-013613`) | « All 1522 required tests passed » (1 519 − 2 anciens essais sautés + 5) ; aucun « failed to map » au journal |
| GameTests avec le pack (`09-014106`, Medical Remedies et Hospitals chargés) | « All 1522 required tests passed » ; aucun « failed to map » |

## Tâche 8 : essais réels (09/12/2026)

Code d'essai (devcontent seulement, aucun changement du mod) : `SoinShots` (`-PsoinShotsAcceptation`, propriété dans
`build.gradle`), mode `duo-soins` de `TelephoneShots` (+ `TelephoneBilan.attendues`), `E2eSoins` (étape du client E2E,
`E2E_SOINS_SEULE` pour l'étape seule) et `E2eSoinsServeur` (commandes `e2esoins` de la console : parties, plancher,
poser, soigner, compte, médecin simulé). `E2eClient` : phase `SOINS` juste avant le lot 5 au premier passage (le lot 5
reste le dernier avant l'arrêt ; l'étape rend Dev soigné, opérateur, à son rôle, ramené à son point de départ, dalle
retirée, règle de régénération remise : rien de ce que relisent les étapes suivantes ne change) ; à la relance du
passage complet, aucune étape des soins (la persistance après relance est prouvée par l'étape seule).

### Client seul, acceptation du blessé (`runClient -PsansPack -PsoinShots=frames-acceptation -PsoinShotsAcceptation`)

| Essai | Résultat |
|---|---|
| 1er essai (`09-020207`) | rouge, « bilan : 2 ECHEC(S) » : `zombie` (somme 16 après trois coups : le blessé l'est par la tête tenue à 1, pas par la somme ; contrôle faux) ; `effet parti` (condition jamais atteinte) |
| 2e et 3e essais (`09-021040`, `09-021530`) | rouge, `effet parti` : journal ajouté, cause lue — après une chute de 40 blocs, First Aid répartit le reste sur **toutes** les parties : tête 1,00, torse 1,20, autres 0,77 ; le bandage sur le bras gauche (0,77 → 2,00) laisse la tête à son minimum, donc « blessé (règle) true » |
| 4e essai (`09-022343`) : le contrôle choisit d'abord la tête ou le torse tenus à leur minimum | « bilan : TOUT PASSE, 8 image(s) » ; `guet.log` « 0 alerte(s) » |

Relevés du 4e essai, tels quels : témoin sain marche 4,06 blocs/s, sprint maintenu `true`, double appui `true` ; zombie
casqué : « blessé par le zombie après 1 coups », trois coups de plus : « vivant true, Blessé true, somme client 25.000,
tête 1.00, torse 6.00, dernier « mob » » ; chute : « atterri, coup « fall », vie 20.0 », puis « somme des parties client
6.800, serveur 6.800, vie 4.00 » ; lenteur : modificateur de l'effet « -0.20000000298023224 MULTIPLY_TOTAL », marche
1,79 blocs (rapport 0,44, la lenteur de First Aid s'y ajoute) ; « touches maintenues 1 s : sprint false », « double
appui : sprint false » ; bandage de fortune sur la tête par l'écran (vrais clics) : « HEAD 1.00 -> 2.00, somme client
7.800, bandages en main 7, Blessé false », barre « Soin terminé : Tête. » ; creeper réel allumé à 1,5 bloc : « vivant
true, somme client 6.800, Blessé true, coup « explosion.player » » (F1/explosion couvert : pas d'écran de mort) ; bandage
de First Aid (F5) : bras gauche à 2,5, écran `GuiHealthScreen`, bouton maintenu, « bras gauche du client au plafond :
3.5 » puis « 4 s après : bras gauche client 3.000 ; serveur (100 × pansements actifs + bras) 3.000 » (le plafond 0,75
retire le surplus, client et serveur d'accord).

Images regardées (`run/frames-acceptation/`) : `a-zombie-plancher` (zombie de face, HUD de First Aid en haut à gauche,
icône Blessé en haut à droite, image sombre : cécité de First Aid après le coup à la tête), `b-chute-blesse` (HUD rouge,
cécité), `c-blesse-hud` (HUD de First Aid à la place des cœurs, icône Blessé), `d-ecran-bandage` (écran « Soins »,
« Patient : vous-même », parties grisées « Intacte »/« Déjà stabilisée »), `e-gueri` (« Soin terminé : Tête. », plus
d'icône Blessé), `f-creeper` (vivant, HUD), `g-firstaid-ecran` (écran de First Aid « Choisissez où appliquer
l'objet »), `h-firstaid-plafond` (bras gauche jaune, 3 sur 4).

### Banc à deux clients `duo-soins` (Robin a citoyen, Maelle b médecin, serveur dédié sans le pack)

| Essai | Résultat |
|---|---|
| `09-022612-deux-clients` | coupé par le coupe-circuit (« ALERTE : premier plan pris », Windows a donné le premier plan à la fenêtre de b pendant une saisie de Killian, 78 ms avant) ; rien à corriger dans le mode |
| `09-023509-deux-clients` | rouge, a « 5 ECHEC(S) », b « 1 ECHEC(S) » : `op : lu false\n` (la dernière valeur d'une réponse de console gardait son retour à la ligne : `rconLu` la nettoie désormais) ; second bandage ouvert sur soi (l'écran relâche toutes les touches, a n'était plus accroupi : a se remet en visée) ; a ne recule pas écran ouvert |
| `09-025440-deux-clients` | rouge, a « 3 ECHEC(S) » : `ds-a-recule` (soin terminé, « RIGHT_ARM : lu 2.00, attendu 1.00 ») : le soignant ne marche pas écran ouvert (les touches vont à l'écran) ; c'est désormais b, le patient, qui recule (même règle de 0,5 bloc) |
| `09-030337-deux-clients` | a « bilan : TOUT PASSE, 6 image(s), 28 pas réussis », b « bilan : TOUT PASSE, 2 image(s), 19 pas réussis » ; `guet.log` « 0 alerte(s) » |

Relevés tels quels (`09-030337`) : départ de a « HEAD=1.00, LEFT_ARM=0.77, …, somme=6.80, blesse=true, effet=true,
vivant=true, role=citoyen, op=false », Blessé vu du client `true` ; départ de b « LEFT_ARM=1.00, RIGHT_ARM=1.00,
somme=28.00, blesse=false, role=medecin, op=false » ; b « choisit la partie LEFT_ARM de a, à 0.7666666 ; masque grisé
0, patient Robin », « seringues de b après le soin : 3 » ; a « relit sa partie LEFT_ARM soignée par b : avant 0.77,
client 4.00, serveur 4.00 » ; refus : « messages « médecin seulement » 1, écran null, seringues 2 » ; bandage de a sur
b : relevé LEFT_ARM 2.00, bandages de a 3, b « relit son bras gauche bandé par a : 2.0 » ; interruption : « b a reculé
de 4.06 bloc(s) pendant le soin », barre « Soin interrompu : rien n'est consommé. », RIGHT_ARM de b 1.00, bandages de
a 3.

Images regardées : `s00-a-au-plancher`, `s01-b-ecran-de-a` (écran de b, « Patient : Robin », toutes les parties
orange, info-bulle « Tête : 0,5 cœur(s) sur 2 ») ; `s02-a-partie-soignee` (bras gauche vert au HUD de a) ; `s03-a-refus`
(« Seul un médecin sait faire ce soin. ») ; `s04-a-ecran-de-b` (« Patient : Maelle », bras seuls ouverts, le reste
« Intacte ») ; `s05-b-bras-bande` (bras gauche orange au HUD de b) ; `s06-a-soin-en-cours` (« Soin en cours, ne
bougez pas. », barre de progression) ; `s07-a-interrompu` (« Soin interrompu : rien n'est consommé. », b à 4 blocs).
La seringue d'essai (`test_medical`, sans le pack) n'a ni texture ni nom traduit : attendu pour un objet d'essai.

Non-régression du protocole : `deux-clients.ps1 -Mode duo` (T4, `09-030908-deux-clients`) : a « bilan : TOUT PASSE, 42
image(s), 228 pas réussis », b « bilan : TOUT PASSE, 21 image(s), 133 pas réussis », « 0 alerte(s) ».

### E2E sur serveur dédié avec le pack

| Essai | Résultat |
|---|---|
| Étape seule, monde neuf `e2e-m1t8-seule` (`m1t8-seule-09-031813`) | rouge, premier passage « 13 PASS, 3 FAIL » : `e2esoins medecin … marbledsfirstaid:stimpack` refusé par la console (« Expected whitespace to end one argument ») ; l'objet passe désormais entre guillemets |
| Étape seule, monde neuf `e2e-m1t8-seule2` (`m1t8-seule-09-032617`) | premier passage « 16 PASS, 0 FAIL, bilan TOUT PASSE » ; relance « 3 PASS, 0 FAIL, bilan TOUT PASSE » |

Relevés de l'étape seule (`m1t8-seule-09-032617`), tels quels : Dev désopé, citoyen, sain, deux stimpacks de Medical
Remedies (`marbledsfirstaid:stimpack`) ; chute de 40 blocs sur une dalle à y=200 (vrai chemin de la chute) : vivant,
blessé, somme 6,80, effet vu du client ; déconnexion puis reconnexion : effet vu du client, somme 6,80 ; vrai clic
droit au stimpack : message « Only a Doctor knows how to give this care. » (client en anglais), aucun écran, pile de 2
chez le client et chez le serveur ; médecin simulé (`e2esoins medecin`, joueur de test « Docteur ») : « ouvert=true,
choisi=true, role=medecin, pile=2 », puis soin fini, un stimpack consommé chez lui, « LEFT_ARM avant 0.77, serveur 2.37,
client 2.37 » (+1,6) ; nouvelle chute : au plancher ; Dev rendu opérateur. Relance du serveur : « Dev est toujours
blessé : effet vu du client, parties au plancher (6.80) » ; Dev soigné, rendu à son rôle, ramené à son point de départ.

| Essai | Résultat |
|---|---|
| Passage complet, monde `e2e-m1t8-complet2` | rouge sans rapport avec l'étape : `provisions non recues` (une passe précédente, tuée en cours de lot pendant qu'un autre lot avait désopé Dev, l'avait laissé hors de `ops.json` ; Dev rétabli à la main dans `run-server/ops.json`) |
| Passage complet, monde `e2e-m1t8-complet3` (`m1t8-complet-09-052723`) | premier passage « 580 PASS, 0 FAIL » ; relance rouge : `relance : le joueur porte 0 cuivres … stats` : « Starting money » 3 emeralds 5 golds au lieu de 3 emeralds. Contrôle A/B (`E2E_SANS_SOINS`, monde `e2e-m1t8-ab`, `m1t8-complet-09-062532`) : « 571 PASS » puis relance « 183 PASS, 0 FAIL » : l'étape en était la cause. Cause lue au code (`StartingMoney.grantIfNew`) : le médecin simulé « Docteur » est un joueur neuf pour l'économie, son entrée créait une somme de départ de 5 golds après la référence des stats |
| Correctif : `e2esoins medecin` note l'UUID du médecin au registre de départ avant son entrée | — |
| Passage complet, monde `e2e-m1t8-complet4` (`m1t8-complet-09-070957`) | premier passage « 580 PASS, 0 FAIL, bilan TOUT PASSE » ; relance « 183 PASS, 0 FAIL, bilan TOUT PASSE » ; `guet.log` « 0 alerte(s) » |

Écarts avec le plan : (1) le soignant ne peut pas marcher écran de soin ouvert (les touches vont à l'écran) : au banc
`duo-soins`, c'est le patient (b) qui recule pendant le soin de a ; même règle d'interruption des deux côtés
(`TreatmentService`, 0,5 bloc), mais le cas « le soignant bouge » n'est pas joué au banc ; (2) `RelevesBanc.java` n'a pas
eu besoin d'être modifié ; (3) au passage complet, la persistance du blessé après relance n'est pas rejouée (l'étape
rend Dev soigné avant le lot 5) ; elle l'est par l'étape seule ; (4) le client d'acceptation a joué le zombie avant la
chute (l'ordre du plan est chute puis zombie) : le joueur est remis sain entre les deux pour que chaque scène parte
d'un état connu.

Observation de jeu (à voir à la tâche 9) : après une grosse chute, First Aid répartit le reste sur toutes les parties
(tête 1,00, torse 1,20, autres 0,77) ; la tête tenue à son minimum garde le joueur blessé tant qu'on ne la soigne
pas, quel que soit le membre bandé. Un joueur qui bande une jambe et reste blessé n'a aucun indice sur la tête dans
l'écran de soin. Le comportement est conforme à la règle de `WoundFloor.isWounded` (cahier : tête et torse au
minimum), c'est un point d'ergonomie, pas un défaut du code.

## Tâche 9 : vérification finale, wiki et liste d'essais (09/12/2026)

Pas d'export de jar. Un seul agent, aucun sous-agent : la relecture externe du wiki n'a donc pas été faite.

### Comptes et lots

| Contrôle | Résultat |
|---|---|
| JUnit `--rerun` (tâche `test` exécutée) | 2 220 tests, 0 échec |
| GameTests sans le pack (`09-074354`) | 1 522 réussis, 0 échec |
| GameTests avec le pack (`09-074732`) | 1 522 réussis, 0 échec |
| Banc à deux clients et E2E | voir « Tâche 8 » plus haut (`duo-soins` `09-030337`, E2E `m1t8-seule-09-032617` et `m1t8-complet-09-070957`) |

Incident de verrou : `skyzer_adventure_beyond` a écrasé ma ligne du verrou à 07:44 et à 07:50, ce qui a fait tourner deux
serveurs de GameTests en même temps. Rien n'a été arrêté ni forcé ; les deux passes sont allées à leur terme, sans échec.

### Wiki (chapitre Médecin, v2)

- Atelier : chapitre `medecin` (`ScenesMedecin`, trois scènes `soigner`, `autrui`, `blesse`), joué sur un vrai client en survie
  (journaux `09-075512`, `09-080026`, `09-080241`) : « terminé : 7 images, sans erreur ». Chaque image a été regardée.
- Les gestes (clic droit, accroupi + clic droit) sont de vrais clics ; le contrôle serveur de la scène `soigner` relit le
  bras à 2,0 et la pile à 7.
- Limite de l'atelier : la souris est remise hors image à chaque image, donc aucune infobulle ni survol dans les captures ;
  l'écran de soin est montré par des repères. Le refus citoyen n'a pas de capture (Robin est opérateur) : le message est écrit.
- `electricite.json`, article « cloture » : ne tue plus, touche les bras, fatigue de 5 s.

### Non prouvé et limites

- First Aid répartit le reste d'une grosse chute sur toutes les parties (tête 1,00, torse 1,20, autres 0,77 mesurés).
- La tête à son minimum garde le joueur blessé quel que soit le membre bandé, et l'écran de soin ne le dit pas.
- Le cas « le soignant bouge pendant le soin » n'est pas joué sur client réel (prouvé par GameTest et par le recul du patient au banc).
- La persistance du blessé après relance n'est rejouée qu'à l'étape seule de l'E2E.
- Pack complet (Embeddium, Oculus) sur le mini PC : jamais lancé avec ce lot.
- PvP mortel jusqu'au lot M2 ; objets de soin fabricables par tous jusqu'au lot M3 ; aucun saignement jusqu'au lot M4 ; Mac à puce Apple jamais vu.
- Relecture externe du wiki non faite (aucun sous-agent permis pour cette tâche).
