# Traçabilité du lot C5 du casino

Cahier : `docs/superpowers/specs/2026-11-11-casino-roulette-design.md` (feature 119, sections 7 lot C5 et 8).
Plan : `docs/superpowers/plans/2026-12-16-lot-casino-c5.md`. Bilan : `docs/verifications/lot-casino-c5.md`.

Preuves : **J** = JUnit (`DiceRulesTest`, `DiceTableTest`), **G** = GameTest (espace `casino`, classe `DiceGameTests`), **E** = étape E2E `E2eCasino`, **B** = banc à deux clients `duo-casino`.
Les noms d'essais sont recopiés des sources.

| # | Exigence du cahier | Tâche | Preuve | Wiki | À tester |
|---|---|---|---|---|---|
| 1 | 119 : table de dés donnée par l'équipe, 2 x 1 blocs, reliée au coffre à la pose (statut = son coffre ; équipe = coffre retenu ; sinon refus) | 2 | G `uneTablePoseeParUnGerantEstRelieeSurDeuxBlocs`, `laPoseSuitLesReglesDeLiaison`, `laTableExigeSonEmplacement` | article `duel-de-des` | CD-1 |
| 2 | 119 : seule l'équipe la casse ; casser rend les mises (le résultat déjà jugé est payé) | 2 | G `seuleLEquipeCasseLaTableEtLesMisesSontRendues`, `casserLaTablePendantLeResultatPaieLeGain` | article `duel-de-des` | CD-1 |
| 3 | 119 : le premier joueur pose la mise (bornes de la table) ; le second doit poser la même pour accepter | 1, 2, 3 | J `firstStakeOpensAnOffer`, `firstStakeMustBeWithinBounds`, `acceptorMustMatchTheExactStake`, `thirdPlayerIsRefusedAndStakeIsLockedOnceTheSecondPlaysIn` ; G `leSecondEgaleExactementLaMise`, `leDefiRespecteLesBornes` ; E (vrais clics) ; B | article `duel-de-des` | CD-2 |
| 4 | 119 : chacun lance deux dés ; le plus grand total gagne le pot | 1, 2 | J `higherTotalWinsThePotMinusCommission`, `secondPlayerCanWin`, `totalOfTwoDice` ; G `leGagnantRecoitLePotMoinsLaCommission`, `leSecondJoueurGagneAvecLaCommissionDuGerant` ; E ; B | article `duel-de-des` | CD-3 |
| 5 | 119 : en cas d'égalité on relance | 1 | J `tieRerollsWithoutPayingAnything`, `tiesCanRepeat` ; G `uneEgaliteRelanceLeDuel` | article `duel-de-des` | CD-3 |
| 6 | 119 : le casino prend une commission sur le pot (5 % au départ) qui va au coffre ; le gagnant reçoit le reste ; aucune pièce n'est créée | 1, 5 | J `commissionIsFivePercentRoundedDownToAChip`, `prizeIsPotMinusCommissionAndNothingIsCreated`, `zeroCommissionPaysTheWholePot` ; G `leGagnantRecoitLePotMoinsLaCommission` (circulation, coffre inchangé, registre) | articles `duel-de-des`, `le-casino` | CD-4 |
| 7 | 119 : commission réglée par le statut du casino, dans les bornes de l'équipe ; seul un gérant voit les réglages | 2, 4 | J `commissionIsFixedWhenTheOfferOpens`, `percentIsClamped` ; G `seulUnGerantReglesCommissionEtBornes`, `leSecondJoueurGagneAvecLaCommissionDuGerant` ; B (réglage par la gérante) | article `duel-de-des` | CD-5 |
| 8 | 119 : dés tirés par le serveur (générateur sûr), le client ne donne jamais de valeur ; l'animation tombe sur les faces tirées | 1, 3, 4 | J `drawGivesFacesOneToSixAndAllOfThem`, `injectedSourceIsUsedThenRestored` ; G `leTirageDeProductionDonneDesFacesDeDe`, `lEcranSOuvreEtLesPaquetsJouent` ; captures et banc (rendu) | article `duel-de-des` (staff) | CD-6 |
| 9 | 119 : un duel accepté puis abandonné (déconnexion, 60 s sans lancer) est perdu par celui qui n'a pas lancé | 1, 2 | J `thePlayerWhoDidNotThrowForfeitsAtTheTimeout`, `disconnectedPlayerForfeitsAtOnce`, `disconnectedAfterThrowingDoesNotForfeit`, `aTimeoutAfterATieRoundForfeitsTheSlowPlayer` ; G `celuiQuiNeLancePasDansLeDelaiPerd`, `uneDeconnexionAvantDeLancerFaitPerdre` | article `duel-de-des` | CD-7 |
| 10 | Décision C5 : personne n'a lancé, deux joueurs partis, offre expirée : mises rendues sans commission | 1, 2 | J `nobodyThrowingRefundsBothStakes`, `bothGoneWithoutThrowingRefunds`, `offerExpiresAndIsRefunded`, `anOfferWhoseChallengerLeftIsRefunded` ; G `siPersonneNeLanceLesMisesSontRendues`, `uneOffreSansAdversaireExpireEtEstRendue` | article `duel-de-des` | CD-7 |
| 11 | Gains versés en jetons ; un joueur parti les retrouve à sa connexion | 2 | G `unGagnantPartiRetrouveSesGainsALaConnexion` | article `duel-de-des` | CD-7 |
| 12 | 117 : chaque duel payé est noté au registre (pot, commission, gagnant) et les totaux du casino suivent | 5 | G `leGagnantRecoitLePotMoinsLaCommission` ; E (registre) | articles `duel-de-des`, `registre-du-casino` | CD-4 |
| 13 | 121 : un gain qui fait dépasser les jetons en circulation du coffre prévient les responsables | 5 | même appel `CasinoAlerts.evaluate` que la roulette (prouvé là) ; ici G `uneAlerteSuitUnDuelQuiDepasseLeCoffre` | article `alerte-de-tresorerie` | CD-4 |
| 14 | Section 8 : un client menteur ne gagne rien (paquet hors écran, jeton absurde, lancer d'un tiers, réglage d'un citoyen) | 3 | G `unClientQuiMentNeJouePas`, `lEcranSOuvreEtLesPaquetsJouent` | article `duel-de-des` (staff) | sans objet |
| 15 | Le duel survit à une relance du serveur | 2 | J `tagRoundTripKeepsADuelInProgress`, `tagRoundTripKeepsAResultAndAPendingOffer`, `anIncoherentTagBecomesARefundableOffer` ; G `leDuelSurvitALaSauvegarde` ; E `relance()` | article `duel-de-des` (staff) | CD-7 |
| 16 | Point d'accroche unique du tirage pour le lot de triche C8 | 1 | J `injectedSourceIsUsedThenRestored` (`DiceDraw.nextFace` est le seul tirage) | article `duel-de-des` (staff) | sans objet |
| 17 | Protocole réseau 39 vers 40 (paquets 140 et 141) : un client ou un serveur plus ancien est refusé | 3 | G `TelephoneReseauGameTests`, `PoliceReseauGameTests`, `AbonnementVuesGameTests` ; E (version lue) | | sans objet |
| 18 | Scénario d'acceptation, volet dés : deux vrais joueurs, un défi, le même pari, deux lancers, le gain moins la commission | 6 | B `duo-casino` étendu | | CD-3 |
