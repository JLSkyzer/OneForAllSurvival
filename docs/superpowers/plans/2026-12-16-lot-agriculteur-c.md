# Lot C de l'agriculteur : fermentation et affinage (feature 29), plan

> **Pour l'exécutant :** exécuté tâche par tâche par un seul agent (skill `superpowers:executing-plans`), poussé à chaque
> tâche sur `main`. Règles du lot : `M:\srv\projet\OFAS-regles-lots.md` (tableau de traçabilité, pyramide d'essais sans
> essai complet, ménage).

**But :** le savoir-faire de l'agriculteur produit des biens d'échange qui durent : vin, vinaigre, choucroute, légumes en
saumure, fromage affiné.

**Architecture :** une seule famille de postes « cave » (`farm/cellar`) : le tonneau de fermentation et la presse à fromage
sont le même bloc-entité paramétré par un poste (`CellarStation`), qui lit un type de recette JSON dédié
(`oneforallsurvival:fermenting`). Toutes les durées sont des **dates du monde** (début, fin) relues à l'ouverture et à
chaque seconde de jeu : elles avancent zones déchargées comprises et s'arrêtent serveur éteint, sans aucune boucle de
travail. La meule est un bloc posé qui cumule son âge de la même façon (double dans un endroit sombre).

**Tech stack :** Forge 1.20.1, Farmer's Delight 1.3.4 (optionnel pour les recettes qui le citent), JEI, JUnit 5, GameTests.

**Cahier :** [métier d'agriculteur](../specs/2026-11-08-metier-agriculteur-design.md) §3, §4 (actions réservées, établi),
§5 **29**, §7, §8 ; traçabilité : `docs/verifications/lot-agriculteur-c-tracabilite.md`. Modèle : lot A
(`docs/verifications/lot-agriculteur-a.md`).

## Contraintes globales

- Textes en français avec accents (`fr_fr`), `en_us` de repli. Jamais « SolarTown ».
- Le serveur fait foi : distance de 8 blocs, bloc présent, rôle revérifié à chaque bouton.
- **Réservé à l'Agriculteur** : lancer une fermentation, lancer un pressage (« mise en affinage »). **Ouvert à tous** :
  mettre les ingrédients, interrompre, retirer un produit fini, découper et manger la meule, poser une meule.
- Recettes, durées, seuils portés par des données (JSON, tags, config `oneforallsurvival-farm.toml`).
- Un vin oublié devient du vinaigre : rien n'est jamais détruit. Aucun produit ne disparaît hors ligne du propriétaire.
- Tonneau et presse : fabriqués à l'établi d'agriculteur (tag `bench/farmer`), matériaux vanilla.
- Produits : tags du lot 3 (`slow_perishable`, `non_perishable`, `perishable`), aucun système de péremption parallèle.
- Pas de montée de protocole (menus et boutons vanilla `clickMenuButton`), pas de film, pas de jar.
- Tests : JUnit ciblés, GameTests filtrés, **étape E2E du lot seule** + banc à deux clients ; jamais de passe complète.

## Revue critique : entrées que le cahier tait

1. Fermer un tonneau avec un contenu qui ne correspond à aucune recette, ou une pile trop petite : refus clair, rien ne bouge.
2. Fermer alors que la sortie n'est pas vidée : refus (sinon des produits se mélangeraient ou se perdraient).
3. Ingrédient avarié : refusé (comme au séchoir) pour qu'une denrée gâtée ne se « lave » pas.
4. Casser un tonneau qui travaille : les ingrédients du lot tombent au sol, ceux de la sortie aussi (aucun stock perdu).
5. Un joueur qui n'a plus la place : l'interruption lâche le surplus au pied du tonneau.
6. Deux joueurs à l'écran en même temps (fermer pendant qu'un autre pose) : les boutons se revérifient côté serveur.
7. Meule coupée en partie puis cassée : les portions restantes tombent ; jamais une meule entière rendue (duplication).

## Tâches

### Tâche 0 : faits à prouver avant de s'appuyer dessus

Lecture du jar de Farmer's Delight 1.3.4 et GameTests ; résultats dans `docs/verifications/lot-agriculteur-c.md`.
F1 cidre, chou, bouteille de lait existent et leurs restes (bouteille de verre) ; F2 tag `forge:tools/knives` = couteaux de
Farmer's Delight ; F3 les conditions `forge:mod_loaded` d'une recette d'un type de recette du mod sont honorées ;
F4 `forge:vegetables`, `forge:milk` ; F5 `getCraftingRemainingItem` du seau d'eau, du seau de lait, de la bouteille d'eau potable.

### Tâche 1 : le cœur pur et le type de recette

**Fichiers :** `farm/cellar/CellarRules.java` (pur), `farm/cellar/FermentingRecipe.java`, `farm/cellar/CellarStation.java`,
`FarmConfig` (réglages), test `CellarRulesTest`, `FermentingRecipeTest`.
**Interfaces produites :**
`CellarRules.stage(long agedTicks, long agedAt, long oldAt) -> CheeseStage` ; `CellarRules.agingStep(long delta, boolean dark,
int factor) -> long` ; `CellarRules.isDark(int blockLight, int skyLight, int max) -> boolean` ;
`CellarRules.forgotten(long now, long finishedAt, long forgetAfter) -> boolean` ;
`CellarRules.plan(List<Slot> slots, FermentingRecipe) -> Optional<Assignment>` (chaque case non vide couverte par un
ingrédient distinct, pile ≥ nombre exigé) ; `FermentingRecipe.matches/ingredients/result/forgottenResult/ticks/station`.
**Essais :** étage jeune/affinée/vieille aux bornes, double dans le sombre, ni négatif ni débordement, vin oublié exactement
au seuil, case en trop refusée, pile trop petite refusée, JSON valide/invalide.

### Tâche 2 : le poste « cave » (tonneau et presse), côté serveur

**Fichiers :** `CellarBlock`, `CellarBlockEntity`, `CellarMenu`, `FarmRegistry` (blocs, objets, menus, type et sérialiseur de
recette), tags, recettes de fabrication, `RoleGate` (rien de neuf), langues.
**Comportement :** états dérivés (vide / en cours / prêt) ; bouton 0 = lancer (agriculteur), bouton 1 = interrompre ;
`settle(now)` appelé à chaque seconde de jeu, à l'ouverture et à l'extraction ; fin : sorties posées (résultat + restes
de contenants), vin oublié converti ; capacités d'objets (dessus et côtés : entrées quand vide ; dessous : sorties) ;
contenu jeté à la casse ; clic simple sur un tonneau qui travaille ouvre l'écran en lecture avec le bouton « Soulever le
couvercle » (l'interruption est un geste voulu, pas un effet de bord d'un clic).
**GameTests (`CaveGameTests`, un lot à eux) :** fermentation complète (temps avancé), citoyen refusé (rien ne démarre),
interruption rend les ingrédients, vin oublié devient vinaigre, durée qui avance hors chargement (bloc déchargé puis
rechargé), sortie non vidée refuse, casse rend tout, trémie dessus/dessous.

### Tâche 3 : la meule et ses portions

**Fichiers :** `CheeseWheelBlock`, `CheeseWheelBlockEntity`, `CheeseWheelItem`, objets `young/aged/old_cheese`, `curd`,
tags, langues. **Comportement :** âge cumulé par `settle` (double si lumière ≤ 7, bloc et ciel bruts), trois étages à
l'état du bloc, découpe au couteau (`forge:tools/knives`) en 4 portions de l'étage courant, dernière portion retire le
bloc, casse : meule entière rendue avec son âge si intacte, sinon les portions restantes.
**GameTests :** étages, sombre ×2 (et lumineux ×1), découpe par un citoyen, pas de duplication à la casse, âge qui
traverse un déchargement.

### Tâche 4 : les recettes de départ

Cinq recettes de cahier (vin, vinaigre, choucroute, saumure, caillé : seau et bouteille) + pressage + vin oublié, avec les
objets `berry_wine`, `vinegar`, `sauerkraut`, `brined_vegetables`, `curd`, leurs tags de péremption, leur entrée au grenier.
**GameTests :** chaque recette de bout en bout (avec le pack pour celles de Farmer's Delight), péremption du produit.

### Tâche 5 : visuels, écrans, JEI

Textures (`tools/gen_textures_c1.py`), modèles (tonneau ouvert / en cours / prêt ; presse ; meule 3 étages × 4 portions),
`CellarScreen` (habillage agriculteur), catégorie JEI « Fermentation et affinage ». Captures aux deux tailles, regardées.

### Tâche 6 : wiki, a-tester, vérifications

Chapitre agriculteur du wiki (section « Cave : fermentation et affinage »), recettes à l'export du wiki, `docs/a-tester-par-killian.md`,
`docs/verifications/lot-agriculteur-c.md`, `tasks/todo.md`, leçons.

### Tâche 7 : essais réels

Étape E2E « cave » seule puis sa relance (`E2E_CAVE_SEUL`) ; banc à deux vrais clients `duo-cave` (citoyen refusé, agriculteur
lance, le citoyen retire et mange, interruption, meule posée et coupée). Jamais d'E2E ni de GameTests complets.

### Tâche 8 : ménage

Journaux et mondes de test supprimés, copie `-wt-agri-c` retirée une fois le dernier commit sur `origin/main`.
