package dev.oneforallsurvival.police;

import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;

/**
 * Les menottes : clic droit sur un joueur. Un étourdi est menotté aussitôt ; un joueur debout reçoit une demande de
 * reddition ({@link RestraintService#cuff}). Réservé au policier ; les menottes d'un citoyen ne font rien.
 */
public final class HandcuffsItem extends Item {

    public HandcuffsItem(Properties properties) {
        super(properties);
    }

    @Override
    public InteractionResult interactLivingEntity(ItemStack stack, Player player, LivingEntity target,
            InteractionHand hand) {
        if (!(target instanceof Player)) {
            return InteractionResult.PASS;
        }
        if (player.level().isClientSide) {
            return InteractionResult.SUCCESS;
        }
        if (player instanceof ServerPlayer police && target instanceof ServerPlayer victim) {
            RestraintService.cuff(police, victim, hand);
        }
        return InteractionResult.CONSUME;
    }
}
