package dev.oneforallsurvival.substance;

import net.minecraft.world.effect.MobEffectCategory;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.player.Player;

/** L'herbe-songe (feature 134) : un peu plus lent, et la faim descend plus vite. Aucun dégât. */
public final class DreamEffect extends SubstanceEffect {

    private static final float EXHAUSTION = 0.005F;

    public DreamEffect() {
        super(MobEffectCategory.NEUTRAL, 0x9C7FCB, true);
        addAttributeModifier(Attributes.MOVEMENT_SPEED, "6f7a1d52-9c2e-4b0a-8a52-2f6f8c1b7a10", -0.15,
                AttributeModifier.Operation.MULTIPLY_TOTAL);
    }

    @Override
    public boolean isDurationEffectTick(int duration, int amplifier) {
        return true;
    }

    @Override
    public void applyEffectTick(LivingEntity entity, int amplifier) {
        if (entity instanceof Player player) {
            player.causeFoodExhaustion(EXHAUSTION);
        }
    }
}
