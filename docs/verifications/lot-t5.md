# Lot T5 (Écho, Ombre, App Store) : vérification

Plan : [lot T5](../superpowers/plans/archive/2026-12-03-lot-t5-ecosysteme.md). Ce document se complète à chaque tâche.

## Preuves préalables (tâche 0, 03/12/2026)

Poste de développement (Windows 11, Temurin 17.0.20.1, Forge 47.4.28, mappings officiels). Les sondes sont du code de
développement : `SondeT5Serveur` (serveur dédié, **jetable, non commitée**) et `SondeT5` (client, F8, commitée dans
`src/devcontent`, lancée par `-PsondeT5=repli`). Serveur dédié sans le pack (`runServer -PsansPack -PserverWorld=sonde-t5
-PjvmXmx=2G -Pe2eHorloge=60`, monde effacé ensuite, `ops.json` et `usercache.json` du dossier `run-server` remis tels
quels). Les sources de la sonde serveur ne sont pas versionnées : leurs sorties ci-dessous sont copiées telles quelles
du journal de la sonde. Lecture de bytecode par `javap -p -c` sur
`forge-1.20.1-47.4.28_mapped_official_1.20.1.jar` (cache de ForgeGradle).

| # | Résultat | Preuve |
|---|----------|--------|
| F1 | **Établi** | javap : `ClientboundCustomPayloadPacket.MAX_PAYLOAD_SIZE = 1048576`, vérifié **à la construction et à la lecture** (« Payload may not be larger than 1048576 bytes ») ; côté serveur 32 767 (T4). Sonde sur serveur dédié, paquet écrit puis relu par `ClientboundCustomPayloadPacket(BenchNetwork.CHANNEL_ID, buf)` avec le pire texte (caractères de 3 octets en UTF-8, `writeUtf(texte, 280)`, nom de 16, photo, UUID, date en `long`, compte de « j'aime » de 5 octets) : **page de 20 publications : 18 783 octets (1,79 %)**, une publication 942 octets (jusqu'à 1 113 entrées avant la limite) ; **état d'un canal de 100 messages : 91 700 octets (8,75 %)**. Bord exact : 1 048 576 octets acceptés, 1 048 577 refusés à la construction (`IllegalArgumentException`). Hors plan : liste complète de 50 notes de 2 000 caractères **300 902 octets (28,7 %)**, geste « enregistrer une note » 6 020 octets, « publier 280 caractères + photo » 862, Ombre `SEND` 941 octets (tous sous 32 767). **Non essayé** : la chaîne réseau complète (`Connection`, compression), la mise en page réelle des paquets de la tâche 8 (ma sonde en reproduit la forme prévue, pas le code) |
| F2 | **Établi** (l'horloge) ; la règle de l'horloge qui recule est **à écrire** en tâche 4 | Code : `EconomyClock.now()` lit `System.currentTimeMillis()` (millisecondes), remplaçable par `setClock` (12 fichiers de GameTests s'en servent) et rendue par `reset`. Serveur dédié avec `-Pe2eHorloge=60` : `EconomyClock.now() - System.currentTimeMillis()` = 3 600 000 ms au démarrage ; la commande `e2etresor horloge 1440` (niveau 4, `E2eTresorServeur`, présente sur tout serveur de développement, donc sur le banc à deux clients) donne 86 400 000 ms, `-1440` donne -86 400 000 ms, `0` rend l'horloge du système (0 ms). **Conséquence** : la tâche 9 n'ajoute pas de commande d'horloge ; `e2etresor horloge <minutes>` suffit (minutes entières). Une horloge qui recule : un message daté dans le futur est ramené à `now` puis expire 24 h plus tard ; aucun essai ici, c'est la règle de `ShadowRules` de la tâche 4 |
| F3 | **Établi par lecture du code** (rien d'exécuté) | `PhoneNetwork.route` : avion → `CALLER_AIRPLANE` ; carte logée (`lodged`) d'un opérateur supprimé → `CALLER_OPERATOR_REMOVED` ; carte absente ou non `ACTIVE` → `CALLER_SIM_INACTIVE` ; `RelayPlanner.best(from, snapshot)` vide → `CALLER_NO_SIGNAL`. `uplink(server, player, phone, airplane)` reprend ces quatre étapes (arrêt avant tout ce qui concerne l'appelé) et rend `Route(a, a)` avec `a = best(...)`. `antennasOf(route)` renvoie `List.of(caller)` quand `caller.equals(callee)` : `relayed` (privé, que `uplinkSent` appellera) paie **une seule fois**. `lodged` et `relayed` sont privées à `PhoneNetwork` : `uplink` s'y écrit sans rien ouvrir de plus |
| F4 | **Établi**, avec une règle pour les commandes | Serveur dédié, deux joueurs d'essai (`JoueurDeTest`), l'arbre est le vrai `ClientboundCommandsPacket` renvoyé par `Commands.sendCommands`, écrit puis relu (`getRoot`). Joueur **sans droits** : 1 581 octets, 20 commandes à la racine (`config, forge, help, invoice, list, me, msg, operator, phoneshare, power, role, teammsg, tell, test, tm, trade, treasury, trigger, voicechat, w`) ; **ni `phone` ni `e2etel`** (la chaîne « phone » du paquet vient de `phoneshare`) ; suggestions demandées au serveur par le vrai `ServerboundCommandSuggestionPacket` : `/phone ` → aucune, `/phone p` → aucune, `/e2etel ` → aucune. Joueur de **niveau 2** : 23 427 octets, 80 commandes, `/phone` avec `[reset, urgences, photos]` et suggestions `[photos, reset, urgences]` ; `e2etel` absent (niveau 4). **Constat** : `/pho` donne `[phone, phoneshare]` même au joueur sans droits (Brigadier ne filtre pas par `requires` les suggestions du premier mot) : un nom de commande **racine** se devine, un sous-commande de `/phone` non. **Règle** : les commandes d'équipe d'Écho, d'Ombre, de l'App Store et des annonces sont des sous-commandes de `/phone` (niveau 2), jamais des commandes racines. Étiquettes de la pile tenue par un autre : `[energy]` seulement (banc à deux vrais clients, [deux-clients.md](deux-clients.md), ligne « T2 porteur », 03/12) ; `PhonePrivacy` n'a pas changé depuis. **Aucun son ni particule envoyé aux voisins** : `grep` de `phone/` (hors `client/`) : les seuls sons sont des `ClientboundSoundPacket` construits à la main et envoyés par `connection.send` au seul destinataire (`CallUpdates`, `EmergencyService`, `ShareService`, `MessageUpdates`), aucun `level.playSound`, aucune particule ; Ombre n'en joue aucun par décision. **Non essayé** : l'arbre avec les vraies sous-commandes `ombre` et `echo` (elles n'existent pas encore : la tâche 5 refait cet essai avec leur nom) ; un joueur qui a un droit de rôle (maire, police) sans niveau 2 : même arbre que le joueur sans droits, `hasPermission(2)` ne lit pas les rôles |
| F5 | **Établi**, par un accès qui existe déjà | javap `GameProfileCache` : `get(String)` retombe sur `lookupGameProfile`, qui appelle `GameProfileRepository.findProfilesByNames` (**réseau en ligne**) et, hors ligne, **invente** un profil (`UUIDUtil.getOrCreatePlayerUUID`) ; aucun accès local public. `PowerPairing.knownPlayer(server, nom)` (lot E6) lit la table privée `profilesByName` par réflexion, sans réseau. Serveur dédié (`online-mode=false`) : `knownPlayer("connut5")` vrai pour un joueur connecté, **vrai après son départ** (cache), `knownPlayer("ZzInconnuT5")` faux ; puis `GameProfileCache.get("ZzInconnuT5")` rend un profil **inventé** (« PRESENT ») et la table le **mémorise** : `knownPlayer("ZzInconnuT5")` devient vrai. **Conséquences** : `KnownNames` (tâche 4) appelle `knownPlayer`, jamais `get(String)` ; limites à écrire au wiki : le cache garde 1 000 profils (les plus récents), et une commande vanilla de l'équipe qui passe par `get(String)` (`/op Nom`, `/whitelist add Nom`) fait connaître un nom inventé hors ligne, qui devient alors indisponible comme pseudo d'Ombre. **Non essayé** : le mode en ligne, une table au-delà de 1 000 profils |
| F6 | **Établi en partie** : tailles et tic établis, le critère « 50 ms » **faux** au-delà de 1920 x 1080 | 12 photos réelles du T4 (`run/sonde-t4-*`, JPEG q90 : 4 de 1280 x 720, 4 de 1920 x 1080, 4 de 2560 x 1421) et une image synthétique de 3 840 x 2 160 (964 923 octets). Vignette de 480 px (réduction par moitiés puis bilinéaire, `ImageIO`, JPEG de la qualité 0,8 vers 0,3 jusqu'à 49 152 octets), 8 passes par photo dont 5 chaudes ; serveur dédié sans affichage, fil à part. **Tailles** : 21 844 à 31 473 octets à la qualité 0,8 (jamais besoin de descendre), la 4K synthétique 10 320 ; 0 sur 13 au-dessus de 49 152. **Temps, décodage complet** (médiane chaude) : 1280 x 720 : 18,6 à 19,9 ms ; 1920 x 1080 : 31,7 à 35,3 ms ; 2560 x 1421 : 54,9 à 69,8 ms (max 74,8) ; 3840 x 2160 : 107,7 ms (max 118,8) ; première passe froide 84,1 ms. **Décodage sous-échantillonné** (`ImageReadParam.setSourceSubsampling` à au moins deux fois la largeur voulue) : 1280 x 720 : 18,0 à 20,9 ms ; 1920 x 1080 : 21,3 à 29,8 ms ; 2560 x 1421 : 35,3 à 37,9 ms ; 3840 x 2160 : 58,1 ms (max 61,7) ; vignettes de 22 268 à 32 687 octets. Images regardées (`mur-dense` 2560, complet et sous-échantillonné) : lisibles et indiscernables. **Tic** : 200 vignettes lues (10 joueurs x 20) sur un fil : 458 ms au total, lecture d'un fichier médiane 1,80 ms (p99 6,28), paquets construits sur le fil du serveur 0,06 ms au total ; tic moyen 1,66 ms (max 3,33) pendant la lecture contre 2,79 ms (max 8,97) au repos : aucun retard visible (39 puis 30 tics relevés, fenêtres courtes). Avec 8 fils : 6 ms au total, mais les fichiers étaient déjà dans le cache du système (non comparable). **Estimation, pas une mesure** : un fil de 20 vignettes moyennes de 25,9 Kio fait environ 518 Kio par lecteur. **Non essayé** : mini PC, mémoire d'un décodage 4K (≈ 25 à 33 Mio par calcul), l'encodage réseau réel des 200 vignettes, des scènes de nuit ou de grotte |
| F7 | **Établi avec une réserve** : `take` seul lâche la monnaie au sol, `fits` refuse à tort | Lecture : `PlayerCoins.take` est tout ou rien (`makeChange` vide → faux avant tout retrait), puis `remove` et `giveOrDrop` (la monnaie qui ne tient pas **tombe aux pieds**). Serveur dédié, joueur d'essai, une pièce d'argent vaut 10 cuivres, prix 7 : **cas 1** (inventaire plein, 1 argent en case 0) : `CoinMath.makeChange` donne `taken={SILVER=1}, change={COPPER=3}` ; `InventoryFit.fits(monnaie)` **faux** avant retrait alors que `take` réussit (avoir 10 → 3, 0 pièce au sol : la case de l'argent s'est libérée) ; **cas 2** (inventaire plein, 2 argent) : `fits` faux, et `take` sans pré-contrôle réussit (avoir 20 → 10) en laissant **1 pièce au sol** ; **cas 3** (5 cuivres, prix 1 000) : `take` faux, avoir 5 → 5. **Deux paquets dans le même tic** : `MessageBuilder.consumerMainThread` appelle `NetworkEvent.Context.enqueueWork` (javap), qui exécute sur place sur le fil du serveur ou sinon `submitAsync` dans la file du serveur. Sonde : deux tâches soumises depuis deux fils pendant le même tic, par ce même appel : fil « Server thread » pour les deux, aucun chevauchement, compteur lu-dormi-écrit final **2** (30 ms de travail : tics 3 et 3 ; 3 ms : tics 5 et 5) ; témoin sans la file, les mêmes tâches sur deux vrais fils : compteur **1** (course perdue), donc l'essai sait voir un chevauchement. **Conséquence** : tâche 6 : pré-contrôle `PlayerCoins.canTake` (simule le retrait des pièces prises puis la place de la monnaie, bourses comprises), refus `NO_ROOM_FOR_CHANGE` ; `InventoryFit.fits` tel quel ne suffit pas. **Non essayé** : bourses, créatif, vrai réseau (les deux paquets passent par `submitAsync` dans la sonde, pas par `Connection`) |
| F8 | **Établi en partie** : la formulation du plan est **fausse** (le repli ne remplace rien par « ? », il dessine des carrés ou rien) ; accents, guillemets, ponctuation française, cyrillique, grec, CJK : dessinés | Client réel (`runClient -PsansPack -PsondeT5=repli`, titre atteint à +7,8 s, écran de la sonde dessiné par `GuiGraphics.drawString`, échelle 2, capture 854 x 480 `run/sonde-t5/repli.png`, **regardée**). 14 familles. **Dessinées correctement** : ASCII, accents français (é è ê ë à â ù û î ï ô ç œ æ É À Ç Œ ÿ Ñ ß), guillemets (« » ‹ › " " ' ' „), ponctuation et signes (… – — · • ° € £ © ™ № ± × ½ ¿ ¡), symboles courants (♥ ★ ✓ ♪ → ⚡ …), cyrillique, grec, japonais, hangul. **Carré avec chiffres hexadécimaux (glyphe de secours)** : espaces spéciaux (U+200B à U+2063 : un carré), sélecteur de variante U+FE0F après le cœur, séquences composées (famille avec U+200D, drapeau en indicateurs régionaux), U+202E (RLO) et U+202C (PDF) : visibles comme `RLO` et `PDF` dans un carré, le texte **n'est pas inversé**. **Dégradés** : émojis hors BMP : petits dessins monochromes (pas de couleur) ; arabe : lettres isolées, non liées ; diacritiques combinants : accent à côté de la lettre, non dessus. **Constat sur la sonde** : la détection par réflexion (`FontSet.getGlyphInfo` contre `MISSING`) a répondu « aucun manquant » pour les 14 familles alors que la capture montre des carrés : elle ne voit pas les carrés de secours ; **seule la capture fait foi**. **Conséquence** : tâche 7 (texte du repli) et 13 : nettoyer le texte libre **côté serveur** avant stockage (retirer U+200B à U+200F, U+202A à U+202E, U+2060 à U+2064, U+FEFF, U+FE00 à U+FE0F, U+200D) ; garder la restriction ASCII et Latin-1 des pseudos et canaux (déjà le cas) ; **pas de remplacement par « ? »** : le plan écrit ce remplacement, il est retiré. `MessageRules` ne retire pas U+202E aujourd'hui : à corriger avec la même fonction. **Non essayé** : la page (Chromium, qui dessine mieux les émojis), une autre langue du jeu, une police de ressource modifiée |

### Conséquences pour les tâches suivantes

Consignées dans le plan (section « Verdicts de la tâche 0 »).

## Appli Écho dans la page (tâche 10, 03/12/2026)

- JUnit : `./gradlew.bat --offline -PsansPack compileJava compileDevcontentJava compileTestJava test --rerun` :
  2013 tests, 0 échec, 0 sauté (dont `EchoBridgeMessagesTest`, `EchoPageTest`). Mutations vues rouges puis retirées :
  un UUID ajouté au JSON de la page et la place prise par les images ignorée (36 tests, 3 échecs) ; drapeaux du banc
  laissés avec leur tiret (1 échec sur 7). Pas de GameTests : aucun état serveur ajouté.
- Hors jeu (Edge sans fenêtre, page sans CSP, 390 x 844, touchers par `elementFromPoint`) : 31 états, 0 échec, images
  regardées ; un texte `<img onerror>` s'affiche tel quel.
- En jeu à deux clients, mode `duo-echo`, passage `03-233723` : tout passe ; détail dans
  [deux-clients.md](deux-clients.md). Images regardées, en français ; trois copiées dans `art/films/t5-echo/` (non suivi).
- Aucun UUID de publication ni de photo d'autrui n'entre dans la page (numéros d'écran) ; la photo jointe garde
  l'identifiant de galerie que la page tient déjà par l'appli Photos.
- **Non essayé** : l'appli sur le repli sans MCEF (tâche 13), le pack complet, deux vrais joueurs, « Publications
  précédentes » en jeu (plus de 20 publications ; vu hors jeu), suppression de sa publication en jeu (vue hors jeu).

## Appli Ombre dans la page (tâche 11, 04/12/2026)

- JUnit : `./gradlew.bat --offline -PsansPack compileJava compileDevcontentJava compileTestJava test --rerun` :
  2054 tests, 0 échec (dont `ShadowBridgeMessagesTest`, `OmbrePageTest`, `OctetsRecusTest`). Mutations vues rouges puis
  retirées : un UUID ajouté au JSON du pont et un nom de fonction repris d'une autre section (3 échecs sur 63) ; la
  boîte `app-shadow` retirée de l'accueil (1 sur 11). Pas de GameTests : aucun état serveur ajouté.
- Hors jeu (Edge sans fenêtre, page sans CSP) : 33 états, 0 échec, images regardées ; un texte `<img onerror>`
  s'affiche tel quel.
- En jeu à deux clients, mode `duo-ombre`, passage `04-014553` : tout passe ; détail dans
  [deux-clients.md](deux-clients.md). Les 15 images regardées ; trois copiées dans `art/films/t5-ombre/` (non suivi).
- Anonymat chez b : page relue sans le nom de a ; 21 états d'Ombre reçus, mot témoin dans 4, nom de a dans 0, UUID
  (binaire ou écrit) dans 0. La sonde ne lit que le paquet 42 : la liste des joueurs et les autres paquets du jeu
  portent les noms, comme partout. Le journal de b ne nomme a que dans la ligne de départ du banc (« l'autre Robin ») ;
  la réponse de `/phone ombre qui` entre au journal de a le nom masqué.
- **Non essayé** : l'appli sur le repli sans MCEF (tâche 13), le pack complet, deux vrais joueurs, « Messages
  précédents » en jeu (plus de 100 messages ; vu hors jeu), retrait, fermeture et bannissement par l'équipe vus dans la
  page en jeu (vus hors jeu), « Pas de réseau » en jeu (vu hors jeu).

## App Store, Annonces, Carte, Notes dans la page (tâche 12, 04/12/2026)

- JUnit : `./gradlew.bat --offline -PsansPack compileJava compileDevcontentJava compileTestJava test --rerun` :
  2076 tests, 0 échec, 0 sauté (dont `StoreBridgeMessagesTest`, `StorePageTest`, `PhoneScriptTest`). Mutation vue rouge
  puis retirée : la garde du brouillon de note et celle du second toucher sur « Obtenir » enlevées (2 tests de `Store*`
  sur 18 en échec ; banc Edge : « storeBuy envoyé 2 fois au lieu de 1 »). Pas de GameTests : aucun état serveur ajouté.
- Hors jeu (Edge sans fenêtre, page sans CSP) : 44 états, 0 échec, images regardées ; un texte `<img onerror>`
  s'affiche tel quel.
- En jeu à deux clients, mode `duo-store`, passage `04-032144` : tout passe ; détail dans
  [deux-clients.md](deux-clients.md). Trois images copiées dans `art/films/t5-store/` (non suivi).
- Aucun UUID dans la page : les applis sont désignées par leur nom (`notes`, `annonces`, `carte`), les notes et les
  annonces par des numéros d'écran.
- **Relevé, non corrigé** : dans l'en-tête d'un fil de Messages (page d'avant ce lot), le rond du correspondant passe
  sous l'îlot en haut de l'écran.
- **Non essayé** : les applis sur le repli sans MCEF (tâche 13), le pack complet, deux vrais joueurs ; en jeu : la
  désinstallation et la réinstallation gratuite, une appli retirée de la vente, « Les miennes » et le retrait d'une
  annonce, « Annonces précédentes » (plus de 20), la suppression d'une note, plusieurs antennes sur la carte (vus hors
  jeu ou couverts par les GameTests serveur).

## Repli sans MCEF : les six applis (tâche 13, 04/12/2026)

- JUnit : `./gradlew.bat --offline -PsansPack compileJava compileDevcontentJava compileTestJava test --rerun` :
  2136 tests, 0 échec (dont `PhoneFallbackStoreTest`, `PhoneFallbackEchoTest`, `PhoneFallbackShadowTest`,
  `PhoneFallbackLabelsTest`). Trois mutations vues rouges puis retirées : garde du geste en cours de l'App Store
  (1 test sur 26), garde du « j'aime » en route d'Écho (1 sur 15), garde du second « Rejoindre » d'Ombre (1 sur 16).
  Pas de GameTests : aucun état serveur ni paquet ajouté.
- En jeu, un client en monde solo, avec le pack, sans MCEF, en français, images regardées à la taille normale, à
  320 x 240 et à l'échelle 4 :
  - `store-repli`, passage `04-044538` : tout passe, 92 pas, 31 images (`run/frames-t5-store-repli2`).
  - `echo-repli`, passage `04-044538` : tout passe, 93 pas, 29 images (`run/frames-t5-echo-repli2`).
  - `ombre-repli`, passage `04-042014` : tout passe, 61 pas, 18 images (`run/frames-t5-ombre-repli`).
- Défaut vu sur les captures et corrigé : à 320 x 240, des libellés fixes d'Écho et des Annonces finissaient par « … »
  (trois boutons sur un rang, « Les miennes » sur une moitié). `PhoneFallbackLabelsTest` rouge puis vert.
- **Relevé, non corrigé** (écrans d'avant cette tâche) : « Appareil… » à l'accueil et « Précéde… » dans Photos à
  320 x 240.
- **Limites vues** : juste après une publication, la vignette n'est pas encore faite (« Toucher pour voir la photo »
  jusqu'à « Actualiser ») ; dans Ombre, après « Messages précédents », le défilement reste en haut.
  (Corrigées ensuite : la vignette au repli par `b22b51c`, la lecture d'Ombre par `a075a5e` ; voir « Défauts du
  téléphone corrigés ».)
- **Non essayé en jeu** (JUnit seul) : pages précédentes d'Écho et d'Ombre, publication au nom de la Mairie
  (interrupteur seulement montré), photo retirée par l'équipe, pastille de message nouveau d'Ombre, canal fermé par
  l'équipe ; aucun essai à deux clients au repli.

## Bout en bout : Écho, Ombre, App Store (tâche 14, 04/12/2026)

Étape `E2eEcosysteme`, jouée après celle des photos : serveur dédié (`runServer -PwithPack`, monde neuf par
`-PserverWorld=`), joueurs simulés et vrais paquets, commandes `e2etel echo|ombre|store` (développement seulement),
vrai client `Dev` pour la page.

### Étape seule et relance

`E2E_TELEPHONE_SEUL=1`, monde `e2e-t5-seule3`, client `-PwithPack -PwithMcef -PsansWebDisplays`, passage `04-182400` :
premier passage **149 PASS, 0 FAIL** ; relance (`-Pe2eHorloge=1440`) **47 PASS, 0 FAIL**. Ombre se vérifie à la
relance par l'horloge avancée de 24 h : l'étape n'avance aucune horloge au premier passage. Coupe-circuit des
fenêtres : 0 alerte. Images regardées : `run-e2e/captures-t2/t5_echo.png` et `t5_store.png` (non versionnées).

Deux passages rouges avant celui-là, deux défauts de l'étape (pas du mod) :

- `04-175305`, 134 PASS, 1 FAIL : la commande qui glisse la carte de `Dev` prenait la première carte de son sac, une
  carte non reconnue laissée par les étapes du réseau. Elle prend désormais une carte active de Mairie.
- `04-180358`, 140 PASS, 1 FAIL : le contrôle de l'App Store cherchait « 37 » dans la page, qui écrit les prix en
  pièces. Il compare désormais chaque ligne au montant écrit en pièces.

Lignes du client, premier passage (étape du lot T5), copiées telles quelles, horodatage ôté :

```
PASS Écho, Ombre, App Store : Photographe (simulé) revient dans l'aire A, son téléphone en main : ENTRE nom=Photographe sansDepart=false operateur=false role=citoyen connexion=[] porte=0
PASS Écho : Photographe et Usager (simulés) ont leur ligne de Mairie et du réseau : Photographe : ACTIVE, 4 barres ; Usager : ACTIVE, 4 barres ;
PASS Écho : Photographe publie sa première photo avec un texte qui mentionne Usager (vrai paquet) ; pastille chez lui : ECHO_PUBLIER issue=OK id=8fa523e1 vue=1 photo=true pastilles=[1]
PASS Écho : la mention non vue est à l'accueil d'Usager : ACCUEIL applis=[] echoNonVues=1 ombreNeuf=false
PASS Écho : Photographe publie une seconde publication, sans photo (celle que l'équipe retirera) : ECHO_PUBLIER issue=OK id=07fd2af3 vue=1 photo=false pastilles=[]
PASS Écho : Usager lit « Pour toi » : la publication, son auteur, sa photo et sa vignette prête, l'heure à la minute : ECHO_PAGE issue=OK n=2 nonVues=1 presente=true photo=true vignette=true jaime=0 aimee=false mienne=false nomOk=true texteOk=true minute=true
PASS Écho : Usager demande la vignette (il n'a pas la photo dans sa galerie) : ECHO_DEMANDER demande=true
PASS Écho : la vignette arrive entière : un JPEG de 480 px et 48 Kio au plus, différent de l'original : ECHO_IMAGE complet=true morceaux=1 vignettes=1 manquants=0 octets=9107 largeur=480 identique=false sha=4069325161f5a910
PASS Écho : Usager aime la publication : ECHO_AIMER issue=OK jaime=1 aimee=true
PASS Écho : Usager ouvre « Mentions » : la publication y est : ECHO_PAGE issue=OK n=1 nonVues=0 presente=true photo=true vignette=true jaime=1 aimee=true mienne=false nomOk=true texteOk=true minute=true
PASS Écho : la pastille de mention est éteinte à l'accueil d'Usager : ACCUEIL applis=[] echoNonVues=0 ombreNeuf=false
PASS Écho : Usager a la seconde publication à l'écran : ECHO_PAGE issue=OK n=2 nonVues=0 presente=true photo=false vignette=false jaime=0 aimee=false mienne=false nomOk=true texteOk=true minute=true
PASS Écho : l'équipe retire la dernière publication de Photographe : l'écran ouvert d'Usager l'apprend, l'auteur est prévenu : Usager : ECHO_RECU retraits=1 avis=0 ; Photographe : ECHO_RECU retraits=1 avis=1
PASS Écho : la publication retirée n'est plus au fil : ECHO_PAGE issue=OK n=1 nonVues=0 presente=false
PASS Écho : « Moi » de Photographe : sa publication, sienne, un j'aime : ECHO_PAGE issue=OK n=1 nonVues=0 presente=true photo=true vignette=true jaime=1 aimee=false mienne=true nomOk=true texteOk=true minute=true
PASS Écho : le livre du serveur : une publication avec photo, un j'aime : DUO_ECHO publications=1 photos=1 officielles=0 jaime=1 aimees=0 mentions=0 nonVues=0 suspendu=false avis=0 total=1
PASS Écho : le livre du serveur, côté Usager : un j'aime donné, une mention, aucune non vue : DUO_ECHO publications=0 photos=0 officielles=0 jaime=0 aimees=1 mentions=1 nonVues=0 suspendu=false avis=0 total=1
PASS Ombre : Photographe choisit son pseudo (vrai paquet) : OMBRE_PSEUDO issue=OK
PASS Ombre : Usager choisit le sien : OMBRE_PSEUDO issue=OK
PASS Ombre : Photographe rejoint un canal par son nom : OMBRE_REJOINDRE issue=OK
PASS Ombre : Usager rejoint le même : OMBRE_REJOINDRE issue=OK
PASS Ombre : Photographe écrit : pastille chez Usager, à son écran et à son accueil : OMBRE_ENVOYER issue=OK pastilles=1 accueilNeuf=true
PASS Ombre : Usager lit : le message sous pseudo, à la minute ; ses paquets ne portent ni UUID, ni nom, ni phone_id de l'auteur : OMBRE_LIRE issue=OK canaux=1 pseudoOk=true n=1 present=true auteurOk=true mien=false minute=true paquets=3 octets=110 temoin=true fuites=0
PASS Ombre : Usager répond : pastille chez Photographe : OMBRE_ENVOYER issue=OK pastilles=1 accueilNeuf=true
PASS Ombre : Photographe lit la réponse, sans rien de son auteur dans ses paquets : OMBRE_LIRE issue=OK canaux=1 pseudoOk=true n=2 present=true auteurOk=true mien=false minute=true paquets=3 octets=163 temoin=true fuites=0
PASS App Store : le catalogue vu du téléphone de Photographe : les deux applis, ni installées ni payées : STORE_CATALOGUE issue=OK applis=[carte:11:false:false;notes:37:false:false]
PASS App Store : Photographe ne porte aucune pièce : DUO_PIECES pieces=0
PASS App Store : elle reçoit 100 cuivres (comptés comme un don de l'équipe) : DUO_PIECES pieces=100
PASS App Store : achat de Notes au prix périmé (36) : « Le prix a changé », rien retiré, rien au registre : STORE_ACHAT issues=[PRICE_CHANGED] ; DUO_APPLIS installees=[] achetees=[] catalogue=[carte:11;notes:37] achats=0 paye=0 puits=0
PASS App Store : deux paquets d'achat de Notes (37) dans le même tic : un seul achat, 63 cuivres rendus, une ligne au registre, 37 au puits : STORE_DOUBLE issues=[OK] memeTic=true ; DUO_APPLIS installees=[notes] achetees=[notes] catalogue=[carte:11;notes:37] achats=1 paye=37 puits=37 ; DUO_PIECES pieces=63
PASS App Store : deux achats de la Carte (11) dans le même tic, frein oublié entre les deux : payée une fois, le second « déjà installée » : STORE_DOUBLE issues=[OK;ALREADY] memeTic=true ; DUO_APPLIS installees=[carte;notes] achetees=[carte;notes] catalogue=[carte:11;notes:37] achats=2 paye=48 puits=48 ; DUO_PIECES pieces=52
PASS App Store : les deux applis sont à l'accueil de son téléphone : ACCUEIL applis=[carte;notes] echoNonVues=0 ombreNeuf=false
PASS Notes : Photographe écrit une note de deux lignes (vrais paquets) : STORE_NOTE issues=[OK]
PASS Notes : relue par paquet : une note : STORE_NOTES issue=OK n=1 lues=[28:bded67a99726bc52]
PASS Vrai client : Dev, devant Mairie, tient son téléphone et reçoit une carte : carte remise à Dev, téléphone en main
PASS Vrai client : Dev glisse la carte dans le téléphone : STORE_DEVCARTE issue=DONE validite=ACTIVE
PASS Vrai client : le téléphone de Dev s'ouvre, déverrouillé, avec du réseau : écran PhoneWebScreen, 4 barres
PASS Page : Dev touche l'icône d'Écho : « app-echo » touché, « ec-new » à l'écran
PASS Page : Écho montre la publication de Photographe, sa vignette chargée (480 px au plus) : page : {"n":1,"auteur":true,"texte":true,"w":480,"a":"essai"} ; capture .\captures-t2\t5_echo.png
PASS Page : Dev revient à l'accueil : « ec-close » touché, « app-store » à l'écran
PASS Page : Dev touche l'icône de l'App Store : « app-store » touché, « store-get-notes » à l'écran
PASS Page : l'App Store montre Notes et la Carte à obtenir, à leurs prix écrits en pièces : page : {"n":true,"c":true,"pn":"3 silvers 7 coppers","pc":"1 silver 1 copper","a":"essai"} ; capture .\captures-t2\t5_store.png
PASS Vrai client : Dev ferme le téléphone : le serveur ferme la session : session fermée
PASS Écho, Ombre, App Store : relevés avant l'arrêt, puis Photographe se déconnecte : Ombre DUO_OMBRE pseudo=true canaux=1 messages=2 siens=1 banni=false total=2 ; DUO_APPLIS installees=[carte;notes] achetees=[carte;notes] catalogue=[carte:11;notes:37] achats=2 paye=48 puits=48 ; pièces 52 ; notes [28:bded67a99726bc52]
```

Relance :

```
PASS Relance (Écho) : Photographe et Usager (simulés) ont leur ligne de Mairie et du réseau : Photographe : ACTIVE, 4 barres ; Usager : ACTIVE, 4 barres ;
PASS Relance (Écho) : la publication relue : photo, vignette, un j'aime d'Usager, son auteur : ECHO_PAGE issue=OK n=1 nonVues=0 presente=true photo=true vignette=true jaime=1 aimee=true mienne=false nomOk=true texteOk=true minute=true
PASS Relance (Écho) : la publication retirée n'est pas revenue : le fil n'en porte qu'une, celle qui reste : ECHO_PAGE issue=OK n=1 nonVues=0 presente=true photo=true vignette=true jaime=1 aimee=true mienne=false nomOk=true texteOk=true minute=true
PASS Relance (Écho) : la mention est toujours dans « Mentions » : ECHO_PAGE issue=OK n=1 nonVues=0 presente=true photo=true vignette=true jaime=1 aimee=true mienne=false nomOk=true texteOk=true minute=true
PASS Relance (Écho) : le livre du serveur : DUO_ECHO publications=1 photos=1 officielles=0 jaime=1 aimees=0 mentions=0 nonVues=0 suspendu=false avis=0 total=1
PASS Relance (Écho) : la vignette redemandée : ECHO_DEMANDER demande=true
PASS Relance (Écho) : la vignette relue du disque est celle du premier passage : ECHO_IMAGE complet=true morceaux=1 vignettes=1 manquants=0 octets=9107 largeur=480 identique=true sha=4069325161f5a910
PASS Relance (Ombre) : les messages de plus de 24 h sont effacés ; pseudo et canal restent : DUO_OMBRE pseudo=true canaux=1 messages=0 siens=0 banni=false total=0
PASS Relance (Ombre) : pareil pour Usager : DUO_OMBRE pseudo=true canaux=1 messages=0 siens=0 banni=false total=0
PASS Relance (Ombre) : un nouveau message passe, sous le même pseudo : OMBRE_ENVOYER issue=OK pastilles=1 accueilNeuf=true
PASS Relance (Ombre) : Usager ne lit que le nouveau, sans rien de son auteur dans ses paquets : OMBRE_LIRE issue=OK canaux=1 pseudoOk=true n=1 present=true auteurOk=true mien=false minute=true paquets=3 octets=111 temoin=true fuites=0
PASS Relance (App Store) : applis, achats, registre, puits, pièces et note relus tels qu'à l'arrêt : DUO_APPLIS installees=[carte;notes] achetees=[carte;notes] catalogue=[carte:11;notes:37] achats=2 paye=48 puits=48 ; DUO_PIECES pieces=52 ; STORE_NOTES issue=OK n=1 lues=[28:bded67a99726bc52]
PASS Relance : Vrai client : Dev, devant Mairie, tient son téléphone et reçoit une carte : carte remise à Dev, téléphone en main
PASS Relance : Vrai client : Dev glisse la carte dans le téléphone : STORE_DEVCARTE issue=DONE validite=ACTIVE
PASS Relance : Vrai client : le téléphone de Dev s'ouvre, déverrouillé, avec du réseau : écran PhoneWebScreen, 4 barres
PASS Relance : Page : Dev touche l'icône d'Écho : « app-echo » touché, « ec-new » à l'écran
PASS Relance : Page : Écho montre la publication de Photographe, sa vignette chargée (480 px au plus) : page : {"n":1,"auteur":true,"texte":true,"w":480,"a":"essai"} ; capture .\captures-t2\t5_echo_relance.png
PASS Relance : Page : Dev revient à l'accueil : « ec-close » touché, « app-store » à l'écran
PASS Relance : Page : Dev touche l'icône de l'App Store : « app-store » touché, « store-get-notes » à l'écran
PASS Relance : Page : l'App Store montre Notes et la Carte à obtenir, à leurs prix écrits en pièces : page : {"n":true,"c":true,"pn":"3 silvers 7 coppers","pc":"1 silver 1 copper","a":"essai"} ; capture .\captures-t2\t5_store_relance.png
PASS Relance : Vrai client : Dev ferme le téléphone : le serveur ferme la session : session fermée
```

### Passage complet et relance

Toutes les étapes (E1 à E6, téléphone, quêtes), monde neuf `e2e-t5-complet`, client `-PwithPack` **sans MCEF**, passage
`04-184026` (18:40 à 19:08). Lignes du lanceur, telles quelles :

```
19:04:20 premier : 568 PASS, 0 FAIL, bilan TOUT PASSE : True
19:04:22 horloge de relance : 4621
19:08:57 relance : 172 PASS, 0 FAIL, bilan TOUT PASSE : True
19:08:57 verrou libere ; code 0
```

Coupe-circuit des fenêtres : 0 alerte. Aucune étape connue instable (`tasks/todo.md`) n'a rougi. Les lignes du lot T5
sont celles de l'étape seule ci-dessus (44 au premier passage, 21 à la relance), aux identifiants internes tronqués des
deux publications près, et sauf le vrai client, au repli faute de MCEF :

```
PASS Vrai client : le téléphone de Dev s'ouvre, déverrouillé, avec du réseau : écran PhoneFallbackScreen (client sans MCEF : Écho et l'App Store ne sont pas ouverts par la page dans ce passage), 4 barres
PASS Page : Dev touche l'icône d'Écho : sans page (repli) : non essayé
PASS Page : Écho montre la publication de Photographe, sa vignette chargée (480 px au plus) : sans page (repli) : non essayé
PASS Page : Dev revient à l'accueil : sans page (repli) : non essayé
PASS Page : Dev touche l'icône de l'App Store : sans page (repli) : non essayé
PASS Page : l'App Store montre Notes et la Carte à obtenir, à leurs prix écrits en pièces : sans page (repli) : non essayé
```

(les cinq lignes « sans page (repli) » comptent en PASS sans rien prouver ; la relance porte les mêmes). La page n'est
donc prouvée que par l'étape seule.

JUnit après ces passages : `./gradlew.bat --offline -PsansPack compileJava compileDevcontentJava compileTestJava test
--rerun` : 2136 tests, 0 échec, 0 sauté. GameTests non rejoués dans cette tâche (aucun code du mod changé : essai et
`build.gradle` seulement).

**Non essayé** : Écho et l'App Store par la page avec le pack complet sans repli ; Ombre, les Annonces, la Carte et les
Notes par la page du vrai client dans ce banc (vus au banc à deux clients) ; deux vrais joueurs ; le jar de production.

## Défauts du téléphone corrigés (04/12/2026, après les relectures)

| Défaut | Cause | Correction | Preuve |
|---|---|---|---|
| Magasin ouvert sans réseau : vide | la liste ne venait que du catalogue reçu | les applis installées (dernier état) s'ajoutent, avec « Désinstaller » (`57178e0`) | JUnit, hors jeu, `store-repli` |
| Réseau perdu : ligne désinstallée toujours « installée » | l'ancien catalogue faisait foi | catalogue frais seul cru, sinon la liste installée du téléphone (`57178e0`) | JUnit, hors jeu |
| Brouillon de note perdu quand on range le téléphone | page et applis du repli jetées avec l'écran | `NoteDrafts`, en mémoire du client, par joueur et téléphone (`467f69a`) | JUnit, hors jeu, `store-repli` |
| Rond du fil de Messages sous l'îlot | rond à 44 px, îlot jusqu'à 48 px | rond plus bas et plus petit (`6aa3813`) | hors jeu, image regardée |
| 320 x 240 : « Appareil… », « Précéde… » (et « Enregistrer ») coupés | moitiés égales pour des libellés inégaux | rangée partagée selon les libellés (`c52742a`) | JUnit, images en jeu |
| Repli Écho : pas de vignette après publication | le serveur répond avant de l'avoir faite | le fil se redemande, 3 fois au plus (`b22b51c`) | JUnit, `echo-repli` |
| Repli Ombre : « Messages précédents » remonte en haut | défilement compté depuis le haut | distance à la fin gardée (`a075a5e`) | JUnit, `ombre-repli` |

- JUnit : `./gradlew.bat --offline -PsansPack compileJava compileDevcontentJava compileTestJava test --rerun` : 2151 tests,
  0 échec. Banc hors jeu (Edge) : 51 états, 0 échec.
- Essais réels (`-PwithPack`, sans MCEF, fr_fr, 0 alerte du guet) : `04-195154` `echo-repli` (91 pas, 29 images),
  `04-195658` `ombre-repli` (70 pas, 20 images), `04-200539` `store-repli` (106 pas, 34 images), tous « TOUT PASSE ».
  Deux passages `store-repli` avant ont fini rouges sans pas du produit : `04-194557`, lancé avec
  `-PphonePage=phone/absente.html` sans MCEF (3 contrôles « écran web vu d'abord » impossibles) ; `04-195924`, le départ du
  correspondant simulé en plus de 8 s au dernier pas (serveur intégré « Running 11918ms behind »).
- Non essayé en jeu : la page avec MCEF pour ces corrections (hors jeu seulement) ; le brouillon sur un second téléphone et
  son effacement avec le téléphone (JUnit des règles ; le branchement `PhoneClient` n'est pas joué) ; « Précédente » en
  320 x 240 vue grisée seulement.
- Reste connu : « OK » puis téléphone rangé avant la réponse du serveur : le brouillon revient alors que la note est
  enregistrée.

## Captures du wiki et banc à deux clients rejoué (tâche 15, 04/12/2026)

Après les corrections de défauts, serveur dédié et deux vrais clients (MCEF, sans le pack, fr_fr), 0 alerte du guet,
images regardées.

| Passage | Mode | Bilan |
|---|---|---|
| `04-201521-deux-clients` | `duo-store` | a : tout passe, 107 pas, 13 images ; b : tout passe, 109 pas, 14 images |
| `04-202113-deux-clients` | `duo-echo` | a : 1 échec (`echo-a-photo-publiee`, vignette attendue sans actualiser), 122 pas ; b : tout passe, 78 pas |
| `04-202908-deux-clients` | `duo-echo` | a : tout passe, 125 pas, 15 images ; b : tout passe, 78 pas, 7 images |

- Joués pour la première fois en vrai client avec la page : désinstaller (alerte), « Déjà achetée : gratuite »,
  réinstaller sans payer, magasin ouvert au passage en mode avion (les applis installées gardent « Ouvrir » et
  « Désinstaller »), Carte vue à 111 blocs de l'antenne.
- **Défaut du mod vu, non corrigé** : dans la page (MCEF), la vignette de sa propre publication avec photo n'arrive
  pas seule. Le serveur répond avant de l'avoir faite (`EchoService.makeThumb`) et ne prévient personne ensuite ; la
  page montre « Toucher pour voir la photo » jusqu'à « Actualiser » (30 s attendues au passage `04-202113`). La
  correction `b22b51c` ne vaut que pour le repli. Le wiki dit le comportement actuel.
- Accueil : mode `assistant` (`04-203757`, un client solo), images `00` à `14` prises avant tout échec. Le pas
  `effacer` a échoué : la molette s'arrête dès que « Effacer le téléphone » paraît, à moitié sous la barre d'accueil,
  et le toucher revient à l'accueil (image `21b-reglages-bas`). Faiblesse de la scène, non corrigée ; les pas suivants
  échouaient en cascade, client arrêté à la main. Ce passage ne prouve donc ni l'effacement ni la suite.
- Messages et photos dans Messages reprises après la correction de l'en-tête : `04-231846` (`messages`, 12 images,
  0 échec) et `04-233318` (`messages-photo`, 9 images, 0 échec), un client solo, MCEF.
- Publication : `check_wiki.py` et `--versions` à 0 erreur ; `shoot_wiki.py` 159 pages, 0 défaut ;
  `--essai-interactif` 5 pages, 0 défaut. Deux images construites d'une source plus ancienne (`tel-carte-legende`,
  `tel-store-avion`) remplacées par la reconstruction.

## Fin de la tâche 15 (04 et 05/12/2026)

| Contrôle | Résultat |
|---|---|
| JUnit : `gradlew --offline test --rerun` | 2151 tests, 0 échec |
| GameTests sans le pack (`04-234315`) | « All 1443 required tests passed » |
| GameTests avec le pack (`04-234556`) | « All 1443 required tests passed » |
| Banc `duo-ombre` (`04-235945`) | a : tout passe, 89 pas, 10 images ; b : tout passe, 105 pas, 7 images |
| Banc `duo` du T4, non-régression (`05-000510`) | a : tout passe, 228 pas, 42 images ; b : tout passe, 133 pas, 21 images ; 0 alerte du guet |
| Banc `duo-store` et `duo-echo` | section précédente (`04-201521`, `04-202908`) |
| Wiki | publié (`cf0afb3`), workflow « Wiki » réussi |

Images des passages `04-235945` et `05-000510` non relues une à une : seul le bilan des pas l'est.

## Vignette de sa propre publication dans la page (05/12/2026)

- Défaut du passage `04-202113` corrigé (`d7742d7`) comme au repli (`b22b51c`) : après une publication avec photo, la
  page redemande le fil toutes les 1,5 s tant que la vignette manque, trois fois au plus ; quitter Écho ou toucher
  « Publications précédentes » y met fin. Aucun paquet neuf, protocole 16. Lire une page ne consomme pas
  `SocialThrottle` ni le frein de l'écran.
- Banc hors jeu (Edge sans fenêtre, faux serveur) : rouge avant (vignette à la 3e demande : 1 demande au lieu de 3,
  « Toucher pour voir la photo » ; jamais faite : 1 au lieu de 4), vert après sur six états (arrive, tout de suite,
  jamais faite = 4 demandes puis rien, sans photo, appli quittée, quittée puis rouverte). Images « arrive » et
  « jamais » regardées. « Publications précédentes » pendant l'attente : non joué.
- JUnit : `gradlew --offline -PsansPack compileJava compileDevcontentJava compileTestJava test --rerun` : 2152 tests,
  0 échec. Pas de GameTests : rien de changé côté serveur.
- Vrai client, `duo-echo` (`05-005508-deux-clients`), scène sans clic sur « Actualiser » : a tout passe, 124 pas,
  15 images ; b tout passe, 78 pas, 7 images ; 0 alerte du guet. `e04b` montre « Publié » et « Chargement… », `e04c`
  la vignette.
- Wiki : « Publier » repris (`tel-echo-publie` depuis ce passage, `tel-echo-publie-vignette` retirée, mention
  « Actualiser » retirée).
