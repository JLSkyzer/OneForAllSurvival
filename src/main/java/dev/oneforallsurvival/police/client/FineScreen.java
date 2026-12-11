package dev.oneforallsurvival.police.client;

import dev.oneforallsurvival.bench.BenchNetwork;
import dev.oneforallsurvival.economy.CoinMath;
import dev.oneforallsurvival.police.FineIssuePacket;
import dev.oneforallsurvival.police.FineOpenPacket;
import dev.oneforallsurvival.police.FineRules;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.network.chat.Component;
import net.minecraft.util.FormattedCharSequence;

/**
 * Le carnet de contraventions : la liste des motifs du barème avec leur montant, « Autre motif » (libellé et montant),
 * puis une confirmation. Le serveur revalide tout.
 */
public final class FineScreen extends PoliceScreen {

    private enum Step { LIST, FREE, CONFIRM }

    private final FineOpenPacket open;
    private Step step = Step.LIST;
    private int page;
    private String motif = "";
    /** Le motif montré à la confirmation. */
    private String reason = "";
    /** La saisie du motif libre, gardée d'une étape à l'autre. */
    private String label = "";
    private String amountText = "";
    private long amount;
    private EditBox labelBox;
    private EditBox amountBox;
    private Button proceed;

    public FineScreen(FineOpenPacket open) {
        super(Component.translatable(PoliceLayout.FINE + "title"));
        this.open = open;
    }

    public static void open(FineOpenPacket packet) {
        Minecraft.getInstance().setScreen(new FineScreen(packet));
    }

    private PoliceLayout.Fine layout() {
        return PoliceLayout.fine(width, height);
    }

    @Override
    protected void init() {
        PoliceLayout.Fine l = layout();
        switch (step) {
            case LIST -> initList(l);
            case FREE -> initFree(l);
            case CONFIRM -> {
                button(l.other(), PoliceLayout.FINE + "confirm", b -> issue());
                button(l.close(), PoliceLayout.FINE + "back", b -> go(motif.isEmpty() ? Step.FREE : Step.LIST));
            }
        }
    }

    private void initList(PoliceLayout.Fine l) {
        int pages = pages(l);
        page = Math.min(page, pages - 1);
        if (pages > 1) {
            button(l.previous(), "<", b -> turn(-1)).active = page > 0;
            button(l.next(), ">", b -> turn(1)).active = page < pages - 1;
        }
        button(l.other(), PoliceLayout.FINE + "other", b -> {
            motif = "";
            go(Step.FREE);
        });
        button(l.close(), PoliceLayout.FINE + "close", b -> onClose());
    }

    private void initFree(PoliceLayout.Fine l) {
        PoliceLayout.Box first = l.rows().get(0);
        labelBox = new EditBox(font, first.x() + 1, first.y() + 12, first.w() - 2, 18,
                Component.translatable(PoliceLayout.FINE + "label"));
        labelBox.setMaxLength(FineRules.LABEL_MAX);
        labelBox.setValue(label);
        labelBox.setResponder(v -> {
            label = v;
            check();
        });
        amountBox = new EditBox(font, first.x() + 1, first.y() + 48, 96, 18,
                Component.translatable(PoliceLayout.FINE + "amount", open.freeMax()));
        amountBox.setMaxLength(10);
        amountBox.setFilter(v -> v.chars().allMatch(c -> c >= '0' && c <= '9'));
        amountBox.setValue(amountText);
        amountBox.setResponder(v -> {
            amountText = v;
            check();
        });
        addRenderableWidget(labelBox);
        addRenderableWidget(amountBox);
        setInitialFocus(labelBox);
        proceed = button(l.other(), PoliceLayout.FINE + "continue", b -> {
            amount = parsed();
            reason = label;
            go(Step.CONFIRM);
        });
        button(l.close(), PoliceLayout.FINE + "back", b -> go(Step.LIST));
        check();
    }

    private long parsed() {
        try {
            return Long.parseLong(amountText);
        } catch (NumberFormatException e) {
            return 0L;
        }
    }

    private void check() {
        if (proceed != null) {
            proceed.active = FineRules.cleanLabel(label).isPresent() && FineRules.freeAmountOk(parsed(), open.freeMax());
        }
    }

    private Button button(PoliceLayout.Box b, String key, Button.OnPress press) {
        return addRenderableWidget(Button.builder(Component.translatable(key), press)
                .bounds(b.x(), b.y(), b.w(), b.h()).build());
    }

    private void go(Step next) {
        step = next;
        proceed = null;
        rebuildWidgets();
    }

    private void turn(int by) {
        page += by;
        rebuildWidgets();
    }

    private int pages(PoliceLayout.Fine l) {
        return Math.max(1, (open.motifs().size() + l.rows().size() - 1) / l.rows().size());
    }

    private void issue() {
        BenchNetwork.CHANNEL.sendToServer(new FineIssuePacket(open.target(), motif, motif.isEmpty() ? label : "",
                motif.isEmpty() ? amount : 0L));
        onClose();
    }

    @Override
    public boolean mouseClicked(double mx, double my, int button) {
        if (step == Step.LIST && button == 0) {
            PoliceLayout.Fine l = layout();
            List<PoliceLayout.Box> rows = l.rows();
            for (int i = 0; i < rows.size(); i++) {
                int index = page * rows.size() + i;
                if (index < open.motifs().size() && rows.get(i).contains(mx, my)) {
                    FineOpenPacket.Motif chosen = open.motifs().get(index);
                    motif = chosen.id();
                    reason = chosen.label();
                    amount = chosen.amount();
                    go(Step.CONFIRM);
                    return true;
                }
            }
        }
        return super.mouseClicked(mx, my, button);
    }

    @Override
    public void render(GuiGraphics g, int mx, int my, float partialTick) {
        renderBackground(g);
        PoliceLayout.Fine l = layout();
        panel(g, l.panel(), l.title());
        g.drawCenteredString(font, Component.translatable(PoliceLayout.FINE + "target", open.targetName()),
                l.target().x() + l.target().w() / 2, l.target().y() + 3, WHITE);
        switch (step) {
            case LIST -> list(g, l, mx, my);
            case FREE -> free(g, l);
            case CONFIRM -> confirm(g, l);
        }
        super.render(g, mx, my, partialTick);
    }

    private void list(GuiGraphics g, PoliceLayout.Fine l, int mx, int my) {
        List<PoliceLayout.Box> rows = l.rows();
        for (int i = 0; i < rows.size(); i++) {
            int index = page * rows.size() + i;
            if (index >= open.motifs().size()) {
                break;
            }
            FineOpenPacket.Motif m = open.motifs().get(index);
            PoliceLayout.Box row = rows.get(i);
            row(g, row, row.contains(mx, my), false);
            PoliceLayout.Box name = l.rowLabel(row);
            List<FormattedCharSequence> lines = font.split(Component.literal(m.label()), name.w());
            int count = Math.min(2, lines.size());
            int y = name.y() + (name.h() - count * 9) / 2 + 1;
            for (int line = 0; line < count; line++) {
                g.drawString(font, lines.get(line), name.x(), y + line * 9, WHITE, false);
            }
            PoliceLayout.Box price = l.rowAmount(row);
            Component amountShown = CoinMath.format(m.amount());
            List<FormattedCharSequence> parts = font.split(amountShown, price.w());
            int top = price.y() + (price.h() - Math.min(2, parts.size()) * 9) / 2 + 1;
            for (int line = 0; line < Math.min(2, parts.size()); line++) {
                g.drawString(font, parts.get(line), price.x() + price.w() - font.width(parts.get(line)),
                        top + line * 9, ACCENT, false);
            }
        }
    }

    private void free(GuiGraphics g, PoliceLayout.Fine l) {
        PoliceLayout.Box first = l.rows().get(0);
        g.drawString(font, Component.translatable(PoliceLayout.FINE + "label"), first.x(), first.y() + 2, DIM, false);
        g.drawString(font, Component.translatable(PoliceLayout.FINE + "amount", open.freeMax()), first.x(),
                first.y() + 38, DIM, false);
        g.drawString(font, CoinMath.format(parsed()), first.x() + 104, first.y() + 53, ACCENT, false);
    }

    private void confirm(GuiGraphics g, PoliceLayout.Fine l) {
        PoliceLayout.Box first = l.rows().get(0);
        int y = first.y() + 6;
        for (Component text : List.of(Component.translatable(PoliceLayout.FINE + "confirm_title"),
                Component.literal(reason),
                Component.translatable(PoliceLayout.FINE + "amount_line", CoinMath.format(amount)),
                Component.translatable(PoliceLayout.FINE + "warning"))) {
            for (FormattedCharSequence line : font.split(text, first.w())) {
                g.drawString(font, line, first.x() + (first.w() - font.width(line)) / 2, y, WHITE, false);
                y += 11;
            }
            y += 5;
        }
    }
}
