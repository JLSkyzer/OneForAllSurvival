package dev.oneforallsurvival.medical.client;

import com.mojang.math.Axis;
import dev.oneforallsurvival.OneForAllSurvival;
import dev.oneforallsurvival.medical.DownedMarkersPacket.Marker;
import dev.oneforallsurvival.medical.client.MarkerProjection.Placement;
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
    /**
     * Marge du bas pour le centre de l'icône : au-dessus de la barre d'objets (22), de la faim et des cœurs (jusqu'à
     * 59 px du bas), de quoi laisser l'icône et son texte, posé au-dessus d'elle, hors de ces barres (revue du 09/12).
     */
    static final int BOTTOM_MARGIN = 72;
    /** Bas de la zone où les boîtes s'écartent : la barre d'objets, les cœurs et la faim restent libres. */
    static final int HUD_BOTTOM = 62;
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
        List<Item> items = new ArrayList<>();
        for (Marker m : markers) {
            Vector4f clip = DownedMarkersClient.clip(m.x(), m.y() + LIFT, m.z());
            if (clip == null) {
                return;
            }
            Placement at = MarkerProjection.place(clip.x(), clip.y(), clip.w(), width, height, MARGIN, BOTTOM_MARGIN);
            int blocks = (int) Math.round(eye.distanceTo(new Vec3(m.x(), m.y(), m.z())));
            String line1 = m.name();
            String line2 = Component.translatable(m.secondsLeft() > 0 ? KEY_DISTANCE_TIME : KEY_DISTANCE, blocks,
                    DownedOverlayLayout.formatTime(m.secondsLeft() * 20)).getString();
            items.add(new Item(at, blocks, line1, line2, Math.max(font.width(line1), font.width(line2))));
        }
        // Les plus proches d'abord, et pas plus que l'écran n'en porte ; puis les boîtes qui se chevauchent s'écartent.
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

    /** Un repère à dessiner : où, à quelle distance, ses deux lignes de texte et leur largeur. */
    private record Item(Placement at, int blocks, String line1, String line2, int textW) {}

    /** La boîte de l'icône et de son texte, là où {@link #draw} les mettra. */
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

    /** Le texte va du côté de l'écran où il y a de la place : sous l'icône dans la moitié haute, au-dessus sinon. */
    private static int textY(Item it, Font font, int height) {
        int half = ICON / 2;
        boolean below = it.at().y() < height / 2;
        int ty = below ? it.at().y() - half + ICON + GAP : it.at().y() - half - GAP - 2 * font.lineHeight;
        return Math.max(2, Math.min(height - 2 * font.lineHeight - 2, ty));
    }

    private static void draw(GuiGraphics g, Font font, Item it, int dx, int dy, int width, int height) {
        int half = ICON / 2;
        Placement at = it.at();
        int x = at.x() + dx - half;
        int y = at.y() + dy - half;
        cross(g, x, y);
        if (!at.onScreen()) {
            arrow(g, new Placement(false, at.x() + dx, at.y() + dy, at.angle()), half);
        }
        int w = it.textW();
        int tx = textX(it, width) + dx;
        int ty = textY(it, font, height) + dy;
        g.drawString(font, it.line1(), tx + (w - font.width(it.line1())) / 2, ty, DownedOverlay.WHITE, true);
        g.drawString(font, it.line2(), tx + (w - font.width(it.line2())) / 2, ty + font.lineHeight, DownedOverlay.AQUA,
                true);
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
