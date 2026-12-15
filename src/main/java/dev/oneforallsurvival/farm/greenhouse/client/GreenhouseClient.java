package dev.oneforallsurvival.farm.greenhouse.client;

import dev.oneforallsurvival.OneForAllSurvival;
import dev.oneforallsurvival.farm.greenhouse.GreenhouseRegistry;
import net.minecraft.client.gui.screens.MenuScreens;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.event.lifecycle.FMLClientSetupEvent;

/** L'écran du contrôleur de serre, enregistré au démarrage du client. */
@Mod.EventBusSubscriber(modid = OneForAllSurvival.MODID, bus = Mod.EventBusSubscriber.Bus.MOD, value = Dist.CLIENT)
public final class GreenhouseClient {

    private GreenhouseClient() {}

    @SubscribeEvent
    public static void onClientSetup(FMLClientSetupEvent event) {
        event.enqueueWork(() -> MenuScreens.register(GreenhouseRegistry.CONTROLLER_MENU.get(), GreenhouseScreen::new));
    }
}
