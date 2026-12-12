package dev.oneforallsurvival.hospital.lying;

import java.util.ArrayList;
import java.util.List;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.effect.MobEffectCategory;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.item.ItemStack;

/**
 * « Anesthésié » (lot M5, tâche 3 ; posé par l'opération, tâche 9) : le patient ne se relève pas de lui-même ({@link
 * LyingRules#mayLeave}), n'a plus de geste utile (le téléphone non plus) et ne marche plus. Sa durée est celle que
 * l'opération lui donne ; ni le lait ni une pilule ne l'enlèvent ({@link HospitalEffects}).
 */
public final class AnesthetisedEffect extends MobEffect {

    private static final String SPEED_MODIFIER_ID = "2e8b47d9-60a3-4c1f-b5d2-94a7c03e18f6";

    public AnesthetisedEffect() {
        super(MobEffectCategory.NEUTRAL, 0x4F7FB8);
        addAttributeModifier(Attributes.MOVEMENT_SPEED, SPEED_MODIFIER_ID, -1.0,
                AttributeModifier.Operation.MULTIPLY_TOTAL);
    }

    @Override
    public List<ItemStack> getCurativeItems() {
        return new ArrayList<>();
    }
}
