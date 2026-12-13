package dev.oneforallsurvival.police.client;

import dev.oneforallsurvival.OneForAllSurvival;
import dev.oneforallsurvival.police.PoliceRegistry;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.EntityRenderersEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

/** Le dessin des affiches. */
@Mod.EventBusSubscriber(modid = OneForAllSurvival.MODID, value = Dist.CLIENT, bus = Mod.EventBusSubscriber.Bus.MOD)
public final class PosterClientEvents {

    private PosterClientEvents() {}

    @SubscribeEvent
    public static void onRenderers(EntityRenderersEvent.RegisterRenderers event) {
        event.registerBlockEntityRenderer(PoliceRegistry.WANTED_POSTER_BE.get(), PosterRenderer::new);
    }
}
