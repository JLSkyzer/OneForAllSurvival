# Lot T4 : appareil photo, Photos et FaceTime, plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development to implement this plan
> task-by-task.

**But :** on se photographie et on se voit. Un joueur prend une photo (ou un selfie) de sa vue sans l'interface, elle
part au serveur sous un quota, se range dans le téléphone et se partage dans Messages ; l'équipe peut la retirer et
chaque envoi est noté avec son auteur. Pendant un appel, chacun peut allumer sa caméra : l'autre voit son personnage,
dessiné par son propre jeu (pas une vidéo), et les antennes du trajet consomment 24 FE/t au lieu de 9.

**Architecture :** côté serveur, les photos sont des fichiers JPEG rangés hors des `SavedData` (dossier du monde), avec
un index `SavedData` léger (auteur, téléphone, taille, état), un journal borné et un balayage qui supprime toute photo
plus citée ni par une galerie ni par un message. Côté client, un **viseur** (pas un écran : on vise à la souris) capture
l'image du monde au stade de rendu qui précède la main et l'interface, la réduit, la compresse et l'envoie par morceaux
bornés. La galerie et les messages ne reçoivent que des identifiants ; l'image se demande à part, sous contrôle de
droit, et ne vit qu'en mémoire du client. FaceTime est un **état d'un appel** de `CallService` : le trafic passe de
`TrafficKind.CALL` à `TrafficKind.FACETIME` (déjà prévu dans `phone/net`), la voix ne change pas, et le serveur envoie
à l'autre bout seulement la pose de tête, l'état « parle » et le profil de skin ; le jeu dessine le modèle du joueur
**par-dessus la page**, dans un cadre que la page lui réserve (sa mise en page `layout`), à la cadence du jeu et non à
celle du navigateur (30 images/s, décision « reste à 30 » du 01/12).

**Tech Stack :** Forge 47.4.28, Java 17, MCEF 2.1.6 (client), `voicechat-api` 2.6.20, `javax.imageio` (JPEG, JDK),
JUnit, GameTests, `TelephoneShots`, E2E sur serveur dédié (`runServer` + `runE2eClient -PwithPack`).

**Spec :** [le téléphone](../../specs/archive/2026-11-08-telephone-design.md), features **94** (FaceTime) et **97** (appareil photo
et Photos), §3 (le serveur fait foi, repli), §4 (« ses données (photos…) sont liées au téléphone »), §5 feature 89
(24 FE/t), §8 (« le quota de photos tient », scénario de performance en FaceTime). Partage dans **Écho** : lot T5 (Écho
n'existe pas encore) ; ce lot laisse un identifiant de photo réutilisable par Écho.

**Base :** lot T3 ([plan](2026-11-27-lot-t3-appels-messages.md), [vérification](../../../verifications/lot-t3.md)) ;
plafond de 30 images/s du navigateur ([essai du 30/11](../../../verifications/essai-30-11.md),
[étude](../../../verifications/etude-60-images.md)) : décision de Killian, on n'y touche pas.

## Global Constraints

- Textes joueurs en français avec accents (`fr_fr` et `en_us`) ; jamais « SolarTown ». Le serveur fait foi : rien de la
  page ni du client n'est cru sans vérification (taille, format, dimensions, droit de voir, session, verrou).
- **Aucune image dans un journal**, un message d'échec d'essai ou un `toString` (taille et identifiant seulement) ;
  `toString` des paquets masquant numéros, textes, octets et propriétés de skin (signature comprise), avec un test
  qui le garde (leçon du 2026-11-20).
- **Aucune image écrite sur le disque du client** : cache en mémoire, borné, vidé à la déconnexion.
- Toute donnée qu'un joueur fait naître est plafonnée et réglable (`PhoneConfig`), vérifiée **avant** tout travail
  (rien écrit, rien réservé au refus) ; ids par `UUID.randomUUID()` ; `Locale.ROOT`.
- Paquets bornés **à la construction** (jamais un envoi que la lecture refuse) ; canal réseau : protocole `"15"` dès le
  premier paquet nouveau (ids 36, 37, 38 de `BenchNetwork`), essai « client en 14 refusé ».
- Chaque `TrafficHandle` ouvert se ferme en un seul point ; un passage CALL ↔ FACETIME ferme l'ancienne poignée avant
  d'ouvrir la nouvelle ; GameTest « fin d'appel en FaceTime : consommation revenue à la veille ».
- Un rappel de CEF ne fait rien sur place (`Minecraft.tell`) ; scripts vers la page par `WebScript` seulement ; la CSP de
  la page ne change pas (`img-src mod: data:` permet déjà une image en `data:`) ; toute nouvelle appli entre dans
  `paintChrome` (leçon du 2026-12-01).
- Une règle de droit refuse un `FakePlayer` en première ligne ; « le téléphone du joueur » = le téléphone de la session,
  filtré sur son propriétaire (leçons du 2026-11-20 et du 2026-11-28).
- GameTests : 8 par lot au plus, `@AfterBatch` qui fait partir les joueurs et range fichiers et données ; un essai qui
  compte un total global (photos du serveur, quota) a un lot à lui ; date par `EconomyClock`.
- Fichiers de photos des GameTests et des JUnit dans un dossier propre à l'essai, effacé au début **et** à la fin.
- Passes de mutations dans un dossier de sauvegarde neuf, restauration limitée aux fichiers sauvegardés (leçon du
  2026-11-25).
- Verrou Minecraft du poste (`C:\Users\killi\.claude\lancement-minecraft.txt`, procédure du `CLAUDE.md` global, à
  donner à tout sous-agent qui lance) ; aucune compilation pendant un lancement ; client sur le second écran, sans
  prise de souris (`dev/SourisLibre`, coupe-circuit) ; `--args=--username=Robin` pour les captures du wiki.
- Commits par chemins (`git commit -F <fichier> -- <chemins>`), jamais `-A`, jamais les fichiers indexés « A » d'une
  autre session ni `ScenesTelephone.java` sans raison du lot ; on travaille sur `main`.

## Review Focus

1. Un client modifié envoie des morceaux hors bornes (index, total, taille, doublons, upload jamais fini, deux uploads
   en même temps, déconnexion au milieu) : rien n'est écrit, la mémoire du serveur reste bornée.
2. Un joueur demande une photo dont il ne connaît que l'identifiant (copié d'un autre) : refus identique à « inconnue »,
   aucune fuite d'existence.
3. Une photo retirée par l'équipe disparaît partout (galerie, fils, cache des clients connectés) et ne revient pas après
   relance ; le quota de l'auteur est libéré.
4. FaceTime : la pose et le skin ne partent qu'à l'autre bout d'un appel décroché, caméra allumée, jamais la position ni
   le monde autour ; une fin d'appel (toutes les causes du T3) ferme la poignée FACETIME.
5. Deux copies d'un même téléphone : la galerie suit `phone_id`, un seul viseur ouvert, une seule caméra par appel.

---

## Choix de l'auteur (à confirmer par Killian, `questions.md`)

Pris en autonomie, réponse recommandée appliquée ; chaque point est repris en une phrase dans
`.superpowers/sdd/2026-12-02-lot-t4-photos-facetime/questions.md`.

- **Viseur hors du téléphone** : l'appli Appareil photo ferme l'écran du téléphone et ouvre un viseur plein écran sans
  interface (cadre, déclencheur dessinés par le jeu) ; on vise à la souris, on peut marcher ; clic gauche = photo, clic
  droit = basculer photo/selfie, Échap = retour au téléphone. La session serveur du téléphone reste ouverte pendant le
  viseur (au plus 5 minutes, batterie consommée comme écran allumé). Raison : un écran Minecraft ouvert bloque la
  souris, on ne pourrait pas cadrer.
- **Photo** = vue à la première personne sans main ni interface ; **selfie** = caméra à la troisième personne de face, le
  joueur visible, le temps d'une image.
- **Prendre une photo ne demande pas de réseau** (elle se range dans le téléphone) ; la **partager** en demande (c'est un
  message). Batterie vide : pas d'appareil photo.
- **Révisé le 02/12/2026 (tâche 12, décision de Killian)** : les photos ont la taille de la fenêtre de jeu du joueur, sans recadrage, plafonds réglables 3 840 × 2 160 et 1 Mio ; les chiffres 640 × 360, 64 Kio et 190 Mio de cette section et des preuves F5 et F6 sont ceux d'avant cette décision (voir `docs/verifications/lot-t4.md`, tâche 12). Protocole inchangé (15), quotas en nombre inchangés.
- **Format** : 640 × 360 (recadrage 16:9 au centre), JPEG, **64 Kio au plus** (qualité baissée jusqu'à tenir) ; chiffres
  à confirmer par la tâche 0.
- **Quota** : 60 photos gardées par auteur, 3 000 sur le serveur (≈ 190 Mio au pire), 6 photos par minute et par joueur ;
  au-delà : « Mémoire pleine » ou « Attends un peu », rien n'est envoyé. Tous réglables.
- **Durée de vie** : une photo vit tant qu'une galerie ou un message la cite ; un balayage (démarrage puis chaque minuit
  de `EconomyClock`) supprime les orphelines et libère le quota de l'auteur. Un téléphone volé garde ses photos (cahier
  §4), et l'auteur garde leur compte dans son quota tant qu'elles y sont : l'équipe peut les retirer.
- **Galerie liée au téléphone** (`phone_id`), 200 photos au plus ; « Enregistrer » une photo reçue en message l'ajoute
  sans nouveau fichier ni nouveau compte au quota de qui l'enregistre.
- **Modération** : `/phone photos journal [n]`, `/phone photos de <joueur>`, `/phone photos voir <id>` (ouvre la photo
  chez le membre de l'équipe qui tape la commande), `/phone photos retirer <id>` ; niveau 2 (équipe). Une photo retirée
  devient « Photo retirée par l'équipe » partout ; l'auteur reçoit un message système sans le nom du membre de l'équipe.
- **Journal** : 2 000 entrées (envoi, retrait par l'équipe, suppression par balayage) avec auteur (UUID et nom), téléphone,
  taille, instant ; plus une ligne au journal du serveur par envoi (identifiant, auteur, taille), jamais l'image.
- **Partage** dans Messages : un message porte une photo **et/ou** un texte ; un message photo coûte 400 FE à chaque
  antenne du trajet (`antennaPhotoMessageFe`, 4 fois un message). Écho : lot T5.
- **FaceTime = caméra par côté** : pendant un appel décroché, chacun allume ou coupe **sa** caméra ; on ne voit l'autre
  que s'il a allumé la sienne. Composer « en FaceTime » depuis un contact = appel avec la caméra de l'appelant allumée.
  Pas de FaceTime pour le 17 et le 15.
- **Trafic** : dès qu'une caméra est allumée, l'appel passe en `FACETIME` (24 FE/t par antenne du trajet) **à la place**
  de `CALL` (9 FE/t), et revient à `CALL` quand les deux sont coupées ; batterie à `facetimeDrainPerTick` (4 FE/t, le
  double de l'écran) pour les deux bouts tant que l'appel est en FaceTime.
- **Ce qu'on voit** : tête et buste du personnage de l'autre, face à l'écran, sur le fond uni de la page ; mouvements de
  tête (lacet relatif au corps, tangage), anneau « parle » quand sa voix passe ; petite vignette de soi en coin. Jamais
  le monde autour de l'autre, ni sa position.
- **Rendu par le jeu par-dessus la page** (cadre réservé par la page), pas d'image envoyée au navigateur : cadence du jeu,
  aucune lecture de pixels par image. Les boutons de la page restent hors du cadre.
- **Skin** : celle du joueur tel que le client le voit s'il est suivi (ce que font les mods de skin) ; sinon les
  propriétés de profil envoyées par le serveur ; sinon la skin par défaut.
- **Repli sans MCEF** : le viseur est le même (il n'utilise pas MCEF) ; galerie, visionneuse, partage et FaceTime ont
  leur écran Minecraft classique, avec les mêmes gestes.
- Protocole `15` : client et serveur se livrent ensemble, comme au T3.

## Faits à prouver avant de s'appuyer dessus (tâche 0)

Aucune tâche suivante n'est envoyée tant que son fait n'est pas établi et noté dans
`docs/verifications/lot-t4.md` (section « Preuves préalables ») ; un fait qui tombe arrête le lot et le plan est revu.

| # | Fait supposé | Tâches qui en dépendent | Si faux |
|---|---|---|---|
| F1 | Un paquet client → serveur de `SimpleChannel` porte au moins ~30 000 octets utiles en 1.20.1 (limite vanilla `ServerboundCustomPayloadPacket`, 32 767 selon la mémoire de l'auteur ; Forge 47.4.28 ne découpe pas lui-même) | 3, 4 | morceaux plus petits (taille lue) |
| F2 | `RenderLevelStageEvent.Stage.AFTER_LEVEL` (ou le dernier stade avant la main) existe en 47.4.28 et le tampon principal y contient le monde seul | 5 | capture à un autre point (fin d'image, interface cachée une image) |
| F3 | Passer `CameraType.THIRD_PERSON_FRONT` le temps d'une image donne un selfie net (caméra placée dès cette image) | 5 | selfie retiré du lot (question à Killian) |
| F4 | `ImageIO` écrit du JPEG sur le client et lit les dimensions sur le serveur dédié (sans affichage, `java.awt.headless`) | 1, 3, 5 | encodeur/lecteur d'en-tête écrit à la main (SOF0 seulement) |
| F5 | 640 × 360 tient sous 64 Kio à une qualité lisible sur des scènes réelles du pack | 1, 5 | taille ou plafond revus |
| F6 | Écrire, lire, supprimer un fichier de 64 Kio et balayer 3 000 entrées coûte moins de 1 ms par photo sur le fil du serveur (PC de développement ; le mini PC n'est pas mesuré) | 1, 4 | écritures sur un fil à part, publiées au tic suivant |
| F7 | Un `PlayerModel` dessiné par le jeu dans un rectangle par-dessus la page du téléphone ne coûte pas plus de 1 ms par image (protocole de l'essai du 30/11 : 3 passes, synchro et plafond coupés, témoin) | 9 | vignette fixe (tête seule, mise à jour lente) |
| F8 | Le client obtient la skin d'un joueur **non suivi** à partir des propriétés de profil (`SkinManager`), et Quick-Skin (pack) ne rend pas ce chemin faux | 9 | skin par défaut hors portée, à dire au wiki |

**Notes de la tâche 0 (02/12/2026, [résultats](../../../verifications/lot-t4.md)).** F1, F3, F4, F5, F7 établis ; F2 et F8
établis en partie ; F6 faux pour la lecture. Les tâches suivantes ne sont pas réécrites ; elles lisent ces points :

- **F1** (tâches 3, 4) : `PhotoRules.CHUNK_BYTES = 30 000` ; la limite client vers serveur est de 32 767 octets de
  charge, discriminateur compris.
- **F2** (tâche 5) : stade `AFTER_LEVEL`, mais vérifié sans Embeddium ni Oculus (présents dans le pack des joueurs, non
  lancés en développement) : la tâche 5 refait la capture avec ces mods si elle peut les lancer, sinon le dit.
- **F5** (tâches 1, 5) : l'encodeur part de la qualité 0,9 et descend jusqu'à tenir sous 64 Kio (à 0,9, 2 scènes sur 4
  dépassent) ; plancher 0,4. Mesuré sur le fil de rendu : lecture des pixels 4 à 7 ms, conversion RVB 8 à 27 ms,
  réduction 10 à 90 ms, encodage 5 à 47 ms : seule la lecture du tampon reste sur le fil de rendu, le reste va sur un
  fil à part.
- **F6 faux pour la lecture** (tâches 1, 4) : lire une photo de 64 Kio coûte 5 ms en moyenne (écrire 0,65 ms, supprimer
  0,11 ms). Écritures et lectures de photos (et le balayage, 34 ms pour 300 suppressions) vont sur un fil à part, leur
  résultat est publié au tic suivant ; jamais d'entrée-sortie de photo sur le fil du serveur.
- **F8** (tâche 9) : le client appelle `registerSkins(profil, rappel, true)` : le serveur envoie la propriété `textures`
  intacte, signature comprise ; sans elle, skin par défaut. Le chemin avec un vrai joueur reste à essayer (essai réel à
  deux joueurs, tâche 9 ou 11).

---

### Task 0: Preuves préalables (aucun code de production)

**Files :**
- Create : `src/devcontent/java/dev/oneforallsurvival/dev/SondeT4.java` (sondes de développement : capture, JPEG,
  modèle dans un rectangle), une passe JUnit jetable dans le dossier de session pour F4 à F6 (non commitée),
  `docs/verifications/lot-t4.md` (section « Preuves préalables »)
- Lire (javap sur les jars mappés du cache de Gradle) : `ServerboundCustomPayloadPacket`, `ClientboundCustomPayloadPacket`,
  `net.minecraftforge.network.simple.SimpleChannel` et ce qu'il ajoute (nom du canal, discriminant),
  `RenderLevelStageEvent.Stage`, `GameRenderer.renderLevel` (ordre monde, main, interface), `Screenshot.takeScreenshot`,
  `SkinManager` (enregistrement depuis un `GameProfile`)
- Relire en lecture seule la liste des mods du pack sur le mini PC (`ssh minipc`, dossier du pack) : mods de rendu ou de
  shaders, Quick-Skin, version

**Étapes :**
1. F1 : relever les limites exactes (javap) et l'en-tête ajouté par `SimpleChannel` ; fixer `PhotoRules.CHUNK_BYTES`
   (marge d'au moins 2 Kio sous la limite) ; un GameTest jetable envoie un morceau à la borne par
   `JoueurDeTest.envoyerVanille` (encodage réel) puis un octet au-delà.
2. F2, F3 : `SondeT4` (client, `-Doneforallsurvival.sondeT4=capture`) capture au stade retenu, téléphone fermé puis
   viseur ouvert, en photo puis en selfie, sans puis avec le pack ; temps de lecture des pixels relevé ; chaque image
   regardée (pas de main, pas de barre, pas de cadre du viseur, pas d'image d'avant pour le selfie).
3. F4, F5 : encoder les images de l'étape 2 en 640 × 360 aux qualités 0,9 à 0,5 ; tableau tailles/qualité ; lire les
   dimensions sur le serveur dédié lancé avec le pack (commande de console de développement).
4. F6 : écrire, relire, supprimer 3 000 fichiers de 64 Kio dans un monde d'essai ; balayer l'index ; temps moyen et pire.
5. F7, F8 : `SondeT4` (`modele`) dessine le modèle d'un joueur dans un rectangle par-dessus le téléphone ouvert ; mesure
   par le mode `fluidite` de `TelephoneShots` (3 passes, chiffres copiés tels quels) ; skin d'un profil non suivi, avec
   `-PwithQuickSkin` puis sans.
6. Écrire chaque résultat (commande, chiffre, image regardée) dans `lot-t4.md` ; corriger dans ce plan les constantes et
   choix touchés ; signaler tout fait tombé avant d'envoyer la tâche suivante.

**Preuve de sortie :** les huit faits notés « établi » ou « faux, voici la conséquence », avec leur source.

### Task 1: Stockage des photos côté serveur, quota et balayage

**Files :**
- Create : `phone/photo/PhotoRules.java` (pur), `phone/photo/PhotoIndex.java` (`SavedData`),
  `phone/photo/PhotoFiles.java` (fichiers), `phone/photo/PhotoStore.java` (service), `phone/photo/PhotoLog.java`
  (`SavedData`), `phone/photo/PhotoRef.java`
- Modify : `PhoneConfig` (`photoMaxBytes` 65 536, `photosPerPlayer` 60, `photosServerMax` 3 000, `photosPerMinute` 6,
  `galleryMax` 200), `OneForAllSurvival` (évènements)
- Test : `PhotoRulesTest`, `PhotoIndexTest`, `PhotoFilesTest` (dossier temporaire) ; GameTest `PhotoStockageGameTests`
  (lots `telephone_photos_stock`, `telephone_photos_quota`)

**Interfaces (consumes) :** `EconomyClock.now()`, `MinecraftServer.getWorldPath(LevelResource.ROOT)`.

**Interfaces (produces) :**
- `PhotoRules` : `CHUNK_BYTES` (fixé par F1), `MAX_WIDTH = 640`, `MAX_HEIGHT = 360` ; `static Check check(byte[] jpeg,
  int maxBytes)` avec `Check { OK, EMPTY, TOO_BIG, NOT_JPEG, BAD_SIZE, UNREADABLE }` (marqueurs de début et de fin,
  dimensions lues dans l'en-tête sans tout décoder, ni nulles ni au-delà des bornes).
- `PhotoIndex extends SavedData`, clé `oneforallsurvival_photos` : `record Entry(UUID id, UUID author, String authorName,
  UUID phoneId, long atMillis, int bytes, boolean selfie, @Nullable Removal removed)` ; `Room room(UUID author)` avec
  `Room { YES, PLAYER_FULL, SERVER_FULL }` ; `int countBy(UUID author)` (retirées non comptées) ; `Optional<Entry>
  get(UUID id)` ; `void add(Entry)` ; `void markRemoved(UUID id, Removal)` ; `List<Entry> by(UUID author)` ;
  `Set<UUID> live()`. Chargement tolérant, bornes relues.
- `PhotoFiles` : dossier `<monde>/oneforallsurvival/photos/`, nom = identifiant + `.jpg` (jamais un nom venu du client) ;
  `write(UUID, byte[])` (fichier temporaire puis renommage atomique), `Optional<byte[]> read(UUID)`, `delete(UUID)`,
  `Set<UUID> present()`.
- `PhotoStore` : `static Stored store(ServerPlayer author, UUID phoneId, byte[] jpeg, boolean selfie)` avec `record
  Stored(Outcome outcome, @Nullable UUID id)`, `Outcome { STORED, TOO_FAST, PLAYER_FULL, SERVER_FULL, INVALID, IO_ERROR }`
  (contrôle, quota et frein **avant** l'écriture) ; `static Optional<byte[]> bytes(MinecraftServer, UUID id)` (vide si
  retirée ou absente) ; `static int sweep(MinecraftServer, Set<UUID> referenced)` ; `static void addReferenceSource(
  Function<MinecraftServer, Set<UUID>>)` (galeries et messages s'y inscrivent aux tâches 4 et 7).
- `PhotoLog extends SavedData` : `record Line(long atMillis, Kind kind, UUID photo, UUID author, String authorName,
  UUID phoneId, int bytes)`, `Kind { UPLOAD, STAFF_REMOVED, SWEPT }`, 2 000 lignes, la plus ancienne tombe.

**Étapes :** JUnit des règles (bornes à la valeur et au-delà, faux JPEG, en-tête menteur, fichier tronqué), de l'index
(quota par auteur, retirées non comptées, NBT corrompu) et des fichiers (renommage atomique, nom jamais repris du
client, fichier orphelin trouvé). GameTests : stocker puis relire après écriture et lecture du monde ; quota du joueur
et du serveur (rien écrit au refus) ; frein ; balayage (une photo citée reste, une orpheline part et libère le quota,
un fichier sans entrée part). Ligne au journal du serveur relue (identifiant, auteur, taille ; aucun octet). Mutations
vues rouges : quota vérifié après l'écriture ; balayage qui ignore une source de références.

### Task 2: Retrait par l'équipe et journal

**Files :**
- Create : `phone/photo/PhotoCommands.java`, `phone/photo/PhotoRemovals.java` (écouteurs : galeries, fils, clients)
- Modify : `PhoneCommands` (branchement sous `/phone photos`), langues
- Test : GameTest `PhotoModerationGameTests` (lot `telephone_photos_moderation`)

**Interfaces (produces) :** `/phone photos journal [n]`, `/phone photos de <joueur>`, `/phone photos voir <id>` (envoie la
photo au membre de l'équipe par le chemin de lecture de la tâche 4, sans contrôle de galerie), `/phone photos retirer
<id>` ; niveau 2 ; `PhotoStore.remove(MinecraftServer, UUID id, ServerPlayer staff)` : fichier supprimé, entrée marquée
(`Removal(staffId, atMillis)`), ligne `STAFF_REMOVED`, `PhotoRemovals.fire(id)`, message système à l'auteur s'il est en
ligne (ou à sa connexion : avis gardé et lecteur branché à la connexion, leçon du 2026-11-24).

**Étapes :** GameTests : un joueur sans droit est refusé (et un `FakePlayer` au nom d'un membre de l'équipe) ; retrait
puis relecture après relance : fichier absent, entrée « retirée », quota libéré ; avis à l'auteur absent remis à sa
reconnexion (`messagesALaConnexion()`) ; journal lu par la ligne la plus récente (journal borné). Mutation vue rouge :
fichier gardé au retrait.

### Task 3: Envoi par paquets morcelés

**Files :**
- Create : `phone/photo/PhotoUploads.java` (assembleur pur, borné), `phone/photo/PhoneMediaUploadPacket.java` (id 36,
  client → serveur), `phone/photo/PhoneMediaStatePacket.java` (id 37, serveur → client), `phone/photo/PhotoActions.java`
- Modify : `BenchNetwork` (ids 36 et 37, protocole `"15"`), GameTest du refus de protocole (client en 14 refusé)
- Test : `PhotoUploadsTest`, `PhoneMediaPacketsTest` ; GameTest `PhotoEnvoiGameTests` (lot `telephone_photos_envoi`)

**Interfaces (produces) :**
- `PhoneMediaUploadPacket(int session, Part part, int upload, int index, int total, int bytes, boolean selfie,
  byte[] data)` avec `Part { BEGIN, CHUNK, END, CANCEL }` ; `data` borné à `CHUNK_BYTES` à la construction ; `toString`
  sans octets.
- `PhotoUploads` : `Optional<Pending> begin(UUID player, int upload, int bytes, int total, long tick)` (un seul envoi
  en cours par joueur, `bytes ≤ photoMaxBytes`, `total = ceil(bytes / CHUNK_BYTES)`) ; `Result chunk(UUID player, int
  upload, int index, byte[] data, long tick)` (index dans l'ordre, ni doublon ni trou, taille exacte du dernier) ;
  `Optional<byte[]> end(UUID player, int upload)` ; `void drop(UUID player)` ; `List<UUID> expired(long tick)` (30 s
  sans morceau) ; mémoire au plus `photoMaxBytes` par joueur en cours.
- `PhotoActions` : revérifie session (`PhoneService.held`), téléphone de la session en main, déverrouillé, batterie non
  vide ; à `END`, `PhotoStore.store` puis ajout à la galerie du téléphone (tâche 4 ; avant elle, l'identifiant seul est
  rendu) ; réponse `PhoneMediaStatePacket.outcome(upload, Outcome, id)`.
- Départ, changement de dimension, arrêt : envoi en cours jeté.

**Étapes :** JUnit de l'assembleur (ordre, doublon, trou, dépassement, total menteur, second envoi, expiration à la
borne) et des paquets (aller-retour, borne à la construction, `toString`). GameTests par l'encodage réel : envoi
complet en plusieurs morceaux stocké et relu identique ; morceau hors borne refusé sans rien écrire ; joueur parti au
milieu : mémoire rendue ; téléphone verrouillé ou d'un autre : refusé ; client en 14 refusé. Mutation vue rouge :
contrôle d'ordre des morceaux retiré.

### Task 4: Galerie et lecture des photos

**Files :**
- Create : `phone/photo/PhoneGallery.java` (`SavedData`, par `phone_id`), `phone/photo/PhotoAccess.java` (droit de voir),
  `phone/photo/client/PhotoCache.java` (client, mémoire, LRU)
- Modify : `PhoneMediaUploadPacket`/`PhoneMediaStatePacket` (gestes `LIST`, `FETCH`, `DELETE`, `SAVE` ; état `GALLERY`,
  `PART` d'image, `REMOVED`), `PhotoActions`, `PhotoStore` (source de références des galeries)
- Test : `PhoneGalleryTest`, `PhotoCacheTest` ; GameTest `GalerieGameTests` (lot `telephone_photos_galerie`)

**Interfaces (produces) :**
- `PhoneGallery` : `List<PhotoRef> photos(UUID phoneId)` (plus récente en tête) ; `AddResult add(UUID phoneId, UUID
  photo)` (`ADDED, ALREADY, FULL`) ; `boolean remove(UUID phoneId, UUID photo)` ; `Set<UUID> referenced()` ; `/phone
  reset` (effacement du téléphone) vide sa galerie.
- `PhotoAccess.maySee(ServerPlayer, PhoneSession, UUID photo)` : dans la galerie du téléphone de la session, **ou** dans
  un fil de la carte de la session (tâche 7) ; un refus répond comme une photo inconnue.
- Envoi d'une image au client en morceaux de `CHUNK_BYTES`, au plus une image servie à la fois par joueur, file bornée ;
  `PhotoCache` : 16 Mio au plus, oublié à la déconnexion et à `REMOVED`.

**Étapes :** JUnit (plafond de galerie, ordre, NBT corrompu ; cache : borne, éviction, oubli). GameTests : liste après
envoi ; lecture d'une photo de sa galerie ; lecture refusée d'une photo d'un autre (même réponse qu'inconnue) ;
suppression puis balayage : fichier parti, quota libéré ; deux copies du téléphone partagent la galerie ; retrait par
l'équipe pousse `REMOVED` aux clients connectés qui la tiennent. Mutation vue rouge : `maySee` toujours vrai.

### Task 5: Capture côté client et viseur

**Files :**
- Create : `phone/client/camera/CameraMode.java` (état du viseur), `phone/client/camera/CameraOverlay.java` (cadre,
  déclencheur, mode), `phone/client/camera/PhotoCapture.java` (lecture du tampon au stade établi par F2, recadrage,
  réduction), `phone/client/camera/JpegEncoder.java` (pur : qualité baissée jusqu'à tenir), `phone/client/camera/PhotoUploader.java`
- Modify : `PhoneWebScreen` et la décision de fermeture (passage au viseur sans fermer la session), `PhoneService` (état
  « viseur » de la session : 5 minutes au plus, fin si le téléphone quitte la main), `PhoneActionPacket` (geste
  `CAMERA_ENTER`/`CAMERA_EXIT`)
- Test : `JpegEncoderTest`, `CameraModeTest` (transitions pures), essai réel `TelephoneShots` mode `photo`

**Interfaces (produces) :** `CameraMode.enter(int session, boolean selfie)`, `exit()`, `active()` ; entrées interceptées
pendant le viseur seulement (attaque = déclencher, utiliser = basculer, Échap = retour) sans toucher aux liaisons
d'autres mods (leçon du 2026-11-27 sur `InputEvent.Key`) ; `PhotoCapture.request(boolean selfie)` → `byte[]` JPEG au
stade du rendu suivant ; `PhotoUploader.send(byte[], boolean selfie)` → morceaux de la tâche 3, issue rendue à
l'écran (« Photo enregistrée », « Mémoire pleine », « Attends un peu »).

**Étapes :** JUnit de l'encodeur (taille sous la borne, qualité plancher, refus au-delà) et des transitions du viseur.
Essai réel (`runClient -PwithMcef -PtelephoneShotsMode=photo`, monde solo, verrou pris) : ouvrir l'appli, viseur, photo,
selfie, retour au téléphone, photo relue au serveur (taille, dimensions), images regardées (aucune main, aucune
interface, aucun cadre de viseur). Puis avec le pack. La souris reste libre pour Killian (fenêtre sans focus) :
vérifier que le viseur ne capture pas la souris hors automate.

### Task 6: Applications Appareil photo et Photos (page et repli)

**Files :**
- Modify : `html/phone/index.html`, `phone.js`, `phone.css` (icônes, appli Photos : grille, visionneuse, supprimer,
  partager, enregistrer ; appli Appareil photo : passage au viseur), `paintChrome` ; `phone/client/MediaBridgeMessages.java`
  (create, messages de la page relus) ; `PhoneWebScreen` (images envoyées en `data:` par `WebScript`, chargées à la
  demande, celles visibles seulement) ; repli : `PhoneFallbackScreen` + `phone/client/PhoneFallbackPhotos.java`
  (grille, visionneuse en `DynamicTexture`, libérée à la fermeture)
- Test : `MediaBridgeMessagesTest`, `PhotosPageTest` (banc Edge sans fenêtre de la leçon du 2026-11-27, touchers par
  coordonnées), `PhoneFallbackPhotosTest` ; essais réels `TelephoneShots` modes `photos` (page) et `photos-repli`

**Étapes :** page vérifiée hors jeu (copie sans CSP, 390 × 844, captures de chaque état regardées, touchers par
`elementFromPoint`) ; puis vrai client MCEF : galerie vide, une photo, 20 photos (défilement), visionneuse, suppression
confirmée, photo retirée par l'équipe pendant la visionneuse (« Photo retirée par l'équipe ») ; repli : même parcours
par les widgets, à 320 × 240 et à l'échelle 4 (leçon du 2026-11-20). Captures en français.

### Task 7: Partage dans Messages

**Files :**
- Modify : `phone/message/Message.java` (champ `@Nullable UUID photo`, NBT tolérant : absent = pas de photo),
  `MessageRules` (texte vide permis avec une photo), `MessageService` (`sendPhoto(sender, phone, airplane, number,
  photoId, rawText)` : la photo doit être dans la galerie du téléphone de l'expéditeur), `PhoneMessages` (source de
  références pour le balayage ; `photosOf(simId, number)` pour `PhotoAccess`), `PhoneMessageActionPacket` (geste
  `SEND_PHOTO`), `PhoneMessageStatePacket.Line` (identifiant de photo), `PhoneNetwork` (coût `antennaPhotoMessageFe`,
  400), `PhoneConfig`, page (bulle image, « Photo » en aperçu de liste, « Enregistrer »), repli (« [Photo] » qui ouvre
  la visionneuse)
- Test : `PhoneMessagesTest`, `MessageRulesTest`, `PhoneMessagePacketsTest` complétés ; GameTest
  `MessagesPhotoGameTests` (lot `telephone_messages_photo`)

**Étapes :** JUnit (message photo sans texte, relu ; ancien NBT sans photo relu ; `toString` sans identifiant de photo
ni texte). GameTests : envoi d'une photo de sa galerie, livrée, visible par le destinataire (`maySee`) ; photo hors de sa
galerie refusée ; sans réseau : « Non distribué », renvoyable ; coût de 400 FE relevé aux deux antennes ; « Enregistrer »
chez le destinataire sans nouveau fichier ; balayage : la photo supprimée de la galerie de l'expéditeur reste tant que
le fil la cite ; retrait par l'équipe : le fil montre « Photo retirée ». Essai réel : mode `messages-photo` (page puis
repli), captures regardées.

### Task 8: FaceTime côté serveur

**Files :**
- Modify : `phone/call/CallBook.java` (`callerCamera`, `calleeCamera` ; `Optional<Call> setCamera(UUID player,
  boolean on)`, refusé en sonnerie et pour une urgence), `CallService` (`setCamera`, ligne rouverte en `FACETIME` ou
  `CALL` selon les caméras, en un seul point avec le changement de trajet), `CallUpdates` (batterie
  `facetimeDrainPerTick`), `PhoneCallActionPacket` (gestes `CAMERA_ON`, `CAMERA_OFF`, `DIAL_FACETIME`),
  `PhoneCallStatePacket` (caméras des deux bouts), `PhoneConfig` (`facetimeDrainPerTick` 4, `facetimePosePeriod` 2 tics)
- Create : `phone/call/FaceTimePoses.java` (relevé de pose), `phone/call/PhoneFaceTimePacket.java` (id 38, serveur →
  client : `PROFILE` une fois, puis `POSE` : lacet de tête relatif au corps, tangage, « parle »),
  `phone/voice/VoiceActivity.java` (dernier instant de micro par joueur, écrit par le fil vocal en `volatile`/carte
  concurrente, lu au tic serveur ; aucun appel au monde depuis le fil vocal)
- Test : `CallBookTest` complété, `FaceTimePosesTest`, `PhoneFaceTimePacketTest` ; GameTest `FaceTimeGameTests`
  (lots `telephone_facetime_a`, `_b`)

**Interfaces (produces) :** `CallService.setCamera(ServerPlayer, boolean) : Optional<Call>` ; `CallService.dialFaceTime`
(= `dial` + caméra de l'appelant à l'appel décroché) ; `PhoneFaceTimePacket(int callId, Kind kind, String name,
List<Property> textures, float headYaw, float headPitch, boolean talking)` borné (propriétés : au plus 2, valeur et
signature bornées), `toString` sans propriétés. Envoi **seulement** à l'autre bout d'un appel `ACTIVE` dont la caméra
du joueur montré est allumée ; jamais de position.

**Étapes :** JUnit (caméras par côté, refus en sonnerie et en urgence, borne de paquet, `toString`). GameTests :
consommation des deux antennes à 9 FE/t en appel, 24 en FaceTime (une caméra), retour à 9 quand les deux sont coupées,
retour à la veille à la fin pour chaque cause du T3 (raccroché, départ, mort, dimension, zéro barre, arrêt) ; batterie
au double pendant FaceTime ; aucune pose envoyée caméra coupée, ni au joueur montré lui-même, ni à un tiers ; « parle »
vrai après un micro simulé, faux 1 s après. Mutations vues rouges : ancienne poignée non fermée au passage ; pose
envoyée caméra coupée.

### Task 9: FaceTime côté client (page et repli)

**Files :**
- Create : `phone/client/facetime/FaceTimeView.java` (état reçu, interpolation de la tête à la cadence du jeu),
  `phone/client/facetime/FaceTimeRenderer.java` (`PlayerModel` large ou fin selon la skin, buste, cadrage, anneau
  « parle », vignette de soi), `phone/client/facetime/FaceTimeSkins.java` (ordre : joueur suivi, profil reçu, défaut)
- Modify : `PhoneWebScreen` (dessin dans le rectangle `facetime-view` de la mise en page, ciseaux, après la page),
  page (écran d'appel : bouton Caméra, cadre réservé sans élément par-dessus, état « caméra de X coupée »), contacts
  (« FaceTime »), repli (`PhoneFallbackCall` : même cadre et même bouton), langues
- Test : `FaceTimeViewTest` (interpolation, perte de paquets), banc de page (cadre présent, aucun bouton dedans) ;
  essai réel `TelephoneShots` modes `facetime` et `facetime-repli`

**Étapes :** banc de page ; vrai client MCEF en monde solo, correspondant simulé côté serveur qui tourne la tête et
« parle » : captures regardées (modèle dans le cadre, rien qui déborde, boutons cliquables) ; **scénario de performance
du cahier** : une minute en FaceTime, images par seconde avant, pendant et après, mémoire du client, au protocole de
l'essai du 30/11 (3 passes, témoin, chiffres tels quels) ; avec le pack et `-PwithQuickSkin`. Repli : même parcours.

### Task 10: Bout en bout sur serveur dédié avec le pack

**Files :**
- Modify : `src/devcontent/.../E2eTelephone.java` (étape `photosEtFaceTime()` après celle des messages),
  `E2eTelephoneServeur` (commandes de console `e2etel photo ...`, `e2etel facetime ...`, développement seulement)

**Étapes :** avant d'écrire l'étape, lister ce que les étapes voisines relisent à la relance (leçon du 2026-11-15).
Joueurs simulés, vrais paquets : envoi morcelé d'une vraie image, quota atteint, partage dans Messages entre deux
opérateurs, coût d'antenne, retrait par l'équipe, FaceTime allumé puis coupé (consommation relevée), fin d'appel.
Relance (`-Pe2eHorloge`) : photos, galerie, fils et retrait relus identiques, balayage de minuit joué. Passages : étape
seule (monde neuf) + relance, puis passage complet + relance. Le client réel (`runE2eClient`) charge la galerie par la
page. Résultats copiés tels quels dans `docs/verifications/lot-t4.md`.

### Task 11: Vérification, wiki, liste d'essais, export

**Files :**
- Modify : `docs/verifications/lot-t4.md`, `docs/a-tester-par-killian.md` (section « Photos et FaceTime (lot T4) »
  remplie d'essais précis), `wiki/data/telephone.json` (articles « Prendre une photo », « Photos et partage »,
  « FaceTime » ; retrait des entrées `planned` 94 et 97 ; notes « Pour le staff » : quota, commandes, journal),
  `wiki/tools/visuels.json`, scènes de l'atelier (`ScenesTelephone` seulement pour les scènes du lot), `tasks/todo.md`

**Étapes :** suivre `docs/wiki-instructions.md` en entier (captures neuves, chaque affirmation relue dans le code,
`check_wiki`, `shoot_wiki`, relecture par un autre agent avant de pousser). JUnit et GameTests complets sans puis avec
le pack ; export dans `export/<date>-photos/` avec `LISEZ-MOI.md` (protocole 15, ce qui est prouvé ou non). Ce qui ne
se montre pas sans deux vrais joueurs (voix en FaceTime, skin d'un autre joueur réel) se dit sans image fabriquée.

## Ce qui reste hors de ce lot

- Écho et ses photos (T5) ; Ombre (pas d'image) ; vraie vidéo (hors périmètre du cahier).
- 60 images/s du navigateur (décision du 01/12) : FaceTime n'en dépend pas, le modèle est dessiné par le jeu.
