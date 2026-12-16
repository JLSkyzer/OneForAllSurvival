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
| GameTests `-PgtNs=p5` (alerte de la ville, alarme, enregistreur, urgences 17 et 15) | NON JOUÉS | le verrou du mini PC était tenu jusqu'à 01:35 (4 à 5 sessions devant) : consigne du coordinateur, à rejouer dans la passe intégrée |
| Étape E2E « police seule » étendue (sifflet, transmetteur, enregistreur, relance) | ÉCRITE ET COMPILÉE, NON JOUÉE | E2E et banc à rejouer dans la passe intégrée (file du verrou trop longue) |
| Banc à deux vrais clients `duo-cambriolage` | ÉCRIT ET COMPILÉ, NON JOUÉ | à rejouer dans la passe intégrée |
| Wiki : `check_wiki.py` | 0 erreur, 0 avertissement | trois articles texte seulement : captures à prendre (voir limites) |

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

## Banc `duo-cambriolage` (écrit, non joué)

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
