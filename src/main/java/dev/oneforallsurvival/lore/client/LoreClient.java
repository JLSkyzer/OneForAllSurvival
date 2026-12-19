package dev.oneforallsurvival.lore.client;

import dev.oneforallsurvival.client.web.SystemBrowserFallback;
import dev.oneforallsurvival.client.web.WebAvailability;
import dev.oneforallsurvival.client.web.WebFailure;
import dev.oneforallsurvival.client.web.WebFallbackNotice;
import dev.oneforallsurvival.client.web.WebPages;
import dev.oneforallsurvival.lore.LoreCatalog;
import dev.oneforallsurvival.lore.LoreDocument;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.Optional;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;
import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;

/**
 * Ouverture d'un document de lore chez le joueur (client seulement). Navigateur du jeu prêt (ou qui démarre à
 * l'instant : {@link WebAvailability#ensureReady()}) : {@link LoreWebScreen}, plein écran. Sinon, dernier recours : la page
 * s'ouvre dans le navigateur du système, avec un seul avis par session.
 */
public final class LoreClient {

    private static final Logger LOG = LogManager.getLogger("oneforallsurvival-lore");

    private LoreClient() {}

    public static void open(String documentId) {
        Minecraft mc = Minecraft.getInstance();
        Optional<LoreDocument> document = LoreCatalog.get().find(documentId);
        if (document.isEmpty()) {
            mc.gui.setOverlayMessage(Component.translatable("message.oneforallsurvival.lore.unknown_document"), false);
            return;
        }
        WebFailure failure = WebAvailability.ensureReady();
        if (failure == null) {
            LOG.info("[lore] ouverture de {} dans le navigateur du jeu", documentId);
            mc.setScreen(new LoreWebScreen(document.get()));
        } else {
            openInSystemBrowser(document.get(), failure);
        }
    }

    /** Dernier recours : la page dans le navigateur de l'ordinateur ; l'avis ne part qu'une fois par session. */
    static void openInSystemBrowser(LoreDocument document, WebFailure failure) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.screen instanceof LoreWebScreen) {
            mc.setScreen(null);
        }
        try (InputStream in = LoreClient.class.getResourceAsStream(WebPages.resourcePath(document.path()))) {
            if (in == null) {
                throw new IOException("page absente : " + document.path());
            }
            String html = new String(in.readAllBytes(), StandardCharsets.UTF_8);
            LOG.info("[lore] ouverture de {} dans le navigateur du système (repli {})", document.id(), failure);
            SystemBrowserFallback.open(document.id(), html);
            WebFallbackNotice.warnOnce(failure, Component.translatable("message.oneforallsurvival.lore.fallback"));
        } catch (IOException | RuntimeException e) {
            LOG.error("[lore] document {} non ouvert", document.id(), e);
            mc.gui.setOverlayMessage(Component.translatable("message.oneforallsurvival.lore.unknown_document"), false);
        }
    }
}
