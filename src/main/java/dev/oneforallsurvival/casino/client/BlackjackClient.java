package dev.oneforallsurvival.casino.client;

import dev.oneforallsurvival.casino.blackjack.BlackjackStatePacket;
import java.util.Collection;
import java.util.HashMap;
import java.util.Map;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.ClientPlayerNetworkEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

/**
 * Ce que le client sait des tables de blackjack proches : le dernier état reçu pour chacune et l'heure (en tics du client) de sa
 * réception. L'âge d'une carte au moment du dessin est son âge à la réception plus le temps écoulé depuis : le client n'a besoin
 * d'aucune horloge du serveur, et une carte arrivée en cours de manche est dessinée à sa place. Sert à l'écran et au rendu des
 * cartes dans le monde.
 */
@Mod.EventBusSubscriber(modid = dev.oneforallsurvival.OneForAllSurvival.MODID, bus = Mod.EventBusSubscriber.Bus.FORGE, value = Dist.CLIENT)
public final class BlackjackClient {

    /** La planche des cartes (voir {@code tools/casino/cartes.py}) : 13 rangs x 4 couleurs de 24 x 34 pixels, le dos en dessous. */
    public static final ResourceLocation CARDS = new ResourceLocation(dev.oneforallsurvival.OneForAllSurvival.MODID,
            "textures/gui/casino_cards.png");
    public static final int CARD_W = 24;
    public static final int CARD_H = 34;
    public static final int ATLAS_W = CARD_W * 13;
    public static final int ATLAS_H = CARD_H * 5;
    /** Tics que met une carte à glisser du sabot jusqu'à sa place. */
    public static final int SLIDE_TICKS = 8;
    /** Tics que met la carte cachée de la banque à se retourner. */
    public static final int FLIP_TICKS = 6;

    /** Un état reçu et l'heure de sa réception. */
    public record View(BlackjackStatePacket packet, long receivedTick) {
        /** Les tics écoulés depuis la réception. */
        public float elapsed(float partialTick) {
            return (float) (nowTicks() - receivedTick) + partialTick;
        }

        /** L'âge actuel d'une carte (négatif : elle n'est pas encore posée). */
        public float ageOf(BlackjackStatePacket.CardView card, float partialTick) {
            return card.age() + elapsed(partialTick);
        }

        /** Les tics restants de la phase en cours. */
        public int remaining() {
            return Math.max(0, packet.remaining() - (int) (nowTicks() - receivedTick));
        }
    }

    private static final Map<BlockPos, View> VIEWS = new HashMap<>();

    private BlackjackClient() {}

    public static long nowTicks() {
        Minecraft mc = Minecraft.getInstance();
        return mc.level == null ? 0L : mc.level.getGameTime();
    }

    /** Appelé par le paquet d'état. */
    public static void accept(BlackjackStatePacket packet) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null) {
            return;
        }
        VIEWS.put(packet.pos(), new View(packet, nowTicks()));
        if (mc.screen instanceof BlackjackScreen screen) {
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

    // ---------------------------------------------------------------------------------------------
    // Dessin d'une carte dans un écran
    // ---------------------------------------------------------------------------------------------

    /** Dessine une carte ({@code card} de 0 à 51, ou -1 pour le dos) dont le coin haut gauche est en (x, y). */
    public static void blit(GuiGraphics g, int card, int x, int y) {
        int col = card < 0 ? 0 : card % 13;
        int row = card < 0 ? 4 : card / 13;
        g.blit(CARDS, x, y, CARD_W, CARD_H, col * CARD_W, row * CARD_H, CARD_W, CARD_H, ATLAS_W, ATLAS_H);
    }
}
