package dev.oneforallsurvival.medical;

import java.util.ArrayList;
import java.util.List;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.effect.MobEffectCategory;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.item.ItemStack;

/**
 * « Convalescence » (cahier, 45) : l'affaiblissement qui suit tout relevage. Marche plus lente ({@code
 * convalescentSpeed}), minage plus lent ({@link WoundEvents#onBreakSpeed}), pas de sprint ({@code
 * client/WoundedClient}). Sa durée est le temps qu'il reste, décompté connecté et sauvé avec le joueur. Posé par
 * {@link DownedService#revive} seulement ; ni le lait ni les pilules ne l'enlèvent ({@link MedicalEffects}). Il se cumule
 * avec « Blessé » : les deux modificateurs de vitesse se multiplient.
 */
public final class ConvalescentEffect extends MobEffect {

    private static final String SPEED_MODIFIER_ID = "c4a91e60-37d2-4b85-8e1f-0d62b9a7f3c8";

    public ConvalescentEffect() {
        super(MobEffectCategory.HARMFUL, 0x9A8F5C);
        addAttributeModifier(Attributes.MOVEMENT_SPEED, SPEED_MODIFIER_ID, 0.0,
                AttributeModifier.Operation.MULTIPLY_TOTAL);
    }

    @Override
    public double getAttributeModifierValue(int amplifier, AttributeModifier modifier) {
        return MedicalConfig.convalescentSpeed();
    }

    @Override
    public List<ItemStack> getCurativeItems() {
        return new ArrayList<>();
    }
}
