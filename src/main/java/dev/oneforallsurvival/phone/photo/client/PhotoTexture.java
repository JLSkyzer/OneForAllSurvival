package dev.oneforallsurvival.phone.photo.client;

import com.mojang.blaze3d.platform.NativeImage;
import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.util.Optional;
import java.util.UUID;
import javax.imageio.ImageIO;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.resources.ResourceLocation;

/**
 * Une photo du serveur dessinée par le jeu (lot T4, tâche 6) : le JPEG est décodé en mémoire et rangé dans une texture
 * dynamique, jamais écrite sur le disque. À libérer ({@link #close}) quand l'écran se ferme. Fil de rendu du client
 * seulement.
 */
public final class PhotoTexture implements AutoCloseable {

    private final ResourceLocation id;
    private final int width;
    private final int height;
    private boolean closed;

    private PhotoTexture(ResourceLocation id, int width, int height) {
        this.id = id;
        this.width = width;
        this.height = height;
    }

    /** Décode ce JPEG ; vide s'il ne se lit pas. */
    public static Optional<PhotoTexture> of(byte[] jpeg) {
        BufferedImage image;
        try {
            image = ImageIO.read(new ByteArrayInputStream(jpeg));
        } catch (IOException | RuntimeException e) {
            return Optional.empty();
        }
        if (image == null || image.getWidth() <= 0 || image.getHeight() <= 0 || image.getWidth() > 1024
                || image.getHeight() > 1024) {
            return Optional.empty();
        }
        int w = image.getWidth();
        int h = image.getHeight();
        NativeImage pixels = new NativeImage(NativeImage.Format.RGBA, w, h, false);
        for (int y = 0; y < h; y++) {
            for (int x = 0; x < w; x++) {
                int argb = image.getRGB(x, y);
                // NativeImage range les pixels en ABGR.
                pixels.setPixelRGBA(x, y, 0xFF000000 | ((argb & 0xFF) << 16) | (argb & 0xFF00) | ((argb >> 16) & 0xFF));
            }
        }
        DynamicTexture texture = new DynamicTexture(pixels);
        texture.setFilter(true, false);
        ResourceLocation id = new ResourceLocation("oneforallsurvival", "photo/" + UUID.randomUUID());
        Minecraft.getInstance().getTextureManager().register(id, texture);
        return Optional.of(new PhotoTexture(id, w, h));
    }

    public int width() {
        return width;
    }

    public int height() {
        return height;
    }

    /** Dessine toute la photo dans ce rectangle d'interface. */
    public void draw(GuiGraphics g, int x, int y, int w, int h) {
        if (!closed) {
            g.blit(id, x, y, w, h, 0f, 0f, width, height, width, height);
        }
    }

    @Override
    public void close() {
        if (!closed) {
            closed = true;
            Minecraft.getInstance().getTextureManager().release(id);
        }
    }
}
