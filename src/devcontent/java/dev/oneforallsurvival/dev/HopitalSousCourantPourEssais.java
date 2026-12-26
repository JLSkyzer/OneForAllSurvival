package dev.oneforallsurvival.dev;

import dev.oneforallsurvival.hospital.HospitalConfig;
import net.minecraft.gametest.framework.GameTestServer;
import net.minecraftforge.event.server.ServerAboutToStartEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

/**
 * Sur le serveur de GameTest seulement, l'hôpital exige de l'énergie dans le coffret (comme avant le réglage
 * {@code requiresPower}, désormais faux par défaut pour les joueurs) : les essais existants vérifient ce comportement.
 * Un essai du mode sans électricité règle {@link HospitalConfig#forcePowerRequirement} lui-même et le rend ensuite.
 */
@Mod.EventBusSubscriber(modid = "oneforallsurvival", bus = Mod.EventBusSubscriber.Bus.FORGE)
public final class HopitalSousCourantPourEssais {

    private HopitalSousCourantPourEssais() {}

    @SubscribeEvent
    public static void onServerAboutToStart(ServerAboutToStartEvent event) {
        if (event.getServer() instanceof GameTestServer) {
            HospitalConfig.forcePowerRequirement(true);
        }
    }
}
