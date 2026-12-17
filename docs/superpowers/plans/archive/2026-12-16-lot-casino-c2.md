# Plan du lot C2 du casino : la roulette sans animation (feature 114)

Cahier : `docs/superpowers/specs/archive/2026-11-11-casino-roulette-design.md` (feature 114, section 7 lot C2, section 8).
Traçabilité : `docs/verifications/lot-casino-c2-tracabilite.md`. Bilan : `docs/verifications/lot-casino-c2.md`.
Protocole réseau **35 vers 36** (paquets 132 action, 133 état). Hors lot : la bille, la roue, l'animation et le vrai modèle
Blender (C3). Le modèle de la table posé ici est un **gabarit** (tapis et bois), que C3 remplace.

## Tâches

1. **Logique pure** (`casino.roulette`) : `RouletteBet` (genres, validation, masque de 37 numéros), `RouletteLayout` (géométrie du
   tapis, partagée client et essais), `RouletteTable` (phases repos, mises, résultat), `RouletteDraw` (générateur sûr). JUnit.
2. **Table du monde** : `RouletteTables` (SavedData : tables par position, gains en attente), bloc principal 3 x 2 avec cinq blocs de
   collision, objet, liaison à la pose (règles de C1), casse réservée à l'équipe avec mises rendues.
3. **Réseau** : paquet d'action (mise, reprise, bornes) et paquet d'état ; le serveur ne croit jamais le client.
4. **Écran du tapis** (`RouletteScreen`) : jetons 1/5/25, cases, bulles, historique, réglage des bornes pour les gérants.
5. **Comptes** : chaque lancer au registre (genre `ROUND`), `recordRound`, alerte de trésorerie à la fin du paiement, `/casino suivi`.
6. **Dette de C1** : le texte de résultat de l'écran des PNJ ne se dessine plus sur les boutons (`CasinoShopScreen`).
7. **Essais** : JUnit, GameTests `RouletteGameTests` (espace `casino`), étape E2E (`E2eCasino` étendue), banc `duo-casino` à deux clients.
8. **Wiki, à-tester, vérification**.

## Décisions (absentes du cahier, choisies ici)

- **État de la table dans une `SavedData`**, pas dans un bloc : les mises survivent à une relance ; la table est notée à la pose avec son casino.
- **Phases** : repos, mises ouvertes (compte à rebours de 30 s, réglable), résultat (6 s, réglable ; C3 l'allongera à la durée de l'animation).
  Le paiement se fait à la **fin** de la phase de résultat. Une table ne repart au repos qu'après le paiement.
- **Mises fermées pendant le résultat** : ni pose ni reprise.
- **Bornes** : minimum et maximum **par case et par joueur**. Le premier jeton posé sur une case libre doit atteindre le minimum ; le total
  de la case ne dépasse jamais le maximum. L'équipe fixe un plancher et un plafond (config `betFloor` 1, `betCeiling` 1000) ; un gérant règle
  dedans (défaut 1 et 100). Toute mise refusée rend les jetons.
- **Mises en plus du tableau du cahier** : trois chevaux avec le 0 (0-1, 0-2, 0-3) et le carré 0-1-2-3 (8 contre 1). Pas de trio 0-1-2 ni de six-ligne.
- **Reprise** : un joueur reprend une case (clic droit) ou tout (« Reprendre mes mises ») avant le lancer ; le remboursement se fait en
  jetons les moins nombreux, donc les valeurs peuvent changer. Sans mise restante, le compte à rebours s'annule.
- **Jetons misés** : ils restent comptés en circulation jusqu'au paiement (prudent pour l'alerte) ; `recordRound` retire la mise puis ajoute
  mise rendue et gains. Un lancer sans gagnant paie 0.
- **Joueur absent** : ses gains sont gardés (`pending`) et donnés à la connexion ; un joueur dont l'inventaire est plein voit les jetons tomber à ses pieds.
- **Tirage** : `SecureRandom` côté serveur, au moment de la fermeture ; la source est remplaçable (`RouletteDraw.useSource`, `tickAt` avec un tirage
  imposé) **pour les essais seulement** : aucun paquet n'y accède.
- **Anti-triche réseau** : un paquet de mise n'est pris que si le joueur a le tapis de **cette** table ouvert, à 8 blocs au plus ; les genres et numéros
  impossibles (cheval de deux numéros éloignés, numéro 37, genre inconnu) et plus de 50 jetons d'un geste sont rejetés.
- **Registre** : une ligne `ROUND` par lancer avec la table, le numéro, le total misé et le total payé ; le montant est le payé en cuivres.
- **Table non fabricable** : l'objet n'est que dans l'onglet créatif ; la donner est un acte de l'équipe (RP).
- **Orientation** : 3 de large, 2 de profondeur, bloc principal devant au milieu ; la face de pose est celle du joueur.
