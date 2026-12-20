package dev.oneforallsurvival.phone.photo.client;

import com.mojang.blaze3d.platform.NativeImage;
import com.mojang.blaze3d.systems.RenderSystem;
import dev.oneforallsurvival.phone.client.camera.PhotoFrame;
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

    /** Le côté le plus long de la texture. */
    static final int MAX_SIDE = 2048;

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
        if (image == null || image.getWidth() <= 0 || image.getHeight() <= 0) {
            return Optional.empty();
        }
        // Tâche 12 : une photo a la résolution de l'écran de son auteur (jusqu'à 3 840 x 2 160). La texture ne dépasse
        // pas MAX_SIDE (et la taille permise par le pilote) : au-delà, réduction proportionnelle par moyenne de zone.
        int cap = Math.min(MAX_SIDE, Math.max(64, RenderSystem.maxSupportedTextureSize()));
        PhotoFrame.Size size = PhotoFrame.fit(image.getWidth(), image.getHeight(), cap, cap);
        final BufferedImage source = image;
        int[] rgb = PhotoFrame.reduce(new PhotoFrame.Pixels() {
            @Override
            public int width() {
                return source.getWidth();
            }

            @Override
            public int height() {
                return source.getHeight();
            }

            @Override
            public int rgb(int x, int y) {
                return source.getRGB(x, y) & 0xFFFFFF;
            }
        }, size);
        if (rgb == null) {
            return Optional.empty();
        }
        int w = size.width();
        int h = size.height();
        NativeImage pixels = new NativeImage(NativeImage.Format.RGBA, w, h, false);
        for (int y = 0; y < h; y++) {
            for (int x = 0; x < w; x++) {
                int p = rgb[y * w + x];
                // NativeImage range les pixels en ABGR.
                pixels.setPixelRGBA(x, y, 0xFF000000 | ((p & 0xFF) << 16) | (p & 0xFF00) | ((p >> 16) & 0xFF));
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

    /**
     * Remplit ce rectangle avec la photo sans la déformer : l'image est agrandie jusqu'à couvrir le rectangle, le surplus
     * (les bords du côté le plus long) est coupé.
     */
    public void drawCover(GuiGraphics g, int x, int y, int w, int h) {
        if (closed || w <= 0 || h <= 0) {
            return;
        }
        float[] uv = coverRegion(width, height, w, h);
        g.blit(id, x, y, w, h, uv[0], uv[1], Math.round(uv[2]), Math.round(uv[3]), width, height);
    }

    /** La part de l'image (x, y, largeur, hauteur en pixels de l'image) qui couvre un rectangle de {@code w} x {@code h}. */
    static float[] coverRegion(int imageWidth, int imageHeight, int w, int h) {
        double imageRatio = imageWidth / (double) imageHeight;
        double boxRatio = w / (double) h;
        if (imageRatio > boxRatio) {
            float cropped = (float) (imageHeight * boxRatio);
            return new float[] {(imageWidth - cropped) / 2f, 0f, cropped, imageHeight};
        }
        float cropped = (float) (imageWidth / boxRatio);
        return new float[] {0f, (imageHeight - cropped) / 2f, imageWidth, cropped};
    }

    @Override
    public void close() {
        if (!closed) {
            closed = true;
            Minecraft.getInstance().getTextureManager().release(id);
        }
    }
}
