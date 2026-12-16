# Lot A de l'agriculteur : établi, faucille et faux, grenier communal, plan

> Exécuté tâche par tâche par un seul agent, avec une relecture critique après chaque tâche.

**But :** le rôle Agriculteur a enfin des actions propres (établi d'agriculteur, faux), et la ville partage ses vivres
avec une trace (grenier communal, registre, droits, rachat par la ville).

**Cahiers :** [métier d'agriculteur](../../specs/archive/2026-11-08-metier-agriculteur-design.md) (§4 en entier, §5 **27** et **32**,
§7), [économie](../../specs/archive/2026-11-08-economie-design.md) (§6 « Branchements avec les métiers » : le grenier paie
les dépôts au prix de la ville ; quête « Livrer »). Établi : [cahier des types de
recettes](../../specs/archive/2026-11-08-etabli-types-de-recettes-design.md) (non exécuté, hors périmètre).

**Ce qui existe et se réutilise (lu dans le code, `6e9366f1`)** :

| Pièce | Où | Ce que le lot en fait |
|---|---|---|
| Métier d'établi | `bench/BenchKind` (ingénieur, médecin, policier), `BenchRouting`, `BenchCatalog`, `BenchRegistry`, `JobBenchBlock`, `JobBenchBoxes`, menus, paquets, JEI, `WorkshopSavedData` (file et stock par métier) | une constante `FARMER`, un tag `bench/farmer`, une liste de mods, un habillage |
| Rôle | `RoleGate.canDoWork` (générique), rôle `agriculteur` déjà au registre des rôles | `requireFarmer`, message de refus |
| Décor rendu à la table | tag `table_decor` (`BenchCatalog.stays`) | un tag `table_food` sur le même modèle |
| Grand livre, trésor | `TreasuryAccount.payValue`, `CommerceDelivery.payToSafeFirst`, `TreasuryLedger`, `MoneyTransfer`, `TownRecord` | rachat des dépôts par la ville |
| Quêtes | `QuestProgress.deliver` (sans appelant), `QuestCategory.DELIVER(counted=false)` | le grenier l'appelle |
| Péremption | `FoodStamp`, `FoodEvents.consolidate` (à l'ouverture d'un menu) | le grenier ne change rien au rythme |
| Objet « relevé » | `grid/MeterReadingItem` | modèle du relevé du grenier |

## Contraintes globales

- Textes en français avec accents (`fr_fr`), `en_us` de repli. Jamais « SolarTown ».
- Le serveur fait foi : chaque geste est revérifié (rôle, bloc présent, distance de 8 blocs, menu ouvert).
- Les établis d'ingénieur, de médecin et de policier ne changent ni de comportement ni d'identifiant.
- Un citoyen garde de quoi se nourrir : semer, récolter à la main, faucille, manger, déposer au grenier, et tout ce qui
  se mange reste fabricable à la table.
- Le mod ne code aucune interdiction de RP.
- Protocole : relire `BenchNetwork.PROTOCOL` au moment de la montée et prendre la valeur suivante (32 au début du lot),
  une seule montée pour le lot.
- GameTests : 8 par lot au plus, un lot à soi pour tout essai qui touche un état global (trésor, prix de la ville,
  réglages), joueurs d'essai en survie, rangés en `@AfterBatch` ; sans puis avec le pack.
- Lancements : verrou Minecraft (procédure du `CLAUDE.md` global), `ActiveProcessorCount=8`, Gradle `--priority=low
  --max-workers=4`, rien au-dessus de 60 % de CPU ni sous 8 Go de RAM libre après le lancement.
- Commits par chemins, `git pull --rebase origin main` puis `git push origin HEAD:main`. Pas de jar exporté.

## Tâche 0 : preuves préalables

À prouver avant de s'appuyer dessus (lecture des jars du cache, puis GameTests) ; résultats notés dans
`docs/verifications/lot-agriculteur-a.md`.

| # | Fait supposé | Tâches | Si faux |
|---|---|---|---|
| F1 | Farmer's Delight 1.3.4 : `cabbages`, `onions`, `rice_panicles`, `tomatoes` sont des `CropBlock` ; `rice` (pied dans l'eau) et `budding_tomatoes` n'en sont pas | 3 | liste par tag |
| F2 | Une propriété entière nommée `age` existe sur chaque culture prise en charge (maturité lue sans accès réfléchi) | 3 | `CropBlock.isMaxAge` et `getStateForAge` seulement |
| F3 | Les recettes de table de Farmer's Delight dont le résultat se mange se reconnaissent par `isEdible`, les tags `farmersdelight:feasts`, `pies`, `drinks` | 1 | liste écrite à la main |
| F4 | `onItemUseFirst` est appelé avant le `use` du bloc (buisson à baies, plant de tomate), côté serveur | 3 | écouteur `RightClickBlock` |
| F5 | La récolte par la faucille déclenche `BlockEvent.BreakEvent` (protections et quête de récolte) par `ForgeHooks.onBlockBreakEvent` | 3 | appel direct de `QuestProgress` |
| F6 | Une trémie dépose dans un bloc qui n'offre que la capacité d'objets, et n'en tire rien si la capacité refuse l'extraction | 4 | `Container` avec faces |

## Tâche 1 : le métier d'établi « agriculteur »

- `BenchKind.FARMER("farmer", "agriculteur", RoleGate.FARMER_ONLY_KEY, "farmer_bench", "bench/farmer")` ;
  `RoleBook.FARMER_ROLE_ID` ; `RoleGate.isFarmer`, `canDoFarmerWork`, `requireFarmer`.
- `BenchConfig.farmerMods` (défaut `farmersdelight`) ; tag `bench/farmer` (faucille, faux, grenier).
- Tag `table_food` (`required: false`) : tout ce qui se mange ou se boit chez Farmer's Delight, les ingrédients de cuisine
  (pâte, fond de tarte) et les produits de culture rendus par les caisses et les sacs.
- Bloc `farmer_bench` et sa recette de table (matériaux vanilla), butin, hache, langues, onglet créatif, journal du
  catalogue.
- JUnit : routage, refus, habillage. GameTests (`EtabliAgriculteurGameTests`) : couteaux et marmite à l'établi, sandwich et
  tarte à la table, caisse défaite à la table, citoyen et ingénieur refusés, faux joueur refusé, file et stock à part,
  avec le pack : aucune recette de Farmer's Delight comestible hors de la table.

## Tâche 2 : visuels de l'établi

Textures (`tools/gen_textures_a1.py`), modèle 3D du bloc en quatre états (plan de grange, bocaux, sacs de graines,
serpette), boîtes de collision, habillage de l'écran `BenchStyle.FARMER` (bois clair, toile de jute, ficelle ; vert
feuille, paille, brun ; étiquettes de sacs de graines, boutons en planchettes, épis). Captures aux deux tailles,
regardées.

## Tâche 3 : la faucille et la faux (feature 27)

- `farm/HarvestRules` (pur, testé en JUnit) : zone (3 × 3, 5 × 5), bonus.
- `farm/HarvestService` : culture prise en charge (`CropBlock` ou tag `sickle_harvestable`), mûre (âge au maximum), butin
  de la loot table avec l'outil (fortune), replantation (une graine prise dans le butin, les autres propriétés du bloc
  gardées), vivaces (`sickle_perennial` : buisson à baies, plant de tomate), grappes à retirer (`sickle_no_replant` :
  riz), protections (`level.mayInteract`, `BreakEvent`), bonus du métier (`farmerBonusChance`, 20 %).
- `farm/SickleItem` (`onItemUseFirst`), usure par coup (faucille 128, faux 384), attente entre deux coups (faucille
  10 tics, faux 30), fortune à la table d'enchantement et à l'enclume. Faux : `RoleGate.requireFarmer`.
- Recettes à l'établi d'agriculteur (tag `bench/farmer`) ; textures.
- GameTests : culture pas mûre intacte, replantation, fortune, zone, faux refusée au citoyen et au faux joueur, buisson,
  cacao, verrues, riz, tomate sur corde, bonus, protection ; avec le pack : déployeur de Create.

## Tâche 4 : le grenier, côté serveur (feature 32)

- Bloc `granary` non électrique, incassable tant qu'il n'est pas vide (dureté -1, piston bloqué, `BreakEvent` annulé même
  en créatif, comme le coffre-fort), butin de son seul bloc ; `/setblock` : le contenu tombe au sol.
- `GranaryBlockEntity` : `granarySlots` (108), tag `granary_accepted`, capacité d'objets **entrée seule** (« automatique »
  au registre), registre `GranaryLedger` (500 lignes : date réelle, jour du monde, joueur, objet, quantité, genre),
  droits : rôles autorisés (agriculteur au départ) et joueurs nommés.
- `GranaryRules` (pur) : retirer (équipe, rôle autorisé, nommé) ; régler les rôles (agriculteur, équipe) ; nommer
  (agriculteur, maire, équipe).
- `GranaryMenu` : 54 cases par page ; les mouvements se notent par différence avant/après chaque clic.
- GameTests : acceptation à deux rôles, refus du retrait par chaque chemin (clic, maj-clic, chiffre, double clic, Q,
  échange), trémie dessus et dessous, casse, registre relu après sauvegarde, péremption inchangée.

## Tâche 5 : l'écran du grenier et le relevé

Onglets Stock, Registre, Droits, Achats ; paquets (une montée de protocole) ; objet `granary_statement` (les
`granaryStatementLines` dernières lignes), lisible au clic droit. Visuels et captures aux deux tailles.

## Tâche 6 : la ville achète ses réserves, et la quête « Livrer »

- `GranaryMarket` (donnée du monde) : offres (objet, prix à l'unité en cuivres, quantité encore voulue) fixées par le
  maire ou l'équipe (onglet Achats et `/townhall granary`), inscrites au registre public ; compteur, par objet, de ce qui
  a été retiré et pas encore rendu (un dépôt qui ne fait que rendre n'est ni payé ni compté).
- Dépôt à la main : payé par le trésor (`payValue`, `payToSafeFirst`, ligne du registre du trésor, transfert
  `GRANARY_BUY`), autant d'unités que la quantité voulue et le trésor le permettent. Dépôt automatique : jamais payé.
- `QuestCategory.DELIVER` comptée, `QuestProgress.deliver` pour les dépôts nets ; modèles de quêtes de livraison.
- GameTests : paiement, quota, trésor vide, retrait puis redépôt non payé (même d'un autre grenier), faux joueur, quête.

## Tâche 7 : captures et wiki

Captures regardées (établi, outils, grenier et ses quatre onglets, relevé, aux deux tailles). Wiki selon
`docs/wiki-instructions.md` en entier.

## Tâche 8 : essais réels et passes finales

Banc à deux vrais clients (mode `duo-agri` : citoyen et agriculteur : refus de l'établi et de la faux, récolte, dépôt,
refus de retrait, droits, relevé, registre, achat de la ville) ; étape de l'E2E sur serveur dédié avec le pack, puis
après relance ; JUnit et GameTests sans puis avec le pack ; revue critique ; `docs/a-tester-par-killian.md`,
`docs/verifications/lot-agriculteur-a.md`, `tasks/todo.md`.

## Points de relecture

1. Un objet de Farmer's Delight qui se mange parti de la table (échec du cahier) : essai sur le catalogue complet.
2. Les trois établis existants inchangés (catalogues, durées, files).
3. Un retrait au grenier sans droit, par n'importe quel chemin de clic ou automate ; un objet dupliqué ou perdu.
4. Une boucle retrait et redépôt qui viderait le trésor.
5. Une culture pas mûre cassée ; une graine créée de rien ; la faux utilisable par un citoyen ou un automate.
