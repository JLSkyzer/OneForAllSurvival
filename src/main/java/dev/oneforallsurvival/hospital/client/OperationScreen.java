package dev.oneforallsurvival.hospital.client;

import com.mojang.blaze3d.systems.RenderSystem;
import dev.oneforallsurvival.hospital.surgery.OperationPackets;
import dev.oneforallsurvival.medical.client.CareScreen;
import dev.oneforallsurvival.medical.client.CareScreenLayout.Box;
import java.util.List;
import javax.annotation.Nullable;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

/**
 * La fiche de l'opération (lot M5, tâche 10), chez le médecin seulement (Q1) : le mal traité, le patient, les étapes
 * cochées, l'instrument attendu, le dernier geste et les erreurs, la suspension sans courant. Elle suit ce que le
 * serveur envoie et se ferme avec l'opération ; on la ferme pour manier les instruments, et la machine la rouvre.
 */
public final class OperationScreen extends Screen {

    private OperationLayout.Sheet layout;

    public OperationScreen() {
        super(Component.translatable(OperationLayout.KEY + "title", ""));
    }

    /** La mise en page en service (automate des captures). */
    @Nullable
    public OperationLayout.Sheet layout() {
        return layout;
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }

    @Override
    public void tick() {
        if (OperationClient.state() == null) {
            onClose();
        }
    }

    private void compose(OperationPackets.State state) {
        List<String> names = state.steps().stream().map(OperationClient::itemName).toList();
        OperationPackets.Step last = OperationClient.step();
        OperationLayout.Texts texts = OperationLayout.texts(OperationPaint::tr, state.typeKey(), state.patient(), names,
                state.done(), state.suspended(), state.mistakes(), last == null ? null : last.result(),
                last == null ? "" : OperationClient.itemName(last.instrument()));
        layout = OperationLayout.sheet(width, height, texts, OperationPaint::tr, font::width);
    }

    @Override
    public void render(GuiGraphics g, int mx, int my, float partial) {
        renderBackground(g);
        OperationPackets.State state = OperationClient.state();
        if (state == null) {
            return;
        }
        compose(state);
        RenderSystem.enableBlend();
        Box panel = layout.panel();
        CareScreen.panel(g, panel);
        OperationPaint.cross(g, panel.x() + 7, layout.header().get(0).y() - 1);
        for (OperationLayout.Line line : layout.header()) {
            OperationPaint.line(g, font, line);
        }
        rule(g, panel, layout.ruleTop());
        for (OperationLayout.Row row : layout.rows()) {
            Box zone = row.zone();
            if (row.mark() == OperationLayout.Mark.CURRENT) {
                g.fill(zone.x(), zone.y(), zone.x() + zone.w(), zone.y() + zone.h(), CareScreen.HOVER);
                g.renderOutline(zone.x(), zone.y(), zone.w(), zone.h(), CareScreen.BLUE);
            }
            OperationPaint.check(g, row.check(), row.mark());
            g.renderItem(OperationClient.stack(state.steps().get(row.index())), row.icon().x(), row.icon().y());
            for (OperationLayout.Line line : row.name()) {
                OperationPaint.line(g, font, line);
            }
            OperationPaint.line(g, font, row.status());
        }
        for (OperationLayout.Line line : layout.notes()) {
            OperationPaint.line(g, font, line);
        }
        rule(g, panel, layout.ruleBottom());
        for (OperationLayout.Line line : layout.footer()) {
            OperationPaint.line(g, font, line);
        }
    }

    private static void rule(GuiGraphics g, Box panel, int y) {
        g.fill(panel.x() + 6, y, panel.x() + panel.w() - 6, y + 1, CareScreen.AQUA);
    }
}
