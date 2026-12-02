# À tester par Killian

Liste tenue à jour au fil du développement. Chaque ligne dit quoi faire, ce qu'on doit voir, et ce qui n'a pas pu être
prouvé sans toi. Coche quand c'est vu. Dernière mise à jour : 02/12/2026.

**Jars** : `export/2026-12-01-messages/` (`client/` : mod + earlywindow ; `serveur/` : mod), protocole **14**, code `208982e`.
Client et serveur se mettent à jour **ensemble** (un client du 13 est refusé). Les jars du 01/12 (`export/2026-12-01/`) sont au protocole 13,
sans les messages. Le détail (sha1, ce qui change, ce qui est vérifié ou non) est dans `export/2026-12-01-messages/LISEZ-MOI.md`.

## Déjà livrés, jamais essayés dans ton jeu (jar du 01/12)

- [ ] **Parler téléphone ouvert** : avec ta touche de voice chat « push to talk » sur le clavier (pas la souris), ouvre le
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

- [ ] Écrire à un second joueur (deux vrais joueurs, deux opérateurs ou le même) : le message arrive, pastille de non lus
  sur l'icône, bandeau dans la page ou barre d'action « Message de … » + son si l'écran est fermé.
- [ ] « X écrit… » apparaît chez l'autre pendant la saisie.
- [ ] Couper l'antenne ou passer en mode avion : le message part en bulle rouge « Non distribué » ; rétablis, « Renvoyer » : il repart.
- [ ] Écrire à un joueur hors ligne : le message l'attend à sa reconnexion.
- [ ] Supprimer une conversation (confirmation) : seule ta carte la perd.
- [ ] Repli sans MCEF : même chose en interface Minecraft ; « Nouveau » offre le numéro **et** la liste des contacts du carnet
  (clic sur un contact = son fil ; molette si plus de contacts que de place). Pas encore vu en vrai client (code du 02/12).
- [ ] Repli sans MCEF, Réglages : ligne « Face ID : oui/non ». Couper = un clic. Activer = tape d'abord le code actuel dans le champ
  « code actuel », puis clique la ligne (sans code : « Code actuel requis pour Face ID. »). Pas encore vu en vrai client.
- [ ] Casser le tableau de la mairie (ou le trésor) en ingénieur **sans** l'outil de maintenance : le refus nomme maintenant l'outil.
- [ ] Registre du trésor (`/treasury`, onglet du tableau) : « taxe sur l'électricité » et « taxe sur la vente à un étal » s'écrivent avec leurs accents.
- [ ] **Décision à prendre** : un numéro existant hors ligne reçoit le message, un numéro inconnu donne « non distribué » : on
  peut deviner qu'un numéro existe. À laisser ou à rendre indiscernable ?

## Appels et urgences (lot T3, déjà dans les jars du 27/11 et du 28/11)

- [ ] Appel à deux vrais joueurs avec de vrais micros : la voix passe, haut-parleur à 8 blocs, grésillement à une barre.
- [ ] 17 et 15 : le policier ou le médecin connecté sonne et reçoit la position.
- [ ] Couper l'antenne de l'autre en plein appel : l'appel s'arrête avec un message ; rétablir et rappeler.

## Photos : appareil photo et galerie (lot T4, tâches 5 et 6, code du 02/12, pas encore dans un jar)

Pas dans les jars du 01/12. Protocole **15** : client et serveur se mettent à jour ensemble. Vu en vrai client de
développement (page MCEF et repli, monde solo) ; **jamais** avec Embeddium, Oculus ni des shaders, ni sur serveur dédié,
ni avec ta souris.

- [ ] **Viseur** : téléphone en main, déverrouillé, touche l'icône « Appareil photo » : l'écran se ferme, le monde est plein
  écran **sans main, sans barre d'objets, sans viseur du jeu** ; un cadre blanc (quatre coins), un point rouge « PHOTO »,
  un déclencheur rond et l'aide en bas. Tu marches et tu vises à la souris.
- [ ] **Photo** : clic gauche : un flash, un clic, « Envoi… » puis « Photo enregistrée ». La photo ne contient **ni main,
  ni interface, ni cadre**. Rien n'est cassé par le clic.
- [ ] **Avec le pack des joueurs (Embeddium, Oculus)** : refais une photo, **avec** puis **sans** shaders. C'est le point que
  je n'ai pas pu lancer : la capture lit l'image du monde juste avant la main (`AFTER_LEVEL`) ; si Oculus la change, la
  photo sera fausse (noire, sans ombres, avec la main…). Dis ce que tu vois.
- [ ] **Selfie** : clic droit bascule « SELFIE » (la caméra passe devant toi), clic gauche prend la photo : on te voit de
  face, sans interface. Clic droit revient en photo. L'aperçu est ce qui part.
- [ ] **Sortir** : Échap revient au téléphone (accueil, déverrouillé). Ouvrir un autre écran (inventaire, chat) ferme le
  viseur **et** le téléphone. Poser le téléphone ou changer de case pendant le viseur ferme tout avec « Le téléphone n'est
  plus en main ». Oublier le viseur ouvert plus de 5 minutes : « Le viseur est resté ouvert trop longtemps ».
- [ ] **Batterie** : le viseur dépense comme un écran allumé (2 FE par tic). Batterie vide : plus d'appareil photo.
- [ ] **Vitesse** : 7 photos en une minute : la septième dit « Attends un peu » ; 60 photos gardées : « Mémoire pleine ».
  Au début de chaque photo, regarde si ta souris a bougé pendant la prise (elle ne doit pas).
- [ ] **Photos** (icône « Photos ») : la grille montre tes photos, la plus récente en premier, « Selfie » sur les selfies ;
  appuyer sur une photo l'ouvre en grand, avec la date ; la corbeille demande confirmation puis la retire **de ce
  téléphone** (elle vit encore tant qu'un message la cite, puis le balayage la supprime). Défilement avec 20 photos et plus.
- [ ] **Deux copies du même téléphone** (créatif) : la galerie est la même.
- [ ] **Équipe** : `/phone photos de <joueur>`, `/phone photos retirer <id>` : la photo regardée affiche « Photo retirée
  par l'équipe » et disparaît de la grille ; le joueur reçoit un message sans ton nom. `/phone photos voir <id>` ouvre la
  photo en grand chez toi (bouton « Fermer ») ; `/phone photos journal` donne l'auteur et la taille de chaque envoi.
- [ ] **Repli sans MCEF** : mêmes gestes en interface Minecraft : « Appareil photo », « Photos » (une photo à la fois :
  « Précédente », « Suivante », « Supprimer » puis « Confirmer », « Retour »), flèches gauche et droite au clavier.
  À regarder à la plus petite fenêtre (320 × 240 d'interface) et en grande échelle.
- [ ] **FaceTime** : pas encore livré (tâches 8 et 9).

## Partager une photo dans Messages (lot T4, tâche 7, code du 02/12, pas encore dans un jar)

Même protocole **15**. Vu en vrai client de développement (page MCEF et repli, monde solo, un correspondant simulé) et en
GameTests à deux joueurs ; **jamais** à deux vrais joueurs sur un serveur, ni sur le mini PC, ni avec le pack côté client.

- [ ] **Partager** : Photos, ouvre une photo en grand, bouton bleu « Partager » en bas : Messages s'ouvre sur « Envoyer la
  photo à… » (le bouton du haut devient « Annuler ») ; touche une conversation : la photo part, tu la vois dans la bulle.
  Une nouvelle conversation (le crayon, un numéro ou un contact) la reçoit aussi. « Annuler » : rien ne part.
- [ ] **Reçue chez l'autre** : l'autre joueur voit l'image dans la bulle (190 px, avec ta légende s'il y en a une) et, dans
  la liste, « Photo » à la place du texte. Il n'a rien d'autre à faire : il la voit sans l'avoir dans sa galerie.
- [ ] **Enregistrer** : sous une photo reçue, « Enregistrer » la met dans **sa** galerie (« Photo enregistrée », puis la
  mention devient « Enregistrée »). Elle ne compte pas dans **son** quota de 60 photos : c'est toujours celui de l'auteur.
  Galerie pleine (200) : « Galerie pleine ».
- [ ] **Sans réseau** : mode avion chez l'expéditeur : « Non distribué » **avec** la photo ; le réseau revenu, « Renvoyer »
  la livre (même message, pas de doublon).
- [ ] **Énergie** : un message avec photo coûte **400 FE** à chaque antenne du trajet (100 pour un texte) ; à relever sur la
  réserve des antennes (réglage `antennaPhotoMessageFe`).
- [ ] **Frein** : les photos comptent dans les 20 messages par minute.
- [ ] **Retrait par l'équipe** : `/phone photos retirer <id>` d'une photo envoyée : chez les deux joueurs la bulle dit
  « Photo retirée » (page) ou « [Photo retirée] » (repli), « Enregistrer » disparaît, et l'auteur retrouve sa place au quota.
- [ ] **Durée de vie** : supprimer la photo de sa galerie ne la retire pas des messages ; elle disparaît du serveur
  seulement quand plus aucune galerie ni aucun fil ne la cite (balayage à minuit, une photo de moins de 5 minutes reste).
- [ ] **Repli sans MCEF** : Photos, « Partager » (nouvelle ligne de boutons) ouvre la liste des conversations ;
  dans un fil, « [Photo] » (en bleu clair) se touche : la photo s'ouvre avec « Enregistrer » et « Retour ». À regarder à
  320 × 240 d'interface.

## FaceTime (lot T4, tâches 8 et 9 : serveur et client, code du 02/12, pas encore dans un jar)

Même protocole **15**. Prouvé en GameTests à deux joueurs simulés et par l'essai réel d'un seul client (un correspondant simulé qui tourne
la tête et « parle » par un micro simulé) ; **jamais avec deux vrais joueurs ni la vraie voix**. À essayer à deux, avec le pack :

- [ ] **Bouton Caméra** : pendant un appel décroché, l'écran d'appel montre « Silence », « Haut-parleur » et « Caméra » (blanc quand ta
  caméra est allumée, grisé téléphone verrouillé). Allume : l'autre te voit, pas l'inverse ; ton écran dit « La caméra de X est
  coupée » avec ta vignette en bas à droite du cadre. Pendant la sonnerie ou un appel au 17 / 15 : pas de bouton.
- [ ] **Le personnage de l'autre** : quand il allume la sienne, son personnage apparaît dans le cadre (**sa vraie skin**, large ou fine :
  c'est le point jamais vu, le profil de skin ne se télécharge qu'avec une vraie session Mojang), tête et regard comme les siens ; un
  anneau vert pulse quand il parle et s'éteint en une seconde. Regarde si le nom flotte au-dessus de sa tête (il ne doit pas) et si
  Quick-Skin change quelque chose.
- [ ] **Depuis un contact** : dans l'appli Téléphone, Contacts, l'icône caméra bleue à côté de « i » appelle en FaceTime (ta caméra
  s'allume au décroché) ; s'il refuse, rien ne reste. Au repli : le numéro tapé puis « FaceTime » (à côté d'« Appeler »).
- [ ] **Repli sans MCEF** : mêmes gestes ; le cadre (personnage, ligne « caméra coupée », vignette) tient de 320 x 240 aux grands écrans ;
  à 320 x 240 le cadre est petit (50 pixels de haut environ) : dis s'il reste lisible.
- [ ] **Énergie** : sur l'écran d'une antenne du trajet, la consommation passe de **9** à **24 FE/t** dès qu'une caméra est allumée
  (même si les deux le sont), revient à 9 quand les deux sont coupées et à zéro au raccroché.
- [ ] **Batterie** : en FaceTime, le téléphone se vide deux fois plus vite qu'en appel (4 FE/t au lieu de 2), écran ouvert ou fermé.
- [ ] **Fluidité** : une minute en FaceTime sur ta machine, avec le pack (Embeddium, Oculus, shaders si tu les utilises) : le jeu
  reste-t-il fluide ? Le scénario mesuré (voir `docs/verifications/lot-t4.md`) n'a pas ces mods de rendu.
- [ ] **Fin d'appel** : raccrocher, partir, mourir, changer de dimension, sortir de la zone : la consommation de l'antenne redevient
  normale dans la seconde, et le cadre disparaît.

## Export

Dernier export : `export/2026-12-01-messages/` (protocole 14, messages inclus, correctif du non lu au renvoi). Il a passé JUnit (1 460),
les GameTests (1 304, sans et avec le pack) et le bout en bout sur serveur dédié avec le pack entre joueurs simulés ; il n'a pas encore
été lancé hors développement. Un export plus récent sera ajouté ici.
