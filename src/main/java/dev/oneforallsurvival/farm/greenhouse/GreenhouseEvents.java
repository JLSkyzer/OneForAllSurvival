package dev.oneforallsurvival.farm.greenhouse;

import net.minecraft.server.level.ServerLevel;
import net.minecraftforge.event.server.ServerStoppedEvent;
import net.minecraftforge.event.level.BlockEvent;
import net.minecraftforge.eventbus.api.Event;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

/** Les cultures du tag {@code greenhouse_only} ne poussent que dans une serre en marche. Rien d'autre n'est empêché. */
@Mod.EventBusSubscriber(modid = "oneforallsurvival", bus = Mod.EventBusSubscriber.Bus.FORGE)
public final class GreenhouseEvents {

    private GreenhouseEvents() {}

    @SubscribeEvent
    public static void onCropGrow(BlockEvent.CropGrowEvent.Pre event) {
        if (event.getLevel() instanceof ServerLevel level && event.getState().is(GreenhouseCrops.ONLY)
                && !GreenhouseIndex.inRunningGreenhouse(level, event.getPos())) {
            event.setResult(Event.Result.DENY);
        }
    }

    @SubscribeEvent
    public static void onServerStopped(ServerStoppedEvent event) {
        GreenhouseIndex.clear();
    }
}
