# Lot maire M2 : bureau du maire, impôt, barème et réseaux, vérifications

Plan : [2026-12-10-lot-maire-2](../superpowers/plans/2026-12-10-lot-maire-2.md).

## Tâche 0 : preuves préalables

Faites le 10/12/2026 sur `19804f2` (copie de travail détachée de `main`), aucun code de production. Chemins sous
`src/main/java/dev/oneforallsurvival/` sauf mention. La sonde GameTest (F1, F4, F5) a été jetée après sa passe (jouée avec toute la
suite le 10/12 à 13 h 29 : 1751 essais requis passés, sonde comprise).

| Fait | Verdict | Conséquence |
|---|---|---|
| F1 | établi | aucune |
| F2 | établi | aucune |
| F3 | établi, liste ci-dessous | |
| F4 | établi | rappeler la garde d'échange avant de compter |
| F5 | **faux en partie** | voir ci-dessous |
| F6 | établi, avec une précision | aucune règle à ajouter |
| F7 | établi | aucune |

### F1 : `UsernameCache`

Sonde : `UsernameCache.getMap()` connaît le joueur d'essai qui s'est connecté, pas le faux joueur (`FakePlayerFactory`),
qui ne se connecte jamais : `connu=true`, faux joueur `connu=false`.

`ForgeInternalHandler.playerLogin` (sources de Forge 47.4.28) inscrit à chaque `PlayerLoggedInEvent` ; le fichier
`usernamecache.json` est dans le dossier du jeu, pas dans le monde.

### F2 : `Slot#isActive` faux côté client

Lu au `javap -c` d'`AbstractContainerScreen` (jar Forge 47.4.28 en noms officiels) : `render` ne dessine la case et ne
la retient comme `hoveredSlot` que si `isActive()` ; `findSlot`, seul chemin de `mouseClicked`, `mouseDragged` et
`mouseReleased` (glisser et double clic compris), saute les cases inactives ; les touches (chiffres, lâcher, copier)
agissent sur `hoveredSlot`. Le serveur (`AbstractContainerMenu.doClick`) ne regarde pas `isActive` : un client modifié
pourrait toujours déplacer ses propres objets, ce qui ne change rien au trésor. Réserve : `hoveredSlot` ne se remet à
jour qu'à l'image suivante.

### F3 : ce qui pilote l'écran du trésor (à adapter aux tâches 4 et 7)

`grep -rn "TreasuryScreen|TreasuryReasonScreen|TreasuryMenu" src/devcontent`, sous
`src/devcontent/java/dev/oneforallsurvival/dev/` :

- `E2eTresor` (lignes 395, 418-423, 686, 755-779, 921-978) ;
- `FilmEconomie` (1254-1275) ;
- `wiki/ScenesEconomie` (756-780, 1797-1799, 1864-1886) ;
- `DemoVisuels` (1992-2074) ;
- GameTests qui ouvrent le menu : `TresorBlocGameTests` (314, 322, 652, 710, 856), `AlerteDepenseGameTests` (240-247).

**`duo-mairie` (`TelephoneShots.composerDuoMairie`) ne touche pas l'écran du trésor** (aucune occurrence) : le plan le
citait, il n'y a rien à y adapter pour le protocole d'écran.

### F4 : priorité `HIGHEST` à la connexion

Sonde : un écouteur `PlayerLoggedInEvent` en `HIGHEST` voit les pièces encore en attente et rien dans
l'inventaire (`attente=true porte=0`) ; après l'entrée, elles sont livrées (`attente=false porte=7`).

`CommerceDelivery::onLoggedIn` et `DirectDebit::onLoggedIn` sont inscrits en priorité normale
(`OneForAllSurvival.java`, `addListener`). `TradeService.Events.onLoggedIn` (garde d'un échange, `TradeEscrow.recover`)
l'est aussi : la levée à la connexion passe avant lui et doit donc rappeler la garde elle-même.

### F5 : où vivent les pièces d'un joueur

Sonde : 300 cuivres dans la grille 2 x 2 et 200 au curseur, `PlayerCoins.held` vaut 0 ; après `closeContainer()`,
500. La grille 2 x 2 revient donc à la fermeture.

`PlayerCoins.held` couvre l'inventaire (armure et main gauche comprises) et les bourses de l'inventaire. Hors de lui :

- **la grille de fabrication 2 x 2 de l'inventaire** (permise par `MoneyStorageRules`) et la grille d'un établi : le
  fait supposé ne la citait pas ;
- **le curseur** d'un écran ouvert ;
- la **garde d'un échange** (`TradeEscrow`, sous `PlayerPersisted`) : vivante pendant l'échange, restée après un arrêt
  brutal ;
- les cases d'échange (`TradeService`) pendant l'échange.

Conséquence pour la tâche 1 : avant de compter, annuler l'échange, fermer l'écran **et** vider la grille 2 x 2
(`inventoryMenu.removed`) ; à la connexion, rendre la garde d'échange avant de compter.

### F6 : le maire sur les blocs des réseaux (107, terrain)

- Antenne : `phone/net/AntennaRules.mayManage` (maire compris) ; ouverture et casse (`AntennaBlock`).
- Poste : `grid/supplier/PowerRules.mayManage` (maire compris) ; ouverture et casse (`PowerStationBlock`).
- Compteur et disjoncteur **jumelés** : `PowerPairing.mayActOn` (lignes 134-148) finit sur `PowerRules.mayManage` : le
  maire les bascule et les casse, sauf s'il en est le **client**. Non jumelés : aucune garde, tout le monde les casse.
- Précision : un compteur ou un disjoncteur n'a pas d'écran de gestion à « ouvrir » ; l'inscription d'un abonné reste
  un geste d'ingénieur (`MeterBlock.use`, `BreakerBlock.engineerGesture`), maire non compris. C'est un métier, pas un
  arbitrage : aucune règle ajoutée.

### F7 : ordre de minuit

- `OneForAllSurvival.java` : `PayrollService::onServerTick` (ligne 120) et `onServerStarted` (121) inscrits avant
  `DailyDebit::onServerTick` (124) et `onServerStarted` (125), même période (`RoleTimeTracker.PERIOD_TICKS`) : la paie
  passe avant.
- Émetteurs dans l'ordre d'inscription (`LinkedHashMap`) : électricité (`PowerBilling.install`, ligne 148), téléphone
  (`OperatorDay.install`, 163), mairie (`TownDay.install`, 165).
- `DailyDebit.closeDueDays` : pour chaque jour dû, les émetteurs (`day` après `lastIssuedDay` seulement), puis les
  factures publiques, puis `setLastDebitDay` : une relance rattrape sans doubler. Un émetteur qui lève n'arrête ni les
  autres ni les factures.
