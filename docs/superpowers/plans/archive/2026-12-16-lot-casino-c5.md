# Plan du lot C5 du casino : le duel de dés (feature 119)

Cahier : `docs/superpowers/specs/archive/2026-11-11-casino-roulette-design.md` (feature 119, section 7 lot C5, section 8).
Traçabilité : `docs/verifications/lot-casino-c5-tracabilite.md`. Bilan : `docs/verifications/lot-casino-c5.md`.
Protocole réseau **39 vers 40 après la fusion avec C6 (37 vers 38 écrit au départ)** (paquets 140 action, 141 état ; C4 a pris 134 et 135, C6 138 et 139). Le modèle de la
table est un **gabarit** (tapis rouge et bois, même gabarit que le blackjack) ; les dés sont de vrais cubes dessinés par le code à partir d'une
planche de six faces générée (`tools/casino/des.py`). Pas de Blender.

## Tâches

1. **Logique pure** (`casino.dice`) : `DiceRules` (total, commission arrondie au jeton inférieur, comparaison), `DiceDraw` (tirage d'un dé,
   générateur sûr, source remplaçable pour les essais : le point d'accroche unique du lot de triche C8), `DiceTable` (machine à états
   repos, offre, lancers, égalité, résultat, avec abandon, délais, remboursement, sauvegarde). JUnit.
2. **Table du monde** : `DiceTables` (SavedData : tables par position, gains en attente), bloc principal 2 x 1 avec un bloc de collision,
   objet, liaison à la pose (règles de C1), casse réservée à l'équipe avec mises rendues.
3. **Réseau** : paquet d'action (mise, reprise, bornes, commission, lancer) et paquet d'état ; le serveur ne croit jamais le client.
4. **Écran et rendu** : `DiceScreen` (deux places, jetons 1/5/25, « Lancer les dés », réglages du gérant), `DiceWorldRenderer` (cubes qui
   roulent sur la table à partir de l'âge du lancer, donc un joueur qui arrive en cours reprend au bon moment).
5. **Comptes** : chaque duel payé au registre (genre `ROUND`), `recordRound(misé, payé)`, alerte de trésorerie à la fin du paiement.
6. **Essais** : JUnit, GameTests `DiceGameTests` (espace `casino`), étape E2E `E2eCasino` étendue, banc `duo-casino` à deux clients.
7. **Wiki, à-tester, vérification**.

## Décisions (absentes du cahier, choisies ici : « décision de l'agent »)

- **Déroulé** : le premier joueur pose des jetons (le défi, borné par le minimum et le maximum de la table) ; une offre s'ouvre pour 120 s
  (réglable). Le second pose la **même** mise, exactement, en un ou plusieurs gestes : plus que le défi est refusé, et dès que la somme égale le défi
  le duel est lancé. Tant que le second n'a rien posé le défi se complète et se reprend ; ensuite il est verrouillé. Une offre expirée, ou dont un joueur
  est parti, est rendue.
- **Lancer** : chacun appuie sur « Lancer les dés » ; le serveur tire alors **deux** dés (`SecureRandom`). Le client ne donne jamais de valeur.
  Délai de **60 s** (réglable) pour que chacun lance. Les dés lancés sont visibles de tous dès le lancer (le second joueur ne les connaît pas avant de lancer :
  son tirage n'existe qu'à son lancer).
- **Égalité** : affichée 3 s, puis les deux dés de chacun sont retirés et tout le monde relance (nouveau délai de 60 s, nombre d'égalités affiché).
- **Abandon** : celui qui n'a pas lancé à la fin du délai, ou qui se déconnecte avant d'avoir lancé, perd ; l'autre est payé avec la commission
  habituelle. Si personne n'a lancé à la fin du délai, ou si les deux sont partis, les deux mises sont rendues (rien n'est joué, aucune commission).
- **Commission** : par défaut **5 %** du pot, réglable par un gérant du casino (ou l'équipe) de 0 à 20 % (config `commissionFloorPercent`,
  `commissionCeilingPercent`). Arrondie au jeton **inférieur** : un pot de moins de 20 jetons à 5 % ne paie donc aucune commission. Le pourcentage est
  figé à l'ouverture de l'offre (ce que les deux joueurs ont vu avant d'accepter) ; un changement s'applique au duel suivant.
- **Circuit de l'argent** : les jetons misés restent comptés en circulation jusqu'au paiement ; `recordRound(2 x mise, pot - commission)` les sort
  puis y remet le gain du gagnant. La commission est donc des jetons qui ne reviennent à personne : les pièces du coffre qui les couvraient restent
  au coffre. Aucune pièce n'est créée ni perdue.
- **Résultat** : les dés restent sur la table et le résultat s'écrit 5 s (réglable, au moins le temps du roulé) avant le paiement, qui se fait à la
  fin de cette phase. Une table ne repart au repos qu'après le paiement.
- **Table cassée** : le résultat déjà jugé est payé ; sinon les mises sont rendues (sans commission, sans partie notée).
- **Anonymat** : aux places « Place 1 », « Place 2 » et « Vous » ; aucun pseudo n'est envoyé.
- **Table non fabricable** : l'objet n'est que dans l'onglet créatif ; la donner est un acte de l'équipe (RP).
- **Orientation** : 2 de large (bloc principal à droite du joueur qui pose, collision à sa gauche), 1 de profondeur, comme le blackjack.
- **Rendu des dés** : un cube par dé, orientation finale exacte quand l'âge du lancer atteint 36 tics ; avant, rotation qui ralentit et rebond
  décroissant, graine tirée des faces (deux clients voient la même chose).
