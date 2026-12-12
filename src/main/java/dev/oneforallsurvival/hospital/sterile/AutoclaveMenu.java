package dev.oneforallsurvival.hospital.sterile;

import dev.oneforallsurvival.food.FoodRegistry;
import dev.oneforallsurvival.hospital.HospitalRegistry;
import javax.annotation.Nullable;
import net.minecraft.core.BlockPos;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.ContainerData;
import net.minecraft.world.inventory.SimpleContainerData;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.items.IItemHandlerModifiable;
import net.minecraftforge.items.ItemStackHandler;
import net.minecraftforge.items.SlotItemHandler;

/**
 * Le menu de l'autoclave : ses dix cases, l'inventaire du joueur et huit nombres suivis par le serveur (énergie,
 * capacité, état, eau, progression, durée du cycle, instruments sales, coût en eau). Les huit cases d'instruments ne
 * reçoivent que des instruments (sales ou stériles), la case d'entrée que des bouteilles d'eau potable ; la bouteille
 * de verre rendue se reprend à la main.
 */
public final class AutoclaveMenu extends AbstractContainerMenu {

    /** Distance maximale du joueur à la machine, au carré. */
    private static final double MAX_DISTANCE_SQR = 64;
    private static final int INVENTORY_SLOTS = 36;
    private static final int COLUMNS = 9;

    // Positions (pixels du menu), partagées avec l'écran.
    public static final int INSTRUMENTS_X = 34;
    public static final int INSTRUMENTS_Y = 20;
    public static final int BOTTLE_X = 126;
    public static final int BOTTLE_IN_Y = 20;
    public static final int BOTTLE_OUT_Y = 38;
    public static final int INVENTORY_Y = 118;
    public static final int HOTBAR_Y = 176;

    private final BlockPos pos;
    private final ContainerData data;
    /** La vraie machine côté serveur, {@code null} côté client : sert à voir si elle a été retirée du monde. */
    @Nullable
    private final AutoclaveBlockEntity entity;

    /** Côté serveur : les cases et les nombres de la vraie machine. */
    public AutoclaveMenu(int containerId, Inventory inventory, AutoclaveBlockEntity be, BlockPos pos) {
        this(containerId, inventory, be.inventory(), be.data(), pos, be::setChanged, be);
    }

    /** Côté client : des cases vides que le serveur remplit, et des nombres qu'il tient à jour. */
    public static AutoclaveMenu fromNetwork(int containerId, Inventory inventory, FriendlyByteBuf buf) {
        return new AutoclaveMenu(containerId, inventory, new ItemStackHandler(AutoclaveBlockEntity.SLOTS),
                new SimpleContainerData(AutoclaveBlockEntity.DATA_COUNT), buf.readBlockPos(), () -> {}, null);
    }

    private AutoclaveMenu(int containerId, Inventory inventory, IItemHandlerModifiable machine, ContainerData data,
            BlockPos pos, Runnable onChanged, @Nullable AutoclaveBlockEntity entity) {
        super(HospitalRegistry.AUTOCLAVE_MENU.get(), containerId);
        this.entity = entity;
        this.pos = pos.immutable();
        this.data = data;
        for (int i = 0; i < AutoclaveBlockEntity.INSTRUMENT_SLOTS; i++) {
            addSlot(new MachineSlot(machine, i, INSTRUMENTS_X + (i % 4) * 18, INSTRUMENTS_Y + (i / 4) * 18, onChanged));
        }
        addSlot(new MachineSlot(machine, AutoclaveBlockEntity.SLOT_BOTTLE_IN, BOTTLE_X, BOTTLE_IN_Y, onChanged));
        addSlot(new MachineSlot(machine, AutoclaveBlockEntity.SLOT_BOTTLE_OUT, BOTTLE_X, BOTTLE_OUT_Y, onChanged));
        for (int row = 0; row < 3; row++) {
            for (int col = 0; col < COLUMNS; col++) {
                addSlot(new Slot(inventory, 9 + row * COLUMNS + col, 8 + col * 18, INVENTORY_Y + row * 18));
            }
        }
        for (int col = 0; col < COLUMNS; col++) {
            addSlot(new Slot(inventory, col, 8 + col * 18, HOTBAR_Y));
        }
        addDataSlots(data);
    }

    /**
     * Une case de la machine. {@code moveItemStackTo} change les piles en place puis appelle {@link #setChanged} :
     * sans ce crochet, la machine ne saurait pas qu'elle doit se sauvegarder. Ce qui entre est jugé comme par les
     * trémies : les huit premières cases des instruments, la neuvième une bouteille d'eau potable, la dernière rien.
     */
    private static final class MachineSlot extends SlotItemHandler {

        private final int index;
        private final Runnable onChanged;

        MachineSlot(IItemHandlerModifiable handler, int index, int x, int y, Runnable onChanged) {
            super(handler, index, x, y);
            this.index = index;
            this.onChanged = onChanged;
        }

        @Override
        public boolean mayPlace(ItemStack stack) {
            if (index < AutoclaveBlockEntity.INSTRUMENT_SLOTS) {
                return Sterility.isInstrument(stack);
            }
            return index == AutoclaveBlockEntity.SLOT_BOTTLE_IN && stack.is(FoodRegistry.POTABLE_WATER_BOTTLE.get());
        }

        @Override
        public void setChanged() {
            onChanged.run();
        }
    }

    public int energy() {
        return data.get(AutoclaveBlockEntity.DATA_ENERGY);
    }

    public int capacity() {
        return data.get(AutoclaveBlockEntity.DATA_CAPACITY);
    }

    /** Position de l'état dans {@link dev.oneforallsurvival.machine.MachineState#values()}. */
    public int stateOrdinal() {
        return data.get(AutoclaveBlockEntity.DATA_STATE);
    }

    public int waterAmount() {
        return data.get(AutoclaveBlockEntity.DATA_WATER);
    }

    public int progress() {
        return data.get(AutoclaveBlockEntity.DATA_PROGRESS);
    }

    public int cycleLength() {
        return data.get(AutoclaveBlockEntity.DATA_CYCLE);
    }

    public int dirtyCount() {
        return data.get(AutoclaveBlockEntity.DATA_DIRTY);
    }

    public int waterCost() {
        return data.get(AutoclaveBlockEntity.DATA_COST);
    }

    @Override
    public ItemStack quickMoveStack(Player player, int index) {
        Slot slot = slots.get(index);
        if (!slot.hasItem()) {
            return ItemStack.EMPTY;
        }
        ItemStack stack = slot.getItem();
        ItemStack copy = stack.copy();
        boolean moved;
        if (index < AutoclaveBlockEntity.SLOTS) {
            moved = moveItemStackTo(stack, AutoclaveBlockEntity.SLOTS, AutoclaveBlockEntity.SLOTS + INVENTORY_SLOTS, true);
        } else {
            // Chaque case de la machine refuse ce qui n'est pas pour elle (mayPlace) : les instruments, puis la bouteille.
            moved = moveItemStackTo(stack, 0, AutoclaveBlockEntity.SLOT_BOTTLE_IN + 1, false);
        }
        if (!moved) {
            return ItemStack.EMPTY;
        }
        if (stack.isEmpty()) {
            slot.setByPlayer(ItemStack.EMPTY);
        } else {
            slot.setChanged();
        }
        if (stack.getCount() == copy.getCount()) {
            return ItemStack.EMPTY;
        }
        slot.onTake(player, stack);
        return copy;
    }

    @Override
    public boolean stillValid(Player player) {
        // Une machine cassée puis reposée au même endroit passe le contrôle du bloc : seule l'instance trahit le remplacement.
        if (entity != null && entity.isRemoved()) {
            return false;
        }
        return player.level().getBlockState(pos).is(HospitalRegistry.AUTOCLAVE.get())
                && player.distanceToSqr(Vec3.atCenterOf(pos)) <= MAX_DISTANCE_SQR;
    }
}
