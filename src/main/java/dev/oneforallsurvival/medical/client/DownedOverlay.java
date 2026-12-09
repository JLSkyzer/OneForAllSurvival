package dev.oneforallsurvival.medical.client;

import dev.oneforallsurvival.OneForAllSurvival;
import dev.oneforallsurvival.medical.MedicalRegistry;
import dev.oneforallsurvival.medical.client.DownedOverlayLayout.Layout;
import dev.oneforallsurvival.medical.client.DownedOverlayLayout.Line;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.network.chat.Component;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.RegisterGuiOverlaysEvent;
import net.minecraftforge.client.gui.overlay.ForgeGui;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

/**
 * L'écran du joueur à terre (lot M2, tâche 3) : un voile rouge sur les bords et un bandeau « À terre / Relevé seul dans
 * 4:32 / Un médecin peut vous relever plus tôt. » dans le style du médecin (blanc, vert d'eau, croix rouge). Le temps
 * est la durée de l'effet {@code downed} reçu du serveur, que le client décompte entre deux envois. La mise en page est
 * dans {@link DownedOverlayLayout}.
 */
public final class DownedOverlay {

    static final int BAND = 0xC0141A18;
    static final int BAND_EDGE = 0xFF3A766C;
    static final int WHITE = 0xFFF2F6F4;
    static final int AQUA = 0xFF8FD3C4;
    static final int DIM = 0xFFB9C4C0;
    static final int CROSS = 0xFFC8362E;
    static final int CROSS_BACK = 0xFFF2F6F4;
    /** Épaisseur du voile rouge sur les bords, en pixels d'interface, et son opacité au bord. */
    static final int VIGNETTE = 22;
    static final int VIGNETTE_ALPHA = 0x58;

    private DownedOverlay() {}

    @Mod.EventBusSubscriber(modid = OneForAllSurvival.MODID, bus = Mod.EventBusSubscriber.Bus.MOD, value = Dist.CLIENT)
    public static final class ModBus {
        private ModBus() {}

        @SubscribeEvent
        public static void onRegister(RegisterGuiOverlaysEvent event) {
            event.registerAboveAll("downed", DownedOverlay::render);
        }
    }

    static void render(ForgeGui gui, GuiGraphics g, float partialTick, int width, int height) {
        Minecraft mc = Minecraft.getInstance();
        LocalPlayer player = mc.player;
        if (player == null || mc.options.hideGui || !DownedClient.isDowned(player)) {
            return;
        }
        MobEffectInstance effect = player.getEffect(MedicalRegistry.DOWNED.get());
        int ticks = effect == null ? 0 : effect.getDuration();
        Font font = mc.font;
        vignette(g, width, height);
        Layout l = DownedOverlayLayout.compute(width, height,
                Component.translatable(DownedOverlayLayout.KEY_TITLE).getString(),
                Component.translatable(DownedOverlayLayout.KEY_TIME, DownedOverlayLayout.formatTime(ticks)).getString(),
                Component.translatable(DownedOverlayLayout.KEY_HINT).getString(), font::width);
        g.fill(l.bandX(), l.bandY(), l.bandX() + l.bandW(), l.bandY() + l.bandH(), BAND);
        g.fill(l.bandX(), l.bandY(), l.bandX() + l.bandW(), l.bandY() + 1, BAND_EDGE);
        g.fill(l.bandX(), l.bandY() + l.bandH() - 1, l.bandX() + l.bandW(), l.bandY() + l.bandH(), BAND_EDGE);
        cross(g, l.iconX(), l.iconY());
        text(g, font, l.title(), WHITE);
        text(g, font, l.time(), AQUA);
        text(g, font, l.hint(), DIM);
    }

    private static void text(GuiGraphics g, Font font, Line line, int color) {
        g.pose().pushPose();
        g.pose().translate(line.x(), line.y(), 0);
        g.pose().scale(line.scale(), line.scale(), 1f);
        g.drawString(font, line.text(), 0, 0, color, line.scale() >= 1.2f);
        g.pose().popPose();
    }

    /** Une croix rouge sur fond blanc, {@link DownedOverlayLayout#ICON} pixels de côté. */
    private static void cross(GuiGraphics g, int x, int y) {
        int s = DownedOverlayLayout.ICON;
        g.fill(x, y, x + s, y + s, CROSS_BACK);
        int arm = 3;
        int c = (s - arm) / 2;
        g.fill(x + c, y + 2, x + c + arm, y + s - 2, CROSS);
        g.fill(x + 2, y + c, x + s - 2, y + c + arm, CROSS);
    }

    /** Le voile rouge léger : des filets de plus en plus transparents depuis chaque bord. */
    private static void vignette(GuiGraphics g, int width, int height) {
        for (int i = 0; i < VIGNETTE; i++) {
            float k = 1f - (float) i / VIGNETTE;
            int alpha = Math.round(VIGNETTE_ALPHA * k * k);
            if (alpha <= 0) {
                break;
            }
            int color = alpha << 24 | 0x8C1A14;
            g.fill(0, i, width, i + 1, color);
            g.fill(0, height - i - 1, width, height - i, color);
            g.fill(0, i + 1, i + 1, height - i - 1, color);
            g.fill(width - i - 1, i + 1, width, height - i - 1, color);
        }
    }
}
