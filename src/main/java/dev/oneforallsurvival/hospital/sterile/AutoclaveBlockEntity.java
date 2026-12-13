package dev.oneforallsurvival.hospital.sterile;

import net.minecraft.sounds.SoundSource;
import net.minecraft.sounds.SoundEvents;
import dev.oneforallsurvival.food.FoodRegistry;
import dev.oneforallsurvival.hospital.HospitalConfig;
import dev.oneforallsurvival.hospital.HospitalRegistry;
import dev.oneforallsurvival.machine.ElectricMachineBlockEntity;
import dev.oneforallsurvival.machine.MachineState;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.Containers;
import net.minecraft.world.inventory.ContainerData;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraftforge.common.capabilities.Capability;
import net.minecraftforge.common.capabilities.ForgeCapabilities;
import net.minecraftforge.common.util.LazyOptional;
import net.minecraftforge.fluids.FluidStack;
import net.minecraftforge.fluids.capability.IFluidHandler;
import net.minecraftforge.fluids.capability.templates.FluidTank;
import net.minecraftforge.items.IItemHandler;
import net.minecraftforge.items.IItemHandlerModifiable;
import net.minecraftforge.items.ItemStackHandler;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

/**
 * L'autoclave (lot M5, tâche 7), bâtie comme le dessalinisateur : huit cases d'instruments, une cuve de 2 000 mB d'eau
 * potable, une case pour les bouteilles d'eau potable (rendues vides dans la case suivante) et un cycle.
 *
 * <p>Un cycle dure {@link HospitalConfig#autoclaveCycleTicks()} ticks de travail à {@link HospitalConfig#autoclaveEnergy()}
 * FE par tick. Il ne démarre que s'il y a au moins un instrument sale et assez d'eau ({@link AutoclaveRules}) ; son temps
 * n'avance que sous courant et se garde tel quel à la coupure, à la panne et au rechargement. À sa fin, il consomme
 * {@link HospitalConfig#autoclaveWater()} mB et rend stériles tous les instruments sales présents. Si les instruments
 * sales sont retirés en cours de cycle, le cycle repart de zéro (l'eau, payée à la fin, n'est pas perdue).
 *
 * <p>Vers les tuyaux : une seule capability de fluides, sur toutes les faces, qui ne remplit que de l'eau potable et ne
 * laisse rien sortir. Casser la machine rend les objets des cases ; la cuve se perd.
 */
public final class AutoclaveBlockEntity extends ElectricMachineBlockEntity {

    public static final int INSTRUMENT_SLOTS = 8;
    /** La bouteille d'eau potable qui se vide dans la cuve. */
    public static final int SLOT_BOTTLE_IN = 8;
    /** La bouteille de verre rendue vide. */
    public static final int SLOT_BOTTLE_OUT = 9;
    public static final int SLOTS = 10;
    public static final int TANK_CAPACITY = 2000;
    /** Eau potable que contient une bouteille (comme celle du dessalinisateur). */
    public static final int BOTTLE_MB = 250;

    private static final String TAG_ITEMS = "items";
    private static final String TAG_WATER = "water";
    private static final String TAG_PROGRESS = "progress";

    /** Nombres lus par le menu : énergie, capacité, état, eau, progression, durée du cycle, sales, coût en eau. */
    public static final int DATA_ENERGY = 0;
    public static final int DATA_CAPACITY = 1;
    public static final int DATA_STATE = 2;
    public static final int DATA_WATER = 3;
    public static final int DATA_PROGRESS = 4;
    public static final int DATA_CYCLE = 5;
    public static final int DATA_DIRTY = 6;
    public static final int DATA_COST = 7;
    public static final int DATA_COUNT = 8;

    /** Les instruments entrent dans leurs huit cases, la bouteille pleine dans la sienne ; les sorties ne reçoivent rien. */
    private final ItemStackHandler items = new ItemStackHandler(SLOTS) {
        @Override
        protected void onContentsChanged(int slot) {
            setChanged();
        }

        @Override
        public boolean isItemValid(int slot, @NotNull ItemStack stack) {
            if (slot < INSTRUMENT_SLOTS) {
                return Sterility.isInstrument(stack);
            }
            return slot == SLOT_BOTTLE_IN && stack.is(FoodRegistry.POTABLE_WATER_BOTTLE.get());
        }
    };

    private final FluidTank water = new FluidTank(TANK_CAPACITY,
            stack -> stack.getFluid().isSame(FoodRegistry.POTABLE_WATER.get())) {
        @Override
        protected void onContentsChanged() {
            setChanged();
        }
    };

    /** Ce que voient les tuyaux : de l'eau potable entre, rien ne sort. */
    private final IFluidHandler pipes = new IFluidHandler() {
        @Override
        public int getTanks() {
            return 1;
        }

        @NotNull
        @Override
        public FluidStack getFluidInTank(int tank) {
            return water.getFluid().copy();
        }

        @Override
        public int getTankCapacity(int tank) {
            return TANK_CAPACITY;
        }

        @Override
        public boolean isFluidValid(int tank, @NotNull FluidStack stack) {
            return water.isFluidValid(stack);
        }

        @Override
        public int fill(FluidStack resource, FluidAction action) {
            if (!water.isFluidValid(resource)) {
                return 0;
            }
            // Source ou courante, la cuve ne garde qu'une sorte d'eau potable.
            return water.fill(new FluidStack(FoodRegistry.POTABLE_WATER.get(), resource.getAmount()), action);
        }

        @NotNull
        @Override
        public FluidStack drain(FluidStack resource, FluidAction action) {
            return FluidStack.EMPTY;
        }

        @NotNull
        @Override
        public FluidStack drain(int maxDrain, FluidAction action) {
            return FluidStack.EMPTY;
        }
    };

    private final ContainerData data = new ContainerData() {
        @Override
        public int get(int index) {
            return switch (index) {
                case DATA_ENERGY -> energy().getEnergyStored();
                case DATA_CAPACITY -> energy().getMaxEnergyStored();
                case DATA_STATE -> state().ordinal();
                case DATA_WATER -> water.getFluidAmount();
                case DATA_PROGRESS -> progress;
                case DATA_CYCLE -> HospitalConfig.autoclaveCycleTicks();
                case DATA_DIRTY -> dirtyCount();
                case DATA_COST -> HospitalConfig.autoclaveWater();
                default -> 0;
            };
        }

        @Override
        public void set(int index, int value) {}

        @Override
        public int getCount() {
            return DATA_COUNT;
        }
    };

    private LazyOptional<IItemHandler> itemCap = LazyOptional.of(() -> items);
    private LazyOptional<IFluidHandler> fluidCap = LazyOptional.of(() -> pipes);

    /** Ticks de travail du cycle en cours. */
    private int progress;
    /** Les instruments sales vus à chaque case au dernier tick de travail ({@code null} : pas encore relevé). */
    private final ItemStack[] loaded = new ItemStack[INSTRUMENT_SLOTS];
    /** Rythme du chuintement de vapeur pendant un cycle. */
    private static final int HISS_TICKS = 40;

    public AutoclaveBlockEntity(BlockPos pos, BlockState state) {
        super(HospitalRegistry.AUTOCLAVE_BE.get(), pos, state, HospitalConfig.autoclaveCapacity(), TOWN_MAX_RECEIVE);
    }

    /** Les dix cases, pour le menu, les tests et le bloc. */
    public IItemHandlerModifiable inventory() {
        return items;
    }

    /** La cuve d'eau potable, côté machine (le tuyau passe par la capability). */
    public FluidTank waterTank() {
        return water;
    }

    public ContainerData data() {
        return data;
    }

    public int progress() {
        return progress;
    }

    /** Le nombre d'instruments sales (de piles) dans les huit cases : celui qui dit s'il y a quelque chose à faire. */
    public int dirtyCount() {
        int count = 0;
        for (int slot = 0; slot < INSTRUMENT_SLOTS; slot++) {
            if (Sterility.isDirty(items.getStackInSlot(slot))) {
                count++;
            }
        }
        return count;
    }

    // ---------------------------------------------------------------------------------------------
    // Travail
    // ---------------------------------------------------------------------------------------------

    @Override
    protected boolean wantsToWork() {
        return AutoclaveRules.canWork(water.getFluidAmount(), HospitalConfig.autoclaveWater(), dirtyCount() > 0);
    }

    @Override
    protected int energyPerTick() {
        return HospitalConfig.autoclaveEnergy();
    }

    @Override
    protected void workTick() {
        // Un instrument sale ajouté en cours de route n'a pas fait son cycle : le cycle repart pour tous.
        if (noteDirty() && progress > 0) {
            progress = 0;
        }
        progress++;
        if (level != null && progress % HISS_TICKS == 1) {
            level.playSound(null, worldPosition, SoundEvents.FIRE_EXTINGUISH, SoundSource.BLOCKS, 0.2f, 1.5f);
        }
        if (AutoclaveRules.cycleDone(progress, HospitalConfig.autoclaveCycleTicks())) {
            finishCycle();
        }
    }

    /** Le cycle s'achève : l'eau est payée et chaque instrument sale présent redevient stérile. */
    private void finishCycle() {
        int left = AutoclaveRules.waterAfter(water.getFluidAmount(), HospitalConfig.autoclaveWater());
        water.drain(water.getFluidAmount() - left, IFluidHandler.FluidAction.EXECUTE);
        for (int slot = 0; slot < INSTRUMENT_SLOTS; slot++) {
            ItemStack stack = items.getStackInSlot(slot);
            if (Sterility.isDirty(stack)) {
                ItemStack clean = stack.copy();
                Sterility.sterilise(clean);
                items.setStackInSlot(slot, clean);
            }
        }
        progress = 0;
        setChanged();
        if (level != null) {
            level.playSound(null, worldPosition, SoundEvents.NOTE_BLOCK_CHIME.value(), SoundSource.BLOCKS, 0.8f, 0.9f);
            level.playSound(null, worldPosition, SoundEvents.FIRE_EXTINGUISH, SoundSource.BLOCKS, 0.6f, 0.9f);
        }
    }

    /** Vrai quand des instruments sales sont arrivés dans une case depuis le dernier tick de travail. */
    private boolean noteDirty() {
        boolean added = false;
        for (int slot = 0; slot < INSTRUMENT_SLOTS; slot++) {
            ItemStack stack = items.getStackInSlot(slot);
            ItemStack now = Sterility.isDirty(stack) ? stack.copy() : ItemStack.EMPTY;
            ItemStack before = loaded[slot];
            if (before != null && !now.isEmpty()
                    && (!ItemStack.isSameItemSameTags(now, before) || now.getCount() > before.getCount())) {
                added = true;
            }
            loaded[slot] = now;
        }
        return added;
    }

    @Override
    protected void afterTick(Level world, MachineState tickState) {
        // En panne, la machine ne fait plus rien, pas même ce qui est gratuit.
        if (tickState == MachineState.FAULT) {
            return;
        }
        // Plus d'instrument sale : le cycle en cours n'a plus d'objet, il repart de zéro à la prochaine charge.
        if (progress > 0 && dirtyCount() == 0) {
            progress = 0;
            setChanged();
        }
        fillFromBottle();
    }

    /** Une bouteille d'eau potable se vide dans la cuve (sans courant non plus) ; la bouteille de verre est rendue. */
    private void fillFromBottle() {
        ItemStack bottle = items.getStackInSlot(SLOT_BOTTLE_IN);
        if (bottle.isEmpty() || !bottle.is(FoodRegistry.POTABLE_WATER_BOTTLE.get())) {
            return;
        }
        if (!AutoclaveRules.canTakeBottle(water.getFluidAmount(), TANK_CAPACITY, BOTTLE_MB,
                canAdd(SLOT_BOTTLE_OUT, Items.GLASS_BOTTLE))) {
            return;
        }
        water.fill(new FluidStack(FoodRegistry.POTABLE_WATER.get(), BOTTLE_MB), IFluidHandler.FluidAction.EXECUTE);
        items.extractItem(SLOT_BOTTLE_IN, 1, false);
        ItemStack out = items.getStackInSlot(SLOT_BOTTLE_OUT);
        items.setStackInSlot(SLOT_BOTTLE_OUT, out.isEmpty() ? new ItemStack(Items.GLASS_BOTTLE)
                : out.copyWithCount(out.getCount() + 1));
    }

    /** Reste-t-il de la place pour un objet de plus dans cette case de sortie ? */
    private boolean canAdd(int slot, Item item) {
        ItemStack stack = items.getStackInSlot(slot);
        return stack.isEmpty() || (stack.is(item) && stack.getCount() < stack.getMaxStackSize());
    }

    /** Jette les objets au sol et vide les cases : appelé quand le bloc disparaît. La cuve, elle, se perd. */
    void dropContents(Level world, BlockPos pos) {
        for (int slot = 0; slot < items.getSlots(); slot++) {
            ItemStack stack = items.getStackInSlot(slot);
            if (!stack.isEmpty()) {
                Containers.dropItemStack(world, pos.getX(), pos.getY(), pos.getZ(), stack.copy());
                items.setStackInSlot(slot, ItemStack.EMPTY);
            }
        }
    }

    // ---------------------------------------------------------------------------------------------
    // Faces
    // ---------------------------------------------------------------------------------------------

    @NotNull
    @Override
    public <T> LazyOptional<T> getCapability(@NotNull Capability<T> cap, @Nullable Direction side) {
        if (cap == ForgeCapabilities.ITEM_HANDLER) {
            return itemCap.cast();
        }
        if (cap == ForgeCapabilities.FLUID_HANDLER) {
            return fluidCap.cast();
        }
        return super.getCapability(cap, side);
    }

    @Override
    public void invalidateCaps() {
        super.invalidateCaps();
        itemCap.invalidate();
        fluidCap.invalidate();
    }

    @Override
    public void reviveCaps() {
        super.reviveCaps();
        itemCap = LazyOptional.of(() -> items);
        fluidCap = LazyOptional.of(() -> pipes);
    }

    // ---------------------------------------------------------------------------------------------
    // Sauvegarde
    // ---------------------------------------------------------------------------------------------

    @Override
    protected void saveAdditional(CompoundTag tag) {
        super.saveAdditional(tag);
        tag.put(TAG_ITEMS, items.serializeNBT());
        tag.put(TAG_WATER, water.writeToNBT(new CompoundTag()));
        tag.putInt(TAG_PROGRESS, progress);
    }

    @Override
    public void load(CompoundTag tag) {
        super.load(tag);
        items.deserializeNBT(tag.getCompound(TAG_ITEMS));
        water.readFromNBT(tag.getCompound(TAG_WATER));
        progress = Math.max(0, tag.getInt(TAG_PROGRESS));
    }
}
