package dev.oneforallsurvival.dev;

import dev.oneforallsurvival.bench.BenchCatalog;
import dev.oneforallsurvival.bench.BenchRecipe;
import dev.oneforallsurvival.hospital.HospitalRegistry;
import dev.oneforallsurvival.repair.GalvanicRecipe;
import java.util.List;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.Ingredient;
import net.minecraft.world.item.crafting.Recipe;
import net.minecraftforge.fml.ModList;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;

/** Le coffret se fabrique à l'établi de l'ingénieur et nulle part ailleurs, comme les autres machines (lot M5, tâche 1). */
@GameTestHolder("oneforallsurvival")
@PrefixGameTestTemplate(false)
public final class CoffretFabricationGameTests {

    private CoffretFabricationGameTests() {}

    @GameTest(template = "test/plancher", batch = "hopital_coffret_recette")
    public static void leCoffretSeFabriqueALEtabliSeulement(GameTestHelper helper) {
        Item coffret = HospitalRegistry.CABINET_ITEM.get();
        ResourceLocation id = new ResourceLocation("oneforallsurvival", "medical_cabinet");
        var access = helper.getLevel().registryAccess();
        List<ResourceLocation> recettes = helper.getLevel().getRecipeManager().getRecipes().stream()
                .filter(r -> r.getResultItem(access).is(coffret)).map(Recipe::getId).toList();
        helper.assertTrue(recettes.isEmpty(), "aucune recette de table ne doit donner le coffret : " + recettes);
        BenchRecipe recette = BenchCatalog.current().byId(id).orElse(null);
        if (!ModList.get().isLoaded("create")) {
            helper.assertTrue(recette == null, "sans Create, le coffret ne se fabrique pas");
            helper.succeed();
            return;
        }
        helper.assertTrue(recette != null, "le coffret est absent du catalogue de l'établi");
        helper.assertTrue(recette.result().is(coffret) && recette.result().getCount() == 1, "la recette donne " + recette.result());
        helper.assertTrue(recette.ingredients().size() == 3, "3 ingrédients attendus (plaque, bobine, colorant), vu " + recette.ingredients().size());
        for (Ingredient ingredient : recette.ingredients()) {
            helper.assertTrue(!GalvanicRecipe.realStacks(ingredient).isEmpty(), "ingrédient sans objet : " + ingredient.toJson());
        }
        helper.assertTrue(recette.ingredients().stream().anyMatch(i -> i.test(new ItemStack(net.minecraft.world.item.Items.RED_DYE))),
                "le colorant rouge (la croix) est exigé");
        helper.succeed();
    }
}
