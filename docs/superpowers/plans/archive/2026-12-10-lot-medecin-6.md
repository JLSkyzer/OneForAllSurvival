# Lot M6 : L'hôpital soigne et produit dans la durée, plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development to implement this plan
> task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**But :** l'hôpital sert enfin à guérir et à produire. Le **lit d'hôpital** (44) d'Hospitals devient un lit où l'on
s'allonge : toutes les parties du corps guérissent **lentement** tant qu'on y est allongé, plus vite avec un **moniteur
cardiaque** ou une **unité de tête de lit** alimentés à côté et avec une **perfusion** posée par un médecin sur la
perche ; une coupure retire les bonus, pas le repos de base ; la **convalescence passe deux fois plus vite** au lit
(reportée de M2). La **chaîne de pharmacie** (48) : **balance analytique** (pèse une préparation), **isolateur de
préparation** (produit la substance active d'une famille de pilules), **machine à gélules** (en fait des pilules),
**machine à flacons** (les met en flacon), toutes alimentées par le coffret du lot M5 et **réservées au médecin** ; c'est
le **seul** moyen de fabriquer les pilules d'Hospitals, et en quantité. Chaque métier finit par un film : celui du
**médecin**, complet, clôt ce lot. Les blocs d'Hospitals de ce lot qui avaient une utilité deviennent fonctionnels ; les
autres restent du décor (inventaire dans le [plan M5](2026-12-10-lot-medecin-5.md)).

**Architecture :** le lot M5 a posé tout le socle : coffret (`hospital.power`), stations d'Hospitals aiguillées par clic
droit et dont l'état vit dans le coffret (`hospital.station`), état « allongé » (`LyingService`, cause `BED` prévue),
menu de station à cases (`StationMenu`), `Sterility`, `HospitalPackets`. Ce lot **ajoute des genres de stations**
(`BED`, `HEART_MONITOR`, `HEAD_UNIT`, `IV_STAND`, `BALANCE`, `ISOLATOR`, `CAPSULE_MACHINE`, `BOTTLE_MACHINE`) dans
`StationKind` et `stations.json`, deux sous-paquets neufs `hospital.ward` (repos, bonus, perfusion) et
`hospital.pharmacy` (chaîne), et **rien de nouveau côté réseau** sauf deux paquets de menu (une seule montée de
protocole). Les familles de pilules, leurs ingrédients, les durées et les quantités sont des **données**
(`data/oneforallsurvival/hospital/pharmacy/*.json`) ; les règles chiffrées sont pures et testées en JUnit
(`WardRules`, `PharmacyRules`). La guérison par le lit ne passe que par `FirstAidBody` et ne dépasse jamais le maximum
d'une partie.

**Tech Stack :** Forge 47.4.28, Java 17, First Aid 1.20.1-1.1, Medical Remedies 1.3.0.0, Hospitals 4.0.0, JUnit,
GameTests (sans puis avec le pack), banc à deux vrais clients (`tools/minecraft/deux-clients.ps1`), E2E sur serveur dédié
avec le pack (`runServer` + `runE2eClient -PwithPack`).

**Spec :** [le métier de médecin](../../specs/archive/2026-11-08-metier-medecin-design.md) : §4 (« Les pilules d'Hospitals ne se
fabriquent plus à la paillasse ni sur la table, mais par la chaîne de pharmacie »), features **44** (repos à l'hôpital),
**48** (chaîne de pharmacie), **45** (convalescence, « deux fois plus vite au lit », reportée par la réponse Q5 de M2),
**34** (pilules utiles : les familles), §7 (« Baisser la guérison par le sommeil de First Aid »), §8 (scénario
d'acceptation de l'hôpital : lit d'hôpital, consolidation, dossier), §9. Mémoire de projet : un film par métier, revue
critique à la fin de chaque lot.

**Base :** les lots **M5 fini** (ce plan ne commence pas avant ; [plan M5](2026-12-10-lot-medecin-5.md), sa vérification
`docs/verifications/lot-m5.md` : noms et signatures **font foi** sur ce qui est écrit ici entre « à relire »), M3 (paillasse,
dossier médical, groupe sanguin, pilules retirées de la table) et M4 (pilules utiles en données, consolidation,
infection). M2 : `ConvalescenceRules`, effet `convalescent`, [plan M2](2026-12-09-lot-medecin-2.md).

## Blocs d'Hospitals de ce lot (inventaire complet : plan M5)

| Bloc | Verdict | Ce que ce lot en fait |
|---|---|---|
| Lit d'hôpital (`HospitalBedBlock` : forme et `FACING`, aucun `use`, pas un `BedBlock`) | fonctionnel à faire (44) | On s'y allonge (clic droit main vide, tout joueur), repos, convalescence ×2 |
| Moniteur cardiaque, unité de tête de lit | fonctionnel à faire (44) | Bonus de repos quand alimentés (coffret), charge en marche |
| Perche à perfusion (`IV_STAND`) | fonctionnel à faire (44) | Reçoit un kit de perfusion posé par un médecin |
| Balance analytique, isolateur de préparation, machine à gélules, machine à flacons | fonctionnel à faire (48) | La chaîne de pharmacie |
| Tiroirs à médicaments, comptoirs et étagères de pharmacie, panier d'ordonnances, réfrigérateurs de laboratoire et de chirurgie, poste de monitoring fœtal, pousse-seringues, échographe | **décoration** | Aucun contenu ni geste dans Hospitals, rien au cahier ; restent décoratifs (décision de Killian) |

## Ce qui existe déjà (relu dans le code le 10/12/2026 ; à relire après M5)

| Pièce | Où | État |
|---|---|---|
| Coffret, stations, allongé, menus | `hospital/*` | **M5** (non livré à l'écriture de ce plan) |
| Convalescence | `medical/ConvalescenceRules.durationAfter`, `ConvalescentEffect`, réglage `convalescenceSeconds` 300 | livré (M2) ; durée décomptée par Minecraft : le lit la raccourcit en retirant des ticks |
| Corps | `medical/FirstAidBody` (`parts`, `healTo`, `set`), règle de plafond du bandage | livré |
| Pilules | `PillNItem` d'Hospitals : **nourriture** à `finishUsingItem` (aucun effet médical) ; 43 pilules numérotées plus `creative_pill` ; recettes `pbr_0` à `pbr_43` (retirées de la table par M3) | relevé M1 ; effets en données par M4 (feature 34) |
| Objets de perfusion | `hospitals:iv_kit` : son `use` appelle `IVKitRightclickedProcedure` (transfusion) ; `hospitals:bloodbag*`, seringues | tag `medical_care` : médecin seul |
| Aucun flacon de pilules | aucun objet « flacon », « bouteille » ou « pilulier » dans le jar d'Hospitals 4.0.0 (liste des 314 objets relue le 10/12/2026) | **question Q1** |
| Eau, sel | `FoodRegistry.POTABLE_WATER_BOTTLE`, `SALT` | livré |
| Réglage du sommeil de First Aid | `serverconfig/firstaid-server.toml` (section « Internal Healing »…) ; clé du sommeil **à relever** | tâche 2 |

## Faits à prouver avant de s'appuyer dessus (tâche 0)

| # | Fait supposé | Tâches | Si faux |
|---|---|---|---|
| F1 | `LyingService.lie(…, BED)` couche le joueur sur le lit d'hôpital de la même façon que sur la table (hauteur du matelas, pose `SLEEPING`, lit à une case ou deux) ; la position d'ancrage tient à l'orientation `FACING` | 1 | Décalage par données (`bedOffset`) ; lit de deux cases traité comme une position |
| F2 | Une partie de First Aid remonte par `FirstAidBody.healTo(part, valeur)` à chaque tick sans le plafond du bandage ni effet de bord (régénération naturelle coupée par First Aid) | 1 | Passer par `set` borné par le maximum de la partie |
| F3 | Retirer des ticks à un `MobEffectInstance` (`convalescent`) se fait par recréation d'instance sans déclencher `MobEffectEvent.Remove`, ni retomber dans la protection de M2 | 2 | Effet à durée infinie dont le temps vit dans l'état persistant (modèle de `downed`) |
| F4 | La clé de guérison par le sommeil de First Aid (config du pack) se lit et se baisse sans toucher au code de First Aid ; valeur d'origine et valeur retenue | 2 | Baisse par `FirstAidLivingHealEvent`/événement équivalent annulé hors lit |
| F5 | `hospitals:iv_kit` posé sur la perche : annuler le `use` de l'objet côté serveur (`RightClickBlock` déjà annulé par M5) n'appelle pas `IVKitRightclickedProcedure` | 4 | Garde sur `RightClickItem` pour ce seul objet |
| F6 | Les 44 pilules d'Hospitals et leur association aux familles (fichier de données de M4) : lister, avec le nom en français, la **famille** de chacune ; les pilules sans famille d'effet vont à la famille « autres » | 5 | Association complétée à la main dans `pills.json` |
| F7 | Les objets intermédiaires (préparation, substance) et le flacon à NBT de ce lot ne se confondent avec aucun objet d'Hospitals, ne s'empilent que s'ils sont identiques et traversent hoppers et tuyaux sans perte | 6 à 9 | Pas d'empilement (pile de 1) |
| F8 | Les stations de la chaîne tiennent un état de 3 à 5 cases par position dans le coffret sans coût mesurable à 12 stations (sauvegarde du chunk, paquet de mise à jour) | 6 à 9 | Stations de la chaîne dans une `SavedData` par monde |
| F9 | Le film : la scène « salle d'hôpital entière » se tourne par le banc à deux clients et l'atelier de captures sans parasite (voir la méthode du film du téléphone, `docs/superpowers/plans/2026-12-06-film-telephone.md`) | 12 | Film en séquences séparées |

## Global Constraints

- Textes joueurs en français avec accents (`fr_fr` et `en_us`) ; jamais « SolarTown ». Le serveur fait foi ; chaque geste est
  revérifié au serveur (rôle, portée, courant, patient présent).
- **Hospitals, Medical Remedies et First Aid ne sont jamais modifiés** ; aucun mixin sur Hospitals (sauf repli noté en M5).
- Chaîne de pharmacie : **réservée au médecin** (`RoleGate.requireDoctor`, équipe par `hasPermissions(2)`, jamais un
  `FakePlayer`) ; **seul moyen** de fabriquer une pilule d'Hospitals (aucune recette de table, de paillasse, de Create ou
  de datapack tiers n'en produit) ; avaler une pilule reste libre pour tous (cahier §4).
- Une station sans courant refuse ou **suspend sans rien perdre** (contenu, progression) ; une coupure retire les bonus
  du lit mais jamais le repos de base.
- Le lit ne soigne **jamais au-delà du maximum** d'une partie, ne guérit ni fracture, ni infection, ni saignement (ils ont
  leurs propres soins, M4), et ne relève pas un joueur à terre (il faut déjà pouvoir s'allonger).
- Valeurs chiffrées : valeurs de départ dans `oneforallsurvival-hospital.toml` et les JSON de données, jamais en dur ;
  un GameTest qui change un réglage a son lot et le rend en `@AfterBatch`, guetteur de fichiers neutralisé.
- Durées de repos et de traitement comptées en **temps connecté** (le joueur n'est pas là, le lit ne guérit pas) ; les
  stations avancent tant que le coffret tourne et que son chunk est chargé.
- Paquets bornés à la construction ; `toString` masquant les identifiants de joueur ; **une seule montée de protocole**
  pour le lot, à la valeur libre suivante au moment de coder (celle de M5 comprise ; l'écrire dans la vérification).
- GameTests : 8 par classe au plus ; `@AfterBatch` qui rend vie, effets, rôles, réglages et vide les stations ; espace fermé
  pour tout essai de plus de quelques secondes ; `doTick()` avant de lire une vie ; chaque lot passé **sans puis avec le
  pack**. Les tâches de code ne lancent que des essais **ciblés** ; les passes complètes sont aux tâches 11 à 14.
- Visuels finaux faits par Claude, style bricolage et récupération : écrans de la balance, de l'isolateur, de la machine à
  gélules et de la machine à flacons, objets intermédiaires et flacon, voyants des moniteurs, indication de bonus du lit ;
  chaque état capturé et regardé aux deux tailles (1280 × 720 et 320 × 240), chat plein compris.
- Lancements : verrou Minecraft du poste (procédure du `CLAUDE.md` global, à donner à tout sous-agent), heure de fin
  annoncée et réveil programmé ; compiler `compileJava compileTestJava compileDevcontentJava` avant la prise ; clients sur le
  second écran sans prise de souris ; `--args=--username=Robin` pour les captures du wiki.
- Wiki dans le même travail, selon [docs/wiki-instructions.md](../../wiki-instructions.md) lu **en entier** ; liste d'essais
  de Killian dans `docs/a-tester-par-killian.md` ; films finis copiés dans `C:\Users\killi\Videos\Lost Island - Films`.
- Commits par chemins (`git commit -F <fichier> -- <chemins>`), jamais `-A`, `-N` ni `.`, jamais les fichiers étrangers :
  `art/films/` (sources de montage non commitées), `SondeT5Serveur.java`, entrées « A », `ScenesTelephone.java`. On travaille
  sur `main`. **Pas d'export de jar** sans accord de Killian.

## Review Focus

1. **Un lit qui soigne trop ou ailleurs** : parties au maximum, joueur à terre, plusieurs joueurs sur un lit, bonus
   cumulés au-delà du plafond, moniteur alimenté d'une autre pièce (hors rayon 2), lit alimenté mais coffret en panne,
   déconnexion et retour allongé. Tests : `LitGameTests` (tâche 1), `BonusGameTests` (tâche 3).
2. **Un joueur coincé au lit** (cahier §2) : lit cassé sous lui, ancre perdue, relance du serveur ; accroupi libère
   toujours. Test : `LitGameTests`.
3. **Pilules hors chaîne** : une recette de table, de paillasse, de Create ou un échange de villageois qui en donne ; un
   citoyen qui lance la chaîne ; une station d'un autre coffret ; pilule en double (flacon versé deux fois). Tests :
   `PharmacieGameTests` (tâche 10), `PackGameTests` (vraies recettes d'Hospitals).
4. **De la matière perdue ou créée** : ingrédients pris sans produit, produit sans ingrédient, coupure pendant un
   traitement, station cassée avec du contenu, quantités qui dépassent la pile. Tests : `BalanceGameTests`,
   `IsolateurGameTests`, `GeluleGameTests`, `FlaconGameTests`.
5. **Données absurdes** : famille sans ingrédient, pilule sans famille, fichier invalide, mod absent (Farmer's Delight) :
   le fichier fautif est ignoré avec un avertissement au journal, jamais un plantage. Test : `PharmacyDataTest`.
6. **Perfusion qui ment** : kit consommé sans patient, bonus sans courant, deux kits sur une perche, kit repris. Test :
   `PerfusionGameTests` (tâche 4).

---

## Décisions de Killian déjà prises (cahier, §9, réponses antérieures)

- **09/12/2026 (M2, Q5)** : la convalescence « deux fois plus vite au lit d'hôpital » est **reportée à ce lot** (s'allonger
  au lit, feature 44).
- **09/12/2026** : « TOUT ce que demande le cahier pour ces lots, aucune version réduite » (le cahier autorise à ramener la
  chaîne à deux étapes si elle est trop lourde ; ce plan la livre en quatre, sauf réponse contraire à Q1) ; les blocs
  d'Hospitals sans utilité restent décoratifs ; un film par métier ; revue critique à la fin de chaque lot.
- **Cahier §9** : pas de groupe sanguin ; les pilules sans famille utile restent sans effet (placebo) ; les pilules ne
  viennent plus que de la chaîne.

## Questions à Killian

Fichier : `.superpowers/sdd/2026-12-10-lot-medecin-6/questions.md` (3 questions). Le plan applique la **recommandation**
tant qu'une autre réponse n'est pas arrivée ; les tâches 0 à 4 n'en dépendent pas. **Ces réponses font autorité** sur tout
texte du plan écrit avant elles.

| Question | Recommandation | Tâches touchées |
|---|---|---|
| Q1. Le « flacon d'Hospitals » de la 4e étape n'existe pas dans Hospitals 4.0.0 | A : un objet « flacon de pilules » du mod (la chaîne reste à quatre étapes) | 9, 10 |
| Q2. La balance : comment « pèse »-t-on ? | A : on pose les ingrédients de la famille et la balance valide la composition | 6 |
| Q3. Le film du médecin | A : un seul film complet à la fin de ce lot (M6) | 12 |

## Choix de l'auteur (cas limites, l'option la plus simple ; contestables)

- **C1. Repos de base** : +1 point par partie et par minute (`bedHealPoints` 1,0, `bedHealSeconds` 60) pour toutes les
  parties à la fois, jusqu'à leur maximum, tant que le joueur est allongé **et connecté** ; **bonus** : ×2 avec un
  moniteur **ou** une unité de tête de lit alimentés à moins de 2 blocs du lit (les deux ne s'ajoutent pas), ×1,5 de plus
  avec une perfusion en cours (plafond ×3). Le cahier ne donne aucun chiffre ni la règle de cumul.
- **C2. Convalescence au lit** : tant qu'on est allongé sur un lit d'hôpital, la convalescence décompte deux fois plus
  vite (règle de M2 Q5).
- **C3. Perfusion** : le kit (`hospitals:iv_kit`) est posé sur la perche par un médecin (clic droit, kit en main) et
  s'épuise en 5 minutes (`ivSeconds` 300) **de présence d'un patient allongé à moins de 3 blocs** ; un médecin le reprend
  (accroupi, main vide) avec le temps restant. La perche est dans le tag des blocs alimentés : **une coupure retire aussi
  la perfusion** (lecture littérale du cahier « une coupure retire les bonus »).
- **C4. Moniteurs** : chaque moniteur ou unité en marche (patient allongé à moins de 2 blocs) déclare 6 FE/tick au coffret ;
  il bipe une fois par seconde (son du jeu) et a un voyant.
- **C5. Lit** : tout joueur peut s'y allonger (blessé ou non), sans courant ; on s'en relève en s'accroupissant. Un lit
  occupé refuse un second joueur.
- **C6. Familles de départ** (cahier §5, feature 34, tableau des familles) : analgésiques, opioïdes, antibiotiques,
  corticoïdes, « autres » (placebo, accessoires de RP) ; l'association pilule → famille vient du fichier de données de M4 ;
  toute pilule absente de ce fichier est de la famille « autres ». **La chaîne produit aussi les pilules « autres »**
  (cahier : « le seul moyen de fabriquer les pilules d'Hospitals »).
- **C7. Ingrédients de départ** (données, modifiables par l'équipe ; le cahier ne cite que « fleurs, champignons, miel, os,
  sel… ») : analgésiques = 2 fleurs (tag `minecraft:flowers`), 1 miel (bouteille), 1 sel ; opioïdes = 3 coquelicots, 1 poudre
  d'os, 1 sel ; antibiotiques = 2 champignons (tag `forge:mushrooms`), 1 miel, 1 poudre d'os ; corticoïdes = 2 poudres d'os,
  1 fleur, 1 sel ; autres = 2 sucres, 1 sel.
- **C8. Quantités** : 1 préparation → 1 substance (isolateur, 20 s) ; 1 substance → 8 pilules (gélules, 15 s, le médecin choisit la
  pilule dans la famille de la substance) ; 16 pilules + 1 flacon vide → 1 flacon plein (10 s). Balance 5 s. Charges : 5, 12,
  10, 6 FE/tick pendant le travail.
- **C9. Le flacon (si Q1 A)** : « flacon de pilules », pile de 1, porte une sorte de pilule et un nombre (jusqu'à 16) ;
  accroupi + clic droit le verse en pile de pilules dans l'inventaire (le reste tombe au sol) ; flacon vide fabriqué à la
  paillasse (verre, liège ou bouchon de bois).
- **C10. Préparation et substance** : objets du mod à NBT `family` (affichés « Préparation analgésique »…), piles de 16, qui ne
  sortent que des stations.
- **C11. Film** : un film unique du médecin (cahier, M1 à M6), sur le modèle de celui du téléphone ; s'il en existe déjà un
  du lot M4 (todo.md le prévoyait), il est **remplacé** par celui-ci (Q3).

### Task 0: Preuves préalables (aucun code de production)

**Files :**
- Create : `docs/verifications/lot-m6.md` (section « Preuves préalables »), sonde jetable `SondeM6GameTests` (devcontent,
  retirée avant le commit)
- Lire : plan et vérification M5 (noms réels), M3, M4 (fichier des pilules), `ConvalescenceRules`, jar d'Hospitals

- [ ] **Step 1 :** relire M5 livré et remplacer, dans ce plan, chaque nom « à relire » par le nom réel (`StationKind`,
  `StationMenu`, `LyingService`, `HospitalPackets`, config) ; corriger ce plan avant la tâche 1.
- [ ] **Step 2 :** F6 : tableau des 44 pilules (identifiant, nom français, famille d'après M4 ou « autres ») ; F4 : clé et
  valeur du sommeil de First Aid.
- [ ] **Step 3 :** F2, F3, F5, F7, F8 : sonde GameTest avec le pack (verrou, `-PwithPack`) ; un résultat par fait au journal.
- [ ] **Step 4 :** F1 et F9 attendent le premier client (tâches 1 et 12) : notés « à prouver ».
- [ ] **Step 5 :** verdicts dans `lot-m6.md` ; corriger ce plan si un fait tombe ; sonde retirée.

**Preuve de sortie :** neuf faits « établi », « à prouver (tâche n) » ou « faux, voici la conséquence ». **Estimation :** 3 à 4 h.

### Task 1: Le lit d'hôpital : s'allonger et se reposer (44)

**Files :**
- Create : `hospital/ward/WardRules.java` (pur), `hospital/ward/BedService.java` (repos, compteur), `data/…/hospital/stations.json`
  (lignes `BED`)
- Modify : `StationKind` (`BED`), `StationEvents` (aiguillage), `LyingService` (cause `BED` branchée), `HospitalConfig`
  (`bedHealPoints`, `bedHealSeconds`), `lang/*.json`
- Test : `WardRulesTest` ; GameTests `LitGameTests` (lot `hopital_lit`)

**Interfaces :**
- Produces : `WardRules.rate(boolean monitorPowered, boolean ivRunning, double base) : double` (×1, ×2, ×1,5 de plus, plafond ×3) ;
  `WardRules.heal(float[] current, int[] max, double points) : float[]` (jamais au-dessus du maximum, jamais de baisse,
  NaN refusé) ; `BedService.occupant(Level, BlockPos) : Optional<UUID>`, `onTick(MinecraftServer)`.

- [ ] **Step 1 : rouges.** `WardRulesTest` (taux et plafond aux bornes ; soin borné par le maximum) ; GameTests :
  `onSAllongeAuLitSansCourant`, `leRepasGueritLesPartiesLentement` (une minute : +1 par partie), `unLitOccupeRefuse`,
  `accroupiLibere`, `ilNeSoignePasAuDelaDuMax`, `ilNeGueritNiFractureNiInfection` (M4), `unLitCasseReveille`,
  `uneDeconnexionNeGuerisPasLeTemps` (temps connecté), `uneRelanceRevientAllongeOuLibre`.
- [ ] **Step 2 :** implémenter ; message d'entrée au chat (« Vous vous reposez : toutes vos parties guérissent lentement »),
  F1 sur le premier client ; ligne « séjour à l'hôpital » ajoutée au dossier médical (M3) à la sortie.
- [ ] **Step 3 :** mutations vues rouges : soin au-delà du maximum ; guérison hors lit. Commit « feat(m6): le lit d'hôpital ».

**Estimation :** 6 à 9 h.

### Task 2: Convalescence au lit et sommeil ordinaire (45, 44)

**Files :**
- Modify : `medical/ConvalescenceRules.java` (`shortenedBy`), `hospital/ward/BedService.java` (décompte double),
  pack : valeur du sommeil de First Aid (fichier de config du pack ou du jeu d'essai, F4), `lang/*.json`
- Test : `ConvalescenceBedTest` (JUnit) ; GameTests `LitConvalescenceGameTests` (lot `hopital_lit_conv`)

**Interfaces :**
- Produces : `ConvalescenceRules.afterBedTick(int remainingTicks, boolean onHospitalBed) : int` (retire 2 ticks au lit, 1
  ailleurs ; jamais sous 0 ; ne rallonge jamais).

- [ ] **Step 1 : rouges.** JUnit (2 ticks au lit, 1 ailleurs, plancher 0) ; GameTests : `auLitLaConvalescencePasseDeuxFoisPlusVite`
  (mesure sur 600 ticks), `horsDuLitRienNeChange`, `leLaitNeLEnlevePasAuLit` (protection de M2), `unSommeilOrdinaireGueritMoins` (réglage du pack baissé, F4).
- [ ] **Step 2 :** implémenter (F3 : repli par état persistant si l'instance ne se recrée pas proprement) ; consigner dans
  `lot-m6.md` la valeur du sommeil d'origine et celle retenue (la baisse est le §7 du cahier ; si M3 l'a déjà faite, ne rien
  refaire et le dire).
- [ ] **Step 3 :** mutations vues rouges : décompte double hors lit. Commit « feat(m6): la convalescence passe plus vite au lit ».

**Estimation :** 3 à 5 h.

### Task 3: Moniteurs et unité de tête de lit : les bonus (44)

**Files :**
- Create : `hospital/ward/BonusRules.java` (pur), `hospital/ward/MonitorBeep.java` (son et voyant)
- Modify : `StationKind` (`HEART_MONITOR`, `HEAD_UNIT`), `stations.json` (charge 6 FE/tick, rayon 2), `BedService`
  (taux avec bonus), `CabinetRenderer` (voyant « en marche »), `HospitalConfig` (`bonusRange`, `monitorLoad`), `lang/*.json`
- Test : `BonusRulesTest` ; GameTests `BonusGameTests` (lot `hopital_bonus`)

**Interfaces :**
- Produces : `BonusRules.monitorActive(BlockPos bed, List<BlockPos> poweredMonitors, double range) : boolean`.

- [ ] **Step 1 : rouges.** `BonusRulesTest` (rayon aux bornes) ; GameTests : `unMoniteurAlimenteDoubleLeRepos`, `uneUniteDeTeteDeLitAussiEtPasLesDeux` (non cumulés), `uneCoupureRetireLeBonusPasLeRepos` (cahier §44), `unMoniteurHorsRayonNeFaitRien`,
  `lesMoniteursNeConsommentQuAvecUnPatient`, `unCitoyenPeutSAllongerPasPoserDeKit`.
- [ ] **Step 2 :** implémenter ; captures du voyant et d'un lit avec bonus, regardées. Mutations vues rouges : bonus sans
  courant. Commit « feat(m6): moniteurs et unité de tête de lit ».

**Estimation :** 4 à 6 h.

### Task 4: Perfusion posée par un médecin (44)

**Files :**
- Create : `hospital/ward/PerfusionRules.java` (pur), `hospital/ward/PerfusionService.java`
- Modify : `StationKind` (`IV_STAND`), `stations.json`, `StationEvents`, `HospitalConfig` (`ivSeconds` 300, `ivRange` 3),
  `lang/*.json`
- Test : `PerfusionRulesTest` ; GameTests `PerfusionGameTests` (lot `hopital_perfusion`)

**Interfaces :**
- Produces : `PerfusionRules.tick(int secondsLeft, boolean patientPresent, boolean powered) : int` ; état dans `StationData`
  du coffret (kit posé, temps restant).

- [ ] **Step 1 : rouges.** `PerfusionRulesTest` ; GameTests : `leMedecinPoseUnKit` (F5 : aucune transfusion), `unCitoyenNePeutPas`,
  `elleSEpuiseEnCinqMinutesDePresence`, `sansPatientElleNeBaissePas`, `uneCoupureSuspendEtRetireLeBonus`, `deuxKitsRefuses`,
  `leMedecinReprendLeKitAvecLeTempsRestant`, `lePatientGuerit1Virgule5FoisPlusVite`.
- [ ] **Step 2 :** implémenter ; message au médecin et infobulle de la perche (temps restant) ; capture regardée. Commit
  « feat(m6): perfusion ».

**Estimation :** 4 à 6 h.

### Task 5: Données de la pharmacie et objets intermédiaires (48)

**Files :**
- Create : `hospital/pharmacy/PharmacyData.java` (chargeur rechargeable, validation), `PharmacyRules.java` (pur),
  `PreparationItem.java`, `SubstanceItem.java` (NBT `family`), `data/oneforallsurvival/hospital/pharmacy/families.json`
  (C6, C7, C8), `pills.json` (les 44 pilules, F6), textures et modèles des deux objets, `lang/*.json`
- Modify : `HospitalRegistry.java`
- Test : `PharmacyDataTest`, `PharmacyRulesTest`

**Interfaces :**
- Produces : `PharmacyData.family(ResourceLocation pill) : Family` ; `Family(String id, List<Ingredient> ingredients,
  int substancePerPreparation, int pillsPerSubstance, int weighTicks, int isolateTicks, int fillTicks)` ;
  `PharmacyRules.matches(Family, List<ItemStack> slots) : Match` (`enum Match { OK, MISSING, TOO_MANY, WRONG }`).

- [ ] **Step 1 : rouges.** `PharmacyDataTest` : les 44 pilules ont chacune une famille ; fichier invalide ignoré avec
  avertissement ; ingrédient d'un mod absent (`required: false`) ignoré ; famille sans ingrédient refusée.
  `PharmacyRulesTest` : composition exacte acceptée, un ingrédient de trop ou de moins refusé, ordre sans importance.
- [ ] **Step 2 :** implémenter ; deux objets à NBT, piles de 16, infobulle avec la famille ; mutations vues rouges : composition
  approximative acceptée. Commit « feat(m6): données de la pharmacie ».

**Estimation :** 4 à 6 h.

### Task 6: Balance analytique (48, étape 1)

**Files :**
- Create : `hospital/pharmacy/BalanceStation.java`, `hospital/client/BalanceScreen.java` (cases d'ingrédients, bouton
  « Peser », barre), `BalanceLayout.java` (pur)
- Modify : `StationKind` (`BALANCE`), `stations.json`, `StationEvents`, `StationMenu` (disposition par genre), `HospitalPackets`,
  `lang/*.json`
- Test : `BalanceLayoutTest` ; GameTests `BalanceGameTests` (lot `hopital_balance`)

**Interfaces :**
- Produces : `BalanceStation.weigh(StationData, Family) : Optional<ItemStack>` (une `Préparation` de la famille ; ingrédients
  consommés ; Q2 A).

- [ ] **Step 1 : rouges.** GameTests : `labalancePeseUnePreparation`, `uneMauvaiseCompositionRefusee` (rien consommé),
  `sansCourantRien`, `uneCoupureSuspendEtReprend`, `unCitoyenRefuse`, `lesIngredientsNeSePerdentPas` (casser la station),
  `deuxFamillesDansLaMemeBalance` (une seule préparation à la fois). `BalanceLayoutTest` (français à 320 × 240).
- [ ] **Step 2 :** implémenter ; Q2 B (minigame de masse) **non** fait sauf réponse ; captures de l'écran (vide, en cours,
  fini, refus) regardées. Commit « feat(m6): balance analytique ».

**Estimation :** 5 à 7 h.

### Task 7: Isolateur de préparation (48, étape 2)

**Files :**
- Create : `hospital/pharmacy/IsolatorStation.java`, `hospital/client/IsolatorScreen.java`
- Modify : `StationKind` (`ISOLATOR`), `stations.json`, `StationEvents`, `lang/*.json`
- Test : GameTests `IsolateurGameTests` (lot `hopital_isolateur`)

- [ ] **Step 1 : rouges.** `lIsolateurProduitUneSubstanceDeLaFamille` (durée 20 s, rien avant), `seulesLesPreparationsEntrent`,
  `uneCoupureSuspend`, `unCitoyenRefuse`, `uneSubstanceNeSeMelangePas` (une seule famille dans l'isolateur), `lesCasesSurvivent`.
- [ ] **Step 2 :** implémenter sur `StationMenu` ; captures regardées. Commit « feat(m6): isolateur de préparation ».

**Estimation :** 4 à 6 h.

### Task 8: Machine à gélules (48, étape 3)

**Files :**
- Create : `hospital/pharmacy/CapsuleStation.java`, `hospital/client/CapsuleScreen.java` (liste des pilules de la famille de la
  substance, nom français et icône, choix par clic), paquet de choix
- Modify : `StationKind` (`CAPSULE_MACHINE`), `stations.json`, `HospitalPackets`, `lang/*.json`
- Test : GameTests `GeluleGameTests` (lot `hopital_gelule`)

- [ ] **Step 1 : rouges.** `uneSubstanceDonneHuitPilulesChoisies` (C8), `seulesLesPilulesDeLaFamilleSontOffertes`,
  `lesPilulesAutresSontProduitesAussi` (C6), `unPaquetForgeNeChoisitPasUneAutreFamille`, `uneCoupureSuspend`,
  `unCitoyenRefuse`, `lesPilulesAvaleesDonnentLEffetDeM4` (effet de la famille, via M4).
- [ ] **Step 2 :** implémenter ; captures regardées. Commit « feat(m6): machine à gélules ».

**Estimation :** 5 à 7 h.

### Task 9: Machine à flacons et flacon de pilules (48, étape 4)

**Files :**
- Create : `hospital/pharmacy/BottleStation.java`, `hospital/pharmacy/PillFlaskItem.java` (selon Q1 A : NBT pilule et
  compte, pile de 1), `EmptyFlaskItem` (ou `Item` simple), recette `recipes/empty_flask.json` (paillasse, M3),
  textures et modèles, `hospital/client/BottleScreen.java`
- Modify : `StationKind` (`BOTTLE_MACHINE`), `stations.json`, `HospitalRegistry.java`, `lang/*.json`
- Test : GameTests `FlaconGameTests` (lot `hopital_flacon`)

**Interfaces :**
- Produces : `PillFlaskItem.of(ResourceLocation pill, int count) : ItemStack` ; `PillFlaskItem.pour(ItemStack, Player)`
  (accroupi + clic droit, verse tout en pile, le reste au sol).

- [ ] **Step 1 : rouges.** `seizePilulesEtUnFlaconVideDonnentUnFlaconPlein`, `lesPilulesDeSortesDifferentesNeSeMelangentPas`,
  `verserDonneLesPilulesUneFoisSeulement` (pas de duplication), `unFlaconVideSeFabriqueALaPaillasse`, `uneCoupureSuspend`,
  `unCitoyenRefuseLaMachine`, `unCitoyenPeutVerserUnFlaconRecu` (tout le monde avale une pilule donnée).
- [ ] **Step 2 :** si Q1 = B ou C (flacon supprimé), cette tâche se réduit à la suppression de l'étape 4 : machine à flacons
  reste décorative, `lot-m6.md` le dit, le wiki et ce plan aussi. Sinon implémenter ; captures regardées. Commit
  « feat(m6): flacons de pilules ».

**Estimation :** 5 à 8 h.

### Task 10: La chaîne de bout en bout, droits, quantité

**Files :**
- Modify : `hospital/pharmacy/*`, `data/oneforallsurvival/tags/items/medical_care.json` (préparation, substance, flacon,
  flacon vide : réservés au médecin sauf le flacon plein), `lang/*.json`
- Test : GameTests `PharmacieGameTests` (lot `hopital_pharmacie`), `PackGameTests` (avec le pack)

- [ ] **Step 1 : rouges.** `laChaineDonneDesPilulesEnQuantite` (de fleurs à 16 pilules, quatre stations alimentées), `uneRecette
  NeProduitAucunePilule` (parcourir **toutes** les recettes du `RecipeManager` du pack : aucune ne sort une pilule
  d'Hospitals ni ne vient d'un `create:mixing`), `unVillageoisNEnVendPas` (échanges vidés, M3), `uneCoupureNeNePerdRien`,
  `unCitoyenRefuseSurChaqueEtape`, `uneStationAutreCoffretNEstPasMelangee`.
- [ ] **Step 2 :** correctifs trouvés ; mutations vues rouges : pilule d'une recette tierce ; chaîne sans courant. Commit
  « feat(m6): la chaîne de pharmacie fabrique toutes les pilules ».

**Estimation :** 3 à 5 h.

### Task 11: Essais réels

**Files :**
- Modify : `src/devcontent/.../SoinShots.java` (mode `-PsoinShotsPharmacie`, `-PsoinShotsLit`), `TelephoneShots.java` (mode
  du banc `duo-sejour`), `TelephoneBilan.java` (`attendues`), `RelevesBanc.java`, `E2eClient.java` (étape `pharmacie()`
  placée selon la leçon du 2026-11-15), `E2ePharmacie.java`, `E2ePharmacieServeur.java`

**Un client** : salle d'hôpital meublée de vrais blocs d'Hospitals câblée depuis une source ; lit, moniteur, perfusion
(captures du repos, du bonus, de la coupure) ; chaîne complète, chaque écran capturé et regardé.

**Banc à deux clients `duo-sejour`** (A patient, B médecin) : A blessé s'allonge au lit ; B pose la perfusion ; le
moniteur bipe ; **coupure** : le bonus s'arrête, A guérit encore ; B produit une pilule par la chaîne et la donne à A, qui
l'avale ; A à la convalescence se repose au lit ; A tente la chaîne : refus. Chaque attente par drapeau, jamais par délai.

**E2E sur serveur dédié avec le pack** : un vrai joueur sans droits : s'allonge, ne peut rien produire ; un médecin simulé
fait la chaîne ; relance du serveur : stations, perfusion et contenu intacts.

- [ ] **Step 1 :** écrire les modes et l'étape ; compiler les trois jeux de sources.
- [ ] **Step 2 :** lancer sous le verrou (client seul, puis `deux-clients.ps1 -Mode duo-sejour`, puis étape seule et relance,
  puis passage complet et relance), heure de fin annoncée et rappel ; lire `guet.log` et la ligne « bilan ».
- [ ] **Step 3 :** résultats dans `lot-m6.md` ; rejouer `duo`, `duo-soins`, `duo-aterre`, `duo-hopital` (M5) pour la
  non-régression ; commit.

**Estimation :** 9 à 14 h.

### Task 12: Revue critique du lot (captures, vidéo, auto-critique, corrections)

**Files :**
- Create : `docs/verifications/revue-m6.md` ; images hors dépôt
- Modify : selon les défauts trouvés (un test par défaut)

- [ ] **Step 1 :** enregistrer une vidéo (ou séries de captures) du lot en jeu : lit, bonus, coupure, perfusion, convalescence
  accélérée, chaîne entière ; deux clients.
- [ ] **Step 2 :** regarder chaque image aux deux tailles ; s'auto-critiquer : défauts vus **et** ce qui aurait dû être là
  (sons, messages, retours au patient, états limites, chat plein, infobulles de chaque objet intermédiaire).
- [ ] **Step 3 :** corriger sans demander, un test par défaut ; ce qui change une décision de Killian est consigné dans
  `revue-m6.md`. Commit.

**Estimation :** 4 à 7 h.

### Task 13: Film du métier de médecin

**Files :**
- Create : `art/films/` (sources de montage, **non commitées**), scènes de l'atelier de captures (`ScenesMedecin` ou nom du
  dépôt), `docs/superpowers/plans/2026-12-10-film-medecin.md` n'est **pas** créé : le film suit la méthode de
  `2026-12-06-film-telephone.md`
- Modify : `tasks/todo.md` (case « Un film par métier » : médecin fait), `docs/verifications/lot-m6.md`

- [ ] **Step 1 :** scénario court en français couvrant tout le métier : blessé, premiers gestes, à terre, relevage, établi,
  radiographie, opération, lit, pharmacie ; **deux points de vue** (médecin, patient) par le banc à deux clients (F9).
- [ ] **Step 2 :** tourner sous le verrou (heure de fin annoncée, rappel), regarder le film en entier image par image
  aux jalons, corriger, monter.
- [ ] **Step 3 :** copier le .mp4 final dans `C:\Users\killi\Videos\Lost Island - Films` sous « Médecin - présentation.mp4 »,
  envoyer les jalons dans la discussion ; ne rien commiter d'`art/films/`.

**Estimation :** 8 à 14 h.

### Task 14: Vérification, wiki, liste d'essais (sans export)

**Files :**
- Modify : `docs/verifications/lot-m6.md`, `docs/a-tester-par-killian.md` (section « Médecin (lot M6) »),
  `wiki/data/medecin.json` (lit d'hôpital, bonus, perfusion, chaîne de pharmacie étape par étape avec les familles et les
  ingrédients ; « Blocs d'Hospitals : lesquels servent » mis à jour), `wiki/data/objets.json` et `recettes.json`
  (préparation, substance, flacon), `wiki/tools/visuels.json`, scènes de l'atelier,
  `docs/superpowers/specs/2026-11-08-metier-medecin-design.md` (§6 : état de M5 et M6 ; §10 : points vérifiés),
  `tasks/todo.md` (section « Médecin » : M5, M6 livrés), `.superpowers/sdd/2026-12-10-lot-medecin-6/questions.md` (réponses
  reçues)

- [ ] **Step 1 :** JUnit complet avec `--rerun` (ligne `> Task :test` sans `UP-TO-DATE`) ; GameTests complets sans puis avec
  le pack ; banc, E2E et film cités.
- [ ] **Step 2 :** wiki selon `docs/wiki-instructions.md` **en entier** : captures neuves, chaque affirmation relue dans le
  code (taux, plafonds, durées, ingrédients, messages exacts), `check_wiki`, `shoot_wiki`, relecture par un autre agent en
  lecture seule avant de pousser.
- [ ] **Step 3 :** `lot-m6.md` : tests (comptes, lots, mutations vues rouges), banc, E2E, captures, choix et réponses de
  Killian, « Non prouvé et limites » (au moins : pack complet sur le mini PC, équilibrage jamais vécu en partie, ingrédients
  de départ à valider, Mac). **Pas d'export de jar.** Commit et push.

**Estimation :** 3 à 5 h.

## Estimation totale

| Tâche | Heures d'agent (bas–haut) |
|---|---|
| 0 Preuves préalables | 3–4 |
| 1 Lit d'hôpital | 6–9 |
| 2 Convalescence au lit, sommeil | 3–5 |
| 3 Moniteurs et tête de lit | 4–6 |
| 4 Perfusion | 4–6 |
| 5 Données de la pharmacie | 4–6 |
| 6 Balance | 5–7 |
| 7 Isolateur | 4–6 |
| 8 Machine à gélules | 5–7 |
| 9 Machine à flacons | 5–8 |
| 10 Chaîne de bout en bout | 3–5 |
| 11 Essais réels | 9–14 |
| 12 Revue critique | 4–7 |
| 13 Film du médecin | 8–14 |
| 14 Vérification, wiki | 3–5 |
| **Total** | **70–109 h** |

Sans l'attente du verrou Minecraft ni les tours de revue ; les tâches 11 et 13 dépassent leur fourchette dès qu'un essai réel
révèle un défaut de banc.

## Ce qui reste hors de ce lot

- Communication d'Hospitals (téléphone, tablette, ordinateur), banque de sang, maladies, soin des animaux : hors cahier.
- Constat de police sur un séjour à l'hôpital : lot P5.
- Équilibrage des taux de repos, des durées et des quantités de la chaîne : valeurs de départ, à régler par l'équipe après
  les essais de Killian.
