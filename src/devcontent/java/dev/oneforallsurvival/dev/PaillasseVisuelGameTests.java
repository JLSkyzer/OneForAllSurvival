package dev.oneforallsurvival.dev;

import com.google.gson.JsonObject;
import dev.oneforallsurvival.bench.BenchCatalog;
import dev.oneforallsurvival.bench.BenchKind;
import dev.oneforallsurvival.bench.BenchRegistry;
import dev.oneforallsurvival.bench.JobBenchBlock;
import dev.oneforallsurvival.machine.ElectricMachineBlock;
import dev.oneforallsurvival.machine.MachineState;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.CreativeModeTab;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.Ingredient;
import net.minecraft.world.item.crafting.Recipe;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.shapes.BooleanOp;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;

/** La paillasse du médecin vue du monde : recette, récupération, états, lumière, forme et onglet créatif. */
@GameTestHolder("oneforallsurvival")
@PrefixGameTestTemplate(false)
public final class PaillasseVisuelGameTests {

    private static final String LOT = "paillasse_visuel";
    private static final ResourceLocation RECETTE = new ResourceLocation("oneforallsurvival", "doctor_bench");
    private static final BlockPos POS = new BlockPos(1, 1, 1);

    private PaillasseVisuelGameTests() {}

    private static Block paillasse() {
        return BenchRegistry.block(BenchKind.DOCTOR);
    }

    @GameTest(template = "test/plancher", batch = LOT)
    public static void laRecetteResteALaTableEtNeDemandeQueDuVanilla(GameTestHelper helper) {
        Recipe<?> recette = helper.getLevel().getServer().getRecipeManager().byKey(RECETTE).orElse(null);
        helper.assertTrue(recette != null, "la recette de la paillasse a quitté la table");
        helper.assertTrue(BenchCatalog.current().byId(RECETTE).isEmpty(), "la recette de la paillasse est à un établi");
        helper.assertTrue(recette.getResultItem(helper.getLevel().registryAccess())
                .is(BenchRegistry.item(BenchKind.DOCTOR)), "résultat inattendu");
        List<String> demandes = new ArrayList<>();
        for (Ingredient i : recette.getIngredients()) {
            if (!i.isEmpty()) {
                JsonObject json = i.toJson().getAsJsonObject();
                demandes.add(json.get("item").getAsString());
            }
        }
        demandes.sort(null);
        helper.assertTrue(demandes.equals(List.of("minecraft:glass", "minecraft:glass", "minecraft:iron_bars",
                "minecraft:iron_bars", "minecraft:paper", "minecraft:quartz", "minecraft:quartz", "minecraft:quartz",
                "minecraft:water_bucket")), "ingrédients : " + demandes);
        helper.succeed();
    }

    @GameTest(template = "test/plancher", batch = LOT)
    public static void casserLaPaillasseLaRend(GameTestHelper helper) {
        helper.setBlock(POS, paillasse());
        List<ItemStack> butin = Block.getDrops(helper.getBlockState(POS), helper.getLevel(), helper.absolutePos(POS),
                helper.getBlockEntity(POS));
        helper.assertTrue(butin.size() == 1 && butin.get(0).is(BenchRegistry.item(BenchKind.DOCTOR))
                && butin.get(0).getCount() == 1, "butin : " + butin);
        helper.succeed();
    }

    @GameTest(template = "test/plancher", batch = LOT)
    public static void quatreEtatsQuatreCotesEtUneSeuleLumiere(GameTestHelper helper) {
        helper.setBlock(POS, paillasse());
        BlockEntity avant = helper.getBlockEntity(POS);
        helper.assertTrue(avant != null, "pas de block entity");
        BlockPos abs = helper.absolutePos(POS);
        for (Direction d : Direction.Plane.HORIZONTAL) {
            for (MachineState s : MachineState.values()) {
                helper.getLevel().setBlock(abs, helper.getBlockState(POS).setValue(JobBenchBlock.FACING, d)
                        .setValue(ElectricMachineBlock.STATE, s), Block.UPDATE_CLIENTS);
                helper.assertTrue(helper.getBlockEntity(POS) == avant, "le block entity a changé pour " + d + " " + s);
                int lumiere = helper.getBlockState(POS).getLightEmission(helper.getLevel(), abs);
                helper.assertTrue(lumiere == (s == MachineState.RUNNING ? 10 : 0),
                        "lumière " + lumiere + " pour l'état " + s);
            }
        }
        helper.succeed();
    }

    /** Des points écrits en clair pour chaque côté : la lampe, le pilulier du plateau et le miroir de la lampe. */
    @GameTest(template = "test/plancher", batch = LOT)
    public static void laFormeSuitLOrientation(GameTestHelper helper) {
        // Au nord : lampe autour de (14,5 ; 14 ; 13), pilulier autour de (9,75 ; 13,25 ; 3,75).
        verifier(helper, Direction.NORTH, new double[] {14.5, 14, 13}, new double[] {9.75, 13.25, 3.75},
                new double[] {1.5, 14, 13});
        verifier(helper, Direction.EAST, new double[] {3, 14, 14.5}, new double[] {12.25, 13.25, 9.75},
                new double[] {3, 14, 1.5});
        verifier(helper, Direction.SOUTH, new double[] {1.5, 14, 3}, new double[] {6.25, 13.25, 12.25},
                new double[] {14.5, 14, 3});
        verifier(helper, Direction.WEST, new double[] {13, 14, 1.5}, new double[] {3.75, 13.25, 6.25},
                new double[] {13, 14, 14.5});
        // Au-dessus de la trousse, sous le plan de travail : le dessous reste ouvert.
        VoxelShape nord = paillasse().defaultBlockState().setValue(JobBenchBlock.FACING, Direction.NORTH)
                .getShape(helper.getLevel(), helper.absolutePos(POS));
        helper.assertTrue(!touche(nord, new double[] {5, 9, 8}), "dessous bouché");
        helper.succeed();
    }

    private static void verifier(GameTestHelper helper, Direction d, double[] lampe, double[] pilulier,
            double[] miroir) {
        BlockState etat = paillasse().defaultBlockState().setValue(JobBenchBlock.FACING, d);
        VoxelShape forme = etat.getShape(helper.getLevel(), helper.absolutePos(POS));
        VoxelShape collision = etat.getCollisionShape(helper.getLevel(), helper.absolutePos(POS));
        helper.assertTrue(!Shapes.joinIsNotEmpty(forme, collision, BooleanOp.NOT_SAME), "collision différente, " + d);
        helper.assertTrue(forme.min(Direction.Axis.Y) == 0.0 && forme.max(Direction.Axis.Y) == 1.0
                && forme.min(Direction.Axis.X) == 0.0 && forme.max(Direction.Axis.X) == 1.0
                && forme.min(Direction.Axis.Z) == 0.0 && forme.max(Direction.Axis.Z) == 1.0,
                "emprise " + d + " : " + forme.bounds());
        helper.assertTrue(touche(forme, lampe), "lampe absente, " + d);
        helper.assertTrue(!touche(forme, miroir), "lampe en miroir, " + d);
        helper.assertTrue(touche(forme, pilulier), "pilulier absent, " + d);
    }

    private static boolean touche(VoxelShape forme, double[] p) {
        return Shapes.joinIsNotEmpty(forme,
                Block.box(p[0] - 0.1, p[1] - 0.1, p[2] - 0.1, p[0] + 0.1, p[1] + 0.1, p[2] + 0.1), BooleanOp.AND);
    }

    @GameTest(template = "test/plancher", batch = LOT)
    public static void laPaillasseEstDansLOngletCreatif(GameTestHelper helper) {
        CreativeModeTab onglet = BenchRegistry.TAB.get();
        onglet.buildContents(new CreativeModeTab.ItemDisplayParameters(
                helper.getLevel().enabledFeatures(), false, helper.getLevel().registryAccess()));
        helper.assertTrue(onglet.getDisplayItems().stream()
                .anyMatch(s -> s.is(BenchRegistry.item(BenchKind.DOCTOR))), "paillasse absente de l'onglet");
        helper.succeed();
    }
}
