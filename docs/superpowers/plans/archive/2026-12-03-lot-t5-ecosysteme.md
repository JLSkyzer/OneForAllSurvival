# Lot T5 : Écho, Ombre et App Store, plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development to implement this plan
> task-by-task.

**But :** la vie sociale de l'île passe par le téléphone. Un joueur publie sur **Écho**, le fil public de l'île, sous
son nom, avec une photo de sa galerie, des mentions et des « j'aime » ; le maire y parle au nom du compte vérifié
« Mairie ». Sur **Ombre**, il signe d'un pseudo lié à son téléphone, crée ou rejoint un canal en tapant son nom exact,
et ses messages s'effacent après 24 heures ; seule l'équipe voit qui écrit. Dans l'**App Store**, il achète en pièces
de son inventaire les applis que l'équipe publie : au départ Annonces, Carte et Notes.

**Architecture :** trois services serveur indépendants, chacun avec son `SavedData`, ses plafonds (`PhoneConfig`), son
frein et son journal de modération (auteur réel, jamais au journal du serveur ni dans un `toString`) : `phone/echo`,
`phone/shadow` (Ombre), `phone/store` (catalogue, achats, et les données des trois applis). Ils partagent une seule
porte vers le réseau, la **liaison montante** : `PhoneNetwork.uplink` (téléphone → meilleure antenne en service de son
opérateur ; même ordre de refus que `route`, sans appelé), dont le trajet est `Route(a, a)`, payé une fois par
`relayed`. La page et le repli ne reçoivent que des vues réduites, par six paquets nouveaux (ids 39 à 44) ; les photos
d'Écho passent par le chemin de lecture du T4 (`PhotoAccess`, `PhotoServing`) étendu d'une source « publication
visible ». L'anonymat d'Ombre est une propriété du **serveur** : aucun paquet vers un client non membre de l'équipe ne
porte d'UUID, de nom de joueur ni de `phone_id` ; ce qu'un client modifié peut lire est exactement ce qu'on lui envoie.

**Tech Stack :** Forge 47.4.28, Java 17, MCEF 2.1.6 (client), JUnit, GameTests, `TelephoneShots`, **banc serveur
dédié + deux vrais clients** (`tools/minecraft/deux-clients.ps1`, mode `duo` étendu), E2E sur serveur dédié avec le
pack (`runServer` + `runE2eClient -PwithPack`) pour le bout en bout final.

**Spec :** [le téléphone](../../specs/archive/2026-11-08-telephone-design.md), features **98** (Écho), **99** (Ombre), **100** (App
Store) ; §3 (le serveur fait foi, repli sans MCEF), §4 (données liées au téléphone, notes comprises), §5, §6
(policier : pas de levée d'anonymat ; économie : applis payées en pièces), §8 (« un message d'Ombre disparaît après
24 heures, et l'équipe voit son auteur réel » ; « un canal d'Ombre ne se rejoint qu'en tapant son nom exact, et aucune
liste ne le révèle » ; « deux joueurs ne peuvent pas prendre le même pseudo »), lignes 137, 244, 289, 319-320,
343-366. Maire : [cahier](../../specs/archive/2026-11-08-metier-maire-design.md), feature 108 (compte « Mairie », 3 annonces par
jour) et 109 (appli Mairie en lecture seule par l'App Store : lot M4, **hors** T5). Économie :
[cahier](../../specs/archive/2026-11-08-economie-design.md) (sources, puits, registre ; `PlayerCoins.take`).

**Base :** lot T4 ([plan](2026-12-02-lot-t4-photos-facetime.md), [vérification](../../../verifications/lot-t4.md) : identifiant
de photo réutilisable, `PhotoStore.addReferenceSource`, `PhotoRemovals`, photos jusqu'à 1 Mio et 3 840 × 2 160 depuis la
tâche 12) ; lot T3 ([plan](2026-11-27-lot-t3-appels-messages.md) : `MessageRules`, frein des gestes, `PhoneMessages`,
notifications et pastilles) ; banc à deux clients ([vérification](../../../verifications/deux-clients.md)).

## Global Constraints

- Textes joueurs en français avec accents (`fr_fr` et `en_us`) ; jamais « SolarTown ». Le serveur fait foi : rien de la
  page ni du client n'est cru sans vérification (session, téléphone de la session en main, déverrouillé, batterie,
  réseau, droit, appli installée, prix attendu).
- **Aucun texte de publication, de message, de note ou d'annonce, aucun pseudo, aucun nom de canal, aucun UUID** dans
  les journaux du serveur, les messages d'échec d'essai ou les `toString` (identifiants internes tronqués et tailles
  seulement) ; `toString` des paquets et des `record` masqué, avec un test qui le garde, vu rouge (leçon du 2026-11-20).
  Le journal de **modération** (`SavedData`, lu par commande de l'équipe) porte l'auteur réel : c'est son rôle.
- Ombre : aucun paquet vers un client qui n'a pas le niveau 2 ne porte l'UUID, le nom Minecraft ni le `phone_id` d'un
  auteur ; aucun indicateur « écrit… », aucun son ni effet visible des autres joueurs ; un essai lit **les octets**
  du paquet écrit (`JoueurDeTest.envoyerVanille`) et y cherche l'UUID et le nom (leçon du 2026-11-27, paquet réel).
- Toute donnée qu'un joueur fait naître (publication, « j'aime », pseudo, canal, message d'Ombre, note, annonce, achat)
  est plafonnée et réglable (`PhoneConfig`), vérifiée **avant** tout travail (rien écrit, rien prélevé, rien réservé au
  refus) ; ids par `UUID.randomUUID()` ; textes comparés et normalisés en `Locale.ROOT` ; dates par `EconomyClock.now()`,
  ramenées dans `[0, now + durée]` à la lecture (leçon du 2026-11-19 sur les instants persistants).
- Paquets bornés **à la construction** (jamais un envoi que la lecture refuse) ; canal réseau : protocole **`"16"`**, une
  seule montée pour tout le lot, dès le premier paquet nouveau (ids 39 à 44 de `BenchNetwork`) ; essai « client en 15
  refusé ».
- Texte inséré dans la page par `textContent` seulement (jamais `innerHTML` d'un texte joueur), avec un essai de page
  qui publie `<img src=x onerror=…>` et vérifie qu'il s'affiche tel quel ; la CSP de la page ne change pas.
- Un rappel de CEF ne fait rien sur place (`Minecraft.tell`) ; scripts vers la page par `WebScript` ; poussées vers la
  page sur évènement, jamais au tic (leçon du 2026-12-02) ; toute nouvelle appli entre dans `paintChrome` ; un geste qui
  écrit passe par le frein de l'écran, un geste qui lit non (leçon du 2026-12-01).
- Une règle de droit refuse un `FakePlayer` en première ligne ; « le téléphone du joueur » = le téléphone de la session,
  filtré sur son propriétaire quand la règle parle du propriétaire (leçons du 2026-11-20 et du 2026-11-28).
- Argent : seul `PlayerCoins.take` retire des pièces (tout ou rien, bourses comprises), sur le fil du serveur, dans le
  même appel que l'installation ; chaque achat a sa ligne au registre de l'économie (`EconomyLedger`).
- GameTests : 8 par lot au plus, `@AfterBatch` qui fait partir les joueurs et range données et réglages ; un essai qui
  compte un total global ou change un réglage global (horloge, plafond) a un lot à lui (leçons des 2026-11-25 et
  2026-12-02) ; date par `EconomyClock`.
- **Preuves réelles par le banc à deux clients** (`deux-clients.ps1`, un seul lancement sous le verrou, drapeaux
  `e2etel duo poser`, jamais un délai entre les deux clients, `releveDemande` remis dans l'action d'un pas : leçon du
  2026-12-03) ; essais d'un seul client par `TelephoneShots` pour le repli ; le banc à pack complet (E2E) pour le bout en
  bout final seulement.
- Verrou Minecraft du poste (`C:\Users\killi\.claude\lancement-minecraft.txt`, procédure du `CLAUDE.md` global, à
  donner à tout sous-agent qui lance) ; compiler `compileJava compileTestJava compileDevcontentJava` **avant** la prise
  (leçons des 2026-11-20 et 2026-12-02) ; aucune compilation pendant un lancement ; clients sur le second écran, sans
  prise de souris ; `--args=--username=Robin` pour les captures du wiki.
- Commits par chemins (`git commit -F <fichier> -- <chemins>`), jamais `-A`, jamais les fichiers indexés « A » d'une
  autre session ; on travaille sur `main`. **Pas d'export de jar** sans accord de Killian.

## Review Focus

1. **Spam et inondation** : un client modifié envoie 1 000 publications, « j'aime », messages d'Ombre, canaux, notes ou
   annonces par seconde, ou des textes hors bornes : le frein et les plafonds refusent avant toute écriture, la mémoire
   et le disque du serveur restent bornés, et une file de notifications (mentions, Ombre) ne grandit pas sans fin.
2. **Contournement de l'anonymat d'Ombre** : un client modifié (ou la police) relit tout ce que le serveur lui envoie —
   état de canal, réponse « pseudo pris », réponse « rejoindre », notifications, suggestions de commandes, étiquettes de
   la pile du téléphone en main — et n'y trouve ni UUID, ni nom, ni `phone_id`, ni horodatage plus fin que la minute ;
   rejoindre ne sert pas d'oracle à une énumération (frein, longueur minimale) ; un pseudo ne peut pas reprendre le nom
   d'un joueur connu du serveur.
3. **Photo retirée qui revient** : une photo retirée par l'équipe, ou une publication retirée, disparaît d'Écho partout
   (fil, mentions, vignette, cache des clients connectés), ne se relit pas par son identifiant, ne revient pas après
   relance ; une publication supprimée cesse de retenir sa photo au balayage.
4. **Double paiement ou paiement sans appli à l'App Store** : double clic, deux copies du même téléphone, deux paquets
   dans le même tic, prix changé entre l'affichage et l'achat, inventaire plein pour la monnaie, réseau perdu au milieu :
   une appli payée est installée, une appli installée n'est jamais payée deux fois, un refus ne prélève rien.
5. **Appli inconnue ou non publiée réclamée** : un client envoie un identifiant d'appli hors catalogue, retirée, non
   installée sur ce téléphone, ou un geste d'Annonces, Carte ou Notes depuis un téléphone qui ne l'a pas : refus
   identique à « inconnue », rien écrit ; la page ne montre que ce que le serveur dit installé.

---

## Choix de l'auteur (à confirmer par Killian, `questions.md`)

Pris en autonomie, réponse recommandée appliquée en attendant ; chaque point est repris en une phrase numérotée dans
`.superpowers/sdd/2026-12-03-lot-t5-ecosysteme/questions.md`.

### Écho

- **Le compte Écho est le joueur** (UUID, nom Minecraft affiché), pas la carte SIM ni le téléphone : « chaque
  publication porte le nom du joueur ». Un voleur qui publie depuis le téléphone volé publie sous **son propre** nom.
  Pas de nom d'affichage libre (pas d'usurpation).
- **Lire et publier demandent du réseau** (liaison montante, carte active) ; lire est gratuit pour l'antenne ;
  publier coûte `antennaMessageFe` (100 FE) à l'antenne de l'auteur, `antennaPhotoMessageFe` (400) avec une photo.
  Sans réseau, la page garde la dernière page reçue, grisée, « Pas de réseau ».
- **Publication** : 280 caractères au plus (`MessageRules.clean`, mêmes règles que Messages), une photo de la galerie
  du téléphone de la session au plus, texte vide permis avec une photo. Pas de réponse en fil, pas de partage d'une
  publication d'un autre (hors cahier).
- **Mentions** : `@Pseudo` d'un joueur connu du serveur (casse ignorée), 5 par publication au plus ; le joueur mentionné
  a un onglet « Mentions » et une notification s'il est en ligne (pastille à sa connexion sinon) ; une mention d'un nom
  inconnu reste du texte.
- **« J'aime »** : un par joueur et par publication, retirable ; le compte est public, la liste des noms n'est
  montrée à personne, auteur compris (moins de fuite, plus simple).
- **Plafonds** : 10 publications par heure et par joueur, 2 000 publications gardées sur le serveur (les plus anciennes
  tombent) et 30 jours au plus ; 120 « j'aime » par heure et par joueur. Tous réglables.
- **Photos** : le fil montre une **vignette faite par le serveur** à la publication (480 px de large au plus, 48 Kio au
  plus, sur le fil d'entrées-sorties du T4) ; l'image entière ne part qu'au toucher. Raison : depuis la tâche 12 du T4,
  une photo peut peser 1 Mio, un fil de 20 photos ferait 20 Mio par lecteur. À confirmer par la tâche 0 (F6).
- **Compte « Mairie »** : badge vérifié ; publient en son nom le **maire** (`RoleGate.isMayor`) et l'équipe (niveau 2),
  par un interrupteur « Publier comme Mairie » de la page ; 3 publications officielles par jour (`echoOfficialPerDay`,
  chiffre du cahier du maire). Le journal de modération garde qui a publié. Une entrée de code
  (`EchoService.publishOfficial`) est laissée au lot M4 pour ses annonces automatiques (taxe, suppression d'opérateur) ;
  T5 ne les branche pas.
- **Modération** (niveau 2) : `/phone echo journal [n]`, `/phone echo de <joueur>`, `/phone echo retirer <id>`,
  `/phone echo suspendre <joueur> <heures|toujours>`, `/phone echo lever <joueur>`. Une publication retirée disparaît
  pour tous (pas de « retirée » visible, sauf pour l'auteur : « Ta publication a été retirée par l'équipe », sans nom du
  membre de l'équipe). Un compte suspendu ne publie plus, n'aime plus, et ses publications restent visibles (l'équipe
  les retire à part si besoin).

### Ombre

- **Pseudo lié au téléphone** (`phone_id`) : choisi à la première ouverture, 3 à 16 caractères `[A-Za-z0-9_.-]`,
  unique sans tenir compte de la casse, **refusé s'il est le nom d'un joueur connu du serveur** (cache local des
  profils, sans requête réseau : fait F5) ; pas de changement par le joueur ; `/phone reset` et l'équipe le libèrent.
  Téléphone volé et déverrouillé = pseudo du propriétaire (cahier).
- **Canaux** : un seul geste « Rejoindre », qui **crée** le canal s'il n'existe pas (aucune différence de réponse entre
  créer et rejoindre : pas d'oracle) ; nom de 4 à 32 caractères, comparé après retrait des espaces de bord et en
  ignorant la casse (accents comptés) ; frein de 5 essais par minute ; 20 canaux rejoints par téléphone, 2 000 canaux
  sur le serveur ; un canal sans membre ni message est oublié. L'accueil ne montre que les canaux rejoints.
- **Messages** : 280 caractères, 6 par minute par téléphone, 500 gardés par canal ; effacés **24 heures réelles** après
  leur envoi (`EconomyClock`, balayage chaque minute et au démarrage) ; heure montrée à la minute. **Demande du
  réseau** pour lire et écrire (100 FE par message à l'antenne de l'auteur).
- **Personne ne lève l'anonymat en jeu** : aucun droit de rôle (police, maire) ne voit l'auteur ; seule l'équipe
  (niveau 2) : `/phone ombre qui <pseudo>`, `/phone ombre canal <nom> [n]` (messages avec auteur réel),
  `/phone ombre retirer <message>`, `/phone ombre bannir <pseudo> <heures|toujours>`, `/phone ombre fermer <canal>`,
  `/phone ombre journal [n]`. Ces commandes n'apparaissent pas dans l'arbre de commandes des autres (fait F4).
- **Notifications** : pastille sur l'icône, sans son ni bandeau (un bandeau sur l'écran verrouillé trahirait l'usage à
  qui regarde l'écran).

### App Store

- **Catalogue tenu par l'équipe** : `/phone store publier <appli> <prix en cuivres>`, `/phone store prix …`,
  `/phone store retirer <appli>`, `/phone store liste`, `/phone store journal`. Seules les applis **connues du code**
  (`StoreApp` : `ANNONCES`, `CARTE`, `NOTES` ; `MAIRIE` réservée au lot M4) peuvent être publiées. Au premier démarrage,
  **rien n'est publié** : l'équipe choisit les applis et fixe leurs prix (cahier, feature 100).
- **Achat lié au téléphone** (`phone_id`, cahier §4) : deux copies du même téléphone partagent leurs applis ; un
  téléphone volé les garde ; `/phone reset` les efface. Une appli retirée du catalogue reste installée là où elle l'est.
  Pas de remboursement, désinstaller ne rend rien (réinstaller est gratuit sur ce téléphone : l'achat est noté).
- **Paiement** : pièces portées, bourses comprises (`PlayerCoins.take`), monnaie rendue ; refus si la monnaie ne tient
  pas dans l'inventaire (`InventoryFit`), jamais au sol. Les pièces **disparaissent** (puits `MoneySink.APP_STORE`,
  compté dans `/eco stats`) : le magasin est tenu par l'équipe, pas par la ville. Le client envoie le prix qu'il a vu :
  s'il a changé, refus « Le prix a changé ».
- **Téléchargement** : demande du réseau, coûte `antennaDownloadFe` (1 000 FE) à l'antenne ; immédiat côté serveur (la
  page anime une barre d'une seconde, rien ne dépend d'elle).
- **Annonces** (petites annonces) : titre 40, texte 280, prix libre facultatif, numéro de la carte de la session joint
  si l'auteur le veut (« Contacter » ouvre Messages) ; 3 annonces actives par joueur, 7 jours, 500 sur le serveur ;
  lire et publier demandent du réseau ; l'équipe retire (`/phone annonces retirer <id>`). Le compte est le joueur.
- **Carte** : les antennes **que ce téléphone a déjà captées** (barres > 0, notées au relevé du signal, 256 au plus),
  de tous opérateurs, avec leur portée, et la position du joueur ; état « en service » rafraîchi seulement avec du
  réseau. Dessin plat (pas de relief), orienté nord en haut.
- **Notes** : 50 notes de 2 000 caractères par téléphone, gardées par le serveur (cahier §4 : notes liées au
  téléphone), sans réseau ; jamais montrées à l'équipe par une commande (aucune raison de modération : elles ne se
  publient pas).
- Protocole `16` : client et serveur se livrent ensemble, comme aux T3 et T4.

## Ce que T5 laisse prêt pour le lot T6 (Abonnement, feature 92)

- La liaison montante refuse une carte suspendue ou d'un opérateur supprimé : une carte suspendue par T6 coupera Écho,
  Ombre, Annonces et l'App Store sans retouche.
- Le geste d'achat (`StoreService.buy`) passe par `PlayerCoins.take` et le registre ; T6 prélève par `DirectDebit`
  (lot E6), distinct : rien à partager, mais les genres du registre (`store.purchase`) ne doivent pas entrer en conflit
  avec ceux que T6 ajoutera (`phone.subscription`, `phone.tax`).
- Le protocole passe à 16 ; T6 montera à 17 s'il ajoute un paquet (ids libres à partir de 45).
- Aucune ligne « Abonnement » n'est ajoutée aux Réglages par T5 (T6 la crée).

## Faits à prouver avant de s'appuyer dessus (tâche 0)

Aucune tâche suivante n'est envoyée tant que son fait n'est pas établi et noté dans `docs/verifications/lot-t5.md`
(section « Preuves préalables ») ; un fait qui tombe arrête le lot et le plan est revu.

| # | Fait supposé | Tâches qui en dépendent | Si faux |
|---|---|---|---|
| F1 | Une page de 20 publications (280 caractères au pire en UTF-8, noms, vignette **non** comprise) et l'état d'un canal d'Ombre (les 100 derniers messages) tiennent dans un paquet serveur → client de `SimpleChannel` (limite vanilla 1 048 576 octets selon la mémoire de l'auteur ; à relire par javap) avec marge ; les gestes client → serveur sous 32 767 (établi au T4) | 8 | pages plus petites, bornes revues |
| F2 | `EconomyClock.now()` est l'horloge murale en millisecondes, remplaçable par `setClock` dans les GameTests **et** dans le serveur dédié du banc (commande de développement) ; `-Pe2eHorloge` la décale à la relance de l'E2E ; une horloge qui recule ne garde pas un message au-delà de 24 h | 4, 9, 14 | base de temps propre à Ombre, à écrire |
| F3 | `PhoneNetwork.uplink` peut s'écrire sur `RelayPlanner.best` avec le même ordre de refus que `route` (avion, opérateur supprimé, carte non active, sans signal) et `Route(a, a)` paie une seule fois (`antennasOf`, lu dans le code) | 1 | trajet à part |
| F4 | Ce qu'un client **sans** niveau 2 reçoit : arbre de commandes filtré par `requires` (aucune sous-commande `/phone ombre`, `/phone echo`, ni leurs suggestions de pseudos), étiquettes de la pile du téléphone tenu par un autre (`PhonePrivacy` : `[energy]` seulement, relevé au banc du 03/12), aucun son ni particule du téléphone envoyé aux voisins à la réception d'un message d'Ombre | 4, 5, 8 | fuite à fermer avant d'écrire Ombre |
| F5 | Le serveur sait dire « ce nom est celui d'un joueur connu » **sans requête réseau** sur le fil du serveur (`GameProfileCache` 1.20.1 : `get(String)` peut interroger Mojang en mode en ligne ; lire par javap s'il existe un accès local seul, sinon index des noms vus à la connexion) | 4 | index des noms tenu par le mod (connexions), dit au wiki |
| F6 | Le serveur dédié (sans affichage) fait une vignette JPEG de 480 px sous 48 Kio d'une photo de 1 Mio en moins de 50 ms sur le fil d'entrées-sorties (`ImageIO`, headless établi au T4), et une lecture de 20 vignettes par 10 joueurs ne retarde pas le tic (mesure sur ce poste ; le mini PC n'est pas mesuré) | 2, 10 | image entière au toucher seulement, fil sans image |
| F7 | `PlayerCoins.take` + `InventoryFit` permettent de **savoir avant** si la monnaie tiendra, sans rien retirer ; deux paquets d'achat dans le même tic sont traités l'un après l'autre sur le fil du serveur (`enqueueWork`) | 6 | verrou d'achat par téléphone, en mémoire |
| F8 | Le repli (police de Minecraft) affiche les caractères qu'un joueur peut taper dans la page (accents, guillemets français, émojis courants) ; ce qu'il ne sait pas dessiner est remplacé proprement (pas de carré vide au milieu d'un pseudo) | 7, 13 | jeu de caractères des pseudos et canaux restreint à ce que le repli dessine (déjà le cas), textes libres : remplacement par « ? » dans le repli seul |

---

### Verdicts de la tâche 0 (03/12/2026, détail et sources : [lot-t5.md](../../../verifications/lot-t5.md))

| # | Verdict | Conséquence pour le plan |
|---|---|---|
| F1 | **Établi** | Page de 20 publications au pire : 18 783 octets (1,8 % de 1 048 576) ; état de canal de 100 messages : 91 700 octets (8,8 %). Marge de 11 à 55 fois. **Ajout** : la liste complète de 50 notes de 2 000 caractères fait 300 902 octets (28,7 %) et un geste « enregistrer une note » 6 020 octets : tâche 8, la liste des notes ne part qu'en titres et extraits, la note entière à l'ouverture. |
| F2 | **Établi** | `e2etresor horloge <minutes>` existe déjà (niveau 4, tout serveur de développement, y compris le banc) : la tâche 9 n'ajoute **pas** `e2etel duo horloge`. La règle d'horloge qui recule reste à écrire et à tester en tâche 4. |
| F3 | **Établi** (lecture du code) | Signature de `uplink` inchangée (tâche 1). |
| F4 | **Établi**, avec une règle | Un joueur sans droits ne reçoit ni `phone`, ni ses sous-commandes, ni `e2etel` dans l'arbre, et le serveur ne lui suggère rien sous `/phone ` ; mais `/pho` lui suggère `phone` (Brigadier ne filtre pas les suggestions de la racine). **Règle ajoutée aux tâches 3 et 5** : `/phone echo`, `/phone ombre`, `/phone store`, `/phone annonces` restent des sous-commandes de `/phone` (niveau 2) ; jamais une commande racine, dont le nom se devinerait par suggestion. |
| F5 | **Établi** par `PowerPairing.knownPlayer` | La tâche 4 appelle `PowerPairing.knownPlayer` (table du cache lue sans réseau) : pas d'index de noms à écrire. Jamais `GameProfileCache.get(String)` (réseau en ligne, profil inventé et mémorisé hors ligne). |
| F6 | **Établi en partie** | Tailles : toutes les vignettes à 480 px font 21 à 33 Kio à la qualité 0,8 (plafond 48 Kio tenu, jamais besoin de baisser). Temps : sous 50 ms jusqu'à 1920 x 1080 seulement ; 55 à 75 ms à 2560 x 1421 et 108 à 119 ms en 3840 x 2160 en décodage complet ; le décodage sous-échantillonné (`setSourceSubsampling`) ramène 2560 à 36 ms et 4K à 58 ms sans perte visible. **Tâche 2** : vignette sur le fil d'E/S des photos, décodage sous-échantillonné au-delà de 1920 de large, budget corrigé « sous 120 ms au pire » (le critère « 50 ms » n'était pas tenable en 4K, mais il ne touche pas le tic). Lecture de 200 vignettes : aucun tic retardé. |
| F7 | **Établi avec une réserve** | `take` est tout ou rien, mais il **lâche la monnaie au sol** si elle ne tient pas ; et `InventoryFit.fits` est trop prudent (il compte la case des pièces qu'on va retirer comme occupée : refus à tort, vu). **Tâche 6** : écrire un contrôle qui simule le retrait avant de placer la monnaie (`PlayerCoins.canTake(player, amount)`), refus `NO_ROOM_FOR_CHANGE` sinon. Deux paquets dans le même tic : traités l'un après l'autre sur le fil du serveur (vu), sans chevauchement. |
| F8 | **Faux tel qu'écrit** : le repli ne remplace pas par « ? », il dessine un carré de secours (espaces spéciaux, U+FE0F, U+200D, RLO/PDF) ; accents, guillemets, cyrillique, CJK sont dessinés | Retirer le « ? » ; nettoyer le texte libre côté serveur (caractères de contrôle de direction, espaces de largeur nulle, sélecteurs de variante, liaison) ; voir `lot-t5.md` |

### Task 0: Preuves préalables (aucun code de production)

**Files :**
- Create : `docs/verifications/lot-t5.md` (section « Preuves préalables ») ; une sonde GameTest jetable dans le dossier
  de session pour F2, F4, F5 et F7 (non commitée) ; `src/devcontent/.../dev/SondeT5.java` si une sonde client est
  nécessaire (F8)
- Lire (javap sur les jars mappés du cache de Gradle) : `ClientboundCustomPayloadPacket` (taille maximale),
  `GameProfileCache` (`get`, `getAsync`, accès local), `Commands.sendCommands` (filtrage par `requires`),
  `EconomyClock`, `PhoneNetwork.antennasOf`, `PlayerCoins`, `InventoryFit`, `PhonePrivacy`

**Étapes :**
1. F1 : relever la limite exacte ; calculer la taille au pire d'une page d'Écho (20 entrées) et d'un état de canal (100
   messages) ; un GameTest jetable écrit le paquet au pire par l'encodage réel.
2. F2 : relire `EconomyClock` et la commande d'horloge de l'E2E ; ajouter (devcontent) `e2etel duo horloge <+ms>` au
   plan de la tâche 9 si rien n'existe.
3. F3 : lire `RelayPlanner.best`, `antennasOf`, `relayed` ; écrire la signature de `uplink` dans ce plan.
4. F4 : GameTest jetable : un joueur d'essai sans droits reçoit l'arbre de commandes (`ClientboundCommandsPacket`
   écrit puis relu) ; y chercher `ombre`, `echo` ; relire `PhonePrivacy` et la réception d'un message (sons joués par
   le client seul).
5. F5 : javap de `GameProfileCache` ; essai sur le serveur dédié de développement en mode hors ligne ; décider.
6. F6 : vignettes de 10 photos réelles du T4 (1280 × 720 à 2560 × 1421) sur le serveur dédié sans affichage ; temps et
   tailles ; lecture concurrente de 200 vignettes, durée du tic relevée.
7. F7 : lire `take` et `InventoryFit` ; GameTest jetable : deux achats envoyés dans le même tic.
8. F8 : sonde client sur le repli : une ligne de chaque famille de caractères, capture regardée.
9. Écrire chaque résultat (commande, chiffre, image regardée) dans `lot-t5.md` ; corriger ici les constantes et choix
   touchés ; signaler tout fait tombé avant la tâche suivante.

**Preuve de sortie :** les huit faits notés « établi » ou « faux, voici la conséquence », avec leur source.
**Estimation :** 2 à 4 h.

### Task 1: Socle commun : liaison montante, règles de texte, frein, journal de modération

**Files :**
- Modify : `phone/net/PhoneNetwork.java` (`uplink`, `uplinkSent(server, route, int fe)`), `PhoneConfig` (section
  `social` : toutes les clés du lot, voir plus bas), `phone/message/MessageRules.java` (rendre `clean` réutilisable par
  longueur : `clean(String raw, int max)`)
- Create : `phone/social/SocialThrottle.java` (frein pur par clé et fenêtre glissante, borné en mémoire, oublié au
  départ), `phone/social/ModerationLog.java` (`SavedData` générique par famille : `record Line(long at, Family family,
  Kind kind, UUID target, @Nullable UUID author, String authorName, @Nullable UUID staff)`, 2 000 lignes par famille,
  `toString` masqué), `phone/social/SocialGate.java` (contrôle commun d'un geste : `FakePlayer`, session, téléphone de
  la session en main, déverrouillé, batterie, réseau demandé ou non → `Gate { OK, NO_SESSION, LOCKED, NO_BATTERY,
  NO_NETWORK, ... }` avec la raison réseau de `RelayFailure`)
- Test : `SocialThrottleTest`, `ModerationLogTest`, `MessageRulesTest` complété, `PhoneNetworkUplinkTest` ; GameTest
  `LiaisonMontanteGameTests` (lot `telephone_t5_liaison`)

**Interfaces (consumes) :** `RelayPlanner.best`, `PhoneSims`, `PhoneService.held`, `EconomyClock.now()`.

**Interfaces (produces) :**
- `PhoneNetwork.uplink(MinecraftServer, ServerPlayer, ItemStack phone, boolean airplane) :
  Either<RelayPlanner.Route, RelayFailure>` (`Route(a, a)`) ; `uplinkSent(server, route, fe)`.
- `PhoneConfig` (défauts) : `echoMaxText` 280, `echoPostsPerHour` 10, `echoLikesPerHour` 120, `echoPostsMax` 2 000,
  `echoKeepDays` 30, `echoMentionsMax` 5, `echoOfficialPerDay` 3, `echoThumbMaxBytes` 49 152, `echoThumbWidth` 480,
  `shadowMaxText` 280, `shadowMessagesPerMinute` 6, `shadowJoinsPerMinute` 5, `shadowChannelsPerPhone` 20,
  `shadowChannelsMax` 2 000, `shadowMessagesPerChannel` 500, `shadowKeepHours` 24, `shadowPseudosMax` 5 000,
  `antennaDownloadFe` 1 000, `storeBuysPerMinute` 6, `adsActivePerPlayer` 3, `adsKeepDays` 7, `adsMax` 500,
  `notesPerPhone` 50, `noteMaxText` 2 000, `mapAntennasPerPhone` 256.
- `SocialGate.check(ServerPlayer, int session, boolean needsNetwork) : Checked(Gate, @Nullable PhoneSession,
  @Nullable Route)`.

**Étapes :** JUnit du frein (borne, fenêtre, oubli, mémoire bornée sous 10 000 clés), du journal (borne, ordre, NBT
corrompu, `toString`), de `clean` à deux longueurs. GameTests : `uplink` refuse dans l'ordre (avion, opérateur
supprimé, carte suspendue, sans signal) ; `Route(a, a)` paie une fois `uplinkSent` ; `SocialGate` refuse un
`FakePlayer` au nom d'un ayant droit, un téléphone d'un autre en main, verrouillé, batterie vide. Mutation vue rouge :
`uplink` qui accepte une carte suspendue.
**Estimation :** 2 à 3 h.

### Task 2: Écho côté serveur : publications, photos, mentions, « j'aime », compte « Mairie »

**Files :**
- Create : `phone/echo/EchoPost.java` (`record` : id, auteur UUID et nom, `official`, texte, photo, vignette, instant,
  `likes` (compte), `removed`), `phone/echo/EchoBook.java` (`SavedData` `oneforallsurvival_echo` : publications,
  « j'aime » par publication en `Set<UUID>`, index par auteur et par mention, suspensions), `phone/echo/EchoRules.java`
  (pur : mentions trouvées dans le texte, bornes, ordre du fil), `phone/echo/EchoService.java`,
  `phone/echo/EchoThumbs.java` (vignettes sur le fil d'entrées-sorties de `PhotoStore`, publiées au tic suivant)
- Modify : `PhotoStore` (source de références « publications non retirées »), `PhotoAccess.maySee` (une photo d'une
  publication visible se voit par tout joueur dont la session a du réseau ; vignette servie à part), `PhotoRemovals`
  (écouteur : la publication perd sa photo, `REMOVED` poussé), `PhoneCommands` (`/phone reset` ne touche pas Écho :
  compte = joueur)
- Test : `EchoRulesTest`, `EchoBookTest` ; GameTests `EchoGameTests` (lots `telephone_echo_a`, `telephone_echo_b`,
  `telephone_echo_quota` à lui seul)

**Interfaces (produces) :**
- `EchoService.publish(ServerPlayer, int session, String rawText, @Nullable UUID photo, boolean asOfficial) :
  Published(Outcome, @Nullable UUID)` avec `Outcome { POSTED, EMPTY, TOO_LONG, TOO_FAST, SUSPENDED, NO_NETWORK,
  NOT_IN_GALLERY, NOT_OFFICIAL, OFFICIAL_LIMIT }` (vérifié dans cet ordre, rien écrit au refus ; au plafond
  du serveur, la plus ancienne publication tombe, la nouvelle n'est jamais refusée).
- `EchoService.page(ServerPlayer, Feed feed, @Nullable UUID before, int max) : List<EchoView>` (`Feed { ALL, MENTIONS,
  MINE }`, 20 au plus, plus récente d'abord) ; `like(ServerPlayer, UUID post, boolean on)` ; `delete(ServerPlayer,
  UUID post)` (sa propre publication) ; `publishOfficial(MinecraftServer, String text, Origin origin)` (pour M4).
- `EchoView` : id, nom affiché (« Mairie » pour une officielle), `verified`, texte, photo (identifiant ou rien),
  `hasThumb`, instant à la minute, compte de « j'aime », `likedByMe`, `mine`. **Jamais** l'UUID de l'auteur.
- Purge : publications de plus de `echoKeepDays` et au-delà de `echoPostsMax` (au démarrage et à chaque minuit).

**Étapes :** JUnit (mentions : casse, ponctuation, doublons, 5 au plus, nom inconnu ; ordre du fil ; NBT corrompu ;
`toString` sans texte ni UUID). GameTests : publier sans puis avec photo de sa galerie, photo d'un autre refusée
(même réponse que photo inconnue) ; frein à la borne ; carte suspendue « Pas de réseau » ; coût de 100 puis 400 FE à
l'antenne relevé ; mention : le mentionné la voit dans `MENTIONS`, notification s'il est en ligne, pastille à la
connexion (`messagesALaConnexion()`) ; « j'aime » deux fois = un ; maire et équipe publient comme « Mairie », un
citoyen refusé, quatrième officielle du jour refusée (`EconomyClock` réglée, lot à lui) ; photo retirée par l'équipe :
la publication reste sans photo, vignette et image refusées par identifiant ; publication supprimée : sa photo est
balayée si rien d'autre ne la cite ; relance (écriture et relecture du monde) identique. Mutations vues rouges :
frein vérifié après l'écriture ; `maySee` qui accepte une publication retirée.
**Estimation :** 4 à 6 h.

### Task 3: Écho : modération par l'équipe

**Files :**
- Create : `phone/echo/EchoCommands.java`
- Modify : `PhoneCommands` (branchement `/phone echo …`, niveau 2), langues
- Test : GameTest `EchoModerationGameTests` (lot `telephone_echo_moderation`)

**Interfaces (produces) :** `/phone echo journal [n]`, `/phone echo de <joueur>`, `/phone echo retirer <id>`,
`/phone echo suspendre <joueur> <heures|toujours>`, `/phone echo lever <joueur>` ; `EchoService.remove(server, UUID,
UUID staff)` (ligne `STAFF_REMOVED`, avis à l'auteur sans nom du membre, à sa connexion s'il est absent : lecteur
branché, leçon du 2026-11-24), `suspend(…)`, `lift(…)` ; retrait poussé aux clients connectés qui tiennent la page.

**Étapes :** GameTests : un joueur sans droit et un `FakePlayer` au nom d'un membre de l'équipe refusés ; retrait puis
relance : invisible dans les trois fils, `maySee` faux pour sa photo, avis remis à la reconnexion ; suspension : publier
et aimer refusés, levée à l'heure dite (`EconomyClock`), « toujours » tient après relance ; journal lu par la ligne la
plus récente (journal borné, leçon du 2026-11-25). Mutation vue rouge : retrait qui garde la publication dans
`MENTIONS`.
**Estimation :** 2 à 3 h.

### Task 4: Ombre côté serveur : pseudos, canaux, messages de 24 heures

**Files :**
- Create : `phone/shadow/ShadowRules.java` (pur : pseudo, nom de canal, normalisation `Locale.ROOT`, âge d'un message),
  `phone/shadow/ShadowBook.java` (`SavedData` `oneforallsurvival_shadow` : pseudo par `phone_id`, index inverse
  normalisé, canaux (clé normalisée, nom affiché d'origine, membres par `phone_id`), messages (id, canal, `phone_id`,
  auteur UUID, pseudo au moment de l'envoi, texte, instant)), `phone/shadow/ShadowService.java`,
  `phone/shadow/KnownNames.java` (selon F5 : noms des joueurs connus, sans réseau)
- Modify : `PhoneCommands` (`/phone reset` libère le pseudo et les canaux du téléphone)
- Test : `ShadowRulesTest`, `ShadowBookTest` ; GameTests `OmbreGameTests` (lots `telephone_ombre_a`, `_b`, et
  `telephone_ombre_horloge` à lui seul)

**Interfaces (produces) :**
- `ShadowService.choosePseudo(ServerPlayer, int session, String raw) : Pseudo { OK, TAKEN, INVALID, ALREADY_SET,
  PLAYER_NAME, SERVER_FULL }` (`TAKEN` et `PLAYER_NAME` : même texte « Ce pseudo n'est pas disponible », pour ne rien
  apprendre d'un nom de joueur) ; `join(ServerPlayer, int session, String raw) : Join { JOINED, INVALID, TOO_FAST,
  TOO_MANY, SERVER_FULL, NO_NETWORK, NO_PSEUDO }` (crée si absent, **même réponse** que rejoindre) ; `leave(…)` ;
  `send(ServerPlayer, int session, String channel, String rawText)` ; `view(ServerPlayer, int session, String channel,
  @Nullable UUID before)` : 100 derniers messages (pseudo, texte, instant à la minute, `mine`).
- `ShadowService.sweep(MinecraftServer)` : chaque minute et au démarrage, messages de plus de `shadowKeepHours`
  effacés, canaux vides oubliés ; date lue ramenée dans `[0, now]`.
- Rien dans les vues : ni UUID, ni nom Minecraft, ni `phone_id`, ni nombre de membres (un compte de membres dirait
  quand un joueur rejoint).

**Étapes :** JUnit (pseudo : longueur, caractères, casse ; canal : espaces de bord, casse, accents comptés ; âge à
24 h moins une milliseconde et à 24 h pile ; horloge qui recule ; NBT corrompu ; `toString`). GameTests : deux
téléphones ne prennent pas le même pseudo (casse comprise) ; pseudo égal au nom d'un joueur refusé ; deux copies du
même téléphone partagent le pseudo ; `/phone reset` le libère ; rejoindre un nom inconnu le crée, la réponse est
identique octet pour octet à celle d'un canal existant (paquet de la tâche 8 une fois écrite ; ici, le résultat du
service) ; frein de 5 essais ; un canal ne s'atteint que par son nom exact (une lettre de moins : canal neuf vide) ;
message effacé à 24 h (`EconomyClock` avancée, lot à lui) et absent après relance ; sans réseau : refus. Mutation vue
rouge : balayage qui garde un message de 25 h.
**Estimation :** 4 à 6 h.

### Task 5: Ombre : modération et garde de l'anonymat

**Files :**
- Create : `phone/shadow/ShadowCommands.java`, GameTest `src/devcontent/.../ConfidentialiteOmbreGameTests.java`
- Modify : `PhoneCommands` (`/phone ombre …`, niveau 2), langues
- Test : GameTests `OmbreModerationGameTests` (lot `telephone_ombre_moderation`), `ConfidentialiteOmbreGameTests` (lot
  `telephone_ombre_confidentialite`)

**Interfaces (produces) :** `/phone ombre qui <pseudo>` (nom, UUID, téléphone, date du choix), `/phone ombre canal
<nom> [n]` (messages avec auteur réel), `/phone ombre retirer <message>`, `/phone ombre bannir <pseudo>
<heures|toujours>`, `/phone ombre fermer <canal>`, `/phone ombre journal [n]` ; chaque consultation de l'équipe est
elle-même notée au journal de modération (qui a regardé quoi).

**Étapes :** GameTests de droit : maire, policier en service, `FakePlayer` de l'équipe : refusés ; niveau 2 : accepté.
Garde de l'anonymat (paquets réels, après la tâche 8 pour la partie paquets ; la tâche 5 écrit d'abord la partie
service et la complète en tâche 8) : pour un auteur A et un lecteur B sans droits, les octets de chaque paquet reçu
par B (état de canal, accusé d'envoi, réponse au pseudo, notification) ne contiennent ni l'UUID de A (texte et 16
octets), ni son nom, ni le `phone_id` ; l'arbre de commandes de B ne contient pas `ombre` (F4) ; la pile du téléphone
de A vue par B n'a que `energy`. Journal du serveur relu après un passage : aucun pseudo, nom de canal ni texte.
Mutations vues rouges : pseudo remplacé par le nom dans la vue ; commande sans `requires`.
**Estimation :** 2 à 4 h.

### Task 6: App Store côté serveur : catalogue, achat, installation

**Files :**
- Create : `phone/store/StoreApp.java` (énumération des applis connues du code, avec clé de langue et icône),
  `phone/store/StoreCatalog.java` (`SavedData` : appli → publiée, prix en cuivres), `phone/store/PhoneApps.java`
  (`SavedData` : applis installées et achats notés par `phone_id`), `phone/store/StoreService.java`,
  `phone/store/StoreCommands.java`
- Modify : `MoneySink` (`APP_STORE`, clé de langue, `/eco stats`), `EconomyLedger` (genre `store.purchase`),
  `PhoneCommands` (`/phone store …` niveau 2 ; `/phone reset` efface les applis du téléphone), langues
- Test : `StoreCatalogTest`, `PhoneAppsTest` ; GameTests `AppStoreGameTests` (lots `telephone_store_a`, `_b`,
  `telephone_store_argent` à lui seul : il lit le registre global)

**Interfaces (produces) :**
- `StoreService.catalogue(ServerPlayer, int session) : List<StoreView>` (appli, prix, `installed`, `owned`) ;
  `buy(ServerPlayer, int session, String appId, long expectedPrice) : Buy { INSTALLED, ALREADY, UNKNOWN, PRICE_CHANGED,
  NOT_ENOUGH, NO_ROOM_FOR_CHANGE, NO_NETWORK, TOO_FAST }` ; `UNKNOWN` couvre hors catalogue, non publiée, retirée et
  identifiant mal formé, avec la même réponse ; vérifications dans cet ordre, **paiement et installation dans le même
  appel** sur le fil du serveur, après toutes les vérifications ; réinstaller une appli déjà payée sur ce téléphone
  est gratuit (`owned`).
- `uninstall(ServerPlayer, int session, String appId)` ; `PhoneApps.installed(UUID phoneId) : Set<StoreApp>` (lu par
  la page, le repli et chaque geste des applis de la tâche 7).

**Étapes :** JUnit (catalogue : prix bornés, appli inconnue ignorée au chargement, NBT corrompu). GameTests : achat
payé par l'inventaire puis par une bourse, monnaie rendue ; `NOT_ENOUGH` ne retire rien ; inventaire plein pour la
monnaie : refus, rien retiré ; deux paquets d'achat dans le même tic : un seul paiement (F7) ; deux copies du même
téléphone : la seconde voit l'appli, aucun second paiement ; prix changé : refus ; appli retirée du catalogue après
achat : reste installée ; identifiant inconnu : `UNKNOWN`, rien écrit ; sans réseau : refus avant paiement ; registre :
ligne et total du puits relus. Mutations vues rouges : paiement avant la vérification `ALREADY` ; contrôle du prix
attendu retiré.
**Estimation :** 3 à 5 h.

### Task 7: Annonces, Carte et Notes côté serveur

**Files :**
- Create : `phone/apps/AdsBook.java` + `AdsService.java` (petites annonces, modération `/phone annonces journal|retirer`),
  `phone/apps/MapMemory.java` (`SavedData` : antennes captées par `phone_id`, 256 au plus, notées par le relevé du signal
  existant) + `MapService.java`, `phone/apps/NotesBook.java` + `NotesService.java`
- Modify : relevé du signal (`PhoneService` ou `NetworkStatus` : noter l'antenne captée, sans travail en plus quand elle
  est déjà connue), `PhoneCommands` (`/phone reset` efface notes et carte), langues
- Test : `AdsBookTest`, `MapMemoryTest`, `NotesBookTest` ; GameTests `ApplisGameTests` (lots `telephone_applis_a`, `_b`)

**Interfaces (produces) :** chaque geste commence par `PhoneApps.installed(phoneId).contains(app)` (sinon réponse
« inconnue ») puis `SocialGate` (réseau pour Annonces, état de la Carte rafraîchi seulement avec réseau, Notes sans
réseau). `AdsService.post|list|delete|contact` ; `MapService.view` (antennes connues : position, portée, opérateur, en
service si réseau ; position du joueur) ; `NotesService.list|save|delete`.

**Étapes :** JUnit (bornes, expiration des annonces à 7 jours, mémoire de carte bornée, NBT corrompu, `toString` sans
texte). GameTests : geste d'une appli non installée refusé (les trois) ; annonces : plafond de 3 actives, expiration,
retrait par l'équipe, « Contacter » ne donne le numéro que si l'auteur l'a joint ; carte : une antenne captée est notée
une fois, une antenne jamais captée n'apparaît pas, la carte d'un autre téléphone ne la voit pas ; notes : liées au
téléphone (deux copies les partagent, une autre carte SIM ne change rien), `/phone reset` les efface. Mutation vue
rouge : `installed` non vérifié pour Notes.
**Estimation :** 4 à 6 h.

### Task 8: Paquets et protocole 16

**Files :**
- Create : `phone/echo/PhoneEchoActionPacket.java` (39, client → serveur : `PAGE`, `POST`, `LIKE`, `UNLIKE`, `DELETE`),
  `phone/echo/PhoneEchoStatePacket.java` (40 : page, issue d'un geste, publication retirée, pastille de mentions),
  `phone/shadow/PhoneShadowActionPacket.java` (41 : `PSEUDO`, `JOIN`, `LEAVE`, `OPEN`, `SEND`),
  `phone/shadow/PhoneShadowStatePacket.java` (42 : accueil (canaux rejoints), canal, issue, pastille),
  `phone/store/PhoneStoreActionPacket.java` (43 : `CATALOGUE`, `BUY`, `UNINSTALL`, puis gestes d'appli `ADS_*`,
  `MAP`, `NOTES_*`), `phone/store/PhoneStoreStatePacket.java` (44)
- Modify : `BenchNetwork` (ids 39 à 44, protocole `"16"`), GameTest du refus de protocole (client en 15 refusé),
  `PhoneStatePacket` ou vue d'accueil (applis installées du téléphone de la session), `PhoneWebScreen`/`PhoneClient`
  (réception), `PhoneMediaUploadPacket`/`PhoneMediaStatePacket` (drapeau `thumb` au geste `FETCH` et à la réponse : la
  vignette d'Écho passe par le chemin de lecture du T4 ; ce champ ajouté tombe dans la même montée 16)
- Test : `PhoneEchoPacketsTest`, `PhoneShadowPacketsTest`, `PhoneStorePacketsTest` (aller-retour, bornes à la
  construction, `toString` masqué) ; GameTests `PaquetsT5GameTests` (lot `telephone_t5_paquets`) par l'encodage réel

**Étapes :** bornes de chaque liste et de chaque texte à la construction (F1) ; envoi par `JoueurDeTest.envoyerVanille`
de chaque geste, y compris hors bornes (refusé à la lecture, rien écrit) ; client en 15 refusé ; complète la garde de
l'anonymat de la tâche 5 (octets des paquets 42). Mutation vue rouge : borne de la page d'Écho retirée à la
construction.
**Estimation :** 3 à 5 h.

### Task 9: Banc à deux clients : commandes et drapeaux du lot

**Files :**
- Modify : `src/devcontent/.../E2eTelephoneServeur.java` (`e2etel duo pieces <nom> <cuivres>`, `horloge` : réutiliser `e2etresor horloge <minutes>` existante (F2), aucune commande ajoutée,
  `store <appli> <prix>`, `echo <nom> …` (relevés : nombre de publications, « j'aime », mentions, sans texte au
  journal), `ombre <nom> …` (relevés côté serveur : pseudo de ce téléphone, canaux, nombre de messages)),
  `TelephoneShots` (modes `duo-echo`, `duo-ombre`, `duo-store` vides au départ, rôles a et b, `TelephoneBilan.attendues`
  complété dans le même travail : leçon du 2026-12-02), `tools/minecraft/deux-clients.ps1` (rien si `-Mode` suffit),
  `docs/verifications/deux-clients.md` (paramètres ajoutés)

**Étapes :** un passage du banc avec les trois modes vides (connexion, drapeaux, bilan) pour prouver la plomberie
avant les pages. Verrou : procédure du `CLAUDE.md` global (donnée au sous-agent).
**Estimation :** 2 à 3 h.

### Task 10: Appli Écho (page), preuve par le banc à deux clients

**Files :**
- Modify : `html/phone/index.html`, `phone.js`, `phone.css` (icône, fil « Pour toi / Mentions / Moi », rédaction,
  choix d'une photo de la galerie, badge vérifié, « j'aime », suppression de sa publication, interrupteur « Publier
  comme Mairie » montré au seul ayant droit, « Pas de réseau ») ; `paintChrome` ; appli Photos (« Publier sur Écho »
  depuis la visionneuse) ; `phone/client/EchoBridgeMessages.java` (create, messages de la page relus) ;
  `PhoneWebScreen` (vignettes en `data:` à la demande, visibles seulement)
- Test : `EchoBridgeMessagesTest`, `EchoPageTest` (banc Edge sans fenêtre, copie sans CSP, 390 × 844, touchers par
  `elementFromPoint` : leçons des 2026-11-27) ; mode `duo-echo` du banc

**Étapes :** page vérifiée hors jeu (chaque état capturé et regardé, y compris un texte `<img onerror>` affiché tel
quel). Banc à deux clients, mode `duo-echo` : a publie un texte, b le voit ; a publie avec une photo, b voit la
vignette puis l'image entière ; b mentionne a, pastille et onglet « Mentions » chez a ; b aime, compte 1 chez a ;
mode avion de a : « Pas de réseau », publier refusé ; l'équipe retire la publication de a (console) : disparue chez b
dans le relevé suivant, avis chez a ; a publie comme « Mairie » (a mis maire par la console) : badge chez b. Images
regardées, en français.
**Estimation :** 4 à 6 h.

### Task 11: Appli Ombre (page), preuve par le banc à deux clients

**Files :**
- Modify : page (icône sombre, premier lancement « Choisis ton pseudo », accueil des canaux rejoints, champ
  « Rejoindre un canal », fil du canal, quitter), `paintChrome`, `phone/client/ShadowBridgeMessages.java`
- Test : `ShadowBridgeMessagesTest`, `OmbrePageTest` (banc Edge) ; mode `duo-ombre`

**Étapes :** page hors jeu (états capturés). Banc, mode `duo-ombre` : a choisit « Corbeau », b essaie « corbeau »
(« pas disponible ») puis le nom de a (« pas disponible ») puis « Hibou » ; a rejoint « quai-nord », écrit ; b rejoint
« Quai-Nord » et lit « Corbeau » (jamais « Robin » : texte de la page relu **et** octets reçus relevés par le client
b) ; b rejoint « quai-nor » : canal vide ; horloge avancée de 24 h (console) : messages partis chez les deux ;
`/phone ombre qui Corbeau` chez l'équipe donne Robin. Images regardées.
**Estimation :** 3 à 5 h.

### Task 12: App Store, Annonces, Carte, Notes (page), preuve par le banc à deux clients

**Files :**
- Modify : page (App Store : liste, prix en coupures, « Obtenir », barre d'une seconde, « Ouvrir » ; icônes
  installées sur l'accueil seulement si le serveur les dit installées ; Annonces : liste, publier, « Contacter » ;
  Carte : dessin des antennes connues et de leur portée, nord en haut ; Notes : liste, éditeur), `paintChrome`,
  `phone/client/StoreBridgeMessages.java`
- Test : `StoreBridgeMessagesTest`, `StorePageTest` (banc Edge) ; mode `duo-store`

**Étapes :** page hors jeu. Banc, mode `duo-store` : l'équipe publie Notes à 50 cuivres (console) ; a reçoit 100
cuivres ; a touche « Obtenir » deux fois de suite : une seule ligne au registre, 50 cuivres retirés, Notes sur
l'accueil ; b sans pièces : « Pas assez de pièces », rien retiré ; prix changé par la console entre l'affichage et
l'achat chez b : « Le prix a changé » ; mode avion : téléchargement refusé ; a écrit une note, la relit après
reconnexion ; Annonces : a publie avec son numéro, b « Contacter » ouvre Messages vers a ; Carte : b, qui a capté
l'antenne du banc, la voit. Images regardées.
**Estimation :** 4 à 6 h.

### Task 13: Repli sans MCEF (les six applis)

**Files :**
- Create : `phone/client/PhoneFallbackEcho.java`, `PhoneFallbackShadow.java`, `PhoneFallbackStore.java` (App Store et
  les trois applis, une classe chacune si elle dépasse 400 lignes)
- Modify : `PhoneFallbackScreen` (icônes d'après les applis installées), langues
- Test : `PhoneFallbackEchoTest`, `PhoneFallbackShadowTest`, `PhoneFallbackStoreTest` ; essais réels `TelephoneShots`
  modes `echo-repli`, `ombre-repli`, `store-repli` (un client, monde solo)

**Étapes :** mêmes gestes que la page, par les widgets ; à 320 × 240 et à l'échelle 4 (leçons des 2026-11-20 et
2026-11-25 : barre de défilement dans la marge, plancher d'échelle 0,75, « … » sur les données libres seulement) ;
caractères selon F8 ; vignette d'Écho en `DynamicTexture` libérée à la fermeture ; captures regardées en français.
**Estimation :** 4 à 6 h.

### Task 14: Bout en bout sur serveur dédié avec le pack

**Files :**
- Modify : `src/devcontent/.../E2eTelephone.java` (étape `ecosysteme()` après celle des photos),
  `E2eTelephoneServeur` (commandes de console `e2etel echo|ombre|store …`, développement seulement)

**Étapes :** avant d'écrire l'étape, lister ce que les étapes voisines relisent à la relance et les étapes qui
déplacent `EconomyClock` (leçons des 2026-11-15 et 2026-11-19) : l'avance de 24 h d'Ombre ne doit pas faire tomber
de minuit imprévu pour les autres étapes ; sinon Ombre se vérifie à la relance par l'horloge déjà décalée
(`-Pe2eHorloge` lue dans `run-e2e/e2e-tresor.txt`, leçon du 2026-12-02). Joueurs simulés, vrais paquets : publication
avec photo et vignette, mention, retrait ; pseudo, canal, message ; achat payé (registre relu sur l'état lu juste avant
le geste, leçon du 2026-11-18), monnaie rendue, deux achats dans le même tic ; le client réel (`runE2eClient`) ouvre
Écho et l'App Store par la page. Relance : publications, pseudos, achats, notes relus ; messages d'Ombre de plus de
24 h effacés. Passages : étape seule (monde neuf) + relance, puis passage complet + relance. Résultats copiés tels
quels dans `docs/verifications/lot-t5.md`.
**Estimation :** 3 à 5 h.

### Task 15: Vérification, wiki, liste d'essais (sans export)

**Files :**
- Modify : `docs/verifications/lot-t5.md`, `docs/a-tester-par-killian.md` (section « Écho, Ombre, App Store (lot T5) »
  en deux colonnes : **prouvé par le banc automatique** (passage, image) / **reste à l'œil** : pack avec Embeddium et
  Oculus, vraie lecture de l'anonymat en RP à trois joueurs, ressenti des listes longues, mini PC), `wiki/data/telephone.json`
  (articles « Écho », « Ombre », « App Store » et une section par appli ; retrait des entrées `planned` 98, 99, 100 ;
  notes « Pour le staff » : commandes, journaux, plafonds, ce que l'équipe voit et ce que personne d'autre ne voit),
  `wiki/tools/visuels.json`, scènes de l'atelier (seulement celles du lot), `tasks/todo.md`,
  `.superpowers/sdd/2026-12-03-lot-t5-ecosysteme/questions.md` (réponses reçues)

**Étapes :** JUnit complet avec `--rerun` (ligne `> Task :test` sans `UP-TO-DATE`, leçon du 2026-12-02) ; GameTests
complets sans puis avec le pack ; le banc à deux clients rejoué en entier (trois modes du lot + `duo` du T4, pour la
non-régression) ; wiki selon `docs/wiki-instructions.md` **en entier** (captures neuves avec `--args=--username=Robin`,
chaque affirmation relue dans le code, `check_wiki`, `shoot_wiki`, relecture par un autre agent en lecture seule avant
de pousser, deux relecteurs si plus de dix articles touchés). **Pas d'export de jar** : la liste d'essais dit que le
jar attend l'accord de Killian. Ce qui ne se montre pas sans trois vrais joueurs (piège en RP, voix) se dit sans image
fabriquée.
**Estimation :** 4 à 6 h.

## Estimation totale

| Tâche | Heures d'agent (bas–haut) |
|---|---|
| 0 Preuves préalables | 2–4 |
| 1 Socle commun | 2–3 |
| 2 Écho serveur | 4–6 |
| 3 Écho modération | 2–3 |
| 4 Ombre serveur | 4–6 |
| 5 Ombre modération et anonymat | 2–4 |
| 6 App Store serveur | 3–5 |
| 7 Annonces, Carte, Notes serveur | 4–6 |
| 8 Paquets, protocole 16 | 3–5 |
| 9 Banc à deux clients du lot | 2–3 |
| 10 Page Écho | 4–6 |
| 11 Page Ombre | 3–5 |
| 12 Pages App Store et applis | 4–6 |
| 13 Repli | 4–6 |
| 14 Bout en bout avec le pack | 3–5 |
| 15 Vérification, wiki, essais | 4–6 |
| **Total** | **50–79 h** |

Les fourchettes ne comptent pas l'attente du verrou Minecraft (autres sessions) ni les tours de revue ; les lots T3 et
T4 ont dépassé leur estimation haute dès qu'un essai réel a révélé un défaut de banc.

## Ce qui reste hors de ce lot

- Abonnement (92, lot T6), annonces automatiques et appli Mairie (108, 109, lot M4 du maire ; T5 laisse
  `EchoService.publishOfficial` et l'identifiant `StoreApp.MAIRIE` réservé).
- Réponses en fil et partage de publications sur Écho, messages privés sur Ombre, images sur Ombre (hors cahier).
