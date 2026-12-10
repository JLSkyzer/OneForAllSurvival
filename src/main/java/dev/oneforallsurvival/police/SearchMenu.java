package dev.oneforallsurvival.police;

import java.util.Arrays;
import javax.annotation.Nullable;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.ClickType;
import net.minecraft.world.inventory.DataSlot;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;

/**
 * L'écran de la fouille (lot P1, tâche 8) : une <b>copie</b> des 41 cases du fouillé (sac, barre, armure, seconde main),
 * dans l'ordre de son inventaire, et les 36 cases du policier pour que son inventaire suive. Rien ne se prend ni ne se
 * pose : {@link #clicked} ne fait rien, aucune pile ne passe jamais par le curseur, créatif compris. La seule action est
 * {@link #clickMenuButton} avec le numéro d'une case, qui la confisque ({@link SearchService#confiscate}).
 *
 * <p>La copie est relue chaque seconde et après chaque demande. Une case dont l'objet vient de changer refuse un instant :
 * le clic a pu partir avant que le client la voie. Tant que l'écran est ouvert, le fouillé ne garde rien hors de ces
 * cases (curseur, grille de fabrication) : son inventaire se referme et lui rend l'objet.
 */
public final class SearchMenu extends AbstractContainerMenu {

    public static final int TARGET_SLOTS = 41;

    // Mise en page, partagée avec l'écran.
    public static final int SLOT_X = 8;
    public static final int SLOT_PITCH = 18;
    public static final int WORN_Y = 18;
    public static final int PACK_Y = 40;
    public static final int HOTBAR_Y = 98;
    public static final int OWN_Y = 140;
    public static final int OWN_HOTBAR_Y = 198;
    /** La seconde main, à droite de l'armure. */
    public static final int OFFHAND_X = SLOT_X + 5 * SLOT_PITCH;

    private static final int REFRESH_TICKS = 20;
    private static final int SETTLE_TICKS = 10;
    private static final int NEVER = Integer.MIN_VALUE / 2;

    private final SimpleContainer shown = new SimpleContainer(TARGET_SLOTS);
    /** Côté serveur : ce que le policier a sous les yeux ; nul côté client. */
    @Nullable
    private final ServerPlayer police;
    @Nullable
    private final ServerPlayer target;
    /** À part des cases : un autre écouteur (la date des aliments) peut retoucher les piles affichées. */
    private final ItemStack[] seen = new ItemStack[TARGET_SLOTS];
    private final int[] changedAt = new int[TARGET_SLOTS];
    private int refreshedAt;
    /** Le résultat de la dernière demande : son rang plus un, zéro tant qu'il n'y en a pas. */
    private final DataSlot status = DataSlot.standalone();

    private SearchMenu(int containerId, Inventory inventory, @Nullable ServerPlayer police,
            @Nullable ServerPlayer target) {
        super(PoliceRegistry.SEARCH_MENU.get(), containerId);
        this.police = police;
        this.target = target;
        for (int i = 0; i < TARGET_SLOTS; i++) {
            addSlot(new Shown(shown, i, x(i), y(i)));
        }
        for (int i = 9; i < 36; i++) {
            addSlot(new Shown(inventory, i, SLOT_X + (i % 9) * SLOT_PITCH, OWN_Y + (i / 9 - 1) * SLOT_PITCH));
        }
        for (int i = 0; i < 9; i++) {
            addSlot(new Shown(inventory, i, SLOT_X + i * SLOT_PITCH, OWN_HOTBAR_Y));
        }
        addDataSlot(status);
        Arrays.fill(seen, ItemStack.EMPTY);
        Arrays.fill(changedAt, NEVER);
        if (target != null) {
            refresh();
            Arrays.fill(changedAt, NEVER);
        }
    }

    static SearchMenu server(int containerId, ServerPlayer police, ServerPlayer target) {
        return new SearchMenu(containerId, police.getInventory(), police, target);
    }

    /** Côté client : des cases vides que le serveur remplit. */
    public static SearchMenu client(int containerId, Inventory inventory) {
        return new SearchMenu(containerId, inventory, null, null);
    }

    /** La case {@code i} de l'inventaire fouillé : 0 à 8 la barre, 9 à 35 le sac, 36 à 39 l'armure, 40 la seconde main. */
    private static int x(int i) {
        if (i < 36) {
            return SLOT_X + (i % 9) * SLOT_PITCH;
        }
        return i == 40 ? OFFHAND_X : SLOT_X + (39 - i) * SLOT_PITCH;
    }

    private static int y(int i) {
        if (i >= 36) {
            return WORN_Y;
        }
        return i < 9 ? HOTBAR_Y : PACK_Y + (i / 9 - 1) * SLOT_PITCH;
    }

    boolean searches(ServerPlayer other) {
        return target == other;
    }

    /** Le résultat de la dernière confiscation demandée, ou {@code null}. */
    @Nullable
    public SearchService.Outcome status() {
        int value = status.get() - 1;
        SearchService.Outcome[] all = SearchService.Outcome.values();
        return value >= 0 && value < all.length ? all[value] : null;
    }

    private void refresh() {
        int now = police.server.getTickCount();
        refreshedAt = now;
        Inventory live = target.getInventory();
        for (int i = 0; i < TARGET_SLOTS; i++) {
            ItemStack stack = live.getItem(i);
            if (ItemStack.matches(stack, seen[i])) {
                continue;
            }
            // Un NBT qui vit (batterie) ne bloque pas la case ; un autre objet ou un autre nombre, si, un instant.
            if (!ItemStack.isSameItem(stack, seen[i]) || stack.getCount() != seen[i].getCount()) {
                changedAt[i] = now;
            }
            seen[i] = stack.copy();
            shown.setItem(i, stack.copy());
        }
    }

    /** Un objet gardé au curseur ou dans la grille de fabrication échapperait à la fouille. */
    private void emptyTargetHands() {
        if (target.containerMenu != target.inventoryMenu) {
            return;
        }
        boolean hidden = !target.inventoryMenu.getCarried().isEmpty();
        for (int i = 0; i < target.inventoryMenu.getCraftSlots().getContainerSize() && !hidden; i++) {
            hidden = !target.inventoryMenu.getCraftSlots().getItem(i).isEmpty();
        }
        if (hidden) {
            target.closeContainer();
            refresh();
        }
    }

    @Override
    public void broadcastChanges() {
        if (target != null && SearchService.refusal(police, target) == null) {
            emptyTargetHands();
            if (police.server.getTickCount() - refreshedAt >= REFRESH_TICKS) {
                refresh();
            }
        }
        super.broadcastChanges();
    }

    @Override
    public boolean clickMenuButton(Player player, int id) {
        if (police == null || player != police || id < 0 || id >= TARGET_SLOTS) {
            return false;
        }
        SearchService.Outcome outcome = police.server.getTickCount() - changedAt[id] < SETTLE_TICKS
                ? SearchService.Outcome.CHANGED
                : SearchService.confiscate(police, target.getUUID(), id, seen[id]);
        status.set(outcome.ordinal() + 1);
        if (SearchService.refusal(police, target) != null) {
            police.closeContainer();
        } else {
            refresh();
        }
        return true;
    }

    /** Aucun clic ne déplace rien : ni prise, ni maj-clic, ni touche numérique, ni clone créatif, ni jet, ni glisser. */
    @Override
    public void clicked(int slotId, int button, ClickType type, Player player) {}

    @Override
    public ItemStack quickMoveStack(Player player, int index) {
        return ItemStack.EMPTY;
    }

    @Override
    public boolean canDragTo(Slot slot) {
        return false;
    }

    /** Distance, menottes, rôle : relus à chaque tic par le serveur. */
    @Override
    public boolean stillValid(Player player) {
        return police == null || SearchService.refusal(police, target) == null;
    }

    private static final class Shown extends Slot {

        private Shown(net.minecraft.world.Container container, int index, int x, int y) {
            super(container, index, x, y);
        }

        @Override
        public boolean mayPlace(ItemStack stack) {
            return false;
        }

        @Override
        public boolean mayPickup(Player player) {
            return false;
        }
    }
}
