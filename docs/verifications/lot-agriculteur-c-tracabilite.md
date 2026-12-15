# Lot C de l'agriculteur : tableau de traçabilité (cahier → tâche → preuve)

Cahier : `docs/superpowers/specs/2026-11-08-metier-agriculteur-design.md` (§3, §4, §5 feature 29, §7, §8). Plan :
`docs/superpowers/plans/2026-12-16-lot-agriculteur-c.md`. Une case vide à la fin = lot non terminé. Les noms de tests sont
ceux du code livré ; « Wiki » = section du chapitre `wiki/data/agriculteur.json` ; « À tester » = ligne de
`docs/a-tester-par-killian.md` (section « Agriculteur (lot C) »).

## Feature 29 : ce que ça fait

| # | Exigence du cahier | Tâche | Preuve | Wiki | À tester |
|---|---|---|---|---|---|
| T1 | Le tonneau est un bloc non électrique | 2 | `CaveGameTests.leTonneauTravailleSansCourant` ; `FarmRegistryTest` | Cave : tonneau | tonneau |
| T2 | On y place les ingrédients, on le ferme, il travaille pendant la durée fixée par la recette | 2 | `CaveGameTests.uneFermentationVaJusquAuBout` ; banc `duo-cave` | Cave : tonneau | tonneau |
| T3 | Type de recette dédié, en JSON | 1 | `CellarRulesTest.laFormeDUneRecetteSeVerifie` ; `CaveGameTests.toutesLesRecettesDeDepartSontChargees` | Cave : recettes | recettes |
| T4 | On ne peut pas l'ouvrir sans interrompre le travail | 2 | `CaveGameTests.unClicSurUnTonneauQuiTravailleNInterrompt` ; banc `duo-cave` (écran de lecture) | Cave : interrompre | tonneau |
| T5 | L'interruption rend les ingrédients | 2 | `CaveGameTests.interrompreRendLesIngredients` ; banc `duo-cave` | Cave : interrompre | tonneau |
| T6 | Recette : baies sucrées + eau → vin de baies (péremption lente) | 4 | `CaveGameTests.leVinDeBaies` ; `PeremptionCaveGameTests.leVinPerimeLentement` | Cave : recettes | recettes |
| T7 | Recette : cidre de Farmer's Delight → vinaigre (aucune péremption) | 4 | `CaveGameTests.leVinaigreDuCidre` (pack) ; `PeremptionCaveGameTests.leVinaigreNePerimePas` | Cave : recettes | recettes |
| T8 | Recette : chou de Farmer's Delight + sel → choucroute (aucune) | 4 | `CaveGameTests.laChoucroute` (pack) | Cave : recettes | recettes |
| T9 | Recette : légumes + vinaigre + sel → légumes en saumure (aucune) | 4 | `CaveGameTests.lesLegumesEnSaumure` | Cave : recettes | recettes |
| T10 | Recette : lait (seau ou bouteille FD) + sel → caillé (péremption normale) | 4 | `CaveGameTests.leCailleDuSeauEtDeLaBouteille` (pack pour la bouteille) ; `PeremptionCaveGameTests.leCailleSeGardeNormalement` | Cave : recettes | recettes |
| T11 | Un vin oublié longtemps après la fin devient du vinaigre, rien n'est perdu | 2 | `CellarRulesTest.leVinOublieAuSeuil` ; `CaveGameTests.unVinOublieDevientDuVinaigre` ; banc/E2E (seuil abaissé) | Cave : vin oublié | vin oublié |
| T12 | Le caillé passe dans une presse à fromage, qui donne une meule | 2 | `CaveGameTests.laPresseDonneUneMeule` ; banc `duo-cave` | Cave : fromage | fromage |
| T13 | Posée, la meule vieillit : jeune, affinée, vieille | 3 | `CellarRulesTest.lesTroisEtages` ; `MeuleGameTests.laMeuleVieillitEtChangeDEtage` | Cave : fromage | fromage |
| T14 | La meule se découpe au couteau de Farmer's Delight en portions, comme ses plats posés | 3 | `MeuleGameTests.laMeuleSeDecoupeAuCouteau` (couteau FD, pack) ; banc `duo-cave` | Cave : fromage | fromage |
| T15 | L'affinage avance deux fois plus vite dans un endroit sombre et frais (lumière ≤ 7, seuil réglable) | 3 | `CellarRulesTest.lAgeDoubleDansLeSombre` ; `MeuleGameTests.laCaveVieillitDeuxFoisPlusVite` ; réglage `darkLightMax` | Cave : fromage | cave sombre |
| T16 | La cave n'a ni bloc ni structure dédiés (la lumière suffit) | 3 | `MeuleGameTests.laCaveVieillitDeuxFoisPlusVite` (aucun bloc posé autour) | Cave : fromage | cave sombre |
| T17 | Le sel vient du dessalinisateur (deuxième débouché) et porte le tag `forge:salt` | 4 | `CaveGameTests.laChoucroute` utilise le sel du mod ; `CaveGameTests.unSelDUnAutreModConvient` (tag) | Cave : sel | recettes |

## §4 et §3 : actions réservées, établi, intégration

| # | Exigence | Tâche | Preuve | Wiki | À tester |
|---|---|---|---|---|---|
| R1 | Lancer une fermentation : réservé à l'Agriculteur (message clair, contournement de l'équipe) | 2 | `CaveGameTests.unCitoyenNeLancePasUneFermentation` ; `...l'equipeContourne` ; banc `duo-cave` | Cave : qui peut | refus |
| R2 | Lancer une mise en affinage (pressage) : réservé à l'Agriculteur | 2 | `CaveGameTests.unCitoyenNePressePas` ; banc `duo-cave` | Cave : qui peut | refus |
| R3 | Retirer un produit fini : ouvert à tous | 2 | `CaveGameTests.toutLeMondeRetireUnProduitFini` ; banc `duo-cave` | Cave : qui peut | retrait |
| R4 | Manger : ouvert à tous (vin, choucroute, saumure, portions) | 3 | `MeuleGameTests.unCitoyenMangeUnePortion` ; banc `duo-cave` | Cave : qui peut | retrait |
| R5 | Le tonneau et la presse se fabriquent à l'établi d'agriculteur, pas à la table | 2 | `CaveGameTests.tonneauEtPresseSontALEtabli` (recettes retirées de la table, présentes à l'établi) | Cave : fabrication | fabrication |
| R6 | Recettes, durées, listes portées par des données | 1, 4 | `CellarRulesTest`, `CaveGameTests.toutesLesRecettesDeDepartVontJusquAuProduit` ; réglages `CellarConfig` | Cave : réglages | — |
| R7 | Produits rattachés aux tags du lot 3, pas de péremption parallèle | 4 | `PeremptionCaveGameTests` (vin lent, vinaigre / choucroute / saumure aucune, caillé normale, fromage lent) | Cave : péremption | péremption |
| R8 | Durées sur le temps du monde : avancent zones déchargées comprises, s'arrêtent serveur éteint | 2, 3 | `CaveGameTests.laFermentationAvanceHorsChargement` ; `MeuleGameTests.lAgeTraverseUnDechargement` ; E2E cave (relance) | Cave : le temps | hors ligne |
| R9 | Textes en français, fichier anglais de repli | 2, 5 | `CaveGameTests.chaqueClePorteSaTraduction` | — | — |
| R10 | Ingrédient avarié refusé (pas de « lavage » d'une denrée) | 2 | `CaveGameTests.uneDenreeAvarieeNEntrePas` | Cave : tonneau | — |

## §7 Vérification

| # | Exigence | Tâche | Preuve | Wiki | À tester |
|---|---|---|---|---|---|
| V1 | Lancement réel à chaque lot | 7 | étape E2E « cave » seule + relance ; banc `duo-cave` | — | — |
| V2 | GameTest : un vin oublié devient du vinaigre | 2 | `CaveGameTests.unVinOublieDevientDuVinaigre` | Cave : vin oublié | vin oublié |
| V3 | Compatibilité Farmer's Delight : cidre, chou, bouteille de lait, couteau | 4, 3 | tests marqués « pack » ci-dessus (`-PwithPack`) | Cave : recettes | recettes |
| V4 | Compatibilité Create : entonnoir / trémie sur le tonneau (la capacité d'objets) | 2 | `CaveGameTests.laTremieDeposeEtRetire` (trémie) ; déployeur et entonnoir Create : non prouvés (dit dans la vérification) | Cave : automatisation | — |

## « Ce qui serait un échec, même si tout fonctionne »

| # | Échec du cahier | Tâche | Preuve | Wiki | À tester |
|---|---|---|---|---|---|
| E1 | Un stock qui disparaît pendant que son propriétaire est absent (rien ne se perd hors ligne : ni la fermentation, ni le vin qui tourne, ni la meule) | 2, 3 | `CaveGameTests.unVinOublieDevientDuVinaigre` (même quantité) ; `...laFermentationAvanceHorsChargement` ; `MeuleGameTests.cetteMeuleNeSePerdPas` ; casse : `CaveGameTests.casserUnTonneauRendTout` | Cave : jamais perdu | hors ligne |
| E2 | Un citoyen empêché de se nourrir (il garde les produits finis, le fromage, la découpe, ses recettes ordinaires) | 2, 3 | R3, R4 ; `CaveGameTests.laCaveNeRetireRienAuxCitoyens` (une recette vanilla du citoyen est inchangée) | Cave : qui peut | retrait |
| E3 | Une mécanique qui devient une corvée (pas d'entretien, un seul geste pour lancer, rien à remplir) | 2 | conception : aucun entretien ; `CaveGameTests.uneFermentationNeDemandeAucunEntretien` (de la fermeture à la sortie, aucun geste) | Cave : tonneau | tonneau |
| E4 | Une serre qui ressemble à une ferme industrielle | — | hors lot (lot D) | — | — |

## Décisions de l'agent (à relire par Killian)

D1 le pressage est la « mise en affinage » réservée ; poser une meule est ouvert. D2 un clic sur un tonneau qui travaille
ouvre un écran de lecture, l'interruption demande le bouton « Soulever le couvercle ». D3 durées de départ
(vin 2 jours du monde, vinaigre/choucroute/saumure 1 jour, caillé 6 000 ticks, pressage 6 000 ticks ; jeune < 1 jour,
vieille ≥ 4 jours d'affinage). D4 le vin oublié tourne 3 jours du monde après la fin. D5 sombre = lumière de bloc et de
ciel bruts ≤ 7 (le plein air ne l'est jamais, même la nuit). D6 le tonneau n'est pas crédité aux quêtes de conserve.
D7 pas de montée de protocole.
