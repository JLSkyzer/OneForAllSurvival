package dev.oneforallsurvival.dev;

import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.CraftingContainer;
import net.minecraft.world.inventory.TransientCraftingContainer;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.crafting.RecipeType;
import net.minecraftforge.registries.ForgeRegistries;
import dev.oneforallsurvival.hospital.HospitalConfig;
import dev.oneforallsurvival.hospital.HospitalPackets;
import dev.oneforallsurvival.hospital.HospitalRegistry;
import dev.oneforallsurvival.hospital.power.CabinetBlockEntity;
import dev.oneforallsurvival.hospital.station.CentrifugeProcess;
import dev.oneforallsurvival.hospital.station.CentrifugeService;
import dev.oneforallsurvival.hospital.station.StationData;
import dev.oneforallsurvival.hospital.station.StationKind;
import dev.oneforallsurvival.hospital.power.PoweredRooms;
import dev.oneforallsurvival.hospital.sterile.AutoclaveBlockEntity;
import dev.oneforallsurvival.hospital.sterile.Sterility;
import dev.oneforallsurvival.hospital.surgery.OperationService;
import dev.oneforallsurvival.hospital.xray.ClicheData;
import dev.oneforallsurvival.hospital.xray.ClicheFrameEntity;
import dev.oneforallsurvival.food.FoodRegistry;
import dev.oneforallsurvival.machine.MachineState;
import dev.oneforallsurvival.nickname.NicknameService;
import dev.oneforallsurvival.role.RoleBook;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.AfterBatch;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.event.entity.player.PlayerEvent;
import net.minecraftforge.fluids.FluidStack;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;

/**
 * Revue critique du lot M5 (tâche 12) : un essai par défaut trouvé à la relecture, vu rouge avant sa correction.
 */
@GameTestHolder("oneforallsurvival")
@PrefixGameTestTemplate(false)
public final class RevueM5GameTests {

    static final String LOT_CLIC = "hopital_revue_double_clic";
    static final String LOT_TRANSFERT = "hopital_revue_transfert";
    static final String LOT_CADRE = "hopital_revue_cadre";
    static final String LOT_CHARGE = "hopital_revue_charge";
    static final String LOT_REPARATION = "hopital_revue_reparation";
    static final String LOT_SURNOM = "hopital_revue_surnom";
    static final String LOT_OUBLI = "hopital_revue_oubli";
    static final String LOT_MARQUE = "hopital_revue_marque";
    static final String LOT_AJOUT = "hopital_revue_ajout";

    private RevueM5GameTests() {}

    @AfterBatch(batch = LOT_CLIC)
    public static void apresClic(ServerLevel level) {
        OperationGameTests.ranger(level);
    }

    @AfterBatch(batch = LOT_TRANSFERT)
    public static void apresTransfert(ServerLevel level) {
        StationsGameTests.ranger(level);
    }

    @AfterBatch(batch = LOT_CADRE)
    public static void apresCadre(ServerLevel level) {
        SoinsGameTests.apres(level);
    }

    @AfterBatch(batch = LOT_CHARGE)
    public static void apresCharge(ServerLevel level) {
        StationsGameTests.ranger(level);
    }

    @AfterBatch(batch = LOT_SURNOM)
    public static void apresSurnom(ServerLevel level) {
        RadiographieGameTests.ranger(level);
    }

    @AfterBatch(batch = LOT_OUBLI)
    public static void apresOubli(ServerLevel level) {
        OperationGameTests.ranger(level);
    }

    @AfterBatch(batch = LOT_MARQUE)
    public static void apresMarque(ServerLevel level) {
        SoinsGameTests.apres(level);
    }

    @AfterBatch(batch = LOT_AJOUT)
    public static void apresAjout(ServerLevel level) {
        SoinsGameTests.apres(level);
    }

    /**
     * Un clic droit sur le patient ou sur un bloc quelconque envoie au serveur DEUX gestes (interaction, puis
     * « utiliser l'objet ») : l'instrument ne doit compter qu'une fois.
     */
    @GameTest(template = "test/plancher", batch = LOT_CLIC, timeoutTicks = 200)
    public static void unClicDeSourisNePresenteLInstrumentQuUneFois(GameTestHelper helper) {
        SoinsGameTests.Scene s = new SoinsGameTests.Scene(helper);
        OperationGameTests.types();
        CabinetBlockEntity coffret = OperationGameTests.salle(helper);
        JoueurDeTest med = OperationGameTests.medecin(s, "Chir", OperationGameTests.MEDECIN);
        JoueurDeTest pat = OperationGameTests.patient(s, "Opere");
        float[] vie = new float[1];
        helper.startSequence().thenExecuteAfter(5, () -> {
            OperationGameTests.salleEnMarche(helper, coffret);
            OperationGameTests.hemorragie(pat.joueur());
            OperationGameTests.commencer(helper, med, pat);
            vie[0] = OperationGameTests.vie(pat.joueur());
            ServerPlayer p = med.joueur();
            p.setItemInHand(InteractionHand.MAIN_HAND, OperationGameTests.instrument());
            med.gestesOperationRecus();
            p.interactOn(pat.joueur(), InteractionHand.MAIN_HAND);
            p.gameMode.useItem(p, p.serverLevel(), p.getMainHandItem(), InteractionHand.MAIN_HAND);
            int faits = OperationService.stepsDone(pat.uuid());
            int gestes = med.gestesOperationRecus().size();
            helper.assertTrue(faits == 1 && gestes == 1 && OperationGameTests.vie(pat.joueur()) >= vie[0],
                    "sur le patient, un seul geste : étapes " + faits + ", gestes " + gestes + ", vie " + vie[0] + " -> "
                            + OperationGameTests.vie(pat.joueur()));
        }).thenExecuteAfter(12, () -> {
            ServerPlayer p = med.joueur();
            p.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.STICK));
            BlockPos sol = helper.absolutePos(new BlockPos(3, 0, 4));
            p.gameMode.useItemOn(p, p.serverLevel(), p.getMainHandItem(), InteractionHand.MAIN_HAND,
                    new BlockHitResult(Vec3.atCenterOf(sol).add(0, 0.5, 0), Direction.UP, sol, false));
            p.gameMode.useItem(p, p.serverLevel(), p.getMainHandItem(), InteractionHand.MAIN_HAND);
            int faits = OperationService.stepsDone(pat.uuid());
            int gestes = med.gestesOperationRecus().size();
            helper.assertTrue(faits == 2 && gestes == 1, "sur un bloc, un seul geste : étapes " + faits + ", gestes "
                    + gestes);
        }).thenSucceed();
    }

    /** Un coffret plus proche reprend la station : son contenu le suit, rien ne tombe, rien n'est doublé. */
    @GameTest(template = "test/plancher", batch = LOT_TRANSFERT, timeoutTicks = 300)
    public static void unCoffretPlusProcheReprendLaStationEtSonContenu(GameTestHelper helper) {
        SoinsGameTests.Scene s = new SoinsGameTests.Scene(helper);
        CentrifugeService.bind();
        BlockPos c = new BlockPos(1, 1, 2);
        BlockPos station = new BlockPos(4, 1, 2);
        BlockPos proche = new BlockPos(5, 1, 2);
        CabinetBlockEntity loin = StationsGameTests.poserCoffret(helper, c, true);
        helper.setBlock(station, StationsGameTests.centrifugeuse());
        JoueurDeTest med = StationsGameTests.joueur(s, "Transf", RoleBook.DOCTOR_ROLE_ID, new Vec3(4.5, 1, 4.5));
        CabinetBlockEntity[] second = new CabinetBlockEntity[1];
        helper.startSequence()
                .thenWaitUntil(() -> helper.assertTrue(StationsGameTests.dansLaSalle(helper, loin, station)
                        && loin.state() == MachineState.RUNNING, "la station est au premier coffret"))
                .thenExecute(() -> {
                    StationsGameTests.remplir(helper, station, 3, 1);
                    helper.assertTrue(CentrifugeService.open(med.joueur(), helper.getLevel(), helper.absolutePos(station),
                            StationKind.CENTRIFUGE), "le menu s'ouvre");
                    helper.assertTrue(med.joueur().containerMenu != med.joueur().inventoryMenu, "menu ouvert");
                    second[0] = StationsGameTests.poserCoffret(helper, proche, true);
                })
                .thenWaitUntil(() -> helper.assertTrue(StationsGameTests.dansLaSalle(helper, second[0], station)
                        && !StationsGameTests.dansLaSalle(helper, loin, station), "le plus proche reprend la station"))
                .thenExecuteAfter(2, () -> {
                    int auSol = StationsGameTests.compter(helper, station, Items.GOLD_INGOT);
                    StationData data = PoweredRooms.stationData(helper.getLevel(), helper.absolutePos(station)).orElseThrow();
                    helper.assertTrue(auSol == 0 && data.get(0).is(Items.GOLD_INGOT) && data.get(0).getCount() == 3
                            && data.get(1).getCount() == 1, "le contenu suit la station : au sol " + auSol + ", "
                            + data.toTag());
                    helper.assertTrue(!loin.holdsStation(helper.absolutePos(station)), "l'ancien coffret l'oublie");
                    med.joueur().doTick();
                    helper.assertTrue(med.joueur().containerMenu == med.joueur().inventoryMenu,
                            "le menu de l'ancien coffret se ferme (sinon le contenu se double)");
                })
                .thenSucceed();
    }

    /** Le côté où regarde le cliché survit à la sauvegarde (rechargement du chunk, relance). */
    @GameTest(template = "test/plancher", batch = LOT_CADRE)
    public static void leClicheGardeSonCoteApresRechargement(GameTestHelper helper) {
        ClicheFrameEntity cadre = new ClicheFrameEntity(helper.getLevel(), helper.absolutePos(new BlockPos(3, 2, 3)),
                Direction.EAST, ClicheGameTests.cliche());
        CompoundTag tag = new CompoundTag();
        cadre.saveWithoutId(tag);
        ClicheFrameEntity relu = HospitalRegistry.CLICHE_FRAME.get().create(helper.getLevel());
        relu.load(tag);
        helper.assertTrue(relu.getDirection() == Direction.EAST, "direction relue : " + relu.getDirection());
        helper.assertTrue(ClicheData.of(relu.plate()).isPresent(), "le cliché relu garde son image");
        helper.succeed();
    }

    /** Réparer deux instruments usés à l'établi ne remplace pas l'autoclave : dès qu'un est sale, rien ne sort. */
    @GameTest(template = "test/plancher", batch = LOT_REPARATION)
    public static void uneReparationALEtabliNeSterilisePas(GameTestHelper helper) {
        Item outil = ForgeRegistries.ITEMS.getValue(new ResourceLocation("oneforallsurvival", "test_durable_instrument"));
        helper.assertTrue(repare(helper, new ItemStack(outil), new ItemStack(outil), 20),
                "deux instruments propres et usés se réparent toujours");
        ItemStack sale = new ItemStack(outil);
        Sterility.markDirty(sale);
        helper.assertTrue(Sterility.isDirty(sale), "l'instrument d'essai doit être dans le tag");
        helper.assertTrue(!repare(helper, sale, new ItemStack(outil), 20), "un sale et un propre ne se combinent pas");
        helper.assertTrue(!repare(helper, sale.copy(), sale.copy(), 20), "deux sales ne se combinent pas");
        helper.succeed();
    }

    /** Vrai si l'établi propose quelque chose pour ces deux instruments usés. */
    private static boolean repare(GameTestHelper helper, ItemStack a, ItemStack b, int usure) {
        CraftingContainer grille = new TransientCraftingContainer(new AbstractContainerMenu(null, 0) {
            @Override
            public ItemStack quickMoveStack(Player player, int slot) {
                return ItemStack.EMPTY;
            }

            @Override
            public boolean stillValid(Player player) {
                return false;
            }
        }, 2, 2);
        a.setDamageValue(usure);
        b.setDamageValue(usure);
        grille.setItem(0, a);
        grille.setItem(1, b);
        return helper.getLevel().getRecipeManager()
                .getRecipeFor(RecipeType.CRAFTING, grille, helper.getLevel()).isPresent();
    }

    /** La veille seule ne fait pas tourner la centrifugeuse : sans sa charge, elle attend. */
    @GameTest(template = "test/plancher", batch = LOT_CHARGE, timeoutTicks = 300)
    public static void laCentrifugeuseNAvancePasAvecLaSeuleVeille(GameTestHelper helper) {
        SoinsGameTests.Scene s = new SoinsGameTests.Scene(helper);
        BlockPos c = new BlockPos(2, 1, 2);
        BlockPos station = new BlockPos(4, 1, 2);
        CabinetBlockEntity coffret = StationsGameTests.poserCoffret(helper, c, true);
        helper.setBlock(station, StationsGameTests.centrifugeuse());
        boolean[] filet = new boolean[1];
        helper.onEachTick(() -> {
            if (filet[0]) {
                coffret.energy().receiveEnergy(HospitalConfig.cabinetStandby(), false);
            }
        });
        int[] depart = new int[1];
        helper.startSequence()
                .thenWaitUntil(() -> helper.assertTrue(StationsGameTests.dansLaSalle(helper, coffret, station)
                        && coffret.state() == MachineState.RUNNING, "la station est alimentée"))
                .thenExecute(() -> {
                    StationData data = PoweredRooms.stationData(helper.getLevel(), helper.absolutePos(station)).orElseThrow();
                    data.setProgress(0, 600);
                    data.setRunning(true);
                    coffret.stationChanged();
                })
                .thenExecuteAfter(10, () -> {
                    coffret.drainEnergy(coffret.energy().getEnergyStored());
                    filet[0] = true;
                })
                .thenExecuteAfter(4, () -> depart[0] = PoweredRooms
                        .stationData(helper.getLevel(), helper.absolutePos(station)).orElseThrow().progress())
                .thenExecuteAfter(60, () -> {
                    int apres = PoweredRooms.stationData(helper.getLevel(), helper.absolutePos(station)).orElseThrow()
                            .progress();
                    // L'énergie s'accumule et paie de temps en temps un tick entier, veille et traitement : jamais plus
                    // de progression que ce que l'énergie fournie paie.
                    int fourni = 60 * HospitalConfig.cabinetStandby();
                    int prix = HospitalConfig.cabinetStandby() + CentrifugeProcess.load(StationKind.CENTRIFUGE);
                    helper.assertTrue(apres - depart[0] <= fourni / prix + 1, "avec la seule veille, pas de progression "
                            + "gratuite : " + depart[0] + " -> " + apres + " (payable : " + fourni / prix + ")");
                    s.ranger();
                })
                .thenSucceed();
    }

    /** Le cliché porte le nom que le Tab montre (le surnom), pas le nom du compte. */
    @GameTest(template = "test/plancher", batch = LOT_SURNOM, timeoutTicks = 400)
    public static void leClichePorteLeSurnom(GameTestHelper helper) {
        SoinsGameTests.Scene s = new SoinsGameTests.Scene(helper);
        CabinetBlockEntity coffret = RadiographieGameTests.salle(helper, true);
        JoueurDeTest med = RadiographieGameTests.medecin(s, "RadMed");
        JoueurDeTest pat = RadiographieGameTests.patient(s, "RadPat", new Vec3(4.5, 1, 4.5));
        helper.startSequence()
                .thenWaitUntil(() -> RadiographieGameTests.salleEnMarche(helper, coffret))
                .thenExecute(() -> {
                    NicknameService.trySet(helper.getLevel().getServer(), pat.uuid(), "Capitaine", true);
                    StationsGameTests.clic(helper, med, new BlockPos(4, 1, 2), ItemStack.EMPTY, false);
                })
                .thenWaitUntil(() -> helper.assertTrue(RadiographieGameTests.cliches(med.joueur()) == 1, "un cliché"))
                .thenExecute(() -> {
                    ClicheData data = ClicheData.of(RadiographieGameTests.cliche(med.joueur())).orElseThrow();
                    NicknameService.reset(helper.getLevel().getServer(), pat.uuid());
                    helper.assertTrue(data.patientName().equals("Capitaine"), "nom au cliché : " + data.patientName());
                })
                .thenSucceed();
    }

    /** Un médecin qui reste à côté sans plus rien faire ne garde pas son patient endormi pour toujours. */
    @GameTest(template = "test/plancher", batch = LOT_OUBLI, timeoutTicks = 300)
    public static void unPatientEndormiSansGesteFinitParSeReveiller(GameTestHelper helper) {
        SoinsGameTests.Scene s = new SoinsGameTests.Scene(helper);
        OperationGameTests.types();
        CabinetBlockEntity coffret = OperationGameTests.salle(helper);
        JoueurDeTest med = OperationGameTests.medecin(s, "Chir", OperationGameTests.MEDECIN);
        JoueurDeTest pat = OperationGameTests.patient(s, "Opere");
        helper.startSequence().thenExecuteAfter(5, () -> {
            OperationGameTests.salleEnMarche(helper, coffret);
            OperationGameTests.hemorragie(pat.joueur());
            OperationService.useIdleTimeout(40);
            OperationGameTests.commencer(helper, med, pat);
        }).thenExecuteAfter(20, () -> {
            OperationGameTests.manier(helper, med, OperationGameTests.instrument());
        }).thenExecuteAfter(30, () -> {
            helper.assertTrue(OperationService.isPatient(pat.uuid()), "un geste remet le compte à zéro");
            pat.clesRecues();
        }).thenExecuteAfter(30, () -> {
            helper.assertTrue(!OperationService.isPatient(pat.uuid()), "réveillé après un long silence");
            helper.assertTrue(pat.clesRecues().contains(OperationGameTests.KEY + "abandoned.idle"),
                    "le patient sait pourquoi");
        }).thenSucceed();
    }

    /** Qui se met à suivre un joueur debout apprend qu'il n'est pas allongé (il a pu se relever hors de sa vue). */
    @GameTest(template = "test/plancher", batch = LOT_MARQUE)
    public static void quiSuitUnJoueurDeboutApprendQuIlNEstPasAllonge(GameTestHelper helper) {
        SoinsGameTests.Scene s = new SoinsGameTests.Scene(helper);
        JoueurDeTest voit = StationsGameTests.joueur(s, "Voit", RoleBook.DEFAULT_ROLE_ID, new Vec3(2.5, 1, 2.5));
        JoueurDeTest debout = StationsGameTests.joueur(s, "Debout", RoleBook.DEFAULT_ROLE_ID, new Vec3(4.5, 1, 4.5));
        voit.marquesAllongeRecues();
        MinecraftForge.EVENT_BUS.post(new PlayerEvent.StartTracking(voit.joueur(), debout.joueur()));
        java.util.List<HospitalPackets.LyingMark> marques = voit.marquesAllongeRecues();
        helper.assertTrue(marques.size() == 1 && !marques.get(0).lying() && marques.get(0).player().equals(debout.uuid()),
                "marque « debout » attendue : " + marques);
        s.ranger();
        helper.succeed();
    }

    /** Un instrument sale ajouté en fin de cycle ne sort pas stérile en un instant : le cycle repart. */
    @GameTest(template = "test/plancher", batch = LOT_AJOUT, setupTicks = 20, timeoutTicks = 1200)
    public static void unInstrumentAjouteEnCoursDeCycleRelanceLeCycle(GameTestHelper helper) {
        BlockPos pos = new BlockPos(3, 1, 3);
        helper.setBlock(pos, HospitalRegistry.AUTOCLAVE.get());
        AutoclaveBlockEntity be = (AutoclaveBlockEntity) helper.getBlockEntity(pos);
        ItemStack sale = SterilisationGameTests.instruments().get(0).copy();
        Sterility.markDirty(sale);
        be.inventory().setStackInSlot(0, sale.copy());
        be.waterTank().setFluid(new FluidStack(FoodRegistry.POTABLE_WATER.get(), 2000));
        helper.onEachTick(() -> be.energy().receiveEnergy(200, false));
        int cycle = HospitalConfig.autoclaveCycleTicks();
        helper.startSequence()
                .thenWaitUntil(() -> helper.assertTrue(be.progress() >= cycle - 5, "presque fini : " + be.progress()))
                .thenExecute(() -> be.inventory().setStackInSlot(1, sale.copy()))
                .thenExecuteAfter(20, () -> helper.assertTrue(Sterility.isDirty(be.inventory().getStackInSlot(1))
                        && be.progress() < cycle / 2, "l'instrument ajouté n'a pas fait son cycle : " + be.progress()))
                .thenWaitUntil(() -> helper.assertTrue(!Sterility.isDirty(be.inventory().getStackInSlot(0))
                        && !Sterility.isDirty(be.inventory().getStackInSlot(1)), "les deux sortent stériles"))
                .thenSucceed();
    }
}
