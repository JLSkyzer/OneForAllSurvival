package dev.oneforallsurvival.hospital.client;

import dev.oneforallsurvival.bench.BenchNetwork;
import dev.oneforallsurvival.bench.client.BenchStyle;
import dev.oneforallsurvival.bench.client.BenchTheme;
import dev.oneforallsurvival.hospital.HospitalPackets;
import dev.oneforallsurvival.hospital.station.StationMenu;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.inventory.Slot;

/**
 * L'écran de la centrifugeuse et du purificateur, dans l'habillage du médecin (blanc, vert d'eau, croix rouge) : deux
 * cases d'entrée à gauche, deux cases de sortie à droite, entre elles la barre du traitement, dessous un seul état en
 * toutes lettres (vide, prêt, en cours, en pause sans courant, terminé) et le bouton « Lancer ». Tout ce qui est
 * affiché vient du serveur ; le bouton n'envoie qu'une demande (le serveur vérifie le rôle, le courant et les cases).
 */
public final class StationScreen extends AbstractContainerScreen<StationMenu> {

    private static final String KEY = "gui.oneforallsurvival.station.";
    private static final int WIDTH = 176;
    private static final int HEIGHT = 200;
    private static final int BAR_X = 52;
    private static final int BAR_W = 72;
    private static final int BAR_Y = 42;
    private static final int BAR_H = 11;
    private static final int STATUS_Y = 72;
    private static final int BUTTON_X = 52;
    private static final int BUTTON_Y = 84;
    private static final int BUTTON_W = 72;
    private static final int BUTTON_H = 16;
    private static final int RIGHT = WIDTH - 8;

    private final BenchStyle style = BenchStyle.DOCTOR;

    public StationScreen(StationMenu menu, Inventory inventory, Component title) {
        super(menu, inventory, title);
        imageWidth = WIDTH;
        imageHeight = HEIGHT;
    }

    @Override
    protected void init() {
        super.init();
        titleLabelX = 8;
        titleLabelY = 6;
        inventoryLabelY = StationMenu.INVENTORY_Y - 11;
    }

    private boolean canPress() {
        return menu.ready() && !menu.running();
    }

    private boolean overButton(double mx, double my) {
        return BenchTheme.inside(mx, my, leftPos + BUTTON_X, topPos + BUTTON_Y, BUTTON_W, BUTTON_H);
    }

    @Override
    public boolean mouseClicked(double mx, double my, int button) {
        if (button == 0 && canPress() && overButton(mx, my)) {
            BenchNetwork.CHANNEL.sendToServer(new HospitalPackets.Action(menu.pos(), HospitalPackets.ACTION_START));
            return true;
        }
        return super.mouseClicked(mx, my, button);
    }

    @Override
    public void render(GuiGraphics g, int mx, int my, float partialTick) {
        renderBackground(g);
        super.render(g, mx, my, partialTick);
        renderTooltip(g, mx, my);
    }

    @Override
    protected void renderBg(GuiGraphics g, float partialTick, int mx, int my) {
        style.plate(g, leftPos, topPos, imageWidth, imageHeight);
        style.rivets(g, leftPos, topPos, imageWidth, imageHeight);
        for (Slot slot : menu.slots) {
            style.slot(g, leftPos + slot.x - 1, topPos + slot.y - 1);
        }
        // Les entrées verrouillées pendant le traitement : un voile sur leurs cases.
        if (menu.running()) {
            for (int i = 0; i < StationMenu.INPUTS; i++) {
                Slot slot = menu.slots.get(i);
                g.fill(leftPos + slot.x, topPos + slot.y, leftPos + slot.x + 16, topPos + slot.y + 16, 0x6657777B);
            }
        }
        double fraction = menu.total() <= 0 ? 0 : Math.min(1.0, (double) menu.progress() / menu.total());
        style.progress(g, leftPos + BAR_X, topPos + BAR_Y, BAR_W, BAR_H, fraction);
        style.button(g, font, leftPos + BUTTON_X, topPos + BUTTON_Y, BUTTON_W, BUTTON_H,
                Component.translatable(KEY + "start").getString(), canPress() && overButton(mx, my),
                canPress(), true);
    }

    /** Ce que la machine dit d'elle-même, en une ligne : la clé, la couleur et la valeur éventuelle. */
    private record Status(String key, int color, Object[] args) {}

    private Status status() {
        BenchStyle.Colors c = style.colors();
        int remaining = Math.max(0, menu.total() - menu.progress());
        int seconds = (remaining + 19) / 20;
        if (menu.running()) {
            return menu.powered()
                    ? new Status("running", c.textOk(), new Object[] {seconds})
                    : new Status("paused", c.textBad(), new Object[] {seconds});
        }
        boolean outputs = !menu.slots.get(2).getItem().isEmpty() || !menu.slots.get(3).getItem().isEmpty();
        boolean inputs = !menu.slots.get(0).getItem().isEmpty() || !menu.slots.get(1).getItem().isEmpty();
        if (outputs) {
            return new Status("done", c.textOk(), new Object[0]);
        }
        if (menu.ready()) {
            return new Status("ready", c.text(), new Object[0]);
        }
        return new Status(inputs ? "invalid" : "empty", c.textDim(), new Object[0]);
    }

    @Override
    protected void renderLabels(GuiGraphics g, int mx, int my) {
        BenchStyle.Colors c = style.colors();
        g.drawString(font, BenchTheme.ellipsize(font, title.getString(), WIDTH - 16), titleLabelX, titleLabelY, c.title(),
                false);
        g.drawString(font, Component.translatable(KEY + "inputs"), StationMenu.IN_X - 4, StationMenu.IN_Y - 11, c.textDim(),
                false);
        String outputs = Component.translatable(KEY + "outputs").getString();
        g.drawString(font, outputs, StationMenu.OUT_X + 18 - font.width(outputs) + 4, StationMenu.IN_Y - 11, c.textDim(),
                false);
        if (menu.total() > 0) {
            int percent = Math.min(100, menu.progress() * 100 / menu.total());
            String text = Component.translatable(KEY + "percent", percent).getString();
            g.drawString(font, text, BAR_X + (BAR_W - font.width(text)) / 2, BAR_Y + 2, c.barText(), c.barTextShadow());
        }
        Status status = status();
        String line = Component.translatable(KEY + "status." + status.key(), status.args()).getString();
        int width = RIGHT - 8;
        String shown = BenchTheme.ellipsize(font, line, width);
        g.drawString(font, shown, (WIDTH - font.width(shown)) / 2, STATUS_Y, status.color(), false);
        g.drawString(font, playerInventoryTitle, 8, inventoryLabelY, c.textDim(), false);
    }
}
