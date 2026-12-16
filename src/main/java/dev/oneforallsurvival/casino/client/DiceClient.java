package dev.oneforallsurvival.casino.client;

import dev.oneforallsurvival.casino.dice.DiceStatePacket;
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
 * Ce que le client sait des tables de dés proches : le dernier état reçu pour chacune et l'heure (en tics du client) de sa
 * réception. L'âge d'un lancer au moment du dessin est son âge à la réception plus le temps écoulé depuis : le client n'a besoin
 * d'aucune horloge du serveur, et un joueur qui arrive en plein roulé voit les dés au bon moment de leur course. Sert à l'écran et
 * au rendu des dés dans le monde.
 */
@Mod.EventBusSubscriber(modid = dev.oneforallsurvival.OneForAllSurvival.MODID, bus = Mod.EventBusSubscriber.Bus.FORGE, value = Dist.CLIENT)
public final class DiceClient {

    /** La planche des faces (voir {@code tools/casino/des.py}) : six faces de 16 x 16 pixels côte à côte. */
    public static final ResourceLocation FACES = new ResourceLocation(dev.oneforallsurvival.OneForAllSurvival.MODID,
            "textures/gui/casino_dice.png");
    public static final int FACE = 16;
    public static final int ATLAS_W = FACE * 6;
    public static final int ATLAS_H = FACE;

    /** Un état reçu et l'heure de sa réception. */
    public record View(DiceStatePacket packet, long receivedTick) {
        /** Les tics écoulés depuis la réception. */
        public float elapsed(float partialTick) {
            return (float) (nowTicks() - receivedTick) + partialTick;
        }

        /** L'âge actuel d'un lancer (négatif : pas lancé). */
        public float ageOf(DiceStatePacket.SeatView seat, float partialTick) {
            return seat.throwAge() < 0 ? -1F : seat.throwAge() + elapsed(partialTick);
        }

        /** Les tics restants de la phase en cours. */
        public int remaining() {
            return Math.max(0, packet.remaining() - (int) (nowTicks() - receivedTick));
        }
    }

    private static final Map<BlockPos, View> VIEWS = new HashMap<>();

    private DiceClient() {}

    public static long nowTicks() {
        Minecraft mc = Minecraft.getInstance();
        return mc.level == null ? 0L : mc.level.getGameTime();
    }

    /** Appelé par le paquet d'état. */
    public static void accept(DiceStatePacket packet) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null) {
            return;
        }
        VIEWS.put(packet.pos(), new View(packet, nowTicks()));
        if (mc.screen instanceof DiceScreen screen) {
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

    /**
     * La face qu'un dé montre à cet âge : tant que le dé roule, des faces qui défilent (suite fixe tirée de la face finale et de la
     * place, jamais du hasard : deux clients voient le même défilé), puis la face tirée par le serveur.
     */
    public static int shownFace(int finalFace, int seat, int die, float age) {
        if (age < 0F || age >= dev.oneforallsurvival.casino.dice.DiceRules.ROLL_TICKS) {
            return finalFace;
        }
        int step = (int) (age / 3F);
        int face = 1 + Math.floorMod(finalFace * 7 + seat * 3 + die * 5 + step * 5, 6);
        return age >= dev.oneforallsurvival.casino.dice.DiceRules.ROLL_TICKS - 3 ? finalFace : face;
    }

    /** Dessine une face (de 1 à 6) dont le coin haut gauche est en (x, y), à cette taille. */
    public static void blit(GuiGraphics g, int face, int x, int y, int size) {
        int col = Math.max(1, Math.min(6, face)) - 1;
        g.blit(FACES, x, y, size, size, col * FACE, 0, FACE, FACE, ATLAS_W, ATLAS_H);
    }
}
