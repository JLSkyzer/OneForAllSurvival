package dev.oneforallsurvival.lore.client;

import dev.oneforallsurvival.client.web.WebFailure;
import dev.oneforallsurvival.client.web.WebScreen;
import dev.oneforallsurvival.lore.LoreDocument;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;

/**
 * Un document de lore en plein écran dans le navigateur du jeu. La page de Killian est servie telle quelle (aucune
 * injection) : elle n'envoie pas le signal {@code ready} du pont, et son défilement est celui de la page (molette,
 * barre). Échap ferme. Si le navigateur échoue en route, la page passe dans le navigateur du système.
 */
public final class LoreWebScreen extends WebScreen {

    private final LoreDocument document;

    LoreWebScreen(LoreDocument document) {
        super(Component.literal(document.title()), document.url(), message -> {});
        this.document = document;
    }

    @Override
    protected Rect frame(int guiWidth, int guiHeight) {
        return new Rect(0, 0, guiWidth, guiHeight);
    }

    /** Les pages de Killian ne parlent pas au jeu : pas d'attente du signal {@code ready}. */
    @Override
    protected boolean sendsReady() {
        return false;
    }

    /** Un pixel CSS par pixel réel, agrandi à partir de l'échelle d'interface 3 (écrans très définis). */
    @Override
    protected double scale() {
        return minecraft == null ? 1.0 : Math.max(1.0, minecraft.getWindow().getGuiScale() / 2.0);
    }

    @Override
    protected void drawFrame(GuiGraphics g, Rect frame) {
        g.fill(0, 0, width, height, 0xFF14110E);
    }

    @Override
    protected void onFallback(WebFailure failure) {
        LoreClient.openInSystemBrowser(document, failure);
    }
}
