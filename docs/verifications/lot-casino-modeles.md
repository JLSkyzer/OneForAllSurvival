# Lot casino « modèles 3D » : bilan (17/12)

Demande : de vrais modèles faits dans Blender pour la table de blackjack, la table de dés et la machine à sous, au niveau de
la table de roulette (lot C3).

## Ce qui a changé

- Trois modèles OBJ (chargeur `forge:obj`), créations originales, produits par `tools/casino/tables_blender.py` et
  `machine_blender.py` (aides communes : `modele.py`). Sorties dans `models/block/casino/`.
- Faces : blackjack 689, dés 627, machine à sous 924. Aucune face de plus de quatre sommets : le chargeur OBJ de Forge
  n'en lit que quatre (un premier essai avait perdu le feutre ; un essai JUnit le vérifie maintenant).
- Emprise, boîtes de collision, règles, paiements, paquets : inchangés (protocole 43).
- Matières prises sur la planche de la roulette (deux ajoutées : laque, nuit). Feutres en 512 x 256, tableau des gains en
  176 x 96. Atlas des blocs : 8192 x 8192, lu au journal du client du banc.
- Renderers : cartes du blackjack 3,0 x 4,2 (au lieu de 3,4 x 4,8), places et sabot replacés, pot et départ des dés
  replacés, un dé incliné ne traverse plus le feutre.

## Essais (mini PC, 17/12)

| Essai | Résultat | Heure | Code joué |
|---|---|---|---|
| JUnit `dev.oneforallsurvival.casino.*` | 247 essais, 0 échec | 09:46 | final |
| GameTests casino | 110 sur 110 | 08:39 | avant les retouches des modèles |
| Bout en bout casino, avec le pack | 67 réussites puis 7 à la relance, 0 échec | 09:06 et 09:08 | final |
| Banc `duo-casino`, deux vrais clients | TOUT PASSE (124 et 117 pas) | 09:16 | final |
| Atelier wiki du casino (images regardées) | sans échec | 08:52, 08:56, 09:23 | final pour blackjack, dés et machine |

Vu en image : les quatre orientations des trois jeux, les jetons, cartes et dés posés sur les nouvelles formes, les
rouleaux et la cagnotte, les mises vues par le second client.

## Non prouvé

- Doublement, partage et cinq joueurs au blackjack : non vus en image sur la nouvelle table.
- Les dés en plein vol depuis les quatre côtés : vus posés, pas image par image.
- Aucune mesure d'images par seconde avec plusieurs jeux à l'écran.
- L'objet en main et dans l'inventaire : non regardé en jeu.

## À confirmer par Killian

- Cartes un peu plus petites qu'avant ; places du blackjack espacées autrement.
- Levier de la machine à droite du joueur.
- Décor ajouté : sabot et râtelier à jetons (blackjack), picots et gobelet (dés), jetons dans le bac (machine).
- Bourrelet plus bas devant que derrière, pour lire la table debout.
- Titre « BLACKJACK » en partie couvert par les cartes de la première place, comme sur une vraie table.
