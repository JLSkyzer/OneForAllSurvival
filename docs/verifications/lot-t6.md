# Lot T6 (abonnement du téléphone) : vérification

Plan : [lot T6](../superpowers/plans/archive/2026-12-04-lot-t6-abonnement.md). Ce document se complète à chaque tâche.

## Preuves préalables (tâche 0, 05/12/2026)

Lecture du code à `292cc91` et de journaux de serveur déjà présents sur le poste (`run-server/logs`, `run-e2e/logs`, non
versionnés). **Rien n'a été lancé ni compilé pour cette tâche** (aucun GameTest, serveur ni client) ; aucun code de
production ni d'essai n'a changé. Chemins relatifs à `src/main/java/dev/oneforallsurvival/` et
`src/devcontent/java/dev/oneforallsurvival/dev/`.

| # | Verdict | Résumé |
|---|---------|--------|
| F1 | **Faux** : la liste supposée est incomplète, et un passage complet de l'E2E casserait | Voir ci-dessous |
| F2 | **Établi** (lecture du code ; test JUnit existant non rejoué) | `feToday` monte à chaque tic en marche, est sauvegardé et relu |
| F3 | **Établi** (lecture du code), avec une réserve sur le versement en échec | Avis au débiteur absent, `refused` au premier refus seulement, motif par `describe` |
| F4 | **Établi** (code et journaux) ; la source citée par le plan (F2 du T5) ne le prouvait pas | `frontiere` puis clôture au tic suivant la période |

## F1 : ce qui facturera après T6

### Un fait de fond

`DailyDebit.closeDueDays` appelle **tous** les émetteurs inscrits, quel que soit le registre de factures qu'on lui
passe. `OperatorDay.SERVER` lit les opérateurs du serveur et, après T6, `PhoneBilling.SERVER` écrira dans le registre de
factures **du serveur**. Passer un registre détaché à `closeDueDays` ne protège donc de rien pour le téléphone. De même,
`new OperatorDay(registre)` (constructeur gardé par le plan : `new PhoneBilling(registre, null)`) écrit dans le registre
du serveur.

### GameTests

| Appel | Registre de factures aujourd'hui | Opérateur à tarif non nul avec cartes actives à ce moment | À faire (tâche 2) |
|---|---|---|---|
| `PanneauOperateurGameTests:1226` `OperatorDay.SERVER.issue` (`unNouveauTarifNeVautQuAuLendemain`) | serveur | non : « Tarif Lendemain » a 2 cartes, tarif du jour clos 0 (le tarif n'est que celui de demain) ; les autres essais du lot sont synchrones et se rangent | `new OperatorDay(null, new PhoneBilling(null, détaché))` |
| `PanneauOperateurGameTests:1273` et `:1334` `new OperatorDay(registre).issue` | serveur (par le constructeur court) | non : registre d'opérateurs à part, sans carte | donner un registre détaché |
| `PanneauOperateurGameTests:1293` à `:1310` `install(new OperatorDay(registre))` puis `closeDueDays(détaché)` | factures détachées, mais le téléphone écrirait au serveur | non : sans carte | `new OperatorDay(registre, new PhoneBilling(registre, factures))` |
| `MaireTelephoneGameTests:795` `new OperatorDay(registre).issue` (`lePlafondVautAuLendemain`) | serveur (constructeur court) | non : opérateur local sans carte, tarif du jour clos 0 | donner un registre détaché |
| `PrelevementGameTests:471, 477, 526-539, 731, 800-813` ; `FactureElectriciteGameTests:191, 764-768` ; `MaireElectriciteGameTests:830, 1062` : `DailyDebit.closeDueDays` | détaché, mais `OperatorDay.SERVER` passe aussi | non, **tant que** les essais du téléphone se rangent (aucun opérateur à ces lots) ; un essai du téléphone raté qui laisse un opérateur à tarif non nul ferait écrire des factures au registre du serveur | rien à changer ; `@AfterBatch` strict dans `AbonnementGameTests` |

- Les seuls essais qui fixent un tarif sur le registre du serveur ne fixent que celui de **demain**
  (`PanneauOperateurGameTests:1114, 1218, 1253` ; `MaireTelephoneGameTests:450, 478`) et rangent leur opérateur.
- Des GameTests avancent `EconomyClock` sur plusieurs tics (Écho et sa modération jusqu'à 400 jours, entre autres) : le
  tic du serveur peut alors clore des jours, ou la paie se mettre en pause (saut de plus de 26 h). Aucun de ces essais ne
  fixe de tarif : rien à facturer.
- `SalaireGameTests` appelle `PayrollService.closeDueDays`, qui ne touche pas au prélèvement.

### E2E sur serveur dédié (le point qui casse)

`E2eTelephone` : `Dev` fonde « Mairie » et fixe le tarif de demain à **7**. Cartes nominatives actives de Mairie d'un
autre que le fondateur : **`Usager`** (émise au panneau) et **`Photographe`** (`e2etel remettre`, lot T4). La carte de
`Dev` (lot T5) est gratuite, la SIM sans nom prépayée, la demande de `Voisin` refusée. Tout cela se passe juste avant
l'étape du trésor, et les deux joueurs sont alors déconnectés (`Photographe` garde sur elle le reste de ses 100 cuivres,
52 attendus).

| Moment | Ce qui se passera après T6 (déduit du code, **non joué**) |
|---|---|
| Trésor, premier minuit (`E2eTresor:864`, `frontiere 100`) | jour clos au tarif 0 : aucune facture ; le tarif 7 entre en vigueur |
| Trésor, second minuit (`E2eTresor:985`, `frontiere 30`) | 2 factures de 7 (`Usager`, `Photographe`), débiteurs partis, pièces seulement sur eux : 2 refus attendus (sauf pièces en attente ou au coffre-fort, non relevées) |
| Électricité, « Avant l'arrêt » (`E2eElectricite:1135`) | **échec** : `e2eelec factures Dev` rend toutes les factures publiques émises par `Dev`, donc aussi celles de Mairie ; le contrôle exige `n = 0` |
| Relance, démarrage (`-Pe2eHorloge` = trésor + 2 jours) | premier jour clos : réseau en marche, 2 factures de plus, 2 refus de plus ; second jour : `feToday` nul, rien (Q2) |
| Relance de l'électricité (`E2eElectricite:1183-1243`, `:1264`) | **échec** : liste exacte des factures, `refus = avant + 2`, `dues = 2`, `duesTotal`, ligne « Factures publiques dues : 2 » et journal `debit.refused:2` comptent les factures du téléphone |
| Relances de la monnaie et du commerce (`E2eElectricite.statsCorrigees`, `journalCorrige`) | passent tant que le téléphone ne fait que **refuser**. Un prélèvement **payé** au démarrage ferait échouer la preuve de `statsCorrigees` (montant public = coffre d'`Abonne`) |
| Étape du trésor, comptes (`E2eTresor:1121`) | un abonnement **payé** au second minuit depuis un coffre-fort ou une attente décalerait `coffres` ou `attente` ; à taxe 0, `receive` ne doit écrire aucune ligne au trésor (le second minuit exige 4 lignes exactement) |
| Quêtes à la relance (`E2eQuetes:1156`) | saut de plus de 26 h vers lundi : paie en pause, donc pas de prélèvement (journal `2026-12-04-5`, « saute de 149 h ») ; un saut plus court (relance un dimanche) clorait des jours, après tous les contrôles exacts |
| Étape du téléphone seule (`E2E_TELEPHONE_SEUL`) | aucun minuit au premier passage ; à la relance, le jour clos est à tarif 0 : **aucune facture**. Une preuve de l'abonnement « étape seule » demande son propre minuit |
| `E2eElectricite`, `Abonne` | sa **première** entrée appartient à l'étape de l'électricité (après le trésor) : le plan ne peut pas le prendre comme abonné de l'étape du téléphone |

`E2eCommerceServeur:466` écarte déjà les factures publiques. `E2eEcosysteme` ne déplace aucune horloge.

### Banc à deux clients et wiki

`duo-ombre` avance l'horloge de 24 h (`TelephoneShots:6362`) sur un monde neuf sans tarif : rien à facturer. Le monde du
banc est effacé à chaque lancement (sauf `-GarderMonde`). Dans le wiki, `ScenesEconomie` avance l'horloge, aucune scène
ne fixe de tarif de téléphone.

## F2 : `feToday` dit que le réseau a tourné

- `ElectricMachineBlockEntity.serverTick` (ligne 275) : l'antenne n'est `RUNNING` que si elle a payé son coût du tic ;
  `AntennaBlockEntity.afterTick` (lignes 179-188) note alors `breakdown.total()` par `PhoneOperators.noteTick`, 0 sinon.
- `energyPerTick` (ligne 151) = `AntennaLoad.of(antennaStandbyFe, antennaPerSimFe, cartes actives, trafic)` : la veille
  (40 FE par défaut) compte même sans carte ni trafic.
- `noteTick` (`PhoneOperators:584`) ajoute à `feToday` et marque le registre sale au changement de marche, sinon tous les
  20 tics ; `AntennaRecord.save` / `load` écrivent et relisent `feToday` ; `PhoneOperatorsTest:168` relit 7 FE.
- `DailyDebit.onServerStarted` clôt les jours avant tout tic : le premier jour rattrapé voit la consommation d'avant
  l'arrêt, `closeAntennaDay` la remet à zéro, les jours suivants lisent 0.

Limites, sans conséquence sur la règle : avec `antennaStandbyFe = 0` **et** `antennaPerSimFe = 0` (réglages permis), une
antenne en marche consomme 0 et rien ne serait facturé ; une antenne retirée emporte sa consommation du jour
(`removeAntenna`) ; au pire les 19 derniers tics avant un arrêt peuvent manquer.

## F3 : les avis du prélèvement

- `DirectDebit.present` (ligne 120) : au refus, `noteRefusal` puis, seulement si `refusals <= 1` (lignes 155-161),
  `payee.refused`, une ligne `debit.refused`, et l'avis au débiteur : tout de suite s'il est connecté, sinon
  `noteRefusedUnseen`. Un paiement d'absent passe par `noteDebitedUnseen`.
- `announce` (ligne 382), branché à la connexion (`onLoggedIn`, ligne 374), lit les deux listes ; un refus n'est rappelé
  que si la facture est encore due.
- `describe` (ligne 348) et les avis passent par `DebitPayee.describe` du genre inscrit : le motif affiché sera celui de
  `PhoneBilling`. Rien à compléter pour le débiteur.

Réserve : quand `receive` lève (caisse ou trésor plein), l'issue est `FAILED` : aucun refus n'est compté, `refused`
n'est pas appelé, aucun avis au débiteur. Le fondateur n'est prévenu que par `receive` lui-même, comme
`PowerBilling.receive` (lignes 416-421), donc **à chaque nuit et pour chaque facture** : avec une caisse pleine et
beaucoup de cartes, la file d'avis (`MAX_NOTICES` = 16) se remplirait de ce seul message.

Autre constat : une facture annulée à la présentation (créancier disparu) n'est dite qu'à un débiteur connecté.

## F4 : minuit sur le serveur du banc

- Code : `E2eTresorServeur.horlogeFrontiere` (ligne 312) règle l'horloge à `secondes` avant la frontière du jour en
  cours ; `DailyDebit.onServerTick` clôt tous les `RoleTimeTracker.PERIOD_TICKS` (20) tics. La commande est enregistrée
  sur tout serveur de développement (niveau 4).
- Observé, banc à deux clients (`2026-12-05-2.log.gz`, `Robin` et `Maelle`, horloge avancée par `horloge 1440`) :
  « Prelevement du 2026-12-05 » à 00:03:36, puis « l'horloge a recule » au retour à 0.
- Observé, serveur dédié de l'E2E (`2026-12-02-28.log.gz`) : deux clôtures à 00:35:21 et 00:35:58, au moment de l'étape
  du trésor, qui joue `frontiere` (les commandes RCON ne sont pas écrites au journal).
- Le F2 du lot T5 n'avait mesuré que `horloge <minutes>`, pas la clôture : la source du plan était trop faible, le fait
  tient.
- Pour la tâche 7 : deux `frontiere` successifs avancent de moins de 26 h (pas de pause) ; ne pas revenir en arrière
  entre deux minuits du scénario (un jour clos ne se rouvre pas). `e2etel duo minuit` n'est pas nécessaire.

## Écart relevé dans le scénario du banc (tâche 7)

À l'étape 7, glisser la SIM sans nom rend la carte nominative de `Maelle` à son inventaire (`PhoneSims.insert`) : elle
reste active, donc facturée à ce minuit. « Aucune facture » ne vaut que pour la SIM sans nom.

### Conséquences pour les tâches suivantes

Consignées dans le plan (section « Verdicts de la tâche 0 »).

## Tâche 1 : taxe téléphone (05/12/2026)

`/operator tax <pourcent>` (maire ou équipe, au lendemain, 0 à `phoneTaxMaxPercent`, défaut 20), ligne `phone.tax` au
journal de l'économie, taxe du jour et du lendemain dans `/operator list` et sauvegardées (`tax`, `nextTax`) ;
`MoneyTransfer.PHONE_TAX` et `TreasuryLedger.Kind.PHONE_TAX` prêts pour la tâche 2. `applyNextTax()` n'est encore appelé
par aucune clôture : `OperatorDay` le fera à la tâche 2.

| Preuve | Résultat |
|---|---|
| JUnit rouge (méthodes en bouchon) | 3 échecs sur 48 : les trois essais neufs |
| JUnit, suite complète | 2 155, aucun échec |
| Mutation `applyNextTax` qui ne vide pas la taxe du lendemain | `laTaxeDuLendemainEntreEnVigueurALaCloture` rouge, puis rendue |
| GameTests sans pack, mutation « droits de `setTax` retirés » | rouge : 1 sur 1 444, `seulsLeMaireEtLEquipeFixentLaTaxe` (« refusé : tx_c… ») |
| GameTests sans pack, code final | 1 444 réussis |

Entre les deux, une passe rouge a montré un défaut de l'essai lui-même (compte de lignes d'un journal plein), corrigé.
Pas joués : passe avec le pack, client, serveur dédié, E2E.

## Tâche 2 : facturation de minuit et créancier `phone` (05/12/2026)

À chaque clôture, `OperatorDay` émet les factures du jour (`PhoneBilling.issueDay` : une par carte active à titulaire
nommé, hors fondateur du moment, tarif non nul, réseau qui a consommé), puis fait entrer en vigueur la taxe puis les
tarifs du lendemain, puis clôt la consommation des antennes. Le créancier `phone` verse à la caisse de l'opérateur moins
la taxe (figée dans la référence) au trésor ; `EconomyLedger.phonePaid` compte les abonnements payés. Les appels directs
des essais relevés en F1 passent un registre de factures détaché.

À part (commit `c9bb35d`) : les clés `economy.oneforallsurvival.kind.phone.cap`, `.tariff`, `.owner`, `.remove`
manquaient depuis T2 ; essai JUnit rouge puis vert, qui couvre tout genre `KIND_PHONE_*`.

| Preuve | Résultat |
|---|---|
| JUnit rouge (bouchons) | 5 échecs sur 5 (`PhoneBillingRefTest`, `PhoneBillingRulesTest`) |
| JUnit, suite complète | 2 161, aucun échec |
| GameTests sans pack, bouchons (`05-023857`) | rouge : 12 des 13 essais neufs ; `uneSimSansNomNEstJamaisFacturee` (essai « rien ne se passe ») vert, prouvé par mutation |
| GameTests sans pack, code (`05-024351`) | 1 rouge : défaut de l'essai de l'absent (le coffre-fort suffisait seul) |
| GameTests sans pack, code final (`05-030726`) | 1 457 réussis |
| GameTests avec le pack, 59 fichiers de mods contre 16 (`05-032248`) | 1 457 réussis |
| Six mutations posées ensemble (`05-033854`), puis rendues (empreintes des trois fichiers identiques) | 7 rouges : émission après `applyNextTariffs` (`leTarifFactureEstCeluiDuJourClos`) ; carte `SUSPENDED` facturée (`uneCarteSuspendueAMinuitNePaiePas`, et JUnit) ; SIM sans nom facturée au fondateur (`uneSimSansNomNEstJamaisFacturee`, et JUnit) ; fondateur lu à la première vue de la carte (`lesCartesDuFondateurSontGratuites`) ; taxe lue au paiement (`laTaxeEstFigeeALEmission`, caisse 8 au lieu de 10) ; `receive` qui verse avant de vérifier (`caissePleineRendLeMontantEtLaFactureResteDue`, et `minuitPreleve…` par le double versement de cette mutation) |
| GameTests sans pack, après remise en place et rangement (`05-034403`, 03:44-03:47) | 1 457 réussis |

Pas joués : client, serveur dédié, deux clients, E2E (contrôles à recalculer en tâche 8 : le passage complet échouera
d'ici là, voir F1). Non couverts par un essai : la carte en erreur à l'émission (sa facture annulée) ; le paiement d'une
facture d'abonnement par l'objet facture.

Limites : veille et part par carte d'une antenne réglées à 0, rien n'est facturé (F2) ; le groupement de l'avis « caisse
pleine » est en mémoire (un redémarrage peut le redire le même jour).

## Tâche 3 : impayés, suppression, rappels et `/eco stats` (05/12/2026)

`PhoneBilling` lit les impayés au registre des factures (`unpaidByCard`, `unpaid`), rappelle au fondateur qui se
connecte le nombre et le total (`announceFounder`) et annule les factures dues à la suppression (`cancelDue`, appelé par
`OperatorCommands.remove` après le seul point de refus ; débiteurs prévenus du nombre). Un fondateur absent ne garde
qu'un avis de refus par opérateur (revue T1+T2, constat 2). `/eco stats` gagne la ligne des abonnements du téléphone.

| Preuve | Résultat |
|---|---|
| GameTests sans pack, bouchons (`05-035425`) | rouge : 5 des 6 essais neufs ; `changerDeFondateurBasculeLesCartesGratuites` (rien à bâtir pour lui) vert, prouvé par mutation |
| GameTests sans pack, code (`05-040134`) | 1 463 réussis |
| Trois mutations posées ensemble (`05-040711`), puis rendues (empreintes des deux fichiers identiques à celles du passage vert) | 3 rouges attendus : `unpaidByCard` qui compte l'autre carte du même titulaire (`lesImpayesSontParCarte`) ; `/operator owner` qui annule les factures dues (`changerDeFondateurBascule…`, témoin au registre du serveur) ; un avis de refus par facture pour un absent (`leFondateurRetrouveSesImpayesALaConnexion`) |
| JUnit, suite complète, code rendu | 2 161, aucun échec |

Pas joués : passe avec le pack, client, serveur dédié, deux clients, E2E.

Limites : le fondateur absent apprend le détail du premier refus seulement, puis le nombre et le total ; si tout est payé
avant son retour, il ne lui reste que cet avis. Le fondateur en ligne reçoit toujours un avis par facture.

## Tâche 4 : vues et protocole 17 (05/12/2026)

La vue du panneau porte par carte son régime (`BILLED`, `PREPAID`, `FOUNDER`) et ses impayés, puis le total (toutes
pages) et la taxe téléphone. L'état du téléphone porte `net.plan` (régime, tarif, tarif du lendemain, impayé,
suspension), pour le seul propriétaire déverrouillé. `phone.js` le borne (`cleanPlan`) sans encore l'afficher
(tâche 5). Protocole du mod : « 17 ».

| Preuve | Résultat |
|---|---|
| JUnit et GameTests sans pack, code (`05-044442`) | 2 166 JUnit, 1 466 GameTests, aucun échec |
| Mutations sur sept fichiers, posées ensemble (`05-050011`) : protocole resté « 16 », vue du panneau sans régime, impayés ni taxe, bornes négatives retirées, plan jamais envoyé, JSON sans les champs | 7 JUnit et 4 GameTests rouges, tous attendus (`lePanneauMontreLesImpayesParCarte`, `reglagesSansPlanVerrouilleOuTelephoneDUnAutre`, `unClientEn16EstRefuse`, `unClientDUnAncienProtocoleEstRefuse`) |
| Code rendu | fichiers identiques aux sauvegardes à l'octet près ; `compileJava`, `compileTestJava`, `compileDevcontentJava` réussis |

Pas joués : passe avec le pack, client, serveur dédié, deux clients (dont le relevé `duo-protocole`, mis à jour mais
rejoué en tâche 7), E2E.

## Tâche 5 : pages, Réglages et appli « Antenne » (05/12/2026)

Réglages, ligne « Abonnement » : « 7 cuivres par jour » (montants écrits par le jeu), « Prépayée » ou « Gratuite
(fondateur) », puis au besoin « Demain : … », « Impayé : … » et « Carte suspendue : seules les urgences passent » ; un
tiret sans ligne ou pour un autre que le propriétaire. Un montant long passe à la ligne, jamais coupé. Appli
« Antenne » : sous chaque carte « Prépayée » ou « Gratuite » (pas sous une carte désactivée) et « Impayé … », en tête
des cartes « Impayés : … » (toutes pages), dans l'onglet du tarif « Taxe téléphone : 20 % ». Le régime se lit dans
`regime`.

| Preuve | Résultat |
|---|---|
| `AbonnementPageTest` avant le code | 7 essais, 7 rouges |
| JUnit, suite complète (`gradlew test --rerun`) | 2 173, aucun échec |
| Banc Edge sans fenêtre (copie sans CSP, cadre 390 x 844, faux serveur `#mock`, touches par coordonnées) | 17 états, aucun échec : textes attendus, aucun texte d'abonnement débordant, boîtes envoyées au jeu à jour sous les lignes ajoutées, aucune erreur de page |
| Images regardées (17) | Réglages : sans ligne, tarif, tarif qui change, impayé, suspendue, prépayée, gratuite, gratuite avec dette, montants très longs, pas le propriétaire ; Antenne : avec et sans impayé, liste de 70 cartes, demandes et total, tarif avec et sans droit, montants très longs |

Pas joués : GameTests (aucun code Java de production changé), client avec MCEF, serveur dédié, deux clients (tâche 7),
E2E. Le faux serveur ne prouve pas la vue réelle : celle-ci est gardée par les essais de la tâche 4 et le sera à l'écran
par le banc de la tâche 7.

## Tâche 6 : repli sans MCEF (06/12/2026)

Feuille « Carte SIM » du repli (ouverte depuis les Réglages, qui n'ont pas la place d'ajouter des lignes à 320 x 240) :
les mêmes lignes que la page, montants écrits par le jeu, avertissements en rouge, chaque ligne en entier (à la ligne
sans jamais couper un montant ; « Retirer » descend sous elles). Un message de geste garde la priorité sur l'abonnement.
Panneau de l'opérateur : total « Impayés : … » en tête des cartes, sous chaque carte « Prépayée » ou « Gratuite » (pas
sous une carte désactivée) et « Impayé … » en rouge, « Taxe téléphone : 20 % » dans l'onglet du tarif. Le régime se lit
dans `regime`. Clé `phone.plan` retirée.

| Preuve | Résultat |
|---|---|
| Tests avant le code (`PhoneFallbackLabelsTest`, `OperatorPanelLayoutTest`) | 3 rouges sur les 54 essais des trois classes visées |
| JUnit, suite complète (`gradlew test --rerun --offline`) | 2 177, aucun échec |
| `compileJava compileTestJava compileDevcontentJava` | réussi |
| Essai réel d'un seul client sans MCEF, `abonnement-repli`, fr_fr, avec pack (`06-081040`, `run/frames-t6-abonnement-repli`) | « TOUT PASSE », 94 pas, 35 images, 0 texte fixe plus large que `FontEstimate` (40 textes) |
| Images regardées | 320 x 240 : suspendue (4 lignes), sans carte, panneau des cartes (haut, défilé), tarif ; 1280 x 720 : suspendue, prépayée |

Pas joués : GameTests, client avec MCEF, serveur dédié, deux clients (tâche 7).

## Tâche 7 : banc à deux clients `duo-abonnement` (06/12/2026)

Mode `duo-abonnement` de `TelephoneShots` (a = Robin, fondateur de Mairie ; b = Maelle, carte nominative de Mairie, une SIM
sans nom dans son inventaire), 6 minuits joués par `e2etresor horloge frontiere 3`, attentes par drapeaux. Commandes de
console `e2etel duo abonnement <nom> [donner <cuivres> | vider | sim]` (`E2eAbonnementServeur`, relevé `RelevesBanc.abonnement`).
Écart avec le plan : `<nom>` du joueur au lieu de `<role>`, et un `sim` de plus pour remettre la SIM sans nom.

| Preuve | Résultat |
|---|---|
| JUnit `RelevesBancTest`, `TelephoneBilanTest` | rouges d'abord (symboles absents), puis verts |
| `duo-abonnement`, passage `06-082733` (3 min 37 s sous le verrou) | a : TOUT PASSE, 112 pas, 8 images ; b : TOUT PASSE, 78 pas, 9 images ; 0 alerte du guet |
| Non-régression `duo` (T4), passage `06-083204` | a : TOUT PASSE, 228 pas, 42 images ; b : 133 pas, 21 images |
| Non-régression `duo-ombre` (T5, protocole 17 relu), passage `06-083838` | a : TOUT PASSE, 89 pas ; b : 105 pas |

Relevés du serveur (copiés du journal de a) : M1 `factures=0 tarif=7` ; M2 `deB=[…:7:PAID:0] caisse=7 pieces=13` ; M3
`dues=1 taxe=20 pieces=0` ; M4 (suspendue) `factures=2 dues=1 cartes=[SUSPENDED]` ; M5 `payees=3 taxes=[0;0;20] caisse=20
tresor=1 pieces=6` (attendu calculé sur le relevé d'avant) ; M6 `factures=4 dues=1 portees=1 cartes=[ACTIVE]`. À chaque
minuit `fondateur=0 sansNom=0`. Avis : b reçoit `debit.paid.held` puis `debit.refused`, a `operator.founder_unpaid`.
Images regardées : cartes de a (« Prépayée », « Gratuite »), « Impayé : 7 cuivres » chez b et sur la carte chez a, « Carte
suspendue », « Prépayée » chez b.

## Tâche 8 : bout en bout sur serveur dédié avec le pack (06/12/2026)

Contrôles de F1 recalculés d'après les chiffres du serveur, factures du téléphone comprises (Trésor, Électricité) ;
relevé `abonnements` (`RelevesBanc`) ; étape `abonnement()` du téléphone avec relance (`E2eTelephone`,
`E2eAbonnementServeur`).

| Passage | Résultat |
|---|---|
| JUnit, suite complète, `--rerun` | 2 182 essais, 0 échec |
| Étape du téléphone seule, monde neuf puis relance (`t8-seule-06-091003`, `t8-seule-06-092429`) | premier passage 154 réussis, relance 58 réussis, aucun échec (le dernier journal) |
| Complet, premier passage (`t8-complet-06-093212`) | 571 réussis, 1 échec : « Les ragoûts de l'étape sont retirés : 2 au lieu de 1 » (`E2eProtection`, nourriture) |
| Complet, second passage (`t8-complet-06-095741`) | 266 réussis, 1 échec : « Dev tue le zombie A à l'épée (vrais coups) » (`E2eProtection`, 42 coups, le zombie garde 20 PV) |

**Non prouvé** : aucun passage complet n'est allé jusqu'à sa relance ; les quatre cas de relance du complet (Trésor,
Électricité, Monnaie, Commerce après arrêt) ne sont donc pas vérifiés sur chiffres réels. Les contrôles de Trésor et
d'Électricité ont en revanche réussi au premier passage du complet. Les deux échecs relèvent de la protection : l'échec
des ragoûts est celui du passage complet du lot 5 (`lot-5.md`, point 8 : plusieurs ragoûts de même date fondus en
piles), pas relu ici ; l'échec du zombie vient de vrais coups d'un client, déjà vu au lot T2. Ni l'un ni l'autre n'a
été relié au téléphone, sans que ce soit prouvé.

Deux défauts des étapes neuves, corrigés : un second `forceload remove` sur un chunk non forcé empêchait l'écriture des
tickets de chunk des antennes (`data/chunks.dat` absent, Mairie et Lagon hors service à la relance) ; le téléphone de
Dev n'était pas en main à la relance.

## Tâche 9 : vérification finale, wiki, liste d'essais (06/12/2026)

| Passage | Résultat |
|---|---|
| JUnit, suite complète | non rejoué : 2 182 essais, 0 échec à la tâche 8 (`13f6dfc`) ; seul `devcontent` a changé depuis |
| GameTests sans le pack (`06-101113`) | 1 466 réussis, 0 échec |
| GameTests avec le pack (`06-101343`) | 1 466 réussis, 0 échec |
| Banc `duo-abonnement` (deux clients) | les deux clients « TOUT PASSE » |
| Captures `faceid`, `reseau`, wiki `telephone:fonder` | 0 échec ; images regardées (trois cartes du panneau, pas de doublon) |
| Complet, premier passage, trois fois (`t9-complet-06-105435`, `-06-111…`, `-112720`) | 571 réussis, 0 échec à chaque fois : première fois que le premier passage complet est entièrement vert |
| Complet, relance (`-112720`, la dernière) | 155 réussis, 1 échec : « Dev reprend le téléphone en main : main 0 air » |

Le complet atteint pour la première fois sa relance. Les relances de Trésor, Électricité, Monnaie, Commerce et Butin
réussissent, ainsi que le panneau et les impayés du téléphone. Un premier échec (trésor attendu à 0, relevé 401 en passe
complète) était un défaut de l'étape de la tâche 8 : corrigé en ne comparant au trésor que dans le passage du téléphone
seul.

**Échec restant** : à la relance du passage complet, le téléphone de Dev n'est plus dans la barre à l'étape « reprend le
téléphone en main » (barre relevée : pièces, outils, ragoût, joint, bobine, poisson, pain ; case 8 vide). Il avait été
remis plus tôt dans la même relance. Une étape intermédiaire d'un autre lot (restitution d'inventaire) le retire ; la
cause exacte n'a pas été cherchée. L'étape est en cause, non l'abonnement : les étapes de la page « Antenne » à la
relance, qui la suivent, ne sont pas jouées dans le passage complet. Elles le sont dans le passage du téléphone seul
(tâche 8). Non refait, conformément à la consigne.

**Non prouvé et limites** : minuit réel non attendu (horloge décalée) ; factures dues sans plafond de nombre ; mini PC
non mesuré ; Mac non essayé ; une veille à 0 n'est pas distinguée ; antenne cassée avant minuit = journée gratuite
(accepté par Killian le 05/12) ; pas de relecteur indépendant du wiki.

## Défaut de relance corrigé (08/12/2026)

**Cause** : aucune autre étape ne retirait le téléphone. C'est le pas d'avant, « Clic droit sur l'antenne, main vide »,
qui le déplaçait. `tenirVide()` cherche une case vide dans la barre. Au passage complet, la barre est pleine (objets des
autres lots en cases 0 à 7, téléphone en case 8). Il échange alors la case 8 avec une case vide du sac : le téléphone part
dans le sac. « Dev reprend le téléphone en main » ne le cherchait que dans la barre. Au passage du téléphone seul, la barre
a des cases vides : le téléphone ne bouge pas, d'où le vert.

**Correction** (`E2eTelephone.abonnementRelance`) : si le téléphone n'est pas dans la barre, l'étape le cherche dans le
sac (cases 9 à 35) et le ramène en case 8 par le même échange de case. Elle reprend le vrai téléphone de Dev, sans en
donner un autre ; l'ouverture qui suit (`e2etel photo devouvrir Dev`) ouvre bien la session du téléphone tenu.

**Preuve** : passage complet rejoué une fois, monde neuf `e2e-t6-complet6` (`t9-complet-08-193716`) : premier passage
571 réussis, 0 échec ; relance 183 réussis, 0 échec, « TOUT PASSE ». Le pas « Dev reprend le téléphone en main » passe,
et le téléphone de Dev s'ouvre ensuite (session 7, déverrouillé). Client sans MCEF : les pas de la page « Antenne » sont
dits non essayés, comme avant.
