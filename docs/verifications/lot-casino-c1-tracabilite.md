# Traçabilité du lot C1 du casino

Cahier : `docs/superpowers/specs/archive/2026-11-11-casino-roulette-design.md` (section 7, lot C1, et section 8, vérification).
Plan : `docs/superpowers/plans/archive/2026-12-16-lot-casino-c1.md`. Bilan : `docs/verifications/lot-casino-c1.md`.

Preuves : **J** = JUnit, **G** = GameTest (espace `casino`), **E** = étape E2E `E2eCasino`, **B** = banc à deux clients `duo-casino`.
Les noms d'essais sont recopiés des sources (jamais écrits avant l'essai). Une case « à jouer » signale une preuve prévue et non encore obtenue ; elle est reprise au bilan.

| # | Exigence du cahier | Tâche | Preuve | Wiki | À tester |
|---|---|---|---|---|---|
| 1 | 110 : coffre du casino, posé par l'équipe, un par casino, relié à un nom | 3 | G `laLiaisonEtLaPoseSuiventLesRegles` | article `coffre-du-casino` | à jouer (en jeu) |
| 2 | 110 : seule l'équipe le casse ; le contenu survit à la casse | 3 | G `seuleLEquipeCasseEtLesGerantsOuvrent`, `leContenuSurvitAuCoffreCasse` | article `coffre-du-casino` | à jouer |
| 3 | 110 : sans statut on ne l'ouvre pas ; les gérants et l'équipe l'ouvrent, déposent et retirent | 3 | G `seuleLEquipeCasseEtLesGerantsOuvrent`, `leCoffreSeDeposeParLePaquet` | article `coffre-du-casino` | à jouer |
| 4 | 110 : chaque mouvement du coffre est noté au registre | 2, 3 | G `leCoffreSeDeposeParLePaquet` ; J `CasinoLedgerTest` | article `registre-du-casino` | à jouer |
| 5 | 111 : trois jetons (1, 5, 25), pile de 64, ni argent ni fabricables | 1 | J `ChipMathTest` | article `jetons` | à jouer |
| 6 | 112 : achat contre les pièces du joueur, versées au coffre, registre | 4 | G `unAchatPayeLePrixExactAuCoffre` | article `vendeur-de-jetons` | à jouer |
| 7 | 112 : tout ou rien, rien n'est pris sans assez de pièces | 4 | G `unAchatSansAssezDePiecesNePrendRien` | article `vendeur-de-jetons` | à jouer |
| 8 | 113 : rachat au prix de vente, payé du coffre | 4 | G `unRachatPayeAuPrixDeVente` | article `racheteur-de-jetons` | à jouer |
| 9 | 113 : rachat que le coffre ne peut pas payer annulé en entier, « Le casino ne peut pas payer pour l'instant. » | 4 | G `unRachatImpayableEstAnnuleEtPrevientLesResponsables` | article `racheteur-de-jetons` | à jouer |
| 10 | Un PNJ ne naît pas sans coffre relié | 4, 5 | G `unPnjNeNaitPasSansCoffreRelie` | article `vendeur-de-jetons` | à jouer |
| 11 | Statut casino : accordé et retiré par l'équipe, relié à un coffre | 5 | J `CasinoAccountsTest` | article `le-casino` | à jouer |
| 12 | Liaison à la pose : statut = son coffre ; équipe sans statut = coffre retenu ; sinon refus | 5 | G `laLiaisonEtLaPoseSuiventLesRegles` | article `le-casino` | à jouer |
| 13 | 117 : registre et suivi (ventes, rachats, dépôts, retraits, alertes) | 2, 5 | J `CasinoLedgerTest` ; G `unAchatPayeLePrixExactAuCoffre` | article `registre-du-casino` | à jouer |
| 14 | 121 : alerte aux gérants, au maire et à l'équipe, un absent la lit à sa connexion | 6 | G `unRachatImpayableEstAnnuleEtPrevientLesResponsables` | article `alerte-de-tresorerie` | à jouer |
| 15 | 121 : dix refus de suite = une alerte puis un rappel groupé, puis « rétablie » | 6 | J `AlertStateTest` ; G `dixRefusDonnentUneAlertePuisUnRappelGroupe` | article `alerte-de-tresorerie` | à jouer |
| 16 | Scénario d'acceptation : le coffre varie de la différence entre jetons vendus et rachetés | 4 | E `E2eCasino` (étape `E2E_CASINO_SEULE`) : achat 380 cuivres, rachat refusé puis payé | articles `vendeur-de-jetons` et `racheteur-de-jetons` | à jouer |
| 17 | Le circuit tourne au serveur réel et survit à une relance | 7 | E `E2eCasino` (`relance()` : coffre, PNJ, registre relus du disque, nouvel achat) | | à jouer |
| 18 | Le parcours se joue à deux vrais clients (joueur et gérant) | 7 | B `duo-casino` (`composerDuoCasino` de `TelephoneShots`) | | à jouer |
