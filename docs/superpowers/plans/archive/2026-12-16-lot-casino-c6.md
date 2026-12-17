# Lot C6 du casino : la machine à sous (fonction 120)

Cahier : `docs/superpowers/specs/archive/2026-11-11-casino-roulette-design.md` (feature 120, sections 3, 7 lot C6 et 8). Dépend de C1 (coffre, jetons, registre,
alerte). Traçabilité : `docs/verifications/lot-casino-c6-tracabilite.md`. Bilan : `docs/verifications/lot-casino-c6.md`.
Protocole réseau **38 vers 39** (paquets 138 et 139 ; le lot C5, des dés, prend 38 en parallèle).

## But

Une machine à sous de 1 x 2 blocs, donnée par l'équipe et reliée au coffre du casino à la pose. Le joueur compose une mise en jetons, tire le
levier ; trois rouleaux s'arrêtent l'un après l'autre sur les symboles tirés par le serveur. Une table de gains (des données) donne des multiples
de la mise. **Rendement moyen 92 %**, démontré par le calcul exact et par une simulation. Un jackpot progressif (2 % de chaque mise) est affiché
sur la machine ; la combinaison la plus rare le gagne, il repart d'un montant de départ réglable. La cagnotte est une réserve de jetons de la
machine, comptée au suivi du casino.

## Décisions (décision de l'agent, à relire)

- **Sept symboles** (cerise, citron, cloche, BAR, sept, diamant, prune). Chaque rouleau tire un symbole selon des poids entiers : six poids fixes
  `{1800, 1000, 700, 500, 350, 250}` et un poids de prune qui règle le rendement (recherche par dichotomie, `SlotOdds.forBaseReturn`) : le taux
  de base exact est un rapport d'entiers (numérateur sur poids total au cube), jamais un flottant. Au réglage par défaut (92 % au total, 2 % pour
  le jackpot, donc 90 % de base), la prune pèse 1 434 sur 6 034.
- **Table de gains** (première ligne qui correspond) : trois diamants = jackpot ; trois sept x200 ; trois BAR x80 ; trois cloches x40 ; trois
  citrons x20 ; trois cerises x10 ; deux cerises à gauche x3 ; une cerise sur le premier rouleau x1. La prune ne paie rien.
- **Jackpot** : compté en millièmes de jeton (2 % = 20 millièmes par jeton misé), affiché en jetons entiers ; payé en proportion de la mise jusqu'à
  la mise entière (10 jetons par défaut, `jackpotFullStake`), ce qui égalise le rendement entre petites et grosses mises ; ce qui reste de la
  cagnotte y reste ; elle ne descend jamais sous le montant de départ (20 jetons, offerts par la maison, hors rendement).
- **Rendement « jackpot compris »** : la cagnotte est conservée (tout ce qui y entre sort un jour), donc le rendement total est le taux de base
  plus la part du jackpot. La simulation le mesure hors montant de départ (compté à part).
- **Un tour à la fois** par machine ; la mise (jetons de 1, 5, 25, au plus 99 de chaque) est prise à l'inventaire au levier, jamais gardée
  d'avance ; le paiement tombe à la fin de l'affichage (4 s de rouleaux + 2 s de résultat, réglables) ; casser la machine pendant le tour paie le
  tirage déjà fait.
- **Rouleaux** : une bande visuelle de 20 cases, distincte des poids ; le serveur choisit la case d'arrêt de chaque symbole tiré, le client calcule
  la position à rebours depuis la case (un joueur qui arrive en cours de tour reprend au bon moment). Arrêt à 1/2, 3/4 et 1 de la durée.
- Rien n'est créé : pas de pièce, jetons seulement ; la mise et les gains passent par `CasinoAccounts.recordRound`, le registre (ligne de tour)
  et `CasinoAlerts.evaluate`, comme la roulette. La cagnotte perdue avec une machine cassée est notée au registre.
- Le tirage unique est `SlotMachine.drawSymbols` (point d'accroche du lot de triche C8) ; le générateur est injectable (`useSource`), sûr
  (`SecureRandom`) par défaut.

## Tâches

1. **Pur** : `SlotSymbol`, `SlotPaytable`, `SlotOdds`, `SlotReels`, `SlotMachine` (état, tirage, cagnotte, NBT) ; JUnit exact + simulation.
2. **Serveur** : `SlotMachines` (SavedData `oneforallsurvival_slots`), bloc et collision, objet, menu, paquets 138 et 139, configuration `slots`,
   `/casino suivi` (ligne machines et cagnotte).
3. **Client** : écran, rendu dans le monde (fenêtres des rouleaux, enseigne de la cagnotte), atlas des symboles, modèle provisoire.
4. **Essais** : JUnit ciblé, GameTests `SlotGameTests` (espace `casino`), étape E2E `E2eCasino` (seule), banc `duo-casino` étendu.
5. **Wiki** : article `machine-a-sous`, captures par `ScenesCasino` (scène `machine`).
6. **Relecture indépendante** du code, correctifs, bilan, ménage.

## Hors lot

Modèle Blender de la machine (gabarit provisoire de cubes), sons propres, animation de lumière ; triche (C8) ; autres jeux (C4, C5).
