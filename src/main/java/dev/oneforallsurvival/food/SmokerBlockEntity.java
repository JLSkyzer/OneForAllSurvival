package dev.oneforallsurvival.food;

import dev.oneforallsurvival.farm.FarmConfig;
import java.util.function.Predicate;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.tags.ItemTags;
import net.minecraft.world.Containers;
import net.minecraft.world.inventory.ContainerData;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.RecipeManager;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraftforge.common.capabilities.Capability;
import net.minecraftforge.common.capabilities.ForgeCapabilities;
import net.minecraftforge.common.util.LazyOptional;
import net.minecraftforge.items.IItemHandler;
import net.minecraftforge.items.IItemHandlerModifiable;
import net.minecraftforge.items.ItemStackHandler;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

/**
 * Le fumoir à bois : quatre aliments à la fois, du bois, du sel si l'on veut, et les rations ressortent, sans courant.
 * Dix cases : 0 à 3 les aliments, 4 à 7 les sorties (la sortie {@code i} reçoit l'aliment {@code i}), 8 le bois, 9 le sel.
 *
 * <p>Comme le séchoir : un aliment et son sel ne se paient qu'à la fin du fumage, le résultat est un objet neuf sans date,
 * un aliment avarié n'entre pas et ne fume pas, la progression repart de zéro seulement si l'objet de la case change.
 * Le bois ne brûle que pendant qu'un aliment fume ; une bûche donne {@code logBurnTicks} de fumée, une planche
 * {@code plankBurnTicks}. Dessus : les aliments ; côtés : le bois et le sel ; dessous : les rations.
 */
public final class SmokerBlockEntity extends BlockEntity {

    public static final int LANES = 4;
    public static final int SLOT_OUT0 = 4;
    public static final int SLOT_FUEL = 8;
    public static final int SLOT_SALT = 9;
    public static final int SLOTS = 10;

    private static final String TAG_ITEMS = "items";
    private static final String TAG_PROGRESS = "progress";
    private static final String TAG_BURN = "burn";
    private static final String TAG_BURN_TOTAL = "burnTotal";

    /** Lus par le menu : progression et durée de chaque emplacement, puis fumée restante et fumée totale. */
    public static final int DATA_BURN = 2 * LANES;
    public static final int DATA_BURN_TOTAL = DATA_BURN + 1;
    public static final int DATA_COUNT = DATA_BURN_TOTAL + 1;

    private final ItemStackHandler items = new ItemStackHandler(SLOTS) {
        @Override
        public boolean isItemValid(int slot, @NotNull ItemStack stack) {
            if (slot < LANES) {
                return !FoodOutput.isSpoiled(level, stack) && anyRecipe(r -> r.acceptsInput(stack));
            }
            return switch (slot) {
                case SLOT_FUEL -> burnTicks(stack) > 0;
                case SLOT_SALT -> stack.is(FoodTags.SALT);
                default -> false;
            };
        }

        @Override
        protected void onContentsChanged(int slot) {
            setChanged();
        }
    };

    private final int[] progress = new int[LANES];
    private final Item[] tracked = new Item[LANES];
    private int burn;
    private int burnTotal;

    private final ContainerData data = new ContainerData() {
        @Override
        public int get(int index) {
            if (index < LANES) {
                return progress[index];
            }
            if (index < 2 * LANES) {
                SmokingRecipe recipe = recipeFor(index - LANES);
                return recipe == null ? 0 : recipe.ticks();
            }
            return index == DATA_BURN ? burn : burnTotal;
        }

        @Override
        public void set(int index, int value) {}

        @Override
        public int getCount() {
            return DATA_COUNT;
        }
    };

    private LazyOptional<IItemHandler> allCap = LazyOptional.of(() -> items);
    private LazyOptional<IItemHandler> topCap = LazyOptional.of(() -> new FacedSlots(items, 0, LANES, true, false));
    private LazyOptional<IItemHandler> sideCap = LazyOptional.of(() -> new FacedSlots(items, SLOT_FUEL, SLOTS, true, false));
    private LazyOptional<IItemHandler> bottomCap = LazyOptional.of(() -> new FacedSlots(items, SLOT_OUT0, SLOT_OUT0 + LANES, false, true));

    public SmokerBlockEntity(BlockPos pos, BlockState state) {
        super(FoodRegistry.SMOKER_BE.get(), pos, state);
    }

    public IItemHandlerModifiable inventory() {
        return items;
    }

    public ContainerData data() {
        return data;
    }

    public int progress(int lane) {
        return progress[lane];
    }

    public int burnLeft() {
        return burn;
    }

    // ---------------------------------------------------------------------------------------------
    // Bois
    // ---------------------------------------------------------------------------------------------

    /** Ticks de fumée que donne cet objet : bûche, planche, ou l'une des listes réglables ; 0 sinon. */
    public static int burnTicks(ItemStack stack) {
        if (stack.isEmpty()) {
            return 0;
        }
        if (stack.is(ItemTags.LOGS)) {
            return FarmConfig.logBurnTicks();
        }
        if (stack.is(ItemTags.PLANKS)) {
            return FarmConfig.plankBurnTicks();
        }
        ResourceLocation id = BuiltInRegistries.ITEM.getKey(stack.getItem());
        for (String extra : FarmConfig.smokerExtraFuels()) {
            if (id.toString().equals(extra)) {
                return FarmConfig.plankBurnTicks() / 4;
            }
        }
        return 0;
    }

    // ---------------------------------------------------------------------------------------------
    // Recettes
    // ---------------------------------------------------------------------------------------------

    private boolean anyRecipe(Predicate<SmokingRecipe> test) {
        if (level == null) {
            return true;
        }
        for (SmokingRecipe recipe : level.getRecipeManager().getAllRecipesFor(FoodRegistry.SMOKING_TYPE.get())) {
            if (test.test(recipe)) {
                return true;
            }
        }
        return false;
    }

    @Nullable
    private SmokingRecipe recipeFor(int lane) {
        ItemStack input = items.getStackInSlot(lane);
        if (level == null || input.isEmpty()) {
            return null;
        }
        RecipeManager manager = level.getRecipeManager();
        for (SmokingRecipe recipe : manager.getAllRecipesFor(FoodRegistry.SMOKING_TYPE.get())) {
            if (recipe.acceptsInput(input)) {
                return recipe;
            }
        }
        return null;
    }

    private boolean salted() {
        ItemStack salt = items.getStackInSlot(SLOT_SALT);
        return !salt.isEmpty() && salt.is(FoodTags.SALT);
    }

    /** Cet emplacement a un aliment sain, une recette et de la place en sortie. */
    private boolean working(int lane, @Nullable SmokingRecipe recipe) {
        return recipe != null && !FoodOutput.isSpoiled(level, items.getStackInSlot(lane))
                && FoodOutput.fits(items.getStackInSlot(SLOT_OUT0 + lane), recipe.resultFor(salted()));
    }

    // ---------------------------------------------------------------------------------------------
    // Travail
    // ---------------------------------------------------------------------------------------------

    public static void serverTick(Level level, BlockPos pos, BlockState state, SmokerBlockEntity be) {
        be.tick();
    }

    /** Un tick de travail (appelé par le serveur à chaque tick ; les essais le jouent en boucle). */
    public void tick() {
        SmokingRecipe[] recipes = new SmokingRecipe[LANES];
        boolean any = false;
        for (int lane = 0; lane < LANES; lane++) {
            ItemStack input = items.getStackInSlot(lane);
            Item now = input.isEmpty() ? null : input.getItem();
            if (now != tracked[lane]) {
                tracked[lane] = now;
                progress[lane] = 0;
            }
            recipes[lane] = recipeFor(lane);
            any |= working(lane, recipes[lane]);
        }
        if (any && burn <= 0) {
            ItemStack fuel = items.getStackInSlot(SLOT_FUEL);
            int ticks = burnTicks(fuel);
            if (ticks > 0) {
                items.extractItem(SLOT_FUEL, 1, false);
                burn = ticks;
                burnTotal = ticks;
            }
        }
        boolean burning = any && burn > 0;
        if (burning) {
            burn--;
            for (int lane = 0; lane < LANES; lane++) {
                if (working(lane, recipes[lane])) {
                    progress[lane]++;
                    if (progress[lane] >= recipes[lane].ticks()) {
                        finish(lane, recipes[lane]);
                    }
                }
            }
            setChanged();
        }
        setLit(burning);
    }

    private void setLit(boolean now) {
        BlockState state = getBlockState();
        if (level != null && state.is(FoodRegistry.SMOKER.get()) && state.getValue(SmokerBlock.LIT) != now) {
            level.setBlock(worldPosition, state.setValue(SmokerBlock.LIT, now), 3);
        }
    }

    /** Le fumage d'un emplacement est fini : l'aliment (et un sel) est payé, la ration neuve arrive en sortie. */
    private void finish(int lane, SmokingRecipe recipe) {
        boolean salted = salted();
        ItemStack result = recipe.resultFor(salted);
        items.extractItem(lane, 1, false);
        if (salted) {
            items.extractItem(SLOT_SALT, 1, false);
        }
        FoodOutput.place(items, SLOT_OUT0 + lane, result, level);
        progress[lane] = 0;
    }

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
            if (side == null) {
                return allCap.cast();
            }
            return switch (side) {
                case DOWN -> bottomCap.cast();
                case UP -> topCap.cast();
                default -> sideCap.cast();
            };
        }
        return super.getCapability(cap, side);
    }

    @Override
    public void invalidateCaps() {
        super.invalidateCaps();
        allCap.invalidate();
        topCap.invalidate();
        sideCap.invalidate();
        bottomCap.invalidate();
    }

    @Override
    public void reviveCaps() {
        super.reviveCaps();
        allCap = LazyOptional.of(() -> items);
        topCap = LazyOptional.of(() -> new FacedSlots(items, 0, LANES, true, false));
        sideCap = LazyOptional.of(() -> new FacedSlots(items, SLOT_FUEL, SLOTS, true, false));
        bottomCap = LazyOptional.of(() -> new FacedSlots(items, SLOT_OUT0, SLOT_OUT0 + LANES, false, true));
    }

    // ---------------------------------------------------------------------------------------------
    // Sauvegarde
    // ---------------------------------------------------------------------------------------------

    @Override
    protected void saveAdditional(CompoundTag tag) {
        super.saveAdditional(tag);
        tag.put(TAG_ITEMS, items.serializeNBT());
        tag.putIntArray(TAG_PROGRESS, progress);
        tag.putInt(TAG_BURN, burn);
        tag.putInt(TAG_BURN_TOTAL, burnTotal);
    }

    @Override
    public void load(CompoundTag tag) {
        super.load(tag);
        items.deserializeNBT(tag.getCompound(TAG_ITEMS));
        int[] saved = tag.getIntArray(TAG_PROGRESS);
        for (int lane = 0; lane < LANES; lane++) {
            progress[lane] = lane < saved.length ? saved[lane] : 0;
            ItemStack input = items.getStackInSlot(lane);
            tracked[lane] = input.isEmpty() ? null : input.getItem();
        }
        burn = tag.getInt(TAG_BURN);
        burnTotal = tag.getInt(TAG_BURN_TOTAL);
    }
}
