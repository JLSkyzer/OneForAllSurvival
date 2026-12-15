# Lot P4 du policier : tableau de traçabilité (cahier → tâche → preuve → wiki → à tester)

Cahier : `docs/superpowers/specs/2026-11-08-metier-policier-design.md`, features 55 et 57, §3, §7, §8. Plan :
`docs/superpowers/plans/2026-12-16-lot-policier-4.md`. Statut : à remplir à la livraison (colonne « Fait »).

Dépendances (§3), vérifiées dans `main` (`e693c720`) le 16/12 : hémorragie `BleedingService` (M4), état à terre et registre
caché `AssaultTraces` (M2), `StethoscopeService` (M2), dossier médical `MedicalRecords` (M3).

Wiki : article `enquete-sang` (« Suivre le sang d'un blessé ») et `constat-agression` (« Faire établir un constat »), chapitre
Policier ; à tester : section « Police (lot P4) » de `docs/a-tester-par-killian.md`.

| # | Exigence du cahier | Tâche | Preuve | Wiki | À tester | Fait |
|---|---|---|---|---|---|---|
| 1 | 55 : un joueur qui saigne laisse des taches de sang invisibles, par position avec l'heure | 3 | `BloodStainsGameTests.unSaignementLaisseDesTaches`, `StainRulesTest` | enquete-sang | P4-1 | |
| 2 | 55 : les taches s'effacent après un délai sur le temps du monde (deux sessions au départ) | 3 | `StainRulesTest.perime`, `BloodStainsGameTests.uneTachePerimeeSEfface` | enquete-sang | P4-1 | |
| 3 | 55 : la lampe UV (batterie FE, établi d'ingénieur) révèle les taches dans un rayon de 12 blocs | 4 | `UvLampGameTests.reveleDansLeRayon`, recette hors tag de métier (test de recette) | enquete-sang | P4-2 | |
| 4 | 55 : pour celui qui la tient seulement | 4 | `UvLampGameTests.seulLePorteurVoit` | enquete-sang | P4-2 | |
| 5 | 55 : le policier prélève une tache avec un écouvillon | 5 | `EchantillonGameTests.leSaisitUneFois` | enquete-sang | P4-3 | |
| 6 | 55 : l'échantillon indique l'heure approximative, jamais un nom ni un groupe sanguin | 5 | `BloodSampleTest.sansNom`, `EchantillonGameTests.aucunNom` | enquete-sang | P4-3 | |
| 7 | 55 : la trace sert à suivre un blessé de tache en tache | 3, 4 | banc `duo-enquete` (piste de plusieurs taches vue par le policier) | enquete-sang | P4-2 | |
| 8 | 55 : faire le lien avec une personne passe par l'enquête (dossier médical par réquisition) | 6 | banc `duo-enquete` : le constat n'a que nature, objet, lieu, heure | constat-agression | P4-5 | |
| 9 | 55/§4 : prélever est réservé au policier ; message clair aux autres ; équipe contourne | 5 | `EchantillonGameTests.unCivilNePreleve`, à terre / menotté refusés | enquete-sang | P4-3 | |
| 10 | 55/§4 : chaque prélèvement s'inscrit au journal | 5 | `EchantillonGameTests.leJournalNoteLePrelevement` | enquete-sang | P4-3 | |
| 11 | 56 (rappel) : l'échantillon se scelle dans un sac de preuves | 5 | `EchantillonGameTests.seScelleEnSac` | enquete-sang | P4-3 | |
| 12 | 57 : quand un joueur en met un autre à terre, trace cachée : victime, agresseur, objet, lieu, heure | (M2, existant) | `ATerreGameTests` (M2) ; relu et complété par le constat | constat-agression | P4-5 | |
| 13 | 57 : le stéthoscope indique la nature : tranchante, contondante, projectile, chute, brûlure, électricité | 1, 2 | `NatureRulesTest`, `StethoscopeNatureGameTests` | constat-agression | P4-4 | |
| 14 | 57 : par réquisition au médecin, un constat : nature, objet, lieu, heure | 6 | `ConstatGameTests.contenu`, `AssaultReportTest` | constat-agression | P4-5 | |
| 15 | 57 : remis sous forme d'objet | 6 | `ConstatGameTests.remisEnObjet` | constat-agression | P4-5 | |
| 16 | 57 : s'inscrit au dossier médical | 6 | `ConstatGameTests.inscritAuDossier` | constat-agression | P4-5 | |
| 17 | 57 : le nom de l'agresseur n'y figure jamais | 6 | `ConstatGameTests.jamaisLeNomDeLAgresseur` (nom unique cherché dans tous les textes), `AssaultReportTest` | constat-agression | P4-5 | |
| 18 | 57 : seule l'équipe lit l'agresseur, par commande | (M2, existant) | `ATerreGameTests.seulLEquipeLitLesTraces` ; non régression rejouée | constat-agression | P4-6 | |
| 19 | 57 : un joueur achevé à terre laisse une seconde trace ; le constat dit « mis à terre » ou « achevé à terre » | 6 | `ConstatGameTests.distingueAcheve` | constat-agression | P4-5 | |
| 20 | §7 : « un constat ne contient jamais le nom de l'agresseur » (GameTest) | 6 | idem ligne 17 | | | |
| 21 | §7 : scénario d'acceptation de l'enquête, deux clients : agression avec saignement, taches à la lampe UV, prélèvement, réquisition du constat, aucun nom livré | 8 | banc `duo-enquete` (bilan des messages) + étape E2E « police » seule | tout l'article | P4-1 à P4-5 | |
| 22 | Échec : « un mécanisme qui désigne le coupable » | 1 à 6 | ligne 17 + recherche de nom dans les captures du banc | | | |
| 23 | Échec : « un policier qui peut agir sur n'importe qui sans que cela se voie » | 5, 6 | prélèvement journalisé (ligne 10) ; constat au dossier de la victime (ligne 16) | | | |
| 24 | §3 : registres plafonnés (taches) ; traces sur le temps du monde | 3 | `StainRulesTest.plafond`, relecture NBT | | | |
| 25 | §3 : durées, seuils, listes en données et config | 1, 3, 4 | tags de dégâts et d'objets, `PoliceConfig`/`MedicalConfig` | | | |
| 26 | §4 : décision de Killian du 11/11, pas de groupe sanguin | 5, 6 | lignes 6 et 17 | | | |
| 27 | Visuels finaux (lampe, écouvillon, échantillon, constat) | 4, 5, 6 | captures regardées | enquete-sang | | |
