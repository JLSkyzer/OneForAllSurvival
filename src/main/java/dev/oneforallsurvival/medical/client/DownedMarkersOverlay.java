package dev.oneforallsurvival.medical.client;

import com.mojang.math.Axis;
import dev.oneforallsurvival.OneForAllSurvival;
import dev.oneforallsurvival.medical.DownedMarkersPacket.Marker;
import dev.oneforallsurvival.medical.client.MarkerProjection.Placement;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.network.chat.Component;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.RegisterGuiOverlaysEvent;
import net.minecraftforge.client.gui.overlay.ForgeGui;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import org.joml.Vector4f;

/**
 * Le repère à l'écran d'un joueur à terre, pour le médecin (lot M2, tâche 4) : une croix rouge sur fond blanc, avec le nom
 * et la distance (et le temps qui lui reste), à l'endroit où le blessé se trouve s'il est dans le champ, sinon au bord de
 * l'écran dans sa direction avec une flèche, à la manière d'une mini-carte (Q3). La position vient des matrices du dernier
 * rendu du monde ({@link DownedMarkersClient#clip}) ; le placement est dans {@link MarkerProjection}.
 */
public final class DownedMarkersOverlay {

    static final String KEY_DISTANCE = "overlay.oneforallsurvival.downed_marker.distance";
    static final String KEY_DISTANCE_TIME = "overlay.oneforallsurvival.downed_marker.distance_time";
    /** Le repère se pose au-dessus de la tête d'un joueur couché (un demi-bloc). */
    static final double LIFT = 1.1;
    /** Marge entre l'icône et le bord de l'écran : de quoi loger la flèche et le texte. */
    static final int MARGIN = 26;
    static final int ICON = 13;
    private static final int ARROW_LENGTH = 7;
    private static final int GAP = 2;

    private DownedMarkersOverlay() {}

    @Mod.EventBusSubscriber(modid = OneForAllSurvival.MODID, bus = Mod.EventBusSubscriber.Bus.MOD, value = Dist.CLIENT)
    public static final class MarkersModBus {
        private MarkersModBus() {}

        @SubscribeEvent
        public static void onRegisterMarkers(RegisterGuiOverlaysEvent event) {
            event.registerAboveAll("downed_markers", DownedMarkersOverlay::render);
        }
    }

    static void render(ForgeGui gui, GuiGraphics g, float partialTick, int width, int height) {
        Minecraft mc = Minecraft.getInstance();
        LocalPlayer player = mc.player;
        List<Marker> markers = DownedMarkersClient.markers();
        if (player == null || mc.options.hideGui || markers.isEmpty()) {
            return;
        }
        Vec3 eye = player.getEyePosition(partialTick);
        Font font = mc.font;
        for (Marker m : markers) {
            Vector4f clip = DownedMarkersClient.clip(m.x(), m.y() + LIFT, m.z());
            if (clip == null) {
                return;
            }
            Placement at = MarkerProjection.place(clip.x(), clip.y(), clip.w(), width, height, MARGIN);
            int blocks = (int) Math.round(eye.distanceTo(new Vec3(m.x(), m.y(), m.z())));
            draw(g, font, m, at, blocks, width, height);
        }
    }

    private static void draw(GuiGraphics g, Font font, Marker m, Placement at, int blocks, int width, int height) {
        int half = ICON / 2;
        int x = at.x() - half;
        int y = at.y() - half;
        cross(g, x, y);
        if (!at.onScreen()) {
            arrow(g, at, half);
        }
        String line1 = m.name();
        String line2 = Component.translatable(m.secondsLeft() > 0 ? KEY_DISTANCE_TIME : KEY_DISTANCE, blocks,
                DownedOverlayLayout.formatTime(m.secondsLeft() * 20)).getString();
        int w = Math.max(font.width(line1), font.width(line2));
        int tx = Math.max(2, Math.min(width - w - 2, at.x() - w / 2));
        // Le texte va du côté de l'écran où il y a de la place : sous l'icône dans la moitié haute, au-dessus sinon.
        boolean below = at.y() < height / 2;
        int ty = below ? y + ICON + GAP : y - GAP - 2 * font.lineHeight;
        ty = Math.max(2, Math.min(height - 2 * font.lineHeight - 2, ty));
        g.drawString(font, line1, tx + (w - font.width(line1)) / 2, ty, DownedOverlay.WHITE, true);
        g.drawString(font, line2, tx + (w - font.width(line2)) / 2, ty + font.lineHeight, DownedOverlay.AQUA, true);
    }

    /** Une croix rouge sur fond blanc, cernée de sombre pour se lire sur n'importe quel fond. */
    private static void cross(GuiGraphics g, int x, int y) {
        int s = ICON;
        g.fill(x - 1, y - 1, x + s + 1, y + s + 1, 0xE0141A18);
        g.fill(x, y, x + s, y + s, DownedOverlay.CROSS_BACK);
        int arm = 3;
        int c = (s - arm) / 2;
        g.fill(x + c, y + 2, x + c + arm, y + s - 2, DownedOverlay.CROSS);
        g.fill(x + 2, y + c, x + s - 2, y + c + arm, DownedOverlay.CROSS);
    }

    /** Une pointe rouge au bord de l'icône, tournée vers le blessé ({@code angle} : 0 = droite, vers le bas positif). */
    private static void arrow(GuiGraphics g, Placement at, int half) {
        g.pose().pushPose();
        g.pose().translate(at.x(), at.y(), 0);
        g.pose().mulPose(Axis.ZP.rotation((float) at.angle()));
        int start = half + 2;
        for (int i = 0; i < ARROW_LENGTH; i++) {
            int h = ARROW_LENGTH - 1 - i;
            g.fill(start + i, -h - 1, start + i + 1, h + 2, 0xE0141A18);
        }
        for (int i = 0; i < ARROW_LENGTH - 1; i++) {
            int h = ARROW_LENGTH - 2 - i;
            g.fill(start + i + 1, -h, start + i + 2, h + 1, DownedOverlay.CROSS);
        }
        g.pose().popPose();
    }
}
