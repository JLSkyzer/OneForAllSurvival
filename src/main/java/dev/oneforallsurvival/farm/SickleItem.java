package dev.oneforallsurvival.farm;

import dev.oneforallsurvival.role.RoleGate;
import java.util.List;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.item.enchantment.Enchantment;
import net.minecraft.world.item.enchantment.Enchantments;
import net.minecraft.world.level.Level;
import org.jetbrains.annotations.Nullable;

/**
 * La faucille (3 × 3, à tous) et la faux (5 × 5, réservée à l'agriculteur). Un clic droit sur une culture récolte les
 * cultures mûres autour ; l'outil s'use d'un point par coup et demande un court répit entre deux coups. Le clic part
 * avant celui du bloc : le buisson à baies et le plant de tomate ne se cueillent pas une seconde fois à la main.
 */
public final class SickleItem extends Item {

    private final int radius;
    private final int cooldown;
    private final boolean farmerOnly;

    public SickleItem(Properties properties, int radius, int cooldown, boolean farmerOnly) {
        super(properties);
        this.radius = radius;
        this.cooldown = cooldown;
        this.farmerOnly = farmerOnly;
    }

    @Override
    public InteractionResult onItemUseFirst(ItemStack stack, UseOnContext context) {
        Level level = context.getLevel();
        Player player = context.getPlayer();
        if (player == null || player.isSpectator() || !HarvestService.aims(level, context.getClickedPos())) {
            return InteractionResult.PASS;
        }
        if (player.getCooldowns().isOnCooldown(this)) {
            return InteractionResult.CONSUME;
        }
        if (HarvestService.ripe(level, context.getClickedPos(), radius).isEmpty()) {
            return InteractionResult.PASS;
        }
        if (!(player instanceof ServerPlayer serverPlayer)) {
            return InteractionResult.SUCCESS;
        }
        if (farmerOnly && !RoleGate.requireFarmer(serverPlayer)) {
            return InteractionResult.FAIL;
        }
        if (HarvestService.harvest(serverPlayer, context.getClickedPos(), stack, radius) == 0) {
            return InteractionResult.FAIL;
        }
        level.playSound(null, context.getClickedPos(), SoundEvents.CROP_BREAK, SoundSource.PLAYERS, 1.0F, 0.9F);
        stack.hurtAndBreak(1, serverPlayer, p -> p.broadcastBreakEvent(context.getHand()));
        serverPlayer.getCooldowns().addCooldown(this, cooldown);
        return InteractionResult.CONSUME;
    }

    @Override
    public int getEnchantmentValue() {
        return 14;
    }

    @Override
    public boolean canApplyAtEnchantingTable(ItemStack stack, Enchantment enchantment) {
        return enchantment == Enchantments.BLOCK_FORTUNE || super.canApplyAtEnchantingTable(stack, enchantment);
    }

    @Override
    public void appendHoverText(ItemStack stack, @Nullable Level level, List<Component> tooltip, TooltipFlag flag) {
        tooltip.add(Component.translatable(getDescriptionId() + ".tooltip").withStyle(ChatFormatting.GRAY));
    }
}
