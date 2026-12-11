package dev.oneforallsurvival.dev;

import dev.oneforallsurvival.medical.InfectionService;
import net.minecraft.gametest.framework.GameTestServer;
import net.minecraftforge.event.server.ServerStartingEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

/**
 * Sur le serveur de GameTests, aucune plaie ne s'infecte par hasard : les essais qui soignent une plaie ouverte (gestes
 * du saignement et des fractures) resteraient sinon instables. Les essais d'infection imposent leur jet puis rendent
 * celui-ci ({@link #jamais}).
 */
@Mod.EventBusSubscriber(modid = "oneforallsurvival", bus = Mod.EventBusSubscriber.Bus.FORGE)
public final class InfectionDEssai {

    private InfectionDEssai() {}

    static void jamais() {
        InfectionService.useRolls(() -> 1.0);
    }

    @SubscribeEvent
    public static void auDemarrage(ServerStartingEvent event) {
        if (event.getServer() instanceof GameTestServer) {
            jamais();
        }
    }
}
