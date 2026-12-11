package dev.oneforallsurvival.townhall.client;

import dev.oneforallsurvival.bench.client.BenchTheme;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;

/** Les deux dessins communs aux écrans du bureau : un texte qui tient, un bouton dont le libellé tient. */
final class DeskDraw {

    /** L'épaisseur du cadre de bois autour de la plaque de l'écran. */
    static final int RIM = 3;

    private DeskDraw() {}

    /** Le chant de bois du bureau autour de l'écran, ses coins de laiton : on est au bureau du maire. */
    static void deskRim(GuiGraphics g, int x, int y, int w, int h) {
        g.fill(x - RIM, y - RIM, x + w + RIM, y + h + RIM, 0xFF2E1D10);
        g.fill(x - RIM + 1, y - RIM + 1, x + w + RIM - 1, y + h + RIM - 1, 0xFF7C5430);
        g.fill(x - 1, y - 1, x + w + 1, y + h + 1, 0xFF4A3019);
        for (int cx : new int[] {x - RIM, x + w + RIM - 7}) {
            for (int cy : new int[] {y - RIM, y + h + RIM - 7}) {
                g.fill(cx, cy, cx + 7, cy + 7, BenchTheme.BRASS_DARK);
                g.fill(cx + 1, cy + 1, cx + 6, cy + 6, BenchTheme.BRASS);
            }
        }
    }

    /** Vrai si {@link #fitted} montre ce texte en entier dans {@code room} pixels. */
    static boolean fits(Font font, Component text, int room) {
        return font.width(text) * 0.75F <= room;
    }

    /** Une ligne rétrécie jusqu'à 0,75 pour tenir dans {@code room} pixels, coupée par « … » au-delà. */
    static void fitted(GuiGraphics g, Font font, Component text, int x, int y, int room, int color) {
        fitted(g, font, text.getString(), x, y, room, color);
    }

    static void fitted(GuiGraphics g, Font font, String text, int x, int y, int room, int color) {
        float scale = Math.min(1.0F, Math.max(0.75F, room / (float) Math.max(1, font.width(text))));
        String shown = BenchTheme.ellipsize(font, text, (int) (room / scale));
        g.pose().pushPose();
        g.pose().translate(x, y + (1.0F - scale) * 4.0F, 0);
        g.pose().scale(scale, scale, 1.0F);
        g.drawString(font, shown, 0, 0, color, false);
        g.pose().popPose();
    }

    static void button(GuiGraphics g, Font font, DeskLayout.Box box, Component label, boolean hover, boolean enabled,
            boolean primary) {
        BenchTheme.button(g, font, box.x(), box.y(), box.w(), box.h(), "", hover, enabled, primary);
        int color = !enabled ? BenchTheme.TEXT_DISABLED : primary ? BenchTheme.TEXT_ON_BRASS
                : hover ? BenchTheme.BRASS_LIGHT : BenchTheme.TEXT;
        int room = box.w() - 4;
        String text = label.getString();
        float scale = Math.min(1.0F, Math.max(0.75F, room / (float) Math.max(1, font.width(text))));
        String shown = BenchTheme.ellipsize(font, text, (int) (room / scale));
        g.pose().pushPose();
        g.pose().translate(box.x() + (box.w() - font.width(shown) * scale) / 2.0F,
                box.y() + (box.h() - 8 * scale) / 2.0F + scale, 0);
        g.pose().scale(scale, scale, 1.0F);
        g.drawString(font, shown, 0, 0, color, false);
        g.pose().popPose();
    }
}
