package dev.oneforallsurvival.farm.cellar.client;

import dev.oneforallsurvival.OneForAllSurvival;
import dev.oneforallsurvival.farm.cellar.CellarRegistry;
import net.minecraft.client.gui.screens.MenuScreens;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.event.lifecycle.FMLClientSetupEvent;

/** Les écrans de la cave s'enregistrent au démarrage du client. */
@Mod.EventBusSubscriber(modid = OneForAllSurvival.MODID, bus = Mod.EventBusSubscriber.Bus.MOD, value = Dist.CLIENT)
public final class CellarClient {

    private CellarClient() {}

    @SubscribeEvent
    public static void onClientSetup(FMLClientSetupEvent event) {
        event.enqueueWork(() -> {
            MenuScreens.register(CellarRegistry.BARREL_MENU.get(), CellarScreen::new);
            MenuScreens.register(CellarRegistry.PRESS_MENU.get(), CellarScreen::new);
        });
    }
}
