# Lot « tabac, alcool et drogues » (17/12)

Traçabilité ligne à ligne : `lot-substances-tracabilite.md`. Points d'essai : `docs/a-tester-par-killian.md` (SU-1 à SU-15).

## Vérifié

- GameTests de l'espace `substances` et suite complète (voir la passe finale ci-dessous).
- JUnit : suite complète.
- Banc à deux vrais clients `duo-substances` (17/12, troisième essai) : tout passe des deux côtés (39 et 26 pas) :
  nuage vu par l'autre, trouble des paliers 2 à 4, malaise, tangage vu par l'autre, dépistage accepté (procès-verbal)
  et refusé, charbon actif, fumée du labo à 30 blocs, herbe-songe, montée et descente.
- Wiki : 17 captures regardées une à une, relecture par un autre agent, `check_wiki.py` sans erreur,
  `shoot_wiki.py` 22 pages sans défaut.

## Non vérifié

- La pousse des plants sauvages et du champignon dans un monde neuf (seule l'inscription aux biomes est essayée).
- Les catégories JEI « alambic » et « labo » : compilées, jamais regardées en jeu.
- Le son étouffé sous herbe-songe et la dérive de la marche à partir du palier 3 : à sentir en jouant.

## Choix de l'agent à confirmer

- Le champignon des ruines pousse à l'ombre près des mécanismes anciens.
- Biomes et durées de séchage.
- Recettes à la table de fabrication seulement pour ce que tout le monde fabrique.
- L'ivresse est la durée d'un effet ; l'alcool ne rend pas de bouteille vide.
- Le vin de baies donne 1 bouteille et le brassage (bière, cidre, vin, moût) est ouvert à tous.
- Le lait ne lève pas la poussière d'épave ; l'alambic accepte un charbon à la place du feu.
