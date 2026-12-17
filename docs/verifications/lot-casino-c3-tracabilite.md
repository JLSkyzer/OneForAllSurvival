# Traçabilité du lot C3 du casino

Cahier : `docs/superpowers/specs/archive/2026-11-11-casino-roulette-design.md` (features 115 et 116, section 7 lot C3, section 8).
Plan : `docs/superpowers/plans/archive/2026-12-17-lot-casino-c3.md`. Bilan : `docs/verifications/lot-casino-c3.md`.

Preuves : **J** = JUnit (`RouletteWheelTest`), **G** = GameTest (espace `casino`, classe `RouletteGameTests`), **E** = étape
E2E `E2eCasino`, **B** = banc à deux clients `duo-casino`. Les noms d'essais sont recopiés des sources.

| # | Exigence du cahier | Preuve | Wiki | À tester |
|---|---|---|---|---|
| 1 | 115 : le serveur tire le numéro puis envoie aux joueurs proches numéro, départ (âge) et graine | G `lesJoueursProchesRecoiventLaRoueSansOuvrirLeTapis`, `leTapisTaitLeNumeroTantQueLaRoueTourne` ; B | article `table-de-roulette` | CR-3 |
| 2 | 115 : la roue tourne et ralentit ; la bille en sens inverse, descend, touche un ou deux déflecteurs, tombe dans la case et suit la roue | J `leMouvementEstContinuEtLaBilleTourneALEnvers`, `laBilleToucheUnOuDeuxDeflecteurs` ; B (images) | article `table-de-roulette` | CR-2 |
| 3 | 115 : mouvement calculé à rebours, la bonne case quelle que soit la graine ; même lancer pour tous | J `laBilleFinitToujoursSurLeNumeroTirePourToutNumeroEtToutesLesGraines`, `deuxJeuxCalculentLeMemeMouvement` ; B (deux clients, mêmes âges) | article `table-de-roulette` | CR-3 |
| 4 | 115 : environ 12 s, réglable ; résultat au-dessus de la table, puis paiement | G `leTapisTaitLeNumeroTantQueLaRoueTourne` ; E « roulette : la bille se pose sur le 17 » ; B | article `table-de-roulette` | CR-2 |
| 5 | 115 : un joueur qui arrive pendant un lancer le reprend où il en est | G `leTapisTaitLeNumeroTantQueLaRoueTourne` (âge 100), `lesMisesSurviventALaSauvegarde` (lancer relu) | article `table-de-roulette` | CR-3 |
| 6 | 116 : table, roue et bille séparées, en OBJ, une seule texture, peu de polygones | `tools/casino/roulette_blender.py` ; B et captures du wiki (rendu en jeu) | article `table-de-roulette` | CR-1 |
| 7 | 116 : roue à l'origine sur son axe, case 0 vers l'avant ; ordre européen des cases | J `lOrdreEstCeluiDUneRouletteEuropeenne` ; captures de la roue à l'arrêt | article `table-de-roulette` | CR-1 |
| 8 | Section 8 : lancement réel avec au moins deux clients, la bille vue sur le même numéro | B `duo-casino` | | CR-3 |
| 9 | Décision C3 : le tapis ne montre le numéro qu'une fois la bille posée | G `leTapisTaitLeNumeroTantQueLaRoueTourne` ; E « la roue tourne, le tapis tait le numéro » | article `table-de-roulette` | CR-4 |
