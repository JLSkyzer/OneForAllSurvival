package dev.oneforallsurvival.dev;

import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.UseAnim;
import net.minecraft.world.level.Level;

/**
 * Objet de soin d'essai (lot M1) : chacun de ses gestes (clic droit dans le vide, sur un vivant, coup porté) consomme
 * un exemplaire de la pile côté serveur. Une pile intacte prouve donc qu'une réserve a arrêté le geste avant l'objet.
 * Animé (tâche 4), son clic droit commence aussi un usage, des deux côtés, comme un objet de Medical Remedies : un
 * client qui n'arrête pas le geste le montre ({@code isUsingItem}).
 */
final class TestCareItem extends Item {

    private final boolean animated;

    TestCareItem() {
        this(false);
    }

    TestCareItem(boolean animated) {
        super(new Item.Properties());
        this.animated = animated;
    }

    @Override
    public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
        ItemStack stack = player.getItemInHand(hand);
        if (animated) {
            player.startUsingItem(hand);
        }
        if (!level.isClientSide) {
            stack.shrink(1);
        }
        return InteractionResultHolder.sidedSuccess(stack, level.isClientSide);
    }

    @Override
    public UseAnim getUseAnimation(ItemStack stack) {
        return animated ? UseAnim.BOW : UseAnim.NONE;
    }

    @Override
    public int getUseDuration(ItemStack stack) {
        return animated ? 72_000 : 0;
    }

    @Override
    public InteractionResult interactLivingEntity(ItemStack stack, Player player, LivingEntity target,
            InteractionHand hand) {
        if (!player.level().isClientSide) {
            stack.shrink(1);
        }
        return InteractionResult.sidedSuccess(player.level().isClientSide);
    }

    @Override
    public boolean hurtEnemy(ItemStack stack, LivingEntity target, LivingEntity attacker) {
        stack.shrink(1);
        return true;
    }
}
