# Lot B de l'agriculteur : vérifications

Lot B (16/12) : feature 28 « Mangeoires et bien-être animal » et feature 30 « Fumoir à bois ». Mandat : « l'élevage demande
un soin régulier mais jamais punitif ; on conserve sans courant ». Tableau de traçabilité écrit avant le code, rempli à la fin :
[lot-agriculteur-b-tracabilite.md](lot-agriculteur-b-tracabilite.md). Plan : [2026-12-16-lot-agriculteur-b.md](../superpowers/plans/archive/2026-12-16-lot-agriculteur-b.md).

## Décisions de l'agent (à relire)

Toutes écrites dans le plan (D1 à D9) ; les principales :
- La faim se compte en ticks vécus par l'animal (donnée persistante), avancée seulement quand il est chargé : pas de rattrapage, aucun animal ne meurt ni ne disparaît.
- Seuils réglables : rassasié sous 72 000 ticks (1 h), normal sous 216 000 (3 h), affamé au-delà. L'eau et l'espace plafonnent à « normal », ils ne font jamais descendre.
- Un animal jamais vu démarre « normal » (un élevage existant n'est pas puni par la mise à jour).
- Signes pour tous : particules vertes au repas, un peu de fumée sur un affamé ; pas de posture propre (le cahier disait « à définir avec les visuels »).
- Mangeoire : 27 cases, `livestock_feed` seulement (y compris au Maj+clic), 3 animaux toutes les 5 s dans 8 blocs ; abreuvoir : 8 000 mB. Les deux sont ouverts à tous, seule la lecture exacte (Maj + main vide) est réservée à l'agriculteur.
- Fumoir à bois : bloc propre (nom « Fumoir à bois », pas le fumoir vanilla), sans courant, 4 emplacements, bois (bûche 9 600 ticks, planches 2 400), sel facultatif pris à la fin du fumage ; ouvert à tous. Aucun nouveau protocole ni `BenchKind`.
- Les GameTests du lot vivent dans l'espace `agrib` (une classe par fonctionnalité, un lot de tests par test : les animaux des structures voisines faussent les comptes).

## Essais automatiques (mini PC, 16/12)

- JUnit `AnimalCareRulesTest` : 11 tests, 0 échec.
- GameTests ciblés (`-PgtNs=agrib`, après les corrections de la relecture) : « All 14 required tests passed ». Avant : 13/13 sur la première version. Non lancés avec `-PwithPack`.
- Étape E2E « éleveur » seule (`E2E_ELEVAGE_SEUL`, vrai client Dev sur serveur dédié avec le pack) : premier passage 19 PASS, 0 FAIL ; relance du serveur : 2 PASS, 0 FAIL. Elle prouve : lecture exacte au vrai clic accroupi, mangeoire garnie au vrai Maj+clic, les 4 animaux nourris par elle (blé 1 et graines 1 restants), abreuvoir rempli au seau (1 000 mB), les 4 animaux rassasiés, fumoir ouvert au vrai clic et ration fumée-salée reprise, zone de 600 ticks déchargée puis rechargée : faim figée (80 000 avant, à peu près autant après), état gardé à la relance.
- Banc à deux vrais clients `duo-elevage` (Robin citoyen, Maëlle agricultrice, serveur dédié avec le pack, 3 JVM) : « bilan : TOUT PASSE » des deux côtés (33 et 19 pas réussis, 7 et 4 images). Le citoyen se voit refuser la lecture exacte, l'agricultrice la lit ; le citoyen garnit la mangeoire, nourrit à la main, remplit l'abreuvoir au seau ; les 4 animaux passent affamés puis rassasiés (`sated=4`) ; il fume de la viande. Relevé du banc (`mesures.csv`, 168 lignes) : mémoire libre minimale du mini PC 7 161 Mo ; la colonne du processeur total est restée à 0 (non exploitable).

## Ce que les essais ont fait trouver

- Maj+clic laissait entrer des bâtons dans la mangeoire (les cases n'étaient pas filtrées) : cases filtrées par `mayPlace`, prouvé par GameTest.
- Relecture indépendante du code : nourrir à la main et traire de la main secondaire contournaient la règle ; casse de la mangeoire et du fumoir non prouvée ; plafond de config à 32 000 ticks pour la barre de progression. Corrigés, GameTests ajoutés (`casserLaMangeoireRendToutLeStock`, casse et extraction du fumoir, main secondaire).
- Banc : le clic de l'abreuvoir tombait dans le vide (le joueur était poussé hors de portée par les vaches) ; l'essai ramène le joueur près du bloc. Ce n'est pas un défaut du jeu.
- Étape E2E : les vivres étaient donnés par une commande réservée à l'établi (échec muet) ; remplacée par `give`.

## Captures regardées

Écran de la mangeoire (blé, graines, carottes), enclos avec abreuvoir plein, fumoir à bois allumé, écran du fumoir en marche et prêt, lecture de l'état au vrai clic (« Vache : rassasié · dernier repas il y a 0 min · eau : oui · espace : oui »). Une capture de l'état « affamé » donnait « il y a 20000 min » (valeur de banc) : retirée du wiki.

## Relecture indépendante

- Code (agent distinct) : aucun défaut bloquant ; 6 points à corriger dont 5 corrigés (preuves manquantes, main secondaire, plafond de config) ; la pomme dans `livestock_feed` (jamais mangée) et le message muet d'un fumoir qui attend sa sortie sont laissés (mineurs).
- Wiki (agent distinct, chaque phrase contre le code) : capacité du fumoir, position des rations, alt de trois images, « 3 blocs en hauteur », « 1 viande sur 4 », carotte dorée oubliée : corrigés avant publication ; `check_wiki.py` et `--versions` à 0 erreur ; workflow Wiki réussi (20 s).

## Calcul de la corvée (28.25)

Un repas par animal et par heure vécue. Une mangeoire pleine (27 cases de 64) pour 12 animaux tient 144 h vécues (`hoursPerStock`, test JUnit : au moins 100 h) ; une seule pile de 64 tient plus de 5 h.

## Limites connues (non prouvé)

- Entonnoir et tuyau de Create réels : seule la capacité (objets, fluide) est prouvée par GameTest ; aucune machine Create posée.
- Particules et fumée : envoyées par le code, non testées par GameTest ; la fumée du fumoir n'apparaît pas sur la capture du wiki.
- Le temps de faim d'un animal (jours) et le fumage de 5 minutes sont simulés par la console de l'essai (`e2eelev`), pas attendus.
- GameTests non rejoués avec `-PwithPack` ; aucun essai de l'apparence avec shaders ou Embeddium ; pas d'essai sur Mac.
- Un fumoir dont la sortie porte la version salée (ou simple) alors que le sel a changé s'arrête sans message jusqu'à ce qu'on vide la sortie.

## Passe intégrée du 16/12 : relance de l'élevage NON PROUVÉE

- E2E complet (10e essai) : premier passage 856 PASS, 0 FAIL, avec l'étape de l'éleveur. Relance : 203 PASS, puis 1 échec, à la dernière étape,
  « éleveur : après la relance du serveur ». Juste avant l'arrêt le serveur compte 4 vaches rassasiées (faim 6 180, abreuvoir 920 mB) ; six minutes
  après la relance il en compte 3 (faim 13 800, abreuvoir 860 mB). La faim a donc avancé de 7 620 ticks pendant que la relance jouait ses autres étapes
  (la zone est chargée), et une vache de l'enclos n'est plus comptée.
- **Non tranché** : vache sortie de la zone chargée (comptage des seules entités chargées, `E2eElevageServeur.animaux`), ou vache perdue au redémarrage
  (ce qui contredrait « ni mort ni disparition »). À regarder en priorité : le fichier d'entités de la région de l'enclos après la relance, et l'étape
  jouée seule juste après un redémarrage. L'échafaudage a aussi été corrigé (état relu juste avant l'arrêt, cases séparées de l'agriculteur et de la cave).
