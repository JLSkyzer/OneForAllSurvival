package dev.oneforallsurvival.farm.granary;

import dev.oneforallsurvival.farm.FarmRegistry;
import java.util.LinkedHashMap;
import java.util.Map;
import javax.annotation.Nullable;
import net.minecraft.core.BlockPos;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.ClickType;
import net.minecraft.world.inventory.DataSlot;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraftforge.items.IItemHandlerModifiable;
import net.minecraftforge.items.ItemHandlerHelper;
import net.minecraftforge.items.ItemStackHandler;
import net.minecraftforge.items.SlotItemHandler;

/**
 * Une page de 54 cases du grenier et l'inventaire du joueur. Les mouvements se notent par différence avant et après
 * chaque clic, quel que soit le geste (glisser, maj-clic, chiffre, double clic, jeter, échange) ; le retrait se refuse
 * à la case elle-même.
 */
public final class GranaryMenu extends AbstractContainerMenu {

    public static final int PAGE_SLOTS = 54;
    public static final int SLOTS_TOP = 18;
    private static final int INVENTORY_TOP = 140;
    /** Bord gauche des cases dans le panneau de 200 pixels. */
    private static final int LEFT = 20;

    @Nullable
    private final GranaryBlockEntity granary;
    private final BlockPos pos;
    private final Player player;
    private final int slotCount;
    private final PageView view;
    private final DataSlot page = DataSlot.standalone();
    /** Lu par le client pour griser les cases ; le serveur tranche de son côté à chaque geste. */
    private final DataSlot mayTake = DataSlot.standalone();

    /** Côté serveur. */
    public GranaryMenu(int id, Inventory inventory, GranaryBlockEntity granary) {
        this(id, inventory, granary, granary.getBlockPos(), granary.items(), granary.items().getSlots());
    }

    /** Côté client : des cases vides, remplies par la synchronisation du menu. */
    public static GranaryMenu fromNetwork(int id, Inventory inventory, FriendlyByteBuf buf) {
        BlockPos pos = buf.readBlockPos();
        int slots = buf.readVarInt();
        return new GranaryMenu(id, inventory, null, pos, new ItemStackHandler(PAGE_SLOTS), slots);
    }

    private GranaryMenu(int id, Inventory inventory, @Nullable GranaryBlockEntity granary, BlockPos pos,
            IItemHandlerModifiable items, int slots) {
        super(FarmRegistry.GRANARY_MENU.get(), id);
        this.granary = granary;
        this.pos = pos;
        this.player = inventory.player;
        this.slotCount = slots;
        this.view = new PageView(items);
        for (int row = 0; row < 6; row++) {
            for (int column = 0; column < 9; column++) {
                addSlot(new GranarySlot(row * 9 + column, LEFT + column * 18, SLOTS_TOP + row * 18));
            }
        }
        for (int row = 0; row < 3; row++) {
            for (int column = 0; column < 9; column++) {
                addSlot(new PlayerSlot(inventory, 9 + row * 9 + column, LEFT + column * 18, INVENTORY_TOP + row * 18));
            }
        }
        for (int column = 0; column < 9; column++) {
            addSlot(new PlayerSlot(inventory, column, LEFT + column * 18, INVENTORY_TOP + 58));
        }
        addDataSlot(page);
        addDataSlot(mayTake);
        refreshRights();
    }

    /** Côté client : les cases ne se montrent et ne répondent qu'à l'onglet du stock. */
    private boolean showSlots = true;

    /** Côté client : heure du dernier retrait refusé, pour que l'écran le signale (la barre d'action est cachée dessous). */
    private long refusedAtMillis = Long.MIN_VALUE / 2;

    public boolean refusedRecently() {
        return System.currentTimeMillis() - refusedAtMillis < 3000L;
    }

    public void setShowSlots(boolean show) {
        showSlots = show;
    }

    public BlockPos pos() {
        return pos;
    }

    @Nullable
    public GranaryBlockEntity granary() {
        return granary;
    }

    public int page() {
        return page.get();
    }

    public int pages() {
        return Math.max(1, (slotCount + PAGE_SLOTS - 1) / PAGE_SLOTS);
    }

    public boolean mayTake() {
        return mayTake.get() != 0;
    }

    /** Le bouton de page du menu vanilla : 0 précédente, 1 suivante. */
    @Override
    public boolean clickMenuButton(Player who, int button) {
        int target = button == 0 ? page() - 1 : button == 1 ? page() + 1 : -1;
        if (target < 0 || target >= pages()) {
            return false;
        }
        page.set(target);
        broadcastChanges();
        return true;
    }

    private boolean withdrawAllowed() {
        if (player instanceof ServerPlayer serverPlayer) {
            return granary != null && GranaryAccess.canWithdraw(serverPlayer, granary);
        }
        return mayTake();
    }

    private void refreshRights() {
        if (player instanceof ServerPlayer) {
            mayTake.set(withdrawAllowed() ? 1 : 0);
        }
    }

    @Override
    public void broadcastChanges() {
        refreshRights();
        super.broadcastChanges();
    }

    @Override
    public void clicked(int slot, int button, ClickType type, Player who) {
        boolean refused = slot >= 0 && slot < PAGE_SLOTS && getSlot(slot).hasItem() && !withdrawAllowed()
                && (getCarried().isEmpty() || type == ClickType.QUICK_MOVE || type == ClickType.THROW);
        if (granary == null || !(who instanceof ServerPlayer serverPlayer)) {
            if (refused) {
                refusedAtMillis = System.currentTimeMillis();
            }
            super.clicked(slot, button, type, who);
            return;
        }
        Map<Item, Integer> before = granary.totals();
        boolean inGranary = slot >= 0 && slot < PAGE_SLOTS;
        if (inGranary && type == ClickType.PICKUP && !withdrawAllowed() && getSlot(slot).hasItem()
                && !getCarried().isEmpty() && ItemStack.isSameItemSameTags(getSlot(slot).getItem(), getCarried())) {
            // Vanilla exige le droit de prendre pour compléter une pile ; déposer reste ouvert à tous.
            setCarried(getSlot(slot).safeInsert(getCarried(), button == 0 ? getCarried().getCount() : 1));
        } else {
            clickKeepingDates(slot, button, type, who);
        }
        recordDifference(serverPlayer, before);
        if (refused) {
            serverPlayer.displayClientMessage(Component.translatable(GranaryBlock.MESSAGE + "no_withdraw"), true);
        }
    }

    /**
     * Le clic du jeu, sauf l'échange de deux piles du même objet qui ne diffèrent que par leurs données (du pain presque
     * gâté contre du frais) : il ne laisserait aucune trace au registre, il est défait.
     */
    private void clickKeepingDates(int slot, int button, ClickType type, Player who) {
        boolean swaps = slot >= 0 && slot < PAGE_SLOTS && (type == ClickType.PICKUP || type == ClickType.SWAP);
        ItemStack stored = swaps ? getSlot(slot).getItem().copy() : ItemStack.EMPTY;
        ItemStack offered = !swaps ? ItemStack.EMPTY
                : (type == ClickType.PICKUP ? getCarried() : who.getInventory().getItem(button)).copy();
        super.clicked(slot, button, type, who);
        if (stored.isEmpty() || offered.isEmpty() || !stored.is(offered.getItem())
                || ItemStack.isSameItemSameTags(stored, offered)) {
            return;
        }
        ItemStack held = type == ClickType.PICKUP ? getCarried() : who.getInventory().getItem(button);
        if (ItemStack.matches(getSlot(slot).getItem(), offered) && ItemStack.matches(held, stored)) {
            getSlot(slot).set(stored);
            if (type == ClickType.PICKUP) {
                setCarried(offered);
            } else {
                who.getInventory().setItem(button, offered);
            }
        }
    }

    /** Ce qui est entré et sorti depuis {@code before}, au registre et au marché de la ville. */
    private void recordDifference(ServerPlayer who, Map<Item, Integer> before) {
        Map<Item, Integer> delta = new LinkedHashMap<>(granary.totals());
        before.forEach((item, count) -> delta.merge(item, -count, Integer::sum));
        String name = who.getGameProfile().getName();
        delta.forEach((item, count) -> {
            if (count > 0) {
                granary.record(who.getUUID(), name, GranaryLedger.Kind.DEPOSIT, item, count);
                if (!who.isCreative()) {
                    GranaryTrade.deposited(who, item, count);
                }
            } else if (count < 0) {
                granary.record(who.getUUID(), name, GranaryLedger.Kind.WITHDRAW, item, -count);
                if (!who.isCreative()) {
                    GranaryTrade.withdrawn(who, item, -count);
                }
            }
        });
    }

    @Override
    public ItemStack quickMoveStack(Player who, int index) {
        Slot slot = slots.get(index);
        if (!slot.hasItem() || !slot.mayPickup(who)) {
            return ItemStack.EMPTY;
        }
        ItemStack stack = slot.getItem().copy();
        ItemStack moved = stack.copy();
        if (index < PAGE_SLOTS) {
            if (!moveItemStackTo(stack, PAGE_SLOTS, slots.size(), true)) {
                return ItemStack.EMPTY;
            }
        } else if (!GranaryBlockEntity.accepts(stack)) {
            return ItemStack.EMPTY;
        } else if (granary != null) {
            // Le serveur dépose dans toutes les pages ; le client ne prédit que la sienne et se resynchronise.
            stack = ItemHandlerHelper.insertItemStacked(granary.items(), stack, false);
        } else if (!moveItemStackTo(stack, 0, PAGE_SLOTS, false)) {
            return ItemStack.EMPTY;
        }
        slot.setByPlayer(stack.isEmpty() ? ItemStack.EMPTY : stack);
        slot.setChanged();
        return stack.getCount() == moved.getCount() ? ItemStack.EMPTY : moved;
    }

    @Override
    public boolean stillValid(Player who) {
        return who.level().getBlockState(pos).is(FarmRegistry.GRANARY.get())
                && who.distanceToSqr(pos.getX() + 0.5D, pos.getY() + 0.5D, pos.getZ() + 0.5D) <= 64.0D;
    }

    /** Les 54 cases de la page courante, vues sur les cases du grenier. */
    private final class PageView implements IItemHandlerModifiable {
        private final IItemHandlerModifiable all;

        private PageView(IItemHandlerModifiable all) {
            this.all = all;
        }

        /** Le client ne tient que la page montrée, remplie par la synchronisation : aucun décalage de son côté. */
        private int real(int slot) {
            return granary == null ? slot : page() * PAGE_SLOTS + slot;
        }

        private boolean exists(int slot) {
            return real(slot) < all.getSlots();
        }

        @Override
        public int getSlots() {
            return PAGE_SLOTS;
        }

        @Override
        public ItemStack getStackInSlot(int slot) {
            return exists(slot) ? all.getStackInSlot(real(slot)) : ItemStack.EMPTY;
        }

        @Override
        public void setStackInSlot(int slot, ItemStack stack) {
            if (exists(slot)) {
                all.setStackInSlot(real(slot), stack);
            }
        }

        @Override
        public ItemStack insertItem(int slot, ItemStack stack, boolean simulate) {
            return exists(slot) && GranaryBlockEntity.accepts(stack) ? all.insertItem(real(slot), stack, simulate) : stack;
        }

        @Override
        public ItemStack extractItem(int slot, int amount, boolean simulate) {
            return exists(slot) ? all.extractItem(real(slot), amount, simulate) : ItemStack.EMPTY;
        }

        @Override
        public int getSlotLimit(int slot) {
            return exists(slot) ? all.getSlotLimit(real(slot)) : 0;
        }

        @Override
        public boolean isItemValid(int slot, ItemStack stack) {
            return exists(slot) && GranaryBlockEntity.accepts(stack);
        }
    }

    private final class PlayerSlot extends Slot {
        private PlayerSlot(Inventory inventory, int index, int x, int y) {
            super(inventory, index, x, y);
        }

        @Override
        public boolean isActive() {
            return showSlots;
        }
    }

    private final class GranarySlot extends SlotItemHandler {
        private GranarySlot(int index, int x, int y) {
            super(view, index, x, y);
        }

        @Override
        public boolean mayPickup(Player who) {
            return withdrawAllowed();
        }

        @Override
        public boolean mayPlace(ItemStack stack) {
            return view.isItemValid(getSlotIndex(), stack);
        }

        @Override
        public boolean isActive() {
            return showSlots;
        }
    }
}
