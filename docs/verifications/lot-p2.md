# Lot Policier P2 : vérification

Plan : [établi, taser, contraventions et cellule](../superpowers/plans/2026-12-10-lot-policier-2.md).

## Tâche 0 : faits préalables (10/12/2026, base `78636b9`)

| # | Verdict | En une phrase |
|---|---|---|
| F1 | VRAI, avec la liste des endroits | un `BenchKind` de plus suit seul au menu, aux paquets, à JEI, aux files et aux stocks |
| F2 | VRAI, avec un écart pour la tâche 4 | un seul débit par facture publique ; mais `settleByHand` refuse les factures publiques |
| F3 | VRAI (sonde) | une répartition `firstaid:standard` `{"chest": ["body"]}` ne blesse que le torse |
| F4 | VRAI (sonde), avec un écart pour la tâche 5 | la porte de fer ne s'ouvre pas à la main ; la redstone passe aussi par la pose |
| F5 | VRAI (sonde), avec un écart pour la tâche 6 | perle et chorus s'annulent ; une TNT sans auteur existe |
| F6 | VRAI | la garde `RightClickItem` des contraintes coupe tout objet tenu, taser compris |

### F1 : ce qu'un métier d'établi de plus demande

Lu et cherché (`grep BenchKind`). Suivent seuls, par `BenchKind.values()` ou par identifiant : bloc, objet, entité de
bloc et menu (`BenchRegistry.bench`), écrans (`BenchClientEvents`), catalogue et routage (`BenchCatalog`,
`BenchRouting`), paquets (`QueuePacket`, `RecipeListPacket`, `writeEnum`), files et stocks (`WorkshopSavedData`,
identifiant en texte), JEI (`BenchJeiPlugin`), « toujours sur la table » (`ALWAYS_ON_TABLE`), clés de refus
(`OrderResult.refusalKey`, suffixe), titre du stock (`BenchStockMenu`, `BenchStockScreen`, suffixe).

À écrire à la main, un par un : `BenchKind` ; `BenchConfig.modsByKind` et son réglage ; `BenchRegistry.properties`
(`switch`) et l'onglet créatif (l'objet de chaque métier y est nommé) ; `JobBenchBlock` (boîtes) ; `BenchStyle.of`
(`switch`) ; le tag `bench/<métier>` ; recette, butin, blockstate, modèles, textures, `mineable/axe` ; les textes
(`block.*`, `.tooltip`, `refused.*.<métier>`, `stock.title.<métier>`, `stock.back.tooltip.<métier>`) ; la ligne de
journal du catalogue. Hors tâche 1 : `WikiExports` n'exporte que les recettes de l'ingénieur (à revoir à la tâche 10).
Un métier de plus n'oblige pas à monter le protocole : un client sans le bloc est déjà refusé par la synchronisation
des registres de Forge (comportement de Forge, non rejoué ici) ; le lot montera le protocole à la tâche 7.

### F2 : un amende ne se paie qu'une fois

- `DirectDebit.present` (minuit) et `DirectDebit.payNow` (objet facture, par `InvoiceService.pay`) exigent le statut
  `DUE`, appellent `registry.markPaid` **avant** `DebitPayee.receive`, et `markPaid` refuse tout autre statut. Tout se
  passe sur le fil du serveur. `receive` n'est appelé que par `DirectDebit.deliver` ; s'il lève une exception, les pièces
  sont rendues et la facture redevient due (`reopen`).
- `InvoiceRegistry.cancel` passe la facture à `CANCELLED` : `present` répond `NOT_DUE`, `payNow` `ALREADY_SETTLED`.
- **Écart pour la tâche 4** : `InvoiceRegistry.settleByHand` refuse une facture publique, par construction.
  « Marquer payée à la main » (`FineService.settleByHand`, `/police fine paid`) ne peut donc pas l'appeler : il faut
  annuler la facture (`cancel`) et écrire « payée à la main » au casier et au journal, ou ajouter au registre une
  méthode réservée au créancier public. Dans les deux cas, plus de prélèvement ensuite.

### F3 à F5 : la sonde

GameTest jetable `SondeP2GameTests` (jamais commité), avec les mods du pack, journal `[sonde-p2]` du 10/12 à 17:44.

- **F3** : trois coups de 1,0 d'un type de dégât d'essai réparti `{"chest": ["body"]}` : torse 6, 5, 4, 3 ; les sept
  autres membres intacts. Témoin avec `police_baton` (`head` vers `head`) : seule la tête descend. Le type du taser
  doit avoir son propre `message_id` (leçon de P1).
- **F4** : porte de fer vanilla, `BlockState.use` à la main nue rend `PASS`, porte fermée ; un bloc de redstone voisin
  l'ouvre. Lu dans le code (javap) : `DoorBlock.getStateForPlacement` lit **aussi** `hasNeighborSignal`. **Écart pour la
  tâche 5** : la porte de cellule doit surcharger `neighborChanged` **et** `getStateForPlacement`, sinon elle se pose
  ouverte à côté d'un bloc alimenté.
- **F5** : un écouteur qui annule `EntityTeleportEvent.ChorusFruit` et `.EnderPearl` laisse le joueur en place (la perle
  est consommée). `ExplosionEvent.Detonate` : une `PrimedTnt` allumée par un joueur donne ce joueur par
  `getIndirectSourceEntity`, une `PrimedTnt` sans auteur donne `null`. **Écart pour la tâche 6** : une TNT allumée à la
  redstone n'a pas d'auteur ; un détenu peut s'en servir au levier. La protection des murs doit aussi couvrir une
  explosion sans auteur qui éclate dans la cellule.

### F6 : étourdi et menotté ne tirent pas

`PoliceRestraints.onRightClickItem` annule `PlayerInteractEvent.RightClickItem` pour tout objet non vide dès que
`RestraintRules.may(niveau, USE_ITEM)` est faux (étourdi ou menotté) ; `Item.use` n'est alors pas appelé. Le clic sur un
bloc ou une entité ne contourne pas : `onRightClickBlock` et `onEntityInteract` refusent aussi. Déjà essayé avec des
boules de neige : `EtourdiGameTests` (l'étourdi) et `MenottesGameTests` (le menotté), verts à la passe complète de P1
(1804 sur 1804). Le taser n'a donc rien à contrôler de ce côté, à condition de tirer depuis `Item.use`.
