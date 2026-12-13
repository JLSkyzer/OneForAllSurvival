package dev.oneforallsurvival.police.lock;

import java.util.function.BooleanSupplier;
import dev.oneforallsurvival.economy.EconomyClock;
import dev.oneforallsurvival.economy.stall.MarketStallBlockEntity;
import dev.oneforallsurvival.economy.stall.StallLedger;
import net.minecraft.Util;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.Container;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.ChestMenu;
import net.minecraft.world.inventory.ClickType;
import net.minecraft.world.inventory.MenuType;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;

/**
 * Le stock d'un étal forcé (ou fouillé sous mandat), en retrait seul : on prend, on ne pose rien, on ne touche ni aux
 * offres ni à la caisse. Chaque prise est une ligne anonyme au registre du marchand. Le client voit un coffre ordinaire.
 */
public class BurglaryStockMenu extends ChestMenu {

    private static final int STOCK = 27;

    private final MarketStallBlockEntity stall;
    private final long until;

    private final BooleanSupplier still;

    BurglaryStockMenu(int id, Inventory inventory, MarketStallBlockEntity stall, long until, BooleanSupplier still) {
        super(MenuType.GENERIC_9x3, id, inventory, new Stock(stall), 3);
        this.stall = stall;
        this.until = until;
        this.still = still;
    }

    @Override
    public void clicked(int slotId, int button, ClickType type, Player player) {
        if (slotId >= 0 && slotId < STOCK) {
            boolean places = type == ClickType.PICKUP && !getCarried().isEmpty()
                    || type == ClickType.SWAP && (button < 0 || button >= player.getInventory().getContainerSize()
                            || !player.getInventory().getItem(button).isEmpty());
            if (places) {
                return;
            }
        }
        super.clicked(slotId, button, type, player);
    }

    @Override
    public boolean canDragTo(Slot slot) {
        return !(slot.container instanceof Stock) && super.canDragTo(slot);
    }

    @Override
    public ItemStack quickMoveStack(Player player, int index) {
        if (index >= STOCK) {
            return ItemStack.EMPTY;
        }
        // Le maj-clic réduit sur place la pile du stock : ni retrait ni écriture ne passent, on compare avant et après.
        ItemStack before = stall.stock().getStackInSlot(index).copy();
        ItemStack result = super.quickMoveStack(player, index);
        int moved = before.getCount() - stall.stock().getStackInSlot(index).getCount();
        if (moved > 0) {
            ((Stock) getContainer()).log(before.copyWithCount(moved));
        }
        return result;
    }

    @Override
    public boolean stillValid(Player player) {
        return !stall.isRemoved() && System.currentTimeMillis() < until && still.getAsBoolean()
                && player.distanceToSqr(stall.getBlockPos().getCenter()) <= 64
                && (!(player instanceof ServerPlayer server) || LockProtection.able(server));
    }

    /** Le stock de l'étal vu comme un {@link Container}. */
    private static final class Stock implements Container {

        private final MarketStallBlockEntity stall;

        Stock(MarketStallBlockEntity stall) {
            this.stall = stall;
        }

        @Override
        public int getContainerSize() {
            return STOCK;
        }

        @Override
        public boolean isEmpty() {
            return stall.stock().isEmpty();
        }

        @Override
        public ItemStack getItem(int slot) {
            return stall.stock().getStackInSlot(slot);
        }

        @Override
        public ItemStack removeItem(int slot, int amount) {
            ItemStack taken = stall.stock().extractItem(slot, amount, false);
            if (!taken.isEmpty()) {
                log(taken);
            }
            return taken;
        }

        @Override
        public ItemStack removeItemNoUpdate(int slot) {
            return removeItem(slot, stall.stock().getStackInSlot(slot).getCount());
        }

        /** Le jeu n'écrit ici que ce qui reste après une prise : jamais plus que ce qu'il y avait. */
        @Override
        public void setItem(int slot, ItemStack stack) {
            ItemStack before = stall.stock().getStackInSlot(slot);
            if (stack.isEmpty()) {
                if (!before.isEmpty()) {
                    log(before.copy());
                    stall.stock().setStackInSlot(slot, ItemStack.EMPTY);
                }
            } else if (ItemStack.isSameItemSameTags(before, stack) && stack.getCount() < before.getCount()) {
                log(before.copyWithCount(before.getCount() - stack.getCount()));
                stall.stock().setStackInSlot(slot, stack);
            }
        }

        private void log(ItemStack taken) {
            stall.ledger().add(new StallLedger.Line(EconomyClock.now(), Util.NIL_UUID, "", StallLedger.Kind.BREAK_IN,
                    BuiltInRegistries.ITEM.getKey(taken.getItem()).toString(), taken.getCount(), 0L));
            stall.setChanged();
        }

        @Override
        public void setChanged() {
            stall.setChanged();
        }

        @Override
        public boolean stillValid(Player player) {
            return true;
        }

        @Override
        public void clearContent() {
        }
    }
}
