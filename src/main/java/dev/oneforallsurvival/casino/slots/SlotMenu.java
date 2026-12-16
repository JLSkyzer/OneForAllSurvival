package dev.oneforallsurvival.casino.slots;

import dev.oneforallsurvival.casino.CasinoRegistry;
import net.minecraft.core.BlockPos;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.Vec3;

/**
 * Le menu de la machine à sous. Il ne porte aucune case de machine ; il porte les 36 cases du joueur (cachées, ni prises ni
 * remplies) pour que l'inventaire du client suive la mise pendant que l'écran est ouvert, comme aux autres tables du casino.
 * L'état de la machine arrive par {@link SlotStatePacket}.
 */
public final class SlotMenu extends AbstractContainerMenu {

    /** Distance maximale du joueur à la machine, au carré (8 blocs). */
    public static final double MAX_DISTANCE_SQR = 64.0D;

    private final BlockPos pos;
    private final boolean serverSide;

    public SlotMenu(int containerId, Inventory inventory, BlockPos pos, boolean serverSide) {
        super(CasinoRegistry.SLOT_MENU.get(), containerId);
        this.pos = pos.immutable();
        this.serverSide = serverSide;
        for (int row = 0; row < 3; row++) {
            for (int col = 0; col < 9; col++) {
                addSlot(hidden(inventory, 9 + row * 9 + col));
            }
        }
        for (int col = 0; col < 9; col++) {
            addSlot(hidden(inventory, col));
        }
    }

    public static SlotMenu fromNetwork(int containerId, Inventory inventory, FriendlyByteBuf buf) {
        return new SlotMenu(containerId, inventory, buf.readBlockPos(), false);
    }

    private static Slot hidden(Inventory inventory, int index) {
        return new Slot(inventory, index, 0, 0) {
            @Override
            public boolean isActive() {
                return false;
            }

            @Override
            public boolean mayPickup(Player player) {
                return false;
            }

            @Override
            public boolean mayPlace(ItemStack stack) {
                return false;
            }
        };
    }

    public BlockPos pos() {
        return pos;
    }

    @Override
    public ItemStack quickMoveStack(Player player, int index) {
        return ItemStack.EMPTY;
    }

    /** Le bloc de la machine est là et à portée ; côté serveur la machine doit aussi être notée. */
    @Override
    public boolean stillValid(Player player) {
        if (!player.level().getBlockState(pos).is(CasinoRegistry.SLOT_MACHINE.get())) {
            return false;
        }
        if (player.distanceToSqr(Vec3.atCenterOf(pos)) > MAX_DISTANCE_SQR) {
            return false;
        }
        return !serverSide || (player.level() instanceof ServerLevel level && SlotMachines.find(level, pos).isPresent());
    }
}
