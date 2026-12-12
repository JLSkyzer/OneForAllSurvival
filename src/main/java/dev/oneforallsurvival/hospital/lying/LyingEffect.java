package dev.oneforallsurvival.hospital.lying;

import java.util.ArrayList;
import java.util.List;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.effect.MobEffectCategory;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.item.ItemStack;

/**
 * « Allongé » (lot M5, tâche 3) : la vue de l'état {@link LyingState}. Infini, posé, réposé et retiré par le serveur
 * seulement ({@link LyingService}) ; le lait, une pilule ou {@code /effect clear} ne l'enlèvent pas ({@link
 * HospitalEffects}). Il coupe la marche (vitesse nulle) et c'est par lui que le client sait qu'il faut se coucher
 * ({@link dev.oneforallsurvival.hospital.client.LyingClient}).
 */
public final class LyingEffect extends MobEffect {

    private static final String SPEED_MODIFIER_ID = "c3f1a8e0-7d54-4b69-8a2e-1f90d6b4e5a7";

    public LyingEffect() {
        super(MobEffectCategory.NEUTRAL, 0x9CC9D6);
        addAttributeModifier(Attributes.MOVEMENT_SPEED, SPEED_MODIFIER_ID, -1.0,
                AttributeModifier.Operation.MULTIPLY_TOTAL);
    }

    @Override
    public List<ItemStack> getCurativeItems() {
        return new ArrayList<>();
    }
}
