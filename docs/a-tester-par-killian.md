# À tester par Killian

Liste tenue à jour au fil du développement. Chaque ligne dit quoi faire, ce qu'on doit voir, et ce qui n'a pas pu être
prouvé sans toi. Coche quand c'est vu. Dernière mise à jour : 13/12/2026.

**Banc automatique** : `tools/minecraft/deux-clients.ps1` lance un serveur dédié et deux vrais clients (sans le pack) et rejoue
les essais à deux ; ce qu'il prouve est coché « vu par le banc automatique le 03/12/2026 », avec ce qui reste à ton œil. Détail : `docs/verifications/deux-clients.md`.

**Jars** : `export/2026-12-01-messages/` (`client/` : mod + earlywindow ; `serveur/` : mod), protocole **14**, code `208982e`.
Client et serveur se mettent à jour **ensemble** (un client du 13 est refusé). Les jars du 01/12 (`export/2026-12-01/`) sont au protocole 13,
sans les messages. Le détail (sha1, ce qui change, ce qui est vérifié ou non) est dans `export/2026-12-01-messages/LISEZ-MOI.md`.

## Déjà livrés, jamais essayés dans ton jeu (jar du 01/12)

- [x] **Parler téléphone ouvert** (vu par Killian le 02/12/2026 : « le test vocal avec le téléphone marche ») : avec ta touche de voice chat « push to talk » sur le clavier (pas la souris), ouvre le
  téléphone et parle : ton interlocuteur doit t'entendre (touche pas avalée par le téléphone).
- [ ] **SIM en créatif** : prends une carte SIM dans l'onglet créatif ou clique-la dans l'inventaire créatif : elle doit
  rester valide et utilisable (le jeton n'est pas perdu).
- [ ] **Face ID** : active-le dans Réglages ; téléphone ouvert, il doit s'ouvrir sans code ; visage couvert (casque, citrouille)
  doit refuser et demander le code.
- [ ] **Partager son numéro** (AirDrop) à deux joueurs : l'autre reçoit une demande, clique « Accepter » : le contact
  apparaît ; refus ou 60 s écoulées : rien.
- [ ] **Écran de chargement animé** avec le launcher 0.2.8 (fenêtre Forge) : l'écran animé doit apparaître dès le début.
- [ ] **Panneau Reggadium réactivé** avec le nouveau jar : plus de micro-freezes (le correctif de compatibilité est dans le mod).
- [ ] **Pavé numérique** dans « Nouveau contact » : écrit les chiffres dans le champ Numéro.

## Messages (lot T3) : dans les jars du 01/12 « messages »

- [x] (vu par le banc automatique le 03/12/2026 : barre d'action, son joué par le client, pastille, bandeau, entre deux vrais clients) Écrire à un second joueur (deux vrais joueurs, deux opérateurs ou le même) : le message arrive, pastille de non lus
  sur l'icône, bandeau dans la page ou barre d'action « Message de … » + son si l'écran est fermé.
- [x] (vu par le banc automatique le 03/12/2026 : la bulle à trois points animés, sans texte « X écrit… ») « X écrit… » apparaît chez l'autre pendant la saisie.
- [x] (vu par le banc automatique le 03/12/2026, en mode avion ; antenne coupée non rejouée) Couper l'antenne ou passer en mode avion : le message part en bulle rouge « Non distribué » ; rétablis, « Renvoyer » : il repart.
- [x] (vu par le banc automatique le 03/12/2026) Écrire à un joueur hors ligne : le message l'attend à sa reconnexion.
- [x] (vu par le banc automatique le 03/12/2026) Supprimer une conversation (confirmation) : seule ta carte la perd.
- [ ] Repli sans MCEF : même chose en interface Minecraft ; « Nouveau » offre le numéro **et** la liste des contacts du carnet
  (clic sur un contact = son fil ; molette si plus de contacts que de place). Pas encore vu en vrai client (code du 02/12).
- [ ] Repli sans MCEF, Réglages : ligne « Face ID : oui/non ». Couper = un clic. Activer = tape d'abord le code actuel dans le champ
  « code actuel », puis clique la ligne (sans code : « Code actuel requis pour Face ID. »). Pas encore vu en vrai client.
- [ ] Casser le tableau de la mairie (ou le trésor) en ingénieur **sans** l'outil de maintenance : le refus nomme maintenant l'outil.
- [ ] Registre du trésor (`/treasury`, onglet du tableau) : « taxe sur l'électricité » et « taxe sur la vente à un étal » s'écrivent avec leurs accents.
- [x] **Décision prise le 03/12/2026 : on laisse tel quel** : un numéro existant hors ligne reçoit le message, un numéro inconnu donne « non distribué » : on
  peut deviner qu'un numéro existe. À laisser ou à rendre indiscernable ?

## Appels et urgences (lot T3, déjà dans les jars du 27/11 et du 28/11)

- [ ] Appel à deux vrais joueurs avec de vrais micros (la voix passe : vu par Killian le 02/12/2026 ; reste à voir) : haut-parleur à 8 blocs, grésillement à une barre.
- [ ] 17 et 15 : le policier ou le médecin connecté sonne et reçoit la position.
- [ ] Couper l'antenne de l'autre en plein appel : l'appel s'arrête avec un message ; rétablir et rappeler.

## Photos et FaceTime (lot T4) : code du 02/12, pas encore dans un jar

Protocole **15** : client et serveur se mettent à jour **ensemble** (un client en 14 est refusé). Tout est prouvé en développement
(JUnit, GameTests, essais réels d'**un** client avec des correspondants simulés, bout en bout sur serveur dédié avec le pack entre joueurs
simulés). Deux vrais joueurs : vu par le banc automatique le 03/12/2026 ([banc à deux clients](verifications/deux-clients.md)), sans le pack. **Jamais** vu : la vraie voix, la vraie skin signée d'un autre joueur (hors ligne : skin par défaut, mais la même dans le cadre que dans le monde), Embeddium, Oculus ni shaders, le mini PC, ta souris.
Détail et preuves : `docs/verifications/lot-t4.md`. Les essais sont dans l'ordre où il vaut mieux les faire (seul d'abord, puis à deux).

### A. Seul, avec le pack (Embeddium, Oculus) : l'appareil photo

- [ ] (vu par le banc automatique le 03/12/2026 **sans le pack** : tout ce qui suit est vu ; reste à toi : avec Embeddium/Oculus, et ta souris) **A1. Viseur.** Téléphone en main, déverrouillé, icône « Appareil photo » : l'écran se ferme, le monde est plein écran **sans main, sans barre
  d'objets, sans viseur du jeu** ; cadre blanc (quatre coins), petit réticule, point rouge « PHOTO », déclencheur rond, aide en bas. Tu marches et tu vises à la souris.
- [ ] (vu par le banc automatique le 03/12/2026 **sans shaders** : photo sans main, interface ni cadre ; reste à toi : avec shaders) **A2. Photo, sans shaders puis avec.** Clic gauche : flash, « Envoi… », « Photo enregistrée ». La photo (Photos, ouvre-la) ne contient **ni main, ni
  interface, ni cadre**, et rien n'est cassé par le clic. **C'est le point que je n'ai pas pu lancer** : la capture lit l'image du monde juste avant la
  main ; si Oculus la change, la photo peut sortir noire, sans ombres, ou avec la main. Dis ce que tu vois, avec et sans shaders.
- [x] (vu par le banc automatique le 03/12/2026 ; reste à toi : le cadrage à l'œil) **A3. Selfie.** Clic droit : « SELFIE », la caméra passe devant toi ; clic gauche prend la photo (on te voit de face, sans interface) ; clic droit
  revient en photo. L'aperçu est ce qui part.
- [x] (vu par le banc automatique le 03/12/2026 ; non rejoué : le viseur oublié 5 minutes) **A4. Sorties.** Échap : retour au téléphone (accueil). Ouvrir l'inventaire ou le chat ferme viseur **et** téléphone. Poser le téléphone ou changer
  de case : « Le téléphone n'est plus en main : écran fermé. » Viseur oublié plus de 5 minutes : « Le viseur est resté ouvert trop longtemps ».
- [x] (vu par le banc automatique le 03/12/2026 : 2,00 FE/t mesurés ; batterie à 0 ferme le viseur) **A5. Batterie.** Le viseur dépense 2 FE par tic (comme l'écran). Batterie vide : plus d'appareil photo.
- [x] (vu par le banc automatique le 03/12/2026 : la 7e prise de la minute dit « Attends un peu » ; non rejoué : « Mémoire pleine » à 60 ; reste à toi : ta souris pendant la prise) **A6. Vitesse et mémoire.** 7 photos en une minute : la septième dit « Attends un peu » ; 60 photos gardées : « Mémoire pleine ». Surveille si ta
  souris bouge pendant la prise (elle ne doit pas).
- [x] (vu par le banc automatique le 03/12/2026 : grille, « Selfie », visionneuse, corbeille confirmée ; non rejoué : 20 photos et plus, deux copies du même téléphone) **A7. Photos.** Grille (récente en premier, « Selfie » sur les selfies), photo en grand avec la date, corbeille avec confirmation (retire de
  **ce téléphone** ; la photo vit encore tant qu'un message la cite). Défilement à 20 photos et plus. Deux copies du même téléphone (créatif) : même galerie.
- [ ] **A8. Repli sans MCEF**, plus petite fenêtre (320 x 240 d'interface) et grande échelle : « Appareil photo », « Photos » (une à la fois :
  Précédente, Suivante, Supprimer puis Confirmer, Retour), flèches du clavier. Jamais vu en vrai client à ces tailles.

### B. À deux joueurs : partager une photo

- [x] (vu par le banc automatique le 03/12/2026 ; « Annuler » non rejoué) **B1. Partager.** Photos, photo en grand, « Partager », choisis une conversation (ou le crayon, un numéro, un contact) : la photo part, elle est dans la
  bulle. « Annuler » : rien ne part.
- [x] (vu par le banc automatique le 03/12/2026) **B2. Reçue.** L'autre voit l'image dans la bulle (avec ta légende), « Photo » dans la liste, et la voit sans l'avoir dans sa galerie.
- [x] (vu par le banc automatique le 03/12/2026 ; non rejoué : galerie pleine à 200) **B3. Enregistrer.** « Enregistrer » sous une photo reçue : « Photo enregistrée », la mention devient « Enregistrée ». Pas de quota de plus pour lui.
  Galerie pleine (200) : « Galerie pleine ».
- [x] (vu par le banc automatique le 03/12/2026 : livrée au renvoi, pas de doublon chez l'autre) **B4. Sans réseau.** Mode avion chez l'expéditeur : « Non distribué » avec la photo ; réseau revenu, « Renvoyer » la livre sans doublon.
- [ ] **B5. Énergie et frein.** Un message avec photo coûte **400 FE** à chaque antenne du trajet (100 pour un texte) ; les photos comptent dans les 20 messages
  par minute.
- [x] (vu par le banc automatique le 03/12/2026 : retirer, voir, journal ; non vérifiable au banc : le message à l'auteur « sans ton nom », l'auteur étant le membre de l'équipe) **B6. Équipe.** `/phone photos de <joueur>` puis `/phone photos retirer <id>` : chez les deux, la bulle dit « Photo retirée » (page) ou « [Photo retirée] »
  (repli), « Enregistrer » disparaît, l'auteur reçoit un message sans ton nom et retrouve sa place au quota. `/phone photos voir <id>` ouvre la photo chez
  toi (bouton « Fermer ») ; `/phone photos journal` donne auteur et taille de chaque envoi.
- [ ] **B7. Durée de vie.** Supprimer une photo de sa galerie ne la retire pas des messages ; elle disparaît du serveur quand plus aucune galerie ni aucun fil ne
  la cite (balayage à minuit ; une photo de moins de 5 minutes reste).

### C. À deux joueurs : FaceTime

- [x] (vu par le banc automatique le 03/12/2026 ; non rejoué : téléphone verrouillé, 17 / 15) **C1. Bouton Caméra.** Pendant un appel décroché : « Silence », « Haut-parleur », « Caméra » (blanc quand ta caméra est allumée, grisé téléphone verrouillé).
  Allume : l'autre te voit, pas l'inverse ; ton écran dit « La caméra de X est coupée » avec ta vignette en bas à droite du cadre. Pendant la sonnerie, le bouton ne change rien ; au 17 / 15, pas de FaceTime.
- [ ] (vu par le banc automatique le 03/12/2026 : le personnage de l'autre, la même skin que dans le monde (par défaut, hors ligne), tête qui suit, anneau avec une parole simulée, pas de nom ; reste à toi : sa vraie skin, Quick-Skin, une vraie voix) **C2. Le personnage de l'autre.** Quand il allume la sienne, son personnage apparaît (**sa vraie skin**, large ou fine : jamais vu, le profil de skin ne se
  télécharge qu'avec une vraie session Mojang), tête et regard comme les siens ; un anneau vert pulse quand il parle. Le nom ne doit pas flotter au-dessus de
  sa tête. Regarde si Quick-Skin change quelque chose.
- [x] (vu par le banc automatique le 03/12/2026 ; repli non rejoué) **C3. Depuis un contact.** Téléphone, Contacts, icône caméra bleue à côté de « i » : appel en FaceTime (ta caméra s'allume au décroché) ; refus : rien ne reste.
  Au repli : le numéro tapé, puis « FaceTime ».
- [x] (vu par le banc automatique le 03/12/2026 : 24 / 24 / 9 / 0 FE/t à l'antenne, batterie 4 puis 2 FE/t) **C4. Énergie.** Sur l'écran d'une antenne du trajet : **9** FE/t en appel, **24** dès qu'une caméra est allumée (même si les deux le sont, c'est 24 **au lieu
  de** 9, pas en plus), 9 quand les deux sont coupées, zéro au raccroché. Batterie : 4 FE/t au lieu de 2, écran ouvert ou fermé.
- [ ] **C5. Fluidité.** Une minute en FaceTime avec le pack (et shaders si tu en utilises) : le jeu reste-t-il fluide ? Le scénario mesuré n'a pas ces mods de rendu.
- [ ] (vu par le banc automatique le 03/12/2026 pour le raccroché et le refus ; reste : partir, mourir, dimension, zone) **C6. Fin d'appel.** Raccrocher, partir, mourir, changer de dimension, sortir de la zone : la consommation de l'antenne redevient normale dans la seconde,
  le cadre disparaît.
- [ ] **C7. Repli sans MCEF.** Mêmes gestes ; à 320 x 240 le cadre est petit (environ 50 pixels de haut) : lisible ou non ?

### D. Décisions du lot T4 (`.superpowers/sdd/2026-12-02-lot-t4-photos-facetime/questions.md`)

Rien à décider ici : le 02/12 tu as répondu « oui » aux 19 questions (sauf la 4, remplacée par les photos à la taille de l'écran), et la 19 est tranchée
le 03/12. Gardées pour mémoire.

- [x] **1. Viseur plein écran** (l'écran du téléphone se ferme, on vise à la souris) et **2. selfie à la troisième personne** : d'accord ? Ce sont les gestes de A1 et A3.
- [x] **5. Quotas** : 60 photos gardées par joueur, 3 000 sur le serveur, 6 par minute, 200 dans une galerie. Réglables (`photosPerPlayer`, `photosServerMax`,
  `photosPerMinute`, `galleryMax`).
- [x] **12. FaceTime, une caméra par côté** : chacun allume la sienne, on ne voit l'autre que s'il a allumé la sienne.
- [x] **18. Protocole 15** : tous les joueurs doivent mettre à jour en même temps que le serveur.
- [x] **19. Sauvegarde des photos** (décision du 03/12/2026 : plafonds gardés tels quels, ~3 Gio au pire) : elles vivent sur le disque du serveur de jeu. **Depuis la tâche 12 (photos à la taille de l'écran du joueur, décision du 02/12), l'ancien chiffre « environ 190 Mio au pire (3 000 x 64 Kio) » est faux** : le plafond d'une photo est maintenant 1 Mio (`photoMaxBytes` 1 048 576) et les quotas en nombre n'ont pas changé, donc au pire **60 Mio par joueur** (60 x 1 Mio) et **environ 3 Gio pour le serveur** (3 000 x 1 Mio). En pratique une photo de 1080p mesurée fait 0,3 à 0,5 Mio (1280 x 720 : 0,17 à 0,27 Mio), soit environ 0,9 à 1,5 Gio pour 3 000 photos (estimation à partir de ces mesures) ; le 4K n'est pas mesuré (estimé : 1 Mio, qualité baissée pour tenir). Acceptable pour la production, et faut-il
  les sauvegarder à part ? (recommandé : oui, sans sauvegarde à part, comme le monde)

## Écho, Ombre, App Store (lot T5) : code des 03 et 04/12, pas encore dans un jar

Protocole **16** (il remplace le 15 de la section T4) : client et serveur se mettent à jour **ensemble**. Aucun jar ne contient ce lot : les essais
« à toi » attendent un export. Détail : [vérification](verifications/lot-t5.md), [banc à deux clients](verifications/deux-clients.md).

Pour commencer : le catalogue de l'App Store est **vide** au départ. En opérateur (niveau 2) : `/phone store publier notes 50`, puis de même
`annonces` et `carte` (prix en cuivres).

### A. Prouvé par le banc automatique (rien à refaire)

Deux vrais clients, serveur dédié **sans le pack**, page MCEF, vrais clics et vraies touches. Images dans `art/films/` (dossier non suivi par Git).

- [x] **Écho** (`duo-echo`, passage `03-233723`) : publier un texte, puis une photo depuis Photos ; vignette puis image entière chez l'autre ;
  mention et pastilles ; « j'aime » ; refus « Pas de réseau » en mode avion ; retrait par la console (disparue chez l'autre, avis à l'auteur) ;
  « Publier comme Mairie » par le maire sans droits d'équipe, badge vérifié chez l'autre. Image : `t5-echo/e10-b-jaime.png`.
- [x] **Ombre** (`duo-ombre`, `04-014553`) : pseudo ; « corbeau » déjà pris et le nom de l'autre joueur refusés ; « Quai-Nord » = « quai-nord » ; message et
  réponse ; pastille puis point sur le canal ; quitter ; effacement à 24 h (horloge avancée) ; `/phone ombre qui` nomme l'auteur. Chez l'autre, ni nom
  ni identifiant de l'auteur dans la page ni dans les 21 paquets d'Ombre reçus (la liste des joueurs du jeu, elle, porte les noms). Image : `t5-ombre/o08-b-lit-corbeau.png`.
- [x] **App Store, Notes, Annonces, Carte** (`duo-store`, `04-032144`) : « Pas assez de pièces. », « Le prix a changé. », refus en mode avion ; double toucher sur
  « Obtenir » = un seul achat, pièces détruites ; note de deux lignes relue après reconnexion ; annonce avec numéro vue par l'autre, « Contacter » ouvre
  Messages et le message arrive ; carte avec une antenne « En service » puis « État inconnu » sans réseau. Images : `t5-store/s16-b-annonce.png`, `t5-store/s21-b-carte.png`.

**Vu en jeu avec un seul client** (monde solo, **avec le pack**, **sans MCEF**, taille normale, 320 x 240 et échelle 4 ; images dans `run/`) :

- [x] **Repli App Store et applis** (`store-repli`, `04-044538`, `run/frames-t5-store-repli2/`) : installer les trois applis, tuiles à l'accueil ; note écrite,
  relue, supprimée ; annonce avec prix et numéro, « Contacter » ; carte ; mode avion.
- [x] **Repli Écho** (`echo-repli`, `04-044538`, `run/frames-t5-echo-repli2/`) : fil, mentions, « j'aime », publication avec photo, « Sur Écho » depuis Photos,
  vignette puis photo entière, suppression confirmée, refus en mode avion. « Publier comme Mairie » : interrupteur seulement montré.
- [x] **Repli Ombre** (`ombre-repli`, `04-042014`, `run/frames-t5-ombre-repli/`) : pseudo et refus, canaux, envoi, quitter, mode avion.

### B. Reste à essayer à l'œil

- [ ] **Avec le pack et MCEF** (Embeddium, Oculus) : les six applis dans la page, lisibilité, vignettes, ressenti des listes longues, fluidité, ta souris. Jamais vu ainsi.
- [ ] **Anonymat d'Ombre en vrai RP, à trois joueurs** : peut-on deviner qui écrit ? Et un tour sur le **mini PC**.
- [ ] **À deux vrais joueurs** : un tour d'Écho, d'Ombre et d'une annonce. Au repli, aucun essai à deux clients.
- [ ] **Écho** : supprimer sa publication dans la page, « Publications précédentes » (plus de 20). *Vus hors jeu dans la page ; précédentes au repli : JUnit seul.*
  Publier au nom de la Mairie et photo retirée par l'équipe, au repli : JUnit seul.
- [ ] **Ombre** : « Messages précédents » (plus de 100) dans la page ; message retiré, canal fermé, bannissement par l'équipe, vus depuis le téléphone ; « Pas de
  réseau » dans la page. *Vus hors jeu dans la page ; précédents joués en jeu au repli ; au repli, pastille, retrait et canal fermé : JUnit seul.*
- [ ] **App Store** : désinstaller puis réinstaller gratuitement ; appli retirée de la vente qui reste installée. *Vus hors jeu dans la page ou couverts par les tests ;
  en jeu, seule la désinstallation sans réseau au repli.*
- [ ] **Brouillon d'une note** : écrire, ranger le téléphone, le reprendre ; un second téléphone ne doit rien montrer. *Joué en jeu au repli ; dans la page, hors jeu
  seulement ; second téléphone : tests.*
- [ ] **Annonces et Carte** : « Les miennes » et retirer son annonce, « Annonces précédentes » (plus de 20), plusieurs antennes, antenne hors service, autre
  dimension. **Notes** dans la page : supprimer, note longue, sans réseau.
- [ ] **Commandes d'équipe** jamais vues avec un client (GameTests serveur) : `/phone echo journal|de|suspendre|lever` (le joueur connecté est prévenu, avec la
  durée), `/phone ombre canal|retirer|bannir|lever|fermer|journal`, `/phone store liste|retirer|journal`, `/phone annonces journal|retirer`.
- [ ] **Effacer son téléphone** (propriétaire) : notes et antennes de la carte effacées, applis installées et achats gardés. Pas vu en jeu.
- [ ] **« Partager mon numéro »** : la feuille ne se repeignait plus depuis T4, corrigé (`8bffef0`), pas revu en jeu.
- [ ] **Tes réponses** : `.superpowers/sdd/2026-12-03-lot-t5-ecosysteme/questions.md`. Tu as répondu le 03/12 sur la suspension, l'effacement et le prix des annonces
  (texte libre) ; pour le reste, la réponse recommandée est appliquée et attend ta confirmation ou ton refus (compte Écho = le joueur, pseudo
  d'Ombre définitif, équipe seule à lever l'anonymat, pièces détruites, pas de remboursement, chiffres des plafonds, protocole 16).

### C. Défauts connus, laissés

- Notes : « OK » puis le téléphone rangé dans la fraction de seconde qui précède la réponse du serveur : la note est enregistrée, mais son brouillon revient à la
  réouverture (« Abandonner » le jette ; « OK » sur une nouvelle note en ferait une seconde).
- Page, Écho et Ombre : un geste freiné par le serveur n'a pas de refus expliqué, seulement « Pas de réponse : réessaie. » après 4 s.

Corrigés le 04/12 après les relectures : magasin ouvert sans réseau (les applis installées se désinstallent) ; réseau perdu liste affichée (la ligne change
aussitôt) ; brouillon d'une note gardé quand on range le téléphone (en mémoire du jeu, effacé avec le téléphone) ; rond du fil de Messages sous l'îlot ; à
320 x 240, « Appareil photo », « Précédente » et « Enregistrer » entiers ; repli Écho, la vignette arrive seule ; repli Ombre, « Messages précédents » garde la
lecture. Au passage, un changement d'aspect : réseau perdu, seules les applis non installées se grisent (avant, toute la liste).

Corrigé le 05/12 : dans la page, la vignette de ta propre publication Écho avec photo arrive seule, sans « Actualiser »
(joué à deux clients). Une seconde ou deux de « Toucher pour voir la photo » ou « Chargement… » avant elle sont attendues.

Décidé le 04/12 (ce n'est pas un défaut) : Ombre refuse seulement le nom **exact** d'un joueur comme pseudo ; « Robineau » passe quand un joueur s'appelle
Robin, et le reste se règle en RP.

### D. Pas encore fait

- Tout le banc automatique du lot est rejoué (05/12) : 2151 JUnit, 1443 GameTests sans et avec le pack, quatre bancs à deux clients, wiki publié. Restent les
  essais « à toi » et l'export.

## Abonnement du téléphone (lot T6) : code des 05 et 06/12, pas encore dans un jar

Protocole **17** (il remplace le 16 de la section T5) : client et serveur se mettent à jour **ensemble**. Aucun jar ne contient ce lot : les essais
« à toi » attendent un export. Détail : [vérification](verifications/lot-t6.md), [banc à deux clients](verifications/deux-clients.md).

Ce que fait le lot : chaque minuit, une facture par carte SIM **à titulaire nommé** de l'opérateur, au tarif du jour qui se clôt ; prélevée comme
l'électricité (sur toi, puis ce qui t'attend, puis le coffre-fort ; tout ou rien) ; versée à la caisse de l'opérateur moins la **taxe téléphone**
(`/operator tax`, maire ou équipe, 0 à 20 %, au lendemain), qui va au trésor. Tes réponses du 04/12 sont appliquées : SIM sans nom prépayée,
cartes du fondateur gratuites, pas de facture un jour où le réseau n'a pas tourné, pas de bouton « Payer ».

### A. Prouvé par le banc automatique (rien à refaire)

- [x] **Deux vrais clients** (`duo-abonnement`, `06-082733` puis `06-101727`, page MCEF, vrais clics) : tarif de demain fixé dans l'appli « Antenne » et lu
  dans les Réglages de l'autre ; six minuits joués par la console ; facture payée (caisse + 7), refus avec avis aux deux (et impayé dans les Réglages et
  sur la carte), carte suspendue (aucune facture, « Carte suspendue »), dette payée à la réactivation (taxe 0 % puis 20 %, trésor + 1), SIM sans nom
  « Prépayée » jamais facturée. Les relevés du serveur disent à chaque minuit : zéro facture pour le fondateur et pour la SIM sans nom.
- [x] **Repli sans MCEF** (`abonnement-repli`, `06-081040`) : feuille « Carte SIM » et panneau de l'opérateur, 320 x 240 compris.
- [x] **Bout en bout sur serveur dédié avec le pack** : étape du téléphone seule et sa relance (premier passage 154, relance 58, aucun échec) : abonné
  absent prélevé sur son coffre-fort, refus avec avis à la connexion, carte suspendue non facturée, impayé lu dans l'appli par la page, jours manqués
  rattrapés une facture au plus par jour.
- [x] JUnit 2 182, GameTests 1 466 sans puis avec le pack.

### B. Reste à essayer à l'œil

- [ ] **Un vrai minuit** sur le mini PC, avec un vrai opérateur et de vrais abonnés (les bancs avancent l'horloge) : les avis de prélèvement et de refus,
  l'impayé le matin, la caisse qui se remplit.
- [ ] **Le ressenti du tarif** : 0 à 1 000 cuivres par jour, plafond du maire à 20 au départ ; la taxe de 0 à 20 % ; est-ce au bon niveau pour ton économie ?
- [ ] **Le pack complet** (Embeddium, Oculus) : la ligne « Abonnement » des Réglages et l'onglet « Tarif » de l'appli « Antenne », lisibilité, montants longs.
- [ ] **Un fondateur qui change** (`/operator owner`) : à la clôture suivante les cartes du nouveau sont gratuites et celles de l'ancien payantes.
  Prouvé en GameTest, jamais vu avec un client.
- [ ] **Suppression d'un opérateur avec des impayés** (`/operator remove`) : les factures dues sont annulées et chacun prévenu. GameTest seulement.
- [ ] **Caisse pleine** : un fondateur dont la caisse déborde est prévenu une fois par nuit ; les factures restent dues. GameTest seulement.
- [ ] **Mac à puce Apple** : jamais vu.

### C. Limites connues, laissées

- Veille et part par carte d'une antenne réglées toutes deux à 0 : le réseau ne « consomme » jamais, donc rien n'est facturé.
- Une antenne cassée avant minuit laisse la journée gratuite (accepté le 05/12).
- Le groupement de l'avis « caisse pleine » est en mémoire : un redémarrage peut le redire le même jour.
- Pas de plafond au nombre de factures dues : un abonné qui ne paie jamais en cumule une par jour, toutes présentées chaque minuit ; leur total forme l'impayé affiché.
- Au passage complet de bout en bout (lot T6, tâche 9), voir le résultat dans la vérification : les deux échecs vus avant venaient de la protection (ragoûts,
  zombie), pas du téléphone, sans que ce lien soit prouvé.

## Médecin (lot M1) : code des 08 et 09/12, pas encore dans un jar

Ce que fait le lot : First Aid devient obligatoire ; le monde ne tue plus (chute, monstres, explosion, feu, lave, noyade, asphyxie, faim) : il laisse
**blessé** à 2 cœurs (effet « Blessé » : marche −20 %, minage −30 %, pas de sprint, souffle court) ; un **bandage de fortune** (1 laine + 1 ficelle +
1 papier = 2, pour tous, 1 cœur, jamais au-delà de la moitié d'une partie) ; un **écran de soin** par partie du corps, sur soi (clic droit) et sur autrui
(accroupi + clic droit) ; les soins médicaux (seringues, morphine, trousse médicale…) sont **réservés au médecin**, même sur soi ; la clôture électrique
touche les bras et ne tue plus. Le vide, `/kill` et un autre joueur tuent encore (jusqu'au lot M2). Plan : `docs/superpowers/plans/archive/2026-12-05-lot-medecin-1.md`.

### A. Prouvé par les bancs automatiques (rien à refaire)

- [x] **GameTests** : 1 522 réussis, sans puis avec le pack (`09-074354`, `09-074732`) ; **JUnit** 2 220, 0 échec (`--rerun`, tâche `test` exécutée).
- [x] **Un vrai client, sans le pack** (`SoinShots`, mode acceptation, `09-022343`) : chute de 40 blocs puis coups de zombie jusqu'au plancher, effet « Blessé »
  vu du client, marche ralentie (rapport 0,44 avec la lenteur de First Aid), sprint impossible (touche maintenue et double appui), bandage de fortune
  posé par l'écran avec de vrais clics (la tête de 1 à 2, l'effet part), creeper allumé à 1,5 bloc : vivant, pas d'écran de mort, pansement de First Aid
  plafonné à 75 % (client et serveur d'accord).
- [x] **Deux vrais clients, serveur dédié** (`duo-soins`, `09-030337`, Robin citoyen, Maelle médecin) : le médecin soigne la partie choisie d'un joueur au
  plancher, le citoyen est refusé (« Seul un médecin sait faire ce soin. »), le citoyen bande le médecin, un soin interrompu ne consomme rien ; protocole du
  téléphone rejoué (`duo`, rien de cassé).
- [x] **Serveur dédié avec le pack, joueur sans droits** (étape seule `m1t8-seule-09-032617`, passage complet `m1t8-complet-09-070957`, 580 puis 183 réussis,
  aucun échec) : chute, reste blessé, déconnexion et retour toujours blessé, **relance du serveur** : toujours blessé, un vrai stimpack de Medical Remedies refusé
  au citoyen et accepté par le médecin simulé.

### B. Reste à essayer à l'œil

- [ ] **Tomber de haut en survie** (40 blocs, dalle ou eau peu profonde) : tu dois rester vivant, blessé, sans écran de mort ; juge si 2 cœurs, −20 % de
  marche et −30 % de minage sont au bon niveau (réglages `oneforallsurvival-medical.toml`).
- [ ] **Le sprint** : touche maintenue et double appui doivent rester sans effet tant que tu es blessé ; il revient dès que l'effet part.
- [ ] **Se bander** : bandage de fortune en main, clic droit : l'écran « Soins » s'ouvre ; clique une partie, ne bouge pas 3 s : la partie monte de 1 cœur
  au plus, jamais au-delà de la moitié. Puis accroupi sur un autre joueur.
- [ ] **Rester blessé après un bandage** : la tête et le torse tenus à leur minimum (un demi-cœur) gardent l'effet, quelle que soit la partie bandée, et l'écran
  de soin ne le dit pas. Est-ce acceptable ou veux-tu un indice à l'écran ?
- [ ] **Un citoyen face à un soin médical** (morphine, seringue, trousse médicale) : message « Seul un médecin sait faire ce soin. », rien de consommé ; puis
  avec le rôle médecin (et sur soi : réservé aussi).
- [ ] **Le pack complet sur le mini PC** (Medical Remedies 1.3.0.0, Hospitals) : vrais objets, animaux soignés librement (accroupi, en les visant), attelle
  en premiers secours, pilules avalables par tous.
- [ ] **La clôture électrique sur un joueur** : les bras sont touchés, le minage est fatigué 5 s, la clôture ne tue plus, même avec `lethalForPlayers`.
- [ ] **Un coup à la tête** : First Aid assombrit l'écran (cécité) ; vérifier que ce n'est pas gênant pour jouer.
- [ ] **Un joueur qui tue un blessé** : le coup mortel d'un joueur tue encore (choix Q3 jusqu'au lot M2).
- [ ] **Mac à puce Apple** : jamais vu.

### C. Limites connues, laissées

- Après une grosse chute, First Aid répartit le reste sur **toutes** les parties ; la tête et le torse gardent un demi-cœur et suffisent à garder le joueur
  blessé tant qu'on ne les soigne pas (règle voulue, cahier : tête et torse au minimum), sans indice dans l'écran de soin.
- Le cas « le soignant bouge pendant le soin » n'est pas joué sur client réel (le soignant ne marche pas écran ouvert) : prouvé par GameTest, et au banc par
  le recul du patient.
- La persistance du blessé après relance n'est rejouée qu'à l'étape seule de l'E2E (au passage complet, l'étape rend le joueur soigné avant le lot suivant).
- Les objets de soin se fabriquent encore par tous sur la table jusqu'au lot M3 (seul leur usage est réservé) ; aucun saignement ni fracture avant M4 ; aucun
  « à terre » avant M2, un autre joueur tue comme avant.
- À 320 x 240, l'infobulle d'une partie de droite touche le bord de l'écran (placement vanilla). « Eye Drops » garde son nom anglais (Medical Remedies n'a
  pas de traduction française).
- Pack complet (Embeddium, Oculus) et mini PC : jamais lancés avec ce lot ; les essais ont tourné sans pack ou avec Medical Remedies et Hospitals seuls.

### D. Pas encore fait

- **Aucun jar** : l'export attend ton accord ; il serait au protocole **18**, avec un `LISEZ-MOI.md`.

## Médecin (lot M2) : code du 09/12, pas encore dans un jar

Ce que fait le lot : un coup qui viderait la tête ou le torse d'un joueur **par un autre joueur** (coup, flèche, TNT allumée) le met **à terre** : il rampe
(deux fois plus lent), parle et téléphone, rien d'autre ; il voit « Relevé seul dans m:ss ». **Chaque médecin connecté** reçoit une ligne rouge au chat et voit
un **repère** (colonne rouge, icône, nom, distance). Le médecin le relève **accroupi, mains vides, clic droit, 10 s** ; le **défibrillateur** (établi
d'ingénieur, 3 000 FE, 1 000 FE par choc) le relève en 1 s avec un cœur de plus ; sans médecin, il se relève seul au bout de **5 min**. Tout relevage laisse
la **convalescence** (5 min). Le **stéthoscope** d'Hospitals ausculte (fiche complète pour le médecin, une ligne pour les autres). Le vide et `/kill` tuent toujours.
`/medical traces` et `/medical revive <joueur>` pour l'équipe. Plan : `docs/superpowers/plans/archive/2026-12-09-lot-medecin-2.md`.

### A. Prouvé par les bancs automatiques (rien à refaire)

- [x] **GameTests** : 1 599 réussis, sans puis avec le pack ; **JUnit** : voir [la vérification](../docs/verifications/lot-m2.md) (tâche 9 pour les comptes finaux).
- [x] **Un vrai client** (`SoinShots`, modes `aterre`, `repere`, `convalescence`, `defib`, `diagnostic`, `reel`) : à terre (bandeau, ramper, saut et clics refusés,
  téléphone permis), repère et alerte (dans le champ, au bord, derrière un mur, 20 repères), défibrillateur, stéthoscope, garde-fou à 20 s (délai réglé), relevé.
- [x] **Deux vrais clients** (`duo-aterre`) : un joueur d'essai met a à terre, b (médecin) reçoit la balise puis relève a au défibrillateur ; balise disparue.
- [x] **Serveur dédié avec le pack, joueur sans droits** (étape `ATERRE`) : défibrillateur fabriqué à l'établi d'ingénieur, mise à terre, déconnexion et relance
  du serveur toujours à terre, garde-fou, vrai stéthoscope d'Hospitals, araignée sans cible sur un joueur à terre.

### B. Reste à essayer à l'œil

- [ ] **Le délai réel de 5 minutes** : à deux joueurs sans médecin, laisse l'un à terre 5 min : il doit se relever seul (au plancher, convalescent). Les essais
  ont raccourci le délai (20 s) ; 5 min réelles n'ont été jouées qu'en GameTest.
- [ ] **Être mis à terre à l'épée, à l'arc, à la TNT** par un autre joueur (PvP levé) : à terre, jamais mort ; le vide et `/kill` tuent.
- [ ] **Ramper** : deux fois plus lent, pas de saut, pas d'accroupi, pas de sprint ; clics refusés ; chat et téléphone permis. Passe-t-on sous un trou d'un bloc ?
- [ ] **Achever** : frapper un joueur à terre ne change rien pour lui (ni mort ni temps rallongé) ; `/medical traces` montre une ligne par agresseur.
- [ ] **Le repère** : colonne rouge visible de loin, icône au bord de l'écran quand tu tournes le dos, nom, distance, temps ; il disparaît à la déconnexion, au relevage
  et à la mort. Lisible sur ton écran et avec tes ombres (Oculus) ?
- [ ] **Alerte perdue au retrait du rôle** : retire le rôle médecin à un médecin pendant qu'un joueur est à terre ; le repère doit disparaître en 3 s environ (non rejoué en client réel).
- [ ] **Relever à mains nues** : accroupi, rien dans les deux mains, clic droit : 10 s, interrompu si tu bouges ou si l'un des deux est frappé ; un citoyen reçoit « Seul un médecin ».
- [ ] **Défibrillateur** : fabrication à l'établi d'ingénieur ; recharge accroupi sur une source ; choc d'1 s, délai de 10 s, refus sur un joueur debout ; barre de charge
  rouge (jamais vue sur une image).
- [ ] **Stéthoscope** sur un citoyen (une ligne), sur un joueur à terre (« respire faiblement… »), sur un médecin (fiche), sur soi.
- [ ] **Convalescence** : marche −10 %, minage −15 %, pas de sprint, 5 min ; ne se cumule pas ; le lait ne l'enlève pas.
- [ ] **Élytres ou dormeur** : un joueur qui tombe à terre en plein vol d'élytres ou couché dans un lit : non essayé.
- [ ] **Le pack complet sur le mini PC** et **Mac** : jamais lancés.

### C. Limites connues, laissées

- Un coup de `Float.MAX_VALUE` d'un joueur tue encore (limite de First Aid). Aucun saignement avant M4, donc aucune condition de saignement au relevage.
- Le lit d'hôpital ne raccourcit pas la convalescence (reporté au lot M6, réponse Q5). Le constat de police et la nature de la blessure viennent au lot P5.
- Le bandeau « temps » du mode un client montre encore 4:45 quand on raccourcit le délai à la console (l'effet vu du client n'est pas rafraîchi) ; le garde-fou joue bien.
- Un joueur du monde d'essai vu de très près, sans skin chargée, apparaît en grandes surfaces blanches : pas un défaut du mod.

### D. Pas encore fait

- **Aucun jar** : l'export attend ton accord ; il serait au protocole **19**, avec un `LISEZ-MOI.md`.

## Mairie (lot M4) : appli Mairie au téléphone, code du 12 et 13/12, pas encore dans un jar

Ce que fait le lot : le maire a une appli **Mairie** sur son téléphone (posée d'office, elle part avec le grade) : Trésor, Taxes, Réseaux, Annonces,
Registre, avec les formulaires et confirmations du bureau, sans sortie d'argent. Les autres peuvent l'obtenir **gratuite** à l'App Store une fois que l'équipe
l'a publiée (`/phone store publier mairie 0`) et la lisent seulement. Protocole **30**. Vérification : [lot-maire-4.md](verifications/lot-maire-4.md).

### A. Prouvé par les bancs automatiques
- [x] Deux vrais clients (`duo-appli-mairie`, « TOUT PASSE ») : le maire change la taxe et publie au téléphone, l'autre l'obtient, lit les quatre onglets, puis le retrait du grade ferme l'appli.

### B. À essayer à l'œil, à deux joueurs
- [ ] `/phone store publier mairie 0`, `/role mayor set <b>` : b trouve l'icône Mairie ; change un taux (motif, confirmation) et publie une annonce ; a la lit.
- [ ] a obtient l'appli gratuite : quatre onglets, aucun bouton qui change quelque chose.
- [ ] `/role mayor remove` avec l'appli de b ouverte : elle se ferme et quitte l'accueil.
- [ ] Sans réseau (mode avion) : « Pas de réseau. » ; une annonce en cours de saisie ne doit pas se perdre.
- [ ] Onglet Réseaux au téléphone (vrai fournisseur, vrai opérateur) : tarif, responsable, suppression en deux temps. Pas joué au banc.

### C. Questions que j'ai tranchées pour toi (option recommandée)
1. Écrire depuis le téléphone : le maire **ou l'équipe**, sur son propre téléphone.
2. La lecture ne montre ni mouvements du trésor, ni noms, ni onglet Réseaux.
3. Publiée à 0 par l'équipe (seule « mairie » l'admet) ; une version obtenue au magasin reste après le grade.
4. Réseau exigé pour lire et agir ; un geste réussi coûte 100 FE à l'antenne (comme un message). Pas de pastille.

## Mairie (lot M3) : code des 11/12, pas encore dans un jar

Ce que fait le lot : le maire (ou l'équipe) qui agit **chez un autre** sur son réseau d'électricité ou de téléphone laisse une trace. Au **panneau du poste**
(prix, abonnement, accepter, refuser, couper, rétablir, détacher) et au **panneau de l'antenne** (tarif), un champ **Motif** est exigé ; sur un **bloc**
(démonter, reposer, jumeler, basculer un disjoncteur) il n'y a pas d'écran, donc pas de motif. Chaque geste s'inscrit au **registre public** (« Sur le terrain : … »),
et le fondateur est prévenu (à sa connexion s'il est absent). L'onglet **Réseaux** du bureau gagne les boutons « Plafond du courant » et « Plafond du forfait »
(l'en-tête dit « Demain : » quand un changement est annoncé), « clients : 2 (+1) » et des confirmations (baisse d'un plafond, changement de responsable,
suppression). Protocole **28**. Plan : `docs/superpowers/plans/archive/2026-12-11-lot-maire-3.md`.

### A. Prouvé par les bancs automatiques (rien à refaire)

- [x] **GameTests** : 1 938 sur 1 938 sans le pack, 1 938 sur 1 938 avec le pack ; **JUnit** 2 591 : voir [la vérification](verifications/lot-maire-3.md).
- [x] **Deux vrais clients** (`duo-reseaux`, deux passages « TOUT PASSE ») : voir B, c'est la liste de tes essais.
- [x] **Serveur dédié avec le pack, étape MAIRIE** (un absent fondateur de deux réseaux, le maire en vrai client) : 41 réussis, relance 9 sans échec.
- [ ] **Passage complet de l'E2E avec le pack** : 652 réussis et **1 échec**, dans l'étape de la police (ouvrir les menottes, lot P2), non imputé à ce lot ;
  la relance du passage complet n'a pas été jouée. **Reste à rejouer.**

### B. Reste à essayer à l'œil, à deux joueurs (a fondateur, b maire)

Ce sont les gestes 2, 3, 4, 5 et 8 du banc, à refaire avec deux vrais comptes. `/role mayor set <b>` ; a fonde un fournisseur (poste) et un opérateur (antenne).

- [ ] **Geste 2, le plafond depuis Réseaux** : b ouvre le bureau, onglet Réseaux, « Plafond du courant », baisse la valeur. Une **confirmation** s'ouvre ; l'en-tête
  devient « Demain : … » (pas « Plafonds : » : c'était un défaut, corrigé) ; a est prévenu ; la ligne du fournisseur montre le prix de demain ramené au plafond.
- [ ] **Geste 3, le forfait au panneau de l'antenne de a** : b ouvre l'antenne de a, onglet Tarif. « Fixer » **sans motif** ne fait rien (bulle « Écrivez d'abord le motif. ») ;
  avec un motif, le tarif de demain change et a lit la ligne au registre.
- [ ] **Geste 4, couper puis rétablir un abonné au poste de a** (un vrai second joueur raccordé, accord donné) : « Couper » est grisé sans motif ; avec, le client est coupé, a est
  prévenu ; puis « Rétablir ». Les deux lignes sont au registre.
- [ ] **Geste 5, casser l'antenne de a** (b à la pioche) : a est prévenu, et le **tableau de la mairie** (clic droit) puis `/townhall log` disent « Sur le terrain : antenne de … démontée ».
- [ ] **Geste 8, supprimer l'opérateur puis le fournisseur de a** (« Supprimer », motif, « Confirmer ») : a se déconnecte entre les deux ; à sa reconnexion il lit l'avis, sa caisse lui est versée,
  et b ne paie plus rien au minuit suivant.

### C. À l'œil aussi

- [ ] **Le champ Motif** aux deux panneaux, à ta taille d'interface : assez visible ? Ne recouvre-t-il rien ? Le bureau et les panneaux à 320 x 240 ont été vus ; pas à d'autres échelles.
- [ ] **Un maire qui est aussi ingénieur** : sur un bloc il fait son métier (rien au registre), au panneau le grade de maire prime. Te convient-il ?
- [ ] **Un disjoncteur basculé en boucle** écrit une ligne à chaque bascule. À voir si le registre se noie en jeu ; rien ne limite pour l'instant.
- [ ] **Un vrai minuit** (les essais l'avancent), **le pack complet sur le mini PC**, **Mac** : jamais lancés.

### D. Questions que j'ai tranchées pour toi (option recommandée), à changer si tu n'es pas d'accord

1. **Reposer le matériel d'un autre, ou fonder à son nom : l'inscrire ?** Oui (le plan ne les voyait pas).
2. **L'avis au fondateur nomme-t-il l'auteur ?** « Le maire X », ou « L'équipe du serveur » sans nom, comme au registre.
3. **Le client connecté et le disjoncteur ?** Il reçoit l'avis de la bascule, du jumelage et du bris d'un disjoncteur.
4. **Refermer le disjoncteur d'un client coupé** rétablit aussi son courant : une seule ligne, « disjoncteur refermé ».
5. **Un membre de l'équipe qui est aussi ingénieur** n'inscrit rien sur un bloc, comme le maire ingénieur.


6. **Le fondateur apprend-il un tarif réglé chez lui depuis le panneau ?** Oui, le même avis qu'à la commande.
7. **Où mettre le champ « Motif » au panneau de l'antenne ?** À l'onglet du tarif seulement.
8. **La ligne d'un réseau quand les prix de demain ne tiennent pas avec les clients ?** Les clients montent à droite du nom, « clients : 2 (+1) », le détail au survol.
9. **L'en-tête des plafonds quand un changement est annoncé ?** « Demain : courant … » ; pas de flèche, trop large.
10. **Supprimer depuis le bureau écrit aussi au chat le message de la commande avec son lien.** Laissé tel quel (antérieur au lot).
11. **Caisse vide à la suppression d'un opérateur : « versée dans votre coffre-fort » à qui n'en a pas.** Laissé tel quel (antérieur au lot) ; une clé « caisse vide » le réglerait.

Question laissée à toi depuis le plan : un ingénieur peut régler le tarif et couper les clients du fournisseur d'un autre au poste (depuis le lot E6), **sans motif ni registre**.
Recommandé : le laisser, c'est au RP d'encadrer ses ingénieurs.

### E. Limites connues, laissées

- Un matériel détruit autrement qu'à la main (explosion, automate) n'écrit rien au registre.
- Un objet d'un autre mod qui retient le bloc après l'événement de casse (`onBlockStartBreak`) pourrait écrire une ligne à tort : non vérifié sur le pack.
- Les textes du registre et des annonces restent en français chez un client anglais (voulu).
- Pas de recherche ni de filtre à l'onglet Réseaux (4 par page) : 40 réseaux font 10 pages ; à reprendre si le serveur en compte beaucoup.

### F. Pas encore fait

- **Aucun jar** : l'export attend ton accord. L'appli Mairie du téléphone et les annonces depuis le téléphone : lot M4.

## Mairie (lot M2) : code du 10 et 11/12, pas encore dans un jar

Ce que fait le lot : le trésor est devenu le **bureau du maire** (un meuble de bois), à onglets : **Trésor** (déposer, retirer, change, salaires dus,
derniers mouvements, **verser à un joueur**, même absent), **Taxes** (ventes, électricité, téléphone, **impôt sur les coffres-forts** de 0 à 5 %, plafonds,
**barème des amendes**), **Réseaux** (prix, abonnement, responsable, suppression), **Annonces** et **Registre**. Tout geste demande un motif (sauf
l'annonce) et s'inscrit au registre public. L'impôt est prélevé chaque nuit au-delà de 500 cuivres. Protocole **25**.
Plan : `docs/superpowers/plans/archive/2026-12-10-lot-maire-2.md`.

### A. Prouvé par les bancs automatiques (rien à refaire)

- [x] **GameTests et JUnit**, sans et avec le pack : voir [la vérification](verifications/lot-maire-2.md).
- [x] **Serveur dédié avec le pack** : les gestes passés par l'écran du bureau, un absent payé et imposé à sa connexion, tout relu après redémarrage.
- [x] **Deux vrais clients** (`duo-bureau`) : le maire au bureau, un citoyen en client anglais qui reçoit le versement, paie l'impôt et voit les taux changer.

### B. Reste à essayer à l'œil

- [ ] **Le meuble** : le modèle du bureau du maire te convient-il, dans ta mairie, avec tes ombres ?
- [ ] **Les cinq onglets** à ta taille d'interface : trouves-tu tout sans qu'on t'explique ? Un onglet trop chargé est un défaut à me dire.
- [ ] **Verser à un joueur** : le montant se saisit **en cuivres** (l'aperçu dit « Soit … » dessous). Assez clair, ou préfères-tu une saisie par coupure ?
- [ ] **L'impôt** : 2 % un soir sur le mini PC, puis lire ce que dit le chat à minuit et à la connexion d'un absent.
- [ ] **Minuit** : quand l'impôt est actif, l'écran ouvert (bureau compris) se ferme au prélèvement. Acceptable ?
- [ ] **Un vrai minuit** (les essais avancent l'horloge) et **le pack complet sur le mini PC**, **Mac** : jamais lancés.

### C. Limites connues, laissées

- Les pièces posées au sol ou confiées à un autre joueur échappent à l'impôt.
- Le registre écrit les sommes en cuivres (« 1500 cuivres »), comme au lot M1 ; le bureau les montre par coupures.
- Le barème des amendes ne prélève rien tout seul : les contraventions de la police (lot P2, en cours) reprennent ses montants.

### D. Pas encore fait

- **Aucun jar** : l'export attend ton accord. L'appli Mairie du téléphone et les mandats de perquisition : lots suivants.

## Mairie (lot M1) : code des 09 et 10/12, pas encore dans un jar

Ce que fait le lot : chaque décision du maire (ou de l'équipe qui le remplace) s'inscrit au **registre public** (`/townhall log`), que tout le monde lit
et que personne n'efface. Le maire fixe la **taxe sur les ventes** des étals (`/townhall tax sales <0 à 20> [motif]`, au minuit suivant), publie des
**annonces** (`/townhall announce Titre | Texte`, 3 par jour) lues au chat, à la connexion pendant 24 h, sur le tableau de la mairie et sur Écho, et les
changements de taxe, suppressions de réseau et nominations s'annoncent seuls. Une dépense du trésor à partir de 1 000 cuivres prévient l'équipe connectée.
Pour essayer : `/role mayor set <pseudo>`. Plan : `docs/superpowers/plans/archive/2026-12-05-lot-maire-1.md`.

### A. Prouvé par les bancs automatiques (rien à refaire)

- [x] **GameTests et JUnit** : voir [la vérification](verifications/lot-maire-1.md) pour les comptes.
- [x] **Serveur dédié avec le pack** (étape `MAIRIE`, un vrai client et un second joueur simulé) : nomination, taxe du lendemain, annonce reçue par un
  absent, alerte, registre relu après redémarrage.
- [x] **Deux vrais clients** (`duo-mairie`) : un citoyen en client anglais achète à l'étal du maire avant et après minuit, lit son annonce au chat, au tableau
  et au registre, et se voit refuser la taxe.

### B. Reste à essayer à l'œil

- [ ] **Un vrai minuit** sur le mini PC : taxe fixée le soir, achat le lendemain taxé, ligne au registre, annonce encore montrée à qui se connecte.
- [ ] **Alerte de dépense** : un membre de l'équipe connecté la voit quand le maire sort 1 000 cuivres ou plus. Un membre absent ne la verra jamais : est-ce assez ?
- [ ] **Tableau de la mairie** : la face « Annonce » alterne toutes les 10 s ; est-ce le bon rythme, lisible de ta place habituelle, avec tes ombres ?
- [ ] **Écrire une annonce au chat** : la commande tient en 256 caractères (environ 235 pour le titre et le texte). Assez, en attendant le bureau du maire (M2) ?
- [ ] **Client anglais** : « [Town hall] » puis le texte en français (les textes enregistrés restent en français).
- [ ] **Le pack complet sur le mini PC** et **Mac** : jamais lancés.

### C. Limites connues, laissées

- L'archive du registre (au-delà de 5 000 lignes, `<monde>/oneforallsurvival/registre-mairie.txt`) n'a jamais été relue en jeu.
- L'alerte de dépense n'est pas gardée pour les membres de l'équipe hors ligne.
- La copie Écho d'une annonce longue perd sa fin (280 caractères pour « titre — texte »).

### D. Pas encore fait

- **Aucun jar** : l'export attend ton accord. Bureau du maire, impôt sur les coffres-forts, appli Mairie : lots M2 à M4.

## Police (lot P4) : une agression laisse des preuves, jamais le coupable (code du 16/12, pas encore dans un jar)

Ce que fait le lot : le **stéthoscope** du médecin dit la **nature** du dernier coup ; un blessé qui saigne laisse des **taches de sang** au sol ;
la **lampe UV** les montre à son seul porteur ; l'**écouvillon** (police) en prélève une et rend un **échantillon** daté, sans nom ni groupe sanguin ;
le **constat d'agression** est établi par le médecin à la réquisition du policier (bouton « Constat » du dossier). Aucun nom d'agresseur n'est livré :
seule l'équipe le lit par `/medical traces`. Protocole 34. Plan : `docs/superpowers/plans/archive/2026-12-16-lot-policier-4.md` ; preuves : `docs/verifications/lot-p4.md`.

### A. Prouvé par les essais automatiques (rien à refaire)

Voir le tableau de `docs/verifications/lot-p4.md`.

### B. Reste à essayer à l'œil

- [ ] **P4-1 Taches** : un blessé qui saigne en marchant laisse une piste ; 120 minutes de temps du monde, 2 000 taches au plus. Durée trop longue ou trop courte pour une enquête ?
- [ ] **P4-2 Lampe UV** : la lueur violette des taches (cyan une fois prélevée) est-elle lisible de jour, en forêt, sur de l'herbe ? Rayon 12 blocs, 5 FE par seconde sur 3 000 FE (10 minutes).
- [ ] **P4-3 Écouvillon** : un seul prélèvement par tache, lampe chargée dans l'autre main, policier debout. L'heure de l'échantillon est arrondie à 5 minutes.
- [ ] **P4-4 Stéthoscope** : la ligne « Dernier coup : nature (m:ss) » à droite du patient, lisible sur ton écran ? 30 minutes de mémoire.
- [ ] **P4-5 Constat** : bouton « Constat » du dossier, papier remis au médecin, « mis à terre » puis « achevé à terre ». Le texte te convient-il ?
- [ ] **P4-6 Aucun nom** : à ton avis, un recoupement (heure + lieu + qui était là) donne-t-il trop ? Vérifie aussi que `/medical traces` reste réservé à l'équipe.

### C. Choix pris sans toi (à changer d'un mot)

1. La réquisition est du jeu de rôle : le médecin décide d'établir le constat (aucun papier officiel ni commande).
2. Les taches ne portent aucun identifiant de joueur ; la lampe n'est pas réservée à un métier (seul le prélèvement l'est).
3. Le constat vaut pour la dernière mise à terre du patient ; le redemander ne double pas les lignes du dossier (30 s entre deux constats).
4. Une nature « indéterminée » existe pour ce que le mod ne sait pas classer (poison, magie, explosion, etc.).

### D. Limites connues, laissées

- Le constat ne dit pas l'heure à la minute : elle s'arrondit selon la date réelle du serveur.
- Une tache sous un joueur à terre ou sous garrot n'est pas posée (il ne saigne plus au sol).
- Aucune lampe UV sans le mod Create installé (recette conditionnée).

## Police (lot P3) : serrures, crochetage, mandat, bande, avis (code du 13/12, pas encore dans un jar)

Ce que fait le lot : la **serrure** et ses **clés** (porte, trappe, portillon, coffre, tonneau), le **crochet** (serrures, coffre-fort, étal,
trésor), le **mandat de perquisition** (maire ou équipe, 60 min), la **bande de scène de crime** et l'**avis de recherche**. Protocole 32.
Plan : `docs/superpowers/plans/archive/2026-12-13-lot-policier-3.md` ; preuves : `docs/verifications/lot-p3.md`.

### A. Prouvé par les bancs automatiques (rien à refaire)

Voir le tableau de `docs/verifications/lot-p3.md`.

### B. Reste à essayer à l'œil

- [ ] **Crochetage** : 6 s (15 s pour le coffre-fort, 10 s pour l'étal), une chance sur deux, le crochet casse une fois sur deux après un échec. Trop facile, trop dur ?
- [ ] **Bruit et signal** : s'entend à 16 blocs environ ; le bloc forcé donne une impulsion de redstone d'une seconde. Essaie une alarme avec une cloche ou une lampe.
- [ ] **Protections** : essaie de vider ou de détruire un coffre verrouillé (trémie, wagonnet, explosion, feu, piston, contraption et foreuse Create, mods du pack). Une méthode que je n'ai pas imaginée ?
- [ ] **Coffre-fort forcé** : le voleur emporte tout ce qu'il peut porter, sur l'argent du compte (tous les coffres-forts du propriétaire). Trop dur pour la victime ?
- [ ] **Mandat** : 60 minutes, papier à porter sur soi. La durée convient-elle à une enquête ?
- [ ] **Bande** : se traverse, note qui passe. L'aspect du ruban à ton écran avec tes ombres.
- [ ] **Avis de recherche** : lisibilité de l'affiche de loin, avec un nom et un motif longs.
- [ ] **Le pack complet sur le mini PC** et **Mac** : jamais lancés.

### C. Choix pris sans toi (à changer d'un mot)

1. N'importe qui pose une serrure sur un bloc libre, et quiconque tient une clé peut la copier.
2. La serrure et la clé se fabriquent à l'établi de policier ; le crochet sur la table de craft.
3. Le mandat ouvre coffres, coffres-forts (retrait permis : saisie) et étals, jamais le trésor ; zone au sol, à toute hauteur ; délivré au bureau, pas au téléphone.
4. Seul un policier retire la bande sans trace ; n'importe qui peut arracher une affiche.

### D. Limites connues, laissées

- Les murs restent cassables : la serrure protège l'accès, pas la pièce.
- Une serrure forcée ne ferme plus rien tant qu'on n'en pose pas une neuve.
- Aucun geste de police sur ou par un joueur à terre.

## Police (lot P1) : code du 10/12, pas encore dans un jar

Ce que fait le lot : la **matraque** étourdit (25 % au premier coup, +25 % par coup dans les 10 s, au plus 90 %, 4 s) sans mettre hors de combat ; les
**menottes** se posent sur un étourdi ou sur quelqu'un qui clique **[Se rendre]** ; la **clé** les ouvre dans toutes les mains, on peut se **débattre** (X), elles
tombent seules après 30 min **connectées**, à la mort et à la mise à terre ; l'**escorte** (clic droit main vide) ; la **fouille** (accroupi, main vide) et la
**saisie sous scellé** ; le **sac de preuves** et sa chaîne de garde ; le **casier** (`/police record | note | extract`). Recettes sur la table de craft pour tous.
Nommer un policier : `/role set <pseudo> policier`. Équipe : `/police journal`, `/police release`, `/police erase`. Protocole **20** et plus.
Plan : `docs/superpowers/plans/archive/2026-12-05-lot-policier-1.md`.

### A. Prouvé par les bancs automatiques (rien à refaire)

- [x] **GameTests et JUnit** : voir [la vérification](verifications/lot-p1.md), sections « Tâche 11 » et « Tâche 12 ».
- [x] **Deux vrais clients, serveur dédié** (`duo-police`) : étourdissement, menottes viseur ouvert, aucun objet fantôme chez le menotté, escorte de 30 blocs
  avec une marche, fouille (aussi en client anglais), saisie sous scellé, chaîne de garde, casier, extrait, reconnexion toujours menotté, lutte, reddition, clé.
- [x] **Serveur dédié avec le pack, joueur sans droits** : matraque sous First Aid (le figurant vit), menottes relues après relance du serveur, compte figé hors ligne.

### B. Reste à essayer à l'œil

- [ ] **Interpeller un vrai joueur qui fuit et se défend** : l'étourdissement de 4 s laisse-t-il le temps de menotter ? 25 / 50 / 75 / 90 % : trop, pas assez ?
- [ ] **Blessé après la matraque** : une fois la tête au plancher, la cible garde l'effet « Blessé » (marche lente, pas de course) jusqu'à ce qu'elle soit soignée.
  La matraque ne met pas à terre, mais laisse cette trace : voulu ?
- [ ] **Après plusieurs coups à la tête**, First Aid assombrit l'écran de la cible (vu au banc) : acceptable, ou la matraque ne doit-elle viser que les bras ?
- [ ] **Escorte** : la personne suit à moins de 3 blocs en marche. **Au franchissement d'une marche elle prend un retard d'un instant** (jusqu'à environ 5 blocs),
  car elle n'est tirée que lorsqu'elle touche le sol : le plan disait « moins de 3 blocs » en tout temps. Gênant ? Essaie aussi escalier, eau, échelle, portail du
  Nether, course du policier (non joués à deux clients).
- [ ] **Se débattre** (0,5 % + 0,5 % par minute, 10 % au plus, à chaque seconde) et les **30 minutes** : les bons chiffres ? Le délai n'a pas été vécu en entier.
- [ ] **La mort libère** : se faire tuer pour sortir des menottes, est-ce acceptable ?
- [ ] **Cagoule** : menotter, fouiller un joueur masqué (« Inconnu masqué », rien au casier), confisquer la cagoule, puis vérifier le casier.
- [ ] **Sprint d'un menotté** : touche maintenue et double appui sans effet (non rejoué pour un menotté).
- [ ] **Matériel** : les six visuels à ton écran avec tes ombres ; fabrication des quatre recettes en survie.
- [ ] **Casier et extrait** : lisibles à ton échelle d'interface ? Les heures sont en UTC (pas l'heure de la France) : est-ce acceptable ?
- [ ] **Le pack complet sur le mini PC** et **Mac** : jamais lancés.

### C. Limites connues, laissées

- Aucun geste de police sur un joueur à terre (ta réponse du 09/12). Établi de policier, taser, contraventions et cellule : lot P2.
- La police ne fabrique rien de particulier : tout le monde peut faire menottes, clé, matraque et sacs (ils ne servent, sauf la clé, qu'au métier).
- Une escorte ne survit pas à un redémarrage du serveur ni à une déconnexion (les menottes, si).
- Le livre d'extrait et le casier sont en français, même en client anglais (noms d'objets traduits).

### D. Pas encore fait

- **Aucun jar** : l'export attend ton accord ; le pack et le launcher du mini PC ne sont pas touchés.

## Police (lot P2) : code des 10 et 11/12, pas encore dans un jar

Ce que fait le lot : l'**établi de policier** (menottes, clé, matraque, sacs, carnet, porte de cellule ; seul un policier l'ouvre), le **taser** (établi
d'ingénieur, 8 blocs, étourdit 5 s, 1 point, 6 000 FE à 1 000 FE le tir), les **contraventions** (barème du maire ou motif libre jusqu'à 1 000 cuivres,
prélevées aussitôt, sinon à chaque minuit) et la **cellule** (porte verrouillable, incarcération de 1 à 30 minutes de temps connecté, parois protégées,
évasion signalée). Plan : `docs/superpowers/plans/archive/2026-12-10-lot-policier-2.md`.

### A. Prouvé par les bancs automatiques (rien à refaire)

- Deux vrais clients, serveur dédié : établi et son refus à la citoyenne, taser, menottes, porte, escorte dans la cellule,
  fouille et saisie, verrou, cellule de 5 minutes, parois qui résistent, déconnexion puis retour (le temps hors ligne ne
  compte pas), fin de peine, contravention payée, casier et journal.
- Visuels sur un vrai client (sans le pack) : taser chargé et vide, carnet, porte verrouillée et libre dans les quatre
  sens, première et troisième personne, écrans.

### B. Reste à essayer à l'œil

- [ ] **Une vraie peine de 30 minutes** : trop long, trop court ? Le détenu a-t-il de quoi s'occuper et manger ? (jamais vécue en entier)
- [ ] **Faim en cellule** : on ne peut pas passer de nourriture à travers les barreaux ; il faut ouvrir la porte. Gênant ?
- [ ] **Taser contre un joueur qui fuit** : 8 blocs, 5 s d'étourdissement, 5 s entre deux tirs. Trop fort face à la matraque ?
- [ ] **Évasions** : essaie de t'évader (perle, véhicule, piston, explosion, déconnexion au bon moment, lit). Une méthode que je n'ai pas imaginée ?
- [ ] **Cellule avec un trou masqué** par un pot de fleurs ou une tige de l'End : elle compte comme fermée. Voulu ?
- [ ] **Les visuels** à ton écran avec tes ombres : taser chargé et vide, carnet, porte verrouillée et libre dans les quatre sens.
- [ ] **Le pack complet sur le mini PC** et **Mac** : jamais lancés.

### C. Limites connues, laissées

- Aucun geste de police sur ou par un joueur à terre ; un détenu à terre ne peut être libéré que par l'équipe.
- Sans Create, le taser ne se fabrique pas.
- Verrouiller et déverrouiller une porte ne s'écrivent pas au journal.

## Médecin (lot M3) : code du 10/12, pas encore dans un jar

Avec le pack. Il faut le métier de médecin (donné par l'équipe) et un second joueur.

### A. À essayer à deux (le banc automatique l'a joué, reste à ton œil)

- [ ] Médecin : poser la **paillasse** (table : 2 blocs de verre, 1 papier, 3 quartz, 2 barreaux de fer, 1 seau d'eau), commander
  un pansement de First Aid, le prendre au stock, le **vendre** à un citoyen, qui le pose sur toi.
- [ ] Citoyen : cliquer la paillasse (refus « Seul un Médecin peut utiliser la paillasse. »).
- [ ] Table de craft : fabriquer un **bloc de sol d'Hospitals** (de retour à la table) ; constater que le porte-bloc, lui, n'y est plus.
- [ ] Médecin : porte-bloc d'Hospitals, clic droit sur un joueur : son **dossier** ; ajouter une note ; « Remettre une copie » ;
  le patient lit la copie. Citoyen avec le porte-bloc : refus.
- [ ] Tenir une **poche de sang** : « Poche de sang », aucun groupe.

### B. À essayer seul

- [ ] Paillasse collée à une source d'énergie : la file va 4 fois plus vite.
- [ ] Alambic : en citoyen, la morphine ne sort pas ; en médecin, si.
- [ ] Changer de métier puis redevenir médecin : file et stock retrouvés.

### C. À décider

- [x] **Écarté par Killian le 16/12** : **Son de fin de fabrication** : ni l'établi ni la paillasse n'en ont. En ajouter un changerait « le même
  fonctionnement que l'établi » : à toi de dire.
- [x] **Écarté par Killian le 16/12** : **Noms d'Hospitals et de Medical Remedies en anglais** dans la liste de la paillasse (ces mods n'ont pas de français) :
  les traduire est un travail à part (environ 120 objets).
- [x] Un citoyen qui ouvre l'alambic d'un médecin pendant la distillation l'arrête (une unité de combustible perdue) : **gardé, décidé par Killian le 16/12**.

### D. Pas encore fait

- **Aucun jar** : l'export attend ton accord ; le pack et le launcher du mini PC ne sont pas touchés. Fractures,
  saignements et pilules utiles : M4 ; opérations et radios : M5 ; lit d'hôpital et pharmacie : M6.

## Médecin (lot M4) : code des 10 et 11/12, pas encore dans un jar

Avec le pack. Protocole **28** : client et serveur se mettent à jour ensemble.

### A. À essayer à deux

- [ ] Tomber de haut : la jambe peut casser (icône « Fracture », tu boites). Un citoyen qui t'écoute au stéthoscope lit
  « Boite. » ; un médecin lit la fracture et ce qui reste du plâtre.
- [ ] Se faire frapper jusqu'à saigner : gouttes de sang visibles par les autres ; ouvrir le soin de ton ami : goutte et os
  sur sa silhouette, **jamais** l'infection.
- [ ] Attelle, puis plâtre par un médecin ; garrot sur un membre qui saigne ; antibiotiques (3 doses espacées de 2 min).
- [ ] Une plaie laissée ou soignée les mains sales peut s'infecter ; se laver au lavabo d'Hospitals avant de soigner.
- [ ] L'hôpital ne doit pas être dans la protection d'apparition (`spawn-protection` de `server.properties`) : un joueur
  sans droits n'y peut ni se laver ni ouvrir la paillasse.

### B. Les durées et les chances (jamais réglées par un joueur)

- [ ] Saignement, consolidation (60 min), infection (20 min puis 20 min), jambe cassée : trop dur ? trop doux ? Chaque
  chiffre est dans la configuration du mod.

### C. Décidé le 11/12 à ta demande, à confirmer

- [ ] **Les 9 pilules utiles n'ont plus les effets d'Hospitals** (plus de « Régénération II » ni « Force II » avec un
  paracétamol). Réglage `keepOriginalPillEffects = true` pour les remettre. Les autres pilules sont inchangées.
- [ ] **« Blessé » et fracture se cumulent** (marche à environ un tiers de la vitesse) : laissé tel quel.
- [ ] Un citoyen lit « Boite. » pour une fracture visible à la jambe ou au pied ; le médecin lit « à confirmer » pour une
  fracture cachée (la radio de M5 confirmera).

### D. Pas encore fait

- Opérations, radios, désinfectant et instruments sales : M5. Pharmacie (et la fin des recettes provisoires) : M6.

## Médecin (lot M5) : code des 12 et 13/12, pas encore dans un jar

Avec le pack. Protocole **30** : client et serveur se mettent à jour ensemble. Il faut le métier « médecin » (ou être
opérateur) pour la radiographie, l'opération, la centrifugeuse et le purificateur.

### A. À essayer à deux (les bancs l'ont joué, reste à ton œil et à ton oreille)

- [ ] Poser un coffret électrique médical près des appareils (8 blocs au plus) et le brancher : voyant vert ; clic droit,
  la barre d'action donne le nombre de blocs alimentés et la réserve. Couper le courant : voyant rouge, les appareils
  répondent « Sans courant : cet appareil ne répond pas. »
- [ ] Radiographie : ton ami debout devant le support, clic droit sur la machine, 3 secondes sans bouger. **Entends-tu le
  son et vois-tu l'éclair ?** (jamais vérifié). Le cliché porte son nom ; une fracture cachée y apparaît et il l'apprend.
- [ ] Poser le cliché sur le négatoscope vierge : l'image est-elle lisible à quelques blocs ? Couper le courant : plaque
  sombre. Reprendre le cliché main vide.
- [ ] Opération : ton ami s'allonge (main vide sur la table), tu fais un clic droit sur la machine d'anesthésie (à 3 blocs
  de la table). Il accepte : écran noir chez lui, fiche chez toi. Donner les instruments dans l'ordre ; un mauvais
  instrument lui coûte 1 point sans jamais le tuer.
- [ ] Pendant qu'il dort, il n'ouvre ni inventaire ni coffre, ne jette rien ; le chat et Échap restent.
- [ ] Couper le courant en pleine opération, le remettre : « suspendue » puis reprise une seconde après.
- [ ] Blessé à terre : accroupi, main vide, clic droit sur la table : il est installé, relevé, puis endormi sans question.

### B. À essayer seul

- [ ] Autoclave (recette à l'établi d'ingénieur) : courant, eau potable (tuyau de Create **ou** bouteille du
  dessalinisateur), instruments sales : stériles au bout de 20 secondes.
- [ ] Centrifugeuse : poche pleine en haut, 4 seringues vides dessous, « Lancer », 30 s (21 s pour la réfrigérée).
- [ ] Purificateur : deux seringues de sang mélangé, 20 s.

### C. Jamais joué en conditions réelles

- [ ] Les abandons à leur vraie durée : 5 minutes sans geste ou sans courant, 30 secondes après le départ du médecin.
- [ ] Relancer le serveur pendant une opération : le patient doit se réveiller à son retour.
- [ ] Se déconnecter avec une fiche ou une proposition à l'écran.

### D. À confirmer (choix faits sans toi)

- [ ] Inventaire fermé sous anesthésie (allongé éveillé : inventaire libre).
- [ ] L'ordre des instruments des opérations « fracture ouverte » et « infection grave » est inventé (données modifiables).
- [ ] Les durées, consommations et portées sont des valeurs de départ, jamais équilibrées par des joueurs.

### E. Pas encore fait

- **Aucun jar** : l'export attend ton accord. Lit d'hôpital et chaîne de pharmacie : M6. Pack complet jamais lancé sur le
  mini PC ; Mac jamais essayé ; aucune mesure de performance (négatoscope vu de loin sur une machine faible compris).

## Médecin (lot M6) : lit d'hôpital et pharmacie, code des 14 et 15/12, pas encore dans un jar

Avec le pack. Protocole **33** : client et serveur se mettent à jour ensemble. Il faut le métier « médecin » (ou être
opérateur) pour la pharmacie et la perche à perfusion ; le lit est à tout le monde.

### A. À essayer à deux

- [ ] Ton ami s'allonge dans un lit d'hôpital (debout, main vide, clic droit) : la pose couchée est-elle bien vue chez
  toi ? Il se relève en s'accroupissant.
- [ ] Moniteur cardiaque (ou tête de lit) alimenté à côté : **entends-tu le bip ?** (jamais vérifié à l'oreille).
- [ ] Toi médecin : kit de perfusion (paillasse : fiole, sucre, ficelle, pépite de fer) sur la perche ; couper puis
  remettre le courant : le bonus part et revient, le temps du kit s'arrête pendant la coupure.
- [ ] Au lit, ton ami mange, boit, sort son téléphone ; il ne peut ni frapper ni poser de bloc.

### B. À essayer seul

- [ ] Pharmacie complète : balance, isolateur, machine à gélules, embouteilleuse, sous un coffret électrique médical ;
  verser le flacon (accroupi, clic droit).
- [ ] Dormir dans un lit ordinaire après une blessure : le sommeil soigne deux fois moins.

### C. À confirmer (choix faits sans toi)

- [ ] Recette du **kit de perfusion** inventée (Hospitals n'en donne aucune) : ingrédients à ajuster si tu veux.
- [x] Le lit rend de la vie à une partie infectée (les soins, eux, la refusent) : **voulu, décidé par Killian le 16/12** (le lit ne guérit pas l'infection, il remonte la vie ; GameTest `leLitSoigneAussiUnePartieInfectee`).
- [ ] Toutes les durées, compositions et portées sont des valeurs de départ, jamais équilibrées par des joueurs.

## Agriculteur (lot A) : code du 13/12, pas encore dans un jar

Protocole **33** : client et serveur se mettent à jour **ensemble**. Preuves et limites : `docs/verifications/lot-agriculteur-a.md`.

- [ ] **Établi d'agriculteur** (habillage grange) : fabriqué à la table, posé par tous, utilisé par un agriculteur. Vérifie
  l'allure du bloc et de l'écran avec Embeddium/Oculus.
- [ ] **Recettes** : couteaux, marmite, planche à découper et caisses de Farmer's Delight ne se font plus à la table ; tout
  ce qui se mange y reste.
- [ ] **Faucille (3 × 3) et faux (5 × 5)** : clic droit sur une culture mûre, elle est récoltée et replantée. La faux refuse
  un citoyen. Essaie avec ta souris sur tes propres champs (blé, carottes, pommes de terre, riz et tomates de Farmer's Delight).
- [ ] **Déployeur Create avec une faucille** : prouvé seulement par un GameTest avec le pack ; à voir dans une vraie machine.
- [ ] **Grenier communal** : tout le monde dépose à la main, l'entonnoir dépose et ne prend rien ; seul un agriculteur (ou
  un joueur nommé) reprend ; onglets Stock, Registre, Droits, Achats ; le relevé coûte une feuille. Un retrait refusé fait passer la mention « retrait réservé » au rouge.
- [ ] **Rachat par la ville** : `/townhall granary price minecraft:wheat 2 200` (maire ou équipe) ou onglet Achats, objet
  en main. Un dépôt à la main est payé par le trésor ; reprendre puis reposer n'est pas payé.
- [ ] **Quête « Livrer au grenier »** : trois modèles (blé, pommes de terre, pain), comptés au dépôt.
- [ ] **À décider** : un joueur qui retire du grenier et fait déposer par un complice se fait payer (le registre nomme les
  deux). La parade envisagée (compteur commun à tous) aurait bloqué les dépôts honnêtes : à toi de dire.

## Policier (lot P5) : la ville appelle la police, le courant protège les bâtiments, code du 16/12, pas encore dans un jar

Avec le pack. Protocole **34** : client et serveur se mettent à jour **ensemble**. Preuves et limites : `docs/verifications/lot-p5.md`.
Le sifflet est à tout le monde ; le transmetteur et l'enregistreur se fabriquent à l'établi d'ingénieur (recette ordinaire), se
posent par tous ; l'alerte n'arrive qu'aux policiers connectés.

### A. À essayer à deux (un policier, un habitant)

- [ ] **P5-1 Sifflet** : l'habitant le tient et fait clic droit. Le policier lit « ⚠ nom siffle à l'aide » avec distance et
  direction, voit une colonne de lumière et un badge « Sifflet · N m » à l'écran, et un bouton **[Répondre]** cliquable.
  L'habitant, lui, ne lit rien. Un second coup avant 30 s est refusé.
- [ ] **P5-2 Répondre** : le policier clique [Répondre] (ou `/police alert respond`) ; l'alerte se ferme pour tous, les autres
  policiers lisent qui la prend. Ou il arrive à moins de 6 blocs : elle se ferme seule.
- [ ] **P5-3 Cagoule** : l'habitant siffle sous une cagoule : le policier lit « Inconnu masqué » (l'équipe voit le vrai nom).
- [ ] **P5-4 17 et 15** : appeler le 17 au téléphone ouvre aussi le repère chez les policiers (le 15 chez les médecins) ;
  « Pris en charge » le ferme.
- [ ] **P5-5 Transmetteur** : le poser contre une plaque de pression ou un levier, nom donné par une étiquette renommée (clic droit
  sur le bloc posé) ou par l'objet renommé avant la pose ; sans nom : le tien. **Sous courant**, le signal alerte le policier
  (« Alarme « nom » déclenchée »).
- [ ] **P5-6 Coupure** : couper le courant du bâtiment (disjoncteur, scellé brisé au relevé du compteur) : le transmetteur est **muet**
  une demi-seconde plus tard, la face s'éteint. Remettre le courant : il sonne de nouveau.
- [ ] **P5-7 Crochetage** : un voleur crochète un coffre ou une porte verrouillée à côté du transmetteur : la serrure forcée émet
  une seconde de redstone, l'alarme part. Le policier lit une ligne « alarme » au journal (`/police journal`).
- [ ] **P5-8 Enregistreur** : le poser sous courant, zone réglable (clic droit main vide : propriétaire et équipe règlent, le policier lit).
  Les entrants sont notés avec l'heure ; sous cagoule, citrouille sculptée ou masque : « Inconnu masqué », sans nom.
- [ ] **P5-9 Le trou** : couper le courant de l'enregistreur 10 s ou plus, puis le remettre : une ligne rouge « Aucun relevé de… à… » ;
  ceux qui étaient déjà dedans à la reprise ne sont pas notés (le trou est l'indice). Aucune entrée n'est notée pendant la coupure.
- [ ] **P5-10 Chaîne** : l'enregistreur à côté d'un transmetteur : chaque entrée donne une impulsion de redstone de 1 s qui déclenche
  l'alarme.
- [ ] **P5-11 Lecture** : le policier qui lit l'enregistreur d'un autre laisse une ligne au journal (`RECORDER_READ`) ; un habitant
  étranger n'ouvre pas l'écran.

### B. À essayer seul

- [ ] **P5-12 Allure** : textures du sifflet, du transmetteur (face éteinte, sous courant, sirène en alarme) et de l'enregistreur
  (en marche, sans courant, en panne, impulsion) ; l'écran de lecture de l'enregistreur (jamais vu à l'œil par moi).
- [ ] **P5-13 Usure** : l'enregistreur s'use et tombe en panne comme les autres machines (pièce à changer) ; pas le transmetteur.

### C. À confirmer (choix faits sans toi, « décision de l'agent »)

- [ ] **P5-14** Alerte : 5 minutes de vie, 6 blocs pour l'arrivée, sifflet 30 s de délai, en mémoire du serveur (perdue au redémarrage).
- [ ] **P5-15** Transmetteur : 4 FE par tick, réserve de 40 FE (une demi-seconde de grâce), délai de 20 s entre deux alertes, sans usure ;
  enregistreur : 6 FE par tick, zone jusqu'à 8 × 4 × 8, 200 lignes, trou noté à partir de 10 s, impulsion de 1 s. Tous réglables
  dans `oneforallsurvival-police-alerts.toml`.
- [ ] **P5-16** Le sifflet n'a pas besoin du métier (« la ville appelle »). Un sifflet sans aucun policier connecté sonne quand même,
  silencieusement.
## Agriculteur (lot C) : fermentation et affinage, code du 16/12, pas encore dans un jar

Pas de changement de protocole. Preuves et limites : `docs/verifications/lot-agriculteur-c.md`.

- [ ] **Tonneau de fermentation** (établi d'agriculteur, pas la table) : 8 baies sucrées + un seau d'eau (ou une bouteille
  d'eau potable) donnent 4 vins après 48 000 ticks (2 jours Minecraft). Seul un agriculteur (ou l'équipe) ferme le tonneau (bouton « Fermer le tonneau ») ; clic
  droit sur un tonneau qui travaille ouvre l'écran **sans rien casser** ; le bouton « Soulever le couvercle » rend le
  lot, à tous. Regarde l'allure des trois états (vide, en cours, prêt) et le texte de refus dans l'écran.
- [ ] **Vinaigre, choucroute, légumes en saumure, caillé** : cidre de Farmer's Delight, chou + sel, légumes + vinaigre + sel,
  lait + sel. Les durées sont des valeurs de départ jamais équilibrées par des joueurs.
- [ ] **Vin oublié** : laisse un vin prêt 72 000 ticks de plus dans le tonneau, il devient du vinaigre (même nombre).
- [ ] **Presse à fromage** : 4 caillés donnent une meule jeune après 6 000 ticks ; le bouton « Presser » est réservé
  à l'agriculteur. Pose la meule : elle vieillit seule (affinée après 1 jour, vieille après 4), **deux fois plus vite
  dans le noir** (lumière du bloc et du ciel ≤ 7 ; en plein air jamais). Un couteau (Farmer's Delight) la découpe en 4 portions
  à tous ; la casser entière rend la meule avec son âge, entamée rend les portions restantes.
- [ ] **Conservation** : vin et fromages à péremption lente, vinaigre, choucroute, saumure et meule non périssables, caillé périssable.
- [x] **Décidé par Killian le 16/12 : on garde** : le tonneau avance même chunk déchargé (la date du monde compte, pas une boucle) : voulu ? Aucune
  automatisation (trémie, Create) n'est prouvée en vrai, seulement la capacité d'objets du bloc.

## Agriculteur (lot B) : élevage et fumoir à bois, code du 16/12, pas encore dans un jar

Client et serveur se mettent à jour **ensemble** (un nouveau bloc, un nouveau type de recette, deux nouveaux menus). Preuves et limites : `docs/verifications/lot-agriculteur-b.md`.

- [ ] **Mangeoire** : pose-la, garnis-la (blé, graines, carottes…), approche des vaches, moutons, poules, cochons à 8 blocs ou moins : les affamés mangent seuls, trois bêtes toutes les 5 secondes. Regarde l'allure du bloc avec Embeddium/Oculus.
- [ ] **Abreuvoir** : seau d'eau en clic droit (ou tuyau Create) ; le niveau visible monte par paliers ; il garde 8 seaux. Un tuyau de Create réel n'est prouvé que par GameTest.
- [ ] **Animal affamé, jamais mort** : laisse un enclos sans nourriture plusieurs heures de jeu : plus de reproduction, de ponte, de laine ni de traite (« Elle a trop faim pour donner du lait. »), mais aucun animal ne meurt. Le temps d'une vraie nuit sans mangeoire n'a pas été joué : la faim a été avancée par la console.
- [ ] **Lecture de l'état exact** (accroupi, main vide, clic droit sur l'animal) : seul l'agriculteur la voit ; un citoyen reçoit « Réservé au métier d'agriculteur. ».
- [ ] **Rassasié (eau et espace)** : poules qui pondent plus vite, laine qui repousse plus vite, un quart de viande en plus à l'abattage. À tes yeux : le ressenti du rythme.
- [ ] **Fumoir à bois** : bois, viande ou poisson, sel facultatif ; marche sans courant ; allumé, il fume. Allure du bloc et de l'écran avec les shaders.
- [x] **Décidé par Killian le 16/12 : on garde** (décision de l'agent validée) : la faim « normale » pour un animal jamais vu est le défaut (un animal d'avant la mise à jour ne démarre pas affamé) ; seuils : rassasié moins d'une heure, normal moins de trois heures, affamé ensuite (réglables).
- [ ] **À décider (relevé par la relecture de la passe intégrée, 16/12)** : le cahier (§3) veut que les durées avancent « zones déchargées comprises » ; la progression du **fumoir à bois** compte les tics du bloc, donc se fige chunk déchargé, comme un four. À trancher : on garde (comme un four) ou on rattrape par la date du monde ?
## Agriculteur (lot D) : la serre bricolée, code du 16/12, pas encore dans un jar

Preuves et limites : `docs/verifications/lot-agriculteur-d.md`. Aucun changement de protocole : un client du lot A joue avec ce serveur.

- [ ] **AT-1 Contrôleur et états** : le contrôleur de serre est un bloc d'ingénieur alimenté comme les autres machines
  (Create : prise, câble, source). Vérifie l'allure du bloc (cloche de verre sur un socle de métal, voyant vert en marche,
  orange sans courant, rouge en panne) avec Embeddium/Oculus.
- [ ] **AT-2 Réparation** : une serre usée tombe en panne comme les autres machines ; l'ingénieur la répare avec la pièce que dit
  l'écran de réparation. Non joué en vrai à deux clients (le socle commun l'est par les lots précédents).
- [ ] **AT-3 Construire** : une vraie serre de verre sur ton île (parois : verre, vitres, murs pleins, portes fermées ; toit : verre
  seulement ; jusqu'à 16 x 16 x 8). Trop grande : l'écran le dit. Les coins et un toit en pente sont à essayer chez toi.
- [ ] **AT-4 Écran et ouverture** : ouvre l'écran (clic droit, tout le monde). Casse une vitre à la main : au plus 3 secondes plus
  tard (ou en rouvrant l'écran), il dit « Ouverte, près de x y z » à un bloc près. Vérifie sur de vraies constructions (toit en
  pente, poutres en bois dans le toit : une poutre ne bouche pas le toit mais n'est pas du verre).
- [ ] **AT-5 Croissance et coupure** : en marche, les cultures du volume poussent environ deux fois plus vite (à mesurer chez toi
  avec une serre et un champ témoin) ; coupe le courant : rien ne meurt ni ne se dessèche, la vitesse redevient normale.
- [ ] **AT-6 Eau par tuyau Create** : branche un tuyau d'eau potable (dessalinisateur) sur une face : les terres sans eau
  voisine restent humides. L'eau ordinaire est refusée. Le réservoir est de 4000 mB et ne se vide pas par tuyau.
- [ ] **AT-7 Tag `greenhouse_only`** : vide au départ (aucune culture n'est réservée). Pour la réserver à la serre, ajoute une
  culture dans `data/oneforallsurvival/tags/blocks/greenhouse_only.json` : elle ne pousse plus que dans une serre complète et
  en marche. À décider : veux-tu réserver quelque chose ?
- [ ] **AT-8 Textes** : français de l'écran et du bloc, anglais de repli.
- [ ] **AT-9 Fabrication** : la recette (verre, pot de fleurs, plaque de fer, tube électronique de Create, bobine, fusible, fil)
  apparaît à l'établi d'ingénieur, pas à la table, quand Create est chargé.
- [ ] **À décider** : le toit exige du verre (une poutre de bois dans le toit fait dire « Toit non vitré ») ; veux-tu l'assouplir ?

## Casino (lot C1) : coffre, jetons, PNJ et alerte de trésorerie, code du 16/12, pas encore dans un jar

Le lot C1 pose la base du casino : pas encore de jeu (la roulette est le lot C2). Protocole réseau **35**. Commandes réservées à
l'équipe (niveau 2) : `/casino creer <nom>`, `/casino coffre <nom>` (donne le coffre), `/casino statut add|remove|list`,
`/casino pnj vendeur|racheteur|nom|apparence|retirer`, `/casino selection`. Un gérant lit `/casino suivi` et `/casino registre`.

- [ ] **CA-1 Créer et relier** : `/casino creer "Le Doublon"`, `/casino coffre "Le Doublon"`, pose le coffre (équipe seulement ;
  un seul coffre en place par casino). Un citoyen ne peut ni le poser ni le casser ; l'équipe le casse et récupère l'objet.
- [ ] **CA-2 Gérants** : `/casino statut add <joueur> "Le Doublon"` : un joueur ne gère qu'un casino ; le gérant ouvre le coffre,
  les autres non. Le contenu du coffre survit à sa casse et à son déplacement (il vit dans le compte du casino).
- [ ] **CA-3 Vendeur** : `/casino pnj vendeur` devant le casino ; un citoyen clique le PNJ, règle ses jetons (1, 5, 25) et
  achète : 10 cuivres le jeton. Le coffre gagne exactement le prix. À sentir : l'écran est-il clair ? le texte « Fait » est
  dessiné sur la rangée de boutons du bas (défaut d'affichage connu, à corriger).
- [ ] **CA-4 Racheteur** : le citoyen rend ses jetons au prix de vente, tout ou rien. Si le coffre ne peut pas payer : refus,
  rien ne bouge, une alerte part.
- [ ] **CA-5 Alerte** : gérants, maire et opérateurs reçoivent l'alerte au chat (barre d'action et carillon s'ils ont un
  téléphone), une première fois tout de suite, puis un rappel groupé toutes les 10 minutes au plus, puis « rétablie ». Un gérant
  hors ligne la lit à sa connexion. À décider : trop bavard ? bon délai ?
- [ ] **CA-6 Registre** : `/casino registre` (10 lignes par page, la plus récente d'abord) et `/casino suivi` (vendus, rachetés,
  en circulation, coffre).
- [ ] **CA-7 Textes** : français et anglais de repli ; configuration `oneforallsurvival-casino.toml` (prix du jeton, longueur du
  registre, délai de rappel).
- [ ] **À décider** : prix du jeton à 10 cuivres, rachat au même prix (le casino ne gagne que par les jeux) ; valeurs 1, 5, 25.

## Casino (lot C2) : la roulette sans animation, code du 16/12, pas encore dans un jar

Le lot C2 ajoute la table de roulette : on mise, le serveur tire, les gains sont payés, les comptes tombent juste. **Pas encore de roue ni de
bille** (lot C3) : le résultat s'écrit à l'écran. Protocole réseau **36**. La table ne se fabrique pas : l'équipe la prend dans l'onglet créatif
du casino (ou `/give @s oneforallsurvival:roulette_table`) et la pose ; elle est reliée au coffre du casino de qui la pose (même règle que les PNJ).

- [ ] **CB-1 Poser** : un gérant pose la table (3 de large, 2 de profondeur, rien dans l'emprise) : elle prend son casino. L'équipe sans statut
  retient d'abord un coffre (accroupi + clic droit). Un citoyen sans statut est refusé. Seule l'équipe la casse (en créatif : accroupi) et les
  jetons misés sont rendus. À sentir : la table est un gabarit (tapis vert et bois), la vraie table vient avec la roue au lot C3.
- [ ] **CB-2 Miser** : clic droit sur la table, choisir un jeton (touches 1, 2, 3), clic gauche sur une case pour miser (Maj : 5 jetons à la fois),
  clic droit sur une case pour reprendre sa mise. Plein, cheval, transversale, carré, douzaine, colonne, rouge/noir, pair/impair, 1-18/19-36 ;
  en plus (choix du lot) les chevaux avec le 0 et le carré 0-1-2-3. Les jetons quittent l'inventaire tout de suite. À sentir : les petites zones
  (chevaux, carrés) sont-elles assez faciles à viser ?
- [ ] **CB-3 Lancer** : la première mise ouvre un compte à rebours de 30 s ; à la fin le serveur tire, l'écran dit « Le N sort (couleur) » 6 s, puis
  paie en jetons dans l'inventaire (au sol si plein). Sur le 0, les mises simples sont perdues. À décider : 30 s et 6 s sont-ils bons ?
- [ ] **CB-4 Bornes** : le gérant règle le minimum et le maximum par case (boutons - et + sous le tapis, Maj : 10) dans les bornes de l'équipe
  (config `betFloor` 1, `betCeiling` 1000). Une mise hors bornes est refusée et rendue. À décider : défaut 1 à 100 ?
- [ ] **CB-5 Absent** : un joueur qui se déconnecte avant la fin retrouve ses gains à sa connexion. Les mises survivent à un redémarrage du serveur.
- [ ] **CB-6 Comptes** : `/casino suivi` ajoute les lancers, le misé et le payé ; `/casino registre` note chaque lancer (table, numéro, misé, payé) ;
  un gros gain qui fait passer les jetons en circulation au-dessus du coffre déclenche l'alerte de trésorerie.
- [ ] **CB-7 Écran des PNJ** (dette de C1) : le texte « Fait » ou « Refusé » ne recouvre plus les boutons (écran un peu plus grand).
- [ ] **À décider** : la mise est par case et par joueur (pas un total par table) ; les jetons misés restent comptés en circulation jusqu'au paiement.

## Casino (lot C3) : la roue, la bille et les modèles Blender, code du 17/12, pas encore dans un jar

La table de roulette a sa roue (à gauche) et son tapis (à droite). Protocole réseau **41**.

- [ ] **CR-1 La table** : la regarder de face et de chaque côté (poser la table dans les quatre sens). La roue se voit-elle
  bien, les numéros se lisent-ils de près ? Le tapis dessiné sur la table te convient-il ?
- [ ] **CR-2 Le lancer** : miser, attendre la fin du compte à rebours, regarder la roue : la bille court à l'envers, ralentit,
  rebondit et se pose ; le numéro s'affiche au-dessus, puis le paiement arrive. À sentir : 12 s de roulé et 6 s
  d'affichage, est-ce trop long ? (réglages `spinSeconds` et `resultSeconds`).
- [ ] **CR-3 À deux** : un second joueur à côté, sans ouvrir le tapis, voit la même bille tomber sur le même numéro ;
  un joueur qui arrive pendant le roulé le reprend au même moment.
- [ ] **CR-4 Décisions à confirmer** : le tapis ne montre le numéro qu'une fois la bille posée ; la roue reste arrêtée sur le
  dernier numéro ; les tables de blackjack, de dés et la machine à sous gardent leurs gabarits (hors de ce lot).
- [ ] **CR-5 La vidéo et le 0** : regarder `Casino - la roulette.mp4` (dossier des films), puis en jeu : le 0 du tapis se voit-il de partout
  où l'on joue, et la bille paraît-elle bien tourner à l'envers jusqu'à sa descente ?

## Casino (lot C4) : le blackjack, code du 16/12, pas encore dans un jar

Le lot C4 ajoute la table de blackjack : jusqu'à 5 joueurs contre une banque automatique, le serveur tire les cartes et paie. Protocole réseau **37**.
La table ne se fabrique pas : l'équipe la prend dans l'onglet créatif du casino (ou `/give @s oneforallsurvival:blackjack_table`) et la pose ; elle est
reliée au coffre du casino de qui la pose (même règle que la roulette). **Son modèle 3D est un substitut** (tapis vert, bord de bois, quatre pieds) ;
les cartes se posent dessus pendant la manche.

- [ ] **CD-1 Poser** : un gérant pose la table (2 de large, 1 de profondeur) : elle prend son casino. L'équipe sans statut retient d'abord un coffre
  (accroupi + clic droit). Un citoyen sans statut est refusé. Seule l'équipe la casse (en créatif : accroupi), et les mises (doublées et partagées
  comprises) sont rendues. À sentir : la table (taille, hauteur du tapis, place des cartes) est-elle bien posée pour un joueur debout ?
- [ ] **CD-2 Miser** : clic droit sur la table ; choisir un jeton (touches 1, 2, 3) ; « Miser » pose un jeton (Maj : cinq) ; « Tout reprendre » rend la
  mise. La première mise ouvre un compte à rebours de 20 s. Une mise hors des bornes (1 à 100 par défaut) est refusée. À décider : 20 s est-il bon ?
- [ ] **CD-3 Jouer** : deux cartes chacun, une de la banque face cachée ; Tirer, Rester, Doubler (deux premières cartes, mise égale), Partager (paire de même
  rang, une seule fois). 15 s par tour, puis la main reste. À 21, elle reste toute seule. À sentir : les boutons et la lecture des cartes à l'écran.
- [ ] **CD-4 La banque et les gains** : elle tire jusqu'à 17 et reste (17 avec un as aussi), sans assurance. Gagné : 1 contre 1 ; blackjack d'entrée :
  3 contre 2 ; égalité rendue. Le résultat s'affiche 5 s puis les jetons arrivent dans l'inventaire (au sol s'il est plein).
- [ ] **CD-5 Les cartes en jeu** : les cartes glissent du sabot vers leur place, la carte cachée se retourne, et un joueur qui arrive en cours de manche
  voit la table à jour. À regarder : la glisse, le retournement, la lisibilité des cartes sur la table à 3 blocs de distance.
- [ ] **CD-6 À plusieurs** : deux joueurs à la table (places 1 à 5, aucune identité affichée), chacun joue son tour ; un gérant voit les mises sans jouer.
- [ ] **CD-7 Comptes** : `/casino suivi` et `/casino registre` notent chaque manche ; un gros gain au-dessus du coffre déclenche l'alerte de trésorerie ;
  les gains d'un joueur parti, ou mort, l'attendent. La table survit à un redémarrage du serveur.
- [ ] **À décider** : pas d'assurance (le cahier le dit) ; la banque reste sur un 17 souple ; blackjack payé seulement d'entrée (pas après un partage).

## Casino (lot C5) : le duel de dés, code du 16/12, pas encore dans un jar

Le lot C5 ajoute la table de dés : deux joueurs posent la même mise, lancent deux dés chacun, le plus grand total gagne le pot moins la commission du
casino. Protocole réseau **40**. La table ne se fabrique pas : l'équipe la prend dans l'onglet créatif du casino (ou
`/give @s oneforallsurvival:dice_table`) et la pose ; elle est reliée au coffre du casino de qui la pose (même règle que la roulette).

- [ ] **CD-1 Poser et casser** : un gérant pose la table (2 de large, 1 de profondeur) : elle prend son casino. L'équipe sans statut retient d'abord un
  coffre (accroupi + clic droit). Un citoyen sans statut est refusé. Seule l'équipe la casse ; les mises sont rendues (un résultat déjà jugé est payé).
  À sentir : la table est un gabarit rouge (modèle de blackjack recoloré), pas un vrai modèle.
- [ ] **CD-2 Défier et accepter** : à deux joueurs, clic droit sur la table, touches 1/2/3 pour le jeton, « Miser » (Maj : 5 d'un coup). Le premier
  joueur ouvre un défi ; le second doit poser exactement la même mise (moins ou plus est refusé), puis le duel est lancé et les mises sont verrouillées.
  « Reprendre » rend la mise tant que personne n'a accepté. À décider : mise égale obligatoire (choix du lot) ?
- [ ] **CD-3 Lancer et résultat** : chacun a 60 s pour lancer ; les dés roulent en vrai sur la table (visibles à moins de 32 blocs) et sur l'écran,
  le serveur les tire au clic. Le plus grand total gagne ; le résultat reste 5 s, puis le gain arrive en jetons. Égalité : 3 s d'affichage puis
  les deux relancent. À sentir : le roulement des dés (cubes réels, pas encore de modèle soigné) est-il lisible, la durée de 60 s et de 5 s est-elle bonne ?
- [ ] **CD-4 Commission et comptes** : 5 % du pot par défaut (pot de 40 : le gagnant reçoit 38), la commission reste au coffre ; le duel s'écrit au
  registre (`/casino registre`) et dans `/casino suivi` ; un gros gain qui fait passer les jetons en circulation au-dessus du coffre prévient les gérants.
- [ ] **CD-5 Abandon** : celui qui ne lance pas dans les 60 s, ou qui se déconnecte avant de lancer, perd (l'autre est payé moins la commission). Si
  personne ne lance, les deux mises sont rendues sans commission. Un défi sans adversaire expire au bout de 2 minutes et la mise est rendue.
- [ ] **CD-6 Réglages du gérant** : le gérant (ou l'équipe) règle la mise minimum et maximum et la commission (0 à 20 %) sous l'écran ; un joueur
  ordinaire ne voit pas ces boutons. La commission est fixée à l'ouverture du défi. À décider : défaut 5 %, bornes 0 à 20 %.
- [ ] **CD-7 Absent et redémarrage** : un gagnant déconnecté retrouve ses gains à sa connexion ; un duel en cours survit à un redémarrage du serveur
  (prouvé par les tests unitaires et un GameTest, pas par l'essai de relance du serveur réel).
- [ ] **À décider** : places anonymes (« Place 1/2/Vous ») plutôt que les pseudos ; personne ne peut miser sur un duel des autres (pas de pari de
  spectateur).

## Casino (lot C7) : l'alerte de trésorerie sur Discord, code du 16/12, pas encore dans un jar

Le lot C7 envoie l'alerte de trésorerie du casino (rachat refusé, jetons au-dessus du coffre, rappel groupé, trésorerie rétablie) sur un salon
Discord, par un webhook. **Aucun essai n'a touché le vrai Discord** : ils ont tout joué contre un faux serveur HTTP local. **C'est donc toi qui poses
l'adresse du webhook**, sur le serveur seulement, jamais dans Git ni dans le tchat. Pas de changement du protocole réseau (envoi côté serveur).

- [ ] **CG-1 Créer le webhook** : dans Discord, paramètres du salon, Intégrations, Webhooks, Nouveau webhook, copier l'adresse. C'est un secret :
  quiconque l'a peut écrire dans le salon.
- [ ] **CG-2 Poser l'adresse** : au premier lancement du serveur, le fichier `config/oneforall/alertes-discord.json` est créé avec `"url": ""` (rien
  n'est envoyé). Colle l'adresse entre les guillemets de `url` ; facultatif : `mention` = l'identifiant numérique d'un rôle Discord (mode développeur,
  clic droit sur le rôle, copier l'identifiant). Puis `/casino alertes recharger` (équipe) : « envoi actif ». Sans redémarrer.
- [ ] **CG-3 Message d'essai** : `/casino alertes test` : un encadré bleu « Message d'essai » arrive dans le salon (avec la mention du rôle si réglée) et
  la commande répond « Discord a reçu le message d'essai (code 204) ». À sentir : le texte et les couleurs te conviennent-ils ?
- [ ] **CG-4 Vraie alerte** : un casino dont le coffre est trop pauvre, un joueur qui demande un rachat : l'encadré orange arrive sur Discord en même
  temps que l'alerte en jeu (texte, coffre, jetons en circulation, position du coffre, heure). Dix refus de suite : un seul message, puis un rappel
  rouge après 10 minutes, puis un message vert « Trésorerie rétablie » après un dépôt. Le rôle est-il bien prévenu, et lui seul ?
- [ ] **CG-5 Panne** : change une lettre de l'adresse, `/casino alertes recharger`, `/casino alertes test` : « Le message d'essai a échoué : refusé par
  Discord, code 404 » (ou 401). Le jeu ne ralentit pas, l'alerte en jeu part quand même, et une seule ligne apparaît dans `logs/latest.log` (sans l'adresse).
- [ ] **CG-6 Secret** : cherche l'adresse dans `logs/latest.log` et dans les messages de l'écran : elle n'y est pas. Le fichier est ignoré par Git (`.gitignore`) ;
  ne le sauvegarde pas dans un dépôt public.
- [ ] **À décider** : l'adresse n'est acceptée que si elle est celle d'un webhook Discord (https, discord.com) ; le rappel groupé part dès que le
  refus ou l'alerte « au-dessus du coffre » est choisi ; au moins 1 s entre deux messages ; seule la mention d'un rôle est permise (jamais `@everyone`).
  Le wiki ne montre pas de capture du salon (rien d'inventé) : à ajouter si tu en envoies une.

## Export

**Pas de jar pour les lots T4 et T5** : il attend ton accord. Aux questions T4 de la section D ci-dessus, tu avais répondu « oui » le 02/12 (sauf la 4,
remplacée par les photos à la taille de l'écran), et la 19 est tranchée le 03/12. Reste avant de le distribuer :
l'essai A2 (shaders) peut encore casser les photos chez les joueurs. Un export sera au protocole **16**, avec un `LISEZ-MOI.md`.

Dernier export : `export/2026-12-01-messages/` (protocole 14, messages inclus, correctif du non lu au renvoi). Il a passé JUnit (1 460), les GameTests (1 304, sans et avec
le pack) et le bout en bout sur serveur dédié avec le pack entre joueurs simulés ; il n'a pas encore été lancé hors développement. Il n'a ni photos ni FaceTime.

## Casino (lot C6) : la machine à sous, code du 16/12, pas encore dans un jar

Le lot C6 ajoute la machine à sous (fonction 120) : 1 bloc de large sur 2 de haut, trois rouleaux, une table de gains, un jackpot qui grossit.
Protocole réseau **39**. Elle ne se fabrique pas : l'équipe la prend dans l'onglet créatif du casino (ou `/give @s oneforallsurvival:slot_machine`)
et la pose ; elle est reliée au coffre du casino de qui la pose (même règle que la roulette). **Le modèle 3D est un gabarit de cubes** (le vrai modèle
Blender viendra plus tard).

- [ ] **CC-1 Poser** : un gérant pose la machine (un bloc libre au-dessus) : elle prend son casino. L'équipe sans statut retient d'abord un coffre. Seule
  l'équipe la casse (en créatif : accroupi). Casser pendant un tour paie le tirage ; **la cagnotte disparaît avec la machine** (notée au registre).
- [ ] **CC-2 Jouer** : clic droit, cliquer les jetons (clic droit pour en retirer, Maj : 5 d'un coup), « Tirer le levier » : la mise quitte l'inventaire,
  les trois rouleaux s'arrêtent l'un après l'autre (4 s), le résultat reste 2 s, puis les gains arrivent en jetons. À sentir : les rouleaux sont-ils
  lisibles de loin, dans le monde ? Le temps d'attente est-il bon ?
- [ ] **CC-3 Table de gains** : trois diamants = jackpot ; trois sept x200 ; trois BAR x80 ; trois cloches x40 ; trois citrons x20 ; trois cerises x10 ;
  deux cerises à gauche x3 ; une cerise sur le premier rouleau x1 (la mise est rendue). À décider : ces multiples ? (le rendement reste 92 % : le serveur
  règle le poids de la prune).
- [ ] **CC-4 Jackpot** : 2 % de chaque mise nourrissent la cagnotte affichée sur la machine et sur l'écran ; trois diamants la gagnent en entier à partir
  de 10 jetons misés (en proportion en dessous) ; elle repart de 20 jetons (offerts par la maison). Réglable dans `oneforallsurvival-casino.toml`,
  section `slots`. À décider : 2 %, 20 jetons, 10 jetons ?
- [ ] **CC-5 Bornes** : le gérant règle le minimum et le maximum (boutons - et + sous les jetons) dans les bornes de l'équipe.
- [ ] **CC-6 Comptes** : `/casino suivi` ajoute les machines et leur cagnotte ; `/casino registre` note chaque tour ; la cagnotte n'est pas en circulation.
- [ ] **À décider** : un joueur déconnecté retrouve ses gains ; une machine ne tourne que pour un joueur à la fois (les autres regardent).

## Casino (lot C8) : la triche des jeux et le contrôleur d'équité, code du 17/12, pas encore dans un jar

Le lot C8 ajoute les fonctions 122 et 123 : un gérant peut truquer ses jeux en secret, un policier peut le prouver. Protocole réseau **42**.
Le mod n'interdit rien : les suites (amende, retrait du statut, fermeture) se jouent en RP.

- [ ] **C8-1 Coulisses** : gérant, ouvre un de tes jeux : un onglet « Coulisses » apparaît à droite. Un client ne le voit pas. Choisis le sens, la force, applique.
- [ ] **C8-2 Sensation** : joue sur un jeu réglé « Léger » puis « Fort » : en léger, la triche se sent-elle trop ? En fort, assez ? (Forces choisies par l'agent.)
- [ ] **C8-3 La trace** : remets « Normal » avant un contrôle : le rapport liste quand même les changements sur 30 jours.
- [ ] **C8-4 Staff** : `/casino triche voir`, `/casino triche historique <casino>`, `/casino triche annuler <casino>`.
- [ ] **C8-5 Le contrôleur** : policier, fabrique-le à ton établi (4 lingots de fer, 1 vitre, 2 papiers, 1 redstone, 1 boussole). Clic droit sur un jeu, 4 secondes sans
  bouger. À décider : la recette ? la durée ?
- [ ] **C8-6 Le rapport** : est-il lisible ? Le verdict a besoin de 30 parties au moins.
- [ ] **C8-7 La preuve** : « Dresser le procès-verbal », puis clic droit sur une personne pour le joindre à son casier ; range-le dans un sac de preuves.
- [ ] **C8-8 Scène RP** : un gérant truque, un joueur se plaint, un policier contrôle et dresse le PV. Est-ce que ça se joue bien ?
- [ ] **À décider** : au blackjack le rapport ne donne pas de taux « normal » (il dépend de la façon de jouer) ; un joueur à visage caché est noté sans nom.

## Casino : les tables à plusieurs, départ automatique et jetons visibles, code du 17/12, pas encore dans un jar

Protocole réseau **43**. Les règles de paiement ne changent pas. Les anciennes options `countdownSeconds` sont ignorées :
elles sont remplacées par `countdownMinSeconds` (60) et `countdownMaxSeconds` (80), dans les sections `roulette` et `blackjack`.

- [ ] **CT-1 À plusieurs** : à deux sur la roulette, le second mise après le premier : le temps restant ne bouge pas, les deux
  sont comptés (« 2 joueur(s) à la table »). Si l'un ne peut pas cliquer près du point d'apparition, vérifie la protection du
  spawn du serveur (`spawn-protection` de `server.properties`) : elle bloque le clic droit des non-opérateurs.
- [ ] **CT-2 Départ seul** : avec une mise, la roulette part seule en 60 à 80 s ; sans mise, jamais. 60 à 80 s, est-ce trop
  long ou trop court ? Même rythme au blackjack (la donne). Le duel de dés et la machine à sous n'ont pas de minuterie.
- [ ] **CT-3 Jetons sur la roulette** : chaque joueur a sa couleur ; ses jetons sont sur ses cases, visibles de tous, y compris
  de quelqu'un qui arrive après la mise ; ils partent au paiement ou si on reprend sa mise. Les couleurs se distinguent-elles ?
- [ ] **CT-4 Jetons au blackjack et aux dés** : devant chaque place au blackjack (deux piles quand on double, une par main après
  un partage) ; au milieu de la table de dés.
- [ ] **CT-5 Lisibilité** : de ta place, lis-tu les numéros et les libellés des quatre tables et la table des gains de la machine
  à sous ? « Lancer dans N s » au-dessus de la roue te gêne-t-il ?
- [ ] **À décider** : au-delà de 4 joueurs sur une même case, les piles se superposent. Le tableau de la roulette a été agrandi en
  profondeur.

## Casino : les vrais modèles 3D (blackjack, dés, machine à sous), code du 17/12, pas encore dans un jar

Les trois gabarits de cubes sont remplacés par des modèles faits dans Blender, dans le style de la roulette. Emprise, collisions,
règles et paiements inchangés ; une table ou une machine déjà posée garde sa place.

- [ ] **CM-1 La salle** : les quatre jeux côte à côte vont-ils bien ensemble ? Quelque chose te gêne-t-il (le levier passé à
  droite du joueur, le sabot, le râtelier de la banque, le gobelet des dés, le mur à picots) ?
- [ ] **CM-2 Blackjack** : de ta place, les cartes et les jetons se lisent-ils ? Elles sont un peu plus petites qu'avant pour
  tenir entre les bourrelets. Essaie à cinq, avec un partage et un doublement.
- [ ] **CM-3 Dés** : le bord de la cuve cache-t-il les dés ou les mises depuis les côtés ? Les dés roulent-ils sans traverser ?
- [ ] **CM-4 Machine à sous** : les rouleaux, la cagnotte et le tableau des gains se lisent-ils ? La machine plaît-elle de dos
  et de côté ?
- [ ] **CM-5 Les quatre sens** : pose chaque jeu tourné des quatre côtés et joue une manche : rien ne doit flotter ni
  s'enfoncer.
- [ ] **CM-6 Fluidité** : avec plusieurs tables et machines à l'écran, sens-tu une baisse d'images par seconde ? (Non mesuré.)

## Chicha (features 124 à 128 et 139), code du 17/12, pas encore dans un jar

Trois chichas (1, 2 et 4 tuyaux), à la table de craft ordinaire. Charge : clic droit avec le tabac à chicha, puis avec du
charbon de bois. Clic droit main vide : on prend un tuyau ; on maintient le clic droit pour aspirer, on relâche pour souffler.

- [ ] **CH-1 Les trois modèles** : posées côte à côte et contre un mur, te plaisent-elles ? Le modèle à deux tuyaux est mon
  choix (il n'était pas au cahier).
- [ ] **CH-2 Les couleurs** : clic droit avec un colorant sur la chicha posée. Les 16 teintes du verre et du tuyau sont-elles
  jolies, de jour et de nuit ? Faut-il aussi la teindre à l'établi ou la laver ?
- [ ] **CH-3 Le tuyau** : le ruban part-il bien du bon endroit, en première et en troisième personne, des quatre sens de
  pose ? Sa forme qui pend te convient-elle ?
- [ ] **CH-4 La bouffée** : la durée d'aspiration (3 s au plus), le bouillonnement, la braise qui s'éclaire et la taille du
  nuage sont-ils bons ? Le geste du bras est celui d'une boisson.
- [ ] **CH-5 Trop fumer** : à 8 bouffées en 2 minutes, nausée de 8 s (30 s au plus). Trop fort, trop faible ?
- [ ] **CH-6 À plusieurs au micro** : à quatre sur la grande, voyez-vous les quatre fils sans confusion ? (Prouvé à deux
  vrais clients au plus ; les quatre prises le sont par essai serveur.)
- [ ] **CH-7 À décider** : 30 / 60 / 100 bouffées par charge et les trois recettes.

## Tabac, alcool et drogues (17/12)

Ce que les essais automatiques ne disent pas : si c'est agréable, lisible et bien dosé. Tout est neuf, rien n'a encore été
essayé dans ton jeu.

- [ ] **SU-1 Plantes** : casse de l'herbe jusqu'à trouver des graines de tabac et d'herbe-songe ; poudre d'os sur l'herbe ;
  cherche les plants sauvages (plaines, savanes, bords de rivière, dans des chunks neufs). Les cultures sont-elles
  reconnaissables à chaque étage ?
- [ ] **SU-2 Champignon des ruines** : il pousse à l'ombre près des mécanismes anciens. Le trouve-t-on assez, ou trop peu ?
- [ ] **SU-3 Séchage** : au four (2 min) et au séchoir (30 s), puis tabac à chicha à la table (2 séchés + 1 sucre).
- [ ] **SU-4 Cigarette et cigare** : briquet dans l'autre main, clic droit pour allumer, maintenir pour aspirer, relâcher.
  Le nuage plaît-il ? Une cigarette tenue allumée se consume seule : la durée (30 s par bouffée) est-elle bonne ?
- [ ] **SU-5 Pipe** : tabac séché dans l'autre main, clic droit pour charger, allume, fume 8 fois.
- [ ] **SU-6 Ivresse** : bois jusqu'au palier 5. La vue trouble, la marche qui dévie et le malaise sont-ils supportables ?
  À deux, voit-on l'autre tanguer ?
- [ ] **SU-7 Café et lait** : un café ôte un palier, le lait remet à zéro.
- [ ] **SU-8 Tonneau** : en citoyen, brasse bière, cidre, vin et moût de canne. La bouteille compte-t-elle bien 4 verres ?
- [ ] **SU-9 Alambic** : sur un feu de camp, puis au charbon sans feu. Sans écran : les messages suffisent-ils ?
- [ ] **SU-10 Herbe-songe** : roulé puis gâteau (l'effet du gâteau arrive après une minute). Les couleurs et les sons
  étouffés sont-ils bien dosés, sans mal au cœur ?
- [ ] **SU-11 Labo** : la fumée verte se voit-elle assez de loin pour qu'un voisin la repère ?
- [ ] **SU-12 Poussière d'épave** : montée puis descente ; l'écran assombri reste-t-il jouable ?
- [ ] **SU-13 Dépistage** : à deux, en policier (moins de 2 blocs) : accepte, refuse, et menotté.
- [ ] **SU-14 Procès-verbal** : le livre se lit-il bien ? Retrouve la ligne au casier.
- [ ] **SU-15 Charbon actif** : en médecin, sur un joueur ivre ou en descente ; vérifie la ligne au dossier.
