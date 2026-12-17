package dev.oneforallsurvival.casino.client;

import dev.oneforallsurvival.bench.BenchNetwork;
import dev.oneforallsurvival.bench.client.BenchTheme;
import dev.oneforallsurvival.casino.ChipValue;
import dev.oneforallsurvival.casino.roulette.RouletteActionPacket;
import dev.oneforallsurvival.casino.roulette.RouletteBet;
import dev.oneforallsurvival.casino.roulette.RouletteBoardPacket;
import dev.oneforallsurvival.casino.roulette.RouletteLayout;
import dev.oneforallsurvival.casino.roulette.RouletteMenu;
import dev.oneforallsurvival.casino.roulette.RouletteStatePacket;
import dev.oneforallsurvival.casino.roulette.RouletteTable;
import dev.oneforallsurvival.casino.roulette.RouletteTables;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.ItemStack;

/**
 * Le tapis de la roulette (cahier du casino, feature 114) : le joueur choisit une valeur de jeton, clique une case pour y
 * poser un jeton (Maj : cinq) et clic droit pour reprendre sa mise sur cette case. Près d'un bord de case il mise à cheval,
 * près d'un coin au carré ({@link RouletteLayout}). Les mises quittent l'inventaire tout de suite, côté serveur. L'état
 * (temps restant, dernier numéro, mises, bornes) arrive du serveur ; un gérant du casino règle ici les mises minimum et
 * maximum. Rien n'est calculé ici : ni le tirage ni les gains.
 */
public final class RouletteScreen extends AbstractContainerScreen<RouletteMenu> {

    private static final String GUI = "gui.oneforallsurvival.casino.roulette.";
    private static final int W = 306;
    private static final int H = 222;
    /** Le coin du tapis dans l'écran (les essais cliquent des cases par leurs coordonnées d'écran). */
    public static final int CLOTH_X = (W - RouletteLayout.WIDTH) / 2;
    public static final int CLOTH_Y = 40;
    private static final int RED = 0xFFA31F24;
    private static final int BLACK = 0xFF16161A;
    private static final int GREEN = 0xFF14693A;
    private static final int FELT = 0xFF0F4A28;
    private static final int LINE = 0xFFB9A56A;
    private static final int[] CHIP_COLORS = {0xFFE8E4D8, 0xFF3F7FD9, 0xFFD9A93A};

    private RouletteStatePacket state;
    private int remaining;
    private ChipValue chip = ChipValue.ONE;
    private final List<Button> manageButtons = new ArrayList<>();

    /** Le dernier état reçu du serveur, ou nul avant le premier (les essais le lisent). */
    public RouletteStatePacket state() {
        return state;
    }

    public RouletteScreen(RouletteMenu menu, Inventory inventory, Component title) {
        super(menu, inventory, title);
        imageWidth = W;
        imageHeight = H;
    }

    /** Appelé par le paquet d'état : retient le nouvel état si c'est l'écran de cette table. */
    public static void accept(RouletteStatePacket packet) {
        if (Minecraft.getInstance().screen instanceof RouletteScreen screen && screen.menu.pos().equals(packet.pos())) {
            screen.state = packet;
            screen.remaining = packet.remaining();
        }
    }

    @Override
    protected void init() {
        super.init();
        titleLabelX = 8;
        titleLabelY = 6;
        manageButtons.clear();
        addRenderableWidget(Button.builder(Component.translatable(GUI + "take_back"), b -> send(RouletteActionPacket.CLEAR_ALL,
                RouletteBet.Kind.STRAIGHT, 0, 0, 0, 0)).bounds(leftPos + W - 8 - 104, topPos + CLOTH_Y + RouletteLayout.HEIGHT + 8, 104, 16)
                .build());
        int y = topPos + H - 22;
        manageButtons.add(addRenderableWidget(Button.builder(Component.literal("-"), b -> limits(-1, 0))
                .bounds(leftPos + 122, y, 14, 14).build()));
        manageButtons.add(addRenderableWidget(Button.builder(Component.literal("+"), b -> limits(1, 0))
                .bounds(leftPos + 168, y, 14, 14).build()));
        manageButtons.add(addRenderableWidget(Button.builder(Component.literal("-"), b -> limits(0, -1))
                .bounds(leftPos + 242, y, 14, 14).build()));
        manageButtons.add(addRenderableWidget(Button.builder(Component.literal("+"), b -> limits(0, 1))
                .bounds(leftPos + 288, y, 14, 14).build()));
    }

    private void limits(int minSign, int maxSign) {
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
        BenchNetwork.CHANNEL.sendToServer(new RouletteActionPacket(menu.pos(), RouletteActionPacket.LIMITS, 0,
                (int) min, (int) max, 0, 0));
    }

    private void send(int action, RouletteBet.Kind kind, int p0, int p1, int chipOrdinal, int count) {
        BenchNetwork.CHANNEL.sendToServer(new RouletteActionPacket(menu.pos(), action, kind.ordinal(), p0, p1,
                chipOrdinal, count));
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
        if (remaining > 0) {
            remaining--;
        }
        boolean manage = state != null && state.manage();
        for (Button button : manageButtons) {
            button.visible = manage;
        }
    }

    // ---------------------------------------------------------------------------------------------
    // Clics
    // ---------------------------------------------------------------------------------------------

    private int chipX(int i) {
        return leftPos + 8 + i * 62;
    }

    private int chipY() {
        return topPos + CLOTH_Y + RouletteLayout.HEIGHT + 6;
    }

    @Override
    public boolean mouseClicked(double mx, double my, int button) {
        for (int i = 0; i < ChipValue.values().length; i++) {
            if (BenchTheme.inside(mx, my, chipX(i), chipY(), 58, 20) && button == 0) {
                chip = ChipValue.values()[i];
                return true;
            }
        }
        int cx = (int) mx - leftPos - CLOTH_X;
        int cy = (int) my - topPos - CLOTH_Y;
        Optional<RouletteBet> bet = RouletteLayout.hit(cx, cy);
        if (bet.isPresent() && (button == 0 || button == 1)) {
            RouletteBet b = bet.get();
            if (button == 0) {
                send(RouletteActionPacket.PLACE, b.kind(), b.wireP0(), b.wireP1(), chip.ordinal(), hasShiftDown() ? 5 : 1);
            } else {
                send(RouletteActionPacket.CLEAR, b.kind(), b.wireP0(), b.wireP1(), 0, 0);
            }
            return true;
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

    static int colorOf(int number) {
        return number == 0 ? GREEN : RouletteBet.isRed(number) ? RED : BLACK;
    }

    private void cell(GuiGraphics g, int x, int y, int w, int h, int color, String label) {
        g.fill(x, y, x + w, y + h, LINE);
        g.fill(x + 1, y + 1, x + w - 1, y + h - 1, color);
        if (label != null && !label.isEmpty()) {
            g.drawString(font, label, x + (w - font.width(label)) / 2, y + (h - 8) / 2 + 1, BenchTheme.TEXT, false);
        }
    }

    @Override
    protected void renderBg(GuiGraphics g, float partialTick, int mx, int my) {
        BenchTheme.plate(g, leftPos, topPos, W, H);
        int ox = leftPos + CLOTH_X;
        int oy = topPos + CLOTH_Y;
        g.fill(ox - 3, oy - 3, ox + RouletteLayout.WIDTH + 3, oy + RouletteLayout.HEIGHT + 3, FELT);
        cell(g, ox, oy, RouletteLayout.ZERO_W, 3 * RouletteLayout.CELL_H, GREEN, "0");
        for (int street = 0; street < RouletteLayout.STREETS; street++) {
            for (int row = 0; row < 3; row++) {
                int n = RouletteLayout.numberAt(street, row);
                cell(g, ox + RouletteLayout.ZERO_W + street * RouletteLayout.CELL_W, oy + row * RouletteLayout.CELL_H,
                        RouletteLayout.CELL_W, RouletteLayout.CELL_H, colorOf(n), String.valueOf(n));
            }
            cell(g, ox + RouletteLayout.ZERO_W + street * RouletteLayout.CELL_W, oy + RouletteLayout.STREET_Y,
                    RouletteLayout.CELL_W, RouletteLayout.STREET_H, FELT, "");
        }
        cell(g, ox, oy + RouletteLayout.STREET_Y, RouletteLayout.ZERO_W, RouletteLayout.STREET_H, FELT, "");
        g.pose().pushPose();
        g.pose().translate(ox + 3, oy + RouletteLayout.STREET_Y + 2, 0);
        g.pose().scale(0.5F, 0.5F, 1.0F);
        g.drawString(font, "0-3", 0, 0, BenchTheme.TEXT_DIM, false);
        g.pose().popPose();
        for (int row = 0; row < 3; row++) {
            cell(g, ox + RouletteLayout.ZERO_W + RouletteLayout.GRID_W, oy + row * RouletteLayout.CELL_H,
                    RouletteLayout.COLUMN_W, RouletteLayout.CELL_H, FELT, "2:1");
        }
        String[] dozens = {Component.translatable(GUI + "dozen1").getString(), Component.translatable(GUI + "dozen2").getString(),
                Component.translatable(GUI + "dozen3").getString()};
        for (int i = 0; i < 3; i++) {
            cell(g, ox + RouletteLayout.ZERO_W + i * 4 * RouletteLayout.CELL_W, oy + RouletteLayout.DOZEN_Y,
                    4 * RouletteLayout.CELL_W, RouletteLayout.ROW_H, FELT, dozens[i]);
        }
        for (int i = 0; i < RouletteLayout.SIMPLE.length; i++) {
            RouletteBet.Kind kind = RouletteLayout.SIMPLE[i];
            int color = kind == RouletteBet.Kind.RED ? RED : kind == RouletteBet.Kind.BLACK ? BLACK : FELT;
            cell(g, ox + RouletteLayout.ZERO_W + i * 2 * RouletteLayout.CELL_W, oy + RouletteLayout.SIMPLE_Y,
                    2 * RouletteLayout.CELL_W, RouletteLayout.ROW_H, color,
                    Component.translatable(GUI + "simple." + kind.name().toLowerCase(Locale.ROOT)).getString());
        }
        RouletteBoards.View board = RouletteBoards.view(menu.pos());
        int myColor = board == null ? -1 : board.packet().myColor();
        if (board != null) {
            // Les mises des autres joueurs : un petit jeton à leur couleur, au coin de la case.
            for (RouletteBoardPacket.Chip other : board.packet().chips()) {
                if (other.color() == myColor) {
                    continue;
                }
                RouletteBet.fromWire(other.kind(), other.p0(), other.p1()).ifPresent(bet -> {
                    int[] c = RouletteLayout.center(bet);
                    int slot = Math.floorMod(other.color(), 4);
                    int x = ox + c[0] + (slot % 2 == 0 ? -7 : 7);
                    int y = oy + c[1] + (slot < 2 ? -6 : 6);
                    g.fill(x - 3, y - 3, x + 3, y + 3, 0xFF000000);
                    g.fill(x - 2, y - 2, x + 2, y + 2, 0xFF000000 | ChipRenderer.color(other.color()));
                });
            }
        }
        if (state != null) {
            for (RouletteStatePacket.Mine mine : state.mine()) {
                RouletteBet.fromWire(mine.kind(), mine.p0(), mine.p1()).ifPresent(bet -> {
                    int[] c = RouletteLayout.center(bet);
                    // Sur les cases larges, le jeton se pose à droite pour ne pas cacher le nom de la case.
                    int dx = bet.kind() == RouletteBet.Kind.DOZEN ? 28
                            : Arrays.asList(RouletteLayout.SIMPLE).contains(bet.kind()) ? 15 : 0;
                    drawStake(g, ox + c[0] + dx, oy + c[1], mine.units());
                    if (myColor >= 0) {
                        // Un liseré à ma couleur : la même que celle de mes jetons sur la table.
                        g.fill(ox + c[0] + dx - 7, oy + c[1] + 5, ox + c[0] + dx + 7, oy + c[1] + 7,
                                0xFF000000 | ChipRenderer.color(myColor));
                    }
                });
            }
            if (state.winning() >= 0 && state.phase() == RouletteTable.Phase.RESULT.ordinal()) {
                int winning = state.winning();
                int[] c = RouletteLayout.center(RouletteBet.straight(winning).orElseThrow());
                int x = ox + c[0];
                int y = oy + c[1];
                int hw = winning == 0 ? RouletteLayout.ZERO_W / 2 : RouletteLayout.CELL_W / 2;
                int hh = winning == 0 ? 3 * RouletteLayout.CELL_H / 2 : RouletteLayout.CELL_H / 2;
                g.fill(x - hw, y - hh, x + hw, y - hh + 2, 0xFFFFFFFF);
                g.fill(x - hw, y + hh - 2, x + hw, y + hh, 0xFFFFFFFF);
                g.fill(x - hw, y - hh, x - hw + 2, y + hh, 0xFFFFFFFF);
                g.fill(x + hw - 2, y - hh, x + hw, y + hh, 0xFFFFFFFF);
            }
        }
        // Les trois jetons à choisir.
        for (int i = 0; i < ChipValue.values().length; i++) {
            ChipValue value = ChipValue.values()[i];
            int x = chipX(i);
            int y = chipY();
            boolean selected = value == chip;
            BenchTheme.well(g, x, y, 58, 20);
            if (selected) {
                g.fill(x, y, x + 58, y + 20, BenchTheme.ROW_SELECTED);
                g.fill(x, y, x + 58, y + 1, BenchTheme.BRASS_LIGHT);
                g.fill(x, y + 19, x + 58, y + 20, BenchTheme.BRASS_LIGHT);
            }
            g.renderItem(new ItemStack(value.item()), x + 2, y + 2);
            g.drawString(font, "x" + held(value), x + 20, y + 6, selected ? BenchTheme.TEXT : BenchTheme.TEXT_DIM, false);
            g.drawString(font, "(" + value.units() + ")", x + 38, y + 6, BenchTheme.TEXT_DIM, false);
        }
    }

    private void drawStake(GuiGraphics g, int x, int y, long units) {
        int color = units >= 25 ? CHIP_COLORS[2] : units >= 5 ? CHIP_COLORS[1] : CHIP_COLORS[0];
        g.fill(x - 7, y - 5, x + 7, y + 5, 0xFF000000);
        g.fill(x - 6, y - 4, x + 6, y + 4, color);
        String text = units >= 1000 ? (units / 1000) + "k" : String.valueOf(units);
        g.pose().pushPose();
        g.pose().translate(x - font.width(text) * 0.3F, y - 2.2F, 0);
        g.pose().scale(0.6F, 0.6F, 1.0F);
        g.drawString(font, text, 0, 0, 0xFF101010, false);
        g.pose().popPose();
    }

    @Override
    protected void renderLabels(GuiGraphics g, int mx, int my) {
        String casino = state == null ? "" : state.casino();
        g.drawString(font, Component.translatable(GUI + "title", casino), titleLabelX, titleLabelY, BenchTheme.TEXT, false);
        if (state == null) {
            return;
        }
        // Ligne d'état : phase, temps restant, dernier numéro.
        RouletteTable.Phase phase = RouletteTable.Phase.values()[Math.max(0, Math.min(state.phase(), 2))];
        Component status;
        int color = BenchTheme.TEXT;
        switch (phase) {
            case BETTING -> status = Component.translatable(GUI + "betting", (remaining + 19) / 20);
            case RESULT -> {
                // Le serveur ne dit le numéro qu'une fois la bille posée.
                if (state.winning() < 0) {
                    status = Component.translatable(GUI + "spinning");
                    break;
                }
                status = Component.translatable(GUI + "result", state.winning(),
                        Component.translatable(GUI + "color." + (state.winning() == 0 ? "green"
                                : RouletteBet.isRed(state.winning()) ? "red" : "black")));
                color = BenchTheme.BRASS_LIGHT;
            }
            default -> {
                status = Component.translatable(GUI + "idle");
                color = BenchTheme.TEXT_DIM;
            }
        }
        g.drawString(font, status, 8, 18, color, false);
        g.drawString(font, Component.translatable(GUI + "players", state.players(), state.tableTotal()), 8, 28,
                BenchTheme.TEXT_DIM, false);
        // Historique, du plus récent au plus ancien, sur la ligne du titre : la ligne d'état dessous prend toute la largeur
        // (« Posez un jeton pour ouvrir les mises. » y passait sous les numéros). Un nom de casino long en montre moins.
        int hx = W - 8;
        int titleEnd = titleLabelX + font.width(Component.translatable(GUI + "title", casino)) + 6;
        List<Integer> history = state.history();
        for (int i = 0; i < history.size() && i < 10; i++) {
            int n = history.get(i);
            String label = String.valueOf(n);
            int w = font.width(label) + 6;
            hx -= w + 2;
            if (hx < titleEnd) {
                break;
            }
            g.fill(hx, 5, hx + w, 15, colorOf(n));
            g.drawString(font, label, hx + 3, 6, BenchTheme.TEXT, false);
        }
        int bottom = CLOTH_Y + RouletteLayout.HEIGHT + 30;
        long mineTotal = state.mine().stream().mapToLong(RouletteStatePacket.Mine::units).sum();
        g.drawString(font, Component.translatable(GUI + "mine", mineTotal), 8, bottom, BenchTheme.TEXT, false);
        g.drawString(font, Component.translatable(GUI + "limits", state.min(), state.max()), 8, bottom + 11,
                BenchTheme.TEXT_DIM, false);
        if (state.lastStaked() >= 0L) {
            g.drawString(font, Component.translatable(GUI + "last", state.lastStaked(), state.lastPaid()), 150, bottom,
                    state.lastPaid() > state.lastStaked() ? BenchTheme.TEXT_OK : BenchTheme.TEXT_DIM, false);
        }
        // Résultat du dernier geste, sur sa propre ligne (jamais sur les boutons).
        if (state.code() > 0) {
            RouletteTables.Outcome[] all = RouletteTables.Outcome.values();
            RouletteTables.Outcome outcome = all[Math.min(state.code() - 1, all.length - 1)];
            if (outcome != RouletteTables.Outcome.DONE) {
                g.drawString(font, Component.translatable(GUI + "notice." + outcome.name().toLowerCase(Locale.ROOT)), 150,
                        bottom + 11, BenchTheme.TEXT_BAD, false);
            }
        }
        if (state.manage()) {
            int y = H - 19;
            g.drawString(font, Component.translatable(GUI + "min"), 8, y, BenchTheme.BRASS_LIGHT, false);
            g.drawString(font, String.valueOf(state.min()), 140 - font.width(String.valueOf(state.min())) / 2 + 12, y,
                    BenchTheme.TEXT, false);
            g.drawString(font, Component.translatable(GUI + "max"), 190, y, BenchTheme.BRASS_LIGHT, false);
            g.drawString(font, String.valueOf(state.max()), 260 - font.width(String.valueOf(state.max())) / 2 + 12, y,
                    BenchTheme.TEXT, false);
        }
    }

    private Component label(RouletteBet bet) {
        int[] n = bet.numbers();
        return switch (bet.kind()) {
            case STRAIGHT -> Component.translatable(GUI + "bet.straight", n[0]);
            case SPLIT -> Component.translatable(GUI + "bet.split", n[0], n[1]);
            case STREET -> Component.translatable(GUI + "bet.street", n[0], n[2]);
            case CORNER -> Component.translatable(GUI + "bet.corner", n[0], n[1], n[2], n[3]);
            case DOZEN -> Component.translatable(GUI + "bet.dozen", bet.wireP0());
            case COLUMN -> Component.translatable(GUI + "bet.column", bet.wireP0());
            default -> Component.translatable(GUI + "simple." + bet.kind().name().toLowerCase(Locale.ROOT));
        };
    }

    @Override
    public void render(GuiGraphics g, int mx, int my, float partialTick) {
        renderBackground(g);
        super.render(g, mx, my, partialTick);
        Optional<RouletteBet> bet = RouletteLayout.hit(mx - leftPos - CLOTH_X, my - topPos - CLOTH_Y);
        if (bet.isPresent()) {
            List<Component> tip = new ArrayList<>();
            tip.add(label(bet.get()));
            tip.add(Component.translatable(GUI + "pays", bet.get().multiplier()).withStyle(net.minecraft.ChatFormatting.GRAY));
            if (state != null) {
                for (RouletteStatePacket.Mine mine : state.mine()) {
                    if (RouletteBet.fromWire(mine.kind(), mine.p0(), mine.p1()).filter(bet.get()::equals).isPresent()) {
                        tip.add(Component.translatable(GUI + "your_stake", mine.units())
                                .withStyle(net.minecraft.ChatFormatting.GOLD));
                    }
                }
            }
            g.renderComponentTooltip(font, tip, mx, my);
        } else {
            renderTooltip(g, mx, my);
        }
    }
}
