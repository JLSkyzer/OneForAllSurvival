# Lot C de l'agriculteur : tableau de traçabilité (cahier → tâche → preuve)

Cahier : `docs/superpowers/specs/archive/2026-11-08-metier-agriculteur-design.md` (§3, §4, §5 feature 29, §7, §8). Plan :
`docs/superpowers/plans/archive/2026-12-16-lot-agriculteur-c.md`. Une case vide à la fin = lot non terminé. Les noms de tests sont
ceux du code livré : `CaveGameTests` et `MeuleGameTests` (GameTests, `src/devcontent`, espace `agric`), `CellarRulesTest`
(JUnit), E2E = étape « cave » (`E2eCave`), banc = mode `duo-cave` de `TelephoneShots`. « Wiki » = article « La cave :
fermentation et affinage » du chapitre Agriculteur ; « À tester » = section « Agriculteur (lot C) » de
`docs/a-tester-par-killian.md`.

## Feature 29 : ce que ça fait

| # | Exigence du cahier | Tâche | Preuve | Wiki | À tester |
|---|---|---|---|---|---|
| T1 | Le tonneau est un bloc non électrique | 2 | `CaveGameTests.uneFermentationVaJusquAuBout` (aucune source de courant, aucune boucle de travail : le bloc n'a pas de capacité d'énergie) | « Il travaille seul » | tonneau |
| T2 | On y place les ingrédients, on le ferme, il travaille pendant la durée fixée par la recette | 2 | `CaveGameTests.uneFermentationVaJusquAuBout` ; E2E cave ; banc `duo-cave` | « Charge le tonneau » | tonneau |
| T3 | Type de recette dédié, en JSON | 1 | `CellarRulesTest.laFormeDUneRecetteSeVerifie` ; `CaveGameTests.toutesLesRecettesDeDepartVontJusquAuProduit` (7 recettes lues et jouées) | « Charge le tonneau » | recettes |
| T4 | On ne peut pas l'ouvrir sans interrompre le travail | 2 | `CaveGameTests.unClicNInterrompPasMaisSouleverLeCouvercleRendTout` (menu lu, travail intact) ; E2E cave ; banc `duo-cave` | « Il travaille seul » | tonneau |
| T5 | L'interruption rend les ingrédients | 2 | `CaveGameTests.unClicNInterrompPasMaisSouleverLeCouvercleRendTout` ; banc `duo-cave` | « Il travaille seul » | tonneau |
| T6 | Recette : baies sucrées + eau → vin de baies (péremption lente) | 4 | `CaveGameTests.toutesLesRecettesDeDepartVontJusquAuProduit` ; `CaveGameTests.lesProduitsSuiventLesTagsDePeremption` | tableau des produits | recettes |
| T7 | Recette : cidre de Farmer's Delight → vinaigre (aucune péremption) | 4 | `toutesLesRecettesDeDepartVontJusquAuProduit` (avec le pack) ; `lesProduitsSuiventLesTagsDePeremption` | tableau des produits | recettes |
| T8 | Recette : chou de Farmer's Delight + sel → choucroute (aucune) | 4 | `toutesLesRecettesDeDepartVontJusquAuProduit` (avec le pack) ; `lesProduitsSuiventLesTagsDePeremption` | tableau des produits | recettes |
| T9 | Recette : légumes + vinaigre + sel → légumes en saumure (aucune) | 4 | `toutesLesRecettesDeDepartVontJusquAuProduit` ; `lesProduitsSuiventLesTagsDePeremption` | tableau des produits | recettes |
| T10 | Recette : lait (seau ou bouteille FD) + sel → caillé (péremption normale) | 4 | `toutesLesRecettesDeDepartVontJusquAuProduit` (bouteille : avec le pack) ; `lesProduitsSuiventLesTagsDePeremption` ; E2E cave (seau) | tableau des produits | recettes |
| T11 | Un vin oublié longtemps après la fin devient du vinaigre, rien n'est perdu | 2 | `CellarRulesTest.leVinOublieAuSeuil` ; `CaveGameTests.unVinOublieDevientDuVinaigre` (4 vins → 4 vinaigres au tick 72 000 exactement) | « Vin oublié » (tableau) | vin oublié |
| T12 | Le caillé passe dans une presse à fromage, qui donne une meule | 2 | `CaveGameTests.laPresseDonneUneMeuleJeune` ; E2E cave ; banc `duo-cave` | « La presse à fromage » | fromage |
| T13 | Posée, la meule vieillit : jeune, affinée, vieille | 3 | `CellarRulesTest.lesTroisEtages` ; `MeuleGameTests.laMeuleVieillitEtChangeDEtage` ; E2E cave ; banc `duo-cave` | « Pose la meule » | fromage |
| T14 | La meule se découpe au couteau de Farmer's Delight en portions, comme ses plats posés | 3 | `MeuleGameTests.laMeuleSeDecoupeAuCouteauParToutLeMonde` (couteau FD) ; E2E cave ; banc `duo-cave` | « Découpe-la » | fromage |
| T15 | L'affinage avance deux fois plus vite dans un endroit sombre (lumière ≤ 7, seuil réglable) | 3 | `CellarRulesTest.lAgeDoubleDansLeSombre`, `sombreSeulementSiBlocEtCielSontBas` ; `MeuleGameTests.laCaveVieillitDeuxFoisPlusVite`, `uneMeuleLumineuseNeVieillitPasPlusVite` ; réglage `darkLightMax` | « Pose la meule » | cave sombre |
| T16 | La cave n'a ni bloc ni structure dédiés (la lumière suffit) | 3 | `MeuleGameTests.laCaveVieillitDeuxFoisPlusVite` (cinq blocs de pierre autour, rien d'autre) | « Pose la meule » | cave sombre |
| T17 | Le sel du dessalinisateur porte le tag `forge:salt` (deuxième débouché) | 4 | `CaveGameTests.leSelEtLaCaveSontCommunsEtLesRecettesOrdinairesIntactes` (le sel du mod est dans le tag et la recette de caillé l'accepte) | tableau des produits | recettes |

## §4 et §3 : actions réservées, établi, intégration

| # | Exigence | Tâche | Preuve | Wiki | À tester |
|---|---|---|---|---|---|
| R1 | Lancer une fermentation : réservé à l'Agriculteur (message clair, contournement de l'équipe) | 2 | `CaveGameTests.unCitoyenNeLanceRienEtLEquipeContourne` ; E2E cave ; banc `duo-cave` | « Charge le tonneau » | refus |
| R2 | Lancer une mise en affinage (pressage) : réservé à l'Agriculteur | 2 | `CaveGameTests.unCitoyenNeLanceRienEtLEquipeContourne` (presse) | « La presse à fromage » | refus |
| R3 | Retirer un produit fini : ouvert à tous | 2 | `CaveGameTests.uneFermentationVaJusquAuBout` (le citoyen reprend le vin) ; banc `duo-cave` | « Reprends le produit » | retrait |
| R4 | Manger : ouvert à tous | 3 | `MeuleGameTests.laMeuleSeDecoupeAuCouteauParToutLeMonde` (un citoyen coupe puis mange sa portion) ; banc `duo-cave` (le vin bu) | « Découpe-la » | retrait |
| R5 | Le tonneau et la presse se fabriquent à l'établi d'agriculteur, pas à la table | 2 | `CaveGameTests.lesDonneesDeLaCaveSontCoherentes` | recettes de fabrication | fabrication |
| R6 | Recettes, durées, listes portées par des données | 1, 4 | `CellarRulesTest`, `toutesLesRecettesDeDepartVontJusquAuProduit` ; réglages `CellarConfig` | « Pour le staff » | — |
| R7 | Produits rattachés aux tags du lot 3, pas de péremption parallèle | 4 | `CaveGameTests.lesProduitsSuiventLesTagsDePeremption` | tableau des produits | péremption |
| R8 | Durées sur le temps du monde : avancent zones déchargées comprises, s'arrêtent serveur éteint | 2, 3 | `CaveGameTests.laFermentationAvanceHorsChargementEtSeTermineSeule` ; `MeuleGameTests.lAgeTraverseUnDechargementEtLObjet` ; E2E cave (relance) | « Il travaille seul » | hors ligne |
| R9 | Textes en français, fichier anglais de repli | 2, 5 | `CaveGameTests.chaqueCleDeLaCavePorteSaTraduction` | — | — |
| R10 | Ingrédient avarié refusé (pas de « lavage » d'une denrée) | 2 | `CaveGameTests.lesFacesDeLaCaveEtLesRefusDeDonnees` | « Charge le tonneau » | — |

## §7 Vérification

| # | Exigence | Tâche | Preuve | Wiki | À tester |
|---|---|---|---|---|---|
| V1 | Lancement réel à chaque lot | 7 | étape E2E « cave » seule + relance ; banc `duo-cave` | — | — |
| V2 | GameTest : un vin oublié devient du vinaigre | 2 | `CaveGameTests.unVinOublieDevientDuVinaigre` | tableau des produits | vin oublié |
| V3 | Compatibilité Farmer's Delight : cidre, chou, bouteille de lait, couteau | 4, 3 | `toutesLesRecettesDeDepartVontJusquAuProduit` et `laMeuleSeDecoupeAuCouteauParToutLeMonde` (lancés avec le pack) | tableau des produits | recettes |
| V4 | Compatibilité Create : entonnoir / trémie sur le tonneau (la capacité d'objets) | 2 | `CaveGameTests.laTremieDeposeEtRetire` (trémie vanilla, dépôt et retrait) ; déployeur et entonnoir Create : non prouvés | — | — |

## « Ce qui serait un échec, même si tout fonctionne »

| # | Échec du cahier | Tâche | Preuve | Wiki | À tester |
|---|---|---|---|---|---|
| E1 | Un stock qui disparaît pendant que son propriétaire est absent | 2, 3 | `CaveGameTests.unVinOublieDevientDuVinaigre` (même quantité) ; `laFermentationAvanceHorsChargementEtSeTermineSeule` ; `casserUnTonneauQuiTravailleRendTout` ; `MeuleGameTests.casserUneMeuleNeDupliqueRien` | « Il travaille seul » | hors ligne |
| E2 | Un citoyen empêché de se nourrir | 2, 3 | R3, R4 ; `CaveGameTests.leSelEtLaCaveSontCommunsEtLesRecettesOrdinairesIntactes` (le baril, le pain et le gâteau restent à la table) | « Reprends le produit » | retrait |
| E3 | Une mécanique qui devient une corvée (pas d'entretien, un seul geste pour lancer, rien à remplir) | 2 | `CaveGameTests.uneFermentationVaJusquAuBout` (après « Fermer le tonneau », aucun geste jusqu'à la reprise) | « Il travaille seul » | tonneau |
| E4 | Une serre qui ressemble à une ferme industrielle | — | hors lot (lot D) | — | — |

## Décisions de l'agent (à relire par Killian)

D1 le pressage est la « mise en affinage » réservée ; poser une meule est ouvert. D2 un clic sur un tonneau qui travaille
ouvre un écran de lecture, l'interruption demande le bouton « Soulever le couvercle » (ouvert à tous). D3 durées de départ
(vin 2 jours du monde, vinaigre/choucroute/saumure 1 jour, caillé 6 000 ticks, pressage 6 000 ticks ; jeune < 1 jour,
vieille ≥ 4 jours d'affinage). D4 le vin oublié tourne 3 jours du monde après la fin. D5 sombre = lumière de bloc et de
ciel bruts ≤ 7 (le plein air ne l'est jamais, même la nuit). D6 le tonneau n'est pas crédité aux quêtes de conserve.
D7 pas de montée de protocole.
