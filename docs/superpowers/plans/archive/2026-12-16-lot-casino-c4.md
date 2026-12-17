# Plan du lot C4 du casino : le blackjack (feature 118)

Cahier : `docs/superpowers/specs/archive/2026-11-11-casino-roulette-design.md` (feature 118, section 7 lot C4, section 8).
Traçabilité : `docs/verifications/lot-casino-c4-tracabilite.md`. Bilan : `docs/verifications/lot-casino-c4.md`.
Protocole réseau **36 vers 37** (paquets 134 action, 135 état). Hors lot : les autres jeux (C5 dés, C6 machine à sous), la triche et
son contrôle (C8), l'envoi sur Discord (C7), le vrai modèle Blender de la table. Le modèle de la table posé ici est un
**gabarit** (plateau de feutre vert, bois, rebord).

## Tâches

1. **Logique pure** (`casino.blackjack`) : `BlackjackRules` (cartes, valeur d'une main, blackjack, paire, gain d'une main),
   `BlackjackShoe` (sabot de 6 jeux, mélange sûr injectable, remélange aux trois quarts), `BlackjackTable` (phases repos, mises,
   distribution, tours, banque, résultat ; sauvegarde en NBT), `ChipMath.exact` (payer une valeur exacte avec les jetons tenus). JUnit.
2. **Table du monde** : `BlackjackTables` (SavedData : tables par position, gains en attente via `CasinoPayouts`), bloc principal
   2 x 1 avec un bloc de collision, objet, liaison à la pose (règles de C1), casse réservée à l'équipe avec mises rendues.
3. **Réseau** : paquet d'action (miser, reprendre, bornes, tirer, rester, doubler, partager) et paquet d'état public (cartes
   retournées seulement, avec leur âge pour l'animation) ; le serveur ne croit jamais le client.
4. **Écran** (`BlackjackScreen`) : place des joueurs, cartes, boutons des quatre gestes, jetons 1/5/25, réglage des bornes
   pour les gérants. **Cartes sur la table** : rendu dans le monde (planche de cartes dessinée à la main), glissement depuis le
   sabot à la distribution, retournement de la carte cachée de la banque.
5. **Comptes** : chaque main au registre (genre `ROUND`), `recordRound`, alerte de trésorerie à la fin du paiement.
6. **Essais** : JUnit, GameTests `BlackjackGameTests` (espace `casino`), étape E2E (`E2eCasino` étendue), banc `duo-casino` à deux clients.
7. **Wiki, à-tester, vérification**.

## Décisions (absentes du cahier, choisies ici : « décision de l'agent »)

- **Règles fixées par le cahier, rien de plus** : tirer, rester, doubler, partager ; blackjack 3 contre 2 ; égalité rendue ;
  **pas d'assurance** (le message d'origine du lot parlait d'assurance, le cahier dit « Pas d'assurance » : le cahier fait foi) ;
  jusqu'à 5 joueurs ; sabot de 6 jeux remélangé aux trois quarts ; compte à rebours de mise 20 s, tour de 15 s, restée automatique.
- **La banque tire jusqu'à 17 et reste, y compris sur un 17 souple** (« tire jusqu'à 17, puis reste »).
- **Un blackjack** = deux cartes d'entrée (as + carte à 10) ; **pas après un partage** (21 en deux cartes après partage = 21 ordinaire).
  Gain d'un blackjack : mise + mise x 3/2 (division entière : en cas de mise impaire, la demi-unité reste au casino).
- **Banque et blackjack de la banque** : si la carte visible de la banque est un as ou une carte à 10, elle regarde sa carte
  cachée avant les tours. Blackjack de la banque : la manche s'arrête, les joueurs avec blackjack sont rendus, les autres perdent leur
  mise (rien n'a été doublé). Sinon la manche continue et ceux qui ont un blackjack sont payés d'entrée.
- **Paire** : deux cartes **du même rang** (roi et roi, pas roi et dame). Un seul partage par joueur (deux mains au plus, pas de
  repartage). Après un partage d'as, chaque main ne reçoit qu'une carte. Doubler après un partage est permis.
- **Doubler** : seulement sur les deux premières cartes d'une main ; une carte de plus, puis la main reste. La mise de la main double
  (et l'écart ne tient plus compte du maximum de la table : le maximum borne la mise de départ).
- **Partager et doubler se paient tout de suite** en jetons de la valeur exacte de la mise de départ, pris dans l'inventaire ;
  si les jetons tenus ne permettent pas la valeur exacte (pas de monnaie rendue), le geste est refusé (« Pas assez de jetons »).
- **Une mise par joueur et par manche** : le total posé en jetons, entre le minimum et le maximum de la table (réglés par le gérant dans les
  bornes de l'équipe, comme à la roulette). Le premier jeton posé doit atteindre le minimum. Une place est prise à la première mise ; la 6e
  est refusée (« Table pleine »). Les places sont libérées à la fin de la manche.
- **Phases** : repos, mises (compte à rebours depuis la première mise), distribution (0,3 s par carte), tours, banque (une carte
  par seconde, retournement compris), résultat (5 s, réglable) puis paiement ; la table ne repart au repos qu'après le paiement.
  La banque ne tire pas si toutes les mains sont perdues ou sont des blackjacks.
- **Paiement** : en jetons au plus petit nombre, gardé si le joueur est mort ou absent (livré à la connexion et à la réapparition),
  comme à la roulette ; mécanique commune sortie dans `CasinoPayouts` (C5 et C6 la réutilisent ; la roulette n'est pas touchée).
- **Table cassée** : pendant le résultat, le gain est payé puis la table retirée ; pendant une autre phase, toutes les mises
  (doublées et partagées comprises) sont rendues. `register` n'écrase pas une table qui existe sans rendre ses mises.
- **Comptes** : les jetons misés comptent en circulation jusqu'au paiement ; `recordRound` retire les mises et ajoute les gains.
  Rien dans `MoneyTransfer`. L'alerte de trésorerie est évaluée après chaque paiement.
- **Sabot** : tiré à `SecureRandom`, côté serveur, au mélange ; le sabot ne part jamais vers un client ; il survit à un redémarrage
  du serveur (sauvegardé avec la table). Chaque carte passe par `BlackjackTable.drawCard` (un seul endroit : le lot de la triche, C8, s'y branche).
  La carte cachée de la banque n'est envoyée aux clients qu'au retournement.
- **Anonymat** : aucune identité à la table, seulement « Place 1 » à « Place 5 » et « Vous » (la cagoule et les surnoms du serveur restent respectés).
- **Animation** : l'état envoyé porte l'âge de chaque carte (en tics) ; le client place la carte selon son âge et la fait glisser
  du sabot vers sa place en 8 tics, donc un joueur qui arrive en cours de manche reprend au bon moment ; la carte cachée se retourne
  quand la banque la révèle. Les cartes sont envoyées à tous les joueurs à 32 blocs ou moins, pas seulement à ceux qui ont l'écran ouvert.
- **Table non fabricable** : l'objet n'est que dans l'onglet créatif ; la donner est un acte de l'équipe (RP).
- **Orientation** : 2 de large, 1 de profondeur, bloc principal à gauche vu du joueur ; la face de pose est celle du joueur.
- **Modèle 3D** : gabarit (plateau vert, bois, rebord, quatre pieds), les vrais modèles Blender viennent d'un lot ultérieur.
