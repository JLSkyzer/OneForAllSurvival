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
