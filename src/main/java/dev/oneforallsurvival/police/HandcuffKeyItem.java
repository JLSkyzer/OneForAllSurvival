package dev.oneforallsurvival.police;

import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;

/**
 * La clé de menottes : clic droit sur un menotté ouvre ses menottes, dans toutes les mains (libérer n'est pas un geste
 * réservé : une évasion aidée reste possible). Les menottes vont à celui qui tient la clé. La clé ne s'use pas.
 */
public final class HandcuffKeyItem extends Item {

    public HandcuffKeyItem(Properties properties) {
        super(properties);
    }

    @Override
    public InteractionResult interactLivingEntity(ItemStack stack, Player player, LivingEntity target,
            InteractionHand hand) {
        if (!(target instanceof Player) || player.level().isClientSide) {
            return InteractionResult.PASS; // le client ne connaît pas les menottes : le serveur répond
        }
        if (player instanceof ServerPlayer holder && target instanceof ServerPlayer victim
                && Restraint.isCuffed(victim) && player.distanceTo(victim) <= PoliceConfig.actionReach()) {
            RestraintService.release(victim, RestraintService.Reason.KEY, holder);
            return InteractionResult.CONSUME;
        }
        return InteractionResult.PASS;
    }
}
