# Lot maire M3 : preuves préalables (tâche 0)

Lues le 11/12 sur `724146d`, Forge 47.4.28.

## F1. Aucun champ existant ne peut porter le motif : établi

`PowerActionPacket.text` est borné à 64 caractères (`MAX_WIRE_TEXT`), `OperatorActionPacket.arg` à 36 (`MAX_ARG`).
Un champ `reason` à part est nécessaire.

- `PowerActionPacket` : aucun appelant hors de la classe ne le reconstruit champ par champ (fabriques seulement).
- `OperatorActionPacket` : **si**. `new OperatorActionPacket(session, action, arg, value)` est appelé par
  `AntennaBridgeMessages`, `PhoneWebScreen`, `OperatorPanelScreen`, deux essais JUnit, `AppliAntenneGameTests` et
  `PanneauOperateurGameTests`. Le constructeur court à quatre arguments prévu par le plan est donc indispensable, et les
  écrans qui agissent au nom de la ville doivent passer par le constructeur long.

## F2. Un écouteur `LOWEST` de `BlockEvent.BreakEvent` : établi

`ForgeHooks.onBlockBreakEvent` (lu dans le jar de sources) poste l'événement dans tous les modes, créatif compris, et
`ServerPlayerGameMode.destroyBlock` s'arrête s'il est annulé. Sonde jetable (GameTest, jamais commitée), en survie puis
en créatif : bris annulé par un écouteur `LOW`, le témoin `LOWEST` (sans `receiveCanceled`) ne reçoit rien et le bloc
reste ; bris libre, il le reçoit une fois et le bloc part.

Réserve : `Item.onBlockStartBreak` peut encore retenir le bloc **après** l'événement (objet d'un autre mod). Aucun objet
du pack n'a été vérifié sur ce point.

## F3. Qui pilote les deux panneaux : liste

| Pilote | Panneau | Au nom de la ville ? |
|---|---|---|
| `MaireElectriciteGameTests` (prix posé par le maire) | électricité | **oui** (tâche 2/5 : motif) |
| `PanneauOperateurGameTests` (tarif réglé par le maire, cartes refusées au maire) | antenne | **oui** pour le tarif (tâche 2/5) |
| `PosteGameTests` (caisse), `RaccordementGameTests` | électricité | non (fondateur ; le maire n'y agit que sur les blocs) |
| `AppliAntenneGameTests`, JUnit `AntennaBridgeMessagesTest`, `OperatorViewTest`, `OperatorPanelLayoutTest` | antenne | non |
| `E2eElectricite`, `E2eTelephone`, `TelephoneShots`, `FilmEconomie`, `DemoVisuels` | les deux | non (le fondateur chez lui) |
| `wiki/ScenesEconomie`, `wiki/ScenesTelephone` | les deux | non (fondateur) |

Méthode : recherche des quatre noms (écrans et paquets) dans `src/devcontent` et `src/test`, puis lecture des usages
d'un maire. Rien dans `tools/` ni dans `wiki/tools/`.

## F4. Les chemins du maire sur le réseau d'un autre : **faux**, deux chemins manquaient

La liste annoncée (panneaux de poste et d'antenne, jumelage, bascule, bris) est juste pour ce qu'elle cite, et le
guichet (`AntennaRules.mayTakeTill` : fondateur ou équipe), les cartes SIM (`mayManageCards` : fondateur) et l'antenne
principale lui sont bien fermés ; l'appli Antenne n'ouvre que son propre opérateur (`byFounder`). Mais il peut aussi :

1. **reposer le matériel d'un autre** : l'objet d'un poste ou d'une antenne démonté reprend son réseau
   (`PowerStationBlock.setPlacedBy`, `AntennaBlock.setPlacedBy`, ouverts à `mayManage`) ;
2. **fonder au nom d'un autre** : sur le poste ou l'antenne neufs qu'un joueur vient de poser, le maire qui valide la
   fondation fait naître le réseau au nom du poseur (`PowerStationBlock.found`, `AntennaBlock.found`).

Conséquence (plan corrigé) : quatre gestes ajoutés à la fin de `FieldGesture` (`PLACE_STATION`, `PLACE_ANTENNA`,
`FOUND_SUPPLIER`, `FOUND_OPERATOR`). La pose est un geste de bloc (l'ingénieur n'inscrit rien) ; la fondation se fait au
panneau (le grade de maire prime).

Autre écart : le client connecté n'apprend **rien** d'une bascule ni du jumelage ou du bris d'un disjoncteur (le plan
supposait qu'il recevait déjà l'avis du geste). Il est donc prévenu pour ces gestes-là.

## F5. Protocole réseau : établi

`BenchNetwork.PROTOCOL` vaut `"25"` sur `724146d` et sur `origin/main` au 11/12. Pendant les tâches 0 et 1, le lot police P2 a pris `"26"`. La tâche qui ajoute `reason` prend la
valeur libre suivante au moment de son rebase, et corrige les lectures des bancs (liste de la leçon sur le protocole dans
`tasks/lessons.md`). Les tâches 0 et 1 ne changent aucun paquet.

## Tâche 5 : à deux vrais clients (mode `duo-reseaux`, 11/12)

Serveur dédié sans le pack, protocole `28`. a = Robin (fondateur et ingénieur, client `en_us`), b = Maëlle (maire sans
droits d'équipe, `fr_fr`). Lancement : `deux-clients.ps1 -Mode duo-reseaux -LangueA en_us`. Deux passages, chacun
`TOUT PASSE` des deux côtés (93 pas et 14 images pour a, 97 pas et 21 images pour b), `guet.log` à 0 alerte
(`11-124138` avant la correction ci-dessous, `11-133743` après).

**Joué par de vrais gestes dans les deux clients** (pose, clic droit, touches tapées, clics aux boutons et au lien du
tchat, bris tenu) : pose du poste et de l'antenne et fondation ; compteur posé, abonné inscrit, jumelage au testeur,
accord, acceptation ; tarif et abonnement du fondateur ; plafond du courant depuis Réseaux avec confirmation ; forfait au
panneau de l'antenne de a (« Fixer » sans motif : rien ; avec : 7 cuivres) ; coupure puis rétablissement au poste de a
(« Couper » sans motif : rien) ; antenne de a cassée accroupie à la pioche ; registre (`/townhall log`) et tableau de la
mairie lus par a (« Sur le terrain ») ; fournisseur confié à la maire puis rendu ; suppressions en deux temps de
l'opérateur puis du fournisseur, a déconnecté puis reconnecté (avis lu, 5 cuivres reçus) ; bureau refusé à a ; bureau de
b fermé au retrait du grade et plus rouvert.

**Imposé au serveur** (RCON), donc pas prouvé comme geste : terrain, grades, objets donnés, 100 cuivres donnés à b,
tableau posé, salaires à zéro, compteur et disjoncteur du tiers posés par `setblock`, le client simulé « Tiers »
(`fournisseurdessai abonner`), trois minuits forcés (`e2etresor horloge frontiere 3`), retrait du grade, téléportations.
Les relevés d'état (`e2emairie fournisseur` et `operateur`) ne font que lire.

**Chiffres relevés** : minuit 2, prix ramené de 1 argent à 3 cuivres, b débitée de 5 (100 -> 95), caisse du fournisseur
à 5 ; la facture du tiers (sans argent) reste due et a en est prévenu ; après les suppressions, le minuit 3 ne prélève
rien à b.

**Défaut trouvé et corrigé.** L'en-tête de l'onglet Réseaux affichait « Plafonds : courant 3 cuivres » dès la
confirmation, alors que le plafond du jour était encore de 2 argent (le panneau du poste, lui, dit bien « Demain »).
Les valeurs de l'en-tête sont celles de demain : il commence désormais par « Demain : » dès qu'un des deux plafonds a un
changement annoncé. `TownDeskCapsHeaderTest` : 1 échec sur 2 avant, vert après ; images `r08` (annoncé) et `r26` (après
minuit) au second passage. Suite JUnit complète verte (2591 essais).

**Vu, non corrigé** (antérieur au lot) :

- depuis le bureau, une suppression écrit aussi au tchat le message de la commande avec son lien « Confirmer la
  suppression », en plus de l'écran de confirmation ;
- la suppression d'un opérateur à la caisse vide dit « paid to you into your safe » à un fondateur sans coffre-fort ;
- les textes enregistrés (registre, annonces) restent en français chez le client anglais : voulu.

**Non vérifié** : avec le pack ; le panneau d'antenne et le poste à d'autres échelles d'interface ; un second abonné
humain (le tiers est simulé) ; l'effet sur une consommation non nulle (0 FE pendant tout le banc).

## Tâche 6 : bout en bout avec le pack, passes complètes (11/12)

**Pas ajouté à l'E2E (`E2eMairie`, `E2eMairieServeur`)**, dans l'étape MAIRIE entre le trésor et l'électricité : un
absent (« Passeur »), fondateur de deux réseaux (fournisseur « Cale », opérateur « Balise ») ; le maire (vrai client,
désopé, Dev rendu citoyen pour que la décision 4 n'efface pas le registre) lit Réseaux, baisse le plafond de 3, change
le prix de Cale au bureau, fixe le tarif de Balise au panneau avec un motif, casse l'antenne, supprime les deux réseaux.
Puis Passeur se connecte et lit ses six avis, chacun une fois. L'étape rend le grade, le statut d'opérateur, les 41 cases
une à une (`ecarts=0`) et le plafond, et ne laisse aucun réseau. Relance : lignes du registre relues à l'identique,
réseaux toujours absents, aucun avis, rien refacturé (Passeur garde ses 500).

**Chiffres.** Avec le pack, serveur dédié + 1 client réel, monde neuf :

- étape seule (`E2E_MAIRIE_SEULE`) : premier passage 41 réussis, 0 échec ; relance 9 réussis, 0 échec ; `ops.json` ne
  contient que Dev ;
- passage complet : premier passage 652 réussis, 1 échec (voir ci-dessous) ; la relance du passage complet n'a pas été
  jouée (le lanceur s'arrête au premier échec du premier passage) ;
- GameTests : 1938 sur 1938 sans le pack, 1938 sur 1938 avec le pack ;
- JUnit : 2591 essais, 1 ignoré, 0 échec, 0 erreur (`earlywindowTest` non rejoué : à jour, résultats du 10/12).

**Échec du passage complet : hors lot, non imputé.** `police : ouvrir les menottes : menotte : lu true, attendu false`
(`E2ePolice.liberer`, lot P2, tâche 9) : la clé en main, le clic droit n'a pas libéré le figurant étourdi. Les pas qui
précèdent (matraque, taser, menottes, porte) passent. Aucun code de ce lot n'y touche, mais le rejeu seul sur la base
(`E2E_POLICE_SEULE`) n'a pas pu être fait : le verrou était pris par une autre session et la file comptait sept lignes.
À rejouer avant toute imputation.

**Défaut du banc trouvé et corrigé.** La graine du monde est tirée au sort : au premier essai, des feuilles de chêne à
l'emplacement du bureau ont fait refuser la pose du trésor en silence (« position=aucune »). Le banc dégage maintenant
l'aire en air au-dessus de la dalle avant toute pose.

**Non vérifié** : la relance du passage complet ; le rejeu seul de l'échec de police ; `earlywindowTest`.


## Tâche 7 : revue critique, wiki, liste d'essais (11/12)

### Revue critique (écrite d'après les images des tâches 2, 4 et 5, regardées une à une)

- **Lisibilité** : les deux panneaux avec leur champ « Motif » et l'onglet Réseaux tiennent à 320 x 240, 640 x 360 et à l'échelle 4 ; le plafond de demain est annoncé « Demain : »
  (défaut corrigé à la tâche 5). Rien de coupé dans l'état final.
- **Gestes et clics** : couper un abonné chez un autre = ouvrir le poste, écrire le motif, un clic. Plafond du courant = un bouton, une saisie (valeur et motif), une confirmation si c'est une baisse.
  Jugé raisonnable.
- **Un réseau parmi 40** : 4 par page, courant puis téléphone, sans recherche ni filtre (décision 11 du plan). 40 réseaux font 10 pages. **Gardé** : un serveur de l'ouverture
  ne comptera pas autant de réseaux (un par joueur au plus) ; à reprendre s'il dépasse une douzaine.
- **Registre noyé par un disjoncteur basculé en boucle** : confirmé par la lecture du code, aucune limite (une ligne par bascule d'un disjoncteur jumelé, `FieldDecisions.onPaired`).
  **Non corrigé** : fusionner des lignes ferait mentir « une ligne par geste » ; le registre existe justement pour montrer un maire qui abuse, et l'équipe peut le corriger.
  Signalé à Killian (liste d'essais, section C) et noté en limite.
- **Appli Antenne du téléphone** : elle n'ouvre que l'opérateur du joueur lui-même (`OperatorPanels.openFromPhone`) ; un maire n'y règle jamais le tarif d'un autre, donc pas de trou de motif.
- **Manques face au cahier (107, 102, 103)** : liste des réseaux, plafonds, prix ramené, modification, suppression en deux temps, motif, confirmation, chaque décision au registre :
  tout est couvert. Rien de trouvé en plus.
- **Trouvé par la revue du wiki contre le code** : la fiche du registre disait « les gestes physiques du maire n'y entrent pas » (faux depuis la tâche 1) ; l'article Réseaux disait
  que les plafonds ne se règlent qu'à l'onglet Taxes (faux depuis la tâche 4) et qu'un « chaque geste demande un motif » valait pour tout. Corrigés.

### Wiki

Article neuf `maire/terrain` ; articles `maire/reseaux`, `maire/registre-public`, `economie/fournisseur`, `telephone/operateur` mis à jour. Immédiat : couper, accepter, détacher, changer de responsable, supprimer.
Au lendemain : prix, abonnement, tarif, plafonds, taxes. Chaque « jamais » relu dans le code : motif jamais exigé au fondateur ni sur un bloc, jamais d'inscription par un faux joueur,
jamais de caisse retirée par le maire.

### Captures (12/12, runWikiStudio, Robin, `maire:terrain`, `maire:terrain-avis`, `maire:bureau`)

21 images, aucun échec (`termine.json`), un seul passage utile (le premier, à 04:00, a été coupé par le coupe-circuit : l'explorateur Windows a pris le premier plan, quelqu'un se servait du PC ; rien à imputer au code). Publiées : `terrain-poste-vide`, `terrain-poste`, `terrain-antenne`, `terrain-registre`, `terrain-avis`, `bureau-reseaux` (reprise : plafond du courant baissé depuis l'onglet, en-tête « Demain : »). Regardées une à une face à leur légende ; Robin a joué pour de bon « Couper » (avec motif) et « Fixer » (6 cuivres, motif) aux vrais panneaux, la ligne du registre est celle du jeu.
Réserve : l'avis du fondateur (`terrain-avis`) part de `FieldDecisions.record` appelé pour Maelle (elle ne clique pas) ; le message est celui du jeu, mais le réseau cité (« Courant de la Baie ») n'est pas celui de la scène précédente : la légende le dit « autre exemple ». Les images des autres onglets du bureau n'ont pas été republiées.
Repères : `reperes.json` a gagné trois entrées pour ces images ; aucun article ne les affiche (le relecteur les juge mal placées en hauteur : sans effet tant qu'aucun bloc `hero` ne s'en sert).

### Relecture par un autre agent (lecture seule, contre le code)

Écarts trouvés et corrigés : « clients : 2 (+1) » ne compte jamais les clients coupés (le +1 = demandes, un client coupé reste compté, et le commentaire de `TownDeskView.Network` est faux) ; une ligne de prix ou de tarif n'est pas « Sur le terrain » ; la fondation d'un réseau au nom d'un autre manquait à la liste ; « le motif est exigé à l'antenne » ne valait que pour le tarif ; l'onglet s'appelle « Tarif et caisse » ; la note « un ingénieur règle sans motif » ne vaut pas à l'antenne ; le registre ne garde pas le texte français ; l'équipe est soumise comme le maire ; la légende de l'avis. Contrôles : `check_wiki` 0 erreur, 0 défaut ; `shoot_wiki` et `--essai-interactif` voir ci-dessous.

### Non prouvé et limites

- Un vrai minuit jamais attendu (les essais l'avancent) ; le pack complet sur le mini PC ; Mac.
- **Relance du passage complet de l'E2E avec le pack : non jouée** (1 échec hors lot en police P2, `E2ePolice.liberer`).
- Un ingénieur qui n'est pas maire règle toujours le tarif d'un autre au poste, sans motif ni registre (`PowerRules.mayManage`).
- Un matériel détruit autrement qu'à la main n'écrit rien ; `Item.onBlockStartBreak` d'un autre mod pourrait écrire une ligne à tort (non vérifié sur le pack).
- Un disjoncteur basculé en boucle écrit une ligne à chaque bascule.
- `TownDeskView.Network.pending` : commentaire faux (« ou sont coupés »), sans effet sur le jeu ; non corrigé (wiki seulement dans ce travail).
- Aucun export de jar.
