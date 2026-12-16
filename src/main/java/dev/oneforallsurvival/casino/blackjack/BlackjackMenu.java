package dev.oneforallsurvival.casino.blackjack;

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
 * Le menu de la table de blackjack. Il ne porte aucune case de table ; il porte les 36 cases du joueur (cachées, ni prises
 * ni remplies) pour que l'inventaire du client suive les mises (et les jetons du double et du partage) pendant que l'écran est ouvert, comme chez les PNJ du
 * casino. L'état de la table arrive par {@link BlackjackStatePacket}.
 */
public final class BlackjackMenu extends AbstractContainerMenu {

    /** Distance maximale du joueur à la table, au carré (8 blocs). */
    public static final double MAX_DISTANCE_SQR = 64.0D;

    private final BlockPos pos;
    private final boolean serverSide;

    public BlackjackMenu(int containerId, Inventory inventory, BlockPos pos, boolean serverSide) {
        super(CasinoRegistry.BLACKJACK_MENU.get(), containerId);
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

    public static BlackjackMenu fromNetwork(int containerId, Inventory inventory, FriendlyByteBuf buf) {
        return new BlackjackMenu(containerId, inventory, buf.readBlockPos(), false);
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

    /** Le bloc de la table est là et à portée ; côté serveur la table doit aussi être notée. */
    @Override
    public boolean stillValid(Player player) {
        if (!player.level().getBlockState(pos).is(CasinoRegistry.BLACKJACK_TABLE.get())) {
            return false;
        }
        if (player.distanceToSqr(Vec3.atCenterOf(pos)) > MAX_DISTANCE_SQR) {
            return false;
        }
        return !serverSide || (player.level() instanceof ServerLevel level && BlackjackTables.find(level, pos).isPresent());
    }
}
