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

## Relecture indépendante du code (13/12, agent Java en lecture seule, avant le premier essai en jeu)

| Gravité | Constat | Correctif (`b432a307`) |
|---|---|---|
| haute | portes coulissantes de Create et porte lourde de l'addon : redstone, villageois, appui retiré et battant voisin passaient la serrure (méthodes redéfinies sans `super`) | mixin `CreateLockDoorMixin` ; GameTest `laPorteCoulissanteDeCreateTientAussi` (avec le pack) |
| haute | maj-clic dans le stock forcé : marchandise partie sans ligne au registre de l'étal | comparaison avant et après dans `quickMoveStack` |
| moyenne | un clic « main gauche » seul ouvrait sous mandat sans casier ni journal | la perquisition s'inscrit pour les deux mains |
| basse | le stock restait ouvert une minute après annulation du mandat ou réparation | la vue se ferme dès que le droit tombe |
| basse | cadenas fantôme chez un client revenu après la reprise de la dernière serrure | le client oublie un morceau déchargé |

Trouvé en complément : le canon à schémas de Create pouvait écraser un bloc fermé à clé (refusé à la pose). Trouvé
en écrivant le wiki : le mandat ouvrait le coffre-fort mais chaque retrait était refusé (`c435ee81`).

Laissé : une saisie sous mandat dans un coffre-fort n'écrit pas la somme au casier (la perquisition, elle, y est, et le
serveur journalise chaque retrait sur le compte d'un autre).

## Passes de fin de lot (13/12)

| Preuve | Résultat | Sur |
|---|---|---|
| JUnit | 2 759 essais, 0 échec, 1 ignoré | `d31eab2f` |
| GameTests sans le pack | 2 127 sur 2 127 | `d31eab2f` |
| GameTests avec le pack | 2 127 sur 2 127 | `2fd30743` |
| Banc à deux vrais clients `duo-serrures` (Robin policier, Maëlle habitante et maire) | TOUT PASSE : 14 + 16 images, toutes regardées | `7590541d` |
| Wiki : `check_wiki.py`, `--versions`, `shoot_wiki.py` | 0 erreur, 255 pages, 0 défaut ; deux relectures par un autre agent (textes, puis images) | `06eac517` |
| E2E police seule avec le pack (`e2e-p3-seule`) | premier passage TOUT PASSE ; la relance n'a échoué que sur une attente d'essai périmée (le casier porte aussi la pose de l'avis), corrigée | `af7b5f62` |
| E2E police seule avec le pack, sur le mini PC (premier passage puis relance) | TOUT PASSE aux deux passages, la relance relit la pose de l'avis au casier | `8811a0b8` plus la correction de l'origine |
| E2E complet avec le pack, sur le mini PC | toutes les étapes jusqu'à la police comprise passent ; échec en phase Blessures (`E2eBlessures`, « choisir hospitals:pill_1 » : recette absente du catalogue, probablement la pharmacie de M6), relance en ricochet : hors périmètre P3, signalé | `8811a0b8` |

## Défauts trouvés en regardant les captures (aucun essai ne les voyait)

| Défaut | Correctif |
|---|---|
| la porte forcée se refermait à la fin de l'alarme (elle entendait son propre signal) | `d31eab2f` ; le GameTest laisse passer de vrais ticks |
| le clic encore enfoncé après la réussite manœuvrait la porte et la refermait | `2fd30743` |
| la bande coupée était presque invisible (les bouts pendants vus par la tranche) | `d31eab2f` |
| l'heure de l'effraction était en UTC, les autres à l'heure du serveur | `d31eab2f` |

## Non prouvé

- Ruban, affiche et cadenas avec les ombres du pack, et lisibilité de loin : à voir par Killian.
- Le bruit du crochetage à 16 blocs et le signal de redstone branché sur une alarme : non écoutés, non montés.
- Trémies, pistons, explosions, feu, wagonnets, contraptions : GameTests seulement, jamais rejoués par deux joueurs.
  Les méthodes d'extraction des autres mods du pack ne sont pas toutes essayées.
- Portes coulissantes de Create et porte lourde de l'addon : un GameTest, jamais à l'écran.
- Trésor forcé : GameTests seulement (le banc à deux clients joue la porte, le coffre-fort et l'étal).
- Pack complet du mini PC, Mac, aucun jar.
