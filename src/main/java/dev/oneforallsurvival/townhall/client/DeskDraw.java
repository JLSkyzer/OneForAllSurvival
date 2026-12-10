package dev.oneforallsurvival.townhall.client;

import dev.oneforallsurvival.bench.client.BenchTheme;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;

/** Les deux dessins communs aux écrans du bureau : un texte qui tient, un bouton dont le libellé tient. */
final class DeskDraw {

    private DeskDraw() {}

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
