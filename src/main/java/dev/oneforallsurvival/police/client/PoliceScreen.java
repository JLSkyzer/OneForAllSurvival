package dev.oneforallsurvival.police.client;

import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

/** Le fond et les traits communs aux écrans du policier : bleu nuit, gris acier, bande jaune. */
abstract class PoliceScreen extends Screen {

    static final int OUTLINE = 0xFF05070D;
    static final int PANEL = 0xF6142038;
    static final int BAND = 0xFF0A1022;
    static final int STEEL = 0xFF6F7B91;
    static final int SLOT = 0xFF2B3650;
    static final int HOVER = 0xFF3C4B70;
    static final int WHITE = 0xFFF2F4F8;
    static final int DIM = 0xFFC4CCDC;
    static final int ACCENT = 0xFFF2C53D;

    PoliceScreen(Component title) {
        super(title);
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }

    /** Le panneau, son cadre d'acier et sa bande de titre jaune et nuit. */
    void panel(GuiGraphics g, PoliceLayout.Box p, PoliceLayout.Box title) {
        g.fill(p.x() - 2, p.y() - 2, p.x() + p.w() + 2, p.y() + p.h() + 2, OUTLINE);
        g.fill(p.x() - 1, p.y() - 1, p.x() + p.w() + 1, p.y() + p.h() + 1, STEEL);
        g.fill(p.x(), p.y(), p.x() + p.w(), p.y() + p.h(), PANEL);
        g.fill(p.x(), p.y(), p.x() + p.w(), title.y() + title.h() + 3, BAND);
        for (int x = p.x(); x < p.x() + p.w(); x += 8) {
            g.fill(x, title.y() + title.h() + 3, Math.min(x + 4, p.x() + p.w()), title.y() + title.h() + 5, ACCENT);
        }
        g.drawCenteredString(font, getTitle(), title.x() + title.w() / 2, title.y(), ACCENT);
    }

    /** Une ligne cliquable. */
    void row(GuiGraphics g, PoliceLayout.Box b, boolean hovered, boolean selected) {
        g.fill(b.x(), b.y(), b.x() + b.w(), b.y() + b.h(), selected ? ACCENT : STEEL);
        g.fill(b.x() + 1, b.y() + 1, b.x() + b.w() - 1, b.y() + b.h() - 1, hovered || selected ? HOVER : SLOT);
    }
}
