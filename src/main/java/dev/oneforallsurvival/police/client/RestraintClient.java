package dev.oneforallsurvival.police.client;

import dev.oneforallsurvival.OneForAllSurvival;
import dev.oneforallsurvival.bench.BenchNetwork;
import dev.oneforallsurvival.phone.client.PhoneClient;
import dev.oneforallsurvival.phone.client.camera.CameraClient;
import dev.oneforallsurvival.police.PoliceRegistry;
import dev.oneforallsurvival.police.PoliceRestraints;
import dev.oneforallsurvival.police.RestraintStatePacket;
import dev.oneforallsurvival.police.StrugglePacket;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.gui.screens.inventory.CreativeModeInventoryScreen;
import net.minecraft.client.gui.screens.inventory.InventoryScreen;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.network.chat.Component;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.ClientPlayerNetworkEvent;
import net.minecraftforge.client.event.RegisterGuiOverlaysEvent;
import net.minecraftforge.client.event.ScreenEvent;
import net.minecraftforge.client.gui.overlay.ForgeGui;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

/**
 * Côté client, le menotté (lot P1, tâche 5). Le client ne décide rien : il affiche l'état que le serveur envoie
 * ({@link RestraintStatePacket}), dit au serveur quand la touche « se débattre » est tenue, coupe le sprint (le sprint se
 * décide chez le client : fait F5, {@code medical.client.WoundedClient}) et referme les écrans que le menotté n'a pas le
 * droit de garder ouverts (le téléphone ouvert avant les menottes, les quêtes à la touche) : restent son inventaire et les
 * écrans du jeu (chat, pause, options). Fermer passe par {@code removed()}, qui prévient le serveur.
 */
@Mod.EventBusSubscriber(modid = OneForAllSurvival.MODID, value = Dist.CLIENT)
public final class RestraintClient {

    static final int BAND = 0xD0141A22;
    static final int BAND_EDGE = 0xFFB8C4D8;
    static final int WHITE = 0xFFF2F4F8;
    static final int DIM = 0xFFC4CCDC;

    private static RestraintStatePacket state = RestraintStatePacket.free();
    private static final StrugglePulse PULSE = new StrugglePulse();

    static {
        PoliceRestraints.useLocalCuffs(RestraintClient::isCuffed);
    }

    private RestraintClient() {}

    public static void receive(RestraintStatePacket packet) {
        state = packet;
    }

    /** Le joueur du client est-il menotté, d'après le dernier envoi du serveur. */
    public static boolean isCuffed() {
        return state.cuffed();
    }

    /** Menotté ou étourdi : pas de sprint (appelé à chaque tic, avant le déplacement). */
    public static boolean blocksSprint(LocalPlayer player) {
        return isCuffed() || player.hasEffect(PoliceRegistry.STUNNED.get());
    }

    /** Un écran des mains : conteneur autre que l'inventaire, ou écran du mod (téléphone, quêtes, soin, établi). */
    public static boolean forbidden(Screen screen) {
        if (screen == null || screen instanceof InventoryScreen || screen instanceof CreativeModeInventoryScreen) {
            return false;
        }
        return screen instanceof AbstractContainerScreen<?>
                || screen.getClass().getName().startsWith("dev.oneforallsurvival.");
    }

    @SubscribeEvent
    public static void onScreenOpening(ScreenEvent.Opening event) {
        LocalPlayer player = Minecraft.getInstance().player;
        if (player != null && isCuffed() && forbidden(event.getNewScreen())) {
            event.setCanceled(true);
            refused(player);
        }
    }

    @SubscribeEvent
    public static void onClientTick(TickEvent.ClientTickEvent event) {
        if (event.phase != TickEvent.Phase.END) {
            return;
        }
        Minecraft mc = Minecraft.getInstance();
        LocalPlayer player = mc.player;
        if (player == null || mc.getConnection() == null) {
            return;
        }
        if (isCuffed() && CameraClient.active()) {
            // Le viseur de l'appareil photo n'est pas un écran : il se range ici, et la session du téléphone avec lui.
            int session = CameraClient.session();
            CameraClient.exit(false);
            PhoneClient.sendClose(session);
            refused(player);
        }
        if (isCuffed() && forbidden(mc.screen)) {
            if (mc.screen instanceof AbstractContainerScreen<?>) {
                player.closeContainer();
            } else {
                mc.setScreen(null);
            }
            refused(player);
        }
        PULSE.tick(isCuffed() && mc.screen == null && PoliceKeys.STRUGGLE.isDown())
                .ifPresent(held -> BenchNetwork.CHANNEL.sendToServer(new StrugglePacket(held)));
    }

    private static void refused(LocalPlayer player) {
        player.displayClientMessage(Component.translatable("message.oneforallsurvival.police.cuffed_no_action"), true);
    }

    @SubscribeEvent
    public static void onLoggingOut(ClientPlayerNetworkEvent.LoggingOut event) {
        state = RestraintStatePacket.free();
        PULSE.reset();
    }

    @Mod.EventBusSubscriber(modid = OneForAllSurvival.MODID, value = Dist.CLIENT, bus = Mod.EventBusSubscriber.Bus.MOD)
    public static final class OverlayModBus {
        private OverlayModBus() {}

        @SubscribeEvent
        public static void onRegisterRestraintOverlay(RegisterGuiOverlaysEvent event) {
            event.registerAboveAll("cuffed", RestraintClient::render);
        }
    }

    private static void render(ForgeGui gui, GuiGraphics g, float partialTick, int width, int height) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null || mc.options.hideGui || !isCuffed()) {
            return;
        }
        Font font = mc.font;
        Component key = PoliceKeys.STRUGGLE.getTranslatedKeyMessage();
        RestraintBannerLayout.Layout l = RestraintBannerLayout.compute(width,
                Component.translatable(RestraintBannerLayout.KEY_FULL, key).getString(),
                Component.translatable(RestraintBannerLayout.KEY_TITLE).getString(),
                Component.translatable(RestraintBannerLayout.KEY_HINT, key).getString(), font::width);
        g.fill(l.bandX(), l.bandY(), l.bandX() + l.bandW(), l.bandY() + l.bandH(), BAND);
        g.fill(l.bandX(), l.bandY(), l.bandX() + l.bandW(), l.bandY() + 1, BAND_EDGE);
        g.fill(l.bandX(), l.bandY() + l.bandH() - 1, l.bandX() + l.bandW(), l.bandY() + l.bandH(), BAND_EDGE);
        text(g, font, l.first(), WHITE);
        if (l.second() != null) {
            text(g, font, l.second(), DIM);
        }
    }

    private static void text(GuiGraphics g, Font font, RestraintBannerLayout.Line line, int color) {
        g.pose().pushPose();
        g.pose().translate(line.x(), line.y(), 0);
        g.pose().scale(line.scale(), line.scale(), 1f);
        g.drawString(font, line.text(), 0, 0, color, false);
        g.pose().popPose();
    }
}
