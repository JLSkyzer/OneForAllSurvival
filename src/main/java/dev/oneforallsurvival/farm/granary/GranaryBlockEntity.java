package dev.oneforallsurvival.farm.granary;

import dev.oneforallsurvival.farm.FarmConfig;
import dev.oneforallsurvival.food.FoodStamp;
import net.minecraft.world.Clearable;
import dev.oneforallsurvival.farm.FarmRegistry;
import dev.oneforallsurvival.role.RoleBook;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import javax.annotation.Nullable;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.StringTag;
import net.minecraft.nbt.Tag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.tags.TagKey;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraftforge.common.capabilities.Capability;
import net.minecraftforge.common.capabilities.ForgeCapabilities;
import net.minecraftforge.common.util.LazyOptional;
import net.minecraftforge.items.IItemHandler;
import net.minecraftforge.items.ItemStackHandler;

/**
 * Le contenu d'un grenier communal : ses cases, son registre et ses droits de retrait. Les automates n'ont qu'une
 * entrée : la capacité d'objets dépose et ne rend jamais rien.
 */
public final class GranaryBlockEntity extends BlockEntity implements Clearable {

    public static final TagKey<Item> ACCEPTED = itemTag("granary_accepted");
    public static final TagKey<Item> REFUSED = itemTag("granary_refused");

    private static final String TAG_ITEMS = "items";
    private static final String TAG_LEDGER = "ledger";
    private static final String TAG_ROLES = "roles";
    private static final String TAG_NAMED = "named";

    private final ItemStackHandler items = new ItemStackHandler(FarmConfig.granarySlots()) {
        @Override
        public boolean isItemValid(int slot, ItemStack stack) {
            return accepts(stack);
        }

        @Override
        protected void onContentsChanged(int slot) {
            setChanged();
        }
    };

    private final GranaryLedger ledger = new GranaryLedger();
    private final Set<String> allowedRoles = new LinkedHashSet<>(Set.of(RoleBook.FARMER_ROLE_ID));
    private final Map<UUID, String> named = new LinkedHashMap<>();
    private final LazyOptional<IItemHandler> automatic = LazyOptional.of(Intake::new);

    public GranaryBlockEntity(BlockPos pos, BlockState state) {
        super(FarmRegistry.GRANARY_BE.get(), pos, state);
    }

    private static TagKey<Item> itemTag(String name) {
        return TagKey.create(Registries.ITEM, new ResourceLocation("oneforallsurvival", name));
    }

    /** Un produit agricole ou alimentaire : le tag des données, ou tout ce qui se mange, moins les refusés. */
    public static boolean accepts(ItemStack stack) {
        return !stack.isEmpty() && !stack.is(REFUSED) && (stack.is(ACCEPTED) || stack.isEdible());
    }

    /** {@code /setblock}, {@code /clone ... move} : le contenu part avec le bloc, comme celui d'un coffre. */
    @Override
    public void clearContent() {
        for (int i = 0; i < items.getSlots(); i++) {
            items.setStackInSlot(i, ItemStack.EMPTY);
        }
    }

    public ItemStackHandler items() {
        return items;
    }

    public GranaryLedger ledger() {
        return ledger;
    }

    public boolean isEmpty() {
        for (int i = 0; i < items.getSlots(); i++) {
            if (!items.getStackInSlot(i).isEmpty()) {
                return false;
            }
        }
        return true;
    }

    /** Le nombre d'objets de chaque sorte, dans l'ordre des cases. */
    public Map<Item, Integer> totals() {
        Map<Item, Integer> totals = new LinkedHashMap<>();
        for (int i = 0; i < items.getSlots(); i++) {
            ItemStack stack = items.getStackInSlot(i);
            if (!stack.isEmpty()) {
                totals.merge(stack.getItem(), stack.getCount(), Integer::sum);
            }
        }
        return totals;
    }

    // --- Registre ----------------------------------------------------------------------------------

    /** Note un mouvement ; {@code actor} nul : entrée automatique. */
    public void record(@Nullable UUID actor, String actorName, GranaryLedger.Kind kind, Item item, int count) {
        if (count <= 0 || level == null) {
            return;
        }
        ledger.record(new GranaryLedger.Line(System.currentTimeMillis(), level.getDayTime() / 24000L + 1L, actor,
                actorName, kind, BuiltInRegistries.ITEM.getKey(item).toString(), count),
                FarmConfig.granaryLedgerLines());
        setChanged();
    }

    // --- Droits ------------------------------------------------------------------------------------

    public Set<String> allowedRoles() {
        return Collections.unmodifiableSet(allowedRoles);
    }

    public Map<UUID, String> named() {
        return Collections.unmodifiableMap(named);
    }

    public void allowRole(String roleId, boolean allowed) {
        if (allowed ? allowedRoles.add(roleId) : allowedRoles.remove(roleId)) {
            setChanged();
        }
    }

    public void name(UUID player, String name) {
        named.put(player, name);
        setChanged();
    }

    public void unname(UUID player) {
        if (named.remove(player) != null) {
            setChanged();
        }
    }

    // --- Automates ---------------------------------------------------------------------------------

    /** L'entrée des entonnoirs et trémies : accepte ce que le grenier accepte, le note, et ne rend rien. */
    private final class Intake implements IItemHandler {
        @Override
        public int getSlots() {
            return items.getSlots();
        }

        @Override
        public ItemStack getStackInSlot(int slot) {
            return items.getStackInSlot(slot);
        }

        @Override
        public ItemStack insertItem(int slot, ItemStack stack, boolean simulate) {
            if (!accepts(stack)) {
                return stack;
            }
            // Une denrée arrivée par automate se date ici : rien d'autre ne la daterait au fond du grenier.
            ItemStack dated = stack.copy();
            if (level != null) {
                FoodStamp.stampIfNeeded(dated, FoodStamp.now(level));
            }
            ItemStack rest = items.insertItem(slot, dated, simulate);
            int entered = stack.getCount() - rest.getCount();
            if (entered <= 0) {
                return stack;
            }
            if (!simulate) {
                record(null, "", GranaryLedger.Kind.DEPOSIT, stack.getItem(), entered);
            }
            return stack.copyWithCount(rest.getCount());
        }

        @Override
        public ItemStack extractItem(int slot, int amount, boolean simulate) {
            return ItemStack.EMPTY;
        }

        @Override
        public int getSlotLimit(int slot) {
            return items.getSlotLimit(slot);
        }

        @Override
        public boolean isItemValid(int slot, ItemStack stack) {
            return accepts(stack);
        }
    }

    @Override
    public <T> LazyOptional<T> getCapability(Capability<T> capability, @Nullable Direction side) {
        if (capability == ForgeCapabilities.ITEM_HANDLER) {
            return automatic.cast();
        }
        return super.getCapability(capability, side);
    }

    @Override
    public void invalidateCaps() {
        super.invalidateCaps();
        automatic.invalidate();
    }

    // --- Sauvegarde ---------------------------------------------------------------------------------

    @Override
    protected void saveAdditional(CompoundTag tag) {
        super.saveAdditional(tag);
        tag.put(TAG_ITEMS, items.serializeNBT());
        tag.put(TAG_LEDGER, ledger.save());
        ListTag roles = new ListTag();
        allowedRoles.forEach(role -> roles.add(StringTag.valueOf(role)));
        tag.put(TAG_ROLES, roles);
        ListTag players = new ListTag();
        named.forEach((id, name) -> {
            CompoundTag entry = new CompoundTag();
            entry.putUUID("id", id);
            entry.putString("name", name);
            players.add(entry);
        });
        tag.put(TAG_NAMED, players);
    }

    @Override
    public void load(CompoundTag tag) {
        super.load(tag);
        if (tag.contains(TAG_ITEMS, Tag.TAG_COMPOUND)) {
            // Une capacité réduite dans les réglages ne fait rien disparaître : les cases d'avant restent.
            CompoundTag saved = tag.getCompound(TAG_ITEMS);
            ItemStackHandler read = new ItemStackHandler();
            read.deserializeNBT(saved);
            items.setSize(Math.max(FarmConfig.granarySlots(), read.getSlots()));
            for (int i = 0; i < read.getSlots(); i++) {
                items.setStackInSlot(i, read.getStackInSlot(i));
            }
        }
        ledger.load(tag.getList(TAG_LEDGER, Tag.TAG_COMPOUND));
        if (tag.contains(TAG_ROLES, Tag.TAG_LIST)) {
            allowedRoles.clear();
            ListTag roles = tag.getList(TAG_ROLES, Tag.TAG_STRING);
            for (int i = 0; i < roles.size(); i++) {
                allowedRoles.add(roles.getString(i));
            }
        }
        named.clear();
        ListTag players = tag.getList(TAG_NAMED, Tag.TAG_COMPOUND);
        for (int i = 0; i < players.size(); i++) {
            CompoundTag entry = players.getCompound(i);
            if (entry.hasUUID("id")) {
                named.put(entry.getUUID("id"), entry.getString("name"));
            }
        }
    }
}
