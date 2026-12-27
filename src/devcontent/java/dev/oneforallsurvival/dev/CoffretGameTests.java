package dev.oneforallsurvival.dev;

import dev.oneforallsurvival.hospital.HospitalConfig;
import dev.oneforallsurvival.hospital.HospitalRegistry;
import dev.oneforallsurvival.hospital.power.CabinetBlock;
import dev.oneforallsurvival.hospital.power.CabinetBlockEntity;
import dev.oneforallsurvival.hospital.power.PoweredRooms;
import dev.oneforallsurvival.machine.FaultType;
import dev.oneforallsurvival.machine.MachineState;
import dev.oneforallsurvival.repair.RepairActions;
import dev.oneforallsurvival.repair.RepairRegistry;
import dev.oneforallsurvival.repair.WelderEnergy;
import dev.oneforallsurvival.role.RoleBook;
import dev.oneforallsurvival.role.RoleSavedData;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.common.capabilities.ForgeCapabilities;
import net.minecraftforge.energy.IEnergyStorage;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;
import net.minecraftforge.registries.ForgeRegistries;

/**
 * Le coffret électrique médical (lot M5, tâche 1) : rayon, coupure, panne, réparation, consommation, relevé de la salle,
 * propriétaire unique, recharge par un fil. Le rayon d'un coffret (8 blocs) dépasse l'espace d'un gabarit et les essais
 * d'un même lot tournent côte à côte : chaque essai a donc son lot (un coffret voisin, ou un bloc de salle voisin, ne
 * fausserait pas un autre essai), dégage son espace avant de commencer et le range à la fin. Les blocs de salle sont les
 * vrais blocs d'Hospitals quand le pack est là, un bloc d'essai du tag {@code test_powered_medical} sinon.
 */
@GameTestHolder("oneforallsurvival")
@PrefixGameTestTemplate(false)
public final class CoffretGameTests {

    private static final BlockPos C = new BlockPos(2, 1, 2);
    private static final int PLEIN = 6000;

    private CoffretGameTests() {}

    // --- outils ---

    /** Le bloc de salle : la machine de radiographie d'Hospitals si elle est là, un bloc d'essai du même tag sinon. */
    private static Block salle() {
        Block radio = ForgeRegistries.BLOCKS.getValue(new ResourceLocation("hospitals", "x_ray_machine"));
        return radio != null && radio != Blocks.AIR ? radio : Blocks.GOLD_BLOCK;
    }

    /** Un espace libre autour du coffret : le gabarit ne garde que son plancher, et un essai manqué a pu laisser des blocs. */
    private static void degager(GameTestHelper helper) {
        for (int x = -2; x <= 14; x++) {
            for (int y = 1; y <= 12; y++) {
                for (int z = -2; z <= 8; z++) {
                    BlockPos p = new BlockPos(x, y, z);
                    if (!helper.getBlockState(p).isAir()) {
                        helper.setBlock(p, Blocks.AIR);
                    }
                }
            }
        }
    }

    /** Charge les chunks du pourtour : un relevé ne charge jamais de chunk, et un bloc à 9 blocs peut être dans le voisin. */
    private static void forcer(GameTestHelper helper, boolean oui) {
        for (BlockPos p : List.of(C.west(10), C.east(10), C.north(10), C.south(10), C)) {
            ChunkPos chunk = new ChunkPos(helper.absolutePos(p));
            helper.getLevel().setChunkForced(chunk.x, chunk.z, oui);
        }
    }

    private static CabinetBlockEntity poser(GameTestHelper helper, BlockPos pos) {
        helper.setBlock(pos, HospitalRegistry.CABINET.get());
        helper.assertTrue(helper.getBlockEntity(pos) instanceof CabinetBlockEntity, "pas de block entity du coffret");
        return (CabinetBlockEntity) helper.getBlockEntity(pos);
    }

    private static void alimenter(CabinetBlockEntity be) {
        for (int i = 0; i < PLEIN / HospitalConfig.cabinetMaxReceive() + 2; i++) {
            be.energy().receiveEnergy(HospitalConfig.cabinetMaxReceive(), false);
        }
    }

    private static void ranger(GameTestHelper helper) {
        degager(helper);
        forcer(helper, false);
    }

    private static boolean alimente(GameTestHelper helper, BlockPos relatif) {
        return PoweredRooms.isPowered(helper.getLevel(), helper.absolutePos(relatif));
    }

    private static boolean dansLaSalle(GameTestHelper helper, CabinetBlockEntity be, BlockPos relatif) {
        return be.room().contains(helper.absolutePos(relatif));
    }

    private static String etat(CabinetBlockEntity be) {
        return be.state() + ", salle " + be.room().size() + ", réserve " + be.energy().getEnergyStored();
    }

    // --- les essais ---

    @GameTest(template = "test/plancher", batch = "hopital_coffret_rayon", timeoutTicks = 200)
    public static void leCoffretAlimenteLesBlocsDuRayon(GameTestHelper helper) {
        degager(helper);
        forcer(helper, true);
        // Le tag liste bien les vrais blocs d'Hospitals quand le pack est là (liste réglable, 8 blocs de ce lot).
        for (String nom : List.of("x_ray_machine", "xray_bucky_stand", "xray_light_box_blank", "operating_table",
                "anaesthetic_machine", "centrifuge", "refridgerated_centrifuge", "purifier")) {
            Block bloc = ForgeRegistries.BLOCKS.getValue(new ResourceLocation("hospitals", nom));
            if (bloc != null && bloc != Blocks.AIR) {
                helper.assertTrue(bloc.defaultBlockState().is(PoweredRooms.POWERED_MEDICAL),
                        "hospitals:" + nom + " devrait être du tag powered_medical");
            }
        }
        CabinetBlockEntity be = poser(helper, C);
        alimenter(be);
        BlockPos dedansEst = C.east(8);
        BlockPos dedansHaut = C.above(8);
        BlockPos dehorsOuest = C.west(9);
        BlockPos dehorsHaut = C.above(9);
        BlockPos dehorsDiagonale = C.offset(6, 6, 0);
        for (BlockPos p : List.of(dedansEst, dedansHaut, dehorsOuest, dehorsHaut, dehorsDiagonale)) {
            helper.setBlock(p, salle());
        }
        helper.startSequence()
                .thenWaitUntil(() -> helper.assertTrue(be.state() == MachineState.RUNNING && be.room().size() == 2,
                        "coffret en marche avec deux blocs de salle attendu : " + etat(be)))
                .thenExecute(() -> {
                    helper.assertTrue(dansLaSalle(helper, be, dedansEst) && dansLaSalle(helper, be, dedansHaut),
                            "8,0 blocs est dans la salle : " + be.room());
                    helper.assertTrue(alimente(helper, dedansEst), "à 8 blocs (est) : alimenté attendu");
                    helper.assertTrue(alimente(helper, dedansHaut), "à 8 blocs (haut) : alimenté attendu");
                    helper.assertTrue(!alimente(helper, dehorsOuest), "à 9 blocs (ouest) : pas alimenté attendu");
                    helper.assertTrue(!alimente(helper, dehorsHaut), "à 9 blocs (haut) : pas alimenté attendu");
                    helper.assertTrue(!alimente(helper, dehorsDiagonale), "à 8,49 blocs (diagonale) : pas alimenté attendu");
                    helper.assertTrue(PoweredRooms.supplier(helper.getLevel(), helper.absolutePos(dedansEst))
                            .map(c -> c == be).orElse(false), "le fournisseur du bloc à 8 blocs est ce coffret");
                    // Un bloc qui n'est pas du tag n'est jamais alimenté, même contre le coffret.
                    helper.setBlock(C.north(), Blocks.STONE);
                    helper.assertTrue(!alimente(helper, C.north()), "un bloc hors du tag n'est pas alimenté");
                    ranger(helper);
                })
                .thenSucceed();
    }

    @GameTest(template = "test/plancher", batch = "hopital_coffret_coupure", timeoutTicks = 200)
    public static void sansCourantLaSalleEstCoupee(GameTestHelper helper) {
        degager(helper);
        CabinetBlockEntity be = poser(helper, C);
        BlockPos bloc = C.east(2);
        helper.setBlock(bloc, salle());
        helper.startSequence()
                .thenWaitUntil(() -> helper.assertTrue(be.state() == MachineState.NO_POWER && be.room().size() == 1,
                        "NO_POWER avec une salle d'un bloc attendu : " + etat(be)))
                .thenExecute(() -> {
                    helper.assertTrue(!alimente(helper, bloc), "réserve vide : le bloc ne doit pas être alimenté");
                    helper.assertTrue(helper.getBlockState(C).getValue(CabinetBlock.STATE) == MachineState.NO_POWER,
                            "le voyant du bloc doit dire sans courant");
                    alimenter(be);
                })
                .thenWaitUntil(() -> helper.assertTrue(be.state() == MachineState.RUNNING && alimente(helper, bloc),
                        "témoin : alimenté dès que la réserve est pleine : " + etat(be)))
                .thenExecute(() -> ranger(helper))
                .thenSucceed();
    }

    @GameTest(template = "test/plancher", batch = "hopital_coffret_sans_electricite", timeoutTicks = 200)
    public static void sansExigenceDEnergieLaSalleRepondSansCourant(GameTestHelper helper) {
        degager(helper);
        HospitalConfig.forcePowerRequirement(false);
        CabinetBlockEntity be = poser(helper, C);
        BlockPos bloc = C.east(2);
        helper.setBlock(bloc, salle());
        helper.startSequence()
                .thenWaitUntil(() -> helper.assertTrue(be.room().size() == 1, "salle d'un bloc attendue : " + etat(be)))
                .thenExecute(() -> {
                    helper.assertTrue(be.energy().getEnergyStored() == 0, "témoin : la réserve est vide");
                    helper.assertTrue(alimente(helper, bloc), "sans exigence d'énergie, le bloc répond réserve vide");
                    HospitalConfig.forcePowerRequirement(true);
                    helper.assertTrue(!alimente(helper, bloc), "témoin : avec l'exigence, la réserve vide coupe la salle");
                    HospitalConfig.forcePowerRequirement(true);
                    ranger(helper);
                })
                .thenSucceed();
    }

    @GameTest(template = "test/plancher", batch = "hopital_sans_coffret", timeoutTicks = 100)
    public static void sansExigenceDEnergieUnAppareilRepondMemeSansCoffret(GameTestHelper helper) {
        degager(helper);
        HospitalConfig.forcePowerRequirement(false);
        BlockPos bloc = C.east(2);
        helper.setBlock(bloc, salle());
        helper.startSequence()
                .thenExecuteAfter(2, () -> {
                    helper.assertTrue(alimente(helper, bloc), "sans exigence d'énergie, l'appareil répond sans coffret à portée");
                    HospitalConfig.forcePowerRequirement(true);
                    helper.assertTrue(!alimente(helper, bloc), "témoin : avec l'exigence, sans coffret il ne répond pas");
                    ranger(helper);
                })
                .thenSucceed();
    }

    @GameTest(template = "test/plancher", batch = "hopital_coffret_panne", timeoutTicks = 200)
    public static void lesPanneCoupeToutDUnCoup(GameTestHelper helper) {
        degager(helper);
        CabinetBlockEntity be = poser(helper, C);
        alimenter(be);
        List<BlockPos> blocs = List.of(C.east(2), C.east(4), C.west(3), C.above(3));
        for (BlockPos p : blocs) {
            helper.setBlock(p, salle());
        }
        helper.startSequence()
                .thenWaitUntil(() -> helper.assertTrue(be.state() == MachineState.RUNNING && be.room().size() == 4,
                        "en marche avec quatre blocs attendu : " + etat(be)))
                .thenExecute(() -> {
                    for (BlockPos p : blocs) {
                        helper.assertTrue(alimente(helper, p), "avant la panne : alimenté attendu en " + p);
                    }
                    be.breakDown(FaultType.FUSE);
                })
                .thenWaitUntil(() -> helper.assertTrue(be.state() == MachineState.FAULT, "FAULT attendu : " + etat(be)))
                .thenExecute(() -> {
                    for (BlockPos p : blocs) {
                        helper.assertTrue(!alimente(helper, p), "en panne : plus aucun bloc alimenté, vu en " + p);
                    }
                    helper.assertTrue(helper.getBlockState(C).getValue(CabinetBlock.STATE) == MachineState.FAULT,
                            "le bloc doit montrer la panne");
                    ranger(helper);
                })
                .thenSucceed();
    }

    @GameTest(template = "test/plancher", batch = "hopital_coffret_reparation", timeoutTicks = 200)
    public static void lIngenieurRepareLeCoffret(GameTestHelper helper) {
        degager(helper);
        CabinetBlockEntity be = poser(helper, C);
        alimenter(be);
        BlockPos bloc = C.east(2);
        helper.setBlock(bloc, salle());
        be.breakDown(FaultType.BEARING);
        JoueurDeTest j = JoueurDeTest.rejoindre(helper.getLevel(), "Mecano5",
                helper.absoluteVec(Vec3.atBottomCenterOf(C.south(2))));
        try {
            RoleSavedData.get(helper.getLevel().getServer()).book().assign(j.uuid(), RoleBook.ENGINEER_ROLE_ID);
            j.joueur().gameMode.changeGameModeForPlayer(GameType.SURVIVAL);
            ItemStack poste = new ItemStack(RepairRegistry.WELDER.get());
            WelderEnergy.store(poste, 1000);
            ItemStack mauvaise = new ItemStack(RepairRegistry.partItem(FaultType.FUSE, false));
            RepairActions.Result refus = RepairActions.repair(j.joueur(), be, poste, mauvaise);
            helper.assertTrue(refus == RepairActions.Result.WRONG_PART, "WRONG_PART attendu, vu " + refus);
            helper.assertTrue(be.fault() == FaultType.BEARING, "le coffret devait rester en panne");
            ItemStack bonne = new ItemStack(RepairRegistry.partItem(FaultType.BEARING, false));
            RepairActions.Result ok = RepairActions.repair(j.joueur(), be, poste, bonne);
            helper.assertTrue(ok == RepairActions.Result.REPAIRED, "REPAIRED attendu, vu " + ok);
        } finally {
            if (j.connecte()) {
                j.quitter();
            }
        }
        helper.startSequence()
                .thenWaitUntil(() -> helper.assertTrue(be.state() == MachineState.RUNNING && alimente(helper, bloc),
                        "réparé : en marche et le bloc alimenté attendu : " + etat(be)))
                .thenExecute(() -> {
                    // Remise à 100 par la réparation, puis quelques ticks d'usure en marche.
                    helper.assertTrue(be.condition() > 99.0, "état voisin de 100 attendu, vu " + be.condition());
                    ranger(helper);
                })
                .thenSucceed();
    }

    @GameTest(template = "test/plancher", batch = "hopital_coffret_conso", timeoutTicks = 400)
    public static void laConsommationSuitLesBlocsEnMarche(GameTestHelper helper) {
        degager(helper);
        CabinetBlockEntity be = poser(helper, C);
        for (int i = 0; i < 5; i++) {
            be.energy().receiveEnergy(HospitalConfig.cabinetMaxReceive(), false);
        }
        BlockPos bloc = C.east(2);
        AtomicInteger charge = new AtomicInteger();
        int veille = HospitalConfig.cabinetStandby();
        int[] avant = new int[1];
        // Le bloc de la salle déclare sa charge à chaque tick tant qu'on le demande (posé au début, jamais d'un rappel).
        helper.onEachTick(() -> {
            if (charge.get() > 0 && helper.getBlockEntity(C) instanceof CabinetBlockEntity c) {
                c.declareLoad(helper.absolutePos(bloc), charge.get());
            }
        });
        helper.startSequence()
                // Une salle vide ne consomme rien.
                .thenExecuteAfter(5, () -> avant[0] = be.energy().getEnergyStored())
                .thenExecuteAfter(10, () -> helper.assertTrue(be.energy().getEnergyStored() == avant[0],
                        "sans bloc de salle : aucune consommation attendue, " + avant[0] + " puis " + be.energy().getEnergyStored()))
                .thenExecute(() -> helper.setBlock(bloc, salle()))
                .thenWaitUntil(() -> helper.assertTrue(be.state() == MachineState.RUNNING, "en marche attendu : " + etat(be)))
                .thenExecuteAfter(3, () -> avant[0] = be.energy().getEnergyStored())
                .thenExecuteAfter(10, () -> helper.assertTrue(avant[0] - be.energy().getEnergyStored() == veille * 10,
                        "veille seule : " + veille * 10 + " FE attendus sur 10 ticks, vu " + (avant[0] - be.energy().getEnergyStored())))
                .thenExecute(() -> charge.set(20))
                .thenExecuteAfter(3, () -> avant[0] = be.energy().getEnergyStored())
                .thenExecuteAfter(10, () -> helper.assertTrue(avant[0] - be.energy().getEnergyStored() == (veille + 20) * 10,
                        "veille + 20 FE : " + (veille + 20) * 10 + " FE attendus sur 10 ticks, vu "
                                + (avant[0] - be.energy().getEnergyStored())))
                // Le bloc cesse de déclarer : la charge s'éteint d'elle-même au bout d'un tick.
                .thenExecute(() -> charge.set(0))
                .thenExecuteAfter(4, () -> avant[0] = be.energy().getEnergyStored())
                .thenExecuteAfter(10, () -> helper.assertTrue(avant[0] - be.energy().getEnergyStored() == veille * 10,
                        "retour à la veille : " + veille * 10 + " FE attendus, vu " + (avant[0] - be.energy().getEnergyStored())))
                .thenExecute(() -> ranger(helper))
                .thenSucceed();
    }

    @GameTest(template = "test/plancher", batch = "hopital_coffret_rescan", timeoutTicks = 300)
    public static void unBlocCasseSortDeLaSalle(GameTestHelper helper) {
        degager(helper);
        CabinetBlockEntity be = poser(helper, C);
        alimenter(be);
        BlockPos a = C.east(2);
        BlockPos b = C.west(3);
        BlockPos nouveau = C.above(4);
        helper.setBlock(a, salle());
        helper.setBlock(b, salle());
        helper.startSequence()
                .thenWaitUntil(() -> helper.assertTrue(be.state() == MachineState.RUNNING && be.room().size() == 2,
                        "deux blocs en salle attendus : " + etat(be)))
                .thenExecute(() -> {
                    helper.setBlock(a, Blocks.AIR);
                    // Le courant se lit sur le bloc réel : un bloc cassé n'est plus alimenté tout de suite, sans attendre le relevé.
                    helper.assertTrue(!alimente(helper, a), "un bloc cassé ne doit plus être alimenté");
                    helper.assertTrue(alimente(helper, b), "l'autre bloc reste alimenté");
                })
                .thenWaitUntil(() -> helper.assertTrue(!dansLaSalle(helper, be, a) && be.room().size() == 1,
                        "le bloc cassé doit sortir de la salle au relevé : " + be.room()))
                .thenExecute(() -> helper.setBlock(nouveau, salle()))
                .thenWaitUntil(() -> helper.assertTrue(dansLaSalle(helper, be, nouveau) && alimente(helper, nouveau),
                        "un bloc posé doit entrer dans la salle : " + be.room()))
                .thenExecute(() -> {
                    helper.setBlock(b, Blocks.AIR);
                    helper.setBlock(nouveau, Blocks.AIR);
                })
                .thenWaitUntil(() -> helper.assertTrue(be.room().isEmpty() && be.state() == MachineState.STOPPED,
                        "sans bloc, le coffret est à l'arrêt : " + etat(be)))
                .thenExecute(() -> ranger(helper))
                .thenSucceed();
    }

    @GameTest(template = "test/plancher", batch = "hopital_coffret_deux", timeoutTicks = 300)
    public static void deuxCoffretsNeServentPasDeuxFois(GameTestHelper helper) {
        degager(helper);
        BlockPos posA = C;
        BlockPos posB = C.east(6);
        BlockPos station = C.east(2);
        CabinetBlockEntity a = poser(helper, posA);
        CabinetBlockEntity b = poser(helper, posB);
        alimenter(a);
        alimenter(b);
        helper.setBlock(station, salle());
        helper.startSequence()
                .thenWaitUntil(() -> helper.assertTrue(dansLaSalle(helper, a, station) && !dansLaSalle(helper, b, station),
                        "le plus proche possède la station : A " + a.room() + ", B " + b.room()))
                .thenExecuteAfter(3, () -> {
                    helper.assertTrue(a.state() == MachineState.RUNNING, "A (propriétaire) en marche : " + etat(a));
                    // Le second n'a rien à servir : il ne consomme pas de veille pour rien.
                    helper.assertTrue(b.state() == MachineState.STOPPED, "B sans station : à l'arrêt attendu : " + etat(b));
                    helper.assertTrue(PoweredRooms.supplier(helper.getLevel(), helper.absolutePos(station))
                            .map(c -> c == a).orElse(false), "le fournisseur est A");
                })
                .thenExecute(() -> helper.setBlock(posA, Blocks.AIR))
                .thenWaitUntil(() -> helper.assertTrue(dansLaSalle(helper, b, station),
                        "A cassé : B reprend la station au relevé : " + b.room()))
                .thenExecuteAfter(3, () -> {
                    helper.assertTrue(PoweredRooms.supplier(helper.getLevel(), helper.absolutePos(station))
                            .map(c -> c == b).orElse(false), "le fournisseur est B : " + etat(b));
                    ranger(helper);
                })
                .thenSucceed();
    }

    /**
     * Pack seulement : un connecteur de Crafts & Additions posé contre un APPAREIL de la salle (et non contre le coffret)
     * alimente le coffret qui le possède. Signalé le 22/12 : les appareils d'Hospitals n'ont pas de prise d'énergie, le
     * connecteur collé à eux ne donnait rien.
     */
    @GameTest(template = "test/plancher", batch = "hopital_coffret_fil_appareil", timeoutTicks = 600, setupTicks = 20)
    public static void unConnecteurContreUnAppareilAlimenteLeCoffret(GameTestHelper helper) {
        if (!ReseauxDev.Reseau.CREATE_ADDITION.disponible()) {
            helper.succeed();
            return;
        }
        degager(helper);
        forcer(helper, true);
        List<String> journal = new ArrayList<>();
        CabinetBlockEntity be = poser(helper, C);
        BlockPos appareil = C.east(2);
        BlockPos source = C.east(6);
        helper.setBlock(appareil, salle());
        helper.setBlock(source, ForgeRegistries.BLOCKS.getValue(new ResourceLocation("createaddition", "creative_energy")));
        ReseauxDev.cliquer(helper.getLevel(), "createaddition:connector", helper.absolutePos(source), Direction.UP,
                Direction.DOWN, 1, journal);
        ReseauxDev.cliquer(helper.getLevel(), "createaddition:connector", helper.absolutePos(appareil), Direction.UP,
                Direction.DOWN, 1, journal);
        helper.startSequence()
                .thenWaitUntil(() -> helper.assertTrue(dansLaSalle(helper, be, appareil), "l'appareil est dans la salle"))
                .thenExecute(() -> {
                    helper.assertTrue(be.energy().getEnergyStored() == 0, "avant le fil : réserve vide attendue, vu "
                            + be.energy().getEnergyStored());
                    ReseauxDev.tirerFil(helper.getLevel(), "createaddition:copper_spool", helper.absolutePos(source.above()),
                            helper.absolutePos(appareil.above()), journal);
                })
                .thenWaitUntil(() -> helper.assertTrue(be.energy().getEnergyStored() >= 1000,
                        "le fil contre l'appareil doit recharger le coffret : " + be.energy().getEnergyStored()
                                + " FE, connecteur de l'appareil "
                                + ReseauxDev.propriete(helper.getBlockState(appareil.above()), "mode") + ", journal " + journal))
                .thenExecute(() -> ranger(helper))
                .thenSucceed();
    }

    /** Pack seulement : un vrai fil de Crafts & Additions, connecteur posé contre le coffret (leçon du 25/11). */
    @GameTest(template = "test/plancher", batch = "hopital_coffret_fil", timeoutTicks = 600, setupTicks = 20)
    public static void leCoffretSeRechargeParUnFil(GameTestHelper helper) {
        if (!ReseauxDev.Reseau.CREATE_ADDITION.disponible()) {
            helper.succeed();
            return;
        }
        degager(helper);
        List<String> journal = new ArrayList<>();
        CabinetBlockEntity be = poser(helper, C);
        BlockPos source = C.east(4);
        helper.setBlock(source, ForgeRegistries.BLOCKS.getValue(new ResourceLocation("createaddition", "creative_energy")));
        // Les connecteurs : un sur la source, un sur le coffret, chacun contre son bloc. Rien ne touche le coffret autrement.
        ReseauxDev.cliquer(helper.getLevel(), "createaddition:connector", helper.absolutePos(source), Direction.UP,
                Direction.DOWN, 1, journal);
        ReseauxDev.cliquer(helper.getLevel(), "createaddition:connector", helper.absolutePos(C), Direction.UP,
                Direction.DOWN, 1, journal);
        helper.startSequence()
                .thenExecuteAfter(5, () -> {
                    helper.assertTrue(be.energy().getEnergyStored() == 0, "avant le fil : réserve vide attendue, vu "
                            + be.energy().getEnergyStored());
                    ReseauxDev.tirerFil(helper.getLevel(), "createaddition:copper_spool", helper.absolutePos(source.above()),
                            helper.absolutePos(C.above()), journal);
                })
                .thenWaitUntil(() -> helper.assertTrue(be.energy().getEnergyStored() >= 1000,
                        "le fil doit recharger le coffret : " + be.energy().getEnergyStored() + " FE, connecteur du coffret "
                                + ReseauxDev.propriete(helper.getBlockState(C.above()), "mode") + ", journal " + journal))
                .thenExecute(() -> {
                    BlockState dessus = helper.getBlockState(C.above());
                    helper.assertTrue(!dessus.isAir(), "le connecteur du coffret a disparu");
                    // La réserve vient de l'extérieur par le fil seulement : le coffret n'a rien d'autre pour s'alimenter.
                    IEnergyStorage energie = be.getCapability(ForgeCapabilities.ENERGY, Direction.UP).orElse(null);
                    helper.assertTrue(energie != null && energie.canReceive() && !energie.canExtract(),
                            "le coffret reçoit du courant et n'en rend pas");
                    ranger(helper);
                })
                .thenSucceed();
    }
}
