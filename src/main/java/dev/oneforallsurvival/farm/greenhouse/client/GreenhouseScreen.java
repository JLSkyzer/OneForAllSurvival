package dev.oneforallsurvival.farm.greenhouse.client;

import dev.oneforallsurvival.bench.client.BenchTheme;
import dev.oneforallsurvival.farm.greenhouse.GreenhouseControllerBlockEntity;
import dev.oneforallsurvival.farm.greenhouse.GreenhouseControllerMenu;
import dev.oneforallsurvival.farm.greenhouse.GreenhouseScan;
import dev.oneforallsurvival.machine.MachineState;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Inventory;

/**
 * L'écran du contrôleur de serre, au décor de l'établi : l'état de la machine, ce que dit le relevé du volume (complète, ou
 * où est l'ouverture), les cases et les cultures, la barre de FE, la barre d'eau potable et l'usure. Les nombres viennent du
 * serveur par le menu.
 */
public final class GreenhouseScreen extends AbstractContainerScreen<GreenhouseControllerMenu> {

    private static final int WIDTH = 176;
    private static final int HEIGHT = 124;
    private static final int RIGHT = WIDTH - 8;
    // Le libellé le plus long (« Eau potable ») tient avant la barre ; la valeur (« 2028/3000 ») tient après.
    private static final int BAR_X = 70;
    private static final int BAR_W = 38;
    private static final int BAR_H = 9;
    private static final int ENERGY_Y = 78;
    private static final int WATER_Y = 94;

    public GreenhouseScreen(GreenhouseControllerMenu menu, Inventory inventory, Component title) {
        super(menu, inventory, title);
        imageWidth = WIDTH;
        imageHeight = HEIGHT;
    }

    @Override
    protected void init() {
        super.init();
        titleLabelX = 8;
        titleLabelY = 6;
    }

    @Override
    public void render(GuiGraphics g, int mx, int my, float partialTick) {
        renderBackground(g);
        super.render(g, mx, my, partialTick);
        renderTooltip(g, mx, my);
    }

    private double fraction(int index, int capacityIndexOrFixed) {
        int capacity = capacityIndexOrFixed < 0 ? -capacityIndexOrFixed : menu.value(capacityIndexOrFixed);
        return capacity <= 0 ? 0 : Math.min(1.0, (double) menu.value(index) / capacity);
    }

    @Override
    protected void renderBg(GuiGraphics g, float partialTick, int mx, int my) {
        BenchTheme.plate(g, leftPos, topPos, imageWidth, imageHeight);
        BenchTheme.rivets(g, leftPos, topPos, imageWidth, imageHeight);
        BenchTheme.progress(g, leftPos + BAR_X, topPos + ENERGY_Y, BAR_W, BAR_H,
                fraction(GreenhouseControllerBlockEntity.DATA_ENERGY, GreenhouseControllerBlockEntity.DATA_CAPACITY));
        BenchTheme.progress(g, leftPos + BAR_X, topPos + WATER_Y, BAR_W, BAR_H,
                fraction(GreenhouseControllerBlockEntity.DATA_WATER, -GreenhouseControllerBlockEntity.TANK_CAPACITY));
    }

    @Override
    protected void renderLabels(GuiGraphics g, int mx, int my) {
        g.drawString(font, title, titleLabelX, titleLabelY, BenchTheme.TEXT, false);
        MachineState[] states = MachineState.values();
        MachineState state = states[Math.floorMod(menu.value(GreenhouseControllerBlockEntity.DATA_STATE), states.length)];
        int color = switch (state) {
            case RUNNING -> BenchTheme.TEXT_OK;
            case FAULT -> BenchTheme.TEXT_BAD;
            default -> BenchTheme.TEXT;
        };
        label(g, Component.translatable("gui.oneforallsurvival.greenhouse.state",
                Component.translatable("gui.oneforallsurvival.greenhouse.state." + state.getSerializedName())), 8, 20, color);
        GreenhouseScan.Status status = menu.status();
        BlockPos at = menu.openingAt();
        Component line = switch (status) {
            case COMPLETE -> Component.translatable("gui.oneforallsurvival.greenhouse.status.complete");
            case OPEN, ROOF_NOT_GLASS -> Component.translatable(
                    "gui.oneforallsurvival.greenhouse.status." + status.key(), at.getX(), at.getY(), at.getZ());
            case TOO_BIG -> Component.translatable("gui.oneforallsurvival.greenhouse.status.too_big",
                    "16 x 16 x 8");
            case NO_SPACE -> Component.translatable("gui.oneforallsurvival.greenhouse.status.no_space");
        };
        // Les coordonnées de l'ouverture ne tiennent pas toujours sur une ligne : on passe à la ligne, jamais de points de suspension.
        g.drawWordWrap(font, line, 8, 34, RIGHT - 8, status == GreenhouseScan.Status.COMPLETE ? BenchTheme.TEXT_OK : BenchTheme.TEXT_BAD);
        if (status == GreenhouseScan.Status.COMPLETE) {
            label(g, Component.translatable("gui.oneforallsurvival.greenhouse.contents",
                    menu.value(GreenhouseControllerBlockEntity.DATA_CELLS),
                    menu.value(GreenhouseControllerBlockEntity.DATA_CROPS)), 8, 48, BenchTheme.TEXT_DIM);
        }
        int tenths = menu.value(GreenhouseControllerBlockEntity.DATA_MULTIPLIER);
        label(g, Component.translatable("gui.oneforallsurvival.greenhouse.growth", tenths / 10 + "," + tenths % 10), 8, 62,
                state == MachineState.RUNNING ? BenchTheme.TEXT_OK : BenchTheme.TEXT_DIM);
        g.drawString(font, Component.translatable("gui.oneforallsurvival.greenhouse.energy_label"), 8, ENERGY_Y + 1,
                BenchTheme.TEXT_DIM, false);
        g.drawString(font, Component.translatable("gui.oneforallsurvival.greenhouse.water_label"), 8, WATER_Y + 1,
                BenchTheme.TEXT_DIM, false);
        String energy = menu.value(GreenhouseControllerBlockEntity.DATA_ENERGY) + "/"
                + menu.value(GreenhouseControllerBlockEntity.DATA_CAPACITY);
        g.drawString(font, energy, BAR_X + BAR_W + 4, ENERGY_Y + 1, BenchTheme.TEXT_DIM, false);
        String water = menu.value(GreenhouseControllerBlockEntity.DATA_WATER) + " mB";
        g.drawString(font, water, BAR_X + BAR_W + 4, WATER_Y + 1, BenchTheme.TEXT_DIM, false);
        label(g, Component.translatable("gui.oneforallsurvival.greenhouse.condition",
                menu.value(GreenhouseControllerBlockEntity.DATA_CONDITION)), 8, 110, BenchTheme.TEXT_DIM);
    }

    private void label(GuiGraphics g, Component text, int x, int y, int color) {
        g.drawString(font, BenchTheme.ellipsize(font, text.getString(), RIGHT - x), x, y, color, false);
    }
}
