package dev.oneforallsurvival.farm;

import dev.oneforallsurvival.farm.care.AnimalCare;
import dev.oneforallsurvival.farm.care.AnimalCareRules;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.NonNullList;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.world.ContainerHelper;
import net.minecraft.world.entity.animal.Animal;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.ChestMenu;
import net.minecraft.world.inventory.MenuType;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.RandomizableContainerBlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraftforge.common.capabilities.Capability;
import net.minecraftforge.common.capabilities.ForgeCapabilities;
import net.minecraftforge.common.util.LazyOptional;
import net.minecraftforge.items.IItemHandler;
import net.minecraftforge.items.wrapper.InvWrapper;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

/**
 * Le contenu de la mangeoire : 27 cases qui n'acceptent que la nourriture du tag {@code livestock_feed}. Toutes les
 * 5 secondes, elle sert au plus {@link FarmConfig#feederMealsPerCycle()} animaux d'élevage du rayon qui ne sont plus
 * rassasiés, chacun d'un objet qu'il accepterait à la main. Trémies et entonnoirs y déposent par toutes les faces et
 * n'y reprennent rien.
 */
public final class FeederBlockEntity extends RandomizableContainerBlockEntity {

    public static final int SIZE = 27;
    /** Une mangeoire sert ses animaux toutes les 5 secondes. */
    public static final int CYCLE = 100;

    private NonNullList<ItemStack> items = NonNullList.withSize(SIZE, ItemStack.EMPTY);
    private final InvWrapper wrapper = new InvWrapper(this);
    private LazyOptional<IItemHandler> handler = LazyOptional.of(() -> new InsertOnlyHandler(wrapper));
    private int cycle;

    public FeederBlockEntity(BlockPos pos, BlockState state) {
        super(FarmRegistry.FEEDER_BE.get(), pos, state);
    }

    @Override
    protected NonNullList<ItemStack> getItems() {
        return items;
    }

    @Override
    protected void setItems(NonNullList<ItemStack> list) {
        items = list;
    }

    @Override
    public int getContainerSize() {
        return SIZE;
    }

    @Override
    protected Component getDefaultName() {
        return FeederBlock.title();
    }

    @Override
    protected AbstractContainerMenu createMenu(int id, Inventory inventory) {
        ChestMenu menu = new ChestMenu(MenuType.GENERIC_9x3, id, inventory, this, 3);
        // Le coffre vanilla laisse tout entrer au Maj+clic : les cases de la mangeoire ne prennent que les aliments.
        for (int i = 0; i < SIZE; i++) {
            Slot ancienne = menu.slots.get(i);
            Slot filtree = new Slot(this, i, ancienne.x, ancienne.y) {
                @Override
                public boolean mayPlace(ItemStack stack) {
                    return stack.is(FarmTags.LIVESTOCK_FEED);
                }
            };
            filtree.index = i;
            menu.slots.set(i, filtree);
        }
        return menu;
    }

    @Override
    public boolean canPlaceItem(int slot, ItemStack stack) {
        return stack.is(FarmTags.LIVESTOCK_FEED);
    }

    @Override
    protected void saveAdditional(CompoundTag tag) {
        super.saveAdditional(tag);
        if (!trySaveLootTable(tag)) {
            ContainerHelper.saveAllItems(tag, items);
        }
    }

    @Override
    public void load(CompoundTag tag) {
        super.load(tag);
        items = NonNullList.withSize(SIZE, ItemStack.EMPTY);
        if (!tryLoadLootTable(tag)) {
            ContainerHelper.loadAllItems(tag, items);
        }
    }

    /** Une mangeoire sert ses animaux : à appeler à chaque tick du serveur. */
    public static void serverTick(Level level, BlockPos pos, BlockState state, FeederBlockEntity be) {
        if (++be.cycle < CYCLE) {
            return;
        }
        be.cycle = 0;
        be.serve(level, pos);
    }

    /** Sert les animaux affamés ou « normaux » du rayon ; rend le nombre de repas servis (essais). */
    public int serve(Level level, BlockPos pos) {
        if (isEmpty()) {
            return 0;
        }
        int radius = FarmConfig.careRadius();
        AABB box = new AABB(pos).inflate(radius);
        List<Animal> animals = level.getEntitiesOfClass(Animal.class, box, a -> AnimalCare.isLivestock(a) && a.isAlive());
        int served = 0;
        for (Animal animal : animals) {
            if (served >= FarmConfig.feederMealsPerCycle()) {
                break;
            }
            if (!AnimalCareRules.wantsToEat(AnimalCare.sinceMeal(animal), FarmConfig.careSettings())) {
                continue;
            }
            for (int slot = 0; slot < SIZE; slot++) {
                ItemStack stack = items.get(slot);
                if (!stack.isEmpty() && animal.isFood(stack)) {
                    stack.shrink(1);
                    AnimalCare.feed(animal);
                    served++;
                    setChanged();
                    break;
                }
            }
        }
        return served;
    }

    @NotNull
    @Override
    public <T> LazyOptional<T> getCapability(@NotNull Capability<T> cap, @Nullable Direction side) {
        if (cap == ForgeCapabilities.ITEM_HANDLER && !remove) {
            return handler.cast();
        }
        return super.getCapability(cap, side);
    }

    @Override
    public void invalidateCaps() {
        super.invalidateCaps();
        handler.invalidate();
    }

    @Override
    public void reviveCaps() {
        super.reviveCaps();
        handler = LazyOptional.of(() -> new InsertOnlyHandler(wrapper));
    }
}
