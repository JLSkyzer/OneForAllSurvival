package dev.oneforallsurvival.police.lock;

import dev.oneforallsurvival.police.PoliceRegistry;
import java.util.UUID;
import javax.annotation.Nullable;
import net.minecraft.core.NonNullList;
import net.minecraft.core.RegistryAccess;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.inventory.CraftingContainer;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.crafting.CraftingBookCategory;
import net.minecraft.world.item.crafting.CustomRecipe;
import net.minecraft.world.item.crafting.RecipeSerializer;
import net.minecraft.world.level.Level;

/** Copie d'une clé sur la table : une clé numérotée et une pépite de fer ; la clé d'origine reste. */
public class KeyCopyRecipe extends CustomRecipe {

    public KeyCopyRecipe(ResourceLocation id, CraftingBookCategory category) {
        super(id, category);
    }

    @Override
    public boolean matches(CraftingContainer grid, Level level) {
        return source(grid) != null;
    }

    @Override
    public ItemStack assemble(CraftingContainer grid, RegistryAccess access) {
        UUID id = source(grid);
        return id == null ? ItemStack.EMPTY : LockCodes.write(new ItemStack(PoliceRegistry.KEY.get()), id);
    }

    @Override
    public NonNullList<ItemStack> getRemainingItems(CraftingContainer grid) {
        NonNullList<ItemStack> left = NonNullList.withSize(grid.getContainerSize(), ItemStack.EMPTY);
        for (int slot = 0; slot < grid.getContainerSize(); slot++) {
            ItemStack stack = grid.getItem(slot);
            if (stack.is(PoliceRegistry.KEY.get())) {
                left.set(slot, stack.copyWithCount(1));
            }
        }
        return left;
    }

    @Override
    public boolean canCraftInDimensions(int width, int height) {
        return width * height >= 2;
    }

    @Override
    public RecipeSerializer<?> getSerializer() {
        return PoliceRegistry.KEY_COPY.get();
    }

    /** Le numéro à copier si la grille contient exactement une clé numérotée et une pépite ; sinon {@code null}. */
    @Nullable
    private static UUID source(CraftingContainer grid) {
        UUID id = null;
        int nuggets = 0;
        for (int slot = 0; slot < grid.getContainerSize(); slot++) {
            ItemStack stack = grid.getItem(slot);
            if (stack.isEmpty()) {
                continue;
            }
            if (stack.is(Items.IRON_NUGGET)) {
                nuggets++;
            } else if (stack.is(PoliceRegistry.KEY.get()) && id == null && LockCodes.read(stack) != null) {
                id = LockCodes.read(stack);
            } else {
                return null;
            }
        }
        return nuggets == 1 ? id : null;
    }
}
