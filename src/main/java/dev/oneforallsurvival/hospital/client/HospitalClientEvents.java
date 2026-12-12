package dev.oneforallsurvival.hospital.client;

import dev.oneforallsurvival.OneForAllSurvival;
import dev.oneforallsurvival.hospital.HospitalRegistry;
import net.minecraft.client.gui.screens.MenuScreens;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.EntityRenderersEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.event.lifecycle.FMLClientSetupEvent;

/** Branchements côté client de l'hôpital alimenté : le rendu des voyants du coffret (écrans et rendus des tâches suivantes). */
public final class HospitalClientEvents {

    private HospitalClientEvents() {}

    @Mod.EventBusSubscriber(modid = OneForAllSurvival.MODID, bus = Mod.EventBusSubscriber.Bus.MOD, value = Dist.CLIENT)
    public static final class ModBus {
        private ModBus() {}

        @SubscribeEvent
        public static void onRegisterRenderers(EntityRenderersEvent.RegisterRenderers event) {
            event.registerBlockEntityRenderer(HospitalRegistry.CABINET_BE.get(), CabinetRenderer::new);
            event.registerEntityRenderer(HospitalRegistry.CLICHE_FRAME.get(), ClicheRenderer::new);
        }

        @SubscribeEvent
        public static void onClientSetup(FMLClientSetupEvent event) {
            event.enqueueWork(() -> {
                MenuScreens.register(HospitalRegistry.AUTOCLAVE_MENU.get(), AutoclaveScreen::new);
                MenuScreens.register(HospitalRegistry.STATION_MENU.get(), StationScreen::new);
            });
        }
    }
}
