# Lot Policier P2 : vérification

Plan : [établi, taser, contraventions et cellule](../superpowers/plans/archive/2026-12-10-lot-policier-2.md).

## Tâche 0 : faits préalables (10/12/2026, base `78636b9`)

| # | Verdict | En une phrase |
|---|---|---|
| F1 | VRAI, avec la liste des endroits | un `BenchKind` de plus suit seul au menu, aux paquets, à JEI, aux files et aux stocks |
| F2 | VRAI, avec un écart pour la tâche 4 | un seul débit par facture publique ; mais `settleByHand` refuse les factures publiques |
| F3 | VRAI (sonde) | une répartition `firstaid:standard` `{"chest": ["body"]}` ne blesse que le torse |
| F4 | VRAI (sonde), avec un écart pour la tâche 5 | la porte de fer ne s'ouvre pas à la main ; la redstone passe aussi par la pose |
| F5 | VRAI (sonde), avec un écart pour la tâche 6 | perle et chorus s'annulent ; une TNT sans auteur existe |
| F6 | VRAI | la garde `RightClickItem` des contraintes coupe tout objet tenu, taser compris |

### F1 : ce qu'un métier d'établi de plus demande

Lu et cherché (`grep BenchKind`). Suivent seuls, par `BenchKind.values()` ou par identifiant : bloc, objet, entité de
bloc et menu (`BenchRegistry.bench`), écrans (`BenchClientEvents`), catalogue et routage (`BenchCatalog`,
`BenchRouting`), paquets (`QueuePacket`, `RecipeListPacket`, `writeEnum`), files et stocks (`WorkshopSavedData`,
identifiant en texte), JEI (`BenchJeiPlugin`), « toujours sur la table » (`ALWAYS_ON_TABLE`), clés de refus
(`OrderResult.refusalKey`, suffixe), titre du stock (`BenchStockMenu`, `BenchStockScreen`, suffixe).

À écrire à la main, un par un : `BenchKind` ; `BenchConfig.modsByKind` et son réglage ; `BenchRegistry.properties`
(`switch`) et l'onglet créatif (l'objet de chaque métier y est nommé) ; `JobBenchBlock` (boîtes) ; `BenchStyle.of`
(`switch`) ; le tag `bench/<métier>` ; recette, butin, blockstate, modèles, textures, `mineable/axe` ; les textes
(`block.*`, `.tooltip`, `refused.*.<métier>`, `stock.title.<métier>`, `stock.back.tooltip.<métier>`) ; la ligne de
journal du catalogue. Hors tâche 1 : `WikiExports` n'exporte que les recettes de l'ingénieur (à revoir à la tâche 10).
Un métier de plus n'oblige pas à monter le protocole : un client sans le bloc est déjà refusé par la synchronisation
des registres de Forge (comportement de Forge, non rejoué ici) ; le lot montera le protocole à la tâche 7.

### F2 : un amende ne se paie qu'une fois

- `DirectDebit.present` (minuit) et `DirectDebit.payNow` (objet facture, par `InvoiceService.pay`) exigent le statut
  `DUE`, appellent `registry.markPaid` **avant** `DebitPayee.receive`, et `markPaid` refuse tout autre statut. Tout se
  passe sur le fil du serveur. `receive` n'est appelé que par `DirectDebit.deliver` ; s'il lève une exception, les pièces
  sont rendues et la facture redevient due (`reopen`).
- `InvoiceRegistry.cancel` passe la facture à `CANCELLED` : `present` répond `NOT_DUE`, `payNow` `ALREADY_SETTLED`.
- **Écart pour la tâche 4** : `InvoiceRegistry.settleByHand` refuse une facture publique, par construction.
  « Marquer payée à la main » (`FineService.settleByHand`, `/police fine paid`) ne peut donc pas l'appeler : il faut
  annuler la facture (`cancel`) et écrire « payée à la main » au casier et au journal, ou ajouter au registre une
  méthode réservée au créancier public. Dans les deux cas, plus de prélèvement ensuite.

### F3 à F5 : la sonde

GameTest jetable `SondeP2GameTests` (jamais commité), avec les mods du pack, journal `[sonde-p2]` du 10/12 à 17:44.

- **F3** : trois coups de 1,0 d'un type de dégât d'essai réparti `{"chest": ["body"]}` : torse 6, 5, 4, 3 ; les sept
  autres membres intacts. Témoin avec `police_baton` (`head` vers `head`) : seule la tête descend. Le type du taser
  doit avoir son propre `message_id` (leçon de P1).
- **F4** : porte de fer vanilla, `BlockState.use` à la main nue rend `PASS`, porte fermée ; un bloc de redstone voisin
  l'ouvre. Lu dans le code (javap) : `DoorBlock.getStateForPlacement` lit **aussi** `hasNeighborSignal`. **Écart pour la
  tâche 5** : la porte de cellule doit surcharger `neighborChanged` **et** `getStateForPlacement`, sinon elle se pose
  ouverte à côté d'un bloc alimenté.
- **F5** : un écouteur qui annule `EntityTeleportEvent.ChorusFruit` et `.EnderPearl` laisse le joueur en place (la perle
  est consommée). `ExplosionEvent.Detonate` : une `PrimedTnt` allumée par un joueur donne ce joueur par
  `getIndirectSourceEntity`, une `PrimedTnt` sans auteur donne `null`. **Écart pour la tâche 6** : une TNT allumée à la
  redstone n'a pas d'auteur ; un détenu peut s'en servir au levier. La protection des murs doit aussi couvrir une
  explosion sans auteur qui éclate dans la cellule.

### F6 : étourdi et menotté ne tirent pas

`PoliceRestraints.onRightClickItem` annule `PlayerInteractEvent.RightClickItem` pour tout objet non vide dès que
`RestraintRules.may(niveau, USE_ITEM)` est faux (étourdi ou menotté) ; `Item.use` n'est alors pas appelé. Le clic sur un
bloc ou une entité ne contourne pas : `onRightClickBlock` et `onEntityInteract` refusent aussi. Déjà essayé avec des
boules de neige : `EtourdiGameTests` (l'étourdi) et `MenottesGameTests` (le menotté), verts à la passe complète de P1
(1804 sur 1804). Le taser n'a donc rien à contrôler de ce côté, à condition de tirer depuis `Item.use`.

## Tâches 1 à 7 (10 et 11/12/2026)

| Tâche | Livré | Commit |
|---|---|---|
| 1 | établi de policier, recettes retirées de la table | `d194ea6` |
| 2 | habillage de l'établi et modèle du bloc | `f47f2f8` |
| 3 | taser à batterie | `4a9ab98` |
| 4 | contraventions prélevées au profit du trésor | `4ce95d4` |
| 5 | porte de cellule et détection du volume clos | `60a49d2` |
| 6 | incarcération en temps connecté, évasion, parois protégées | `48f9720` |
| 7 | écrans du carnet et de la cellule, protocole 26 | voir `task-7-report.md` |

Les preuves de chaque tâche (essais rouges avant le code, mutations) sont dans leurs rapports.

## Tâche 8 : visuels (11/12/2026)

Taser, carnet et porte de cellule en volume ; porte verrouillée reconnaissable (barre jaune et noire, cadenas, témoin
rouge). Un vrai client : 80 images à 1280 x 720 puis à l'échelle 4, 0 échec, regardées en planches.

## Tâche 9 : deux vrais clients (11/12/2026)

Banc `tools/minecraft/deux-clients.ps1`, mode `duo-police2` (Robin policier, Maelle citoyenne, serveur dédié neuf) :
fabrication à l'établi, refus de l'établi à Maelle, témoin de minage, tir au taser, menottes, porte, escorte dans la
cellule, fouille et saisie, verrou, incarcération de 5 min par l'écran, parois qui résistent, déconnexion de 25 s et
retour (le temps hors ligne ne compte pas), fin de peine, sortie, contravention payée aussitôt, casier et journal.

Premier passage : 15 échecs. Le tir **repoussait** la cible hors de portée des menottes (défaut du jeu, corrigé :
`TaserItem.onKnockBack`, vérifié par un GameTest) ; deux attentes de l'essai étaient fausses (message de refus de
l'établi, avis d'amende devenu reçu). Passage final : **tout passe** (69 et 45 pas).

Bancs du téléphone rejoués :

| Banc | Résultat (pas réussis, client a puis b) | Arbre |
|---|---|---|
| `duo-police2` (rejoué) | tout passe : 69 et 45 | rebasé, protocole 28 |
| `duo` | tout passe : 228 et 133 | protocole 26 |
| `duo-echo` (rejoué) | tout passe : 124 et 78 | rebasé, protocole 28 |
| `duo-ombre` | tout passe : 89 et 105 | protocole 26 |
| `duo-store` | tout passe : 107 et 109 | protocole 26 |
| `duo-abonnement` | tout passe : 112 et 78 | protocole 26 |

`duo-echo` a d'abord échoué deux fois : le badge de la Mairie (l'essai prenait la première publication de la mairie, qui
annonce désormais d'elle-même ; corrigé dans l'essai), puis 37 et 25 échecs sur une machine saturée au démarrage (page
du téléphone en repli après 60 s ; mes essais JUnit et d'autres lancements tournaient en même temps ; cause supposée,
le passage seul est vert).

## Tâche 10 : revue critique (11/12/2026)

Regardé : les 80 images de la tâche 8, les images des deux clients du parcours, les écrans en français.

| Constat | Suite |
|---|---|
| Le tir du taser repoussait la cible hors de portée des menottes | corrigé (tâche 9) |
| Porte verrouillée et déverrouillée identiques à l'image | corrigé (tâche 8) |
| Carnet et porte réduits à un trait à la troisième personne | corrigé (tâche 8) |
| Casier et extrait : « peine purgée (par <le détenu>) » se lit comme si le détenu s'était libéré | corrigé : une peine finie d'elle-même n'a plus d'auteur |
| Façons de rester bloqué relues : mort (peine levée), porte détruite (peine levée), policier parti (la peine court), détenu à terre (la peine court), déconnexion (peine figée) | rien à corriger |
| Verrouiller puis incarcérer demande : porte, escorte, porte, verrou, écran. Le geste est long à deux, mais chaque étape protège le détenu d'une incarcération à son insu | laissé, à juger par Killian en jeu |
| Une cellule se contrôle en volume clos : un pot de fleurs ou une tige de l'End dans la paroi laisse un trou apparent | laissé (choix de la tâche 4/5, voir les questions) |
| Motifs d'amende et « Trésor de la ville » en français chez un client anglais (texte du serveur) | existait avant ce lot, non traité |
| Une personne menottée garde son objet visible en main à la troisième personne (elle ne peut pas s'en servir) | comportement venu du lot P1, laissé |
| Cahier : serrures, crochetage, mandats (P3), traces (P4), alarmes (P5) | hors de ce lot |

Vidéo courte du parcours (montée depuis le banc filmé, deux points de vue à la suite) :
`.superpowers/sdd/2026-12-10-lot-policier-2/parcours-p2.mp4`.

## Passes de fin de lot (11/12/2026)

- JUnit : 2 584 essais, 0 échec, 1 ignoré.
- GameTests **avec** le pack : 1 938 sur 1 938.
- GameTests **sans** le pack, arbre final (12/12/2026, `e95abce` + correctifs E2E) : **1 938 sur 1 938, 0 échec**, 2 min 24 s
  (journal `build/lancements-minecraft/12-160058`). Les 3 échecs de `ConvalescenceGameTests` vus avant le rebase ne se
  reproduisent plus (corrigés par `5cee184`, constat : la passe complète est verte).
- E2E sur serveur dédié avec le pack (12/12/2026, journal `build/lancements-minecraft/12-152434-e2e-complet`) :
  premier passage **725 passés, 0 échec** (« TOUT PASSE » à 15:53) ; relance après avance d'horloge **194 passés, 0 échec**
  (« TOUT PASSE » à 15:59). Durée du dernier passage complet : environ 35 min.
- Défauts trouvés en jouant l'E2E, tous dans l'essai et non dans le jeu, corrigés puis rejoués : la clé des menottes
  cliquée trop loin du figurant (Dev éloigné par l'étape de la cellule) ; les menottes rendues par la cellule faussaient
  le décompte ; l'amende créditée au trésor faussait les références de l'électricité (`r_*`, `arret`) et le solde du
  trésor attendu à zéro à la relance (l'amende est maintenant rendue par `/eco treasury take`) ; les lignes de dossier
  ajoutées par M4 après la paillasse (référence `lignes` réécrite) ; clic de l'œuf d'apparition de l'étape du butin
  rejoué toutes les 5 s.
- Échecs intermittents non attribués : `E2eVivres` « ragoût sans date » une fois (13:07, passé aux passages suivants sans
  changement, cause non trouvée) ; œuf du butin non consommé une fois (05:05, cause non prouvée, clic maintenant rejoué).

## Non prouvé et limites

- Mode « police seule » de l'E2E (persistance hors ligne de la détention, de l'amende et du temps de menottes,
  `relancerP2`) : non rejoué dans cette passe. Le passage complet joue les étapes de P2 mais pas cette relance dédiée.
- Cause des deux échecs intermittents ci-dessus (ragoût, œuf) non trouvée.
- Peine de 30 minutes jamais vécue en entier ; équilibrage du taser ; évasions non imaginées ; Mac ; jar de production ;
  pack complet sur le mini PC ; relecture du wiki par un autre agent.
