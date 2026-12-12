package dev.oneforallsurvival.hospital.client;

import dev.oneforallsurvival.OneForAllSurvival;
import dev.oneforallsurvival.hospital.HospitalRegistry;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.player.LocalPlayer;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.RegisterGuiOverlaysEvent;
import net.minecraftforge.client.event.RenderGuiOverlayEvent;
import net.minecraftforge.client.gui.overlay.ForgeGui;
import net.minecraftforge.client.gui.overlay.VanillaGuiOverlay;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

/**
 * L'écran noir du patient sous anesthésie (lot M5, tâche 10), d'après l'effet reçu du serveur, aucun paquet. Il couvre le
 * monde et le jeu à l'écran mais passe sous le chat : le patient lit toujours ce qu'on lui écrit. F1 ne le lève pas.
 */
public final class AnesthesiaOverlay {

    private static final int TITLE = 0xFFF2F6F4;
    private static final int DIM = 0xFFB9C4C0;

    private AnesthesiaOverlay() {}

    private static boolean asleep(LocalPlayer player) {
        return player != null && player.hasEffect(HospitalRegistry.ANAESTHETISED.get());
    }

    @Mod.EventBusSubscriber(modid = OneForAllSurvival.MODID, bus = Mod.EventBusSubscriber.Bus.MOD, value = Dist.CLIENT)
    public static final class ModBus {
        private ModBus() {}

        @SubscribeEvent
        public static void onRegister(RegisterGuiOverlaysEvent event) {
            event.registerBelow(VanillaGuiOverlay.CHAT_PANEL.id(), "anesthesia", AnesthesiaOverlay::render);
        }
    }

    @Mod.EventBusSubscriber(modid = OneForAllSurvival.MODID, value = Dist.CLIENT)
    public static final class ForgeBus {
        private ForgeBus() {}

        /** Sans interface (F1), aucune couche ne se dessine : on la rallume tant que le patient dort. */
        @SubscribeEvent
        public static void onClientTick(TickEvent.ClientTickEvent event) {
            Minecraft mc = Minecraft.getInstance();
            if (event.phase == TickEvent.Phase.END && asleep(mc.player)) {
                mc.options.hideGui = false;
            }
        }

        /** La silhouette de First Aid se dessine au-dessus de tout : sous anesthésie, elle se tait. */
        @SubscribeEvent
        public static void onOverlay(RenderGuiOverlayEvent.Pre event) {
            if (event.getOverlay().id().getNamespace().equals("firstaid") && asleep(Minecraft.getInstance().player)) {
                event.setCanceled(true);
            }
        }
    }

    static void render(ForgeGui gui, GuiGraphics g, float partialTick, int width, int height) {
        Minecraft mc = Minecraft.getInstance();
        if (!asleep(mc.player)) {
            return;
        }
        Font font = mc.font;
        g.fill(0, 0, width, height, 0xFF000000);
        for (OperationLayout.Line line : OperationLayout.anesthesia(width, height, OperationPaint::tr, font::width)) {
            g.pose().pushPose();
            g.pose().translate(line.x(), line.y(), 0);
            g.pose().scale(line.scale(), line.scale(), 1f);
            g.drawString(font, line.text(), 0, 0, line.role() == OperationLayout.Role.TITLE ? TITLE : DIM, false);
            g.pose().popPose();
        }
    }
}
