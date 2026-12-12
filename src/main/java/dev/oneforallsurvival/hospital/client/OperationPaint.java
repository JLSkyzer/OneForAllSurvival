package dev.oneforallsurvival.hospital.client;

import dev.oneforallsurvival.medical.client.CareScreen;
import dev.oneforallsurvival.medical.client.CareScreenLayout.Box;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;

/** Le dessin commun des écrans de l'opération : traduction, lignes, croix rouge et cases à cocher. */
final class OperationPaint {

    private static final int GOOD = 0xFF1A6332;
    private static final int BAD = 0xFFB03A2E;
    private static final int WARN = 0xFF9A5B13;
    private static final int CROSS = 0xFFC8362E;

    private OperationPaint() {}

    static String tr(String key, Object... args) {
        return Component.translatable(key, args).getString();
    }

    private static int color(OperationLayout.Role role) {
        return switch (role) {
            case TITLE, NEXT -> CareScreen.BLUE;
            case TEXT -> CareScreen.TEXT;
            case DIM -> CareScreen.TEXT_DIM;
            case GOOD -> GOOD;
            case BAD -> BAD;
            case WARN -> WARN;
        };
    }

    static void line(GuiGraphics g, Font font, OperationLayout.Line line) {
        g.drawString(font, line.text(), line.x(), line.y(), color(line.role()), false);
    }

    /** La croix rouge sur fond blanc, 10 x 10 pixels. */
    static void cross(GuiGraphics g, int x, int y) {
        g.fill(x, y, x + 10, y + 10, 0xFFFFFFFF);
        g.fill(x + 4, y + 1, x + 6, y + 9, CROSS);
        g.fill(x + 1, y + 4, x + 9, y + 6, CROSS);
    }

    /** Une case : cochée en vert, ouverte en bleu avec un point pour l'étape attendue, vide pour le reste. */
    static void check(GuiGraphics g, Box b, OperationLayout.Mark mark) {
        int frame = mark == OperationLayout.Mark.DONE ? GOOD
                : mark == OperationLayout.Mark.CURRENT ? CareScreen.BLUE : CareScreen.AQUA_DARK;
        g.fill(b.x(), b.y(), b.x() + b.w(), b.y() + b.h(), frame);
        g.fill(b.x() + 1, b.y() + 1, b.x() + b.w() - 1, b.y() + b.h() - 1,
                mark == OperationLayout.Mark.DONE ? GOOD : 0xFFFFFFFF);
        if (mark == OperationLayout.Mark.DONE) {
            int[][] tick = {{2, 5}, {3, 6}, {4, 7}, {5, 6}, {6, 5}, {7, 4}, {8, 3}};
            for (int[] p : tick) {
                g.fill(b.x() + p[0] - 1, b.y() + p[1] - 1, b.x() + p[0], b.y() + p[1] + 1, 0xFFFFFFFF);
            }
        } else if (mark == OperationLayout.Mark.CURRENT) {
            g.fill(b.x() + 3, b.y() + 3, b.x() + b.w() - 3, b.y() + b.h() - 3, CareScreen.BLUE);
        }
    }
}
