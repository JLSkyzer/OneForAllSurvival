package dev.oneforallsurvival.medical;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.effect.MobEffectCategory;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.item.ItemStack;

/**
 * « Blessé » (cahier, 38 A) : le joueur qu'un dégât du monde a laissé au plancher. Marche plus lente (réglage
 * {@code woundedSpeed}), minage plus lent ({@link WoundEvents#onBreakSpeed}), pas de sprint
 * ({@code client/WoundedClient}), souffle court (particules, {@link WoundEvents}). Posé sans durée et retiré par le
 * serveur seulement ({@link WoundEvents#update}) : ni le lait ni le temps ne l'enlèvent. Il ne soigne ni ne blesse :
 * aucun tic d'effet.
 */
public final class WoundedEffect extends MobEffect {

    private static final String SPEED_MODIFIER_ID = "3f6c2b1e-8d47-4a5e-b2c9-71e0d4a8f562";

    public WoundedEffect() {
        super(MobEffectCategory.HARMFUL, 0x8E2A22);
        // Le montant est lu dans la config à chaque application : elle n'est pas chargée à l'inscription de l'effet.
        addAttributeModifier(Attributes.MOVEMENT_SPEED, SPEED_MODIFIER_ID, 0.0,
                AttributeModifier.Operation.MULTIPLY_TOTAL);
    }

    /** L'identifiant du modificateur de vitesse, pour les essais. */
    public static UUID speedModifierId() {
        return UUID.fromString(SPEED_MODIFIER_ID);
    }

    @Override
    public double getAttributeModifierValue(int amplifier, AttributeModifier modifier) {
        return MedicalConfig.woundedSpeed();
    }

    /** Le lait ne guérit pas une blessure : seul le serveur retire l'effet, quand le joueur remonte. */
    @Override
    public List<ItemStack> getCurativeItems() {
        return new ArrayList<>();
    }
}
