# Lot P3 du policier : vérifications

## Tâche 0 : preuves préalables (13/12, `javap` sur Forge 47.4.28 mappé et Create 6.0.8)

| # | Verdict | Preuve |
|---|---|---|
| F1 | vrai | `VanillaInventoryCodeHooks.getItemHandler` prend `BlockEntity.getCapability` ; `HopperBlockEntity.suckInItems` retombe sur le `Container` vanilla quand le crochet rend `null` : il faut donc rendre une capability qui ne donne rien, jamais une capability absente |
| F2 | vrai | `ChestBlockEntity.getCapability` rend sa propre capability (double coffre par `createHandler`) ; `BarrelBlockEntity` hérite de `BaseContainerBlockEntity.getCapability` : deux cibles |
| F3 | vrai | dans `FireBlock`, le feu ne remplace un autre bloc que dans `tryCatchFire` |
| F4 | vrai | redstone : `neighborChanged` des trois blocs ; villageois et mobs : `DoorBlock.setOpen` (`InteractWithDoor`, `DoorInteractGoal`) ; les zombies qui enfoncent une porte passent par `LivingDestroyBlockEvent` |
| F5 | vrai, par mixin | `Contraption` appelle `BlockMovementChecks.isMovementAllowed(état, niveau, case)` ; Create n'est pas à la compilation, donc mixin optionnel et non l'API |
| F6 | **faux** | `BlockBreakingKineticBlockEntity.canBreak` ne reçoit pas la case. Point unique retenu : `BlockHelper.destroyBlockAs` (foreuse, scie, contraptions) |
| F7 | vrai | `ServerPlayerGameMode.useItemOn` lit `RightClickBlock.getUseBlock` |
| F8 | vrai | `BlockBehaviour.BlockStateBase.getSignal` existe, lu par `SignalGetter` |

## Relecture indépendante du code (13/12, agent Java en lecture seule, sur `d319218d`)

| Gravité | Constat | Correctif (`5815e1b8`) |
|---|---|---|
| haute | portes coulissantes de Create et porte lourde de l'addon : redstone, villageois, appui retiré et battant voisin passaient la serrure (méthodes redéfinies sans `super`) | mixin `CreateLockDoorMixin` ; GameTest `laPorteCoulissanteDeCreateTientAussi` (avec le pack) |
| haute | maj-clic dans le stock forcé : marchandise partie sans ligne au registre de l'étal | comparaison avant et après dans `quickMoveStack` |
| moyenne | un clic « main gauche » seul ouvrait sous mandat sans casier ni journal | la perquisition s'inscrit pour les deux mains |
| basse | le stock restait ouvert une minute après annulation du mandat ou réparation | la vue se ferme dès que le droit tombe |
| basse | cadenas fantôme chez un client revenu après la reprise de la dernière serrure | le client oublie un morceau déchargé |

Trouvé en complément : le canon à schémas de Create pouvait écraser un bloc fermé à clé (refusé à la pose). Trouvé
en écrivant le wiki : le mandat ouvrait le coffre-fort mais chaque retrait était refusé (`6da44899`).

Laissé : une saisie sous mandat dans un coffre-fort n'écrit pas la somme au casier (la perquisition, elle, y est, et le
serveur journalise chaque retrait sur le compte d'un autre).
