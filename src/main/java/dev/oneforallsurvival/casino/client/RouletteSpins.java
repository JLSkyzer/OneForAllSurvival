package dev.oneforallsurvival.casino.client;

import dev.oneforallsurvival.OneForAllSurvival;
import dev.oneforallsurvival.casino.roulette.RouletteSpinPacket;
import dev.oneforallsurvival.casino.roulette.RouletteWheel;
import java.util.HashMap;
import java.util.Map;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.ClientPlayerNetworkEvent;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.level.LevelEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

/**
 * Ce que le jeu d'un joueur sait des lancers des tables proches : le numéro, la graine, la durée et l'âge reçu du serveur.
 * L'âge court ensuite à l'horloge du client (un tic par tic), sans horloge du serveur à reproduire. Quand un rappel du
 * serveur s'en écarte (serveur sous 20 tics par seconde), l'âge le rejoint peu à peu : la bille ne saute pas et ne recule pas.
 */
@Mod.EventBusSubscriber(modid = OneForAllSurvival.MODID, bus = Mod.EventBusSubscriber.Bus.FORGE, value = Dist.CLIENT)
public final class RouletteSpins {

    /** Rattrapage au plus, en tics d'âge par tic de client : l'âge avance toujours. */
    private static final double CATCH_UP = 0.3D;

    /** Un lancer connu : le paquet, le tic client de son départ, et celui que le serveur vient d'annoncer. */
    public record View(RouletteSpinPacket packet, double startTick, double target, RouletteWheel.Spin spin) {
        /** L'âge du lancer en tics, avec la fraction d'image. */
        public double age(float partialTick) {
            return ticks - startTick + partialTick;
        }
    }

    private static final Map<BlockPos, View> VIEWS = new HashMap<>();
    private static long ticks;

    private RouletteSpins() {}

    /** Appelé par le paquet : remplace ou garde ce qu'on savait de cette table. */
    public static void accept(RouletteSpinPacket packet) {
        if (packet.winning() < 0 || packet.winning() > 36) {
            VIEWS.remove(packet.pos());
            return;
        }
        double target = ticks - packet.age();
        View old = VIEWS.get(packet.pos());
        boolean same = old != null && old.packet().seed() == packet.seed() && old.packet().winning() == packet.winning()
                && old.packet().spinTicks() == packet.spinTicks();
        RouletteWheel.Spin spin = same ? old.spin()
                : new RouletteWheel.Spin(packet.winning(), packet.seed(), packet.spinTicks());
        VIEWS.put(packet.pos(), new View(packet, same ? old.startTick() : target, target, spin));
    }

    /** Ce qu'on sait de la table en {@code pos}, ou null. */
    public static View view(BlockPos pos) {
        return VIEWS.get(pos);
    }

    @SubscribeEvent
    public static void onTick(TickEvent.ClientTickEvent event) {
        if (event.phase == TickEvent.Phase.END && !Minecraft.getInstance().isPaused()) {
            ticks++;
            VIEWS.replaceAll((pos, v) -> v.startTick() == v.target() ? v : new View(v.packet(),
                    v.startTick() + Math.max(-CATCH_UP, Math.min(CATCH_UP, v.target() - v.startTick())), v.target(), v.spin()));
        }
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
