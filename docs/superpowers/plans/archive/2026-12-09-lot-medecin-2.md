# Lot M2 : À terre par un joueur, plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development to implement this plan
> task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**But :** un joueur ne tue plus un autre joueur. Un coup qui viderait la tête ou le torse sous les coups d'un **vrai
joueur** met la victime **à terre** : elle rampe, ne peut ni se servir d'un objet ni frapper, peut parler, voit le temps
qui lui reste. **Chaque médecin connecté** est prévenu (nom, distance) et voit un **repère** que personne d'autre ne
voit. Le médecin la **relève** par un soin, ou presque aussitôt au **défibrillateur** (objet à batterie, fabriqué par
l'ingénieur). Sans médecin, elle se **relève seule au bout de 5 minutes**, au plancher des blessés. Un autre joueur peut
l'**achever** : rien ne change pour elle (pas de mort, pas de temps en plus), mais une **trace** reste pour la police.
Tout relevage laisse une **convalescence** de quelques minutes. Le **stéthoscope** d'Hospitals sert enfin : diagnostic
complet pour le médecin, « respire, saigne, à terre » pour les autres. Le vide et `/kill` tuent toujours.

**Architecture :** dans le paquet `dev.oneforallsurvival.medical`, à côté du lot M1. L'origine d'un dégât (monde,
joueur, toujours mortel) est tranchée par une seule fonction (`DamageOrigin`), que `WoundEvents` (plancher du monde,
M1) et `DownedService` (à terre, M2) lisent toutes deux, dans le même écouteur de `FirstAidLivingDamageEvent`. L'état
« à terre » **fait foi dans les données persistantes du joueur** (`Player.PERSISTED_NBT_TAG`, comme `TradeEscrow`) ;
l'effet `oneforallsurvival:downed` n'en est que la vue (durée = temps restant), réposé s'il disparaît, et c'est par lui
que le client sait qu'il est à terre (ramper, gestes coupés, écran du temps restant), sans paquet de plus. Les règles
chiffrées sont pures et testées en JUnit (`DownedRules`, `ConvalescenceRules`, `Diagnosis`, `DefibrillatorRules`). Deux
paquets neufs (repères des médecins, diagnostic), une seule montée de protocole. Les traces de mise à terre et
d'achèvement vont dans un registre caché plafonné (`AssaultTraces`, données du monde), lu par l'équipe seule, que le lot
P5 de la police reprendra.

**Tech Stack :** Forge 47.4.28, Java 17, First Aid 1.20.1-1.1 (obligatoire depuis M1), Medical Remedies 1.3.0.0,
Hospitals 4.0.0, Create (recette du défibrillateur, comme le poste à souder), JUnit, GameTests (sans puis avec le
pack), banc à deux vrais clients (`tools/minecraft/deux-clients.ps1`), E2E sur serveur dédié avec le pack
(`runServer` + `runE2eClient -PwithPack`).

**Spec :** [le métier de médecin](../../specs/archive/2026-11-08-metier-medecin-design.md) : §1 (« un joueur mis à terre par un
autre joueur est secouru, ou se relève seul au bout de 5 minutes »), §2 (échec : « un joueur bloqué à terre sans
médecin connecté, sans aucune issue »), §4 (actions réservées : défibrillateur, diagnostic complet au stéthoscope),
features **38 B** (à terre), **39** (défibrillateur), **40** (stéthoscope), **45** (convalescence), §8 (GameTests « un
coup mortel d'un joueur met à terre », « le garde-fou relève au bout du délai », « le vide tue quand même » ; scénario
d'acceptation de l'état à terre à deux clients), §9 (décisions des 2026-11-11 et 2026-12-03), §10 (« À vérifier au lot
M2 »). Police : [feature 57](../../specs/archive/2026-11-08-metier-policier-design.md) (trace cachée de la mise à terre et de
l'achèvement ; le constat et la nature de la blessure restent au lot P5).

**Base :** le lot M1 **fini** (tâches 7 à 9 commitées : ce plan ne commence pas avant), [plan
M1](2026-12-05-lot-medecin-1.md), [vérification M1](../../../verifications/lot-m1.md). Le poste à souder (lot 2 :
`ItemBattery`, `WelderItem`, recharge accroupi), l'établi d'ingénieur (lot 1 : une recette de table d'un objet du mod
y part d'elle-même, fait E8 du M1), les urgences du téléphone (T3 : `EmergencyService`), la cagoule
(`NameVisibility`).

## Découpage

Le plan M1 (« Découpage du cahier en lots ») a fixé M2 = **38 B, 39, 40, 45**. Ce plan le suit, avec deux reports
établis à l'écriture (faits E1, E2 ci-dessous) :

| Partie | Dans ce lot | Reporté |
|---|---|---|
| 38 B | Tout : mise à terre par un joueur, ramper, gestes coupés, temps restant, alerte et repère des médecins, relevage (médecin, défibrillateur, garde-fou), déconnexion, mobs, achever et trace | La condition « aucun saignement grave en cours » : sans objet tant que le saignement n'existe pas (M4) ; elle s'écrira avec lui, aucune garde vide n'est posée ici |
| 39 | Tout | — |
| 40 | Diagnostic du médecin (parties, blessé, à terre et temps restant, convalescence, effets) et des autres | Lignes saignement, fracture suspectée, infection (M4) ; nature de la blessure pour le constat de police (P5) |
| 45 | Effet, durée, non-cumul, après chaque relevage | « Deux fois plus vite au lit d'hôpital » : le lit d'Hospitals est un bloc décoratif sans geste (E2) ; s'allonger au lit est la feature 44 (M6). **Question Q5** |

## Ce qui existe déjà (relu dans le code le 09/12/2026, `5bbe7fd`)

| Pièce | Où | État |
|---|---|---|
| Plancher du monde | `WoundEvents.onFirstAidDamage` (priorité `LOWEST`), `WoundFloor.clamp`, `FirstAidBody.adjustDamage(event, DamageRule)` | livré (M1, tâche 6) ; un dégât d'un vrai joueur **tue encore** (Q3 du M1) |
| Origine d'un dégât | `WoundEvents.isWorldDamage(DamageSource)` : faux si tag `oneforallsurvival:always_lethal` ou auteur `ServerPlayer` hors `FakePlayer` | à remplacer par `DamageOrigin` (tâche 1) |
| Blessé | `WoundEvents.update`, `isWounded` ; effet `MedicalRegistry.WOUNDED` (`WoundedEffect`, vitesse par attribut, `getCurativeItems` vide) ; minage par `onBreakSpeed` ; sprint coupé par `mixin/client/LocalPlayerMixin` → `WoundedClient.beforeMove` | livré ; modèle des effets `downed` et `convalescent` |
| Réglages | `MedicalConfig` (`oneforallsurvival-medical.toml`, section `medical`) : `firstAidCap`, `floorHearts`, `criticalLimbFloor`, `woundedSpeed`, `woundedMining` | à compléter |
| Soin ciblé | `TreatmentService` (`open`, `choose`, `tick`, `finish`, `stillValid`, `reachRefusal` privé, `onLivingAttack` en `LOWEST` qui **ignore un coup annulé**), `CareRules` (`healed`, `brings`, `interrupted`, `fromVanilla`), `CareGate` (`mayUse`, refus par `RightClickItem`, `EntityInteract`, `AttackEntityEvent`), `CarePackets` (`Open` 45, `Choose` 46, `Progress` 47, `Takeover` 48) | livré ; le relevage s'y branche (tâche 5) |
| Écran de soin | `client/CareScreen`, `CareScreenLayout` (silhouette des huit parties, testée en JUnit), `CareScreenState`, `CareClient` | livré ; la silhouette sert au diagnostic (tâche 7) |
| Corps | `FirstAidBody` (`parts`, `part`, `healTo`, `set`, `index`, `adjustDamage`) | livré ; seul contact avec First Aid |
| Réserve de rôle | `RoleGate.canDoDoctorWork`, `requireDoctor`, `isDoctor(RoleBook, UUID)`, clé `doctor_only` | livré |
| Stéthoscope | `hospitals:stethoscope` dans le tag `oneforallsurvival:medical_care` et dans `medical_items/hospitals.json` (sans valeur) | **un citoyen est refusé** aujourd'hui (message « Seul un médecin… ») : à sortir de la réserve (tâche 7) |
| Batterie d'objet | `machine/ItemBattery` (`stored`, `store`, `spend`, `Prepaid`, recharge accroupi sur une source) ; `WelderItem` ; `MachineConfig.welderCapacity` (2 000 FE) ; recette `recipes/welder.json` (sans forme, condition `create` chargé) | modèle du défibrillateur |
| Canal réseau | `BenchNetwork.PROTOCOL = "18"` ; derniers identifiants 45 à 48 | à monter d'un cran (tâche 4) |
| Urgences 15 | `phone/call/EmergencyService` (`responders` : connectés, vivants, du rôle `medecin`, hors `FakePlayer`) | livré ; modèle de l'alerte |
| Cagoule | `identity/NameVisibility.hidesName(Player)`, `maskedName()` | livré |
| Joueurs d'essai | `JoueurDeTest` (devcontent : vrai `ServerPlayer` sur connexion embarquée, paquets reçus lisibles), utilisé aussi par les étapes E2E côté serveur | livré |
| Police | aucun paquet `police` dans `src/` (lot P1 planifié, non livré) | la trace va dans un registre du médecin |

## Faits établis à l'écriture du plan (09/12/2026, `javap` des jars du cache Gradle, rien d'exécuté)

| # | Fait | Source | Conséquence |
|---|---|---|---|
| E1 | `net.derpymeow.hospitals.item.StethoscopeItem` étend `Item` : constructeur (pile de 64) et `appendHoverText` seulement, **aucun `use` ni `interactLivingEntity`** | `javap -c -p`, jar Hospitals `h2fZRbSr` | Le diagnostic est tout entier au mod ; rien d'Hospitals à annuler |
| E2 | `HospitalBedBlock` étend `Block` : forme, orientation, lumière ; **ni `use`, ni sommeil, ni siège** | `javap -p` | « Au lit d'hôpital » n'existe pas encore : Q5 |
| E3 | Aucun défibrillateur dans Hospitals (liste du jar : `defib` absent) | `unzip -l` | Objet du mod |
| E4 | `Player.setForcedPose(Pose)` / `getForcedPose()` existent (ajout de Forge) ; `Player.updatePlayerPose` les lit | `javap` du jar Forge mappé 47.4.28 | Ramper par une pose forcée, posée des deux côtés (F3) |
| E5 | `MobEffectEvent.Remove` porte `@Cancelable` ; `LivingEntity.removeAllEffects` le publie pour **chaque** effet et saute le retrait s'il est annulé (offsets 51 à 68) | `javap -c` | Le lait, `curative_pills` de Medical Remedies ou un autre mod ne retirent ni `downed` ni `convalescent` ni `wounded` ; `removeEffect(MobEffect)` poste le même événement : notre propre retrait passe par un drapeau (tâche 0) |
| E6 | `LivingChangeTargetEvent` porte `@Cancelable` ; `Mob.setTarget` le publie (`ForgeHooks.onLivingChangeTarget`) et garde l'ancienne cible s'il est annulé | `javap -c` | Les mobs ne prennent plus pour cible un joueur à terre ; mobs à cerveau (piglin, warden) : F5 |
| E7 | `ServerPlayer.restoreFrom` recopie `PlayerPersisted` de l'ancien joueur (offsets 297 à 319) | `javap -c` | L'état à terre survivrait à une mort par le vide : il s'efface à la mort (F6) |
| E8 | Un coup annulé n'interrompt pas un soin (`TreatmentService.onLivingAttack` : `isCanceled` → rien) ; un `FirstAidLivingDamageEvent` annulé recharge le modèle d'avant (E1 du M1) | code, `lot-m1.md` | Achever : laisser passer `LivingAttackEvent` (le relevage en cours s'interrompt), annuler le dégât dans `FirstAidLivingDamageEvent` |

## Faits à prouver avant de s'appuyer dessus (tâche 0)

| # | Fait supposé | Tâches | Si faux |
|---|---|---|---|
| F1 | Pour un dégât d'un vrai joueur, relever la partie critique dans `getAfterDamage()` (sans annuler) empêche la mort comme pour le monde (F1 du M1), aussi par flèche (tireur) et TNT allumée (`PrimedTnt.getOwner`) ; un coup de `Float.MAX_VALUE` d'un joueur reste mortel (First Aid tue sans événement, constat M1 tâche 6) | 1 | Même repli que M1 (`LivingDeathEvent`) ; le cas `MAX_VALUE` est noté en limite |
| F2 | Annuler `FirstAidLivingDamageEvent` sur un joueur à terre ne laisse aucun dégât, ni vanilla ni First Aid, et `LivingAttackEvent` est déjà passé (le soin en cours s'interrompt) | 2, 5 | Annuler `LivingHurtEvent` en plus |
| F3 | `setForcedPose(Pose.SWIMMING)` posée côté serveur **et** côté client (d'après l'effet `downed`) fait ramper sur terre, sans retour debout ni saut d'image ; la hitbox de 0,6 bloc ne coince pas le joueur sous un plafond au relevage | 3 | Mixin sur `Player.updatePlayerPose` (même condition) |
| F4 | Un effet sans durée infinie mais long (6 000 tics) se décompte seulement quand le joueur est connecté, se sauve avec lui et revient au client à la connexion avec sa durée restante | 1, 3 | Le temps restant part dans un paquet à la connexion |
| F5 | Zombie, squelette, araignée, creeper, piglin hostile, loup sauvage : aucun ne garde ni ne reprend pour cible un joueur à terre (`LivingChangeTargetEvent`, cibles de comportement comprises) ; à défaut, `LivingAttackEvent` annulé suffit à ce qu'aucun ne le touche | 1 | Garde par `LivingAttackEvent` seule, cible laissée (consigné) |
| F6 | `PlayerPersisted` est recopié après une **mort** (pas seulement au retour de l'End) : l'état doit s'effacer sur `LivingDeathEvent` | 1 | Effacement inutile mais sans danger |
| F7 | Le serveur de GameTest accepte le combat entre joueurs une fois `pvp` levé et la protection d'entrée retirée (constat M1, tâche 6) ; un `JoueurDeTest` agresseur passe pour un `ServerPlayer` hors `FakePlayer` | 1, 2 | Le dégât d'essai est fait par `DamageSource` construit à la main (`playerAttack`) |
| F8 | Liste des GameTests, étapes E2E et automates qui comptent sur la **mort d'un joueur tué par un autre** (`BlesseGameTests.uneFlecheDUnJoueurTue`, mutations du M1, `E2e*`, `TelephoneShots`) | 1 | Essais réécrits à la tâche 1 |
| F9 | Un écran de jeu ouvert (inventaire, coffre, téléphone) chez un joueur qui tombe à terre : ce qu'il advient (fermé par le serveur ou non) | 3 | `closeContainer` à la mise à terre |
| F10 | Le rendu d'une colonne de lumière par `RenderLevelStageEvent` (étape `AFTER_TRANSLUCENT_BLOCKS`) se voit à la distance de rendu, à travers rien (pas au travers des murs), sans coût mesurable à 20 repères | 4 | Repère réduit à l'icône à l'écran (option B de Q3) |

## Global Constraints

- Textes joueurs en français avec accents (`fr_fr` et `en_us`) ; jamais « SolarTown ». Le serveur fait foi : le client
  n'affiche que ce qu'il reçoit (effet, paquet) et chaque geste est revérifié au serveur (objet en main, même pile,
  patient à portée et en vue, rôle, patient toujours à terre).
- **Plus aucune mort de joueur** hors des types du tag `oneforallsurvival:always_lethal` (le vide, `/kill`) et d'un coup
  de `Float.MAX_VALUE` (limite de First Aid, F1). Le monde laisse **blessé** (M1, inchangé) ; un vrai joueur met **à
  terre**.
- Une seule fonction dit l'origine d'un dégât (`DamageOrigin.classify`) ; `WoundEvents` et `DownedService` la lisent ;
  aucune autre classe ne compare l'auteur d'un dégât.
- L'état à terre vit dans `PERSISTED_NBT_TAG` (clé `oneforallsurvival_downed`) ; l'effet `downed` en est la vue, réposé
  au tic de recalcul s'il manque ; rien ne retire nos trois effets sauf notre code (garde de `MobEffectEvent.Remove`,
  E5).
- First Aid : toute lecture ou écriture des parties passe par `FirstAidBody` ; règles chiffrées pures
  (`DownedRules`, `ConvalescenceRules`, `DefibrillatorRules`, `Diagnosis`), testées à leurs bornes.
- Droits : un `FakePlayer` n'est jamais médecin ni « joueur » auteur ; contournement de l'équipe par `hasPermissions(2)`
  (relevage par commande, lecture des traces) ; un refus envoie un message clair, une fois par geste.
- **Repère et alerte : aux médecins seulement** (rôle `medecin`, hors `FakePlayer`, connectés, autres que la victime).
  Un citoyen ne reçoit **aucun** paquet de repère (essai sur les octets reçus par un `JoueurDeTest` citoyen).
- Traces : registre caché, plafonné, lu par commande de niveau 2 seulement ; le nom de l'agresseur n'est montré à
  aucun joueur (feature 57 de la police).
- Paquets bornés à la construction ; `toString` des `record` qui portent un identifiant de joueur masqué ; protocole
  **une seule montée pour le lot**, à la valeur en vigueur + 1 au moment de la tâche 4 (« 19 » si personne n'a monté
  depuis M1), avec l'essai « client à l'ancien protocole refusé ».
- Réglages dans `oneforallsurvival-medical.toml` ; un GameTest qui change un réglage (délai du garde-fou raccourci) a
  son lot, le rend en `@AfterBatch`, guetteur de fichiers neutralisé (`ConfigSansRelectureDEssai`, leçon du 2026-12-03).
- GameTests : 8 par lot au plus ; `@AfterBatch` qui fait partir les joueurs d'essai, efface l'état à terre et rend
  vie, effets, rôles et réglages ; espace fermé (pourtour + plafond) pour tout essai qui garde un joueur plusieurs
  secondes ; protection d'entrée levée et `pvp` posé le temps du coup (constat M1) ; `doTick()` avant de lire une vie
  vanilla (F11 du M1) ; chaque lot passé **sans puis avec le pack**.
- Visuels finaux faits par Claude dans le style bricolage et récupération : icônes des effets « À terre » et
  « Convalescence », écran du temps restant, repère, texture du défibrillateur, fiche de diagnostic ; chaque état
  capturé et regardé aux deux tailles (1280 × 720 et interface 320 × 240).
- Lancements : verrou Minecraft du poste (`C:\Users\killi\.claude\lancement-minecraft.txt`, procédure du `CLAUDE.md`
  global, à donner à tout sous-agent qui lance), heure de fin annoncée et réveil programmé ; compiler
  `compileJava compileTestJava compileDevcontentJava` avant la prise ; aucune compilation pendant un lancement ; clients
  sur le second écran sans prise de souris ; `--args=--username=Robin` pour les captures du wiki.
- Wiki dans le même travail que le changement visible, selon [docs/wiki-instructions.md](../../wiki-instructions.md)
  lu **en entier** (chemin à donner à tout agent qui y touche).
- Commits par chemins (`git commit -F <fichier> -- <chemins>`), jamais `-A`, `-N` ni `.`, jamais les fichiers indexés
  « A » d'une autre session ; on travaille sur `main`. **Pas d'export de jar** sans accord de Killian.

## Review Focus

1. **Un joueur qui meurt encore** : coup d'épée, flèche, trident, TNT allumée par un joueur, coup critique, plusieurs
   coups dans le tic, coup sur un joueur déjà blessé au plancher : à terre, jamais mort. Le vide et `/kill` tuent,
   à terre ou non. Tests : `ATerreGameTests` (tâche 1), `uneMortParLeVideEffaceLEtat`.
2. **Un joueur coincé à terre** (échec du cahier §2) : déconnexion, relance du serveur, changement de dimension,
   état effacé par un autre mod (`removeAllEffects`, lait, pilules), réglage changé pendant l'attente : le garde-fou
   relève toujours, au plus tard au délai restant. Tests : `GardeFouGameTests` (tâche 1), E2E de la tâche 8.
3. **Un joueur à terre qui agit encore** : objet en main (clic droit, usage en cours au moment de tomber, arc bandé),
   coup, bloc posé ou cassé, interaction avec une entité, écran déjà ouvert : rien ne passe, sauf ce que Q4 permet.
   Tests : `ATerreGestesGameTests` (tâche 1), client réel (tâche 8).
4. **Achever qui change quelque chose** : temps rallongé, mort, dégât qui passe, trace en double à chaque coup, trace
   qui nomme l'agresseur à un joueur. Tests : `AcheverGameTests` (tâche 2).
5. **Repère ou alerte qui fuit** : un citoyen, un policier, un `FakePlayer`, l'équipe sans rôle de médecin reçoivent
   un paquet de repère ; un médecin qui perd son rôle le garde. Test : `AlerteGameTests` (tâche 4), octets reçus.
6. **Relevage contourné** : citoyen avec un défibrillateur, défibrillateur vide ou en délai, paquet forgé (autre
   patient, patient debout, 20 blocs), bandage de fortune ou pansement sur un joueur à terre (soigne, ne relève pas).
   Tests : `ReleveGameTests` (tâche 5), `DefibrillateurGameTests` (tâche 6).

---

## Décisions de Killian déjà prises (cahier, §9 et plan M1)

- **2026-11-11** : un joueur à terre peut être **achevé**, avec une trace, mais il **ne meurt pas** : il attend un
  médecin ou le garde-fou des 5 minutes.
- **2026-12-03** : le monde ne met plus à terre ; **à terre seulement par un autre joueur** ; **relèvement seul au bout
  de 5 minutes**, au plancher des blessés et avec la convalescence ; la protection de 5 minutes contre les mobs après un
  relevage est **supprimée**.
- **05/12/2026 (M1)** : Q2 A, plancher sur la barre de vie (2 cœurs), tête et torse gardent un demi-cœur ; Q4 B, aucune
  règle de mort pour un blessé coincé ; Q5 A, soins médicaux réservés au médecin même sur soi.

## Questions à Killian (répondues le 09/12/2026)

Fichier : `.superpowers/sdd/2026-12-09-lot-medecin-2/questions.md`. **Ces réponses font autorité** sur tout texte du
plan écrit avant elles (tâches 4 et 5 surtout).

| Question | Réponse de Killian | Tâches touchées |
|---|---|---|
| Q1. Comment le médecin relève sans défibrillateur | **B : geste main vide.** Un médecin accroupi, main vide, clic droit sur un joueur à terre : relevage de `doctorReviveSeconds` (10 s), interrompu comme un soin (bouger, coup, distance). Un soin médical sur un joueur à terre soigne la partie **sans** le relever. Le défibrillateur (tâche 6) reste. | 5, 6 |
| Q2. Ce qui compte comme « un joueur » qui met à terre | A : coup direct, projectile (son tireur), TNT allumée par un joueur ; feu, lave, clôture, loup, déployeur, pièges : le monde (blessé) | 1 |
| Q3. Le repère des médecins | **Colonne de lumière rouge + repère à l'écran** : une icône au bord de l'écran (ou à l'endroit du blessé s'il est dans le champ) qui indique la direction à suivre, avec nom et distance, à la manière de Xaero's Minimap. Le repère se met à jour **tout de suite** quand le blessé se déconnecte, est relevé (médecin, garde-fou, défibrillateur, staff `/medical revive`), meurt ou change de monde. | 4 |
| Q4. Ce que peut faire un joueur à terre | A : ramper, parler, **et se servir de son téléphone** ; rien d'autre | 1, 3 |
| Q5. Convalescence « deux fois plus vite au lit d'hôpital » | A : **reportée au lot M6** (s'allonger au lit d'hôpital, feature 44) | 5 |
| Q6. Ce que le stéthoscope d'un citoyen dit d'un joueur à terre | A : « **respire faiblement**, à terre, a besoin d'un médecin » | 7 |

Conséquences : tâche 4, ajouter le rendu du repère à l'écran (GameTests et captures : blessé hors champ, derrière soi,
dans le champ) et les essais `leRepereDisparaitALaDeconnexion`, `leRepereDisparaitAuRelevageParLeStaff`,
`leRepereDisparaitALaMort`. Tâche 5 : `leMedecinReleveMainVide`, `unSoinMedicalNeRelevePas`,
`unCitoyenMainVideNeRelevePas` remplacent `leMedecinReleveParUnSoinMedical` ; `Open` ne passe pas en « relevage ».

## Choix de l'auteur (cas limites, l'option la plus simple ; contestables)

- **À terre est un état, pas une vie.** On y entre par un coup mortel d'un joueur, on n'en sort que par un relevage
  (médecin, défibrillateur, garde-fou, commande de l'équipe) ou la mort par le vide ou `/kill`. Un pansement de
  citoyen soigne la partie choisie (plafond inchangé) mais ne relève pas.
- **Vie à terre** : la partie critique qui tomberait à zéro reste à `criticalLimbFloor` (1 point, réglage du M1), sans
  dépasser sa valeur d'avant ; les autres parties gardent le dégât. Un joueur à terre ne perd plus rien : tout dégât
  qui n'est pas « toujours mortel » est annulé (mobs, monde, joueurs).
- **Vie au relevage** : garde-fou → remonté **au plancher des blessés** (somme des parties au plancher, tête et torse à
  `criticalLimbFloor` au moins ; jamais de baisse) ; médecin (Q1 A) → au plancher, puis le soin de l'objet sur la partie
  choisie ; défibrillateur → au plancher **+ 1 cœur** (`defibBonusHearts`), réparti sur la tête et le torse d'abord.
- **Temps à terre** compté sur le temps **connecté** (cahier : « on revient à terre, avec le temps restant ») ; durée
  `downedSeconds` 300. Achever ne le rallonge pas, un relevage manqué non plus.
- **Ramper** : pose forcée `SWIMMING` (ramper vanilla) et vitesse −50 % de plus (`downedSpeed`) ; ni saut, ni sprint, ni
  accroupi.
- **Gestes coupés à terre** (serveur, et client pour ne pas lancer l'animation) : `RightClickItem`, `RightClickBlock`,
  `EntityInteract`, `AttackEntityEvent`, `LeftClickBlock` et vitesse de minage nulle, pose de bloc ; un usage en cours
  (arc, nourriture) est arrêté à la chute ; un écran de conteneur ouvert est fermé (F9). Jeter un objet reste possible
  (ce n'est pas « utiliser ») ; le chat aussi. Exception de Q4 : le téléphone du mod (`PhoneItem`).
- **Achever** = tout coup d'un vrai joueur (selon Q2) sur un joueur à terre ; le dégât est annulé dans
  `FirstAidLivingDamageEvent`, mais le coup interrompt un relevage en cours (E8). **Une trace par agresseur et par mise
  à terre** (les coups suivants du même agresseur ajoutent un compte à la même ligne) : pas de registre rempli par un
  joueur qui frappe en boucle.
- **Trace** : registre `AssaultTraces` (données du monde, plafonné à `assaultTraceMax` 500 lignes, les plus anciennes
  partent) : date du monde et date réelle, victime, agresseur, nature (`DOWNED` ou `FINISHED`), nombre de coups, objet
  tenu par l'agresseur, type de dégât, lieu. Lu par `/medical traces [joueur]` (niveau 2). Le lot P5 de la police le
  lira pour le constat ; rien n'est montré aux joueurs avant.
- **Se blesser soi-même** (sa propre flèche, sa TNT) compte comme le monde : blessé, pas à terre.
- **Alerte** : à la mise à terre, chaque médecin connecté reçoit au chat « ⚠ Robin est à terre à 42 blocs (nord-est). »
  (« dans un autre monde » si la dimension diffère), avec le nom tel que le Tab le montre (masqué sous une cagoule). Un
  médecin qui se connecte pendant qu'un joueur est à terre reçoit la même ligne. Rien au relevage, sauf la fin du
  repère. Aucune alerte automatique par le téléphone (le 15 existe pour ça).
- **Repère** : envoyé aux médecins de la même dimension, une fois par seconde s'il a changé ; le client le dessine et
  l'efface quand il n'arrive plus. L'équipe du serveur ne le voit pas sans le rôle de médecin (cahier : « uniquement
  par les médecins »).
- **Défibrillateur** : batterie de 3 000 FE (`defibCapacity`), 1 000 FE par choc (`defibCost`), geste de 1 s
  (`defibUseTicks` 20, mêmes interruptions qu'un soin), délai de 10 s entre deux chocs (`defibCooldownSeconds`,
  `ItemCooldowns`) ; recharge accroupi sur une source, comme le poste à souder. Sur un joueur debout : refusé sans rien
  dépenser. Recette sans forme, condition `create` chargé : 1 cellule de batterie, 2 plaques de cuivre, 1 fil, 1
  redstone, 1 laine → partie à l'établi d'ingénieur sans rien faire (E8 du M1). Le cahier le classe chez l'ingénieur
  (« choix de l'auteur du document », §9) : gardé.
- **Convalescence** : effet `oneforallsurvival:convalescent`, `convalescenceSeconds` 300, marche −10 %, minage −15 %,
  pas de sprint ; donné à **tout** relevage ; **ne se cumule pas** (durée = le plus grand du reste et d'une durée
  pleine, jamais la somme) ; le lait ne l'enlève pas. Il se cumule avec « Blessé » (deux causes distinctes ; les
  modificateurs de vitesse se multiplient : 0,8 × 0,9 = 0,72).
- **Stéthoscope** : sorti de la réserve des soins (tag `medical_care`, `hospitals.json`) ; nouveau tag
  `oneforallsurvival:stethoscopes` (`hospitals:stethoscope` en `"required": false`, objet d'essai dans le
  devcontent). Clic droit sur un joueur à 3 blocs en vue (accroupi ou non), ou dans le vide pour soi. Médecin : fiche en
  lecture seule (silhouette et liste du `CareScreenLayout`, sans clic), avec blessé, à terre et temps restant,
  convalescence et temps restant, effets en cours. Autres : une ligne en barre d'action.
- **Commande de l'équipe** : `/medical revive <joueur>` (niveau 2) relève comme le garde-fou ; `/medical traces`
  (niveau 2). Aucune commande « mettre à terre » hors du devcontent.

### Task 0: Preuves préalables (aucun code de production)

**Files :**
- Create : `docs/verifications/lot-m2.md` (section « Preuves préalables »), sonde jetable `SondeM2GameTests`
  (devcontent, retirée avant le commit de la tâche)
- Lire : `WoundEvents`, `TreatmentService`, `CareGate` (état du dépôt après M1) ; `Player.updatePlayerPose`,
  `LocalPlayer.aiStep`, `Mob.setTarget`, `Brain` des piglins (`javap`) ; `src/devcontent` pour F8

- [ ] **Step 1 :** recopier E1 à E8 dans `lot-m2.md` avec leur source, en relisant chaque offset cité.
- [ ] **Step 2 :** F8 : `grep` de `kill`, `die(`, `uneFlecheDUnJoueurTue`, `playerAttack`, `arrow(`, `LivingDeathEvent`
  dans `src/devcontent` et `src/test` ; pour chaque appel, « reste mortel » ou « à réécrire en tâche 1 ».
- [ ] **Step 3 :** F1, F2, F5, F6, F7 : sonde GameTest avec le pack (verrou, `-PwithPack`), un essai par cas, parties
  avant et après au journal ; agresseur `JoueurDeTest` (épée, flèche tirée, TNT allumée) ; mobs autour d'un joueur
  marqué à terre par la sonde (cible gardée ou non, coups reçus) ; mort par le vide d'un joueur porteur d'une clé dans
  `PlayerPersisted`.
- [ ] **Step 4 :** F4 : effet de 6 000 tics, départ, retour, relance du serveur d'essai ; durée lue avant et après.
- [ ] **Step 5 :** F3, F9, F10 attendent le premier client (tâches 3 et 4) : notés « à prouver ».
- [ ] **Step 6 :** verdicts dans `lot-m2.md` ; corriger ce plan si un fait tombe, avant la tâche 1 ; sonde retirée.

**Preuve de sortie :** dix faits « établi », « à prouver (tâche n) » ou « faux, voici la conséquence ».
**Estimation :** 3 à 4 h.

### Task 1: À terre par un joueur (serveur)

**Files :**
- Create : `medical/DamageOrigin.java`, `medical/DownedRules.java` (pur), `medical/DownedState.java` (lecture et
  écriture dans `PERSISTED_NBT_TAG`), `medical/DownedService.java`, `medical/DownedEffect.java`,
  `assets/oneforallsurvival/textures/mob_effect/downed.png`
- Modify : `medical/WoundEvents.java` (`isWorldDamage` remplacé par `DamageOrigin.classify` ; `update` ne pose pas
  « Blessé » sur un joueur à terre), `medical/MedicalRegistry.java` (effet, écouteurs), `medical/MedicalConfig.java`
  (`downedSeconds` 300, `downedSpeed` −0,50), `medical/CareGate.java` (un soignant à terre ne soigne pas),
  `lang/*.json` ; essais relevés en F8 (dont `BlesseGameTests.uneFlecheDUnJoueurTue`)
- Test : `DownedRulesTest`, `DamageOriginTest` (JUnit) ; GameTests `ATerreGameTests` (lot `medecin_aterre`),
  `ATerreGestesGameTests` (`medecin_aterre_gestes`), `GardeFouGameTests` (`medecin_aterre_temps`, délai réglé à 3 s)

**Interfaces :**
- Produces : `enum DamageOrigin { WORLD, PLAYER, ALWAYS_LETHAL }` ; `DamageOrigin.classify(DamageSource, LivingEntity
  victim) : DamageOrigin` (Q2 A : `PLAYER` si `getEntity()` est un `ServerPlayer` hors `FakePlayer` et autre que la
  victime, et si le coup est direct, un projectile ou une explosion de `PrimedTnt` ; `ALWAYS_LETHAL` pour le tag ;
  sinon `WORLD`).
- `DownedRules.keepAlive(float[] before, float[] after, int head, int body, float limbFloor) : float[]` (seule la partie
  critique qui tomberait à zéro est relevée, à `min(limbFloor, avant)` et au-dessus de zéro) ;
  `DownedRules.raiseTo(float[] current, int[] max, int head, int body, float targetPoints, float limbFloor) : float[]`
  (tête et torse d'abord jusqu'à `limbFloor`, puis le reste en proportion de ce qui manque à chaque partie ; jamais de
  baisse ; jamais au-dessus du maximum) ; `DownedRules.remainingAfter(int ticksLeft, int elapsed) : int`.
- `record DownedState(int ticksLeft, long sinceGameTime)` ; `DownedState.get(Player) : Optional<DownedState>`,
  `put(Player, DownedState)`, `clear(Player)`.
- `DownedService.isDowned(Player) : boolean` ; `knockDown(ServerPlayer victim, @Nullable ServerPlayer by, DamageSource)`
  ; `revive(ServerPlayer patient, Revival how) : boolean` avec `enum Revival { GUARD, DOCTOR, DEFIBRILLATOR, STAFF }`
  (vie au relevage selon « Choix de l'auteur ») ; écouteurs `onFirstAidDamage` (même écouteur `LOWEST` que le plancher :
  `WoundEvents` traite `WORLD`, `DownedService` traite `PLAYER` et tout dégât sur un joueur à terre), `onServerTick`
  (décompte, garde-fou, effet réposé), `onLoggedIn`, `onLivingDeath` (efface l'état), `onChangeTarget`,
  `onLivingAttack` (mob sur un joueur à terre : annulé), `onEffectRemove` (E5), gardes des gestes.

- [ ] **Step 1 : JUnit rouges.** `DamageOriginTest` (table : épée, flèche d'un joueur, flèche d'un squelette, TNT d'un
  joueur, TNT sans auteur, sa propre flèche, déployeur, loup apprivoisé, vide, `/kill`) sur des doubles de
  `DamageSource` ; `DownedRulesTest` : tête qui tomberait à 0 → 1, torse idem, membres intacts gardent leur dégât,
  partie déjà sous `limbFloor` non relevée au-dessus de son avant, `raiseTo` aux bornes (déjà au-dessus : rien ; tout à
  zéro : tête et torse puis proportion ; somme exacte au point près), NaN refusés.
- [ ] **Step 2 : GameTests rouges** (`medecin_aterre`, espace fermé, `pvp` posé) : `unCoupMortelDUnJoueurMetATerre`,
  `uneFlecheDUnJoueurMetATerre` (réécrit depuis `uneFlecheDUnJoueurTue`), `uneTntAllumeeParUnJoueurMetATerre`,
  `unZombieNeMetPasATerre` (blessé, pas à terre), `sePiquerSoiMemeNeMetPasATerre`, `leVideTueUnJoueurATerre`,
  `killTueUnJoueurATerre`, `unJoueurATerreNePerdPlusRien` (lave, zombie, joueur : parties inchangées).
- [ ] **Step 3 : GameTests rouges** (`medecin_aterre_gestes`) : objet en main refusé (pile intacte), coup refusé, bloc
  ni posé ni cassé, interaction avec un villageois refusée, usage en cours arrêté à la chute, téléphone permis (Q4 A),
  `lesMobsPerdentLaCible` et `lesMobsNeFrappentPlus` (zombie à côté, 10 s), soignant à terre refusé.
- [ ] **Step 4 : GameTests rouges** (`medecin_aterre_temps`, `@BeforeBatch` : `downedSeconds` 3) :
  `leGardeFouReleveAuDelai` (au plancher, encore blessé, effet `downed` parti), `partirEtRevenirGardeLeTempsRestant`
  (déconnecté 5 s : le temps n'a pas bougé), `uneMortParLeVideEffaceLEtat` (réapparu debout, F6),
  `lesPilulesNEnlevantRien` (`removeAllEffects`, lait : `downed` et `wounded` restent, état intact).
- [ ] **Step 5 :** implémenter ; vitesse par l'attribut de l'effet (modèle `WoundedEffect`), pose forcée côté serveur ;
  essais de F8 réécrits.
- [ ] **Step 6 :** passe complète sans puis avec le pack ; mutations vues rouges : `PLAYER` traité comme `WORLD` ;
  temps décompté hors connexion ; état non effacé à la mort ; `MobEffectEvent.Remove` laissé passer. Icône de l'effet
  finale, capturée dans l'inventaire et regardée. Commit « feat(m2): un joueur met à terre au lieu de tuer ».

**Estimation :** 6 à 9 h.

### Task 2: Achever, et la trace

**Files :**
- Create : `medical/AssaultTraces.java` (`SavedData` plafonné), `medical/MedicalCommands.java` (`/medical traces`,
  `/medical revive`, niveau 2)
- Modify : `medical/DownedService.java` (coup d'un joueur sur un joueur à terre : annulé, trace), `medical/MedicalConfig.java`
  (`assaultTraceMax` 500), `OneForAllSurvival.java` ou `MedicalRegistry` (commandes), `lang/*.json`
- Test : `AssaultTracesTest` (JUnit : plafond, ordre, une ligne par agresseur et par mise à terre, compte des coups,
  relecture NBT) ; GameTests `AcheverGameTests` (lot `medecin_achever`)

**Interfaces :**
- Produces : `record Trace(long gameTime, long epochMillis, UUID victim, UUID aggressor, Kind kind, int hits,
  ResourceLocation item, ResourceLocation damageType, GlobalPos where)` (`toString` masque les identifiants) ;
  `enum Kind { DOWNED, FINISHED }` ; `AssaultTraces.get(MinecraftServer)`, `record(Trace)`, `finish(UUID victim, UUID
  aggressor, …)` (ajoute ou incrémente la ligne `FINISHED` de cette mise à terre), `of(UUID victim) : List<Trace>`.

- [ ] **Step 1 : rouges.** `AssaultTracesTest` ; GameTests : `acheverNeTuePas`, `acheverNeRallongePas` (temps restant
  inchangé), `acheverLaisseUneTrace` (`FINISHED`, distincte de la `DOWNED`), `frapperEnBoucleNeFaitQuUneLigne` (dix
  coups → une ligne, 10 coups comptés), `acheverInterromptLeSoinEnCours`, `uneMiseATerreLaisseUneTrace`,
  `seulLEquipeLitLesTraces` (commande refusée à un joueur de niveau 0, aucun nom d'agresseur dans ses messages).
- [ ] **Step 2 :** implémenter ; le dégât est annulé dans `FirstAidLivingDamageEvent` (F2), pas dans `LivingAttackEvent`.
- [ ] **Step 3 :** mutations vues rouges : trace à chaque coup ; `LivingAttackEvent` annulé (le soin n'est plus
  interrompu) ; temps remis à neuf par un coup. Commit « feat(m2): achever ne tue pas, mais laisse une trace ».

**Estimation :** 3 à 4 h.

### Task 3: À terre, côté client

**Files :**
- Create : `medical/client/DownedClient.java` (pose forcée d'après l'effet, gestes annulés côté client, saut et
  accroupi coupés), `medical/client/DownedOverlay.java` (écran du temps restant, `RegisterGuiOverlaysEvent`),
  `medical/client/DownedOverlayLayout.java` (mise en page pure)
- Modify : `medical/client/WoundedClient.java` (sprint coupé aussi à terre et en convalescence),
  `mixin/client/LocalPlayerMixin.java` (si F3 l'exige), `lang/*.json`
- Test : `DownedOverlayLayoutTest` (JUnit : textes mesurés en français à 320 × 240, temps « 4:59 » à « 0:00 », rien qui
  finit par « … »)

- [ ] **Step 1 :** test rouge de mise en page.
- [ ] **Step 2 :** implémenter : bandeau sombre en bas de l'écran, « À terre », « Relevé seul dans 4:32 », « Un médecin
  peut vous relever plus tôt. » ; barre d'action masquée ; vignette rouge légère ; dans le style du médecin (blanc,
  vert d'eau, croix rouge).
- [ ] **Step 3 :** F3 et F9 sur le premier client (sous le verrou) : ramper, plafond bas au relevage, écran de coffre
  ouvert au moment de la chute ; résultat dans `lot-m2.md`.
- [ ] **Step 4 :** captures (à terre dehors, sous un plafond bas, au relevage) aux deux tailles, regardées. Commit
  « feat(m2): ramper à terre et voir le temps qui reste ».

**Estimation :** 4 à 6 h.

### Task 4: Alerte et repère des médecins

**Files :**
- Create : `medical/DoctorAlerts.java` (alerte au chat, repères envoyés), `medical/DownedMarkersPacket.java`,
  `medical/client/DownedMarkersClient.java` (réception, rendu de la colonne et de l'étiquette), `medical/MarkerRules.java`
  (pur : distance arrondie, direction en huit secteurs, « dans un autre monde »)
- Modify : `bench/BenchNetwork.java` (`PROTOCOL` + 1, identifiant 49), relevés de protocole du banc et de l'E2E
  (`TelephoneShots` `duo-protocole`, `E2eTelephone`, `E2eTelephoneServeur`), `lang/*.json`
- Test : `MarkerRulesTest` ; GameTests `AlerteGameTests` (lot `medecin_alerte`)

**Interfaces :**
- Produces : `record DownedMarkersPacket(List<Marker> markers)` avec `record Marker(UUID player, String name, double
  x, double y, double z, int secondsLeft)` (au plus 64 repères, nom borné à 16 caractères) ;
  `DoctorAlerts.onKnockedDown(ServerPlayer victim)`, `onDoctorLoggedIn(ServerPlayer)`, `tick(MinecraftServer)` ;
  `MarkerRules.describe(Vec3 from, Vec3 to, boolean sameLevel) : Component`.

- [ ] **Step 1 : rouges.** `MarkerRulesTest` (secteurs aux bornes 22,5°, distance arrondie, autre monde) ; GameTests
  (joueurs d'essai, paquets décodés depuis les octets) : `chaqueMedecinEstPrevenu` (nom, distance),
  `leCitoyenNeRecoitRien` (ni ligne ni paquet de repère), `lEquipeSansRoleNeRecoitPasDeRepere`,
  `leRepereSuitLeBlesse`, `leRepereDisparaitAuRelevage`, `unMedecinQuiSeConnecteEstPrevenu`,
  `unMedecinQuiPerdSonRoleNeRecoitPlusRien`, `laCagouleMasqueLeNom`.
- [ ] **Step 2 :** implémenter ; protocole monté une fois ; essai « client à l'ancien protocole refusé » mis à jour.
- [ ] **Step 3 :** F10 sur client : colonne vue de loin, cachée par un mur, 20 repères sans perte d'images mesurable
  (images par seconde relevées avant et après). Captures aux deux tailles, regardées.
- [ ] **Step 4 :** mutations vues rouges : envoi à tous les joueurs ; repère gardé après le relevage. Commit
  « feat(m2): les médecins sont prévenus et voient le blessé ».

**Estimation :** 5 à 7 h.

### Task 5: Relevage par le médecin, garde-fou, convalescence (45)

**Files :**
- Create : `medical/ConvalescenceRules.java` (pur), `medical/ConvalescentEffect.java`,
  `assets/oneforallsurvival/textures/mob_effect/convalescent.png`
- Modify : `medical/TreatmentService.java` (sur un patient à terre : soin médical d'un médecin d'au moins
  `doctorReviveSeconds` ; à la fin, `DownedService.revive(…, DOCTOR)` avant le soin de la partie ; premiers secours :
  soignent sans relever), `medical/DownedService.java` (convalescence à tout relevage), `medical/WoundEvents.java`
  (minage de la convalescence dans `onBreakSpeed`), `medical/MedicalConfig.java` (`doctorReviveSeconds` 10,
  `convalescenceSeconds` 300, `convalescentSpeed` −0,10, `convalescentMining` −0,15), `lang/*.json`
- Test : `ConvalescenceRulesTest` ; GameTests `ReleveGameTests` (lot `medecin_releve`), `ConvalescenceGameTests`
  (lot `medecin_convalescence`)

**Interfaces :**
- Produces : `ConvalescenceRules.durationAfter(int remaining, int full) : int` (le plus grand des deux, jamais la somme)
  ; `TreatmentService` : `Open` indique « relevage » quand le patient est à terre (durée affichée = durée du relevage).

- [ ] **Step 1 : rouges.** `ConvalescenceRulesTest` ; GameTests : `leMedecinReleveParUnSoinMedical` (au plancher, puis
  la partie soignée), `leRelevageDureDixSecondes`, `unCitoyenNeRelevePas` (bandage : la partie monte, toujours à terre),
  `bougerInterromptLeRelevage`, `leGardeFouDonneLaConvalescence`, `laConvalescenceNeSeCumulePas` (deux relevages : durée
  pleine, pas double), `leLaitNeLEnlevePas`, `elleRalentitEtCoupeLeSprint` (attribut, `BreakSpeed`).
- [ ] **Step 2 :** implémenter ; `/medical revive` de la tâche 2 passe par `revive(…, STAFF)` (convalescence comprise).
- [ ] **Step 3 :** mutations vues rouges : relevage par un premier secours ; durée de relevage non appliquée ;
  convalescence additionnée. Icône finale capturée et regardée. Commit « feat(m2): le médecin relève, la convalescence
  suit ».

**Estimation :** 4 à 6 h.

### Task 6: Défibrillateur (39)

**Files :**
- Create : `medical/DefibrillatorItem.java` (batterie par `ItemBattery`, barre de charge, infobulle),
  `medical/DefibrillatorRules.java` (pur), `data/oneforallsurvival/recipes/defibrillator.json` (condition `create`),
  `assets/oneforallsurvival/textures/item/defibrillator.png`, `models/item/defibrillator.json`
- Modify : `medical/MedicalRegistry.java` (objet, onglet créatif), `medical/MedicalConfig.java` (`defibCapacity` 3 000,
  `defibCost` 1 000, `defibUseTicks` 20, `defibCooldownSeconds` 10, `defibBonusHearts` 1,0),
  `data/oneforallsurvival/tags/items/medical_care.json` (réservé au médecin), `lang/*.json` (« Défibrillateur », infobulle :
  « Relève un joueur à terre. Médecin seulement. Se recharge accroupi sur une source. »)
- Test : `DefibrillatorRulesTest` ; GameTests `DefibrillateurGameTests` (lot `medecin_defibrillateur`) ;
  `BenchCatalogGameTests` (avec le pack : recette à l'établi d'ingénieur, absente de la table)

**Interfaces :**
- Produces : `DefibrillatorRules.canShock(int stored, int cost, boolean onCooldown, boolean patientDowned) : Refusal`
  (`enum Refusal { NONE, EMPTY, COOLDOWN, NOT_DOWNED }`) ; geste par `EntityInteract` sur un joueur, même suivi
  qu'un soin (`TreatmentService` : soignant et patient immobiles, à portée, même pile), puis
  `DownedService.revive(…, DEFIBRILLATOR)`.

- [ ] **Step 1 : rouges.** `DefibrillatorRulesTest` ; GameTests : `leDefibrillateurReleveAvecPlusDeVie` (somme au
  plancher + 1 cœur, soit 6,8 + 3,4 points de partie avec les défauts de First Aid, F2 du M1 ; plus que le garde-fou),
  `unChocCouteUneCharge`, `unDelaiSuitLeChoc`, `videRienNePart`, `surUnJoueurDeboutRienNeSeDepense`,
  `unCitoyenNePeutPasDefibriller`, `seRechargeCommeLePosteASouder`.
- [ ] **Step 2 :** implémenter ; vérifier au `RecipeManager` du pack qu'aucune autre recette ne prend les mêmes
  ingrédients et que l'établi d'ingénieur la liste.
- [ ] **Step 3 :** texture finale (boîtier récupéré, deux palettes, câbles torsadés, voyant), en main et au sol,
  regardée. Mutations vues rouges : charge dépensée sur un refus ; délai ignoré. Commit « feat(m2): défibrillateur ».

**Estimation :** 4 à 5 h.

### Task 7: Stéthoscope qui sert (40)

**Files :**
- Create : `medical/Diagnosis.java` (pur : lignes du médecin et des autres), `medical/StethoscopeService.java`
  (écouteurs), `medical/DiagnosisPacket.java`, `medical/client/DiagnosisScreen.java` (fiche en lecture seule sur
  `CareScreenLayout`), `data/oneforallsurvival/tags/items/stethoscopes.json` ; devcontent : objet
  `oneforallsurvival:test_stethoscope` et son tag d'essai
- Modify : `data/oneforallsurvival/tags/items/medical_care.json` et `medical_items/hospitals.json` (stéthoscope retiré),
  `bench/BenchNetwork.java` (identifiant 50, **même** protocole que la tâche 4), `lang/*.json`
- Test : `DiagnosisTest` ; GameTests `StethoscopeGameTests` (lot `medecin_stethoscope`) ; `PackGameTests` (vrai
  `hospitals:stethoscope`)

**Interfaces :**
- Produces : `record Diagnosis(List<PartState> parts, boolean wounded, OptionalInt downedSeconds, OptionalInt
  convalescenceSeconds, List<EffectLine> effects)` ; `Diagnosis.forDoctor(…)` ; `Diagnosis.forCitizen(boolean downed) :
  Component` (Q6 A : « respire », « respire faiblement, à terre : il a besoin d'un médecin ») ;
  `DiagnosisPacket(UUID patient, String name, Diagnosis diagnosis)` (au médecin seulement).

- [ ] **Step 1 : rouges.** `DiagnosisTest` ; GameTests : `leMedecinLitToutesLesParties`,
  `leMedecinLitLeTempsATerreEtLaConvalescence`, `unCitoyenNeLitQueRespire` (aucun paquet de diagnostic reçu, une ligne),
  `unCitoyenNEstPlusRefuse` (plus de message « Seul un médecin… »), `horsDePorteeOuDerriereUnMurRefuse`,
  `surSoiMeme`, avec le pack : `unVraiStethoscope`.
- [ ] **Step 2 :** implémenter ; captures de la fiche (patient blessé, à terre, convalescent) aux deux tailles,
  regardées.
- [ ] **Step 3 :** mutations vues rouges : diagnostic complet envoyé à un citoyen ; stéthoscope laissé dans la réserve.
  Commit « feat(m2): le stéthoscope donne un diagnostic ».

**Estimation :** 4 à 5 h.

### Task 8: Essais réels

**Files :**
- Modify : `src/devcontent/.../SoinShots.java` (mode `-PsoinShotsATerre`), `TelephoneShots.java` (mode du banc
  `duo-aterre`), `TelephoneBilan.java` (`attendues`), `RelevesBanc.java`, `E2eClient.java` (étape `aTerre()` placée
  selon la leçon du 2026-11-15), `E2eATerre.java`, `E2eATerreServeur.java`

**Un client** : un `JoueurDeTest` agresseur (commande du devcontent) met le joueur à terre ; constater la pose, la
vitesse, les gestes refusés (vrais clics : objet, coup, bloc), le téléphone qui s'ouvre (Q4 A), l'écran du temps ;
attendre le garde-fou (délai réglé à 20 s pour ce mode) ; relevé, blessé, convalescent, sprint impossible.

**Banc à deux clients `duo-aterre`** (A citoyen, B médecin ; V un `JoueurDeTest` sur le serveur du banc) : A frappe V
jusqu'à la mise à terre ; B reçoit la ligne d'alerte et voit la colonne (capture), A ne reçoit ni ligne ni repère
(relevé des paquets du client A) ; A achève V (trace relue par RCON) ; B passe le stéthoscope sur V (fiche), A aussi
(« respire faiblement ») ; B relève V au défibrillateur. Puis B met A à terre : l'écran de A, aucun relevage, **garde-fou
au délai réel de 5 minutes** (cahier §8, « second essai sans médecin »), A relevé blessé et convalescent. Chaque attente
par drapeau, jamais par délai (leçon du 2026-12-03).

**E2E sur serveur dédié avec le pack** : un vrai joueur sans droits mis à terre par un joueur d'essai, déconnecté à
terre, revenu à terre avec le même temps restant ; relance du serveur : toujours à terre ; garde-fou ; vrai stéthoscope
d'Hospitals ; défibrillateur fabriqué à l'établi d'ingénieur et rechargé.

- [ ] **Step 1 :** écrire les modes et l'étape ; compiler les trois jeux de sources.
- [ ] **Step 2 :** lancer sous le verrou (client seul, puis `deux-clients.ps1 -Mode duo-aterre`, puis étape seule et
  relance, puis passage complet et relance), heure de fin annoncée (le banc dure au moins 5 min de plus pour le
  garde-fou) et rappel programmé ; lire `guet.log` et la ligne « bilan », jamais le seul code.
- [ ] **Step 3 :** résultats copiés tels quels dans `lot-m2.md` ; rejouer `duo` (T4) et `duo-soins` (M1) pour la
  non-régression du protocole ; commit.

**Estimation :** 7 à 11 h.

### Task 9: Vérification, wiki, liste d'essais (sans export)

**Files :**
- Modify : `docs/verifications/lot-m2.md`, `docs/a-tester-par-killian.md` (section « Médecin (lot M2) »),
  `wiki/data/medecin.json` (cartes livrées : à terre, achever, alerte et repère, relevage, défibrillateur, stéthoscope,
  convalescence ; « un joueur tue encore » retiré), `wiki/data/objets.json` et `recettes.json` (défibrillateur),
  `wiki/tools/visuels.json`, scènes de l'atelier, `docs/superpowers/specs/2026-11-08-metier-medecin-design.md` (§10 :
  points de M2 vérifiés ; §6 si un report de Q5 est retenu), `tasks/todo.md` (section « Médecin »),
  `.superpowers/sdd/2026-12-09-lot-medecin-2/questions.md` (réponses reçues)

- [ ] **Step 1 :** JUnit complet avec `--rerun` (ligne `> Task :test` sans `UP-TO-DATE`) ; GameTests complets sans
  puis avec le pack ; banc et E2E de la tâche 8 cités.
- [ ] **Step 2 :** wiki selon `docs/wiki-instructions.md` **en entier** : captures neuves, chaque affirmation relue dans
  le code (durées, vies au relevage, charges, qui voit quoi), `check_wiki`, `shoot_wiki`, relecture par un autre agent
  en lecture seule avant de pousser.
- [ ] **Step 3 :** `lot-m2.md` : tests (comptes, lots, mutations vues rouges), banc, E2E, captures, choix et réponses de
  Killian, « Non prouvé et limites » (au moins : pack complet sur le mini PC, coup de `Float.MAX_VALUE` d'un joueur,
  aucun saignement avant M4 donc aucune condition de saignement au relevage, lit d'hôpital avant M6 selon Q5, constat de
  police avant P5, Mac). **Pas d'export de jar.** Commit et push.

**Estimation :** 3 à 5 h.

## Estimation totale

| Tâche | Heures d'agent (bas–haut) |
|---|---|
| 0 Preuves préalables | 3–4 |
| 1 À terre par un joueur (serveur) | 6–9 |
| 2 Achever et trace | 3–4 |
| 3 À terre côté client | 4–6 |
| 4 Alerte et repère | 5–7 |
| 5 Relevage, garde-fou, convalescence | 4–6 |
| 6 Défibrillateur | 4–5 |
| 7 Stéthoscope | 4–5 |
| 8 Essais réels | 7–11 |
| 9 Vérification, wiki | 3–5 |
| **Total** | **43–62 h** |

Sans l'attente du verrou Minecraft ni les tours de revue ; la tâche 8 dépasse sa fourchette dès qu'un essai réel révèle
un défaut de banc (constat des lots T3 à T5 et M1).

## Ce qui reste hors de ce lot

- Condition « aucun saignement grave en cours » au relevage, lignes saignement, fracture et infection du diagnostic :
  M4, avec le saignement.
- Convalescence deux fois plus rapide au lit d'hôpital (selon Q5) et repos à l'hôpital (44) : M6.
- Paillasse (le défibrillateur reste chez l'ingénieur, comme le veut le cahier), dossier médical (« passages à terre » y
  seront notés) : M3.
- Constat de police, nature de la blessure au stéthoscope, menottes et fouille sur un joueur à terre : P5 (lit
  `AssaultTraces`).
- Alerte commune police-médecin avec repère, branchée sur les urgences du téléphone : P6.
