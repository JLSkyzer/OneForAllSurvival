# Lot T6 : Abonnement, plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development to implement this plan
> task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**But :** le réseau se paie seul, chaque jour. À chaque minuit, l'opérateur émet une facture par carte SIM active
**à titulaire nommé** (les SIM sans nom sont prépayées, les cartes du fondateur gratuites : réponses de Killian du
04/12), au tarif du jour qui se clôt ; le prélèvement générique de l'économie (feature 86, lot E6) la prend en pièces à l'abonné
(inventaire et bourses, puis attente, puis coffre-fort ; tout ou rien, monnaie rendue, même absent), verse le montant
à la caisse de l'opérateur moins la **taxe téléphone**, qui va au trésor. Un refus laisse la facture due, présentée
chaque nuit, et prévient l'abonné et le fondateur, qui décide de suspendre. Le téléphone montre le tarif et l'impayé
dans Réglages ; le panneau de l'opérateur montre les impayés carte par carte.

**Architecture :** rien de neuf dans l'économie : le lot ajoute un **créancier** du genre `phone` (`PhoneBilling`,
calqué sur `PowerBilling`) inscrit à `DebitPayees`, et fait émettre les factures par l'émetteur de jour déjà inscrit,
`OperatorDay` (genre `phone`, lot T2), **avant** `applyNextTariffs`. La taxe vit dans `PhoneOperators` (comme le
plafond des tarifs), au lendemain, figée dans la référence de chaque facture. Les impayés se lisent dans le registre
des factures (`InvoiceRegistry.duePublic`), jamais en double. Les vues existantes (`OperatorView`, `PhoneNetView`)
gagnent quelques champs ; aucun paquet nouveau, mais leur format change : protocole **`"17"`**.

**Tech Stack :** Forge 47.4.28, Java 17, MCEF 2.1.6 (client), JUnit, GameTests, `TelephoneShots`, banc serveur dédié
+ deux vrais clients (`tools/minecraft/deux-clients.ps1`), E2E sur serveur dédié avec le pack (`runServer` +
`runE2eClient -PwithPack`).

**Spec :** [le téléphone](../../specs/archive/2026-11-08-telephone-design.md), feature **92** (abonnement), avec 90 (tarif au
lendemain, recette, panneau), 91 (relais : sans effet sur la facture) ; §3 (serveur qui fait foi, repli sans MCEF,
échéances à minuit avec rattrapage), §4 (maire : plafond, taxe, suppression qui verse la caisse au fondateur), §6
(économie : facture publique de la feature 86, `/eco stats` compte abonnements et taxe), §8 (« l'abonnement est
prélevé à minuit et arrive dans la caisse de l'antenne, moins la taxe versée au trésor, et un refus prévient les deux
parties » ; « une carte suspendue à minuit ne paie pas l'abonnement du jour » ; « seuls le fondateur et l'équipe vident
la caisse d'une antenne »), §9 (décisions du 2026-11-19 : carte suspendue à minuit sans facture du jour ; taxe 0 % par
défaut, 20 % au plus, fixée par le maire). [Les retours du 27/11](../../specs/archive/2026-11-27-telephone-retours-design.md) ne
touchent pas l'abonnement. Économie : [lot E6](archive/2026-11-17-lot-e6-prelevement-fournisseur.md) et
[sa vérification](../../../verifications/lot-e6.md).

**Base :** ce que le lot T2 a laissé pour T6 ([vérification](../../../verifications/lot-t2.md), « Pour le lot T6 ») et ce
que T5 a laissé ([plan](2026-12-03-lot-t5-ecosysteme.md), « Ce que T5 laisse prêt pour le lot T6 »).

## Ce qui existe déjà (relu dans le code le 04/12/2026)

| Pièce | Où | État |
|---|---|---|
| Tarif du jour et du lendemain | `PhoneOperator.tariff()`, `nextTariff()` ; `PhoneOperators.setNextTariff`, `applyNextTariffs()` → `List<DayChange>` | livré (T2) ; tarif 0 à la fondation |
| Plafond du maire | `PhoneOperators.tariffCap()`, `nextTariffCap()`, `setNextTariffCap` ; `/operator cap` ; `OperatorCommands.nextCap` ; `PhoneConfig.phoneTariffMax()` (1 000), `phoneDefaultTariffCap()` (20) | livré |
| Caisse | `PhoneOperator.till()` (par opérateur, ouverte sur l'antenne principale) ; `PhoneOperators.till`, `tillRoom`, `deposit`, `withdraw` ; `OperatorTillMenu` ; `AntennaRules.mayTakeTill` (fondateur et équipe) | livré, reçoit 0 pièce à ce jour |
| Émetteur de minuit | `OperatorDay` (`KIND = "phone"`, `install`, `SERVER`, `issue(server, day, now)`) inscrit par `OneForAllSurvival` ; commentaire « Lot T6 : les factures du jour […] s'émettent ici, avant les tarifs du lendemain » | livré, n'émet rien |
| Avis aux absents | `PhoneOperators.addNotice`, `takeNotices` ; `OperatorActions.notify` (paquet `phone.net`) ; `OperatorDay.onLoggedIn` | livré |
| Cartes | `SimCard` (`holder` nul pour une SIM sans nom, `state` `ACTIVE`/`SUSPENDED`/`DEACTIVATED`, `phoneId`) ; `PhoneOperators.cardsOf`, `setState`, `deactivateCards` ; suspendre/réactiver au panneau (`OperatorActions.card`) | livré ; le titulaire d'une carte ne change jamais (fixé à l'émission, gardé par « Remplacer la carte ») |
| Carte suspendue hors réseau | `PhoneNetwork` (`route`, `uplink`) refuse `SUSPENDED` ; urgences à part (`emergencyAntenna`) | livré (T2, T3, T5) |
| Consommation du jour d'une antenne | `AntennaRecord.feToday()`, ajoutée par `PhoneOperators.noteTick` à chaque tic en marche, remise à zéro par `closeAntennaDay()` | livré |
| Suppression | `OperatorCommands.remove(server, registry, op, reason, author, sourceName, payer)` (caisse au fondateur, cartes désactivées) | livré ; **n'annule pas les factures dues** (renvoyé à T6, javadoc de `OperatorCommands`) |
| Vue du panneau | `OperatorView` (`tariff`, `nextTariff`, `cap`, `till`, `CardLine(simId, number, holderName, state)`) ; `OperatorViewJson` ; `OperatorPanelScreen` ; appli « Antenne » de `phone.js` | livré ; **aucun impayé, aucune taxe** |
| Réglages du téléphone | `PhoneNetView` (sans tarif) ; `phone.js` écrit « Prélèvement à venir » dans `#set-plan` ; le repli affiche la clé `screen.oneforallsurvival.phone.plan` (« Abonnement : prélèvement à venir », `PhoneFallbackScreen`) | à remplacer |
| Prélèvement générique | `DailyDebit` (jours clos, rattrapage borné par `payMaxMissedDays`, un jour émis une fois), `DirectDebit.present` (plan, monnaie, refus compté, avis débiteur, `onLoggedIn`), `DebitPayee`, `DebitPayees` | livré (E6), à réutiliser tel quel |
| Modèle à copier | `PowerBilling` (référence versionnée, taxe figée, `receive` qui lève si caisse ou trésor plein, `refused`, `unpaid`, `announceFounder`), `PowerCommands.setTax`, `PowerCommands.remove` (annulation des dues) | livré (E6) |
| Taxe téléphone | — | **manque** : ni réglage, ni commande, ni `MoneyTransfer`, ni ligne du trésor, ni `/eco stats` |
| Protocole | `BenchNetwork.PROTOCOL = "16"` ; relevé de banc `e2etel protocole` qui attend « 16 » (`TelephoneShots`, `duo-protocole`) | à monter à 17 |

## Global Constraints

- Textes joueurs en français avec accents (`fr_fr` et `en_us`) ; jamais « SolarTown ». Le serveur fait foi : la page
  et le repli n'affichent que ce que le serveur envoie ; aucun geste nouveau ne part du client à ce lot.
- Argent : aucune pièce créée ni détruite. Le seul chemin de paiement est `DirectDebit.present` ; `PhoneBilling.receive`
  vérifie la place dans la caisse **et** au trésor avant de verser, et lève sans rien verser sinon (le prélèvement rend
  alors le montant et la facture redevient due). Taxe par `PowerBillMath.tax(montant, pourcent)` (arrondie en
  dessous), figée dans la référence à l'émission.
- Une facture par carte et par jour clos, jamais deux : l'émission ne passe que par `OperatorDay.issue`, appelée par
  `DailyDebit` une fois par jour clos ; ordre fixe : factures du jour (tarif et taxe du jour clos) → taxe du lendemain
  → tarifs du lendemain → `closeAntennaDay`. Chaque carte sous `try` : une carte en erreur n'arrête pas les autres et
  sa facture émise est annulée.
- Dates par `EconomyClock.now()` et `EconomyCalendar` ; références et textes enregistrés formatés en `Locale.ROOT`.
- Avis à un absent : toujours un lecteur branché à la connexion et un GameTest qui fait partir puis revenir le joueur
  (leçon du 2026-11-24). Une **SIM sans nom** n'est jamais facturée ni rattachée à un joueur : aucune donnée nouvelle
  sur qui la porte (elle reste anonyme). Une carte dont le titulaire est le **fondateur en vigueur à la clôture** n'est
  jamais facturée.
- Paquets bornés à la construction ; `toString` des `record` qui portent un identifiant de joueur masqué comme
  `SimCard` ; protocole **`"17"`**, une seule montée pour le lot, avec un essai « client en 16 refusé ».
- Page : texte par `textContent` ; un bandeau ou une ligne superposée a `pointer-events: none` ; chaque état capturé
  et regardé (Edge sans fenêtre, leçons des 2026-11-27) ; poussées vers la page sur évènement, jamais au tic. Repli :
  chaque libellé fixe nouveau mesuré à 320 x 240 en français (`PhoneFallbackLabelsTest`, leçon du 2026-12-04).
- Droits : une règle refuse un `FakePlayer` en première ligne ; la taxe se règle par le maire ou l'équipe
  (`PowerCommands.mayGovern`), jamais par le fondateur.
- GameTests : 8 par lot au plus ; `@AfterBatch` qui fait partir les joueurs, range opérateurs (`OperateurDEssai.oublier`),
  factures et réglages ; un essai qui compte un total global (`EconomyLedger`, trésor) ou change un réglage global
  (taxe, plafond, horloge) a un lot à lui (leçons des 2026-11-25 et 2026-12-02) ; registre de factures détaché
  (`InvoiceRegistry.load(new CompoundTag())`) partout où c'est possible ; noms d'opérateur propres à chaque essai.
- Lancements : verrou Minecraft du poste (`C:\Users\killi\.claude\lancement-minecraft.txt`, procédure du `CLAUDE.md`
  global, à donner à tout sous-agent qui lance) ; compiler `compileJava compileTestJava compileDevcontentJava` avant
  la prise ; aucune compilation pendant un lancement ; clients sur le second écran sans prise de souris ;
  `--args=--username=Robin` pour les captures du wiki.
- Wiki dans le même travail que le changement visible, selon [docs/wiki-instructions.md](../../wiki-instructions.md)
  lu **en entier** (chemin à donner à tout agent qui y touche).
- Commits par chemins (`git commit -F <fichier> -- <chemins>`), jamais `-A`, jamais les fichiers indexés « A » d'une
  autre session (`art/films/`, `SondeT5Serveur.java`, etc.) ; on travaille sur `main`. **Pas d'export de jar** sans
  accord de Killian.

## Review Focus

1. **Double facture ou jour perdu autour de minuit** : arrêt du serveur à 23 h 59, rattrapage de trois jours au
   démarrage, horloge qui recule puis revient, `/eco salary resetday`, deux clôtures dans le même tic : chaque carte
   a au plus une facture par jour clos, au tarif de ce jour-là, et jamais une facture d'un jour où elle était
   suspendue. Test : `AbonnementGameTests.rattrapageUneFactureParJourAuPlus` (tâche 2).
2. **Argent qui naît ou disparaît** : caisse de l'opérateur pleine, trésor plein, opérateur supprimé entre l'émission et
   le prélèvement, monnaie qui ne tient pas dans l'inventaire, abonné hors ligne zone non chargée : total
   (abonné + attente + coffre-fort + caisse + trésor) conservé à la pièce près. Test :
   `AbonnementGameTests.caissePleineRendLeMontantEtLaFactureResteDue` (tâche 2).
3. **Carte gratuite facturée, ou payante oubliée, après un changement de fondateur** : le maire passe l'opérateur à
   un abonné (`/operator owner`) : dès la clôture suivante, les cartes du nouveau fondateur ne sont plus facturées et
   celles de l'ancien le sont ; une SIM sans nom ne l'est jamais, même remplacée ou glissée par un autre ; les
   factures déjà dues restent dues. Et l'impayé ne se montre qu'au propriétaire déverrouillé (pas verrouillé, pas
   avec le téléphone d'un autre en main). Tests : `changerDeFondateurBasculeLesCartesGratuites` (tâche 3),
   `reglagesSansPlanVerrouilleOuTelephoneDUnAutre` (tâche 4).
4. **Avis en rafale** : une carte impayée trente nuits de suite, un fondateur à 200 cartes, un abonné absent un mois :
   un seul avis de refus par facture (premier refus), une seule ligne au journal, une file d'avis bornée
   (`MAX_NOTICES`), un rappel à la connexion du fondateur résumé en une ligne. Test :
   `unRefusPrevientLesDeuxPartiesUneSeuleFois` (tâche 2).
5. **Essais et étapes qui facturent sans le savoir** : dès que `OperatorDay` émet, chaque GameTest ou étape d'E2E qui
   fait passer minuit avec un opérateur à tarif non nul et des cartes actives prélève de vrais joueurs (étape du
   trésor qui avance l'horloge de deux minuits ; `PanneauOperateurGameTests` qui appelle `OperatorDay.SERVER.issue`) :
   chaque appel relevé à la tâche 0 passe un registre de factures détaché ou compte ce prélèvement dans ses
   contrôles. Preuve : passe complète des GameTests (sans puis avec le pack) et passage complet de l'E2E (tâches 2 et 8).

---

## Décisions de Killian (04/12/2026, `questions.md`)

- **Q1, SIM sans nom = carte prépayée** : jamais facturée ; elle se vend de la main à la main, le fondateur ne touche
  rien chaque jour. Rien n'est noté sur qui la glisse.
- **Q2, jour sans réseau** : pas de facture pour un jour où **aucune antenne de l'opérateur n'a consommé** (somme des
  `feToday` nulle à la clôture). Conséquence : après un arrêt du serveur de plusieurs jours, le rattrapage ne facture
  que le jour où le réseau a tourné.
- **Q3, payer tout de suite** : aucun bouton « Payer » dans le téléphone ; le lien « [Recevoir la facture] » de l'avis
  de refus donne la facture papier, payable tout de suite (`DirectDebit.payNow`).
- **Q4, cartes du fondateur gratuites** : jamais facturées.

- **05/12** : une antenne cassée avant minuit laisse la journée gratuite : accepté tel quel (constat 3 de la revue des
  tâches 1 et 2).

## Choix de l'auteur (cas limites tirés de ces réponses, l'option la plus simple)

- « Carte du fondateur » = carte dont le **titulaire est le fondateur en vigueur de l'opérateur de la carte, à
  l'instant de la clôture**. Rien n'est figé sur la carte : la règle se relit chaque minuit.
- **Changement de fondateur** (`/operator owner`) : à la clôture suivante, les cartes nominatives du nouveau fondateur
  deviennent gratuites et celles de l'ancien deviennent payantes (il n'est plus qu'un abonné). Aucune facture n'est
  émise ni annulée au moment du changement.
- **Factures déjà dues** au changement : elles restent dues, telles quelles (même celles que le nouveau fondateur
  devait à son propre opérateur : payées, elles reviennent dans sa caisse moins la taxe). Rien n'est annulé.
- Un fondateur qui porte une carte d'un **autre** opérateur la paie comme tout le monde.
- Une SIM sans nom émise avant T6 ou remplacée (« Remplacer la carte ») reste sans nom, donc prépayée.
- Carte émise dans la journée : facturée le jour même à minuit, sans prorata (comme l'abonnement d'électricité d'un
  client jumelé dans la journée ; cahier : « une facture par carte active »). Tarif 0 : aucune facture.
- Une carte active hors de tout téléphone, à titulaire nommé, est facturée : c'est son abonnement. Le titulaire nommé
  paie même si on lui a volé la carte ; c'est au fondateur de la suspendre.
- Aucune suspension automatique après N refus : le cahier laisse la décision au fondateur. Les factures d'une carte
  suspendue restent dues et présentées chaque nuit (cahier).
- Le changement de fondateur ne change rien aux factures : les pièces vont à la caisse de l'opérateur, quel que soit le
  fondateur nommé sur une facture déjà émise.
- La « recette » du panneau reste la caisse (choix du lot T2) ; le panneau ajoute le taux de taxe du jour, le total
  des impayés, et pour chaque carte son régime : facturée, prépayée (sans nom) ou gratuite (fondateur).

## Faits à prouver avant de s'appuyer dessus (tâche 0)

| # | Fait supposé | Tâches | Si faux |
|---|---|---|---|
| F1 | Liste complète des appels qui feront facturer après T6 : GameTests qui appellent `OperatorDay.SERVER.issue`, `new OperatorDay(...)`, `DailyDebit.closeDueDays` ou avancent `EconomyClock` avec un opérateur à tarif non nul (`PanneauOperateurGameTests` lignes ~1226, ~1273, ~1293 relevées) ; étapes de l'E2E qui déplacent l'horloge (trésor au premier passage, quêtes à la relance, Ombre) alors que l'étape du téléphone du T2 a fixé un tarif | 2, 8 | liste corrigée ; chaque cas reçoit un registre détaché ou un contrôle recalculé |
| F2 | Une antenne en service ajoute au moins sa veille à `feToday` à chaque tic (`AntennaBlockEntity` → `noteTick`), même sans carte ni trafic ; `feToday` est sauvegardé et relu, donc le rattrapage au démarrage voit la consommation d'avant l'arrêt | 2 | règle de Q2 lue sur `running` au lieu de `feToday` (champ « a tourné aujourd'hui » à ajouter) |
| F3 | `DirectDebit.present` prévient le débiteur absent à sa connexion (`noteRefusedUnseen`, `announce`) et `DebitPayee.refused` n'est appelé qu'au premier refus ; `DirectDebit.describe` passe par `DebitPayee.describe` (le motif affiché est celui de `PhoneBilling`) | 2, 3 | avis à compléter dans `PhoneBilling` |
| F4 | `e2etresor horloge frontiere <s>` fait passer minuit sur le serveur du banc à deux clients et `DailyDebit.onServerTick` clôt le jour dans les `RoleTimeTracker.PERIOD_TICKS` suivants (établi au T5, F2 : à relire seulement) | 7 | commande `e2etel duo minuit` |

### Verdicts de la tâche 0 (05/12/2026, détail et sources : [lot-t6.md](../../../verifications/lot-t6.md))

| # | Verdict | Conséquence pour le plan |
|---|---|---|
| F1 | **Faux** : liste incomplète | `DailyDebit.closeDueDays` appelle `OperatorDay.SERVER` même quand l'essai passe un registre détaché, et `new OperatorDay(registre)` écrirait au registre du serveur : aucun GameTest actuel n'a de tarif du jour non nul, mais les appels directs reçoivent un registre détaché (tâche 2, step 5). L'**E2E complet casserait** : `Usager` et `Photographe` (Mairie, tarif 7) sont facturés au second minuit du trésor et au démarrage de la relance, et les contrôles exacts de l'électricité comptent ces factures (tâche 8, step 1). `E2eEcosysteme` ne déplace aucune horloge (l'Ombre qui avance l'horloge est le banc `duo-ombre`, sans tarif) |
| F2 | **Établi** | Q2 se lit sur `feToday`. Limite à écrire au wiki ou aux « limites » : veille et part par carte réglées toutes deux à 0, rien n'est facturé |
| F3 | **Établi**, avec une réserve | Rien à ajouter pour le débiteur. Versement en échec (`FAILED`) : ni refus compté ni `refused` ; l'avis « caisse pleine » vient de `receive`, à chaque nuit et par facture : **tâche 2**, le grouper (un avis par opérateur et par clôture) pour ne pas remplir la file de 16 avis |
| F4 | **Établi** (code, journaux du banc et de l'E2E) | Pas de commande `e2etel duo minuit`. **Tâche 7, step 7** : la carte nominative de B, sortie du téléphone, reste facturée |

### Task 0: Preuves préalables (aucun code de production)

**Files :**
- Create : `docs/verifications/lot-t6.md` (section « Preuves préalables »)
- Lire : `OperatorDay`, `DailyDebit`, `DirectDebit`, `AntennaBlockEntity`, `PhoneOperators.noteTick`,
  `PanneauOperateurGameTests`, `MaireTelephoneGameTests`, `E2eClient` (ordre des étapes), `E2eTelephone`,
  `E2eTresorServeur.horloge*`

- [ ] **Step 1 :** F1 : `grep` de `OperatorDay`, `DailyDebit.closeDueDays`, `EconomyClock.setClock`, `e2etresor horloge`
  dans `src/devcontent` ; pour chaque appel, noter le registre de factures utilisé et si un opérateur à tarif non nul
  avec des cartes actives existe à ce moment.
- [ ] **Step 2 :** F2 et F3 : lecture du code, citation des lignes.
- [ ] **Step 3 :** F4 : relire `docs/verifications/lot-t5.md` (F2) et la commande.
- [ ] **Step 4 :** écrire chaque verdict dans `lot-t6.md` ; corriger ce plan si un fait tombe, avant la tâche 1.

**Preuve de sortie :** quatre faits « établi » ou « faux, voici la conséquence », avec leur source.
**Estimation :** 1 à 2 h.

### Task 1: Taxe téléphone

**Files :**
- Modify : `phone/net/PhoneOperators.java` (taxe du jour et du lendemain, sauvegardées `tax`, `nextTax`),
  `phone/PhoneConfig.java` (`phoneTaxMaxPercent`, défaut 20, de 0 à 100), `phone/net/OperatorCommands.java`
  (`/operator tax <pourcent>` ; taxe dans `/operator list` ; javadoc « renvoyés au lot T6 » mise à jour),
  `economy/EconomyLedger.java` (`KIND_PHONE_TAX = "phone.tax"`), `economy/MoneyTransfer.java` (`PHONE_TAX`, ajouté **à
  la fin**), `economy/town/TreasuryLedger.java` (`Kind.PHONE_TAX`, à la fin), `economy/town/TreasuryCommands.java`
  (signe « + »), `lang/fr_fr.json`, `lang/en_us.json`
- Test : `PhoneOperatorsTest`, `OperatorCommandsTest` ; GameTest `AbonnementMaireGameTests` (lot `telephone_t6_taxe`)

**Interfaces :**
- Produces : `PhoneOperators.taxPercent() : int` (0 tant que rien n'est fixé) ; `nextTaxPercent() : Optional<Integer>` ;
  `setNextTaxPercent(int percent) : void` (borné à `[0, PhoneConfig.phoneTaxMaxPercent()]`) ;
  `resetNextTax(@Nullable Integer) : void` (essais) ; `applyNextTax() : boolean` (vrai si la taxe a changé) ;
  `PhoneConfig.phoneTaxMaxPercent() : int` ; `OperatorCommands.setTax(CommandSourceStack, PhoneOperators, int) : Result`
  (`DONE`, `NOT_ALLOWED`, `OUT_OF_RANGE`) ; `MoneyTransfer.PHONE_TAX` ; `TreasuryLedger.Kind.PHONE_TAX`.

- [x] **Step 1 : tests rouges.** JUnit `PhoneOperatorsTest.laTaxeDuLendemainEntreEnVigueurALaCloture` (défaut 0 ;
  `setNextTaxPercent(15)` → `taxPercent() == 0`, `nextTaxPercent() == Optional.of(15)` ; `applyNextTax()` vrai →
  `taxPercent() == 15`, `nextTaxPercent().isEmpty()`), `laTaxeSeRelitDuDisque` (save puis load : 15 et 7 relus ; NBT
  avec `tax = 500` → borné à `phoneTaxMaxPercent`), `OperatorCommandsTest` (21 refusé `OUT_OF_RANGE` avec le maximum
  20, -1 refusé). GameTests : `seulsLeMaireEtLEquipeFixentLaTaxe` (citoyen, fondateur, ingénieur outillé, `FakePlayer`
  au nom du maire : `NOT_ALLOWED`, rien de changé ; maire et équipe : `DONE`, une ligne `phone.tax` au registre de
  l'économie avec l'auteur).
- [x] **Step 2 :** implémenter ; `/operator tax` sous `/operator` (jamais une commande racine) ; message
  « Taxe téléphone : %s %% à partir de demain (minuit). » ; `/operator list` ajoute « Taxe : %s %% (demain : %s %%) ».
- [x] **Step 3 :** tests verts ; mutation vue rouge : `applyNextTax` qui ne vide pas la taxe du lendemain.
- [x] **Step 4 :** commit « feat(t6): taxe téléphone fixée par le maire, au lendemain ».

**Estimation :** 2 à 3 h.

### Task 2: Facturation de minuit et créancier `phone`

**Files :**
- Create : `phone/net/PhoneBilling.java` (créancier `DebitPayee` et émission du jour), `phone/net/PhoneBillingRules.java`
  (règles pures : qui paie, faut-il facturer)
- Modify : `phone/net/OperatorDay.java` (émettre avant `applyNextTariffs`, puis `applyNextTax`),
  `OneForAllSurvival.java` (`PhoneBilling.install(SERVER)`
  avant `OperatorDay.install` ; `PhoneBilling::onLoggedIn` branché après `DirectDebit.onLoggedIn`),
  `economy/EconomyLedger.java` (`phonePaid(long)`, `phoneBillsPaid()`, `phonePaidTotal()`, sauvegardés),
  `lang/*.json` ; les appels relevés en F1 (registre de factures détaché)
- Test : `PhoneBillingRefTest`, `PhoneBillingRulesTest` ; GameTests `AbonnementGameTests` (lots
  `telephone_t6_minuit`, `telephone_t6_regime`)

**Interfaces :**
- Consumes : `OperatorDay.KIND` ; `PhoneOperators.cardsOf`, `antennasOf`, `taxPercent()`, `applyNextTax()`,
  `tillRoom`, `deposit` ; `InvoiceRegistry.issuePublic`, `cancel`, `duePublic` ; `PowerBillMath.tax` ;
  `TreasuryAccount.room`, `credit` ; `OperatorActions.notify` ; `SimNumbers.format`.
- Produces :
  - `PhoneBilling.KIND = OperatorDay.KIND` (`"phone"`) ; `PhoneBilling.SERVER` ; `new PhoneBilling(@Nullable
    PhoneOperators, @Nullable InvoiceRegistry)` ; `static install(PhoneBilling)` (`DebitPayees.register`).
  - `record PhoneBilling.Ref(String operatorId, UUID simId, int taxPercent, long epochDay, long tariff, String number,
    String operatorName)`, écrite `1/<op>/<sim>/<taxe>/<jour>/<tarif>/<numéro>/<nom>` (nom en dernier : il peut
    contenir « / ») ; `Ref.encode()`, `static Optional<Ref> parse(String)` ; `static Optional<Ref> ref(Invoice)`.
  - `List<Invoice> issueDay(MinecraftServer, LocalDate day, long now)` (appelée par `OperatorDay.issue`).
  - `DebitPayee` : `exists` (l'opérateur existe), `receive`, `refused`, `describe`.
  - `enum PhoneBillingRules.Regime { BILLED, PREPAID, FOUNDER }` ; `static Regime regime(SimCard card, UUID
    currentFounder)` (`holder` nul → `PREPAID` ; `holder` égal au fondateur → `FOUNDER` ; sinon `BILLED`) ;
    `static boolean bills(SimCard card, UUID currentFounder, long tariff, boolean networkRan)` (vrai seulement pour
    `BILLED`, état `ACTIVE`, tarif > 0, réseau en marche). Le débiteur d'une facture est toujours `card.holder()`.
  - `OperatorDay(@Nullable PhoneOperators, PhoneBilling)` ; l'ancien `OperatorDay(@Nullable PhoneOperators)` garde
    `new PhoneBilling(operators, null)`.

- [x] **Step 1 : JUnit rouges.** `PhoneBillingRefTest` : aller-retour, nom avec « / », référence abîmée → vide,
  version inconnue → vide. `PhoneBillingRulesTest` : `regime` rend `BILLED` pour un titulaire autre que le fondateur,
  `PREPAID` pour `holder` nul (quel que soit le fondateur), `FOUNDER` pour le fondateur donné, et `BILLED` pour la même
  carte quand on passe un autre fondateur ; `bills` faux pour `PREPAID`, `FOUNDER`, `SUSPENDED`, `DEACTIVATED`, tarif 0,
  réseau arrêté ; vrai seulement pour `BILLED` + `ACTIVE` + tarif > 0 + réseau.
- [x] **Step 2 : GameTests rouges** (`telephone_t6_minuit`, registre de factures détaché, horloge par minuits
  calculés comme `PanneauOperateurGameTests.minuit`) :
  - `minuitPreleveEtVerseALaCaisseMoinsLaTaxe` : tarif 10, taxe 20 %, abonné à 15 cuivres → abonné 5, caisse 8,
    trésor +2 (ligne `PHONE_TAX`), `phoneBillsPaid` +1 et `phonePaidTotal` +10, facture `PAID`, avis « prélevée »
    chez l'abonné.
  - `leTarifFactureEstCeluiDuJourClos` : tarif 10, lendemain 30 → la facture du jour clos vaut 10, le tarif passe à
    30 après la clôture.
  - `laTaxeEstFigeeALEmission` : facture émise à 0 %, refusée ; taxe passée à 20 % ; payée la nuit suivante → trésor
    +0 pour elle.
  - `uneCarteSuspendueAMinuitNePaiePas` : suspendue avant minuit → aucune facture nouvelle ; une facture due d'avant
    est encore présentée et payée si l'abonné a de quoi.
  - `tarifNulCarteDesactiveeOuSansReseauSansFacture` : tarif 0 → rien ; carte désactivée → rien ; antennes de
    l'opérateur sans consommation du jour → rien (Q2).
  - `unRefusPrevientLesDeuxPartiesUneSeuleFois` : abonné sans pièce → `REFUSED`, avis au débiteur, avis au fondateur ;
    seconde nuit : `refusals == 2`, aucun second avis, une seule ligne `debit.refused`.
  - `rattrapageUneFactureParJourAuPlus` : trois jours manqués, réseau en marche le premier seulement → une facture ;
    `closeDueDays` relancé au même instant → rien de plus ; horloge qui recule → rien.
  - `caissePleineRendLeMontantEtLaFactureResteDue` : caisse à `CoinStore.MAX_PER_COIN` sur la coupure versée →
    abonné rendu, facture `DUE`, fondateur prévenu ; total conservé.
- [x] **Step 3 : GameTests rouges** (`telephone_t6_regime`) :
  - `uneSimSansNomNEstJamaisFacturee` : SIM sans nom active, glissée et utilisée par B, tarif 10, réseau en marche →
    aucune facture après trois minuits ; B garde ses pièces ; caisse inchangée.
  - `lesCartesDuFondateurSontGratuites` : carte nommée au fondateur, active, glissée → aucune facture ; une carte d'un
    abonné du même opérateur, la même nuit → facturée (témoin).
  - `unFondateurPaieLaCarteDUnAutreOperateur` : le fondateur de A titulaire d'une carte de B → facturé par B.
  - `unAbonneAbsentPaieSurSonAttenteEtSonCoffre` : joueur parti ; payé depuis l'attente puis le coffre-fort ; à son
    retour (`messagesALaConnexion()`), l'avis « prélevée » arrive une fois.
  - `leFondateurAbsentApprendLeRefusASaConnexion` (leçon du 2026-11-24).
- [x] **Step 4 :** implémenter. `issueDay` : pour chaque opérateur, réseau en marche = somme des `feToday` de
  `antennasOf(op)` > 0 ; pour chaque carte, `bills(card, op.founder(), op.tariff(), réseau)` puis
  `issuePublic(KIND, ref, op.founder(), op.founderName(), card.holder(), card.holderName(), tarif, motif neutre
  « <opérateur> <jj/MM/aaaa> », now)` ; une carte sous `try`, journal au
  niveau INFO avec l'identifiant court seulement. `receive` sur le modèle de `PowerBilling.receive` (place vérifiée,
  sinon avis « caisse pleine » au fondateur et exception) ; `refused` : `OperatorActions.notify` au fondateur
  (« Prélèvement refusé chez %s : ligne %s (%s), facture n° %s, %s. Elle reste due et sera présentée chaque minuit ; à
  vous de décider de suspendre ou non. », le troisième argument étant le titulaire) ; `describe` :
  clé `message.oneforallsurvival.operator.bill` (« d'abonnement %s, ligne %s, du %s (%s par jour) »). `OperatorDay.issue` :
  `billing.issueDay` → `applyNextTax` → `applyNextTariffs` (avis inchangés) → `closeAntennaDay`.
- [x] **Step 5 :** corriger les appels de F1 (verdict de la tâche 0) : `PanneauOperateurGameTests` (`SERVER.issue` de
  `unNouveauTarifNeVautQuAuLendemain` remplacé par `new OperatorDay(null, new PhoneBilling(null, détaché))` ; les trois
  `new OperatorDay(registre)` reçoivent un registre de factures détaché), `MaireTelephoneGameTests`
  (`lePlafondVautAuLendemain`) de même ; les `closeDueDays` de l'électricité et du prélèvement ne changent pas, d'où un
  `@AfterBatch` strict dans `AbonnementGameTests` ; avis « caisse pleine » groupé (F3) ; GameTests du lot verts, puis
  passe complète sans puis avec le pack (`PanneauOperateurGameTests`, `MaireTelephoneGameTests` compris).
- [x] **Step 6 :** mutations vues rouges : émission après `applyNextTariffs` ; carte `SUSPENDED` facturée ; SIM sans
  nom facturée au fondateur ; fondateur lu à l'émission de la carte au lieu de la clôture ; taxe lue au paiement au
  lieu de la référence ; `receive` qui verse avant de vérifier la place.
- [x] **Step 7 :** commit « feat(t6): l'abonnement est facturé à minuit et prélevé vers la caisse de l'opérateur ».

**Écarts à l'exécution (05/12)** : `PhoneBilling::onLoggedIn` n'est pas branché ici (rien à y faire avant le rappel
des impayés : tâche 3) ; l'avis « caisse pleine » est groupé par opérateur et par jour de clôture ; la preuve du
changement de fondateur « lu à la clôture » est ajoutée à `lesCartesDuFondateurSontGratuites` ; l'E2E complet reste en
tâche 8.

**Estimation :** 5 à 7 h.

### Task 3: Impayés, suppression, rappels et `/eco stats`

**Files :**
- Modify : `phone/net/PhoneBilling.java` (impayés, rappel au fondateur, annulation), `phone/net/OperatorCommands.java`
  (`remove` annule d'abord les factures dues, compte par débiteur pour l'avis), `economy/EconomyCommands.java` (ligne
  « Abonnements du téléphone »), `lang/*.json`
- Test : GameTests `AbonnementGameTests` (lot `telephone_t6_impayes`) et `AbonnementStatsGameTests` (lot à lui :
  total global)

**Interfaces :**
- Produces : `Map<UUID, Long> PhoneBilling.unpaidByCard(MinecraftServer, String operatorId)` (clé `simId`, factures
  dues de cette carte dont le débiteur est son titulaire, qui ne change jamais) ; `long unpaid(MinecraftServer, SimCard)` ; `void announceFounder(ServerPlayer)`
  et `static onLoggedIn(PlayerLoggedInEvent)` ; `static Map<UUID, Integer> cancelDue(InvoiceRegistry, String
  operatorId, long now)` (débiteur → nombre annulé).

- [x] **Step 1 : GameTests rouges.**
  - `changerDeFondateurBasculeLesCartesGratuites` : A fondateur, B abonné avec une facture due ; `/operator owner`
    passe l'opérateur à B → à la clôture suivante, aucune facture nouvelle pour la carte de B, une facture pour la
    carte de A ; la facture due de B reste `DUE`, présentée, et payée vers la caisse moins la taxe ; aucune facture
    émise ni annulée au moment du changement.
  - `lesImpayesSontParCarte` : deux cartes du même titulaire, une seule impayée → la bonne carte, le bon montant.
  - `remplacerLaCarteGardeSesImpayes` (`PhoneSims.replaceCard`, même `simId`).
  - `supprimerLOperateurAnnuleSesFacturesDues` : deux factures dues → `CANCELLED`, débiteur prévenu du nombre, aucune
    pièce bougée ; caisse versée au fondateur comme avant.
  - `leFondateurRetrouveSesImpayesALaConnexion` : une ligne « Opérateur %s : %s facture(s) impayée(s), %s en tout ».
  - `ecoStatsCompteLesAbonnements` (lot à lui) : relit `/eco stats` avant et après un prélèvement de 10 à 20 %, texte
    attendu calculé par la même fonction que la commande (leçon du 2026-11-27).
- [x] **Step 2 :** implémenter ; `/eco stats` : « Abonnements du téléphone : %s payé(s), %s, dont taxe %s ; caisses des
  opérateurs : %s ».
- [x] **Step 3 :** verts ; mutations vues rouges : `unpaidByCard` qui compte une autre carte du même titulaire ;
  `/operator owner` qui annule les factures dues.
- [x] **Step 4 :** commit « feat(t6): impayés par carte, annulation à la suppression, abonnements dans /eco stats ».

**Écarts à l'exécution (05/12)** : un fondateur absent ne garde qu'un avis de refus par opérateur
(`PhoneOperators.hasNotice` ; revue T1+T2, constat 2) ; `OperatorCommands.remove` prend le registre des factures et
annule après le versement de la caisse, seul point de refus ; avis neufs `removed_holder_bills` et `removed_bills` ;
`statsReport` a une variante qui reçoit les opérateurs, et la ligne vient de `EconomyCommands.phoneStatsLine` ; pas de
passe avec le pack ; mutations passées ensemble.

**Estimation :** 3 à 4 h.

### Task 4: Vues et protocole 17

**Files :**
- Modify : `phone/net/OperatorView.java` (`CardLine` + `PhoneBillingRules.Regime regime` + `long unpaid` ; vue +
  `long unpaidTotal`, `int taxPercent`),
  `phone/net/OperatorViews.java` (`build` remplit depuis `PhoneBilling.unpaidByCard`, calculé une fois par vue),
  `phone/PhoneNetView.java` (`@Nullable Plan plan`), `phone/PhoneService.java` (`netView` : plan seulement dans la
  branche « propriétaire déverrouillé », celle qui remplit `choices`), `phone/PhoneStatePacket.java`,
  `phone/client/OperatorViewJson.java`, `phone/client/PhoneViewJson.java`, `bench/BenchNetwork.java` (`PROTOCOL =
  "17"`), `src/devcontent/.../E2eTelephoneServeur.java` et `TelephoneShots.java` (relevé `duo-protocole` : 17 accepté,
  16 refusé)
- Test : `OperatorViewTest`, `PhoneStatePacketTest`, `OperatorViewJsonTest`, `PhoneViewJsonTest` ; GameTests
  `AbonnementVuesGameTests` (lot `telephone_t6_vues`)

**Interfaces :**
- Produces : `record PhoneNetView.Plan(PhoneBillingRules.Regime regime, long tariff, @Nullable Long nextTariff,
  long unpaid, boolean suspended)` (régime calculé avec le fondateur en vigueur, comme à la clôture) ; JSON du
  téléphone `net.plan = {regime, tariff, tariffText, nextTariff, nextTariffText, unpaid, unpaidText, suspended}` ou
  `null` ; JSON du panneau : `cards.items[].regime`, `unpaid`, `unpaidText`, `unpaidTotal`, `unpaidTotalText`,
  `taxPercent`. La page et le repli lisent le régime dans `regime`, jamais dans un titulaire vide (leçon du 2026-11-24).

- [x] **Step 1 : tests rouges.** JUnit : aller-retour des vues avec et sans plan ; `PhoneNetView.locked()` sans plan ;
  montant négatif refusé à la construction ; JSON attendu en clair. GameTests :
  `lePanneauMontreLesImpayesParCarte` (fondateur : la ligne de la carte impayée porte le montant ; total juste),
  `reglagesSansPlanVerrouilleOuTelephoneDUnAutre` (verrouillé → `plan == null` ; autre téléphone du même type en
  main, leçon du 2026-11-25 → rien de la carte de la session ; propriétaire déverrouillé → tarif, lendemain, impayé ;
  SIM sans nom → `PREPAID` ; carte du fondateur → `FOUNDER`, puis `BILLED` dès que `/operator owner` l'a changé),
  `unClientEn16EstRefuse`.
- [x] **Step 2 :** implémenter ; bornes écrites à la construction ; `toString` du plan sans identifiant.
- [x] **Step 3 :** verts ; commit « feat(t6): tarif et impayés dans les vues du téléphone et du panneau (protocole 17) ».

**Estimation :** 2 à 3 h.

### Task 5: Pages : Réglages et appli « Antenne »

**Files :**
- Modify : `html/phone/phone.js` (section Réglages : `#set-plan` et sa ligne fine ; appli Antenne : impayé par carte,
  total, taxe dans l'onglet du tarif ; mode `#mock` étendu : une carte impayée, une suspendue), `html/phone/index.html`,
  `html/phone/phone.css` (classes préfixées, nom cherché d'abord dans la feuille : leçon du 2026-12-04)
- Test : `AbonnementPageTest` (nouveau, sur le modèle de `StorePageTest`), `WebResourcesTest` ; banc Edge sans
  fenêtre

- [x] **Step 1 : test rouge** `AbonnementPageTest` : la section lit `net.plan` et n'écrit plus « Prélèvement à venir » ;
  fonctions préfixées (`paintPlan…`, aucun nom déjà déclaré dans `phone.js`, leçon du 2026-12-04) ; aucun
  `innerHTML`.
- [x] **Step 2 :** implémenter. Réglages : valeur « 7 c par jour » ; ligne fine « Demain : 10 c » si le tarif change,
  « Impayé : 14 c » en avertissement, « Carte suspendue : seules les urgences passent » ; SIM sans nom : « Prépayée » ;
  carte du fondateur : « Gratuite (fondateur) » ; sans ligne : « — ». Antenne : sous chaque carte impayée « Impayé
  14 c », sous une SIM sans nom « Prépayée », sous une carte du fondateur « Gratuite » ; en tête des cartes
  « Impayés : 42 c » ; onglet du tarif « Taxe téléphone : 20 % ».
- [x] **Step 3 :** banc Edge (copie sans CSP, `iframe` 390 x 844, touches par coordonnées) : chaque état capturé et
  regardé (sans ligne, tarif sans changement, tarif qui change, impayé, suspendue, prépayée, gratuite ; Antenne avec
  et sans impayé, avec une SIM sans nom et une carte du fondateur), en
  français jusqu'à la barre d'état.
- [x] **Step 4 :** commit « feat(t6): abonnement dans les Réglages et impayés dans l'appli Antenne ».

**Écarts à l'exécution (05/12)** : les montants sont ceux que le jeu écrit (« 7 cuivres par jour », « Demain :
1 argent »), pas l'abréviation « c » des exemples ; la ligne « Impayé » se montre quel que soit le régime (une carte
devenue gratuite garde ses dettes) ; sous une carte désactivée, ni « Prépayée » ni « Gratuite » (son impayé reste) ;
`WebResourcesTest` inchangé ; mode `#mock` : deux cartes de plus à l'inventaire et `phoneMock.antennaCards(impayés)`.

**Estimation :** 3 à 4 h.

### Task 6: Repli sans MCEF

**Files :**
- Modify : `phone/client/PhoneFallbackScreen.java` (Réglages : remplace la clé `phone.plan` par les mêmes lignes que
  la page), `phone/net/client/OperatorPanelScreen.java` (impayé sur la ligne de carte, total, taxe),
  `lang/*.json` (clé `screen.oneforallsurvival.phone.plan` retirée ou réécrite)
- Test : `PhoneFallbackLabelsTest` (chaque libellé fixe nouveau à 320 x 240 en français), `OperatorPanelLayoutTest`

- [x] **Step 1 :** tests rouges (libellés nouveaux absents de la mesure).
- [x] **Step 2 :** implémenter ; deux boutons par rang au plus ; seules les données libres finissent par « … ».
- [x] **Step 3 :** essai réel d'un seul client sans MCEF par `TelephoneShots` (mode `abonnement-repli` ajouté à
  `TelephoneBilan.attendues`, leçon du 2026-12-02) : captures à 320 x 240 et 1280 x 720 regardées.
- [x] **Step 4 :** commit « feat(t6): abonnement et impayés dans le repli sans MCEF ».

**Estimation :** 2 à 3 h.

### Task 7: Banc à deux clients `duo-abonnement`

**Files :**
- Modify : `src/devcontent/.../TelephoneShots.java` (mode `duo-abonnement`), `TelephoneBilan.java` (`attendues`,
  drapeaux `[A-Za-z0-9_]` seulement, leçon du 2026-12-03), `RelevesBanc.java`, `E2eTelephoneServeur.java`
  (`e2etel duo abonnement <role> [donner <cuivres> | vider | factures]` : relevés de la caisse, du trésor, des
  factures de la carte de B)

**Scénario** (A = Robin, fondateur, avec une carte nommée à lui dans son téléphone ; B = Maelle, carte nommée de A,
et une SIM sans nom de A dans son inventaire ; chaque attente de l'autre par drapeau, jamais par un délai ;
`releveDemande` remis dans l'action d'un pas ; à chaque minuit, relevé : aucune facture pour la carte de A ni pour la
SIM sans nom) :
1. A fixe le tarif à 7 dans l'appli Antenne (vrais clics) → « Demain : 7 c » à l'écran ; Réglages de A : « Gratuite
   (fondateur) » ; Antenne de A : « Prépayée » sous la SIM sans nom.
2. Minuit (`e2etresor horloge frontiere`) → B lit « 7 c par jour » dans Réglages ; aucune facture (le jour clos était à 0).
3. B reçoit 20 cuivres ; minuit → facture payée (relevé), caisse de A +7, avis « prélevée » dans le chat de B.
4. `/operator tax 20` (console) ; B vidé ; minuit → refus : avis dans le chat de B et de A, « Impayé : 7 c » dans les
   Réglages de B, sur la ligne de la carte dans l'Antenne de A.
5. A suspend la carte (vrai clic) ; minuit → aucune facture nouvelle ; B lit « Carte suspendue ».
6. A réactive ; B reçoit 20 cuivres ; minuit → deux factures payées : l'ancienne à 0 % de taxe, la nouvelle à 20 %
   (attendu calculé sur l'état relevé juste avant le minuit, leçon du 2026-11-18).
7. B glisse la SIM sans nom dans son téléphone (vrai geste) ; minuit → Réglages de B : « Prépayée », aucune facture
   pour la SIM sans nom ; la carte nominative de B, revenue dans son inventaire et toujours active, est facturée (relevé).

- [ ] **Step 1 :** écrire le mode et les relevés ; compiler les trois jeux de sources.
- [ ] **Step 2 :** lancer sous le verrou (`deux-clients.ps1 -Mode duo-abonnement -MaxMinutes` au plus près de la durée
  annoncée), heure de fin annoncée et rappel programmé ; lire `guet.log` et la ligne « bilan », jamais le seul code.
- [ ] **Step 3 :** captures regardées (Réglages de B à chaque état, Antenne de A avec impayé) ; résultats copiés tels
  quels dans `lot-t6.md`.
- [ ] **Step 4 :** rejouer `duo` (T4) et un mode du T5 pour la non-régression du protocole 17 ; commit.

**Estimation :** 3 à 5 h.

### Task 8: Bout en bout sur serveur dédié avec le pack

**Files :**
- Modify : `src/devcontent/.../E2eTelephone.java` (étape `abonnement()`), `E2eTelephoneServeur.java`, et les étapes
  relevées en F1

- [ ] **Step 1 :** partir du tableau F1 de `lot-t6.md`. Avant tout passage complet, **recalculer d'après les chiffres du
  serveur** (leçon du 2026-11-19 ; ne pas remettre le tarif à 0, la relance du T2 le relit) : `e2eelec factures` ne
  rend que les factures d'électricité (`PowerBilling.ref`) ; `e2eelec registre` compte à part les dues de chaque genre ;
  la relance de l'électricité attend ses 2 refus **plus** ceux du téléphone (2 attendus : `Usager`, `Photographe`),
  dans `refus`, `/eco stats` et le journal ; la relance du téléphone contrôle ces factures. Un abonnement **payé** au
  second minuit du trésor change aussi ses comptes (`coffres` ou `attente`) ; payé au démarrage de la relance, il doit
  entrer dans la preuve de `E2eElectricite.statsCorrigees`.
- [ ] **Step 2 :** étape (à l'étape du T2, `Dev` fonde « Mairie » et émet une SIM sans nom et la carte d'un abonné
  neuf, **jamais `Abonne`**, dont l'étape de l'électricité attend la première entrée : sa propre carte et la SIM sans nom
  ne sont jamais facturées) : cet abonné, joueur simulé absent (zone non chargée,
  alignement de chunk en x et en z, leçon du 2026-11-25), prélevé sur son coffre-fort ; un second abonné sans pièce
  refusé, avis à sa connexion ; carte suspendue non facturée ; `Dev` lit l'impayé dans l'appli Antenne par la page ;
  relevé : zéro facture pour la carte de `Dev` et pour la SIM sans nom. Relance : les jours manqués serveur éteint rattrapés (une
  facture au plus par jour, rien pour un jour sans réseau), impayé relu par `Dev` dans l'appli Antenne.
- [ ] **Step 3 :** passages : étape seule (monde neuf ; elle ne passe aucun minuit à tarif non nul aujourd'hui : lui
  donner le sien, dans la seule branche `telephoneSeul()`) + relance, puis passage complet + relance
  (`-Pe2eHorloge` lu dans `run-e2e/e2e-tresor.txt`) ; résultats copiés tels quels dans `lot-t6.md` ; commit.

**Estimation :** 3 à 5 h.

### Task 9: Vérification, wiki, liste d'essais (sans export)

**Files :**
- Modify : `docs/verifications/lot-t6.md`, `docs/a-tester-par-killian.md` (section « Abonnement (lot T6) » : prouvé par
  le banc / reste à l'œil : un vrai minuit réel sur le mini PC, le ressenti du tarif, le pack complet),
  `wiki/data/telephone.json` (article « Abonnement » : qui paie, SIM sans nom prépayée à vendre de la main à la main,
  cartes du fondateur gratuites, ce qui change quand le maire change le fondateur, jour sans réseau non facturé ; entrée
  `planned` 92 retirée, son texte « inventaire, puis coffre-fort » corrigé en inventaire, attente, coffre-fort ;
  « Opérateur » : taxe, impayés, régime de chaque carte ;
  « Téléphone » : la ligne Abonnement des Réglages et sa note d'équipe « Prélèvement à venir » remplacée),
  `wiki/data/economie.json` (« Prélèvement » : l'abonnement est un genre prélevé ; « Trésor » : taxe téléphone),
  `wiki/data/maire.json` si un article y liste les gestes sur les opérateurs (`/operator tax`), `wiki/tools/visuels.json`,
  scènes de l'atelier du lot, `tasks/todo.md`, `.superpowers/sdd/2026-12-04-lot-t6-abonnement/questions.md` (réponses
  reçues)

- [ ] **Step 1 :** JUnit complet avec `--rerun` (ligne `> Task :test` sans `UP-TO-DATE`) ; GameTests complets sans puis
  avec le pack ; banc et E2E de la tâche 7 et 8 cités.
- [ ] **Step 2 :** wiki selon `docs/wiki-instructions.md` **en entier** : captures neuves (`--args=--username=Robin`),
  chaque affirmation relue dans le code (messages exacts des avis, chiffres : taxe 0 à 20 %, plafond 20, tarif
  maximal 1 000), `check_wiki`, `shoot_wiki`, relecture par un autre agent en lecture seule avant de pousser.
- [ ] **Step 3 :** `lot-t6.md` : tests (comptes, lots, mutations vues rouges), banc, E2E, captures, choix et réponses
  de Killian, « Non prouvé et limites » (au moins : minuit réel non attendu, factures dues sans plafond de nombre,
  mini PC non mesuré, Mac). **Pas d'export de jar.** Commit et push.

**Estimation :** 3 à 5 h.

## Estimation totale

| Tâche | Heures d'agent (bas–haut) |
|---|---|
| 0 Preuves préalables | 1–2 |
| 1 Taxe téléphone | 2–3 |
| 2 Facturation de minuit et créancier | 5–7 |
| 3 Impayés, suppression, `/eco stats` | 3–4 |
| 4 Vues et protocole 17 | 2–3 |
| 5 Pages | 3–4 |
| 6 Repli | 2–3 |
| 7 Banc à deux clients | 3–5 |
| 8 Bout en bout avec le pack | 3–5 |
| 9 Vérification, wiki, essais | 3–5 |
| **Total** | **27–41 h** |

Sans l'attente du verrou Minecraft ni les tours de revue ; les tâches 7 et 8 dépassent leur fourchette haute dès qu'un
essai réel révèle un défaut de banc (constat des lots T3 à T5).

## Ce qui reste hors de ce lot

- Annonces automatiques de la mairie sur Écho (changement de taxe, suppression d'opérateur) et appli Mairie : lot M4.
- Remise de dette par le fondateur, suspension automatique après N refus, prorata du premier jour : hors cahier.
- Décider si les FE d'un message comptent dans la consommation du jour d'une antenne (`messageSent`, noté au T2) :
  sans effet ici, une antenne en service consomme toujours sa veille.
