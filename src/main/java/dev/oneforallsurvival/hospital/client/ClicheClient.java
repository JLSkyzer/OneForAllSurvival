package dev.oneforallsurvival.hospital.client;

import dev.oneforallsurvival.OneForAllSurvival;
import dev.oneforallsurvival.hospital.xray.ClicheData;
import net.minecraft.client.Minecraft;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.ClientPlayerNetworkEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

/** Côté client du cliché (lot M5, tâche 5) : l'écran de lecture en grand, et le ménage des textures à la déconnexion. */
@Mod.EventBusSubscriber(modid = OneForAllSurvival.MODID, value = Dist.CLIENT)
public final class ClicheClient {

    private ClicheClient() {}

    /** Ouvre le cliché en grand (lecture seule). */
    public static void open(ClicheData data) {
        Minecraft.getInstance().setScreen(new ClicheScreen(data));
    }

    @SubscribeEvent
    public static void onLoggingOut(ClientPlayerNetworkEvent.LoggingOut event) {
        ClicheTextures.clear();
    }
}
