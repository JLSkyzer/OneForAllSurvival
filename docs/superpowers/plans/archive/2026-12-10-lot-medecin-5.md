# Lot M5 : Le coffret électrique et l'hôpital qui dépend du courant, plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development to implement this plan
> task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**But :** l'hôpital a besoin de l'ingénieur. Un **coffret électrique médical** (machine du socle commun : réserve de FE,
quatre états, usure, pannes réparées par l'ingénieur) alimente, dans un rayon de 8 blocs, les blocs d'Hospitals d'une
liste réglable (tag `oneforallsurvival:powered_medical`). Sans lui, ces blocs refusent leurs fonctions avec un message ;
une coupure ou un coffret cassé éteint toute la salle d'un coup. Sur ce courant : la **radiographie** (42 : machine,
support, **cliché** en objet, **négatoscope** qui l'affiche rétroéclairé, dossier médical), les **opérations** (41 : table
d'opération, machine d'anesthésie, instruments dans l'ordre, coupure = suspension), l'**autoclave** (47 : instruments
sales ou stériles, FE et eau potable) et la **centrifugeuse alimentée** (46 : le traitement prend du temps). Les blocs
d'Hospitals qui n'avaient **aucune fonction** deviennent utilisables ; les blocs de décor restent du décor (décision de
Killian) : inventaire dans « Inventaire des blocs d'Hospitals 4.0.0 ».

**Architecture :** nouveau paquet `dev.oneforallsurvival.hospital` (sous-paquets `power`, `station`, `lying`, `xray`,
`surgery`, `sterile`, `client`), à côté de `medical` (le corps, les blessures) dont il consomme les services. Hospitals
n'a **aucun bloc-entité** (relevé, tâche 0) et aucun de ses blocs ne reçoit de FE : on ne le modifie pas. Le **coffret**
(`CabinetBlockEntity extends ElectricMachineBlockEntity`) tient l'index de « sa salle » (blocs du tag dans le rayon,
relu toutes les 40 ticks) et **porte l'état des stations** (contenu et progression d'une centrifugeuse, par position),
sauvegardé avec lui ; un clic droit sur un bloc de station (`PlayerInteractEvent.RightClickBlock`, annulé avant le `use`
d'Hospitals) est aiguillé vers notre code, jamais vers le sien. Ce que fait chaque bloc se décrit en données
(`data/oneforallsurvival/hospital/stations.json`, `operations/*.json`) ; les règles chiffrées sont pures et testées en
JUnit. L'état « allongé » (table, et lit au lot M6) est un effet du mod avec pose forcée, sur le modèle de « À terre »
(M2). Aucun mixin sur Hospitals.

**Tech Stack :** Forge 47.4.28, Java 17, First Aid 1.20.1-1.1, Medical Remedies 1.3.0.0, Hospitals 4.0.0, Create (tuyaux,
recettes d'ingénieur), JUnit, GameTests (sans puis avec le pack), banc à deux vrais clients
(`tools/minecraft/deux-clients.ps1`), E2E sur serveur dédié avec le pack (`runServer` + `runE2eClient -PwithPack`).

**Spec :** [le métier de médecin](../../specs/archive/2026-11-08-metier-medecin-design.md) : §4 (« Coffret électrique médical »,
actions réservées), features **42** (radiographie), **41** (opérations), **47** (autoclave), **46** (centrifugeuse
alimentée), §3 (« Intégration »), §8 (GameTests « un instrument sale augmente le risque », « une coupure du coffret
suspend une opération » ; scénario de panne ; scénario d'acceptation de l'hôpital), §9 (décisions des 2026-11-11 et
2026-12-03, choix de l'auteur « le patient accepte l'anesthésie, sauf s'il est à terre », « un mauvais instrument blesse
sans tuer », « blocs d'Hospitals alimentés par un coffret du mod »). Électricité : le cahier d'ingénieur (archive
`2026-11-06-features-lost-island-design.md`) pour le socle machine.

**Base :** les lots M1 à **M4 finis** (ce plan ne commence pas avant) :
[plan M1](2026-12-05-lot-medecin-1.md), [plan M2](2026-12-09-lot-medecin-2.md), les plans M3 et M4 (à lire en entier au
démarrage : leurs noms de classes font foi sur tout nom écrit ici entre « à relire »), [vérification M2](../../../verifications/lot-m2.md),
[revue M1-M2](../../../verifications/revue-m1-m2.md). Socle de l'ingénieur : `machine/ElectricMachineBlockEntity`
(`wantsToWork`, `energyPerTick`, `workTick`, `afterTick`, `breakDown`, `repair`), `DesalinatorBlockEntity` (cuves de
fluide, bouteilles, `ContainerData`, menu et écran : modèle de l'autoclave), `WallSocketBlockEntity` (alimentation par
n'importe quelle face), `ItemBattery`, `RoleGate.requireDoctor`, `FirstAidBody`, `DownedService` (modèle d'état-effet
et de gestes coupés).

## Inventaire des blocs d'Hospitals 4.0.0

Source : jar `hospitals-h2fZRbSr.jar` (sha `46c9b9eb…`, version du pack, identique au jar de développement,
[vérification M1](../../../verifications/lot-m1.md)), **lecture seule**, relevé par `javap -p -c` des 161 blocs enregistrés
(`HospitalsModBlocks`) le 10/12/2026 ; rien n'a été exécuté. Constats : **aucun bloc-entité** ; seuls 8 blocs ont un
`use` (`CentrifugeBlock`, `PurifierBlock`, `IDCardScannerBlock`, `RoomFlags`×5) ; tout le reste n'a que forme, orientation
et lumière. Les menus de la centrifugeuse et du purificateur sont sans bloc (`CentrifugeGUIMenu`, `PurifierGuiMenu`,
quatre cases, **un bouton** qui lance la conversion **sur l'instant** : `CentrifugeLogicProcedure`, `PurifierLogicProcedure`) ;
les cases ne sont pas sauvegardées. La **centrifugeuse réfrigérée** (`RefridgeratedCentrifugeBlock`) n'a **aucune
fonction** dans Hospitals.

| Classe | Blocs | Verdict | Justification |
|---|---|---|---|
| **Fonctionnel à faire, ce lot (8)** | | | |
| Machine de radiographie, support de radiographie (Bucky Stand), négatoscope **vide** (`XRAY_LIGHT_BOX_BLANK`) | 3 | fonctionnel à faire (42) | Le cahier en fait la chaîne de la radiographie ; aucun n'a de geste |
| Table d'opération, machine d'anesthésie | 2 | fonctionnel à faire (41) | Le cahier : opérations sur la table, à proximité de la machine alimentée |
| Centrifugeuse, centrifugeuse réfrigérée, purificateur | 3 | fonctionnel à faire (46) | La centrifugeuse et le purificateur ont une logique **instantanée et sans courant** ; la réfrigérée n'en a aucune (choix de l'auteur C3 : même fonction que la centrifugeuse) ; le purificateur suit la même règle (C4) |
| **Fonctionnel, autre lot (10 : 2 faits en M4, 8 en M6)** | | | |
| Lavabo chirurgical, distributeur de gel | 2 | **fait en M4** (feature 43, « mains propres ») | Relu en tâche 0 : le tag `oneforallsurvival:hand_washing` les contient, `HandWashing` leur donne l'effet « Mains propres ». Rien ne revient en tâche 9 |
| Lit d'hôpital, unité de tête de lit, moniteur cardiaque, perche à perfusion | 4 | M6 (44) | Repos, bonus, perfusion |
| Balance analytique, isolateur de préparation, machine à gélules, machine à flacons | 4 | M6 (48) | Chaîne de pharmacie |
| **Déjà fonctionnel dans Hospitals, non touché (6)** | | | |
| Lecteur de badge (redstone), cinq panneaux de salle (`RoomFlags`) | 6 | laissé tel quel | Gestes complets d'Hospitals, sans lien avec le soin ; le lecteur reste indépendant du coffret |
| **Décoration, reste décoratif (137 : 60 + 33 + 12 + 9 + 10 + 6 + 7)** | | | |
| Sols, murs, briques, carrelages, vinyles, plafond suspendu, ventilation, béton, cloisons | 60 | décoration | Rendus à la table par M3 (`tableAllowedItems`) |
| Mobilier : bureaux, chaises, plateaux, imprimante, téléphones de bureau, caisse, comptoirs de pharmacie, étagères, tiroirs, chariots, bacs, poubelles, cartons | 33 | décoration | Aucun contenu ni geste dans Hospitals, rien dans le cahier |
| Salle d'opération : lampe chirurgicale, panneau, gaz médical (plafond, alarme), instruments posés, plans de travail et chariots stériles, armoire réfrigérée | 12 | décoration | Ambiance de salle d'opération ; non listés au cahier |
| Appareils et écrans de décor : écrans d'ordinateur (radio, scanner), échographe, poste de monitoring fœtal, pousse-seringues, chariots de service et de réanimation | 9 | décoration | Le cahier retire la communication |
| Signalétique et sécurité : croix, panneaux, extincteur, point d'information | 10 | décoration | Rien dans le cahier |
| Négatoscopes **imprimés** (bras, poitrine, pieds, mains, cou) et `x_ray_light` | 6 | décoration | Ils montrent déjà une image fixe (C8) |
| Blocs pleins de décor (`th_block`, `ph_block`, `ra_block`, `wa_block`, `fa_block`) et sang (`spilledblood`, `mixed_blood`) | 7 | décoration | Aucune logique |

Les comptes ci-dessus sont ceux de la **liste exacte des 161 blocs** écrite par la tâche 0 dans
`docs/verifications/lot-m5.md` (les « ≈ » du premier jet étaient faux : 60 sols et murs au lieu de ≈ 85) ; le fichier de
données `stations.json` ne cite que les 8 blocs de ce lot. Les verdicts sont aussi dans le wiki du chapitre (« Blocs d'Hospitals : lesquels servent »).

## Ce qui existe déjà (à relire dans le code au démarrage ; relevé du 10/12/2026)

| Pièce | Où | État |
|---|---|---|
| Socle machine | `machine/ElectricMachineBlockEntity` (états `STOPPED/RUNNING/NO_POWER/FAULT`, `afterTick` appelé à chaque tick, usure, `takeDamage`, `drainEnergy`), `ElectricMachineBlock`, `MachineConfig`, `FaultType`, `MachineWear` | livré (lots 0 et 1) ; le coffret en hérite |
| Machine à cuves et menu | `food/DesalinatorBlockEntity` (`FluidTank` d'eau et d'eau potable, bouteille de verre, `ContainerData`), `DesalinatorMenu`, écran ; `FoodRegistry.POTABLE_WATER`, `POTABLE_WATER_BOTTLE` | livré ; modèle de l'autoclave |
| Réserve de rôle | `RoleGate.requireDoctor` (clé `doctor_only`), `canDoDoctorWork` | livré |
| Soins médicaux réservés | tag `medical_care` + `data/oneforallsurvival/medical_items/hospitals.json` : `scalpel`, `forceps`, `retractor`, `surgicalscissors`, `percussionhammer`, `tourniquet`, seringues, poches ; **`hospitals:surgicalmarker` n'y est pas** | à compléter (tâche 6) |
| Corps | `medical/FirstAidBody` (`parts`, `part`, `set`, `healTo`), `WoundFloor`, `DownedRules` | livré |
| État-effet | `DownedService` (état persistant `PERSISTED_NBT_TAG`, effet = vue, `MobEffectEvent.Remove` annulé, gestes coupés, pose forcée côté client par `DownedClient`) | modèle de « allongé » (tâche 3) |
| Convalescence | `ConvalescenceRules.durationAfter`, effet `convalescent`, donnée « après une opération » prévue au cahier 45 | à brancher (tâche 9) |
| Stéthoscope, diagnostic | `StethoscopeService`, `Diagnosis`, `DiagnosisPacket` (id 50) | à étendre d'une ligne « sous anesthésie » (tâche 9) |
| Protocole réseau | **relevé en tâche 0 (12/12) : `BenchNetwork.PROTOCOL = "28"` (M4, tâche 8), plus grand identifiant de paquet en service 64 (`ID_PILL_FAMILIES`)** ; M3 : « 22 » puis « 24 », paquets 53 à 57 ; maire « 21 », « 23 », « 25 », « 27 », paquets 58 et 59 ; police « 20 », « 26 », paquets 51, 52, 60 à 63 | **prendre la valeur suivante libre au moment de coder (« 29 » si rien n'a bougé : le revérifier), identifiants à partir de 65, une seule montée pour le lot** (tâche 2) |
| Joueurs d'essai | `JoueurDeTest` (devcontent) | livré |
| Dossier médical, blessures qui durent, mains propres, pilules en données | M3 (49), M4 (36, 37, 43, 34) | **relu en tâche 0** : tableau « notion, classe réelle, signature » dans `docs/verifications/lot-m5.md` ; `MedicalRecords.write(ServerPlayer, RecordLine)`, `BodyWounds`, `FractureRules.HIDDEN/OPEN`, `InfectionRules.chance(dirtyHands, dirtyInstrument, config)`, `HandWashing` |

## Faits établis à l'écriture (10/12/2026, jar Hospitals, `javap`, rien d'exécuté)

| # | Fait | Conséquence |
|---|---|---|
| E1 | `HospitalsModBlocks` : 161 blocs ; aucune classe de bloc-entité dans le jar (`block/entity` absent) | L'état d'une station ne peut pas vivre dans le bloc : il vit dans le coffret |
| E2 | `CentrifugeBlock.use`, `PurifierBlock.use` ouvrent un menu par `NetworkHooks.openScreen` sans bloc-entité ; le bouton (`CentrifugeGUIButtonMessage`, `PurifierGuiButtonMessage`) appelle `CentrifugeLogicProcedure.execute(Entity)` qui **convertit sur l'instant** (poche pleine + seringue vide ↔ seringue pleine + poche vide ; `PurifierLogicProcedure` : sang mêlé vers poche vide ou seau) | On ouvre **notre** menu (cases, bouton, minuterie, FE) ; les conversions se font par les procédures d'Hospitals (`BloodBagItemToSyringeItemProcedure.execute(ItemStack)`, `SyringeItemToBloodBagItemProcedure.execute(ItemStack)`) pour rester identiques, ou par une table à nous si M3 a neutralisé le groupe sanguin autrement (à relire) |
| E3 | `RefridgeratedCentrifugeBlock` : aucun `use` | Question C3 du plan : même fonction |
| E4 | `XRayMachineBlock`, `XRAYBuckyStandBlock`, `XRAYLightBox*Block`, `OperatingTableBlock`, `AnaestheticMachineBlock` : `FACING`, forme, lumière, rien d'autre | Tout est à écrire de notre côté |
| E5 | Instruments d'Hospitals : `scalpel`, `forceps`, `retractor`, `surgicalscissors`, `surgicalmarker`, `tourniquet`, `percussionhammer` (objets simples, sans NBT) | Notre NBT `oneforallsurvival:sterility` ne gêne aucun de leurs gestes ; seul `surgicalmarker` manque au tag des soins médicaux |
| E6 | `Player.setForcedPose(Pose)` existe (M2, E4) ; `LivingEntityRenderer.setupRotations` lit `getBedOrientation()` qui est nul-sûr | Allongé = pose `SLEEPING` forcée (à prouver F3) |
| E7 | `MobEffectEvent.Remove` annulable (M2, E5) | Nos effets `lying` et `anesthetised` se protègent comme `downed` |

## Faits à prouver avant de s'appuyer dessus (tâche 0)

| # | Fait supposé | Tâches | Si faux |
|---|---|---|---|
| F1 | Annuler `RightClickBlock` (côté serveur **et** client) sur un bloc d'Hospitals empêche son `use` (menu de la centrifugeuse) et laisse notre menu s'ouvrir, aussi avec un objet en main et accroupi | 2, 8 | Mixin d'`OptionalModMixinPlugin` sur `CentrifugeBlock.use` (plage `4.0.0`), comme Create ; consigné |
| F2 | Un `BlockEntity` du coffret garde un état par position pour des blocs étrangers, sauvegardé et relu au rechargement du chunk, sans fuite quand le bloc est cassé (rescan) ; coût du rescan de 17 × 17 × 17 blocs toutes les 40 ticks, mesuré à 4 coffrets | 1, 2 | Rescan par section de chunk (`maybeHas`) ou toutes les 100 ticks |
| F3 | `setForcedPose(SLEEPING)` posée côté serveur **et** côté client (d'après l'effet) couche le joueur sur la table, sans retour debout ni saut d'image, vu par un deuxième client ; l'accroupi le relève | 3 | Pose réécrite par un mixin sur `Player.updatePlayerPose` (même condition que M2, F3) |
| F4 | Une entité du mod accrochée à un bloc non plein (`HangingEntity`, négatoscope vide) tient, se sauvegarde, se suit côté client, tombe avec le bloc ; `survives` redéfini | 5 | Cliché affiché par un rendu de niveau (`RenderLevelStageEvent`) sur un registre synchronisé à l'arrivée du chunk |
| F5 | `ItemTooltipEvent` ajoute l'état sale/stérile à `hospitals:scalpel` sans le modifier ; un NBT sur la pile ne casse ni sa recette ni ses gestes | 6 | Infobulle seulement par un objet du mod |
| F6 | Un `BlockEntityRenderer` du coffret dessine des voyants sur des blocs voisins jusqu'à 8 blocs (`getRenderBoundingBox` élargie), sans coût mesurable | 1 | Voyants réduits au coffret et à des particules (`END_ROD`) au-dessus des blocs |
| F7 | Les procédures d'Hospitals (E2) s'appellent hors de leur menu avec une pile en paramètre ; leur résultat dépend du groupe sanguin tel que M3 l'a neutralisé | 8 | Table de conversion à nous, en données |
| F8 | Un menu à `ContainerData` de 8 entiers et 6 cases, lié à une **position sans bloc-entité** (le coffret la sert), reste valide quand le coffret est cassé (fermeture) | 8 | Menu fermé par `stillValid` sur le coffret |
| F9 | Lire dans M3 et M4 : `MedicalRecords.append` (`medical/record`, M3 : ajouter une ligne), états de fracture cachée et ouverte, de saignement interne, d'infection grave, facteur « instruments sales » du risque d'infection, geste « mains propres » | 4, 6, 9 | Noms réajustés ; si un geste manque (lavabo), la tâche 9 le reprend |

### Verdicts de la tâche 0 (12/12/2026, détail et preuves dans `docs/verifications/lot-m5.md`)

| # | Verdict | Conséquence pour le plan |
|---|---|---|
| F1 | **établi** | Serveur : le clic droit annulé par un écouteur `HIGH` (main vide, objet en main, accroupi, avec ou sans objet) n'ouvre jamais le menu d'Hospitals et laisse s'ouvrir le nôtre ; sans écouteur il s'ouvre (témoin). Client : lu au `javap`, l'événement est posté avant l'envoi du paquet et le paquet part même annulé. **L'écouteur annule les deux mains** (comme `HandWashing`), il n'ouvre le menu qu'à la main principale. Le repli Mixin n'est pas nécessaire |
| F2 | **établi** (persistance, coût) ; **à prouver tâche 1** (fuite à la casse, propriétaire unique) | Un état par position de blocs étrangers, porté par un bloc-entité, survit à la sauvegarde, au déchargement et au rechargement du chunk. Rescan 17 × 17 × 17 pour quatre coffrets : 2,5 à 3,5 ms (19 652 positions, 125 à 177 ns), une fois toutes les 40 ticks : le repli par section de chunk n'est pas nécessaire |
| F3 | **à prouver (tâche 3)** | `Player.setForcedPose` existe (relevé) ; le rendu et le deuxième client sont du premier client |
| F4 | **établi côté serveur** ; affichage client **à prouver (tâche 5)** | Une entité du mod accrochée au négatoscope vide (`HangingEntity`, `survives` redéfini) tient plus de 100 ticks, se sauvegarde et se relit, tombe quand le bloc part, **mais seulement au contrôle suivant (tous les 100 ticks, constaté) : la tâche 5 contrôle `survives()` plus souvent (tous les 5 ticks) pour rendre le cliché tout de suite** |
| F5 | **établi** | L'infobulle d'`ItemTooltipEvent` ajoute une ligne à `hospitals:scalpel` sans le modifier ; avec un NBT, la pile reste le même objet, passe `Ingredient.test`, garde attributs, animation et taille, et ne s'empile plus avec une pile neuve. `ScalpelItem` est une **épée** (`SwordItem`), les six autres instruments sont des `Item` sans code. Rendu de l'infobulle à l'écran : à regarder en tâche 6 |
| F6 | **à prouver (tâche 1)** | Demande un client |
| F7 | **établi** | `BloodBagItemToSyringeItemProcedure.execute(ItemStack)` et `SyringeItemToBloodBagItemProcedure.execute(ItemStack)` s'appellent hors menu, ne dépendent d'**aucun joueur ni groupe** (table d'objets : 8 poches vers 8 seringues, retour exact, `bloodbagempty` et `bloodbagused` rendent la pile vide) ; `CentrifugeLogicProcedure.execute(Entity)` lit `containerMenu` comme `HospitalsModMenus.MenuAccessor` : inutilisable avec notre menu, la tâche 8 écrit sa propre règle (relevée en tâche 0) |
| F8 | **établi** | Un menu à 6 cases et 8 entiers lié à une position sans bloc-entité s'ouvre par `NetworkHooks.openScreen`, reste ouvert tant que `stillValid` est vrai et se ferme au `doTick` qui suit la casse du bloc |
| F9 | **établi, avec corrections** | Voir « Corrections issues de la tâche 0 » ci-dessous |

### Corrections issues de la tâche 0

- **Inventaire** : lavabo et distributeur de gel sont déjà servis par M4 ; 137 blocs décoratifs répartis comme au tableau.
- **Tâche 4** : `XrayRules.marks` lit `BodyWounds.get(player)` (une `Wound` de genre `FRACTURE`, drapeaux `FractureRules.HIDDEN`
  et `OPEN` dans `a()`), pas un type « PatientWounds ». M4 n'a **aucune méthode qui révèle** une fracture cachée : la tâche 4
  ajoute `FractureService.reveal(ServerPlayer, EnumPlayerPart)` (lève `HIDDEN`, dit le message au patient, écrit au dossier) ;
  c'est ce qui lève le refus `Bone.HIDDEN` du plâtre.
- **Tâche 5** : le contrôle de `survives()` de l'entité du cliché se fait tous les 5 ticks (F4).
- **Tâche 6** : `InfectionService.onTreatedOpenWound(healer, patient, part)` passe `false` à `InfectionRules.chance` pour
  l'instrument sale : la tâche 6 ajoute une variante qui prend un booléen (`dirtyInstrument`) ; `InfectionRules.Config` porte
  déjà `dirtyInstrumentFactor` (réglage `infectionDirtyInstrumentFactor`, 5 au départ).
- **Tâche 9** : guérir = `WoundsService.cure(player, filtre)` (retire, rafraîchit les vues) ; fermer une fracture ouverte sans la
  guérir = `BodyWounds.replace` avec `a()` sans `FractureRules.OPEN` (**choix à faire en tâche 9** : l'opération guérit
  l'infection grave et l'hémorragie interne, et ferme la fracture ouverte, qui reste à plâtrer ; à écrire en « Choix de
  l'auteur »). L'infection grave se lit par `InfectionRules.stage(wound) == Stage.SEVERE`, et son refus d'antibiotique est
  `Dose.SURGERY`. `RecordKind` n'a ni `OPERATION` ni `XRAY` ni `STERILISE` : les ajouter (les lectures par nom ignorent
  ce qu'elles ne connaissent pas) et écrire leurs lignes dans `RecordText`.
- **Tâche 8** : table de conversion de départ (centrifugeuse d'Hospitals, relevée au `javap`, sorties vides exigées) :
  poche pleine du tag `hospitals:blood_bags` (case 0) + au moins 4 seringues vides (case 1) donnent 1 poche vide (case 2) et
  4 seringues pleines du même groupe (case 3) ; seringues du tag `hospitals:syringes_excluding_mixed` (case 0, 4) + 1 poche
  vide (case 1) donnent 4 seringues vides et 1 poche pleine ; la seconde branche est lue, **non rejouée**.

## Global Constraints

- Textes joueurs en français avec accents (`fr_fr` et `en_us`) ; jamais « SolarTown ». Le serveur fait foi ; chaque geste est
  revérifié au serveur (rôle, portée, vue, courant, état du patient).
- **Hospitals, Medical Remedies et First Aid ne sont jamais modifiés** : événements Forge, API, données, entités et blocs
  du mod. Aucun mixin sur Hospitals sauf repli de F1, consigné.
- Un bloc d'Hospitals de la liste `powered_medical` **sans coffret alimentant** refuse sa fonction par un message
  (`message.oneforallsurvival.hospital.no_power`) ; **une coupure suspend sans rien perdre** (progression, contenu,
  opération en cours) et reprend au retour du courant.
- Réserve de rôle (cahier §4) : radiographier, opérer, centrifuger, purifier = **médecin** (`RoleGate.requireDoctor`,
  contournement de l'équipe par `hasPermissions(2)`, jamais un `FakePlayer`) ; le patient agit sur lui-même (s'allonger,
  accepter). L'autoclave est libre (C5).
- Tout dégât du mod (mauvais instrument) passe par une `DamageSource` normale et la répartition First Aid, **sans jamais
  descendre sous le plancher des blessés** ; une opération ne tue jamais.
- Valeurs chiffrées : valeurs de départ dans `oneforallsurvival-hospital.toml` (section `hospital`, rechargé sans
  redémarrage), jamais en dur ; un GameTest qui change un réglage a son lot, le rend en `@AfterBatch`, guetteur de
  fichiers neutralisé (`ConfigSansRelectureDEssai`).
- Durées longues sur le temps du monde ou le temps connecté selon le cas, dites dans chaque tâche.
- Paquets bornés à la construction ; `toString` des `record` portant un identifiant de joueur masqué ; **protocole : une
  seule montée pour le lot, à la valeur libre suivante au moment de coder** (écrire dans la vérification la valeur prise
  et celle des lots voisins), avec l'essai « client à l'ancien protocole refusé » ; identifiants de paquets : les
  suivants libres après le plus grand en service.
- GameTests : 8 par classe au plus ; `@AfterBatch` qui fait partir les joueurs d'essai, rend vie, effets, rôles,
  réglages, vide les stations ; espace fermé (pourtour et plafond) pour tout essai de plus de quelques secondes ;
  `doTick()` avant de lire une vie ; chaque lot passé **sans puis avec le pack**. Les tâches de code ne lancent que des
  essais **ciblés** ; les passes complètes sont aux tâches 11 à 13.
- Visuels finaux faits par Claude, style bricolage et récupération (blanc, vert d'eau, bleu, croix rouge) : bloc, états
  et voyants du coffret, bloc et écran de l'autoclave, cliché (objet, image, négatoscope), écrans de la centrifugeuse et de
  l'opération, icônes des effets « Allongé » et « Anesthésié » ; chaque état capturé et regardé aux deux tailles (1280 × 720
  et interface 320 × 240).
- Lancements : verrou Minecraft du poste (`C:\Users\killi\.claude\lancement-minecraft.txt`, procédure du `CLAUDE.md`
  global, à donner à tout sous-agent qui lance), heure de fin annoncée et réveil programmé ; compiler
  `compileJava compileTestJava compileDevcontentJava` avant la prise ; aucune compilation pendant un lancement ; clients
  sur le second écran sans prise de souris ; `--args=--username=Robin` pour les captures du wiki.
- Wiki dans le même travail, selon [docs/wiki-instructions.md](../../wiki-instructions.md) lu **en entier** (chemin à
  donner à tout agent qui y touche) ; liste d'essais de Killian dans `docs/a-tester-par-killian.md`.
- Commits par chemins (`git commit -F <fichier> -- <chemins>`), jamais `-A`, `-N` ni `.`, jamais les fichiers étrangers :
  `art/films/`, `SondeT5Serveur.java`, entrées « A » de l'index, `ScenesTelephone.java`. On travaille sur `main`.
  **Pas d'export de jar** sans accord de Killian.

## Review Focus

1. **Un bloc qui marche sans courant** : centrifugeuse ouverte coffret éteint, radiographie sur un coffret en panne,
   opération après coupure, bloc hors du rayon de 8 (distance 8,0 et 8,1), coffret cassé pendant un traitement, deux
   coffrets qui se recouvrent. Tests : `CoffretGameTests` (tâche 1), `StationsGameTests` (tâche 2).
2. **Du contenu perdu** : bloc de station cassé ou explosé avec des poches dedans, coffret cassé, chunk déchargé en cours
   de traitement, déconnexion du médecin ou du patient en pleine opération. Tests : `StationsGameTests`,
   `OperationGameTests` (tâche 9).
3. **Un joueur coincé allongé ou endormi** (cahier §2, « sans aucune issue ») : accroupi libère toujours sauf sous
   anesthésie ; anesthésie qui ne finit jamais (médecin parti, déconnecté, sans rôle, courant coupé longtemps) : réveil
   garanti au délai `operationAbandonSeconds` ; mort par le vide ou `/kill` toujours possibles. Tests : `AllongeGameTests`
   (tâche 3), `OperationGameTests`.
4. **Un citoyen qui fait un geste de médecin** : radiographier, ouvrir une opération, lancer la centrifugeuse, paquet
   forgé (autre patient, 20 blocs, patient debout non consentant). Tests : `RadiographieGameTests`, `OperationGameTests`,
   `StationsGameTests`.
5. **Un cliché ou un instrument qui ment** : cliché d'un autre joueur, fractures cachées absentes ou fausses, instrument
   « stérile » sans passage à l'autoclave, état perdu au changement de pile, empilement sale + stérile. Tests :
   `ClicheGameTests`, `SterilisationGameTests` (tâches 5 à 7).
6. **L'ordre des instruments** : mauvais instrument, instrument identique deux fois, instrument en dehors du tag, opération
   abandonnée à moitié puis recommencée, deux médecins sur la même table. Test : `OperationGameTests`.

---

## Décisions de Killian déjà prises (cahier, §9 et lots précédents)

- **2026-11-11** : le cliché s'affiche sur le négatoscope (rétroéclairé) ; pas de groupe sanguin, nulle part (transfusion
  universelle) ; les blocs de décoration d'Hospitals se fabriquent à la table par tous.
- **2026-12-03** : un joueur blessé ne meurt pas : une opération ne tue pas non plus (choix de l'auteur du cahier : « un
  mauvais instrument blesse sans tuer »).
- **09/12/2026** : « TOUT ce que demande le cahier », aucune version réduite du coffret ni de l'hôpital ; ce qui ne sert à
  rien dans Hospitals reste décoratif ; réponses M2 : convalescence « deux fois plus vite au lit d'hôpital » reportée en M6.

## Questions à Killian

Fichier : `.superpowers/sdd/2026-12-10-lot-medecin-5/questions.md` (4 questions). Le plan applique la **recommandation** de
chaque question tant qu'une autre réponse n'est pas arrivée ; les tâches 0, 1, 3, 6 n'en dépendent pas. **Ces réponses
font autorité** sur tout texte du plan écrit avant elles.

| Question | Recommandation | Tâches touchées |
|---|---|---|
| Q1. La fiche d'opération montre-t-elle l'ordre des instruments au médecin ? | A : oui, les étapes et la prochaine sont lisibles ; le mauvais instrument coûte quand même de la vie | 9, 10 |
| Q2. La radiographie consomme-t-elle autre chose que du courant ? | A : non, seulement des FE | 4 |
| Q3. Qui peut se servir de la centrifugeuse, du purificateur et de l'autoclave ? | A : centrifugeuse et purificateur au médecin, autoclave à tous | 2, 7, 8 |
| Q4. La centrifugeuse réfrigérée (sans fonction dans Hospitals) | A : même fonction que la centrifugeuse, en plus rapide | 8 |

(Dans le corps du plan, ces choix s'appellent C3, C4, C5 : C3 = Q4 pour la réfrigérée, C4 = purificateur identique à la
centrifugeuse, C5 = Q3 pour l'autoclave libre.)

## Choix de l'auteur (cas limites, l'option la plus simple ; contestables)

- **C1. Le coffret est une machine de l'ingénieur** : recette sur la table normale (partie à l'établi d'ingénieur
  d'elle-même), conditions `create`, comme le dessalinisateur ; réserve 6 000 FE, réception 200 FE/tick (`TOWN_MAX_RECEIVE`),
  rayon 8 en distance euclidienne depuis le centre du coffret. Le cahier ne dit pas qui le fabrique.
- **C2. Consommation** : **veille** de 2 FE/tick tant qu'au moins un bloc de la liste est dans le rayon, plus la charge de
  chaque bloc **en marche** (radiographie 25 FE/tick pendant la pose, anesthésie 10, centrifugeuse 15, purificateur 8) ;
  le cahier dit seulement « dépend du nombre de blocs alimentés en marche ». Les charges d'une tick sont lues au tick
  suivant (un tick de retard accepté).
- **C3. Centrifugeuse réfrigérée** = même fonction, 30 % plus rapide (réglage) ; sa « fonction » n'existe pas dans
  Hospitals (E3).
- **C4. Le purificateur** (qui a une fonction dans Hospitals) suit la règle de la centrifugeuse : courant et durée.
- **C5. L'autoclave** n'est pas réservé au médecin (les instruments le sont déjà).
- **C6. Possession d'une station** : le premier coffret qui l'inscrit la possède ; si ce coffret disparaît, son contenu
  tombe à la position du bloc et un autre coffret la reprend au rescan. Une station n'est jamais à deux coffrets.
- **C7. Voyants** : un petit voyant lumineux (vert alimenté, rouge coupure) dessiné sur chaque bloc de station par le
  coffret (cahier : « s'éclaire, à définir avec les visuels »).
- **C8. Négatoscope** : seul le négatoscope **vide** reçoit un cliché ; les cinq imprimés restent du décor.
- **C9. Radiographie** : patient debout à moins de 1,5 bloc devant le support (côté `FACING`), support à moins de 6 blocs
  de la machine ; pose de 3 s (60 ticks), interrompue si le patient s'éloigne, sans courant dépensé au-delà de la pose.
  Le médecin ne peut pas se radiographier lui-même (il n'est pas devant le support en même temps).
- **C10. Opération** : le patient se couche sur la table (clic droit main vide) ou, s'il est à terre, un médecin accroupi
  l'y place d'office ; la machine d'anesthésie doit être à 3 blocs de la table, alimentée. Opérations de départ et
  séquences d'instruments en **données** : hémorragie interne = marqueur, scalpel, écarteur, pinces, ciseaux (l'exemple du
  cahier) ; fracture ouverte = garrot, marqueur, scalpel, écarteur, pinces ; infection grave = marqueur, scalpel,
  écarteur, ciseaux, pinces (ces deux dernières séquences sont des **valeurs de départ inventées**, le cahier n'en
  donne qu'une). Mauvais instrument : −1 point de vie (réglable) à la partie la plus touchée, jamais sous le plancher.
- **C11. Réveil** : opération finie ou abandonnée (médecin parti à plus de 6 blocs, déconnecté, privé du rôle pendant
  30 s), le patient se réveille, avec la convalescence (45) ; la coupure de courant **n'est pas** un abandon et n'a pas de
  délai, mais un patient anesthésié plus de 5 minutes sans courant est réveillé (garde-fou, cahier §2).
- **C12. Instruments** : « sale » = NBT `oneforallsurvival_dirty` sur la pile ; neuf = stérile. Un instrument devient sale
  à **la fin d'une étape** où il a servi, qu'elle réussisse ou non.
- **C13. Autoclave** : 8 cases d'instruments, cuve de 2 000 mB d'eau potable (tuyau Create ou bouteilles de la case
  dédiée, 250 mB chacune), un cycle de 20 s à 20 FE/tick et 250 mB passe **tous** les instruments sales présents en stériles.
- **C14. Cliché** : un objet par radiographie (pile de 1), qui ne porte aucun identifiant de joueur lisible hors le nom
  affiché ; sous cagoule le nom est masqué comme au Tab.
- **C15. Allongé** : état `lying` (effet infini caché du joueur, pose `SLEEPING`) ; on s'en relève en s'accroupissant,
  sauf sous anesthésie.
- **C16. Cliché sur le négatoscope (tâche 5)** : **lecture libre** (l'image est dessinée sur le bloc, tout le monde la voit ;
  un cliché en main s'ouvre en grand par un clic droit dans le vide, sans droit) ; **pose et reprise au médecin** (clic droit
  cliché en main pour poser, main vide pour reprendre ; un citoyen reçoit « Seul un médecin peut faire cela. »). Un cliché sans
  image (vierge) n'est pas posé. Le négatoscope vide est un cadre accroché (`ClicheFrameEntity`) dans le bloc même : il part
  avec le bloc (contrôle toutes les 5 ticks) et l'objet cliché tombe ; un cadre n'est jamais frappé (`hurt` ne cède qu'au vide
  et à `/kill`).
- **C17. Éclairage** : alimenté (`PoweredRooms.isPowered`, relevé toutes les 5 ticks et à la pose, donnée synchronisée), la plaque
  est dessinée à pleine lumière ; sans courant, un aplat sombre **identique pour tous les clichés** (rien ne s'y lit, rien du
  cliché ne fuit) à la lumière de la pièce. Une coupure n'enlève pas le cliché, elle l'éteint.
- **C18. Image** : 44 x 40 pixels (plaque de verre 44 x 40, film 24 de large au milieu), tirée des seules marques : le nom et la
  date n'y entrent pas ; fracture cachée = halo rose, fracture ouverte = écharde ; dessinée par `ClicheImage` (pur).

### Task 0: Preuves préalables (aucun code de production)

**Files :**
- Create : `docs/verifications/lot-m5.md` (sections « Inventaire des 161 blocs » et « Preuves préalables »), sonde
  jetable `SondeM5GameTests` (devcontent, retirée avant le commit)
- Lire : plans et vérifications M3 et M4, `DownedService`, `DownedClient`, `DesalinatorBlockEntity`, jars Hospitals et
  Forge mappé (`javap`)

- [x] **Step 1 :** recopier E1 à E7 dans `lot-m5.md` avec leur source (relire chaque classe) et écrire la **liste des 161
  blocs** (identifiant, classe, verdict de l'inventaire ci-dessus, ligne de justification) ; corriger les comptes du plan.
- [x] **Step 2 :** F9 : lire M3 et M4, remplir un tableau « notion, classe réelle, signature » (dossier, fracture cachée,
  fracture ouverte, saignement interne, infection grave, risque d'infection et son entrée « instruments sales », mains
  propres, fichier des pilules). Si M3 ou M4 ont mal nommé quelque chose, **corriger ce plan** avant la tâche 1.
- [x] **Step 3 :** F1, F2, F4 à F8 : sonde GameTest avec le pack (verrou, `-PwithPack`) : clic droit annulé sur une
  centrifugeuse d'Hospitals avec un objet en main ; coffret d'essai qui garde un état par position, rechargé ; entité
  accrochée au négatoscope vide ; pose forcée ; infobulle ; procédures d'Hospitals appelées avec une pile ; un résultat
  par fait au journal.
- [x] **Step 4 :** F3, F6 attendent le premier client (tâches 1 et 3) : notés « à prouver ».
- [x] **Step 5 :** verdicts dans `lot-m5.md` ; corriger ce plan si un fait tombe ; sonde retirée.

**Preuve de sortie :** neuf faits « établi », « à prouver (tâche n) » ou « faux, voici la conséquence » ; inventaire des
161 blocs. **Estimation :** 3 à 5 h.

### Task 1: Le coffret électrique médical

**Files :**
- Create : `hospital/power/CabinetBlock.java`, `CabinetBlockEntity.java`, `CabinetRules.java` (pur),
  `PoweredRooms.java` (interrogation), `hospital/HospitalConfig.java` (`oneforallsurvival-hospital.toml`),
  `hospital/HospitalRegistry.java` (blocs, objets, entités, menus, effets, écouteurs ; **réutilisée par les tâches 2 à 9**),
  `hospital/client/CabinetRenderer.java` (voyants, F6), `data/oneforallsurvival/tags/blocks/powered_medical.json`
  (blocs d'Hospitals en `"required": false`), `recipes/medical_cabinet.json`, blockstate, modèle, trois textures d'états
  (arrêt, marche, sans courant, panne), `lang/*.json`
- Modify : `OneForAllSurvival.java` (inscription), `bench` (la recette est listée à l'établi d'ingénieur d'elle-même, fait E8
  du M1 : vérifier), onglet créatif
- Test : `CabinetRulesTest` (JUnit) ; GameTests `CoffretGameTests` (lot `hopital_coffret`)

**Interfaces :**
- Produces : `CabinetRules.load(int standby, List<Integer> activeLoads) : int` (somme bornée, jamais négative) ;
  `CabinetRules.inRange(BlockPos center, BlockPos pos, double radius) : boolean` (distance euclidienne, bornes incluses) ;
  `CabinetRules.pickOwner(List<Candidate> cabinets, BlockPos station) : Optional<Candidate>` (le plus proche, égalité par
  position la plus petite) ; `PoweredRooms.supplier(Level, BlockPos) : Optional<CabinetBlockEntity>` (coffret **en
  marche** dont la salle contient la position) ; `PoweredRooms.isPowered(Level, BlockPos) : boolean` ;
  `CabinetBlockEntity#room() : List<BlockPos>`, `#declareLoad(BlockPos station, int fePerTick)`, `#isSupplying() :
  boolean` (état `RUNNING`), `#stations() : Map<BlockPos, StationData>` (tâche 2).
- Consumes : `ElectricMachineBlockEntity` (`wantsToWork` = au moins un bloc de la liste dans le rayon ; `energyPerTick` =
  veille + charges déclarées ; `afterTick` appelle les stations de la tâche 2).

- [x] **Step 1 : JUnit rouges.** `CabinetRulesTest` : charge = veille + somme ; rayon aux bornes (8,0 dedans, 8,01 dehors) ;
  propriétaire le plus proche, égalité résolue ; NaN et négatif refusés.
- [x] **Step 2 : GameTests rouges** (`hopital_coffret`) : `leCoffretAlimenteLesBlocsDuRayon` (X-Ray Machine d'Hospitals à
  8 blocs : alimentée ; à 9 : non), `sansCourantLaSalleEstCoupee` (réserve vide : `NO_POWER`, `isPowered` faux),
  `lesPanneCoupeToutDUnCoup` (`breakDown` : tous les blocs refusent), `l'ingenieurRepareLeCoffret` (pièce du bon type, comme
  les autres machines), `laConsommationSuitLesBlocsEnMarche` (veille seule, puis veille + charge d'un bloc déclaré),
  `unBlocCasseSortDeLaSalle` (rescan), `deuxCoffretsNeServentPasDeuxFois` (propriétaire unique, C6),
  `leCoffretSeRechargeParUnFil` (câblage réel, connecteur posé contre le bloc, leçon du 2026-11-25).
- [x] **Step 3 :** implémenter ; rescan toutes les 40 ticks (réglage `cabinetScanTicks`) et à la pose ; valeurs de départ
  `cabinetCapacity` 6 000, `cabinetMaxReceive` 200, `cabinetRadius` 8, `cabinetStandby` 2.
- [x] **Step 4 :** visuels : bloc de coffret (boîtier métallique blanc cassé, croix rouge, voyants) et quatre états ;
  voyants du `CabinetRenderer` sur chaque bloc de la salle ; F6 sur le premier client (sous le verrou) ; captures aux deux
  tailles, regardées. Mutations vues rouges : rayon étendu d'un bloc ; coupure sans effet sur `isPowered`. Commit
  « feat(m5): coffret électrique médical ».

**Estimation :** 7 à 10 h.

### Task 2: Les stations d'Hospitals : reconnaissance, aiguillage, état

**Files :**
- Create : `hospital/station/StationKind.java` (enum : `XRAY_MACHINE, XRAY_STAND, LIGHT_BOX, OPERATING_TABLE, ANAESTHETIC,
  CENTRIFUGE, PURIFIER` ; **extensible par M6**), `StationCatalog.java` (données rechargeables
  `data/oneforallsurvival/hospital/stations.json` : bloc → genre, charge, durée), `StationData.java` (inventaire,
  progression, NBT), `StationEvents.java` (clic droit), `HospitalPackets.java` (paquets de la tâche, protocole monté une
  fois), `data/oneforallsurvival/hospital/stations.json`
- Modify : `BenchNetwork.java` (`PROTOCOL` + 1, identifiants suivants libres), relevés du banc et de l'E2E (`TelephoneShots`
  `duo-protocole`, `E2eTelephone`, `E2eTelephoneServeur`), `CabinetBlockEntity` (état des stations, `afterTick`),
  `lang/*.json`
- Test : `StationCatalogTest` ; GameTests `StationsGameTests` (lot `hopital_stations`)

**Interfaces :**
- Produces : `StationCatalog.kindOf(BlockState) : Optional<StationKind>` ; `StationEvents.onRightClickBlock` (priorité
  `HIGH`, côté serveur et client, main principale seulement : annule `use` et usage d'objet, répond `SUCCESS`) ;
  `HospitalAccess.check(ServerPlayer, Level, BlockPos, StationKind) : Access` avec `enum Access { OK, NO_ROLE, NO_POWER,
  NOT_A_STATION, DOWNED }` et le message correspondant envoyé une fois par geste ; `StationData.toTag()/fromTag(CompoundTag)`.

- [x] **Step 1 : rouges.** `StationCatalogTest` (JSON de départ : les 8 blocs et seulement eux ; bloc inconnu ignoré ;
  `required: false` pour un mod absent). GameTests : `unClicSurLaCentrifugeuseNOuvrePasCelleDHospitals` (F1),
  `sansCourantUnMessageEtRien`, `unCitoyenEstRefuseSurUneStationDeMedecin`, `unJoueurATerreNeFaitRien`,
  `lEtatDUneStationSurvitAuRechargement`, `casserUnBlocFaitTomberSonContenu`, `uneExplosionNePerdRien`,
  `unPaquetForgeEstRefuse` (autre bloc, 20 blocs).
- [x] **Step 2 :** implémenter ; refus avec message (clés `hospital.no_power`, `hospital.doctor_only`) ; les stations de
  décor (hors données) ne sont jamais touchées ; le lecteur de badge et les panneaux de salle gardent leur `use`.
- [x] **Step 3 :** protocole monté **une fois** pour le lot (valeur libre suivante au moment de coder, écrite dans
  `lot-m5.md`), essai « client à l'ancien protocole refusé » mis à jour ; mutations vues rouges : clic non annulé ; refus
  sans message. Commit « feat(m5): les blocs d'Hospitals deviennent des stations du coffret ».

**Estimation :** 6 à 8 h.

### Task 3: Allongé (table d'opération, puis lit en M6)

**Files :**
- Create : `hospital/lying/LyingService.java`, `LyingRules.java` (pur), `LyingEffect.java`, `AnesthetisedEffect.java`,
  `hospital/client/LyingClient.java` (pose forcée d'après l'effet), `textures/mob_effect/lying.png`, `anesthetised.png`
- Modify : `HospitalRegistry.java`, `hospital/HospitalConfig.java` (`lyingMaxDistance` 2,5), `lang/*.json`
- Test : `LyingRulesTest` ; GameTests `AllongeGameTests` (lot `hopital_allonge`)

**Interfaces :**
- Produces : `LyingService.lie(ServerPlayer, BlockPos anchor, float yaw, Cause)` avec `enum Cause { TABLE, BED }` ;
  `LyingService.stop(ServerPlayer, Reason)` ; `LyingService.isLying(Player) : boolean`, `anchor(Player) :
  Optional<BlockPos>` ; état persistant `PERSISTED_NBT_TAG` clé `oneforallsurvival_lying`, effet infini caché
  `oneforallsurvival:lying` (vue, réposé au tick, protégé de `MobEffectEvent.Remove` comme `downed`) ;
  `LyingRules.mayLeave(boolean sneaking, boolean anaesthetised, double distance, double maxDistance) : boolean`.

- [x] **Step 1 : rouges.** `LyingRulesTest` (accroupi libère ; anesthésié ne libère pas ; trop loin du point d'ancrage
  libère). GameTests : `onSAllongeSurLaTable`, `accroupiLibere`, `sousAnesthesieOnNeSeLevePas`, `unBlocCasseReveille`,
  `uneDeconnexionRevientAllongeOuLibre` (revient libre si l'ancre a disparu), `lesGestesSontCoupesAllonge` (objet, coup, bloc),
  `leVideEtKillTuent`, `lesPilulesNEnlevantRienAllonge` (`removeAllEffects`).
- [x] **Step 2 :** implémenter sur le modèle de `DownedService` (gestes coupés, effet protégé, état persistant) ; F3 sur le
  premier client (table posée, joueur couché, vu par un second client si possible au banc de la tâche 11).
- [x] **Step 3 :** icônes finales ; captures regardées ; mutations vues rouges : effet retirable ; libération sous
  anesthésie. Commit « feat(m5): s'allonger sur un bloc d'hôpital ».

**Estimation :** 5 à 7 h.

### Task 4: Radiographie (42), côté serveur

**Files :**
- Create : `hospital/xray/XrayRules.java` (pur), `XrayService.java`, `ClicheItem.java`, `ClicheData.java` (NBT :
  patient, nom affiché, date du monde et réelle, liste de marques `Mark(part, kind, hidden)`), `textures/item/cliche.png`,
  `models/item/cliche.json`
- Modify : `HospitalRegistry.java`, `StationEvents` (aiguillage `XRAY_MACHINE`), `HospitalConfig` (`xrayPoseTicks` 60,
  `xrayStandRange` 6, `xrayFrontRange` 1,5, `xrayLoad` 25), `lang/*.json`
- Test : `XrayRulesTest` ; GameTests `RadiographieGameTests` (lot `hopital_radio`)

**Interfaces :**
- Produces : `XrayRules.patientFront(BlockPos stand, Direction facing, Vec3 patient, double range) : boolean` ;
  `XrayRules.marks(PatientWounds) : List<Mark>` (toutes les fractures **cachées comprises**, d'après M4, F9) ;
  `XrayService.start(ServerPlayer doctor, BlockPos machine) : Result` (`enum Result { STARTED, NO_STAND, NO_PATIENT,
  NO_POWER, NO_ROLE }`) ; `ClicheData.of(ItemStack) : Optional<ClicheData>` ; la fin de pose ajoute une ligne au dossier
  médical (M3) et donne le cliché au médecin (jeté à ses pieds si l'inventaire est plein).
- Question **Q2** : sans film vierge (A) ; si Killian répond B, un objet « film vierge » s'ajoute (recette à la paillasse, M3).

- [x] **Step 1 : rouges.** `XrayRulesTest` (devant le support aux bornes, derrière : non) ; GameTests :
  `leMedecinRadiographieUnPatientDevantLeSupport`, `lePatientQuiBougeInterrompt` (aucun cliché, aucun FE de plus),
  `unCitoyenNeRadiographiePas`, `sansCourantRien`, `leClicheMarqueUneFractureCachee` (M4), `leClicheAjouteUneLigneAuDossier`,
  `unPatientDeboutNonConsentantNEstPasRadiographieHorsDuSupport`, `leClicheNePorteAucunIdentifiantLisible`.
- [x] **Step 2 :** implémenter ; la charge de pose est déclarée au coffret pendant la pose seulement ; son, éclair
  (particules) et message « Ne bougez plus ».
- [x] **Step 3 :** infobulle (nom, date, marques par partie, en clair) ; mutations vues rouges : marques cachées omises ;
  pose sans patient. Commit « feat(m5): radiographie et cliché ».

**Estimation :** 5 à 7 h.

### Task 5: Cliché affiché, négatoscope rétroéclairé

**Files :**
- Create : `hospital/xray/ClicheFrameEntity.java` (entité accrochée, `survives` redéfini), `hospital/client/ClicheRenderer.java`
  (image tirée des marques : silhouette, os, marques rouges ; fond rétroéclairé), `ClicheImage.java` (pur : grille de
  pixels depuis `ClicheData`), `textures/entity/cliche_frame.png`
- Modify : `HospitalRegistry.java` (entité), `StationEvents` (aiguillage `LIGHT_BOX` : poser, reprendre), `lang/*.json`
- Test : `ClicheImageTest` ; GameTests `ClicheGameTests` (lot `hopital_cliche`)

**Interfaces :**
- Produces : `ClicheImage.pixels(ClicheData) : int[]` (déterministe, sans identifiant) ; `ClicheFrameEntity#plate() :
  ItemStack` ; l'éclairage dépend de `PoweredRooms.isPowered` (coupé : image sombre, illisible).

- [x] **Step 1 : rouges.** `ClicheImageTest` (mêmes marques, mêmes pixels ; une fracture cachée change l'image) ;
  GameTests : `onPoseUnClicheSurLeNegatoscopeVide`, `onLeReprendreMainVide`, `casserLeBlocRendLeCliche`,
  `sansCourantLeClicheEstSombre`, `unNegatoscopeImprimeNeLeRecoitPas` (C8), `leClicheSurvitAuRechargement` (F4),
  `unCitoyenPeutLeLireMaisPasLePoserOuLePrendre` (lecture libre, geste du médecin ?) : **à trancher en tâche 0** et noté en
  « Choix de l'auteur » (départ : lecture visuelle libre pour tous, pose et reprise au médecin).
- [x] **Step 2 :** implémenter ; image affichée aussi en grand par un clic droit sur le cliché en main (écran lecture seule,
  même image) ; captures du négatoscope allumé, éteint, de loin, regardées aux deux tailles.
- [x] **Step 3 :** mutations vues rouges : image qui ne change pas avec le courant ; entité sans bloc. Commit
  « feat(m5): le cliché s'affiche sur le négatoscope ».

**Estimation :** 6 à 9 h.

### Task 6: Instruments sales ou stériles (47, partie 1)

**Files :**
- Create : `hospital/sterile/Sterility.java` (NBT `oneforallsurvival_dirty`, `isDirty`, `markDirty`, `sterilise`),
  `SterilityEvents.java` (infobulle, empilement), `data/oneforallsurvival/tags/items/surgical_instruments.json`
- Modify : `data/oneforallsurvival/tags/items/medical_care.json` et `medical_items/hospitals.json`
  (`hospitals:surgicalmarker`), `lang/*.json`
- Test : `SterilityTest` ; GameTests `SterilisationGameTests` (lot `hopital_sterile`)

**Interfaces :**
- Produces : `Sterility.isDirty(ItemStack) : boolean` ; `Sterility.markDirty(ItemStack)` ; `Sterility.sterilise(ItemStack)` ;
  `Sterility.infectionFactor(List<ItemStack> usedInstruments) : DirtyLevel` (à brancher sur M4, F9).

- [x] **Step 1 : rouges.** `SterilityTest` ; GameTests : `unInstrumentNeufEstSterile`, `unInstrumentSaleLeDit`
  (infobulle « Sale » / « Stérile »), `salesEtSterilesNeSEmpilentPas`, `leMarqueurChirurgicalEstUnSoinMedical`
  (refusé à un citoyen), `unNBTNeCasseNiLaRecetteNiLeGeste` (F5).
- [x] **Step 2 :** implémenter ; brancher `infectionFactor` sur le risque d'infection de M4 (un instrument sale
  « augmente fortement » le risque, valeur de M4) ; si M4 n'a posé aucune entrée, l'ajouter dans M4 (fichier cité) avec son
  essai.
- [x] **Step 3 :** mutations vues rouges : sale non signalé ; facteur sans effet sur le risque. Commit
  « feat(m5): instruments sales et stériles ».

**Estimation :** 3 à 5 h.

### Task 7: Autoclave (47, partie 2)

**Files :**
- Create : `hospital/sterile/AutoclaveBlock.java`, `AutoclaveBlockEntity.java` (extends `ElectricMachineBlockEntity`, cuve
  d'eau potable, case de bouteille, 8 cases d'instruments, progression), `AutoclaveMenu.java`,
  `hospital/client/AutoclaveScreen.java`, `AutoclaveRules.java` (pur), recette `recipes/autoclave.json` (condition `create`),
  blockstate, modèle (marmite d'inox bricolée, couvercle à vis, manomètre), textures des quatre états, `lang/*.json`
- Modify : `HospitalRegistry.java`, `HospitalConfig.java` (`autoclaveCapacity`, `autoclaveCycleTicks` 400, `autoclaveEnergy` 20,
  `autoclaveWater` 250)
- Test : `AutoclaveRulesTest` ; GameTests `AutoclaveGameTests` (lot `hopital_autoclave`)

**Interfaces :**
- Produces : `AutoclaveRules.canRun(int water, int cost, boolean hasDirty, boolean power) : Refusal` ; le cycle rend tous
  les instruments sales **stériles** (C13) ; capability de fluides comme `DesalinatorBlockEntity` (eau potable seulement ;
  rien ne sort).

- [x] **Step 1 : rouges.** `AutoclaveRulesTest` ; GameTests : `unCycleSterilise`, `sansEauRienNeBouge`, `sansCourantLaProgressionResteEtReprend`,
  `leTuyauDeCreateRemplit` (eau potable seulement ; eau non potable refusée), `uneBouteilleDuDessalinisateurLaRemplit`,
  `casserRendLesInstruments`, `unInstrumentNeufNEstPasTouche`, `l'ingenieurRepareLAutoclave`.
- [x] **Step 2 :** implémenter sur `DesalinatorBlockEntity` ; recette partie à l'établi d'ingénieur ; Q3 : libre à tous.
- [x] **Step 3 :** visuels, captures des quatre états regardées. Mutations vues rouges : stérilise sans eau ; progression
  perdue à la coupure. Commit « feat(m5): autoclave ».

**Estimation :** 6 à 9 h.

### Task 8: Centrifugeuse alimentée, purificateur (46)

**Files :**
- Create : `hospital/station/StationMenu.java` (menu à cases pour une position de station, F8), `hospital/client/StationScreen.java`,
  `hospital/station/CentrifugeProcess.java` (pur : durée, conversions par données), `data/oneforallsurvival/hospital/centrifuge.json`
  (table de conversion de départ relevée à la tâche 0, E2/F7)
- Modify : `StationEvents` (aiguillage `CENTRIFUGE`, `PURIFIER`), `HospitalConfig` (`centrifugeSeconds` 30,
  `refrigeratedFactor` 0,7, `centrifugeLoad` 15, `purifierSeconds` 20, `purifierLoad` 8), `HospitalPackets` (démarrer),
  `lang/*.json`
- Test : `CentrifugeProcessTest` ; GameTests `CentrifugeuseGameTests` (lot `hopital_centrifuge`)

**Interfaces :**
- Produces : `CentrifugeProcess.next(StationData, boolean powered, int tick) : StationData` (avance seulement sous
  courant) ; menu à 4 cases et un bouton « Lancer », barre de progression, résultat dans les cases, rien perdu à la
  fermeture ni à la coupure.

- [x] **Step 1 : rouges.** `CentrifugeProcessTest` ; GameTests : `ilFautLeCoffret`, `leTraitementPrendDuTemps`
  (rien au tick 0, le résultat à la durée), `uneCoupureSuspendEtReprend`, `lesCasesSurvivent` à la fermeture du menu et au
  rechargement, `laRefrigereeVaPlusVite` (C3), `lePurificateurSuitLaMemeRegle` (C4), `unCitoyenEstRefuse` (Q3),
  `casserRendLeContenu`, `deuxMedecinsNeLancentPasDeux` fois.
- [x] **Step 2 :** implémenter ; la charge est déclarée pendant le traitement seulement ; conversions identiques à celles
  d'Hospitals (F7) ; l'écran du mod (blanc, vert d'eau).
- [x] **Step 3 :** captures de l'écran (vide, en cours, fini, sans courant) regardées. Mutations vues rouges :
  traitement instantané ; progression qui avance sans courant. Commit « feat(m5): centrifugeuse et purificateur alimentés ».

**Estimation :** 6 à 9 h.

### Task 9: Opérations (41), côté serveur

**Files :**
- Create : `hospital/surgery/OperationType.java` (donnée : id, mal traité, étapes d'instruments, coût d'erreur),
  `OperationRules.java` (pur), `OperationService.java`, `OperationPackets.java` (`Offer`, `Consent`, `Step`, `State`),
  `AnesthesiaRules.java` (pur), `data/oneforallsurvival/hospital/operations/internal_bleeding.json`, `open_fracture.json`,
  `severe_infection.json` (C10)
- Modify : `StationEvents` (aiguillage `OPERATING_TABLE`, `ANAESTHETIC`), `StethoscopeService` / `Diagnosis` (ligne
  « sous anesthésie »), `HospitalConfig` (`operationWrongCost` 1,0, `operationAbandonSeconds` 30, `anesthesiaRange` 3,
  `operationReach` 6, `anaesthesiaLoad` 10, `anaesthesiaMaxSecondsNoPower` 300), `lang/*.json`
- Test : `OperationRulesTest`, `AnesthesiaRulesTest` ; GameTests `OperationGameTests` (lot `hopital_operation`)

**Interfaces :**
- Consumes : `LyingService.lie`, `Sterility.markDirty`, M3 `MedicalRecords.append` (`medical/record`), M4 (états à guérir : hémorragie interne,
  fracture ouverte, infection grave), `FirstAidBody`, `WoundFloor`, `ConvalescenceRules.durationAfter`.
- Produces : `OperationRules.step(OperationType type, int index, ResourceLocation instrument) : StepResult`
  (`enum StepResult { RIGHT, WRONG, DONE, NOT_AN_INSTRUMENT }`) ; `OperationRules.cost(float partHealth, float floor,
  float wrongCost) : float` (jamais sous le plancher) ; `AnesthesiaRules.mustWake(int ticksWithoutPower, boolean
  doctorGone, boolean doctorRoleLost, ...) : boolean` ; `OperationService.offer(ServerPlayer doctor, ServerPlayer patient,
  OperationType)`, `consent(ServerPlayer patient, boolean accepted)`, `useInstrument(ServerPlayer doctor, ItemStack)`.

- [x] **Step 1 : rouges.** `OperationRulesTest` (séquences des trois opérations ; mauvais instrument ; fin ; coût borné par le
  plancher), `AnesthesiaRulesTest` ; GameTests : `leMedecinOperePasAPas` (hémorragie interne guérie, fiche au dossier),
  `unMauvaisInstrumentBlesseSansTuer` (plancher), `unCitoyenNePeutPasOperer`, `lePatientDoitAccepter` (refus : rien),
  `unPatientATerreEstPlaceDOffice` (sans message), `uneCoupureSuspendEtReprend` (cahier §8 : « une coupure du coffret suspend
  une opération »), `unMedecinQuiPartReveilleLePatient` (garde-fou, au délai), `lesInstrumentsDeviennentSales`,
  `unInstrumentSaleAugmenteLeRisqueDInfection` (cahier §8), `deuxMedecinsSurLaMemeTable` (le second refusé),
  `lOperationDonneLaConvalescence`, `lePatientNeMeurtJamais` (tous les coûts).
- [x] **Step 2 :** implémenter ; l'anesthésie ne dure que pendant l'opération ; `anesthetised` bloque gestes, saut,
  accroupi, comme « À terre » mais **sans** téléphone ; la machine d'anesthésie déclare sa charge pendant l'opération ;
  **Q1** : la prochaine étape est envoyée au médecin seul (A) ; un message de refus clair pour chaque cas.
- [x] **Step 3 :** mutations vues rouges : mauvais instrument qui passe sous le plancher ; coupure ignorée ; patient jamais
  réveillé. Commit « feat(m5): opérations ».

**Estimation :** 8 à 12 h.

### Task 10: Opérations, côté client

**Files :**
- Create : `hospital/client/OperationScreen.java` (fiche : mal traité, étapes cochées, instrument attendu selon Q1),
  `OperationLayout.java` (pur), `ConsentScreen.java` (« Le docteur X propose : … Accepter ? »), `AnesthesiaOverlay.java`
  (écran noir, « Sous anesthésie »), `OperationClient.java`
- Modify : `hospital/client/LyingClient.java`, `lang/*.json`
- Test : `OperationLayoutTest` (français à 320 × 240, aucune ligne coupée par « … »)

- [x] **Step 1 : rouge.** `OperationLayoutTest`.
- [x] **Step 2 :** implémenter dans le style du médecin ; écran noir aux yeux du patient, la fiche chez le médecin ; captures
  (fiche, consentement, anesthésie, étape faite, mauvais instrument) aux deux tailles, **avec le chat plein** (leçon du
  2026-12-09), regardées. Commit « feat(m5): écrans de l'opération ».

**Estimation :** 4 à 6 h.

### Task 11: Essais réels

**Files :**
- Modify : `src/devcontent/.../SoinShots.java` (mode `-PsoinShotsHopital`), `TelephoneShots.java` (mode du banc
  `duo-hopital`), `TelephoneBilan.java` (`attendues`), `RelevesBanc.java`, `E2eClient.java` (étape `hopital()` placée selon la
  leçon du 2026-11-15), `E2eHopital.java`, `E2eHopitalServeur.java`

**Un client** : coffret câblé par un fil depuis une source (comme un joueur), salle meublée avec les vrais blocs d'Hospitals ;
radiographie d'un joueur d'essai, cliché sur le négatoscope (allumé, puis courant coupé) ; table, anesthésie, opération
jusqu'au bout, convalescence ; autoclave rempli par un tuyau ; centrifugeuse ; chaque état capturé et regardé.

**Banc à deux clients `duo-hopital`** (A patient, B médecin) : B radiographie A devant le support ; A reçoit la pose et le
message, B le cliché ; A se couche, accepte, B opère, **courant coupé en plein milieu puis rétabli** (scénario de panne du
cahier §8) ; l'écran noir de A, la fiche de B ; un citoyen (A) tente la centrifugeuse : refus. Chaque attente par
drapeau, jamais par délai.

**E2E sur serveur dédié avec le pack** : un vrai joueur sans droits : refusé partout ; un médecin simulé radiographie,
opère, stérilise ; relance du serveur : coffret, centrifugeuse en cours, cliché sur le négatoscope toujours là.

- [x] **Step 1 :** écrire les modes et l'étape ; compiler les trois jeux de sources.
- [x] **Step 2 :** lancer sous le verrou (client seul, puis `deux-clients.ps1 -Mode duo-hopital`, puis étape seule et
  relance, puis passage complet et relance), heure de fin annoncée et rappel programmé ; lire `guet.log` et la ligne
  « bilan », jamais le seul code.
- [x] **Step 3 :** résultats dans `lot-m5.md` ; rejouer `duo`, `duo-soins` et `duo-aterre` pour la non-régression du
  protocole ; commit.

**Estimation :** 9 à 14 h.

### Task 12: Revue critique du lot (captures, vidéo, auto-critique, corrections)

**Files :**
- Create : `docs/verifications/revue-m5.md` ; images dans `run/…/frames-revue-m5` (hors dépôt)
- Modify : selon les défauts trouvés (un test par défaut)

- [x] **Step 1 :** enregistrer une **vidéo** (ou des séries de captures) du lot en jeu : coffret allumé, éteint, en panne,
  radiographie, négatoscope, opération complète avec coupure, autoclave, centrifugeuse ; deux clients pour les vues du
  patient et du médecin.
- [x] **Step 2 :** regarder chaque image aux deux tailles ; s'auto-critiquer : défauts vus **et** ce qui aurait dû être là
  (sons de chaque geste, messages, retours à l'agresseur ou au patient, états limites sous chat plein et 20 repères,
  lisibilité des voyants de loin, infobulles en français, bruit de la machine).
- [x] **Step 3 :** corriger **sans demander**, un test par défaut, rouge vu avant ; ce qui change une décision de Killian
  ou une règle du cahier est consigné dans `revue-m5.md`, pas appliqué en silence. Commit.

**Estimation :** 4 à 7 h.

### Task 13: Vérification, wiki, liste d'essais (sans export)

**Files :**
- Modify : `docs/verifications/lot-m5.md`, `docs/a-tester-par-killian.md` (section « Médecin (lot M5) »),
  `wiki/data/medecin.json` (coffret, radiographie et cliché, opérations, autoclave, centrifugeuse, **« Blocs d'Hospitals :
  lesquels servent »** avec l'inventaire), `wiki/data/electricite.json` (une machine de plus à entretenir),
  `wiki/data/objets.json` et `recettes.json` (coffret, autoclave, cliché), `wiki/tools/visuels.json`, scènes de l'atelier,
  `docs/superpowers/specs/2026-11-08-metier-medecin-design.md` (§6 : état de M5 ; faits vérifiés), `tasks/todo.md` (section
  « Médecin »), `.superpowers/sdd/2026-12-10-lot-medecin-5/questions.md` (réponses reçues)

- [x] **Step 1 :** JUnit complet avec `--rerun` (ligne `> Task :test` sans `UP-TO-DATE`) ; GameTests complets sans puis avec
  le pack ; banc et E2E de la tâche 11 cités.
- [x] **Step 2 :** wiki selon `docs/wiki-instructions.md` **en entier** : captures neuves, chaque affirmation relue dans le
  code (rayon, charges, durées, qui peut quoi, messages exacts), `check_wiki`, `shoot_wiki`, relecture par un autre agent en
  lecture seule avant de pousser.
- [x] **Step 3 :** `lot-m5.md` : tests (comptes, lots, mutations vues rouges), banc, E2E, captures, choix et réponses de
  Killian, « Non prouvé et limites » (au moins : pack complet sur le mini PC, négatoscope de loin sans mesure sur machine
  faible, valeurs de départ jamais équilibrées en partie, séquences d'instruments des deux opérations inventées, Mac).
  **Pas d'export de jar.** Commit et push.

**Estimation :** 3 à 5 h.

## Estimation totale

| Tâche | Heures d'agent (bas–haut) |
|---|---|
| 0 Preuves préalables | 3–5 |
| 1 Coffret électrique | 7–10 |
| 2 Stations d'Hospitals | 6–8 |
| 3 Allongé | 5–7 |
| 4 Radiographie | 5–7 |
| 5 Cliché et négatoscope | 6–9 |
| 6 Instruments sales ou stériles | 3–5 |
| 7 Autoclave | 6–9 |
| 8 Centrifugeuse et purificateur | 6–9 |
| 9 Opérations (serveur) | 8–12 |
| 10 Opérations (client) | 4–6 |
| 11 Essais réels | 9–14 |
| 12 Revue critique | 4–7 |
| 13 Vérification, wiki | 3–5 |
| **Total** | **75–113 h** |

Sans l'attente du verrou Minecraft ni les tours de revue ; la tâche 11 dépasse sa fourchette dès qu'un essai réel révèle un
défaut de banc (constat des lots T3 à T5, M1, M2).

## Ce qui reste hors de ce lot

- Repos au lit d'hôpital, bonus des moniteurs, perfusion, convalescence deux fois plus rapide, chaîne de pharmacie
  (balance, isolateur, gélules, flacons) : M6, qui réutilise `LyingService`, `StationKind` et `HospitalPackets`.
- Lavabo chirurgical et distributeur de gel : M4 (relire ; repris ici seulement si absents, F9).
- Traces et constat de police sur un patient opéré ou radiographié, banque de sang, maladies : hors cahier.
- Film du métier médecin : fin du lot M6.
