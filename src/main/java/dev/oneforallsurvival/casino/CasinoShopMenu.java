package dev.oneforallsurvival.casino;

import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.DataSlot;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;

/**
 * Le menu d'échange d'un PNJ du casino. Il ne porte aucune case de PNJ ; il porte les 36 cases du joueur (cachées, ni
 * prises ni remplies) pour que l'inventaire du client suive les échanges pendant que l'écran est ouvert. Le dernier
 * résultat voyage par un champ de données.
 */
public final class CasinoShopMenu extends AbstractContainerMenu {

    private final int npcId;
    private final int kind;
    private final boolean serverSide;
    private final DataSlot result = DataSlot.standalone();

    public CasinoShopMenu(int containerId, Inventory inventory, int npcId, int kind, boolean serverSide) {
        super(CasinoRegistry.SHOP_MENU.get(), containerId);
        this.npcId = npcId;
        this.kind = kind;
        this.serverSide = serverSide;
        for (int row = 0; row < 3; row++) {
            for (int col = 0; col < 9; col++) {
                addSlot(hidden(inventory, 9 + row * 9 + col));
            }
        }
        for (int col = 0; col < 9; col++) {
            addSlot(hidden(inventory, col));
        }
        addDataSlot(result);
    }

    public static CasinoShopMenu fromNetwork(int containerId, Inventory inventory, FriendlyByteBuf buf) {
        return new CasinoShopMenu(containerId, inventory, buf.readInt(), buf.readInt(), false);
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

    public int npcId() {
        return npcId;
    }

    public int kind() {
        return kind;
    }

    /** Le dernier résultat : 0 si aucun, sinon {@code CasinoTrade.Result.ordinal() + 1}. */
    public int lastResult() {
        return result.get();
    }

    public void setResult(CasinoTrade.Result value) {
        result.set(value.ordinal() + 1);
    }

    @Override
    public ItemStack quickMoveStack(Player player, int index) {
        return ItemStack.EMPTY;
    }

    /** Le PNJ est là, vivant, à portée ; côté serveur il doit aussi toujours être relié à un casino. */
    @Override
    public boolean stillValid(Player player) {
        Entity entity = player.level().getEntity(npcId);
        return entity instanceof CasinoNpcEntity npc && npc.isAlive()
                && player.distanceToSqr(npc) <= CasinoNpcEntity.MAX_DISTANCE_SQR
                && (!serverSide || npc.casino() != null);
    }
}
