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
 * demande sa confiscation ; aucun autre clic ne fait rien. Aux couleurs du métier : bleu nuit, gris acier, accent
 * jaune.
 */
public final class SearchScreen extends AbstractContainerScreen<SearchMenu> {

    private static final String KEY = "gui.oneforallsurvival.police.search.";
    // Les couleurs du métier : bleu nuit, gris acier, accent jaune.
    private static final int OUTLINE = 0xFF05070D;
    private static final int PANEL_TOP = 0xF61B2744;
    private static final int PANEL_BOTTOM = 0xF60F1730;
    private static final int BAND = 0xFF0A1022;
    private static final int STEEL_LIGHT = 0xFFA9B4C6;
    private static final int STEEL = 0xFF6F7B91;
    private static final int STEEL_DARK = 0xFF3A4358;
    private static final int SLOT = 0xFF2B3650;
    private static final int WHITE = 0xFFF2F4F8;
    private static final int DIM = 0xFFC4CCDC;
    private static final int ACCENT = 0xFFF2C53D;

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
        int x = leftPos;
        int y = topPos;
        int right = x + imageWidth;
        int bottom = y + imageHeight;
        g.fill(x - 1, y - 1, right + 1, bottom + 1, OUTLINE);
        // Un cadre d'acier à biseau, clair en haut et à gauche.
        g.fill(x, y, right, bottom, STEEL_DARK);
        g.fill(x, y, right - 1, bottom - 1, STEEL_LIGHT);
        g.fill(x + 1, y + 1, right - 1, bottom - 1, STEEL);
        g.fillGradient(x + 2, y + 2, right - 2, bottom - 2, PANEL_TOP, PANEL_BOTTOM);
        g.fill(x + 2, y + 2, right - 2, y + 15, BAND);
        tape(g, x + 2, y + 15, right - 2);
        tape(g, x + 4, y + 128, right - 4);
        for (int[] rivet : new int[][] {{4, 4}, {imageWidth - 6, 4}, {4, imageHeight - 6},
                {imageWidth - 6, imageHeight - 6}}) {
            g.fill(x + rivet[0], y + rivet[1], x + rivet[0] + 2, y + rivet[1] + 2, STEEL_DARK);
            g.fill(x + rivet[0], y + rivet[1], x + rivet[0] + 1, y + rivet[1] + 1, STEEL_LIGHT);
        }
        for (Slot slot : menu.slots) {
            int sx = x + slot.x;
            int sy = y + slot.y;
            g.fill(sx - 1, sy - 1, sx + 17, sy + 17, STEEL);
            g.fill(sx - 1, sy - 1, sx + 16, sy + 16, OUTLINE);
            g.fill(sx, sy, sx + 16, sy + 16, SLOT);
        }
        badge(g, x + imageWidth - 30, y + SearchMenu.WORN_Y);
    }

    /** Le ruban de balisage : tirets jaunes et noirs, deux pixels de haut. */
    private static void tape(GuiGraphics g, int from, int y, int to) {
        g.fill(from, y, to, y + 2, OUTLINE);
        for (int x = from; x < to; x += 8) {
            g.fill(x, y, Math.min(x + 4, to), y + 1, ACCENT);
            g.fill(x + 1, y + 1, Math.min(x + 5, to), y + 2, ACCENT);
        }
    }

    /** L'écusson du métier, dans le vide à droite de la seconde main : jaune, étoile bleu nuit. */
    private static void badge(GuiGraphics g, int x, int y) {
        int[] half = {8, 8, 8, 8, 8, 8, 8, 7, 7, 6, 5, 4, 3, 2, 1};
        for (int row = 0; row < half.length; row++) {
            g.fill(x + 8 - half[row], y + row, x + 8 + half[row], y + row + 1, ACCENT);
        }
        String[] star = {"...##...", "...##...", "########", ".######.", "..####..", ".##..##.", ".#....#."};
        for (int row = 0; row < star.length; row++) {
            for (int col = 0; col < star[row].length(); col++) {
                if (star[row].charAt(col) == '#') {
                    g.fill(x + 4 + col, y + 3 + row, x + 5 + col, y + 4 + row, BAND);
                }
            }
        }
    }

    @Override
    protected void renderLabels(GuiGraphics g, int mx, int my) {
        // Un long libellé de métier devant un long pseudo : le titre rétrécit pour tenir dans le cadre.
        int room = imageWidth - 2 * SearchMenu.SLOT_X;
        float scale = Math.min(1.0F, (float) room / Math.max(1, font.width(title)));
        g.pose().pushPose();
        g.pose().translate(SearchMenu.SLOT_X, 6 + 4 * (1 - scale), 0);
        g.pose().scale(scale, scale, 1.0F);
        g.drawString(font, title, 0, 0, WHITE, false);
        g.pose().popPose();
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
