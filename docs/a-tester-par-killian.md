# À tester par Killian

Liste tenue à jour au fil du développement. Chaque ligne dit quoi faire, ce qu'on doit voir, et ce qui n'a pas pu être
prouvé sans toi. Coche quand c'est vu. Dernière mise à jour : 01/12/2026.

**Jars** : `export/2026-12-01/client/` (deux jars : mod + earlywindow) et `serveur/`. Ils **ne contiennent pas encore** les
messages (protocole 14) : un export plus récent suivra (voir « Export à venir » en bas).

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

## Messages (lot T3) : à partir de l'export à venir

- [ ] Écrire à un second joueur (deux vrais joueurs, deux opérateurs ou le même) : le message arrive, pastille de non lus
  sur l'icône, bandeau dans la page ou barre d'action « Message de … » + son si l'écran est fermé.
- [ ] « X écrit… » apparaît chez l'autre pendant la saisie.
- [ ] Couper l'antenne ou passer en mode avion : le message part en bulle rouge « Non distribué » ; rétablis, « Renvoyer » : il repart.
- [ ] Écrire à un joueur hors ligne : le message l'attend à sa reconnexion.
- [ ] Supprimer une conversation (confirmation) : seule ta carte la perd.
- [ ] Repli sans MCEF : même chose en interface Minecraft (pas de choix de contact, numéro seulement).
- [ ] **Décision à prendre** : un numéro existant hors ligne reçoit le message, un numéro inconnu donne « non distribué » : on
  peut deviner qu'un numéro existe. À laisser ou à rendre indiscernable ?

## Appels et urgences (lot T3, déjà dans les jars du 27/11 et du 28/11)

- [ ] Appel à deux vrais joueurs avec de vrais micros : la voix passe, haut-parleur à 8 blocs, grésillement à une barre.
- [ ] 17 et 15 : le policier ou le médecin connecté sonne et reçoit la position.
- [ ] Couper l'antenne de l'autre en plein appel : l'appel s'arrête avec un message ; rétablir et rappeler.

## Export à venir

À compléter quand un nouveau jar est exporté.
