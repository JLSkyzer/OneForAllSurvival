package dev.oneforallsurvival.dev;

import dev.oneforallsurvival.bench.BenchCatalog;
import dev.oneforallsurvival.bench.BenchKind;
import dev.oneforallsurvival.bench.BenchOverrides;
import dev.oneforallsurvival.bench.BenchTimes;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;
import net.minecraft.core.NonNullList;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.CraftingContainer;
import net.minecraft.world.inventory.TransientCraftingContainer;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.crafting.CraftingBookCategory;
import net.minecraft.world.item.crafting.Ingredient;
import net.minecraft.world.item.crafting.Recipe;
import net.minecraft.world.item.crafting.RecipeManager;
import net.minecraft.world.item.crafting.RecipeType;
import net.minecraft.world.item.crafting.ShapelessRecipe;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;

/**
 * Ce qui quitte la table pour la paillasse, ce qui y reste et ce qui disparaît (lot M3, tâche 4), sur des recettes
 * d'essai : le pack complet est vérifié par {@link PackGameTests}. Dans ces essais, les mods du médecin sont ceux de
 * vanilla, et {@code minecraft:flint} porte le tag {@code table_decor} par celui du contenu d'essai.
 */
@GameTestHolder("oneforallsurvival")
@PrefixGameTestTemplate(false)
public final class PaillasseCatalogueGameTests {

    private static final String LOT = "paillasse_catalogue";
    private static final BenchTimes.Params DUREES = new BenchTimes.Params(4, 1, 600);

    private PaillasseCatalogueGameTests() {}

    private static Recipe<?> sansForme(String nom, Item resultat, Item ingredient) {
        NonNullList<Ingredient> liste = NonNullList.create();
        liste.add(Ingredient.of(ingredient));
        return new ShapelessRecipe(new ResourceLocation("oneforallsurvival", nom), "", CraftingBookCategory.MISC,
                new ItemStack(resultat), liste);
    }

    private static RecipeManager manager(Recipe<?>... recettes) {
        RecipeManager manager = new RecipeManager();
        manager.replaceRecipes(List.of(recettes));
        return manager;
    }

    private static BenchCatalog extraire(GameTestHelper helper, RecipeManager manager,
            Map<ResourceLocation, List<BenchOverrides.Surcharge>> surcharges) {
        return BenchCatalog.extract(manager, helper.getLevel().registryAccess(),
                Map.of(BenchKind.ENGINEER, Set.of("rien"), BenchKind.DOCTOR, Set.of("minecraft")), Set.of(), Set.of(),
                surcharges, DUREES);
    }

    private static List<String> ids(BenchCatalog catalogue, BenchKind kind) {
        return catalogue.recipes(kind).stream().map(r -> r.id().getPath()).sorted().toList();
    }

    private static List<String> table(RecipeManager manager) {
        return manager.getRecipes().stream().map(r -> r.getId().getPath()).sorted().toList();
    }

    @GameTest(template = "test/plancher", batch = LOT)
    public static void uneRecetteDuMedecinQuitteLaTable(GameTestHelper helper) {
        RecipeManager manager = manager(sansForme("r_soin", Items.PAPER, Items.SUGAR_CANE));
        BenchCatalog catalogue = extraire(helper, manager, Map.of());
        helper.assertTrue(ids(catalogue, BenchKind.DOCTOR).equals(List.of("r_soin")),
                "médecin : " + ids(catalogue, BenchKind.DOCTOR));
        helper.assertTrue(catalogue.recipes(BenchKind.ENGINEER).isEmpty(), "l'ingénieur ne la voit pas");
        helper.assertTrue(table(manager).isEmpty(), "table : " + table(manager));
        helper.succeed();
    }

    @GameTest(template = "test/plancher", batch = LOT)
    public static void leDecorResteSurLaTable(GameTestHelper helper) {
        RecipeManager manager = manager(sansForme("r_decor", Items.FLINT, Items.GRAVEL),
                sansForme("r_soin", Items.PAPER, Items.SUGAR_CANE));
        BenchCatalog catalogue = extraire(helper, manager, Map.of());
        helper.assertTrue(table(manager).equals(List.of("r_decor")), "table : " + table(manager));
        helper.assertTrue(ids(catalogue, BenchKind.DOCTOR).equals(List.of("r_soin")),
                "médecin : " + ids(catalogue, BenchKind.DOCTOR));
        helper.succeed();
    }

    @GameTest(template = "test/plancher", batch = LOT)
    public static void lesSeptObjetsRetiresSontCaches(GameTestHelper helper) {
        List<String> montres = new ArrayList<>();
        for (String nom : List.of("phone", "tablet", "computer", "computer_chip", "doctor_spawn_egg",
                "nurse_spawn_egg", "blood_type_tester")) {
            var surcharges = BenchOverrides.current().getOrDefault(new ResourceLocation("hospitals", nom), List.of());
            if (surcharges.stream().noneMatch(o -> Boolean.TRUE.equals(o.hidden()))) {
                montres.add(nom);
            }
        }
        helper.assertTrue(montres.isEmpty(), "aucune surcharge hidden pour " + montres);
        helper.succeed();
    }

    @GameTest(template = "test/plancher", batch = LOT)
    public static void uneRecetteCacheeNEstNiAuCatalogueNiALaTable(GameTestHelper helper) {
        RecipeManager manager = manager(sansForme("r_cachee", Items.PAPER, Items.SUGAR_CANE));
        ResourceLocation papier = new ResourceLocation("paper");
        BenchCatalog catalogue = extraire(helper, manager, Map.of(papier, List.of(new BenchOverrides.Surcharge(
                new ResourceLocation("oneforallsurvival", "essai"), papier, null, null, true))));
        helper.assertTrue(catalogue.recipes().isEmpty(), "catalogue : " + catalogue.recipes());
        helper.assertTrue(table(manager).isEmpty(), "table : " + table(manager));
        helper.succeed();
    }

    /** L'assembleur mécanique de Create cherche ses recettes de table au même endroit que l'établi vanilla. */
    @GameTest(template = "test/plancher", batch = LOT)
    public static void unAssembleurMecaniqueNeVoitPlusLaRecette(GameTestHelper helper) {
        RecipeManager manager = manager(sansForme("r_soin", Items.PAPER, Items.SUGAR_CANE));
        CraftingContainer grille = grille();
        grille.setItem(0, new ItemStack(Items.SUGAR_CANE));
        helper.assertTrue(manager.getRecipeFor(RecipeType.CRAFTING, grille, helper.getLevel()).isPresent(),
                "témoin : la recette se trouve avant l'extraction");
        extraire(helper, manager, Map.of());
        helper.assertTrue(manager.getRecipeFor(RecipeType.CRAFTING, grille, helper.getLevel()).isEmpty(),
                "la recette du médecin se fabrique encore");
        helper.succeed();
    }

    /** Une grille de table 3 sur 3, hors de tout écran. */
    static CraftingContainer grille() {
        return new TransientCraftingContainer(new AbstractContainerMenu(null, -1) {
            @Override
            public ItemStack quickMoveStack(Player player, int index) {
                return ItemStack.EMPTY;
            }

            @Override
            public boolean stillValid(Player player) {
                return false;
            }
        }, 3, 3);
    }
}
