package dev.oneforallsurvival.food;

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
import net.minecraftforge.items.IItemHandler;
import net.minecraftforge.items.ItemStackHandler;
import net.minecraftforge.items.SlotItemHandler;

/** Le menu du fumoir à bois : quatre aliments, quatre sorties, le bois, le sel, l'inventaire du joueur. */
public final class SmokerMenu extends AbstractContainerMenu {

    private static final double MAX_DISTANCE_SQR = 64;
    private static final int SMOKER_SLOTS = SmokerBlockEntity.SLOTS;
    private static final int INVENTORY_SLOTS = 36;

    public static final int LANE_X = 17;
    public static final int LANE_DX = 38;
    public static final int INPUT_Y = 20;
    public static final int OUTPUT_Y = 52;
    public static final int FUEL_X = 17;
    public static final int FUEL_Y = 84;
    public static final int SALT_X = 93;
    public static final int SALT_Y = 84;

    private final BlockPos pos;
    private final ContainerData data;
    @Nullable
    private final SmokerBlockEntity entity;

    public SmokerMenu(int containerId, Inventory inventory, SmokerBlockEntity be, BlockPos pos) {
        this(containerId, inventory, be.inventory(), be.data(), pos, be::setChanged, be);
    }

    public static SmokerMenu fromNetwork(int containerId, Inventory inventory, FriendlyByteBuf buf) {
        return new SmokerMenu(containerId, inventory, new ItemStackHandler(SMOKER_SLOTS),
                new SimpleContainerData(SmokerBlockEntity.DATA_COUNT), buf.readBlockPos(), () -> {}, null);
    }

    private SmokerMenu(int containerId, Inventory inventory, IItemHandler smoker, ContainerData data, BlockPos pos,
            Runnable onChanged, @Nullable SmokerBlockEntity entity) {
        super(FoodRegistry.SMOKER_MENU.get(), containerId);
        this.entity = entity;
        this.pos = pos.immutable();
        this.data = data;
        for (int lane = 0; lane < SmokerBlockEntity.LANES; lane++) {
            addSlot(new SmokerSlot(smoker, lane, LANE_X + lane * LANE_DX, INPUT_Y, true, onChanged));
        }
        for (int lane = 0; lane < SmokerBlockEntity.LANES; lane++) {
            addSlot(new SmokerSlot(smoker, SmokerBlockEntity.SLOT_OUT0 + lane, LANE_X + lane * LANE_DX, OUTPUT_Y, false, onChanged));
        }
        addSlot(new SmokerSlot(smoker, SmokerBlockEntity.SLOT_FUEL, FUEL_X, FUEL_Y, true, onChanged));
        addSlot(new SmokerSlot(smoker, SmokerBlockEntity.SLOT_SALT, SALT_X, SALT_Y, true, onChanged));
        for (int row = 0; row < 3; row++) {
            for (int col = 0; col < 9; col++) {
                addSlot(new Slot(inventory, 9 + row * 9 + col, 8 + col * 18, 116 + row * 18));
            }
        }
        for (int col = 0; col < 9; col++) {
            addSlot(new Slot(inventory, col, 8 + col * 18, 174));
        }
        addDataSlots(data);
    }

    private static final class SmokerSlot extends SlotItemHandler {
        private final boolean acceptsFromPlayer;
        private final Runnable onChanged;

        SmokerSlot(IItemHandler handler, int index, int x, int y, boolean acceptsFromPlayer, Runnable onChanged) {
            super(handler, index, x, y);
            this.acceptsFromPlayer = acceptsFromPlayer;
            this.onChanged = onChanged;
        }

        @Override
        public boolean mayPlace(ItemStack stack) {
            return acceptsFromPlayer && super.mayPlace(stack);
        }

        @Override
        public void setChanged() {
            super.setChanged();
            onChanged.run();
        }
    }

    public int progress(int lane) {
        return data.get(lane);
    }

    public int total(int lane) {
        return data.get(SmokerBlockEntity.LANES + lane);
    }

    public int burn() {
        return data.get(SmokerBlockEntity.DATA_BURN);
    }

    public int burnTotal() {
        return data.get(SmokerBlockEntity.DATA_BURN_TOTAL);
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
        if (index < SMOKER_SLOTS) {
            moved = moveItemStackTo(stack, SMOKER_SLOTS, SMOKER_SLOTS + INVENTORY_SLOTS, true);
        } else {
            // Les cases refusent d'elles-mêmes ce qui ne leur convient pas (mayPlace) ; la sortie ne reçoit rien.
            moved = moveItemStackTo(stack, 0, SMOKER_SLOTS, false);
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
        if (entity != null && entity.isRemoved()) {
            return false;
        }
        return player.level().getBlockState(pos).is(FoodRegistry.SMOKER.get())
                && player.distanceToSqr(Vec3.atCenterOf(pos)) <= MAX_DISTANCE_SQR;
    }
}
