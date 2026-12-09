package dev.oneforallsurvival.medical;

import java.util.ArrayList;
import java.util.List;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.effect.MobEffectCategory;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.item.ItemStack;

/**
 * « À terre » (cahier, 38 B) : la vue de l'état {@link DownedState}. Sa durée est le temps qu'il reste ; il ralentit la
 * marche ({@code downedSpeed}) et c'est par lui que le client sait qu'il faut ramper. Posé, réposé et retiré par le
 * serveur seulement ({@link DownedService}) : ni le lait ni les pilules ne l'enlèvent ({@link MedicalEffects}).
 */
public final class DownedEffect extends MobEffect {

    private static final String SPEED_MODIFIER_ID = "5b0a7d3c-2e14-4c68-9f1d-a6e83b2c7140";

    public DownedEffect() {
        super(MobEffectCategory.HARMFUL, 0x5A1F1B);
        addAttributeModifier(Attributes.MOVEMENT_SPEED, SPEED_MODIFIER_ID, 0.0,
                AttributeModifier.Operation.MULTIPLY_TOTAL);
    }

    @Override
    public double getAttributeModifierValue(int amplifier, AttributeModifier modifier) {
        return MedicalConfig.downedSpeed();
    }

    @Override
    public List<ItemStack> getCurativeItems() {
        return new ArrayList<>();
    }
}
