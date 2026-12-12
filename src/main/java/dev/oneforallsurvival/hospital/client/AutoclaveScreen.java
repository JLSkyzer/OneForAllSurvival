package dev.oneforallsurvival.hospital.client;

import dev.oneforallsurvival.bench.client.BenchTheme;
import dev.oneforallsurvival.food.client.PotableWaterRendering;
import dev.oneforallsurvival.hospital.sterile.AutoclaveBlockEntity;
import dev.oneforallsurvival.hospital.sterile.AutoclaveMenu;
import dev.oneforallsurvival.hospital.sterile.AutoclaveRules;
import dev.oneforallsurvival.machine.MachineState;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.inventory.Slot;

/**
 * L'écran de l'autoclave : la jauge d'eau potable à gauche, les huit cases d'instruments, les deux cases de bouteille,
 * l'état en toutes lettres (« Rien à stériliser », « Manque d'eau », « Stérilise »...), la barre du cycle, la barre de FE
 * et le nombre d'instruments sales. Il reprend le décor de l'établi ({@link BenchTheme}), comme le dessalinisateur.
 */
public final class AutoclaveScreen extends AbstractContainerScreen<AutoclaveMenu> {

    private static final int WIDTH = 176;
    private static final int HEIGHT = 200;
    private static final int GAUGE_W = 16;
    private static final int GAUGE_H = 64;
    private static final int GAUGE_X = 8;
    private static final int GAUGE_Y = 18;
    private static final int TEXT_X = 34;
    private static final int STATE_Y = 60;
    private static final int CYCLE_Y = 70;
    private static final int CYCLE_W = 84;
    private static final int CYCLE_H = 9;
    private static final int ENERGY_Y = 82;
    private static final int ENERGY_W = 50;
    private static final int ENERGY_H = 9;
    private static final int DIRTY_Y = 94;
    /** Bord droit du texte. */
    private static final int RIGHT = WIDTH - 8;

    public AutoclaveScreen(AutoclaveMenu menu, Inventory inventory, Component title) {
        super(menu, inventory, title);
        imageWidth = WIDTH;
        imageHeight = HEIGHT;
    }

    @Override
    protected void init() {
        super.init();
        titleLabelX = 8;
        titleLabelY = 5;
    }

    @Override
    public void render(GuiGraphics g, int mx, int my, float partialTick) {
        renderBackground(g);
        super.render(g, mx, my, partialTick);
        renderTooltip(g, mx, my);
        if (BenchTheme.inside(mx, my, leftPos + TEXT_X, topPos + ENERGY_Y, ENERGY_W, ENERGY_H)) {
            g.renderTooltip(font, Component.translatable("gui.oneforallsurvival.autoclave.energy", menu.energy(),
                    menu.capacity()), mx, my);
        } else if (BenchTheme.inside(mx, my, leftPos + GAUGE_X, topPos + GAUGE_Y, GAUGE_W, GAUGE_H)) {
            g.renderTooltip(font, Component.translatable("gui.oneforallsurvival.autoclave.water", menu.waterAmount(),
                    AutoclaveBlockEntity.TANK_CAPACITY, menu.waterCost()), mx, my);
        }
    }

    @Override
    protected void renderBg(GuiGraphics g, float partialTick, int mx, int my) {
        BenchTheme.plate(g, leftPos, topPos, imageWidth, imageHeight);
        BenchTheme.rivets(g, leftPos, topPos, imageWidth, imageHeight);
        for (Slot slot : menu.slots) {
            BenchTheme.slot(g, leftPos + slot.x - 1, topPos + slot.y - 1);
        }
        gauge(g, leftPos + GAUGE_X, topPos + GAUGE_Y, menu.waterAmount());
        arrow(g, leftPos + AutoclaveMenu.BOTTLE_X - 1, topPos + AutoclaveMenu.BOTTLE_IN_Y + 17);
        double cycle = menu.cycleLength() <= 0 ? 0 : Math.min(1.0, (double) menu.progress() / menu.cycleLength());
        BenchTheme.progress(g, leftPos + TEXT_X, topPos + CYCLE_Y, CYCLE_W, CYCLE_H, cycle);
        double energy = menu.capacity() <= 0 ? 0 : (double) menu.energy() / menu.capacity();
        BenchTheme.progress(g, leftPos + TEXT_X, topPos + ENERGY_Y, ENERGY_W, ENERGY_H, energy);
    }

    /** Une jauge verticale creuse, remplie par le bas ; une graduation tous les quarts, et un repère au prix d'un cycle. */
    private void gauge(GuiGraphics g, int x, int y, int amount) {
        BenchTheme.well(g, x, y, GAUGE_W, GAUGE_H);
        int inner = GAUGE_H - 2;
        double fraction = Math.max(0, Math.min(1, (double) amount / AutoclaveBlockEntity.TANK_CAPACITY));
        int filled = (int) Math.round(inner * fraction);
        if (filled > 0) {
            g.fill(x + 1, y + 1 + inner - filled, x + GAUGE_W - 1, y + 1 + inner, PotableWaterRendering.TINT);
        }
        for (int quarter = 1; quarter < 4; quarter++) {
            int ty = y + 1 + inner * quarter / 4;
            g.fill(x + GAUGE_W - 5, ty, x + GAUGE_W - 1, ty + 1, BenchTheme.METAL_LIGHT);
        }
        // Le trait du prix d'un cycle : sous lui, la machine ne démarre pas.
        int cost = (int) Math.round(inner * Math.min(1.0, (double) menu.waterCost() / AutoclaveBlockEntity.TANK_CAPACITY));
        g.fill(x + 1, y + 1 + inner - cost, x + 5, y + 2 + inner - cost, BenchTheme.BRASS_DARK);
    }

    /** Une petite flèche en laiton vers le bas, de la bouteille pleine vers la bouteille vide. */
    private static void arrow(GuiGraphics g, int x, int y) {
        g.fill(x + 8, y - 2, x + 10, y + 1, BenchTheme.BRASS_DARK);
        g.fill(x + 7, y + 1, x + 11, y + 2, BenchTheme.BRASS_DARK);
    }

    /** Ce que la machine dit d'elle-même : la panne, le courant, puis la raison de son arrêt. */
    private Component stateName(MachineState state) {
        String key = switch (state) {
            case FAULT -> "fault";
            case NO_POWER -> "no_power";
            case RUNNING -> "running";
            default -> switch (AutoclaveRules.canRun(menu.waterAmount(), menu.waterCost(), menu.dirtyCount() > 0, true)) {
                case NOTHING_DIRTY -> "nothing";
                case NO_WATER -> "no_water";
                default -> "stopped";
            };
        };
        return Component.translatable("gui.oneforallsurvival.autoclave.state." + key);
    }

    @Override
    protected void renderLabels(GuiGraphics g, int mx, int my) {
        g.drawString(font, title, titleLabelX, titleLabelY, BenchTheme.TEXT, false);
        MachineState[] states = MachineState.values();
        MachineState state = states[Math.floorMod(menu.stateOrdinal(), states.length)];
        int color = switch (state) {
            case RUNNING -> BenchTheme.TEXT_OK;
            case FAULT -> BenchTheme.TEXT_BAD;
            default -> BenchTheme.TEXT;
        };
        String stateText = Component.translatable("gui.oneforallsurvival.autoclave.state", stateName(state)).getString();
        g.drawString(font, BenchTheme.ellipsize(font, stateText, RIGHT - TEXT_X), TEXT_X, STATE_Y, color, false);
        int percent = AutoclaveRules.percent(menu.progress(), menu.cycleLength());
        String cycleText = Component.translatable("gui.oneforallsurvival.autoclave.cycle", percent).getString();
        int cycleX = TEXT_X + CYCLE_W + 4;
        g.drawString(font, BenchTheme.ellipsize(font, cycleText, RIGHT - cycleX), cycleX, CYCLE_Y + 1,
                BenchTheme.TEXT_DIM, false);
        int energyX = TEXT_X + ENERGY_W + 4;
        // Le court seulement : le détail est dans l'infobulle de la barre.
        String energy = Component.translatable("gui.oneforallsurvival.autoclave.energy.short", menu.energy()).getString();
        g.drawString(font, BenchTheme.ellipsize(font, energy, RIGHT - energyX), energyX, ENERGY_Y + 1,
                BenchTheme.TEXT_DIM, false);
        String dirty = Component.translatable("gui.oneforallsurvival.autoclave.dirty", menu.dirtyCount()).getString();
        g.drawString(font, BenchTheme.ellipsize(font, dirty, RIGHT - TEXT_X), TEXT_X, DIRTY_Y,
                menu.dirtyCount() > 0 ? BenchTheme.TEXT : BenchTheme.TEXT_DIM, false);
        g.drawString(font, playerInventoryTitle, 8, AutoclaveMenu.INVENTORY_Y - 12, BenchTheme.TEXT_DIM, false);
    }
}
