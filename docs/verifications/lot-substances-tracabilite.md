# Traçabilité du cahier « tabac, alcool et drogues »

Une ligne par exigence du cahier `2026-11-11-substances-design.md`. Essais : JU = JUnit, GT = GameTest (espace
`substances`), E2E = étape de bout en bout, B2 = banc à deux vrais clients. Wiki : fiche du chapitre « Substances ».
« Point » : entrée de `docs/a-tester-par-killian.md`.

| # | Exigence | Lot | Essai | Wiki | Point |
|---|---|---|---|---|---|
| 129a | Tabac sauvage en plaine et savane, herbe-songe près des rivières | S1 | GT PlantesGameTests.lesPlantsSauvagesSontInscritsDansLeursBiomes (la pousse dans un monde neuf n'est pas jouée) | 129 | SU-1 |
| 129b | Champignon des ruines : pâle, à l'ombre, près des ruines, replantable dans le noir | S1 | GT TabacGameTests.leChampignonNePousseQuALOmbre | 129 | SU-2 |
| 129c | Graines à la récolte, culture comme le blé, par tout le monde, sous la serre | S1 | GT PlantesGameTests.uneCultureMureRendFeuillesEtGraines | 129 | SU-1 |
| 129d | Graines dans l'herbe : 1/20 et 1/50, réglables, modificateur global | S1 | GT PlantesGameTests.lesGrainesTombentAuxChancesReglees, laGrandeHerbeNeTireQuUneFois | 129 | SU-1 |
| 129e | Poudre d'os : plant sauvage 1/15 et 1/40 ; récolte comme une culture mûre | S1 | GT PlantesGameTests.unPlantSauvageDonneFeuillesEtGraines, laPoudreDOsFaitParfoisPousserUnPlantSauvage | 129 | SU-1 |
| 129f | Le champignon ne vient ni de l'herbe ni de la poudre d'os | S1 | GT (mêmes essais : seuls tabac et herbe-songe sortent) | 129 | SU-2 |
| 130a | Séchage au four (lent) ou au séchoir (rapide) | S1 | GT PlantesGameTests.lesFeuillesSeSechentAuFourEtAuSechoir | 130 | SU-3 |
| 130b | Une feuille fraîche ne se fume pas | S1 | GT TabacGameTests.laPipeSeChargeEtDonneHuitBouffees | 130 | SU-3 |
| 131a | Cigarette 1 tabac + 1 papier, 5 bouffées | S1 | GT TabacGameTests.laCigaretteDonneCinqBouffees | 131 | SU-4 |
| 131b | Cigare 3 tabacs, 12 bouffées | S1 | GT TabacGameTests.leCigareDonneDouzeBouffees | 131 | SU-4 |
| 131c | Pipe en bois, chargée de l'autre main, 8 bouffées | S1 | GT TabacGameTests.laPipeSeChargeEtDonneHuitBouffees | 131 | SU-5 |
| 131d | Tabac à chicha 2 tabacs + 1 sucre | S1 | GT PlantesGameTests.leTabacAChichaSeFaitALaTableEtPorteSonEtiquette | 131 | SU-3 |
| 131e | Aspirer au clic maintenu, nuage au relâcher ; consomption seule | S1 | GT cigare ; B2 duo-substances-fumee | 131 | SU-4 |
| 131f | Allumer au briquet ou près d'un feu | S1 | GT TabacGameTests.laCigaretteDonneCinqBouffees | 131 | SU-4 |
| 131g | Détente sans effet de jeu ; excès = nausée commune | S1 | socle chicha (SmokingExcess) | 131 | SU-4 |
| 131h | Mégot après une cigarette | S1 | GT TabacGameTests.laCigaretteDonneCinqBouffees | 131 | SU-4 |
| 132a | Ivresse 0 à 5, −1 palier toutes les 2 minutes | S2 | JU SubstanceRulesTest ; GT BoissonsGameTests.lIvresseMonteParPaliersEtNeBlesseJamais, leCafeOteUnPalierEtLeTempsAussi | 132 | SU-6 |
| 132b | Effets par palier (bords troubles, marche qui tangue, nausée, malaise) | S2 | GT ; B2 duo-substances-ivresse ; captures par palier | 132 | SU-6 |
| 132c | Aucun dégât ; lait remet à zéro ; café −1 palier ; grains de café sur l'île | S2 | GT | 132 | SU-7 |
| 132d | Un joueur ivre se voit (palier 3 et plus) | S2 | B2 duo-substances-ivresse | 132 | SU-6 |
| 133a | Tonneau : bière, cidre, vin de baies, moût de canne ; tout le monde brasse | S2 | GT | 133 | SU-8 |
| 133b | Alambic chauffé (feu ou charbon) : rhum, eau-de-vie, +2 | S2 | GT ; B2 | 133 | SU-9 |
| 133c | Bouteille de 4 verres, bus un par un | S2 | GT | 133 | SU-8 |
| 134a | Roulé 4 bouffées ; gâteau, effet après 1 min et double durée | S3 | GT | 134 | SU-10 |
| 134b | 3 minutes : couleurs, lenteur, faim, sons étouffés ; prolonge jusqu'à 10 min ; excès | S3 | GT ; B2 ; capture | 134 | SU-10 |
| 135a | Labo (verre, chaudron, fer) ; 3 champignons séchés + poudre + sucre, 5 min, 4 doses | S3 | GT | 135 | SU-11 |
| 135b | Fumée verdâtre visible de loin | S3 | B2 ; capture à 30 blocs | 135 | SU-11 |
| 135c | Sniffer : montée 60 s, descente 3 min | S3 | JU DustRules ; GT | 135 | SU-12 |
| 135d | Seconde dose : rien pendant la montée, descente +3 min pendant la descente | S3 | JU DustRules ; GT | 135 | SU-12 |
| 135e | Aucune dose ne tue ni ne met à terre | S3 | GT | 135 | SU-12 |
| 136 | Aucune loi codée ; fouille et contravention marchent sur ces objets | S4 | Aucun essai propre : la fouille et la contravention du lot police portent sur tout objet | 136 | SU-13 |
| 137a | Éthylotest et test salivaire à l'établi de policier, policier seul, à 2 blocs | S4 | GT ; B2 duo-substances-police | 137 | SU-13 |
| 137b | Demande, refus possible (journal + casier) ; menotté ne refuse pas | S4 | GT ; B2 | 137 | SU-13 |
| 137c | Procès-verbal joint au casier ; jamais de faux positif ; 1 heure | S4 | GT | 137 | SU-14 |
| 138a | Charbon actif à la paillasse, médecin seul | S4 | GT | 138 | SU-15 |
| 138b | Remet l'ivresse à zéro, coupe la descente, arrête l'herbe-songe ; pas préventif ; dossier | S4 | GT ; B2 | 138 | SU-15 |
| §3 | Effets de statut affichés, levés par le lait ; effets d'écran chez le seul concerné | S2, S3 | GT ; B2 | — | SU-6 |
| §3 | Consommation de la dernière heure gardée, rien au-delà | S4 | GT | 137 | SU-14 |
| §3 | Recettes en données JSON | S1 à S3 | GT (recettes chargées) | — | — |
