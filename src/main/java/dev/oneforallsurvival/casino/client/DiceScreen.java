package dev.oneforallsurvival.casino.client;

import dev.oneforallsurvival.bench.BenchNetwork;
import dev.oneforallsurvival.bench.client.BenchTheme;
import dev.oneforallsurvival.casino.ChipValue;
import dev.oneforallsurvival.casino.dice.DiceActionPacket;
import dev.oneforallsurvival.casino.dice.DiceMenu;
import dev.oneforallsurvival.casino.dice.DiceRules;
import dev.oneforallsurvival.casino.dice.DiceStatePacket;
import dev.oneforallsurvival.casino.dice.DiceTable;
import dev.oneforallsurvival.casino.dice.DiceTables;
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
 * La table de dés (cahier du casino, feature 119) : les deux places côte à côte avec leurs deux dés, et en bas les jetons à poser,
 * « Lancer » et, pour un gérant, les bornes et la commission. Le joueur ne choisit jamais un dé : « Lancer » ne porte aucune valeur,
 * les faces viennent du serveur et roulent ici sur leur âge. Rien n'est calculé ici qui compte : le gagnant, la commission et le
 * gain viennent du serveur.
 */
public final class DiceScreen extends AbstractContainerScreen<DiceMenu> {

    private static final String GUI = "gui.oneforallsurvival.casino.dice.";
    public static final int W = 320;
    public static final int H = 252;
    private static final int FELT_X = 8;
    private static final int FELT_Y = 36;
    private static final int FELT_W = W - 16;
    private static final int FELT_H = 150;
    private static final int PANEL_W = 148;
    private static final int DIE = 32;
    private static final int FELT = 0xFF6A1620;
    private static final int FELT_EDGE = 0xFF420C13;

    private final List<Button> manageButtons = new ArrayList<>();
    private Button betButton;
    private Button takeBackButton;
    private Button throwButton;
    private ChipValue chip = ChipValue.ONE;

    public DiceScreen(DiceMenu menu, Inventory inventory, Component title) {
        super(menu, inventory, title);
        imageWidth = W;
        imageHeight = H;
    }

    /** Le dernier état reçu du serveur pour cette table, ou nul avant le premier (les essais le lisent). */
    public DiceStatePacket state() {
        DiceClient.View view = DiceClient.view(menu.pos());
        return view == null ? null : view.packet();
    }

    private DiceClient.View view() {
        return DiceClient.view(menu.pos());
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
                b -> send(DiceActionPacket.BET, chip.ordinal(), hasShiftDown() ? 5 : 1, 0, 0))
                .bounds(leftPos + 198, topPos + 190, 56, 16).build());
        takeBackButton = addRenderableWidget(Button.builder(Component.translatable(GUI + "take_back"),
                b -> send(DiceActionPacket.CLEAR, 0, 0, 0, 0)).bounds(leftPos + 258, topPos + 190, 56, 16).build());
        throwButton = addRenderableWidget(Button.builder(Component.translatable(GUI + "throw"),
                b -> send(DiceActionPacket.THROW, 0, 0, 0, 0)).bounds(leftPos + 198, topPos + 190, 116, 16).build());
        int y = topPos + 222;
        manageButtons.add(addRenderableWidget(Button.builder(Component.literal("-"), b -> limits(-1, 0))
                .bounds(leftPos + 62, y, 14, 14).build()));
        manageButtons.add(addRenderableWidget(Button.builder(Component.literal("+"), b -> limits(1, 0))
                .bounds(leftPos + 104, y, 14, 14).build()));
        manageButtons.add(addRenderableWidget(Button.builder(Component.literal("-"), b -> limits(0, -1))
                .bounds(leftPos + 164, y, 14, 14).build()));
        manageButtons.add(addRenderableWidget(Button.builder(Component.literal("+"), b -> limits(0, 1))
                .bounds(leftPos + 212, y, 14, 14).build()));
        manageButtons.add(addRenderableWidget(Button.builder(Component.literal("-"), b -> commission(-1))
                .bounds(leftPos + 62, y + 16, 14, 14).build()));
        manageButtons.add(addRenderableWidget(Button.builder(Component.literal("+"), b -> commission(1))
                .bounds(leftPos + 104, y + 16, 14, 14).build()));
        refresh();
    }

    public Button betButton() {
        return betButton;
    }

    public Button takeBackButton() {
        return takeBackButton;
    }

    public Button throwButton() {
        return throwButton;
    }

    /** Les boutons suivent l'état : mises tant que le duel n'est pas lancé, « Lancer » ensuite. */
    public void refresh() {
        DiceStatePacket state = state();
        if (betButton == null) {
            return;
        }
        int phase = state == null ? 0 : state.phase();
        boolean betting = phase == DiceTable.Phase.IDLE.ordinal() || phase == DiceTable.Phase.OFFER.ordinal();
        betButton.visible = betting;
        takeBackButton.visible = betting;
        takeBackButton.active = state != null && state.mySeat() >= 0
                && !(state.mySeat() == 0 && state.seats().size() > 1);
        throwButton.visible = !betting;
        throwButton.active = state != null && state.canThrow();
        boolean manage = state != null && state.manage();
        for (Button button : manageButtons) {
            button.visible = manage;
        }
    }

    private void send(int action, int chipOrdinal, int count, int p0, int p1) {
        BenchNetwork.CHANNEL.sendToServer(new DiceActionPacket(menu.pos(), action, chipOrdinal, count, p0, p1));
    }

    private void limits(int minSign, int maxSign) {
        DiceStatePacket state = state();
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
        send(DiceActionPacket.LIMITS, 0, 0, (int) min, (int) max);
    }

    private void commission(int sign) {
        DiceStatePacket state = state();
        if (state == null) {
            return;
        }
        int step = hasShiftDown() ? 5 : 1;
        int percent = Math.max(state.commissionFloor(), Math.min(state.percent() + sign * step, state.commissionCeiling()));
        send(DiceActionPacket.COMMISSION, 0, 0, percent, 0);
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

    @Override
    protected void renderBg(GuiGraphics g, float partialTick, int mx, int my) {
        BenchTheme.plate(g, leftPos, topPos, W, H);
        int fx = leftPos + FELT_X;
        int fy = topPos + FELT_Y;
        g.fill(fx - 2, fy - 2, fx + FELT_W + 2, fy + FELT_H + 2, FELT_EDGE);
        g.fill(fx, fy, fx + FELT_W, fy + FELT_H, FELT);
        DiceClient.View view = view();
        DiceStatePacket state = view == null ? null : view.packet();
        if (state != null) {
            for (int s = 0; s < DiceTable.SEATS; s++) {
                drawSeat(g, view, state, s, partialTick);
            }
        }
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

    private static DiceStatePacket.SeatView seatView(DiceStatePacket state, int index) {
        for (DiceStatePacket.SeatView seat : state.seats()) {
            if (seat.index() == index) {
                return seat;
            }
        }
        return null;
    }

    private void drawSeat(GuiGraphics g, DiceClient.View view, DiceStatePacket state, int index, float partial) {
        int x = leftPos + FELT_X + 4 + index * (PANEL_W + 6);
        int y = topPos + FELT_Y + 4;
        DiceStatePacket.SeatView seat = seatView(state, index);
        boolean mine = index == state.mySeat();
        g.fill(x, y, x + PANEL_W, y + FELT_H - 8, 0x30000000);
        if (seat == null) {
            g.drawString(font, Component.translatable(GUI + "seat_free", index + 1), x + 6, y + 6, BenchTheme.TEXT_DIM, false);
            return;
        }
        Component label = mine ? Component.translatable(GUI + "you", seat.staked())
                : Component.translatable(GUI + "seat", index + 1, seat.staked());
        g.drawString(font, label, x + 6, y + 6, mine ? BenchTheme.BRASS_LIGHT : BenchTheme.TEXT, false);
        boolean won = state.phase() == DiceTable.Phase.RESULT.ordinal() && state.winner() == index;
        int dieY = y + 36;
        float age = view.ageOf(seat, partial);
        for (int d = 0; d < 2; d++) {
            int dx = x + 20 + d * (DIE + 14);
            int face = seat.thrown() ? DiceClient.shownFace(d == 0 ? seat.first() : seat.second(), index, d, age) : 0;
            if (face == 0) {
                g.fill(dx, dieY, dx + DIE, dieY + DIE, 0x40FFFFFF);
                g.renderOutline(dx, dieY, DIE, DIE, BenchTheme.TEXT_DIM);
            } else {
                DiceClient.blit(g, face, dx, dieY, DIE);
            }
        }
        if (won) {
            g.renderOutline(x - 1, y - 1, PANEL_W + 2, FELT_H - 6, BenchTheme.TEXT_OK);
        }
        if (seat.thrown() && age >= DiceRules.ROLL_TICKS) {
            Component total = Component.translatable(GUI + "total", seat.first() + seat.second());
            g.drawString(font, total, x + 6, dieY + DIE + 8, won ? BenchTheme.TEXT_OK : BenchTheme.TEXT, false);
        } else if (!seat.thrown() && state.phase() == DiceTable.Phase.ROLLING.ordinal()) {
            g.drawString(font, Component.translatable(GUI + "waiting"), x + 6, dieY + DIE + 8, BenchTheme.TEXT_DIM, false);
        }
    }

    @Override
    protected void renderLabels(GuiGraphics g, int mx, int my) {
        DiceClient.View view = view();
        DiceStatePacket state = view == null ? null : view.packet();
        g.drawString(font, Component.translatable(GUI + "title", state == null ? "" : state.casino()), titleLabelX, titleLabelY,
                BenchTheme.TEXT, false);
        if (state == null) {
            return;
        }
        DiceTable.Phase phase = DiceTable.Phase.values()[Math.max(0, Math.min(state.phase(),
                DiceTable.Phase.values().length - 1))];
        int seconds = (view.remaining() + 19) / 20;
        Component status;
        int color = BenchTheme.TEXT;
        boolean seated = state.mySeat() >= 0;
        switch (phase) {
            case OFFER -> {
                if (state.mySeat() == 0) {
                    status = Component.translatable(GUI + "offer_mine", state.offered(), seconds);
                } else if (state.mySeat() == 1) {
                    status = Component.translatable(GUI + "offer_match", state.offered());
                } else {
                    status = Component.translatable(GUI + "offer_open", state.offered(), seconds);
                }
                color = BenchTheme.BRASS_LIGHT;
            }
            case ROLLING -> {
                if (state.canThrow()) {
                    status = Component.translatable(GUI + "your_throw", seconds);
                    color = BenchTheme.BRASS_LIGHT;
                } else {
                    status = Component.translatable(GUI + "rolling", seconds);
                }
            }
            case TIE -> {
                status = Component.translatable(GUI + "tie");
                color = BenchTheme.BRASS_LIGHT;
            }
            case RESULT -> {
                if (state.forfeit()) {
                    status = Component.translatable(GUI + "forfeit", state.winner() + 1);
                } else {
                    status = Component.translatable(GUI + (seated ? (state.winner() == state.mySeat() ? "won" : "lost") : "winner"),
                            state.winner() + 1);
                }
                color = BenchTheme.BRASS_LIGHT;
            }
            default -> {
                status = Component.translatable(GUI + "idle");
                color = BenchTheme.TEXT_DIM;
            }
        }
        g.drawString(font, status, 8, 17, color, false);
        long pot = 0L;
        for (DiceStatePacket.SeatView seat : state.seats()) {
            pot += seat.staked();
        }
        g.drawString(font, Component.translatable(GUI + "pot", pot, state.lockedPercent()), 8, 27, BenchTheme.TEXT_DIM, false);
        if (state.ties() > 0) {
            Component ties = Component.translatable(GUI + "ties", state.ties());
            g.drawString(font, ties, W - 8 - font.width(ties), 17, BenchTheme.TEXT_DIM, false);
        }
        if (state.code() > 0) {
            DiceTables.Outcome[] all = DiceTables.Outcome.values();
            DiceTables.Outcome outcome = all[Math.min(state.code() - 1, all.length - 1)];
            if (outcome != DiceTables.Outcome.DONE) {
                Component text = Component.translatable(GUI + "notice." + outcome.name().toLowerCase(Locale.ROOT));
                g.drawString(font, text, W - 8 - font.width(text), 27, BenchTheme.TEXT_BAD, false);
            }
        }
        long mine = 0L;
        for (DiceStatePacket.SeatView seat : state.seats()) {
            if (seat.index() == state.mySeat()) {
                mine = seat.staked();
            }
        }
        g.drawString(font, Component.translatable(GUI + "mine", mine), 8, 212, BenchTheme.TEXT, false);
        if (state.lastStaked() >= 0L) {
            Component last = Component.translatable(GUI + "last", state.lastStaked(), state.lastPaid());
            g.drawString(font, last, 150, 212, state.lastPaid() > state.lastStaked() ? BenchTheme.TEXT_OK : BenchTheme.TEXT_DIM,
                    false);
        }
        if (state.manage()) {
            int y = 225;
            g.drawString(font, Component.translatable(GUI + "min"), 8, y, BenchTheme.BRASS_LIGHT, false);
            String min = String.valueOf(state.min());
            g.drawString(font, min, 90 - font.width(min) / 2, y, BenchTheme.TEXT, false);
            g.drawString(font, Component.translatable(GUI + "max"), 128, y, BenchTheme.BRASS_LIGHT, false);
            String max = String.valueOf(state.max());
            g.drawString(font, max, 195 - font.width(max) / 2, y, BenchTheme.TEXT, false);
            g.drawString(font, Component.translatable(GUI + "commission"), 8, y + 16, BenchTheme.BRASS_LIGHT, false);
            String percent = state.percent() + " %";
            g.drawString(font, percent, 90 - font.width(percent) / 2, y + 16, BenchTheme.TEXT, false);
        } else {
            g.drawString(font, Component.translatable(GUI + "limits", state.min(), state.max(), state.percent()), 8, 226,
                    BenchTheme.TEXT_DIM, false);
        }
    }

    @Override
    public void render(GuiGraphics g, int mx, int my, float partialTick) {
        renderBackground(g);
        super.render(g, mx, my, partialTick);
        renderTooltip(g, mx, my);
    }
}
