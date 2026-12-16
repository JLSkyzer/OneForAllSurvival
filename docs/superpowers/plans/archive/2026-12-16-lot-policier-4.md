# Lot P4 du policier : traces de sang et constat d'agression, plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:executing-plans (exécution en ligne par l'auteur du lot). Cases à cocher.

**But :** une agression laisse des preuves sans livrer le coupable. Un joueur qui saigne laisse des **taches de sang**
invisibles ; la **lampe UV** les révèle à celui qui la tient ; le policier les **prélève** à l'**écouvillon** (échantillon
daté, jamais nommé) ; le **stéthoscope** donne la **nature** d'une blessure ; le médecin établit à la **réquisition** un
**constat d'agression** (nature, objet, lieu, heure, « mis à terre » ou « achevé à terre »), remis en objet et inscrit au
dossier médical. **Aucun nom d'agresseur ne sort jamais.**

**Architecture :** sous-paquet `police/evidence` (taches, lampe, écouvillon, échantillon) et pièces pures dans `medical`
(`WoundNature`, `LastBlow`) ; le constat réutilise le dossier médical (`RecordKind.ASSAULT`, papier lisible comme la
copie). Révélation des taches par particules envoyées au seul porteur (aucun rendu client, aucun paquet) ; seuls
changent le paquet de la fiche du stéthoscope et un paquet « constat » (protocole +1).

**Tech Stack :** Forge 47.4.28, Java 17, JUnit, GameTests, banc à deux clients, E2E sur serveur dédié.

**Spec :** [le métier de policier](../../specs/archive/2026-11-08-metier-policier-design.md), features **55** et **57** ; §3
(« traces de sang » dépend de l'hémorragie M4 ; « rapport d'agression » de l'état à terre 38, du stéthoscope 40, du
dossier 49 : **présents dans `main`**, vérifié le 16/12), §7 (scénario d'acceptation de l'enquête), §8.

## Global Constraints

- Jamais un nom d'agresseur dans une tache, un échantillon, un constat, un dossier, un paquet ou un journal lisible par un
  joueur ; seule `/medical traces` (niveau 2) le lit (déjà livré, M2). **Échec explicite du cahier.**
- Aucun groupe sanguin : l'échantillon donne une heure approximative, jamais un nom.
- Taches : temps du monde (cahier §3), durée par défaut 120 min (« deux sessions », décision de l'agent, réglable),
  registre plafonné.
- Lampe UV : objet à batterie FE de l'établi d'ingénieur (recette hors tag de métier), rayon 12 blocs, pour celui qui la
  tient seulement. Prélever, établir un constat : réservés (policier / médecin), refus clairs, équipe contourne.
- Tout paquet client revérifié côté serveur ; `fr_fr` et `en_us` à parité ; pas de jar, pas de film.

## Review Focus

1. Un constat ou un échantillon qui contiendrait un nom (victime masquée, agresseur) : essais sur les textes produits.
2. Un joueur qui saigne sous garrot ou à terre ne laisse pas de tache ; un saignement lent en laisse moins.
3. Taches expirées ou hors rayon jamais révélées ; lampe vide ou en main d'un autre : rien.
4. Constat forgé : patient absent, trop loin, sans trace, médecin à terre, faux joueur : refus, rien d'écrit.
5. Registre plafonné et relu après redémarrage (taches, mémoire du dernier coup).

## Tâches

### Tâche 0 : traçabilité et dépendances
- [x] Dépendances lues dans `main` : `BleedingService` (M4), `AssaultTraces` et `DownedService` (M2), `StethoscopeService`
  (M2), `MedicalRecords` (M3). Écrire `docs/verifications/lot-p4-tracabilite.md`. Commit `docs(p4): plan et traçabilité`.

### Tâche 1 : nature d'une blessure (pur, 57)
**Files :** `medical/WoundNature.java` (enum `SLASHING, BLUNT, PROJECTILE, FALL, BURN, ELECTRIC, UNKNOWN`),
`medical/NatureRules.java` (`WoundNature classify(Set<String> damageTags, boolean sharpItem)`), tags de dégâts
`data/oneforallsurvival/tags/damage_type/nature/*.json`, tag d'objet `sharp_weapons`.
- [ ] Essais JUnit `NatureRulesTest` : épée = tranchante, poing/bâton = contondante, flèche/trident = projectile,
  chute, feu/lave = brûlure, taser = électricité, magie = indéterminée. Commit.

### Tâche 2 : mémoire du dernier coup et stéthoscope (57)
**Files :** `medical/LastBlow.java` (nature + temps du monde, NBT persistant du joueur, expire à `lastBlowMinutes`),
branché sur `FirstAidLivingDamageEvent` (hors `wound_damage`) ; `Diagnosis`/`DiagnosisPacket`/écran : une ligne
« Dernière blessure : tranchante, il y a 3 min » pour le médecin seulement ; protocole +1.
- [ ] Essais : règle d'expiration (JUnit), GameTest `StethoscopeNatureGameTests` (coup d'épée puis fiche), citoyen ne la lit pas.

### Tâche 3 : taches de sang (55)
**Files :** `police/evidence/BloodStains.java` (`SavedData` : position du sol, temps du monde, drapeau prélevée ;
aucun identifiant de joueur, plafond `bloodStainMax`), `StainRules.java` (pur : péremption, rayon, fusion d'une case),
appel depuis `BleedingService.tick` (une tache par goutte, au sol, pas sous garrot).
- [ ] Essais JUnit (péremption, plafond, un saignement par case) ; GameTest : un joueur qui saigne laisse une tache, pas
  sous garrot, pas à terre. Commit.

### Tâche 4 : lampe UV (55)
**Files :** `police/evidence/UvLampItem.java` (batterie `ItemBattery`, drain `uvLampDrainPerSecond`, particules au seul
porteur, tache prélevée d'une autre teinte), recette, modèles et textures (`tools/gen_textures_p4.py`), config.
- [ ] GameTests : porteur voit, autre joueur non (compte de particules par destinataire), vide : rien, expirée : rien.

### Tâche 5 : écouvillon et échantillon (55)
**Files :** `SwabItem` (établi de police), `BloodSampleItem` (NBT : heure approximative arrondie, lieu prélevé),
`PoliceAction.SAMPLE`, journal ; tag `bench/police`.
- [ ] GameTests : civil refusé, policier à terre refusé, tache prélevée une fois, échantillon sans nom ni groupe,
  scellable dans un sac de preuves. Commit.

### Tâche 6 : constat d'agression (57)
**Files :** `RecordKind.ASSAULT`, `RecordText.assault`, `medical/record/AssaultReportItem.java`, paquet
`RecordPackets.GiveReport` + bouton « Constat » de l'écran du dossier, `RecordService.giveReport`.
- [ ] Essais : le constat distingue « mis à terre » et « achevé à terre » ; texte sans nom d'agresseur (agresseur de
  nom unique cherché dans tout le texte produit) ; ligne au dossier ; patient absent, loin, sans trace : refus. Commit.

### Tâche 7 : wiki, à tester, vérifications
- [ ] Article « Enquête » au chapitre Policier (captures réelles), `docs/a-tester-par-killian.md`,
  `docs/verifications/lot-p4.md`, `tasks/todo.md`, leçons. Relecture indépendante. Commit.

### Tâche 8 : étape E2E « police » seule et banc à deux clients `duo-enquete`
- [ ] Étape E2E police seule (taches, lampe, prélèvement, constat, relance). Banc : Robin (policier) et Dev2 (médecin
  puis victime) : agression avec saignement, taches vues à la lampe, prélèvement, réquisition du constat ; captures
  regardées, bilan des messages, **aucun nom**. Pas d'E2E ni de GameTests complets.

### Tâche 9 : fin de lot
- [ ] Rebase sur `origin/main`, protocole relu, poussée, ménage, retrait de la copie `-wt-p4`.

## Questions pour Killian (recommandation appliquée)

1. Réquisition : le médecin établit le constat à la demande du policier (bouton du dossier) ; la demande se fait en RP. *Appliqué.*
2. Durée des taches : 120 min. *Appliqué.*
3. La lampe UV n'est pas réservée à un rôle (le cahier ne réserve que taser et prélèvement). *Appliqué.*
