package dev.oneforallsurvival.farm;

import dev.oneforallsurvival.OneForAllSurvival;
import dev.oneforallsurvival.farm.granary.client.GranaryScreen;
import net.minecraft.client.gui.screens.MenuScreens;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.event.lifecycle.FMLClientSetupEvent;

/** Les écrans du métier d'agriculteur. */
@Mod.EventBusSubscriber(modid = OneForAllSurvival.MODID, bus = Mod.EventBusSubscriber.Bus.MOD, value = Dist.CLIENT)
public final class FarmClientEvents {

    private FarmClientEvents() {}

    @SubscribeEvent
    public static void onClientSetup(FMLClientSetupEvent event) {
        event.enqueueWork(() -> MenuScreens.register(FarmRegistry.GRANARY_MENU.get(), GranaryScreen::new));
    }
}
