package dev.oneforallsurvival.farm.granary;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.CraftingRecipe;
import net.minecraft.world.item.crafting.Ingredient;
import net.minecraft.world.item.crafting.RecipeType;
import net.minecraftforge.event.AddReloadListenerEvent;

/**
 * La forme de base d'une réserve : une botte de foin vaut neuf blés, une caisse neuf légumes, un sac neuf riz. Lue des
 * recettes elles-mêmes (compacter et décompacter, par quatre ou par neuf), si bien qu'un mod ajouté est couvert sans
 * réglage. Sert à la dette du marché : changer de forme ce qu'on a retiré ne le fait pas repayer.
 */
public final class GranaryCompression {

    /** @param factor le nombre d'unités de {@code item} que vaut un objet */
    public record Base(Item item, int factor) {}

    private static final Map<Item, Base> CACHE = new HashMap<>();

    private GranaryCompression() {}

    /** Les recettes rechargées : tout se relit. Branché sur le bus de Forge. */
    public static void onReload(AddReloadListenerEvent event) {
        CACHE.clear();
    }

    public static Base of(MinecraftServer server, Item item) {
        return CACHE.computeIfAbsent(item, i -> find(server, i));
    }

    private static Base find(MinecraftServer server, Item packed) {
        List<CraftingRecipe> recipes = server.getRecipeManager().getAllRecipesFor(RecipeType.CRAFTING);
        ItemStack probe = new ItemStack(packed);
        for (CraftingRecipe unpack : recipes) {
            List<Ingredient> in = filled(unpack);
            if (in.size() != 1 || !in.get(0).test(probe)) {
                continue;
            }
            ItemStack out = unpack.getResultItem(server.registryAccess());
            int n = out.getCount();
            if ((n == 4 || n == 9) && !out.is(packed) && packs(server, recipes, out.getItem(), n, packed)) {
                return new Base(out.getItem(), n);
            }
        }
        return new Base(packed, 1);
    }

    /** Une recette refait-elle un {@code packed} avec {@code n} exemplaires de {@code unit} ? */
    private static boolean packs(MinecraftServer server, List<CraftingRecipe> recipes, Item unit, int n, Item packed) {
        ItemStack probe = new ItemStack(unit);
        for (CraftingRecipe pack : recipes) {
            ItemStack out = pack.getResultItem(server.registryAccess());
            if (out.is(packed) && out.getCount() == 1) {
                List<Ingredient> in = filled(pack);
                if (in.size() == n && in.stream().allMatch(i -> i.test(probe))) {
                    return true;
                }
            }
        }
        return false;
    }

    private static List<Ingredient> filled(CraftingRecipe recipe) {
        return recipe.getIngredients().stream().filter(i -> !i.isEmpty()).toList();
    }
}
