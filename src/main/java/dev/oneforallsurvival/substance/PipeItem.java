package dev.oneforallsurvival.substance;

import dev.oneforallsurvival.smoking.SmokingItem;
import java.util.List;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.level.Level;

/**
 * La pipe en bois : on la garde. Vide, un clic droit avec du tabac séché dans l'autre main la charge ; chargée, on
 * l'allume puis on fume. Une charge fait huit bouffées.
 */
public final class PipeItem extends SmokingItem {

    public static final int PUFFS_PER_LOAD = 8;
    private static final String PUFFS = "puffs";
    private static final String LIT = "lit";

    public PipeItem(Properties properties) {
        super(properties);
    }

    public static int puffsLeft(ItemStack stack) {
        return stack.hasTag() ? stack.getTag().getInt(PUFFS) : 0;
    }

    public static boolean lit(ItemStack stack) {
        return stack.hasTag() && stack.getTag().getBoolean(LIT);
    }

    @Override
    public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
        ItemStack stack = player.getItemInHand(hand);
        if (puffsLeft(stack) <= 0) {
            InteractionHand otherHand = hand == InteractionHand.MAIN_HAND ? InteractionHand.OFF_HAND
                    : InteractionHand.MAIN_HAND;
            ItemStack tobacco = player.getItemInHand(otherHand);
            if (!tobacco.is(SubstanceRegistry.DRIED_TOBACCO.get())) {
                if (!level.isClientSide) {
                    player.displayClientMessage(
                            Component.translatable("message.oneforallsurvival.smoking.pipe_empty"), true);
                }
                return InteractionResultHolder.fail(stack);
            }
            if (!level.isClientSide) {
                stack.getOrCreateTag().putInt(PUFFS, PUFFS_PER_LOAD);
                stack.getOrCreateTag().putBoolean(LIT, false);
                if (!player.getAbilities().instabuild) {
                    tobacco.shrink(1);
                }
                level.playSound(null, player.blockPosition(), SoundEvents.CROP_PLANTED, SoundSource.PLAYERS, 0.8F, 1.0F);
            }
            return InteractionResultHolder.sidedSuccess(stack, level.isClientSide);
        }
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
            stack.getOrCreateTag().putBoolean(LIT, true);
            Lighting.strike(server, hand);
        }
        return InteractionResultHolder.sidedSuccess(stack, level.isClientSide);
    }

    @Override
    protected boolean canPuff(ServerPlayer player, ItemStack stack) {
        return lit(stack) && puffsLeft(stack) > 0;
    }

    @Override
    protected void puff(ServerPlayer player, ItemStack stack) {
        if (player.getAbilities().instabuild) {
            return;
        }
        int left = puffsLeft(stack) - 1;
        stack.getOrCreateTag().putInt(PUFFS, left);
        if (left <= 0) {
            stack.getOrCreateTag().putBoolean(LIT, false);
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
        int left = puffsLeft(stack);
        lines.add(left > 0 ? Component.translatable("tooltip.oneforallsurvival.smoking.puffs", left)
                : Component.translatable("tooltip.oneforallsurvival.smoking.pipe_empty"));
        if (lit(stack)) {
            lines.add(Component.translatable("tooltip.oneforallsurvival.smoking.lit"));
        }
    }
}
