package dev.oneforallsurvival.substance.client;

import dev.oneforallsurvival.OneForAllSurvival;
import dev.oneforallsurvival.substance.SubstanceRegistry;
import net.minecraft.client.Minecraft;
import net.minecraft.client.particle.CampfireSmokeParticle;
import net.minecraft.client.particle.Particle;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.RegisterGuiOverlaysEvent;
import net.minecraftforge.client.event.RegisterParticleProvidersEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

/** La fumée verte du labo, le noir du malaise et l'ombre de la descente. */
@Mod.EventBusSubscriber(modid = OneForAllSurvival.MODID, value = Dist.CLIENT, bus = Mod.EventBusSubscriber.Bus.MOD)
public final class ClientSubstanceSetup {

    private ClientSubstanceSetup() {}

    @SubscribeEvent
    public static void onParticles(RegisterParticleProvidersEvent event) {
        event.registerSpriteSet(SubstanceRegistry.GREEN_SMOKE.get(), sprites -> {
            CampfireSmokeParticle.CosyProvider smoke = new CampfireSmokeParticle.CosyProvider(sprites);
            return (type, level, x, y, z, dx, dy, dz) -> {
                Particle particle = smoke.createParticle(type, level, x, y, z, dx, dy, dz);
                if (particle != null) {
                    particle.setColor(0.42F, 0.78F, 0.28F);
                }
                return particle;
            };
        });
    }

    @SubscribeEvent
    public static void onOverlays(RegisterGuiOverlaysEvent event) {
        event.registerBelowAll("substance_vision", (gui, graphics, partialTick, width, height) -> {
            var player = Minecraft.getInstance().player;
            if (player == null) {
                return;
            }
            if (player.hasEffect(SubstanceRegistry.BLACKOUT.get())) {
                graphics.fill(0, 0, width, height, 0xFF000000);
            } else if (player.hasEffect(SubstanceRegistry.DUST_CRASH.get())) {
                graphics.fill(0, 0, width, height, 0x73000000);
            }
        });
    }
}
