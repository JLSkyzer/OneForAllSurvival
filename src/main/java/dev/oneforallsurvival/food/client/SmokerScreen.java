package dev.oneforallsurvival.food.client;

import dev.oneforallsurvival.bench.client.BenchTheme;
import dev.oneforallsurvival.food.SmokerBlockEntity;
import dev.oneforallsurvival.food.SmokerMenu;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.inventory.Slot;

/** L'écran du fumoir à bois : quatre files (aliment, barre, ration), le bois avec sa barre de fumée, le sel. */
public final class SmokerScreen extends AbstractContainerScreen<SmokerMenu> {

    private static final int WIDTH = 176;
    private static final int HEIGHT = 198;

    public SmokerScreen(SmokerMenu menu, Inventory inventory, Component title) {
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

    @Override
    protected void renderBg(GuiGraphics g, float partialTick, int mx, int my) {
        BenchTheme.plate(g, leftPos, topPos, imageWidth, imageHeight);
        BenchTheme.rivets(g, leftPos, topPos, imageWidth, imageHeight);
        for (Slot slot : menu.slots) {
            BenchTheme.slot(g, leftPos + slot.x - 1, topPos + slot.y - 1);
        }
        for (int lane = 0; lane < SmokerBlockEntity.LANES; lane++) {
            int total = menu.total(lane);
            double fraction = total <= 0 ? 0 : (double) menu.progress(lane) / total;
            BenchTheme.progress(g, leftPos + SmokerMenu.LANE_X + lane * SmokerMenu.LANE_DX, topPos + SmokerMenu.INPUT_Y + 21,
                    16, 6, fraction);
        }
        double burn = menu.burnTotal() <= 0 ? 0 : (double) menu.burn() / menu.burnTotal();
        BenchTheme.progress(g, leftPos + SmokerMenu.FUEL_X + 22, topPos + SmokerMenu.FUEL_Y + 5, 44, 8, burn);
    }

    @Override
    protected void renderLabels(GuiGraphics g, int mx, int my) {
        g.drawString(font, title, titleLabelX, titleLabelY, BenchTheme.TEXT, false);
        g.drawString(font, Component.translatable("gui.oneforallsurvival.wood_smoker.wood"), SmokerMenu.FUEL_X,
                SmokerMenu.FUEL_Y - 10, BenchTheme.TEXT_DIM, false);
        g.drawString(font, Component.translatable("gui.oneforallsurvival.wood_smoker.salt"), SmokerMenu.SALT_X,
                SmokerMenu.SALT_Y - 10, BenchTheme.TEXT_DIM, false);
        g.drawString(font, playerInventoryTitle, 8, 104, BenchTheme.TEXT_DIM, false);
    }
}
