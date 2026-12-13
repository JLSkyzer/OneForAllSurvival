package dev.oneforallsurvival.police.client;

import dev.oneforallsurvival.bench.BenchNetwork;
import dev.oneforallsurvival.police.poster.PosterOpenPacket;
import dev.oneforallsurvival.police.poster.PosterRules;
import dev.oneforallsurvival.police.poster.PosterSubmitPacket;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.network.chat.Component;
import net.minecraft.util.FormattedCharSequence;

/** L'avis de recherche : le formulaire du policier sur une affiche vierge, ou l'affiche à lire en grand. */
public final class PosterScreen extends PoliceScreen {

    static final String KEY = "screen.oneforallsurvival.wanted.";
    private static final int WIDTH = 240;
    private static final int HEIGHT = 196;

    private final PosterOpenPacket open;
    private final List<EditBox> boxes = new ArrayList<>();
    private final String[] typed = {"", "", "", ""};
    private Button post;

    public PosterScreen(PosterOpenPacket open) {
        super(Component.translatable(KEY + (open.closed() ? "closed" : "title")));
        this.open = open;
    }

    public static void open(PosterOpenPacket packet) {
        Minecraft.getInstance().setScreen(new PosterScreen(packet));
    }

    private boolean writing() {
        return open.number().isEmpty();
    }

    private int left() {
        return (width - WIDTH) / 2;
    }

    private int top() {
        return (height - HEIGHT) / 2;
    }

    @Override
    protected void init() {
        boxes.clear();
        int x = left() + 8;
        if (writing()) {
            String[] keys = {"name", "reason", "description", "reward"};
            int[] max = {PosterRules.NAME, PosterRules.REASON, PosterRules.DESCRIPTION, PosterRules.REWARD};
            for (int i = 0; i < keys.length; i++) {
                EditBox box = new EditBox(font, x + 1, top() + 34 + i * 34, WIDTH - 18, 16,
                        Component.translatable(KEY + keys[i]));
                box.setMaxLength(max[i]);
                box.setValue(typed[i]);
                int index = i;
                box.setResponder(value -> {
                    typed[index] = value;
                    refresh();
                });
                boxes.add(addRenderableWidget(box));
            }
            post = addRenderableWidget(Button.builder(Component.translatable(KEY + "post"), b -> submit())
                    .bounds(x, top() + HEIGHT - 26, 110, 20).build());
            refresh();
            setInitialFocus(boxes.get(0));
        }
        addRenderableWidget(Button.builder(Component.translatable(KEY + "leave"), b -> onClose())
                .bounds(left() + WIDTH - 8 - (writing() ? 110 : 224), top() + HEIGHT - 26, writing() ? 110 : 224, 20)
                .build());
    }

    private void refresh() {
        if (post != null) {
            post.active = !typed[0].isBlank() && !typed[1].isBlank();
        }
    }

    private void submit() {
        BenchNetwork.CHANNEL.sendToServer(new PosterSubmitPacket(open.pos(), typed[0], typed[1], typed[2], typed[3]));
        onClose();
    }

    @Override
    public void render(GuiGraphics g, int mx, int my, float partialTick) {
        renderBackground(g);
        PoliceLayout.Box panel = new PoliceLayout.Box(left(), top(), WIDTH, HEIGHT);
        panel(g, panel, new PoliceLayout.Box(left() + 8, top() + 6, WIDTH - 16, 9));
        int x = left() + 8;
        if (writing()) {
            String[] keys = {"name", "reason", "description", "reward"};
            for (int i = 0; i < keys.length; i++) {
                g.drawString(font, Component.translatable(KEY + keys[i]), x, top() + 23 + i * 34, DIM, false);
            }
        } else {
            int y = top() + 24;
            g.drawCenteredString(font, Component.literal(open.name()), left() + WIDTH / 2, y, WHITE);
            y += 16;
            y = block(g, "reason", open.reason(), x, y, 3);
            y = block(g, "description", open.description(), x, y, 6);
            block(g, "reward", open.reward(), x, y, 2);
            g.drawString(font, Component.translatable(KEY + "case", open.number(), open.officer()), x,
                    top() + HEIGHT - 38, DIM, false);
        }
        super.render(g, mx, my, partialTick);
    }

    private int block(GuiGraphics g, String key, String text, int x, int y, int lines) {
        if (text.isEmpty()) {
            return y;
        }
        g.drawString(font, Component.translatable(KEY + key), x, y, ACCENT, false);
        y += 10;
        List<FormattedCharSequence> split = font.split(Component.literal(text), WIDTH - 16);
        for (int i = 0; i < split.size() && i < lines; i++) {
            g.drawString(font, split.get(i), x, y, WHITE, false);
            y += 10;
        }
        return y + 4;
    }
}
