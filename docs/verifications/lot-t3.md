# Vérifications du lot T3 : appels, messages et urgences

Plan : [2026-11-27-lot-t3-appels-messages](../superpowers/plans/archive/2026-11-27-lot-t3-appels-messages.md).
Lot **en cours** : les appels (feature 93, haut-parleur compris), les urgences (95) et leur repli Minecraft sont
écrits et vus en jeu ; les **messages (96)** sont écrits (tâches 9 et 10) et joués de bout en bout sur serveur dédié avec
le pack (tâche 11, plus bas) ; l'essai de la voix à deux clients reste à faire. Wiki mis à jour et jars exportés pour un essai sur serveur le 27/11 (voir plus bas).

## Ce qui est livré

| Partie | Commits | Contenu |
|---|---|---|
| Condition d'entrée | `21571d1`, `b497198` | Le blocage du code double à chaque série ratée (60 s à 1920 s puis `lockoutMaxSeconds`, 3600 s) ; niveau sauvegardé, remis à 0 par un bon code ou un effacement ; temps affiché en minutes au-delà de 119 s |
| Carnet de la carte | `fafe650`, `b668234` | 100 contacts et 50 récents par carte, suivant son identifiant ; au plus 2048 carnets (ceux de cartes désactivées partent d'abord) |
| Appels (serveur) | `ae76996`, `9fb39cb` | Composer, sonner, décrocher, refuser, raccrocher ; fin sur départ, mort, changement de dimension, téléphone ou carte retirés, zéro barre, arrêt ; trafic d'antenne fermé en un seul point ; 10 compositions par minute |
| Paquets et sonnerie | `fa3d996`, `a84aa0c` | Protocole `12` ; sonnerie audible à 8 blocs, bip pour l'appelant ; batterie consommée pendant l'appel, écran fermé compris |
| Application Téléphone | `27e7b54`, `b494946`, `e1cedf7` | Récents, contacts, clavier, appel entrant (verrouillé aussi), sortant, en cours, île dynamique, message de fin |
| Urgences | `09dffa8`, `4323ee0`, `d575ad8` | 17 et 15 sans carte, écran verrouillé compris ; secours connectés avec le rôle, premier qui répond ; position aux seuls secours ; « Aucun service disponible », « Aucune réponse » après 30 s ; un appel par minute et par joueur ; journal de 200 entrées (`/phone urgences`) |
| Repli Minecraft | `8423d28`, `7926dbb` | Appels et urgences sans MCEF : appel entrant, en cours, clavier, 17 et 15, « Urgence » sur l'écran verrouillé (ni contacts ni récents) |
| Voix | `c18ac98`, `d6ada47` | Simple Voice Chat 2.6.22 **obligatoire** (serveur et clients) ; appel privé, silence, haut-parleur (entendu à 8 blocs, capte à 16), grésillement à une barre ; la proximité n'est jamais coupée |

## Ce qui est prouvé

- JUnit : 1260 essais, 0 échec (dernier passage, `c9b162f`).
- GameTests sans le pack : « All 1240 required tests passed » (`c9b162f`, 08:59 à 09:01, rapport de l'auteur). Chaque tâche a vu ses mutations rouges
  (rapports de tâche).
- Page : vue dans un navigateur à 390 × 844 sur une copie sans CSP (captures et touchers), puis en jeu.
- Chaque tâche relue par un relecteur distinct en lecture seule, constats importants corrigés ; revue d'ensemble de
  la partie livrée (serveur et voix, pas la page ni le repli côté client) : **approuvée**, deux de ses trois mineurs
  corrigés (`c9b162f` : batterie des urgences qui sonnent, copie chargée trouvée).

## Dans un vrai client (tâche 11a, 27/11, 07:14 à 07:30)

Monde solo, client avec MCEF, correspondant simulé côté serveur, vrais clics sur les boîtes de la page, chaque étape
relue au serveur : **« TOUT PASSE, 81 pas », 20 images** (troisième lancement).

- Contact « Zoé Hélène » saisi dans le champ natif (accents relus), présent au serveur.
- Appel composé au clavier : sonnerie au serveur ; décroché : minuteur, silence et haut-parleur relus au serveur.
- Île dynamique touchée au centre : retour à l'appel ; raccroché : « Appel terminé », consommation des deux antennes
  revenue à celle d'avant l'appel.
- Appel entrant écran déverrouillé et verrouillé, refusé puis accepté verrouillé ; numéro inconnu : message.
- Bouton vert à champ vide pendant un appel : retour à l'appel, « Déjà en appel », rien d'envoyé.

Le premier lancement a été coupé par le coupe-circuit : la fenêtre a pris le premier plan 40 ms (utilisateur absent,
curseur intact), à cause d'un jar de fenêtre périmé dans `run/mods` ; corrigé (`fbe3c34` : chaque lancement d'automate
recopie le jar frais). La recopie à partir d'un jar réellement périmé n'a pas été revue. Les deux lancements suivants :
aucune alerte. Non essayés : Entrée et Échap du vrai clavier, appel manqué, sonnerie entendue.

### Urgences et repli (tâche 11b, 27/11, 08:40 à 08:43)

Deux lancements, coupe-circuit sans alerte. **MCEF, 48 pas, TOUT PASSE** : écran verrouillé, « Urgence », « Police
17 » touché sur sa boîte, policier simulé qui décroche, appel actif relu au serveur, raccroché ; puis appel entrant
répondu. **Repli sans MCEF, 45 pas, TOUT PASSE** : le même parcours par les widgets de l'écran ; le plantage trouvé
en relecture (bouton retiré gardant le focus du clavier) rejoué : Espace n'agit plus. « Secours 15 », la position
chez le secours et la voix d'une urgence ne sont pas joués.

## Serveur dédié avec le pack (27/11, `3b0d8fd`, 09:09 à 09:29)

Les étapes d'essai de bout en bout existantes (aucune étape neuve pour les appels), coupe-circuit sans alerte.

| Passage | Résultat |
|---|---|
| Complet, monde neuf | 138 PASS puis 1 échec sur la cache enterrée (lot 7, instabilité connue) : arrêté avant le téléphone |
| Étape du téléphone seule (réseau, antenne, cartes), monde neuf | **TOUT PASSE, 57 PASS** |
| Relance de cette étape | **TOUT PASSE, 12 PASS** |

Le serveur dédié et le client démarrent donc avec Simple Voice Chat obligatoire et le protocole `12`.

## Wiki et export (27/11, à la demande de Killian)

- Wiki : fiches « Appel vocal » et « Urgences » passées « En jeu », deux fiches tuto (antenne ; ligne et appels),
  blocage croissant, batterie en appel, relais. Les messages restent « Prévu ».
- Export dans `export/2026-11-27/` (non versionné) : `./gradlew build earlyWindowJar`, 1260 essais JUnit et 95 de la
  fenêtre de chargement, 0 échec ; code inchangé depuis `c9b162f` (celui des 1240 GameTests).
- `oneforallsurvival-0.1.0.jar` (SHA-256 `cb99583f…`) : manifeste des quatre configurations de mixins, refmap,
  noms remappés, aucune classe d'essai, page du téléphone identique aux sources. **Jamais lancé hors développement.**
- Les affirmations du tuto sur les connecteurs et l'alternateur de Crafts & Additions viennent de la lecture du
  jar 1.3.3 et de sa configuration ; seul le fil depuis un générateur créatif a été joué (lot T2).
- Pack des joueurs relevé en lecture sur le mini PC : mods requis présents, `oneforallsurvival` absent.

## Non prouvé et limites

- **La voix n'a jamais été entendue** : aucun essai avec deux clients et de vrais micros ; le vrai puits Simple Voice
  Chat (`SvcSink`) n'est gardé que par la lecture de ses références (`09dffa8`) ; codec Opus jamais exécuté.
- Aucun essai à deux vrais clients : le correspondant et les secours sont simulés côté serveur.
- Les mondes sont lus au démarrage du serveur vocal : une dimension créée plus tard n'aurait pas de haut-parleur.
- Aucun appel joué sur serveur dédié avec le pack ; aucun passage complet vert depuis le lot (voir ci-dessus).
- Repli : à 320 × 240, la ligne d'un secours (nom, position, minuteur) peut être coupée (estimation, relecture) ;
  clavier sans ligne visible tant que le numéro est vide ; « Appel terminé » en rouge.
- Un second appel d'urgence pendant qu'un premier sonne ne sonne pas chez les secours déjà occupés (question 17).

- Deux copies d'un téléphone : côté urgences, la première trouvée est encore prise avant de regarder sa batterie
  (lu, non essayé) ; une dimension créée après le démarrage du serveur vocal n'a pas de haut-parleur.

## Décisions prises en autonomie (à confirmer)

Voir `.superpowers/sdd/2026-11-27-lot-t3-appels-messages/questions.md`, reprises dans la discussion du 27/11.

## Pour le pack

- **Simple Voice Chat devient obligatoire sur le serveur de jeu** (`voicechat` dans `mods.toml`,
  `[1.20.1-2.6.22,1.20.1-2.7)`) : le serveur ne démarrera pas sans lui. Seul le pack des joueurs a été vérifié
  (2.6.22 présent). Port UDP vocal à ouvrir (24454 par défaut).
- Client et serveur se livrent ensemble : protocole `12` au lot des appels, `14` avec les messages (tâche 10).

## Application Messages : paquets, page, repli (tâche 10, 01/12)

- Protocole réseau `14` (ids 34 et 35) : `PhoneMessageActionPacket` (`SEND`, `RESEND`, `OPEN`, `DELETE`, `TYPING`, `LIST`) et `PhoneMessageStatePacket` (liste, fil, issue d'un envoi, « X écrit… »), bornés à la construction, `toString` sans numéro ni texte. Un client du 13 est refusé (`unClientDUnAncienProtocoleEstRefuse`).
- Serveur : `MessageActions` revérifie session, téléphone en main, verrou, frein (écrire, renvoyer, supprimer seulement) ; `MessageUpdates` pousse la liste à la livraison (écran fermé compris), « Message de … » en barre d'action et le son déjà employé pour une offre de numéro (`NOTE_BLOCK_CHIME`, aucun nouveau son).
- Preuves : JUnit 1459 essais, 0 échec ; GameTests 1304 sur 1304 sans puis avec le pack (8 nouveaux, lot `telephone_messages_gestes`) ; deux mutations vues rouges (verrou retiré : `unGesteSansLeTelephoneEnMainOuVerrouilleEstRefuse` ; `markRead` retiré : `ouvrirMarqueLuEtRendLeFil`) ; client réel `TelephoneShots` mode `messages`, page (MCEF) puis repli, 0 échec, captures regardées (`run/frames-wiki-messages`, `run/frames-messages-repli`).
- Non prouvé : le son et la barre d'action « Message de » (relus au serveur, jamais vus ni entendus), le bandeau « Message de » de la page quand un autre écran est ouvert, tout essai à deux vrais joueurs, le serveur dédié. Les textes de la page sont en français dans le HTML (aucun mécanisme de langue dans la page, comme les autres applis) ; ceux du repli et du serveur sont en `fr_fr` et `en_us`.
- Le wiki (article « Envoyer un message ») est contrôlé (`check_wiki` 0 erreur, `shoot_wiki` 0 défaut) mais n'a pas eu la relecture par un autre agent exigée par `docs/wiki-instructions.md` : à faire avant de pousser le commit du wiki.

## Messages sur serveur dédié avec le pack (tâche 11, 01/12 au 02/12)

**Étape neuve** dans l'étape du téléphone (`E2eTelephone.messages()`, commandes de console `e2etel msg ...` et `e2etel protocole` dans `E2eTelephoneServeur`, développement seulement) : Usager (Mairie) et Fondatrice (Lagon), joueurs simulés, jouent l'application Messages **par les vrais paquets** `PhoneMessageActionPacket` (session, verrou et frein relus par le serveur). Les réponses ne portent ni numéro ni texte : des tailles, des sens, des états, des clés de langue ; les textes envoyés sont des mots de code fixes (« Essai T3 un »).

Ce que l'étape joue, relu au serveur à chaque pas :

| Geste | Relevé |
|---|---|
| Usager écrit, écran de Fondatrice fermé | `DELIVERED`, texte rangé tel quel, un exemplaire `OUT.SENT` chez Usager et un `IN.SENT` non lu chez elle (même fil des deux côtés) ; l'expéditeur reçoit issue, fil et liste ; elle reçoit la liste seule, « Message de … » en barre d'action et le son (`note_block.chime`) |
| « Écrit… » | écran fermé : aucun signal ; écran ouvert et déverrouillé : signal `TYPING` |
| Fondatrice ouvre la conversation | non lu 1 → 0, fil et liste renvoyés |
| Réponse de Fondatrice, écran d'Usager ouvert | livrée, liste à jour, ni barre d'action ni son |
| Source de Lagon coupée (antenne hors tension) | `UNDELIVERED`, clé `relay.callee_antenna_down`, message gardé chez Usager seul (`OUT.UNDELIVERED`), rien chez Fondatrice, aucune liste poussée |
| Source rétablie, « Renvoyer » | `DELIVERED`, même identifiant, le message passe à `OUT.SENT`, un `IN.SENT` non lu chez Fondatrice |
| Fondatrice déconnectée, Usager lui écrit | `DELIVERED`, gardé pour elle ; à sa reconnexion le fil est là, 2 non lus, remis à 0 à l'ouverture |
| Canal du mod | version `14` ; Forge refuse 10, 11, 12 et 13 et accepte 14 (voir la limite plus bas) |
| Relance du serveur (`-Pe2eHorloge`, un jour de plus) | fil d'Usager et son miroir chez Fondatrice (hors ligne) relus **identiques** (4 messages, sens, états, non lus) ; puis, l'opérateur de Lagon supprimé : un message d'Usager à Fondatrice reste `UNDELIVERED`, clé `relay.callee_operator_removed` |

### Passages (serveur dédié `runServer`, client `runE2eClient` avec le pack, second écran, coupe-circuit sans alerte)

| Passage | Heure | Résultat |
|---|---|---|
| Étape du téléphone seule, monde neuf (premier jeu de l'étape) | 23:34 à 23:38 | **1 échec**, trouvé par l'étape (défaut du mod, voir plus bas) ; relance 23:39 à 23:40 : 1 échec (même cause) |
| Même étape, code corrigé, monde neuf | 23:42 à 23:46 | **TOUT PASSE, 70 PASS** ; relance (23:46 à 23:47) **TOUT PASSE, 14 PASS** |
| Passage complet, monde neuf | 23:48 à 00:09 | **TOUT PASSE, 489 PASS** |
| Relance complète (`-Pe2eHorloge=5756`) | 00:09 à 00:13 | 124 PASS, **1 échec dans les quêtes (E5)**, étape ancienne sans lien avec les messages ; ses pas des messages (fil relu, envoi vers l'opérateur supprimé) ont passé |

Échec de la relance complète : « état d'avant l'arrêt relu » des quêtes, la quête hebdomadaire `kill_monsters` vaut 1/55 à l'arrêt et 2/55 à la relance (un monstre de plus compté pendant l'arrêt et le redémarrage). **Cause établie le 02/12** (défaut de l'étape, corrigé, pas du mod) : le zombie D tué par l'étape du butin à la relance compte pour la quête ; voir [lot E5](lot-e5.md). Rien n'a été affaibli ; un seul passage complet avec relance a été joué, il n'a pas été rejoué.

### Défaut du mod trouvé par cet essai, corrigé

`PhoneMessages.remove` supposait que les non lus étaient « les derniers messages du fil » : en retirant son propre message non distribué pour le renvoyer, il comptait comme lu le message reçu juste avant. Cas réel : on reçoit un message, on répond, la réponse ne part pas, on la renvoie, et la conversation n'a plus de non lu. Corrigé : les non lus sont les derniers messages **reçus**, retirer un message qu'on a écrit n'y touche pas. JUnit `retirerSonPropreMessageNeLitPasUnMessageRecu` rouge puis vert ; l'étape de bout en bout, rouge sur ce point au premier passage, passe ensuite.

### Preuves après correction

- JUnit : 1460 essais, 0 échec.
- GameTests (`runGameTestServer`, 02/12) : « All 1304 required tests passed » sans le pack (00:13 à 00:15), puis « All 1304 required tests passed » avec le pack (`-PwithPack`, 00:15 à 00:18).

### Non prouvé et limites

- **Le refus d'un client du protocole 13 n'est pas une vraie connexion** : l'étape appelle, sur le serveur dédié avec le pack, les fonctions de Forge qui jugent la version d'un canal (`tryClientVersionOnServer`, `tryServerVersionOnClient`, par réflexion, les mêmes que le GameTest `unClientDUnAncienProtocoleEstRefuse`). Aucun client d'un jar plus ancien n'a tenté de se connecter.
- Les deux joueurs sont **simulés** (paquets réels dans un canal de test, sans vrai client ni vrai clic) : la page, le repli, le son entendu et la barre d'action vue ne sont pas rejoués ici (relevés au serveur : clé de langue et nom du son envoyés).
- La suppression d'une conversation, le frein des envois et les numéros invalides ne sont pas rejoués sur serveur dédié (GameTests seulement).
- À noter pour la décision ouverte (un numéro qui existe peut-il se deviner ?) : vers un numéro dont l'opérateur a été supprimé, l'expéditeur lit `relay.callee_operator_removed`, une raison que ne donne pas un numéro inconnu (`callee_no_coverage`) ; c'est relevé tel quel, rien n'a été changé.
