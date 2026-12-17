package dev.oneforallsurvival.smoking;

import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.UseAnim;
import net.minecraft.world.level.Level;

/**
 * Tout ce qui se fume : maintenir le clic droit aspire (comme une potion qu'on boit), relâcher souffle un nuage d'autant
 * plus gros que l'aspiration a été longue ({@link SmokingRules}). Chaque bouffée compte pour le seuil d'excès
 * ({@link SmokingExcess}). Une sous-classe dit s'il reste une bouffée et la consomme.
 */
public abstract class SmokingItem extends Item {

    protected SmokingItem(Properties properties) {
        super(properties);
    }

    /** Reste-t-il de quoi tirer une bouffée ? Sinon l'aspiration ne donne que son bruit. */
    protected abstract boolean canPuff(ServerPlayer player, ItemStack stack);

    /** Consomme une bouffée. Appelé seulement après un {@link #canPuff} vrai. */
    protected abstract void puff(ServerPlayer player, ItemStack stack);

    /** L'aspiration commence ou s'arrête (relâchée ou interrompue). */
    protected void onDrawing(ServerPlayer player, ItemStack stack, boolean drawing) {}

    /** Appelé à chaque tick d'aspiration, côté serveur. */
    protected void onDrawTick(ServerPlayer player, ItemStack stack, int drawnTicks) {}

    @Override
    public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
        ItemStack stack = player.getItemInHand(hand);
        player.startUsingItem(hand);
        if (player instanceof ServerPlayer server) {
            onDrawing(server, stack, true);
        }
        return InteractionResultHolder.consume(stack);
    }

    @Override
    public int getUseDuration(ItemStack stack) {
        return 72000;
    }

    @Override
    public UseAnim getUseAnimation(ItemStack stack) {
        return UseAnim.DRINK;
    }

    /** Le bruit entendu pendant l'aspiration (joué par le jeu comme celui d'une boisson). */
    @Override
    public SoundEvent getDrinkingSound() {
        return SoundEvents.FIRE_AMBIENT;
    }

    @Override
    public void onUseTick(Level level, LivingEntity entity, ItemStack stack, int remaining) {
        if (entity instanceof ServerPlayer player) {
            onDrawTick(player, stack, getUseDuration(stack) - remaining);
        }
    }

    @Override
    public void releaseUsing(ItemStack stack, Level level, LivingEntity entity, int remaining) {
        if (!(entity instanceof ServerPlayer player)) {
            return;
        }
        int drawn = getUseDuration(stack) - remaining;
        if (SmokingRules.counts(drawn) && canPuff(player, stack)) {
            puff(player, stack);
            SmokeClouds.exhale(player, drawn);
            SmokingExcess.record(player);
        }
    }

    @Override
    public void onStopUsing(ItemStack stack, LivingEntity entity, int count) {
        if (entity instanceof ServerPlayer player) {
            onDrawing(player, stack, false);
        }
    }
}
