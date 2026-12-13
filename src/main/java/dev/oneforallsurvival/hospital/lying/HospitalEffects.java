package dev.oneforallsurvival.hospital.lying;

import dev.oneforallsurvival.hospital.HospitalRegistry;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.entity.LivingEntity;
import net.minecraftforge.event.entity.living.MobEffectEvent;

/**
 * La garde des effets d'état de l'hôpital (« Allongé », « Anesthésié ») : un autre mod, le lait, une pilule, {@code
 * removeAllEffects} ou {@code /effect clear} ne les retirent pas ({@code MobEffectEvent.Remove} annulé, comme {@link
 * dev.oneforallsurvival.medical.MedicalEffects}). Notre propre retrait passe par {@link #remove}, qui ouvre la porte le
 * temps du geste. Une durée qui s'achève (l'anesthésie) n'est pas un retrait : elle passe.
 */
public final class HospitalEffects {

    private static boolean legitimate;

    private HospitalEffects() {}

    /** Retire l'un de ces effets, par le serveur du mod. */
    public static boolean remove(LivingEntity entity, MobEffect effect) {
        boolean before = legitimate;
        legitimate = true;
        try {
            return entity.removeEffect(effect);
        } finally {
            legitimate = before;
        }
    }

    static boolean isOurs(MobEffect effect) {
        return effect == HospitalRegistry.LYING.get() || effect == HospitalRegistry.ANAESTHETISED.get()
                || effect == HospitalRegistry.MONITORED.get() || effect == HospitalRegistry.PERFUSED.get();
    }

    public static void onEffectRemove(MobEffectEvent.Remove event) {
        MobEffect effect = event.getEffect();
        if (!legitimate && effect != null && isOurs(effect)) {
            event.setCanceled(true);
        }
    }
}
