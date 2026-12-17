# Vérification du lot C5 du casino (16/12/2026)

Plan : `docs/superpowers/plans/archive/2026-12-16-lot-casino-c5.md`. Traçabilité : `docs/verifications/lot-casino-c5-tracabilite.md`.
Fonction 119 : le **duel de dés** (deux joueurs, même mise, deux dés chacun, le plus grand total gagne le pot moins la commission du casino).
Protocole réseau **39 vers 40** (paquets 140 et 141 ; écrit 37 vers 38 et 138 et 139 avant la fusion avec les lots C4 et C6, renumérotés au rebase). Tout ce qui suit est relevé dans les journaux et les résultats de ce lot, sur le mini PC.

## Ce qui est prouvé, avec les chiffres lus

- **JUnit ciblé** (`test --tests dev.oneforallsurvival.casino.dice.*`, lanceur `-Build`, BUILD SUCCESSFUL en 1 min 51) : `DiceRulesTest` 10 essais, `DiceTableTest` 28 essais,
  **38 essais, 0 échec, 0 erreur** (relevé dans les XML de résultat : 0,045 s et 0,591 s).
- **GameTests, espace `casino` seul** (`runGameTestServer -PgtNs=casino`, lu à 21:29:59) : « **All 62 required tests passed** », en 1 min 25. Les quatre lots du duel ont tourné
  (`casino_c5a`, `casino_c5b`, `casino_c5c`, `casino_c5_alerte`) avec ceux des lots C1, C2 et C7 de l'espace. Ce passage est antérieur aux derniers changements d'écran (libellés,
  largeur de deux boutons) et au rendu ; il couvre le correctif de la relecture sur la reconnexion après redémarrage.
- **Étape E2E seule** (`E2E_CASINO_SEULE`, serveur dédié avec le pack, vrai client Dev citoyen, monde neuf, relance du serveur au milieu ; 23:21 à 23:26) :
  **premier passage « TOUT PASSE » : 37 PASS, 0 FAIL (fini 23:24:43) ; relance « TOUT PASSE » : 4 PASS, 0 FAIL (fini 23:26:29)**. Les étapes du duel, jouées avec de vrais clics
  (clic droit sur la table, boutons de l'écran pressés par leur vraie fonction) et un adversaire simulé (un vrai joueur du serveur) :
  - défi de 20 (4 jetons de 5) : les jetons quittent l'inventaire tout de suite, l'offre est lue à l'écran (mise à égaler : 20) ;
  - l'adversaire pose la même mise : pot de 40, bouton « Lancer les dés » actif ; Dev lance (6 et 6), l'adversaire lance (1 et 1) : Dev gagne, l'écran le dit, **rien n'est payé** avant le délai du résultat ;
  - paiement du serveur au vrai tic : Dev reçoit **38** (commission de 2, 5 %), l'adversaire n'a plus que 80, le casino compte +1 lancer, +40 misés, +38 payés, le registre note le duel, l'écran dit « misé 20, reçu 38 » ;
  - second duel (10 contre 10, Dev n'a plus que deux jetons de 5) : égalité (7 contre 7) annoncée, puis les deux relancent après quelques secondes (1 égalité, pot de 20 intact, aucun duel noté), l'adversaire gagne (11 contre 4) et reçoit **19** (commission de 1, arrondie vers le bas) : Dev perd 10, le casino compte +1 duel (20 misés, 19 payés), l'écran dit « misé 10, reçu 0 » ;
  - la roulette fonctionne encore après les duels (la mise laissée pour la relance est posée) ; **à la relance** : la table de dés est relue du disque (posée, au repos), le registre garde ses lignes.
- **Banc à deux vrais clients `duo-casino`** (`deux-clients.ps1 -Mode duo-casino -AvecPack`, 23:35 à 23:38) : a = Robin citoyen, b = Maëlle gérante. **Client a : « TOUT PASSE », 46 pas, 15 images. Client b : « TOUT PASSE », 40 pas, 10 images.**
  Maëlle (gérante) ouvre la table : elle voit les réglages (commission 5 %) et n'a pas de place ; Robin défie de 20, Maëlle voit le défi puis l'accepte (80 jetons en main, pot de 40) ; Robin lance (6 et 4), Maëlle le voit sur son écran, lance (2 et 3) ; Robin gagne : **963 jetons (925 + 38), 2 lancers, 70 misés, 948 payés, 2 lignes de lancer au registre, table au repos, Maëlle à 80**.
  Images regardées : `c19-b-lance` (écran de la gérante après son lancer : « Vous perdez le duel », totaux 10 et 5, contour du gagnant), `c20-a-gagne` (écran de Robin : « Vous gagnez le duel ! »).
- **Wiki** : article « Le duel de dés » (9 captures réelles du jeu, atelier `runWikiStudio -PwikiSeul=casino:des`, toutes regardées), `check_wiki.py` et `check_wiki.py --versions` : **0 erreur, 0 avertissement**.
- **Relecture indépendante** (sous-agent en lecture seule, sur le diff) : aucun défaut bloquant ; un défaut important corrigé (voir plus bas), un corrigé (portée du rendu), trois mineurs gardés comme limites.

## Après le rebase sur origin/main (machine à sous C6, blackjack C4, Discord C7) : 17/12 00:00

Le rebase a renuméroté le protocole (**40**) et les paquets (**140** et **141**, car C6 a pris 138 et 139) ; la salle des essais contient maintenant roulette, machine, blackjack et dés ensemble. Rejoué après la fusion :

- **JUnit `casino.dice.*`** (build à 23:51) : `DiceRulesTest` 10 essais, `DiceTableTest` 28 essais, **38 essais, 0 échec, 0 erreur** (0,04 s et 0,502 s). Compilation `compileJava compileDevcontentJava compileTestJava` : BUILD SUCCESSFUL.
- **E2E casino seul** (23:53) : premier passage **58 PASS, 0 FAIL, « TOUT PASSE »** (fini 23:58:23) ; relance **7 PASS, 0 FAIL, « TOUT PASSE »** (fini 00:00:10). Les deux duels (victoire avec commission de 2, égalité puis victoire de l'adversaire avec commission de 1) passent entre le blackjack et la roulette relancée.
- **Banc `duo-casino`** (00:00 à 00:04) : toutes les étapes du duel de dés passent chez les deux clients (défi, acceptation, lancers, paiement relu : la mise de a est rendue 38, 1 lancer et 40 misés de plus, 38 payés de plus, 1 ligne de lancer de plus, b à 80). Le bilan de chaque client compte pourtant **2 échecs, tous deux dans les étapes du blackjack du lot C4** (`ca-a-bj-gain-lu`, `ca-a-bj2-lu`, `ca-b-bj-registre-lu`, `ca-b-bj-alerte-lue`) : elles attendent 2 manches, 40 misés et 930 payés, or le casino en compte 4, 240 et 954 parce que la machine à sous du lot C6 a déjà joué avant le blackjack dans la même salle. **Défaut hérité de la fusion C4 + C6 sur origin/main, antérieur à mon lot** (l'état lu est celui d'avant toute étape de dés : `dbloc=0`) ; non corrigé ici, à reprendre dans le scénario du blackjack (comparer à l'état d'avant, comme font mes étapes). **Corrigé le 17/12** : les quatre étapes comptent depuis l'état lu avant le blackjack, par chaque client (relevé : 3 lancers, 230 misés, 934 payés). Banc rejoué à deux vrais clients avec le pack (01:37 à 01:43) : a « TOUT PASSE », 79 pas, 27 images ; b « TOUT PASSE », 72 pas, 20 images. Dans ce passage, l'écran de dés de b était refermé à la dernière lecture et ne s'est pas rouvert : « misé 20, reçu 0 » n'y est pas relu (tolérance déjà prévue par le banc, couverte par l'E2E). Les deux étapes de la roulette (`ca-a-gain-lu`, `ca-b-registre`), qui ne passaient que parce que la roulette joue en premier, comptent elles aussi depuis l'état d'avant ; banc rejoué (02:16 à 02:21) : a « TOUT PASSE », 80 pas, 27 images ; b « TOUT PASSE », 72 pas, 20 images.
- **Étape de b au banc** : l'écran de b s'est rouvert (« ca-b-perd-ouvrir réussi ») mais sans état lu ; la lecture « misé 20, reçu 0 » du côté gérante reste non prouvée au banc.
- Le test `PoliceReseauGameTests` ne vérifie plus qu'un protocole « 37, sans le duel de dés » est refusé (la ligne a sauté au rebase, remplacée par « 40 accepté » et la liste des anciens refusés complétée jusqu'à 39).
- **GameTests `-PgtNs=casino` après le rebase** : « All 99 required tests passed » (lu à 00:06:09, BUILD SUCCESSFUL en 55 s), les lots C1, C2, C4, C6, C7 et les quatre lots du duel (`casino_c5a`, `casino_c5b`, `casino_c5c`, `casino_c5_alerte`) ensemble.
- Les tests de protocole (`TelephoneReseauGameTests`, `PoliceReseauGameTests`, `AbonnementVuesGameTests`) sont dans l'espace `oneforallsurvival` : **non rejoués** (passe complète faite ailleurs) ; seules leurs constantes (40 accepté, 39 refusé) sont changées, la compilation passe.

## Incidents du lot (sans rapport avec le jeu)

Le premier E2E rouge venait de la copie de travail neuve (pas de `eula.txt`, calques de l'écran de chargement absents, `mcef-libraries` vide), puis de mon étape : un joueur simulé placé
dans l'axe du clic droit (le rayon touchait l'entité), des jetons de 5 épuisés au second duel, un compte de jetons figé à 845. Le banc a échoué trois fois par : Chromium absent, le regard de
Maëlle bloqué par Robin (déplacement et visée dans le même pas), des jetons de 5 absents de son sac. Tout corrigé dans les scénarios ; **aucun défaut du jeu** n'a été trouvé par ces essais.

## Ce qui n'est PAS prouvé

- **Aucune vérification à l'œil de l'animation en mouvement** : les dés qui roulent sont vus en images fixes (captures du wiki et du banc), pas en vidéo ; la qualité du roulement et du rebond n'est pas jugée.
- **Le modèle de la table est un gabarit** (modèle du blackjack recoloré en rouge), la texture des dés est une planche d'essai ; aucun passage Blender (décision du lot).
- **La reprise d'un duel en cours au redémarrage** est prouvée par JUnit et GameTest (`leDuelSurvitALaSauvegarde`), **pas par l'E2E** (celui-ci relit la table au repos).
- **Le correctif de reconnexion après redémarrage** (délai de grâce de 60 s avant de juger un absent) n'a pas de test dédié : il est lu dans le code et couvert seulement par les GameTests existants qui passent (rien ne le contredit).
- **Dernière lecture de la gérante** (« misé 20, reçu 0 » sur l'écran de Maëlle) : sur le banc, l'écran de Maëlle s'est refermé pendant l'attente (le garde de souris du banc rend le curseur, « souris rendue » au journal) ; le contrôle est fait quand l'écran est resté ouvert, sinon le journal le dit. La même lecture est prouvée par l'E2E (côté perdant, Dev) : « misé 10, reçu 0 ».
- Pas de passe complète des tests (une passe intégrée est faite ailleurs). Pas d'essai sur un serveur réel avec des joueurs.
- Le correctif d'affichage et les libellés raccourcis (« Min. », « Max. », bouton « Reprendre » plus large) ont été vus sur les captures et le banc, pas sur les GameTests (antérieurs).

## Limites et défauts connus (relecture)

- **Un adversaire inactif bloque le premier joueur** : un second joueur qui pose 1 jeton puis s'éloigne sans se déconnecter verrouille l'offre jusqu'à son expiration (120 s par défaut) ; rien n'est perdu (tout est rendu), mais la table est occupée. À décider : un bouton « annuler le défi » tant que le duel n'est pas lancé.
- **Les états reçus par le client sont indexés par position sans la dimension** : en changeant de dimension, des dés peuvent rester invisibles jusqu'au prochain changement de la table (cas improbable, sans effet sur les comptes).
- **Le gagnant s'affiche avant la fin du roulé des dés** à l'écran (contour vert et message), alors que les faces ne sortent qu'après environ 1,8 s : affichage seulement, sans effet sur le jeu.
- `DiceDraw.useSource` est public : « seul le code du serveur la remplace » est une convention (lot C8, jeu truqué).

## Décisions de l'agent

Mises égales, offre de 120 s rendue si elle expire, 60 s pour lancer, égalité relancée après 3 s, perdant par abandon ou déconnexion, personne n'a lancé = mises rendues sans commission, commission 5 % (0 à 20 %) arrondie vers le bas et fixée à l'ouverture du défi, résultat 5 s avant le paiement, places anonymes (« Place 1 », « Place 2 », « Vous »), table non fabricable, 2 x 1 blocs, dés en cubes 3D réels, délai de grâce de 60 s après un redémarrage, portée du rendu ramenée à 30 blocs. Ce sont des choix de l'agent, listés dans `docs/a-tester-par-killian.md` (CD-1 à CD-7).
