package dev.oneforallsurvival.dev;

import dev.oneforallsurvival.hospital.HospitalConfig;
import dev.oneforallsurvival.hospital.HospitalRegistry;
import dev.oneforallsurvival.hospital.power.CabinetBlockEntity;
import dev.oneforallsurvival.hospital.xray.ClicheData;
import dev.oneforallsurvival.hospital.xray.ClicheItem;
import dev.oneforallsurvival.hospital.xray.XrayRules;
import dev.oneforallsurvival.hospital.xray.XrayRules.Kind;
import dev.oneforallsurvival.hospital.xray.XrayRules.Mark;
import dev.oneforallsurvival.hospital.xray.XrayService;
import dev.oneforallsurvival.identity.IdentityRegistry;
import dev.oneforallsurvival.machine.MachineState;
import dev.oneforallsurvival.medical.BodyWounds;
import dev.oneforallsurvival.medical.CareItem;
import dev.oneforallsurvival.medical.CareItems;
import dev.oneforallsurvival.medical.DownedService;
import dev.oneforallsurvival.medical.FractureRules;
import dev.oneforallsurvival.medical.FractureService;
import dev.oneforallsurvival.medical.MedicalRegistry;
import dev.oneforallsurvival.medical.record.MedicalRecords;
import dev.oneforallsurvival.medical.record.RecordKind;
import dev.oneforallsurvival.medical.record.RecordLine;
import dev.oneforallsurvival.role.RoleBook;
import ichttt.mods.firstaid.api.enums.EnumPlayerPart;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.AfterBatch;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.DirectionProperty;
import net.minecraft.world.level.block.state.properties.Property;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;
import net.minecraftforge.registries.ForgeRegistries;

/**
 * La radiographie (lot M5, tâche 4) : le médecin clique la machine, le patient debout devant le support ne bouge plus
 * pendant la pose, la machine ne consomme que pendant la pose, le cliché marque les fractures cachées comprises, le
 * dossier s'enrichit, les fractures cachées sont révélées. Chaque essai a son lot (le rayon du coffret dépasse l'espace
 * d'un gabarit). La machine et le support sont ceux d'Hospitals quand le pack est là, des blocs d'essai du tag
 * {@code test_stations} sinon.
 */
@GameTestHolder("oneforallsurvival")
@PrefixGameTestTemplate(false)
public final class RadiographieGameTests {

    static final String LOT_NOMINAL = "hopital_radio_nominal";
    static final String LOT_BOUGE = "hopital_radio_bouge";
    static final String LOT_CITOYEN = "hopital_radio_citoyen";
    static final String LOT_COURANT = "hopital_radio_courant";
    static final String LOT_CACHEE = "hopital_radio_cachee";
    static final String LOT_DOSSIER = "hopital_radio_dossier";
    static final String LOT_PLACE = "hopital_radio_place";
    static final String LOT_IDENTITE = "hopital_radio_identite";

    private static final BlockPos C = new BlockPos(2, 1, 2);
    private static final BlockPos M = new BlockPos(4, 1, 2);
    /** Le support, qui regarde le nord : le patient se tient en (4,5 ; 1 ; 4,5). */
    private static final BlockPos S = new BlockPos(4, 1, 5);
    private static final Vec3 DEVANT = new Vec3(4.5, 1, 4.5);
    private static final Vec3 DERRIERE = new Vec3(4.5, 1, 6.5);
    private static final Vec3 AU_COIN = new Vec3(2.5, 1, 5.5);

    private RadiographieGameTests() {}

    // --- outils ---

    static void ranger(ServerLevel level) {
        XrayService.reset();
        StationsGameTests.ranger(level);
    }

    @AfterBatch(batch = LOT_NOMINAL)
    public static void apresNominal(ServerLevel level) {
        ranger(level);
    }

    @AfterBatch(batch = LOT_BOUGE)
    public static void apresBouge(ServerLevel level) {
        ranger(level);
    }

    @AfterBatch(batch = LOT_CITOYEN)
    public static void apresCitoyen(ServerLevel level) {
        ranger(level);
    }

    @AfterBatch(batch = LOT_COURANT)
    public static void apresCourant(ServerLevel level) {
        ranger(level);
    }

    @AfterBatch(batch = LOT_CACHEE)
    public static void apresCachee(ServerLevel level) {
        ranger(level);
    }

    @AfterBatch(batch = LOT_DOSSIER)
    public static void apresDossier(ServerLevel level) {
        ranger(level);
    }

    @AfterBatch(batch = LOT_PLACE)
    public static void apresPlace(ServerLevel level) {
        ranger(level);
    }

    @AfterBatch(batch = LOT_IDENTITE)
    public static void apresIdentite(ServerLevel level) {
        ranger(level);
    }

    /** La machine d'Hospitals quand le pack est là, un bloc d'essai du tag {@code test_stations} sinon. */
    static Block machine() {
        Block vraie = ForgeRegistries.BLOCKS.getValue(new ResourceLocation("hospitals", "x_ray_machine"));
        return vraie != null && vraie != Blocks.AIR ? vraie : Blocks.AMETHYST_BLOCK;
    }

    static Block support() {
        Block vraie = ForgeRegistries.BLOCKS.getValue(new ResourceLocation("hospitals", "xray_bucky_stand"));
        return vraie != null && vraie != Blocks.AIR ? vraie : Blocks.RAW_GOLD_BLOCK;
    }

    /** Le bloc avec sa propriété {@code facing}, si elle existe (les blocs d'essai n'en ont pas : le nord). */
    static BlockState regardant(Block bloc, Direction direction) {
        BlockState etat = bloc.defaultBlockState();
        for (Property<?> propriete : etat.getProperties()) {
            if (propriete instanceof DirectionProperty d && d.getName().equals("facing")
                    && d.getPossibleValues().contains(direction)) {
                return etat.setValue(d, direction);
            }
        }
        return etat;
    }

    /** Le coffret, la machine et le support, posés ; le courant plein sauf demande contraire. */
    static CabinetBlockEntity salle(GameTestHelper helper, boolean alimente) {
        XrayService.bindMachine();
        CabinetBlockEntity coffret = StationsGameTests.poserCoffret(helper, C, alimente);
        helper.setBlock(M, regardant(machine(), Direction.SOUTH));
        helper.setBlock(S, regardant(support(), Direction.NORTH));
        return coffret;
    }

    static void salleEnMarche(GameTestHelper helper, CabinetBlockEntity coffret) {
        helper.assertTrue(coffret.state() == MachineState.RUNNING && StationsGameTests.dansLaSalle(helper, coffret, M),
                "coffret en marche avec la machine : " + coffret.state() + " salle " + coffret.room());
    }

    static JoueurDeTest medecin(SoinsGameTests.Scene s, String nom) {
        return StationsGameTests.joueur(s, nom, RoleBook.DOCTOR_ROLE_ID, new Vec3(2.5, 1, 4.5));
    }

    static JoueurDeTest patient(SoinsGameTests.Scene s, String nom, Vec3 place) {
        return StationsGameTests.joueur(s, nom, RoleBook.DEFAULT_ROLE_ID, place);
    }

    static int cliches(ServerPlayer joueur) {
        int total = 0;
        for (ItemStack pile : joueur.getInventory().items) {
            if (pile.is(HospitalRegistry.CLICHE.get())) {
                total += pile.getCount();
            }
        }
        return total;
    }

    static ItemStack cliche(ServerPlayer joueur) {
        for (ItemStack pile : joueur.getInventory().items) {
            if (pile.is(HospitalRegistry.CLICHE.get())) {
                return pile;
            }
        }
        return ItemStack.EMPTY;
    }

    static List<RecordLine> lignes(ServerPlayer patient, RecordKind genre) {
        return MedicalRecords.get(patient.server).lines(patient.getUUID()).stream().filter(l -> l.kind() == genre).toList();
    }

    private static void cliquer(GameTestHelper helper, JoueurDeTest j) {
        StationsGameTests.clic(helper, j, M, ItemStack.EMPTY, false);
    }

    private static boolean enPose(GameTestHelper helper) {
        return XrayService.isPosing(helper.getLevel(), helper.absolutePos(M));
    }

    // --- les essais ---

    /** Le geste complet : clic, pose, cliché au médecin, consommation seulement pendant la pose. */
    @GameTest(template = "test/plancher", batch = LOT_NOMINAL, timeoutTicks = 400)
    public static void leMedecinRadiographieUnPatientDevantLeSupport(GameTestHelper helper) {
        SoinsGameTests.Scene scene = new SoinsGameTests.Scene(helper);
        CabinetBlockEntity coffret = salle(helper, true);
        JoueurDeTest med = medecin(scene, "RadMed");
        JoueurDeTest pat = patient(scene, "RadPat", DEVANT);
        FractureGameTests.poser(pat.joueur(), EnumPlayerPart.LEFT_LEG, 0);
        int veille = HospitalConfig.cabinetStandby();
        int[] avant = new int[1];
        helper.startSequence()
                .thenWaitUntil(() -> salleEnMarche(helper, coffret))
                .thenExecute(() -> {
                    med.clesRecues();
                    pat.clesRecues();
                    cliquer(helper, med);
                    helper.assertTrue(enPose(helper), "la pose a commencé");
                    helper.assertTrue(cliches(med.joueur()) == 0, "pas encore de cliché");
                    helper.assertTrue(pat.clesRecues().contains("message.oneforallsurvival.xray.hold_still"),
                            "le patient lit « Ne bougez plus »");
                })
                .thenExecuteAfter(10, () -> avant[0] = coffret.energy().getEnergyStored())
                .thenExecuteAfter(10, () -> helper.assertTrue(
                        avant[0] - coffret.energy().getEnergyStored() == (veille + HospitalConfig.xrayLoad()) * 10,
                        "pendant la pose : veille + charge, sur 10 ticks : " + avant[0] + " puis "
                                + coffret.energy().getEnergyStored()))
                .thenWaitUntil(() -> helper.assertTrue(!enPose(helper), "la pose doit finir"))
                .thenExecute(() -> {
                    helper.assertTrue(cliches(med.joueur()) == 1, "un cliché au médecin : " + cliches(med.joueur()));
                    ClicheData data = ClicheData.of(cliche(med.joueur())).orElse(null);
                    helper.assertTrue(data != null
                            && data.marks().equals(List.of(new Mark("left_leg", Kind.FRACTURE, false))),
                            "le cliché marque la jambe gauche : " + data);
                    helper.assertTrue(cliche(med.joueur()).getCount() == 1, "pile de 1");
                    helper.assertTrue(med.clesRecues().contains("message.oneforallsurvival.xray.done"),
                            "le médecin est prévenu");
                })
                .thenExecuteAfter(5, () -> avant[0] = coffret.energy().getEnergyStored())
                .thenExecuteAfter(10, () -> helper.assertTrue(
                        avant[0] - coffret.energy().getEnergyStored() == veille * 10,
                        "après la pose : la veille seule : " + avant[0] + " puis " + coffret.energy().getEnergyStored()))
                .thenSucceed();
    }

    /** Un patient qui s'éloigne : aucun cliché, aucun FE de plus, la fracture cachée le reste. */
    @GameTest(template = "test/plancher", batch = LOT_BOUGE, timeoutTicks = 300)
    public static void lePatientQuiBougeInterrompt(GameTestHelper helper) {
        SoinsGameTests.Scene scene = new SoinsGameTests.Scene(helper);
        CabinetBlockEntity coffret = salle(helper, true);
        JoueurDeTest med = medecin(scene, "BougeMed");
        JoueurDeTest pat = patient(scene, "BougePat", DEVANT);
        FractureGameTests.poser(pat.joueur(), EnumPlayerPart.RIGHT_ARM, FractureRules.HIDDEN);
        int veille = HospitalConfig.cabinetStandby();
        int[] avant = new int[1];
        helper.startSequence()
                .thenWaitUntil(() -> salleEnMarche(helper, coffret))
                .thenExecute(() -> {
                    med.clesRecues();
                    cliquer(helper, med);
                    helper.assertTrue(enPose(helper), "la pose a commencé");
                })
                .thenExecuteAfter(15, () -> {
                    helper.assertTrue(enPose(helper), "toujours en pose");
                    Vec3 loin = helper.absoluteVec(new Vec3(6.5, 1, 6.5));
                    pat.joueur().teleportTo(loin.x, loin.y, loin.z);
                })
                .thenExecuteAfter(3, () -> {
                    helper.assertTrue(!enPose(helper), "la pose est interrompue");
                    helper.assertTrue(med.clesRecues().contains("message.oneforallsurvival.xray.interrupted.patient"),
                            "le médecin est prévenu");
                })
                .thenExecuteAfter(5, () -> avant[0] = coffret.energy().getEnergyStored())
                .thenExecuteAfter(10, () -> helper.assertTrue(
                        avant[0] - coffret.energy().getEnergyStored() == veille * 10,
                        "aucun FE de plus que la veille : " + avant[0] + " puis " + coffret.energy().getEnergyStored()))
                .thenExecuteAfter(60, () -> {
                    helper.assertTrue(cliches(med.joueur()) == 0, "aucun cliché");
                    helper.assertTrue(lignes(pat.joueur(), RecordKind.XRAY).isEmpty(), "aucune ligne au dossier");
                    helper.assertTrue(FractureService.find(pat.joueur(), EnumPlayerPart.RIGHT_ARM)
                            .map(w -> (w.a() & FractureRules.HIDDEN) != 0).orElse(false),
                            "la fracture est restée cachée");
                })
                .thenSucceed();
    }

    /** Un citoyen est refusé avec un message, et le service lui-même le refuse. */
    @GameTest(template = "test/plancher", batch = LOT_CITOYEN, timeoutTicks = 200)
    public static void unCitoyenNeRadiographiePas(GameTestHelper helper) {
        SoinsGameTests.Scene scene = new SoinsGameTests.Scene(helper);
        CabinetBlockEntity coffret = salle(helper, true);
        JoueurDeTest citoyen = StationsGameTests.joueur(scene, "RadCit", RoleBook.DEFAULT_ROLE_ID, new Vec3(2.5, 1, 4.5));
        JoueurDeTest pat = patient(scene, "RadCitPat", DEVANT);
        helper.startSequence()
                .thenWaitUntil(() -> salleEnMarche(helper, coffret))
                .thenExecute(() -> {
                    citoyen.clesRecues();
                    cliquer(helper, citoyen);
                    helper.assertTrue(citoyen.clesRecues().contains("message.oneforallsurvival.hospital.doctor_only"),
                            "message « médecin seulement »");
                    helper.assertTrue(!enPose(helper), "aucune pose");
                    helper.assertTrue(XrayService.start(citoyen.joueur(), helper.absolutePos(M))
                            == XrayService.Result.NO_ROLE, "le service refuse aussi");
                    helper.assertTrue(!enPose(helper), "toujours aucune pose");
                    // témoin : le médecin, lui, peut
                    JoueurDeTest med = medecin(scene, "RadCitMed");
                    helper.assertTrue(XrayService.start(med.joueur(), helper.absolutePos(M))
                            == XrayService.Result.STARTED, "un médecin lance la pose (témoin)");
                    helper.assertTrue(pat.joueur().isAlive(), "le patient est là");
                })
                .thenSucceed();
    }

    /** Sans courant, rien ne part ; une coupure en pleine pose l'annule, sans cliché. */
    @GameTest(template = "test/plancher", batch = LOT_COURANT, timeoutTicks = 400)
    public static void sansCourantRien(GameTestHelper helper) {
        SoinsGameTests.Scene scene = new SoinsGameTests.Scene(helper);
        CabinetBlockEntity coffret = salle(helper, false);
        JoueurDeTest med = medecin(scene, "CourMed");
        JoueurDeTest pat = patient(scene, "CourPat", DEVANT);
        helper.startSequence()
                .thenWaitUntil(() -> helper.assertTrue(coffret.state() == MachineState.NO_POWER
                        && StationsGameTests.dansLaSalle(helper, coffret, M), "coffret sans courant avec la machine"))
                .thenExecute(() -> {
                    med.clesRecues();
                    cliquer(helper, med);
                    helper.assertTrue(med.clesRecues().contains("message.oneforallsurvival.hospital.no_power"),
                            "message sans courant");
                    helper.assertTrue(XrayService.start(med.joueur(), helper.absolutePos(M))
                            == XrayService.Result.NO_POWER, "le service refuse sans courant");
                    helper.assertTrue(!enPose(helper), "aucune pose");
                    for (int i = 0; i < 40; i++) {
                        coffret.energy().receiveEnergy(200, false);
                    }
                })
                .thenWaitUntil(() -> helper.assertTrue(coffret.state() == MachineState.RUNNING, "courant rendu"))
                .thenExecute(() -> {
                    cliquer(helper, med);
                    helper.assertTrue(enPose(helper), "avec le courant : la pose part");
                    med.clesRecues();
                    coffret.drainEnergy(Integer.MAX_VALUE);
                })
                .thenWaitUntil(() -> helper.assertTrue(!enPose(helper), "la coupure doit annuler la pose"))
                .thenExecute(() -> {
                    helper.assertTrue(med.clesRecues().contains("message.oneforallsurvival.xray.interrupted.power"),
                            "message de coupure");
                    helper.assertTrue(cliches(med.joueur()) == 0, "aucun cliché après une coupure");
                    helper.assertTrue(pat.joueur().isAlive(), "patient intact");
                })
                .thenSucceed();
    }

    /** Une fracture cachée est marquée sur le cliché, puis révélée au patient : le médecin peut la plâtrer. */
    @GameTest(template = "test/plancher", batch = LOT_CACHEE, timeoutTicks = 300)
    public static void leClicheMarqueUneFractureCachee(GameTestHelper helper) {
        SoinsGameTests.Scene scene = new SoinsGameTests.Scene(helper);
        CabinetBlockEntity coffret = salle(helper, true);
        JoueurDeTest med = medecin(scene, "CacheeMed");
        JoueurDeTest pat = patient(scene, "CacheePat", DEVANT);
        FractureGameTests.poser(pat.joueur(), EnumPlayerPart.LEFT_ARM, FractureRules.HIDDEN);
        FractureGameTests.poser(pat.joueur(), EnumPlayerPart.RIGHT_LEG, FractureRules.OPEN);
        CareItem platre = CareItems.get(new ItemStack(MedicalRegistry.MEDICAL_CAST.get())).orElse(null);
        helper.startSequence()
                .thenWaitUntil(() -> salleEnMarche(helper, coffret))
                .thenExecute(() -> {
                    helper.assertTrue(platre != null, "le plâtre médical est un objet de soin");
                    helper.assertTrue(FractureService.would(pat.joueur(), EnumPlayerPart.LEFT_ARM, platre)
                            == FractureService.Bone.HIDDEN, "avant : le plâtre refuse la fracture cachée");
                    pat.clesRecues();
                    cliquer(helper, med);
                })
                .thenWaitUntil(() -> helper.assertTrue(cliches(med.joueur()) == 1, "le cliché doit arriver"))
                .thenExecute(() -> {
                    ClicheData data = ClicheData.of(cliche(med.joueur())).orElse(null);
                    helper.assertTrue(data != null && data.marks().equals(List.of(
                            new Mark("left_arm", Kind.FRACTURE, true),
                            new Mark("right_leg", Kind.OPEN_FRACTURE, false))), "marques : " + data);
                    helper.assertTrue(FractureService.find(pat.joueur(), EnumPlayerPart.LEFT_ARM)
                            .map(FractureService::isVisible).orElse(false), "la fracture cachée est révélée au patient");
                    helper.assertTrue(FractureService.would(pat.joueur(), EnumPlayerPart.LEFT_ARM, platre)
                            == FractureService.Bone.CAST, "après : le médecin peut plâtrer");
                    helper.assertTrue(pat.clesRecues().contains("message.oneforallsurvival.fracture.revealed"),
                            "le patient est prévenu");
                    List<Component> infobulle = ClicheItem.lines(data);
                    helper.assertTrue(infobulle.size() == 4, "nom, date, deux marques : " + infobulle);
                    helper.assertTrue(infobulle.stream().anyMatch(l -> l.getContents()
                            instanceof net.minecraft.network.chat.contents.TranslatableContents t
                            && t.getKey().endsWith(".hidden_fracture")), "l'infobulle dit la fracture cachée : " + infobulle);
                })
                .thenSucceed();
    }

    /** Le cliché ajoute une ligne signée au dossier ; sans fracture, la ligne le dit. */
    @GameTest(template = "test/plancher", batch = LOT_DOSSIER, timeoutTicks = 400)
    public static void leClicheAjouteUneLigneAuDossier(GameTestHelper helper) {
        SoinsGameTests.Scene scene = new SoinsGameTests.Scene(helper);
        CabinetBlockEntity coffret = salle(helper, true);
        JoueurDeTest med = medecin(scene, "DossMed");
        JoueurDeTest pat = patient(scene, "DossPat", DEVANT);
        FractureGameTests.poser(pat.joueur(), EnumPlayerPart.LEFT_FOOT, FractureRules.HIDDEN);
        helper.startSequence()
                .thenWaitUntil(() -> salleEnMarche(helper, coffret))
                .thenExecute(() -> cliquer(helper, med))
                .thenWaitUntil(() -> helper.assertTrue(cliches(med.joueur()) == 1, "premier cliché"))
                .thenExecute(() -> {
                    List<RecordLine> lignes = lignes(pat.joueur(), RecordKind.XRAY);
                    helper.assertTrue(lignes.size() == 1, "une ligne de radiographie : " + lignes);
                    RecordLine ligne = lignes.get(0);
                    helper.assertTrue(ligne.textKey().equals("record.oneforallsurvival.xray.marks")
                            && ligne.args().equals(List.of("1")) && ligne.author().equals(med.uuid()),
                            "ligne signée du médecin, une fracture : " + ligne);
                    helper.assertTrue(MedicalRecords.get(pat.joueur().server).lines(pat.uuid()).stream()
                            .anyMatch(l -> l.textKey().equals("record.oneforallsurvival.fracture.found")
                                    && l.args().equals(List.of("left_foot"))),
                            "la fracture révélée est constatée au dossier");
                    // le patient guéri de sa fracture, une seconde radiographie : « aucune fracture »
                    BodyWounds.clear(pat.joueur());
                    FractureGameTests.rafraichir(pat.joueur());
                    med.joueur().getInventory().clearContent();
                    cliquer(helper, med);
                })
                .thenWaitUntil(() -> helper.assertTrue(cliches(med.joueur()) == 1, "second cliché"))
                .thenExecute(() -> {
                    List<RecordLine> lignes = lignes(pat.joueur(), RecordKind.XRAY);
                    helper.assertTrue(lignes.size() == 2
                            && lignes.get(1).textKey().equals("record.oneforallsurvival.xray.none"),
                            "sans fracture : la ligne le dit : " + lignes);
                    helper.assertTrue(ClicheData.of(cliche(med.joueur())).map(d -> d.marks().isEmpty()).orElse(false),
                            "cliché sans marque");
                })
                .thenSucceed();
    }

    /** Qui n'est pas devant le support n'est jamais radiographié : derrière, au coin, à terre, le médecin lui-même. */
    @GameTest(template = "test/plancher", batch = LOT_PLACE, timeoutTicks = 200)
    public static void unPatientDeboutNonConsentantNEstPasRadiographieHorsDuSupport(GameTestHelper helper) {
        SoinsGameTests.Scene scene = new SoinsGameTests.Scene(helper);
        CabinetBlockEntity coffret = salle(helper, true);
        JoueurDeTest med = medecin(scene, "PlaceMed");
        JoueurDeTest pat = patient(scene, "PlacePat", DERRIERE);
        BlockPos machine = helper.absolutePos(M);
        helper.startSequence()
                .thenWaitUntil(() -> salleEnMarche(helper, coffret))
                .thenExecute(() -> {
                    helper.assertTrue(XrayService.start(med.joueur(), machine) == XrayService.Result.NO_PATIENT,
                            "derrière le support : personne");
                    Vec3 coin = helper.absoluteVec(AU_COIN);
                    pat.joueur().teleportTo(coin.x, coin.y, coin.z);
                    helper.assertTrue(XrayService.start(med.joueur(), machine) == XrayService.Result.NO_PATIENT,
                            "debout dans la salle, hors du support : personne");
                    Vec3 devant = helper.absoluteVec(DEVANT);
                    // le médecin lui-même devant le support, seul : personne (il ne se radiographie pas)
                    med.joueur().teleportTo(devant.x, devant.y, devant.z);
                    helper.assertTrue(XrayService.start(med.joueur(), machine) == XrayService.Result.NO_PATIENT,
                            "le médecin ne se radiographie pas lui-même");
                    // un patient à terre devant le support : exclu
                    pat.joueur().teleportTo(devant.x, devant.y, devant.z + 0.2);
                    DownedService.knockDown(pat.joueur(), null, pat.joueur().damageSources().generic());
                    helper.assertTrue(DownedService.isDowned(pat.joueur()), "départ : le patient est à terre");
                    helper.assertTrue(XrayService.start(med.joueur(), machine) == XrayService.Result.NO_PATIENT,
                            "un joueur à terre n'est pas radiographié");
                    helper.assertTrue(!enPose(helper), "aucune pose lancée");
                    // sans support à portée : NO_STAND
                    helper.setBlock(S, Blocks.AIR);
                    helper.assertTrue(XrayService.start(med.joueur(), machine) == XrayService.Result.NO_STAND,
                            "sans support : NO_STAND");
                    helper.assertTrue(XrayRules.standInReach(machine, machine.offset(0, 0, 6),
                            HospitalConfig.xrayStandRange()), "témoin de la portée : 6 blocs");
                })
                .thenSucceed();
    }

    /** Le cliché ne porte aucun identifiant ; masqué, le patient reste « Inconnu masqué » ; inventaire plein : à ses pieds. */
    @GameTest(template = "test/plancher", batch = LOT_IDENTITE, timeoutTicks = 300)
    public static void leClicheNePorteAucunIdentifiantLisible(GameTestHelper helper) {
        SoinsGameTests.Scene scene = new SoinsGameTests.Scene(helper);
        CabinetBlockEntity coffret = salle(helper, true);
        JoueurDeTest med = medecin(scene, "IdMed");
        JoueurDeTest pat = patient(scene, "IdPat", DEVANT);
        FractureGameTests.poser(pat.joueur(), EnumPlayerPart.LEFT_LEG, 0);
        pat.joueur().setItemSlot(EquipmentSlot.HEAD, new ItemStack(IdentityRegistry.CAGOULE.get()));
        for (int i = 0; i < med.joueur().getInventory().items.size(); i++) {
            med.joueur().getInventory().items.set(i, new ItemStack(Items.STONE, 64));
        }
        helper.startSequence()
                .thenWaitUntil(() -> salleEnMarche(helper, coffret))
                .thenExecute(() -> {
                    cliquer(helper, med);
                    // le clic a vidé la main : la case est reprise pour de bon, l'inventaire est plein
                    med.joueur().getInventory().items.set(med.joueur().getInventory().selected, new ItemStack(Items.STONE, 64));
                })
                .thenWaitUntil(() -> helper.assertTrue(!enPose(helper), "la pose doit finir"))
                .thenExecute(() -> {
                    helper.assertTrue(cliches(med.joueur()) == 0, "inventaire plein : rien dans l'inventaire");
                    ItemStack pile = ItemStack.EMPTY;
                    for (ItemEntity e : helper.getLevel().getEntitiesOfClass(ItemEntity.class,
                            new AABB(med.joueur().blockPosition()).inflate(4))) {
                        if (e.getItem().is(HospitalRegistry.CLICHE.get())) {
                            pile = e.getItem();
                        }
                    }
                    helper.assertTrue(!pile.isEmpty(), "le cliché est jeté aux pieds du médecin");
                    String nbt = String.valueOf(pile.getTag());
                    helper.assertTrue(!nbt.contains(pat.uuid().toString()) && !nbt.contains(med.uuid().toString())
                            && !nbt.contains(pat.joueur().getGameProfile().getName())
                            && !nbt.contains(med.joueur().getGameProfile().getName()),
                            "aucun identifiant ni nom : " + nbt);
                    helper.assertTrue(!nbt.contains("[I;"), "aucun tableau d'entiers (UUID) : " + nbt);
                    ClicheData data = ClicheData.of(pile).orElse(null);
                    helper.assertTrue(data != null && data.patientName().isEmpty(),
                            "patient masqué : nom vide : " + data);
                    List<String> lignes = ClicheItem.lines(data).stream().map(Component::getString).toList();
                    helper.assertTrue(lignes.stream().noneMatch(l -> l.contains(pat.joueur().getGameProfile().getName())),
                            "l'infobulle ne donne pas le nom : " + lignes);
                    helper.assertTrue(pile.getCount() == 1 && pile.getMaxStackSize() == 1, "un cliché, pile de 1");
                })
                .thenSucceed();
    }
}
