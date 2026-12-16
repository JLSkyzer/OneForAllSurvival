package dev.oneforallsurvival.casino.client;

import dev.oneforallsurvival.bench.BenchNetwork;
import dev.oneforallsurvival.bench.client.BenchTheme;
import dev.oneforallsurvival.casino.ChipValue;
import dev.oneforallsurvival.casino.blackjack.BlackjackActionPacket;
import dev.oneforallsurvival.casino.blackjack.BlackjackMenu;
import dev.oneforallsurvival.casino.blackjack.BlackjackRules;
import dev.oneforallsurvival.casino.blackjack.BlackjackStatePacket;
import dev.oneforallsurvival.casino.blackjack.BlackjackTable;
import dev.oneforallsurvival.casino.blackjack.BlackjackTables;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.ItemStack;

/**
 * La table de blackjack (cahier du casino, feature 118) : la banque en haut, les cinq places dessous avec leurs cartes, et en bas
 * les jetons à poser puis les quatre gestes (tirer, rester, doubler, partager). Le joueur ne voit que les cartes retournées : la
 * carte cachée de la banque est un dos jusqu'à son retournement. Rien n'est calculé ici qui compte : les totaux affichés se
 * déduisent des cartes visibles, les gestes permis et les gains viennent du serveur.
 */
public final class BlackjackScreen extends AbstractContainerScreen<BlackjackMenu> {

    private static final String GUI = "gui.oneforallsurvival.casino.blackjack.";
    public static final int W = 320;
    public static final int H = 240;
    private static final int FELT_X = 8;
    private static final int FELT_Y = 36;
    private static final int FELT_W = W - 16;
    private static final int FELT_H = 150;
    private static final int DEALER_Y = 48;
    private static final int SEAT_LABEL_Y = 88;
    private static final int HAND_Y = 97;
    private static final int HAND_STEP = 45;
    private static final int SEAT_W = 60;
    private static final int FELT = 0xFF0F4A28;
    private static final int FELT_EDGE = 0xFF0A3319;
    private static final int[] CHIP_COLORS = {0xFFE8E4D8, 0xFF3F7FD9, 0xFFD9A93A};

    private final List<Button> manageButtons = new ArrayList<>();
    private Button betButton;
    private Button takeBackButton;
    private Button hitButton;
    private Button standButton;
    private Button doubleButton;
    private Button splitButton;
    private ChipValue chip = ChipValue.ONE;

    public BlackjackScreen(BlackjackMenu menu, Inventory inventory, Component title) {
        super(menu, inventory, title);
        imageWidth = W;
        imageHeight = H;
    }

    /** Le dernier état reçu du serveur pour cette table, ou nul avant le premier (les essais le lisent). */
    public BlackjackStatePacket state() {
        BlackjackClient.View view = BlackjackClient.view(menu.pos());
        return view == null ? null : view.packet();
    }

    private BlackjackClient.View view() {
        return BlackjackClient.view(menu.pos());
    }

    // ---------------------------------------------------------------------------------------------
    // Boutons
    // ---------------------------------------------------------------------------------------------

    @Override
    protected void init() {
        super.init();
        titleLabelX = 8;
        titleLabelY = 6;
        manageButtons.clear();
        betButton = addRenderableWidget(Button.builder(Component.translatable(GUI + "bet"),
                b -> send(BlackjackActionPacket.BET, chip.ordinal(), hasShiftDown() ? 5 : 1, 0, 0))
                .bounds(leftPos + 190, topPos + 190, 36, 16).build());
        takeBackButton = addRenderableWidget(Button.builder(Component.translatable(GUI + "take_back"),
                b -> send(BlackjackActionPacket.CLEAR, 0, 0, 0, 0)).bounds(leftPos + 230, topPos + 190, 82, 16).build());
        hitButton = addRenderableWidget(Button.builder(Component.translatable(GUI + "hit"),
                b -> send(BlackjackActionPacket.HIT, 0, 0, 0, 0)).bounds(leftPos + 198, topPos + 190, 56, 16).build());
        standButton = addRenderableWidget(Button.builder(Component.translatable(GUI + "stand"),
                b -> send(BlackjackActionPacket.STAND, 0, 0, 0, 0)).bounds(leftPos + 258, topPos + 190, 56, 16).build());
        doubleButton = addRenderableWidget(Button.builder(Component.translatable(GUI + "double"),
                b -> send(BlackjackActionPacket.DOUBLE, 0, 0, 0, 0)).bounds(leftPos + 198, topPos + 208, 56, 16).build());
        splitButton = addRenderableWidget(Button.builder(Component.translatable(GUI + "split"),
                b -> send(BlackjackActionPacket.SPLIT, 0, 0, 0, 0)).bounds(leftPos + 258, topPos + 208, 56, 16).build());
        int y = topPos + 222;
        manageButtons.add(addRenderableWidget(Button.builder(Component.literal("-"), b -> limits(-1, 0))
                .bounds(leftPos + 62, y, 14, 14).build()));
        manageButtons.add(addRenderableWidget(Button.builder(Component.literal("+"), b -> limits(1, 0))
                .bounds(leftPos + 104, y, 14, 14).build()));
        manageButtons.add(addRenderableWidget(Button.builder(Component.literal("-"), b -> limits(0, -1))
                .bounds(leftPos + 176, y, 14, 14).build()));
        manageButtons.add(addRenderableWidget(Button.builder(Component.literal("+"), b -> limits(0, 1))
                .bounds(leftPos + 224, y, 14, 14).build()));
        refresh();
    }

    public Button betButton() {
        return betButton;
    }

    public Button takeBackButton() {
        return takeBackButton;
    }

    public Button hitButton() {
        return hitButton;
    }

    public Button standButton() {
        return standButton;
    }

    public Button doubleButton() {
        return doubleButton;
    }

    public Button splitButton() {
        return splitButton;
    }

    /** Les boutons suivent l'état : mises à la pose des jetons, gestes à son tour. */
    public void refresh() {
        BlackjackStatePacket state = state();
        if (betButton == null) {
            return;
        }
        int phase = state == null ? 0 : state.phase();
        boolean betting = phase == BlackjackTable.Phase.IDLE.ordinal() || phase == BlackjackTable.Phase.BETTING.ordinal();
        boolean seated = state != null && state.mySeat() >= 0;
        betButton.visible = betting;
        takeBackButton.visible = betting;
        takeBackButton.active = seated;
        for (Button button : new Button[] {hitButton, standButton, doubleButton, splitButton}) {
            button.visible = !betting;
        }
        int mask = state == null ? 0 : state.mask();
        hitButton.active = (mask & (1 << BlackjackTable.Action.HIT.ordinal())) != 0;
        standButton.active = (mask & (1 << BlackjackTable.Action.STAND.ordinal())) != 0;
        doubleButton.active = (mask & (1 << BlackjackTable.Action.DOUBLE.ordinal())) != 0;
        splitButton.active = (mask & (1 << BlackjackTable.Action.SPLIT.ordinal())) != 0;
        boolean manage = state != null && state.manage();
        for (Button button : manageButtons) {
            button.visible = manage;
        }
    }

    private void send(int action, int chipOrdinal, int count, int p0, int p1) {
        BenchNetwork.CHANNEL.sendToServer(new BlackjackActionPacket(menu.pos(), action, chipOrdinal, count, p0, p1));
    }

    private void limits(int minSign, int maxSign) {
        BlackjackStatePacket state = state();
        if (state == null) {
            return;
        }
        long step = hasShiftDown() ? 10L : 1L;
        long min = state.min() + minSign * step;
        long max = state.max() + maxSign * step;
        min = Math.max(state.floor(), Math.min(min, state.ceiling()));
        max = Math.max(state.floor(), Math.min(max, state.ceiling()));
        if (minSign != 0 && min > max) {
            max = min;
        }
        if (maxSign != 0 && max < min) {
            min = max;
        }
        send(BlackjackActionPacket.LIMITS, 0, 0, (int) min, (int) max);
    }

    private int held(ChipValue value) {
        Minecraft mc = Minecraft.getInstance();
        int total = 0;
        if (mc.player != null) {
            for (ItemStack stack : mc.player.getInventory().items) {
                if (stack.getItem() == value.item()) {
                    total += stack.getCount();
                }
            }
            for (ItemStack stack : mc.player.getInventory().offhand) {
                if (stack.getItem() == value.item()) {
                    total += stack.getCount();
                }
            }
        }
        return total;
    }

    @Override
    protected void containerTick() {
        super.containerTick();
        refresh();
    }

    // ---------------------------------------------------------------------------------------------
    // Clics
    // ---------------------------------------------------------------------------------------------

    private int chipX(int i) {
        return leftPos + 8 + i * 60;
    }

    private int chipY() {
        return topPos + 190;
    }

    @Override
    public boolean mouseClicked(double mx, double my, int button) {
        for (int i = 0; i < ChipValue.values().length; i++) {
            if (BenchTheme.inside(mx, my, chipX(i), chipY(), 58, 18) && button == 0) {
                chip = ChipValue.values()[i];
                return true;
            }
        }
        return super.mouseClicked(mx, my, button);
    }

    @Override
    public boolean keyPressed(int key, int scan, int modifiers) {
        if (key >= 49 && key <= 51) {
            chip = ChipValue.values()[key - 49];
            return true;
        }
        return super.keyPressed(key, scan, modifiers);
    }

    // ---------------------------------------------------------------------------------------------
    // Dessin
    // ---------------------------------------------------------------------------------------------

    private static int totalOf(List<BlackjackStatePacket.CardView> cards, BlackjackClient.View view, float partial) {
        List<Integer> shown = new ArrayList<>();
        for (BlackjackStatePacket.CardView card : cards) {
            if (card.card() >= 0 && view.ageOf(card, partial) >= 0F) {
                shown.add(card.card());
            }
        }
        return BlackjackRules.total(shown);
    }

    private static int step(int count) {
        return count <= 1 ? 0 : Math.min(9, (SEAT_W - 2 - BlackjackClient.CARD_W) / (count - 1));
    }

    /** Dessine les cartes d'une main, du sabot (en haut à droite) vers leur place selon leur âge ; rend le nombre de cartes posées. */
    private int drawCards(GuiGraphics g, List<BlackjackStatePacket.CardView> cards, int x, int y, BlackjackClient.View view,
            float partial, int step, boolean flipHole, int holeAge) {
        int shoeX = leftPos + FELT_X + FELT_W - 38;
        int shoeY = topPos + DEALER_Y - 6;
        int drawn = 0;
        for (int i = 0; i < cards.size(); i++) {
            BlackjackStatePacket.CardView card = cards.get(i);
            float age = view.ageOf(card, partial);
            if (age < 0F) {
                continue;
            }
            float t = Math.min(1F, age / BlackjackClient.SLIDE_TICKS);
            t = 1F - (1F - t) * (1F - t);
            int cx = Math.round(shoeX + (x + i * step - shoeX) * t);
            int cy = Math.round(shoeY + (y - shoeY) * t);
            int shown = card.card();
            if (flipHole && i == 1 && holeAge >= 0) {
                // Le retournement : la carte montre encore son dos pendant la première moitié.
                float f = (holeAge + view.elapsed(partial)) / BlackjackClient.FLIP_TICKS;
                shown = f < 0.5F ? -1 : card.card();
            }
            BlackjackClient.blit(g, shown, cx, cy);
            drawn++;
        }
        return drawn;
    }

    @Override
    protected void renderBg(GuiGraphics g, float partialTick, int mx, int my) {
        BenchTheme.plate(g, leftPos, topPos, W, H);
        int fx = leftPos + FELT_X;
        int fy = topPos + FELT_Y;
        g.fill(fx - 2, fy - 2, fx + FELT_W + 2, fy + FELT_H + 2, FELT_EDGE);
        g.fill(fx, fy, fx + FELT_W, fy + FELT_H, FELT);
        BlackjackClient.View view = view();
        BlackjackStatePacket state = view == null ? null : view.packet();
        if (state != null) {
            drawDealer(g, view, state, partialTick);
            for (BlackjackStatePacket.SeatView seat : state.seats()) {
                drawSeat(g, view, state, seat, partialTick);
            }
        }
        // Les trois jetons à choisir.
        for (int i = 0; i < ChipValue.values().length; i++) {
            ChipValue value = ChipValue.values()[i];
            int x = chipX(i);
            int y = chipY();
            boolean selected = value == chip;
            BenchTheme.well(g, x, y, 58, 18);
            if (selected) {
                g.fill(x, y, x + 58, y + 18, BenchTheme.ROW_SELECTED);
                g.fill(x, y, x + 58, y + 1, BenchTheme.BRASS_LIGHT);
                g.fill(x, y + 17, x + 58, y + 18, BenchTheme.BRASS_LIGHT);
            }
            g.renderItem(new ItemStack(value.item()), x + 2, y + 1);
            g.drawString(font, "x" + held(value), x + 20, y + 5, selected ? BenchTheme.TEXT : BenchTheme.TEXT_DIM, false);
            g.drawString(font, "(" + value.units() + ")", x + 38, y + 5, BenchTheme.TEXT_DIM, false);
        }
    }

    private void drawDealer(GuiGraphics g, BlackjackClient.View view, BlackjackStatePacket state, float partial) {
        List<BlackjackStatePacket.CardView> cards = state.dealer();
        int step = Math.min(14, cards.size() <= 1 ? 0 : (150 - BlackjackClient.CARD_W) / (cards.size() - 1));
        int width = BlackjackClient.CARD_W + Math.max(0, cards.size() - 1) * step;
        int x = leftPos + FELT_X + (FELT_W - width) / 2;
        int y = topPos + DEALER_Y;
        g.drawString(font, Component.translatable(GUI + "dealer"), leftPos + FELT_X + 6, topPos + FELT_Y + 4, BenchTheme.BRASS_LIGHT,
                false);
        boolean flip = state.holeAge() >= 0 && cards.size() >= 2;
        int drawn = drawCards(g, cards, x, y, view, partial, step, flip, state.holeAge());
        if (drawn > 0) {
            int total = totalOf(cards, view, partial);
            String text = Component.translatable(GUI + "total", total).getString();
            g.drawString(font, text, x + width + 6, y + 13, total > BlackjackRules.TARGET ? BenchTheme.TEXT_BAD : BenchTheme.TEXT,
                    false);
        }
    }

    private void drawSeat(GuiGraphics g, BlackjackClient.View view, BlackjackStatePacket state,
            BlackjackStatePacket.SeatView seat, float partial) {
        int x = leftPos + FELT_X + 4 + seat.index() * SEAT_W;
        boolean mine = seat.index() == state.mySeat();
        Component label = mine ? Component.translatable(GUI + "you", seat.staked())
                : Component.translatable(GUI + "seat", seat.index() + 1, seat.staked());
        g.pose().pushPose();
        g.pose().translate(x, topPos + SEAT_LABEL_Y, 0);
        g.pose().scale(0.8F, 0.8F, 1.0F);
        g.drawString(font, label, 0, 0, mine ? BenchTheme.BRASS_LIGHT : BenchTheme.TEXT, false);
        g.pose().popPose();
        for (int h = 0; h < seat.hands().size(); h++) {
            BlackjackStatePacket.HandView hand = seat.hands().get(h);
            int y = topPos + HAND_Y + h * HAND_STEP;
            int step = step(hand.cards().size());
            int drawn = drawCards(g, hand.cards(), x, y, view, partial, step, false, -1);
            if (drawn == 0) {
                continue;
            }
            int width = BlackjackClient.CARD_W + Math.max(0, drawn - 1) * step;
            if (state.phase() == BlackjackTable.Phase.PLAYING.ordinal() && state.turnSeat() == seat.index()
                    && state.turnHand() == h) {
                g.renderOutline(x - 2, y - 2, width + 4, BlackjackClient.CARD_H + 4, BenchTheme.BRASS_LIGHT);
            }
            List<Integer> shown = new ArrayList<>();
            for (BlackjackStatePacket.CardView card : hand.cards()) {
                if (card.card() >= 0 && view.ageOf(card, partial) >= 0F) {
                    shown.add(card.card());
                }
            }
            int total = BlackjackRules.total(shown);
            boolean natural = (hand.flags() & BlackjackStatePacket.SPLIT_HAND) == 0 && BlackjackRules.blackjack(shown);
            Component verdict = verdict(hand, total, natural);
            int color = verdictColor(hand, total, natural);
            g.pose().pushPose();
            g.pose().translate(x, y + BlackjackClient.CARD_H + 2, 0);
            g.pose().scale(0.8F, 0.8F, 1.0F);
            g.drawString(font, Component.translatable(GUI + "hand_total", total).append(verdict == null ? Component.empty()
                    : Component.literal(" ").append(verdict)), 0, 0, color, false);
            g.pose().popPose();
        }
    }

    private Component verdict(BlackjackStatePacket.HandView hand, int total, boolean natural) {
        return switch (hand.outcome()) {
            case 0 -> Component.translatable(GUI + "win");
            case 1 -> Component.translatable(GUI + "blackjack");
            case 2 -> Component.translatable(GUI + "push");
            case 3 -> total > BlackjackRules.TARGET ? Component.translatable(GUI + "bust") : Component.translatable(GUI + "lose");
            default -> total > BlackjackRules.TARGET ? Component.translatable(GUI + "bust")
                    : natural ? Component.translatable(GUI + "blackjack")
                    : (hand.flags() & BlackjackStatePacket.DOUBLED) != 0 ? Component.translatable(GUI + "doubled")
                    : (hand.flags() & BlackjackStatePacket.DONE) != 0 ? Component.translatable(GUI + "stays") : null;
        };
    }

    private static int verdictColor(BlackjackStatePacket.HandView hand, int total, boolean natural) {
        if (hand.outcome() == 0 || hand.outcome() == 1) {
            return BenchTheme.TEXT_OK;
        }
        if (hand.outcome() == 3 || total > BlackjackRules.TARGET) {
            return BenchTheme.TEXT_BAD;
        }
        return natural ? BenchTheme.BRASS_LIGHT : BenchTheme.TEXT;
    }

    @Override
    protected void renderLabels(GuiGraphics g, int mx, int my) {
        BlackjackClient.View view = view();
        BlackjackStatePacket state = view == null ? null : view.packet();
        g.drawString(font, Component.translatable(GUI + "title", state == null ? "" : state.casino()), titleLabelX, titleLabelY,
                BenchTheme.TEXT, false);
        if (state == null) {
            return;
        }
        BlackjackTable.Phase phase = BlackjackTable.Phase.values()[Math.max(0, Math.min(state.phase(),
                BlackjackTable.Phase.values().length - 1))];
        int seconds = (view.remaining() + 19) / 20;
        Component status;
        int color = BenchTheme.TEXT;
        switch (phase) {
            case BETTING -> status = Component.translatable(GUI + "betting", seconds);
            case DEALING -> status = Component.translatable(GUI + "dealing");
            case PLAYING -> {
                if (state.turnSeat() == state.mySeat() && state.mySeat() >= 0) {
                    status = Component.translatable(GUI + "your_turn", seconds);
                    color = BenchTheme.BRASS_LIGHT;
                } else {
                    status = Component.translatable(GUI + "turn_of", state.turnSeat() + 1, seconds);
                }
            }
            case DEALER -> status = Component.translatable(GUI + "dealer_plays");
            case RESULT -> {
                status = Component.translatable(GUI + "result");
                color = BenchTheme.BRASS_LIGHT;
            }
            default -> {
                status = Component.translatable(GUI + "idle");
                color = BenchTheme.TEXT_DIM;
            }
        }
        g.drawString(font, status, 8, 17, color, false);
        g.drawString(font, Component.translatable(GUI + "players", state.players(), state.tableTotal()), 8, 27,
                BenchTheme.TEXT_DIM, false);
        // Résultat du dernier geste, sur sa propre ligne (jamais sur les boutons).
        if (state.code() > 0) {
            BlackjackTables.Outcome[] all = BlackjackTables.Outcome.values();
            BlackjackTables.Outcome outcome = all[Math.min(state.code() - 1, all.length - 1)];
            if (outcome != BlackjackTables.Outcome.DONE) {
                Component text = Component.translatable(GUI + "notice." + outcome.name().toLowerCase(Locale.ROOT));
                g.drawString(font, text, W - 8 - font.width(text), 27, BenchTheme.TEXT_BAD, false);
            }
        }
        long mine = 0L;
        for (BlackjackStatePacket.SeatView seat : state.seats()) {
            if (seat.index() == state.mySeat()) {
                mine = seat.staked();
            }
        }
        g.drawString(font, Component.translatable(GUI + "mine", mine), 8, 212, BenchTheme.TEXT, false);
        if (state.lastStaked() >= 0L) {
            Component last = Component.translatable(GUI + "last", state.lastStaked(), state.lastPaid());
            g.drawString(font, last, W - 8 - font.width(last), 212, state.lastPaid() > state.lastStaked() ? BenchTheme.TEXT_OK : BenchTheme.TEXT_DIM,
                    false);
        }
        if (state.manage()) {
            int y = 225;
            g.drawString(font, Component.translatable(GUI + "min"), 8, y, BenchTheme.BRASS_LIGHT, false);
            String min = String.valueOf(state.min());
            g.drawString(font, min, 90 - font.width(min) / 2, y, BenchTheme.TEXT, false);
            g.drawString(font, Component.translatable(GUI + "max"), 128, y, BenchTheme.BRASS_LIGHT, false);
            String max = String.valueOf(state.max());
            g.drawString(font, max, 207 - font.width(max) / 2, y, BenchTheme.TEXT, false);
        } else {
            g.drawString(font, Component.translatable(GUI + "limits", state.min(), state.max()), 8, 224, BenchTheme.TEXT_DIM,
                    false);
        }
    }

    @Override
    public void render(GuiGraphics g, int mx, int my, float partialTick) {
        renderBackground(g);
        super.render(g, mx, my, partialTick);
        renderTooltip(g, mx, my);
    }
}
