package dev.oneforallsurvival.substance;

import java.util.List;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.ItemUtils;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.UseAnim;
import net.minecraft.world.level.Level;

/**
 * Une bouteille de boisson (feature 133) : quatre verres, bus un par un. La recette ne prend pas de bouteille vide,
 * le dernier verre n'en rend donc aucune.
 */
public final class DrinkItem extends Item {

    public static final int GLASSES = 4;
    private static final String TAG = "glasses";

    private final int steps;

    /** @param steps paliers d'ivresse par verre */
    public DrinkItem(Properties properties, int steps) {
        super(properties);
        this.steps = steps;
    }

    public int steps() {
        return steps;
    }

    public static int glasses(ItemStack stack) {
        return stack.hasTag() && stack.getTag().contains(TAG) ? stack.getTag().getInt(TAG) : GLASSES;
    }

    @Override
    public UseAnim getUseAnimation(ItemStack stack) {
        return UseAnim.DRINK;
    }

    @Override
    public int getUseDuration(ItemStack stack) {
        return 32;
    }

    @Override
    public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
        return ItemUtils.startUsingInstantly(level, player, hand);
    }

    @Override
    public ItemStack finishUsingItem(ItemStack stack, Level level, LivingEntity entity) {
        if (!(entity instanceof ServerPlayer player)) {
            return stack;
        }
        Intoxication.drink(player, steps);
        if (player.getAbilities().instabuild) {
            return stack;
        }
        int left = glasses(stack) - 1;
        if (left <= 0) {
            stack.shrink(1);
            return stack;
        }
        ItemStack after = stack.copyWithCount(1);
        after.getOrCreateTag().putInt(TAG, left);
        if (stack.getCount() == 1) {
            return after;
        }
        stack.shrink(1);
        if (!player.getInventory().add(after)) {
            player.drop(after, false);
        }
        return stack;
    }

    @Override
    public void appendHoverText(ItemStack stack, Level level, List<Component> lines, TooltipFlag flag) {
        lines.add(Component.translatable("tooltip.oneforallsurvival.drink.glasses", glasses(stack)));
    }
}
