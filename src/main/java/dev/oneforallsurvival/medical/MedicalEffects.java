package dev.oneforallsurvival.medical;

import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.entity.LivingEntity;
import net.minecraftforge.event.entity.living.MobEffectEvent;

/**
 * La garde de nos effets d'état (« Blessé », « À terre », « Convalescence ») : un autre mod, le lait, une pilule ou {@code /effect clear}
 * ne les retirent pas ({@code MobEffectEvent.Remove} annulé, fait E5 du lot M2). Comme {@code removeEffect(MobEffect)}
 * poste le même événement, notre propre retrait passe par {@link #remove}, qui ouvre la porte le temps du geste.
 */
public final class MedicalEffects {

    private static boolean legitimate;

    private MedicalEffects() {}

    /** Retire l'un de nos effets, par le serveur du mod (la garde laisse passer ce retrait-là). */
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
        return effect == MedicalRegistry.WOUNDED.get() || effect == MedicalRegistry.DOWNED.get()
                || effect == MedicalRegistry.CONVALESCENT.get() || effect == MedicalRegistry.BLEEDING.get()
                || effect == MedicalRegistry.TOURNIQUET.get() || effect == MedicalRegistry.FRACTURE.get()
                || effect == MedicalRegistry.LIMB_STRAIN.get() || effect == MedicalRegistry.INFECTED.get()
                || effect == MedicalRegistry.CLEAN_HANDS.get() || effect == MedicalRegistry.PAINKILLER.get();
    }

    public static void onEffectRemove(MobEffectEvent.Remove event) {
        MobEffect effect = event.getEffect();
        if (!legitimate && effect != null && isOurs(effect)) {
            event.setCanceled(true);
        }
    }
}
