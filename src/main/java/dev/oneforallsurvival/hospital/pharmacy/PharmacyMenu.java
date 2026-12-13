package dev.oneforallsurvival.hospital.pharmacy;

import dev.oneforallsurvival.hospital.HospitalConfig;
import dev.oneforallsurvival.hospital.power.CabinetBlockEntity;
import dev.oneforallsurvival.hospital.power.PoweredRooms;
import dev.oneforallsurvival.hospital.station.StationCatalog;
import dev.oneforallsurvival.hospital.station.StationData;
import dev.oneforallsurvival.hospital.station.StationKind;
import java.util.List;
import javax.annotation.Nullable;
import net.minecraft.core.BlockPos;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.Container;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.ContainerData;
import net.minecraft.world.inventory.SimpleContainerData;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.Vec3;

/**
 * Le menu d'une machine de la pharmacie : les cases d'entrée et de sortie de son genre ({@link PharmacyLayout}) et les
 * nombres que le serveur tient à jour (progression, durée, état, pilule choisie). Les entrées sont verrouillées pendant
 * un lot ; les sorties ne reçoivent rien.
 */
public final class PharmacyMenu extends AbstractContainerMenu {

    public static final int DATA_PROGRESS = 0;
    public static final int DATA_TOTAL = 1;
    public static final int DATA_STATUS = 2;
    public static final int DATA_CHOICE = 3;
    /** La pilule choisie, par son rang dans la table des pilules : reste lisible quand la substance est partie. */
    public static final int DATA_PILL = 4;
    public static final int DATA_COUNT = 5;

    private static final int COLUMNS = 9;

    private final BlockPos pos;
    private final StationKind kind;
    private final ContainerData data;
    private final int stationSlots;
    /** Le coffret propriétaire et l'état montré côté serveur, {@code null} côté client. */
    @Nullable
    private final CabinetBlockEntity cabinet;
    @Nullable
    private final StationData served;

    /** Côté serveur : les cases et les nombres de la vraie machine. */
    public PharmacyMenu(int containerId, Inventory inventory, CabinetBlockEntity cabinet, BlockPos pos,
            StationKind kind) {
        this(containerId, inventory, cabinet.stationData(pos).orElseThrow(), liveData(cabinet, pos, kind), pos, kind,
                cabinet);
    }

    /** Côté client : des cases vides que le serveur remplit, et des nombres qu'il tient à jour. */
    public static PharmacyMenu fromNetwork(int containerId, Inventory inventory, FriendlyByteBuf buf) {
        BlockPos pos = buf.readBlockPos();
        StationKind[] kinds = StationKind.values();
        StationKind kind = kinds[Math.floorMod(buf.readUnsignedByte(), kinds.length)];
        return new PharmacyMenu(containerId, inventory, null, new SimpleContainerData(DATA_COUNT), pos, kind, null);
    }

    private PharmacyMenu(int containerId, Inventory inventory, @Nullable StationData served, ContainerData data,
            BlockPos pos, StationKind kind, @Nullable CabinetBlockEntity cabinet) {
        super(PharmacyRegistry.MENU.get(), containerId);
        this.cabinet = cabinet;
        this.served = served;
        this.pos = pos.immutable();
        this.kind = kind;
        this.data = data;
        this.stationSlots = kind.slots();
        Container station = served != null && cabinet != null ? new View(cabinet, served)
                : new SimpleContainer(stationSlots);
        List<PharmacyLayout.Spot> spots = PharmacyLayout.slots(kind);
        int inputs = PharmacyStations.inputs(kind);
        for (int i = 0; i < stationSlots; i++) {
            PharmacyLayout.Spot spot = spots.get(i);
            addSlot(new StationSlot(station, i, spot.x(), spot.y(), i < inputs));
        }
        for (int row = 0; row < 3; row++) {
            for (int col = 0; col < COLUMNS; col++) {
                addSlot(new Slot(inventory, 9 + row * COLUMNS + col, 8 + col * 18,
                        PharmacyLayout.INVENTORY_Y + row * 18));
            }
        }
        for (int col = 0; col < COLUMNS; col++) {
            addSlot(new Slot(inventory, col, 8 + col * 18, PharmacyLayout.HOTBAR_Y));
        }
        addDataSlots(data);
    }

    /** Les nombres de la vraie machine, relus à chaque tick pour le client. */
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
                    case DATA_STATUS -> status(cabinet, pos, kind, state).ordinal();
                    case DATA_CHOICE -> choiceIndex(state);
                    case DATA_PILL -> PharmacyData.table().pills().indexOf(ResourceLocation.tryParse(state.choice()));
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

    private static int choiceIndex(StationData state) {
        ResourceLocation choice = ResourceLocation.tryParse(state.choice());
        return choice == null ? -1
                : PharmacyStations.pillsOf(FamilyItem.familyOf(state.get(0))).indexOf(choice);
    }

    private static PharmacyStations.Status status(CabinetBlockEntity cabinet, BlockPos pos, StationKind kind,
            StationData state) {
        if (state.running()) {
            boolean powered = cabinet.getLevel() != null && PoweredRooms.isPowered(cabinet.getLevel(), pos);
            return powered ? PharmacyStations.Status.RUNNING : PharmacyStations.Status.PAUSED;
        }
        return PharmacyStations.evaluate(kind, state).status();
    }

    /** Les cases de la station vues comme un conteneur : chaque changement marque le coffret à sauvegarder. */
    private static final class View implements Container {
        private final CabinetBlockEntity cabinet;
        private final StationData state;

        View(CabinetBlockEntity cabinet, StationData state) {
            this.cabinet = cabinet;
            this.state = state;
        }

        @Override
        public int getContainerSize() {
            return state.slots();
        }

        @Override
        public boolean isEmpty() {
            return state.contents().isEmpty();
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

    /** Une case de la machine : l'entrée se verrouille pendant un lot, la sortie ne reçoit rien. */
    private final class StationSlot extends Slot {
        private final boolean input;

        StationSlot(Container container, int index, int x, int y, boolean input) {
            super(container, index, x, y);
            this.input = input;
        }

        @Override
        public boolean mayPlace(ItemStack stack) {
            return input && !running() && PharmacyStations.accepts(kind, getContainerSlot(), stack);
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

    public int progress() {
        return data.get(DATA_PROGRESS);
    }

    public int total() {
        return data.get(DATA_TOTAL);
    }

    public PharmacyStations.Status status() {
        PharmacyStations.Status[] all = PharmacyStations.Status.values();
        return all[Math.floorMod(data.get(DATA_STATUS), all.length)];
    }

    /** L'index de la pilule choisie dans {@link PharmacyStations#pillsOf}, ou -1. */
    public int choice() {
        return data.get(DATA_CHOICE);
    }

    /** La pilule choisie pour le lot en cours ou fini, ou {@code null}. */
    @Nullable
    public ResourceLocation chosenPill() {
        List<ResourceLocation> pills = PharmacyData.table().pills();
        int index = data.get(DATA_PILL);
        return index >= 0 && index < pills.size() ? pills.get(index) : null;
    }

    public boolean running() {
        PharmacyStations.Status status = status();
        return status == PharmacyStations.Status.RUNNING || status == PharmacyStations.Status.PAUSED;
    }

    @Override
    public ItemStack quickMoveStack(Player player, int index) {
        Slot slot = slots.get(index);
        if (!slot.hasItem()) {
            return ItemStack.EMPTY;
        }
        ItemStack stack = slot.getItem();
        ItemStack copy = stack.copy();
        boolean moved = index < stationSlots ? moveItemStackTo(stack, stationSlots, slots.size(), true)
                : !running() && moveItemStackTo(stack, 0, PharmacyStations.inputs(kind), false);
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
