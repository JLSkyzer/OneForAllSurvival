package dev.oneforallsurvival.substance;

import dev.oneforallsurvival.smoking.SmokingItem;
import java.util.List;
import java.util.function.Consumer;
import java.util.function.Supplier;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.level.Level;

/**
 * Ce qui se fume et disparaît : cigarette, cigare, roulé. Un clic droit l'allume (briquet dans l'autre main, ou feu à
 * côté), puis on fume comme à la chicha. Tant qu'il est allumé et tenu, il se consume aussi tout seul, une bouffée
 * toutes les {@code burnTicks}. Fini, il laisse son reste s'il en a un.
 */
public final class RollUpItem extends SmokingItem {

    private static final String PUFFS = "puffs";
    private static final String LIT = "lit";
    private static final String BURN_AT = "burnAt";

    private final int puffs;
    private final int burnTicks;
    private final Supplier<Item> leftover;
    private final Consumer<ServerPlayer> onPuff;

    public RollUpItem(Properties properties, int puffs, int burnTicks, Supplier<Item> leftover,
            Consumer<ServerPlayer> onPuff) {
        super(properties);
        this.puffs = puffs;
        this.burnTicks = burnTicks;
        this.leftover = leftover;
        this.onPuff = onPuff;
    }

    public static boolean lit(ItemStack stack) {
        return stack.hasTag() && stack.getTag().getBoolean(LIT);
    }

    public int puffsLeft(ItemStack stack) {
        return stack.hasTag() && stack.getTag().contains(PUFFS) ? stack.getTag().getInt(PUFFS) : puffs;
    }

    @Override
    public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
        ItemStack stack = player.getItemInHand(hand);
        if (lit(stack)) {
            return super.use(level, player, hand);
        }
        if (!Lighting.canLight(player, hand)) {
            if (!level.isClientSide) {
                player.displayClientMessage(Component.translatable("message.oneforallsurvival.smoking.unlit"), true);
            }
            return InteractionResultHolder.fail(stack);
        }
        if (player instanceof ServerPlayer server) {
            light(server, hand);
        }
        return InteractionResultHolder.sidedSuccess(stack, level.isClientSide);
    }

    /** Allume une seule pièce de la pile : les autres retournent à l'inventaire. */
    private void light(ServerPlayer player, InteractionHand hand) {
        ItemStack stack = player.getItemInHand(hand);
        ItemStack rest = stack.getCount() > 1 ? stack.split(stack.getCount() - 1) : ItemStack.EMPTY;
        stack.getOrCreateTag().putBoolean(LIT, true);
        stack.getOrCreateTag().putInt(PUFFS, puffsLeft(stack));
        stack.getOrCreateTag().putLong(BURN_AT, player.serverLevel().getGameTime() + burnTicks);
        Lighting.strike(player, hand);
        if (!rest.isEmpty() && !player.getInventory().add(rest)) {
            player.drop(rest, false);
        }
    }

    @Override
    protected boolean canPuff(ServerPlayer player, ItemStack stack) {
        return lit(stack) && puffsLeft(stack) > 0;
    }

    @Override
    protected void puff(ServerPlayer player, ItemStack stack) {
        onPuff.accept(player);
        if (!player.getAbilities().instabuild) {
            burn(player, stack);
        }
    }

    /** Une bouffée de moins ; à la dernière, l'objet disparaît et son reste tombe dans la main ou l'inventaire. */
    private void burn(ServerPlayer player, ItemStack stack) {
        int left = puffsLeft(stack) - 1;
        stack.getOrCreateTag().putInt(PUFFS, left);
        if (left > 0) {
            return;
        }
        stack.shrink(1);
        Item rest = leftover.get();
        if (rest != null) {
            ItemStack butt = new ItemStack(rest);
            if (!player.getInventory().add(butt)) {
                player.drop(butt, false);
            }
        }
    }

    @Override
    public void inventoryTick(ItemStack stack, Level level, Entity entity, int slot, boolean selected) {
        if (!(entity instanceof ServerPlayer player) || !lit(stack) || player.getAbilities().instabuild
                || !(selected || player.getOffhandItem() == stack)) {
            return;
        }
        long now = player.serverLevel().getGameTime();
        if (now >= stack.getTag().getLong(BURN_AT)) {
            stack.getTag().putLong(BURN_AT, now + burnTicks);
            burn(player, stack);
        }
    }

    @Override
    public boolean canContinueUsing(ItemStack oldStack, ItemStack newStack) {
        return oldStack.is(newStack.getItem());
    }

    @Override
    public boolean shouldCauseReequipAnimation(ItemStack oldStack, ItemStack newStack, boolean slotChanged) {
        return slotChanged || !oldStack.is(newStack.getItem());
    }

    @Override
    public void appendHoverText(ItemStack stack, Level level, List<Component> lines, TooltipFlag flag) {
        lines.add(Component.translatable("tooltip.oneforallsurvival.smoking.puffs", puffsLeft(stack)));
        if (lit(stack)) {
            lines.add(Component.translatable("tooltip.oneforallsurvival.smoking.lit"));
        }
    }
}
