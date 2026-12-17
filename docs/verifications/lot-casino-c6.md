# Vérification du lot C6 du casino : la machine à sous (fonction 120)

Date : 16/12/2026. Plan : `docs/superpowers/plans/archive/2026-12-16-lot-casino-c6.md`. Traçabilité : `docs/verifications/lot-casino-c6-tracabilite.md`.
Protocole réseau 38 vers 39 (paquets 138 et 139). Aucun jar exporté, aucun film (règle du projet).

## Ce qui est prouvé

Les chiffres ci-dessous sont lus dans les sorties des essais (heure du mini PC).

- **JUnit ciblé `casino.slots`** : 35 essais, 0 échec (SlotMachineTest 11, SlotOddsTest 8, SlotPaytableTest 7, SlotReelsTest 6,
  SlotSimulationTest 3). Premier passage 20:51 (BUILD SUCCESSFUL en 1 min 12 s), rejoué après les correctifs de relecture à 21:52-21:53
  (BUILD SUCCESSFUL en 57 s), mêmes 35 verts.
- **Rendement par le calcul exact** : au réglage par défaut (92 % au total, 2 % pour le jackpot), poids de prune 1 434 sur un total de 6 034,
  taux de base exact 0,9001467 (90,015 %), jackpot 1 chance sur 14 060, tirage gagnant 30,5 %. Total théorique : 90,015 + 2 = 92,015 %.
  L'essai `leCalculALaMainDonneLeMemeNumerateurQueLEnumeration` recoupe le calcul par énumération des 343 combinaisons ;
  `toutTauxDemandeEstAtteintAuPlusPres` le fait pour tout taux demandé.
- **Simulation de 1 000 000 de tirages** (graine 20261216) : misé 14 711 082 jetons, table 89,793 %, jackpot 1,941 % (80 gagnés), total
  91,734 %, tirages gagnants 30,57 %. Réglage 80 % mesuré 79,749 %, réglage 96 % mesuré 95,257 %.
- **GameTests, espace `casino`** : « All 54 required tests passed » (21:31, code 0), soit 10 + 12 + 19 + 13 par décompte des `@GameTest`
  (CasinoGameTests, DiscordGameTests, RouletteGameTests, SlotGameTests) ; les 13 de la machine y sont. Les noms ne figurent pas dans le
  journal : c'est le total qui le prouve.
- **E2E (partie casino, un vrai client)** : « TOUT PASSE » aux deux passages, 21:58 puis, après relance du serveur, 22:01. Une vraie
  machine posée, ouverte par un vrai clic droit (cagnotte de départ 20 lue à l'écran), tours à tirage forcé, perte, gain trois BAR, JACKPOT
  payé (24 jetons : cagnotte 22 plus 0,5 plus 2 des deux mises, repart de 20), mise de 125 refusée (maximum 100, rien n'est pris), et après
  la relance la machine relue au repos avec sa cagnotte.
- **Banc à deux clients `duo-casino`** (22:01-22:06) : « TOUT PASSE » pour a (44 pas) et b (35 pas). a tire, b (gérante) voit les mêmes
  rouleaux (mêmes cases d'arrêt que le serveur) et la même cagnotte, règle la borne haute (serveur : 101).
- **Captures du wiki** (WikiStudio, scène `machine`, 22:06-22:07, `--username=Robin`) : cinq images regardées une à une. Défauts trouvés et
  corrigés : texte du jackpot qui débordait du panneau, libellés « Mise min. » et « Mise max. » qui chevauchaient un bouton, enseigne
  JACKPOT invisible dans le monde (texte derrière la face avant). Les nouvelles captures montrent le jackpot lisible sur la machine et sur
  l'écran. `check_wiki.py` et `check_wiki.py --versions` : 0 erreur, 0 avertissement.
- **Relecture indépendante** par un agent en lecture seule : aucun défaut bloquant ni important, aucune voie de duplication ou de perte de
  jetons trouvée (paquet menteur, course levier/casse, joueur absent, dépassement d'entier, persistance).

## Non prouvé ou limité

- **Le rendement « 92 % à un point près » par simulation seule n'est pas garanti.** Sur 16 graines de 1 000 000 de tirages : moyenne
  91,796 %, écart type 0,546 point, valeurs de 90,89 % à 93,01 % : 2 graines sur 16 sortent de la fenêtre d'un point autour de 92. C'est
  l'effet du jackpot (rare, gros). La preuve est le calcul exact (92,015 %) ; la simulation le recoupe. L'essai à 1 000 000 de tirages fixe sa graine
  (écart toléré 1 point, vérifié sur cette graine : 91,734 %) ; l'essai sur 16 graines tolère 0,35 point sur la moyenne (91,796 % lue).
- Le montant de départ du jackpot (20 jetons) est offert par la maison, hors rendement : il pèse environ 0,006 % de plus sur la simulation
  (856 jetons sur 1 000 000 de tirages).
- **Modèle 3D provisoire** : gabarit de cubes généré par `tools/casino/machine.py` (pas de Blender). Vu en jeu sur les captures : lisible,
  mais ce n'est pas un modèle fini.
- Pas de son propre à la machine, pas d'animation de lumière.
- Les GameTests n'ont pas été rejoués après le correctif de relecture (le levier refuse si le casino n'existe plus) ; l'E2E et le duo,
  eux, l'ont été avec ce correctif.
- La pose par un vrai clic (placer l'objet à la main) n'est pas jouée en E2E : la machine y est bâtie par le serveur d'essai
  (`SlotMachineBlock.build`) ; la liaison à la pose est prouvée par GameTest.
- Défauts connus, non corrigés (mineurs, relevés par la relecture) :
  - un jackpot peut payer moins que la mise (mise plus grande que la « mise entière » avec une cagnotte basse) ou 0 si le montant de
    départ est réglé à 0 ;
  - un gros gain avec un maximum réglé très haut (maximum 1 000 : 200 000 jetons pour trois sept) fait tomber beaucoup de piles au sol si
    l'inventaire est plein : même défaut que les autres jeux ;
  - les vues de machines côté client ne sont pas vidées au changement de dimension (un bloc à la même position dans une autre dimension
    peut montrer brièvement un autre état).

## À savoir pour la suite

- Le tirage unique est `SlotMachine.drawSymbols` (point d'accroche du lot de triche C8). Le générateur est injectable
  (`SlotMachines.useSource`) pour les essais et les commandes d'essai `e2ecasino sous`.
- Le poids de prune est recalculé quand l'équipe change `returnPercent` ou `jackpotPermille` ; la table de gains est dans
  `SlotPaytable.RULES` (un seul endroit sert au paiement et au calcul exact).
- La cagnotte est en millièmes de jeton (`poolMilli`), affichée en jetons entiers ; elle est perdue avec la machine si on la casse
  (ligne « cagnotte de N jetons » au registre).
- Commande d'essai : `e2ecasino sous` prend une chaîne avec virgules, donc un argument `greedyString` (un `word()` la refuse en silence,
  le tirage reste alors aléatoire : c'est ce qui avait fait rougir le premier E2E).

## Décisions (décision de l'agent, à relire par Killian)

- Sept symboles, poids entiers fixes `{1800, 1000, 700, 500, 350, 250}` plus un poids de prune qui règle le rendement (dichotomie).
- Gains : trois diamants = jackpot ; trois sept x200 ; trois BAR x80 ; trois cloches x40 ; trois citrons x20 ; trois cerises x10 ; deux
  cerises à gauche x3 ; une cerise au premier rouleau x1 (mise rendue). La prune ne paie rien.
- Jackpot : 2 % de chaque mise, payé en proportion jusqu'à la mise entière (10 jetons), plancher au montant de départ (20 jetons offerts).
- Un tour à la fois ; paiement après 4 s de rouleaux et 2 s de résultat (réglables) ; casser la machine pendant un tour paie le tirage.
- Mises de 1 à 100 par défaut (bornes de l'équipe 1 et 1 000) ; pas de monnaie rendue : on ne mise que les jetons que l'on porte.
- La cagnotte disparaît avec la machine cassée (notée au registre) : à trancher avec Killian (la rendre au gérant ou au coffre ?).
