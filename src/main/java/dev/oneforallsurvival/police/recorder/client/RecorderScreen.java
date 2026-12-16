package dev.oneforallsurvival.police.recorder.client;

import dev.oneforallsurvival.bench.BenchNetwork;
import dev.oneforallsurvival.identity.NameVisibility;
import dev.oneforallsurvival.police.recorder.RecorderLog.Kind;
import dev.oneforallsurvival.police.recorder.RecorderOpenPacket;
import dev.oneforallsurvival.police.recorder.RecorderOpenPacket.Line;
import dev.oneforallsurvival.police.recorder.RecorderRules.Zone;
import dev.oneforallsurvival.police.recorder.RecorderSetPacket;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

/**
 * L'écran de lecture d'un enregistreur de passage (lot P5, tâche 6) : l'état de la machine, la zone surveillée (réglable
 * par le propriétaire et l'équipe), puis le registre, la ligne la plus récente en haut. Un trou apparaît en rouge, « Aucun
 * relevé de… à… » ; un joueur masqué est « Inconnu masqué », sans nom. Dessiné au pixel près (tôle bleu nuit, bande jaune
 * et noire de la scène de crime) : aucune texture à charger.
 */
public final class RecorderScreen extends Screen {

    static final String KEY = "screen.oneforallsurvival.recorder.";
    private static final int W = 248;
    private static final int H = 206;
    private static final int LIST_TOP = 98;
    private static final int ROW = 11;
    private static final int ROWS = 9;

    private static final int PANEL = 0xF0141C28;
    private static final int PANEL_EDGE = 0xFF5C6876;
    private static final int HEADER = 0xFF2A3544;
    private static final int WHITE = 0xFFF2F6F4;
    private static final int GREY = 0xFFA6B0BA;
    private static final int GREEN = 0xFF58D670;
    private static final int RED = 0xFFE05A4E;
    private static final int GAP_BACK = 0x66802A24;
    private static final int YELLOW = 0xFFE8BE28;
    private static final int BLACK = 0xFF22201E;

    private RecorderOpenPacket data;
    private int scroll;
    private int left;
    private int top;

    private RecorderScreen(RecorderOpenPacket data) {
        super(Component.translatable(KEY + "title"));
        this.data = data;
    }

    /** Ouvre l'écran, ou met à jour celui qui est déjà ouvert sur le même enregistreur. */
    public static void open(RecorderOpenPacket packet) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.screen instanceof RecorderScreen current && current.data.pos().equals(packet.pos())) {
            current.data = packet;
            current.clampScroll();
            current.rebuild();
            return;
        }
        mc.setScreen(new RecorderScreen(packet));
    }

    @Override
    protected void init() {
        left = (width - W) / 2;
        top = (height - H) / 2;
        rebuild();
    }

    private void rebuild() {
        clearWidgets();
        if (!data.canConfigure()) {
            return;
        }
        Zone z = data.zone();
        Zone max = data.max();
        axis(0, z.x(), max.x());
        axis(1, z.y(), max.y());
        axis(2, z.z(), max.z());
    }

    /** Deux boutons « - » et « + » pour une des trois tailles de la zone. */
    private void axis(int axis, int value, int max) {
        int y = top + 56 + axis * 14;
        int base = left + W - 44;
        Button minus = Button.builder(Component.literal("-"), b -> change(axis, value - 1))
                .bounds(base, y, 14, 12).build();
        Button plus = Button.builder(Component.literal("+"), b -> change(axis, value + 1))
                .bounds(base + 18, y, 14, 12).build();
        minus.active = value > 1;
        plus.active = value < max;
        addRenderableWidget(minus);
        addRenderableWidget(plus);
    }

    private void change(int axis, int value) {
        Zone z = data.zone();
        int x = axis == 0 ? value : z.x();
        int y = axis == 1 ? value : z.y();
        int zz = axis == 2 ? value : z.z();
        BenchNetwork.CHANNEL.sendToServer(new RecorderSetPacket(data.pos(), x, y, zz));
    }

    private void clampScroll() {
        scroll = Math.max(0, Math.min(scroll, Math.max(0, data.lines().size() - ROWS)));
    }

    @Override
    public boolean mouseScrolled(double mouseX, double mouseY, double delta) {
        scroll -= (int) Math.signum(delta);
        clampScroll();
        return true;
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }

    @Override
    public void render(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
        renderBackground(g);
        g.fill(left - 1, top - 1, left + W + 1, top + H + 1, PANEL_EDGE);
        g.fill(left, top, left + W, top + H, PANEL);
        stripe(g, left, top, W);
        g.fill(left, top + 4, left + W, top + 22, HEADER);
        g.drawString(font, title, left + 8, top + 9, WHITE, false);

        g.drawString(font, Component.translatable(KEY + "owner", data.ownerName().isEmpty()
                ? Component.translatable(KEY + "no_owner").getString() : data.ownerName()), left + 8, top + 28, GREY, false);
        Component state = Component.translatable(KEY + "state." + stateKey());
        g.drawString(font, Component.translatable(KEY + "state", state), left + 8, top + 40, stateColor(), false);

        Zone z = data.zone();
        Zone max = data.max();
        g.drawString(font, Component.translatable(KEY + "zone", z.x(), z.y(), z.z()), left + 8, top + 58, WHITE, false);
        g.drawString(font, Component.translatable(KEY + "zone_max", max.x(), max.y(), max.z()), left + 8, top + 72,
                GREY, false);
        if (data.canConfigure()) {
            g.drawString(font, Component.translatable(KEY + "axes"), left + 8, top + 84, GREY, false);
        } else {
            g.drawString(font, Component.translatable(KEY + "read_only"), left + 8, top + 84, GREY, false);
        }

        g.fill(left + 6, top + LIST_TOP - 3, left + W - 6, top + LIST_TOP + ROWS * ROW + 1, 0xFF0C121A);
        List<Line> lines = data.lines();
        if (lines.isEmpty()) {
            g.drawString(font, Component.translatable(KEY + "empty"), left + 10, top + LIST_TOP, GREY, false);
        }
        for (int i = 0; i < ROWS && scroll + i < lines.size(); i++) {
            Line line = lines.get(scroll + i);
            int y = top + LIST_TOP + i * ROW;
            if (line.kind() == Kind.GAP) {
                g.fill(left + 7, y - 1, left + W - 7, y + ROW - 2, GAP_BACK);
                drawFitted(g, Component.translatable(KEY + "gap", line.from(), line.to()), left + 10, y, RED, W - 20);
            } else if (line.masked()) {
                g.drawString(font, Component.literal(line.from() + "  ").append(NameVisibility.maskedName()
                        .copy().withStyle(net.minecraft.ChatFormatting.ITALIC)), left + 10, y, GREY, false);
            } else {
                g.drawString(font, line.from() + "  " + line.name(), left + 10, y, WHITE, false);
            }
        }
        if (lines.size() > ROWS) {
            g.drawString(font, Component.translatable(KEY + "scroll", scroll + 1, Math.min(lines.size(), scroll + ROWS),
                    lines.size()), left + 8, top + H - 14, GREY, false);
        }
        super.render(g, mouseX, mouseY, partialTick);
    }

    /** Écrit le texte, réduit s'il dépasse la largeur donnée (les dates complètes d'un trou débordaient du panneau). */
    private void drawFitted(GuiGraphics g, Component text, int x, int y, int color, int maxWidth) {
        int w = font.width(text);
        if (w <= maxWidth) {
            g.drawString(font, text, x, y, color, false);
            return;
        }
        float scale = (float) maxWidth / w;
        g.pose().pushPose();
        g.pose().translate(x, y + (1 - scale) * font.lineHeight / 2f, 0);
        g.pose().scale(scale, scale, 1f);
        g.drawString(font, text, 0, 0, color, false);
        g.pose().popPose();
    }

    private String stateKey() {
        return switch (data.state()) {
            case 1 -> "running";
            case 2 -> "no_power";
            case 3 -> "fault";
            default -> "stopped";
        };
    }

    private int stateColor() {
        return data.state() == 1 ? GREEN : RED;
    }

    /** La bande jaune et noire de la scène de crime, en haut du panneau. */
    private static void stripe(GuiGraphics g, int x, int y, int width) {
        for (int i = 0; i < width; i += 4) {
            g.fill(x + i, y, Math.min(x + width, x + i + 4), y + 4, (i / 4) % 2 == 0 ? YELLOW : BLACK);
        }
    }
}
