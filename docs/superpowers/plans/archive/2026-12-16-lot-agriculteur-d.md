# Lot D de l'agriculteur : la serre bricolée (feature 31), plan

> Exécuté tâche par tâche par un seul agent (pas de sous-agent), avec une relecture critique à la fin.

**But :** le courant de l'ingénieur nourrit aussi la ferme : un contrôleur de serre, machine électrique du socle commun, surveille
un volume clos de verre, double la croissance des cultures qui s'y trouvent tant qu'il est alimenté, garde la terre humide avec
de l'eau potable de tuyau, et ne fait rien (sans rien détruire) quand il est ouvert, sans courant ou en panne.

**Cahier :** [métier d'agriculteur](../../specs/archive/2026-11-08-metier-agriculteur-design.md), §5 **31**, §3 (intégration), §4 (tableau des
actions : « planter sous une serre » ouvert à tous), §2 (« ce qui serait un échec »), §7 (vérification).
**Traçabilité :** [lot-agriculteur-d-tracabilite.md](../../../verifications/lot-agriculteur-d-tracabilite.md) (une case vide = lot non terminé).
**Règles d'exécution :** `M:\srv\projet\OFAS-regles-lots.md` (pyramide d'essais, pas d'E2E complet, push à chaque tâche).

## Socle vérifié dans `main` (e693c720, 16/12)

| Pièce | Où | Usage |
|---|---|---|
| Socle machine : FE, quatre états, usure, pannes, réparation | `machine/ElectricMachineBlock(Entity)` | le contrôleur en hérite ; l'ingénieur le répare comme les autres |
| Eau potable (fluide) | `food/FoodRegistry.POTABLE_WATER`, `DesalinatorBlockEntity` (capacité de fluides sur toutes les faces) | réservoir du contrôleur, rempli par tuyau |
| Volume clos | `volume/EnclosedVolume` (fermeture par les six faces) | on garde l'idée ; `GreenhouseScan` est son pendant pour la serre (position de l'ouverture) |
| Établi d'ingénieur | `bench/BenchKind.ENGINEER` = métier par défaut | la recette de table du contrôleur y va sans rien ajouter |
| Écran de machine | `food/client/IncubatorScreen`, `BenchTheme` | modèle de l'écran |
| Énergie de l'ingénieur | `machine/MachineConfig`, `MachineEnergyStorage` | consommation `greenhouseEnergy` |

## Décisions de l'agent (à relire)

1. **Pas de paquet réseau ni de montée de protocole** (menu Forge seul). Le protocole reste celui de `main` ; les lots B et C s'occupent du leur.
2. **Murs** : un bloc plein opaque, une vitre du tag `greenhouse_glass` ou une porte, trappe ou portillon fermé. **Toit** : vitre du tag seulement
   (la lumière entre ; pas de ferme éclairée sous une dalle). Le sol est ce qu'on veut. Les meubles non opaques (coffre, clôture, dalle) restent dedans.
3. **Ouverture** : première case, en parcourant depuis le contrôleur, qui est un « goulot » (au plus deux faces opposées libres), à défaut la première
   exposée au ciel, à défaut la dernière atteinte. L'écran dit « près de » : à un bloc près, pas plus.
4. **Croissance en plus** : à chaque tick de travail, un crédit de `(multiplicateur - 1) x vitesse des ticks aléatoires / 4096` par culture ; chaque unité
   entière est un vrai tick aléatoire du bloc (lumière et humidité de la culture respectées), plafonné par tick. Le rendement d'usure le réduit.
5. **Eau** : toutes les `moisturePeriod` ticks de travail, une terre sans eau voisine et moins humide que 7 est remise à 7, au prix de 1 mB par point, tant
   que le réservoir (4 000 mB) en a. Réservoir vide : rien ne change, la terre sèche comme en vanille.
6. `greenhouse_only` : écouteur de `CropGrowEvent.Pre`, refuse la croissance hors d'une serre complète et alimentée ; la liste est vide au départ,
   un bloc de développement (`dev_serre_only`, `required: false`) la rend testable.
7. Ouvert à tous : aucun `RoleGate` sur le contrôleur (cahier §4).

## Tâches

### Tâche 0 : preuves préalables
`docs/verifications/lot-agriculteur-d.md` : socle présent (fait ci-dessus), `ContainerData` limité à 16 bits (positions relatives), `canSeeSky` et vitres,
tick aléatoire d'un bloc de culture appelé depuis une entité de bloc, `CropGrowEvent.Pre` appelé aussi pour nos ticks.

### Tâche 1 : règles pures (JUnit)
`farm/greenhouse/GreenhouseScan` (parcours, état, ouverture, toit, taille), `GreenhouseGrowth` (crédit, plafond), `GreenhouseWater` (coût d'humidité).
Tests : `GreenhouseScanTest` (cube fermé, trou de mur, trou de toit, toit de pierre, trop grand, trop haut, pas de place, meuble inclus, porte), `GreenhouseGrowthTest`, `GreenhouseWaterTest`.

### Tâche 2 : bloc, entité, configuration, données
`GreenhouseConfig` (`oneforallsurvival-greenhouse.toml`), `GreenhouseRegistry`, `GreenhouseControllerBlock/BlockEntity` (scan en cache, croissance, eau, sauvegarde),
tags `greenhouse_glass`, `greenhouse_only`, recette de table (ingénieur), butin, pioche, textes `fr_fr`/`en_us`, onglet créatif. Pousse.

### Tâche 3 : réservé à la serre et index
`GreenhouseIndex` (volumes actifs par monde), `GreenhouseEvents` (`CropGrowEvent.Pre`), bloc de développement.

### Tâche 4 : menu, écran, visuels
`GreenhouseControllerMenu`, `GreenhouseScreen` (état, énergie, eau, serre complète ou « ouverture près de x y z » en coordonnées du monde, cultures),
textures et modèle 3D à quatre états (`tools/gen_textures_d1.py`), captures aux deux tailles, regardées.

### Tâche 5 : GameTests (8 au plus, un lot à soi pour la règle de ticks aléatoires)
`SerreGameTests` : serre complète ; ouverture lue au menu ; croissance doublée (compteur et âges, aléa imposé) ; ouverte, sans courant, en panne = normal ;
coupure sans perte ; plafond par tick et cache ; eau par tuyau ; ouvert à tous et `greenhouse_only`.

### Tâche 6 : E2E propre au lot et banc à deux clients
`E2eSerre` + `E2eSerreServeur` (variable `E2E_SERRE_SEULE`, étape seule, jamais l'E2E complet) ; mode `duo-serre` de `TelephoneShots` (a citoyen, b ingénieur) ;
ligne dans `TelephoneBilan.attendues`.

### Tâche 7 : wiki, à tester, vérification
Article « Serre » du chapitre agriculteur (captures de l'atelier), `docs/a-tester-par-killian.md`, `docs/verifications/lot-agriculteur-d.md`, `tasks/todo.md`, leçons.

### Tâche 8 : passes finales
JUnit ciblés, GameTests filtrés (sans puis avec le pack), étape E2E seule puis relance, banc, relecture critique, ménage, retrait de la copie.

## Points de relecture
1. Une culture détruite ou une terre transformée par la serre sans courant (échec du cahier).
2. Un citoyen qui ne peut pas planter ou ouvrir.
3. Le plafond par tick et le cache : aucune boucle sur tout le volume à chaque tick.
4. Une ouverture annoncée au mauvais endroit.
5. L'eau : seul le fluide potable entre, rien ne sort.
