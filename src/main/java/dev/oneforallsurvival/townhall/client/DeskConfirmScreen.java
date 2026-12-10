package dev.oneforallsurvival.townhall.client;

import dev.oneforallsurvival.bench.client.BenchTheme;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import net.minecraft.util.FormattedCharSequence;

/**
 * La confirmation des décisions lourdes du bureau (verser à un joueur, monter un taux, supprimer un fournisseur ou un
 * opérateur) : ce qui va se faire, en clair, puis « Confirmer » ou « Annuler ».
 */
public final class DeskConfirmScreen extends DeskDialog {

    private static final int LINE = 10;
    private static final int MAX_LINES = 14;

    private final List<Component> body;
    private final Runnable onConfirm;
    private final List<FormattedCharSequence> lines = new ArrayList<>();

    DeskConfirmScreen(TownHallScreen parent, Component title, List<Component> body, Runnable onConfirm) {
        super(parent, title);
        this.body = body;
        this.onConfirm = onConfirm;
    }

    @Override
    protected void init() {
        lines.clear();
        for (Component part : body) {
            lines.addAll(font.split(part, PANEL_W - 2 * PAD));
        }
        place(26 + Math.min(lines.size(), MAX_LINES) * LINE + 8 + 16 + PAD);
    }

    @Override
    protected boolean valid() {
        return true;
    }

    @Override
    protected void accept() {
        if (minecraft != null) {
            minecraft.setScreen(parent);
        }
        onConfirm.run();
    }

    @Override
    protected void renderBody(GuiGraphics g, int mx, int my) {
        for (int i = 0; i < Math.min(lines.size(), MAX_LINES); i++) {
            g.drawString(font, lines.get(i), left + PAD, top + 25 + i * LINE, BenchTheme.TEXT, false);
        }
    }
}
