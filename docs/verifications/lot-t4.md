# Lot T4 (photos et FaceTime) : vérification

Plan : [lot T4](../superpowers/plans/archive/2026-12-02-lot-t4-photos-facetime.md). Ce document se complète à chaque tâche.

## Preuves préalables (tâche 0, 02/12/2026)

Poste de développement (Windows 11, Temurin 17.0.20.1, Forge 47.4.28, fenêtre 1280 x 720, échelle d'interface 2). Les
sondes sont du code de développement (`src/devcontent`, jamais dans le jar de production) : `SondeT4` (client),
`SondeT4Serveur` (serveur dédié), `SondeT4Jpeg` (ImageIO), lancées par `-PsondeT4=capture|modele|skin` et
`-PsondeT4Serveur=<dossier de jpeg>`. Un client de développement (`runClient`) charge le pack complet **sauf**
Embeddium, Oculus, Quick-Skin (sauf `-PwithQuickSkin`) et Reggadium : ces jars sont dans le pack des joueurs
(relevé sur le mini PC, lecture seule) mais ne se lancent pas ici. Les images citées sont dans `run/sonde-t4/` (non
versionné).

| # | Résultat | Preuve |
|---|----------|--------|
| F1 | **Établi**, avec une borne de 32 767 octets de charge au total côté serveur (discriminateur de `SimpleChannel` compris, 1 octet) | javap : `ServerboundCustomPayloadPacket` refuse `readableBytes > 32767` (« Payload may not be larger than 32767 bytes ») ; `IndexedMessageCodec.tryEncode` écrit le discriminateur par `writeByte` (1 octet) ; Forge ne découpe pas. Test JUnit jetable (non commité) sur le vrai codec : 32 767 octets lus, 32 768 refusés (`IllegalArgumentException`) ; sens serveur vers client : limite 1 048 576, 32 768 et 1 048 000 octets lus. Fixer `PhotoRules.CHUNK_BYTES = 30 000` (reste au moins 2 700 octets pour le discriminateur, le préfixe de longueur (3 octets) et les champs du paquet). Pas de GameTest jetable : le test JUnit passe par le même code de lecture et d'écriture ; non essayé : la chaîne réseau complète (`Connection`) |
| F2 | **Établi hors Embeddium et Oculus ; non établi avec** | javap `GameRenderer.renderLevel` : `Camera.setup`, puis `LevelRenderer.renderLevel`, puis `dispatchRenderStage(AFTER_LEVEL)`, puis `renderItemInHand` ; l'interface est dessinée après `renderLevel` dans `GameRenderer.render`. Sonde : les 11 stades de `AFTER_SKY` à `AFTER_LEVEL` sont vus dans l'ordre à chaque image ; `Screenshot.takeScreenshot(mainRenderTarget)` à `AFTER_LEVEL` donne le monde seul (`paysage-apres-le-monde.png` et `selfie-apres-le-monde.png`, regardées : ni main, ni barre d'objets, ni viseur) alors que la lecture en fin d'image montre la main, la barre et le faux cadre de viseur rouge dessiné au niveau de l'interface. Les shaders d'Oculus (ou le rendu d'Embeddium) peuvent changer ce que contient le tampon principal à ce stade : à vérifier avec le pack réel, en tâche 5 |
| F3 | **Établi** | `Camera.setup` lit `Options.getCameraType()` dans la même image, avant `LevelRenderer.renderLevel` (javap). Sonde : `THIRD_PERSON_FRONT` posé au début de l'image puis lu à `AFTER_LEVEL` de **la même image** : le joueur est visible de face (`selfie-apres-le-monde.png`, regardée), pas d'image d'avant, sans main ni interface ; la caméra est rendue à `FIRST_PERSON` à la fin de l'image |
| F4 | **Établi** (client et serveur dédié avec le pack) | `ImageIO` écrit du JPEG sur le client (sonde) ; sur le serveur dédié de développement lancé avec le pack, il écrit un JPEG synthétique 640 x 360 (30 781 octets), le relit (640 x 360) et lit les dimensions de 24 JPEG produits par le client (tous 640 x 360) par `ImageReader.getWidth/getHeight`, sans décoder. La lecture à la main du marqueur SOF donne les mêmes dimensions. Un JPEG tronqué à 100 octets lève `IIOException` ; un faux JPEG `NoSuchElementException` (pas de lecteur) : `PhotoRules.check` doit tout attraper. `java.awt.headless` n'est pas posé (`null`, `GraphicsEnvironment.isHeadless() = false`) et ImageIO marche quand même ; **non essayé** : `-Djava.awt.headless=true` explicite, une machine Linux sans affichage |
| F5 | **Établi pour ces scènes, avec une qualité de départ plus basse** | 4 images du monde de développement avec le pack (savane, ouest, mur dense de 16 blocs variés, selfie), 640 x 360, tailles JPEG en Kio aux qualités 0,9 / 0,8 / 0,7 / 0,6 / 0,5 / 0,4 : paysage 62,3 / 41,8 / 33,0 / 27,4 / 23,8 / 20,5 ; paysage-ouest 66,2 / 44,6 / 35,1 / 29,3 / 25,5 / 21,8 ; mur-dense 54,7 / 36,2 / 28,6 / 23,8 / 20,8 / 18,0 ; selfie 78,9 / 52,3 / 41,1 / 34,2 / 29,8 / 25,6. À 0,9, deux images sur quatre dépassent 64 Kio ; à 0,8, la plus lourde fait 52,3 Kio. `selfie-q80.jpg` regardée : lisible. L'encodeur essaie donc de 0,9 vers 0,4 jusqu'à tenir sous 64 Kio ; plancher 0,4 (18 à 26 Kio). Scènes d'intérieur, de nuit, de grotte ou avec shaders **non essayées** |
| F6 | **Faux pour la lecture** : écrire et supprimer tiennent sous 1 ms, lire non | Serveur dédié, 3 000 fichiers de 65 536 octets (écriture par fichier temporaire puis renommage atomique, lecture complète, suppression), dossier du monde d'essai effacé avant et après. Écriture : moyenne 0,650 ms, médiane 0,595, p99 1,011, pire 23,376. Lecture : moyenne **5,238 ms**, médiane 5,083, p99 7,289, pire 42,262. Suppression : moyenne 0,112, p99 0,199, pire 10,390. Balayage (listage de 3 000 fichiers et comparaison à l'index) : 6,0 ms en tout ; 300 orphelines supprimées en 34,0 ms. Une seule passe ; la cause de la lenteur de la lecture n'est pas établie ; mini PC non mesuré. **Conséquence** : toute entrée-sortie de photo se fait hors du fil du serveur (voir les notes du plan) |
| F7 | **Établi** | `InventoryScreen.renderEntityInInventory` du joueur dans un rectangle (102 x 110 px d'interface) avec ciseaux, par-dessus le téléphone ouvert (fond uni ; `modele-sur-la-page.png` regardée : modèle dans le cadre, rien ne déborde). Mesure A/B au protocole de l'essai du 30/11 (mode `fluidite`, 3 passes, synchro verticale et plafond coupés, le témoin est la même passe téléphone fermé ; chiffres du journal) ; images du jeu, ms en moyenne, passes 1 / 2 / 3, téléphone sans modèle puis avec : `accueil-repos` 1,17 / 1,11 / 1,10 puis 1,13 / 1,12 / 1,15 ; `appli-ouverture` 1,19 / 1,13 / 1,13 puis 1,16 / 1,14 / 1,14 ; `verrouille-repos` 1,17 / 1,14 / 1,08 puis 1,19 / 1,12 / 1,10 ; la différence est dans le bruit (environ 0,05 ms entre passes). Coût direct du dessin : 0,09 à 0,15 ms (envoi des commandes seul, après les 2 000 premières images), 0,23 ms de moyenne sur 50 000 images avec `glFinish` avant et après (borne haute, GPU compris), pire cas isolé 21 ms. Bien en dessous de 1 ms. La passe `glFinish` a des images par seconde plus basses par construction (arrêts du pipeline) : à ne pas comparer. **Non essayé** : modèle large ou fin selon la skin, skin d'un autre joueur, machine plus faible que ce PC |
| F8 | **Établi en partie** : décodage hors ligne des propriétés de profil ; téléchargement réel **non établi** | `SkinManager.getInsecureSkinInformation(profil)` décode la propriété `textures` d'un profil sans signature et rend la texture SKIN (URL, modèle `slim`), avec et sans `-PwithQuickSkin` (Quick-Skin 4.1.0 chargé, son `MixinSkinManager` s'applique ; seul `armor.LocalArmorLayerMixin` échoue au journal) ; un profil sans propriété rend 0 texture (repli : `DefaultPlayerSkin`, ici `slim/makena.png`). Lu par javap : `PlayerInfo.registerTextures` appelle `SkinManager.registerSkins(profil, rappel, true)` : le jeu **exige la signature de Mojang** pour la skin d'un autre joueur, donc le serveur devra transmettre la propriété `textures` **intacte, signature comprise** ; Quick-Skin intercepte `registerSkins` en tête (`MixinSkinManager.quickskin$wrapRegisterSkins`) et décide d'après l'UUID. **Non essayé** : un vrai profil signé (pas de session Mojang en développement), le téléchargement sur `textures.minecraft.net`, l'effet réel de Quick-Skin sur un joueur non suivi |

### Conséquences pour les tâches suivantes

Consignées dans le plan (section « Notes de la tâche 0 »).

## Tâches 1 et 2 : stockage, quota, balayage, retrait par l'équipe (02/12/2026)

Code : `phone/photo/` (`PhotoRules`, `PhotoIndex`, `PhotoFiles`, `PhotoLog`, `PhotoRef`, `PhotoStore`, `PhotoRemovals`,
`PhotoCommands`), réglages `photoMaxBytes`, `photosPerPlayer`, `photosServerMax`, `photosPerMinute`, `galleryMax`
(`PhoneConfig`). Aucun paquet ni protocole 15 : ils viennent à la tâche 3.

| Preuve | Résultat (commande, chiffre) |
|--------|------------------------------|
| JUnit des photos : `./gradlew test --tests 'dev.oneforallsurvival.phone.photo.*'` | 55 tests verts (règles et bornes, index, fichiers, journal, moteur) |
| JUnit complet : `./gradlew test` | 1526 tests, 0 échec (somme des `build/test-results`) |
| GameTests sans le pack : `./gradlew runGameTestServer` | « All 1317 required tests passed », dont 7 de `PhotoStockageGameTests` (lots `telephone_photos_stock`, `_quota`, `_quota_serveur`, `_sans_source`) et 6 de `PhotoModerationGameTests` (lot `telephone_photos_moderation`) |
| GameTests avec le pack : `./gradlew runGameTestServer -PwithPack` | « All 1317 required tests passed » (pack chargé : 116 lignes Create/Crafts & Additions au journal contre 9) |

Mutations vues rouges (passe dans un dossier de sauvegarde neuf, restauration des seuls fichiers sauvegardés,
`grep MUTATION` vide ensuite), sur `PhotoStoreEngineTest` : quota vérifié après l'écriture : 3 tests rouges (quota du
joueur, quota du serveur, quota avant frein) ; balayage qui ne lit qu'une source de références : 1 rouge ; retrait qui
garde le fichier : 2 rouges. Pas rejouées au niveau des GameTests.

Écarts au plan, voulus (notes de la tâche 0) :
- Toute entrée-sortie de photo va sur un fil à part (`oneforallsurvival-photos`) ; `PhotoStore.store` rend `STORED` dès
  l'acceptation (la photo est inscrite à l'index et compte au quota), le résultat final (`STORED` ou `IO_ERROR`) arrive
  par un rappel au tic suivant. `bytes(...)` synchrone est remplacé par `read(serveur, id, rappel)`, `sweep(serveur,
  références)` par `sweep(serveur, rappel)` qui lit les sources inscrites (`addReferenceSource` rend de quoi la retirer).
- Sans aucune source de références inscrite, le balayage ne supprime rien (sinon tout paraîtrait orphelin avant les
  tâches 4 et 7). Une photo de moins de 5 minutes n'est jamais balayée.
- `/phone photos voir <id>` ne rend que la fiche (auteur, date, taille, état) : l'ouverture de l'image chez le membre de
  l'équipe passe par le chemin de lecture de la tâche 4, qui n'existe pas encore.
- La ligne du journal du serveur dit l'identifiant, le nom de l'auteur et la taille ; l'UUID du titulaire n'y est pas
  (consigne du lot), relu par un GameTest.
- Les photos retirées restent à l'index (2 000 au plus) pour dire « Photo retirée par l'équipe » ; leurs avis pour
  l'auteur absent sont gardés dans l'index.

Non prouvé : ces deux tâches n'ont pas été jouées sur serveur dédié ni avec un vrai client (aucun paquet n'existe) ;
mini PC non mesuré ; la lecture d'une photo de 64 Kio sur le fil à part n'a pas été chronométrée en charge ; balayage de
minuit joué seulement par appel direct (le changement de jour de `EconomyClock` n'a pas été simulé) ; plafonds réels de
60 et 3 000 photos prouvés en JUnit seulement (les GameTests abaissent les plafonds).

## Tâche 3 : envoi des photos par paquets morcelés (02/12/2026)

Code : `phone/photo/` (`PhotoUploads` assembleur pur, `PhoneMediaUploadPacket` id 36 client vers serveur,
`PhoneMediaStatePacket` id 37 serveur vers client, `PhotoActions`), `phone/photo/client/PhotoClient` (mémoire du client),
`BenchNetwork` au **protocole « 15 »**. Premier paquet nouveau du lot : le canal change de version ici, une seule fois.

| Preuve | Résultat (commande, chiffre) |
|--------|------------------------------|
| JUnit des photos : `./gradlew test --tests 'dev.oneforallsurvival.phone.photo.*'` | verts (assembleur : ordre, doublon, trou, taille d'un morceau, total menteur, plafond, second envoi, annulation, délai à la borne exacte, mémoire rendue ; paquets : aller-retour, bornes à la construction et à la lecture, plus gros morceau sous la limite, `toString` ; quota rejugé à la fin d'un envoi) |
| JUnit complet : `./gradlew test` | 1556 tests, 0 échec (somme des `build/test-results`) |
| Plus gros paquet client vers serveur | test JUnit : en-tête le plus large (tous champs au maximum) + 30 000 octets + 1 octet de discriminateur tient sous 32 767 avec au moins 2 000 octets de marge |
| GameTests sans le pack : `./gradlew runGameTestServer` | « All 1325 required tests passed » (1317 + 8 de `PhotoEnvoiGameTests`, lots `telephone_photos_envoi` : 6 et `telephone_photos_envoi_quota` : 2) |
| GameTests avec le pack : `./gradlew runGameTestServer -PwithPack` | « All 1325 required tests passed » |
| « client en 14 refusé » | `TelephoneReseauGameTests.unClientDUnAncienProtocoleEstRefuse` : version « 15 », « 10 » à « 14 » refusés, « 15 » accepté ; l'étape correspondante de l'E2E (`E2eTelephone`, `E2eTelephoneServeur`) est mise à jour, **non rejouée** |

Ce que prouvent les GameTests (paquets écrits puis relus par `JoueurDeTest.envoyer`, traités par le gestionnaire) : un
envoi de 64 000 octets en trois morceaux est rangé au nom du joueur et du téléphone de sa session, relu octet pour octet,
l'issue arrive au tic de la publication ; morceau hors ordre, morceau trop court, total menteur, taille au-delà de
`photoMaxBytes`, fin à laquelle manque un morceau, image qui n'est pas un JPEG : refusés, ni fichier, ni entrée à l'index,
ni mémoire retenue ; second envoi en même temps refusé, le premier aboutit ; départ ou changement de dimension : envoi
jeté, celui d'un autre joueur intact ; envoi sans morceau pendant 30 s : jeté et joueur prévenu (550 tics : tient encore,
610 : jeté) ; téléphone verrouillé, téléphone sorti de la main, numéro de session d'un autre joueur, faux joueur portant
l'identifiant d'un vrai : aucune réponse, rien ouvert ; quota atteint : refusé dès le début sans rien réserver, et quota
rempli par un autre appareil pendant l'envoi : refusé à la fin sans rien écrire ; le quota est par joueur.

Mutation vue rouge (passe dans un dossier de sauvegarde neuf, restauration du seul fichier sauvegardé, `grep MUTATION`
vide ensuite) : contrôle d'ordre des morceaux retiré (`index != p.next`) : 2 tests rouges de `PhotoUploadsTest` (hors
ordre, doublon). Pas rejouée au niveau des GameTests.

Écarts au plan, voulus :
- `PhotoUploads.begin(player, upload, bytes, total, selfie, tick)` : le selfie annoncé au début est gardé pour la fin ;
  `expired(tick)` jette et rend des `Dropped(player, upload)` (pour prévenir le joueur avec son numéro d'envoi).
- Le second `BEGIN` d'un joueur est refusé (le premier reste) ; tout morceau fautif jette l'envoi entier.
- Quota du joueur et du serveur jugés **dès `BEGIN`** (rien n'est réservé au refus) puis rejugés par `PhotoStore.store` à
  `END`. `PhotoStore.limits()` et `Engine.limits()` / `Engine.room(author)` ajoutés (lecture des plafonds du moment).
- L'issue arrive au tic de la publication de l'écriture, pas à `END` ; un refus immédiat répond tout de suite. Un geste
  refusé pour verrou, batterie ou session ne répond rien (comme la messagerie) et jette l'envoi du joueur.
- Pas d'ajout à la galerie ici : la galerie est la tâche 4 ; l'identifiant rangé est rendu dans l'issue.
- Côté client : `PhoneClient.acceptMedia` garde la dernière issue (`PhotoClient`, mémoire seulement, oubliée à la
  déconnexion) ; l'envoi lui-même est la tâche 5.

Non prouvé : serveur dédié et vrai client (aucun client ne parle encore ce paquet) ; l'E2E (étape du protocole) non
rejoué ; mini PC non mesuré. Le texte du wiki (`wiki/data/telephone.json`) dit encore « protocole 14 » : à reprendre à la
tâche 11.

## Tâche 4 : galerie et lecture des photos (02/12/2026)

Code : `phone/photo/` (`PhoneGallery` : `SavedData` par `phone_id`, `PhotoAccess` : droit de voir, `PhotoServing` : file des
images servies, `PhotoActions` : gestes `LIST`, `FETCH`, `DELETE`, `SAVE` et retrait), `phone/photo/client/` (`PhotoCache`
16 Mio en mémoire, `PhotoDownload`, `PhotoClient`). `PhoneMediaUploadPacket` gagne `LIST`, `FETCH`, `DELETE`, `SAVE`
(l'identifiant de photo voyage dans `data`, 16 octets) ; `PhoneMediaStatePacket` gagne `GALLERY`, `PART`, `REMOVED`,
`MISSING`. Aucun changement de protocole (déjà « 15 »).

| Preuve | Résultat (commande, chiffre) |
|--------|------------------------------|
| JUnit complet : `./gradlew test` | 1588 tests, 0 échec (somme des `build/test-results`) ; dont, pour cette tâche : `PhoneGalleryTest` (plafond, ordre, doublon, retrait partout, effacement, NBT abîmé ou trop long), `PhotoServingTest` (un morceau par appel, une image à la fois, file bornée à 4, retrait, départ, `toString`), `PhotoCacheTest` (borne en octets, éviction de la moins récente, oubli, réassemblage côté client), `PhoneMediaPacketsTest` complété (galerie, morceau, retrait, introuvable, bornes, plus gros paquet de galerie sous 1 Mio) |
| GameTests sans le pack : `./gradlew runGameTestServer` | « All 1333 required tests passed » (1325 + 8 de `GalerieGameTests`, lot `telephone_photos_galerie`) |
| GameTests avec le pack : `./gradlew runGameTestServer -PwithPack` | « All 1333 required tests passed » |
| Mutation vue rouge : `PhotoAccess.maySee` toujours vrai | 2 GameTests rouges (`laLectureDUnePhotoDUnAutreRepondCommeUneInconnue`, `leRetraitParLEquipePousse...`) ; passe dans un dossier de sauvegarde neuf, restauration du seul fichier sauvegardé, `grep MUTATION` vide ensuite |

Ce que prouvent les GameTests (paquets écrits puis relus, traités par le gestionnaire) : après un envoi complet la
galerie du téléphone cite la photo, `LIST` la redonne, `FETCH` la sert en trois morceaux d'au plus 30 000 octets (un par
tic au plus, rien le tic même de la demande) remis bout à bout à l'identique ; un joueur qui connaît l'identifiant d'une
photo d'un autre reçoit la **même réponse** qu'une photo inconnue (« introuvable », mêmes champs, aucun morceau), y
compris pour « Enregistrer » ; supprimer de la galerie puis balayer : fichier parti, entrée oubliée, quota libéré (la
photo vieillie à la main pour passer le délai de grâce), et tant qu'une galerie la cite le balayage la garde ; deux
copies d'un téléphone (même `phone_id`) partagent la galerie et la lecture ; le retrait par l'équipe pousse `REMOVED` et
la galerie à jour au client qui la tient, rien à un autre client, libère le quota, rend la photo introuvable, et la galerie
et l'index relus après une écriture sur fichier ne la gardent pas ; une galerie pleine (200) refuse l'envoi avant tout ;
« Enregistrer » une photo déjà là ne la double pas, effacer le téléphone vide sa galerie ; `/phone photos voir` envoie
l'image (3 morceaux, identique) au membre de l'équipe sans passer par une galerie, refuse niveau 0, n'envoie pas une
retirée.

Écarts au plan, voulus :
- `PhoneGallery.add(phoneId, PhotoRef)` (et `add(phoneId, ref, max)`) à la place de `add(phoneId, UUID)` : la galerie garde
  la date et le selfie pour les montrer sans relire l'index. `photos(phoneId)` rend des `PhotoRef`, `PhotoAccess.gallery`
  en retire les photos retirées ou disparues de l'index.
- Les gestes `FETCH`, `DELETE` et `SAVE` portent l'identifiant de photo dans `data` (16 octets) plutôt qu'un nouveau
  champ : le paquet de la tâche 3 ne change pas de forme. `DELETE` et `SAVE` passent par le frein de l'écran, `LIST` et
  `FETCH` non (lecture).
- Galerie pleine : l'envoi est refusé dès `BEGIN` et rejugé à `END` avec la réponse `PLAYER_FULL` (« Mémoire pleine »),
  pas de réponse propre à la galerie.
- Deux états de plus que le plan : `MISSING` (réponse unique à tout refus de lecture : photo inconnue, retirée, d'un
  autre, hors galerie, file pleine) et la retenue côté serveur des photos reçues en entier par chaque client
  (`PhotoServing.MAX_SERVED` = 512, la plus ancienne oubliée) pour savoir à qui annoncer un retrait.
- Le balayage a maintenant une source permanente (les galeries, inscrite par `PhotoActions.install()` au démarrage du
  mod) : l'essai « sans source, le balayage ne supprime rien » du lot `telephone_photos_sans_source` coupe les sources
  par `PhotoStore.muteSourcesForTests`.
- `/phone photos voir` envoie l'image au client du membre de l'équipe (même chemin que la lecture, sans contrôle de
  galerie, un message « envoyée à ton jeu ») ; l'**affichage** à l'écran (visionneuse) reste à écrire (tâche 6) : le
  client la garde dans son cache mémoire (`PhotoClient.image`).
- `SAVE` ne juge aujourd'hui que la galerie du téléphone (donc « déjà là ») : il prendra son sens avec les fils de messages
  de la tâche 7, qui étendront `PhotoAccess.maySee`.
- Le téléphone effacé (`ERASE` et `/phone reset`) vide sa galerie (`PhotoActions.onPhoneErased`).

Pour la tâche 11 (wiki, sans toucher à `wiki/` ici) : le wiki dit encore « protocole 14 » (`wiki/data/telephone.json`) ;
la commande `/phone photos voir` envoie maintenant l'image (visible seulement quand la visionneuse existera) ; clés de
langue ajoutées `command.oneforallsurvival.phone.photos.voir.sent` et `.busy`.

Non prouvé : serveur dédié, vrai client (aucun client ne demande encore la galerie ni une image : l'interface est aux
tâches 5 et 6), mini PC ; le temps de lecture d'une photo de 64 Kio en charge ; le balayage de minuit réel ; la lecture
simultanée de plusieurs clients sur un vrai réseau (les GameTests lisent les octets écrits, pas ceux d'une vraie
connexion) ; mémoire du client sous 16 Mio de photos (cache testé en JUnit seulement).

## Tâche 5 : viseur et capture côté client (02/12/2026)

Code (état des tâches 5 et 6 ; cadrage 16:9, 640 x 360 et 64 Kio remplacés par la tâche 12, voir sa section) : `phone/client/camera/` (`CameraMode` état pur du viseur, `PhotoFrame` cadrage 16:9 et réduction à 640 x 360,
`JpegEncoder` qualité 0,9 descendant à 0,4 sous 64 Kio, `PhotoUploader` découpage en morceaux de 30 000 octets,
`PhotoCapture` lecture du tampon au stade `AFTER_LEVEL` et fil à part, `CameraClient` évènements et envoi,
`CameraOverlay` cadre et déclencheur) ; côté serveur `PhoneActionPacket.Action.CAMERA_ENTER` et `CAMERA_EXIT`,
`PhoneSession.cameraOpen`, `CloseReason.CAMERA_TIMEOUT`, réglage `cameraMaxSeconds` (300) ; plomberie client des photos
(`PhotoClient.Event`, `PhotoFetcher`, `PhotoTexture`, `PhotoViewerScreen` : la visionneuse de l'équipe), relais des gestes
`photoList`, `photoWant`, `photoDelete`, `cameraOpen` par `MediaBridgeMessages`. Aucun changement de protocole (déjà 15).

| Preuve | Résultat (commande, chiffre) |
|--------|------------------------------|
| JUnit complet : `./gradlew test` | 1681 tests, 0 échec (somme des `build/test-results`) ; 93 de plus qu'au lot précédent, dont `CameraCaptureTest` (cadrage à toutes les formes de fenêtre, moyenne de zone, boucle de qualité 0,9 vers 0,4 avec un faux encodeur, plancher et refus au-delà, vrai JPEG accepté par `PhotoRules.check`, découpage de 1 à 65 536 octets remis bout à bout identique, transitions du viseur, durée de 5 minutes à la milliseconde), `MediaBridgeMessagesTest`, `PhotoFetcherTest`, `PhoneClientTest` complété |
| GameTests sans le pack : `./gradlew runGameTestServer` | « All 1339 required tests passed » (1333 + 6 de `CameraGameTests`, lots `telephone_camera` : 5 et `telephone_camera_delai` : 1) |
| GameTests avec le pack : `./gradlew runGameTestServer -PwithPack` | « All 1339 required tests passed » |
| Essai réel, vrai client MCEF : `runClient -PwithMcef -PtelephoneShots=frames-photos-page -PtelephoneShotsMode=photos -PtelephoneShotsLangue=fr_fr --args=--username=Robin`, fenêtre 1280 x 720 sur le second écran | les pas du viseur passent : icône « Appareil photo » cliquée dans la page, écran fermé, viseur ouvert, session du serveur « ouvert », souris libre pendant tout le viseur (mode du curseur normal, `isMouseGrabbed` faux), 3 prises par le vrai chemin (`KeyMapping.click` de l'attaque, évènement annulé), bloc visé intact, selfie par le clic droit (caméra `THIRD_PERSON_FRONT`), retour par l'appel de `pauseGame` (Échap), session « fermé » côté viseur et téléphone rouvert sur la même session |
| Essai réel du repli avec le pack : `runClient -PwithPack -PtelephoneShots=frames-photos-repli -PtelephoneShotsMode=photos` | « bilan : TOUT PASSE, 11 image(s), 42 pas réussis » ; mêmes prises ; Échap, session rouverte sur l'écran de repli |

Ce que les prises donnent au serveur (journal du serveur et relecture du fichier rangé par l'essai) : trois photos
**640 x 360**, verdict `PhotoRules.check` = `OK`, 63 446, 34 220 et 63 446 octets pour une scène de blocs variés, un
selfie et la même scène (page, MCEF) ; 63 287, 33 726 et 63 287 octets (repli, avec le pack) ; **qualité 0,9 à chaque
fois** (la boucle de qualité n'est descendue sous 0,9 dans aucune de ces six prises : elle est prouvée par JUnit seulement
sur des images que le faux encodeur rend lourdes, et par le bruit pur qui n'entre pas même à 0,4). Lecture du tampon
sur le fil de rendu : **2,8 à 5,8 ms** (six relevés) ; réduction et encodage sur le fil à part : 11,5 à 63,2 ms (le
premier est le plus long : JIT froid). Images regardées (`run/frames-photos-page/`, `run/frames-photos-repli/`) :
`ph01-viseur.png` (aucune main, aucune barre d'objets ni viseur du jeu ; le cadre blanc, le point rouge « PHOTO »,
le déclencheur et l'aide sont à l'écran), `ph02-photo-enregistree.png` (« Photo enregistrée »),
`ph03-viseur-selfie.png` et `ph04-selfie-enregistre.png` (« SELFIE », le joueur de face) ; `photo-1.jpg`,
`photo-2-selfie.jpg`, `photo-3.jpg` (les images **rangées** par le serveur : ni main, ni interface, ni cadre, le selfie
montre le joueur de face sans rien d'autre) ; `ph11-visionneuse-equipe.png` (voir tâche 6).

Écarts au plan, voulus :
- **Le selfie reste en troisième personne de face tant que le mode selfie est choisi** (le plan disait « le temps d'une
  image ») : l'aperçu est ce qui part, et il n'y a pas de clignotement de caméra. F3 (`THIRD_PERSON_FRONT` pris dès l'image
  où on le pose) est donc moins sollicité que prévu ; la caméra d'avant est rendue en sortant du viseur, quel que soit le
  chemin (Échap, autre écran, déconnexion, fermeture par le serveur).
- Le viseur cache l'interface et la main du jeu en annulant, le temps qu'il est ouvert, tous les
  `RenderGuiOverlayEvent.Pre` et `RenderHandEvent` (l'image est de toute façon lue avant eux, au stade `AFTER_LEVEL`) ;
  `CameraOverlay` dessine par-dessus, après l'interface.
- Échap est reconnu par l'ouverture du menu pause (`ScreenEvent.Opening` annulé) ; tout autre écran qui s'ouvre ferme le
  viseur **et** le téléphone (`CLOSE`). `CAMERA_EXIT` ne passe pas par le frein de l'écran (comme `CLOSE`).
- Les paquets d'un envoi partent deux par tic ; une issue du serveur autre que « rangée » retire le reste de l'envoi ; la
  première issue d'un envoi fait la ligne d'état, les suivantes (morceaux déjà partis) s'ignorent.
- `PhoneConfig.overrideCameraMaxTicksForTests` (développement) : la durée du viseur est un réglage global, l'essai qui la
  raccourcit a son lot (`telephone_camera_delai`) ; un premier passage avait rougi un essai voisin de la batterie (lots
  tournant ensemble).

**Non prouvé** : la capture **avec Embeddium et Oculus** (et shaders) : ces mods sont dans le pack des joueurs mais ne se
lancent pas en développement (noms SRG, mixins sur le moteur de rendu ; seul Quick-Skin a un chemin de traduction dans
`build.gradle`, ce que la tâche 0 a déjà noté) : à essayer par Killian (`docs/a-tester-par-killian.md`) ; serveur
dédié et E2E (tâche 10) ; la boucle de qualité sur de vraies scènes lourdes (intérieur, nuit, grotte : les 6 prises sont
au plus à 63 Kio à 0,9) ; mini PC ; chemin Échap par la vraie touche (l'essai appelle `Minecraft.pauseGame`, ce que fait
le gestionnaire de clavier) ; le viseur sans SourisLibre (la souris libre de l'essai vient de la garde de développement :
en jeu normal, Minecraft capture la souris comme d'habitude, c'est voulu).

## Tâche 6 : applications Appareil photo et Photos, page et repli (02/12/2026)

Code : page `html/phone/` (`index.html` : icônes `app-photos` et `app-camera`, section `#photos` avec la grille et la
visionneuse `#ph-viewer` ; `phone.css` ; `phone.js` : section « Application Photos (T4, tâche 6) », `window.phone.photos`,
entrée dans `paintChrome`, `collectRects`, `onTap`, faux serveur `#mock` à photos dessinées au canevas) ;
`MediaBridgeMessages` (tâche 5) relit les gestes ; `PhoneWebScreen` relaie (`showMedia`, trois images en route au plus,
une image déjà reçue part à la page une seule fois) ; repli : `PhoneFallbackScreen` (page `PHOTOS`, boutons de
l'accueil), `PhoneFallbackLayout.photos` et la rangée « Appareil photo » / « Photos » de l'accueil,
`PhoneFallbackPhotos` (règles pures) ; la visionneuse de l'équipe est `PhotoViewerScreen` (tâche 5, ouverte par la
commande).

| Preuve | Résultat (commande, chiffre) |
|--------|------------------------------|
| JUnit complet : `./gradlew test` | 1681 tests, 0 échec (la même passe que la tâche 5 : 1588 + 93) ; pour cette tâche : `PhotosPageTest` (10 : limites de la page égales à celles du jeu et du serveur, image refusée si elle n'est pas du `data:image/jpeg;base64`, chaque id lu existe, zones de toucher lisibles par le jeu et sous les 64 boîtes, messages de la page = ceux que `MediaBridgeMessages` relit, entrée dans `paintChrome`, image identique ignorée, langues complètes en français et en anglais, textes français avec accents), `PhoneFallbackPhotosTest` (rang, cadre de l'image, mise en page à 8 tailles d'interface de 320 x 240 à 1920 x 1080 et 320 x 480, l'accueil avec la rangée de deux boutons et le texte au-dessus) |
| GameTests | inchangés par cette tâche (aucun geste serveur nouveau) : 1339 sans et avec le pack, relevés à la tâche 5 sur le même code serveur |
| Page hors jeu : copie sans CSP de la page, `msedge --headless=new --window-size=800,844 --virtual-time-budget=9000` sur un pilote qui touche les éléments d'une `iframe` 390 x 844 par `elementFromPoint` (leçon du 2026-11-27) | six états regardés : accueil à six icônes (deux rangées), grille de 25 photos (étiquette « Selfie »), visionneuse (photo 16:9 centrée, date, corbeille), alerte « Supprimer la photo ? », photo retirée par l'équipe (« Photo retirée par l'équipe », corbeille cachée), galerie vide (« Aucune photo ») ; touchers par `elementFromPoint` : tous répondent, l'icône « Appareil photo » envoie `cameraOpen` ; la suppression confirmée laisse 11 photos sur 12 |
| Essai réel, page (MCEF) : `runClient -PwithMcef -PtelephoneShots=frames-photos-page -PtelephoneShotsMode=photos -PtelephoneShotsLangue=fr_fr --args=--username=Robin` | « bilan : TOUT PASSE, 12 image(s), 51 pas réussis » : photos de la tâche 5, puis l'appli Photos par un vrai clic : galerie de 3 images 640 x 360 (relues dans la page : `naturalWidth`, une étiquette « Selfie », « 3 photos »), vignette, visionneuse (`pv-img` de 640 px), corbeille puis « Supprimer » : 2 restantes au serveur et au client ; `/phone photos retirer <id>` tapée par le joueur pendant qu'il regarde la photo : « Photo retirée par l'équipe », corbeille cachée, retour à la grille sans elle ; Échap puis `/phone photos voir <id>` : la visionneuse de l'équipe s'ouvre sur l'image ; pont : `{ready=3, layout=16, setup=1, msgList=3, unlock=1, cameraOpen=1, photoList=1, photoWant=4, photoDelete=1}`, **0 étranger**, souris libre du début à la fin |
| Essai réel, repli avec le pack : `runClient -PwithPack -PtelephoneShots=frames-photos-repli -PtelephoneShotsMode=photos` | « bilan : TOUT PASSE, 11 image(s), 42 pas réussis » : accueil avec la rangée « Appareil photo » / « Photos », galerie (une photo à la fois, « 1 / 3 · 02/12 03:43 »), « Suivante », « Supprimer » puis « Confirmer » (2 restantes), retrait par l'équipe, visionneuse de l'équipe |

Images regardées (`run/frames-photos-page/`, `run/frames-photos-repli/`) : `ph05-galerie.png` (trois vignettes dont un
selfie, « 3 photos »), `ph06-visionneuse.png`, `ph07-confirmer-la-suppression.png` (alerte « Supprimer la photo ? »),
`ph08-apres-suppression.png`, `ph09-retiree-par-l-equipe.png` (« Photo retirée par l'équipe » et le message du serveur au
joueur dans le chat), `ph10-grille-apres-retrait.png`, `ph11-visionneuse-equipe.png` (photo en grand, « Photo a0277187 »,
« Fermer ») ; repli : `ph00-accueil.png`, `ph05-galerie.png`, `ph06-repli-photo-2.png`, `ph07-repli-confirmer.png`
(« Confirmer » entouré), `ph08-repli-apres-suppression.png`, `ph11-visionneuse-equipe.png`.

**Bogue trouvé et corrigé par l'essai réel** : la visionneuse s'ouvrait mais le jeu ne recevait jamais sa mise en page
(`pv-delete` introuvable). Cause relevée par un traceur dans la page (appels de `scheduleLayout` toutes les 50 ms) : le
jeu (`PhoneWebScreen.pumpPhotos`) renvoyait à la page, à chaque tic, l'image déjà reçue de la photo voulue ; chaque
réception demandait une mise en page, ce qui réarmait sans fin le minuteur (`scheduleLayout(150)` ne tire jamais si on le
rappelle plus vite que son délai). Corrigé en deux points : le jeu donne une image à la page **une fois par demande**
(`wanted`) et la page ignore une image identique à celle qu'elle a.

Écarts au plan, voulus :
- **Repli = une photo à la fois** (« Précédente », « Suivante », « Supprimer » confirmé, « Retour », flèches du clavier) et
  non une grille de vignettes : la texture de la photo regardée (`PhotoTexture`, libérée en la quittant), la suivante
  demandée seulement ; plus petite surface à 320 x 240. L'accueil du repli gagne une rangée à deux boutons.
- **« Partager » et « Enregistrer »** (tâche 7) ne sont pas dans cette tâche : ils demandent `SEND_PHOTO` et les fils de
  messages, qui n'existent pas encore. `SAVE` côté serveur reste sans interface.
- Dans le repli, une photo retirée par l'équipe **disparaît** de la liste (la galerie mise à jour arrive juste après) sans
  afficher « Photo retirée par l'équipe » ; la page le dit parce que sa visionneuse reste ouverte (voulu : elle ne ferme pas
  une photo retirée).
- Les images de la page sont demandées **celles qu'on voit seulement** (24 au plus par demande, trois en route au
  plus), jamais écrites sur le disque ; la page garde 40 images en mémoire.
- Les photos de la page passent par `window.phone.photos` en `data:image/jpeg;base64` (schéma `data:` déjà permis par la
  CSP, qui ne change pas) : jamais d'adresse externe ; la page n'accepte que cette forme.
- Les essais réels `photos` (page) et `photos-repli` partagent le mode `photos` : la page ou le repli se choisit par
  MCEF (`-PwithMcef`) ; `TelephoneBilan` connaît les deux listes d'étapes.

Ce qui change pour le joueur (pour le wiki, tâche 11, `wiki/` non touché ici) : deux icônes sur l'accueil (« Photos »,
« Appareil photo »), le viseur (clic gauche photo, clic droit selfie, Échap retour, cinq minutes au plus, batterie comme
un écran allumé), la grille de photos (« Selfie » sur les selfies), la visionneuse avec corbeille confirmée, « Photo
retirée par l'équipe », « Mémoire pleine », « Attends un peu », « Le viseur est resté ouvert trop longtemps » ; pour
l'équipe : `/phone photos voir <id>` ouvre maintenant la photo (bouton « Fermer »). Le wiki dit encore « protocole 14 ».

**Non prouvé** : Embeddium, Oculus et shaders (voir tâche 5) ; serveur dédié et E2E ; `Photos` avec 200 photos dans le
vrai client (défilement vu seulement dans la page hors jeu, 25 photos) ; la page avec 20 photos ou plus sous MCEF ;
`PhotosPageTest` ne rejoue pas la page (il lit les sources) : le comportement est prouvé par le pilote hors jeu et l'essai
réel ; le repli à 320 x 240 et à l'échelle 4 en vrai client (la mise en page est testée à 8 tailles, l'essai réel n'a
tourné qu'à 1280 x 720, échelle 2) ; la page avec le pack et le repli sans le pack ; mini PC.

## Tâche 7 : partage de photos dans Messages (02/12/2026)

Code : `Message.photo` (NBT tolérant, texte vide permis avec photo), `MessageRules.cleanCaption`, `MessageService.sendPhoto`
(photo dans la galerie du téléphone porté et vivante, sinon `NO_PHOTO` ; même frein que le texte ; 400 FE par antenne,
`antennaPhotoMessageFe`), geste `SEND_PHOTO` (sous le frein de l'écran), `PhoneMessages.referencedPhotos` (source du balayage) et
`cites`, `PhotoAccess.maySee` étendu aux fils de la carte SIM de la session, `REMOVED` poussé aux fils, `SAVE` (tâche 4) a
maintenant son interface ; page (`pv-share`, bulle image, `mt-save-<n>`, « Photo retirée », aperçu « Photo » en liste) ; repli
(« Partager » : une rangée de plus à l'écran Photos, bulle « [Photo] » touchable, « Enregistrer »).

| Preuve | Résultat |
|--------|----------|
| JUnit complet | 1709 tests, 0 échec (28 de plus : message, règles, paquets, ponts, repli, page) |
| GameTests sans puis avec le pack | « All 1348 required tests passed » (1339 + 9 : `MessagesPhotoGameTests`, lots `telephone_messages_photo` 8 et `_balayage` 1) |
| Page hors jeu (Edge sans fenêtre, transitions coupées) | partage depuis la visionneuse, annuler, fil à 3 photos (envoyée, reçue avec légende, retirée), enregistrer (`photoSave`, « Enregistrée », toast), retirée, galerie pleine : tous OK, image regardée |
| Essai réel page : `runClient -PwithMcef -PtelephoneShots=frames-mp-page -PtelephoneShotsMode=messages-photo` | « TOUT PASSE, 9 image(s), 44 pas » : Partager, liste « Envoyer la photo à… », photo envoyée relue au serveur, photo de Maëlle reçue, Enregistrer (galerie 2 vers 3, quota inchangé), retrait par l'équipe |
| Essai réel repli : `runClient -PwithPack -PtelephoneShotsMode=messages-photo` | « TOUT PASSE, 9 image(s), 40 pas » : mêmes étapes, bulle touchée, Enregistrer |
| Mutations vues rouges | `maySee` sans les fils : 7 GameTests rouges ; `SEND_PHOTO` hors des gestes sous frein : « le frein de l'écran écarte la seconde photo » rouge ; photo non écrite au NBT : 1 JUnit rouge ; restaurées, `grep MUTATION` vide |

Images regardées : `run/frames-mp-page/` (`mp03` liste de partage, `mp04`, `mp05`, `mp06`, `mp08`) et `run/frames-mp-repli/`.

Écarts : mode d'essai nommé `messages-photo` (plan) ; « Partager » passe par la liste des conversations (pas de sélecteur de photo
dans un fil) ; repli : photo d'un fil regardée seule (Enregistrer, Retour). Un premier essai réel a échoué (NPE) faute de remise à zéro
de `releveDemande` dans une action : corrigé.

Non prouvé : deux vrais joueurs sur serveur dédié, E2E (tâche 10), mini PC, repli à 320 x 240 et échelle 4 en vrai client (mise en
page testée à 8 tailles), le wiki dit encore « protocole 14 » (tâche 11).

## Tâche 8 : FaceTime côté serveur (02/12/2026)

Code : `CallBook.Call` gagne `callerCamera` et `calleeCamera` (`setCamera` : refusé en sonnerie et hors appel, rendu tel quel si rien
ne change) ; `CallService.setCamera` (refuse les urgences, ne prévient les écouteurs que d'un vrai changement), `dialFaceTime` (caméra
de l'appelant allumée au décroché, refus du 17 et du 15 : `facetime_emergency`) ; la poignée de trafic suit `kindOf(call)` (`FACETIME`
dès qu'une caméra est allumée, `CALL` sinon), rouverte au même point que le changement de trajet (`verdict`), l'ancienne fermée
avant la nouvelle ; `CallUpdates` : batterie à `facetimeDrainPerTick` (4 FE/t) pour les deux bouts, et pour l'écran ouvert sur le
téléphone de l'appel (`screenDrainPerTick`, appelé par `PhoneService`) ; `FaceTimePoses` (pose de tête relative au corps, profil une
fois par caméra allumée, poses qui changent seulement, `facetimePosePeriod` 2 tics, jamais de position) ; `PhoneFaceTimePacket` (id
38, borné à la construction, `toString` sans nom ni skin) ; `VoiceActivity` (dernier tic de micro par joueur, écrit par le fil vocal,
lu au tic) ; gestes `CAMERA_ON`, `CAMERA_OFF` (jamais freiné), `DIAL_FACETIME` ; `PhoneCallStatePacket.cameraMine` et `cameraTheirs`
(en fin de paquet). Le protocole reste **15** (une seule montée pour le lot, déjà faite à la tâche 3) : « client en 14 refusé »
inchangé, vérifié par le GameTest existant, qui passe.

| Preuve | Résultat |
|--------|----------|
| JUnit complet | 1740 tests, 0 échec (31 de plus : caméras du carnet, paquets, poses, activité vocale) |
| GameTests sans le pack : `./gradlew runGameTestServer` | « All 1362 required tests passed » (1348 + 14 de `FaceTimeGameTests` : lots `telephone_facetime_a` 7, `_b` 5, `_urgence` 1, `_arret` 1) |
| GameTests avec le pack : `./gradlew runGameTestServer -PwithPack` | « All 1362 required tests passed » |
| Mutation vue rouge : ancienne poignée non fermée au passage CALL/FACETIME | 9 GameTests rouges (« 24 FE/t attendus, vu traffic=33 ») plus la messagerie |
| Mutation vue rouge : pose envoyée caméra coupée | `laPoseNePartQuALAutreBoutCameraAllumee` rouge (« le joueur montré ne reçoit rien de lui-même ») |
| Mutation vue rouge (JUnit) : caméra permise en sonnerie | `CallBookTest.laCameraSeRefuseEnSonnerieEtHorsAppel` rouge |
| Restauration | fichiers sauvegardés restaurés, `grep MUTATION src` vide |

Ce que prouvent les GameTests : 9 FE/t en appel, 24 dès une caméra (une seule poignée `FACETIME`, aucune `CALL`, relevée dans le registre
des antennes), 9 quand les deux sont coupées, revenu à la veille à la fin par raccroché, départ, mort, dimension, zéro barre et arrêt du
serveur ; batterie mesurée sur 100 tics : 200 FE en appel, 400 en FaceTime, écran fermé et écran ouvert ; profil une fois puis poses,
seulement à l'autre bout, rien caméra éteinte ni au joueur montré ni à un tiers ; « parle » vrai après un micro simulé, faux vingt tics
après, jamais micro coupé ; composer en FaceTime ; gestes par paquet (écran verrouillé, mauvais numéro d'appel, frein) ; urgence sans
caméra.

Écarts et limites : la batterie change de taux au bloc de vingt tics suivant (au plus une seconde de retard, mesures prises après) ;
`PhoneFaceTimePacket.handle` côté client est vide (la vue est la tâche 9) ; aucune interface de caméra avant la tâche 9 (pas de bouton) ;
un appel de FaceTime que le relevé coupe à l'instant du décroché rend `answer` faux.

**Non prouvé** : voix réelle en FaceTime avec Simple Voice Chat (micro simulé par `VoiceService.microphone`) ; lacet de tête (les GameTests
règlent le tangage ; le lacet est prouvé en JUnit seulement) ; skin d'un vrai joueur (profil sans propriété dans les essais) ; deux vrais
clients ; serveur dédié et E2E (tâche 10) ; coût serveur des poses non mesuré.


## Tâche 9 : FaceTime côté client, page et repli, scénario de performance (02/12/2026)

Code : `phone/client/facetime/` (`FaceTimeView` : profil puis pose lissée sur 100 ms, la pose qui n'arrive pas est gardée ; `FaceTimeSkins` : joueur suivi, puis profil reçu, puis skin par défaut ; `FaceTimeRenderer` : personnage factice `RemotePlayer` jamais ajouté au monde, modèle large ou fin du jeu, ciseaux, anneau « parle », vignette de soi ; `FaceTimeLayout` ; `FaceTimeClient`), `PhoneFaceTimePacket.handle` branché, `PhoneWebScreen.render` (dessin dans la boîte `facetime-view` de la mise en page, après la page), page (cadre réservé `#facetime-view` sans aucun élément dedans et `pointer-events: none`, bouton « Caméra », icône caméra de chaque contact), pont (`callCamera`, `callFaceTime`, numéro d'appel pris au dernier état), repli (`PhoneFallbackLayout.callScreen` : bouton Caméra et cadre ; `dial` : « FaceTime » à côté d'« Appeler », « Retour » dessous), langues `fr_fr` et `en_us` (`camera`, `facetime`, `camera_off`) ; les textes de la page viennent du jeu (`texts` de l'état d'appel), aucun n'est écrit en dur.

| Preuve | Résultat |
|--------|----------|
| JUnit : `./gradlew test` | 1763 tests, 0 échec (23 de plus : `FaceTimeViewTest` 8, `FaceTimeSkinsTest`, `FaceTimePageTest` 14 dont pont, état vers la page, cadre sans bouton, boîtes de la mise en page, langues ; mises en page du repli à 8 tailles) |
| Mutation vue rouge | `FaceTimeView.accept` sans le contrôle de l'appel suivi : `FaceTimeViewTest` rouge (1 test sur 8) ; fichier restauré, `grep MUTATION` vide |
| Essai réel, page (MCEF) : `runClient -PwithMcef -PtelephoneShots=frames-facetime-page -PtelephoneShotsMode=facetime -PtelephoneShotsLangue=fr_fr --args=--username=Robin` | « bilan : TOUT PASSE, 12 image(s), 50 pas réussis » ; pont : `{ready=2, layout=13, setup=1, msgList=2, unlock=1, phoneApp=1, callFaceTime=1, callCamera=2, callHangup=1}`, 0 étranger ; images regardées : contacts avec l'icône caméra, « La caméra de Maelle est coupée » et vignette de soi, personnage de Maelle dans le cadre, tête tournée de -40 à +40 degrés (relevé), anneau vert « parle » puis éteint, Caméra coupée puis rallumée (relue au serveur), cadre disparu après l'appel |
| Essai réel, repli avec le pack : `runClient -PwithPack -PtelephoneShots=frames-facetime-repli -PtelephoneShotsMode=facetime-repli` | « bilan : TOUT PASSE, 12 image(s), 45 pas réussis » ; numéro tapé au clavier, « FaceTime », mêmes étapes, mêmes images (boutons Caméra, Silence, Haut-parleur, Raccrocher sous le cadre) |
| Performance (page) : `runClient -PwithMcef -PwithPack -PwithQuickSkin -PtelephoneShotsMode=facetime-perf`, 1280 x 720, échelle 2, synchro verticale et plafond coupés en mémoire, 3 passes ; appel sans caméra (avant, 10 s), les deux caméras allumées, tête qui tourne, voix (pendant, 60 s), sans caméra (après, 10 s) | durée moyenne d'une image du jeu (ms), passes 1 / 2 / 3 : avant 1,00 / 1,00 / 0,99 ; **pendant 1,22 / 1,21 / 1,42** ; après 1,13 / 0,99 / **2,16** (passe 3 : 4 639 images seulement dans la fenêtre de 10 s, valeur aberrante, cause non établie, la passe 3 « pendant » étant elle aussi plus haute). Coût du modèle : environ +0,2 ms par image (+20 %) dans les deux premières passes, +0,4 ms dans la troisième. 95e centile : avant 1,41 / 1,40 / 1,39 ; pendant 1,80 / 1,74 / 2,52. Tas après GC : 1159,2 puis 1158,5 (fin de passe 1), 1158,2, 1156,6 Mo : **aucune croissance** sur trois passes. Navigateur : 2,1 à 2,3 images peintes par s (page statique, aucune animation CSS) |
| Performance (repli, avec le pack et Quick-Skin) | image moyenne : avant 1,36 / 1,45 / 1,30 ; **pendant 1,57 / 1,55 / 1,53** ; après 1,33 / 1,33 / 1,33 ms ; tas après GC 1150,8, 1148,8, 1150,8, 1149,2, 1149,2, 1151,4 Mo (aucune croissance) |

Limites de la mesure : le relevé de chaque fenêtre garde les **8 191 dernières images** du tampon de l'automate, soit environ les 8 à 10 dernières secondes de chaque fenêtre, pas la minute entière (le temps moyen « pendant » est donc celui de la fin de la minute). Le témoin est l'appel sans caméra de la même passe (pas le téléphone fermé). Deux clients n'ont jamais joué ensemble : le correspondant est un joueur simulé du serveur intégré, sa voix est une trame de micro simulée, sa skin est celle par défaut (aucune propriété de profil). Le profil signé de Mojang n'a pas été essayé (pas de session Mojang en développement) : le décodage de la skin et sa signature sont à voir en vrai. Embeddium, Oculus et shaders ne se lancent pas en développement (voir tâche 0) : le dessin du modèle avec eux n'est pas vu. Quick-Skin 4.1.0 était chargé pour la performance et le repli, sans effet visible ni message d'échec relevé. Le cache de skins du jeu (dossier `assets/skins`) écrit sur le disque, comme pour tout joueur : le mod, lui, n'écrit aucune image.

Écarts au plan, voulus : le mode `facetime-perf` est un mode à part des modes `facetime` et `facetime-repli` (cela garde les images regardables courtes) ; le repli montre « FaceTime » dans le clavier d'appel (pas de liste de contacts au repli) ; `PhoneFallbackLayout.Dial` passe à quatre rangées (« Appeler » et « FaceTime » côte à côte, « Retour » dessous) ; le cadre du repli n'est pas dessiné quand il y a moins de 30 pixels d'interface de haut (le bouton Caméra reste). Aucun GameTest ajouté (le plan n'en demande pas, aucun code serveur touché) : les GameTests ne sont pas rejoués pour cette tâche.


## Tâche 10 : bout en bout sur serveur dédié avec le pack (02/12/2026)

**Étape neuve** `E2eTelephone.photosEtFaceTime()` (après celle des messages), `photosRelance()` (à la relance, avant le pas du maire) et commandes de console `e2etel photo ...` / `e2etel facetime ...` de `E2eTelephoneServeur` (développement seulement). Joueurs simulés, vrais paquets (`PhoneMediaUploadPacket`, `PhoneMessageActionPacket`, `PhoneFaceTimePacket`) ; nouveau joueur Photographe (carte de Mairie) pour ne pas toucher au fil Usager/Fondatrice relu par la relance des messages. Les relevés `t4*` sont écrits dans `run-e2e/e2e-telephone.txt`. Lancement : `runServer -PwithPack` (avec `-Pe2eHorloge=<minutes>` à la relance) puis `runE2eClient` / `runE2eRelance -PwithPack`, client `Dev` sur le second écran (`E2E_TELEPHONE_SEUL=1` pour l'étape seule).

| Geste (relevé au serveur) | Résultat |
|---|---|
| Envoi d'une vraie image JPEG de 64 002 octets | 3 morceaux, `STORED`, empreinte relue identique |
| Paquets hors bornes (hors ordre, court, menteur, gros, incomplet, pas JPEG, ouvert, double) | tous `INVALID`, rien d'écrit, quota et fichiers inchangés ; bons morceaux silencieux |
| Rafale de 6 | 5 `STORED` puis `TOO_FAST` |
| Quota (6 photos) | `PLAYER_FULL`, rien écrit |
| Partage dans Messages (Mairie vers Lagon) | `DELIVERED`, 400 FE sur chaque antenne, le destinataire voit la photo, un tiers non ; image relue par morceaux identique (3 morceaux), photo inconnue : même réponse vide |
| Enregistrer dans sa galerie | galerie 0 vers 1, index, fichiers et quotas inchangés |
| Retrait par l'équipe (`phone photos retirer`) | entrée là, plus vivante, fichier effacé, marqué « retirée » dans les deux fils, avis à l'auteur |
| Galerie de Dev par le **vrai client** (geste `LIST`, `PhotoClient`) | galerie reçue dans l'ordre du serveur, 2 images reçues en entier, empreintes et tailles identiques |
| FaceTime | sonnerie : 9 FE/t par antenne ; décroché, caméra de l'appelant : 24 FE/t, une seule poignée `FACETIME` ; profil puis pose (tangage 20) seulement à l'autre bout ; « parle » vrai après le micro simulé ; batterie des deux bouts : 480 FE en 121 tics en FaceTime (attendu 484, bloc de 20 tics près), 240 FE en 121 tics sans caméra (attendu 242) ; deux caméras : 24 FE/t ; caméras coupées : 9 FE/t, plus aucune pose ; raccroché : trafic revenu à la veille, plus de pose |
| Relance (`-Pe2eHorloge`) | 4 fichiers gardés relus **identiques** (octets) ; photo retirée toujours retirée, orpheline du premier passage balayée au démarrage ; galeries (4 et 1) et fils relus identiques ; minuit joué (orpheline rangée, jour de balayage reculé, le crochet du tic la supprime, quota revenu de 5 à 4) ; aucun appel ni poignée FaceTime ne survit (0 FE/t sur les deux antennes) ; galerie de Dev relue par le vrai client |

### Passages (02/12, serveur dédié et client réels, second écran, souris libre, verrou Minecraft tenu)

| Passage | Heure | Résultat |
|---|---|---|
| Étape seule, monde neuf (relevé réel, `-PwithPack`) | 18:09 à 18:14 | 93 PASS, **1 échec**, défaut de l'étape (pas du mod) : le compteur de poses de Fondatrice, vidé à la lecture, contenait une pose envoyée avant la coupure des caméras (tangage -15, ancien) ; l'étape vide maintenant les compteurs à la coupure |
| Même, monde neuf | 18:15 à 18:20 | **TOUT PASSE, 105 PASS** |
| Relance (`-Pe2eHorloge=1440`) | 18:20 à 18:23 | 11 PASS, **1 échec**, défaut de l'étape : `e2etel photo orpheline` cherchait la session ouverte du joueur, absente à la relance ; il prend le téléphone en main |
| Même, monde neuf puis relance (`1440`) | 18:24 à 18:30 | premier 105 PASS ; relance 16 PASS, **1 échec** de l'étape : le pas de galerie de Dev lisait `VU.get("t4DevPhone")`, vide à la relance (la valeur est dans le fichier) ; corrigé |
| Étape seule, monde neuf, puis relance (`1440`) | 18:37 à 18:45 | **TOUT PASSE : 105 PASS, relance 26 PASS** |
| Passage complet, monde neuf (premier jeu) | 18:45 à 19:08 | **TOUT PASSE, 524 PASS** |
| Relance complète avec `-Pe2eHorloge=5756` (valeur recopiée d'un ancien passage, erreur de lancement) | 19:08 à 19:12 | 76 PASS, **1 échec** immédiat du contrôle d'horloge du trésor : la valeur attendue (4617 min) est écrite par le premier passage dans `run-e2e/e2e-tresor.txt` (`relance=`) ; relance non comptée, monde jeté |
| Passage complet, monde neuf (relance avec la valeur lue dans `run-e2e/e2e-tresor.txt`) | 19:17 à 19:41 | **TOUT PASSE, 524 PASS** |
| Relance complète (`-Pe2eHorloge=4584`) | 19:41 à 19:46 | **TOUT PASSE, 151 PASS** |

Aucun défaut du mod n'a été révélé par l'étape : les trois échecs étaient des défauts de l'étape, corrigés sans affaiblir un contrôle (le premier ajoute une lecture qui vide, les deux autres lisent la bonne source). Les journaux : scratchpad de la session (`e2e-client-latest-*`, `e2e-serveur-latest-*`).

**Non prouvé** : le client réel du banc charge la galerie par le **repli** (`PhoneFallbackScreen`, geste `LIST`, `PhotoClient`), pas par la page MCEF (les passages n'ont pas `-PwithMcef` ; la page est vue par les essais réels des tâches 6, 7 et 9) ; aucune voix réelle en FaceTime (micro simulé) ; deux vrais clients n'ont jamais joué ensemble ; la skin d'un vrai joueur ; une relance avec le serveur dédié coupé brutalement (arrêt propre seulement) ; le retrait de la photo est joué par la console (`phone photos retirer`), pas par la visionneuse de l'équipe ; le son et la barre d'action du partage.

## Tâche 11 : vérification complète, wiki, liste d'essais (02/12/2026)

Pas d'export de jar (questions 1, 5, 12, 18 et 19 sans réponse de Killian ; voir `docs/a-tester-par-killian.md`, section Export).

| Preuve | Résultat |
|--------|----------|
| JUnit complet : `./gradlew --offline test --rerun` (le premier `test` était « UP-TO-DATE » : aucun source changé depuis la tâche 9, donc relancé de force) | 1763 tests, 0 échec, 0 ignoré (somme des `build/test-results`, 162 fichiers de résultats réécrits) |
| GameTests sans le pack : `./gradlew runGameTestServer` (lanceur commun, verrou tenu puis vidé) | « All 1362 required tests passed » |
| GameTests avec le pack : `./gradlew runGameTestServer -PwithPack` | « All 1362 required tests passed » |
| Captures du wiki : `runClient -PwithMcef -PtelephoneShots=frames-wiki-<mode> -PtelephoneShotsMode=<photos\|messages-photo\|facetime> -PtelephoneShotsLangue=fr_fr --args=--username=Robin` | trois « fin normale, 0 échec » : 12, 8 et 11 images (dossiers `run/frames-wiki-photos`, `-messages-photo`, `-facetime`) ; joueur Robin |
| `python wiki/tools/check_wiki.py` et `--versions` | 11 chapitres, 406 images, 0 erreur, 0 avertissement |
| `python wiki/tools/shoot_wiki.py` | **non exploitable ici** : Edge sans fenêtre rend une page vide (même `--dump-dom data:...`), les 143 pages « page pilote sans rapport », y compris celles qui n'ont pas changé. Remplacé par un regard dans le navigateur intégré (serveur local du dossier `wiki/`), à 1280 et 375 px, des trois articles neufs ; `--essai-interactif` non joué |

### Wiki (relu dans le code)
Trois articles du chapitre Téléphone : « Prendre une photo », « Photos et partage », « FaceTime » ; entrées `planned` 94 et 97 retirées (leurs fiches sont reprises par `covers`) ; « protocole 14 » devenu 15 ; consommations d'antenne (24 FE/t **au lieu de** 9, ancien « +24 » faux), batterie (viseur 2 FE/t, FaceTime 4 FE/t), message avec photo 400 FE, accueil du téléphone, « Message (à venir) » périmé. Valeurs relues : `PhoneConfig` (60, 3 000, 6/min, 200, 300 s, 65 536 o, 400, 24, 4, pose toutes les 2 tics), `PhotoCommands` (journal 10 par défaut et 100 au plus, `de` 50, niveau 2, pas de faux joueur), `PhotoRules.SWEEP_GRACE_MILLIS` (5 min), `CameraClient` (statuts, gestes), `PhoneService` (viseur : déverrouillé et batterie non vide), `CallBook.setCamera` (seulement décroché), `CallService.setCamera` (pas d'urgence), `CallUpdates.drainPerTick`, `AntennaBlockEntity.energyPerTick`, `phone.js` (icône depuis l'accueil, « Galerie pleine »).

### Écarts relevés entre la liste d'essais et le code
- Le viseur dessine un **petit réticule** (`CameraOverlay`) : « sans viseur du jeu » veut dire sans le réticule du jeu. Liste corrigée.
- Le bouton « Caméra » **est visible** pendant la sonnerie (image du wiki) mais ne fait rien tant que l'appel n'est pas décroché (`CallBook.setCamera`) ; la liste disait « pas de bouton ».
- Les images de messages du wiki sont des **dégradés d'essai** (correspondant simulé), dit en légende ; le personnage de FaceTime est la skin par défaut du correspondant simulé. Aucune image du viseur de l'équipe (`voir`) : outil d'équipe.

### Non prouvé (dit au wiki et à Killian)
Capture avec Embeddium, Oculus et shaders ; deux vrais joueurs, la vraie voix, la skin signée d'un vrai joueur ; repli aux plus petites fenêtres ; `shoot_wiki` (Edge) ; `--essai-interactif` ; relecture indépendante du wiki par un autre agent (obligatoire avant de pousser : **le commit du wiki n'est pas poussé**).

## Tâche 12 : photos à la taille de l'écran du joueur (02/12/2026)

**Décision de Killian (02/12/2026)** : une photo a la résolution de la fenêtre de jeu du joueur, plus 640 x 360 ni 64 Kio. Tout le
reste du lot est inchangé : protocole **15**, quotas en nombre (60 photos par joueur, 3 000 par serveur, 6 par minute), FaceTime.

### Ce qui a changé (relu dans le code)

| Sujet | Avant | Maintenant |
|---|---|---|
| Capture (`PhotoCapture`, `PhotoFrame`) | image rognée en 16:9 au centre, réduite à 640 x 360 | **toute la fenêtre** (framebuffer réel), **sans rognage** ; si elle dépasse `photoMaxWidth` x `photoMaxHeight`, réduction proportionnelle par moyenne de zone (`PhotoFrame.fit` puis `reduce`) |
| Viseur (`CameraOverlay`) | cadre 16:9 et fond assombri autour | plein écran, aucun assombrissement : on voit ce qui sera pris |
| JPEG (`JpegEncoder`) | qualité 0,9 puis plus bas jusqu'à 64 Kio | qualité 0,9 puis 0,8 ... plancher 0,4 (pas 0,1) jusqu'à `photoMaxBytes` ; au plancher encore trop lourd : pas d'envoi |
| Plafonds (`PhoneConfig`) | octets : 65 536 ; 640 x 360 en dur (`PhotoRules.MAX_WIDTH/HEIGHT`) | **`photoMaxBytes` 1 048 576** (4 096 à 8 388 608), **`photoMaxWidth` 3 840** et **`photoMaxHeight` 2 160** (64 à 8 192) ; `PhotoRules.check(jpeg, maxBytes, maxWidth, maxHeight)` |
| Serveur (`PhotoStore.Limits`) | 4 valeurs | 6 valeurs ; largeur et hauteur lues **dans l'en-tête JPEG** (`PhotoRules.frameSize`, aucun décodage), octets mesurés ; refus `INVALID` au-delà |
| Paquets (`PhoneMediaUploadPacket`) | total de morceaux et octets bornés pour 64 Kio | `MAX_TOTAL` 300 morceaux, `MAX_BYTES` 8 388 608 : couvrent le plus haut `photoMaxBytes` réglable |
| Service des morceaux (`PhotoActions`) | 1 morceau par joueur et par tic | `CHUNKS_PER_TICK` = **4** (120 Ko par tic, 2,4 Mo/s au plus par joueur) : une photo de 1 Mio part en une dizaine de tics au lieu d'une trentaine |
| Cache client (`PhotoCache`) | 16 Mio | 64 Mio (en octets) |
| Texture du repli (`PhotoTexture`) | refusait plus de 1 024 pixels | réduite à 2 048 pixels (ou au maximum GL si plus petit), jamais refusée ; **trouvé par la tâche** : sans cela une photo d'écran n'aurait pas été affichable |
| Page (`PageImage`, `PhoneWebScreen`, `phone.js`) | image envoyée telle quelle (64 Kio) | copie ramenée à 1 280 pixels au plus (mêmes proportions) et 1 Mio : **évite à Chromium de décoder un bitmap 4K** (`PH_SRC_MAX` 1 400 000 côté page) ; l'original reste sur le serveur et dans le cache |

Le client lit **ses propres** `photoMaxBytes`, `photoMaxWidth` et `photoMaxHeight` (mêmes valeurs par défaut que le serveur) : un serveur
réglé plus bas que le client refuserait (`INVALID`) les photos trop grandes. À régler ensemble ; pas de négociation du plafond (non fait).

### Mesures réelles : tailles JPEG d'une capture pleine fenêtre

Sonde `SondeT4` (développement, `-PsondeT4=capture -PsondeT4Fenetre=<LxH>`), pack complet sauf Embeddium, Oculus, Quick-Skin et
Reggadium, 4 scènes du monde de développement (paysage, paysage-ouest, mur dense de 16 blocs variés, selfie). Tailles en octets à la
qualité 0,9, mesurées. La fenêtre demandée « 2560 x 1440 » a donné **2560 x 1421** (décorations de la fenêtre, lu au journal).

| Fenêtre | paysage | paysage-ouest | mur dense | selfie | Plus lourde |
|---|---|---|---|---|---|
| 1280 x 720 | 223 568 | 235 465 | 179 201 | 273 262 | 273 262 (267 Kio) |
| 1920 x 1080 | 432 506 | 456 000 | 325 015 | 509 344 | 509 344 (497 Kio) |
| 2560 x 1421 | 662 813 | 711 400 | 473 480 | 780 835 | 780 835 (763 Kio) |

Qualités plus basses (mesurées aussi) : la plus lourde, le selfie à 2560 x 1421, fait 519 700 octets à 0,8, 409 057 à 0,7 et 255 111 à 0,4.
Pour mémoire, les mêmes scènes en 640 x 360 (tâche 0, F5) : 53 955 à 77 259 octets à 0,9.

**Plafond d'octets retenu : 1 Mio (1 048 576).** Justification : la plus lourde des 12 mesures (2560 x 1421, selfie, qualité 0,9) fait
780 835 octets, soit 74 % du plafond ; toute fenêtre jusqu'à 2560 x 1440 tient donc sans baisser la qualité, et la boucle de qualité
n'a à travailler qu'au-delà. **4K (3840 x 2160) : non mesuré.** Estimation par le nombre de pixels (2,25 fois la fenêtre de 2560 x 1421
pour 3840 x 2160, soit environ 1,5 à 1,8 Mio à 0,9) : la boucle descendrait à 0,7 ou 0,6 (estimé, d'après le rapport 0,8 / 0,9 de 0,67
mesuré à 2560) pour tenir sous 1 Mio. Une fenêtre au-delà de 3840 x 2160 est réduite à ce plafond avant l'encodage.

### Cas d'écran retenus pour les essais de bornes et d'affichage

Quatre tailles de photo, déposées par le code du serveur (`PhotoStockageGameTests.imageDeTaille` : dégradé, cadre blanc de 8 pixels,
deux diagonales, disque au centre : on voit tout de suite un rognage ou une déformation) : 640 x 360, 1280 x 720, 1920 x 1080 et
2560 x 1080 (ultra-large).

### Pire cas sur le disque (calculé, pas mesuré)

| Quota | Calcul | Résultat |
|---|---|---|
| Un joueur | 60 photos x 1 Mio | **60 Mio** |
| Le serveur | 3 000 photos x 1 Mio | **3 000 Mio, soit environ 2,9 Gio** |
| Usage réaliste (1080p, mesuré 0,3 à 0,5 Mio) | 3 000 x 0,3 à 0,5 Mio | environ 0,9 à 1,5 Gio (estimation) |

**À signaler** : la question 19 de `docs/a-tester-par-killian.md` disait « environ 190 Mio au pire (3 000 x 64 Kio) » : **faux depuis
cette tâche**, remplacée par les chiffres ci-dessus (les quotas en nombre n'ont pas été touchés). Le plafond d'octets est le seul
levier si le disque du mini PC est trop juste : `photoMaxBytes` à 524 288 divise le pire cas par deux (la boucle de qualité
baisserait alors à 0,7 en 1080p : 0,16 à 0,25 Mio mesuré).

### Bornes du serveur, du fil et des délais (relues)

- **Octets** : `PhotoRules.check` refuse un envoi de plus de `photoMaxBytes`, et `PhotoUploads` réserve au plus les octets annoncés
  (borne `MAX_BYTES` 8 Mio du paquet de début) : un joueur qui ment sur la taille ne réserve pas plus que le plafond.
- **Dimensions** : lues dans l'en-tête (marqueur SOF) sans décoder ; hors plafonds ou nulles : `BAD_SIZE` (`INVALID`).
- **Morceaux** : `CHUNK_BYTES` reste **30 000** (la charge d'un paquet est bornée à 32 767 octets, F1) ; 1 Mio = 35 morceaux, le plus
  haut plafond réglable (8 Mio) = 281, sous `MAX_TOTAL` 300.
- **Débit** : montée côté client 2 paquets par tic (inchangé) ; descente 4 morceaux par tic et par joueur ; délais inchangés (envoi
  oublié après 600 tics, lecture côté client 10 s, 3 lectures en vol) : une photo de 1 Mio monte en environ 18 tics (35 / 2) et
  descend en 9 tics (35 / 4), bien sous les délais (calcul, pas mesuré en réseau réel).
- Quotas en nombre inchangés (60, 3 000, 6 par minute).

### Preuves

| Preuve | Résultat |
|---|---|
| JUnit complet (`./gradlew --offline test --rerun`) | **1783 tests, 0 échec, 0 ignoré** (somme des `build/test-results`) ; les essais qui figeaient 640 x 360 / 64 Kio sont réécrits (`PhotoRulesTest`, `PhotoStoreEngineTest`, `PhotoCacheTest`, `CameraCaptureTest`, `TestJpegs`) ; nouveau `PageImageTest` |
| Mutations (essais de photos et de capture, 168 tests) | M1 : largeur ignorée dans `PhotoRules.check` : **5 échecs** ; M2 : octets ignorés : **5 échecs** ; M3 : pas de réduction dans `PhotoFrame.fit` : **6 échecs** ; chacune restaurée ensuite. Les essais de bornes ont été écrits avec le changement : le rouge est celui des mutations, pas d'un « avant » |
| GameTests sans le pack (`runGameTestServer`, lanceur commun) | « All 1362 required tests passed ». Un premier passage a rougi `GalerieGameTests` (« un morceau par tic au plus : 3 »), vestige de l'ancien débit ; l'essai est réécrit sur 9 morceaux : au moins 2 et au plus 4 par tic (il prouve vraiment la borne), `CHUNKS_PER_TICK` rendue publique pour lui |
| GameTests avec le pack (`-PwithPack`) | « All 1362 required tests passed » |
| Essai réel, repli (`runClient -PwithPack -PtelephoneShots=frames-photos-repli -PtelephoneShotsMode=photos`, second écran, souris libre, garde `dev/SourisLibre`) | « TOUT PASSE, 20 image(s), 60 pas réussis » ; photos prises par le vrai chemin à la taille de la fenêtre (taille attendue = `PhotoFrame.fit(fenêtre, plafonds)`) ; bloc « tailles » : 640 x 360, 1280 x 720, 1920 x 1080 et 2560 x 1080 dans le viseur de l'équipe et dans la galerie de repli ; images regardées (`ph12-equipe-*`, `ph13-tailles-galerie`, `ph14-repli-*`) : image entière, disque rond (pas d'étirement), cadre blanc et diagonales d'angle à angle (pas de rognage), l'ultra-large en bande large |
| Essai réel, page (`runClient -PwithMcef -PtelephoneShots=frames-photos-page -PtelephoneShotsMode=photos -PtelephoneShotsLangue=fr_fr`) | « TOUT PASSE, 21 image(s), 78 pas réussis » ; galerie et visionneuse de la page relues dans le DOM : tailles reçues par la page 1280 x 540, 1280 x 720, 1280 x 720 et 640 x 360 (copies réduites à 1 280 pixels, mêmes proportions ; l'original reste sur le serveur), image dans le cadre de la visionneuse ; images regardées (`ph13-tailles-galerie`, `ph14-visionneuse-*`) |
| Bout en bout, étape seule (`E2E_TELEPHONE_SEUL=1`, `runServer -PwithPack` + `runE2eClient -PwithPack`, monde neuf) | Premier essai (22:09 à 22:13) : 104 PASS, **1 échec, défaut de l'étape de relevé, pas du mod** : « Dev porte 0 (avant 500) » ; le relevé de départ lisait le sac du client 0,3 s après un `/eco take 500` et voyait encore 500 cuivres (le journal du client montre `/eco take 500` PASS puis « porte 500 »). Étape corrigée : valeur de départ relue après 1 s d'attente. Second essai (22:26 à 22:31) : **TOUT PASSE, 105 PASS** ; la photo d'essai fait maintenant **900 000 octets en 30 morceaux** (au lieu de 64 002 en 3), relue sur le fil des entrées-sorties **identique** (empreinte), et redemandée par un autre opérateur : 30 morceaux, identiques |
| Même, relance (`-Pe2eHorloge=1440`) | (22:31 à 22:33) **TOUT PASSE, 26 PASS** (photos, galerie, fils relus identiques) |
| Bout en bout, passage complet, monde neuf | Premier essai (22:34 à 22:41) : 138 PASS puis **1 échec hors téléphone** : « Le joueur casse la cache à la main (survie) : bloc `buried_cache` après 30 s » (lot butin, étape non touchée ; le même passage avait passé 524 PASS à la tâche 10) ; **non expliqué**, rejoué à l'identique sans autre changement. Second essai (22:44 à 23:06) : **TOUT PASSE, 524 PASS** |
| Même, relance (`-Pe2eHorloge=4379`, lu dans `run-e2e/e2e-tresor.txt`) | (23:06 à 23:11) **TOUT PASSE, 151 PASS** |

### Défauts trouvés en chemin (corrigés)

- `PhotoTexture` refusait toute image de plus de 1 024 pixels (le repli n'aurait montré aucune photo d'écran) : réduite à 2 048 ou au maximum GL.
- La page aurait donné à Chromium une image de 1920 x 1080 ou plus à décoder en base64 : copie de 1 280 pixels (`PageImage`).
- `lancer.ps1` bouclait quand la file d'attente n'avait qu'une ligne : `@(Read-Lignes ...)[0]`.
- Le relevé de départ de l'étape du bout en bout lisait le sac du client trop tôt (voir la ligne du bout en bout) ; corrigé. Deux premiers passages réels du bloc « tailles » rougissaient par défaut de l'essai (dépôt de 4 photos refusé par la limite de 6 par minute, puis attente de tailles d'origine alors que la page reçoit des copies de 1 280 pixels) : le dépôt réessaie une photo toutes les 1,5 s, l'attente suit la copie de la page. Aucun défaut du mod.

### Non prouvé

- **4K (3840 x 2160) non mesuré** : les chiffres 4K (1,5 à 1,8 Mio à 0,9, qualité 0,6 ou 0,7 pour tenir) sont des estimations ; aucune fenêtre 4K n'a été lancée.
- Embeddium, Oculus et shaders (comme avant) ; le temps d'encodage sur le mini PC ou un poste lent (mesuré sur le poste de développement : 77 à 123 ms pour le plein cadre 2560 x 1421 à la qualité 0,9) ; la bande passante réelle d'un joueur distant.
- Wiki : texte et chiffres relus dans le code, mais les captures du wiki (`photo-viseur`, etc.) datent d'avant la décision ; **commit du wiki non poussé** (relecture indépendante d'abord).
