# Lot maire M2 : bureau du maire, impôt, barème et réseaux, vérifications

Plan : [2026-12-10-lot-maire-2](../superpowers/plans/archive/2026-12-10-lot-maire-2.md).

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

## Tâche 6 : le bloc « Bureau du maire »

Commit `e19c5e2`. Modèle et textures engendrés par `tools/gen_bureau_maire.py` ; identifiant `oneforallsurvival:treasury`
gardé. Forme par orientation (`TreasuryShape`), collision au meuble seul. Textes « Bureau du maire » ; « Trésor de la
ville » reste le nom de l'argent. F6 : le maire casse antenne, poste, compteur et disjoncteur (GameTests complétés).

- `TreasuryShapeTest` (le plan disait `TreasuryBlockShapeTest`), écrit après le code ; mutation (rotation en miroir) vue
  rouge, 2 essais sur 3, puis rendue.
- Capture sous verrou `10-190956` : 81 images, 0 échec (bloc aux quatre orientations, de près, en main, à l'inventaire ;
  écran et son cadre). La précédente (`10-181154`) avait 5 échecs pendant un gel du serveur intégré de 10 s
  (machine chargée), rejouée sans changement.

## Tâche 7 : deux vrais clients, puis serveur dédié avec le pack

Banc `duo-bureau` (`10-205413-deux-clients`, sans pack) : les deux clients « TOUT PASSE » (12 images et 38 étapes chez
le maire, 17 images et 52 étapes chez le citoyen en client anglais), coupe-circuit sans alerte. Deux passages
précédents rouges : écran fermé par le prélèvement de minuit (l'essai le rouvre) et condition d'attente fausse.
Défaut trouvé aux images et corrigé (`5770b9e`) : au transfert d'un opérateur, le nouveau responsable lisait « fondé
par » à la place de « auparavant à ».

### Serveur dédié avec le pack

Étape `MAIRIE` reprise sur l'écran du bureau : le maire n'est plus opérateur, ouvre le bureau d'un vrai clic droit, fixe
la taxe (et, à l'étape seule, l'impôt à 2 % et une amende), verse 1000 cuivres à un absent.

- Étape seule (`mairie-seule-10-231850`) : premier passage 30 PASS et relance 8 PASS, « TOUT PASSE » aux deux. 12 lignes
  du registre relues à l'identique, taxe 5 %, impôt 2 % et amende 60 relus ; avis d'impôt 8s8c et 8s6c à la connexion ;
  absent 3500 -> 3440 puis 3325 ; maire 5000 -> 4910. Un premier essai rouge supposait la somme de l'absent sans les 500
  cuivres de départ.
- Passages complets avec le pack. `11-035528` (monde `e2e-maire2-complet4`) : 622 PASS, 1 FAIL à la dernière étape,
  « paillasse : établi d'ingénieur : clic droit : écran null ». Cause : `run-server/ops.json` de la copie de travail
  gardait un second opérateur (`Dev2`, origine non retrouvée), et la protection du point d'apparition
  (`spawn-protection=16`) refuse alors en silence le clic d'un joueur désopé. Opérateur retiré.
- `11-060913` (monde `e2e-maire2-complet5`, arbre fusionné à jour) : 673 PASS, 1 FAIL. Toute la mairie et la paillasse
  passent. L'échec est hors lot (étape des vivres : « ragout sans date » après 10 s) ; la même étape passait à
  `11-035528`. Cause non établie, pas de mode pour la rejouer seule.
- Passages précédents arrêtés sur un butin enterré non ramassé (instabilité déjà notée aux lots T2 et T4) puis sur les
  salaires dus, qui avaient consommé le versement de l'essai (corrigé : le trésor est complété).
- Relance sur `e2e-maire2-complet5` (`11-064928`) : 79 PASS, 1 FAIL « les dettes d'avant l'arrêt ». Défaut du harnais,
  introduit par ce lot : la mairie verse au trésor après la note du trésor, ce qui règle les salaires dus. La mairie
  réécrit maintenant aussi les dettes, le dû, ce qu'Agent porte et le coffre-fort (`E2eTresor.renoterAvantArret`).
- **Passage complet puis relance après cette correction** (`11-073104`, monde `e2e-maire2-complet6`, avec le pack) :
  premier passage **674 PASS, 0 FAIL**, relance **193 PASS, 0 FAIL**, « TOUT PASSE » aux deux.

## Tâche 8 : revue, wiki, passes complètes

### Revue critique (captures des cinq onglets et des fenêtres, atelier `maire:bureau`)

- Défaut : « Taxe sur la richesse » ne disait ni ce qui est taxé ni la part exemptée. Corrigé : « Impôt coffres-forts »
  et une bulle qui dit ce qui est imposé et les 500 cuivres exemptés.
- Laissé, à juger par Killian : montant d'un versement saisi en cuivres (aperçu en coupures dessous), registre écrit en
  cuivres, écran fermé par le prélèvement de minuit, ligne « Refus d'obtempérer » juste à la largeur.

### Passes

- JUnit : 2542 essais, 0 échec (arbre `9772402`).
- GameTests : 1845/1845 sans le pack et 1845/1845 avec (11/12, avant la fusion des derniers commits M4).

### Wiki

Page « Le bureau du maire », pages « L'impôt sur les coffres-forts » et « Le barème des amendes », étapes au bureau dans
les réseaux, les taxes, les annonces et le registre. 24 images d'atelier (joueur Robin), regardées une à une.
`check_wiki` 0 erreur ; `shoot_wiki` 205 pages, 0 défaut, essai interactif 0 défaut ; flux « Wiki » vert, page publiée
relue (`data/maire.json` et une image). Pas de relecture indépendante (aucun sous-agent permis).

L'export des recettes de l'atelier n'a pas été repris : il ne liste que les recettes de table et de l'établi
d'ingénieur, et les objets de police sont passés à leur propre établi (lot P2 en cours), ce que `build_visuals` refuse
tant que le chapitre Policier les montre comme recettes de table. À régler avec ce lot.

## Non prouvé et limites

- Aucun vrai minuit attendu : les essais avancent l'horloge.
- Les pièces posées au sol ou confiées à un autre joueur échappent à l'impôt.
- Banc à deux clients sans le pack ; l'opérateur téléphonique y est fondé par la console.
- Forfait et responsable : joués à l'écran sur un opérateur (banc à deux clients), pas sur un fournisseur d'électricité.
- Mac, pack complet sur le mini PC : jamais lancés. Aucun jar exporté.

## Relecture indépendante du wiki (11/12)

Faite contre le code ; les écarts du wiki sont corrigés. Défauts de code relevés :

- Corrigé : « Derniers mouvements » du bureau affichait la clé brute pour une contravention payée
  (`gui.oneforallsurvival.desk.kind.fine` absente ; essai `TownDeskMoveKindsTest`).
- Noté : le rattrapage de l'impôt sur les pièces portées s'arrête à `TownLevyData.KEPT_DAYS` (30 jours clos), alors
  que `payMaxMissedDays` vaut 400.
- Noté : le motif au registre de l'économie s'écrit « impot N % de … », sans accent (`TownLevy.record`).
- Noté : les captures `maire/townhall-chat` (avant l'impôt) et `maire/liste-maire` (pseudo « Dev ») sont à reprendre
  au prochain passage de l'atelier.

À faire avec le wiki de la police (lot P2, tâche 10) : `WikiExports.lireRecettes` n'exporte que les catalogues de
l'établi d'ingénieur et de la paillasse ; ajouter `BenchKind.POLICE` (poste `etabli_police` ou équivalent, à
connaître de `check_wiki.py`, `build_visuals.py` et `blocks.js`) avant de reprendre l'export, puis passer les blocs
`recipe` du chapitre Policier à l'établi et retirer « tout se fabrique à la table de craft ».
