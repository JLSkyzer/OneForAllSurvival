package dev.oneforallsurvival.hospital.station;

import dev.oneforallsurvival.hospital.HospitalConfig;
import dev.oneforallsurvival.hospital.HospitalRegistry;
import dev.oneforallsurvival.hospital.power.CabinetBlockEntity;
import dev.oneforallsurvival.hospital.power.PoweredRooms;
import javax.annotation.Nullable;
import net.minecraft.core.BlockPos;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.world.Container;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.ContainerData;
import net.minecraft.world.inventory.SimpleContainerData;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.Vec3;

/**
 * Le menu d'une station à quatre cases (centrifugeuse, purificateur) : deux cases d'entrée, deux cases de sortie, un
 * bouton « Lancer » (le geste part par un paquet de station, le serveur vérifie tout), et cinq nombres suivis par
 * le serveur : progression, durée, marche, courant, prêt. Les cases sont celles de l'état de la station, tenu par le
 * coffret : fermer le menu, ou couper le courant, ne perd rien. Pendant un traitement, les deux cases d'entrée sont
 * verrouillées (la recette est appliquée à la fin sur ce qu'elles contiennent) ; les cases de sortie ne reçoivent
 * rien.
 */
public final class StationMenu extends AbstractContainerMenu {

    public static final int DATA_PROGRESS = 0;
    public static final int DATA_TOTAL = 1;
    public static final int DATA_RUNNING = 2;
    public static final int DATA_POWERED = 3;
    public static final int DATA_READY = 4;
    public static final int DATA_COUNT = 5;

    public static final int INPUTS = 2;
    public static final int SLOTS = 4;
    private static final int INVENTORY_SLOTS = 36;
    private static final int COLUMNS = 9;

    // Positions (pixels du menu), partagées avec l'écran.
    public static final int IN_X = 26;
    public static final int IN_Y = 28;
    public static final int OUT_X = 134;
    public static final int ROW_GAP = 22;
    public static final int INVENTORY_Y = 118;
    public static final int HOTBAR_Y = 176;

    private final BlockPos pos;
    private final StationKind kind;
    private final boolean refrigerated;
    private final ContainerData data;
    /** Le coffret propriétaire côté serveur, {@code null} côté client. */
    @Nullable
    private final CabinetBlockEntity cabinet;
    /** L'état que ce menu montre, côté serveur : le menu se ferme quand le coffret ne le tient plus. */
    @Nullable
    private final StationData served;

    /** Côté serveur : les cases et les nombres de la vraie station. */
    public StationMenu(int containerId, Inventory inventory, CabinetBlockEntity cabinet, BlockPos pos, StationKind kind,
            boolean refrigerated) {
        this(containerId, inventory, new View(cabinet, pos), liveData(cabinet, pos, kind), pos, kind, refrigerated, cabinet);
    }

    /** Côté client : des cases vides que le serveur remplit, et des nombres qu'il tient à jour. */
    public static StationMenu fromNetwork(int containerId, Inventory inventory, FriendlyByteBuf buf) {
        BlockPos pos = buf.readBlockPos();
        StationKind[] kinds = StationKind.values();
        StationKind kind = kinds[Math.floorMod(buf.readUnsignedByte(), kinds.length)];
        return new StationMenu(containerId, inventory, new net.minecraft.world.SimpleContainer(SLOTS),
                new SimpleContainerData(DATA_COUNT), pos, kind, buf.readBoolean(), null);
    }

    private StationMenu(int containerId, Inventory inventory, Container station, ContainerData data, BlockPos pos,
            StationKind kind, boolean refrigerated, @Nullable CabinetBlockEntity cabinet) {
        super(HospitalRegistry.STATION_MENU.get(), containerId);
        this.cabinet = cabinet;
        this.served = station instanceof View view ? view.state : null;
        this.pos = pos.immutable();
        this.kind = kind;
        this.refrigerated = refrigerated;
        this.data = data;
        for (int i = 0; i < SLOTS; i++) {
            boolean input = i < INPUTS;
            addSlot(new StationSlot(station, i, input ? IN_X : OUT_X, IN_Y + (i % INPUTS) * ROW_GAP, input));
        }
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

    /** Les nombres de la vraie station, relus à chaque tick pour le client. */
    private static ContainerData liveData(CabinetBlockEntity cabinet, BlockPos pos, StationKind kind) {
        return new ContainerData() {
            @Override
            public int get(int index) {
                // Lu sans créer : un coffret qui a passé la station à un autre ne s'en refait pas une vide.
                StationData state = cabinet.knownStation(pos).orElse(null);
                if (state == null) {
                    return 0;
                }
                return switch (index) {
                    case DATA_PROGRESS -> state.progress();
                    case DATA_TOTAL -> state.total();
                    case DATA_RUNNING -> state.running() ? 1 : 0;
                    case DATA_POWERED -> cabinet.getLevel() != null && PoweredRooms.isPowered(cabinet.getLevel(), pos) ? 1 : 0;
                    case DATA_READY -> CentrifugeProcess.canStart(kind, state) ? 1 : 0;
                    default -> 0;
                };
            }

            @Override
            public void set(int index, int value) {
                // Lecture seule : le serveur seul décide.
            }

            @Override
            public int getCount() {
                return DATA_COUNT;
            }
        };
    }

    /** Les cases de la station vues comme un conteneur : chaque changement marque le coffret à sauvegarder. */
    private static final class View implements Container {
        private final CabinetBlockEntity cabinet;
        private final StationData state;

        View(CabinetBlockEntity cabinet, BlockPos pos) {
            this.cabinet = cabinet;
            this.state = cabinet.stationData(pos).orElseThrow();
        }

        @Override
        public int getContainerSize() {
            return state.slots();
        }

        @Override
        public boolean isEmpty() {
            for (int i = 0; i < state.slots(); i++) {
                if (!state.get(i).isEmpty()) {
                    return false;
                }
            }
            return true;
        }

        @Override
        public ItemStack getItem(int slot) {
            return state.get(slot);
        }

        @Override
        public ItemStack removeItem(int slot, int amount) {
            ItemStack taken = state.get(slot).split(amount);
            if (!taken.isEmpty()) {
                setChanged();
            }
            return taken;
        }

        @Override
        public ItemStack removeItemNoUpdate(int slot) {
            ItemStack stack = state.get(slot);
            state.set(slot, ItemStack.EMPTY);
            return stack;
        }

        @Override
        public void setItem(int slot, ItemStack stack) {
            state.set(slot, stack);
            setChanged();
        }

        @Override
        public void setChanged() {
            cabinet.stationChanged();
        }

        @Override
        public boolean stillValid(Player player) {
            return true;
        }

        @Override
        public void clearContent() {
            for (int i = 0; i < state.slots(); i++) {
                state.set(i, ItemStack.EMPTY);
            }
            setChanged();
        }
    }

    /** Une case de la station : l'entrée se verrouille pendant un traitement, la sortie ne reçoit rien. */
    private final class StationSlot extends Slot {
        private final boolean input;

        StationSlot(Container container, int index, int x, int y, boolean input) {
            super(container, index, x, y);
            this.input = input;
        }

        @Override
        public boolean mayPlace(ItemStack stack) {
            return input && !running();
        }

        @Override
        public boolean mayPickup(Player player) {
            return !input || !running();
        }
    }

    public BlockPos pos() {
        return pos;
    }

    public StationKind kind() {
        return kind;
    }

    public boolean refrigerated() {
        return refrigerated;
    }

    public int progress() {
        return data.get(DATA_PROGRESS);
    }

    public int total() {
        return data.get(DATA_TOTAL);
    }

    public boolean running() {
        return data.get(DATA_RUNNING) != 0;
    }

    public boolean powered() {
        return data.get(DATA_POWERED) != 0;
    }

    /** Les cases vont à une recette et les sorties sont vides : « Lancer » ira à son terme. */
    public boolean ready() {
        return data.get(DATA_READY) != 0;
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
        if (index < SLOTS) {
            moved = moveItemStackTo(stack, SLOTS, SLOTS + INVENTORY_SLOTS, true);
        } else {
            moved = !running() && moveItemStackTo(stack, 0, INPUTS, false);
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
        if (cabinet != null && (cabinet.isRemoved() || !cabinet.holds(pos, served))) {
            return false;
        }
        double reach = HospitalConfig.stationReach();
        return StationCatalog.kindOf(player.level().getBlockState(pos)).orElse(null) == kind
                && player.distanceToSqr(Vec3.atCenterOf(pos)) <= reach * reach;
    }
}
