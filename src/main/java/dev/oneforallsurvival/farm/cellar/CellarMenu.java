package dev.oneforallsurvival.farm.cellar;

import javax.annotation.Nullable;
import net.minecraft.core.BlockPos;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.ContainerData;
import net.minecraft.world.inventory.MenuType;
import net.minecraft.world.inventory.SimpleContainerData;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.items.IItemHandler;
import net.minecraftforge.items.ItemStackHandler;
import net.minecraftforge.items.SlotItemHandler;

/**
 * Le menu d'un poste de la cave : ses cases d'entrée et de sortie, l'inventaire du joueur, et cinq nombres suivis par le
 * serveur (état, temps restant, durée totale : les deux derniers coupés en deux demi-mots de 16 bits, les données de
 * menu ne portent que 16 bits). Boutons : {@link #BUTTON_START} (réservé à l'agriculteur, revérifié par le serveur) et
 * {@link #BUTTON_INTERRUPT}.
 */
public final class CellarMenu extends AbstractContainerMenu {

    public static final int BUTTON_START = 0;
    public static final int BUTTON_INTERRUPT = 1;

    /** Distance maximale du joueur au poste, au carré. */
    private static final double MAX_DISTANCE_SQR = 64;

    private final CellarStation station;
    private final BlockPos pos;
    private final IItemHandler handler;
    private final ContainerData data;
    /** Le vrai poste côté serveur, {@code null} côté client. */
    @Nullable
    private final CellarBlockEntity entity;

    /** Côté serveur : les cases et les nombres du vrai poste. */
    public CellarMenu(MenuType<CellarMenu> type, int containerId, Inventory inventory, CellarBlockEntity be, BlockPos pos) {
        this(type, be.station(), containerId, inventory, be.inventory(), be.data(), pos, be);
    }

    /** Côté client : des cases vides que le serveur remplit, et des nombres qu'il tient à jour. */
    public static CellarMenu fromNetwork(MenuType<CellarMenu> type, CellarStation station, int containerId,
            Inventory inventory, FriendlyByteBuf buf) {
        return new CellarMenu(type, station, containerId, inventory, new ItemStackHandler(station.slots()),
                new SimpleContainerData(CellarBlockEntity.DATA_COUNT), buf.readBlockPos(), null);
    }

    private CellarMenu(MenuType<CellarMenu> type, CellarStation station, int containerId, Inventory inventory,
            IItemHandler handler, ContainerData data, BlockPos pos, @Nullable CellarBlockEntity entity) {
        super(type, containerId);
        this.station = station;
        this.entity = entity;
        this.pos = pos.immutable();
        this.handler = handler;
        this.data = data;
        for (int i = 0; i < station.inputs(); i++) {
            addSlot(new PostSlot(handler, i, inputX(i), INPUT_Y, true));
        }
        for (int i = 0; i < station.outputs(); i++) {
            addSlot(new PostSlot(handler, station.inputs() + i, outputX(station, i), outputY(station, i), false));
        }
        for (int row = 0; row < 3; row++) {
            for (int col = 0; col < 9; col++) {
                addSlot(new Slot(inventory, 9 + row * 9 + col, 8 + col * 18, 98 + row * 18));
            }
        }
        for (int col = 0; col < 9; col++) {
            addSlot(new Slot(inventory, col, 8 + col * 18, 156));
        }
        addDataSlots(data);
    }

    /** Une case du poste : les sorties ne reçoivent rien du joueur, les entrées refusent ce qu'aucune recette n'emploie. */
    private final class PostSlot extends SlotItemHandler {
        private final boolean acceptsFromPlayer;

        PostSlot(IItemHandler handler, int index, int x, int y, boolean acceptsFromPlayer) {
            super(handler, index, x, y);
            this.acceptsFromPlayer = acceptsFromPlayer;
        }

        @Override
        public boolean mayPlace(ItemStack stack) {
            return acceptsFromPlayer && super.mayPlace(stack);
        }

        @Override
        public void setChanged() {
            super.setChanged();
            if (entity != null) {
                entity.setChanged();
            }
        }
    }

    // Positions des cases (pixels du menu), partagées avec l'écran.
    public static final int INPUT_Y = 24;

    public static int inputX(int index) {
        return 26 + index * 18;
    }

    public static int outputX(CellarStation station, int index) {
        return station == CellarStation.BARREL ? 118 + (index % 2) * 18 : 124;
    }

    public static int outputY(CellarStation station, int index) {
        return station == CellarStation.BARREL ? 16 + (index / 2) * 18 : 24;
    }

    public CellarStation station() {
        return station;
    }

    public BlockPos pos() {
        return pos;
    }

    public CellarState state() {
        CellarState[] states = CellarState.values();
        return states[Math.floorMod(data.get(CellarBlockEntity.DATA_STATE), states.length)];
    }

    /** Ticks restants, recomposés de leurs deux moitiés. */
    public int remaining() {
        return (data.get(CellarBlockEntity.DATA_REMAINING_LOW) & 0xFFFF)
                | ((data.get(CellarBlockEntity.DATA_REMAINING_HIGH) & 0xFFFF) << 16);
    }

    public int total() {
        return (data.get(CellarBlockEntity.DATA_TOTAL_LOW) & 0xFFFF)
                | ((data.get(CellarBlockEntity.DATA_TOTAL_HIGH) & 0xFFFF) << 16);
    }

    /** Un refus ou un départ récent, à montrer dans l'écran ; 0 si rien. */
    public int notice() {
        return data.get(CellarBlockEntity.DATA_NOTICE);
    }

    public ItemStack input(int index) {
        return handler.getStackInSlot(index);
    }

    @Override
    public boolean clickMenuButton(Player player, int id) {
        if (entity == null || !(player instanceof ServerPlayer serverPlayer) || !stillValid(player)) {
            return false;
        }
        return switch (id) {
            case BUTTON_START -> entity.start(serverPlayer);
            case BUTTON_INTERRUPT -> entity.interrupt(serverPlayer);
            default -> false;
        };
    }

    @Override
    public ItemStack quickMoveStack(Player player, int index) {
        Slot slot = slots.get(index);
        if (!slot.hasItem()) {
            return ItemStack.EMPTY;
        }
        ItemStack stack = slot.getItem();
        ItemStack copy = stack.copy();
        int post = station.slots();
        boolean moved;
        if (index < post) {
            moved = moveItemStackTo(stack, post, post + 36, true);
        } else {
            // Les cases d'entrée refusent d'elles-mêmes ce qu'aucune recette n'emploie (mayPlace).
            moved = moveItemStackTo(stack, 0, station.inputs(), false);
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
        return player.level().getBlockState(pos).getBlock() instanceof CellarBlock block && block.station() == station
                && player.distanceToSqr(Vec3.atCenterOf(pos)) <= MAX_DISTANCE_SQR;
    }
}
