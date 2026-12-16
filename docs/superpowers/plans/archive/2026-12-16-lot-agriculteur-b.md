# Lot B de l'agriculteur : élevage (28) et fumoir à bois (30), plan

> Exécuté tâche par tâche par un seul agent. Règles : `M:\srv\projet\OFAS-regles-lots.md` (traçabilité, pyramide d'essais
> sans essai complet, copie `OneForAllSurvival-wt-agri-b`, poussée à chaque tâche).

**But :** l'élevage demande un soin régulier mais jamais punitif ; on conserve sans courant.
**Cahier :** [métier d'agriculteur](../../specs/archive/2026-11-08-metier-agriculteur-design.md), §4 (actions réservées), §5 **28** et
**30**, §7 (vérification), « ce qui serait un échec ». Modèle : le [lot A](2026-12-13-lot-agriculteur-a.md).
**Traçabilité :** [lot-agriculteur-b-tracabilite.md](../../../verifications/lot-agriculteur-b-tracabilite.md).

## Ce qui existe et se réutilise (lu dans le code, `e693c720`)

| Pièce | Où | Ce que le lot en fait |
|---|---|---|
| Registre du métier | `farm/FarmRegistry`, `farm/FarmConfig` (`oneforallsurvival-farm.toml`) | on y ajoute mangeoire, abreuvoir et leurs réglages |
| Réservation du rôle | `RoleGate.requireFarmer`, `message.oneforallsurvival.farmer_only` | lecture de l'état exact d'un animal |
| Machine à recette de données | `food/DryingRecipe`, `FoodRegistry` (type, serializer), `DryerBlockEntity`, `FoodOutput`, `FoodStamp`, `FacedSlots` | `SmokingRecipe` et fumoir sur le même modèle, sans courant |
| Péremption | tags `slow_perishable`, `non_perishable`, `FoodStamp` | fumé : lente ; fumé-salé : jamais |
| Sel | tag `forge:salt` | ingrédient du fumé-salé |
| Établi d'agriculteur | `BenchKind.FARMER`, tag `bench/farmer` | les recettes de la mangeoire, de l'abreuvoir et du fumoir y passent |
| Banc et E2E | `E2eAgri*`, `TelephoneShots.composerDuoAgri`, `TelephoneBilan.attendues` | étape et banc propres au lot B |

## Décisions de l'agent (questions tranchées, option recommandée)

- **D1. La faim se compte en ticks vécus par l'animal** (compteur écrit dans ses données persistantes, avancé par
  l'événement de tick de l'animal toutes les 20 ticks). Un animal en zone déchargée ne reçoit aucun tick : sa faim se fige
  sans code de plus, et rien ne dépend de l'horloge du monde.
- **D2. Seuils (réglables)** : rassasié tant que le dernier repas date de moins de 1 h vécue (72 000 ticks) ; normal
  jusqu'à 3 h (216 000) ; affamé au-delà. Un animal jamais vu part **normal** (rien n'est puni au premier jour).
- **D3. Eau et espace** plafonnent à normal, ne font jamais descendre : eau = source, chaudron rempli ou abreuvoir non
  vide dans 8 blocs (± 3 en hauteur) ; espace = au plus 12 animaux d'élevage dans 8 blocs. Recalculés toutes les 10 s.
- **D4. Mangeoire** : 27 cases, mange un animal à la fois toutes les 5 s, dans 8 blocs, dès que l'animal quitte « rassasié »
  (donc un enclos nourri reste rassasié) ; un repas = un objet que l'animal accepte à la main (`isFood`) ; trémie, entonnoir
  de Create (capacité d'objets, toutes faces). Elle se remplit à la main (clic droit avec la pile), ouverte à tous.
- **D5. Abreuvoir** : 8 seaux (8 000 mB d'eau), rempli au seau (clic droit) ou par tuyau (capacité de fluide, eau seule) ;
  boit 20 mB par animal à portée toutes les 5 min. Ouvert à tous.
- **D6. Effets** : affamé : plus de reproduction (événement `BabyEntitySpawnEvent` annulé), plus de ponte (le compteur
  d'œuf est maintenu), plus de repousse de laine (une brebis tondue le reste), plus de traite au seau ; rassasié :
  ponte 50 % plus fréquente, laine qui repousse (1 chance sur 40 par seconde), 25 % de viande en plus à l'abattage.
- **D7. Signes** pour tous : particules vertes quand un animal mange ; un petit nuage de fumée de temps en temps sur un
  animal affamé. **Lecture exacte** : accroupi, main vide, clic droit sur l'animal : agriculteur seulement.
- **D8. Fumoir à bois** : 4 emplacements (chacun sa progression), une case de bois (tag `minecraft:logs`, `planks`, liste
  réglable : 8 minutes de fumée par bûche, 2 par planche), une case de sel, 4 sorties ; 5 minutes par aliment, config ;
  fumée de feu de camp visible de loin ; ouvert à tous. Objets : viande fumée, poisson fumé, viande fumée salée, poisson
  fumé salé (nourrissants plus que les séchés : 6 et 5 contre 4 et 3).
- **D9. Pas de nouveau `BenchKind` ni de protocole** : aucun paquet nouveau, les menus passent par `IForgeMenuType`.

## Tâches

0. **Plan et traçabilité** (ce document, le tableau).
1. **Règles pures de l'élevage** : `farm/care/AnimalCareRules` + JUnit.
2. **Service d'élevage** : tag d'animaux d'élevage, données persistantes, événements (tick, repas à la main, repro,
   traite, abattage), signes, lecture exacte, réglages. GameTests `ElevageGameTests`.
3. **Mangeoire et abreuvoir** : blocs, entités de bloc, capacités (objets, fluide), recettes à l'établi, butin, langues.
4. **Fumoir à bois** : `SmokingRecipe`, bloc, entité, menu, écran, recettes JSON, quatre objets, tags de péremption.
   GameTests `FumoirGameTests`.
5. **Visuels** : textures et modèles (mangeoire, abreuvoir, fumoir en deux états, quatre aliments), écran du fumoir.
6. **Étape E2E « éleveur »** (propre au lot, seule) et **banc à deux clients `duo-elevage`** (citoyen et agriculteur).
7. **Wiki** (`docs/wiki-instructions.md`), `docs/a-tester-par-killian.md`, `docs/verifications/lot-agriculteur-b.md`,
   `tasks/todo.md`, leçons, ménage, retrait de la copie.

## Points de relecture

1. Un animal qui meurt, disparaît ou perd son enfant de faim (échec du cahier) : aucune mort codée.
2. Un citoyen empêché de nourrir ses poules ou de remplir une mangeoire : tout est ouvert à tous sauf la lecture exacte.
3. Une corvée : 1 repas par animal et par heure vécue, une mangeoire pleine tient des sessions.
4. Fumoir ouvert à tous ; fumé de longue conservation ; sans courant.
