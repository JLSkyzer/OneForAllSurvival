package dev.oneforallsurvival.companion.client;

import dev.oneforallsurvival.OneForAllSurvival;
import dev.oneforallsurvival.companion.CompanionRegistry;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.EntityRenderersEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

/** Branchement côté client seulement : le rendu des compagnons. */
@Mod.EventBusSubscriber(modid = OneForAllSurvival.MODID, bus = Mod.EventBusSubscriber.Bus.MOD, value = Dist.CLIENT)
public final class CompanionClientEvents {

    private CompanionClientEvents() {}

    @SubscribeEvent
    public static void onRegisterRenderers(EntityRenderersEvent.RegisterRenderers event) {
        event.registerEntityRenderer(CompanionRegistry.COMPANION.get(), CompanionRenderer::new);
    }
}
