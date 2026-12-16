package dev.oneforallsurvival.casino.client;

import dev.oneforallsurvival.casino.slots.SlotReels;
import dev.oneforallsurvival.casino.slots.SlotStatePacket;
import java.util.Collection;
import java.util.HashMap;
import java.util.Map;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceLocation;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.ClientPlayerNetworkEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

/**
 * Ce que le client sait des machines à sous proches : le dernier état reçu pour chacune et l'heure (en tics du client) de sa
 * réception. L'âge du tour au moment du dessin est son âge à la réception plus le temps écoulé depuis : le client n'a besoin
 * d'aucune horloge du serveur, et un joueur qui arrive en cours de tour voit les rouleaux là où ils en sont. Sert à l'écran et au
 * rendu des rouleaux dans le monde.
 */
@Mod.EventBusSubscriber(modid = dev.oneforallsurvival.OneForAllSurvival.MODID, bus = Mod.EventBusSubscriber.Bus.FORGE, value = Dist.CLIENT)
public final class SlotClient {

    /** La planche des symboles (voir {@code tools/casino/symboles.py}) : sept cases carrées de 32 pixels, l'une sous l'autre. */
    public static final ResourceLocation SYMBOLS = new ResourceLocation(dev.oneforallsurvival.OneForAllSurvival.MODID,
            "textures/gui/casino_slots.png");
    public static final int CELL = 32;
    public static final int ATLAS_W = CELL;
    public static final int ATLAS_H = CELL * 7;

    /** Un état reçu et l'heure de sa réception. */
    public record View(SlotStatePacket packet, long receivedTick) {
        /** Les tics écoulés depuis la réception. */
        public float elapsed(float partialTick) {
            return (float) (nowTicks() - receivedTick) + partialTick;
        }

        /** L'âge actuel du tour, ou -1 si la machine est au repos. */
        public float age(float partialTick) {
            return packet.spinning() ? packet.age() + elapsed(partialTick) : -1F;
        }

        /** La position d'un rouleau, en cases de la bande (une position posée si la machine est au repos ou le rouleau arrêté). */
        public float reelPosition(int reel, float partialTick) {
            float age = age(partialTick);
            if (age < 0F) {
                return packet.stops()[reel];
            }
            return SlotReels.position(packet.stops()[reel], age, SlotReels.stopTick(reel, packet.spinTicks()));
        }

        /** Vrai tant que le tour tourne, et pendant l'affichage du résultat qui suit (jusqu'au paiement). */
        public boolean busy(float partialTick) {
            return age(partialTick) >= 0F;
        }

        /** Vrai quand le dernier rouleau est arrêté et que le résultat est affiché. */
        public boolean resultShown(float partialTick) {
            return packet.spinning() && age(partialTick) >= packet.spinTicks();
        }
    }

    private static final Map<BlockPos, View> VIEWS = new HashMap<>();

    private SlotClient() {}

    public static long nowTicks() {
        Minecraft mc = Minecraft.getInstance();
        return mc.level == null ? 0L : mc.level.getGameTime();
    }

    /** Appelé par le paquet d'état. */
    public static void accept(SlotStatePacket packet) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null) {
            return;
        }
        VIEWS.put(packet.pos(), new View(packet, nowTicks()));
        if (mc.screen instanceof SlotScreen screen) {
            screen.refresh();
        }
    }

    public static View view(BlockPos pos) {
        return VIEWS.get(pos);
    }

    public static Collection<View> views() {
        return VIEWS.values();
    }

    public static void forget(BlockPos pos) {
        VIEWS.remove(pos);
    }

    @SubscribeEvent
    public static void onLoggedOut(ClientPlayerNetworkEvent.LoggingOut event) {
        VIEWS.clear();
    }

    /** Dessine un symbole (case de la planche) dans un rectangle d'écran. */
    public static void blitSymbol(GuiGraphics g, int symbolId, int x, int y, int w, int h) {
        g.blit(SYMBOLS, x, y, w, h, 0, symbolId * CELL, CELL, CELL, ATLAS_W, ATLAS_H);
    }

    /**
     * Dessine un rouleau dans la fenêtre {@code (x, y, w, h)} d'un écran : les cases de la bande défilent derrière, la case
     * {@code position} est au centre. Le dessin est rogné à la fenêtre.
     */
    public static void blitReel(GuiGraphics g, float position, int x, int y, int w, int h) {
        int cell = w;
        g.enableScissor(x, y, x + w, y + h);
        int first = (int) Math.floor(position - (h / 2.0F) / cell) - 1;
        int last = (int) Math.ceil(position + (h / 2.0F) / cell) + 1;
        for (int k = first; k <= last; k++) {
            int top = Math.round(y + h / 2.0F - (k - position) * cell - cell / 2.0F);
            blitSymbol(g, SlotReels.symbolAt(k).id(), x, top, w, cell);
        }
        g.disableScissor();
    }
}
