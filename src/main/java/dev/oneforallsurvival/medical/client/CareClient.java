package dev.oneforallsurvival.medical.client;

import dev.oneforallsurvival.OneForAllSurvival;
import dev.oneforallsurvival.medical.CareClientState;
import dev.oneforallsurvival.medical.CarePackets;
import net.minecraft.client.Minecraft;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.ClientPlayerNetworkEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

/**
 * Le côté client du soin ciblé (lot M1, tâche 4) : une ouverture du serveur ouvre l'écran de soin, un avancement le
 * met à jour (ou le ferme à la fin, à l'interruption, au refus). Appelé sur le fil du jeu ({@code consumerMainThread}).
 */
@Mod.EventBusSubscriber(modid = OneForAllSurvival.MODID, bus = Mod.EventBusSubscriber.Bus.FORGE, value = Dist.CLIENT)
public final class CareClient {

    private CareClient() {}

    /** Le serveur ouvre un soin : l'écran le montre (il remplace un écran de soin déjà ouvert). */
    public static void open(CarePackets.Open packet) {
        Minecraft.getInstance().setScreen(new CareScreen(packet));
    }

    /** Le serveur dit où en est un soin : l'écran ouvert sur ce patient suit. */
    public static void progress(CarePackets.Progress packet) {
        if (Minecraft.getInstance().screen instanceof CareScreen screen) {
            screen.progress(packet);
        }
    }

    @SubscribeEvent
    public static void onLoggingOut(ClientPlayerNetworkEvent.LoggingOut event) {
        CareClientState.clear();
    }
}
