package dev.oneforallsurvival.townhall.client;

import dev.oneforallsurvival.bench.client.BenchTheme;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundEvents;
import org.lwjgl.glfw.GLFW;

/**
 * La base des petites fenêtres du bureau : un cadre au centre, « Confirmer » et « Annuler ». Le menu du bureau reste
 * ouvert au serveur ; s'il se ferme (grade perdu, bureau cassé), la fenêtre se ferme aussi. Entrée confirme, Échap
 * annule.
 */
abstract class DeskDialog extends Screen {

    protected static final String GUI = "gui.oneforallsurvival.desk.";
    protected static final int PANEL_W = 240;
    protected static final int PAD = 10;
    private static final int BUTTON_W = 104;
    private static final int BUTTON_H = 16;

    protected final TownHallScreen parent;
    protected int left;
    protected int top;
    protected int panelHeight;

    DeskDialog(TownHallScreen parent, Component title) {
        super(title);
        this.parent = parent;
    }

    TownHallScreen parent() {
        return parent;
    }

    protected void place(int height) {
        panelHeight = height;
        left = (width - PANEL_W) / 2;
        top = (this.height - height) / 2;
    }

    protected abstract boolean valid();

    /** Fait ce que « Confirmer » demande ; la fenêtre suivante est à la charge de cette méthode. */
    protected abstract void accept();

    protected final void confirm() {
        if (valid()) {
            accept();
        }
    }

    @Override
    public void onClose() {
        if (minecraft != null) {
            minecraft.setScreen(parent);
        }
    }

    private DeskLayout.Box confirmBox() {
        return new DeskLayout.Box("confirm", left + PAD, top + panelHeight - PAD - BUTTON_H, BUTTON_W, BUTTON_H);
    }

    private DeskLayout.Box cancelBox() {
        return new DeskLayout.Box("cancel", left + PANEL_W - PAD - BUTTON_W, top + panelHeight - PAD - BUTTON_H,
                BUTTON_W, BUTTON_H);
    }

    /** Le centre d'un bouton (« confirm » ou « cancel »), pour les essais qui cliquent comme un joueur. */
    public int[] buttonCenter(String id) {
        DeskLayout.Box box = id.equals("cancel") ? cancelBox() : confirmBox();
        return new int[] {box.x() + box.w() / 2, box.y() + box.h() / 2};
    }

    protected static void click() {
        Minecraft.getInstance().getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.UI_BUTTON_CLICK, 1.0F));
    }

    @Override
    public boolean mouseClicked(double mx, double my, int button) {
        if (button == 0) {
            if (confirmBox().contains(mx, my) && valid()) {
                click();
                confirm();
                return true;
            }
            if (cancelBox().contains(mx, my)) {
                click();
                onClose();
                return true;
            }
        }
        return super.mouseClicked(mx, my, button);
    }

    @Override
    public boolean keyPressed(int key, int scanCode, int modifiers) {
        if (key == GLFW.GLFW_KEY_ENTER || key == GLFW.GLFW_KEY_KP_ENTER) {
            confirm();
            return true;
        }
        return super.keyPressed(key, scanCode, modifiers);
    }

    @Override
    public void tick() {
        if (minecraft != null && minecraft.player != null && minecraft.player.containerMenu != parent.getMenu()) {
            minecraft.setScreen(null);
        }
    }

    @Override
    public void render(GuiGraphics g, int mx, int my, float partialTick) {
        renderBackground(g);
        BenchTheme.plate(g, left, top, PANEL_W, panelHeight);
        BenchTheme.rivets(g, left, top, PANEL_W, panelHeight);
        DeskDraw.fitted(g, font, title, left + PAD, top + 8, PANEL_W - 2 * PAD, BenchTheme.TEXT);
        BenchTheme.rule(g, left + PAD, top + 19, PANEL_W - 2 * PAD);
        renderBody(g, mx, my);
        DeskLayout.Box ok = confirmBox();
        DeskLayout.Box no = cancelBox();
        boolean ready = valid();
        DeskDraw.button(g, font, ok, Component.translatable(GUI + "confirm"), ready && ok.contains(mx, my), ready, true);
        DeskDraw.button(g, font, no, Component.translatable(GUI + "cancel"), no.contains(mx, my), true, false);
        super.render(g, mx, my, partialTick);
    }

    protected abstract void renderBody(GuiGraphics g, int mx, int my);

    @Override
    public boolean isPauseScreen() {
        return false;
    }
}
