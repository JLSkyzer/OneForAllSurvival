package dev.oneforallsurvival.smoking.client;

import dev.oneforallsurvival.OneForAllSurvival;
import dev.oneforallsurvival.smoking.SmokingRegistry;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.RegisterParticleProvidersEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

@Mod.EventBusSubscriber(modid = OneForAllSurvival.MODID, bus = Mod.EventBusSubscriber.Bus.MOD, value = Dist.CLIENT)
public final class SmokingClientEvents {

    private SmokingClientEvents() {}

    @SubscribeEvent
    public static void onRegisterParticles(RegisterParticleProvidersEvent event) {
        event.registerSpriteSet(SmokingRegistry.SMOKE_PUFF.get(), SmokePuffParticle::provider);
    }
}
