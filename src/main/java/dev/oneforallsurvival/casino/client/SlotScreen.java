package dev.oneforallsurvival.casino.client;

import dev.oneforallsurvival.bench.BenchNetwork;
import dev.oneforallsurvival.bench.client.BenchTheme;
import dev.oneforallsurvival.casino.ChipValue;
import dev.oneforallsurvival.casino.slots.SlotActionPacket;
import dev.oneforallsurvival.casino.slots.SlotMachines;
import dev.oneforallsurvival.casino.slots.SlotMenu;
import dev.oneforallsurvival.casino.slots.SlotReels;
import dev.oneforallsurvival.casino.slots.SlotStatePacket;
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
 * La machine à sous (cahier du casino, feature 120) : le jackpot en haut, les trois rouleaux au milieu, puis la mise à composer
 * avec des jetons (clic : un jeton, Maj + clic : cinq, clic droit : en retirer un) et le levier. Rien n'est décidé ici : les
 * rouleaux se calculent à rebours depuis les cases d'arrêt que le serveur a déjà tirées, le gain et la cagnotte viennent du
 * serveur.
 */
public final class SlotScreen extends AbstractContainerScreen<SlotMenu> {

    private static final String GUI = "gui.oneforallsurvival.casino.slots.";
    public static final int W = 256;
    public static final int H = 238;
    private static final int PANEL_X = 14;
    private static final int PANEL_Y = 44;
    private static final int PANEL_W = W - 28;
    private static final int PANEL_H = 84;
    private static final int REEL_W = 56;
    private static final int REEL_H = 70;
    private static final int REEL_GAP = 12;
    private static final int REEL_X0 = (W - (3 * REEL_W + 2 * REEL_GAP)) / 2;
    private static final int REEL_Y = PANEL_Y + 7;
    private static final int CHIP_Y = 156;
    private static final int[] CHIP_COLORS = {0xFFE8E4D8, 0xFF3F7FD9, 0xFFD9A93A};

    private final List<Button> manageButtons = new ArrayList<>();
    private Button pullButton;
    private Button clearButton;
    /** Les jetons de la mise en préparation, par valeur. */
    private final int[] stake = new int[ChipValue.values().length];

    public SlotScreen(SlotMenu menu, Inventory inventory, Component title) {
        super(menu, inventory, title);
        imageWidth = W;
        imageHeight = H;
    }

    /** Le dernier état reçu du serveur pour cette machine, ou nul avant le premier (les essais le lisent). */
    public SlotStatePacket state() {
        SlotClient.View view = view();
        return view == null ? null : view.packet();
    }

    private SlotClient.View view() {
        return SlotClient.view(menu.pos());
    }

    /** La mise en préparation, en unités de jeton (les essais la lisent). */
    public long stakeUnits() {
        long total = 0L;
        for (ChipValue value : ChipValue.values()) {
            total += stake[value.ordinal()] * value.units();
        }
        return total;
    }

    public Button pullButton() {
        return pullButton;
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
        pullButton = addRenderableWidget(Button.builder(Component.translatable(GUI + "pull"), b -> pull())
                .bounds(leftPos + 8, topPos + 196, 120, 18).build());
        clearButton = addRenderableWidget(Button.builder(Component.translatable(GUI + "clear"), b -> {
            for (int i = 0; i < stake.length; i++) {
                stake[i] = 0;
            }
            refresh();
        }).bounds(leftPos + 134, topPos + 196, 114, 18).build());
        int y = topPos + 218;
        manageButtons.add(addRenderableWidget(Button.builder(Component.literal("-"), b -> limits(-1, 0))
                .bounds(leftPos + 62, y, 14, 14).build()));
        manageButtons.add(addRenderableWidget(Button.builder(Component.literal("+"), b -> limits(1, 0))
                .bounds(leftPos + 104, y, 14, 14).build()));
        manageButtons.add(addRenderableWidget(Button.builder(Component.literal("-"), b -> limits(0, -1))
                .bounds(leftPos + 164, y, 14, 14).build()));
        manageButtons.add(addRenderableWidget(Button.builder(Component.literal("+"), b -> limits(0, 1))
                .bounds(leftPos + 212, y, 14, 14).build()));
        refresh();
    }

    /** Les boutons suivent l'état : le levier tant que la machine est libre et la mise composée. */
    public void refresh() {
        SlotStatePacket state = state();
        if (pullButton == null) {
            return;
        }
        boolean busy = state != null && state.spinning();
        pullButton.active = !busy && stakeUnits() > 0L;
        clearButton.active = !busy && stakeUnits() > 0L;
        boolean manage = state != null && state.manage();
        for (Button button : manageButtons) {
            button.visible = manage;
        }
    }

    private void pull() {
        BenchNetwork.CHANNEL.sendToServer(new SlotActionPacket(menu.pos(), SlotActionPacket.PULL,
                stake[ChipValue.ONE.ordinal()], stake[ChipValue.FIVE.ordinal()], stake[ChipValue.TWENTY_FIVE.ordinal()]));
    }

    private void limits(int minSign, int maxSign) {
        SlotStatePacket state = state();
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
        BenchNetwork.CHANNEL.sendToServer(new SlotActionPacket(menu.pos(), SlotActionPacket.LIMITS, (int) min, (int) max, 0));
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
        // La mise en préparation ne dépasse jamais ce qui reste dans l'inventaire (après un tour payé par exemple).
        for (ChipValue value : ChipValue.values()) {
            stake[value.ordinal()] = Math.min(stake[value.ordinal()], held(value));
        }
        refresh();
    }

    // ---------------------------------------------------------------------------------------------
    // Clics
    // ---------------------------------------------------------------------------------------------

    private int chipX(int i) {
        return leftPos + 8 + i * 82;
    }

    /** Le milieu de la zone du jeton {@code i} (écran absolu) : les essais d'interface y cliquent comme un joueur. */
    public int[] chipCenter(int i) {
        return new int[] {chipX(i) + 39, topPos + CHIP_Y + 9};
    }

    @Override
    public boolean mouseClicked(double mx, double my, int button) {
        SlotStatePacket state = state();
        boolean busy = state != null && state.spinning();
        for (int i = 0; i < ChipValue.values().length; i++) {
            if (BenchTheme.inside(mx, my, chipX(i), topPos + CHIP_Y, 78, 18) && (button == 0 || button == 1)) {
                ChipValue value = ChipValue.values()[i];
                if (!busy) {
                    int delta = button == 1 ? -1 : hasShiftDown() ? 5 : 1;
                    stake[i] = Math.max(0, Math.min(Math.min(SlotMachines.MAX_CHIPS_PER_VALUE, held(value)), stake[i] + delta));
                    refresh();
                }
                return true;
            }
        }
        return super.mouseClicked(mx, my, button);
    }

    // ---------------------------------------------------------------------------------------------
    // Dessin
    // ---------------------------------------------------------------------------------------------

    @Override
    protected void renderBg(GuiGraphics g, float partialTick, int mx, int my) {
        BenchTheme.plate(g, leftPos, topPos, W, H);
        int px = leftPos + PANEL_X;
        int py = topPos + PANEL_Y;
        g.fill(px - 2, py - 2, px + PANEL_W + 2, py + PANEL_H + 2, 0xFF3A0E12);
        g.fill(px, py, px + PANEL_W, py + PANEL_H, 0xFF14090B);
        SlotClient.View view = view();
        for (int reel = 0; reel < SlotReels.REELS; reel++) {
            int x = leftPos + REEL_X0 + reel * (REEL_W + REEL_GAP);
            int y = topPos + REEL_Y;
            // Avant le premier état reçu, les rouleaux sont posés sur la première prune de la bande.
            float position = view == null ? 1F : view.reelPosition(reel, partialTick);
            SlotClient.blitReel(g, position, x, y, REEL_W, REEL_H);
            g.renderOutline(x - 1, y - 1, REEL_W + 2, REEL_H + 2, BenchTheme.BRASS_DARK);
        }
        // La ligne de gain, au milieu des fenêtres.
        int lineY = topPos + REEL_Y + REEL_H / 2;
        g.fill(leftPos + REEL_X0 - 4, lineY, leftPos + REEL_X0 + 3 * REEL_W + 2 * REEL_GAP + 4, lineY + 1, 0xCCF0614F);
        // Les trois jetons à choisir.
        for (int i = 0; i < ChipValue.values().length; i++) {
            ChipValue value = ChipValue.values()[i];
            int x = chipX(i);
            int y = topPos + CHIP_Y;
            boolean used = stake[i] > 0;
            BenchTheme.well(g, x, y, 78, 18);
            if (used) {
                g.fill(x, y, x + 78, y + 18, BenchTheme.ROW_SELECTED);
                g.fill(x, y, x + 78, y + 1, BenchTheme.BRASS_LIGHT);
                g.fill(x, y + 17, x + 78, y + 18, BenchTheme.BRASS_LIGHT);
            }
            g.renderItem(new ItemStack(value.item()), x + 2, y + 1);
            g.drawString(font, "+" + stake[i], x + 22, y + 5, used ? BenchTheme.TEXT : BenchTheme.TEXT_DIM, false);
            g.drawString(font, "(" + held(value) + ")", x + 44, y + 5, BenchTheme.TEXT_DIM, false);
        }
    }

    @Override
    protected void renderLabels(GuiGraphics g, int mx, int my) {
        SlotClient.View view = view();
        SlotStatePacket state = view == null ? null : view.packet();
        g.drawString(font, Component.translatable(GUI + "title", state == null ? "" : state.casino()), titleLabelX, titleLabelY,
                BenchTheme.TEXT, false);
        if (state == null) {
            return;
        }
        // Le jackpot, en haut, bien lisible.
        Component jackpot = Component.translatable(GUI + "jackpot", state.pool());
        g.drawString(font, jackpot, (W - font.width(jackpot)) / 2, 18, BenchTheme.BRASS_LIGHT, false);
        Component rule = Component.translatable(GUI + "jackpot_rule", state.fullStake());
        g.drawString(font, rule, (W - font.width(rule)) / 2, 29, BenchTheme.TEXT_DIM, false);
        // Le résultat du tour, sous les rouleaux.
        Component status;
        int color = BenchTheme.TEXT;
        float partial = minecraft == null ? 0F : minecraft.getFrameTime();
        if (state.spinning() && !view.resultShown(partial)) {
            status = Component.translatable(GUI + "spinning");
            color = BenchTheme.TEXT_DIM;
        } else if (state.spinning()) {
            if (state.jackpot()) {
                status = Component.translatable(GUI + "jackpot_won", state.paid());
                color = BenchTheme.BRASS_LIGHT;
            } else if (state.multiple() > 0) {
                status = Component.translatable(GUI + "win", state.multiple(), state.paid());
                color = BenchTheme.TEXT_OK;
            } else {
                status = Component.translatable(GUI + "lose");
                color = BenchTheme.TEXT_BAD;
            }
        } else if (state.lastStaked() >= 0L) {
            status = Component.translatable(GUI + "last", state.lastStaked(), state.lastPaid());
            color = state.lastPaid() > state.lastStaked() ? BenchTheme.TEXT_OK : BenchTheme.TEXT_DIM;
        } else {
            status = Component.translatable(GUI + "idle");
            color = BenchTheme.TEXT_DIM;
        }
        g.drawString(font, status, (W - font.width(status)) / 2, 136, color, false);
        // Résultat du dernier geste, sur sa propre ligne (jamais sur les boutons).
        if (state.code() > 0) {
            SlotMachines.Outcome[] all = SlotMachines.Outcome.values();
            SlotMachines.Outcome outcome = all[Math.min(state.code() - 1, all.length - 1)];
            if (outcome != SlotMachines.Outcome.DONE) {
                Component text = Component.translatable(GUI + "notice." + outcome.name().toLowerCase(Locale.ROOT));
                g.drawString(font, text, (W - font.width(text)) / 2, 146, BenchTheme.TEXT_BAD, false);
            }
        }
        g.drawString(font, Component.translatable(GUI + "stake", stakeUnits()), 8, 178, BenchTheme.TEXT, false);
        Component limits = Component.translatable(GUI + "limits", state.min(), state.max());
        g.drawString(font, limits, W - 8 - font.width(limits), 178, BenchTheme.TEXT_DIM, false);
        Component rtp = Component.translatable(GUI + "return", String.format(Locale.ROOT, "%.1f",
                state.returnTenThousandths() / 100.0D));
        if (state.manage()) {
            int y = 222;
            g.drawString(font, Component.translatable(GUI + "min"), 8, y, BenchTheme.BRASS_LIGHT, false);
            String min = String.valueOf(state.min());
            g.drawString(font, min, 90 - font.width(min) / 2, y, BenchTheme.TEXT, false);
            g.drawString(font, Component.translatable(GUI + "max"), 128, y, BenchTheme.BRASS_LIGHT, false);
            String max = String.valueOf(state.max());
            g.drawString(font, max, 195 - font.width(max) / 2, y, BenchTheme.TEXT, false);
        } else {
            g.drawString(font, rtp, 8, 222, BenchTheme.TEXT_DIM, false);
        }
    }

    @Override
    public void render(GuiGraphics g, int mx, int my, float partialTick) {
        renderBackground(g);
        super.render(g, mx, my, partialTick);
        renderTooltip(g, mx, my);
    }
}
