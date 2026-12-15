package dev.oneforallsurvival.police.alert.client;

import com.mojang.math.Axis;
import dev.oneforallsurvival.OneForAllSurvival;
import dev.oneforallsurvival.medical.client.DownedMarkersClient;
import dev.oneforallsurvival.medical.client.MarkerProjection;
import dev.oneforallsurvival.medical.client.MarkerProjection.Placement;
import dev.oneforallsurvival.medical.client.MarkerSpacing;
import dev.oneforallsurvival.police.alert.AlertMarkersPacket.Marker;
import java.util.ArrayList;
import java.util.Comparator;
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
 * Le repère à l'écran d'une alerte (lot P5, tâche 1), dans le style de celui du joueur à terre : une pastille de la couleur
 * du type avec un point d'exclamation, le nom (l'appelant, ou le transmetteur) et « Sifflet · 42 m » dessous, à l'endroit où
 * se trouve l'alerte si elle est dans le champ, sinon au bord de l'écran dans sa direction avec une flèche.
 */
public final class AlertMarkersOverlay {

    static final String KEY_LINE = "overlay.oneforallsurvival.alert.";
    static final int MARGIN = 26;
    static final int BOTTOM_MARGIN = 72;
    static final int HUD_BOTTOM = 62;
    static final int ICON = 13;
    static final double LIFT = 1.6;
    private static final int ARROW_LENGTH = 7;
    private static final int GAP = 2;
    private static final int WHITE = 0xFFF2F6F4;
    private static final int DARK = 0xE0141A18;

    private AlertMarkersOverlay() {}

    @Mod.EventBusSubscriber(modid = OneForAllSurvival.MODID, bus = Mod.EventBusSubscriber.Bus.MOD, value = Dist.CLIENT)
    public static final class ModBus {
        private ModBus() {}

        @SubscribeEvent
        public static void onRegister(RegisterGuiOverlaysEvent event) {
            event.registerAboveAll("alert_markers", AlertMarkersOverlay::render);
        }
    }

    static void render(ForgeGui gui, GuiGraphics g, float partialTick, int width, int height) {
        Minecraft mc = Minecraft.getInstance();
        LocalPlayer player = mc.player;
        List<Marker> markers = AlertMarkersClient.markers();
        if (player == null || mc.options.hideGui || markers.isEmpty()) {
            return;
        }
        Vec3 eye = player.getEyePosition(partialTick);
        Font font = mc.font;
        List<Item> items = new ArrayList<>();
        for (Marker m : markers) {
            Vector4f clip = DownedMarkersClient.clip(m.x(), m.y() + LIFT, m.z());
            if (clip == null) {
                return;
            }
            Placement at = MarkerProjection.place(clip.x(), clip.y(), clip.w(), width, height, MARGIN, BOTTOM_MARGIN);
            int blocks = (int) Math.round(eye.distanceTo(new Vec3(m.x(), m.y(), m.z())));
            String line1 = m.label();
            String line2 = Component.translatable(KEY_LINE + m.kind().key(), blocks).getString();
            items.add(new Item(at, blocks, line1, line2, Math.max(font.width(line1), font.width(line2)),
                    AlertMarkersClient.color(m.kind())));
        }
        items.sort(Comparator.comparingInt(Item::blocks));
        if (items.size() > MarkerSpacing.MAX_DRAWN) {
            items = new ArrayList<>(items.subList(0, MarkerSpacing.MAX_DRAWN));
        }
        List<MarkerSpacing.Box> boxes = new ArrayList<>();
        for (Item it : items) {
            boxes.add(box(it, font, width, height));
        }
        MarkerSpacing.separate(boxes, 2, 2, width - 2, height - HUD_BOTTOM);
        for (int i = 0; i < items.size(); i++) {
            draw(g, font, items.get(i), boxes.get(i).dx(), boxes.get(i).dy(), width, height);
        }
    }

    private record Item(Placement at, int blocks, String line1, String line2, int textW, float[] color) {}

    private static MarkerSpacing.Box box(Item it, Font font, int width, int height) {
        int half = ICON / 2;
        int left = Math.min(it.at().x() - half - 1, textX(it, width));
        int right = Math.max(it.at().x() - half + ICON + 1, textX(it, width) + it.textW());
        int iconTop = it.at().y() - half - 1;
        int iconBottom = it.at().y() - half + ICON + 1;
        int ty = textY(it, font, height);
        return new MarkerSpacing.Box(left, Math.min(iconTop, ty), right - left,
                Math.max(iconBottom, ty + 2 * font.lineHeight) - Math.min(iconTop, ty));
    }

    private static int textX(Item it, int width) {
        return Math.max(2, Math.min(width - it.textW() - 2, it.at().x() - it.textW() / 2));
    }

    private static int textY(Item it, Font font, int height) {
        int half = ICON / 2;
        boolean below = it.at().y() < height / 2;
        int ty = below ? it.at().y() - half + ICON + GAP : it.at().y() - half - GAP - 2 * font.lineHeight;
        return Math.max(2, Math.min(height - 2 * font.lineHeight - 2, ty));
    }

    private static int argb(float[] c, float factor) {
        int r = Math.min(255, (int) (c[0] * 255 * factor));
        int gr = Math.min(255, (int) (c[1] * 255 * factor));
        int b = Math.min(255, (int) (c[2] * 255 * factor));
        return 0xFF000000 | (r << 16) | (gr << 8) | b;
    }

    private static void draw(GuiGraphics g, Font font, Item it, int dx, int dy, int width, int height) {
        int half = ICON / 2;
        Placement at = it.at();
        int x = at.x() + dx - half;
        int y = at.y() + dy - half;
        badge(g, x, y, it.color());
        if (!at.onScreen()) {
            arrow(g, new Placement(false, at.x() + dx, at.y() + dy, at.angle()), half, it.color());
        }
        int w = it.textW();
        int tx = textX(it, width) + dx;
        int ty = textY(it, font, height) + dy;
        g.drawString(font, it.line1(), tx + (w - font.width(it.line1())) / 2, ty, WHITE, true);
        g.drawString(font, it.line2(), tx + (w - font.width(it.line2())) / 2, ty + font.lineHeight,
                argb(it.color(), 1.0f), true);
    }

    /** Une pastille de la couleur du type, cernée de sombre, avec un point d'exclamation blanc. */
    private static void badge(GuiGraphics g, int x, int y, float[] color) {
        int s = ICON;
        g.fill(x - 1, y - 1, x + s + 1, y + s + 1, DARK);
        g.fill(x, y, x + s, y + s, argb(color, 0.95f));
        int c = (s - 3) / 2;
        g.fill(x + c, y + 2, x + c + 3, y + s - 5, WHITE);
        g.fill(x + c, y + s - 4, x + c + 3, y + s - 2, WHITE);
    }

    private static void arrow(GuiGraphics g, Placement at, int half, float[] color) {
        g.pose().pushPose();
        g.pose().translate(at.x(), at.y(), 0);
        g.pose().mulPose(Axis.ZP.rotation((float) at.angle()));
        int start = half + 2;
        for (int i = 0; i < ARROW_LENGTH; i++) {
            int h = ARROW_LENGTH - 1 - i;
            g.fill(start + i, -h - 1, start + i + 1, h + 2, DARK);
        }
        for (int i = 0; i < ARROW_LENGTH - 1; i++) {
            int h = ARROW_LENGTH - 2 - i;
            g.fill(start + i + 1, -h, start + i + 2, h + 1, argb(color, 1.0f));
        }
        g.pose().popPose();
    }
}
