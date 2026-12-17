# Traçabilité du lot C8 du casino

Cahier : `docs/superpowers/specs/archive/2026-11-11-casino-roulette-design.md` (features 122 et 123, lot C8).
Plan : `docs/superpowers/plans/archive/2026-12-17-lot-casino-c8.md`. Bilan : `docs/verifications/lot-casino-c8.md`.

Preuves : **J** = JUnit (`FairnessSimulationTest`, `FairBookReportTest`), **G** = GameTest (espace `casino`, classe
`FairnessGameTests`), **E** = étape E2E `E2eCasino`, **B** = banc à deux clients `duo-casino`. Ce que chaque essai a réellement
donné est au bilan.

| # | Exigence du cahier | Tâche | Preuve | Wiki | À tester |
|---|---|---|---|---|---|
| 1 | 122 : seul un gérant truque, et seulement les jeux de son casino | 3 | G `seulUnGerantDuCasinoTruqueEtLaTraceReste` ; E (onglet invisible pour un client) | `jeu-truque` | C8-1 |
| 2 | 122 : réglage secret, onglet caché visible des seuls gérants | 3 | G `seulUnGerantDuCasinoTruqueEtLaTraceReste` ; E ; B | `jeu-truque` | C8-1 |
| 3 | 122 : en faveur du casino ou d'un joueur désigné ; trois forces | 1, 3 | J `honestGamesAreNotAccused`, `riggedGamesAreRevealed` ; G `seulUnGerantDuCasinoTruqueEtLaTraceReste` | `jeu-truque` | C8-1 |
| 4 | 122 : roulette, blackjack, dés (pas pour le casino), machine à sous (70 % au plus bas) | 2 | G `uneRouletteTruqueeFortEstDeclareeAnormale`, `leBlackjackTruqueSeVoitAuxCartes`, `leDuelDeDesTruqueDesigneLeComplice`, `laMachineASousTruqueeEstRevelee`, `auDuelDeDesLeCasinoNeSeFavorisePas` ; J | `jeu-truque` | C8-2 |
| 5 | 122 : le résultat reste tiré par le serveur avant l'animation | 2 | G (parties jouées et payées par les tables) | `jeu-truque` | sans objet |
| 6 | 122 : trace ineffaçable (qui, quand, sens, force), même après retrait du jeu ou retour à la normale | 1 | J `theTraceStaysWhenTheSettingIsPutBackAndSurvivesTheSave`, `aRecentTraceCannotBePushedOutByMoreChanges` ; G `seulUnGerantDuCasinoTruqueEtLaTraceReste` | `jeu-truque` | C8-3 |
| 7 | 122 : l'équipe voit et annule par commande | 5 | G `seulUnGerantDuCasinoTruqueEtLaTraceReste` (annulation) | `jeu-truque` (staff) | C8-4 |
| 8 | 123 : outil fabriqué à l'établi de policier | 4 | B (fabrication à l'établi) ; recette `fairness_tester` | `controleur-equite` | C8-5 |
| 9 | 123 : seul un policier (ou l'équipe) s'en sert ; contrôle de quelques secondes | 4 | G `lePolicierControleEtDresseLeProcesVerbal` ; E ; B | `controleur-equite` | C8-5 |
| 10 | 123 : réglage, auteur, date, historique sur 30 jours | 1, 4 | J `theReportListsThirtyDaysNamesTheWinnerAndSurvivesTheSave` ; G ; E ; B | `controleur-equite` | C8-6 |
| 11 | 123 : retour réel des 500 dernières parties, taux normal, trois verdicts, un jeu honnête presque jamais anormal | 1 | J `onlyTheLastFiveHundredRoundsAreKept`, `theVerdictNeedsEnoughRoundsAndBothSidesCount`, `honestGamesAreNotAccused` ; G `uneRouletteHonneteResteDansLaNormale` | `controleur-equite` | C8-6 |
| 12 | 123 : joueurs qui gagnent trop | 1 | J, G `uneRouletteTruqueeFortEstDeclareeAnormale`, `leDuelDeDesTruqueDesigneLeComplice` | `controleur-equite` | C8-6 |
| 13 | 123 : procès-verbal, rangé au dossier et joint au casier | 4 | G `lePolicierControleEtDresseLeProcesVerbal` ; B | `controleur-equite` | C8-7 |
| 14 | 123 : chaque contrôle au journal de police ; gérants prévenus sans le rapport | 4 | G `lePolicierControleEtDresseLeProcesVerbal` ; B (la gérante reçoit l'avis) | `controleur-equite` | C8-7 |
| 15 | 123 : le contrôle ne change rien au jeu | 4 | G `lePolicierControleEtDresseLeProcesVerbal` | `controleur-equite` | C8-5 |
| 16 | Tableau des lots : « un gérant truque un jeu, et un policier le prouve » | 6 | B `duo-casino` | les deux | C8-8 |
| 17 | Protocole 41 vers 42 (paquets 143 à 147) | 3 | G `TelephoneReseauGameTests`, `PoliceReseauGameTests`, `AbonnementVuesGameTests` (constantes) ; E, B (version lue) | | sans objet |
