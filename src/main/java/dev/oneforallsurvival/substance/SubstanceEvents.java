package dev.oneforallsurvival.substance;

import net.minecraft.server.level.ServerPlayer;
import net.minecraftforge.common.util.FakePlayer;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.entity.living.MobEffectEvent;
import net.minecraftforge.event.entity.player.PlayerEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;

/** Le tic des substances, la garde de la poussière d'épave et la vitesse de minage de sa montée et de sa descente. */
public final class SubstanceEvents {

    @SubscribeEvent
    public void onPlayerTick(TickEvent.PlayerTickEvent event) {
        if (event.phase == TickEvent.Phase.END && event.player instanceof ServerPlayer player
                && !(player instanceof FakePlayer) && player.isAlive()) {
            Intoxication.tick(player);
            Substances.tick(player);
        }
    }

    @SubscribeEvent
    public void onEffectRemove(MobEffectEvent.Remove event) {
        if (event.getEffect() != null && Substances.guarded(event.getEffect())) {
            event.setCanceled(true);
        }
    }

    /** Minage plus rapide pendant la montée, lent pendant la descente (des deux côtés : l'effet est connu du client). */
    @SubscribeEvent
    public void onBreakSpeed(PlayerEvent.BreakSpeed event) {
        if (event.getEntity().hasEffect(SubstanceRegistry.DUST_RUSH.get())) {
            event.setNewSpeed(event.getNewSpeed() * 1.4F);
        } else if (event.getEntity().hasEffect(SubstanceRegistry.DUST_CRASH.get())) {
            event.setNewSpeed(event.getNewSpeed() * 0.4F);
        }
    }

    @SubscribeEvent
    public void onClone(PlayerEvent.Clone event) {
        if (event.isWasDeath()) {
            Substances.forgetCourse(event.getEntity());
        }
    }
}
