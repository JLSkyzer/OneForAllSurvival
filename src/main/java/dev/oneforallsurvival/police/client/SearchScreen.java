package dev.oneforallsurvival.police.client;

import dev.oneforallsurvival.police.SearchMenu;
import dev.oneforallsurvival.police.SearchService;
import java.util.Locale;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.inventory.ClickType;
import net.minecraft.world.inventory.Slot;

/**
 * La fouille chez le policier : les cases du fouillé en haut, les siennes en bas. Un clic gauche sur un objet du fouillé
 * demande sa confiscation ; aucun autre clic ne fait rien. Aspect provisoire (les visuels sont à la tâche 10).
 */
public final class SearchScreen extends AbstractContainerScreen<SearchMenu> {

    private static final String KEY = "gui.oneforallsurvival.police.search.";
    private static final int PANEL = 0xF0141A22;
    private static final int EDGE = 0xFFB8C4D8;
    private static final int SLOT = 0xFF2A3342;
    private static final int WHITE = 0xFFF2F4F8;
    private static final int DIM = 0xFFC4CCDC;
    private static final int ACCENT = 0xFFF0C040;

    public SearchScreen(SearchMenu menu, Inventory inventory, Component title) {
        super(menu, inventory, title);
        imageWidth = 2 * SearchMenu.SLOT_X + 9 * SearchMenu.SLOT_PITCH - 2;
        imageHeight = SearchMenu.OWN_HOTBAR_Y + 24;
    }

    @Override
    public void render(GuiGraphics g, int mx, int my, float partialTick) {
        renderBackground(g);
        super.render(g, mx, my, partialTick);
        renderTooltip(g, mx, my);
    }

    @Override
    protected void renderBg(GuiGraphics g, float partialTick, int mx, int my) {
        g.fill(leftPos, topPos, leftPos + imageWidth, topPos + imageHeight, PANEL);
        g.renderOutline(leftPos, topPos, imageWidth, imageHeight, EDGE);
        for (Slot slot : menu.slots) {
            g.fill(leftPos + slot.x - 1, topPos + slot.y - 1, leftPos + slot.x + 17, topPos + slot.y + 17, SLOT);
        }
        g.fill(leftPos + 4, topPos + 128, leftPos + imageWidth - 4, topPos + 129, EDGE);
    }

    @Override
    protected void renderLabels(GuiGraphics g, int mx, int my) {
        g.drawString(font, title, SearchMenu.SLOT_X, 6, WHITE, false);
        SearchService.Outcome status = menu.status();
        Component line = Component.translatable(
                KEY + (status == null ? "hint" : "status." + status.name().toLowerCase(Locale.ROOT)));
        int color = status == null ? DIM : ACCENT;
        g.drawString(font, font.plainSubstrByWidth(line.getString(), imageWidth - 2 * SearchMenu.SLOT_X),
                SearchMenu.SLOT_X, 118, color, false);
        g.drawString(font, Component.translatable(KEY + "yours"), SearchMenu.SLOT_X, 130, DIM, false);
    }

    /** Seul un clic gauche sur une case remplie du fouillé part au serveur. */
    @Override
    protected void slotClicked(Slot slot, int slotId, int button, ClickType type) {
        Minecraft mc = Minecraft.getInstance();
        if (slot == null || type != ClickType.PICKUP || button != 0 || slot.index >= SearchMenu.TARGET_SLOTS
                || !slot.hasItem() || mc.gameMode == null) {
            return;
        }
        mc.getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.UI_BUTTON_CLICK, 1.0F));
        mc.gameMode.handleInventoryButtonClick(menu.containerId, slot.index);
    }
}
