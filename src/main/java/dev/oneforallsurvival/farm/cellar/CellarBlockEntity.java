package dev.oneforallsurvival.farm.cellar;

import dev.oneforallsurvival.food.DecayState;
import dev.oneforallsurvival.food.FoodStamp;
import dev.oneforallsurvival.role.RoleGate;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.Containers;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.ContainerData;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraftforge.common.capabilities.Capability;
import net.minecraftforge.common.capabilities.ForgeCapabilities;
import net.minecraftforge.common.util.LazyOptional;
import net.minecraftforge.items.IItemHandler;
import net.minecraftforge.items.IItemHandlerModifiable;
import net.minecraftforge.items.ItemStackHandler;
import net.minecraftforge.items.wrapper.RangedWrapper;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

/**
 * Un poste de la cave : le tonneau de fermentation ou la presse à fromage (même classe, {@link CellarStation}).
 *
 * <p>Cases : les entrées d'abord, puis les sorties. Fermer (réservé à l'agriculteur) consomme dans chaque case le nombre
 * d'objets de la recette, les garde en réserve (« lot ») et fixe une <b>date de fin du monde</b> : rien ne tourne en
 * boucle, la date est relue chaque seconde de jeu, à l'ouverture et à l'extraction. Un poste déchargé la retrouve donc à
 * son retour, et serveur éteint le temps du monde ne court pas. À la fin, le produit et les restes de contenants
 * (seau, bouteille) arrivent en sortie ; un produit oublié trop longtemps est remplacé par celui de la recette (le vin
 * devient du vinaigre), en même quantité.
 *
 * <p>Interrompre rend le lot au joueur (le surplus tombe au pied du poste). Le contenu entier est jeté quand le bloc
 * disparaît : rien ne se perd.
 */
public final class CellarBlockEntity extends BlockEntity {

    public static final int DATA_STATE = 0;
    public static final int DATA_REMAINING_LOW = 1;
    public static final int DATA_REMAINING_HIGH = 2;
    public static final int DATA_TOTAL_LOW = 3;
    public static final int DATA_TOTAL_HIGH = 4;
    /** Un refus récent à montrer dans l'écran (la barre d'action est cachée sous un écran de conteneur) : 0 = rien. */
    public static final int DATA_NOTICE = 5;
    public static final int DATA_COUNT = 6;

    public static final int NOTICE_FARMER_ONLY = 1;
    public static final int NOTICE_NO_RECIPE = 2;
    public static final int NOTICE_OUTPUT_FULL = 3;
    public static final int NOTICE_BUSY = 4;
    public static final int NOTICE_STARTED = 5;
    private static final long NOTICE_TICKS = 60;

    private static final String TAG_ITEMS = "items";
    private static final String TAG_BATCH = "batch";
    private static final String TAG_RECIPE = "recipe";
    private static final String TAG_UNTIL = "until";
    private static final String TAG_TOTAL = "total";
    private static final String TAG_FINISHED = "finished";
    private static final String TAG_REPLACED = "replaced";

    /** Les messages de refus et de retour. */
    public static final String MSG_NO_RECIPE = "message.oneforallsurvival.cellar.no_recipe";
    public static final String MSG_BUSY = "message.oneforallsurvival.cellar.busy";
    public static final String MSG_OUTPUT_FULL = "message.oneforallsurvival.cellar.output_full";
    public static final String MSG_STARTED = "message.oneforallsurvival.cellar.started";
    public static final String MSG_INTERRUPTED = "message.oneforallsurvival.cellar.interrupted";

    private final CellarStation station;
    private final ItemStackHandler items;

    /** Les objets consommés par la fermeture en cours : rendus à l'interruption. */
    private final List<ItemStack> batch = new ArrayList<>();
    @Nullable
    private ResourceLocation recipeId;
    /** Marque « pas de date » : une vraie date peut être négative quand les essais reculent l'horloge. */
    private static final long UNSET = Long.MIN_VALUE;

    /** Date du monde de la fin du travail ; {@link #UNSET} si le poste ne travaille pas. */
    private long workUntil = UNSET;
    /** Durée totale de la fermentation en cours, pour la jauge. */
    private int workTotal;
    /** Date du monde de la fin du dernier produit (sert au vin oublié) ; {@link #UNSET} sans produit. */
    private long finishedAt = UNSET;
    private boolean replaced;
    private int noticeCode;
    private long noticeUntil;

    private final ContainerData data = new ContainerData() {
        @Override
        public int get(int index) {
            long now = level == null ? 0 : level.getGameTime();
            return switch (index) {
                case DATA_STATE -> state().ordinal();
                case DATA_REMAINING_LOW -> (int) (CellarRules.remaining(now, workUntil) & 0xFFFF);
                case DATA_REMAINING_HIGH -> (int) ((CellarRules.remaining(now, workUntil) >> 16) & 0xFFFF);
                case DATA_TOTAL_LOW -> workTotal & 0xFFFF;
                case DATA_TOTAL_HIGH -> (workTotal >> 16) & 0xFFFF;
                case DATA_NOTICE -> now < noticeUntil ? noticeCode : 0;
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

    private LazyOptional<IItemHandler> allCap;
    private LazyOptional<IItemHandler> insertCap;
    private LazyOptional<IItemHandler> extractCap;

    public CellarBlockEntity(BlockEntityType<?> type, BlockPos pos, BlockState state, CellarStation station) {
        super(type, pos, state);
        this.station = station;
        this.items = new ItemStackHandler(station.slots()) {
            @Override
            public boolean isItemValid(int slot, @NotNull ItemStack stack) {
                return isInputSlot(slot) && accepts(stack);
            }

            @Override
            protected void onContentsChanged(int slot) {
                setChanged();
                afterSlotChange();
            }
        };
        makeCaps();
    }

    private void makeCaps() {
        allCap = LazyOptional.of(() -> items);
        insertCap = LazyOptional.of(() -> new FaceHandler(items, 0, station.inputs(), true, false));
        extractCap = LazyOptional.of(() -> new FaceHandler(items, station.inputs(), station.slots(), false, true));
    }

    public CellarStation station() {
        return station;
    }

    public IItemHandlerModifiable inventory() {
        return items;
    }

    public ContainerData data() {
        return data;
    }

    public boolean isInputSlot(int slot) {
        return slot >= 0 && slot < station.inputs();
    }

    /** Dérivé du contenu, jamais stocké : travaille, produit prêt, ou rien. */
    public CellarState state() {
        if (workUntil != UNSET) {
            return CellarState.WORKING;
        }
        for (int slot = station.inputs(); slot < station.slots(); slot++) {
            if (!items.getStackInSlot(slot).isEmpty()) {
                return CellarState.READY;
            }
        }
        return CellarState.IDLE;
    }

    public long workUntil() {
        return workUntil;
    }

    /** Essais : l'heure de fin et de fin du produit reculent de {@code ticks}, comme si ce temps du monde s'était écoulé. */
    public void rewind(long ticks) {
        if (workUntil != UNSET) {
            workUntil -= ticks;
        }
        if (finishedAt != UNSET) {
            finishedAt -= ticks;
        }
        setChanged();
    }

    // ---------------------------------------------------------------------------------------------
    // Recettes
    // ---------------------------------------------------------------------------------------------

    private List<FermentingRecipe> recipes() {
        if (level == null) {
            return List.of();
        }
        List<FermentingRecipe> out = new ArrayList<>();
        for (FermentingRecipe recipe : level.getRecipeManager().getAllRecipesFor(CellarRegistry.FERMENTING_TYPE.get())) {
            if (recipe.station() == station) {
                out.add(recipe);
            }
        }
        return out;
    }

    /** Cet objet peut-il entrer comme ingrédient (une recette du poste l'utilise, et il n'est pas avarié) ? */
    public boolean accepts(ItemStack stack) {
        if (stack.isEmpty() || (level != null && FoodStamp.state(stack, FoodStamp.now(level)) == DecayState.SPOILED)) {
            return false;
        }
        if (level == null) {
            return true;
        }
        for (FermentingRecipe recipe : recipes()) {
            if (recipe.usesItem(stack)) {
                return true;
            }
        }
        return false;
    }

    private List<ItemStack> inputs() {
        List<ItemStack> stacks = new ArrayList<>();
        for (int slot = 0; slot < station.inputs(); slot++) {
            stacks.add(items.getStackInSlot(slot));
        }
        return stacks;
    }

    @Nullable
    private FermentingRecipe findRecipe() {
        List<ItemStack> inputs = inputs();
        for (FermentingRecipe recipe : recipes()) {
            if (recipe.assign(inputs) != null) {
                return recipe;
            }
        }
        return null;
    }

    @Nullable
    private FermentingRecipe recipeById(@Nullable ResourceLocation id) {
        if (id == null || level == null) {
            return null;
        }
        Optional<? extends net.minecraft.world.item.crafting.Recipe<?>> found = level.getRecipeManager().byKey(id);
        return found.isPresent() && found.get() instanceof FermentingRecipe recipe ? recipe : null;
    }

    /** Le produit et les restes de contenants, fusionnés par objet ; {@code null} s'ils ne tiennent pas dans les sorties. */
    @Nullable
    private List<ItemStack> outputsFor(FermentingRecipe recipe, List<ItemStack> consumed) {
        List<ItemStack> out = new ArrayList<>();
        ItemStack product = recipe.result();
        if (product.isEmpty() || product.getCount() > product.getMaxStackSize()) {
            return null;
        }
        out.add(product);
        for (ItemStack used : consumed) {
            if (!used.hasCraftingRemainingItem()) {
                continue;
            }
            ItemStack rest = used.getCraftingRemainingItem();
            rest.setCount(used.getCount());
            boolean merged = false;
            for (ItemStack existing : out) {
                if (ItemStack.isSameItemSameTags(existing, rest)
                        && existing.getCount() + rest.getCount() <= existing.getMaxStackSize()) {
                    existing.grow(rest.getCount());
                    merged = true;
                    break;
                }
            }
            if (!merged) {
                if (rest.getCount() > rest.getMaxStackSize()) {
                    return null;
                }
                out.add(rest);
            }
        }
        return out.size() <= station.outputs() ? out : null;
    }

    // ---------------------------------------------------------------------------------------------
    // Gestes
    // ---------------------------------------------------------------------------------------------

    /** Fermer ou presser : le geste réservé à l'agriculteur. Dit pourquoi en cas de refus. Renvoie vrai si c'est lancé. */
    public boolean start(ServerPlayer player) {
        if (level == null || level.isClientSide) {
            return false;
        }
        settle();
        if (workUntil != UNSET) {
            notice(NOTICE_BUSY);
            player.displayClientMessage(Component.translatable(MSG_BUSY), true);
            return false;
        }
        for (int slot = station.inputs(); slot < station.slots(); slot++) {
            if (!items.getStackInSlot(slot).isEmpty()) {
                notice(NOTICE_OUTPUT_FULL);
                player.displayClientMessage(Component.translatable(MSG_OUTPUT_FULL), true);
                return false;
            }
        }
        FermentingRecipe recipe = findRecipe();
        // Les boissons se brassent par tout le monde ; le reste (et un contenu sans recette) reste à l'agriculteur.
        if ((recipe == null || !recipe.openToAll()) && !RoleGate.requireFarmer(player)) {
            notice(NOTICE_FARMER_ONLY);
            return false;
        }
        if (recipe == null) {
            notice(NOTICE_NO_RECIPE);
            player.displayClientMessage(Component.translatable(MSG_NO_RECIPE), true);
            return false;
        }
        int[] slotOf = recipe.assign(inputs());
        List<ItemStack> consumed = new ArrayList<>();
        for (int i = 0; i < slotOf.length; i++) {
            ItemStack slotStack = items.getStackInSlot(slotOf[i]);
            ItemStack taken = slotStack.copy();
            taken.setCount(recipe.entries().get(i).count());
            consumed.add(taken);
        }
        if (outputsFor(recipe, consumed) == null) {
            notice(NOTICE_OUTPUT_FULL);
            player.displayClientMessage(Component.translatable(MSG_OUTPUT_FULL), true);
            return false;
        }
        for (int i = 0; i < slotOf.length; i++) {
            items.extractItem(slotOf[i], recipe.entries().get(i).count(), false);
        }
        batch.clear();
        batch.addAll(consumed);
        recipeId = recipe.getId();
        workTotal = recipe.ticks();
        workUntil = level.getGameTime() + recipe.ticks();
        finishedAt = UNSET;
        replaced = false;
        setChanged();
        syncBlockState();
        level.playSound(null, worldPosition, station == CellarStation.BARREL ? SoundEvents.BARREL_CLOSE
                : SoundEvents.PISTON_EXTEND, SoundSource.BLOCKS, 0.8F, 1.0F);
        notice(NOTICE_STARTED);
        player.displayClientMessage(Component.translatable(MSG_STARTED), true);
        return true;
    }

    private void notice(int code) {
        noticeCode = code;
        noticeUntil = level.getGameTime() + NOTICE_TICKS;
    }

    /** Soulever le couvercle : le travail s'arrête, le lot revient au joueur (surplus au sol). Ouvert à tous. */
    public boolean interrupt(Player player) {
        if (level == null || level.isClientSide) {
            return false;
        }
        settle();
        if (workUntil == UNSET) {
            return false;
        }
        for (ItemStack stack : batch) {
            ItemStack left = stack.copy();
            if (!player.getInventory().add(left)) {
                Containers.dropItemStack(level, player.getX(), player.getY(), player.getZ(), left);
            }
        }
        clearWork();
        player.displayClientMessage(Component.translatable(MSG_INTERRUPTED), true);
        level.playSound(null, worldPosition, SoundEvents.BARREL_OPEN, SoundSource.BLOCKS, 0.8F, 1.0F);
        return true;
    }

    private void clearWork() {
        batch.clear();
        recipeId = null;
        workUntil = UNSET;
        workTotal = 0;
        setChanged();
        syncBlockState();
    }

    // ---------------------------------------------------------------------------------------------
    // Temps du monde
    // ---------------------------------------------------------------------------------------------

    /** Relit les dates du monde : fin du travail, vin oublié, retour à vide. Appelé aussi à chaque ouverture. */
    public void settle() {
        if (level == null || level.isClientSide) {
            return;
        }
        long now = level.getGameTime();
        if (workUntil != UNSET && now >= workUntil) {
            finish();
        }
        if (workUntil == UNSET && finishedAt != UNSET && !replaced) {
            FermentingRecipe recipe = recipeById(recipeId);
            if (recipe == null || recipe.forgottenAfter() <= 0) {
                replaced = true;
            } else if (CellarRules.forgotten(now, finishedAt, recipe.forgottenAfter())) {
                replaceForgotten(recipe);
            }
        }
        refreshAfterOutputs();
    }

    private void finish() {
        FermentingRecipe recipe = recipeById(recipeId);
        long end = workUntil;
        List<ItemStack> consumed = new ArrayList<>(batch);
        List<ItemStack> outputs = recipe == null ? null : outputsFor(recipe, consumed);
        if (outputs == null) {
            // La recette a disparu ou ne tient plus : rien ne se perd, le lot est jeté au pied du poste.
            for (ItemStack stack : consumed) {
                Containers.dropItemStack(level, worldPosition.getX() + 0.5, worldPosition.getY() + 1.0,
                        worldPosition.getZ() + 0.5, stack.copy());
            }
            clearWork();
            return;
        }
        int slot = station.inputs();
        for (ItemStack out : outputs) {
            items.setStackInSlot(slot++, out);
        }
        batch.clear();
        workUntil = UNSET;
        workTotal = 0;
        finishedAt = end;
        replaced = false;
        setChanged();
        syncBlockState();
        level.playSound(null, worldPosition, SoundEvents.BREWING_STAND_BREW, SoundSource.BLOCKS, 0.6F, 1.2F);
    }

    private void replaceForgotten(FermentingRecipe recipe) {
        ItemStack replacement = recipe.forgottenResult();
        if (!replacement.isEmpty()) {
            for (int slot = station.inputs(); slot < station.slots(); slot++) {
                ItemStack in = items.getStackInSlot(slot);
                if (!in.isEmpty() && in.is(recipe.result().getItem())) {
                    ItemStack turned = replacement.copy();
                    turned.setCount(in.getCount());
                    items.setStackInSlot(slot, turned);
                }
            }
        }
        replaced = true;
        setChanged();
    }

    /** Quand toutes les sorties sont vidées, le poste n'a plus de produit fini : ses dates s'effacent. */
    private void refreshAfterOutputs() {
        if (workUntil == UNSET && finishedAt != UNSET && state() == CellarState.IDLE) {
            finishedAt = UNSET;
            recipeId = null;
            replaced = false;
            setChanged();
        }
        syncBlockState();
    }

    private void afterSlotChange() {
        if (level != null && !level.isClientSide) {
            refreshAfterOutputs();
        }
    }

    private void syncBlockState() {
        if (level == null || level.isClientSide) {
            return;
        }
        BlockState current = getBlockState();
        if (current.getBlock() instanceof CellarBlock && current.getValue(CellarBlock.STATE) != state()) {
            level.setBlock(worldPosition, current.setValue(CellarBlock.STATE, state()), 3);
        }
    }

    public static void serverTick(Level level, BlockPos pos, BlockState state, CellarBlockEntity be) {
        if (level.getGameTime() % 20 == be.tickOffset()) {
            be.settle();
        }
    }

    private int tickOffset() {
        return Math.floorMod(worldPosition.hashCode(), 20);
    }

    // ---------------------------------------------------------------------------------------------
    // Contenu jeté
    // ---------------------------------------------------------------------------------------------

    /** Jette tout au sol : cases, et lot en cours (les ingrédients). Appelé quand le bloc disparaît. */
    void dropContents(Level world, BlockPos pos) {
        for (int slot = 0; slot < items.getSlots(); slot++) {
            ItemStack stack = items.getStackInSlot(slot);
            if (!stack.isEmpty()) {
                Containers.dropItemStack(world, pos.getX() + 0.5, pos.getY() + 0.5, pos.getZ() + 0.5, stack.copy());
                items.setStackInSlot(slot, ItemStack.EMPTY);
            }
        }
        for (ItemStack stack : batch) {
            Containers.dropItemStack(world, pos.getX() + 0.5, pos.getY() + 0.5, pos.getZ() + 0.5, stack.copy());
        }
        batch.clear();
        workUntil = UNSET;
    }

    // ---------------------------------------------------------------------------------------------
    // Faces : le dessus et les côtés reçoivent les ingrédients (poste au repos), le dessous livre le produit
    // ---------------------------------------------------------------------------------------------

    private final class FaceHandler extends RangedWrapper {
        private final boolean canInsert;
        private final boolean canExtract;

        FaceHandler(IItemHandlerModifiable handler, int from, int to, boolean canInsert, boolean canExtract) {
            super(handler, from, to);
            this.canInsert = canInsert;
            this.canExtract = canExtract;
        }

        @NotNull
        @Override
        public ItemStack insertItem(int slot, @NotNull ItemStack stack, boolean simulate) {
            return canInsert && workUntil == UNSET && isItemValid(slot, stack) ? super.insertItem(slot, stack, simulate) : stack;
        }

        @NotNull
        @Override
        public ItemStack extractItem(int slot, int amount, boolean simulate) {
            if (!canExtract) {
                return ItemStack.EMPTY;
            }
            settle();
            return super.extractItem(slot, amount, simulate);
        }

        @Override
        public boolean isItemValid(int slot, @NotNull ItemStack stack) {
            return canInsert && super.isItemValid(slot, stack);
        }
    }

    @NotNull
    @Override
    public <T> LazyOptional<T> getCapability(@NotNull Capability<T> cap, @Nullable Direction side) {
        if (cap == ForgeCapabilities.ITEM_HANDLER) {
            if (side == null) {
                return allCap.cast();
            }
            return (side == Direction.DOWN ? extractCap : insertCap).cast();
        }
        return super.getCapability(cap, side);
    }

    @Override
    public void invalidateCaps() {
        super.invalidateCaps();
        allCap.invalidate();
        insertCap.invalidate();
        extractCap.invalidate();
    }

    @Override
    public void reviveCaps() {
        super.reviveCaps();
        makeCaps();
    }

    // ---------------------------------------------------------------------------------------------
    // Sauvegarde
    // ---------------------------------------------------------------------------------------------

    @Override
    protected void saveAdditional(CompoundTag tag) {
        super.saveAdditional(tag);
        tag.put(TAG_ITEMS, items.serializeNBT());
        ListTag list = new ListTag();
        for (ItemStack stack : batch) {
            list.add(stack.save(new CompoundTag()));
        }
        tag.put(TAG_BATCH, list);
        if (recipeId != null) {
            tag.putString(TAG_RECIPE, recipeId.toString());
        }
        tag.putLong(TAG_UNTIL, workUntil);
        tag.putInt(TAG_TOTAL, workTotal);
        tag.putLong(TAG_FINISHED, finishedAt);
        tag.putBoolean(TAG_REPLACED, replaced);
    }

    @Override
    public void load(CompoundTag tag) {
        super.load(tag);
        items.deserializeNBT(tag.getCompound(TAG_ITEMS));
        batch.clear();
        for (Tag t : tag.getList(TAG_BATCH, Tag.TAG_COMPOUND)) {
            batch.add(ItemStack.of((CompoundTag) t));
        }
        recipeId = tag.contains(TAG_RECIPE) ? new ResourceLocation(tag.getString(TAG_RECIPE)) : null;
        workUntil = tag.contains(TAG_UNTIL) ? tag.getLong(TAG_UNTIL) : UNSET;
        workTotal = tag.getInt(TAG_TOTAL);
        finishedAt = tag.contains(TAG_FINISHED) ? tag.getLong(TAG_FINISHED) : UNSET;
        replaced = tag.getBoolean(TAG_REPLACED);
    }
}
