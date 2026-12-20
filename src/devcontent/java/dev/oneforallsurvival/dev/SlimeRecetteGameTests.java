package dev.oneforallsurvival.dev;

import java.util.List;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.CraftingContainer;
import net.minecraft.world.inventory.TransientCraftingContainer;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.crafting.CraftingRecipe;
import net.minecraft.world.item.crafting.RecipeType;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;

/** La boule de slime se fabrique à la table : 2 lianes et 1 graine de pastèque, sans forme (demande de Killian). */
@GameTestHolder("oneforallsurvival")
@PrefixGameTestTemplate(false)
public final class SlimeRecetteGameTests {

    private static final ResourceLocation RECETTE = new ResourceLocation("oneforallsurvival", "slime_ball");

    private SlimeRecetteGameTests() {}

    private static CraftingContainer grille(Item... cases) {
        TransientCraftingContainer table = new TransientCraftingContainer(new AbstractContainerMenu(null, -1) {
            @Override
            public ItemStack quickMoveStack(Player joueur, int index) {
                return ItemStack.EMPTY;
            }

            @Override
            public boolean stillValid(Player joueur) {
                return true;
            }
        }, 3, 3);
        for (int i = 0; i < cases.length; i++) {
            table.setItem(i, cases[i] == null ? ItemStack.EMPTY : new ItemStack(cases[i]));
        }
        return table;
    }

    @GameTest(template = "test/plancher")
    public static void deuxLianesEtUneGraineDePastequeDonnentUneBouleDeSlime(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        var manager = level.getRecipeManager();
        helper.assertTrue(manager.byKey(RECETTE).isPresent(), "la recette doit être au gestionnaire");
        // Sans forme : dans n'importe quel ordre et n'importe quelle case.
        for (CraftingContainer table : List.of(
                grille(Items.VINE, Items.VINE, Items.MELON_SEEDS),
                grille(Items.MELON_SEEDS, null, Items.VINE, null, null, null, null, null, Items.VINE))) {
            List<CraftingRecipe> trouvees = manager.getRecipesFor(RecipeType.CRAFTING, table, level);
            helper.assertTrue(trouvees.size() == 1, "une seule recette doit répondre, vu " + trouvees.stream()
                    .map(r -> r.getId().toString()).toList());
            ItemStack fait = trouvees.get(0).assemble(table, level.registryAccess());
            helper.assertTrue(fait.is(Items.SLIME_BALL) && fait.getCount() == 1, "résultat : " + fait);
        }
        // Témoins : une seule liane, ou pas de graine, ne donne pas de boule de slime.
        for (CraftingContainer table : List.of(grille(Items.VINE, Items.MELON_SEEDS), grille(Items.VINE, Items.VINE))) {
            for (CraftingRecipe r : manager.getRecipesFor(RecipeType.CRAFTING, table, level)) {
                helper.assertTrue(!r.assemble(table, level.registryAccess()).is(Items.SLIME_BALL),
                        "pas de boule de slime avec " + table);
            }
        }
        helper.succeed();
    }
}
