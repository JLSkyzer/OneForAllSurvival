package dev.oneforallsurvival.police.client;

import dev.oneforallsurvival.bench.BenchNetwork;
import dev.oneforallsurvival.police.cell.CellActionPacket;
import dev.oneforallsurvival.police.cell.CellActionPacket.Action;
import dev.oneforallsurvival.police.cell.CellOpenPacket;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.network.chat.Component;

/**
 * La porte de cellule fermée à clé : le menotté à incarcérer et la durée de sa peine, les détenus et « Libérer », « Ouvrir
 * la porte ». Un geste ferme l'écran ; le serveur revalide tout.
 */
public final class CellScreen extends PoliceScreen {

    private final CellOpenPacket open;
    private final int[] durations;
    private int selected;

    public CellScreen(CellOpenPacket open) {
        super(Component.translatable(PoliceLayout.CELL + "title"));
        this.open = open;
        this.durations = PoliceLayout.durations(open.maxMinutes());
    }

    public static void open(CellOpenPacket packet) {
        Minecraft.getInstance().setScreen(new CellScreen(packet));
    }

    private PoliceLayout.Cell layout() {
        return PoliceLayout.cell(width, height, open.cuffed().size(), open.held().size(), durations.length);
    }

    @Override
    protected void init() {
        PoliceLayout.Cell l = layout();
        for (int i = 0; i < l.durations().size(); i++) {
            int minutes = durations[i];
            button(l.durations().get(i), Component.translatable(PoliceLayout.CELL + "minutes", minutes),
                    b -> send(Action.JAIL, open.cuffed().get(selected).id(), minutes));
        }
        for (int i = 0; i < open.held().size(); i++) {
            int id = open.held().get(i).id();
            button(l.release().get(i), Component.translatable(PoliceLayout.CELL + "release"),
                    b -> send(Action.RELEASE, id, 0));
        }
        button(l.open(), Component.translatable(PoliceLayout.CELL + "open"), b -> send(Action.OPEN, 0, 0));
        button(l.close(), Component.translatable(PoliceLayout.CELL + "close"), b -> onClose());
    }

    private void button(PoliceLayout.Box b, Component text, Button.OnPress press) {
        addRenderableWidget(Button.builder(text, press).bounds(b.x(), b.y(), b.w(), b.h()).build());
    }

    private void send(Action action, int target, int minutes) {
        BenchNetwork.CHANNEL.sendToServer(new CellActionPacket(open.door(), action, target, minutes));
        onClose();
    }

    @Override
    public boolean mouseClicked(double mx, double my, int button) {
        if (button == 0) {
            PoliceLayout.Cell l = layout();
            for (int i = 0; i < l.cuffed().size(); i++) {
                if (l.cuffed().get(i).contains(mx, my)) {
                    selected = i;
                    return true;
                }
            }
        }
        return super.mouseClicked(mx, my, button);
    }

    @Override
    public void render(GuiGraphics g, int mx, int my, float partialTick) {
        renderBackground(g);
        PoliceLayout.Cell l = layout();
        panel(g, l.panel(), l.title());
        if (l.cuffedTitle() != null) {
            g.drawString(font, Component.translatable(PoliceLayout.CELL + "cuffed"), l.cuffedTitle().x(),
                    l.cuffedTitle().y() + 2, DIM, false);
            for (int i = 0; i < l.cuffed().size(); i++) {
                PoliceLayout.Box row = l.cuffed().get(i);
                row(g, row, row.contains(mx, my), i == selected);
                g.drawString(font, open.cuffed().get(i).name(), row.x() + 5, row.y() + 4, WHITE, false);
            }
        }
        g.drawString(font, Component.translatable(PoliceLayout.CELL + "held"), l.heldTitle().x(),
                l.heldTitle().y() + 2, DIM, false);
        if (open.held().isEmpty()) {
            g.drawString(font, Component.translatable(PoliceLayout.CELL + "none"), l.heldTitle().x() + 5,
                    l.heldTitle().y() + 16, WHITE, false);
        }
        for (int i = 0; i < l.held().size(); i++) {
            CellOpenPacket.Person person = open.held().get(i);
            PoliceLayout.Box row = l.held().get(i);
            g.drawString(font, Component.translatable(PoliceLayout.CELL + "held_row", person.name(), person.minutes()),
                    row.x() + 5, row.y() + 4, WHITE, false);
        }
        super.render(g, mx, my, partialTick);
    }
}
