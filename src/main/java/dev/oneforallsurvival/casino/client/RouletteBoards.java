package dev.oneforallsurvival.casino.client;

import dev.oneforallsurvival.OneForAllSurvival;
import dev.oneforallsurvival.casino.roulette.RouletteBoardPacket;
import java.util.HashMap;
import java.util.Map;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.ClientPlayerNetworkEvent;
import net.minecraftforge.event.level.LevelEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

/** Les jetons posés sur les tables de roulette proches et leur compte à rebours, tels que le serveur les a annoncés. */
@Mod.EventBusSubscriber(modid = OneForAllSurvival.MODID, bus = Mod.EventBusSubscriber.Bus.FORGE, value = Dist.CLIENT)
public final class RouletteBoards {

    /** Un état reçu et l'heure de sa réception, en tics du monde du client. */
    public record View(RouletteBoardPacket packet, long receivedTick) {
        /** Les tics restants avant le lancer. */
        public int remaining() {
            return Math.max(0, packet.remaining() - (int) (now() - receivedTick));
        }
    }

    private static final Map<BlockPos, View> VIEWS = new HashMap<>();

    private RouletteBoards() {}

    private static long now() {
        Minecraft mc = Minecraft.getInstance();
        return mc.level == null ? 0L : mc.level.getGameTime();
    }

    public static void accept(RouletteBoardPacket packet) {
        VIEWS.put(packet.pos(), new View(packet, now()));
    }

    /** Ce qu'on sait de la table en {@code pos}, ou null. */
    public static View view(BlockPos pos) {
        return VIEWS.get(pos);
    }

    @SubscribeEvent
    public static void onLoggedOut(ClientPlayerNetworkEvent.LoggingOut event) {
        VIEWS.clear();
    }

    @SubscribeEvent
    public static void onLevelUnload(LevelEvent.Unload event) {
        if (event.getLevel().isClientSide()) {
            VIEWS.clear();
        }
    }
}
