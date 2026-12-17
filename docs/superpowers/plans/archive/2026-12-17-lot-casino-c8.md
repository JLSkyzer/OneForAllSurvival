# Lot C8 du casino : triche des jeux (122) et contrôleur d'équité (123)

Cahier : `docs/superpowers/specs/archive/2026-11-11-casino-roulette-design.md`. Traçabilité :
`docs/verifications/lot-casino-c8-tracabilite.md`. Bilan : `docs/verifications/lot-casino-c8.md`.

## Principe

Le résultat d'un jeu reste tiré par le serveur. Un réglage secret, propre à chaque jeu, biaise ce tirage. Chaque partie payée
est notée dans un livre d'équité avec son écart à la loi d'un jeu honnête ; le contrôleur lit ce livre.

## Tâches

1. Paquet `casino/fairness` : réglage (`RigSetting`), trace et livre (`FairBook`, `FairnessData`), calcul
   (`FairMath`, `GameScores`), biais (`Rigging`), rapport (`FairReport`).
2. Accroches aux quatre jeux : roulette, machine à sous, duel de dés, blackjack (`BlackjackTable.drawCard`).
3. Droits, onglet « Coulisses » et paquets (protocole 42, identifiants 143 à 147).
4. Contrôleur d'équité (recette à l'établi de policier), contrôle de 4 s, journal, procès-verbal, casier.
5. Commandes de l'équipe `/casino triche voir|annuler|historique`.
6. Essais : JUnit (simulation de milliers de parties), GameTests `casino`, étape E2E casino, banc `duo-casino`.
7. Wiki, relecture indépendante, bilan.

## Décisions de l'agent

- Verdict fondé sur l'écart de rang de chaque partie (loi d'un jeu honnête sachant les mises), pas sur le taux de retour brut :
  un jackpot ou un plein chanceux ne fait pas accuser un jeu honnête. « Écart suspect » à partir de 3 écarts types,
  « écart anormal » à partir de 4,5 ; pas de verdict sous 30 parties.
- L'écart est jugé par la borne de Bernstein, vraie aussi pour des gains rares (numéros pleins).
- Roulette en faveur d'un joueur : forces 4 %, 15 %, 35 % des tirages (et non 4, 10, 22 %) : à 22 %, un complice qui ne mise que sur le rouge restait « dans la normale » sur 200 parties (décision de l'agent).
- La machine à sous a deux mesures (les gains, et les rouleaux : symboles vides) ; la plus écartée fait le verdict.
- Un changement de réglage toutes les 2 secondes au plus ; une trace pleine n'empêche pas de revenir à la normale ;
  le rapport garde le dernier emploi de chaque réglage truqué.
- Joueur qui gagne trop : au moins 20 parties et 4 écarts types dans son sens.
- Au blackjack, le verdict porte sur les cartes reçues (indépendant de la façon de jouer) ; pas de taux « normal » affiché.
- Seul un gérant du casino truque (l'équipe lit et annule) ; un joueur masqué est noté sans nom.
- Le procès-verbal se joint au casier par un geste du policier (clic droit sur la personne), sans accusation automatique.
- Un procès-verbal par contrôle ; contrôle de 4 secondes.
