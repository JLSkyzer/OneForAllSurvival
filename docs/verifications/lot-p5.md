# Lot P5 du policier : vérifications

Features 64 (appel à l'aide), 65 (alarmes reliées), 66 (enregistreur de passage). Plan :
`docs/superpowers/plans/archive/2026-12-16-lot-policier-5.md`. Traçabilité : `docs/verifications/lot-p5-tracabilite.md`.
Protocole réseau **34** (paquets d'alerte 90, enregistreur : ouverture et réglage).

Ce fichier dit ce qui est **prouvé**, avec les chiffres, et ce qui **ne l'est pas**.

## Passes (16/12, mini PC, copie de travail `OneForAllSurvival-wt-p5`)

| Preuve | Résultat | Notes |
|---|---|---|
| Compilation (`compileJava`, `compileTestJava`, `compileDevcontentJava`) | verte | après rebase sur `origin/main` |
| JUnit ciblés (`police.alert.*`, `police.alarm.*`, `police.recorder.*`, `PoliceP5LangTest`) | 27 essais, 0 échec | `AlertRulesTest` 6, `AlertMarkersPacketTest` 5, `AlarmRulesTest` 4, `RecorderRulesTest` 11, `PoliceP5LangTest` 1 |
| GameTests `-PgtNs=p5` (alerte de la ville, alarme, enregistreur, sifflet et machines à l'établi) | **34 sur 34**, 0 échec (passe intégrée, 16/12 07:53, mini PC, `BUILD SUCCESSFUL` en 1 min 30) ; ce total comprend les essais du trésor, déplacés pour l'occasion dans l'espace `p5` afin de les rejouer seuls (ils sont revenus dans l'espace principal ensuite) | joués pour la première fois : le gabarit `p5:test/plancher` donnait `oneforallsurvival:p5:test/plancher` (nom invalide) et faisait tomber tout le serveur d'essai ; corrigé par `@GameTestHolder("p5")` (voir `tasks/lessons.md`, 16/12). Les urgences 17 et 15 (`UrgenceGameTests`) restent dans l'espace principal : elles passent dans la passe complète |
| GameTests complets sans pack | 2 265 essais, 0 rouge (16/12 16:14, `BUILD SUCCESSFUL`) ; 1er passage à 2 237 : 1 rouge (trésor commun, corrigé par un comptage en écart) | les 4 classes du lot et `UrgenceGameTests` vertes |
| GameTests complets avec pack | 2 247 essais, 0 rouge (16/12 14:39, `BUILD SUCCESSFUL` en 10 min 4) ; 1er passage : 1 rouge (`laFoudreNeChargeAucunChunk`, corrigé : 40 ticks d'attente) | |
| Étape E2E « police seule » étendue (sifflet, transmetteur, enregistreur, relance) | JOUÉE (E2E complet, 10e essai du 16/12) : premier passage 856 PASS, 0 FAIL, avec ses étapes P5 ; relance 203 PASS puis 1 échec hors lot (relance de l'élevage, voir `lot-agriculteur-b.md`) | la relance du registre de l'enregistreur après redémarrage est dans les 203 PASS ; neuf essais complets ont précédé (défauts de l'échafaudage des étapes, tous corrigés : cases partagées entre agriculteur, cave et élevage, lampe dans la pierre, testeur hors de portée) |
| Banc à deux vrais clients `duo-cambriolage` | JOUÉ, TOUT PASSE (16/12, 3e essai) | Robin 29 pas et 6 images, Maëlle 29 pas et 6 images ; images regardées ; corrigé en route : coffre ouvert qui avalait le clic du sifflet, policier trop proche qui prenait l'alerte seul, registre qui note aussi la policière, écran de l'enregistreur aux libellés qui se chevauchaient |
| Wiki : `check_wiki.py` | 0 erreur, 0 avertissement | captures des 5 articles prises aux bancs (`appel-repere`, `alarme-repere`, `enregistreur-*`, `sang-prelevement`, `constat-*`) ; relecture par un autre agent faite, 6 défauts de texte corrigés ; images du repère d'alarme et du sifflet à reprendre un jour (repère collé au bord, sifflet : texte seul sur fond gris) |

## Commandes de rejeu (passe intégrée, par le lanceur, `-Machine minipc`)

- GameTests du lot : `.\gradlew.bat runGameTestServer -PgtNs=p5` (classes `AlerteVilleGameTests`, `AlarmeGameTests`,
  `EnregistreurGameTests`, structure `p5:test/plancher`) ; les urgences 17 et 15 : `UrgenceGameTests` (même filtre).
- Étape E2E police seule : le script E2E habituel avec l'étape police (`E2ePolice`, fichier `e2e-police.txt`), premier passage
  puis relance ; le lot P5 s'y joue après le lot P3 (positions `p3(.., 10..14)`).
- Banc : mode `duo-cambriolage` de `TelephoneShots` (`-PtelephoneShotsMode=duo-cambriolage`, deux clients Robin et Maëlle,
  serveur dédié avec le pack), comme `duo-serrures`.

## Ce que couvrent les essais

- **JUnit** : règles pures (délai entre deux appels, expiration, arrivée à 6 blocs, étiquette nettoyée ; front montant, muet
  sans courant, nom par défaut ; zone bornée et centrée, droits de lecture et de réglage, entrée notée une fois, masque sans
  nom, trou après coupure longue, aucun trou sans avoir jamais tourné, plafond de lignes, sauvegarde) ; paquet de repères
  (aller-retour, 32 repères au plus, valeurs folles refusées, la chaîne ne montre pas le nom) ; parité fr/en des 37 clés du lot.
- **GameTests** : `AlerteVilleGameTests`, `AlarmeGameTests`, `EnregistreurGameTests`, et les urgences 17 et 15
  (`UrgenceGameTests`) qui posent aussi le repère. Structure d'essai `p5:test/plancher`.

## Étape E2E (écrite, non jouée)

`E2ePolice.lotP5` et `E2ePolice.relireP5` (plus les relevés serveur `/e2epolice5`, `E2ePolice5Serveur`) : transmetteur
« Bijouterie » muet sans courant, sonnant sous courant, muet après coupure, sifflet par un vrai clic droit, enregistreur
(entrée à visage découvert, entrée sous citrouille, lecture par le policier avec l'écran réel et la ligne `RECORDER_READ` au
journal, coupure de 13 s qui laisse un trou), relecture du registre après redémarrage du serveur. L'étape ne compare que ses
propres lignes (alertes, journal `WHISTLE`/`ALARM`/`RECORDER_READ`, registre de ses blocs).

## Banc `duo-cambriolage` (joué le 16/12, passé)

Robin (cambrioleur, citoyen) et Maëlle (policière, propriétaire de la boutique). Maëlle pose sa serrure ; Robin coupe le
courant, entre dans la zone et crochète (alarme muette, enregistreur muet) ; courant rendu, Maëlle lit le **trou** à
l'enregistreur et constate la **serrure forcée** ; Robin marche sur la plaque, le transmetteur sonne et Maëlle lit l'alerte ;
Robin ressort et rentre sous une citrouille (« Inconnu masqué ») ; il siffle, Maëlle répond.

**Limite à dire** : la coupure de courant est **simulée** par un alimentateur d'essai du serveur (`e2epolice5 courant … off`),
qui remplit puis vide la réserve des deux machines. Le disjoncteur, le scellé du compteur et le réseau réel ne sont pas dans
ce banc : leur effet sur le relevé du compteur (`REMOVED`, `SEAL_BROKEN`) reste couvert par les essais du lot électricité.

## Ce qui n'est PAS prouvé

- Aucune partie à deux vrais clients, ni sur serveur dédié avec le pack, n'a eu lieu : repère affiché à l'écran,
  colonne de lumière, écran de lecture de l'enregistreur, clic sur **[Répondre]** n'ont jamais été vus à l'œil.
- L'alarme d'Advanced Electricity n'a pas été essayée avec le transmetteur (c'est de la redstone ordinaire).
- Les articles du wiki n'ont pas de captures ni de grilles de recette (`recettes.json` et `objets.json` sont produits par
  l'export de l'atelier de captures, qui demande un client).
- Aucune relecture indépendante du wiki n'a été faite.
- Les textures (`tools/gen_textures_p5.py`) n'ont pas été regardées en jeu.

## Décisions de l'agent (contestables)

Reprises du plan et de `docs/a-tester-par-killian.md` (section « Police (lot P5) »).
