# Lot P4 du policier : tableau de traçabilité (cahier → tâche → preuve → wiki → à tester)

Cahier : `docs/superpowers/specs/archive/2026-11-08-metier-policier-design.md`, features 55 et 57, §3, §7, §8. Plan :
`docs/superpowers/plans/archive/2026-12-16-lot-policier-4.md`. Statut : à remplir à la livraison (colonne « Fait »).

Dépendances (§3), vérifiées dans `main` (`e693c720`) le 16/12 : hémorragie `BleedingService` (M4), état à terre et registre
caché `AssaultTraces` (M2), `StethoscopeService` (M2), dossier médical `MedicalRecords` (M3).

Wiki : article `enquete-sang` (« Suivre le sang d'un blessé ») et `constat-agression` (« Faire établir un constat »), chapitre
Policier ; à tester : section « Police (lot P4) » de `docs/a-tester-par-killian.md`.

| # | Exigence du cahier | Tâche | Preuve | Wiki | À tester | Fait |
|---|---|---|---|---|---|---|
| 1 | 55 : un joueur qui saigne laisse des taches de sang invisibles, par position avec l'heure | 3 | `PreuvesSangGameTests.unSaignementLaisseDesTaches`, `sousGarrotOuATerreAucuneTache` ; `BloodStainsTest` | enquete-sang | P4-1 | Oui (GameTest) |
| 2 | 55 : les taches s'effacent après un délai sur le temps du monde | 3 | `StainRulesTest.perime`, `PreuvesSangGameTests.uneTachePerimeeNEstPlusLue`, `BloodStainsTest.uneTachePerimeeNEstPlusRendue` | enquete-sang | P4-1 | Oui |
| 3 | 55 : la lampe UV (batterie FE, établi d'ingénieur) révèle les taches dans un rayon de 12 blocs | 4 | `PreuvesSangGameTests.laLampeMontreLesTachesAuSeulPorteur`, `horsDuRayonOuLampeVideRien`, `laLampeConsommeALaSeconde` ; recette `uv_lamp.json` conditionnée à Create : relue, pas d'essai de recette | enquete-sang | P4-2 | Oui, sauf recette (non jouée) |
| 4 | 55 : pour celui qui la tient seulement | 4 | `PreuvesSangGameTests.laLampeMontreLesTachesAuSeulPorteur` | enquete-sang | P4-2 | Oui |
| 5 | 55 : le policier prélève une tache avec un écouvillon | 5 | `PreuvesSangGameTests.lePolicierPreleveUneFoisSansNom` | enquete-sang | P4-3 | Oui |
| 6 | 55 : l'échantillon indique l'heure approximative, jamais un nom ni un groupe sanguin | 5 | `PreuvesSangGameTests.lePolicierPreleveUneFoisSansNom` (heure arrondie, texte sans nom ni uuid) ; étape E2E : échantillon sans nom (non jouée) | enquete-sang | P4-3 | Oui (GameTest) ; E2E à rejouer |
| 7 | 55 : la trace sert à suivre un blessé de tache en tache | 3, 4 | banc `duo-enquete` (piste vue par le policier) : joué le 16/12, TOUT PASSE aux deux clients (3e essai ; 1re et 2e : sol non chargé, joueur renvoyé « Voler », lampe lue à la main gauche) | enquete-sang | P4-2 | Banc joué, passé (16/12) |
| 8 | 55 : faire le lien avec une personne passe par l'enquête (dossier médical par réquisition) | 6 | banc `duo-enquete` : le constat n'a que nature, objet, lieu, heure ; `AssaultReportsTest.leConstatNeContientJamaisLAgresseur` | constat-agression | P4-5 | GameTest oui ; banc joué, passé (16/12) |
| 9 | 55/§4 : prélever est réservé au policier ; message clair aux autres ; équipe contourne | 5 | `PreuvesSangGameTests.unCivilSansLampeOuAterreNePreleveRien` (civil, policier à terre refusés) ; contournement équipe : non essayé séparément | enquete-sang | P4-3 | Oui, sauf équipe |
| 10 | 55/§4 : chaque prélèvement s'inscrit au journal | 5 | `PreuvesSangGameTests.lePolicierPreleveUneFoisSansNom` (action SAMPLE) | enquete-sang | P4-3 | Oui |
| 11 | 56 (rappel) : l'échantillon se scelle dans un sac de preuves | 5 | `PreuvesSangGameTests.lEchantillonSeScelleEnSacDePreuves` | enquete-sang | P4-3 | Oui |
| 12 | 57 : quand un joueur en met un autre à terre, trace cachée : victime, agresseur, objet, lieu, heure | (M2, existant) | `ATerreGameTests` (M2) ; relu et complété par le constat | constat-agression | P4-5 | Existant |
| 13 | 57 : le stéthoscope indique la nature : tranchante, contondante, projectile, chute, brûlure, électricité | 1, 2 | `NatureRulesTest`, `LastBlowTest`, `DiagnosisPacketTest.laNatureDuDernierCoupSeRelit`, `StethoscopeNatureGameTests` (épée, poing, chute, taser, brûlure, citoyen sans lecture) | constat-agression | P4-4 | Oui (JUnit + 5 GameTests) |
| 14 | 57 : par réquisition au médecin, un constat : nature, objet, lieu, heure | 6 | `ConstatGameTests.leConstatDitLaNatureLObjetLeLieuEtLHeure`, `AssaultReportsTest` | constat-agression | P4-5 | Oui |
| 15 | 57 : remis sous forme d'objet | 6 | `ConstatGameTests.leConstatDitLaNatureLObjetLeLieuEtLHeure` (objet remis) | constat-agression | P4-5 | Oui |
| 16 | 57 : s'inscrit au dossier médical | 6 | `ConstatGameTests.inscritAuDossierEtDistingueAcheve` | constat-agression | P4-5 | Oui |
| 17 | 57 : le nom de l'agresseur n'y figure jamais | 6 | `ConstatGameTests.jamaisLeNomDeLAgresseur` (recherche du pseudo : aucune occurrence), `AssaultReportsTest.leConstatNeContientJamaisLAgresseur` | constat-agression | P4-5 | Oui |
| 18 | 57 : seule l'équipe lit l'agresseur, par commande | (M2, existant) | `AcheverGameTests.seulLEquipeLitLesTraces` : non-régression : `AssaultTraces` et la commande `/medical traces` ne sont pas touchés par le lot (`git show --stat`), essai non rejoué (file du verrou) | constat-agression | P4-6 | Non rejoué (code non touché) |
| 19 | 57 : un joueur achevé à terre laisse une seconde trace ; le constat dit « mis à terre » ou « achevé à terre » | 6 | `ConstatGameTests.inscritAuDossierEtDistingueAcheve`, `AssaultReportsTest.misATerreAvantAcheve` | constat-agression | P4-5 | Oui |
| 20 | §7 : « un constat ne contient jamais le nom de l'agresseur » (GameTest) | 6 | idem ligne 17 | constat-agression | P4-5 | Oui |
| 21 | §7 : scénario d'acceptation de l'enquête, deux clients | 8 | banc `duo-enquete` joué le 16/12 (TOUT PASSE) + étape E2E « police » seule (voir `lot-p5.md`, E2E complet) | tout l'article | P4-1 à P4-5 | Banc joué, passé (16/12) |
| 22 | Échec : « un mécanisme qui désigne le coupable » | 1 à 6 | ligne 17 ; recherche de nom dans les textes du banc (joué le 16/12) | constat-agression | P4-6 | GameTest oui ; banc joué, passé (16/12) |
| 23 | Échec : « un policier qui peut agir sur n'importe qui sans que cela se voie » | 5, 6 | prélèvement journalisé (ligne 10) ; constat au dossier de la victime (ligne 16) | enquete-sang | P4-3 | Oui |
| 24 | §3 : registres plafonnés (taches) ; traces sur le temps du monde | 3 | `BloodStainsTest.lePlafondChasseLesPlusAnciennes`, `sauvegardeRelueEtSansAucunJoueur` | enquete-sang | P4-1 | Oui |
| 25 | §3 : durées, seuils, listes en données et config | 1, 3, 4 | tags de dégâts et d'objets, `PoliceConfig` (durée des taches, rayon, arrondi), `NatureRulesTest` | enquete-sang | P4-1 | Oui (lecture du code, pas de test dédié de la config) |
| 26 | §4 : décision de Killian du 11/11, pas de groupe sanguin | 5, 6 | lignes 6 et 17 | enquete-sang | P4-3 | Oui |
| 27 | Visuels finaux (lampe, écouvillon, échantillon, constat) | 4, 5, 6 | textures et modèles présents ; captures en jeu à la passe intégrée | enquete-sang | P4-2 | Textures présentes ; captures non faites |
