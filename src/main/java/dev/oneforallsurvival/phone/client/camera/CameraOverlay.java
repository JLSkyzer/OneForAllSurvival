package dev.oneforallsurvival.phone.client.camera;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;

/**
 * Ce que le viseur dessine par-dessus le monde (lot T4, tâche 5) : le cadre de la photo (toute la fenêtre : la photo prend la
 * résolution de l'écran, sans recadrage, donc ce qui est à l'écran est ce qui part), ses quatre coins, un petit réticule, le
 * déclencheur, le mode (photo ou selfie), l'aide et la ligne d'état. Dessiné au niveau de l'interface : il n'est
 * jamais dans l'image, qui est lue avant (tâche 0, F2).
 */
final class CameraOverlay {

    private static final String KEY = "screen.oneforallsurvival.phone.camera.";
    private static final int WHITE = 0xFFFFFFFF;
    private static final int SOFT = 0xCCFFFFFF;
    private static final int RED = 0xFFFF4B4B;
    /** Le cadre : toute la fenêtre. */
    private record Rect(int x, int y, int width, int height) {}

    private CameraOverlay() {}

    /**
     * @param flash 0 à 1 : la lueur du déclencheur, qui s'éteint
     * @param note la ligne d'état (« Photo enregistrée »…), ou vide
     * @param noteAlert la ligne d'état est un refus (rouge)
     */
    static void render(GuiGraphics g, boolean selfie, boolean busy, float flash, String note, boolean noteAlert) {
        Minecraft mc = Minecraft.getInstance();
        Font font = mc.font;
        int w = g.guiWidth();
        int h = g.guiHeight();
        if (w <= 0 || h <= 0) {
            return;
        }
        Rect c = new Rect(0, 0, w, h);
        int inset = Math.max(4, c.height() / 24);
        int len = Math.max(10, c.height() / 12);
        int x0 = c.x() + inset;
        int y0 = c.y() + inset;
        int x1 = c.x() + c.width() - inset;
        int y1 = c.y() + c.height() - inset;
        corner(g, x0, y0, len, 1, 1);
        corner(g, x1, y0, len, -1, 1);
        corner(g, x0, y1, len, 1, -1);
        corner(g, x1, y1, len, -1, -1);
        int cx = c.x() + c.width() / 2;
        int cy = c.y() + c.height() / 2;
        int arm = Math.max(3, len / 3);
        g.fill(cx - arm, cy, cx + arm + 1, cy + 1, SOFT);
        g.fill(cx, cy - arm, cx + 1, cy + arm + 1, SOFT);

        // Le mode, en haut à gauche du cadre, avec le point rouge de l'enregistrement.
        Component mode = Component.translatable(KEY + "mode." + (selfie ? "selfie" : "photo"));
        int ty = y0 + 3;
        g.fill(x0 + 3, ty + 1, x0 + 8, ty + 6, RED);
        g.drawString(font, mode, x0 + 13, ty, WHITE, true);

        // Le déclencheur, en bas au centre : un anneau et un disque (grisé pendant que la photo part).
        int r = Math.max(7, c.height() / 22);
        int sy = y1 - r - 2 - (font.lineHeight + 4);
        disc(g, cx, sy, r, WHITE);
        disc(g, cx, sy, r - 2, 0xFF1B1B1F);
        disc(g, cx, sy, r - 4, busy ? 0xFF8A8A92 : WHITE);

        // L'aide, puis la ligne d'état au-dessus du déclencheur.
        Component hint = Component.translatable(KEY + "hint");
        g.drawCenteredString(font, hint, cx, y1 - font.lineHeight, SOFT);
        if (!note.isEmpty()) {
            g.drawCenteredString(font, note, cx, sy - r - font.lineHeight - 4, noteAlert ? RED : WHITE);
        }
        if (flash > 0f) {
            int alpha = Math.min(255, Math.round(flash * 235f));
            g.fill(0, 0, w, h, (alpha << 24) | 0xFFFFFF);
        }
    }

    private static void corner(GuiGraphics g, int x, int y, int len, int dx, int dy) {
        int t = 2;
        g.fill(Math.min(x, x + dx * len), Math.min(y, y + dy * t), Math.max(x, x + dx * len), Math.max(y, y + dy * t),
                WHITE);
        g.fill(Math.min(x, x + dx * t), Math.min(y, y + dy * len), Math.max(x, x + dx * t), Math.max(y, y + dy * len),
                WHITE);
    }

    /** Un disque plein par bandes horizontales (une image de petite taille : quelques dizaines de rectangles). */
    private static void disc(GuiGraphics g, int cx, int cy, int r, int color) {
        for (int dy = -r; dy <= r; dy++) {
            int half = (int) Math.round(Math.sqrt((double) r * r - (double) dy * dy));
            g.fill(cx - half, cy + dy, cx + half + 1, cy + dy + 1, color);
        }
    }
}
