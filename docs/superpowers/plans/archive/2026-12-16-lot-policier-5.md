# Lot P5 du policier : la ville appelle la police, le courant protège les bâtiments, plan

> Exécution : en ligne, tâche par tâche (`superpowers:executing-plans`), par le seul agent du lot. Règles d'exécution :
> `M:\srv\projet\OFAS-regles-lots.md` (pyramide d'essais sans essai complet, push à chaque tâche, ménage).

**But :** la ville appelle la police et le courant de l'ingénieur protège les bâtiments. Le **sifflet** (64) lance une
**alerte avec repère** aux policiers connectés ; le **transmetteur d'alarme** (65), bloc électrique sans usure, fait de même
quand il reçoit de la redstone, mais **seulement sous courant** ; l'**enregistreur de passage** (66), machine électrique
qui s'use, note qui entre dans sa zone (« Inconnu masqué » sous une cagoule, un masque, une citrouille) et laisse un
**trou visible** quand il a été coupé ou en panne.

**Spec :** [le métier de policier](../../specs/archive/2026-11-08-metier-policier-design.md), features **64, 65, 66** ; §3 (« Appel à
l'aide » dépend de « Notification avec repère, à mettre en commun » ; « alarmes, enregistreur » dépendent de la machine
électrique du socle), §4 (alerte avec repère, journal), §7 (« un transmetteur sans courant reste muet », « un enregistreur
note inconnu masqué », scénario de cambriolage), §8 (transmetteur sans usure, enregistreur qui s'use). Règle de Killian : le
mod ne code aucune loi.

## Dépendances relevées dans `main` (e693c720, 16/12)

| Dépendance | Où | Verdict |
|---|---|---|
| Socle machine : FE, usure, pannes, état de bloc `STATE` | `machine/ElectricMachineBlock(Entity)` | présent ; **il n'a pas d'option « sans usure »** : ajoutée ici (une méthode surchargeable, comportement inchangé pour les autres) |
| Réseau électrique : compteur, disjoncteur scellé, fournisseur, relevé (`REMOVED`, `SEAL_BROKEN`) | `grid/*` | présent : couper le courant d'un bâtiment laisse déjà une trace au relevé du compteur |
| Énergie : capacité `ENERGY`, câbles de Create Crafts & Additions | `machine/MachineEnergyStorage` | présent |
| Rôles, réserve police, journal, casier | `RoleGate`, `PoliceJournal`, `CriminalRecords` | présents (P1) |
| Établi de policier et tag `bench/police` | `bench/BenchKind.POLICE` | présent (P1) |
| Signal de redstone d'un crochetage réussi | `police/lock/ForcedSignal` | présent (P3) : il se branche tel quel sur un transmetteur |
| Alerte avec repère **commune** médecin-police | `medical/DoctorAlerts`, `DownedMarkersPacket` | **la moitié médecin seulement** (lot M2) ; la mise en commun est prévue par le cahier et par le plan P1 (« P6 ») : **elle fait partie de ce lot** (tâche 1), sans toucher à ce que fait le médecin |
| Alertes du maire | `townhall/SpendAlert` | alerte de dépense du trésor, sans repère ; sans rapport avec ce lot, rien n'en dépend |
| Urgences 17 et 15 du téléphone (position au chat) | `phone/call/EmergencyService` | présentes (T3) ; le repère est branché ici (tâche 3) |

Aucune dépendance absente : rien ne bloque.

## Décisions de l'agent (contestables, reprises dans `docs/a-tester-par-killian.md`)

- Le moteur d'alerte est écrit **une fois** (`police/alert/RoleAlerts`) pour **un rôle donné** ; le police-sifflet, le
  transmetteur et le 17 l'appellent avec « policier », le 15 avec « médecin ». Le repère « joueur à terre » du médecin garde
  son paquet et son code (rien n'est cassé) ; les deux listes s'affichent côte à côte chez le client.
- Une alerte vit **5 minutes** de temps du monde (réglable), ou jusqu'à ce qu'un policier **réponde** (commande cliquable
  `/police alert respond`) ou **arrive** à 6 blocs. Elle est en mémoire du serveur : une relance l'efface (une alerte n'a pas
  de valeur au-delà d'une session).
- Le sifflet : un appel toutes les **30 s** par joueur ; il n'a besoin d'aucun rôle (« distribué ou vendu aux habitants ») ;
  sans policier connecté, le sifflet siffle quand même (le joueur n'est pas informé de ce que le serveur sait).
- Le nom de l'appelant est celui que **ses voisins lisent** (surnom ; « Inconnu masqué » sous une cagoule, sauf pour l'équipe).
- Transmetteur : son nom vient de l'objet renommé à l'enclume, ou d'une étiquette (clic droit avec une étiquette nommée) ; sans
  nom : « Alarme de <propriétaire> ». Il consomme **4 FE/tick** et garde **40 FE** (deux secondes : une coupure le rend muet
  presque aussitôt, le geste de cambrioleur compte). Il est sans usure : il ne tombe jamais en panne.
- Enregistreur : zone **centrée sur le bloc**, trois tailles de 1 à 8 × 4 × 8 réglables à l'écran par le propriétaire (ou
  l'équipe) ; le registre garde **200 lignes** ; un « trou » est une période de plus de **10 s** sans relevé (coupure ou panne
  pendant que le bloc est chargé). Le temps où personne ne charge le bloc n'est **pas** un trou : personne n'a pu entrer.
- « Objet listé » du masque : le tag `oneforallsurvival:recorder_masks` (cagoule, citrouille sculptée, masques d'Hospitals) ;
  un datapack le complète. Le nom d'un joueur à visage découvert est celui que le Tab montre.
- Signal de l'enregistreur : une impulsion de **1 s** à chaque entrée, **sous courant seulement**.

## Tâches

### Task 0 : plan, traçabilité, dépendances

- [x] Ce plan et `docs/verifications/lot-p5-tracabilite.md`. Commit `docs(p5): plan, traçabilité et dépendances`.

### Task 1 : le socle commun de l'alerte avec repère

**Fichiers :** `police/alert/{AlertKind,AlertRules,Alert,RoleAlerts,AlertMarkersPacket}.java`,
`police/alert/client/{AlertMarkersClient,AlertMarkersOverlay}.java`, `bench/BenchNetwork` (paquet 90, protocole), `PoliceCommands`
(`/police alert respond`), `PoliceConfig`, `PoliceAction`, langues.

- [ ] Règles pures (délai entre deux appels, expiration, arrivée, étiquette) et paquet (bornes) en JUnit, rouges d'abord.
- [ ] Service : lever une alerte, ligne au chat des seuls joueurs du rôle (jamais un faux joueur, jamais l'appelant), à la
  connexion pour les alertes ouvertes, repère par paquet une fois par seconde ou sur-le-champ, réponse qui clôt pour tous,
  arrivée qui clôt, expiration.
- [ ] Client : colonne de lumière et icône à l'écran, par type (sifflet, alarme, appel), à côté de la croix du médecin.
- [ ] Commit `feat(police): alerte avec repère commune au policier et au médecin (lot P5, tâche 1)`.

### Task 2 : le sifflet (64)

**Fichiers :** `police/alert/WhistleItem`, `PoliceRegistry`, recette de l'établi de policier, tag `bench/police`, textures
(`tools/gen_textures_p5.py`), modèle, langues, `PoliceAction.WHISTLE`.

- [ ] Utiliser le sifflet : son, alerte aux policiers, journal, délai de 30 s, refus à terre / menotté / étourdi.
- [ ] GameTests : le repère n'arrive qu'aux policiers ; le délai tient ; le sifflet d'un joueur masqué ne le nomme pas.
- [ ] Commit `feat(police): sifflet et appel à l'aide (lot P5, tâche 2)`.

### Task 3 : le 17 et le 15 donnent aussi un repère

- [ ] `EmergencyService.dial` lève l'alerte du service ; « Pris en charge » clôt l'alerte. Essai : un appel au 17 donne le repère.
- [ ] Commit `feat(police): les urgences 17 et 15 posent le repère (lot P5, tâche 3)`.

### Task 4 : machine sans usure et transmetteur d'alarme (65)

**Fichiers :** `machine/ElectricMachineBlockEntity` (`wears()`), `police/alarm/{AlarmRules,AlarmTransmitterBlock,
AlarmTransmitterBlockEntity}.java`, `PoliceRegistry`, blockstate et modèles, loot, recette (établi d'ingénieur), langues.

- [ ] Règles pures : front montant, muet sans courant, nom par défaut. Rouges d'abord.
- [ ] Bloc : recevoir la redstone ; sous courant, alerte aux policiers au nom du propriétaire ; sans courant, rien ; jamais
  d'usure ; nom conservé dans l'objet ; ligne au journal.
- [ ] GameTests : sans courant muet ; coupure du courant (un seul tic d'avance) puis muet ; sous courant, alerte ; sans usure
  après des milliers de tics ; branché sur un crochetage forcé (le signal de P3).
- [ ] Commit `feat(police): transmetteur d'alarme (lot P5, tâche 4)`.

### Task 5 : l'enregistreur de passage, la machine (66)

**Fichiers :** `police/recorder/{RecorderRules,RecorderLog,PassageRecorderBlock,PassageRecorderBlockEntity}.java`, tag
`recorder_masks`, `PoliceRegistry`, blockstate et modèles, loot, recette, langues.

- [ ] Règles pures : zone bornée, entrée notée une fois, plafond de lignes, trous (seuil, bornes), « inconnu masqué ». Rouges d'abord.
- [ ] Bloc : note les entrées, masqués compris ; s'use ; trou noté à la coupure et à la panne ; impulsion de redstone sous
  courant ; sauvegarde ; nom jamais lu après coup (le nom noté est celui du moment).
- [ ] GameTests : inconnu masqué ; trou après coupure ; trou après panne ; aucune note sans courant ; plafond ; impulsion.
- [ ] Commit `feat(police): enregistreur de passage (lot P5, tâche 5)`.

### Task 6 : lire l'enregistreur et régler sa zone

**Fichiers :** `police/recorder/{RecorderOpenPacket,RecorderSetPacket}`, `police/recorder/client/RecorderScreen`.

- [ ] Clic droit : le propriétaire, un policier ou l'équipe lit ; seuls le propriétaire et l'équipe règlent la zone ; paquets
  vérifiés côté serveur (distance, droit, bornes). Écran : en-tête (état, zone), liste défilante, trous en rouge.
- [ ] Un policier qui lit un enregistreur qui n'est pas le sien : ligne au journal (« lire un enregistreur de passage qui n'est
  pas le sien », §4).
- [ ] Commit `feat(police): lecture et réglage de l'enregistreur (lot P5, tâche 6)`.

### Task 7 : essais du lot

- [ ] JUnit ciblés (`police.alert.*`, `police.alarm.*`, `police.recorder.*`) et GameTests filtrés (`AlerteVillePoliceGameTests`,
  `AlarmeGameTests`, `EnregistreurGameTests`), sans puis avec le pack.
- [ ] L'étape E2E **police seule** étendue (sifflet, transmetteur, enregistreur, relance).
- [ ] Banc à deux vrais clients `duo-cambriolage` : coupure de courant, crochetage, enregistreur qui montre le trou et
  l'« inconnu masqué », serrure forcée constatée, transmetteur sans courant muet, puis sous courant qui sonne ; un appel au
  sifflet vu du seul policier. Captures regardées.
- [ ] Commit(s) `test(police): … (lot P5)`.

### Task 8 : fin de lot

- [ ] Wiki (`docs/wiki-instructions.md`), `docs/a-tester-par-killian.md`, `docs/verifications/lot-p5.md`, case de
  `tasks/todo.md`, leçon dans `tasks/lessons.md` si utile, ménage, retrait de la copie de travail.
