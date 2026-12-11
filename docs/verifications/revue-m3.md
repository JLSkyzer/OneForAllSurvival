# Revue critique du lot Médecin M3 (10/12/2026)

Consigne de Killian (09/12) : regarder le lot en jeu, s'auto-critiquer, trouver les défauts et ce qui manque, corriger
sans demander. Méthode : images des essais réels de la tâche 8 (`run/frames-paillasse`, `frames-duo`) et des tâches 3
et 7 (`run-demo/etabli-captures/doctor` et `run/frames-dossier`, 1280x720 et interface 320x240), regardées en planches ;
puis rejeu après correction (atelier du wiki, démonstration de la paillasse, bancs à deux clients). Pas de film : des
séries de captures (le film du métier vient à la fin de ses lots).

## Ce qu'un joueur qui découvre devrait voir, et ce qu'il voit

| Attendu | Constat |
|---|---|
| Un indice du rôle requis | Oui : infobulle de la paillasse (« Médecin seulement »), refus au clic, refus du dossier |
| À quoi servent le porte-bloc et le dossier d'Hospitals | **Non** : aucune infobulle (corrigé, défaut 4) |
| La vitesse du moment, sur petit écran aussi | **Non** à 320x240 : « À la main : vitesse... », le chiffre manquait (corrigé, défaut 1) |
| Le nom du soignant dans la ligne du dossier | Oui |
| La lisibilité avec un grand catalogue | Oui à 121 recettes (onglets, recherche) ; les noms longs, en anglais, sont coupés et se lisent en infobulle |
| L'état de la file hors de l'écran | Non, comme à l'établi d'ingénieur (non traité) |
| Un son de fin de fabrication | Aucun, comme à l'établi d'ingénieur (non traité) |

## Défauts trouvés et corrigés

| # | Défaut vu | Correction | Preuve |
|---|---|---|---|
| 1 | Interface 320x240, établi et paillasse : le libellé de vitesse coupé avant le chiffre | Libellé court (« Main : x1 », « Courant : x4 »), puis « x4 » (`BenchFormat.firstFit`) | JUnit `lePremierLibelleQuiTientEstChoisiSinonLeDernier` (rouge puis vert) ; image du rejeu |
| 2 | Même taille : le refus à droite de la file coupé (« Il vous manque des ing... ») alors qu'il restait de la place | La place est mesurée après le titre et le compte, au lieu d'un retrait fixe | image du rejeu |
| 3 | Même taille : invite de recherche coupée (« Rechercher un o... ») | Invite courte « Rechercher... » | image du rejeu |
| 4 | Rien ne dit que le porte-bloc et le dossier d'Hospitals ouvrent le dossier médical | Deux lignes d'infobulle sur toute pile du tag `record_tools` (`RecordToolTips`) | image `dossier-planchette` de l'atelier |
| 5 | « Dossier de Infirmiere_Lea » : élision fautive devant un pseudo à voyelle | « Dossier : %s », « Copie du dossier : %s » | images de l'atelier |

## Constats sans changement

- **Alambic** : un citoyen qui ouvre l'alambic d'un médecin pendant la distillation l'arrête (une unité de combustible
  perdue, rien d'autre) ; le médecin le rouvre. C'est le choix F4 du plan (« le dernier joueur qui l'a ouvert ») ; retenir
  qui a posé l'ingrédient demanderait de suivre chaque case. Signalé à Killian.
- Aucune pilule ne se fabrique avant la chaîne de pharmacie (M6) : les flacons de la paillasse restent hors de portée.
  Attendu (E1), dit au wiki.
- Écran de vente, écran de soin, refus : rien à redire sur les images.

## Non appliqué ou non traité

- **Son de fin de fabrication** : en ajouter un à la paillasse seule contredit « exactement le fonctionnement de
  l'établi » (cahier) ; aux deux établis, il change l'établi d'ingénieur que le lot s'interdit de changer. À décider par
  Killian.
- **File visible hors de l'écran** : fonction nouvelle, hors cahier.
- **Noms d'Hospitals et de Medical Remedies en anglais** : ces mods n'ont pas de français ; les traduire (environ 120
  objets de la paillasse, plus le décor) est un travail à part, à décider.
- Pas de film.

## Après la revue

- Message de refus de la paillasse : « Seul un Médecin peut utiliser la paillasse. », avec une majuscule que les autres
  messages (« Seul un médecin sait faire ce soin. ») n'ont pas. C'est la forme commune des établis de métier : laissé.
- Preuves et passes complètes : [lot-m3.md](lot-m3.md), « Tâches 9 et 10 ».

## Relecture indépendante du wiki (11/12/2026)

Chaque affirmation des pages du lot confrontée à `src/main` et aux recettes des jars. Aucun défaut de code trouvé.

Écarts du wiki corrigés :

- « Aucune pilule ne se fabrique » (dit aussi plus haut, « Constats ») : **faux** pour Medical Remedies. Son flacon et ses
  cinq pilules (`pain`, `curative`, `panacea`, `antibiotic`, `vitamin`) sont à la paillasse ; seules les pilules
  d'Hospitals attendent M6 (le cahier ne réserve que celles-là).
- Dossier : « jamais ce que tu fais sur toi-même » était **faux** : un soin sur soi par l'écran de soin du mod (bandage de
  fortune, Medical Remedies, garrot) s'écrit (`CareGate.takesOver` puis `TreatmentService.finish`). Seuls les gestes
  hors de cet écran ne s'écrivent pas (limites de [lot-m3.md](lot-m3.md)). Lu dans le code, non essayé en jeu.
- Métier : « les objets de soin se fabriquent à la paillasse » oubliait l'alambic et le défibrillateur (ingénieur).
- Alambic : un citoyen qui l'ouvre n'arrête pas la distillation sur le coup, elle échoue à sa fin.
- Images : couverture du dossier rognée au milieu des mots ; repères posés sur les libellés des boutons ; deux
  légendes inexactes (herbe et non sable ; le flacon vide rendu au stock).

