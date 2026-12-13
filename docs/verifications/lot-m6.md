# Lot M6 (médecin) : vérification

[Plan](../superpowers/plans/2026-12-10-lot-medecin-6.md).

## Preuves préalables (tâche 0)

Relevées le 13/12/2026 sur le code de `origin/main` ; Hospitals, Medical Remedies et First Aid non modifiés.

### Salle (tâches 1 à 4) : F1 à F5

| # | Fait cherché | Résultat | Relevé |
|---|---|---|---|
| F1 | Allongé sur `hospitals:hospital_bed` | **établi au vrai client** | Le bloc n'a ni `use` ni `getShape` propre : collision en **cube plein** (haut 1,0), alors que le modèle `hw004_bed_model` a son matelas à y = 9/16 et dépasse d'une case à l'opposé de son `facing` (tête de lit). La position du joueur reste sur le dessus du bloc (plus bas, il serait dans le cube) ; seul le dessin du client change : corps descendu de 0,35 sur le matelas, glissé de 0,45 vers la tête, ombre coupée (`LyingClient`). Vu de soi et d'un autre joueur |
| F2 | Soin lent par membre depuis le serveur | **établi** | `FirstAidBody.healTo` partie par partie, à la fin de chaque période ; essais `leReposGueritLesPartiesLentement` et `ilNeSoigneNiAuDelaDuMaxNiFractureNiInfection` |
| F3 | Raccourcir la convalescence sans `MobEffectEvent.Remove` | **établi** | `LivingEntity.forceAddEffect` remplace l'instance sans la retirer (ni fusion, ni événement de retrait), une fois par seconde ; essais `auLitLaConvalescencePasseDeuxFoisPlusVite` et `leLaitNeLEnlevePasAuLit` |
| F4 | Soin du sommeil de First Aid | **établi** | `serverconfig/firstaid-server.toml`, section « External Healing », clé `sleepHealPercentage` (0,07) ; appliqué par `ichttt.mods.firstaid.common.EventHandler.onSleepFinished(SleepFinishedTimeEvent)` (`javap -c`), qui appelle `PlayerDamageModel.sleepHeal` pour chaque joueur endormi assez longtemps ; sauté si le mod Morpheus est chargé. Aucun événement de soin n'est publié par First Aid (`api/event` n'a que `FirstAidLivingDamageEvent`) |
| F5 | Kit posé sans transfuser le porteur | **établi au vrai client** | Le clic sur la perche est annulé par `StationEvents` (des deux côtés) : `IVKitItem.use` (`IVKitRightclickedProcedure`) n'est pas appelé ; vrai clic avec une poche de sang dans l'inventaire : kit posé sur la perche, poche et vie inchangées |

Verdict F4 : le cahier veut que le sommeil ordinaire soigne moins. Le pack et le réglage de First Aid ne sont pas touchés :
le mod relève la vie des parties avant le soin (priorité la plus haute sur `SleepFinishedTimeEvent`) et n'en garde qu'une part
après (priorité la plus basse), `sleepHealFactor` 0,5 par défaut (effet : 3,5 % au lieu de 7 %).

## Salle : essais (tâches 1 à 4)

- JUnit : `WardRulesTest`, `BonusRulesTest`, `PerfusionRulesTest`, `ConvalescenceBedTest`. Mutation vue rouge (tâche 1) :
  soin sans le plafond du maximum (`leSoinNeDepasseJamaisLeMaximumEtNeBaisseJamais`).
- GameTests (24, ciblés sur les quatre classes) : `LitGameTests` 8, `LitConvalescenceGameTests` 5, `BonusGameTests` 5,
  `PerfusionGameTests` 6. **Rouges** avant branchement : 23 en échec (seul `horsDuLitRienNeChange` passe, comme attendu).
  **Verts** : 24 sur 24 sans le pack et avec le pack.
- Mutations vues rouges : décompte double hors du lit (`horsDuLitRienNeChange`, tâche 2) ; bonus de moniteur sans courant
  (`uneCoupureRetireLeBonusPasLeRepos`, tâche 3) ; kit rechargé à la reprise (`leMedecinReprendLeKitAvecLeTempsRestant`,
  tâche 4).
- Client (`runClient -PwithPack -PsoinShots=frames-salle -PsoinShotsSalle`, `SalleVisuels`) : repos, bonus, voyants,
  coupure, kit repris, en 1280 × 720 et 320 × 240.
- Les passes complètes restent à faire en fin de lot.
