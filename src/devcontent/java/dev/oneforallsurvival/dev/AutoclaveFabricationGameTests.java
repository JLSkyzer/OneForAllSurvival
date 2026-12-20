package dev.oneforallsurvival.dev;

import dev.oneforallsurvival.bench.BenchCatalog;
import dev.oneforallsurvival.bench.BenchRecipe;
import dev.oneforallsurvival.hospital.HospitalConfig;
import dev.oneforallsurvival.hospital.HospitalRegistry;
import dev.oneforallsurvival.machine.ElectricMachineBlockEntity;
import dev.oneforallsurvival.repair.GalvanicRecipe;
import java.util.List;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.crafting.Ingredient;
import net.minecraft.world.item.crafting.Recipe;
import net.minecraftforge.common.ForgeConfigSpec;
import net.minecraftforge.fml.ModList;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;

/** L'autoclave se fabrique à l'établi de l'ingénieur et nulle part ailleurs ; ses réglages ne dépassent jamais ce qu'elle reçoit. */
@GameTestHolder("oneforallsurvival")
@PrefixGameTestTemplate(false)
public final class AutoclaveFabricationGameTests {

    private AutoclaveFabricationGameTests() {}

    @GameTest(template = "test/plancher", batch = "hopital_autoclave_recette")
    public static void lAutoclaveSeFabriqueALEtabliSeulement(GameTestHelper helper) {
        Item autoclave = HospitalRegistry.AUTOCLAVE_ITEM.get();
        ResourceLocation id = new ResourceLocation("oneforallsurvival", "autoclave");
        var access = helper.getLevel().registryAccess();
        List<ResourceLocation> recettes = helper.getLevel().getRecipeManager().getRecipes().stream()
                .filter(r -> r.getResultItem(access).is(autoclave)).map(Recipe::getId).toList();
        helper.assertTrue(recettes.isEmpty(), "aucune recette de table ne doit donner l'autoclave : " + recettes);
        BenchRecipe recette = BenchCatalog.current().byId(id).orElse(null);
        if (!ModList.get().isLoaded("create")) {
            helper.assertTrue(recette == null, "sans Create, l'autoclave ne se fabrique pas");
            helper.succeed();
            return;
        }
        helper.assertTrue(recette != null, "l'autoclave est absent du catalogue de l'établi");
        helper.assertTrue(recette.result().is(autoclave) && recette.result().getCount() == 1, "la recette donne " + recette.result());
        helper.assertTrue(recette.ingredients().size() == 3, "3 ingrédients attendus (marmite, plaque, bobine), vu " + recette.ingredients().size());
        for (Ingredient ingredient : recette.ingredients()) {
            helper.assertTrue(!GalvanicRecipe.realStacks(ingredient).isEmpty(), "ingrédient sans objet : " + ingredient.toJson());
        }
        helper.assertTrue(recette.ingredients().stream().anyMatch(i -> i.test(new ItemStack(Items.CAULDRON))),
                "la marmite (le corps de l'autoclave) est exigée");
        helper.succeed();
    }

    /** La consommation réglable ne dépasse pas ce que la réserve reçoit (200), et la réserve tient sur 16 bits (menu). */
    @GameTest(template = "test/plancher", batch = "hopital_autoclave_recette")
    public static void laConfigNeDepasseJamaisLaReception(GameTestHelper helper) {
        Object energie = HospitalConfig.SPEC.getSpec().get(List.of("hospital", "autoclaveEnergy"));
        helper.assertTrue(energie instanceof ForgeConfigSpec.ValueSpec, "réglage autoclaveEnergy introuvable : " + energie);
        Object max = ((ForgeConfigSpec.ValueSpec) energie).getRange().getMax();
        helper.assertTrue(max instanceof Integer m && m <= ElectricMachineBlockEntity.TOWN_MAX_RECEIVE,
                "autoclaveEnergy doit être borné à la réception, borne vue " + max);
        Object capacite = HospitalConfig.SPEC.getSpec().get(List.of("hospital", "autoclaveCapacity"));
        helper.assertTrue(capacite instanceof ForgeConfigSpec.ValueSpec, "réglage autoclaveCapacity introuvable : " + capacite);
        Object maxCapacite = ((ForgeConfigSpec.ValueSpec) capacite).getRange().getMax();
        helper.assertTrue(maxCapacite instanceof Integer c && c <= Short.MAX_VALUE,
                "autoclaveCapacity doit tenir sur 16 bits (nombre du menu), borne vue " + maxCapacite);
        helper.succeed();
    }
}
