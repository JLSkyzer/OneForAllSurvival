# Lot chicha (features 124 à 128 et 139) : ce qui est prouvé

17/12/2026, sur le mini PC, sans le pack.

## Essais

- **JUnit** `dev.oneforallsurvival.smoking.*` (13:16, vert) : seuils communs ; charge (ordre tabac puis charbon, 30, 60 et
  100 bouffées, valeurs hors bornes) ; les trois modèles (faces de 3 ou 4 sommets, emprise, hauteur, un indice de teinte par
  matière, fichiers cités par les états de bloc).
- **GameTests** `chicha` (13:11, 8 sur 8) : 30 bouffées puis plus de fumée ; nuage reçu par un voisin ; un aspiration trop
  courte ne compte pas ; un fumeur par tuyau (1, 2, 4) et charge partagée ; retour du tuyau (plus de 4 blocs, changement de
  case, jet, coffre ouvert, mort, déconnexion, bloc cassé) sans rien dans l'inventaire ni au sol ; ni coffre ni copie ;
  nausée à 8 bouffées, plafond de 30 s, aucun dégât, lait ; chicha cassée puis reposée avec contenu et couleur ; contenu
  rendu seulement avant la première bouffée ; recettes à la table ordinaire ; la grande refuse une case occupée au-dessus.
- **Banc à deux vrais clients** `duo-chicha` (Robin et Maelle, serveur dédié) : « TOUT PASSE » des deux côtés à 13:15, puis à
  13:22 avec les corrections (45 et 25 pas). Les GameTests et le banc datent d'avant le rebase sur le lot substances S1b.

## Vu sur les images du banc et corrigé

Le premier passage (13:15, vert) montrait trois défauts que les essais ne voyaient pas : le cuivre prenait la couleur du
verre (`forge:obj` teinte avec l'indice 0 une matière qui n'en dit aucun) ; le tuyau tenu en main couvrait un quart de
l'écran ; le second joueur cachait une chicha sur la photo de nuit.

## Non prouvé

- Quatre **vrais** joueurs sur la grande : le banc en a deux, les quatre prises sont prouvées par essai serveur.
- Le bouillonnement à l'oreille.
- Rien avec le pack ; aucun jar exporté ; protocole réseau inchangé (43 au moment du lot : aucun paquet ajouté).
