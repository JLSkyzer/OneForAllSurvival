package dev.oneforallsurvival.farm;

import net.minecraft.world.item.ItemStack;
import net.minecraftforge.items.IItemHandlerModifiable;
import net.minecraftforge.items.wrapper.RangedWrapper;
import org.jetbrains.annotations.NotNull;

/** Ce que voient trémies et entonnoirs d'une mangeoire : on y dépose, on n'y reprend rien. */
final class InsertOnlyHandler extends RangedWrapper {

    InsertOnlyHandler(IItemHandlerModifiable handler) {
        super(handler, 0, handler.getSlots());
    }

    @NotNull
    @Override
    public ItemStack extractItem(int slot, int amount, boolean simulate) {
        return ItemStack.EMPTY;
    }
}
