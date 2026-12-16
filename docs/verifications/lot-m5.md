# Lot M5 (médecin) : vérification

[Plan](../superpowers/plans/archive/2026-12-10-lot-medecin-5.md).

## Inventaire des 161 blocs (tâche 0, 12/12/2026)

Relevé en lecture seule du jar `hospitals-h2fZRbSr.jar` (version du pack, sha `46c9b9eb…`, identique au jar de
développement : [vérification M1](lot-m1.md)) par `javap -p -c` ; rien d'Hospitals n'a été modifié. Base du dépôt :
`239a659`. Hospitals n'est exécuté que par la sonde de la section suivante.

### Faits relus dans le jar (E1 à E7 du plan)

| # | Résultat | Relevé |
|---|---|---|
| E1 | **établi** | `HospitalsModBlocks.<clinit>` enregistre **161** blocs (liste ci-dessous). Le jar compte 185 classes dans `block/` (blocs, classes internes et auxiliaires), **aucun dossier `block/entity`**, aucune classe de bloc-entité ; seule entité : `entity/DoctorEntity` |
| E2 | **établi** | Huit blocs ont un `use` : `CentrifugeBlock`, `PurifierBlock`, `IDCardScannerBlock` (aussi des signaux de redstone), `RoomFlagsBlock` et `RoomFlags2Block` à `RoomFlags5Block`. Les menus de la centrifugeuse et du purificateur (`CentrifugeGUIMenu`, `PurifierGuiMenu`) sont sans bloc ; `CentrifugeLogicProcedure.execute(Entity)` lit `containerMenu` comme `HospitalsModMenus.MenuAccessor` et convertit sur l'instant (sorties vides exigées) |
| E3 | **établi** | `RefridgeratedCentrifugeBlock` : `FACING`, forme, lumière, aucun `use` |
| E4 | **établi** | `XRayMachineBlock`, `XRAYBuckyStandBlock`, `XRAYLightBoxBlankBlock`, `OperatingTableBlock`, `AnaestheticMachineBlock` : `FACING`, formes, lumière (le négatoscope vide a un niveau de lumière), rien d'autre |
| E5 | **établi, précisé** | `ScalpelItem extends SwordItem` (une arme, avec `appendHoverText`) ; `ForcepsItem`, `RetractorItem`, `SurgicalscissorsItem`, `SurgicalmarkerItem`, `TourniquetItem`, `PercussionhammerItem` sont des `Item` sans code. `hospitals:surgicalmarker` n'est ni dans `tags/items/medical_care.json` ni dans `medical_items/hospitals.json` (les six autres y sont, `tourniquet` avec son flux propre) |
| E6 | **établi** | `Player.setForcedPose(Pose)` / `getForcedPose()` existent (Forge 47.4.28 mappé) ; `LivingEntity.getBedOrientation()` rend `Direction.UP` quand il n'y a pas de position de sommeil (`orElse(null)` puis repli) : le rendu d'une pose couchée sans lit ne plante pas ; son aspect reste à voir (F3) |
| E7 | **établi** | `MobEffectEvent.Remove` porte `@Cancelable` (bytecode) |

### Les 161 blocs

Verdicts : **8** fonctionnels à faire dans ce lot, **2** fonctionnels faits en M4 (lavabo et gel : tag `hand_washing`),
**8** fonctionnels en M6, **6** déjà fonctionnels dans Hospitals et non touchés, **137** décoratifs (60 sols, murs,
plafonds et cloisons, 33 mobilier et rangement, 12 salle d'opération, 9 appareils et écrans, 10 signalétique, 6 négatoscopes
imprimés et `x_ray_light`, 7 blocs pleins et sang). Le total fait bien 8 + 2 + 8 + 6 + 137 = 161.

| # | Identifiant | Classe | Verdict | Justification |
|---|---|---|---|---|
| 1 | `hospitals:th_block` | `THBlockBlock` | décoration | bloc plein de décor (aucune logique) |
| 2 | `hospitals:ph_block` | `PHBlockBlock` | décoration | bloc plein de décor (aucune logique) |
| 3 | `hospitals:ra_block` | `RABlockBlock` | décoration | bloc plein de décor (aucune logique) |
| 4 | `hospitals:wa_block` | `WABlockBlock` | décoration | bloc plein de décor (aucune logique) |
| 5 | `hospitals:fa_block` | `FABlockBlock` | décoration | bloc plein de décor (aucune logique) |
| 6 | `hospitals:medical_cross` | `MedicalCrossBlock` | décoration | signalétique et sécurité |
| 7 | `hospitals:anaesthetic_machine` | `AnaestheticMachineBlock` | fonctionnel à faire, ce lot | 41 opérations : la machine d'anesthésie, alimentée, à 3 blocs de la table |
| 8 | `hospitals:surgical_refridgerated_cabinet` | `SurgicalRefridgeratedCabinetBlock` | décoration | salle d'opération (ambiance) |
| 9 | `hospitals:surgical_worktop_table` | `SurgicalWorktopTableBlock` | décoration | salle d'opération (ambiance) |
| 10 | `hospitals:surgical_instrument_trolley` | `SurgicalInstrumentTrolleyBlock` | décoration | salle d'opération (ambiance) |
| 11 | `hospitals:operating_table` | `OperatingTableBlock` | fonctionnel à faire, ce lot | 41 opérations : la table où l'on s'allonge |
| 12 | `hospitals:scrub_sink` | `ScrubSinkBlock` | fonctionnel, fait en M4 | 43 mains propres : déjà branché (tag `oneforallsurvival:hand_washing`, `HandWashing`) |
| 13 | `hospitals:wall_storage_tubs_red` | `WallStorageTubsRedBlock` | décoration | mobilier et rangement |
| 14 | `hospitals:wall_storage_tubs_yellow` | `WallStorageTubsYellowBlock` | décoration | mobilier et rangement |
| 15 | `hospitals:surgical_lamp` | `SurgicalLampBlock` | décoration | salle d'opération (ambiance) |
| 16 | `hospitals:surgical_trolley` | `SurgicalTrolleyBlock` | décoration | salle d'opération (ambiance) |
| 17 | `hospitals:sterile_worktop` | `SterileWorktopBlock` | décoration | salle d'opération (ambiance) |
| 18 | `hospitals:sterile_work_counter_with_shelf` | `SterileWorkCounterWithShelfBlock` | décoration | salle d'opération (ambiance) |
| 19 | `hospitals:surgical_workstation` | `SurgicalWorkstationBlock` | décoration | salle d'opération (ambiance) |
| 20 | `hospitals:operating_room_control_panel` | `OperatingRoomControlPanelBlock` | décoration | salle d'opération (ambiance) |
| 21 | `hospitals:surgical_instruments` | `SurgicalInstrumentsBlock` | décoration | salle d'opération (ambiance) |
| 22 | `hospitals:medical_gas_ceiling_mounted` | `MedicalGasCeilingMountedBlock` | décoration | salle d'opération (ambiance) |
| 23 | `hospitals:illuminated_pharmacy_sign` | `IlluminatedPharmacySignBlock` | décoration | signalétique et sécurité |
| 24 | `hospitals:store_shelf_empty` | `StoreShelfEmptyBlock` | décoration | mobilier et rangement |
| 25 | `hospitals:store_shelf_stocked` | `StoreShelfStockedBlock` | décoration | mobilier et rangement |
| 26 | `hospitals:compounding_isolator` | `CompoundingIsolatorBlock` | fonctionnel, lot M6 | 48 chaîne de pharmacie |
| 27 | `hospitals:analytical_balance` | `AnalyticalBalanceBlock` | fonctionnel, lot M6 | 48 chaîne de pharmacie |
| 28 | `hospitals:refridgerated_centrifuge` | `RefridgeratedCentrifugeBlock` | fonctionnel à faire, ce lot | 46 : aucune fonction dans Hospitals (E3), même fonction que la centrifugeuse en plus rapide (C3) |
| 29 | `hospitals:worktop_with_shelf` | `WorktopWithShelfBlock` | décoration | mobilier et rangement |
| 30 | `hospitals:worktop` | `WorktopBlock` | décoration | mobilier et rangement |
| 31 | `hospitals:laboratory_fridge` | `LaboratoryFridgeBlock` | décoration | mobilier et rangement |
| 32 | `hospitals:capsule_filling_machine` | `CapsuleFillingMachineBlock` | fonctionnel, lot M6 | 48 chaîne de pharmacie |
| 33 | `hospitals:bottle_filling_machine` | `BottleFillingMachineBlock` | fonctionnel, lot M6 | 48 chaîne de pharmacie |
| 34 | `hospitals:medication_drawers` | `MedicationDrawersBlock` | décoration | mobilier et rangement |
| 35 | `hospitals:prescription_shelf` | `PrescriptionShelfBlock` | décoration | mobilier et rangement |
| 36 | `hospitals:epos_cashier_system` | `EPOSCashierSystemBlock` | décoration | mobilier et rangement |
| 37 | `hospitals:prescription_basket_empty` | `PrescriptionBasketEmptyBlock` | décoration | mobilier et rangement |
| 38 | `hospitals:prescription_basket` | `PrescriptionBasketBlock` | décoration | mobilier et rangement |
| 39 | `hospitals:pharmacy_counter_stocked` | `PharmacyCounterStockedBlock` | décoration | mobilier et rangement |
| 40 | `hospitals:pharmacy_counterwith_logo` | `PharmacyCounterwithLogoBlock` | décoration | mobilier et rangement |
| 41 | `hospitals:pharmacy_counter` | `PharmacyCounterBlock` | décoration | mobilier et rangement |
| 42 | `hospitals:decorative_divide` | `DecorativeDivideBlock` | décoration | sol, mur, plafond, cloison |
| 43 | `hospitals:ultrasound` | `UltrasoundBlock` | décoration | appareil ou écran de décor |
| 44 | `hospitals:x_ray_light` | `XRayLightBlock` | décoration | négatoscope imprimé (image fixe, C8) ou lumière |
| 45 | `hospitals:xray_light_box_blank` | `XRAYLightBoxBlankBlock` | fonctionnel à faire, ce lot | 42 radiographie : seul le négatoscope vide reçoit un cliché (C8) |
| 46 | `hospitals:xray_light_box_chest` | `XRAYLightBoxChestBlock` | décoration | négatoscope imprimé (image fixe, C8) ou lumière |
| 47 | `hospitals:xray_light_box_feet` | `XRAYLightBoxFeetBlock` | décoration | négatoscope imprimé (image fixe, C8) ou lumière |
| 48 | `hospitals:xray_light_box_hands` | `XRAYLightBoxHandsBlock` | décoration | négatoscope imprimé (image fixe, C8) ou lumière |
| 49 | `hospitals:xray_light_box_arms` | `XRAYLightBoxArmsBlock` | décoration | négatoscope imprimé (image fixe, C8) ou lumière |
| 50 | `hospitals:xray_light_box_neck` | `XRAYLightBoxNeckBlock` | décoration | négatoscope imprimé (image fixe, C8) ou lumière |
| 51 | `hospitals:x_ray_machine` | `XRayMachineBlock` | fonctionnel à faire, ce lot | 42 radiographie : la machine |
| 52 | `hospitals:xray_bucky_stand` | `XRAYBuckyStandBlock` | fonctionnel à faire, ce lot | 42 radiographie : le support devant lequel se tient le patient |
| 53 | `hospitals:computer_ct_scan_viewer` | `ComputerCTScanViewerBlock` | décoration | appareil ou écran de décor |
| 54 | `hospitals:computer_x_ray_viewer` | `ComputerXRayViewerBlock` | décoration | appareil ou écran de décor |
| 55 | `hospitals:computer_screen_2_ct_scan_viewer` | `ComputerScreen2CTScanViewerBlock` | décoration | appareil ou écran de décor |
| 56 | `hospitals:computer_screen_2_xray_viewer` | `ComputerScreen2XRAYViewerBlock` | décoration | appareil ou écran de décor |
| 57 | `hospitals:bedside_head_unit` | `BedsideHeadUnitBlock` | fonctionnel, lot M6 | 44 repos, bonus |
| 58 | `hospitals:ward_storage_drawers` | `WardStorageDrawersBlock` | décoration | mobilier et rangement |
| 59 | `hospitals:fetal_monitoring_workstation` | `FetalMonitoringWorkstationBlock` | décoration | appareil ou écran de décor |
| 60 | `hospitals:hospital_bed` | `HospitalBedBlock` | fonctionnel, lot M6 | 44 repos, bonus |
| 61 | `hospitals:iv_stand` | `IVStandBlock` | fonctionnel, lot M6 | 44 perfusion |
| 62 | `hospitals:medical_workstation_cart` | `MedicalWorkstationCartBlock` | décoration | appareil ou écran de décor |
| 63 | `hospitals:life_support_syringe_pumps` | `LifeSupportSyringePumpsBlock` | décoration | appareil ou écran de décor |
| 64 | `hospitals:heart_rate_monitor` | `HeartRateMonitorBlock` | fonctionnel, lot M6 | 44 moniteur |
| 65 | `hospitals:ward_resus_trolley` | `WardResusTrolleyBlock` | décoration | appareil ou écran de décor |
| 66 | `hospitals:medical_gas_alarm_panel` | `MedicalGasAlarmPanelBlock` | décoration | salle d'opération (ambiance) |
| 67 | `hospitals:hand_sanitiser_dispenser` | `HandSanitiserDispenserBlock` | fonctionnel, fait en M4 | 43 mains propres : déjà branché (tag `oneforallsurvival:hand_washing`, `HandWashing`) |
| 68 | `hospitals:rack_shelving_empty` | `RackShelvingEmptyBlock` | décoration | mobilier et rangement |
| 69 | `hospitals:rack_shelves_linen` | `RackShelvesLinenBlock` | décoration | mobilier et rangement |
| 70 | `hospitals:fire_exit_sign_ceiling_mounted` | `FireExitSignCeilingMountedBlock` | décoration | signalétique et sécurité |
| 71 | `hospitals:fire_exit_sign_wall_mounted` | `FireExitSignWallMountedBlock` | décoration | signalétique et sécurité |
| 72 | `hospitals:fire_extinguisher` | `FireExtinguisherBlock` | décoration | signalétique et sécurité |
| 73 | `hospitals:patient_informaiton_point` | `PatientInformaitonPointBlock` | décoration | signalétique et sécurité |
| 74 | `hospitals:roll_cage_storage` | `RollCageStorageBlock` | décoration | mobilier et rangement |
| 75 | `hospitals:suspended_ceiling` | `SuspendedCeilingBlock` | décoration | sol, mur, plafond, cloison |
| 76 | `hospitals:vinyl_floor_blue_type_1` | `VinylFloorBlueType1Block` | décoration | sol, mur, plafond, cloison |
| 77 | `hospitals:vinyl_floor_grey_type_1` | `VinylFloorGreyType1Block` | décoration | sol, mur, plafond, cloison |
| 78 | `hospitals:vinyl_floor_white_type_1` | `VinylFloorWhiteType1Block` | décoration | sol, mur, plafond, cloison |
| 79 | `hospitals:vinyl_floor_light_blue_type_1` | `VinylFloorLightBlueType1Block` | décoration | sol, mur, plafond, cloison |
| 80 | `hospitals:vinyl_floor_green_type_1` | `VinylFloorGreenType1Block` | décoration | sol, mur, plafond, cloison |
| 81 | `hospitals:vinyl_floor_aqua_type_1` | `VinylFloorAquaType1Block` | décoration | sol, mur, plafond, cloison |
| 82 | `hospitals:vinyl_floor_red_type_1` | `VinylFloorRedType1Block` | décoration | sol, mur, plafond, cloison |
| 83 | `hospitals:vinyl_wall_blue_type_1` | `VinylWallBlueType1Block` | décoration | sol, mur, plafond, cloison |
| 84 | `hospitals:vinyl_wall_grey_type_1` | `VinylWallGreyType1Block` | décoration | sol, mur, plafond, cloison |
| 85 | `hospitals:vinyl_wall_white_type_1` | `VinylWallWhiteType1Block` | décoration | sol, mur, plafond, cloison |
| 86 | `hospitals:vinyl_wall_light_blue_type_1` | `VinylWallLightBlueType1Block` | décoration | sol, mur, plafond, cloison |
| 87 | `hospitals:vinyl_wall_green_type_1` | `VinylWallGreenType1Block` | décoration | sol, mur, plafond, cloison |
| 88 | `hospitals:vinyl_wall_aqua_type_1` | `VinylWallAquaType1Block` | décoration | sol, mur, plafond, cloison |
| 89 | `hospitals:vinyl_wall_red_type_1` | `VinylWallRedType1Block` | décoration | sol, mur, plafond, cloison |
| 90 | `hospitals:vinyl_floor_blue_type_2` | `VinylFloorBlueType2Block` | décoration | sol, mur, plafond, cloison |
| 91 | `hospitals:vinyl_floor_beige_type_2` | `VinylFloorBeigeType2Block` | décoration | sol, mur, plafond, cloison |
| 92 | `hospitals:vinyl_floor_grey_type_2` | `VinylFloorGreyType2Block` | décoration | sol, mur, plafond, cloison |
| 93 | `hospitals:vinyl_floor_aqua_type_2` | `VinylFloorAquaType2Block` | décoration | sol, mur, plafond, cloison |
| 94 | `hospitals:vinyl_floor_salmon_type_2` | `VinylFloorSalmonType2Block` | décoration | sol, mur, plafond, cloison |
| 95 | `hospitals:vinyl_wall_blue_type_2` | `VinylWallBlueType2Block` | décoration | sol, mur, plafond, cloison |
| 96 | `hospitals:vinyl_wall_beige_type_2` | `VinylWallBeigeType2Block` | décoration | sol, mur, plafond, cloison |
| 97 | `hospitals:vinyl_wall_grey_type_2` | `VinylWallGreyType2Block` | décoration | sol, mur, plafond, cloison |
| 98 | `hospitals:vinyl_wall_aqua_type_2` | `VinylWallAquaType2Block` | décoration | sol, mur, plafond, cloison |
| 99 | `hospitals:vinyl_wall_salmon_type_2` | `VinylWallSalmonType2Block` | décoration | sol, mur, plafond, cloison |
| 100 | `hospitals:brick_beige` | `BrickBeigeBlock` | décoration | sol, mur, plafond, cloison |
| 101 | `hospitals:brick_grey` | `BrickGreyBlock` | décoration | sol, mur, plafond, cloison |
| 102 | `hospitals:brick_dark` | `BrickDarkBlock` | décoration | sol, mur, plafond, cloison |
| 103 | `hospitals:brick_red` | `BrickRedBlock` | décoration | sol, mur, plafond, cloison |
| 104 | `hospitals:smooth_concrete` | `SmoothConcreteBlock` | décoration | sol, mur, plafond, cloison |
| 105 | `hospitals:plastered_wall_beige` | `PlasteredWallBeigeBlock` | décoration | sol, mur, plafond, cloison |
| 106 | `hospitals:plastered_wall_blue` | `PlasteredWallBlueBlock` | décoration | sol, mur, plafond, cloison |
| 107 | `hospitals:plastered_wall_green` | `PlasteredWallGreenBlock` | décoration | sol, mur, plafond, cloison |
| 108 | `hospitals:plastered_wall_grey` | `PlasteredWallGreyBlock` | décoration | sol, mur, plafond, cloison |
| 109 | `hospitals:plastered_wall_lime` | `PlasteredWallLimeBlock` | décoration | sol, mur, plafond, cloison |
| 110 | `hospitals:plastered_wall_sky_blue` | `PlasteredWallSkyBlueBlock` | décoration | sol, mur, plafond, cloison |
| 111 | `hospitals:plastered_wall_white` | `PlasteredWallWhiteBlock` | décoration | sol, mur, plafond, cloison |
| 112 | `hospitals:ventilation` | `VentilationBlock` | décoration | sol, mur, plafond, cloison |
| 113 | `hospitals:cardboard_box` | `CardboardBoxBlock` | décoration | mobilier et rangement |
| 114 | `hospitals:vinyl_floor_grey` | `VinylFloorGreyBlock` | décoration | sol, mur, plafond, cloison |
| 115 | `hospitals:cladding_stone_effect` | `CladdingStoneEffectBlock` | décoration | sol, mur, plafond, cloison |
| 116 | `hospitals:blue_desk_tray` | `BlueDeskTrayBlock` | décoration | mobilier et rangement |
| 117 | `hospitals:red_desk_tray` | `RedDeskTrayBlock` | décoration | mobilier et rangement |
| 118 | `hospitals:drinks_fridge` | `DrinksFridgeBlock` | décoration | mobilier et rangement |
| 119 | `hospitals:cleaning_trolley` | `CleaningTrolleyBlock` | décoration | mobilier et rangement |
| 120 | `hospitals:wet_floor_sign` | `WetFloorSignBlock` | décoration | signalétique et sécurité |
| 121 | `hospitals:office_wall_phone` | `OfficeWallPhoneBlock` | décoration | mobilier et rangement |
| 122 | `hospitals:office_desk_phone` | `OfficeDeskPhoneBlock` | décoration | mobilier et rangement |
| 123 | `hospitals:office_printer` | `OfficePrinterBlock` | décoration | mobilier et rangement |
| 124 | `hospitals:office_desk` | `OfficeDeskBlock` | décoration | mobilier et rangement |
| 125 | `hospitals:office_desk_with_back` | `OfficeDeskWithBackBlock` | décoration | mobilier et rangement |
| 126 | `hospitals:waste_bin_domestic_waste` | `WasteBinDomesticWasteBlock` | décoration | mobilier et rangement |
| 127 | `hospitals:waste_bin_clinical_waste` | `WasteBinClinicalWasteBlock` | décoration | mobilier et rangement |
| 128 | `hospitals:light_block` | `LightBlockBlock` | décoration | sol, mur, plafond, cloison |
| 129 | `hospitals:block_of_stainless_steel` | `BlockOfStainlessSteelBlock` | décoration | sol, mur, plafond, cloison |
| 130 | `hospitals:warning` | `WarningBlock` | décoration | signalétique et sécurité |
| 131 | `hospitals:mixed_blood` | `MixedBloodBlock` | décoration | décor de sang |
| 132 | `hospitals:mini_tiles` | `MiniTilesBlock` | décoration | sol, mur, plafond, cloison |
| 133 | `hospitals:largedarktiles` | `LargedarktilesBlock` | décoration | sol, mur, plafond, cloison |
| 134 | `hospitals:largelightbluetiles` | `LargelightbluetilesBlock` | décoration | sol, mur, plafond, cloison |
| 135 | `hospitals:labtiles_1` | `Labtiles1Block` | décoration | sol, mur, plafond, cloison |
| 136 | `hospitals:labtiles_2` | `Labtiles2Block` | décoration | sol, mur, plafond, cloison |
| 137 | `hospitals:labtiles_3` | `Labtiles3Block` | décoration | sol, mur, plafond, cloison |
| 138 | `hospitals:labtiles_4` | `Labtiles4Block` | décoration | sol, mur, plafond, cloison |
| 139 | `hospitals:darklabtiles_1` | `Darklabtiles1Block` | décoration | sol, mur, plafond, cloison |
| 140 | `hospitals:darklabtiles_2` | `Darklabtiles2Block` | décoration | sol, mur, plafond, cloison |
| 141 | `hospitals:purifier` | `PurifierBlock` | fonctionnel à faire, ce lot | 46 : traitement alimenté (C4) ; son `use` d'Hospitals est écarté |
| 142 | `hospitals:centrifuge` | `CentrifugeBlock` | fonctionnel à faire, ce lot | 46 : traitement alimenté et qui prend du temps ; son `use` d'Hospitals est écarté |
| 143 | `hospitals:babybluextiles` | `BabybluextilesBlock` | décoration | sol, mur, plafond, cloison |
| 144 | `hospitals:classic_floortiles` | `ClassicFloortilesBlock` | décoration | sol, mur, plafond, cloison |
| 145 | `hospitals:high_gloss_flooring` | `HighGlossFlooringBlock` | décoration | sol, mur, plafond, cloison |
| 146 | `hospitals:boringflooring` | `BoringflooringBlock` | décoration | sol, mur, plafond, cloison |
| 147 | `hospitals:shattered_wall_tiles` | `ShatteredWallTilesBlock` | décoration | sol, mur, plafond, cloison |
| 148 | `hospitals:strippedoakwallpanels` | `StrippedoakwallpanelsBlock` | décoration | sol, mur, plafond, cloison |
| 149 | `hospitals:strippedsprucewallpanels` | `StrippedsprucewallpanelsBlock` | décoration | sol, mur, plafond, cloison |
| 150 | `hospitals:institutionalwalltile` | `InstitutionalwalltileBlock` | décoration | sol, mur, plafond, cloison |
| 151 | `hospitals:room_flags` | `RoomFlagsBlock` | déjà fonctionnel dans Hospitals, non touché | panneau de salle |
| 152 | `hospitals:room_flags_2` | `RoomFlags2Block` | déjà fonctionnel dans Hospitals, non touché | panneau de salle |
| 153 | `hospitals:room_flags_3` | `RoomFlags3Block` | déjà fonctionnel dans Hospitals, non touché | panneau de salle |
| 154 | `hospitals:room_flags_4` | `RoomFlags4Block` | déjà fonctionnel dans Hospitals, non touché | panneau de salle |
| 155 | `hospitals:room_flags_5` | `RoomFlags5Block` | déjà fonctionnel dans Hospitals, non touché | panneau de salle |
| 156 | `hospitals:do_not_enter_sign` | `DonotentersignBlock` | décoration | signalétique et sécurité |
| 157 | `hospitals:spilledblood` | `SpilledbloodBlock` | décoration | décor de sang |
| 158 | `hospitals:paper_stack` | `PaperStackBlock` | décoration | mobilier et rangement |
| 159 | `hospitals:chair` | `ChairBlock` | décoration | mobilier et rangement |
| 160 | `hospitals:doorsign` | `DoorsignBlock` | décoration | signalétique et sécurité |
| 161 | `hospitals:id_card_scanner` | `IDCardScannerBlock` | déjà fonctionnel dans Hospitals, non touché | lecteur de badge (redstone), reste indépendant du coffret |

## Preuves préalables (tâche 0)

Les faits d'exécution viennent d'une **sonde GameTest jetable**, `SondeM5GameTests` (copie dans
`.superpowers/sdd/2026-12-10-lot-medecin-5/task-0-SondeM5GameTests.java.txt`, hors dépôt ; retirée avant le commit), jouée
**avec le pack** sur le serveur de GameTests, sous le verrou Minecraft (`runGameTestServer -PwithPack`, joueurs d'essai
`JoueurDeTest`, monde plat). Méthode pour ne lancer qu'elle (sans les 1 900 essais du mod) : la classe porte un
`@GameTestHolder("m5sonde")`, la propriété `forge.enabledGameTestNamespaces` de `build.gradle` est passée par
`-PgtNs=m5sonde` (modification locale jetée) et le gabarit `test/plancher` est copié sous
`data/m5sonde/structures/test/` (il est cherché sous l'espace de noms de la classe). Passages : `12-161446` tombé sur
l'espace de noms du gabarit (erreur de la sonde) ; `12-161604` : tous les faits joués, F8 « faux » à cause d'un contrôle
faux de la sonde elle-même (`slots.size() >= 42`, alors que son menu n'a pas de cases de joueur) ; `12-161726` après
correction : « All 6 required tests passed », F1, F2, F4, F5, F7, F8 « établi ». Le journal de ce dernier passage est
gardé hors dépôt (`task-0-sonde-gradle.log`).

| # | Verdict | Preuve |
|---|---|---|
| F1 | **établi** (serveur exécuté, client lu) | Un écouteur `HIGH` sur `PlayerInteractEvent.RightClickBlock`, qui annule (résultat `SUCCESS`) et ouvre le menu de la sonde à la main principale, empêche le menu d'Hospitals. **Témoin** sans écouteur : `ServerPlayerGameMode.useItemOn` sur un `hospitals:centrifuge` ouvre `CentrifugeGUIMenu`. Avec l'écouteur : main vide, objet en main, accroupi avec un objet, accroupi main vide donnent tous `SondeMenu` (jamais `CentrifugeGUIMenu`) ; à la main secondaire le menu reste l'inventaire (rien d'Hospitals non plus). **Côté client** (`MultiPlayerGameMode`, `javap`) : le lambda de `useItemOn` appelle `performUseItemOn`, qui poste `ForgeHooks.onRightClickBlock` et rend le résultat d'annulation, puis **envoie quand même** `ServerboundUseItemOnPacket` : l'événement est vu des deux côtés et le serveur décide. Non exécuté côté client. Conséquence : pas de Mixin |
| F2 | **établi** pour la persistance et le coût ; fuite et propriétaire **à prouver (tâche 1)** | Persistance : un coffre du chunk `[1000, 1000]` porte une pile dont le NBT liste trois « stations » (x, y, z, progression, bloc) ; chunk forcé puis libéré, `ServerChunkCache.save(true)`, déchargement constaté (`hasChunk` faux), puis `getBlockEntity` : l'état relu est identique (progressions 11, 22, 33 ; z 0, -7, -14). Un coffre vanilla tient lieu de coffret (il n'existe pas encore). Coût : 4 coffrets × 4 913 positions = 19 652 lectures de `getBlockState` en zone chargée, **2,5 à 3,5 ms** pour l'ensemble (125 à 177 ns par position, trois tours) ; le budget d'un scan toutes les 40 ticks est très large : aucun repli par section de chunk. Mesuré sur un serveur de GameTest, Windows, JVM ordinaire |
| F3 | **à prouver (tâche 3)** | Demande un client (et un second pour le voir) ; `setForcedPose` existe (E6) |
| F4 | **établi côté serveur** ; client **à prouver (tâche 5)** | `SondeFrame extends HangingEntity` (type enregistré par la sonde), `survives()` redéfini (le bloc d'appui n'est pas de l'air), accrochée au `hospitals:xray_light_box_blank` (bloc non plein) : pose acceptée, `survives()` vrai, sauvegarde NBT puis `EntityType.create` relit la même entité (position, direction `SOUTH`), `getAddEntityPacket()` rend un `ClientboundAddEntityPacket` ; **110 ticks bloc en place : toujours là, `dropItem` non appelé** ; bloc retiré puis **110 ticks : retirée, `dropItem` appelé une fois**. `HangingEntity` ne contrôle que tous les 100 ticks : la tâche 5 contrôle plus souvent |
| F5 | **établi** | `ForgeEventFactory.onItemTooltip` sur un `hospitals:scalpel` portant un NBT : la ligne ajoutée par un écouteur apparaît (une ligne), pas sur un scalpel neuf ; même objet, `ItemStack.isSameItem` vrai, `Ingredient.of(scalpel).test` vrai, `isSameItemSameTags` faux (donc jamais empilés), `getAttributeModifiers(MAINHAND)`, `getUseAnimation` et `getMaxStackSize` identiques. Le dessin de l'infobulle à l'écran n'est pas essayé |
| F6 | **à prouver (tâche 1)** | Demande un client |
| F7 | **établi** | `BloodBagItemToSyringeItemProcedure.execute(ItemStack)` et `SyringeItemToBloodBagItemProcedure.execute(ItemStack)` appelées par réflexion hors menu : les 8 poches de groupe donnent la seringue du même groupe (`x1`) et reviennent à la même poche ; `bloodbagempty` et `bloodbagused` rendent une pile vide, comme un bâton ou une pile vide ; la pile d'entrée n'est pas modifiée. Aucun joueur ni groupe dans l'appel : c'est une table d'objets. Objets de sang d'Hospitals : poches `bloodbag{o,a,b,ab}{positive,negative}`, `bloodbagempty`, `bloodbagused` ; seringues `syringe_blood_{o,a,b,ab}_{positive,negative}` et `syringe_blood_mixed`. Retour de `syringe_blood_mixed` : non essayé |
| F8 | **établi** | `NetworkHooks.openScreen` (position en données) ouvre un menu à 6 cases et un `ContainerData` de 8 entiers lié à une position **sans bloc-entité** (bloc d'or) ; `stillValid` vrai : il reste ouvert au `doTick` ; bloc retiré, **le `doTick` suivant le ferme** (`containerMenu == inventoryMenu`) ; la case de données 7 relue à 42 |
| F9 | **établi, avec corrections** | Tableau ci-dessous |

### F9 : notions de M3 et de M4, classes réelles

| Notion | Classe réelle (paquet `dev.oneforallsurvival.medical`, sauf mention) | Signature ou valeur utile à M5 |
|---|---|---|
| Dossier médical, écrire une ligne | `record.MedicalRecords` (`SavedData`), `record.RecordLine`, `record.RecordText`, `record.RecordKind` | `static void write(ServerPlayer patient, RecordLine line)` (retient le nom, puis `append`) ; `void append(UUID patient, RecordLine line)` ; `static MedicalRecords get(MinecraftServer)` ; `RecordLine(long gameTime, long dayTime, long epochMillis, RecordKind kind, UUID author, String authorName, String textKey, List<String> args)` ; fabriques `RecordText.fracture(Stamp, UUID, String, String step, String part)`, `infection(Stamp, String step, String part)`, `care(...)`, `downed`, `revived`, `note` ; `RecordText.Stamp.now(MinecraftServer)`. **`RecordKind` : `CARE, FIRST_AID, DOWNED, REVIVED, NOTE, FRACTURE, INFECTION`** (aucun genre « opération », « cliché » ni « stérilisation » : à ajouter) |
| Blessures durables | `BodyWounds` (données du joueur, clé `oneforallsurvival_wounds`), `Wound`, `WoundKind`, `WoundRules`, `WoundsService`, `WoundSigns` | `record Wound(EnumPlayerPart part, WoundKind kind, long sinceGameTime, int a, int b)` ; `WoundKind` = `BLEED_LIGHT, BLEED_SEVERE, BLEED_INTERNAL, FRACTURE, INFECTION` ; `BodyWounds.get/of/add/replace/remove/clear` ; `WoundsService.cure(ServerPlayer, Predicate<Wound>) : int` (retire et rafraîchit) |
| Fracture cachée | `FractureRules.HIDDEN = 2` dans `Wound.a()` du genre `FRACTURE` ; `FractureService.isVisible(Wound)`, `FractureService.find(ServerPlayer, EnumPlayerPart)` | `FractureService.Bone` = `NOTHING, SPLINT, CAST, NO_FRACTURE, ALREADY_CAST, HIDDEN, OPEN` ; le plâtre d'une cachée rend `Bone.HIDDEN` ; **aucune méthode ne la révèle** : `FractureService.reveal` est à écrire (tâche 4) |
| Fracture ouverte | `FractureRules.OPEN = 1` ; `InfectionService.openWound(ServerPlayer, EnumPlayerPart)` | le plâtre d'une ouverte rend `Bone.OPEN` ; la fermer = `BodyWounds.replace` sans le drapeau (tâche 9) |
| Saignement interne | `WoundKind.BLEED_INTERNAL` ; `BleedingRules`, `BleedingService` | `BleedingRules.treat` : un soin léger ou grave le ralentit seulement (`SLOWED`) ; le guérir = `WoundsService.cure` (tâche 9) |
| Infection grave | `InfectionRules.Stage` = `LOCAL, FEVER, SEVERE` ; `InfectionRules.stage(Wound) : Optional<Stage>` ; `InfectionRules.Dose.SURGERY` | `InfectionService.infect/find/infected/dose` ; `dose` rend `SURGERY` au stade grave (« une opération est nécessaire ») |
| Risque d'infection, instrument sale | `InfectionRules.chance(boolean dirtyHands, boolean dirtyInstrument, Config)` ; `InfectionRules.Config(baseChance, dirtyHandsFactor, dirtyInstrumentFactor, localTicks, feverTicks, doses, gapTicks)` ; `MedicalConfig.infectionDirtyInstrumentFactor()` (5) | `InfectionService.onTreatedOpenWound(ServerPlayer healer, ServerPlayer patient, EnumPlayerPart part)` passe **`false`** pour l'instrument : la tâche 6 ajoute la variante à booléen |
| Mains propres | `HandWashing` (écouteur `RightClickBlock`), tag de blocs `oneforallsurvival:hand_washing` (`hospitals:scrub_sink`, `hospitals:hand_sanitiser_dispenser`, `#oneforallsurvival:test_hand_washing`), effet `MedicalRegistry.CLEAN_HANDS`, `CleanHandsEffect` | durée `MedicalConfig.cleanHandsMinutes()` ; le geste est libre, accroupi il garde son usage ordinaire |
| Fichier des pilules | `PillFamilies`, `PillRules`, `PillService`, `PillFamiliesPacket` ; données `data/oneforallsurvival/pill_families/{antalgic,antibiotic,corticoid,opioid}.json` | non utilisé par M5 |
| Soins réservés | tag `oneforallsurvival:medical_care`, `medical_items/hospitals.json`, `CareGate`, `CareItems`, `CareItem` | `hospitals:surgicalmarker` à ajouter (tâche 6) |
| Convalescence | `ConvalescenceRules.durationAfter(int remaining, int full)` (le plus grand des deux), `ConvalescentEffect`, `MedicalConfig.convalescenceSeconds()` | à brancher après l'opération (tâche 9) |
| Stéthoscope, diagnostic | `StethoscopeService.diagnose(ServerPlayer) : Diagnosis`, `Diagnosis`, `DiagnosisPacket` (id 50) | ligne « sous anesthésie » (tâche 9) |
| État-effet | `DownedService` (`isDowned`, `state`), `DownedState`, `DownedEffect` | modèle de « Allongé » (tâche 3) |
| Réserve de rôle | `dev.oneforallsurvival.role.RoleGate.requireDoctor(ServerPlayer)`, `canDoDoctorWork`, `isDoctor(RoleBook, UUID)` | clé `message.oneforallsurvival.doctor_only` |
| Machine alimentée | `dev.oneforallsurvival.machine.ElectricMachineBlockEntity` (`wantsToWork()`, `energyPerTick()`, `workTick()` abstraites ; `afterTick(Level, MachineState)`, `breakDown(FaultType)`, `repair`, `drainEnergy`, `TOWN_MAX_RECEIVE = 200`) | le coffret en hérite (tâche 1) |

### Protocole réseau relevé (pour la tâche 2)

`BenchNetwork.PROTOCOL = "28"` (lot M4, tâche 8) ; plus grand identifiant de paquet en service : `ID_PILL_FAMILIES = 64`
(`ID_FINE_OPEN` 60, `ID_FINE_ISSUE` 61, `ID_CELL_OPEN` 62, `ID_CELL_ACTION` 63 en dessous ; `ID_DESK_*` 58 et 59, `ID_RECORD_*`
53 à 57, `ID_DIAGNOSIS` 50). Le lot M5 monte à « 29 » (à revérifier au moment de coder) et prend les identifiants à partir
de 65. Ce relevé vaut pour `origin/main` du 12/12/2026 (`239a659`).

## Non prouvé et limites (tâche 0)

- F3 (pose couchée vue par un second client) et F6 (voyants dessinés sur des blocs voisins, coût du rendu) : clients,
  tâches 3 et 1.
- F1 côté client : lu dans le bytecode, jamais exécuté ; F4 : l'affichage de l'entité accrochée côté client n'est pas
  essayé ; F5 : le dessin de l'infobulle à l'écran non plus.
- F2 : l'état vit ici dans une pile de coffre vanilla, pas dans le futur `CabinetBlockEntity` ; la non-fuite à la casse
  d'un bloc et le propriétaire unique d'une station (C6) se prouvent avec le vrai coffret (tâches 1 et 2). Mesure du
  rescan sur un serveur de GameTest, pas sous charge.
- F7 : seringue « mixte » vers poche non essayée ; la seconde branche de `CentrifugeLogicProcedure` (seringues vers poche)
  est lue au bytecode, non rejouée ; les menus d'Hospitals n'ont pas été ouverts avec leurs vraies cases.

## Tâche 1 : le coffret électrique médical (12/12/2026)

**Code** : `hospital/power/` (`CabinetRules` pur, `CabinetBlockEntity`, `PoweredRooms`, `CabinetBlock`), `hospital/client/CabinetRenderer`,
config `oneforallsurvival-hospital.toml` (capacité 6000, réception max 200, rayon 8, veille 2, relevé toutes les 40 tics),
étiquette `oneforallsurvival:powered_medical` (les 8 blocs d'Hospitals du lot ; étiquette d'essai `test_powered_medical` côté devcontent).

| Preuve | Résultat |
|---|---|
| JUnit `CabinetRulesTest` | rouge vu (souche : 10 échecs sur 11), vert 11/11 |
| GameTests `hopital_coffret_*` (9 essais, 8 de rayon/coupure/panne/réparation/conso/relevé/deux coffrets/fil + 1 recette) | **9/9** sans le pack, **9/9** avec `-PwithPack` ; passés sous un espace de noms temporaire (technique de la tâche 0) : le rejeu sous `oneforallsurvival` est reporté au passage complet de la tâche 13 |
| Mutations vues rouges | rayon +1, propriétaire le plus loin au lieu du plus proche, `supplier` qui ignore l'état du coffret, charge déclarée ignorée : 6 essais sur 9 échouent ; sources restaurées ensuite |
| Fuite à la casse, propriétaire unique (F2, C6) | établi avec le vrai coffret : `unBlocCasseSortDeLaSalle`, `deuxCoffretsNeServentPasDeuxFois` |
| **F6 : voyants sur des blocs voisins jusqu'à 8 blocs** | **établi** sur un vrai client avec le pack (`-PsoinShotsCoffret`, `CoffretVisuels`) : 7 blocs de salle dont 2 à 8 blocs, voyants verts, rouges, rouges clignotants visibles (captures regardées en 1280 x 720 et 640 x 480 / interface 320 x 240) ; coût mesuré : 592 rendus du coffret en 5 s, 4 144 voyants, **5,83 ms au total (9,9 µs par rendu, ~0,1 % du temps)** à 119 images/s |
| Messages d'état | raccourcis après une première capture qui débordait à 320 x 240 ; relus à l'écran en marche et en panne |

Limites : mesure F6 faite sur un client seul avec un PC partagé (valeur indicative) ; le rendu hors de 96 blocs et le rendu avec un second client ne sont pas essayés.

## Tâche 2 : les stations d'Hospitals (12/12/2026)

**Code** : `hospital/station/` (`StationKind`, `StationCatalog` : données rechargeables `data/oneforallsurvival/hospital/stations.json` + `*_stations.json`,
`StationData`, `StationEvents` : clic droit `HIGH`, `HospitalAccess`), `hospital/HospitalPackets` (liste des stations vers le client, geste vers le serveur),
état des stations tenu par `CabinetBlockEntity` (sauvegardé, rendu au monde à la casse, à l'explosion, à la casse du coffret).
Q3 appliquée : centrifugeuse et purificateur réservés au médecin, autoclave libre (pas dans cette tâche). Réglage `stationReach` (8) dans `oneforallsurvival-hospital.toml`.

**Protocole** : `BenchNetwork.PROTOCOL` passe de « 28 » à **« 29 »** (une seule montée pour le lot M5) ; paquets `ID_STATION_CATALOG = 65`,
`ID_STATION_ACTION = 66` ; les suivants du lot prennent 67 et plus sans remonter. Relevés mis à jour : `TelephoneReseauGameTests`, `AbonnementVuesGameTests`,
`PoliceReseauGameTests` (28 refusé, 29 accepté), `E2eTelephone`, `E2eTelephoneServeur`, `TelephoneShots.PROTOCOLE_DU_BANC`.

| Preuve | Résultat |
|---|---|
| JUnit `StationCatalogTest` (8) | vert ; mutation (purificateur retiré du JSON) : rouge vu, puis restauré |
| GameTests `StationsGameTests` (7) et `StationsReseauGameTests` (4) | passés dans la passe complète : **1 958 sur 1 958 sans le pack** (2 min 23 s) et **1 958 sur 1 958 avec `-PwithPack`** (centrifugeuse d'Hospitals réelle pour F1 : jamais le menu d'Hospitals) |
| Rejeu des tâches 1 sous `oneforallsurvival` | **vert** après correction : les blocs d'essai des stations étaient d'abord des blocs courants (fer, lapis…), que d'autres essais laissent près des coffrets et que le tag d'essai rendait « salle » ; remplacés par des blocs jamais utilisés ailleurs (améthyste, os, nid d'abeille, pousse tordue, shroomlight…) |
| Mutations vues rouges | clic non annulé et refus sans message (ensemble) : 3 essais rouges (`unClicSurLaCentrifugeuseNOuvrePasCelleDHospitals`, `sansCourantUnMessageEtRien`, `unCitoyenEstRefuseSurUneStationDeMedecin`) ; sources restaurées |

Choix : accroupi avec un objet en main, le clic garde son sens ordinaire (poser un bloc) comme pour tout bloc ; seuls les genres qui ont un geste branché
(ou dont Hospitals avait un menu : centrifugeuse, purificateur) interceptent, un support de radiographie laisse donc poser un bloc contre lui tant qu'aucun geste n'y est branché.
Une station qui passe d'un coffret à un autre (coffret plus proche posé) rend son contenu au monde plutôt que de le transférer.
Limites : sauvegarde éprouvée par aller-retour NBT du coffret (la persistance par chunk est celle de F2) ; le client lit la liste des stations (non exécuté sur un vrai client) ; le JUnit a été écrit après le code (rouge obtenu par mutation, pas par souche).
Wiki restant (tâche 13) : messages « sans courant » et « seul un médecin », réservation centrifugeuse/purificateur, réglage `stationReach`.

## Tâche 3 : s'allonger sur un bloc d'hôpital (12/12/2026)

**Code** : `hospital/lying/` (`LyingService` : `lie`, `stop`, `isLying`, `anchor`, `isAnaesthetised`, `bindTable()` ; `LyingRules` ; `LyingState` ; effets `lying` et `anesthetised` ;
`HospitalEffects` : les deux effets ne s'enlèvent que par le service), `hospital/client/LyingClient`, paquet `LyingMark` (**id 67**, protocole inchangé « 29 » ; prochain id libre : 68).
Table d'opération : `StationEvents.register` pour `OPERATING_TABLE`, clic droit main vide ; seul s'allonger / se relever est branché ici. Réglage `lyingMaxDistance` (2,5).
`TreatmentService.stopInvolving` est devenu `public` (fichier existant, un seul mot changé).

| Preuve | Résultat |
|---|---|
| JUnit `LyingRulesTest` (5) | rouge vu avec une souche (2 sur 5), puis vert ; mutation (l'anesthésie ignorée) : 1 rouge |
| GameTests `AllongeGameTests` (8) et `AllongeReseauGameTests` (2) | passes complètes **1 968 sur 1 968 sans le pack et avec `-PwithPack`** ; mutations (effets enlevables, anesthésie ignorée, annonce coupée) : 3 essais rouges vus, sources restaurées |
| F3 sur un vrai client (banc `AlongeVisuels`, 14 images, 0 échec) | joueur du client : pose SLEEPING forcée, hauteur 0,20, marche/saut/sprint coupés, accroupi le relève, retenu sous anesthésie ; **vu par un autre joueur** (patient d'essai suivi par le vrai client, pose SLEEPING, corps centré dans l'axe de la table, face en haut) ; sans saut d'image |
| Icônes | regardées au HUD (1280x720 et 320x240 interface) et dans l'inventaire : lisibles |

**Trouvailles** : (1) `forcedPose` est local au client : un joueur distant recalcule sa pose chaque tic, donc sans le paquet `LyingMark` les autres voient le patient debout. La pose de **M2 (joueur à terre)** n'a probablement pas ce relais (non vérifié).
(2) Sans lit, `getBedOrientation()` vaut `up` : Forge fige le cap du corps couché, `yBodyRot` n'y change rien ; la pile de dessin est tournée et décalée (`RenderPlayerEvent.Pre/Post`).
(3) Ouvrir un écran dans un automate de client relâche toutes les touches : ré-appuyer sur accroupi après.
Limites : pas de second vrai client (JVM) : le patient d'essai, suivi par le vrai client par de vrais paquets, en tient lieu ; les GameTests ont été écrits après le code (rouge obtenu par mutations) ; le sens de la tête sur la table réelle (pieds vers le cap `facing`) est un choix, à confirmer à la tâche 9.
Wiki restant (tâche 13) : messages « Vous êtes allongé… », effets Allongé / Anesthésié, réglage `lyingMaxDistance`, geste (clic droit main vide sur la table, accroupi pour se relever, anesthésie qui retient).


## Tâche 4 : radiographie et cliché (12/12/2026)

**Code** : `hospital/xray/` (`XrayRules` pur : `patientFront`, `standInReach`, `marks` ; `XrayService` : `start(doctor, machine) : Result {STARTED, NO_STAND, NO_PATIENT, NO_POWER, NO_ROLE, BUSY}`, `bindMachine()`, `isPosing`, `reset()`, `facingOf` ; `ClicheData` (NBT `cliche` : nom affiché, jour du monde, date réelle, marques ; aucun identifiant) ; `ClicheItem` (pile de 1, infobulle en clair, `lines(ClicheData)`)). Objet `oneforallsurvival:cliche` (texture `tools/gen_textures_m5.py`, modèle `item/generated`), hors onglet créatif.
`StationEvents.register(XRAY_MACHINE)` par `XrayService.bindMachine()` ; le support (`XRAY_STAND`) reste passif (aucun geste, il se lit par sa propriété `facing`, le nord pour un bloc d'essai).
Réglages `oneforallsurvival-hospital.toml` : `xrayPoseTicks` 60, `xrayStandRange` 6, `xrayFrontRange` 1,5, `xrayLoad` 25. Q2 : seulement des FE (aucun film vierge).
`RecordKind.XRAY` ajouté **à la fin** (l'ordre est celui des paquets) ; `RecordText.xray` (`xray.marks` avec le nombre, `xray.none`), signée du médecin. `FractureService.reveal(patient, part)` et `revealAll(patient)` écrits : ils effacent le drapeau `HIDDEN`, préviennent le patient (`message...fracture.revealed`) et écrivent la ligne « fracture constatée » ; le plâtre médical passe de `Bone.HIDDEN` à `Bone.CAST` (prouvé).
Choix : la pose se fait si patient et médecin sont à moins de `stationReach` ; **une coupure de courant en pleine pose l'annule** (pas de reprise, contrairement à l'opération) ; un joueur à terre, le médecin lui-même et un patient déjà en pose ne sont pas radiographiés ; une radiographie à la fois par machine (`BUSY`) ; le patient masqué donne un cliché au nom vide (« Inconnu masqué » à l'infobulle).

| Preuve | Résultat |
|---|---|
| JUnit `XrayRulesTest` (10) | rouge vu avec une souche (6 sur 10), puis vert ; mutation (fractures cachées omises) : 1 rouge |
| GameTests `RadiographieGameTests` (8, un lot chacun `hopital_radio_*`) | **8/8 sans pack et 8/8 avec `-PwithPack`** (espace de noms temporaire `m5radio`, comme la tâche 1 ; rejeu sous `oneforallsurvival` reporté à la tâche 13). Mesure : pendant la pose le coffret perd (veille + 25) FE par tick, après la pose la veille seule ; interrompue : aucun FE de plus |
| Mutations vues rouges | marques cachées omises, support ignoré (la pose part sans patient devant), interruption par déplacement retirée, révélation retirée : 4 essais rouges (`cachee`, `place`, `bouge`, `dossier`) ; sources restaurées |
| Visuels (client réel, `-PsoinShotsCliche`, `ClicheVisuels`) | icône en main et en inventaire, infobulle (nom, date, 3 marques dont la cachée en rouge) regardées en 1280 x 720 et 640 x 480 (interface 320 x 240) : lisibles ; à 320 x 240 la ligne de la fracture cachée passe sur deux lignes |

Non prouvé : la radiographie jouée par un vrai client (clic sur la vraie machine d'Hospitals à l'écran, son, éclair) ; le son et l'éclair (`ParticleTypes.FLASH`, `ELECTRIC_SPARK`) ne sont pas vus ; la pose avec une machine d'Hospitals dont la taille de bloc dépasse un cube n'est essayée que par le serveur.
Wiki restant (tâche 13) : geste (médecin clique la machine, patient debout devant le support, 3 s sans bouger), messages « Ne bougez plus », interruptions, objet cliché et son infobulle, ligne au dossier, fractures cachées révélées, réglages `xray*`.

## Tâche 5 : cliché affiché, négatoscope rétroéclairé (12/12/2026)

**Code** : `hospital/xray/` : `ClicheImage` (pur : `pixels(ClicheData, powered) : int[]`, 44 x 40, ARGB, sans identifiant ; éteint = aplat sombre identique pour tous),
`ClicheFrameEntity extends HangingEntity` (`plate()`, `data()`, `isPowered()`, `refreshPower()`, `survives()` = le bloc est un `LIGHT_BOX`, contrôle **toutes les 5 ticks**, `removeForTaking()`,
paquet d'ajout et `recreateFromPacket` qui portent la direction), `ClicheService` (`bindLightBox()`, `place`, `take`, `frameAt`, `Result {DONE, NO_ROLE, NOT_A_LIGHT_BOX, OCCUPIED, EMPTY, NO_CLICHE, DOWNED}`) ;
`hospital/client/` : `ClicheRenderer` (une plaque dessinée sur le verre du négatoscope, à pleine lumière quand il est alimenté), `ClicheTextures` (cache de 32 `DynamicTexture`, clé = marques + courant), `ClicheScreen` (lecture seule, même image + lignes de l'infobulle), `ClicheClient`.
Entité `oneforallsurvival:cliche_frame` (`HospitalRegistry.CLICHE_FRAME`). `ClicheItem.use` ouvre l'écran côté client. Texte : `message.oneforallsurvival.cliche.blank`. **Aucun paquet nouveau** (prochain id libre : 68), protocole inchangé « 29 ».
Choix de l'auteur C16, C17, C18 (plan) : lecture libre, pose et reprise au médecin, éclairé / éteint, image sans identifiant.

| Preuve | Résultat |
|---|---|
| JUnit `ClicheImageTest` (10) | rouge vu avec une souche (7 sur 10), puis vert ; mutation (courant ignoré) : 1 rouge, restaurée |
| GameTests `ClicheGameTests` (8, un lot chacun `hopital_cliche_*`) | **8/8 sans pack et 8/8 avec `-PwithPack`** (négatoscope vide d'Hospitals réel), espace de noms temporaire `m5cliche` comme les tâches 1 et 4 ; classe remise sous `oneforallsurvival` (rejeu complet à la passe finale du lot) |
| Mutations vues rouges (ensemble) | `survives()` toujours vrai (entité sans bloc) : `casserLeBlocRendLeCliche` rouge ; courant toujours vrai : `sansCourantLeClicheEstSombre` rouge ; rôle non vérifié : `unCitoyenPeutLeLireMaisPasLePoserOuLePrendre` rouge ; sources restaurées |
| **F4 côté client** (vrai client, `ClicheVisuels`, `-PwithPack -PsoinShots -PsoinShotsCliche`, 0 échec, 15 images) | **établi** : le vrai clic droit du médecin (cliché en main) pose le cadre, le client le reçoit (données : 3 marques, alimenté), il regarde le bon côté, s'éteint quand le coffret disparaît, se rallume, est repris main vide ; la lecture en grand s'ouvre par un clic droit dans le vide |
| Visuels regardés (1280 x 720 et 640 x 480, interface 320 x 240) | négatoscope allumé de près, de loin (onze blocs), de biais, éteint de près et de loin, écran de lecture en grand : lisibles ; image bien posée sur le verre, derrière le rebord |

**Trouvailles** : (1) `HangingEntity` nu n'envoie pas sa direction au client (ni `getAddEntityPacket` ni `recreateFromPacket` redéfinis) : le client la lit « sud » et recalcule la position du cadre du mauvais côté du bloc (image posée devant le bloc au lieu de sur la plaque) ; corrigé en reprenant ce que fait le cadre d'objet (`ClientboundAddEntityPacket(this, direction.get3DDataValue(), getPos())`).
(2) Le modèle du négatoscope vide d'Hospitals est une plaque fine au fond de sa case (profondeur 14 à 16 sur 16, verre à 14,125, rebord à 13,875) : le cadre est dans la case et l'image se dessine à 14.
(3) Un prédicat de banc ne lit pas un bloc-entité du serveur depuis le fil de rendu : relire sur le fil du serveur (`serveur(mc, ...)`), la valeur arrive une image plus tard.
(4) Un bloc d'essai sans propriété `facing` (essais sans pack) prend le côté d'où le joueur le regarde ; les essais font donc regarder le joueur vers le négatoscope.
Limites : les GameTests ont été écrits après le code (rouge obtenu par mutations, pas par souche) ; un seul vrai client, le cliché lu par un second joueur sur le même négatoscope n'est pas joué ; le rétroéclairage ne modifie pas la lumière des blocs voisins (image à pleine lumière seulement).
Wiki restant (tâche 13) : poser le cliché sur le négatoscope (médecin, clic droit cliché en main), le reprendre (main vide), lecture libre, lecture en grand (clic droit dans le vide), image allumée / éteinte sans courant, message « cliché vierge ».

## Tâche 6 : instruments sales ou stériles (12/12/2026)

**Code** : `hospital/sterile/` : `Sterility` (marque NBT `oneforallsurvival_dirty` ; `isInstrument`, `isDirty`, `markDirty`, `sterilise` ; versions pures sur `CompoundTag` : `dirtyIn`, `markDirtyIn`, `cleanIn` ; `infectionFactor(Collection<ItemStack>) : DirtyLevel {CLEAN, DIRTY}`, `DirtyLevel.worst`, `isDirty()`), `SterilityEvents` (infobulle « Sale » en rouge / « Stérile » en vert sous le nom, instruments seulement ; aucun code d'empilement : la marque est dans le NBT, que `isSameItemSameTags` compare). Tag `oneforallsurvival:surgical_instruments` (les six instruments d'Hospitals, optionnels, + `test_surgical_instruments`) ; `hospitals:surgicalmarker` ajouté à `medical_care.json` et `medical_items/hospitals.json` (E5). M4 : `InfectionService.onTreatedOpenWound(healer, patient, part, boolean dirtyInstrument)` (l'ancienne à trois arguments passe `false`) ; `TreatmentService` lit la saleté de l'outil en main avant la consommation et la passe. Objet d'essai `oneforallsurvival:test_instrument` (devcontent).

| Preuve | Résultat |
|---|---|
| JUnit `SterilityTest` (6) | premier passage rouge (5 sur 6 : `TagKey` créé à l'initialisation de la classe, registres absents du JUnit pur) puis corrigé (tag créé à la demande) : vert 6/6 ; mutation (`markDirtyIn` sans effet) : rouge vu |
| GameTests `SterilisationGameTests` (7, lot `hopital_sterile`) | **7/7 dans la passe complète sans pack (1 991 sur 1 991)** et **avec `-PwithPack` (1 991 sur 1 991)** : instruments réels d'Hospitals (scalpel, pinces, écarteur, ciseaux, marqueur, marteau) + objet d'essai |
| Mutations vues rouges (ensemble, sans pack) | sale non signalé (l'infobulle dit toujours « Stérile ») : `unInstrumentSaleLeDit` rouge ; facteur sans effet sur le risque : `unInstrumentSaleAugmenteLeRisque` rouge (« instrument sale : infecté ») ; sources restaurées, les deux repassent au vert |

Essais : instrument neuf stérile, infobulle, sale et stérile ne s'empilent pas (et dans un vrai inventaire : deux cases), marqueur chirurgical soin médical (données + refus à un citoyen, accepté au médecin, avec le pack), marque sans effet sur objet / recette / geste (F5) et gardée à la sauvegarde-relecture, facteur d'infection, risque (jet 0,05, mains propres : stérile non infecté, sale infecté).

Limites : les essais ont été écrits après le code (rouge obtenu par mutations, plus un rouge de JUnit d'initialisation) ; **rien ne salit encore un instrument** : `markDirty` sera appelé par l'opération (tâche 9) et `sterilise` par l'autoclave (tâche 7) ; le câblage de `TreatmentService` ne s'exerce pas avec les instruments actuels (aucun n'a de soin chiffré), l'essai du risque passe par `InfectionService` ; l'infobulle n'est pas vue à l'écran d'un vrai client (essai par l'événement) ; rejeu de lot sous espace de noms non utilisé (passe complète en 2 min 30).
Wiki restant (tâche 13) : infobulle « Sale » / « Stérile », un instrument sale infecte davantage, le marqueur chirurgical réservé au médecin, tag `surgical_instruments`.

## Tâche 7 : l'autoclave (12/12/2026)

**Code** : `hospital/sterile/` : `AutoclaveRules` (règles pures : refus aucun sale / pas d'eau / pas de courant, eau après cycle, pourcentage, bouteille), `AutoclaveBlock`, `AutoclaveBlockEntity` (8 cases d'instruments, case bouteille pleine, case bouteille vide, cuve de 2 000 mB d'eau potable seulement, prise de tuyau Create par la capacité de fluide, cycle de 20 s à 20 FE/tick et 250 mB, `Sterility.sterilise` sur tous les instruments sales à la fin du cycle, progression gardée à la coupure), `AutoclaveMenu`, `client/AutoclaveScreen`. Libre à tous (Q3 : pas de métier). Recette sans métier à l'établi d'ingénieur (condition Create). Valeurs dans `oneforallsurvival-hospital.toml` : `autoclaveCapacity`, `autoclaveCycleTicks`, `autoclaveEnergy`, `autoclaveWater`. Modèle bricolé (cuve octogonale, couvercle, vis, manomètre, manchon de tuyau) et façade à quatre états.

| Preuve | Résultat |
|---|---|
| JUnit `AutoclaveRulesTest` (9) | rouge vu (8 sur 9, règles remplacées par une souche), puis vert |
| GameTests (12 : `AutoclaveGameTests` 8, `AutoclaveMenuGameTests` 2, `AutoclaveFabricationGameTests` 2) | **12/12 sans pack** et **12/12 avec `-PwithPack`** (espace de noms temporaire `m5autoclave`, comme les tâches 4 et 5). Premier passage : serveur planté (assertions dans `runAfterDelay`), réécrit en séquences. |
| Mutations vues rouges (sans pack, 6 essais rouges sur 12) | eau ignorée (`sansEauRienNeBouge`, `uneBouteille…`), progression perdue à la coupure (`sansCourantLaProgressionResteEtReprend`), cuve qui accepte l'eau ordinaire (`leTuyauDeCreateRemplit`), contenu non rendu à la casse (`casserRendLesInstruments`), cycle qui ne stérilise pas (`unCycleSterilise`, `unInstrumentNeufNEstPasTouche`) ; sources restaurées depuis la copie exacte, aucune marque `MUTATION` restante |
| Captures d'un vrai client, regardées (`-PsoinShotsAutoclave`, 31 images, bilan « TOUT PASSE ») | quatre états du bloc de près et de loin, écran ouvert par un vrai clic droit, infobulle « Sale : risque d'infection fortement accru » ; 1280 x 720 et interface 320 x 240 (fenêtre 640 x 480, échelle 2) : textes entiers, jauge, barres, case de bouteille et ligne « Instruments sales » lisibles |

Essais : un cycle stérilise tous les sales (et pas les neufs), sans eau rien ne démarre ni ne consomme, coupure puis reprise sans perdre la progression (rechargement compris), le tuyau remplit en eau potable seulement, une bouteille du dessalinisateur remplit la cuve et rend la bouteille de verre (refus si elle ne tient pas en entier ou si la sortie est prise), la casse rend tout, l'ingénieur répare la panne, un citoyen ouvre l'écran, la recette n'existe qu'à l'établi, la config ne dépasse jamais la réception.

Décisions prises seul : case de sortie des bouteilles vides (10 cases) ; l'eau se paie à la fin du cycle ; la progression retombe à zéro quand il ne reste aucun sale ; `autoclaveCapacity` plafonnée à 30 000 FE (données de menu sur 16 bits) et `autoclaveEnergy` à 200 ; autoclave ajouté à `money_use_allowed` ; recette : chaudron, 2 plaques de fer, bobine, fusible, tuyau de fluide Create.

Limites : un seul vrai client ; le tuyau de Create est modélisé par la capacité de fluide, aucun vrai tuyau posé ; les trois classes ont été jouées sous l'espace de noms temporaire, pas encore sous `oneforallsurvival` (rejeu en passe complète de fin de lot) ; aucun `@AfterBatch` (les joueurs d'essai sont retirés dans `finally`) ; l'autoclave n'est pas encore relié à l'opération (tâche 9 salit, ici seule la stérilisation existe).
Wiki restant (tâche 13) : recette de l'autoclave, écran (états, jauge, cycle, énergie, instruments sales), remplissage par tuyau ou bouteilles, usage libre, clés `autoclave*` de la config.

## Tâche 8 : la centrifugeuse et le purificateur alimentés (12/12/2026)

**Code** : `hospital/station/` : `CentrifugeProcess` (cœur pur : `duration`, `step`, `next(kind, data, powered, ticks)`, `canStart`), `CentrifugeRecipes` (table de conversions en données, `data/oneforallsurvival/hospital/centrifuge.json`, rechargeable ; entrées mal formées ignorées avec une erreur), `CentrifugeService` (clic droit → menu ; paquet « Lancer » revérifié : rôle, courant, portée, cases ; avance chaque station sous courant depuis `CabinetBlockEntity.afterTick`), `StationMenu` (4 cases + inventaire, données serveur : progression, total, en marche, courant, prêt), `client/StationScreen` (style médecin, barre, bouton « Lancer », état en toutes lettres). Réglages (`oneforallsurvival-hospital.toml`) : `centrifugeSeconds` 30, `refrigeratedFactor` 0,7, `centrifugeLoad` 15 FE/tic, `purifierSeconds` 20, `purifierLoad` 8 FE/tic. Textes `fr_fr` et `en_us`.

**Table de conversions (F7, lue dans le code d'Hospitals, non rejouée)** : poche pleine (tag `blood_bags`) + au moins 4 seringues vides → poche vide + 4 seringues pleines du même groupe (8 groupes) ; l'inverse (4 seringues pleines + poche vide → 4 vides + poche du groupe) ; purificateur : deux seringues de sang mêlé → un objet au hasard du tag `syringes`, en double ; seau de sang mêlé + poche vide → poche pleine au hasard + seau vide.

| Preuve | Résultat |
|---|---|
| JUnit `CentrifugeProcessTest` (18) | rouge vu (9 sur 18, durée et pas remplacés par des souches) puis vert 18/18 (`--rerun`, rapport lu) |
| GameTests (15 : `CentrifugeuseGameTests` 8, `CentrifugeuseMenuGameTests` 7, un lot par essai) | rouge vu avant l'implémentation (`start` remplacé par une souche : 12 échecs sur 15, les 3 autres sont des essais qui ne lancent rien) ; puis **15/15 sans pack** et **15/15 avec `-PwithPack`** sous l'espace de noms temporaire `m5centri` |
| Mutations vues rouges | progression qui avance sans courant : 2 rouges (`uneCoupureSuspendEtReprend`, `lePurificateurSuitLaMemeRegle`) ; traitement instantané : 7 rouges ; rôle non vérifié : `unCitoyenEstRefuse` rouge ; « déjà en cours » retiré : `deuxMedecinsNeLancentPasDeuxFois` rouge ; sources restaurées (aucune marque restante) |
| Captures d'un vrai client, regardées (`-PsoinShotsCentrifuge`, 14 images, bilan « TOUT PASSE ») | vide, prêt, en cours, fini, sans courant (courant coupé écran ouvert), purificateur, centrifugeuse réfrigérée ; 1280 x 720 et interface 320 x 240 : titre, barre, « En cours : 17 s restantes », « Sans courant : pause (18 s) », « Terminé : à reprendre », bouton grisé hors « prêt » : tout entier, rien de coupé |

Essais : sans coffret refusé ; 30 s (600 tics) sous courant, rien avant ; coupure en route = suspendu sans perte, reprise là où il en était (rechargement du coffret compris) ; réfrigérée 420 tics contre 600 (-30 %) ; purificateur même règle en 20 s ; citoyen refusé ; casser rend le contenu ; deux médecins ne lancent pas deux fois ; cases qui survivent à la fermeture et au rechargement ; entrées verrouillées pendant le traitement, sorties jamais déposables, reprenables à la fin ; données du menu suivent la station ; paquet forgé refusé (trop loin, geste inconnu, bloc qui n'est pas une station) ; menu fermé quand le bloc disparaît (F8) ; chaque machine garde sa table ; entrées changées en route : rien n'est consommé ; avec le pack : les 8 groupes dans les deux sens et les deux branches du purificateur avec les vrais objets d'Hospitals.

Décisions prises seul : `next` reçoit le genre de station (le plan ne le prévoyait pas) ; les entrées ne sont pas consommées au départ mais verrouillées jusqu'à la fin (une coupure ou un rechargement ne peuvent rien perdre) ; sorties vides exigées au départ ; le purificateur garde le hasard d'Hospitals (tag `random_of`, candidats triés par nom) ; style de l'écran = médecin ; l'écran ne s'ouvre pas sans courant (règle commune des stations : le serveur refuse avant d'ouvrir), la coupure écran ouvert, elle, s'affiche ; durées plafonnées à 1 500 s (données de menu sur 16 bits).

Limites : essais écrits en même temps que le code pour le menu (rouge par souche pour `start`, par mutations pour le reste) ; les trois branches du purificateur et le retour seringues → poche sont lus dans le bytecode d'Hospitals, jamais rejoués dans Hospitals lui-même (les essais jouent notre table sur les vrais objets) ; un seul vrai client, pas de clic réel sur « Lancer » en client (paquet joué côté serveur) ; classes jouées sous l'espace de noms temporaire, rejeu sous `oneforallsurvival` à la passe complète de fin de lot ; charge déclarée avec un tic de retard (C2).
Wiki restant (tâche 13) : écran de la centrifugeuse et du purificateur (cases, « Lancer », barre, états), durées 30 s / 20 s / -30 % réfrigérée, charges 15 et 8 FE/tic, réservé au médecin, ce qu'elle fabrique (poche ↔ seringues par groupe ; purification), messages « Rien à traiter ici » et « déjà en cours », clés `centrifuge*` / `purifier*` / `refrigeratedFactor` de la config.

## Tâche 9 : les opérations, côté serveur (12/12/2026)

**Code** : `hospital/surgery/` (`OperationType`, `OperationTypes` : données rechargeables `data/<ns>/hospital/operations/*.json`,
`OperationRules` et `AnesthesiaRules` purs, `OperationService`, `OperationPackets`), `hospital/client/OperationClient` (ce que le
client retient, sans écran). Trois opérations : `internal_bleeding`, `open_fracture`, `severe_infection`. Paquets 68 (proposition,
serveur vers patient), 69 (réponse, patient vers serveur), 70 (geste, vers le médecin), 71 (fiche, vers le médecin) ; protocole « 29 »
inchangé, prochain identifiant libre : 72. Réglages (`oneforallsurvival-hospital.toml`) : `operationWrongCost` 1,
`operationAbandonSeconds` 30, `anesthesiaRange` 3, `operationReach` 6, `anaesthesiaLoad` 10, `anaesthesiaMaxSecondsNoPower` 300.

| Preuve | Résultat |
|---|---|
| JUnit `OperationRulesTest` (10), `AnesthesiaRulesTest` (4) | rouge vu (12 sur 14 avec des souches), vert 14/14 |
| GameTests `OperationGameTests` (8), `OperationReveilGameTests` (8), `OperationInstrumentsGameTests` (5), un lot par essai | rouge vu (19 sur 21, machine, instruments et placement débranchés) ; puis **21/21 sans pack** et **21/21 avec `-PwithPack`** sous l'espace de noms temporaire `m5op` |
| Passe complète sous `oneforallsurvival`, sans pack | **2 039 sur 2 039** (4 min 51 s de Gradle) |
| Mutations vues rouges (9 essais sur 21) | mauvais instrument sous le plancher : `unMauvaisInstrumentBlesseSansTuer`, `lePatientNeMeurtJamais` (« HEAD sous son plancher : 0.0 ») ; coupure ignorée : `uneCoupureSuspendEtReprend`, `unTropLongSansCourantReveille` ; patient jamais réveillé : départ du médecin, table cassée, déconnexion, serveur qui oublie ; sources restaurées (aucune marque restante) |

Règles tenues : le serveur revérifie tout à la réponse du patient ; une réponse sans proposition ne fait rien ; la suite des
instruments ne part qu'au médecin (Q1) ; le patient ne meurt jamais (la perte passe par la source du saignement de la partie,
qui respecte le plancher) ; une coupure suspend ; médecin absent 30 s, table disparue, patient parti ou 300 s sans courant :
réveil et abandon ; un patient marqué que le serveur n'opère plus est réveillé à la connexion et toutes les secondes.

Décisions prises seul : un blessé à terre placé sur la table est **relevé** par le médecin (accroupi, main vide) puis endormi sans
consentement ; l'opération **referme** la fracture ouverte, qui reste une fracture à plâtrer (tâche 0) ; « partie la plus
touchée » = la plus basse en proportion parmi celles qui peuvent encore perdre ; un instrument compte selon sa propreté
d'avant le geste, puis sort sale, réussi ou non ; d'une pile, un seul exemplaire est sali ; sur la table, un objet en main ne
couche plus personne ; le stéthoscope montrait déjà l'effet « Anesthésié » parmi les effets : aucun format changé, un essai
l'affirme ; la proposition expire au même délai que l'abandon.

Limites : aucun essai sur un vrai client (écrans : tâche 10) ; l'arrêt du serveur est simulé par `OperationService.reset()` ;
les délais de 30 s et 300 s sont raccourcis dans les essais (`OperationService.useTimeouts`) et leurs valeurs par défaut ne
sont pas jouées en temps réel ; les essais ont été écrits après le service (rouge obtenu en le débranchant, puis par mutations).
Wiki restant (tâche 13) : s'allonger sur la table, machine d'anesthésie (médecin, à 3 blocs, alimentée), consentement, placer un
blessé à terre, les trois opérations et leur suite d'instruments (selon Q1, ne pas la donner au patient), mauvais instrument,
instruments sales, coupure et réveil, messages, les six réglages, ligne « Opération » au dossier.


## Tâche 10 : les opérations, côté client (12/12/2026)

**Code** : `hospital/client/` : `OperationLayout` (pur), `OperationScreen` (fiche du médecin), `ConsentScreen`,
`AnesthesiaOverlay` (écran noir sous le chat, silhouette de First Aid coupée, F1 sans effet), `OperationPaint`,
`OperationClient` (ouvre les écrans, oublie tout à la déconnexion). Six noms d'instruments d'Hospitals et le marteau
ajoutés en français aux langues du mod (Hospitals n'a que l'anglais ; son jar n'est pas modifié).

| Preuve | Résultat |
|---|---|
| JUnit `OperationLayoutTest` (4) : textes français, 320 x 240 et 640 x 360, aucune ligne coupée, sans chevauchement | rouge vu (4 sur 4 avec des souches), vert 4/4 |
| Vrai client (`-PwithPack -PsoinShots -PsoinShotsOperation`), 16 images regardées, bilan « TOUT PASSE » | fiche au début, étape faite (barre d'action puis fiche), mauvais instrument, sans courant, consentement, écran noir, réveil ; 1280 x 720 et interface 320 x 240, chat plein. La proposition revient si un autre écran la remplace, Échap refuse, F1 ne lève pas l'écran noir |

Le client joue d'abord le médecin (vrais clics sur la machine et la table, patient d'essai qui accepte par le vrai paquet),
puis le patient (médecin d'essai côté serveur, clic sur « Accepter » par `mouseClicked`).

Limites : un seul vrai client (le parcours à deux clients reste à jouer en fin de lot) ; la fiche « sans courant » est
rouverte par le code (la machine sans courant ne répond pas) ; la fermeture à la déconnexion n'est pas jouée.
Wiki restant (tâche 13) : la fiche du médecin, la proposition (Accepter, Refuser, Échap refuse), l'écran noir.

## Tâche 11 : essais réels (12/12/2026)

Trois parcours ajoutés (contenu de développement, jamais empaqueté) :

- un client, `runClient -PwithPack -PsoinShotsHopital` (`HopitalScene`, `HopitalVisuels`) : coffret câblé par un vrai fil
  depuis une source, vrais blocs d'Hospitals, radiographie, négatoscope allumé puis coupé, table, anesthésie, opération
  complète, convalescence, autoclave rempli par un vrai tuyau de Create (pompe, moteur, réservoir), centrifugeuse lancée
  d'un vrai clic sur « Lancer » ;
- deux clients, `deux-clients.ps1 -Mode duo-hopital -AvecPack` : B (médecin) radiographie A, affiche le cliché, propose
  l'opération, A accepte d'un clic, écran noir chez A et fiche chez B, courant coupé en pleine opération puis rétabli,
  A (citoyen) refusé sur la centrifugeuse ; chaque attente se fait par drapeau ;
- E2E sur serveur dédié avec le pack, étape `HOPITAL` (`E2eHopital`, `E2eHopitalServeur`), relance comprise.

| Preuve | Résultat |
|---|---|
| Un client (`12-221915`) | « TOUT PASSE », 16 images, 0 alerte |
| Banc `duo-hopital` (`12-235513`, après le correctif) | A « TOUT PASSE » (35 pas), B « TOUT PASSE » (49 pas), 7 images de chaque côté, une seule « suspendue » puis une seule « reprend », 0 alerte |
| Banc `duo-aterre` (`12-232417`) | « TOUT PASSE » des deux côtés ; pas ajouté `da-b-pose-a` : l'autre client voit la pose du joueur à terre |
| Bancs `duo-soins` (`12-233159`) et `duo` (`12-233821`) | « TOUT PASSE » des deux côtés |
| GameTests avec le pack (`12-231134`) | 2 040 sur 2 040, dont `uneAlimentationQuiTremblePrevientUneSeuleFois` |
| E2E, étape seule puis relance (`12-225440`) | « TOUT PASSE » aux deux |
| E2E, passage complet puis relance (`13-000541`, monde `e2e-m5-complet`, avec le pack) | premier passage 748 PASS, 0 FAIL ; relance 197 PASS, 0 FAIL ; « TOUT PASSE » aux deux |

### Défaut du mod trouvé et corrigé

À la coupure, le fil finit de se vider par à-coups : le médecin recevait trois fois « suspendue » puis « reprend » en une
seconde (banc `12-230209`), et une source trop faible aurait fait de même sans fin. La suspension reste immédiate ; la
reprise attend désormais une seconde de courant d'affilée (`AnesthesiaRules.RESUME_TICKS`), et aucun instrument ne compte
tant que l'opération est suspendue. JUnit `unCourantQuiTrembleNeFaitPasReprendre` : rouge (40 bascules), puis vert.

### Ce qui n'était pas prouvé et l'est maintenant

- Le second client voit le patient allongé sur la table et le cliché allumé au négatoscope (images `dh02` et `dh03` de B).
- La pose « à terre » est vue par les autres joueurs (la remarque de la tâche 3 n'était pas un défaut).
- Le vrai clic sur « Lancer » démarre la centrifugeuse.

### Non prouvé

- Le son, et l'éclair de la radiographie : jamais entendu ni vu sur une image.
- La relance du serveur en pleine opération (le réveil du patient est essayé par les GameTests, pas par une vraie relance).
- La fermeture des écrans à la déconnexion.
- Les délais d'abandon de 30 s et 300 s à leur vraie durée.
- Les bancs ont tourné pendant que Killian jouait pour une partie d'entre eux : aucune mesure de performance n'en est tirée.

### Constats sur l'outillage

- `deux-clients.ps1` : si le serveur ne répond pas en 6 minutes (machine chargée), le verrou est rendu mais le serveur
  reste lancé ; il a fallu l'arrêter à la main (`12-220606`). Non corrigé ici.
- Machine chargée : un tick de 60 s a fait arrêter le serveur par sa sentinelle (`12-215319`). La copie de travail de cet
  essai a `max-tick-time=-1` et des distances d'affichage à 6 (fichiers non versionnés).

Wiki restant (tâche 13) : après une coupure, l'opération reprend une seconde après le retour du courant.

## Tâche 12 : revue critique (13/12/2026)

Détail dans [revue-m5.md](revue-m5.md) : les défauts trouvés (double geste d'un seul clic, contenu doublé ou jeté quand
une station change de coffret, stérilisation à l'établi, centrifugeuse sur la seule veille, nom en bannière d'un joueur
allongé, cliché qui perd son côté et montre le nom de compte, gestes muets, titres en anglais, endormissement sans fin),
leurs essais, les choix faits seul et ce qui reste. GameTests sans et avec le pack : 2 059 sur 2 059.

## Tâche 13 : passes finales (13/12/2026)

**Inventaire sous anesthésie** (question de la revue) : fermé, client et serveur (commit `9fe0d2ba`, détail dans
[revue-m5.md](revue-m5.md)).

| Passe | Heure | Résultat |
| --- | --- | --- |
| JUnit complet, `test --rerun` | 03:57 | `> Task :test` rejoué, 2 709 tests, 0 échec, 0 erreur, 0 ignoré |
| GameTests, garde serveur neutralisée (mutation) | 04:16 à 04:24 | 3 échecs, les 3 essais neufs d'anesthésie, et eux seuls |
| GameTests sans le pack | 04:24 à 04:30 | 2 062 sur 2 062 |
| GameTests avec le pack (`-PwithPack`) | 04:30 à 04:39 | 2 062 sur 2 062 |
| Deux vrais clients, `duo` (`13-070616`) | 07:06 à 07:19 | a : « TOUT PASSE », 42 images, 228 pas ; b : « TOUT PASSE », 21 images, 133 pas |
| Deux vrais clients, `duo-soins` avec le pack (`13-071950`) | 07:19 à 07:25 | a : « TOUT PASSE », 6 images, 28 pas ; b : « TOUT PASSE », 2 images, 19 pas |
| Deux vrais clients, `duo-aterre` avec le pack (`13-072540`) | 07:25 à 07:29 | a : « TOUT PASSE », 2 images, 15 pas ; b : « TOUT PASSE », 3 images, 17 pas |
| Deux vrais clients, `duo-hopital` en entier, avec le pack (`13-105319`) | 10:53 à 10:57 | a : « TOUT PASSE », 7 images, 43 pas ; b : « TOUT PASSE », 7 images, 49 pas ; dont les pas neufs : E ouvre éveillé, puis endormi E, Q, F, écran forcé et clic de jet sans effet (3 diamants gardés) |
| E2E complet puis relance, serveur dédié avec le pack (monde `e2e-m5-final4`) | 11:59 à 12:37 | premier passage 753 PASS, 0 FAIL ; relance 197 PASS, 0 FAIL ; « TOUT PASSE » aux deux |

### Passages E2E en échec avant celui-là (aucun défaut du mod)

| Passage | Échec | Cause et suite |
| --- | --- | --- |
| 07:57 | exception « mc.player null » à 32 minutes | mon lanceur coupait `runServer` à 1 900 s ; délai porté à 3 600 s |
| 09:31 | relance : un salaire de maire (1) non attendu | l'étape E2E « Appli Mairie » (lot M4) nommait Dev maire, taux actif, après la note du temps de paie ; `E2eMairie` met le taux à zéro le temps de ce pas (753 puis 195 PASS au passage suivant : l'échec a disparu) |
| 11:02 | relance : centrifugeuse à 150 ticks pour 149 notés | au démarrage les charges ne sont pas encore déclarées : le reste de la réserve du coffret alimente un tick de plus (retard d'un tick voulu). `E2eHopital` borne la relance à p ou p+1, exige le coffret sans courant, et compare deux réponses distinctes avant de dire le traitement figé. Au passage final : 150 notés, 151 relus |

### Non prouvé par ces passes

- L'inventaire fermé sous anesthésie : le rouge côté client n'a pas été vu sur un vrai client (rouge vu au JUnit et, côté
  serveur, aux GameTests) ; non essayés : paquets de recette du livre et de case créative, gestes de l'écran de santé
  First Aid.
- Le son et l'éclair de la radiographie ; les délais d'abandon à leur vraie durée ; aucune mesure de performance.

## Synthèse du lot (13/12/2026)

Contenu livré : coffret électrique médical, 8 blocs d'Hospitals branchés, radiographie, cliché et négatoscope, table
d'opération et anesthésie, trois opérations, instruments sales ou stériles, autoclave, centrifugeuse (et réfrigérée) et
purificateur alimentés. **Aucun jar**, ni pack ni launcher touchés.

| Preuve | Dernier compte |
| --- | --- |
| JUnit complet (`--rerun`) | 2 709, 0 échec |
| GameTests sans puis avec le pack | 2 062 sur 2 062 aux deux |
| Deux vrais clients | `duo-hopital` 43 et 49 pas, `duo` 228 et 133, `duo-soins` 28 et 19, `duo-aterre` 15 et 17 : « TOUT PASSE » |
| E2E sur serveur dédié avec le pack, puis relance | 753 et 197 PASS, 0 FAIL |
| Mutations | vues rouges tâche par tâche (tableaux ci-dessus) ; inventaire sous anesthésie : 3 essais neufs, seuls rouges |
| Captures en jeu | essais des tâches 3 à 11 et revue (regardées), puis les captures neuves du wiki (ci-dessous) |

**Choix et réponses de Killian** (09/12) : centrifugeuse et purificateur au médecin, autoclave libre ; la fiche montre
l'ordre des instruments ; la radiographie ne coûte que du courant ; la réfrigérée va 30 % plus vite. Les décisions prises
seul sont dans chaque tâche et dans [la revue](revue-m5.md).

**Étapes du plan** cochées en bloc à la fin du lot ; les écarts sont ceux listés ici (pas de vidéo pour la revue, des
séries d'images ; images neuves de la revue en 1280 x 720 seulement).

### Non prouvé et limites

- **Pack complet sur le mini PC** jamais lancé ; **aucun jar** exporté.
- **Performances** : aucune mesure. Le négatoscope vu de loin n'a pas été mesuré sur une machine faible.
- **Valeurs de départ** (portées, durées, consommations, coût d'une erreur, risques) jamais équilibrées en partie.
- **Séquences d'instruments** des opérations « fracture ouverte » et « infection grave » : inventées, en données.
- **Mac** : jamais essayé.
- Son et éclair de la radiographie : paquets prouvés, jamais entendus ni vus.
- Relance du serveur en pleine opération : simulée par `OperationService.reset()`, pas jouée.
- Fermeture des écrans à la déconnexion : non jouée.
- Délais d'abandon de 30 s et 300 s : jamais vécus à leur vraie durée (raccourcis dans les essais).
- Inventaire fermé sous anesthésie : le rouge côté client n'a pas été vu sur un vrai client ; paquets de recette du livre,
  case créative et écran de santé de First Aid non essayés.
- `duo-hopital` : le parcours en entier a été rejoué à 10:53 ; il demande environ 11 Go libres.
- Autoclave : le tuyau de Create n'est posé en vrai qu'à l'essai à un client (tâche 11), pas aux GameTests.
- Coffret en panne : pas de série d'images neuve depuis la tâche 1.
- `tools/minecraft/deux-clients.ps1` laisse le serveur lancé s'il ne répond pas en 6 minutes (non corrigé).
- Purificateur : la seringue « au hasard » vient du tag `hospitals:syringes` d'Hospitals, qui contient aussi
  `syringe_blood_mixed` : une fois sur neuf on reçoit deux seringues encore mélangées (vu à la relecture du wiki, non
  corrigé ; le wiki le dit).

## Tâche 13 : wiki (13/12/2026)

`wiki/data/medecin.json` : sept articles « L'hôpital » (coffret, radiographie et négatoscope, opérer, sur la table,
autoclave, centrifugeuse et purificateur, blocs d'Hospitals), les entrées « Prévu » du M5 retirées, articles du métier,
de l'infection et des fractures retouchés ; `electricite.json` : coffret et autoclave parmi les machines à entretenir.
26 captures neuves (`ScenesMedecinHopital`, `--username=Robin`), deux passes de l'atelier sans échec. `check_wiki` sans
erreur, `shoot_wiki` 243 pages sans défaut (interactif : 5 sans défaut), images regardées à 1280 et 390 px. Relecture
par un second agent en lecture seule : 6 erreurs et 2 approximations, corrigées avant publication.

Vu à la relecture, non corrigé dans le mod : la clé « Vous ne pouvez pas vous opérer vous-même. » ne peut pas
s'afficher (le médecin est écarté de la recherche du patient avant, `OperationService.offer`).
