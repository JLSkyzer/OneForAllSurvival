package dev.oneforallsurvival.phone.photo.client;

import java.util.Optional;
import java.util.UUID;
import javax.annotation.Nullable;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

/**
 * La visionneuse de l'équipe (lot T4, tâche 6) : {@code /phone photos voir <id>} envoie l'image au jeu du membre de
 * l'équipe qui tape la commande ; ce jeu l'ouvre ici, en grand, avec l'identifiant court de la photo. L'image vit en
 * mémoire du client seulement ({@link PhotoClient}) ; la texture est libérée à la fermeture. Aucun nom d'auteur ici : la
 * commande les donne dans le chat.
 */
public final class PhotoViewerScreen extends Screen {

    private static final String KEY = "screen.oneforallsurvival.phone.viewer.";

    private final UUID photo;
    @Nullable private PhotoTexture texture;
    private boolean decoded;

    public PhotoViewerScreen(UUID photo) {
        super(Component.translatable(KEY + "title", shortId(photo)));
        this.photo = photo;
    }

    /** Les huit premiers caractères de l'identifiant : de quoi reconnaître la photo, pas de la deviner. */
    static String shortId(UUID photo) {
        return photo.toString().substring(0, 8);
    }

    public UUID photo() {
        return photo;
    }

    @Override
    protected void init() {
        addRenderableWidget(Button.builder(Component.translatable(KEY + "close"), b -> onClose())
                .bounds(width / 2 - 50, height - 28, 100, 20).build());
    }

    @Override
    public void render(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
        renderBackground(g);
        if (!decoded) {
            decoded = true;
            byte[] image = PhotoClient.image(photo);
            Optional<PhotoTexture> t = image == null ? Optional.empty() : PhotoTexture.of(image);
            texture = t.orElse(null);
        }
        g.drawCenteredString(font, title, width / 2, 8, 0xFFFFFFFF);
        if (texture == null) {
            g.drawCenteredString(font, Component.translatable(KEY + "missing"), width / 2, height / 2, 0xFFFF6B6B);
        } else {
            int maxW = width - 40;
            int maxH = height - 28 - 28;
            double scale = Math.min(maxW / (double) texture.width(), maxH / (double) texture.height());
            int w = Math.max(1, (int) Math.floor(texture.width() * scale));
            int h = Math.max(1, (int) Math.floor(texture.height() * scale));
            int x = (width - w) / 2;
            int y = 22 + (maxH - h) / 2;
            g.fill(x - 2, y - 2, x + w + 2, y + h + 2, 0xFFFFFFFF);
            texture.draw(g, x, y, w, h);
        }
        super.render(g, mouseX, mouseY, partialTick);
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }

    /** Lu par un automate : la texture est-elle décodée et montrée ? */
    public boolean shows() {
        return texture != null;
    }

    @Override
    public void removed() {
        super.removed();
        if (texture != null) {
            texture.close();
            texture = null;
        }
    }
}
