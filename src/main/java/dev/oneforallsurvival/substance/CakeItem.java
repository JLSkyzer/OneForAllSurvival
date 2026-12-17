package dev.oneforallsurvival.substance;

import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;

/** Le gâteau d'herbe-songe (feature 134) : il se mange, l'effet monte après une minute et dure deux fois plus. */
public final class CakeItem extends Item {

    public CakeItem(Properties properties) {
        super(properties);
    }

    @Override
    public ItemStack finishUsingItem(ItemStack stack, Level level, LivingEntity entity) {
        if (entity instanceof ServerPlayer player) {
            Substances.eatCake(player);
        }
        return super.finishUsingItem(stack, level, entity);
    }
}
