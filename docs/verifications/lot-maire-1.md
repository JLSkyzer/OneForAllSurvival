# Lot maire M1 : registre public et annonces, vérifications

Plan : [2026-12-05-lot-maire-1](../superpowers/plans/archive/2026-12-05-lot-maire-1.md). Ce fichier est celui du lot maire ;
`lot-m1.md` est celui du médecin.

## Tâche 0 : preuves préalables

Faites le 09/12/2026 sur `974d3f6` (copie de travail détachée de `main`), aucun code de production. Chaque fait du plan
est « établi » ou « faux, voici la conséquence » ; les chemins sont sous `src/main/java/dev/oneforallsurvival/` sauf mention.

### F1 : liste des gestes du maire qui changent un état — faux en partie (deux chemins de plus)

Commande : `grep -rn "mayGovern|canDoMayorWork|isMayor|appointMayor|removeMayor" src/main`.

| Geste | Fichier, ligne de l'effet | Où lire la valeur « avant » |
|---|---|---|
| `/power cap` | `grid/supplier/PowerCommands` 301, effet 310 (`setNextPriceCap`) | `registry.priceCap()` et `nextPriceCap()` |
| `/power tax` | idem 326, effet 334 (`setNextTaxPercent`) | `registry.taxPercent()` et `nextTaxPercent()` |
| `/power set … price|subscription` | idem 386, effets 405 et 417 | `supplier.nextPrice()` ou `price()` (les lignes 404 et 416 le calculent déjà dans `before`) |
| `/power owner` | idem 438, effet 458 (`setFounder`) | `supplier.founderName()` |
| `/power remove` puis `confirm` | idem 492 (demande), 520 (confirmation), effet 535 (`remove(...)`) | nom du fournisseur, caisse, clients (`Removal`) |
| `/operator cap`, `tax`, `set … tariff`, `owner` | `phone/net/OperatorCommands` 350/359, 378/386, 396/406, 427/446 | `tariffCap()` et `nextTariffCap()`, `taxPercent()` et `nextTaxPercent()`, `op.tariff()`, `op.founderName()` |
| `/operator remove` puis `confirm` | idem 481 (demande), 514 et 519 (confirmation), effet 534 | idem |
| `/role mayor set` | `role/RoleCommands` 239, effet 249 (`appointMayor`) | `appointMayor` rend l'ancien maire |
| `/role mayor remove` | idem 260, effet 263 (`removeMayor`) | `removeMayor` rend le maire retiré |
| Retrait au trésor (dépense motivée) | `economy/town/TreasuryActionPacket` 95 à 130 (`CoinActions.apply` 124), ligne 127 appelle `note` (133 à 148) | `account.total()` lu à la ligne 123 |
| `/eco treasury give` et `take` (équipe) | `economy/town/TreasuryCommands` 196 (effet 212) et 220 (effet 229) | `account.total()` |

**Chemins trouvés en plus du plan (le plan les croyait absents) :**

- `grid/supplier/PowerActionPacket.setPrice` (261, effet 273) et `setSubscription` (284, effet 296), derrière
  `mayTariff` (249) : fondateur, équipe, puis tout ayant droit non client (ingénieur, **maire**). Un maire qui fixe un tarif
  par le panneau du poste change une règle commune sans passer par `/power set`.
- `phone/net/OperatorActions.setTariff` (207, effet 213), derrière `AntennaRules.maySetTariff` (fondateur, maire, équipe).

**Établi :** `RoleBook.appointMayor` n'est appelé que par `RoleCommands` (hors essais) ; un fournisseur ou un opérateur ne
sort du registre que par la confirmation de `remove` ; le trésor ne change que par `TreasuryActionPacket` (retrait ou
dépôt, `TownBlockRules.mayOpenTreasury` : maire et équipe) et `/eco treasury give|take` (niveau 2). Les droits
« physiques » (poser, ouvrir, casser un poste ou une antenne : `PowerRules.mayManage`, `AntennaRules.mayManage`) ne changent
aucune règle commune. La publication Écho « comme Mairie » par le téléphone (`EchoService` 209 à 211, `EchoActions` 70) reste hors
registre, comme le plan le décide (question 5).

**Conséquence :** tâche 2, les deux panneaux écrivent leur ligne quand l'auteur est le maire ou l'équipe et pas le fondateur.

### F2 : un motif facultatif laisse valides toutes les formes actuelles — établi, deux précisions

Commande : recherche des commandes et des appels Java de `src/devcontent` (le dossier `src/test` n'en contient aucun).
Vingt fichiers d'essais les touchent (194 lignes), dont `MaireElectriciteGameTests` (56), `MaireTelephoneGameTests` (47),
`wiki/ScenesMaire` (17), `TresorSocleGameTests` (12), `E2eTresor` (9).

- Formes par commande : `power cap 5`, `power tax 5`, `power set "X" price 3`, `power owner "X" Nom`, `operator tax 5`,
  `role mayor set @a[name=…]`, `role mayor set Nom`, `eco treasury give 500 motif`. Aucun nœud actuel n'a d'enfant après
  son dernier argument entier, texte ou `word` ; un `greedyString` facultatif y reste donc sans ambiguïté.
- **Précision 1** : `power remove` et `operator remove` ont **déjà** un `greedyString` obligatoire (le motif, puis
  `confirm` comme mot réservé : `PowerCommands` 481, `OperatorCommands` 469) ; `eco treasury give|take` aussi
  (`TreasuryCommands` 82 à 89). Le « motif facultatif » du plan ne vise que `cap`, `tax`, `set`, `owner` et `role mayor set`.
- **Précision 2** : les essais appellent les méthodes Java directement avec une `CommandSourceStack` : `OperatorCommands.setTax`
  (`AbonnementMaireGameTests` 132 à 149), `setTariff` et `setCap` (`MaireTelephoneGameTests` 789 et 791), `setOwner`
  (`AbonnementGameTests` 782, `AbonnementVuesGameTests` 198), `requestRemove` et `confirmRemove` (`AbonnementGameTests` 897
  à 900, `MaireElectriciteGameTests` 617 à 631, `MaireTelephoneGameTests` 666 à 672, 849 à 859). Changer ces signatures casserait
  la compilation de `devcontent` (leçon du 2026-12-05 : chercher aussi le nom qualifié). **Conséquence :** surcharges.

### F3 : effets de bord des annonces automatiques sur les essais existants — établi, risque faible

- Messages : les essais lisent par clé (`messagesRecus().contains(...)`, `filter`, `combien`). Un seul contrôle d'absence :
  `AbonnementGameTests` 550 (« aucun second avis ») ; il suit un tirage de jour (`issueDay`), aucun geste de la mairie.
  Une annonce reçue en plus ne casse donc aucun essai relu.
- Écho : tous les lots d'`EchoGameTests` vident le livre à leur montage (`vider`, ligne 197) et nomment leur maire par
  `RoleBook.appointMayor` (lignes 144 et 783), sans passer par la commande. `ModerationLog` est comparé avant et après dans le
  même essai (`EchoModerationGameTests` 170 à 186, 478 à 481) : `publishOfficial` y ajoute une ligne
  `OFFICIAL_POSTED` (`EchoService` 264), jamais entre les deux lectures.
- E2E : le chat est relevé par clé (`E2eElectricite.recevoir`, `E2eTelephone.recevoir`) ou par sous-chaîne
  (`E2eTresor.chatContient`, lignes 631, 780, 832, 905, 1020, 1337, 1382) ; aucune sous-chaîne attendue ne ressemble à une
  annonce. Les `role mayor set|remove` par RCON des étapes (`E2eTresor` 695, 1034, 1158 ; `E2eTelephone` 686, 717, 2430) produiront
  une annonce automatique chacune, au chat de `Dev` et sur Écho ; `E2eTelephone` relit Écho par identifiant.
- **À faire :** `RoleGameTests` (nomination par commande, lignes 345 à 375) écrira au registre et aux annonces réels du
  monde d'essai : ranger registre et annonces dans leur `@AfterBatch`. Les essais qui comptent un total global gardent leur lot.

### F4 : face « Annonce » du tableau 3 x 2 — faux pour les mots longs, établi sinon

Mesure : un JUnit jetable (supprimé, non commité) appelle `TownBoardLayout.layout` avec la table de la police
(`PoliceVanilla`), une section de titre, une section de texte (mots), le pied « Clic droit pour lire ». Panneau : 172 x 84 px de
texte, échelle de 1 à `MIN_SCALE` = **0,75** (le plan disait 0,7).

| Cas | Échelle | Lignes | Hauteur / 84 | Résultat |
|---|---|---|---|---|
| titre court + 3 lignes de texte (89 car.) | 1,0 | 5 | 43,0 | tient |
| titre 48 car. avec espaces (255 px) seul | 1,0 | 3 | 25,0 | tient |
| titre 48 car. « WWWWW » (268 px) seul | 1,0 | 3 | 25,0 | tient |
| titre 48 car. + texte 280 car. de mots courants | 0,85 | 11 | 82,45 | tient, sans marge |
| titre 48 car. + texte 280 car. de mots de 2 lettres | 0,85 | 11 | 82,45 | tient |
| titre 48 « W » + texte 280 car. de mots larges | 0,85 | 11 | 82,45 | tient |
| titre court + texte 280 car. | 0,85 | 10 | 74,8 | tient |
| titre court + texte 140 car. | 1,0 | 7 | 61,0 | tient |
| **titre 48 « W » collés** (288 px) seul | 0,75 | 2 | 12,0 | **déborde** : 216 px sur 172, `shortened` vrai |
| **titre 48 car. + texte 280 « x » sans espace** (1 680 px) | 0,75 | 3 | 18,75 | **le texte disparaît** (« texte complet » faux) |

**Cause :** `TownBoardLayout.pack` ne coupe jamais un mot (`balance` rend `null` quand un morceau seul dépasse la ligne) ;
au repli final, `layout` n'écrit que la tête des sections non facultatives, sans contrôle de largeur. Review Focus 3 du plan
(« texte de 280 pile », « sans espace ») tombe donc sur ce défaut. **Conséquence :** tâche 5, couper un mot trop large par
caractères ; échelle minimale 0,75 ; titre sur une à trois lignes.

### F5 : taille et durée d'un registre de 5 000 lignes — établi

Mesure : un JUnit jetable (supprimé) construit 5 000 `CompoundTag` de la forme prévue au plan (auteur, sujet, `target`,
`before`, `after`, montant, bénéficiaire, motif de 200 caractères), les écrit par `NbtIo.writeCompressed` dans un fichier,
douze fois (les deux premiers essais écartés), puis les relit.

| Motifs | NBT brut | Fichier compressé | Construire + écrire (médiane, min à max) | Relire |
|---|---|---|---|---|
| texte français répété | 2 398 790 o | 170 622 o | 65,7 ms (56,2 à 86,4) | 16,7 ms |
| 200 lettres aléatoires (pire cas) | 2 398 790 o | 867 559 o | 106,1 ms (93,6 à 109,3) | 23,4 ms |

Poste de développement, JVM d'essai de Gradle, disque local : ce sont des mesures, pas une promesse pour le serveur. Le
`SavedData` s'écrit sur le fil du serveur à l'enregistrement : jusqu'à environ 0,1 s de pause tous les enregistrements
sales. `townRecordLines` = 5 000 reste acceptable.

### F6 : annonces dues à la connexion, après les avis existants — établi avec réserve

- `JoueurDeTest.rejoindre` (125 à 165) appelle `placeNewPlayer`, qui poste le vrai `PlayerLoggedInEvent` ; les messages reçus
  pendant l'entrée sont gardés dans `messagesALaConnexion()` (152, 175). Le relevé distingue clé (message traduisible) et texte.
- **Réserve :** les écouteurs de connexion du mod s'inscrivent à des endroits différents ; celui d'Écho (`EchoService` 117)
  s'inscrit à l'appel de `EchoService.install()`, lancé depuis `PhotoActions.install()` (71), et non avec les autres dans
  `OneForAllSurvival` (110 à 218). L'ordre n'est donc pas garanti par la place dans ce fichier. **Conséquence :** inscrire
  `AnnouncementDelivery::onLoggedIn` avec `EventPriority.LOW`.

### F7 : étapes de l'E2E, taxe des étals, horloge — faux en partie

- Ordre du passage complet (`E2eClient` 757 à 975) : réparation, vivres, réseau, ville, exploration, monnaie, commerce, butin,
  quêtes, téléphone, **trésor**, électricité, soins, à terre, protection, arrêt. Relance : protection, réparation, vivres, réseau,
  ville, exploration, commerce, monnaie, trésor, butin, électricité, téléphone, quêtes, arrêt.
- Taxe des étals : `E2eCommerce` 1259 exige `sales_tax = 0` (1259) et `tresor = 0` (1263) ; l'étape de la mairie ne peut donc venir
  avant le commerce, et ne doit pas laisser de taxe en vigueur.
- Trésor : `E2eTresor` 1156 à 1165 réécrit les références de relance (`E2eCommerce.noterStatsAvantArret`,
  `E2eMonnaie.noterCoffreAvantArret`) et 1177 à 1195 écrit `run-e2e/e2e-tresor.txt` (`relance=`, `tresor=`, `registre=`). Tout ce
  qui bouge le trésor après cette étape, sans réécrire ces références, rend la relance rouge (leçons des 2026-11-19 et 2026-12-06).
- Horloge : les minuits sont joués par `e2etresor horloge frontiere` (`E2eTresor` 867 et 988, `E2eTelephone` 2047) ; un minuit joué
  après le trésor clôturerait des jours de paie et de facturation avant l'arrêt et fausserait `relance=` (`E2eTresor` 1177).
  `E2eQuetes` ne déplace l'horloge qu'à la relance (1156, 1192).
- Le bloc du trésor, nécessaire au retrait d'1 000 cuivres, est posé par l'étape du trésor et relu à la relance (1265).
- **Conséquence :** l'étape de la mairie se place **après le trésor et avant l'électricité**, réécrit les références de relance
  en sortie, ne joue aucun minuit au complet (le minuit se joue en passage seul ; au complet, la taxe fixée se lit à la
  relance, dont le rattrapage clôt deux jours), et ses relevés de totaux globaux se limitent au passage où leur valeur est connue.

### Plan corrigé avant la tâche 1

`docs/superpowers/plans/archive/2026-12-05-lot-maire-1.md` : « Base » (protocole 19 lu, 20 au policier, 21 au maire), tableau « Verdicts
de la tâche 0 », tâche 2 (panneaux de tarif, surcharges, motifs déjà obligatoires, rangement des essais), tâche 4 (priorité
`LOW`), tâche 5 (échelle 0,75, mots coupés, protocole), tâche 6 (place, références de relance, pas de minuit au complet), nom de ce
fichier (`lot-maire-1.md`).

### Non prouvé

- Aucun lancement de Minecraft à la tâche 0 : F6 se prouve à la tâche 4 (GameTest qui fait partir puis revenir un joueur) et la
  face « Annonce » dans un vrai client à la tâche 5.
- Les mesures F4 portent sur la table de police du plan de test (`PoliceVanilla`, ASCII et lettres accentuées du français),
  pas sur le client réel ; F5 sur des données synthétiques, non sur un serveur chargé.

## Tâche 1 : registre public des décisions (09/12/2026)

- Code : paquet `dev.oneforallsurvival.townhall` (`TownRecord`, `TownRecordArchive`, `RecordAuthor`, `RecordSubject`,
  `RecordText`, `TownHallCommands`), `EconomyConfig.townRecordLines` (5 000, de 10 à 100 000), clés de langue
  `command.oneforallsurvival.townhall.*` (fr et en), `RoleCommands.playerName` rendu public.
- JUnit (`./gradlew test --tests 'dev.oneforallsurvival.townhall.*'`) : `TownRecordTest` 12 essais et `RecordTextTest` 7, tous verts.
  Mutations vues rouges sur `TownRecordTest` : numéro relu à 1 au chargement (3 échecs : `leNumeroNeRepartJamaisEnArriere`,
  `leNumeroSuitLaPlusHauteLigne…`, `unSujetInconnuNePerdPasLaLigne`) ; débordement qui jette sans archiver (2 échecs :
  `debordeVersLArchiveSansPerte`, `unEchecDEcritureGardeLaLigneEnMemoire`). Restauration vérifiée (`grep MUTATION` = 0).
- GameTests `RegistreMairieGameTests` (lot `maire_registre`, 4 essais : lecture par un citoyen, correction réservée à
  l'équipe, page au-delà de la dernière, registre détaché) : lot `maire_registre:1 (4 tests)` joué dans la passe complète sans
  pack du 09/12 à 22:26 (journaux `build/lancements-minecraft/09-222613`) : 1 615 essais, aucun des quatre en échec.
  Seul échec de la passe : `azerolamachinetombeenpanne` (`UsureGameTests`, « FAULT attendu, vu RUNNING »), usure des machines,
  code non touché par cette tâche ; pas rejoué sur la base (non prouvé que c'est un essai instable). Pas de passe avec le pack
  (tâche intermédiaire : essais ciblés seulement ; les passes complètes sont aux tâches 6 et 7).
- Non fait à cette tâche : la ligne « dernière annonce » de `/townhall` (tâche 4) ; la taxe sur les ventes y est lue dans la
  configuration (`TownTaxes` arrive à la tâche 3).

## Tâche 2 : les gestes du maire s'inscrivent au registre, alerte de dépense (09 et 10/12/2026)

- Code : `townhall/TownHall` (façade `decided` et `spent`, motif facultatif, écouteur des annonces vide jusqu'à la tâche 4),
  `townhall/SpendAlert` (règle pure), `economy.treasurySpendAlert` (1 000 cuivres, 0 = coupée), motif facultatif sur
  `/power cap|tax|set|owner`, `/operator cap|tax|set tariff|owner` et `/role mayor set`, lignes écrites aussi par
  `power|operator remove confirm`, `/role mayor remove`, `/eco treasury give|take`, le retrait au trésor et les deux panneaux
  de tarif (maire ou équipe qui n'est pas le fondateur).
- JUnit (`./gradlew --offline test --tests 'dev.oneforallsurvival.townhall.*'`, après rebasage sur `5b9ab4b`) :
  `SpendAlertTest` 7, `RecordTextTest` 7, `TownRecordTest` 12, aucun échec.
- GameTests : `RegistreGestesGameTests` (lots `maire_gestes`, `maire_gestes_b`) et `AlerteDepenseGameTests` (lots
  `maire_alerte` à `maire_alerte_4`, un par essai : le trésor est unique).
- Passe complète sans pack après rebasage, 10/12 à 03:44 (`build/lancements-minecraft/10-034409`) : 1 639 essais, un seul
  échec, `azerolamachinetombeenpanne`.
- Passe complète avec le pack (`runGameTestServer -PwithPack`), 10/12 à 03:54 (`10-035404`, 60 fichiers de mods contre 19
  sans le pack) : 1 639 essais, le même seul échec.
- Mutations vues rouges, puis sources remises :
  - ligne écrite avant le contrôle de borne dans `PowerCommands.setTax` : `unrefusnecritrien` rouge (passe `09-233636`,
    « 0 % → -1 % » inscrit) ;
  - `spentToday` qui compte tous les auteurs : `SpendAlertTest.leTotalDuJourNeCompteQueSonAuteurEtQueLesDepenses` rouge ;
  - plus d'alerte pour la dépense découpée : 2 essais de `SpendAlertTest` rouges (sur 6 à ce moment).
- `UsureGameTests.azerolamachinetombeenpanne` (« FAULT attendu, vu RUNNING ») : rouge dans toutes les passes complètes finies
  jouées dans cette copie les 09 et 10/12, dont celle de la tâche 1 ; son code n'est pas touché par les tâches 1 et 2. Il n'a pas été
  joué seul (aucun filtre d'essai trouvé dans le projet) et sa cause n'est pas établie. L'essai attend `FAULT` cinq tics
  après avoir mis l'état de la machine à 0,0001 (`UsureGameTests` 81 à 99, lot à lui seul, `usure_panne`).
- Non prouvé : aucun client réel (cette tâche n'ajoute aucun écran ; le message d'alerte se verra au parcours de la tâche 6).

## Tâche 3 : taxe sur les ventes fixée par le maire, au lendemain (10/12/2026)

- Code : `townhall/TownTaxes` (donnée du monde : taxe en vigueur et du lendemain, bornée à la lecture), `townhall/TownDay`
  (émetteur de minuit `town`, inscrit après l'électricité et le téléphone), `/townhall tax sales <pourcent> [motif]`
  (maire ou équipe), `/townhall` montre la taxe et celle du lendemain, `StallTrade` lit `TownTaxes`,
  `economy.salesTaxMaxPercent` (20). `salesTaxPercent` n'est plus que la valeur de départ, elle aussi bornée à ce maximum.
- JUnit (`./gradlew --offline test`, complet) : succès ; `TownTaxesTest` 4 essais, `RecordTextTest` 7, `SpendAlertTest` 7,
  `TownRecordTest` 12, aucun échec.
- GameTests `TaxeVentesGameTests` : lot `maire_taxe_ventes` (4 essais) et `maire_taxe_ventes_b` (rattrapage).
  `EtalVenteGameTests` remet `TownTaxes` à zéro autour de son lot de la taxe.
- Mutations vues rouges dans un même passage (`build/lancements-minecraft/10-041503`, sans pack), puis sources remises :
  - `StallTrade` qui lit encore la config : `rattrapageappliqueunefois` rouge (« 10 % de 40 cuivres au trésor, vu 0 ») ;
  - `applyNext` appelé à chaque tic : `lataxevautaulendemainetuneseulefois` rouge (« rien n'entre avant minuit : 5 puis
    Optional.empty »).
  Le troisième rouge de ce passage, `azerolamachinetombeenpanne`, est celui que `d3b9bdf` corrige sur `main`.
- Passe verte, 10/12 à 04:33, sur `d3b9bdf` plus la tâche (`runGameTestServer` sans pack,
  `build/lancements-minecraft/10-043348`) : 1 644 essais, tous réussis, dont les 5 de `TaxeVentesGameTests`.
- Non prouvé : pas de passe avec le pack (tâche intermédiaire, aux tâches 6 et 7) ; aucun client réel (la commande et ses
  messages se verront au parcours de la tâche 6) ; le minuit est joué par `closeDueDays` à un instant calculé, pas attendu.

## Tâche 4 : annonces officielles et annonces automatiques (10/12/2026)

- Code (`1ee5e0c`) : `townhall/Announcements` (donnée du monde : 100 gardées, « vues », plafond du jour, frein horaire),
  `AnnouncementRules`, `AnnouncementTexts`, `AnnouncementDelivery` (chat, connexion en priorité `LOW`, Écho avec
  `Origin.ANNOUNCEMENT` ou `AUTOMATIC`), `/townhall announce <titre> | <texte>`, `/townhall announcements`, dernière
  annonce sur `/townhall`, réglages `mayorAnnouncementsPerDay` (3), `announcementLoginHours` (24), `announcementTitleMax`
  (48), `announcementTextMax` (280), `autoAnnouncementsPerHour` (6). `TownRecord` garde jusqu'à 500 caractères pour la
  ligne `ANNOUNCEMENT` (un motif reste à 200 : sans cela le texte d'une annonce aurait été coupé au registre).
- JUnit (`./gradlew --offline test`, complet, avant la passe verte) : succès ; `AnnouncementRulesTest` 5,
  `AnnouncementTextsTest` 5, `AnnouncementsTest` 7.
- GameTests : `AnnoncesGameTests` (lot `maire_annonces`, 6 essais) et `AnnoncesAutoGameTests` (lot
  `maire_annonces_auto`, 4 essais) ; `RoleGameTests` vide les annonces après son lot qui nomme un maire par commande.
- Mutations vues rouges, groupées, puis sources remises :
  - annonce automatique comptée au plafond du maire : `AnnouncementsTest` 2 échecs, et `changerunetaxelannonce` rouge
    (« hors du plafond du maire ») ;
  - connexion sans `markSeen` : `laconnexionmontrelesannoncesde24huneseulefois` rouge (« jamais deux fois »).
  Passe rouge `build/lancements-minecraft/10-045027` (sans pack) : 1 665 essais, ces deux seuls échecs.
- Passe verte sur le code final (`runGameTestServer` sans pack, 10/12 à 05:00, `build/lancements-minecraft/10-050022`) : 1 665
  essais, tous réussis.
- Non prouvé : pas de passe avec le pack (tâche intermédiaire, aux tâches 6 et 7) ; aucun client réel (mise en forme du
  chat, `/townhall announcements` à l'écran et copie sur la page Écho se verront au parcours de la tâche 6).
- Limite connue : en jeu, une commande tapée au chat tient en 256 caractères (code vanilla, non essayé dans un client) ;
  il reste environ 235 caractères pour « titre | texte », moins que les 280 du texte. La console n'a pas cette limite ;
  la saisie complète en jeu viendra avec le bureau du maire (lot M2).

## Tâche 5 : le tableau de la mairie montre la dernière annonce (10/12/2026)

- Code (`a9fe057`) : `TownFinances.Snapshot` porte la dernière annonce (titre, texte, numéro) ; `TownFinancesPacket` la borne à
  la construction (`announcementTitleMax`, `announcementTextMax`) et ne coupe rien à la lecture ; `TownBoardRenderer` alterne
  les faces « Trésor » et « Annonce » toutes les 10 s (horloge du client, « Trésor » seule sans annonce) ;
  `TownBoardLayout.announcement` range le titre (1 à 3 lignes), le texte par mots (mot trop large coupé par caractères,
  « … » si tout ne tient pas à l'échelle 0,75) et le pied « Clic droit pour lire » ; le clic droit donne en un message les
  comptes, l'annonce entière, les trois dernières lignes du registre et « [Lire le registre] ». Point d'extension
  `TownBoardBlockEntity.notices()` retiré (jamais rempli). Protocole « 23 ».
- Protocole : le plan et la consigne prévoyaient « 21 ». Au rebasage, `origin/main` était à « 22 » (lot M3, dont le
  commentaire réservait « 21 » au maire) : la valeur libre suivante est « 23 », essais et relevés du banc mis à jour
  (`TelephoneReseauGameTests`, qui tient lieu de `unClientEnAncienProtocoleEstRefuse`, `AbonnementVuesGameTests`,
  `PoliceReseauGameTests`, `E2eTelephone`, `E2eTelephoneServeur`, `TelephoneShots`).
- JUnit (`./gradlew --offline test`, complet) : succès ; neufs : `TownFinancesPacketTest` 3 essais, 6 dans
  `TownBoardLayoutTest`. Mutations vues rouges (mot jamais coupé par caractères, titre non borné au paquet) : 4 échecs
  (3 de mise en page, 1 du paquet), sources remises.
- GameTests neufs : `uneAnnoncePartAuxClients` (lot `tableau_mairie_annonce`), `leClicDroitDitTout`
  (`tableau_mairie_annonce_clic`).
- Mutations vues rouges, groupées (`build/lancements-minecraft/10-053818`, sans pack), puis sources remises : serveur qui
  ne met pas l'annonce dans l'instantané (`uneannoncepartauxclients` : « le paquet n'est pas arrivé ») ; clic droit sans
  l'annonce (`leclicdroitdittout` : « l'annonce entière »). Seuls ces deux essais échouaient.
- Passe verte sans pack après rebasage (`10-054636`) : 1 688 essais, tous réussis.
- Passe verte avec le pack (`runGameTestServer -PwithPack`, `10-055424`) : 1 688 essais, tous réussis.
- E2E du trésor : ses relevés comparent maintenant les montants seuls (`Snapshot.accounts()`) et le début du message du
  tableau. Non rejoué (tâche 6).
- Vrai client (`runWikiStudio -x verifierCalquesEcran -PwikiSeul=maire:tableau-annonce`, scène neuve de `ScenesMaire`,
  fenêtre sur l'écran de droite, coupe-circuit sans alerte), à 4 blocs, images regardées : titre de 48 caractères et texte
  de 280, puis « Eau / Coupée. », sur les quatre orientations ; mots sans espace (48 « W » et 280 « x ») ; face « Trésor »
  en alternance ; message du clic droit au chat. Prises avant le rebasage (le dessin du tableau n'a pas changé depuis).
  - [quatre orientations](lot-maire-1/tableau-quatre-cotes.png) (en haut le plus long, en bas le plus court ; sud, nord,
    est, ouest)
  - [mots sans espace](lot-maire-1/tableau-sans-espace.png), [clic droit](lot-maire-1/tableau-clic.png)
- Défaut trouvé à l'image et corrigé : le pied, brun clair, se lisait à peine, et plus du tout sur les côtés est et ouest
  (faces assombries par le jeu) ; il est maintenant bleu foncé, repris en capture.
- Écarts : `RecordText.shortLine` (au clic droit, la ligne du registre d'une annonce ne redit pas son texte) ; le tableau
  montre la dernière annonce sans limite d'âge, annonces automatiques comprises (le plan dit « la dernière annonce ») ; le
  clic droit joint le chat d'une annonce de 280 caractères : il remplit une bonne part du chat.
- Non prouvé : serveur dédié et second joueur (tâche 6) ; client anglais devant le tableau ; pack côté client.

## Tâche 6 : bout en bout de la mairie sur serveur dédié avec le pack (10/12/2026)

- Étape neuve `E2eMairie` (commandes `e2emairie`, `E2eMairieServeur`), jouée seule (`E2E_MAIRIE_SEULE=1`) ou dans le passage
  complet, entre le trésor et l'électricité, puis rejouée après un redémarrage (`-Pe2eHorloge` du passage précédent).
- Prouvé par un serveur dédié et un vrai client : nomination (chat, une ligne au registre) ; taxe à 5 % annoncée (chat, Écho)
  et achat du même jour à 0 ; passé minuit (étape seule), achat taxé à 5 % et trésor crédité ; annonce manuelle lue au chat,
  au tableau (image) et sur Écho, reçue une fois par un joueur absent à sa connexion ; retrait de 1 000 cuivres par le vrai
  paquet, alerte à l'opérateur et motif au registre ; `/townhall log` lu par un simple citoyen, comparé ligne à ligne ; fin
  de mandat annoncée, la taxe reste ; après redémarrage, registre relu à l'identique, taxe 5 % appliquée à un achat, et un
  nouveau joueur ne reçoit pas les annonces de plus de 24 h.
- Étape seule, code final (`mairie-seule-10-100732`) : premier passage 25 PASS, 0 FAIL ; relance 6 PASS, 0 FAIL.
- Passage complet (`mairie-complet-10-092543`, `-PwithPack -PwithMcef -PsansWebDisplays`) : premier passage 640 PASS,
  0 FAIL ; relance 188 PASS, 0 FAIL. Il rejoue l'essai du trésor modifié à la tâche 5.
- GameTests après rebasage (jusqu'à `1e4975f`, police tâches 6 et 7, M3) : 1 733 requis réussis sans pack (`10-103211`) et
  avec le pack (`10-104231`).
- Images : [tableau](lot-maire-1/e2e-tableau.png), [Écho](lot-maire-1/e2e-echo.png).
- Ce que les passes précédentes ont trouvé (défauts des essais, pas du mod) : un opérateur ouvre la gestion de l'étal
  d'autrui ; un téléphone neuf est déchargé et verrouillé ; le maire de l'essai accumulait un salaire aux taux laissés par
  l'essai du trésor ; les relevés d'Écho comptaient les annonces de la mairie comme des publications de joueurs ; ces
  annonces repoussent la photo d'Écho sous le bas de l'écran, où sa vignette n'est pas demandée (comportement voulu).
- Écarts : Dev achète à l'étal du maire au lieu de vendre ; minuit n'est passé que dans l'étape seule ; Écho n'est lu dans la
  page qu'au passage complet (relevé serveur dans l'étape seule) ; pas de mutation rouge propre au bout en bout (les
  comportements ont les leurs aux tâches 1 à 5) ; la dépense crédite le trésor puis retire dans la même commande ; le
  salaire de maire est mis à 0 pendant l'étape puis rendu.
- Non prouvé : deux vrais clients côte à côte (le second joueur est simulé) ; client anglais.

## Tâche 7 : vérification de fin de lot, deux vrais clients, wiki (10/12/2026)

### Réponses de Killian

Recommandations retenues pour les 13 questions du lot (05/12/2026), appliquées aux tâches 1 à 6 : registre lu par tous, équipe sans nom, motif facultatif des commandes, taxe
au lendemain de 0 à 20 %, annonces à 3 par jour montrées 24 h à la connexion, annonces automatiques bornées à 6 par heure, alerte à 1 000 cuivres sans blocage.

### Deux vrais clients (`tools/minecraft/deux-clients.ps1 -Mode duo-mairie -LangueA en_us`)

Serveur dédié (sans le pack) et deux clients : Robin, citoyen, **en client anglais** ; Maelle, maire, en client français. Par de vrais clics et de vraies commandes :
Maelle pose son étal, y met 12 pains, offre 4 pains pour 100 cuivres et tape `/townhall tax sales 5 financer le port` ; Robin lit l'annonce, achète le jour même
(taxe encaissée 0, trésor 0), puis après minuit (taxe 5, trésor 0 → 5) ; la caisse de l'étal montre 195 à Maelle ; elle publie « Fête du port », que Robin lit au
chat, sur la face « Annonce » du tableau (« Right-click to read »), par clic droit et dans `/townhall log` ; sa commande de taxe est refusée.

- Côté client anglais : entêtes traduits (« [Town hall] », « Latest decisions », « Town hall record, page 1 of 1 »), textes enregistrés en français, comme prévu.
- Résultat : « TOUT PASSE » des deux côtés (`10-123831-deux-clients` : a 9 images et 25 pas, b 5 images et 23 pas, coupe-circuit sans alerte). La passe d'avant
  (`10-111134`) avait un seul échec, dans l'essai : le refus est envoyé par `sendFailure`, qui l'enveloppe, et la clé de traduction ne se lit plus.
- Images dans `run/frames-duo/` et `run-client2/frames-duo/` (non suivies par git), regardées.
- Limites : minuit est forcé par `e2etresor horloge frontiere 3` ; la nomination et l'horloge passent par la console ; sans le pack.

### Wiki

- Chapitre Maire : articles neufs « La taxe sur les ventes », « Les annonces », « Le registre public » ; « Le trésor et le tableau » (alerte de dépense, face
  « Annonce », clic droit) ; réseaux (motif facultatif, annonces automatiques) ; « Prévu » renommé en lots M2 à M4 et lot du policier. Économie (étal : taxe fixée par
  le maire) et téléphone (Écho : annonces de la mairie) mis à jour.
- La capture « mairie » créait une annonce automatique (nomination) que le tableau affichait : la scène vide les annonces après la nomination et attend la face « Trésor ».
- Défauts trouvés aux images et corrigés : l'alerte n'était pas jouée (le trésor posé par le décor n'était pas le trésor « noté » : ouverture refusée) ; `/townhall` et
  `/townhall log` dépassaient les dix lignes du chat (chat agrandi pour ces deux captures) ; recadrages des commandes de nomination et de réseau, que les annonces
  automatiques allongent désormais.
- Atelier du chapitre : 24 images, 0 échec (`10-121751`). `check_wiki.py` : 0 erreur, 0 avertissement ; `shoot_wiki.py` sur les pages touchées : 18 pages, 0 défaut.
  `shoot_wiki.py --essai-interactif` : 4 défauts « En jeu seulement : Prévu avant : false » sur le chapitre Téléphone, **identiques sur `HEAD` sans mes changements**
  (essai périmé, pas touché).
- **Écart : pas de relecture par un second agent** (aucun sous-agent permis à cette tâche) ; messages et chiffres relus par moi dans le code et les fichiers de langue.

### Essais

- JUnit complet, `./gradlew --offline test --rerun` (`> Task :test` exécuté) : 2 438 essais, 1 ignoré, 0 échec.
- GameTests sur l'arbre final (`2469708` et les changements de la tâche) : sans pack 1 741 requis réussis (`10-122207`), avec le pack 1 741 requis réussis
  (`10-124120`).
- E2E sur serveur dédié avec le pack : celui de la tâche 6 (640 PASS, 0 FAIL ; relance 188 PASS), non rejoué (aucun code du mod changé à la tâche 7).
- Mutations vues rouges : celles des tâches 1 à 5, ci-dessus ; la tâche 7 n'ajoute que des essais et du wiki.

### Non prouvé et limites

- Un vrai minuit n'a jamais été attendu (horloge injectée partout).
- L'archive du registre (`registre-mairie.txt`) n'a jamais été relue en jeu.
- L'alerte de dépense n'est pas gardée pour les membres de l'équipe hors ligne.
- Les annonces et le registre restent en français pour un client anglais.
- À deux vrais clients : sans le pack ; l'alerte de dépense, Écho et l'annonce à un absent n'y sont pas rejoués (tâche 6, second joueur simulé).
- Mac, pack complet sur le mini PC : jamais lancés. Aucun jar exporté.

