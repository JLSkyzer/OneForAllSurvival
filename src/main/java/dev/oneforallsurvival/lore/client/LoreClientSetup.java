package dev.oneforallsurvival.lore.client;

import dev.oneforallsurvival.OneForAllSurvival;
import dev.oneforallsurvival.client.web.SystemBrowserFallback;
import net.minecraft.client.Minecraft;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.event.lifecycle.FMLClientSetupEvent;
import org.apache.logging.log4j.LogManager;

/** Au lancement du client : vide le dossier des pages ouvertes dans le navigateur du système. */
@Mod.EventBusSubscriber(modid = OneForAllSurvival.MODID, bus = Mod.EventBusSubscriber.Bus.MOD, value = Dist.CLIENT)
public final class LoreClientSetup {

    private LoreClientSetup() {}

    @SubscribeEvent
    public static void onClientSetup(FMLClientSetupEvent event) {
        try {
            SystemBrowserFallback.clear(Minecraft.getInstance().gameDirectory.toPath());
        } catch (RuntimeException e) {
            LogManager.getLogger("oneforallsurvival-lore").warn("[lore] dossier de lecture non vidé", e);
        }
    }
}
