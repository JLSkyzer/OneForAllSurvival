# Lot P4 du policier : vérifications (16/12/2026)

Cahier : features 55 (traces de sang, lampe UV, échantillon) et 57 (nature au stéthoscope, constat d'agression).
Tableau cahier -> preuve : [`lot-p4-tracabilite.md`](lot-p4-tracabilite.md). Plan : `docs/superpowers/plans/archive/2026-12-16-lot-policier-4.md`.
Protocole réseau 34 (partagé avec P5 : garder la valeur commune au rebase).

## Prouvé (essais ciblés, aucun essai complet)

| Quoi | Résultat |
|---|---|
| Compilation (`compileJava`, `compileDevcontentJava`) avant puis après ajout du banc `duo-enquete` | verte (exit 0, avertissements de dépréciation habituels) |
| JUnit ciblés : `NatureRulesTest`, `LastBlowTest`, `DiagnosisPacketTest`, `AssaultReportsTest`, `StainRulesTest`, `BloodStainsTest` | verts |
| GameTests ciblés `StethoscopeNatureGameTests` | 5 sur 5 |
| GameTests ciblés `PreuvesSangGameTests` (taches, lampe, écouvillon, échantillon, sac) | 9 sur 9 |
| GameTests ciblés `ConstatGameTests` | 4 sur 4 ; recherche du pseudo de l'agresseur dans tous les textes du constat : aucune occurrence |
| Total des GameTests ciblés | 18 sur 18 |

## Non prouvé

- **Étape E2E P4 (`E2ePolice`, `E2ePoliceServeur`, monde `e2e-p4`, variable `E2E_POLICE_SEULE`)** : écrite et compilée, **jamais jouée**. A rejouer dans la passe intégrée.
- **Banc à deux clients `duo-enquete`** (`TelephoneShots`, bilan dans `TelephoneBilan`) : écrit, intégré, jamais joué. A rejouer dans la passe intégrée. La piste de plusieurs taches vue par le policier et l'absence de tout nom dans les textes reçus ne sont donc prouvées que par GameTests côté serveur.
- Recette de la lampe UV (conditionnée à Create) : lue, aucun essai de recette. Elle n'est pas réservée à l'établi d'ingénieur (décision de l'agent).
- Non-régression `AcheverGameTests.seulLEquipeLitLesTraces` (le test est dans `AcheverGameTests`, pas `ATerreGameTests`) : **non rejouée**. `AssaultTraces` et `/medical traces` ne figurent pas dans les fichiers modifiés par le lot (commit 828b1434), mais le ciblage d'un seul GameTest demande un espace de noms temporaire (leçon du 10/12, lot M4) et la file du verrou du jeu du mini PC comptait déjà une session en cours et deux en attente. A rejouer dans la passe complète.
- Contournement de l'équipe pour le prélèvement : non essayé à part.
- Visuels (lampe, écouvillon, échantillon, constat) : textures présentes, aucune capture regardée en jeu ; articles du wiki sans captures.
- Config (durées, rayon, arrondi) : lue dans le code, aucun test de la valeur par défaut.

## Décisions de l'agent

1. Réquisition = jeu de rôle ; le médecin décide d'établir le constat, aucun papier officiel ni commande.
2. Les taches ne portent aucun identifiant de joueur ; la lampe n'est pas réservée à un métier (seul le prélèvement l'est).
3. Le constat vaut pour la dernière mise à terre du patient ; pas de doublon au dossier, 30 s entre deux constats.
4. Nature « indéterminée » pour ce qui n'est pas classé (poison, magie, explosion).
5. Recette de la lampe conditionnée à Create.

## Pour rejouer (passe intégrée)

Etape E2E seule, sur le mini PC (le script `build/p4/e2e.cmd` n'est pas versionné ; il passe `-Monde e2e-p4 -Seul`, soit
`E2E_POLICE_SEULE=1`) : via `lancer-minecraft.ps1 -Machine minipc -Libelle "p4 étape" -Dossier C:\srv\projet\OneForAllSurvival-wt-p4`
puis `.\build\p4\e2e.cmd`. Banc : `tools\minecraft\deux-clients.ps1 -Mode duo-enquete -AvecPack` depuis le dossier du lot ; bilan
attendu : `en-pret`, `duo-protocole`, `en-fin`, `en-attente-fin-autre`. Prérequis : session Windows du mini PC déverrouillée
(`Get-Process LogonUI` absent).
