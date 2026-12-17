# Lot casino « tables à plusieurs » : bilan (17/12)

Demande : plusieurs joueurs misent, la roulette part seule toutes les 60 à 80 s s'il y a une mise, tables en plus haute
résolution, mises visibles sur la table, pour tous les jeux du casino.

## Ce qui a changé

- Roulette et blackjack : délai tiré au hasard entre `countdownMinSeconds` (60) et `countdownMaxSeconds` (80), réglables
  dans `[roulette]` et `[blackjack]` de la config du casino. L'ancienne clé `countdownSeconds` n'est plus lue.
- Duel de dés (défi à deux) et machine à sous (solo, immédiate) : pas de minuterie.
- Mises visibles dans le monde, à la couleur du joueur : tapis de la roulette, places du blackjack (doublement et partage
  compris), centre de la table de dés. Temps restant au-dessus de la roulette et du blackjack.
- Protocole 43, paquet 148 (`RouletteBoardPacket`, sans identité de joueur).
- Textures : tapis de la roulette en 32 texels par pixel de bloc (`textures/gui/roulette_mat.png`, dessiné par le
  renderer), tables de blackjack et de dés 16 → 512, machine à sous 16 → 256 avec le tableau des gains. L'atlas des blocs
  reste à 8192 x 8192 (mesuré au journal ; 16384 x 8192 avec la première version en 2048 + 1024, abandonnée).
- Écran de la roulette : la suite des derniers numéros ne recouvre plus la phrase d'attente.

## Essais (mini PC, 17/12)

| Essai | Résultat | Heure | Code joué |
|---|---|---|---|
| JUnit `dev.oneforallsurvival.casino.*` | 244 essais, 0 échec | vers 07:25 | final |
| GameTests casino | 110 sur 110 | 07:27 | final |
| Bout en bout casino, avec le pack | 67 réussites puis 7 à la relance, 0 échec | 06:37 et 06:39 | avant le tapis hors atlas |
| Banc `duo-casino`, deux vrais clients | TOUT PASSE (124 et 117 pas) | 06:55 | avant le tapis hors atlas |
| Atelier wiki du casino | 57 images, sans erreur | 07:18 | final |

Le banc prouve : le second joueur arrive après la première mise et voit les jetons déjà posés ; les deux misent sur le
même tour ; chacun voit les mises de l'autre ; les jetons disparaissent après le paiement ; la mise de l'autre se voit
au blackjack et les deux mises sur la table de dés.

## Non prouvé

- Le doublement et le partage au blackjack ne sont pas vus en image avec leurs deux piles (code relu, pas capturé).
- Plus de quatre joueurs sur une même case (les piles se superposent).
- Aucune mesure d'images par seconde avec beaucoup de tables.
- Le serveur réel : un joueur non opérateur ne peut pas cliquer sur une table dans la zone de protection du point
  d'apparition (`spawn-protection` de Minecraft). Si Killian teste à deux près du spawn, c'est à vérifier.

## À confirmer par Killian

- Tapis de la roulette agrandi en profondeur (cases plus hautes).
- Huit couleurs de jetons ; au-delà de quatre joueurs sur une case, les piles se superposent.
- Pas de minuterie aux dés ni à la machine à sous.
