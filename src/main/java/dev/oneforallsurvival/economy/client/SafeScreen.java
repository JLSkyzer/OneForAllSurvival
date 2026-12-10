package dev.oneforallsurvival.economy.client;

import dev.oneforallsurvival.bench.BenchNetwork;
import dev.oneforallsurvival.bench.client.BenchTheme;
import dev.oneforallsurvival.economy.CoinRequest;
import dev.oneforallsurvival.economy.SafeActionPacket;
import dev.oneforallsurvival.economy.SafeMenu;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.entity.player.Inventory;

/** L'écran du coffre-fort : l'écran commun ({@link CoinAccountScreen}), ses demandes vont dans un {@link SafeActionPacket}. */
public final class SafeScreen extends CoinAccountScreen<SafeMenu> {

    public SafeScreen(SafeMenu menu, Inventory inventory, Component title) {
        super(menu, inventory, title);
    }

    private static final int LEVIES_Y = PANEL_H + 4;

    private int leviesX() {
        return leftPos + PANEL_X;
    }

    private boolean overLevies(double mx, double my) {
        return BenchTheme.inside(mx, my, leviesX(), topPos + LEVIES_Y, PANEL_W, CHANGE_H);
    }

    /** Sous le panneau du change : « Prélèvements », l'historique de l'impôt dans le tchat. */
    @Override
    protected List<Element> elements() {
        List<Element> out = super.elements();
        out.add(new Element("levies", leviesX(), topPos + LEVIES_Y, PANEL_W, CHANGE_H,
                List.of(Component.translatable(GUI + "levies.tooltip")), null, null, null,
                (g, e, hover) -> BenchTheme.button(g, font, e.x(), e.y(), e.w(), e.h(),
                        Component.translatable(GUI + "levies").getString(), hover, true, false)));
        return out;
    }

    @Override
    public boolean mouseClicked(double mx, double my, int button) {
        // Pas une demande de pièces : le clic de bouton du jeu suffit, sans paquet neuf.
        if (button == 0 && overLevies(mx, my)) {
            Minecraft.getInstance().getSoundManager()
                    .play(SimpleSoundInstance.forUI(SoundEvents.UI_BUTTON_CLICK, 1.0F));
            Minecraft.getInstance().gameMode.handleInventoryButtonClick(menu.containerId, SafeMenu.LEVIES_BUTTON);
            return true;
        }
        return super.mouseClicked(mx, my, button);
    }

    @Override
    protected void send(CoinRequest request) {
        BenchNetwork.CHANNEL.sendToServer(new SafeActionPacket(menu.pos(), request));
    }
}
