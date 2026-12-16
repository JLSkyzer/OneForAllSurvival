# Lot M3 (médecin) : vérification

Plan : [lot M3](../superpowers/plans/archive/2026-12-10-lot-medecin-3.md). Ce document se complète à chaque tâche.

## Preuves préalables (tâche 0, 10/12/2026)

Sources : le jar d'Hospitals `h2fZRbSr` (brut et mappé), Medical Remedies 1.3.0.0 (fichier 9506080) et First Aid 1.1
(5531834) du cache Gradle, lus par Python (`-I`) et `javap`, et une sonde jetable (`SondeM3GameTests` avec le pack et
`SondeM3Client` sur un vrai client), retirée avant le commit avec tout ce qu'elle posait.

### E1 à E7 relus

| # | Verdict | Relecture |
|---|---|---|
| E1 | **Établi, avec une correction** | `data/hospitals/recipes` : **237 recettes** (227 `crafting_shaped`, 9 `crafting_shapeless`, 1 `smelting` : `stainless_steel`), pour **228 résultats distincts** (six objets ont plusieurs recettes) ; le plan écrivait « 237 résultats ». Tag `hospitals:pills` : 45 objets dont `creative_pill`, aucun n'a de recette. Au `RecipeManager` du pack : 236 de table et 1 de cuisson. |
| E2 | **Établi** | `javap -p` des 161 classes de `net.derpymeow.hospitals.block` : 8 seulement ont `use` ou une entité (`CentrifugeBlock`, `IDCardScannerBlock`, `PurifierBlock`, `RoomFlagsBlock`, `RoomFlags2` à `5`). |
| E3 | **Établi** | Medical Remedies : 17 recettes de table (16 résultats `marbledsfirstaid`, dont `splint`, `antibiotic_pills`, `vitamin_pills` ; `cloth_to_wool` donne `minecraft:white_wool`), aucune `create:mixing` (0 fichier `create`), 10 appels `BrewingRecipeRegistry.addRecipe`. First Aid : 3 recettes (`bandage`, `plaster`, `morphine`). |
| E4 | **Établi, avec deux corrections** | Lisent `blood_type` : `BgettypeProcedure`, `BloodTypeTesterPunched`/`Rightclicked`, `BtypesetProcedure`, les deux `EmptySyringe…HitWithItem`, `IVKitRightclickedProcedure`, `RandomBloodTypeOnFirstJoinProcedure`, `BloodCommand` (`/blood type get` et `set`). **`SelfbloodcomparebagrightclickProcedure` est vide** (constructeur seul). Noms par groupe en `en_us` seulement. **`blood_bank_gui` n'est qu'une texture orpheline** et des clés de langue : voir F3. Surface **absente du plan** : le livre `textbookblood_101` affiche l'image `textures/screens/bm_medium.png`, qui explique les groupes (« permanent blood type », testeur, sang compatible ou non). |
| E5 | **Établi** | `ClipboardItem` et `FolderItem` : `extends Item`, constructeur seul ; `StethoscopeItem` : `appendHoverText` seul ; recettes `clipboardr`, `folderr`, `stethr` présentes. |
| E6 | **Établi** | Aucun dossier `data/oneforallsurvival/bench_overrides` dans `src/main/resources`, aucun tag de décor sous `tags/items`. |
| E7 | **Établi** | `lot-m1.md`, E8 : `BenchCatalog.stays` = `ALWAYS_ON_TABLE`, `tableAllowed`, tag `table_only` ; une config existante garde ses valeurs. |

### F1 à F8

| # | Verdict | Ce qui a été vu |
|---|---|---|
| F1 | **Établi pour les données, faux pour les ressources du client** | Avec le pack, côté serveur, nos fichiers de données remplacent ceux d'Hospitals (`worldgen/structure_set/pharmacy.json` : ensemble `hospitals:pharmacy` à 0 structure ; `recipes/xxr.json` : lue à la vitre et à la redstone ; pile : jar d'Hospitals puis le mod), avec ou sans `ordering="AFTER"` (déclaré quand même en tâche 4 : sans lui rien ne garantit l'ordre). **Sur un vrai client l'ordre est inverse** : pile de `hospitals:lang/en_us.json` = `[mod, jar d'Hospitals]`, l'écran titre lit « Blood Bag O- » malgré `AFTER` et notre fichier. **Conséquence** (tâche 5) : noms, infobulles et image du livre neutres par un **paquet de ressources intégré au mod**, obligatoire et placé au-dessus (`AddPackFindersEvent`, `Pack.Position.TOP`) ; à prouver sur un client en tâche 5. Vu en développement ; l'ordre dans le jar de service n'a pas été essayé. |
| F2 | **Établi** | Voir le verdict ci-dessous. `compileOnly fg.deobf("maven.modrinth:hospitals:…")` compile une classe de `src/main` qui nomme `HospitalsModVariables` **sans** le pack. Le kit rend `PASS` même quand il agit (ne pas se fier au résultat du geste) et ne fait rien à pleine vie (« You're Already Full Health ») ; avec First Aid la vie vanilla suit bien les parties (un coup : 20 → 10,6). |
| F3 | **Faux** | Aucun objet, bloc ni menu d'Hospitals ne contient « bank » (registres lus en jeu ; menus : centrifugeuse, purificateur, cinq livres) : `blood_bank_gui` est une image orpheline. **Conséquence** : rien à fermer, l'essai `lEcranDeLaBanqueDeSangEstFerme` disparaît ; à la place, la tâche 5 traite l'image du livre `textbookblood_101` (E4). |
| F4 | **Établi, avec un piège** | `PlayerContainerEvent.Open` donne le `BrewingStandMenu`, d'où le support est relié à son entité ; `PotionBrewEvent.Pre` annulé bloque la sortie. Témoin : sans annulation la morphine sort et l'ingrédient part. **Piège** : annulé, l'ingrédient reste et le support **recommence sans fin**, une unité de carburant par essai (3 annulations en 1 250 tics, carburant 20 → 15). La tâche 4 doit aussi arrêter la relance (sortir l'ingrédient ou ne pas démarrer, par mixin). |
| F5 | **Établi** | `hospitals:pharmacist` : avant vidage, niveau 1 : 3 offres, 2 : 8, 3 : 8, 4 : 6, 5 : 20 (journal) ; vidées à `VillagerTradesEvent` en priorité `LOWEST`, un villageois de ce métier n'a aucune offre. |
| F6 | **Établi** | Seule recette des trois mods à résultat vanilla : `marbledsfirstaid:cloth_to_wool` donne `minecraft:white_wool`, jugée sur le résultat donc laissée à la table. La tâche 4 la cache. |
| F7 | **Établi** | Un `JoueurDeTest` de rôle `medecin` ouvre une même classe de menu sous les deux types enregistrés (`engineer_bench`, `bench_stock`). |
| F8 | **Établi** | Classement ci-dessous : 98 à la paillasse, 123 au décor, 7 retirés. |

**Verdict F2 (une phrase) :** le mod ramène toute poche à `bloodbagonegative` et écrit `blood_type = O-` avant le geste, ce qui suffit à faire marcher le kit d'Hospitals sans le refaire (essai : poche O- sur patient O- ou AB+ : poche consommée et régénération ; poche A+ non ramenée sur O- : consommée avec lenteur et faiblesse, sans soin).

### F8 : classement des 228 résultats d'Hospitals (la liste fait foi pour la tâche 4)

Règle des « Choix de l'auteur » du plan : à la paillasse, tout objet qui n'est pas un bloc (hors matières et retirés) et
les blocs qui servent une fonction du cahier du médecin ; au décor, tous les autres blocs et les deux matières
(`stainless_steel`, `unprocessed_steel`, que demandent 52 blocs de décor). Classement par script (`BlockItem` ou non,
liste des blocs à fonction), relu nom par nom.

**Médecin (98) :**

anaesthetic_machine
, analytical_balance
, bedpan
, bedside_head_unit
, bloodbagempty
, bottle_filling_machine
, calender
, capsule_filling_machine
, centrifuge
, clipboard
, compounding_isolator
, empty_syringe
, folder
, forceps
, hand_sanitiser_dispenser
, heart_rate_monitor
, hospital_bed
, idcardvarient_1
, idcardvarient_2
, idcardvarient_3
, iv_stand
, largemedkit
, mask_helmet
, mug
, operating_table
, patientwristband
, pen
, percussionhammer
, pill_bottle_10
, pill_bottle_13
, pill_bottle_14
, pill_bottle_15
, pill_bottle_16
, pill_bottle_17
, pill_bottle_18
, pill_bottle_19
, pill_bottle_22
, pill_bottle_23
, pill_bottle_24
, pill_bottle_25
, pill_bottle_26
, pill_bottle_27
, pill_bottle_28
, pill_bottle_29
, pill_bottle_30
, pill_bottle_31
, pill_bottle_32
, pill_bottle_33
, pill_bottle_34
, pill_bottle_35
, pill_bottle_36
, pill_bottle_37
, pill_bottle_38
, pill_bottle_39
, pill_bottle_40
, pill_bottle_41
, pill_bottle_42
, pill_bottle_43
, pill_bottle_5
, pill_bottle_8
, pillbottle_0
, pillbottle_1
, pillbottle_11
, pillbottle_12
, pillbottle_2
, pillbottle_20
, pillbottle_21
, pillbottle_3
, pillbottle_4
, pillbottle_6
, pillbottle_7
, pillbottle_9
, purifier
, refridgerated_centrifuge
, retractor
, scalpel
, scrub_sink
, scrubs_boots
, scrubs_chestplate
, scrubs_helmet
, scrubs_leggings
, small_medkit
, stethoscope
, stickynote
, surgical_instruments
, surgical_lamp
, surgicalmarker
, surgicalscissors
, textbookbasic_101
, textbookblood_101
, textbookchem_101
, textbookpill_101
, textbooksteel_101
, tourniquet
, x_ray_machine
, xray_bucky_stand
, xray_light_box_blank
, xray_light_box_chest

**Décor, tag `table_decor` (123) :**

babybluextiles
, block_of_stainless_steel
, blue_desk_tray
, boringflooring
, brick_beige
, brick_dark
, brick_grey
, brick_red
, cardboard_box
, chair
, cladding_stone_effect
, classic_floortiles
, cleaning_trolley
, computer_ct_scan_viewer
, computer_screen_2_ct_scan_viewer
, computer_screen_2_xray_viewer
, computer_x_ray_viewer
, decorative_divide
, do_not_enter_sign
, doorsign
, drinks_fridge
, epos_cashier_system
, fetal_monitoring_workstation
, fire_exit_sign_ceiling_mounted
, fire_exit_sign_wall_mounted
, fire_extinguisher
, high_gloss_flooring
, id_card_scanner
, illuminated_pharmacy_sign
, institutionalwalltile
, laboratory_fridge
, labtiles_1
, labtiles_2
, labtiles_3
, labtiles_4
, largedarktiles
, largelightbluetiles
, life_support_syringe_pumps
, light_block
, medical_cross
, medical_gas_alarm_panel
, medical_gas_ceiling_mounted
, medication_drawers
, mini_tiles
, office_desk
, office_desk_phone
, office_desk_with_back
, office_printer
, office_wall_phone
, operating_room_control_panel
, paper_stack
, patient_informaiton_point
, pharmacy_counter
, pharmacy_counter_stocked
, pharmacy_counterwith_logo
, plastered_wall_beige
, plastered_wall_blue
, plastered_wall_green
, plastered_wall_grey
, plastered_wall_lime
, plastered_wall_sky_blue
, plastered_wall_white
, prescription_basket
, prescription_basket_empty
, prescription_shelf
, rack_shelves_linen
, rack_shelving_empty
, red_desk_tray
, roll_cage_storage
, room_flags
, shattered_wall_tiles
, smooth_concrete
, spilledblood
, stainless_steel
, sterile_work_counter_with_shelf
, sterile_worktop
, store_shelf_empty
, store_shelf_stocked
, strippedoakwallpanels
, strippedsprucewallpanels
, surgical_instrument_trolley
, surgical_refridgerated_cabinet
, surgical_trolley
, surgical_workstation
, surgical_worktop_table
, suspended_ceiling
, ultrasound
, unprocessed_steel
, ventilation
, vinyl_floor_aqua_type_1
, vinyl_floor_aqua_type_2
, vinyl_floor_beige_type_2
, vinyl_floor_blue_type_1
, vinyl_floor_blue_type_2
, vinyl_floor_green_type_1
, vinyl_floor_grey
, vinyl_floor_grey_type_1
, vinyl_floor_grey_type_2
, vinyl_floor_light_blue_type_1
, vinyl_floor_red_type_1
, vinyl_floor_salmon_type_2
, vinyl_floor_white_type_1
, vinyl_wall_aqua_type_2
, vinyl_wall_beige_type_2
, vinyl_wall_blue_type_2
, vinyl_wall_green_type_1
, vinyl_wall_grey_type_1
, vinyl_wall_grey_type_2
, vinyl_wall_light_blue_type_1
, vinyl_wall_red_type_1
, vinyl_wall_salmon_type_2
, vinyl_wall_white_type_1
, wall_storage_tubs_red
, wall_storage_tubs_yellow
, ward_resus_trolley
, ward_storage_drawers
, warning
, waste_bin_clinical_waste
, waste_bin_domestic_waste
, wet_floor_sign
, worktop
, worktop_with_shelf
, x_ray_light

**Retirés pour tout le monde (7) :**

blood_type_tester
, computer
, computer_chip
, doctor_spawn_egg
, nurse_spawn_egg
, phone
, tablet

### Écarts et points à signaler

- **16 blocs de décor exigent l'ordinateur ou la puce**, dont la recette est retirée (§7) : `computer_ct_scan_viewer`,
  `computer_screen_2_ct_scan_viewer`, `computer_screen_2_xray_viewer`, `computer_x_ray_viewer`, `epos_cashier_system`,
  `fetal_monitoring_workstation`, `id_card_scanner`, `life_support_syringe_pumps`, `medical_gas_alarm_panel`,
  `office_desk_phone`, `office_printer`, `office_wall_phone`, `operating_room_control_panel`,
  `patient_informaiton_point`, `surgical_workstation`, `ultrasound`. Question Q3 : la recommandation (vitre à la place de
  l'ordinateur, poudre de redstone à la place de la puce) est appliquée en tâche 4.
- `spilledblood` (décor) demande une poche de sang ou un seau de sang mélangé : accepté tel quel.
- La lampe d'opération et les négatoscopes restent à la paillasse (liste explicite du plan M3), alors que l'inventaire du
  plan M5 range la lampe et les négatoscopes imprimés au décor.

### Référence pour la tâche 1 (catalogue de l'ingénieur avant le lot)

Avec le pack, au commit `5b9ab4b` : « Etabli : 1160 recettes visibles au catalogue, 3 recettes speciales laissees sur la
table » et « recettes par mod du resultat {create=933, create_new_age=34, createaddition=25,
light_bulb_addon_create_crafts_and__addions=133, oneforallsurvival=35} ». Identifiants, durées et nombres d'ingrédients de
ces 1160 recettes relevés par la sonde (comparés après la tâche 1).

## Tâche 1 : un établi par métier, noyau serveur (10/12/2026)

- **JUnit** (`dev.oneforallsurvival.bench.*`) : 40 essais verts, dont `BenchRoutingTest` (5), vu rouge avant le code (classes
  absentes).
- **GameTests ciblés avec le pack** (`BenchMetiers`, `BenchOrders`, `Workshop`, `BenchCatalog`, `StockMenu`, `Usure`,
  `Monnaie`, `Antenne`, `AntenneDroits`, `Poste`, `BenchVisual`, lancés sous un espace de noms provisoire) : 157 essais
  verts après la correction d'un essai (ci-dessous). Pas de passe complète (tâche intermédiaire).
- **Catalogue de l'ingénieur** : « 1160 recettes visibles au catalogue, 3 recettes speciales », identique avant et après ;
  les 1160 lignes (identifiant, résultat, nombre, durée, ingrédients, catégorie) sont égales à la référence de la tâche 0.
- **Catalogue du médecin** : 255 recettes avec le pack (`hospitals` 236, `marbledsfirstaid` 16, `firstaid` 3).
- **Mutations vues rouges** (les trois dans la même passe, chacune reconnaissable à ses essais) : tout au catalogue de
  l'ingénieur → `uneRecetteVaAuBonCatalogue`, `lIngenieurGardeSonCatalogueAvantApres` ; rôle non vérifié →
  `unIngenieurNePeutPasCommanderSurLaPaillasse`, `unCitoyenEstRefuse` et les trois essais de l'antenne et du poste ; file
  partagée entre métiers → `unMedecinCommandeSurLaPaillasse`, `lesDeuxFilesAvancent`, `unAncienStockSeRetrouve`,
  `deuxMetiersSeRelisentSansSeMelanger`.

Écarts avec le plan :

- La paillasse n'a pas encore de bloc (tâche 2) : `BenchOrders.order(joueur, métier, recette, nombre, position)` sert aux
  essais ; la forme à quatre arguments déduit le métier du bloc, comme prévu.
- Le métier est porté par l'atelier (`PlayerWorkshop.kind`, clé `kind` de la sauvegarde), pas par `WorkshopEntry`.
- La relecture NBT des deux métiers est éprouvée en GameTest et non en JUnit (les piles demandent les registres du jeu).
- Le client ne reçoit que le catalogue de l'ingénieur jusqu'à la tâche 2 : l'essai
  `apresUnReloadLeJoueurConnecteRecoitLeNouveauCatalogue` compte désormais ce catalogue-là. L'export du wiki aussi.
- Les durées de l'ingénieur se calculent sur ses seules recettes ; celles du médecin sur toutes.

**État intermédiaire à connaître** : avec le pack, les 255 recettes du médecin (décor compris) ont quitté la table et la
paillasse n'existe pas encore (tâches 2 à 4). Ne pas livrer de jar entre-temps.

## Tâche 2 : menu, écran, paquets et JEI par métier (10/12/2026)

- **Protocole « 22 »** (« 20 » : menottes, lot P1 ; « 21 » : lot maire). Aucun nouvel identifiant de paquet : le métier
  s'ajoute au fragment de catalogue et à la file.
- **JUnit** (`dev.oneforallsurvival.bench.*`) : 43 essais verts. Mutation vue rouge côté client (la file reçue rangée
  sous le métier affiché au lieu de celui du paquet) : `laFileDUnMetierNeRemplacePasCelleDeLAutre`.
- **Octets du métier** : `RecipeListPacketTest.leMetierVoyageAvecChaqueFragment` et `QueuePacketTest` décodent le métier
  depuis les octets ; en GameTest, `leMedecinOuvreLaPaillasse` lit chaque catalogue sous son métier dans les fragments
  réellement envoyés à la connexion.
- **GameTests ciblés** (`BenchOrders`, `StockMenu`, `PaillasseDroits`, `BenchMetiers`, `BenchVisual`, `Usure`,
  `BenchCatalog`, `Workshop`, `TelephoneReseau`, `AbonnementVues`, `PoliceReseau`, sous un espace de noms provisoire) :
  151 essais verts sans le pack puis 151 avec. Pas de passe complète (tâche intermédiaire).
- **Paquet du catalogue avec le pack** : 1415 recettes, 2 fragments, 153 242 octets, plus gros fragment 132 604 octets.
- **Mutations vues rouges** : rôle non relu dans `stillValid` → `lOrdreEstRefuseSiLeRoleSePerdMenuOuvert`,
  `unNonIngenieurEstEjecte`, `leMenuSeFermeSansRoleSansBlocOuTropLoin` ; catalogue de l'ingénieur envoyé pour la
  paillasse → `leMedecinOuvreLaPaillasse`, `apresUnReloadLeJoueurConnecteRecoitLeNouveauCatalogue`.

La paillasse porte pour l'instant les modèles de l'établi d'ingénieur (provisoire jusqu'à la tâche 3), n'a ni recette ni
place dans l'onglet créatif, et quelques textes d'écran y disent encore « établi ». Pas de jar avant la tâche 4.

**Sur un vrai client** (`runDemoEtabli -PwithPack -PetabliMetier=doctor`, fenêtre sur le second écran, souris laissée
libre, captures regardées) : paillasse à 255 recettes (Hospitals 236, Medical Remedies 16, First Aid 3), commande,
file alimentée, refus « Il vous manque des ingrédients. », annulation, « Stock de la paillasse », retour ; catégorie
JEI « Paillasse de médecin » à 85 pages de 3 recettes, celle de l'établi en onglet voisin. Le même scénario à l'établi
d'ingénieur (1160 recettes) passe sans erreur.

Un piège rencontré : un `options.txt` copié avec `chatVisibility:2` (chat masqué) fait que le serveur n'envoie pas le
message de refus, et la démo bloque à l'étape « refus ».

## Tâche 3 : la paillasse, bloc, habillage et écran (10/12/2026)

- **Deux habillages, une mise en page** : `BenchStyle.ENGINEER` et `BenchStyle.DOCTOR` (textures, couleurs, forme des
  lignes) ; `BenchTheme` délègue à celui de l'ingénieur, les autres écrans qui le citent n'ont pas bougé. Le champ de
  recherche du médecin a un fond sarcelle à texte clair : le champ de saisie dessine toujours une ombre, qui rendait
  baveux le texte foncé (vu sur capture, puis corrigé).
- **Bloc** : paillasse carrelée, placard rapiécé, trousse, balance, deux flacons, plateau d'instruments, lampe ;
  quatre états portés par l'ampoule (éteinte, jaune, orange sombre, rouge avec étincelles), lumière 10 en marche.
  Générateur `tools/gen_textures_m3.py`.
- **Recette à la table** : verre, papier, verre / quartz x3 / barreaux, seau d'eau, barreaux. Paillasse dans l'onglet
  créatif, infobulle « Fabrique le matériel médical. Médecin seulement. », refus et infobulle de retour propres à la
  paillasse.
- **JUnit** (`dev.oneforallsurvival.bench.*`) verts : `BenchStyleTest` (palette et textures de l'ingénieur à l'octet
  près ; contraste des textes du médecin d'au moins 4,5 pour 1 sur les pixels de leurs fonds), `BenchRefusalTest`,
  `BenchAssetsTest` étendu à la paillasse. Mutation vue rouge (une couleur de l'ingénieur d'un cran, un gris du médecin
  trop pâle) : `laPaletteDeLIngenieurEstCelleDAvant`, `chaqueTexteDuMedecinSeLitSurSonFond`.
- **GameTests ciblés** (8 classes, sous un espace de noms provisoire `m3essai`) : 117 verts sans le pack puis 117 avec,
  dont `PaillasseVisuelGameTests` (5). Mutation vue rouge (recette retirée, paillasse hors de l'onglet, forme de
  l'établi d'ingénieur) : les trois essais correspondants échouent.
- **Sur un vrai client** (second écran, souris laissée libre), captures regardées une par une, dans
  `run-demo/etabli-captures/` de la copie de travail (non commitées) :
  - bloc (1280 x 720) : arrêt, marche, sans courant, panne, de jour et de nuit ; face, gauche, dessus, de loin ;
    objet en main et dans l'inventaire ; son infobulle depuis la case de l'inventaire de l'écran de stock ;
  - écran du médecin à 1280 x 720 et à 320 x 240 pixels d'interface : liste, recherche, recherche vide, manque,
    payable, étiquette, catégorie, file, infobulles, refus, annulation, stock (défilé, prise, retour), JEI ;
  - écran de l'ingénieur : inchangé (liste, manque, file, stock).
- Onglet « Remèdes » rebaptisé « Pharma » : à 320 x 240 le libellé était coupé (vu sur capture).
- Vu et laissé (écran commun aux deux métiers, antérieur au lot) : le curseur de saisie posé sur l'invite fait lire
  « Bechercher » ; à 320 x 240 le titre de vitesse et le message de refus sont coupés par des points de suspension.
- Pas de passe complète (tâche intermédiaire). Le wiki est la tâche 10.

Un piège rencontré : un monde de démonstration gardé d'une tâche précédente empile les établis d'exposition l'un sur
l'autre et laisse d'anciennes files dans les ateliers, ce qui laisse la vitrine « en marche » éteinte. Supprimer
`run-demo/saves/demo_etabli_doctor` avant de filmer le bloc.

## Tâche 4 : nettoyage du pack et recettes du médecin (10/12/2026)

- **Décor** : tag `table_decor` (123 blocs de la liste de la tâche 0), lu par `BenchCatalog` comme `table_only`, rendu à
  la table.
- **Retirés** : sept surcharges `hidden` (téléphone, tablette, ordinateur, puce, deux œufs, testeur de groupe) ;
  `marbledsfirstaid:cloth_to_wool` remplacée par une condition toujours fausse (une surcharge ne l'aurait pas atteinte :
  son résultat est vanilla).
- **Q3 (recommandation appliquée)** : vitre à la place de l'ordinateur, poudre de redstone à la place de la puce, dans
  **30 recettes** (`data/hospitals/recipes`, sous condition « Hospitals chargé ») : 17 de décor (16 blocs) **et 13 de la
  paillasse** (centrifugeuses, perche à perfusion, appareil et potter de radiographie, anesthésie, purificateur, tête de
  lit, remplisseuse, moniteur cardiaque, trois cartes), que la question ne citait pas et qui seraient devenues
  infabricables.
- **Recettes jumelles d'Hospitals** (antérieur au lot, trouvé en vérifiant que le décor se fabrique) : sept paires de
  décor ont la même grille, la table n'en proposait qu'une (quatre sols en vinyle, deux paires d'écrans, deux téléphones
  de bureau). Quatorze conversions une pour une, dans les deux sens (`recipes/decor_*_to_*.json`), les rendent toutes
  fabricables.
- **Alambic** : un résultat de `medical_care` ou de `bench/doctor` ne sort que si le dernier joueur à avoir ouvert le
  support est médecin (ou de l'équipe, connecté). La décision se prend là où le support juge qu'il peut distiller (mixin
  sur `serverTick`), au départ et au dernier tic : refusée, la distillation ne démarre pas, ne brûle rien et ne
  recommence pas (le piège F4). Refus dit une fois au dernier joueur qui l'a ouvert. Un support jamais ouvert (entonnoirs
  seuls) ne produit pas de soin réservé.
- **Pharmacie** : échanges du pharmacien vidés (`VillagerTradesEvent`, priorité la plus basse), ensemble de structures
  `hospitals:pharmacy` à zéro structure. `mods.toml` : Hospitals et Medical Remedies facultatifs, `ordering="AFTER"`.
- **Invite de recherche** : décalée après le curseur quand le champ a la saisie (« Bechercher »).

### Preuves

- Effectifs avec le pack, par recette : Hospitals 102 à la paillasse, 127 au décor, 7 retirées, 1 au four ; Medical
  Remedies 16 à la paillasse, 1 retirée ; First Aid 3 à la paillasse. Catalogue du médecin : **121 recettes** (255 avant
  la tâche). Catalogue de l'ingénieur inchangé : 1160 recettes.
- JUnit complet (`test --rerun`) vert, dont `BrewingRulesTest` (2).
- GameTests complets : **1733 verts sans le pack** puis **1733 verts avec**.
- Rouge vu avant correction : `chaquedecorsefabrique` et `aucunerecettedumedecinnerestesurlatable` (le tag d'essai
  masquait celui du mod, voir les leçons).
- Mutations vues rouges (une passe avec le pack, 8 échecs, tous attendus) : un sol retiré de `table_decor`
  (`aucunerecettedumedecinnerestesurlatable`) ; conversions supprimées (`chaquedecorsefabrique`, sept blocs nommés) ;
  alambic ouvert à tous (cinq essais) ; échanges du pharmacien laissés (`lapharmacieetsonpharmacienontdisparu`).

### Limites

- La structure de pharmacie déjà générée sur une carte reste en place.
- L'ordre `AFTER` n'est prouvé qu'en développement (comme en tâche 0), pas avec le jar de service.
- Pas d'essai sur un vrai client de l'alambic (tâche 8). Le wiki est la tâche 10.

## Tâche 5 : le groupe sanguin n'existe plus (10/12/2026)

### Ce qui est fait

- Tout le monde porte le même groupe (`canonicalBloodType`, « O- » par défaut), écrit à la connexion, au clone, à la
  réapparition, au changement de dimension et juste avant le kit de perfusion et la seringue (`medical/BloodNeutral`).
  Seul `medical/HospitalsBlood` nomme les classes d'Hospitals ; Hospitals est `compileOnly`, jamais requis.
- Le kit de perfusion ne cherche que la poche exacte de la table : une poche de l'inventaire (la plus grosse pile)
  devient la poche commune juste avant son geste.
- Le testeur et la commande `/blood` (y compris derrière `/execute`) répondent « les groupes sanguins n'existent pas ».
- Côté client, un paquet de ressources intégré et obligatoire (`resourcepacks/sang_neutre`, `Pack.Position.TOP`) donne
  des noms et des infobulles sans groupe (français et anglais), des poches redessinées (**les huit textures
  d'Hospitals portaient le groupe écrit sur l'étiquette**, ce que le plan ne voyait pas) et une page « Le sang » à la
  place de « Blood Mechanics » dans le manuel d'hématologie. Images : `tools/gen_textures_sang.py`.

### Preuves

- **Paquet intégré, sur un vrai client** (`runClient -PwithPack -PsoinShots -PsoinShotsSang`) : pile de
  `hospitals:lang/en_us.json` = `[hospitals, oneforallsurvival_sang_neutre]` (le nôtre au-dessus). Les 16 noms et les
  infobulles relevés au journal en français et en anglais ne montrent aucun groupe ; bilan « TOUT PASSE », 24 images
  regardées, en 1280 x 720 et en GUI 320 x 240. Perfusion d'une poche A+ par un joueur mis à « B+ » : consommée, rendue
  usagée, régénération sans lenteur ni faiblesse. Seringues sur soi et sur un autre joueur (mis à « AB+ ») : deux
  seringues identiques. Le verdict F1 est donc levé : le paquet intégré en tête marche.
- **Rouge vu d'abord** (écouteurs retirés, « O+ » remis dans un nom, texture `bloodbagtype3` retirée) : 7 essais
  `sang_neutre` sur 8 en échec (dont le groupe tiré au hasard à la première connexion : B+, puis AB+). Le huitième,
  la réserve du médecin, décrit un comportement existant. L'essai du kit échouait alors sur son montage (joueur jamais
  blessé) et n'a pas été revu rouge après correction ; son assertion « une poche devient commune » ne peut passer que
  par notre écouteur.
- JUnit complet vert, dont `BloodNeutralRulesTest` (5).
- GameTests complets sur la base rebasée : **1750 verts avec le pack** (dont `sang_neutre` 8 et
  `laTransfusionEstUniverselle`, les huit poches), puis la passe **sans le pack** verte elle aussi (1750 essais).

### Limites

- La page du manuel est en français pour toutes les langues (c'est une image). Le titre du manuel et ses autres pages
  restent en anglais, comme tout Hospitals ; le manuel de chimie dit « (Any Type) » sans montrer de groupe.
- La purificatrice d'Hospitals tire encore une poche d'un groupe au hasard : même nom et même image, mais les piles
  d'identifiants différents ne s'empilent pas, jusqu'à ce que le kit les prenne.
- Un autre paquet de ressources que le joueur placerait au-dessus pourrait remontrer les noms d'Hospitals.
- Le wiki est la tâche 10.

## Tâche 6 : le dossier médical se remplit tout seul (10/12/2026)

### Ce qui est fait

- `medical/record` : `MedicalRecords` (`SavedData` du monde principal, une seule porte d'écriture `append`, `addNote`),
  `RecordLine`, `RecordKind`, `RecordRules` (plafond, note nettoyée, qui lit, premier secours ou soin), `RecordText`
  (clés et arguments, aucune phrase en dur).
- Alimentation : fin d'un soin par `TreatmentService` (soin ou premier secours, objet, partie), `DownedService.knockDown`
  (« mis à terre », sans auteur), `DownedService.revive` (garde-fou, médecin, défibrillateur, équipe ; seuls les deux
  soignants signent).
- Question M3-Q1, recommandation A appliquée : les premiers secours d'un citoyen sont écrits, à son nom.
- Équipe : `/medical record <joueur>` (niveau 2), joueur présent ou absent (dernier nom connu), vingt lignes au plus.
- Réglages `recordMaxLines` 200, `recordNoteMax` 200, `recordCopyLines` 30 (`oneforallsurvival-medical.toml`).

### Preuves

- JUnit `dev.oneforallsurvival.medical.*` vert, dont `RecordRulesTest` (8) et `MedicalRecordsTest` (8). Mutations vues
  rouges (plafond ignoré, auteur écrit dans la ligne « à terre », premier secours écrit comme un soin) : 8 échecs.
- GameTests ciblés sans le pack (espace de noms provisoire `m3essai`). Rouge : les 8 essais `dossier_registre` échouent,
  chacun sur sa mutation (soin non écrit, agresseur dans la ligne « à terre », relevage non écrit, plafond ignoré, nom
  non relu, note non nettoyée, absent introuvable par la commande). Vert : 47 sur 47 (`dossier_registre` et les classes
  de ce que la tâche touche : à terre, convalescence, défibrillateur, soins, relevage).
- Relance du serveur d'essai (`runServer`, sonde jetable retirée avant le commit) : un dossier écrit au premier
  démarrage est relu au second.
- Pas de passe complète (elle est pour la fin du lot).

### Limites

- Les gestes qui ne passent pas par le soin ciblé du mod ne sont pas écrits : pansement de First Aid posé sur soi par
  l'écran de First Aid, morphine bue sur soi, gestes d'Hospitals (kit de perfusion, seringue).
- Un soignant sous cagoule n'est pas nommé (« inconnu masqué »), comme au casier de la police.
- Le dossier d'un patient masqué est tenu comme les autres : l'écran de la tâche 7 ne devra pas montrer son nom.

## Tâche 7 : le dossier médical, l'ouvrir, y écrire, en remettre une copie (10/12/2026)

### Ce qui est fait

- Un médecin qui tient une planchette ou une chemise (tag `oneforallsurvival:record_tools`) ouvre le dossier du patient
  d'un clic droit sur lui, le sien d'un clic droit en l'air ou accroupi. Écran au style du médecin : lignes récentes
  d'abord, cinquante par page, note à écrire, copie à remettre.
- Le serveur refait tous les contrôles à chaque geste (rôle, à terre, outil en main, patient en ligne, 3 blocs et ligne
  de vue, dossier ouvert par ce médecin) et borne la cadence (note : 1 par seconde ; copie : 1 par demi-minute et par
  patient). Le patient ne reçoit rien.
- Objet `medical_copy` : copie figée (`recordCopyLines` lignes), lisible par n'importe qui d'un clic droit. Inventaire
  plein : posée aux pieds du patient, réservée à lui. Dossier vide : pas de copie.
- Patient masqué : son nom ne voyage ni à l'écran ni sur la copie. L'auteur des lignes n'est envoyé qu'en nom.
- Réseau : protocole 24, messages 53 à 57.

### Preuves

- JUnit `dev.oneforallsurvival.medical.*` vert, dont `RecordPacketsTest` et `RecordLayoutTest` (écran de 320 x 240).
- GameTests ciblés sans le pack. Rouge : les 13 essais `dossier_usage` échouent contre des coquilles. Vert : 52 sur 53
  (`dossier_usage`, `dossier_usage_copie`, `dossier_registre`, protocole), le seul échec étant une assertion fausse de
  l'essai de la copie, corrigée puis vue verte. Mutations (un citoyen reçoit la page, note non bornée, patient servi) :
  5 échecs attendus, mutations retirées.
- Captures client `-PsoinShotsDossier` en 1280 x 720 et 320 x 240, en anglais puis en français (dossier vide, plein, page 2, note longue, copie lue,
  refus à un citoyen). Les premières ont montré l'indication de saisie sous le curseur et une infobulle sur une flèche grisée : corrigées, revues.

### Limites

- Aucune planchette d'Hospitals réelle essayée : un objet de test porte le même tag.
- Pas de banc à deux clients (tâche 8) ; les lignes de protocole des essais E2E sont à jour mais non rejouées.
- Pas de wiki (tâche 10), pas de passe complète (fin du lot).

## Tâche 8 : essais réels (10/12/2026)

### Ce qui est fait

- Essai à un client (`-PsoinShots -PsoinShotsPaillasse`, `PaillasseVisuels`) : tout par les gestes du jeu.
- Banc à deux clients `duo-paillasse` (`deux-clients.ps1 -Mode duo-paillasse -AvecPack`) : b médecin fabrique et vend, a
  citoyen achète, pose, est refusé, tombe, est relevé et lit sa copie.
- Étape de bout en bout `E2E_PAILLASSE_SEULE` (`E2ePaillasse`, `E2ePaillasseServeur`), placée après la police au
  passage complet ; relue à la relance, atelier d'ingénieur remis au format d'avant les métiers (champ `kind` retiré
  du fichier, pas produit par un ancien jar).
- Corrigés au passage : le refus de la paillasse disait « Seul un médecin sait faire ce soin. » (il lit désormais « Seul
  un Médecin peut utiliser la paillasse. ») ; les bancs `duo`, `duo-soins`, `duo-aterre` attendaient le protocole 23.

### Preuves

- Un client : « bilan : TOUT PASSE, 16 image(s) ». 121 recettes ; vitesse 1,00 à la main, 4,00 sous courant ;
  annulation au bouton, matières rendues ; établi d'ingénieur refusé au médecin ; poche « Poche de sang » sans groupe ;
  dossier ouvert avec la vraie planchette et la vraie chemise d'Hospitals, note, copie remise et lue ; sol d'Hospitals
  assemblé à la table de craft ; alambic : le citoyen n'obtient rien en 25 s et lit le refus, le médecin obtient le
  `marbledsfirstaid:tonic`.
- E2E étape seule (`e2e-m3t8-seule`) : premier passage 18 PASS, 0 FAIL ; relance 4 PASS, 0 FAIL ; « TOUT PASSE ».
  File avancée Dev déconnecté (stock 0 puis 2 trousses sur 20) ; après la relance : 20 trousses, 4 fenêtres chez
  l'ingénieur, 1 note.
- Banc `duo-paillasse` : « TOUT PASSE », 41 pas par client ; b lit le premier secours d'a à son dossier, a reçoit
  zéro paquet de dossier (relevé sur le fil), lit sa copie sans le nom de l'agresseur. Rejeux de non-régression
  `duo` (228 et 133 pas), `duo-soins` (28 et 19), `duo-aterre` (15 et 16) : « TOUT PASSE ».
- JUnit : 2505 essais, aucun échec. GameTests sans le pack et avec le pack : « All 1805 required tests passed » (dont
  les sept de `medecin_stethoscope`).
- E2E passage complet (`e2e-m3t8-complet`, 10/12 à 21 h 07) : premier passage « 671 PASS, 0 FAIL, TOUT PASSE ». Sa
  relance a d'abord échoué sur la somme de départ : depuis l'impôt du maire (M2), `/eco stats` affiche les derniers jours
  d'impôt, et le démarrage à horloge avancée en ajoute (à 0 cuivre). Harnais corrigé
  (`E2eElectricite.historiqueImpot` : seuls des jours nouveaux qui n'ont rien perçu sont acceptés), puis relance
  rejouée seule sur le même monde (22 h 41) : « 191 PASS, 0 FAIL, TOUT PASSE », dont la paillasse (20 trousses au stock,
  4 fenêtres chez l'ingénieur, 4 lignes de dossier dont 1 note, 141 recettes de décor), `guet.log` sans alerte.

### Limites

- La relance du passage complet qui passe est la seconde sur ce monde (la première s'est arrêtée à la somme de départ).
- Aucun cas avec le jar de service (développement seulement).

## Tâches 9 et 10 : revue critique, passes complètes, wiki (nuit du 10 au 11/12/2026)

### Revue critique

Détail et défauts corrigés : [revue-m3.md](revue-m3.md). Cinq défauts corrigés (commit `c4cbbb4`) : en interface
320x240, la vitesse, le refus de la file et l'invite de recherche n'étaient plus lisibles ; rien ne disait que le
porte-bloc et la chemise ouvrent un dossier ; « Dossier de » devant une voyelle.

### Passes complètes (base `a714612` et les corrections de la revue)

- JUnit : 2520 essais, aucun échec (avant la fusion du début du lot M4) ; `compileJava compileTestJava
  compileDevcontentJava test` au vert après la fusion.
- GameTests sans le pack : « All 1845 required tests passed ».
- GameTests avec le pack : « All 1845 required tests passed ».

### Essais réels rejoués

- Démonstration de la paillasse (`runDemoEtabli -PetabliMetier=doctor -PetabliPetit -PwithPack`) : images 320x240
  regardées, « Main : x1 », « Courant : x4 », « Rechercher... » et « Il vous manque des ingrédients. » entiers.
- Atelier du wiki : scènes `paillasse`, `sang`, `dossier`, sans échec au second passage (le premier avait échoué sur la
  case tenue par le client, corrigée dans la scène).
- Bancs à deux clients au protocole 25 : les quatre au vert. `duo-paillasse` avec le pack, deux fois 41 pas (production à la paillasse, vente au citoyen, soin,
  refus de la paillasse, du dossier et de la poche, mise à terre, relevage, dossier et copie lue) ; `duo-aterre` 15 et
  16 pas ; `duo-soins` 28 et 19 pas ; `duo` (téléphone) 228 et 133 pas. Deux échecs en route, ni l'un ni l'autre dans le
  mod : `duo-paillasse` arrêté deux fois par la garde de mémoire (environ 1,8 Go libres), rejoué avec les clients à
  `-Xmx2560M` ; `duo-aterre`, un pas rouge parce que la console distante a mélangé les réponses des deux clients qui
  interrogeaient le serveur au même instant, vert au rejeu.

### Wiki

Deux articles au chapitre Médecin (paillasse, dossier médical), la recette de la paillasse, l'étape « Le sang : aucun
groupe » et deux textes périmés corrigés. Images de l'atelier et du banc à deux (le refus). `check_wiki` : 0 erreur,
0 avertissement. Les recettes des quatre objets de police déjà publiées sont reprises telles quelles : leur passage à
l'établi de police sur le wiki appartient au lot Policier P2. L'objet « Trésor de la ville » reprend son nom actuel en
jeu, « Bureau du maire ».

### Non prouvé et limites

- Pack complet sur le mini PC, Mac, jar de service : rien n'a été exporté ni posé.
- La structure de pharmacie d'une carte déjà générée n'est pas retirée.
- Le lot Policier P2, en cours en parallèle, touche les mêmes établis : fusion vérifiée par la compilation et JUnit au
  moment des poussées, pas par une nouvelle passe de GameTests.
- La relecture du wiki par un autre agent n'a pas été faite (aucun sous-agent permis pour cette tâche) : relu par
  l'auteur seul, sur les captures.
