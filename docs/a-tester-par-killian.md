# À tester par Killian

Liste tenue à jour au fil du développement. Chaque ligne dit quoi faire, ce qu'on doit voir, et ce qui n'a pas pu être
prouvé sans toi. Coche quand c'est vu. Dernière mise à jour : 03/12/2026.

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

### D. Décisions ouvertes pour toi (`.superpowers/sdd/2026-12-02-lot-t4-photos-facetime/questions.md`)

La réponse recommandée est appliquée en attendant. Le fichier contient les 19 questions ; celles-ci demandent ton avis avant l'export.

- [ ] **1. Viseur plein écran** (l'écran du téléphone se ferme, on vise à la souris) et **2. selfie à la troisième personne** : d'accord ? Ce sont les gestes de A1 et A3.
- [ ] **5. Quotas** : 60 photos gardées par joueur, 3 000 sur le serveur, 6 par minute, 200 dans une galerie. Réglables (`photosPerPlayer`, `photosServerMax`,
  `photosPerMinute`, `galleryMax`).
- [ ] **12. FaceTime, une caméra par côté** : chacun allume la sienne, on ne voit l'autre que s'il a allumé la sienne.
- [ ] **18. Protocole 15** : tous les joueurs doivent mettre à jour en même temps que le serveur.
- [x] **19. Sauvegarde des photos** (décision du 03/12/2026 : plafonds gardés tels quels, ~3 Gio au pire) : elles vivent sur le disque du serveur de jeu. **Depuis la tâche 12 (photos à la taille de l'écran du joueur, décision du 02/12), l'ancien chiffre « environ 190 Mio au pire (3 000 x 64 Kio) » est faux** : le plafond d'une photo est maintenant 1 Mio (`photoMaxBytes` 1 048 576) et les quotas en nombre n'ont pas changé, donc au pire **60 Mio par joueur** (60 x 1 Mio) et **environ 3 Gio pour le serveur** (3 000 x 1 Mio). En pratique une photo de 1080p mesurée fait 0,3 à 0,5 Mio (1280 x 720 : 0,17 à 0,27 Mio), soit environ 0,9 à 1,5 Gio pour 3 000 photos (estimation à partir de ces mesures) ; le 4K n'est pas mesuré (estimé : 1 Mio, qualité baissée pour tenir). Acceptable pour la production, et faut-il
  les sauvegarder à part ? (recommandé : oui, sans sauvegarde à part, comme le monde)

## Export

**Pas d'export de jar pour ce lot** : les questions 1, 5, 12, 18 et 19 attendent ta réponse (une réponse différente changerait le protocole, les quotas ou
le comportement), et l'essai A2 (shaders) est la seule chose qui peut encore casser les photos chez les joueurs. Un export `export/<date>-photos/` se fera après
tes réponses, protocole 15, avec un `LISEZ-MOI.md`.

Dernier export : `export/2026-12-01-messages/` (protocole 14, messages inclus, correctif du non lu au renvoi). Il a passé JUnit (1 460), les GameTests (1 304, sans et avec
le pack) et le bout en bout sur serveur dédié avec le pack entre joueurs simulés ; il n'a pas encore été lancé hors développement. Il n'a ni photos ni FaceTime.
