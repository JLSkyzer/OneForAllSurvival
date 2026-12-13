package dev.oneforallsurvival.police.lock;

import java.util.function.BooleanSupplier;
import net.minecraft.world.item.ItemStack;
import net.minecraftforge.items.IItemHandler;
import net.minecraftforge.items.IItemHandlerModifiable;

/**
 * La capacité d'un coffre ou d'un tonneau, sous serrure : on y verse (entonnoir, tuyau), rien n'en sort. L'état se lit
 * à chaque appel : une capacité gardée en cache par un tuyau posé avant la serrure la respecte aussi.
 */
public final class LockedItemHandler implements IItemHandlerModifiable {

    private final IItemHandler inner;
    private final BooleanSupplier shut;

    public LockedItemHandler(IItemHandler inner, BooleanSupplier shut) {
        this.inner = inner;
        this.shut = shut;
    }

    @Override
    public int getSlots() {
        return inner.getSlots();
    }

    @Override
    public ItemStack getStackInSlot(int slot) {
        return inner.getStackInSlot(slot);
    }

    @Override
    public ItemStack insertItem(int slot, ItemStack stack, boolean simulate) {
        return inner.insertItem(slot, stack, simulate);
    }

    @Override
    public ItemStack extractItem(int slot, int amount, boolean simulate) {
        return shut.getAsBoolean() ? ItemStack.EMPTY : inner.extractItem(slot, amount, simulate);
    }

    @Override
    public int getSlotLimit(int slot) {
        return inner.getSlotLimit(slot);
    }

    @Override
    public boolean isItemValid(int slot, ItemStack stack) {
        return inner.isItemValid(slot, stack);
    }

    @Override
    public void setStackInSlot(int slot, ItemStack stack) {
        if (!shut.getAsBoolean() && inner instanceof IItemHandlerModifiable modifiable) {
            modifiable.setStackInSlot(slot, stack);
        }
    }
}
