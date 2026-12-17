# Vérification du lot C8 du casino (17/12/2026)

Plan : `docs/superpowers/plans/archive/2026-12-17-lot-casino-c8.md`. Traçabilité : `docs/verifications/lot-casino-c8-tracabilite.md`.
Fonctions 122 (triche des jeux) et 123 (contrôleur d'équité). Protocole réseau **41 vers 42** (paquets 143 à 147, après le rebase
sur le lot C3 qui a pris 41 et le paquet 142).

## Ce qui est prouvé, avec les chiffres lus

- **JUnit casino** (`test --tests dev.oneforallsurvival.casino.*`, après le rebase, fini à 05:28) : **237 essais, 0 échec,
  0 erreur**.
- **GameTests, espace `casino`** (lu à 05:29) : « All 109 required tests passed ».
- **Simulation d'équité** (`FairnessSimulationTest`, graines fixées, fenêtres de 500 parties) :
  - jeux honnêtes, 2 000 fenêtres par jeu : **aucune** déclarée anormale, 0,2 à 0,4 % « suspect », aucun joueur accusé ;
  - force « fort », les quatre jeux, casino et joueur : **100 %** des fenêtres anormales, et le complice désigné à 100 % ;
  - force « moyen » : au moins suspect dans 75 % des fenêtres au moins ;
  - force « léger » : rarement anormal (moins de 2 %). C'est voulu (« difficile à repérer »), mais la liste des joueurs
    qui gagnent trop désigne déjà un complice qui ne mise que des pleins dans environ deux fenêtres sur trois ;
  - complice qui ne mise que sur le rouge, roulette en fort : 100 % anormal.
- **Bout en bout casino seul** (`E2E_CASINO_SEULE`, serveur dédié avec le pack, vrai client, monde neuf puis relance, après le
  rebase sur C3 ; fini à 06:01) : **67 réussites, 0 échec**, puis **7 réussites, 0 échec** à la relance. L'étape du lot règle la
  roulette en faveur du casino, contrôle en policier, dresse le procès-verbal et relit le réglage après la relance.
- **Banc à deux vrais clients `duo-casino`** (sur le code final rebasé, 06:02 à 06:08) : **« TOUT PASSE » des deux côtés**, 116 pas et
  38 images (policier), 95 pas et 28 images (gérante). La gérante règle la roulette en faveur du casino ; le policier fabrique le
  contrôleur à son établi, contrôle la table, lit le rapport, dresse le procès-verbal et le joint d'un clic à la gérante (une
  seule ligne au casier) ; la gérante reçoit l'avis de contrôle. Images regardées : onglet, réglage, rapport, avis, procès-verbal
  joint.
- **Wiki** : `check_wiki.py` et `check_wiki.py --versions` : 0 erreur, 0 avertissement ; `shoot_wiki.py` : 311 pages, 0 défaut.
- **Relecture indépendante** (sous-agent en lecture seule, sur le diff), avant les essais en jeu : défauts listés plus bas,
  corrigés ou gardés en limites.

## Défauts trouvés par les essais et corrigés

- Les premiers GameTests ne posaient pas le bloc principal des jeux (`build` ne pose que les parties annexes).
- Roulette en faveur d'un joueur trop discrète en fort pour un complice jouant une couleur : forces passées de 4, 10, 22 % à
  4, 15, 35 % (décision de l'agent).
- Le banc à deux clients a montré **deux lignes au casier** pour un seul procès-verbal joint : corrigé, et le GameTest exige
  maintenant une seule ligne.
- « 1 dernières parties » à l'écran du rapport : libellé changé.
- Relecture indépendante : machine à sous truquée pour le casino indétectable (ajout de la mesure des rouleaux), taux normal de
  la machine cent fois trop grand, trace que l'on pouvait noyer sous les changements, mises sur des pleins trop accusées
  (borne de Bernstein).

## Limites

- Roulette truquée pour le casino, joueurs qui ne misent que des pleins : même en fort, le verdict reste souvent « dans la
  normale » ou « suspect ». Le réglage et sa trace restent au rapport.
- Retirer puis reposer un jeu (réservé à l'équipe) efface les chiffres et les gagnants ; la trace des réglages reste.
- 500 parties honnêtes après la triche effacent les chiffres (fenêtre du cahier) ; la trace des réglages reste 30 jours.
- Non comptés au livre : les duels abandonnés, les manches de blackjack remboursées au retrait de la table.
- Le procès-verbal est lisible par quiconque le tient ; le nom du gérant et de la cible y sont, même masqués en jeu.
- À la machine à sous, un gros gain peut mettre le retour observé au-dessus du normal avec un verdict anormal (les rouleaux).
- La forme des deux objets est provisoire (pas de modèle Blender dans ce lot).
- Aucun jar, aucun film.

## Vu en passant, hors lot

- Écran de la roulette : après des lancers, la suite des derniers numéros recouvre la phrase « Posez un jeton pour ouvrir les
  mises. » (visible sur la capture du wiki `triche-onglet`).
