package dev.oneforallsurvival.hospital.ward;

import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.eventbus.api.EventPriority;
import net.minecraftforge.eventbus.api.IEventBus;

/** Branche la salle d'hôpital (lot M6) : lit, moniteurs, perfusion, sommeil ordinaire. */
public final class WardEvents {

    private WardEvents() {}

    /** À appeler après les écouteurs de {@code LyingService} : le lit lit l'état que celui-ci tient. */
    public static void register() {
        BedService.bind();
        PerfusionService.bind();
        IEventBus forge = MinecraftForge.EVENT_BUS;
        forge.addListener(BedService::onServerTick);
        forge.addListener(BedService::onLoggedIn);
        forge.addListener(BedService::onLoggedOut);
        forge.addListener(BedService::onLivingDeath);
        forge.addListener(EventPriority.HIGHEST, SleepHealing::before);
        forge.addListener(EventPriority.LOWEST, SleepHealing::after);
    }
}
