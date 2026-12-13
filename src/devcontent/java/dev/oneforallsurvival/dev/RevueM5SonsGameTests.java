package dev.oneforallsurvival.dev;

import dev.oneforallsurvival.food.FoodRegistry;
import dev.oneforallsurvival.hospital.HospitalRegistry;
import dev.oneforallsurvival.hospital.lying.LyingService;
import dev.oneforallsurvival.hospital.power.CabinetBlockEntity;
import dev.oneforallsurvival.hospital.power.PoweredRooms;
import dev.oneforallsurvival.hospital.station.StationData;
import dev.oneforallsurvival.hospital.sterile.AutoclaveBlockEntity;
import dev.oneforallsurvival.hospital.sterile.Sterility;
import dev.oneforallsurvival.machine.MachineState;
import dev.oneforallsurvival.role.RoleBook;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.AfterBatch;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.fluids.FluidStack;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;

/**
 * Revue critique du lot M5 (tâche 12) : chaque geste et chaque machine s'entend. Les sons sont ceux du jeu ; le témoin est
 * un joueur d'essai, qui les reçoit par ses paquets.
 */
@GameTestHolder("oneforallsurvival")
@PrefixGameTestTemplate(false)
public final class RevueM5SonsGameTests {

    static final String LOT_ALLONGE = "hopital_son_allonge";
    static final String LOT_CLICHE = "hopital_son_cliche";
    static final String LOT_OPERATION = "hopital_son_operation";
    static final String LOT_AUTOCLAVE = "hopital_son_autoclave";
    static final String LOT_CENTRIFUGE = "hopital_son_centrifuge";
    static final String LOT_COFFRET = "hopital_son_coffret";

    private RevueM5SonsGameTests() {}

    @AfterBatch(batch = LOT_ALLONGE)
    public static void apresAllonge(ServerLevel level) {
        OperationGameTests.ranger(level);
    }

    @AfterBatch(batch = LOT_CLICHE)
    public static void apresCliche(ServerLevel level) {
        ClicheGameTests.ranger(level);
    }

    @AfterBatch(batch = LOT_OPERATION)
    public static void apresOperation(ServerLevel level) {
        OperationGameTests.ranger(level);
    }

    @AfterBatch(batch = LOT_AUTOCLAVE)
    public static void apresAutoclave(ServerLevel level) {
        SoinsGameTests.apres(level);
    }

    @AfterBatch(batch = LOT_CENTRIFUGE)
    public static void apresCentrifuge(ServerLevel level) {
        StationsGameTests.ranger(level);
    }

    @AfterBatch(batch = LOT_COFFRET)
    public static void apresCoffret(ServerLevel level) {
        StationsGameTests.ranger(level);
    }

    private static void entendu(GameTestHelper helper, List<String> sons, String attendu, String quoi) {
        helper.assertTrue(sons.contains(attendu), quoi + " doit s'entendre (" + attendu + ") : " + sons);
    }

    @GameTest(template = "test/plancher", batch = LOT_ALLONGE)
    public static void sAllongerEtSeReleverSEntend(GameTestHelper helper) {
        SoinsGameTests.Scene s = new SoinsGameTests.Scene(helper);
        CabinetBlockEntity coffret = OperationGameTests.salle(helper);
        JoueurDeTest pat = OperationGameTests.patient(s, "Opere");
        pat.sonsNommesRecus();
        OperationGameTests.allonger(helper, pat);
        entendu(helper, pat.sonsNommesRecus(), "minecraft:block.wool.place", "s'allonger");
        LyingService.stop(pat.joueur(), LyingService.Reason.LEFT);
        entendu(helper, pat.sonsNommesRecus(), "minecraft:block.wool.step", "se relever");
        coffret.stationChanged();
        helper.succeed();
    }

    @GameTest(template = "test/plancher", batch = LOT_CLICHE, timeoutTicks = 200)
    public static void poserEtReprendreLeClicheSEntend(GameTestHelper helper) {
        SoinsGameTests.Scene s = new SoinsGameTests.Scene(helper);
        CabinetBlockEntity coffret = ClicheGameTests.salle(helper, true);
        JoueurDeTest med = StationsGameTests.joueur(s, "ClSon", RoleBook.DOCTOR_ROLE_ID, new Vec3(4.5, 1, 4.5));
        med.joueur().setYRot(180f);
        med.joueur().setYHeadRot(180f);
        BlockPos l = new BlockPos(4, 1, 2);
        helper.startSequence()
                .thenWaitUntil(() -> ClicheGameTests.salleEnMarche(helper, coffret))
                .thenExecute(() -> {
                    med.sonsNommesRecus();
                    StationsGameTests.clic(helper, med, l, ClicheGameTests.cliche(), false);
                    entendu(helper, med.sonsNommesRecus(), "minecraft:entity.item_frame.add_item", "poser le cliché");
                    StationsGameTests.clic(helper, med, l, ItemStack.EMPTY, false);
                    entendu(helper, med.sonsNommesRecus(), "minecraft:entity.item_frame.remove_item", "reprendre le cliché");
                })
                .thenSucceed();
    }

    @GameTest(template = "test/plancher", batch = LOT_OPERATION, timeoutTicks = 300)
    public static void lOperationSEntendDeBoutEnBout(GameTestHelper helper) {
        SoinsGameTests.Scene s = new SoinsGameTests.Scene(helper);
        OperationGameTests.types();
        CabinetBlockEntity coffret = OperationGameTests.salle(helper);
        JoueurDeTest med = OperationGameTests.medecin(s, "Chir", OperationGameTests.MEDECIN);
        JoueurDeTest pat = OperationGameTests.patient(s, "Opere");
        helper.startSequence().thenExecuteAfter(5, () -> {
            OperationGameTests.salleEnMarche(helper, coffret);
            OperationGameTests.hemorragie(pat.joueur());
            OperationGameTests.allonger(helper, pat);
            pat.sonsNommesRecus();
            OperationGameTests.cliquerMachine(helper, med);
            entendu(helper, pat.sonsNommesRecus(), "minecraft:block.note_block.pling", "la proposition");
            pat.envoyer(new dev.oneforallsurvival.hospital.surgery.OperationPackets.Consent(true));
            med.sonsNommesRecus();
        }).thenExecuteAfter(80, () -> {
            entendu(helper, med.sonsNommesRecus(), "minecraft:block.note_block.bit", "la machine d'anesthésie");
            OperationGameTests.manier(helper, med, new ItemStack(Items.FLINT));
            entendu(helper, med.sonsNommesRecus(), "minecraft:block.note_block.bass", "le mauvais instrument");
            OperationGameTests.manier(helper, med, OperationGameTests.instrument());
            OperationGameTests.manier(helper, med, new ItemStack(Items.STICK));
            med.sonsNommesRecus();
        }).thenExecuteAfter(10, () -> {
            OperationGameTests.manier(helper, med, new ItemStack(Items.FLINT));
            entendu(helper, med.sonsNommesRecus(), "minecraft:block.note_block.bell", "la réussite");
        }).thenSucceed();
    }

    @GameTest(template = "test/plancher", batch = LOT_AUTOCLAVE, setupTicks = 20, timeoutTicks = 900)
    public static void lAutoclaveSEntendPendantLeCycleEtALaFin(GameTestHelper helper) {
        SoinsGameTests.Scene s = new SoinsGameTests.Scene(helper);
        BlockPos pos = new BlockPos(3, 1, 3);
        helper.setBlock(pos, HospitalRegistry.AUTOCLAVE.get());
        AutoclaveBlockEntity be = (AutoclaveBlockEntity) helper.getBlockEntity(pos);
        JoueurDeTest pres = StationsGameTests.joueur(s, "Ouie", RoleBook.DEFAULT_ROLE_ID, new Vec3(1.5, 1, 3.5));
        ItemStack sale = SterilisationGameTests.instruments().get(0).copy();
        Sterility.markDirty(sale);
        be.inventory().setStackInSlot(0, sale);
        be.waterTank().setFluid(new FluidStack(FoodRegistry.POTABLE_WATER.get(), 2000));
        helper.onEachTick(() -> be.energy().receiveEnergy(200, false));
        List<String> sons = new ArrayList<>();
        pres.sonsNommesRecus();
        helper.startSequence()
                .thenWaitUntil(() -> {
                    sons.addAll(pres.sonsNommesRecus());
                    helper.assertTrue(!Sterility.isDirty(be.inventory().getStackInSlot(0)), "cycle en cours");
                })
                .thenExecuteAfter(2, () -> {
                    sons.addAll(pres.sonsNommesRecus());
                    long chuintements = sons.stream().filter("minecraft:block.fire.extinguish"::equals).count();
                    helper.assertTrue(chuintements >= 3, "la vapeur s'entend pendant le cycle : " + sons);
                    entendu(helper, sons, "minecraft:block.note_block.chime", "la fin du cycle");
                })
                .thenSucceed();
    }

    @GameTest(template = "test/plancher", batch = LOT_CENTRIFUGE, timeoutTicks = 300)
    public static void laCentrifugeuseSEntendPendantLeTraitement(GameTestHelper helper) {
        SoinsGameTests.Scene s = new SoinsGameTests.Scene(helper);
        BlockPos station = new BlockPos(4, 1, 2);
        CabinetBlockEntity coffret = StationsGameTests.poserCoffret(helper, new BlockPos(2, 1, 2), true);
        helper.setBlock(station, StationsGameTests.centrifugeuse());
        JoueurDeTest pres = StationsGameTests.joueur(s, "Ouie", RoleBook.DEFAULT_ROLE_ID, new Vec3(4.5, 1, 4.5));
        helper.startSequence()
                .thenWaitUntil(() -> helper.assertTrue(StationsGameTests.dansLaSalle(helper, coffret, station)
                        && coffret.state() == MachineState.RUNNING, "station alimentée"))
                .thenExecute(() -> {
                    StationData data = PoweredRooms.stationData(helper.getLevel(), helper.absolutePos(station)).orElseThrow();
                    data.setProgress(0, 600);
                    data.setRunning(true);
                    pres.sonsNommesRecus();
                })
                .thenExecuteAfter(70, () -> {
                    List<String> sons = pres.sonsNommesRecus();
                    entendu(helper, sons, "minecraft:block.beehive.work", "la centrifugeuse qui tourne");
                })
                .thenSucceed();
    }

    @GameTest(template = "test/plancher", batch = LOT_COFFRET, timeoutTicks = 300)
    public static void leCoffretSEntendQuandLeCourantTombeEtRevient(GameTestHelper helper) {
        SoinsGameTests.Scene s = new SoinsGameTests.Scene(helper);
        BlockPos station = new BlockPos(4, 1, 2);
        CabinetBlockEntity coffret = StationsGameTests.poserCoffret(helper, new BlockPos(2, 1, 2), true);
        helper.setBlock(station, StationsGameTests.centrifugeuse());
        JoueurDeTest pres = StationsGameTests.joueur(s, "Ouie", RoleBook.DEFAULT_ROLE_ID, new Vec3(4.5, 1, 4.5));
        helper.startSequence()
                .thenWaitUntil(() -> helper.assertTrue(coffret.state() == MachineState.RUNNING, "en marche"))
                .thenExecuteAfter(25, () -> {
                    pres.sonsNommesRecus();
                    coffret.drainEnergy(coffret.energy().getEnergyStored());
                })
                .thenWaitUntil(() -> helper.assertTrue(coffret.state() == MachineState.NO_POWER, "coupé"))
                .thenExecuteAfter(25, () -> {
                    entendu(helper, pres.sonsNommesRecus(), "minecraft:block.lever.click", "la coupure");
                    coffret.energy().receiveEnergy(200, false);
                })
                .thenWaitUntil(() -> helper.assertTrue(coffret.state() == MachineState.RUNNING, "courant revenu"))
                .thenExecuteAfter(2, () -> entendu(helper, pres.sonsNommesRecus(), "minecraft:block.lever.click",
                        "le retour du courant"))
                .thenSucceed();
    }
}
