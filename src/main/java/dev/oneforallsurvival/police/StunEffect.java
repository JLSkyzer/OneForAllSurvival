package dev.oneforallsurvival.police;

import java.util.ArrayList;
import java.util.List;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.effect.MobEffectCategory;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.item.ItemStack;

/**
 * « Étourdi » (coup de matraque) : marche à 20 % de sa vitesse, ni coup ni usage d'objet, pas de sprint
 * ({@link PoliceRestraints}). Court quelques secondes ; ni le lait, ni {@code /effect clear}, ni un autre mod ne
 * l'enlèvent (liste curative vide, retrait annulé par {@link PoliceRestraints#onEffectRemove}). Sur un mob, la matraque
 * ne pose que de la lenteur (tâche 3), jamais cet effet.
 */
public final class StunEffect extends MobEffect {

    private static final String SPEED_MODIFIER_ID = "c2e4a9d1-6b37-4f80-8a5c-17d9e3b60f24";

    public StunEffect() {
        super(MobEffectCategory.HARMFUL, 0x9AA3B8);
        addAttributeModifier(Attributes.MOVEMENT_SPEED, SPEED_MODIFIER_ID, 0.0,
                AttributeModifier.Operation.MULTIPLY_TOTAL);
    }

    @Override
    public double getAttributeModifierValue(int amplifier, AttributeModifier modifier) {
        return -RestraintRules.STUNNED_SLOWNESS;
    }

    /** Le lait ne guérit pas un coup sur la tête. */
    @Override
    public List<ItemStack> getCurativeItems() {
        return new ArrayList<>();
    }

    /** Étourdit, ou prolonge si l'étourdissement en cours dure moins longtemps. Sans particules, avec son icône. */
    public static void apply(LivingEntity entity, int ticks) {
        if (ticks > 0) {
            entity.addEffect(new MobEffectInstance(PoliceRegistry.STUNNED.get(), ticks, 0, false, false, true));
        }
    }

    public static boolean isStunned(LivingEntity entity) {
        return entity.hasEffect(PoliceRegistry.STUNNED.get());
    }

    /** Retire l'étourdissement, par le mod (la garde laisse passer ce retrait-là). */
    public static boolean remove(LivingEntity entity) {
        return PoliceRestraints.removeStun(entity);
    }
}
