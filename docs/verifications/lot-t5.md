# Lot T5 (Écho, Ombre, App Store) : vérification

Plan : [lot T5](../superpowers/plans/2026-12-03-lot-t5-ecosysteme.md). Ce document se complète à chaque tâche.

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
- **Non essayé en jeu** (JUnit seul) : pages précédentes d'Écho et d'Ombre, publication au nom de la Mairie
  (interrupteur seulement montré), photo retirée par l'équipe, pastille de message nouveau d'Ombre, canal fermé par
  l'équipe ; aucun essai à deux clients au repli.
