package dev.oneforallsurvival.dev;

import dev.oneforallsurvival.bench.BenchConfig;
import dev.oneforallsurvival.phone.PhoneConfig;
import net.minecraft.gametest.framework.GameTestServer;
import net.minecraftforge.event.server.ServerAboutToStartEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

/**
 * Sur le serveur de GameTest seulement, deux réglages gardent le fonctionnement d'avant : le téléphone veut une carte SIM et
 * une antenne ({@code freeLine} faux) et l'établi d'ingénieur est réservé au métier ({@code engineerBenchOpenToAll} faux).
 * Les essais existants vérifient ces comportements ; les essais des modes ouverts ({@link LigneDOfficeGameTests}) règlent
 * eux-mêmes les deux réglages et les rendent ensuite. Pour les joueurs, les deux sont vrais par défaut.
 */
@Mod.EventBusSubscriber(modid = "oneforallsurvival", bus = Mod.EventBusSubscriber.Bus.FORGE)
public final class ReglagesHistoriquesPourEssais {

    private ReglagesHistoriquesPourEssais() {}

    @SubscribeEvent
    public static void onServerAboutToStart(ServerAboutToStartEvent event) {
        if (event.getServer() instanceof GameTestServer) {
            PhoneConfig.forceFreeLine(false);
            BenchConfig.forceEngineerBenchOpenToAll(false);
        }
    }
}
