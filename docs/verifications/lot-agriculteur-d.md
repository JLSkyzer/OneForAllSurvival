# Lot D de l'agriculteur (serre bricolée) : vérifications

Cahier : [métier d'agriculteur](../superpowers/specs/archive/2026-11-08-metier-agriculteur-design.md), feature 31. Plan :
[lot D](../superpowers/plans/archive/2026-12-16-lot-agriculteur-d.md). Traçabilité : [tableau](lot-agriculteur-d-tracabilite.md).
Pas de film, pas de jar (règle du projet et accord de Killian).

## Tâche 0 : preuves préalables (16/12)

| # | Verdict | Preuve |
|---|---|---|
| P1 | vrai | le socle machine (`ElectricMachineBlockEntity` : FE, quatre états, usure, pannes), l'énergie de l'ingénieur, `DesalinatorBlockEntity` (eau potable) et l'établi d'ingénieur par défaut sont dans `main` ; aucune dépendance manquante |
| P2 | vrai | un `ContainerData` ne porte que 16 bits par valeur : l'écran reçoit des positions relatives au contrôleur, jamais des coordonnées absolues |
| P3 | vrai | `canSeeSky` voit à travers les vitres (le verre ne bloque pas la lumière du ciel) ; le toit de verre se lit donc par le tag `greenhouse_glass` et non par le ciel |
| P4 | vrai | `BlockState.randomTick` se lance depuis une entité de bloc (GameTest `alimenteeEtCloseLaCroissanceEstDoublee`) |
| P5 | vrai | `CropGrowEvent.Pre` est lancé aussi pour ces ticks ; la règle `greenhouse_only` s'y branche (GameTest `ouvertATousEtReserveALaSerre`) |
| P6 | vrai | Create est chargé dans le pack : la recette du contrôleur (tube électronique de Create) est donc présente à l'établi d'ingénieur |

## Essais automatiques (mini PC, 16/12)

- **JUnit ciblé** (règles pures, sans le jeu) : `GreenhouseScanTest` 9, `GreenhouseGrowthTest` 4, `GreenhouseWaterTest` 2 : 15 sur 15.
- **GameTests de la serre** (`SerreGameTests`, espace `agrid`, filtre `-PgtNs=agrid`) : **8 sur 8 sans le pack et 8 sur 8 avec le pack**
  (`uneSerreSeFermeEtSeLit`, `uneVitreCasseeSeLitSurLEcran`, `alimenteeEtCloseLaCroissanceEstDoublee`,
  `ouverteSansCourantOuEnPanneRienNeChange`, `laCoupureNeTuePersonne`, `lePlafondParTickEtLeCache`,
  `leauDuTuyauGardeLaTerreHumide`, `ouvertATousEtReserveALaSerre`). Pas de passe complète de tous les GameTests (règle des lots).
  Chiffres vérifiés : environ 58 croissances en plus en 100 ticks pour 24 cultures (fenêtre 55 à 61, multiplicateur 2, règle de ticks à 100),
  plafond de 2 par tick tenu, 168 mB consommés pour 24 terres sèches (24 x 7), un seul relevé du volume en 30 ticks (cache).
- **Étape E2E « serre » seule** (serveur dédié avec le pack, MCEF, un citoyen sans droits, essai du 16/12 04:32 à 04:38) :
  **premier passage 18 PASS, 0 FAIL ; relance 3 PASS, 0 FAIL**. Parcours : serre de verre complète et en marche (19 cultures suivies, 93 cases) ;
  écran ouvert d'un vrai clic droit ; croissance en plus (16 en 3 s, multiplicateur d'essai x20 par `setForTest`, uniquement pour l'essai) ;
  vitre cassée : l'écran dit « Ouverte » et nomme un point à moins de 2 blocs de la vitre ; ouverte, 0 croissance en plus en 10 s et 19 cultures
  et 19 terres intactes ; vitre remise : la serre repart en moins de 3 s ; sans courant : NO_POWER, 0 croissance en 12 s, rien de perdu ;
  courant rendu : elle repousse (16 en plus) ; 1 000 mB d'eau potable versés ; **après redémarrage du serveur, le contrôleur est relu du disque**
  (19 cultures, 19 terres, 1 000 mB) et l'écran dit toujours « complète ». Aucune comparaison de valeur globale (ni `/eco stats` ni trésor).
- **Banc `duo-serre`, deux vrais clients** (serveur dédié avec le pack ; a = Robin citoyen sans droits, b = Maëlle ingénieure ; essai du 16/12 04:40 à 04:42) :
  **client a : TOUT PASSE, 22 pas, 5 images ; client b : TOUT PASSE, 13 pas, 2 images.** a ouvre l'écran (complète), b casse **vraiment** une vitre
  (début de minage et fin de minage), a rouvre l'écran et lit « Ouverte, près de … », b remet une vitre, a lit « complète », puis coupure du courant
  (rien de perdu) et reprise.

## Défauts trouvés par les essais, et corrigés

| # | Trouvé par | Défaut | Correction |
|---|---|---|---|
| D1 | GameTests (0 essai joué) | le filtre `forge.enabledGameTestNamespaces` porte sur l'espace de la **classe** : `@GameTestHolder("oneforallsurvival")` avec un gabarit `agrid:` ne jouait rien | classe en `@GameTestHolder("agrid")`, gabarit copié sous `data/agrid/structures` |
| D2 | GameTests | le blé posé dans le noir était arraché par la pose de son voisin (mise à jour des formes) ; 0 culture comptée | pose sans mise à jour des formes dans les essais |
| D3 | GameTests | une terre sans culture dessous (sous le contrôleur) se desséchait en terre nue | pierre sous le contrôleur dans les essais |
| D4 | GameTests | le volume contient les terres labourées (pas des blocs pleins) : 98 cases et non 74 | attente corrigée, comportement voulu |
| D5 | E2E | terres sans sol plein dessous : le volume fuit par le bas et se lit « ouvert » | sol de pierre sous les terres dans l'essai |
| D6 | wiki (captures regardées) | « Eau potable » touchait la barre ; « Ouverte, près de x y z » coupé par des points de suspension | barre décalée, coordonnées passées à la ligne |
| D7 | E2E | clic droit sans effet : la protection de l'apparition (16 blocs) du serveur de développement empêche un non-op d'utiliser un bloc près du point d'apparition | `spawn-protection=0` dans le `server.properties` de développement de la copie de travail (et joueur placé face au contrôleur) |
| D8 | banc | la réserve de départ (3 000 FE à 12 par tick, 12 s) était vide à la lecture de a | réserve remplie au pas de lecture |
| D9 | relecture indépendante du wiki | « Trop grande ou ouverte (16 au plus) » : le message réel dit « 16 x 16 x 8 » ; « À l'arrêt » vaut aussi pour une serre sans culture ; trappes et portillons fermés font mur ; le sol doit fermer le volume | article corrigé |

## Relecture indépendante du wiki (16/12)

Un agent a relu l'article contre le code : droits, murs, chiffres, messages. Cinq écarts (messages, état à l'arrêt, trappes, sol, état « en panne » non
illustré) ont été corrigés ; le reste est confirmé avec la ligne de code.

## Ce qui n'est PAS prouvé

- **La réparation d'une panne** par l'ingénieur n'est pas rejouée en essai réel (panne posée en GameTest seulement) ; elle est celle du socle commun.
- **Le chiffre x2 en conditions de jeu** : l'E2E utilise un multiplicateur d'essai x20 pour compter vite ; la mesure du x2 réel est celle du GameTest (58 en plus
  pour 24 cultures en 100 ticks). L'équilibre (12 FE par tick, x2, 7 mB) est un point de départ, jamais joué par des joueurs.
- **La compatibilité réelle avec un tuyau de Create** : l'essai verse l'eau potable dans le réservoir (capacité de fluide sur les six faces, eau ordinaire refusée) ;
  aucun tuyau de Create n'a été posé.
- **L'allure dans un jar** et avec les shaders : captures faites par l'atelier du wiki (dev), pas dans un jar ; texture de l'état « en panne » non capturée.
- **L'étape E2E n'est pas dans la passe complète** (elle s'enchaîne seule, par variable d'environnement) ; aucune passe complète n'a été jouée pour ce lot (règle).
- « Ouverte, près de x y z » reste approximatif (un bloc ou deux) : mesuré à moins de 2 blocs, pas à un bloc près.

## Décisions de l'agent

1. Aucun paquet réseau, aucun changement de protocole (le « 33 » reste) : l'écran lit des valeurs de menu.
2. Murs : bloc plein opaque, vitres (tag), porte, trappe ou portillon fermés, contrôleur. **Le toit doit être en verre** (tag) ; le sol est libre mais doit fermer le volume
   (une terre labourée sur un bloc plein convient). Une poutre pleine dans le toit se lit « toit non vitré » (limite connue).
3. L'ouverture est le premier « goulot » du parcours, sinon la première case exposée au ciel, sinon « trop grande » ; elle est affichée « près de x y z » (approximatif).
4. Croissance : crédit `cultures x (x2 - 1) x vitesse de ticks / 4096` par tick de travail ; chaque unité entière est un vrai tick aléatoire donné à une culture à tour de rôle,
   plafonné à 4 par tick : pas d'âge modifié à la main, les règles du jeu (lumière, âge maximal) restent vraies.
5. Eau : réservoir de 4 000 mB, eau potable seule, remplissage seul (rien ne ressort) sur toutes les faces ; toutes les 100 ticks de travail, une terre sèche sans eau voisine
   est remontée à 7 pour 1 mB par point.
6. Ouvert à tous (aucun `RoleGate`) ; le tag `greenhouse_only` est vide au départ, et ne laisse pousser que dans une serre complète **et en marche**.
7. Recette : établi d'ingénieur (recette sans métier), conditionnée à Create comme les autres machines ; jamais à la table.
8. Culture d'essai `dev_serre_only` (contenu de développement) pour éprouver `greenhouse_only` sans toucher au jeu.
