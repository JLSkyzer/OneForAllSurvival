package dev.oneforallsurvival.dev;

import dev.oneforallsurvival.farm.greenhouse.GreenhouseConfig;
import dev.oneforallsurvival.farm.greenhouse.GreenhouseControllerBlockEntity;
import dev.oneforallsurvival.farm.greenhouse.GreenhouseControllerMenu;
import dev.oneforallsurvival.farm.greenhouse.GreenhouseRegistry;
import dev.oneforallsurvival.farm.greenhouse.GreenhouseScan;
import dev.oneforallsurvival.food.FoodRegistry;
import dev.oneforallsurvival.machine.FaultType;
import dev.oneforallsurvival.machine.MachineState;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.AfterBatch;
import net.minecraft.gametest.framework.BeforeBatch;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.GameRules;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.CropBlock;
import net.minecraft.world.level.block.FarmBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.material.Fluids;
import net.minecraftforge.common.capabilities.ForgeCapabilities;
import net.minecraftforge.fluids.FluidStack;
import net.minecraftforge.fluids.capability.IFluidHandler;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;
import net.minecraftforge.registries.ForgeRegistries;

/**
 * La serre bricolée (lot D de l'agriculteur) : un abri de verre 5 x 3 x 5 (parois et toit de vitres, sol de terre
 * labourée sous 24 plants de blé, le contrôleur dans le coin), éprouvé avec la vraie configuration. Le tirage des ticks
 * aléatoires est imposé (il fait toujours pousser) pour que la croissance en plus se compte, et la règle de ticks aléatoires
 * du monde est réglée par lot, rendue après.
 */
@GameTestHolder("agrid")
@PrefixGameTestTemplate(false)
public final class SerreGameTests {

    private static final String BASE = "serre_base";
    private static final String CROISSANCE = "serre_croissance";
    private static final String PLAFOND = "serre_plafond";
    private static final BlockPos CONTROLEUR = new BlockPos(1, 1, 1);
    private static final BlockPos VITRE_MUR = new BlockPos(0, 2, 3);
    private static final BlockPos VITRE_TOIT = new BlockPos(3, 4, 3);
    private static int regleAvant = -1;

    private SerreGameTests() {}

    // --- Règles du monde, par lot ----------------------------------------------------------------

    private static void regler(ServerLevel level, int valeur) {
        GameRules.IntegerValue regle = level.getGameRules().getRule(GameRules.RULE_RANDOMTICKING);
        if (regleAvant < 0) {
            regleAvant = regle.get();
        }
        regle.set(valeur, level.getServer());
    }

    private static void rendre(ServerLevel level) {
        if (regleAvant >= 0) {
            level.getGameRules().getRule(GameRules.RULE_RANDOMTICKING).set(regleAvant, level.getServer());
            regleAvant = -1;
        }
        GreenhouseConfig.setForTest(null, null);
    }

    @BeforeBatch(batch = CROISSANCE)
    public static void avantCroissance(ServerLevel level) {
        regler(level, 100);
    }

    @AfterBatch(batch = CROISSANCE)
    public static void apresCroissance(ServerLevel level) {
        rendre(level);
    }

    @BeforeBatch(batch = PLAFOND)
    public static void avantPlafond(ServerLevel level) {
        regler(level, 4096);
    }

    @AfterBatch(batch = PLAFOND)
    public static void apresPlafond(ServerLevel level) {
        rendre(level);
    }

    // --- La serre ---------------------------------------------------------------------------------

    /** Un tirage qui fait toujours pousser : le prochain tick aléatoire d'une culture la fait croître. */
    private static final class TirageQuiPousse extends net.minecraft.world.level.levelgen.SingleThreadedRandomSource {
        TirageQuiPousse() {
            super(0L);
        }

        @Override
        public int nextInt(int borne) {
            return 0;
        }
    }

    private static void set(GameTestHelper helper, BlockPos pos, BlockState state) {
        // Sans mise à jour des formes voisines : le blé posé dans le noir (la lumière n'est pas encore calculée) serait arraché
        // par la pose de son voisin, comme le ferait n'importe quel changement de bloc contre une culture trop sombre.
        helper.getLevel().setBlock(helper.absolutePos(pos), state, Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE);
    }

    /** Le verre, le sol, l'intérieur et la lumière ; sans le contrôleur ni les cultures. */
    private static void coque(GameTestHelper helper) {
        BlockState verre = Blocks.GLASS.defaultBlockState();
        for (int x = 0; x <= 6; x++) {
            for (int y = 0; y <= 4; y++) {
                for (int z = 0; z <= 6; z++) {
                    boolean bord = x == 0 || x == 6 || z == 0 || z == 6 || y == 0 || y == 4;
                    set(helper, new BlockPos(x, y, z), !bord ? Blocks.AIR.defaultBlockState()
                            : y == 0 ? Blocks.STONE.defaultBlockState() : verre);
                }
            }
        }
        set(helper, new BlockPos(3, 3, 3), Blocks.LIGHT.defaultBlockState());
    }

    private static GreenhouseControllerBlockEntity bati(GameTestHelper helper, boolean cultures) {
        coque(helper);
        for (int x = 1; x <= 5; x++) {
            for (int z = 1; z <= 5; z++) {
                // Sous le contrôleur, de la pierre : une terre sans culture au-dessus se dessèche en terre nue.
                set(helper, new BlockPos(x, 0, z), x == 1 && z == 1 ? Blocks.STONE.defaultBlockState()
                        : Blocks.FARMLAND.defaultBlockState());
                if (cultures && !(x == 1 && z == 1)) {
                    set(helper, new BlockPos(x, 1, z), Blocks.WHEAT.defaultBlockState());
                }
            }
        }
        set(helper, CONTROLEUR, GreenhouseRegistry.CONTROLLER.get().defaultBlockState());
        GreenhouseControllerBlockEntity be = (GreenhouseControllerBlockEntity) helper.getBlockEntity(CONTROLEUR);
        helper.assertTrue(be != null, "pas de block entity du contrôleur");
        be.setRandomForTest(new TirageQuiPousse());
        be.scanNow();
        return be;
    }

    private static void alimenter(GreenhouseControllerBlockEntity be) {
        for (int i = 0; i < 60; i++) {
            be.energy().receiveEnergy(GreenhouseControllerBlockEntity.MAX_RECEIVE, false);
        }
    }

    private static void couper(GreenhouseControllerBlockEntity be) {
        be.drainEnergy(Integer.MAX_VALUE);
    }

    private static int ages(GameTestHelper helper) {
        int somme = 0;
        for (int x = 1; x <= 5; x++) {
            for (int z = 1; z <= 5; z++) {
                BlockState s = helper.getBlockState(new BlockPos(x, 1, z));
                if (s.getBlock() instanceof CropBlock c) {
                    somme += c.getAge(s);
                }
            }
        }
        return somme;
    }

    private static int cultures(GameTestHelper helper) {
        int n = 0;
        for (int x = 1; x <= 5; x++) {
            for (int z = 1; z <= 5; z++) {
                if (helper.getBlockState(new BlockPos(x, 1, z)).getBlock() instanceof CropBlock) {
                    n++;
                }
            }
        }
        return n;
    }

    private static int terres(GameTestHelper helper) {
        int n = 0;
        for (int x = 1; x <= 5; x++) {
            for (int z = 1; z <= 5; z++) {
                if (helper.getBlockState(new BlockPos(x, 0, z)).getBlock() instanceof FarmBlock) {
                    n++;
                }
            }
        }
        return n;
    }

    // --- 1. complète ------------------------------------------------------------------------------

    @GameTest(template = "test/plancher", batch = BASE, setupTicks = 5, timeoutTicks = 60)
    public static void uneSerreSeFermeEtSeLit(GameTestHelper helper) {
        GreenhouseControllerBlockEntity be = bati(helper, true);
        helper.runAfterDelay(2, () -> {
            helper.assertTrue(be.result().status() == GreenhouseScan.Status.COMPLETE,
                    "serre de verre complète attendue, vu " + be.result().status() + " en " + be.result().at());
            // 5 x 3 x 5 cases moins le contrôleur (74), plus les 24 terres labourées : une terre n'est pas un bloc plein,
            // le volume la contient (la lumière aussi). Sous le contrôleur, la pierre est un mur.
            helper.assertTrue(be.result().cells().size() == 5 * 3 * 5 - 1 + 24,
                    "98 cases attendues, vu " + be.result().cells().size());
            helper.assertTrue(be.cropCount() == 24, "24 cultures attendues, vu " + be.cropCount());
            // 24 terres suivies (la case sous le contrôleur est de la pierre).
            helper.assertTrue(be.farmlandCount() == 24, "24 terres attendues, vu " + be.farmlandCount());
            // Des murs pleins sont acceptés, un toit qui ne l'est pas de verre non.
            set(helper, new BlockPos(0, 2, 2), Blocks.STONE.defaultBlockState());
            be.scanNow();
            helper.assertTrue(be.result().complete(), "un mur de pierre doit être accepté, vu " + be.result().status());
            set(helper, VITRE_TOIT, Blocks.STONE.defaultBlockState());
            be.scanNow();
            helper.assertTrue(be.result().status() == GreenhouseScan.Status.ROOF_NOT_GLASS
                    && be.result().at().equals(helper.absolutePos(VITRE_TOIT)),
                    "toit de pierre : ROOF_NOT_GLASS attendu en " + helper.absolutePos(VITRE_TOIT) + ", vu "
                            + be.result().status() + " en " + be.result().at());
            // Une porte fermée est un mur ; ouverte, une ouverture.
            set(helper, VITRE_TOIT, Blocks.GLASS.defaultBlockState());
            set(helper, new BlockPos(6, 1, 3), Blocks.OAK_DOOR.defaultBlockState());
            set(helper, new BlockPos(6, 2, 3), Blocks.OAK_DOOR.defaultBlockState()
                    .setValue(net.minecraft.world.level.block.DoorBlock.HALF,
                            net.minecraft.world.level.block.state.properties.DoubleBlockHalf.UPPER));
            be.scanNow();
            helper.assertTrue(be.result().complete(), "une porte fermée doit faire mur, vu " + be.result().status());
            helper.succeed();
        });
    }

    // --- 2. l'ouverture se lit à l'écran ----------------------------------------------------------

    @GameTest(template = "test/plancher", batch = BASE, setupTicks = 5, timeoutTicks = 60)
    public static void uneVitreCasseeSeLitSurLEcran(GameTestHelper helper) {
        GreenhouseControllerBlockEntity be = bati(helper, true);
        helper.runAfterDelay(2, () -> {
            set(helper, VITRE_MUR, Blocks.AIR.defaultBlockState());
            GreenhouseControllerMenu menu = new GreenhouseControllerMenu(0, be, helper.absolutePos(CONTROLEUR));
            be.scanNow();
            helper.assertTrue(menu.status() == GreenhouseScan.Status.OPEN, "ouverte attendue, vu " + menu.status());
            helper.assertTrue(menu.openingAt().equals(helper.absolutePos(VITRE_MUR)),
                    "l'écran doit nommer la vitre cassée " + helper.absolutePos(VITRE_MUR) + ", vu " + menu.openingAt());
            // Le toit aussi.
            set(helper, VITRE_MUR, Blocks.GLASS.defaultBlockState());
            set(helper, VITRE_TOIT, Blocks.AIR.defaultBlockState());
            be.scanNow();
            helper.assertTrue(menu.openingAt().equals(helper.absolutePos(VITRE_TOIT)),
                    "l'écran doit nommer la vitre du toit, vu " + menu.openingAt());
            set(helper, VITRE_TOIT, Blocks.GLASS.defaultBlockState());
            be.scanNow();
            helper.assertTrue(menu.status() == GreenhouseScan.Status.COMPLETE, "refermée : complète attendue");
            helper.succeed();
        });
    }

    // --- 3. la croissance est doublée -------------------------------------------------------------

    @GameTest(template = "test/plancher", batch = CROISSANCE, setupTicks = 5, timeoutTicks = 400)
    public static void alimenteeEtCloseLaCroissanceEstDoublee(GameTestHelper helper) {
        GreenhouseControllerBlockEntity be = bati(helper, true);
        // Vingt ticks pour que la lumière se pose : une culture dans le noir ne pousse pas.
        helper.runAfterDelay(20, () -> {
            alimenter(be);
            long avant = be.extraGrowths();
            int agesAvant = ages(helper);
            helper.runAfterDelay(100, () -> {
                long extras = be.extraGrowths() - avant;
                // 24 cultures x (2 - 1) x 100 / 4096 par tick, sur 100 ticks : environ 58 croissances en plus.
                helper.assertTrue(extras >= 55 && extras <= 61, "environ 58 croissances en plus attendues, vu " + extras + " (" + be.resume() + ")");
                helper.assertTrue(be.state() == MachineState.RUNNING, "en marche attendu, vu " + be.state());
                helper.assertTrue(ages(helper) - agesAvant >= extras, "chaque croissance en plus fait grandir une culture : "
                        + (ages(helper) - agesAvant) + " crans pour " + extras);
                helper.succeed();
            });
        });
    }

    // --- 4. ouverte, sans courant, en panne : rien ne change --------------------------------------

    @GameTest(template = "test/plancher", batch = CROISSANCE, setupTicks = 5, timeoutTicks = 400)
    public static void ouverteSansCourantOuEnPanneRienNeChange(GameTestHelper helper) {
        GreenhouseControllerBlockEntity be = bati(helper, true);
        alimenter(be);
        set(helper, VITRE_MUR, Blocks.AIR.defaultBlockState());
        be.scanNow(); // le relevé du joueur qui rouvre l'écran : sans lui, le volume ne se relit que toutes les 60 ticks
        long a = be.extraGrowths();
        helper.runAfterDelay(60, () -> {
            helper.assertTrue(be.extraGrowths() == a, "ouverte : aucune croissance en plus, vu " + (be.extraGrowths() - a));
            helper.assertTrue(be.state() == MachineState.STOPPED, "ouverte : à l'arrêt attendu, vu " + be.state());
            set(helper, VITRE_MUR, Blocks.GLASS.defaultBlockState());
            be.scanNow();
            couper(be);
            long b = be.extraGrowths();
            helper.runAfterDelay(60, () -> {
                helper.assertTrue(be.extraGrowths() == b, "sans courant : aucune croissance en plus");
                helper.assertTrue(be.state() == MachineState.NO_POWER, "sans courant attendu, vu " + be.state());
                alimenter(be);
                be.breakDown(FaultType.values()[0]);
                long c = be.extraGrowths();
                helper.runAfterDelay(60, () -> {
                    helper.assertTrue(be.extraGrowths() == c, "en panne : aucune croissance en plus");
                    helper.assertTrue(be.state() == MachineState.FAULT, "en panne attendu, vu " + be.state());
                    helper.assertTrue(cultures(helper) == 24 && terres(helper) == 24, "rien n'est détruit");
                    helper.succeed();
                });
            });
        });
    }

    // --- 5. la coupure ne tue personne ------------------------------------------------------------

    @GameTest(template = "test/plancher", batch = CROISSANCE, setupTicks = 5, timeoutTicks = 500)
    public static void laCoupureNeTuePersonne(GameTestHelper helper) {
        GreenhouseControllerBlockEntity be = bati(helper, true);
        alimenter(be);
        helper.runAfterDelay(60, () -> {
            helper.assertTrue(be.extraGrowths() > 0, "la serre devait avoir poussé avant la coupure (" + be.resume() + ")");
            int cultures = cultures(helper);
            int ages = ages(helper);
            couper(be);
            helper.runAfterDelay(120, () -> {
                helper.assertTrue(cultures(helper) == cultures, "aucune culture perdue : " + cultures + " avant, "
                        + cultures(helper) + " après");
                helper.assertTrue(terres(helper) == 24, "aucune terre perdue");
                helper.assertTrue(ages(helper) >= ages, "aucune culture ne recule");
                helper.assertTrue(be.state() == MachineState.NO_POWER, "sans courant attendu, vu " + be.state());
                helper.succeed();
            });
        });
    }

    // --- 6. plafond par tick et cache -------------------------------------------------------------

    @GameTest(template = "test/plancher", batch = PLAFOND, setupTicks = 5, timeoutTicks = 200)
    public static void lePlafondParTickEtLeCache(GameTestHelper helper) {
        GreenhouseConfig.setForTest(null, 2);
        GreenhouseControllerBlockEntity be = bati(helper, true);
        alimenter(be);
        long avant = be.extraGrowths();
        int scansAvant = be.scans();
        helper.runAfterDelay(30, () -> {
            long extras = be.extraGrowths() - avant;
            // À cette vitesse, 24 cultures demandent bien plus de 2 croissances par tick : le plafond les borne.
            helper.assertTrue(extras <= 2 * 30 && extras >= 2 * 30 - 6, "environ 60 croissances (plafond 2) attendues, vu " + extras + " (" + be.resume() + ")");
            int scans = be.scans() - scansAvant;
            helper.assertTrue(scans <= 1, "le volume n'est pas relu à chaque tick : " + scans + " relevés en 30 ticks");
            helper.succeed();
        });
    }

    // --- 7. l'eau du tuyau ------------------------------------------------------------------------

    @GameTest(template = "test/plancher", batch = BASE, setupTicks = 5, timeoutTicks = 400)
    public static void leauDuTuyauGardeLaTerreHumide(GameTestHelper helper) {
        GreenhouseControllerBlockEntity be = bati(helper, true);
        for (Direction face : Direction.values()) {
            IFluidHandler h = helper.getBlockEntity(CONTROLEUR).getCapability(ForgeCapabilities.FLUID_HANDLER, face).orElseThrow(
                    () -> new IllegalStateException("pas de capacité de fluides"));
            helper.assertTrue(h.fill(new FluidStack(Fluids.WATER, 100), IFluidHandler.FluidAction.SIMULATE) == 0,
                    "l'eau ordinaire est refusée");
            helper.assertTrue(h.fill(new FluidStack(FoodRegistry.POTABLE_WATER.get(), 100),
                    IFluidHandler.FluidAction.SIMULATE) == 100, "l'eau potable entre par " + face);
        }
        IFluidHandler tuyau = be.pipes();
        int recu = tuyau.fill(new FluidStack(FoodRegistry.POTABLE_WATER.get(), 1000), IFluidHandler.FluidAction.EXECUTE);
        helper.assertTrue(recu == 1000, "1000 mB attendus, versés " + recu);
        helper.assertTrue(tuyau.drain(100, IFluidHandler.FluidAction.EXECUTE).isEmpty(), "rien ne sort du réservoir");
        alimenter(be);
        // Les 24 terres du volume sont sèches (humidité 0) : un arrosage les remet à 7 pour 24 x 7 mB.
        helper.runAfterDelay(GreenhouseConfig.moisturePeriod() + 20, () -> {
            for (int x = 1; x <= 5; x++) {
                for (int z = 1; z <= 5; z++) {
                    if (x == 1 && z == 1) {
                        continue; // sous le contrôleur : de la pierre
                    }
                    int h = helper.getBlockState(new BlockPos(x, 0, z)).getValue(FarmBlock.MOISTURE);
                    helper.assertTrue(h >= 6, "terre " + x + "," + z + " humide attendue, humidité " + h);
                }
            }
            helper.assertTrue(be.tank().getFluidAmount() == 1000 - 24 * 7, "168 mB consommés, reste " + be.tank().getFluidAmount());
            // Réservoir vide : rien ne bouge, rien ne meurt.
            be.tank().drain(10000, IFluidHandler.FluidAction.EXECUTE);
            set(helper, new BlockPos(2, 0, 2), Blocks.FARMLAND.defaultBlockState().setValue(FarmBlock.MOISTURE, 0));
            helper.runAfterDelay(GreenhouseConfig.moisturePeriod() + 20, () -> {
                helper.assertTrue(helper.getBlockState(new BlockPos(2, 0, 2)).getValue(FarmBlock.MOISTURE) <= 1,
                        "sans eau, la terre n'est pas arrosée");
                helper.assertTrue(cultures(helper) == 24 && terres(helper) == 24, "rien n'est détruit");
                helper.succeed();
            });
        });
    }

    // --- 8. ouvert à tous, et la réserve à la serre ------------------------------------------------

    @GameTest(template = "test/plancher", batch = BASE, setupTicks = 5, timeoutTicks = 300)
    public static void ouvertATousEtReserveALaSerre(GameTestHelper helper) {
        // Fabrication : jamais à la table ; à l'établi d'ingénieur seulement, et seulement avec Create (comme les autres machines).
        ResourceLocation recetteId = new ResourceLocation("oneforallsurvival", "greenhouse_controller");
        var acces = helper.getLevel().registryAccess();
        var surTable = helper.getLevel().getRecipeManager().getRecipes().stream()
                .filter(r -> r.getResultItem(acces).is(GreenhouseRegistry.CONTROLLER_ITEM.get())).map(r -> r.getId()).toList();
        helper.assertTrue(surTable.isEmpty(), "aucune recette de table ne doit donner le contrôleur : " + surTable);
        var recette = dev.oneforallsurvival.bench.BenchCatalog.current().byId(recetteId);
        if (net.minecraftforge.fml.ModList.get().isLoaded("create")) {
            helper.assertTrue(recette.isPresent() && recette.get().result().is(GreenhouseRegistry.CONTROLLER_ITEM.get())
                    && recette.get().result().getCount() == 1, "la recette du contrôleur manque au catalogue : " + recette);
            helper.assertTrue(recette.get().ingredients().size() == 7, "7 ingrédients attendus, vu " + recette.get().ingredients().size());
            helper.assertTrue(dev.oneforallsurvival.bench.BenchCatalog.current().kindOf(recetteId)
                    .orElse(null) == dev.oneforallsurvival.bench.BenchKind.ENGINEER, "la recette doit être à l'établi d'ingénieur");
        } else {
            helper.assertTrue(recette.isEmpty(), "sans Create, le contrôleur ne se fabrique pas");
        }
        GreenhouseControllerBlockEntity be = bati(helper, false);
        BlockPos abs = helper.absolutePos(CONTROLEUR);
        JoueurDeTest citoyen = JoueurDeTest.rejoindre(helper.getLevel(), "Serre-Citoyen", Vec3.atCenterOf(abs.above(2)));
        citoyen.joueur().setGameMode(net.minecraft.world.level.GameType.SURVIVAL);
        helper.getLevel().getBlockState(abs).use(helper.getLevel(), citoyen.joueur(), InteractionHand.MAIN_HAND,
                new BlockHitResult(Vec3.atCenterOf(abs), Direction.UP, abs, false));
        helper.assertTrue(citoyen.joueur().containerMenu instanceof GreenhouseControllerMenu,
                "un citoyen sans rôle ouvre l'écran de la serre, vu " + citoyen.joueur().containerMenu);
        citoyen.joueur().closeContainer();
        // Une culture réservée : dehors elle ne pousse pas, dans la serre en marche elle pousse.
        Block reservee = ForgeRegistries.BLOCKS.getValue(new ResourceLocation("oneforallsurvival", "dev_serre_only"));
        helper.assertTrue(reservee != null && reservee != Blocks.AIR, "la culture d'essai du tag greenhouse_only manque");
        CropBlock culture = (CropBlock) reservee;
        BlockPos dedans = new BlockPos(4, 1, 4);
        BlockPos dehors = new BlockPos(7, 1, 7);
        set(helper, new BlockPos(4, 0, 4), Blocks.FARMLAND.defaultBlockState());
        set(helper, new BlockPos(7, 0, 7), Blocks.FARMLAND.defaultBlockState());
        set(helper, new BlockPos(7, 2, 7), Blocks.LIGHT.defaultBlockState());
        set(helper, dedans, culture.getStateForAge(0));
        set(helper, dehors, culture.getStateForAge(0));
        be.scanNow();
        alimenter(be);
        helper.runAfterDelay(40, () -> {
            helper.assertTrue(be.state() == MachineState.RUNNING, "en marche attendu, vu " + be.state());
            RandomSource sure = new TirageQuiPousse();
            ServerLevel monde = helper.getLevel();
            for (int i = 0; i < 4; i++) {
                monde.getBlockState(helper.absolutePos(dehors)).randomTick(monde, helper.absolutePos(dehors), sure);
                monde.getBlockState(helper.absolutePos(dedans)).randomTick(monde, helper.absolutePos(dedans), sure);
            }
            int ageDehors = culture.getAge(helper.getBlockState(dehors));
            int ageDedans = culture.getAge(helper.getBlockState(dedans));
            helper.assertTrue(ageDehors == 0, "hors d'une serre, une culture réservée ne pousse pas, âge " + ageDehors);
            helper.assertTrue(ageDedans >= 1, "dans la serre en marche, elle pousse, âge " + ageDedans);
            // Une culture ordinaire pousse partout : le blé du dehors n'est pas réservé.
            set(helper, dehors, Blocks.WHEAT.defaultBlockState());
            for (int i = 0; i < 4; i++) {
                monde.getBlockState(helper.absolutePos(dehors)).randomTick(monde, helper.absolutePos(dehors), sure);
            }
            helper.assertTrue(((CropBlock) Blocks.WHEAT).getAge(helper.getBlockState(dehors)) >= 1,
                    "le blé ordinaire pousse hors d'une serre");
            helper.succeed();
        });
    }
}
