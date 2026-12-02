# À tester par Killian

Liste tenue à jour au fil du développement. Chaque ligne dit quoi faire, ce qu'on doit voir, et ce qui n'a pas pu être
prouvé sans toi. Coche quand c'est vu. Dernière mise à jour : 01/12/2026.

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

## Photos et FaceTime (lot T4, à venir)

Rien à essayer encore : le lot n'est que planifié
([plan du 02/12](superpowers/plans/2026-12-02-lot-t4-photos-facetime.md)). Les essais précis seront écrits ici à la
livraison. Il faudra alors tester :
- l'appareil photo (viseur, photo et selfie sans interface), la galerie du téléphone et le quota de photos ;
- le partage d'une photo dans Messages, entre deux vrais joueurs ;
- le retrait d'une photo par l'équipe (`/phone photos …`) et le journal des envois ;
- FaceTime entre deux vrais joueurs avec de vrais micros : le personnage de l'autre, sa skin, ses mouvements de tête,
  la voix, la consommation des antennes et de la batterie ;
- la fluidité du jeu pendant une minute de FaceTime, sur ton PC (fenêtre 2560 × 1440) ;
- le repli sans MCEF (mêmes gestes en interface Minecraft).

## Export

Dernier export : `export/2026-12-01-messages/` (protocole 14, messages inclus, correctif du non lu au renvoi). Il a passé JUnit (1 460),
les GameTests (1 304, sans et avec le pack) et le bout en bout sur serveur dédié avec le pack entre joueurs simulés ; il n'a pas encore
été lancé hors développement. Un export plus récent sera ajouté ici.
