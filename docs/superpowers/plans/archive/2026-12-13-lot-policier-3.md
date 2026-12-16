# Lot P3 du policier : serrures, crochetage, mandat, scène de crime et avis de recherche, plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or
> superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**But :** le vol devient possible et la loi aussi. Une **serrure** ferme portes, trappes, portillons, coffres et
tonneaux à clé ; un **crochet** la force, comme il force le coffre-fort, l'étal et le trésor ; le maire délivre un
**mandat** qui ouvre les serrures visées ; le policier tend une **bande de scène de crime** qui note qui la franchit et
affiche des **avis de recherche**.

**Architecture :** quatre sous-paquets de `police` (`lock`, `warrant`, `tape`, `wanted`), chacun avec des règles pures
testées en JUnit, des données de monde (`SavedData`) et un service sur le fil du serveur. Une seule question décide de
tout accès à un bloc verrouillé : `Locks.mayOpen(joueur, niveau, case)`. Serrures et bandes sont envoyées aux clients
qui regardent le morceau et dessinées par le client, sans toucher aux états des blocs vanilla.

**Tech Stack :** Forge 47.4.28, Java 17, mixins, JUnit, GameTests (`JoueurDeTest`), banc à deux vrais clients
(`tools/minecraft/deux-clients.ps1`), E2E sur serveur dédié avec le pack.

**Spec :** [le métier de policier](../../specs/archive/2026-11-08-metier-policier-design.md), features **67, 62, 58, 63** ; §4
(actions réservées, journal) ; §7 (« une trémie ne vide pas un coffre verrouillé ; un mandat expiré n'ouvre plus
rien »). [Le cahier de l'économie](../../specs/archive/2026-11-08-economie-design.md) : coffre-fort, étal et trésor « se forcent avec l'outil de crochetage » ;
ce crochetage était laissé à ce lot. Règle de Killian : le mod ne code aucune loi.

## Découpage

Le plan P1 appelait ce lot « P4 » ; les lots suivants ont été recoupés (le plan P2 a pris 54, 60 et 61). Ce lot est le
**P3** du suivi : 67, 62, 58, 63. Restent ensuite 55, 57 (preuves d'agression) et 64 à 66 (alerte, radios).

## Ce qui existe déjà (relu dans le code le 13/12, `0cd96946`)

| Pièce | Où | Usage ici |
|---|---|---|
| Rôle et réserve police | `RoleGate.canDoPoliceWork` / `requirePolice` | bande, avis, usage d'un mandat |
| Journal et casier | `PoliceJournal.record` (deux formes), `CriminalRecords.add/noteAbout/find/nextCaseNumber` | chaque geste réservé |
| Joueur à terre, menotté, étourdi | `PoliceRestraints`, `DownedService` | aucun geste du lot par ou sur eux |
| Coffre-fort | `SafeBlock.mayAccess` (ouverture, paquet, `stillValid`), `SafeAccounts` (argent par propriétaire) | point d'extension du mandat ; vol direct |
| Étal | `MarketStallBlock.mayManage`, `StallStockHandler`, `StallLedger` | vol : caisse et marchandise, sans le menu du marchand |
| Trésor | `TreasuryAccount`, `TreasuryLedger`, bureau `TreasuryBlock` (menu de la mairie) | vol des pièces seulement, jamais le bureau |
| Bureau du maire | `DeskTab`, `DeskAction`, `TownDesk`, `TownDeskViews`, `TownHallScreen`, `DeskLayout`, `TownHall.decided` | onglet « Mandats », registre public |
| Protection de bloc | `police/cell/CellProtection` | modèle (casse, explosion) |
| Établi par métier | tags `bench/police`, `table_only` | recettes |
| Réseau | `BenchNetwork`, `PROTOCOL = "30"`, dernier identifiant 73 | monte à 31 (ou au suivant si un autre lot passe avant) |

## Global Constraints

- Aucun geste de police par ou sur un joueur à terre ; un menotté ou un étourdi ne crochète, ne pose, ne retire rien.
- Aucune interdiction de RP : n'importe qui peut verrouiller un bloc libre, crocheter, arracher une affiche.
- Un joueur masqué n'est jamais nommé à un autre joueur (bande : « Inconnu masqué » ; registres du vol : sans nom).
- Aucune valeur d'argent perdue ni créée : ce que le voleur ne peut pas porter reste en place.
- Les durées (mandat) se comptent sur le temps du monde (cahier §3).
- Tout paquet client est vérifié côté serveur (distance, droit, bornes, longueurs).
- Données plafonnées : bandes, affaires, mandats, lignes de franchissement.
- Protocole et identifiants de paquets relus à chaque rebase.
- Pas de jar exporté ; rien sur le mini PC ; commits par chemins ; `fr_fr` et `en_us` à parité.

## Review Focus

1. **Contournement d'une serrure** : trémie, wagonnet à trémie, tuyau (capability), piston, explosion, feu, redstone,
   villageois, support de porte retiré, coffre posé à côté pour faire un double coffre, contraption de Create, foreuse.
   Essais `SerrureGameTests.*` un par voie.
2. **Menu resté ouvert** après pose d'une serrure ou expiration d'un mandat : `stillValid` et fermeture.
3. **Argent** au cambriolage : duplication ou perte (inventaire plein, deux voleurs, propriétaire qui retire en même
   temps). `CambriolageGameTests.rienNeSePerd`.
4. **Le voleur d'un étal** ne peut ni modifier une offre, ni casser l'étal, ni déposer.
5. **Le voleur du trésor** n'ouvre jamais le bureau du maire.
6. **Paquets forgés** : affiche, coupe de bande, action du bureau.
7. **Mandat expiré ou révoqué** dont le joueur porte encore le papier.
8. **Persistance** : redémarrage serveur (serrures, forçage, bande, affaire, mandat).

## Questions pour Killian (la recommandation s'applique sans réponse)

Elles sont tenues avec la réponse appliquée dans `.superpowers/sdd/2026-12-13-lot-policier-3/questions.md` et reprises
dans `docs/a-tester-par-killian.md`.

1. Qui pose une serrure sur un bloc libre ? *N'importe qui (le mod ne sait pas à qui est un coffre).*
2. Qui copie une clé ? *Quiconque en tient une (la table de craft ne sait pas qui est le propriétaire).*
3. La « session » d'un mandat ? *60 minutes du temps du monde, réglable (comme la consolidation du médecin).*
4. Que prend-on d'un coffre-fort forcé ? *Tout ce que le voleur peut porter ; l'argent est celui du compte du
   propriétaire.*
5. Le mandat ouvre-t-il coffres-forts et étals ? *Oui (« fouille les conteneurs ») ; jamais le trésor.*
6. Qui peut arracher une affiche ? *N'importe qui.*

## Choix de l'auteur (contestables)

- Serrures en données du monde (`case -> serrure`), pas en propriété de bloc : les blocs vanilla et des mods restent tels.
- La clé naît à la première pose ; la serrure reprise garde son numéro, donc ses clés.
- Retrait : s'accroupir et cliquer avec la clé.
- Une serrure **forcée** ne ferme plus rien ; la remplacer (clic avec une serrure neuve) donne une nouvelle clé.
- Coffre-fort, étal, trésor : pas d'état « cassé » ; une **marque de forçage** reste jusqu'à ce qu'on y passe une serrure.
- Trésor forcé : aucune ligne au registre au moment du vol ; le bureau montre le manque, inscrit à la réparation.
- Signal de redstone : une impulsion d'une seconde émise par le bloc forcé.
- Bande : ligne entre deux cases à 16 blocs au plus, franchissement calculé côté serveur.

## Faits à prouver avant de s'appuyer dessus (tâche 0)

| # | Fait | Tâches | S'il est faux |
|---|---|---|---|
| F1 | La trémie et le wagonnet à trémie prennent par la capability `ITEM_HANDLER` du coffre et du tonneau | 2 | filtrer dans le mixin des trémies |
| F2 | Envelopper `getCapability` de `ChestBlockEntity` et `BaseContainerBlockEntity` couvre aussi le double coffre | 2 | envelopper au niveau du `ChestBlock` |
| F3 | `FireBlock.tryCatchFire` est la seule voie par laquelle le feu détruit un bloc | 2 | autre cible |
| F4 | `neighborChanged` et `setOpen` de porte, trappe, portillon couvrent redstone et villageois | 2 | ajouter la cible manquante |
| F5 | Create refuse de déplacer un bloc par `BlockMovementChecks.registerMovementAllowedCheck` (API 6.0.8) | 2 | mixin sur l'assemblage |
| F6 | La foreuse de Create passe par `BlockBreakingKineticBlockEntity.canBreak` (faux : cible retenue `BlockHelper.destroyBlockAs`) | 2 | autre cible |
| F7 | `PlayerInteractEvent.RightClickBlock` avec `useBlock = DENY` empêche l'ouverture sans empêcher de poser accroupi | 1 | mixin sur `use` |
| F8 | `getSignal` d'un `BlockState` peut être surchargé par mixin pour émettre l'impulsion | 4 | bloc de redstone invisible écarté : pas de signal, à dire |

### Task 0: Preuves préalables

**Files:** Create: `docs/verifications/lot-p3.md` (section « Tâche 0 »).

- [ ] Lire F1 à F8 dans le bytecode (`javap`) de Forge 47.4.28 et Create 6.0.8 ; écrire le verdict et la ligne qui le
  prouve ; ajuster le plan si un fait est faux.
- [ ] Commit `docs(p3): preuves préalables du lot`.

**Estimation :** 30 min.

### Task 1: Serrure et clé

**Files:**
- Create: `police/lock/{LockRules,LockStore,Locks,LockItem,KeyItem,KeyCopyRecipe,LockProtection}.java`
- Modify: `police/PoliceRegistry.java`, `police/PoliceAction.java`, `OneForAllSurvival.java`, `fr_fr.json`, `en_us.json`
- Create: modèles et textures `lock`, `key` ; recettes ; `data/.../tags/items/bench/police.json`
- Test: `test/.../police/lock/LockRulesTest.java`, `devcontent/.../dev/SerrureGameTests.java`

**Interfaces — Produces:** `Locks.lockable(BlockState)`, `Locks.parts(Level, BlockPos) : List<BlockPos>` (les deux
moitiés d'une porte ou d'un double coffre), `Locks.lockAt(ServerLevel, BlockPos) : Optional<Lock>` où
`record Lock(UUID id, UUID owner, String ownerName, boolean forced)`, `Locks.isShut(ServerLevel, BlockPos)`,
`Locks.hasKey(Player, UUID id)`, `Locks.mayOpen(ServerPlayer, ServerLevel, BlockPos)`.

- [ ] Essais rouges : pose (clé rendue, serrure consommée), ouverture refusée sans clé, permise avec, les deux moitiés,
  casse refusée sans clé, casse avec clé rend la serrure, retrait accroupi, copie de clé (l'original reste), coffre posé
  à côté d'un coffre verrouillé reste simple.
- [ ] Implémenter ; mutations vues rouges (ignorer la clé ; ne verrouiller qu'une moitié).
- [ ] Commit `feat(police): serrure et clé (lot P3, tâche 1)`.

**Estimation :** 1 h 30.

### Task 2: Tout ce qui contournerait la serrure

**Files:**
- Create: `mixin/{LockedCapabilityMixin,LockedDoorMixin,LockedFireMixin}.java`, `compat/.../LockedCreate*`
- Modify: `police/lock/LockProtection.java`, `oneforallsurvival.mixins.json`
- Test: `SerrureGameTests` (un essai par voie du point 1 du « Review Focus »)

- [ ] Essais rouges par voie : trémie, piston, explosion, feu, redstone, villageois, support retiré.
- [ ] Implémenter ; chaque essai rouge sans sa garde (mutation).
- [ ] Commit `feat(police): une serrure tient contre trémies, pistons, explosions, feu et redstone (lot P3, tâche 2)`.

**Estimation :** 1 h 30.

### Task 3: Voir la serrure

**Files:** Create: `police/lock/{LockSyncPacket}.java`, `police/lock/client/{ClientLocks,LockRenderer}.java`, textures du
cadenas fermé et forcé ; Modify: `BenchNetwork` (protocole 31).

- [ ] Envoi au chargement d'un morceau (`ChunkWatchEvent.Watch`) et à chaque changement ; effacement à la sortie.
- [ ] Cadenas dessiné sur la face du battant (suit porte ouverte, trappe, portillon) et sur la face avant du coffre ;
  variante forcée visiblement différente.
- [ ] Essais : codec du paquet (JUnit), envoi reçu (GameTest).
- [ ] Commit `feat(police): la serrure se voit, forcée ou non (lot P3, tâche 3)`.

**Estimation :** 1 h.

### Task 4: Le crochet

**Files:** Create: `police/lock/{LockpickRules,LockpickItem,LockpickService,ForcedSignal}.java`,
`mixin/ForcedSignalMixin.java` ; Modify: `PoliceConfig`.

- [ ] Maintenir : coffre, tonneau, porte, trappe, portillon 6 s ; étal 10 s ; trésor 6 s ; coffre-fort 15 s ; bruit
  à volume 1 (16 blocs) ; réussite 50 % ; à l'échec le crochet casse une fois sur deux. Tout est réglable.
- [ ] Lâcher, s'éloigner ou regarder ailleurs annule ; à terre, menotté, étourdi : refus.
- [ ] Réussite : serrure marquée forcée, bloc ouvert, impulsion de redstone, ligne au journal.
- [ ] Essais rouges puis mutations (cible changée en cours ; hasard forcé).
- [ ] Commit `feat(police): crochetage des serrures (lot P3, tâche 4)`.

**Estimation :** 1 h.

### Task 5: Cambrioler le coffre-fort, l'étal et le trésor

**Files:** Create: `police/lock/{BurglaryService,BurglaryStockMenu,BreakInStore}.java`, écran du stock ;
Modify: `StallLedger` (genre `BREAK_IN`, sans nom), écrans du registre, `TownDeskViews`/`TownHallScreen` (manque).

- [ ] Coffre-fort : pièces passées au voleur tant qu'elles tiennent ; inscription « Effraction » lisible du
  propriétaire.
- [ ] Étal : caisse passée au voleur, puis vue du stock en retrait seul ; ligne `BREAK_IN` anonyme.
- [ ] Trésor : pièces passées, manque retenu, rien au registre public ; le bureau montre le manque ; la serrure passée
  par qui peut ouvrir le trésor l'inscrit et efface la marque.
- [ ] Essais : rien ne se perd ni ne se crée ; le voleur ne modifie pas l'étal ; il n'ouvre pas le bureau.
- [ ] Commit `feat(police): cambriolage du coffre-fort, de l'étal et du trésor (lot P3, tâche 5)`.

**Estimation :** 1 h 15.

### Task 6: Le mandat

**Files:** Create: `police/warrant/{WarrantRules,WarrantStore,WarrantService,WarrantItem}.java` ;
Modify: `DeskTab` (`MANDATES` en dernier), `DeskAction`, `TownDesk`, `TownDeskViews`, `TownDeskView`,
`TownHallScreen`, `DeskLayout`, `RecordSubject` (`WARRANT`), `RecordText`, `PoliceCommands`, `Locks.mayOpen`,
`SafeBlock.mayAccess`.

- [ ] Onglet « Mandats » : visé (pseudo) ou zone (x y z, rayon de 1 à 32), motif obligatoire ; liste des mandats en
  cours ; révoquer ; réimprimer. `/police warrant` pour l'équipe.
- [ ] Policier (pas à terre) portant un mandat valide : ouvre les serrures visées, le coffre-fort et le stock de l'étal ;
  casier et journal du visé à la première exécution ; le visé est prévenu à sa prochaine connexion.
- [ ] Essais : expiré, révoqué, hors zone, autre joueur, civil porteur du papier : rien ne s'ouvre ; menu fermé à
  l'expiration.
- [ ] Commit `feat(maire): mandats de perquisition (lot P3, tâche 6)`.

**Estimation :** 1 h 30.

### Task 7: La bande de scène de crime

**Files:** Create: `police/tape/{TapeRules,TapeStore,TapeService,TapeItem,TapeSyncPacket,TapeCutPacket}.java`,
`police/tape/client/TapeRenderer.java`.

- [ ] Deux clics d'un policier posent la bande (16 blocs au plus) ; on la traverse ; chaque franchissement est noté avec
  l'heure (saut compris, téléportation exclue, pas de rafale) ; masqué : « Inconnu masqué ».
- [ ] Le policier lit la liste en cliquant avec la bande en main, et la retire accroupi sans trace ; un autre la coupe
  (clic d'attaque) : elle reste, coupée, avec son nom dans la liste.
- [ ] Essais : géométrie (JUnit), franchissement, coupe, retrait, paquet forgé.
- [ ] Commit `feat(police): bande de scène de crime (lot P3, tâche 7)`.

**Estimation :** 1 h.

### Task 8: L'avis de recherche

**Files:** Create: `police/wanted/{WantedRules,WantedStore,WantedPosterBlock,WantedPosterBlockEntity,WantedPackets}.java`,
`police/wanted/client/{WantedScreen,WantedRenderer}.java`, modèles et textures.

- [ ] Le policier pose une affiche, y écrit nom, motif, description, récompense (nouvelle affaire, numéro
  « AAAA-NNNN ») ou la rattache à une affaire ouverte ; tout le monde la lit ; clore l'affaire passe toutes ses
  affiches à « AFFAIRE CLOSE » ; casier de la personne recherchée.
- [ ] Essais : deux affiches liées, clôture, civil refusé à l'écriture, paquet trop long ou hors de portée.
- [ ] Commit `feat(police): avis de recherche (lot P3, tâche 8)`.

**Estimation :** 1 h.

### Task 9: À deux vrais clients et en E2E

**Files:** Modify: `devcontent/.../TelephoneShots`, `TelephoneBilan` (mode `serrures`), `E2ePolice*`.

- [ ] Banc à deux clients : Robin (policier) et Dev2 (civil puis maire) : pose, refus, clé passée, crochetage, mandat,
  bande franchie et lue, affiche lue et close. Captures **regardées**, bilan des messages.
- [ ] E2E avec le pack : serrures, trémie, mandat, redémarrage et relance.
- [ ] Commit.

**Estimation :** 2 h.

### Task 10: Fin de lot

- [ ] Wiki (`docs/wiki-instructions.md`), relecture indépendante du wiki et du code, revue critique par captures.
- [ ] JUnit, GameTests avec et sans pack, E2E complet avec pack.
- [ ] `docs/a-tester-par-killian.md`, `docs/verifications/lot-p3.md`, `tasks/todo.md`.

**Estimation :** 2 h 30.

## Estimation totale

Environ 15 h de travail (estimation, non mesurée), plus les attentes du verrou de lancement.

## Dépendances

P1 (journal, casier, rôle) et le bureau du maire (lot M) : livrés. Aucune dépendance au médecin au-delà de l'état « à
terre », livré.

## Ce qui reste hors de ce lot

55, 57, 64, 65, 66 ; le sifflet ; le taser et la cellule (livrés par P2).
