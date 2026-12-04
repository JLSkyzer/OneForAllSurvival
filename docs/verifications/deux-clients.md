# Banc serveur dédié + deux vrais clients : vérification

Demande de Killian du 02/12/2026 (« un serveur local avec deux clients qui se lance pour tester »), étendue le 03/12 :
automatiser les essais à deux joueurs de [à tester par Killian](../a-tester-par-killian.md) (sections A, B, C du lot T4 et
la ligne Messages du lot T3). Tout est du code de développement (`src/devcontent`, jamais dans le jar).

## Lancer le banc

```powershell
& .\tools\minecraft\deux-clients.ps1        # depuis la racine du dépôt
```

Le script fait **un seul lancement sous le verrou Minecraft** (`~/.claude/lancement-minecraft.txt`, file d'attente
comprise, relu juste avant d'écrire) : un serveur dédié, puis le client a, puis le client b 15 s après que la JVM de a
est née. Il démarre la garde de la souris (`guet.ps1`, la même que `lancer.ps1`), relève mémoire et processeur toutes
les 5 s, arrête le serveur par la console RCON (`stop`, jamais en tuant), vide le verrou à la fin même en échec, et
affiche le bilan des deux clients. Code de sortie : 0 fini, 1 refus ou échec, 2 alerte (garde ou mémoire libre sous
2 000 Mo : les clients sont fermés).

Paramètres : `-NomA Robin -NomB Maelle` (comptes hors ligne), `-Mode duo` (le scénario de `TelephoneShots` ; modes du
lot T5 plus bas), `-LigneFile` (la ligne déjà écrite dans la file d'attente), `-Plus` (propriétés Gradle en plus),
`-PositionA 8,40 -PositionB 1272,40` (fenêtres côte à côte dans la zone de travail du second écran), `-MaxMinutes 25`,
`-RamLibreMinMo 2000`.

Journaux : `build/lancements-minecraft/<jj-HHmmss>-deux-clients/` (`serveur.log`, `client-a.log`, `client-b.log`,
`guet.log`, `mesures.csv`). Images : `run/frames-duo/` (client a) et `run-client2/frames-duo/` (client b), non
versionnées. Monde du banc : `run-server/deux-clients/`, effacé à chaque lancement (le monde `world` de l'E2E n'est pas
touché).

### Propriétés Gradle ajoutées

| Propriété | Effet |
|---|---|
| `-PsansPack` | ne charge pas le pack (aucun mod en plus des dépendances du mod), même hors GameTests |
| `-PjvmXmx=<taille>` | `-Xmx` de la JVM du jeu (serveur 2G, clients 3G dans le banc) |
| `-Pclient2Nom=<nom>` | nom du joueur de `runClient2` (`Dev2` par défaut) |
| `-PtelephoneShotsRole=a\|b` | rôle du client dans le mode `duo` (a lance les gestes, b répond) |
| `-PtelephoneShotsAutre=<nom>` | nom de l'autre vrai joueur |
| `-PfenetrePosition=x,y` | position fixe de la fenêtre dans la zone de travail du second écran (`FenetreSecondEcran`) |

Mode `-PtelephoneShotsMode=duo` de `TelephoneShots`, avec `-PtelephoneShotsServer=127.0.0.1`. Les deux clients se
synchronisent par des **drapeaux** posés au serveur par la console RCON (`e2etel duo poser|drapeaux|oublier`). Un pas
raté n'arrête pas le scénario : les drapeaux suivants sont posés quand même ; seul un arrêt d'un client (exception,
garde, déconnexion imprévue) est publié à l'autre (`<rôle>_echec`).

### Commandes de console ajoutées (`e2etel duo …`, niveau 4, développement)

`alimenter <pos>` (l'antenne du banc tenue pleine à chaque seconde, faute du pack d'électricité), `contact <nom> <autre>
<affiché>` (carnet, aucun numéro dans la réponse), `parler <nom> <ms>` (trames de micro simulées au `VoiceService`),
`galerie <nom>`, `avion <nom> <on>`, `photos <nom>` (photos servies dont il est l'auteur), `pile <nom> <fe>`.

Lot T5 (`E2eEcosystemeServeur`, réponses de `RelevesBanc` : ni texte, ni pseudo, ni nom de canal, ni UUID) :
`pieces <nom>` (pièces portées) et `pieces <nom> <cuivres>` (les donne d'abord, comptées au registre comme un don de
l'équipe) ; `store <appli> <prix>` (publier ou changer le prix) ; `applis <nom>` (applis et achats du téléphone en main,
catalogue, achats au registre, total du puits) ; `echo <nom>` et `echo <nom> retirer` (l'équipe retire sa dernière
publication) ; `ombre <nom>`, `ombre <nom> pseudo <attendu>`, `ombre <nom> canal <canal>` (téléphone en main ; la valeur
comparée est masquée `***` dans le journal du client). L'horloge se décale par `e2etresor horloge <minutes>`.

### Modes du lot T5

`-Mode duo-echo`, `duo-ombre`, `duo-store` : `duo-echo` joue l'appli Écho dans la page (tâche 10), `duo-ombre` l'appli
Ombre (tâche 11), `duo-store` l'App Store et ses applis (tâche 12). Socle commun avec `duo` (opérateur, décor, antenne, carte, téléphone configuré par de vrais
clics), drapeaux de rendez-vous, protocole relu au serveur, relevés du mode par la console, bilan du pont, une image
`d00-<rôle>-<echo|ombre|store>-plomberie`.

Le journal du client masque (`***`) la valeur comparée à Ombre et **tout UUID**, commandes et réponses comprises.

## Mods chargés (sans le pack)

Relevé dans `logs/debug.log` de chaque JVM (« Found valid mod file ») :

- **Serveur** : minecraft, forge 47.4.28, oneforallsurvival, farmersdelight 1.20.1-1.3.4, voicechat 1.20.1-2.6.22,
  mixinextras 0.3.6.
- **Clients a et b** : les mêmes, plus **mcef** (la page du téléphone ; `-PwithMcef -PsansWebDisplays`).

Ce banc **ne prouve donc pas la compatibilité avec le pack** (Create, Embeddium, Oculus, etc.) : elle est couverte par le
bout en bout sur serveur dédié avec le pack et par les essais réels d'un client avec le pack.

## Faisabilité et ressources (mesurées)

Poste : Ryzen 7 5800X (8 cœurs, 16 fils), 31,9 Go de mémoire, RTX 4060, Windows 11 ; partagé avec d'autres sessions
(48 % du processeur occupé avant le premier lancement, 18,4 à 19,2 Go libres, aucune JVM). Relevés de `mesures.csv`
(mémoire de travail de chaque JVM ; processeur en part de la machine entière, 100 % = 16 fils) :

| Passage (03/12) | Durée sous le verrou | Serveur | Client a | Client b | Chromium (MCEF) | Mémoire libre min. | Processeur de la machine |
|---|---|---|---|---|---|---|---|
| 2 (scénario de base) | 5 min 20 s | 1 674 Mo, 3,0 % moy. (28 % max.) | 1 482 Mo, 6,9 % (22 %) | 1 699 Mo, 8,8 % (30 %) | 533 Mo | 11 437 Mo | 69 % moy., 100 % max. |
| 4 (scénario complet) | 6 min 34 s | 1 790 Mo, 2,2 % (27 %) | 1 490 Mo, 5,3 % (28 %) | 1 713 Mo, 7,1 % (40 %) | 545 Mo | 11 376 Mo | 60 % moy., 100 % max. |
| 6 (scénario complet, vert) | 6 min 41 s | 1 562 Mo | 1 743 Mo | 1 665 Mo | 544 Mo | 11 967 Mo | 42 % moy., 99 % max. |

Les deux Gradle qui lancent les clients restent sous 700 Mo et 0,3 % en moyenne. Trois JVM de jeu tiennent donc dans
environ 5 Go de mémoire de travail sur ce poste : la faisabilité est établie, avec une marge de plus de 11 Go.

Le processeur total à 100 % par moments vient surtout des autres sessions (compilations, autres jeux) : le banc n'a jamais
déclenché l'alerte de mémoire, la machine n'a pas gelé, et la garde n'a vu aucune capture de la souris par un client.

## Résultats

Passage 6 du 03/12/2026 (`build/lancements-minecraft/03-010027-deux-clients`) : **tout passe des deux côtés**, client a
228 pas et 42 images, client b 133 pas et 21 images. Images regardées par moi : celles citées ci-dessous (`d..` dans
`run/frames-duo/` pour a, `run-client2/frames-duo/` pour b), des passages 4 à 6. Les 6 passages du 02 et 03/12 et ce
qu'ils ont appris sont à la fin.

| Essai | Résultat | Preuve |
|---|---|---|
| T2 porteur | **Prouvé** | Chaque client voit l'autre tenir `oneforallsurvival:phone` à 3 blocs ; étiquettes reçues de l'autre : `[energy]` seulement (ni identifiant ni carte, `PhonePrivacy`), son propre téléphone porte `[sim, energy, phone_id]`. Images d01-a et d01-b : le téléphone est dans la main droite de l'autre |
| Messages : arrivée | **Prouvé** | Écran fermé chez b : barre d'action `message.oneforallsurvival.message.incoming` « Message de Robin », son `block.note_block.chime` hauteur 1,3 source PLAYERS joué par le client (appel de lecture, pas à l'oreille), 1 non lu (d05-b). Téléphone ouvert : pastille « 1 » (d06-b) ; second message : bandeau de la page « Message de Robin », pastille « 2 », ni barre ni son (d07-b) ; le fil montre les deux (d08-b) ; la réponse arrive chez a (d04-a) |
| Messages : « écrit… » | **Prouvé** | b tape sans envoyer : chez a l'indicateur `#mt-typing.show` (trois points animés dans une bulle, pas de texte « X écrit… ») (d31-a), puis le message arrive |
| Messages : non distribué, Renvoyer | **Prouvé** | Mode avion de a (console) : bulle rouge « Non distribué » + « Renvoyer » (d32-a) ; réseau revenu, Renvoyer : la bulle redevient normale (d33-a) et b reçoit le texte (d34-b) |
| Messages : joueur hors ligne | **Prouvé** | b quitte le serveur ; a écrit, pas de « Non distribué » (d42-a) ; b revient : pastille « 1 » (d43-b), le message est dans le fil (d44-b) |
| Messages : supprimer une conversation | **Prouvé** | b supprime (confirmation d40a-b), « Aucune conversation » (d40-b) ; chez a le fil garde toutes ses bulles (d41-a) |
| A1 viseur | **Prouvé hors pack** | Plein écran, sans main ni barre ni viseur du jeu, cadre aux quatre coins, réticule, « PHOTO », déclencheur, aide en bas (d45-a) ; souris libre pendant le viseur (journal et garde) |
| A2 photo | **Prouvé sans shaders** | Prise rangée (`STORED`) ; la photo vue par l'équipe (d56-a) et reçue par b (d12-b) n'a ni main, ni interface, ni cadre. **Avec** Oculus/shaders : non essayé |
| A3 selfie | **Prouvé** | Clic droit : « SELFIE », caméra devant (`THIRD_PERSON_FRONT`) (d46-a) ; prise rangée (d47-a) ; clic droit : retour en `FIRST_PERSON` |
| A4 sorties | **Prouvé en partie** | Échap : retour au téléphone (d49-a) ; ouvrir l'inventaire ferme le viseur (d50-a, écran d'inventaire créatif, le joueur du banc est opérateur) ; changer de case : « Le téléphone n'est plus en main : écran fermé. » (d51-a). **Non automatisé** : le viseur oublié 5 minutes (durée ; couvert par les tests du mode) |
| A5 batterie | **Prouvé** | Viseur ouvert : 2,00 FE/t mesurés sur 60 tics ; batterie mise à 0 par la console : le viseur se ferme, « Le téléphone s'éteint : la batterie est vide. » (d52-a) |
| A6 cadence | **Prouvé (vitesse)** | Selfie puis rafale : la 7e prise de la minute est refusée, « Attends un peu » (d48-a). **Non automatisé** : « Mémoire pleine » à 60 photos (6 par minute : 10 minutes de prises ; couvert par les GameTests) |
| A7 galerie | **Prouvé en partie** | Grille la plus récente d'abord, étiquette « Selfie », « 6 photos » (d53-a) ; visionneuse avec l'heure (d54-a) ; corbeille confirmée, une photo de moins (d55a-a, d55-a). **Non automatisé** : défilement à 20 photos et plus, deux copies du même téléphone (créatif) |
| A8 repli sans MCEF | **Non couvert ici** | Les clients du banc chargent MCEF ; le repli est couvert par les essais d'un client (`photos-repli`, `facetime-repli`) |
| B1 partager | **Prouvé** | Photos, photo en grand, « Partager », la conversation : la photo part dans la bulle (d10-a, d11-a). « Annuler » : non essayé |
| B2 reçue | **Prouvé** | b voit l'image 1280 x 720 dans la bulle, avec « Enregistrer » (d12-b) |
| B3 enregistrer | **Prouvé en partie** | « Enregistrer » : la mention devient « Enregistrée », la galerie de b compte 1 photo au serveur (d13-b). Galerie pleine (200) : non essayé |
| B4 sans réseau | **Prouvé** | Mode avion de a : bulle photo rouge « Non distribué » (d35-a) ; Renvoyer : livrée (d36-a), b a **2** bulles photo, pas de doublon (d37-b) |
| B5 énergie | **Non mesuré ici** | L'antenne du banc est remplie par la console chaque seconde (pas de pack d'électricité) : le coût ponctuel de 400 / 100 FE par message ne se lit pas proprement ; couvert par les GameTests |
| B6 équipe | **Prouvé** | `/phone photos retirer <id>` : « Photo retirée » dans les bulles des deux (d38-a, d39-b), plus d'« Enregistrer » chez b ; `/phone photos voir <id>` ouvre la photo avec « Fermer » (d56-a) ; `/phone photos journal` donne date, genre, auteur et taille (d57-a). Dans le banc les deux joueurs sont opérateurs : b voit l'écho de la commande de a (comportement de Minecraft pour les opérateurs), et l'auteur est a lui-même, donc « le message sans ton nom » n'est pas vérifiable ici |
| B7 durée de vie | **Non automatisé** | Balayage à minuit, délai de 5 minutes : couvert par les GameTests (`photo minuit`) |
| C1 bouton Caméra | **Prouvé** | Pendant la sonnerie (« Appel… », d14-a), toucher Caméra ne change rien : ma caméra `false` avant et après, appel `OUTGOING` (journal, passages 5 et 6). Décroché : Silence, Haut-parleur, Caméra présents ; « La caméra de Maelle est coupée » avec ma vignette en bas à droite (d15-a, d16-a) ; l'autre me voit, pas l'inverse (d26-b) |
| C2 le personnage de l'autre | **Prouvé, skin par défaut** | Le cadre dessine l'autre avec **la même skin que dans le monde** (a voit `slim/sunny.png`, b voit `slim/noor.png` : skins par défaut tirées de l'UUID hors ligne) ; la tête suit (lacet de −30 à 50 degrés vu par a, d17-a, d18-a) ; anneau vert quand b « parle » (trames de micro simulées) puis silence (d19-a, d20-a) ; aucun nom au-dessus de la tête (d16-a). Vraie skin signée et Quick-Skin : non essayés |
| C3 depuis un contact | **Prouvé** | Contacts, caméra bleue : FaceTime sortant (d14-a), caméra de a allumée au décroché ; second appel refusé par b : « Appel refusé », rien ne reste (d24b-a, d30b-b) |
| C4 énergie | **Prouvé** | Trafic de l'antenne : **24** FE/t avec une caméra, **24** avec les deux (au lieu de 9, pas en plus), **9** les deux coupées, **0** au raccroché et après le refus. Batterie de a : **3,97 à 4,00** FE/t caméra allumée, **2,00** les deux coupées (d22b-a), **1,98** après le raccroché et le refus (le coût de l'écran ouvert) ; mesures sur 120 tics, la batterie se payant par blocs de 20 tics |
| C5 fluidité | **Hors de portée** | Sans le pack ni shaders ; à juger par Killian |
| C6 fin d'appel | **Prouvé pour le raccroché** | Trafic à 0 et cadre disparu dans les 3 s du relevé (d24-a, d30-b). Partir, mourir, changer de dimension, sortir de la zone : non automatisés ici (couverts par les GameTests du lot T4) |
| C7 repli sans MCEF | **Non couvert ici** | Voir A8 |

### Les passages

| Passage | Bilan | Ce qu'il a appris |
|---|---|---|
| 1 (02/12 23:41) | b s'arrête au 3e pas des messages | Une relecture de la page restée d'un pas précédent (autres clés) levait une exception : `pageDit` redemande au lieu de planter. Le client a a été fermé par la garde à 23:48:13 parce que Killian a cliqué sur son bouton de la barre des tâches (curseur sur `explorer`, saisie 79 ms avant) : la garde a fait son travail, le client ne s'est pas mis seul au premier plan |
| 2 (03/12 00:00) | **Tout passe** des deux côtés (106 et 81 pas) | Le scénario de base est prouvé |
| 3 (03/12 00:12) | 8 + 3 échecs, tous du banc | Course : b allumait sa caméra avant que a relève le décroché (drapeau `a_decroche` ajouté) ; relevés qui se relançaient à chaque image ; a retirait la photo avant que b l'ait vue (drapeau `b_photo2`) ; inventaire créatif |
| 4 (03/12 00:33) | b tout passe, a un échec du banc | Le relevé de la sonnerie courait avec le décroché de b : b attend maintenant `a_appel` |
| 5 (03/12 00:51) | b tout passe ; a un échec du banc | Sonnerie prouvée. La batterie « deux caméras coupées » mesurait 2,62 FE/t : elle se paie par blocs de 20 tics (`ItemBattery.Prepaid`), une fenêtre de 60 tics en compte 3 ou 4 selon la phase. La mesure attend maintenant 1,2 s (le bloc payé à l'ancien taux) et dure 6 s, marge d'un bloc |
| 6 (03/12 01:00) | **Tout passe** des deux côtés (228 et 133 pas) | Le banc complet est vert ; ressources plus bas |

### Plomberie des modes du lot T5 (tâche 9, 03/12)

| Mode | Passage qui fait foi | Bilan (a ; b) | Ce qui est prouvé en jeu |
|---|---|---|---|
| `duo-echo` | `03-205841` | **Tout passe** : 40 pas ; 38 pas | Deux clients connectés et relevé du serveur `version=16`, protocoles 10 à 15 refusés ; socle et drapeaux ; Écho vide pour les deux ; `retirer` sans publication : `retiree=false` |
| `duo-ombre` | `03-212527` | **Tout passe** : 41 pas ; 39 pas | Même socle ; Ombre vide ; pseudo comparé `egal=false` ; canal `valide=true existe=false` ; valeurs comparées masquées au journal |
| `duo-store` | `03-214907` | **Tout passe** : 43 pas ; 39 pas | Même socle ; Notes publiée à 50 cuivres (`PUBLISHED`) ; 100 cuivres donnés à a (`pieces=100`, visibles dans sa barre sur l'image), 0 chez b ; rien d'installé ni d'acheté, puits à 0 ; aucun UUID dans les lignes du banc des journaux des clients |

Une image par rôle et par passage (copies dans `images-a/`, `images-b/` du dossier de journaux). Aucun paquet du lot
(39 à 44) n'est envoyé par ces modes : la page ne les utilise pas encore (tâches 10 à 12).

Trois passages ont d'abord été **coupés par la garde de la souris** pendant que le poste servait : `03-200101` (saisie
sur la barre des tâches ; le script avait rendu le code 0, corrigé depuis), `03-200851` (bouton gauche enfoncé sur la
barre des tâches), `03-203854` (le client b prend le premier plan 4 s après sa fenêtre, saisie 78 ms avant, curseur sur
un `javaw` de l'écran principal). Les trois réussis n'ont eu aucune alerte. **Lancer le banc quand clavier et souris
sont au repos** : Windows peut donner le premier plan à une fenêtre du banc quand une autre se ferme ou se réduit.

### Appli Écho dans la page (tâche 10, 03/12)

Passage qui fait foi : `03-233723` (23:37 à 23:42), **TOUT PASSE** des deux côtés (a 121 pas et 13 images, b 78 pas et
7 images), garde sans alerte, pont sans message étranger, aucun UUID ni texte de publication dans les lignes du banc.
Gestes par de vrais clics et de vraies touches :

| Fait | Vu |
|---|---|
| a publie un texte, b le lit | toast « Publié » chez a ; publication chez b |
| a prend une photo, « Publier sur Écho » depuis Photos | rédaction avec la photo jointe ; serveur `publications=2 photos=1` |
| b voit la vignette puis l'image entière | vignette de 480 px de large, image de 1280 x 720 |
| b mentionne a | pastille 1 sur l'icône, puis sur « Mentions » ; effacée une fois l'onglet ouvert |
| b aime la photo | coeur plein et 1 chez b, 1 chez a (`jaime=1`) |
| a en mode avion | « Pas de réseau », fil grisé ; « Publication refusée : Pas de réseau. », rien au serveur |
| retrait par la console | disparue chez b sans rien toucher ; avis dans la discussion de a |
| a maire et sans droits d'équipe | « Publier comme Mairie » ; badge vérifié chez b |

Deux passages avant celui-là : `03-222834` perdu (drapeaux à tiret, relus coupés par la console : chaque client attendait
l'autre jusqu'à expiration, arrêt à la durée maximale) ; `03-230917` presque vert (b tout passe ; chez a deux erreurs
du banc : mauvaise clé de relevé pour les « j'aime » reçus, et alerte lue sous la clé réservée `a`). La ligne du verrou
annonce désormais la fin estimée (`-DureeMin`).

### Appli Ombre dans la page (tâche 11, 04/12)

Passage qui fait foi : `04-014553` (01:45 à 01:50), **TOUT PASSE** des deux côtés (a 89 pas et 10 images, b 105 pas et
7 images), garde sans alerte, 0 message étranger au pont. Gestes par de vrais clics et de vraies touches :

| Fait | Vu |
|---|---|
| a choisit « Corbeau » | « Tu es Corbeau » ; serveur `egal=true` |
| b essaie « corbeau » puis « Robin » (le nom de a), puis « Hibou » | deux fois « Ce pseudo n’est pas disponible. », puis « Tu es Hibou » |
| a rejoint « quai-nord » et écrit | serveur `messages=1 siens=1` |
| b rejoint « Quai-Nord » | le même canal, message de « Corbeau » ; nom de a absent de la page |
| b répond | la réponse arrive chez a sans geste |
| b écrit pendant que a est à l'accueil | pastille sur l'icône d'Ombre puis point sur le canal ; éteints après lecture |
| b rejoint « quai-nor », puis le quitte | canal vide ; confirmation « Quitter ce canal ? » ; un seul canal ensuite |
| horloge avancée de 24 h (`e2etresor horloge 1440`, remise à 0) | « Aucun message depuis 24 heures » chez les deux, serveur `messages=0` |
| `/phone ombre qui Corbeau` par la console | la réponse nomme a (relevé en un oui/non ; nom masqué au journal) |
| octets reçus par b (sonde avant le décodage, états d'Ombre) | 21 paquets (`HOME` 7, `CHANNEL` 6, `OUTCOME` 8), témoin « Corbeau » dans 4, nom de a 0, UUID de a 0 |

Deux passages avant celui-là ont échoué et **ont été lus en entier** :

- `04-002630` : l'icône d'Ombre n'était pas parmi les boîtes que la page déclare à l'accueil (corrigé, `OmbrePageTest`).
- `04-010258` : messages `shadow*` inconnus du pont du banc ; et la sonde a trouvé « Robin » dans 8 puis 9 états. **Ce
  n'était pas une fuite** : le clic avait posé le curseur au milieu de « corbeau » resté dans le champ, les retours
  arrière n'ont effacé que la gauche, et le pseudo accepté de b a été « Robineau » (lu sur son écran et chez a). Les
  comptes se refont paquet par paquet avec ce seul pseudo : 18 lus, 8 le portent (les `HOME` et les `CHANNEL` où b a
  écrit), témoin 4 ; puis 20 et 9. Le contrôle n'a pas été assoupli ; la saisie efface des deux côtés.

### App Store et ses applis (tâche 12, 04/12)

Passage qui fait foi : `04-032144` (03:21 à 03:25), **TOUT PASSE** des deux côtés (a 107 pas et 13 images, b 95 pas et
11 images), garde sans alerte, 0
message étranger au pont. Gestes par de vrais clics et de vraies touches ; les relevés viennent du serveur par la
console :

| Fait | Vu |
|---|---|
| Notes publiée à 50 cuivres ; 100 cuivres à a, aucun à b | « 5 argent » dans le magasin des deux |
| b touche « Obtenir » sans pièces | « Pas assez de pièces. » ; rien d'installé, rien au registre |
| le prix passe à 75 cuivres entre l'affichage et l'achat | « Le prix a changé. », puis « 7 argent 5 cuivres » |
| b en mode avion | bandeau « Pas de réseau », « Obtenir » grisé, « Pas de réseau. » au toucher ; rien d'acheté |
| a touche deux fois « Obtenir » | un seul `storeBuy` parti ; serveur : 1 ligne au registre, 50 cuivres retirés et au puits ; Notes à l'accueil |
| a écrit une note de deux lignes (touche Entrée), quitte le serveur, revient | la note est relue entière |
| a installe Annonces et publie avec son numéro, un texte contenant `<b>` | affiché tel quel chez a et chez b ; « Toi » chez a, le nom de a chez b |
| b touche « Contacter » puis écrit | le fil Messages vers le numéro de a ; pastille « 1 » chez a, message dans son fil |
| b ouvre Carte, puis passe en mode avion | l'antenne « Mairie » « En service », puis « État inconnu » et le bandeau « Pas de réseau » |

Un passage avant celui-là, `04-024811` : a **tout passe** (107 pas) ; b 94 pas et **1 échec du banc** : le nouveau prix
était attendu sous la forme « 75 » alors que la page l'écrit en pièces, « 7 argent 5 cuivres » (image relue, attente
corrigée).

## Hors de portée du banc (reste à l'œil humain)

- La **vraie voix** avec de vrais micros (la parole est simulée par des trames au `VoiceService` ; vu par Killian le 02/12).
- **Embeddium, Oculus, shaders** (A2 avec shaders, C5) et le **pack** en général ; le **mini PC**.
- La **netteté et le ressenti** des images (lisibilité, fluidité perçue), la **souris réelle** (le banc clique par le
  code du jeu, jamais par la souris du système).
- La **vraie skin** d'un joueur : en mode hors ligne, sans session Mojang, chaque joueur a la skin par défaut tirée de son
  UUID ; le banc prouve que la skin dessinée dans le cadre FaceTime est **la même** que celle de ce joueur dans le monde,
  pas le téléchargement d'un profil signé.
- Le **son** est prouvé par l'appel de lecture du client (`PlaySoundEvent` : `block.note_block.chime`, hauteur 1,3),
  pas à l'oreille.

## Pour le film (plus tard, après les lots T5 et T6)

Le banc sert de plateau au film de présentation à deux points de vue : scénario rejouable (`-Mode`), noms
(`-NomA`, `-NomB`), fenêtres à des positions fixes du second écran (`-PositionA`, `-PositionB`). Pour brancher la
capture de chaque point de vue, sans réécrire les outils de film :

1. Un mode de scénario « film » dans `TelephoneShots` (copie du mode `duo`, rythmé pour l'œil, sans les vérifications
   longues) et une propriété (par exemple `-PtelephoneShotsFilm=<dossier>`) qui crée dans **chaque** client un
   `FilmPrise(dossier, legendes)` et appelle `capturer(...)` à chaque image (`FilmPrise` lit la fenêtre du jeu dans son
   tampon, 30 images par seconde en JPEG, `plans.csv` et `termine.json`). Une JVM = un film : l'état statique de
   `FilmTournage` / `FilmPrise` ne gêne pas, chaque client est sa propre JVM.
2. Chaque client écrit dans son propre dossier de jeu (`run/` pour a, `run-client2/` pour b) : deux suites d'images.
3. Les deux films se calent sur les **drapeaux** du banc (même horloge du serveur) : noter dans `plans.csv` l'image où
   chaque drapeau est posé ou vu, puis couper au même drapeau dans le montage.
4. Montage : `tools/bande-annonce-montage.ps1 -Dossier <plans d'un point de vue> -Sortie <pov>.mp4` pour chaque point
   de vue (même encodage 1280 x 720, 30 i/s), puis côte à côte ou en alternance avec ffmpeg (`hstack`, ou coupes aux
   drapeaux). Les fenêtres font 1280 x 720 et se chevauchent de 32 pixels sur un second écran de 2 560 pixels : sans
   importance, la capture lit le tampon du jeu, pas l'écran.
